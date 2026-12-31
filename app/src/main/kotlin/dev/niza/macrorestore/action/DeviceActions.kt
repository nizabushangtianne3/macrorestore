package dev.niza.macrorestore.action

import android.Manifest
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import dev.niza.macrorestore.R
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.triggers.NotificationMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executor

/**
 * 需要特殊权限或走系统界面/广播的设备动作：显示密度/字体/颜色反转/沉浸/演示模式/输入法（WRITE_SECURE_SETTINGS 或「修改系统设置」）、
 * 音量面板、麦克风、快捷设置磁贴、热点/NFC/数据/网络共享（系统限制时如实报错并给 ADB 命令）、无障碍服务开关、车载模式、
 * 清除应用数据/禁用应用/重启（有 root 就做，没有就说明）、禁用相机、删短信、通知回复/点按/清除、邮件/分享/WhatsApp。
 */
@Suppress("DEPRECATION")
class DeviceActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "set_display_density" -> displayDensity(action)
            "set_font_scale" -> fontScale(action)
            "set_invert_colors" -> invertColors(action)
            "set_immersive_mode" -> immersive(action)
            "set_demo_mode" -> demoMode(action)
            "set_keyboard" -> keyboard(action, exec)
            "show_volume_popup" -> volumePopup(action)
            "mute_mic" -> muteMic(action)
            "quick_settings_toggle" -> quickSettings(action, exec)
            "toggle_hotspot" -> hotspot(action)
            "toggle_nfc" -> nfc(action)
            "set_mobile_data" -> data(action)
            "usb_tethering", "bluetooth_tethering" -> tethering(action)
            "accessibility_service_toggle" -> accessibilityToggle(action)
            "car_mode" -> carMode(action)
            "clear_app_data" -> clearAppData(action, exec)
            "disable_app" -> disableApp(action, exec)
            "disable_camera" -> disableCamera(action)
            "reboot" -> reboot()
            "delete_sms" -> deleteSms()
            "notification_reply" -> notificationReply(action, exec)
            "notification_action" -> notificationAction(action, exec)
            "clear_notifications" -> clearNotifications(action, exec)
            "restore_notifications" -> restoreNotifications()
            "send_email" -> sendEmail(action, exec)
            "contact_via_app" -> contactViaApp(action, exec)
            "whatsapp" -> whatsapp(action, exec)
            "nfc_write_tag" -> nfcWriteTag(action, exec)
            else -> null
        }

    /** 把 `macrorestore://tag/<名字>` 写进用户贴上来的 NFC 标签；之后扫描该标签就会触发「NFC 标签」触发器。 */
    private suspend fun nfcWriteTag(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("tag")).trim()
        if (name.isEmpty()) return ActionOutcome.failure("没有填写标签名")
        if (!ctx.context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_NFC)) return ActionOutcome.failure("设备不支持 NFC")
        if (NfcAdapter.getDefaultAdapter(ctx.context) == null) return ActionOutcome.failure("NFC 没有开启")
        val uri = "macrorestore://tag/" + Uri.encode(name)
        val written = dev.niza.macrorestore.ui.NfcWriteBus.write(ctx.context, uri)
        val variable = action.string("variable")
        if (variable.isNotBlank()) exec.setVariable(action.string("scope", "local"), variable, written.orEmpty())
        return if (written != null) ActionOutcome(true, "已写入 $uri") else ActionOutcome.failure("没有写入：30 秒内没有检测到标签，或标签不支持 NDEF")
    }

    private val resolver get() = ctx.context.contentResolver

    private fun wants(action: Action): Boolean = action.string("state", "on") != "off"

    private fun displayDensity(action: Action): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val dpi = action.int("dpi", 480).coerceIn(0, 1_000)
        return if (Settings.Secure.putInt(resolver, "display_density_forced", dpi)) {
            ActionOutcome(true, if (dpi == 0) "已恢复默认密度" else "已设为 $dpi dpi")
        } else {
            ActionOutcome.failure("写入失败")
        }
    }

    private fun fontScale(action: Action): ActionOutcome {
        if (!Settings.System.canWrite(ctx.context)) return ActionOutcome.failure("缺少「修改系统设置」权限")
        val scale = action.string("scale", "1.0").trim().toFloatOrNull()?.coerceIn(0.5f, 2.0f) ?: return ActionOutcome.failure("缩放应为数字，如 1.15")
        return if (Settings.System.putFloat(resolver, Settings.System.FONT_SCALE, scale)) ActionOutcome(true, "字体缩放 $scale") else ActionOutcome.failure("写入失败")
    }

    private fun invertColors(action: Action): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val on = wants(action)
        return if (Settings.Secure.putInt(resolver, "accessibility_display_inversion_enabled", if (on) 1 else 0)) {
            ActionOutcome(true, if (on) "颜色反转已开" else "颜色反转已关")
        } else {
            ActionOutcome.failure("写入失败")
        }
    }

    private fun immersive(action: Action): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val value = when (action.string("mode", "full")) {
            "off" -> "null"
            "sticky" -> "immersive.sticky=*"
            "nav" -> "immersive.navigation=*"
            else -> "immersive.full=*"
        }
        return if (Settings.Global.putString(resolver, "policy_control", value)) ActionOutcome(true, "沉浸模式：${action.string("mode")}") else ActionOutcome.failure("写入失败")
    }

    private fun demoMode(action: Action): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val on = wants(action)
        Settings.Global.putInt(resolver, "sysui_demo_allowed", 1)
        ctx.context.sendBroadcast(Intent("com.android.systemui.demo").putExtra("command", if (on) "enter" else "exit"))
        return ActionOutcome(true, if (on) "已进入演示模式" else "已退出演示模式")
    }

    private fun keyboard(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val id = exec.magic(action.string("ime_id")).trim()
        if (id.isEmpty()) return ActionOutcome.failure("输入法 ID 为空")
        val enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_INPUT_METHODS).orEmpty()
        if (id !in enabled.split(':')) Settings.Secure.putString(resolver, Settings.Secure.ENABLED_INPUT_METHODS, if (enabled.isEmpty()) id else "$enabled:$id")
        return if (Settings.Secure.putString(resolver, Settings.Secure.DEFAULT_INPUT_METHOD, id)) ActionOutcome(true, "已切换输入法") else ActionOutcome.failure("切换失败")
    }

    private fun volumePopup(action: Action): ActionOutcome {
        val stream = when (action.string("stream", "media")) {
            "ring" -> AudioManager.STREAM_RING
            "notification" -> AudioManager.STREAM_NOTIFICATION
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        ctx.audio.adjustStreamVolume(stream, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        return ActionOutcome.OK
    }

    private fun muteMic(action: Action): ActionOutcome {
        val on = wants(action)
        ctx.audio.isMicrophoneMute = on
        return ActionOutcome(true, if (on) "麦克风已静音（对本应用的录音/通话生效）" else "麦克风已取消静音")
    }

    private suspend fun quickSettings(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missingAccessibility()
        if (!service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)) return ActionOutcome.failure("无法展开通知栏")
        delay(800)
        val label = exec.magic(action.string("label"))
        val clicked = service.clickByText(label)
        delay(400)
        runCatching { ctx.context.sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return if (clicked) ActionOutcome(true, "已点按磁贴「$label」") else ActionOutcome.failure("快捷设置里没有找到「$label」")
    }

    private fun hotspot(action: Action): ActionOutcome {
        val on = wants(action)
        // 旧接口 WifiManager.setWifiApEnabled 已隐藏：部分 ROM 还能用，试试；不行就退到设置页
        val tried = runCatching {
            val wifi = ctx.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val method = android.net.wifi.WifiManager::class.java.getMethod("setWifiApEnabled", android.net.wifi.WifiConfiguration::class.java, Boolean::class.javaPrimitiveType)
            method.invoke(wifi, null, on) as? Boolean
        }.getOrNull()
        if (tried == true) return ActionOutcome(true, if (on) "热点已开启" else "热点已关闭")
        val opened = openSettings(Settings.ACTION_WIRELESS_SETTINGS)
        return ActionOutcome(true, "Android 10+ 普通应用不能开关热点（需 TETHER_PRIVILEGED），已打开网络设置：$opened")
    }

    private fun nfc(action: Action): ActionOutcome {
        val on = wants(action)
        val adapter = NfcAdapter.getDefaultAdapter(ctx.context) ?: return ActionOutcome.failure("设备没有 NFC")
        return try {
            val method = NfcAdapter::class.java.getMethod(if (on) "enable" else "disable")
            method.invoke(adapter)
            ActionOutcome(true, if (on) "NFC 已开启" else "NFC 已关闭")
        } catch (e: Exception) {
            ActionOutcome.failure("Android 10+ 不允许应用直接开关 NFC（需系统应用）；ADB 可执行：svc nfc ${if (on) "enable" else "disable"}")
        }
    }

    private fun data(action: Action): ActionOutcome {
        val on = wants(action)
        return try {
            ctx.context.getSystemService(android.telephony.TelephonyManager::class.java).isDataEnabled = on
            ActionOutcome(true, if (on) "移动数据已开启" else "移动数据已关闭")
        } catch (e: SecurityException) {
            ActionOutcome.failure("开关移动数据需要 MODIFY_PHONE_STATE（系统权限）；ADB 可执行：svc data ${if (on) "enable" else "disable"}")
        }
    }

    private fun tethering(action: Action): ActionOutcome {
        val label = if (action.typeId == "usb_tethering") "USB 网络共享" else "蓝牙网络共享"
        val opened = openSettings(Settings.ACTION_WIRELESS_SETTINGS)
        return ActionOutcome(true, "开关$label 需要 TETHER_PRIVILEGED（系统应用），已打开网络设置：$opened")
    }

    private fun accessibilityToggle(action: Action): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return needAdb()
        val on = wants(action)
        val component = ComponentName(ctx.context, AccessibilityMonitor::class.java).flattenToString()
        val current = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').filter { it.isNotBlank() }
        val updated = if (on) (current + component).distinct() else current.filterNot { it == component }
        Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated.joinToString(":"))
        Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, if (on || updated.isNotEmpty()) 1 else 0)
        return ActionOutcome(true, if (on) "已启用本应用的无障碍服务" else "已禁用本应用的无障碍服务")
    }

    private fun carMode(action: Action): ActionOutcome {
        val enter = action.string("mode", "enter") != "exit"
        // 广播 ENTER_CAR_MODE/EXIT_CAR_MODE Android 10+ 只许系统发（模拟器实测 Permission Denial）；MacroDroid 用的是公开的 UiModeManager
        val manager = ctx.context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager ?: return ActionOutcome.failure("设备没有 UiModeManager")
        return try {
            if (enter) manager.enableCarMode(UiModeManager.ENABLE_CAR_MODE_GO_CAR_HOME) else manager.disableCarMode(UiModeManager.DISABLE_CAR_MODE_GO_HOME)
            ActionOutcome(true, if (enter) "已进入车载模式" else "已退出车载模式")
        } catch (e: Exception) {
            ActionOutcome.failure("车载模式切换失败：${e.message}")
        }
    }

    private suspend fun clearAppData(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        return when (Shell.run("pm clear $packageName", asRoot = true)) {
            true -> ActionOutcome(true, "已清除 $packageName 的数据")
            false -> ActionOutcome.failure("清除失败（pm clear 返回非零）")
            null -> ActionOutcome.failure("清除应用数据需要 root 或设备管理器权限")
        }
    }

    private suspend fun disableApp(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        val on = wants(action)
        return when (Shell.run("pm ${if (on) "enable" else "disable-user --user 0"} $packageName", asRoot = true)) {
            true -> ActionOutcome(true, if (on) "已启用 $packageName" else "已禁用 $packageName")
            false -> ActionOutcome.failure("pm 返回非零，应用可能受保护")
            null -> ActionOutcome.failure("禁用应用需要 root 或设备管理器（device owner）权限")
        }
    }

    private fun disableCamera(action: Action): ActionOutcome {
        val disable = !wants(action)
        if (disable && !dev.niza.macrorestore.common.Admin.isActive(ctx.context)) {
            dev.niza.macrorestore.common.Admin.requestActivate(ctx.context)
            return ActionOutcome(true, "已请求启用设备管理器；启用后再次执行即可禁用相机")
        }
        return dev.niza.macrorestore.common.Admin.setCameraDisabled(ctx.context, disable)?.let { ActionOutcome.failure(it) }
            ?: ActionOutcome(true, if (disable) "相机已禁用" else "相机已启用")
    }

    private suspend fun reboot(): ActionOutcome {
        return when (Shell.run("reboot", asRoot = true)) {
            true -> ActionOutcome(true, "已发出重启命令")
            false -> ActionOutcome.failure("重启命令被拒绝")
            null -> ActionOutcome.failure("重启设备需要 root（REBOOT 是系统签名权限）")
        }
    }

    private fun deleteSms(): ActionOutcome {
        return try {
            val deleted = resolver.delete(Telephony.Sms.CONTENT_URI, null, null)
            ActionOutcome(true, "删除了 $deleted 条短信")
        } catch (e: SecurityException) {
            ActionOutcome.failure("只有默认短信应用才能删除短信")
        }
    }

    /** 回复带输入框的通知（消息类应用）：把文字填进 RemoteInput 后触发该 Action 的 PendingIntent。 */
    private fun notificationReply(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = NotificationMonitor.instance ?: return ActionOutcome.failure("需要授予通知读取权限")
        val snapshot = service.find(exec.magic(action.string("match"))) ?: return ActionOutcome.failure("没有匹配的通知")
        val notification = snapshot.notification ?: return ActionOutcome.failure("通知已失效")
        val replyAction = notification.actions?.firstOrNull { candidate -> candidate.remoteInputs?.any { it.allowFreeFormInput } == true }
            ?: return ActionOutcome.failure("这条通知没有可回复的输入框")
        val inputs = replyAction.remoteInputs ?: return ActionOutcome.failure("这条通知没有可回复的输入框")
        val text = exec.magic(action.string("text"))
        return try {
            val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            android.app.RemoteInput.addResultsToIntent(inputs, intent, Bundle().apply { putCharSequence(inputs.first().resultKey, text) })
            replyAction.actionIntent.send(ctx.context, 0, intent)
            ActionOutcome(true, "已回复「${snapshot.title}」")
        } catch (e: Exception) {
            ActionOutcome.failure("回复失败：${e.message}")
        }
    }

    private fun notificationAction(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = NotificationMonitor.instance ?: return ActionOutcome.failure("需要授予通知读取权限")
        val snapshot = service.find(exec.magic(action.string("match"))) ?: return ActionOutcome.failure("没有匹配的通知")
        val actions = snapshot.notification?.actions?.toList().orEmpty()
        if (actions.isEmpty()) return ActionOutcome.failure("这条通知没有操作按钮")
        val index = action.int("index", 1).coerceIn(1, actions.size) - 1
        return try {
            actions[index].actionIntent.send()
            ActionOutcome(true, "已点按「${actions[index].title}」")
        } catch (e: Exception) {
            ActionOutcome.failure("点按失败：${e.message}")
        }
    }

    private fun clearNotifications(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = NotificationMonitor.instance ?: return ActionOutcome.failure("需要授予通知读取权限")
        val count = service.clear(exec.magic(action.string("app")).trim())
        return ActionOutcome(true, "清除了 $count 条通知")
    }

    /** 把「清除通知」时记下的快照按原样重发到本应用名下（图标会显示为本应用的）。 */
    private fun restoreNotifications(): ActionOutcome {
        val service = NotificationMonitor.instance ?: return ActionOutcome.failure("需要授予通知读取权限")
        if (service.clearedSnapshot.isEmpty()) return ActionOutcome(true, "没有被清除过的通知快照")
        val restored = service.restore()
        return ActionOutcome(true, "恢复了 $restored 条通知")
    }

    private fun sendEmail(action: Action, exec: ExecutionContext): ActionOutcome {
        val to = exec.magic(action.string("to")).trim()
        if (to.isEmpty()) return ActionOutcome.failure("收件人为空")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to"))
            .putExtra(Intent.EXTRA_SUBJECT, exec.magic(action.string("subject")))
            .putExtra(Intent.EXTRA_TEXT, exec.magic(action.string("body")))
        return start(intent)
    }

    private fun contactViaApp(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(packageName).putExtra(Intent.EXTRA_TEXT, exec.magic(action.string("text")))
        return start(intent)
    }

    private fun whatsapp(action: Action, exec: ExecutionContext): ActionOutcome {
        val number = exec.magic(action.string("number")).trim().replace(Regex("[^0-9]"), "")
        if (number.isEmpty()) return ActionOutcome.failure("号码为空")
        val text = java.net.URLEncoder.encode(exec.magic(action.string("text")), "UTF-8")
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=$text")))
    }

    private fun openSettings(action: String): Boolean = try {
        ctx.context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }

    private fun start(intent: Intent): ActionOutcome {
        if (intent.resolveActivity(ctx.context.packageManager) == null) return ActionOutcome.failure("没有应用能处理这个请求")
        return try {
            ctx.context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }

    private fun needAdb() = ActionOutcome.failure("这项需要 WRITE_SECURE_SETTINGS（普通应用拿不到）：可用 ADB 执行 adb shell pm grant ${ctx.context.packageName} android.permission.WRITE_SECURE_SETTINGS")

    private fun missingAccessibility() = ActionOutcome.failure("需要启用无障碍服务「${ctx.context.getString(R.string.accessibility_label)}」")
}

/** 有 su 时以 root 执行一条 shell 命令；没有 su 返回 null，有 su 但命令失败返回 false。 */
object Shell {
    suspend fun run(command: String, asRoot: Boolean): Boolean? = withContext(Dispatchers.IO) {
        try {
            val process = if (asRoot) ProcessBuilder("su", "-c", command).redirectErrorStream(true).start() else ProcessBuilder("sh", "-c", command).start()
            process.outputStream.close()
            val exited = process.waitFor(20, TimeUnit.SECONDS)
            if (!exited) {
                process.destroyForcibly()
                return@withContext false
            }
            process.inputStream.use { it.readBytes() }
            process.exitValue() == 0
        } catch (e: Exception) {
            null
        }
    }

    /** 执行并带回标准输出；没有 su 时返回 null。 */
    suspend fun runWithOutput(command: String, asRoot: Boolean): Pair<Int, String>? = withContext(Dispatchers.IO) {
        try {
            val process = if (asRoot) ProcessBuilder("su", "-c", command).redirectErrorStream(true).start() else ProcessBuilder("sh", "-c", command).start()
            process.outputStream.close()
            val exited = process.waitFor(30, TimeUnit.SECONDS)
            if (!exited) {
                process.destroyForcibly()
                return@withContext -1 to "超时"
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.exitValue() to output
        } catch (e: Exception) {
            null
        }
    }
}

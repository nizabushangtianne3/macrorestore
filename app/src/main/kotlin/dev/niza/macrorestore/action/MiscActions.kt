package dev.niza.macrorestore.action

import android.accessibilityservice.AccessibilityService
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import dev.niza.macrorestore.R
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.service.MacroService
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.triggers.TriggerContextInfo
import dev.niza.macrorestore.ui.BiometricBus
import dev.niza.macrorestore.ui.MediatorBus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 其余动作：模式、生物识别、按键、数字助手、图标切换、应用设置、分享位置、定位间隔、呼吸灯、选文件、快捷方式、JS、Shell、Locale 插件。 */
class MiscActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "set_mode" -> setMode(action, exec)
            "authenticate_user" -> authenticate(action, exec)
            "input_key_event" -> keyEvent(action, exec)
            "set_digital_assistant" -> digitalAssistant(action, exec)
            "set_app_icon" -> appIcon(action)
            "set_status_bar_icon" -> statusBarIcon(action)
            "set_app_setting" -> appSetting(action, exec)
            "share_location" -> shareLocation()
            "set_location_update_rate" -> locationRate(action)
            "allow_led_light" -> ledLight(action)
            "file_selection" -> fileSelection(action, exec)
            "launch_shortcut" -> launchShortcut(action, exec)
            "javascript" -> javascript(action, exec)
            "java_script" -> javaScript(action, exec)
            "shell_script" -> shellScript(action, exec)
            "locale_plugin" -> localePlugin(action, exec)
            "open_drawer" -> openDrawer()
            "chart_add" -> chartAdd(action, exec)
            "refresh_widget" -> refreshWidget()
            "check_image_on_screen" -> checkImage(action, exec)
            "heads_up" -> headsUp(action)
            "pin_unlock" -> pinUnlock(action, exec)
            else -> null
        }

    private fun openDrawer(): ActionOutcome {
        return try {
            ctx.context.startActivity(Intent(ctx.context, dev.niza.macrorestore.ui.DrawerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            ActionOutcome(true, "已打开抽屉")
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }

    /** 图表数据点：按名字追加（时间,值），最多保留 500 点；「导出图表」不在本动作里。 */
    private fun chartAdd(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("name")).trim().ifBlank { "default" }
        val value = exec.magic(action.string("value")).toDoubleOrNull() ?: return ActionOutcome.failure("值不是数字：${action.string("value")}")
        val key = "chart_$name"
        val points = prefs.getString(key, null)?.split(';')?.filter { it.isNotBlank() }.orEmpty().toMutableList()
        points += "${exec.state.now()}:$value"
        while (points.size > 500) points.removeAt(0)
        prefs.edit().putString(key, points.joinToString(";")).apply()
        return ActionOutcome(true, "图表「$name」现有 ${points.size} 个点")
    }

    private fun refreshWidget(): ActionOutcome {
        dev.niza.macrorestore.widget.MacroWidgetProvider.refreshAll(ctx.context)
        return ActionOutcome(true, "小部件已刷新")
    }

    /** 屏幕上找模板图（缩到 240px 宽做朴素匹配）：找到写 true 并给出中心坐标变量；可选点按中心。 */
    private suspend fun checkImage(action: Action, exec: ExecutionContext): ActionOutcome {
        AccessibilityMonitor.instance ?: return ActionOutcome.failure("需要启用无障碍服务（截图）")
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("模板图片不存在：${file.name}")
        val screen = AccessibilityMonitor.instance?.captureScreen() ?: return ActionOutcome.failure("截图失败（需 Android 11+）")
        val template = android.graphics.BitmapFactory.decodeFile(file.absolutePath) ?: return ActionOutcome.failure("模板不是图片")
        val threshold = action.int("threshold", 25).coerceIn(5, 80)
        val found = withContext(Dispatchers.Default) { ImageMatch.find(screen, template, threshold) }
        screen.recycle()
        template.recycle()
        exec.setVariable(action.string("scope", "local"), action.string("variable"), (found != null).toString())
        if (found == null) return ActionOutcome(true, "屏幕上没有找到模板")
        exec.setVariable(action.string("scope", "local"), action.string("variable") + "_x", found.first.toString())
        exec.setVariable(action.string("scope", "local"), action.string("variable") + "_y", found.second.toString())
        if (action.string("tap", "false") == "true") AccessibilityMonitor.instance?.clickAt(found.first.toFloat(), found.second.toFloat())
        return ActionOutcome(true, "找到于 (${found.first}, ${found.second})")
    }

    private fun headsUp(action: Action): ActionOutcome {
        // MacroDroid 写的是 Global 表（heads_up_notifications_enabled），要 WRITE_SECURE_SETTINGS（ADB: pm grant … WRITE_SECURE_SETTINGS）；写成 System 会被系统拒绝
        if (!ctx.has(android.Manifest.permission.WRITE_SECURE_SETTINGS)) {
            return ActionOutcome.failure("需要 WRITE_SECURE_SETTINGS（可用 ADB：adb shell pm grant ${ctx.context.packageName} android.permission.WRITE_SECURE_SETTINGS，或 adb shell settings put global heads_up_notifications_enabled ${if (action.string("state", "on") != "off") 1 else 0}）")
        }
        val on = action.string("state", "on") != "off"
        return if (Settings.Global.putInt(ctx.context.contentResolver, "heads_up_notifications_enabled", if (on) 1 else 0)) {
            ActionOutcome(true, if (on) "悬浮通知已开" else "悬浮通知已关")
        } else {
            ActionOutcome.failure("这个 ROM 不开放悬浮通知开关")
        }
    }

    private suspend fun pinUnlock(action: Action, exec: ExecutionContext): ActionOutcome {
        val unlocked = dev.niza.macrorestore.ui.KeyguardBus.requestDismiss(ctx.context, action.int("timeout", 30).coerceIn(5, 120) * 1000L)
            ?: return ActionOutcome.failure("无法弹出自助界面（后台启动被拦截）")
        exec.setVariable(action.string("scope", "local"), action.string("variable", "unlocked"), unlocked.toString())
        return ActionOutcome(true, if (unlocked) "锁屏已解除" else "需要用户输入凭据，未能自动解锁")
    }

    private val prefs get() = ctx.context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    private fun setMode(action: Action, exec: ExecutionContext): ActionOutcome {
        val mode = exec.magic(action.string("mode")).trim()
        if (mode.isEmpty()) return ActionOutcome.failure("模式名为空")
        exec.global.set("mode", mode)
        ctx.engine.dispatchEvent(TriggerContextInfo("mode_changed", variables = mapOf("mode" to mode)))
        return ActionOutcome(true, "模式：$mode")
    }

    private suspend fun authenticate(action: Action, exec: ExecutionContext): ActionOutcome {
        val passed = BiometricBus.authenticate(ctx.context, exec.magic(action.string("title", "确认是你本人")), action.int("timeout", 30).coerceIn(5, 300) * 1000L)
            ?: return ActionOutcome.failure("设备没有生物识别/锁屏凭据，或应用在后台无法弹出自助界面")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), passed.toString())
        return ActionOutcome(true, if (passed) "认证通过" else "认证未通过或被取消")
    }

    private suspend fun keyEvent(action: Action, exec: ExecutionContext): ActionOutcome {
        val key = exec.magic(action.string("key")).trim()
        val global = mapOf(
            "back" to AccessibilityService.GLOBAL_ACTION_BACK,
            "home" to AccessibilityService.GLOBAL_ACTION_HOME,
            "recents" to AccessibilityService.GLOBAL_ACTION_RECENTS,
            "notifications" to AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            "quick_settings" to AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
            "power_dialog" to AccessibilityService.GLOBAL_ACTION_POWER_DIALOG,
            "lock_screen" to AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
            "split_screen" to AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN,
        )[key.lowercase()]
        if (global != null) {
            val service = AccessibilityMonitor.instance ?: return ActionOutcome.failure("需要启用无障碍服务「${ctx.context.getString(R.string.accessibility_label)}」")
            return if (service.performGlobalAction(global)) ActionOutcome(true, "已发送 $key") else ActionOutcome.failure("系统拒绝了 $key")
        }
        val keyCode = key.toIntOrNull()?.let { android.view.KeyEvent.keyCodeToString(it) } ?: key.uppercase()
        return when (val result = Shell.runWithOutput("input keyevent $keyCode", asRoot = true)) {
            null -> ActionOutcome.failure("注入任意按键需要 root 或 INJECT_EVENTS（系统权限）；back/home/recents 等可走无障碍")
            else -> ActionOutcome(true, "已发送 $keyCode（退出码 ${result.first}）")
        }
    }

    private fun digitalAssistant(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_SECURE_SETTINGS)) return ActionOutcome.failure("需要 WRITE_SECURE_SETTINGS（可用 ADB：adb shell pm grant ${ctx.context.packageName} android.permission.WRITE_SECURE_SETTINGS）")
        val component = exec.magic(action.string("component")).trim()
        val resolver = ctx.context.contentResolver
        Settings.Secure.putString(resolver, "assistant", component)
        Settings.Secure.putString(resolver, "voice_interaction_service", component)
        return ActionOutcome(true, "已切换数字助手")
    }

    private fun appIcon(action: Action): ActionOutcome {
        val amber = action.string("icon", "default") == "amber"
        val pm = ctx.context.packageManager
        fun toggle(name: String, enabled: Boolean) {
            pm.setComponentEnabledSetting(
                ComponentName(ctx.context, name),
                if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        toggle("dev.niza.macrorestore.ui.LauncherDefault", !amber)
        toggle("dev.niza.macrorestore.ui.LauncherAmber", amber)
        return ActionOutcome(true, if (amber) "桌面图标：琥珀" else "桌面图标：默认")
    }

    private fun statusBarIcon(action: Action): ActionOutcome {
        prefs.edit().putString("status_bar_icon", action.string("icon", "default")).apply()
        MacroService.start(ctx.context)
        return ActionOutcome(true, "常驻通知图标已更新")
    }

    private fun appSetting(action: Action, exec: ExecutionContext): ActionOutcome {
        val value = exec.magic(action.string("value")).trim()
        when (action.string("setting", "min_log_level")) {
            "service_notification_text" -> {
                prefs.edit().putString("service_notification_text", value).apply()
                MacroService.start(ctx.context)
            }
            "location_interval" -> prefs.edit().putInt("location_interval", value.toIntOrNull()?.coerceIn(0, 1440) ?: 5).apply()
            else -> {
                val level = value.lowercase().replace("warn", "warn").let { if (it in listOf("debug", "info", "warn", "error")) it else return ActionOutcome.failure("日志级别应为 debug/info/warn/error") }
                prefs.edit().putString("min_log_level", level).apply()
                ctx.engine.setMinLogLevel(level)
            }
        }
        return ActionOutcome(true, "已更新 ${action.string("setting")}")
    }

    private suspend fun shareLocation(): ActionOutcome {
        val fix = when (val outcome = LocationFix.get(ctx)) {
            is LocationFix.Outcome.Failed -> return ActionOutcome.failure(outcome.message)
            is LocationFix.Outcome.Ok -> outcome.location
        }
        val link = "https://maps.google.com/?q=%.6f,%.6f".format(fix.latitude, fix.longitude)
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.context.startActivity(Intent.createChooser(intent, "分享位置").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ActionOutcome(true, "精度 ${fix.accuracy.toInt()} 米")
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }

    private fun locationRate(action: Action): ActionOutcome {
        val minutes = action.int("minutes", 5).coerceIn(0, 1440)
        prefs.edit().putInt("location_interval", minutes).apply()
        return ActionOutcome(true, if (minutes == 0) "后台定位已关闭" else "后台定位间隔 $minutes 分钟")
    }

    private fun ledLight(action: Action): ActionOutcome {
        val on = action.string("state", "on") != "off"
        if (!ctx.has(android.Manifest.permission.WRITE_SECURE_SETTINGS)) {
            return ledHelp(on, "需要 WRITE_SECURE_SETTINGS")
        }
        return try {
            // notification_light_pulse 在多数 ROM 上是系统私有设置，普通应用即使有 WRITE_SECURE_SETTINGS 也可能被拒（MacroDroid 同样要靠它的 helper 应用）
            if (Settings.System.putInt(ctx.context.contentResolver, "notification_light_pulse", if (on) 1 else 0)) ActionOutcome(true, if (on) "通知呼吸灯已开" else "通知呼吸灯已关")
            else ledHelp(on, "这个 ROM 不开放呼吸灯开关")
        } catch (e: Exception) {
            ledHelp(on, e.message ?: "系统拒绝写入")
        }
    }

    private fun ledHelp(on: Boolean, reason: String) =
        ActionOutcome.failure("$reason；可用 ADB：adb shell settings put system notification_light_pulse ${if (on) 1 else 0}")

    private suspend fun fileSelection(action: Action, exec: ExecutionContext): ActionOutcome {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(exec.magic(action.string("mime", "*/*")).ifBlank { "*/*" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        val result = MediatorBus.launch(ctx.context, intent) ?: return ActionOutcome.failure("无法打开文件选择器：后台启动界面需要「显示在其他应用上层」权限")
        val uri: Uri? = result.data?.data
        if (result.code != android.app.Activity.RESULT_OK || uri == null) return ActionOutcome.failure("没有选择文件")
        runCatching { ctx.context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), uri.toString())
        return ActionOutcome(true, uri.toString())
    }

    private fun launchShortcut(action: Action, exec: ExecutionContext): ActionOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return ActionOutcome.failure("需要 Android 7.1+")
        val packageName = exec.magic(action.string("package")).trim()
        val shortcutId = exec.magic(action.string("shortcut_id")).trim()
        return try {
            ctx.context.getSystemService(android.content.pm.LauncherApps::class.java)
                .startShortcut(packageName, shortcutId, null, null, android.os.Process.myUserHandle())
            ActionOutcome(true, "已启动快捷方式")
        } catch (e: Exception) {
            ActionOutcome.failure("启动失败：${e.message}（Android 只允许默认桌面或前台应用启动他人快捷方式）")
        }
    }

    /** 在隐藏的 WebView 里跑 JS：脚本里可读 vars.变量名 与 input，返回值经 JSON 解码后写入变量。 */
    private suspend fun javascript(action: Action, exec: ExecutionContext): ActionOutcome {
        val variables = (exec.global.names().associateWith { exec.global.get(it).orEmpty() } + exec.local.toMap())
            .mapValues { JsonPrimitive(it.value) }
        val script = "(function(){ var vars = ${JsonObject(variables)}; var input = ${JsonPrimitive(exec.magic(action.string("input")))}; return eval(${JsonPrimitive(action.string("script"))}); })()"
        val raw = withContext(Dispatchers.Main) {
            val webView = android.webkit.WebView(ctx.context.applicationContext)
            val deferred = CompletableDeferred<String?>()
            webView.evaluateJavascript(script) { value -> deferred.complete(value) }
            val value = withTimeoutOrNull(30_000) { deferred.await() }
            webView.destroy()
            value
        } ?: return ActionOutcome.failure("脚本执行超时")
        val result = runCatching { (Json.parseToJsonElement(raw) as? JsonPrimitive)?.content ?: raw }.getOrDefault(raw)
        exec.setVariable(action.string("scope", "local"), action.string("variable"), result.orEmpty())
        return ActionOutcome(true, result.orEmpty().take(80))
    }

    /** BeanShell 解释执行 Java 代码：`macro` 对象提供变量读写、MagicText、表达式与日志；结果写进变量。 */
    private suspend fun javaScript(action: Action, exec: ExecutionContext): ActionOutcome {
        val script = exec.magic(action.string("script"))
        val api = ScriptApi(exec) { ctx.engine.log(exec.macro, it) }
        val outcome: Any? = withContext(Dispatchers.IO) {
            try {
                BeanShellScript.eval(script, BeanShellScript.Host(api, ctx.context.applicationContext))
            } catch (e: bsh.EvalError) {
                e
            } catch (e: Exception) {
                e
            }
        }
        if (outcome is Throwable) {
            val detail = (outcome as? bsh.TargetError)?.target?.toString() ?: outcome.message
            return ActionOutcome.failure("脚本出错：${detail?.take(200) ?: outcome.javaClass.simpleName}")
        }
        val text = BeanShellScript.describe(outcome)
        val variable = action.string("variable")
        if (variable.isNotBlank()) exec.setVariable(action.string("scope", "local"), variable, text)
        return ActionOutcome(true, text.ifBlank { "执行完成" }.take(80))
    }

    private suspend fun shellScript(action: Action, exec: ExecutionContext): ActionOutcome {
        val result = Shell.runWithOutput(exec.magic(action.string("command")), asRoot = true)
            ?: return ActionOutcome.failure("没有 root（su）：Shell 命令需要 root 权限")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), result.second.trim())
        return if (result.first == 0) ActionOutcome(true, result.second.trim().take(80)) else ActionOutcome.failure("退出码 ${result.first}：${result.second.trim().take(120)}")
    }

    private fun localePlugin(action: Action, exec: ExecutionContext): ActionOutcome {
        val component = exec.magic(action.string("component")).trim()
        val target = ComponentName.unflattenFromString(component) ?: return ActionOutcome.failure("组件格式应为 包名/类名")
        val bundle = Bundle().apply {
            putString("com.twofortyfouram.locale.intent.extra.ACTIVITY", component)
            exec.magic(action.string("bundle")).lines().forEach { line ->
                val separator = line.indexOf('=')
                if (separator > 0) putString(line.substring(0, separator).trim(), line.substring(separator + 1).trim())
            }
        }
        val intent = Intent("com.twofortyfouram.locale.intent.action.FIRE_SETTING")
            .setPackage(target.packageName)
            .putExtra("com.twofortyfouram.locale.intent.extra.BUNDLE", bundle)
        ctx.context.sendBroadcast(intent)
        return ActionOutcome(true, "已通知插件 ${target.packageName}")
    }
}

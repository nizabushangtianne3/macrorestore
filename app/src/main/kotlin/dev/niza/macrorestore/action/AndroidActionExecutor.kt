package dev.niza.macrorestore.action

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.R
import dev.niza.macrorestore.common.ActionExecutor
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.common.ScheduleCalc
import dev.niza.macrorestore.common.SettingIO
import dev.niza.macrorestore.common.SettingKind
import dev.niza.macrorestore.common.SettingSpecs
import dev.niza.macrorestore.notification.Notifier
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * 普通动作在 Android 上的执行器。设备/媒体/通知这类老分支直接写在这里，宏控制、对话框、文件、网络、系统、界面自动化
 * 交给 [handlers] 里的处理器链（认领的返回结果，不认领返回 null）。每个分支自己检查权限、把失败原因说清楚（引擎会写进日志）；
 * 系统明确限制的（Android 10+ 普通 App 不能直接开关 WiFi、飞行模式要 WRITE_SECURE_SETTINGS）如实报告，不假装成功。
 */
class AndroidActionExecutor(private val context: Context, state: AndroidSystemState) : ActionExecutor {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var torchOn = false
    private var tts: TextToSpeech? = null
    private var ttsReady: CompletableDeferred<Unit>? = null
    private val actionContext = ActionContext(context, state)
    private val handlers = listOf(
        MacroControlActions(actionContext),
        DialogActions(actionContext),
        FileActions(actionContext),
        NetworkActions(actionContext),
        MediaActions(actionContext),
        SystemActions(actionContext),
        DeviceActions(actionContext),
        UiActions(actionContext),
        DataActions(actionContext),
        OverlayActions(actionContext),
        VisionActions(actionContext),
        SpeechActions(actionContext),
        AiActions(actionContext),
        MiscActions(actionContext),
        WearableActions(actionContext),
    )

    /** 引擎建好后由 AppGraph 注入：宏控制/日志类动作要回调引擎。 */
    fun attachEngine(engine: EngineConnector) {
        actionContext.engine = engine
    }

    override suspend fun execute(action: Action, exec: ExecutionContext): ActionOutcome = withContext(Dispatchers.Main.immediate) {
        try {
            when (action.typeId) {
                "toast" -> toast(exec.magic(action.string("message")), action.string("duration", "short"))
                "notification" -> notification(exec.magic(action.string("title", "MacroRestore")), exec.magic(action.string("text")), action.int("id", 1001), action.string("macro_id").takeIf { it.isNotBlank() })
                "vibrate" -> vibrate(action.int("duration", 500))
                "wait" -> {
                    delay(ScheduleCalc.waitMillis(action.int("duration", 1), action.string("unit", "seconds")))
                    ActionOutcome.OK
                }
                "set_wifi" -> setWifi(action.string("state", "on"))
                "set_bluetooth" -> setBluetooth(action.string("state", "on"))
                "set_airplane_mode" -> setAirplaneMode(action.string("state", "on"))
                "set_brightness" -> setBrightness(action.string("mode", "manual"), action.int("level", 128))
                "screen_on" -> screenOn()
                "screen_off" -> screenOff()
                "flashlight" -> flashlight(action.string("state", "on"))
                "ringer_mode" -> ringerMode(action.string("mode", "normal"))
                "copy_clipboard" -> copyClipboard(exec.magic(action.string("text")))
                "open_app" -> openApp(exec.magic(action.string("app")))
                "open_url" -> openUrl(exec.magic(action.string("url")))
                "send_sms" -> sendSms(exec.magic(action.string("number")), exec.magic(action.string("message")))
                "speak" -> speak(exec.magic(action.string("text")))
                "media_volume" -> mediaVolume(action.int("level", 80))
                "play_tone" -> playTone(action.string("tone", "beep"), action.int("duration", 800))
                "volume_up_down" -> volumeStep(action.string("stream", "media"), action.string("direction", "up") == "up", action.int("steps", 1))
                "keep_awake" -> keepAwake(action.int("minutes", 5))
                "force_rotation" -> forceRotation(action.string("mode", "auto"))
                "set_language" -> setLanguage(exec.magic(action.string("tag", "zh-CN")))
                "keyboard_picker" -> keyboardPicker()
                "expand_status_bar" -> expandStatusBar()
                "collapse_status_bar" -> collapseStatusBar()
                else -> if (settingSpecId(action.typeId) != null) {
                    executeSetting(action)
                } else {
                    handlers.firstNotNullOfOrNull { it.handle(action, exec) }
                        ?: ActionOutcome.failure("动作「${action.typeId}」尚未实现")
                }
            }
        } catch (e: SecurityException) {
            ActionOutcome.failure("权限不足：${e.message}")
        } catch (e: Exception) {
            ActionOutcome.failure(e.message ?: e::class.java.simpleName)
        }
    }

    /**
     * 只认 SettingSpecs 里真实存在的 `set_<id>`（设置亮度/自动旋转/省电模式这类由设置项生成的动作）。
     * 不能按 `set_` 前缀一刀切：`set_alarm_clock`、`set_immersive_mode`、`set_wallpaper`、`set_macro_enabled` 等
     * 19 个动作各有专门处理器，前缀分支会抢在处理器链前面把它们判成「未知设置」（模拟器扫测抓到的真实缺陷，单元测试直调处理器测不出）。
     */
    private fun settingSpecId(typeId: String): String? =
        typeId.takeIf { it.startsWith("set_") }?.removePrefix("set_")?.let { SettingSpecs.byId(it)?.id }

    /** 由 SettingSpecs 生成的设置动作：typeId = set_<id>；开关类支持 开/关/切换。 */
    private suspend fun executeSetting(action: Action): ActionOutcome {
        val spec = SettingSpecs.byId(action.typeId.removePrefix("set_")) ?: return ActionOutcome.failure("未知设置：${action.typeId}")
        val value = when (spec.kind) {
            SettingKind.Toggle -> {
                val mode = action.string("state", "on")
                if (mode == "toggle") {
                    if (SettingIO.read(context, spec.id) == "on") "off" else "on"
                } else {
                    mode
                }
            }
            SettingKind.Multi -> action.string("value", spec.values.first().id)
            SettingKind.Number -> action.string("level", "50")
        }
        val error = SettingIO.write(context, spec.id, value)
        return if (error == null) ActionOutcome.OK else ActionOutcome.failure(error)
    }

    private fun volumeStep(streamId: String, up: Boolean, steps: Int): ActionOutcome {
        val stream = when (streamId) {
            "ring" -> AudioManager.STREAM_RING
            "notification" -> AudioManager.STREAM_NOTIFICATION
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        val max = audio.getStreamMaxVolume(stream)
        val target = (audio.getStreamVolume(stream) + if (up) steps else -steps).coerceIn(0, max)
        audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        return ActionOutcome.OK
    }

    private fun keepAwake(minutes: Int): ActionOutcome {
        if (minutes <= 0) return ActionOutcome.OK
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "macrorestore:keep_awake")
        wakeLock.acquire(minutes.coerceAtMost(360) * 60_000L)
        return ActionOutcome.OK
    }

    private fun forceRotation(mode: String): ActionOutcome {
        if (!Settings.System.canWrite(context)) return ActionOutcome.failure("缺少「修改系统设置」权限")
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (mode == "auto") 1 else 0)
        if (mode != "auto") Settings.System.putInt(resolver, Settings.System.USER_ROTATION, if (mode == "portrait") 0 else 1)
        return ActionOutcome.OK
    }

    private fun setLanguage(tag: String): ActionOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return ActionOutcome.failure("切换应用语言需要 Android 13+")
        val locale = runCatching { java.util.Locale.forLanguageTag(tag) }.getOrNull() ?: return ActionOutcome.failure("语言标签无效：$tag")
        context.getSystemService(android.app.LocaleManager::class.java).applicationLocales = android.os.LocaleList.forLanguageTags(locale.toLanguageTag())
        return ActionOutcome.OK
    }

    private fun keyboardPicker(): ActionOutcome {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.showInputMethodPicker()
        return ActionOutcome.OK
    }

    private fun expandStatusBar(): ActionOutcome {
        // 首选隐藏的 StatusBarManager（只要普通的 EXPAND_STATUS_BAR 权限，不需要无障碍）；没有就退回无障碍全局动作
        statusBar("expandNotificationsPanel")?.let { return it }
        val service = AccessibilityMonitor.instance ?: return ActionOutcome.failure("需要启用无障碍服务「${context.getString(R.string.accessibility_label)}」")
        return if (service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)) ActionOutcome.OK else ActionOutcome.failure("系统拒绝了展开通知栏")
    }

    private suspend fun collapseStatusBar(): ActionOutcome {
        // 反射 collapsePanels 在 targetSdk 高的设备上被隐藏 API 策略拒绝（模拟器 logcat：reflection, denied），所以先走 shell，再走无障碍
        statusBar("collapsePanels")?.let { return it }
        if (Shell.run("cmd statusbar collapse", asRoot = true) == true) return ActionOutcome.OK
        // 通知栏/快捷设置展开时焦点窗口属于 SystemUI，这时按「返回」就是收起；不是 SystemUI 焦点时不能乱按
        val service = AccessibilityMonitor.instance
        if (service != null && service.rootInActiveWindow?.packageName?.toString() == "com.android.systemui" &&
            service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        ) return ActionOutcome(true, "已收起通知栏（无障碍·返回）")
        return try {
            // Android 12+ 对 targetSdk≥31 的应用不再投递这个广播，所以只是兜底
            context.sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ActionOutcome(true, "已请求收起通知栏（系统可能忽略；建议 root/Shizuku 或启用无障碍服务）")
        } catch (e: SecurityException) {
            ActionOutcome.failure("系统限制：收起通知栏需要无障碍服务或 EXPAND_STATUS_BAR 权限")
        }
    }

    /** 反射调 android.app.StatusBarManager 的隐藏方法（expandNotificationsPanel / collapsePanels），需要 EXPAND_STATUS_BAR（普通权限，清单已声明）。调用不了返回 null。 */
    private fun statusBar(method: String): ActionOutcome? = runCatching {
        val manager = context.getSystemService("statusbar") ?: return null
        val result = manager.javaClass.getMethod(method).invoke(manager)
        if (result is Boolean && !result) return null
        ActionOutcome.OK
    }.getOrElse { null }

    private fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(text: String, duration: String): ActionOutcome {
        Toast.makeText(context, text, if (duration == "long") Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        return ActionOutcome.OK
    }

    private fun notification(title: String, text: String, id: Int, macroId: String?): ActionOutcome {
        return if (Notifier.post(context, title, text, id, macroId)) ActionOutcome.OK else ActionOutcome.failure("通知权限未开启")
    }

    private fun vibrate(durationMs: Int): ActionOutcome {
        if (!has(Manifest.permission.VIBRATE)) return ActionOutcome.failure("缺少振动权限")
        val vibrator = context.getSystemService(Vibrator::class.java)
        vibrator.vibrate(VibrationEffect.createOneShot(durationMs.toLong().coerceIn(1, 60_000), VibrationEffect.DEFAULT_AMPLITUDE))
        return ActionOutcome.OK
    }

    @Suppress("DEPRECATION")
    private fun setWifi(mode: String): ActionOutcome {
        val target = when (mode) {
            "on" -> true
            "off" -> false
            else -> !wifi.isWifiEnabled
        }
        val changed = wifi.setWifiEnabled(target)
        return if (changed) {
            ActionOutcome.OK
        } else {
            ActionOutcome.failure("系统限制：Android 10+ 普通应用不能直接开关 WiFi（需 ADB/Shizuku 授权后由系统设置完成）")
        }
    }

    @Suppress("DEPRECATION")
    private fun setBluetooth(mode: String): ActionOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
            return ActionOutcome.failure("缺少「附近设备」权限")
        }
        val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter() ?: return ActionOutcome.failure("设备没有蓝牙")
        val target = when (mode) {
            "on" -> true
            "off" -> false
            else -> !adapter.isEnabled
        }
        val accepted = if (target) adapter.enable() else adapter.disable()
        return if (accepted) ActionOutcome.OK else ActionOutcome.failure("蓝牙切换请求被系统拒绝")
    }

    private fun setAirplaneMode(mode: String): ActionOutcome {
        val current = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        val target = when (mode) {
            "on" -> true
            "off" -> false
            else -> !current
        }
        return try {
            Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, if (target) 1 else 0)
            ActionOutcome.OK
        } catch (e: SecurityException) {
            ActionOutcome.failure("需要 ADB 授权 WRITE_SECURE_SETTINGS：adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
        }
    }

    private fun setBrightness(mode: String, level: Int): ActionOutcome {
        if (!Settings.System.canWrite(context)) return ActionOutcome.failure("缺少「修改系统设置」权限")
        val resolver = context.contentResolver
        if (mode == "auto") {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        } else {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level.coerceIn(0, 255))
        }
        return ActionOutcome.OK
    }

    private fun screenOn(): ActionOutcome {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "macrorestore:screen_on")
        wakeLock.acquire(5_000L)
        return ActionOutcome.OK
    }

    private fun screenOff(): ActionOutcome {
        val service = AccessibilityMonitor.instance
            ?: return ActionOutcome.failure("需要启用无障碍服务「${context.getString(R.string.accessibility_label)}」")
        return if (service.lockScreen()) ActionOutcome.OK else ActionOutcome.failure("系统拒绝了锁屏操作")
    }

    private fun flashlight(mode: String): ActionOutcome {
        if (!has(Manifest.permission.CAMERA)) return ActionOutcome.failure("缺少相机权限（手电筒需要）")
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val target = when (mode) {
            "on" -> true
            "off" -> false
            else -> !torchOn
        }
        val cameraId = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ActionOutcome.failure("设备没有闪光灯")
        manager.setTorchMode(cameraId, target)
        torchOn = target
        return ActionOutcome.OK
    }

    private fun ringerMode(mode: String): ActionOutcome {
        val target = when (mode) {
            "silent" -> AudioManager.RINGER_MODE_SILENT
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return try {
            audio.ringerMode = target
            ActionOutcome.OK
        } catch (e: SecurityException) {
            ActionOutcome.failure("切换到静音/振动需要授予「勿扰」权限")
        }
    }

    private fun copyClipboard(text: String): ActionOutcome {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("macro", text))
        return ActionOutcome.OK
    }

    private fun canStartActivityFromBackground(): Boolean =
        Settings.canDrawOverlays(context) || AccessibilityMonitor.lastForegroundPackage == context.packageName

    private fun openApp(packageName: String): ActionOutcome {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return ActionOutcome.failure("应用未安装：$packageName")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (canStartActivityFromBackground()) {
            context.startActivity(intent)
            ActionOutcome.OK
        } else {
            // Android 10+ 后台启动会被系统静默拦截；照常发起，但把前提说清楚。
            runCatching { context.startActivity(intent) }
            ActionOutcome(true, "已尝试打开；后台打开需要授予「显示在其他应用上层」权限")
        }
    }

    private fun openUrl(url: String): ActionOutcome {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return ActionOutcome.failure("没有应用能打开：$url")
        return if (canStartActivityFromBackground()) {
            context.startActivity(intent)
            ActionOutcome.OK
        } else {
            runCatching { context.startActivity(intent) }
            ActionOutcome(true, "已尝试打开；后台打开需要授予「显示在其他应用上层」权限")
        }
    }

    private fun sendSms(number: String, message: String): ActionOutcome {
        if (!has(Manifest.permission.SEND_SMS)) return ActionOutcome.failure("缺少发送短信权限")
        if (number.isBlank()) return ActionOutcome.failure("号码为空")
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        val parts = manager.divideMessage(message)
        manager.sendMultipartTextMessage(number.trim(), null, parts, null, null)
        return ActionOutcome.OK
    }

    private suspend fun speak(text: String): ActionOutcome {
        val ready = ttsReady ?: CompletableDeferred<Unit>().also { ttsReady = it }
        val engine = tts ?: TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) ready.complete(Unit) else ready.completeExceptionally(IllegalStateException("语音引擎初始化失败"))
        }.also { tts = it }
        withTimeoutOrNull(4_000) { ready.await() } ?: return ActionOutcome.failure("语音引擎初始化超时")
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                dev.niza.macrorestore.common.SpeechState.speaking = true
            }

            override fun onDone(utteranceId: String?) {
                dev.niza.macrorestore.common.SpeechState.speaking = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                dev.niza.macrorestore.common.SpeechState.speaking = false
            }
        })
        val result = engine.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
        return if (result == TextToSpeech.SUCCESS) ActionOutcome.OK else ActionOutcome.failure("语音播放失败（错误码 $result）")
    }

    private fun mediaVolume(percent: Int): ActionOutcome {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, max * percent.coerceIn(0, 100) / 100, 0)
        return ActionOutcome.OK
    }

    private fun playTone(tone: String, durationMs: Int): ActionOutcome {
        val toneType = when (tone) {
            "beep2" -> ToneGenerator.TONE_PROP_BEEP2
            "ack" -> ToneGenerator.TONE_PROP_ACK
            "nack" -> ToneGenerator.TONE_PROP_NACK
            "ringtone" -> ToneGenerator.TONE_SUP_RINGTONE
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
        generator.startTone(toneType, durationMs.coerceIn(100, 10_000))
        mainHandler.postDelayed({ generator.release() }, durationMs + 200L)
        return ActionOutcome.OK
    }
}

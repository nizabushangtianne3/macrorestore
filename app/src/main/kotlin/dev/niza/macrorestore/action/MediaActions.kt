package dev.niza.macrorestore.action

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.provider.AlarmClock
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.content.FileProvider
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.ui.MediatorBus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** 媒体类动作：拍照（经中转 Activity 等相机返回）、录音（MediaRecorder）、媒体按键、报时、系统闹钟。 */
class MediaActions(private val ctx: ActionContext) : ActionHandler {
    private var recorder: MediaRecorder? = null
    private val tts by lazy { TtsSpeaker(ctx.context) }

    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "take_photo" -> takePhoto(action, exec)
            "record_audio" -> recordAudio(action, exec)
            "control_media" -> controlMedia(action)
            "say_time" -> sayTime(exec)
            "set_alarm_clock" -> setAlarm(action, exec)
            else -> null
        }

    private suspend fun takePhoto(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.CAMERA)) return ActionOutcome.failure("缺少相机权限")
        val directory = File(baseDirectory(), "Pictures").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(directory, "photo_$stamp.jpg")
        val uri = FileProvider.getUriForFile(ctx.context, "${ctx.context.packageName}.fileprovider", file)
        val capture = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        capture.clipData = ClipData.newRawUri("photo", uri)
        if (capture.resolveActivity(ctx.context.packageManager) == null) return ActionOutcome.failure("没有相机应用")
        val code = MediatorBus.launch(ctx.context, capture)?.code
            ?: return ActionOutcome.failure("无法启动相机：后台启动界面需要「显示在其他应用上层」权限")
        if (code != Activity.RESULT_OK) {
            file.delete()
            return ActionOutcome.failure("拍照被取消")
        }
        if (!file.isFile || file.length() == 0L) return ActionOutcome.failure("相机没有写回照片")
        ctx.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST_PHOTO, file.absolutePath).apply()
        exec.setVariable(action.string("scope", "local"), action.string("variable", "photo_path"), file.absolutePath)
        return ActionOutcome(true, file.absolutePath)
    }

    private fun recordAudio(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.RECORD_AUDIO)) return ActionOutcome.failure("缺少录音权限")
        if (action.string("operation", "start") == "stop") {
            val active = recorder ?: return ActionOutcome.failure("当前没有进行中的录音")
            recorder = null
            return try {
                active.stop()
                ActionOutcome.OK
            } catch (e: RuntimeException) {
                ActionOutcome.failure("录音停止失败：${e.message}")
            } finally {
                active.release()
            }
        }
        if (recorder != null) return ActionOutcome.failure("已经在录音中，先执行「停止」")
        val path = FileActions.resolve(ctx, exec.magic(action.string("path", "recordings/rec.m4a")))
            ?: return ActionOutcome.failure("路径不合法")
        val next = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) MediaRecorder(ctx.context) else MediaRecorder()
        return try {
            path.parentFile?.mkdirs()
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioEncodingBitRate(128_000)
            next.setAudioSamplingRate(44_100)
            next.setOutputFile(path.absolutePath)
            next.prepare()
            next.start()
            recorder = next
            ActionOutcome(true, "录音中：${path.absolutePath}")
        } catch (e: Exception) {
            next.release()
            ActionOutcome.failure("录音启动失败：${e.message}（应用在后台时系统可能限制麦克风）")
        }
    }

    private fun controlMedia(action: Action): ActionOutcome {
        val keyCode = when (action.string("operation", "play_pause")) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        ctx.audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        ctx.audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ActionOutcome.OK
    }

    private suspend fun sayTime(exec: ExecutionContext): ActionOutcome {
        val now = exec.now()
        return tts.speak("现在是 ${now.hour} 点 ${now.minute} 分")
    }

    private fun setAlarm(action: Action, exec: ExecutionContext): ActionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, action.int("hour", 7).coerceIn(0, 23))
            .putExtra(AlarmClock.EXTRA_MINUTES, action.int("minute", 0).coerceIn(0, 59))
            .putExtra(AlarmClock.EXTRA_MESSAGE, exec.magic(action.string("message")))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, action.string("skip_ui", "false") == "true")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(ctx.context.packageManager) == null) return ActionOutcome.failure("没有时钟应用")
        return try {
            ctx.context.startActivity(intent)
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("设置闹钟失败：${e.message}")
        }
    }

    private fun baseDirectory(): File = ctx.context.getExternalFilesDir(null) ?: ctx.context.filesDir

    companion object {
        private const val PREFS = "media"
        private const val KEY_LAST_PHOTO = "last_photo"

        /** 最近一次「拍照」动作保存的文件（不存在返回 null）。 */
        fun lastPhoto(context: Context): File? =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_PHOTO, null)?.let { File(it) }?.takeIf { it.isFile }
    }
}

/** 共用的语音播报：首次使用初始化引擎，4 秒内没就绪就报超时而不是永远等。 */
private class TtsSpeaker(private val context: Context) {
    private var engine: TextToSpeech? = null
    private var ready: CompletableDeferred<Unit>? = null

    suspend fun speak(text: String): ActionOutcome {
        val gate = ready ?: CompletableDeferred<Unit>().also { ready = it }
        val tts = engine ?: TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) gate.complete(Unit) else gate.completeExceptionally(IllegalStateException("语音引擎初始化失败"))
        }.also { engine = it }
        withTimeoutOrNull(4_000) { gate.await() } ?: return ActionOutcome.failure("语音引擎初始化超时")
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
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
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        return if (result == TextToSpeech.SUCCESS) ActionOutcome.OK else ActionOutcome.failure("语音播放失败（错误码 $result）")
    }
}

package dev.niza.macrorestore.action

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 语音类动作：系统语音识别（需要录音权限；应用在后台时 Android 12+ 可能拒绝，如实报错）。 */
class SpeechActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "voice_input" -> voiceInput(action, exec)
            "voice_search" -> voiceSearch(exec)
            else -> null
        }

    private suspend fun recognize(timeoutMs: Long): String? = withContext(Dispatchers.Main) {
        if (!ctx.has(Manifest.permission.RECORD_AUDIO)) return@withContext null
        if (!SpeechRecognizer.isRecognitionAvailable(ctx.context)) return@withContext null
        val recognizer = SpeechRecognizer.createSpeechRecognizer(ctx.context)
        val deferred = CompletableDeferred<String?>()
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) {
                deferred.complete(results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            }

            override fun onError(error: Int) {
                deferred.complete(null)
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1),
        )
        try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            recognizer.destroy()
        }
    }

    private suspend fun voiceInput(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.RECORD_AUDIO)) return ActionOutcome.failure("缺少录音权限")
        val text = recognize(action.int("timeout", 30).coerceIn(5, 300) * 1000L)
            ?: return ActionOutcome.failure("没有识别到语音（设备没有语音服务、应用在后台被系统拒绝，或超时）")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), text)
        return ActionOutcome(true, text.take(80))
    }

    private suspend fun voiceSearch(exec: ExecutionContext): ActionOutcome {
        val text = recognize(30_000L) ?: return ActionOutcome.failure("没有识别到语音")
        return try {
            ctx.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${java.net.URLEncoder.encode(text, "UTF-8")}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ActionOutcome(true, "搜索「$text」")
        } catch (e: Exception) {
            ActionOutcome.failure("没有应用能搜索：${e.message}")
        }
    }
}

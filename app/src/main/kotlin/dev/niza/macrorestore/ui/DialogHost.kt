package dev.niza.macrorestore.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.ui.theme.MacroRestoreTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 一次对话框请求。[timeoutMs] 为 0 表示不自动关闭；[timeoutValue] 是用户没操作时的结果
 * （消息=null、选择/输入=空串、确认=false），变量按它写入，宏照常往下走。
 */
sealed class DialogRequest(val title: String, val timeoutMs: Long) {
    abstract val timeoutValue: String?

    class Message(title: String, val text: String, timeoutMs: Long) : DialogRequest(title, timeoutMs) {
        override val timeoutValue: String? get() = null
    }

    class Choice(title: String, val options: List<String>, timeoutMs: Long) : DialogRequest(title, timeoutMs) {
        override val timeoutValue: String? get() = ""
    }

    class Input(title: String, val hint: String, val numberOnly: Boolean, timeoutMs: Long) : DialogRequest(title, timeoutMs) {
        override val timeoutValue: String? get() = ""
    }

    class Confirm(title: String, val text: String, timeoutMs: Long) : DialogRequest(title, timeoutMs) {
        override val timeoutValue: String? get() = "false"
    }

    var id: Int = 0
}

sealed class DialogResult {
    /** 用户的选择；null 表示超时或被取消。 */
    data class Value(val value: String?) : DialogResult()

    /** 系统不允许后台弹窗：需要「显示在其他应用上层」权限，或应用不在前台。 */
    data object Refused : DialogResult()
}

/**
 * 对话框总线：动作（引擎协程）把请求放进表里，启动透明的 [DialogHostActivity]，挂起等结果；
 * 宿主 Activity 按请求 id 取请求渲染，按钮/超时/销毁都经 [complete] 回传。
 */
object DialogBus {
    private val pending = ConcurrentHashMap<Int, DialogRequest>()
    private val results = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val attached = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val nextId = AtomicInteger()

    /** 有悬浮窗权限，或应用自己就在前台，才允许由后台启动对话框。 */
    fun canShow(context: Context): Boolean =
        Settings.canDrawOverlays(context) || AccessibilityMonitor.lastForegroundPackage == context.packageName

    fun peek(id: Int): DialogRequest? = pending[id]

    suspend fun show(context: Context, request: DialogRequest): DialogResult = withContext(Dispatchers.Main) {
        val id = nextId.incrementAndGet()
        request.id = id
        val result = CompletableDeferred<String?>()
        val shown = CompletableDeferred<Boolean>()
        pending[id] = request
        results[id] = result
        attached[id] = shown
        try {
            context.startActivity(
                Intent(context, DialogHostActivity::class.java)
                    .putExtra(DialogHostActivity.EXTRA_REQUEST_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        } catch (e: Exception) {
            cleanup(id)
            return@withContext DialogResult.Refused
        }
        // Android 10+ 后台启动 Activity 可能被静默拦截：3 秒内宿主没接住就按失败处理，不让宏挂到超时。
        if (withTimeoutOrNull(3_000) { shown.await() } != true) {
            cleanup(id)
            return@withContext DialogResult.Refused
        }
        val value = if (request.timeoutMs > 0) withTimeoutOrNull(request.timeoutMs + 5_000) { result.await() } else result.await()
        DialogResult.Value(value)
    }

    fun attached(id: Int) {
        attached.remove(id)?.complete(true)
    }

    fun complete(id: Int, value: String?) {
        pending.remove(id)
        results.remove(id)?.complete(value)
    }

    private fun cleanup(id: Int) {
        pending.remove(id)
        results.remove(id)
        attached.remove(id)
    }
}

/** 透明的对话框宿主：自己没有可见界面，只承载 Compose 对话框；关闭或销毁时把结果交还总线。 */
class DialogHostActivity : ComponentActivity() {
    private var requestId = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(EXTRA_REQUEST_ID, -1) ?: -1
        val request = DialogBus.peek(id)
        if (request == null) {
            finish()
            return
        }
        requestId = id
        DialogBus.attached(id)
        setContent {
            MacroRestoreTheme {
                DialogHostContent(request) { value ->
                    DialogBus.complete(id, value)
                    finish()
                }
            }
        }
    }

    override fun onDestroy() {
        DialogBus.complete(requestId, DialogBus.peek(requestId)?.timeoutValue)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_REQUEST_ID = "request_id"
    }
}

@Composable
private fun DialogHostContent(request: DialogRequest, onDone: (String?) -> Unit) {
    LaunchedEffect(request.id) {
        if (request.timeoutMs > 0) {
            delay(request.timeoutMs)
            onDone(request.timeoutValue)
        }
    }
    when (request) {
        is DialogRequest.Message -> AlertDialog(
            onDismissRequest = { onDone(null) },
            title = { Text(request.title) },
            text = { Text(request.text) },
            confirmButton = { TextButton(onClick = { onDone("true") }) { Text("确定") } },
        )

        is DialogRequest.Confirm -> AlertDialog(
            onDismissRequest = { onDone("false") },
            title = { Text(request.title) },
            text = { Text(request.text) },
            confirmButton = { TextButton(onClick = { onDone("true") }) { Text("确认") } },
            dismissButton = { TextButton(onClick = { onDone("false") }) { Text("取消") } },
        )

        is DialogRequest.Choice -> AlertDialog(
            onDismissRequest = { onDone("") },
            title = { Text(request.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    request.options.forEach { option ->
                        TextButton(onClick = { onDone(option) }, modifier = Modifier.fillMaxWidth()) { Text(option) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { onDone("") }) { Text("取消") } },
        )

        is DialogRequest.Input -> {
            var value by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { onDone("") },
                title = { Text(request.title) },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(request.hint.ifBlank { "请输入" }) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (request.numberOnly) KeyboardType.Number else KeyboardType.Text),
                    )
                },
                confirmButton = { TextButton(onClick = { onDone(value) }) { Text("确定") } },
                dismissButton = { TextButton(onClick = { onDone("") }) { Text("取消") } },
            )
        }
    }
}

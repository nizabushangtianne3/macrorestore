package dev.niza.macrorestore.ui

import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 生物识别总线：动作发起请求，透明宿主 Activity 调系统 BiometricPrompt，结果经 CompletableDeferred 回传。 */
object BiometricBus {
    private val results = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val attached = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val nextId = AtomicInteger()

    /** 返回 null 表示设备不支持、用户取消或超时。 */
    suspend fun authenticate(context: Context, title: String, timeoutMs: Long): Boolean? = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext null
        val id = nextId.incrementAndGet()
        val result = CompletableDeferred<Boolean>()
        val shown = CompletableDeferred<Boolean>()
        results[id] = result
        attached[id] = shown
        try {
            context.startActivity(
                Intent(context, BiometricHostActivity::class.java)
                    .putExtra(BiometricHostActivity.EXTRA_ID, id)
                    .putExtra(BiometricHostActivity.EXTRA_TITLE, title)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        } catch (e: Exception) {
            cleanup(id)
            return@withContext null
        }
        if (withTimeoutOrNull(3_000) { shown.await() } != true) {
            cleanup(id)
            return@withContext null
        }
        withTimeoutOrNull(timeoutMs) { result.await() }
    }

    fun attached(id: Int) {
        attached.remove(id)?.complete(true)
    }

    fun complete(id: Int, value: Boolean) {
        results.remove(id)?.complete(value)
    }

    private fun cleanup(id: Int) {
        results.remove(id)
        attached.remove(id)
    }
}

/** 透明宿主：只负责调起系统 BiometricPrompt（Android 9+），拿到结果立刻关闭。 */
class BiometricHostActivity : ComponentActivity() {
    private var requestId = -1
    private val signal = CancellationSignal()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(EXTRA_ID, -1) ?: -1
        requestId = id
        BiometricBus.attached(id)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            BiometricBus.complete(id, false)
            finish()
            return
        }
        val prompt = BiometricPrompt.Builder(this)
            .setTitle(intent?.getStringExtra(EXTRA_TITLE) ?: "确认是你本人")
            .setNegativeButton("取消", ContextCompat.getMainExecutor(this)) { _, _ ->
                BiometricBus.complete(id, false)
                finish()
            }
            .build()
        try {
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        BiometricBus.complete(id, true)
                        finish()
                    }

                    override fun onAuthenticationFailed() = Unit

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        BiometricBus.complete(id, false)
                        finish()
                    }
                }
            // SDK 把 CryptoObject 标成非空，但系统允许不传：用公开 API 的反射形式传 null
            BiometricPrompt::class.java
                .getMethod("authenticate", BiometricPrompt.CryptoObject::class.java, CancellationSignal::class.java, java.util.concurrent.Executor::class.java, BiometricPrompt.AuthenticationCallback::class.java)
                .invoke(prompt, null, signal, ContextCompat.getMainExecutor(this), callback)
        } catch (e: Exception) {
            BiometricBus.complete(id, false)
            finish()
        }
    }

    override fun onDestroy() {
        signal.cancel()
        BiometricBus.complete(requestId, false)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "biometric_id"
        const val EXTRA_TITLE = "biometric_title"
    }
}

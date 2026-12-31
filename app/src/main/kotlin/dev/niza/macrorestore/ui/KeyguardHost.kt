package dev.niza.macrorestore.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 「PIN 解锁」：只能请求系统解除锁屏（无凭据或允许时才成功），不会输入 PIN。 */
object KeyguardBus {
    private val results = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val nextId = AtomicInteger()

    suspend fun requestDismiss(context: Context, timeoutMs: Long): Boolean? = withContext(Dispatchers.Main) {
        val id = nextId.incrementAndGet()
        val deferred = CompletableDeferred<Boolean>()
        results[id] = deferred
        try {
            context.startActivity(Intent(context, KeyguardHostActivity::class.java).putExtra(KeyguardHostActivity.EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            results.remove(id)
            return@withContext null
        }
        withTimeoutOrNull(timeoutMs) { deferred.await() }
    }

    fun complete(id: Int, value: Boolean) {
        results.remove(id)?.complete(value)
    }
}

class KeyguardHostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(EXTRA_ID, -1) ?: -1
        val manager = getSystemService(KeyguardManager::class.java)
        if (!manager.isKeyguardLocked || !manager.isDeviceLocked) {
            KeyguardBus.complete(id, true)
            finish()
            return
        }
        manager.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                KeyguardBus.complete(id, true)
                finish()
            }

            override fun onDismissError() {
                KeyguardBus.complete(id, false)
                finish()
            }

            override fun onDismissCancelled() {
                KeyguardBus.complete(id, false)
                finish()
            }
        })
    }

    companion object {
        const val EXTRA_ID = "keyguard_id"
    }
}

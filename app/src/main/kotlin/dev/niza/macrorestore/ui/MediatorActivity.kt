package dev.niza.macrorestore.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 替宏去启动一个需要结果的第三方界面（相机拍照等）：动作把 Intent 交给这里，挂起等待对方返回的结果码。
 * 由后台启动被系统拦截时返回 null，不会一直挂着。
 */
object MediatorBus {
    private val intents = ConcurrentHashMap<Int, Intent>()
    private val results = ConcurrentHashMap<Int, CompletableDeferred<Result>>()
    private val attached = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val nextId = AtomicInteger()

    class Result(val code: Int, val data: Intent?)

    suspend fun launch(context: Context, intent: Intent, timeoutMs: Long = 180_000): Result? = withContext(Dispatchers.Main) {
        val id = nextId.incrementAndGet()
        val result = CompletableDeferred<Result>()
        val shown = CompletableDeferred<Boolean>()
        intents[id] = intent
        results[id] = result
        attached[id] = shown
        try {
            context.startActivity(
                Intent(context, MediatorActivity::class.java)
                    .putExtra(MediatorActivity.EXTRA_ID, id)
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

    fun take(id: Int): Intent? = intents[id]

    fun attached(id: Int) {
        attached.remove(id)?.complete(true)
    }

    fun complete(id: Int, resultCode: Int, data: Intent? = null) {
        intents.remove(id)
        results.remove(id)?.complete(Result(resultCode, data))
    }

    private fun cleanup(id: Int) {
        intents.remove(id)
        results.remove(id)
        attached.remove(id)
    }
}

/** 透明的中转 Activity：收到 Intent 就转出去，拿到结果码立刻交还总线并关闭。 */
class MediatorActivity : ComponentActivity() {
    private var requestId = -1

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        MediatorBus.complete(requestId, result.resultCode, result.data)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(EXTRA_ID, -1) ?: -1
        val target = MediatorBus.take(id)
        if (target == null) {
            finish()
            return
        }
        requestId = id
        MediatorBus.attached(id)
        try {
            launcher.launch(target)
        } catch (e: Exception) {
            MediatorBus.complete(id, Activity.RESULT_CANCELED)
            finish()
        }
    }

    override fun onDestroy() {
        MediatorBus.complete(requestId, Activity.RESULT_CANCELED)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "mediator_id"
    }
}

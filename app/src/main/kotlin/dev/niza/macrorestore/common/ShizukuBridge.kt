package dev.niza.macrorestore.common

import android.content.Context
import android.os.Handler
import android.os.Looper
import dev.niza.macrorestore.triggers.TriggerContextInfo
import rikka.shizuku.Shizuku

/**
 * Shizuku 桥：只在 Shizuku 已安装且授权时才有意义。提供「是否可用」给约束，绑定/断开时派发 shizuku_state 事件。
 * 权限请求走 Shizuku.requestPermission（系统弹窗），由 MainActivity 在启动时发起。
 */
object ShizukuBridge {
    private var started = false
    private var available = false

    fun isAvailable(): Boolean = available && runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun permissionGranted(): Boolean = runCatching { Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun shouldAsk(): Boolean = runCatching { Shizuku.isPreV11() || Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun requestPermission(code: Int) {
        runCatching { Shizuku.requestPermission(code) }
    }

    fun start(context: Context, dispatch: (TriggerContextInfo) -> Unit) {
        if (started) return
        started = true
        val handler = Handler(Looper.getMainLooper())
        val received = Shizuku.OnBinderReceivedListener {
            handler.post {
                available = true
                dispatch(TriggerContextInfo("shizuku_state", variables = mapOf("available" to "true")))
            }
        }
        val dead = Shizuku.OnBinderDeadListener {
            handler.post {
                available = false
                dispatch(TriggerContextInfo("shizuku_state", variables = mapOf("available" to "false")))
            }
        }
        runCatching {
            Shizuku.addBinderReceivedListener(received)
            Shizuku.addBinderDeadListener(dead)
            available = Shizuku.pingBinder()
        }
    }
}

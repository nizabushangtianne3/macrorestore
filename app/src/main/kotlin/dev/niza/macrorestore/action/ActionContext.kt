package dev.niza.macrorestore.action

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.triggers.AccessibilityMonitor

/** 各动作处理器共用的环境：上下文、音频、主线程 Handler、引擎桥。 */
class ActionContext(val context: Context, val state: AndroidSystemState) {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val mainHandler = Handler(Looper.getMainLooper())

    lateinit var engine: EngineConnector

    fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun canDrawOverlays() = android.provider.Settings.canDrawOverlays(context)

    /** Android 10+ 后台应用不能随意启动界面；有悬浮窗权限或应用自己在前台时才放行。 */
    fun canStartActivityFromBackground(): Boolean = canDrawOverlays() || AccessibilityMonitor.lastForegroundPackage == context.packageName
}

/** 一组动作处理器：认领的 typeId 返回结果，不认领返回 null 交给下一个。 */
interface ActionHandler {
    suspend fun handle(action: dev.niza.macrorestore.action.Action, exec: dev.niza.macrorestore.macro.ExecutionContext): dev.niza.macrorestore.common.ActionOutcome?
}

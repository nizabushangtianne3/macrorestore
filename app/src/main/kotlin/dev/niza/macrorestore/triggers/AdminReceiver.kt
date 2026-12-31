package dev.niza.macrorestore.triggers

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import dev.niza.macrorestore.AppGraph

/**
 * 设备管理器接收器（用户需在系统设置里主动启用）：解锁失败 → failed_login 触发器；
 * 「禁用相机」动作经 DevicePolicyManager.setCameraDisabled 真正生效。
 */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        AppGraph.graph(context).dispatch(TriggerContextInfo("failed_login"))
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        AppGraph.graph(context).dispatch(TriggerContextInfo("device_admin_state", variables = mapOf("enabled" to "true")))
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        AppGraph.graph(context).dispatch(TriggerContextInfo("device_admin_state", variables = mapOf("enabled" to "false")))
    }
}

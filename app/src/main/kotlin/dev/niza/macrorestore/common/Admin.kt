package dev.niza.macrorestore.common

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import dev.niza.macrorestore.triggers.AdminReceiver

/** 设备管理器小工具：是否已启用、启动系统的激活页、禁用/启用相机。 */
object Admin {
    fun isActive(context: Context): Boolean {
        val manager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return manager.isAdminActive(ComponentName(context, AdminReceiver::class.java))
    }

    fun requestActivate(context: Context) {
        val intent = android.content.Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(context, AdminReceiver::class.java))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "启用后才能在解锁失败时触发宏、以及真正禁用相机")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** 返回 null 表示成功；否则是失败原因。 */
    fun setCameraDisabled(context: Context, disabled: Boolean): String? {
        if (!isActive(context)) return "需要先启用本应用的设备管理器（系统设置 → 安全 → 设备管理应用）"
        val manager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return try {
            manager.setCameraDisabled(ComponentName(context, AdminReceiver::class.java), disabled)
            null
        } catch (e: Exception) {
            e.message ?: e::class.java.simpleName
        }
    }
}

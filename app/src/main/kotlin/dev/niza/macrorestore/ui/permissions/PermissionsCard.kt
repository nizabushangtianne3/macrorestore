package dev.niza.macrorestore.ui.permissions

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.niza.macrorestore.R

private data class PermissionItem(val title: String, val detail: String, val granted: () -> Boolean, val open: (Context) -> Unit)

/** 把缺的权限列出来，一项一个按钮直达系统设置；全部齐了就不显示。回到前台时重新检查。 */
@Composable
fun PermissionsCard() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val items = remember(refresh) { buildItems(context) }
    val missing = items.filter { !it.granted() }
    if (missing.isEmpty()) return

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
 Column(Modifier.padding(12.dp)) {
            Text("为了触发器能工作，还差这些权限", style = MaterialTheme.typography.titleSmall)
            Text("按需授权即可；没授权的功能会在日志里说明原因。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            missing.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium)
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { item.open(context) }) { Text("去授权") }
                }
            }
        }
    }
}

private fun buildItems(context: Context): List<PermissionItem> {
    val packageName = context.packageName
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    return listOf(
        PermissionItem(
            "通知",
            "「发送通知」动作和引擎常驻通知都需要",
            granted = { NotificationManagerCompat.from(context).areNotificationsEnabled() },
            open = {
                it.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
        ),
        PermissionItem(
            "短信与电话",
            "收发短信、来电/去电/挂断触发器需要",
            granted = {
                granted(Manifest.permission.RECEIVE_SMS) && granted(Manifest.permission.SEND_SMS) && granted(Manifest.permission.READ_PHONE_STATE) &&
                    granted(Manifest.permission.PROCESS_OUTGOING_CALLS) && granted(Manifest.permission.READ_CALL_LOG)
            },
            open = { it.startActivity(appDetails(packageName)) },
        ),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PermissionItem(
            "蓝牙",
            "蓝牙触发器与动作需要「附近设备」权限",
            granted = { granted(Manifest.permission.BLUETOOTH_CONNECT) },
            open = { it.startActivity(appDetails(packageName)) },
        ) else null,
        PermissionItem(
            "相机",
            "手电筒动作用闪光灯需要相机权限",
            granted = { granted(Manifest.permission.CAMERA) },
            open = { it.startActivity(appDetails(packageName)) },
        ),
        PermissionItem(
            "通知监听",
            "「收到通知」触发器需要读取通知的权限",
            granted = { NotificationManagerCompat.getEnabledListenerPackages(context).contains(packageName) },
            open = { it.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ),
        PermissionItem(
            "无障碍",
            "「应用打开/关闭」触发器、前台应用约束与锁屏动作需要",
            granted = { isAccessibilityEnabled(context, packageName) },
            open = { it.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ),
        PermissionItem(
            "修改系统设置",
            "亮度动作需要",
            granted = { Settings.System.canWrite(context) },
            open = { it.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ),
        PermissionItem(
            "显示在其他应用上层",
            "后台打开应用/网址需要",
            granted = { Settings.canDrawOverlays(context) },
            open = { it.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PermissionItem(
            "精确闹钟",
            "定时触发器准点触发需要",
            granted = { (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms() },
            open = { it.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ) else null,
    ).filterNotNull()
}

private fun appDetails(packageName: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun isAccessibilityEnabled(context: Context, packageName: String): Boolean {
    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.resolveInfo.serviceInfo.packageName == packageName }
}

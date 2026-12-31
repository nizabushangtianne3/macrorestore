package dev.niza.macrorestore.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.service.MacroService
import dev.niza.macrorestore.ui.theme.MacroRestoreTheme

class MainActivity : ComponentActivity() {
    private var openLog = false

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openLog = intent?.getBooleanExtra(EXTRA_OPEN_LOG, false) == true
        handleShortcut(intent)
        enableEdgeToEdge()
        setContent {
            MacroRestoreTheme { MacroRestoreApp(startOnLog = openLog) }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_LOG, false)) {
            openLog = true
            setContent { MacroRestoreTheme { MacroRestoreApp(startOnLog = true) } }
        }
    }

    /** 桌面长按快捷方式：派发 shortcut_pressed 事件，宏里「快捷方式被点击」触发器据此运行。 */
    private fun handleShortcut(intent: android.content.Intent?) {
        if (intent?.action != ACTION_SHORTCUT) return
        val shortcut = intent.getStringExtra("shortcut").orEmpty()
        if (shortcut == "open_log") {
            openLog = true
            setContent { MacroRestoreTheme { MacroRestoreApp(startOnLog = true) } }
            return
        }
        dev.niza.macrorestore.AppGraph.graph(this).dispatch(
            dev.niza.macrorestore.triggers.TriggerContextInfo("shortcut_pressed", variables = mapOf("shortcut" to shortcut)),
        )
    }

    override fun onStart() {
        super.onStart()
        MacroService.start(this)
        requestMissingRuntimePermissions()
        if (dev.niza.macrorestore.common.ShizukuBridge.shouldAsk()) dev.niza.macrorestore.common.ShizukuBridge.requestPermission(1001)
    }

    /** 只弹还没给的危险权限；拒绝过的不再反复骚扰，权限页里有入口。 */
    private fun requestMissingRuntimePermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.PROCESS_OUTGOING_CALLS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.ANSWER_PHONE_CALLS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CALENDAR)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            // 「拍了新照片」触发器读媒体库图片表
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.READ_MEDIA_IMAGES) else add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_SCAN)
        }.filter { ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
    }

    companion object {
        const val EXTRA_OPEN_LOG = "open_log"
        const val ACTION_SHORTCUT = "dev.niza.macrorestore.SHORTCUT"
    }
}

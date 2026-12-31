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
        enableEdgeToEdge()
        setContent {
            MacroRestoreTheme { MacroRestoreApp(startOnLog = openLog) }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_LOG, false)) {
            openLog = true
            setContent { MacroRestoreTheme { MacroRestoreApp(startOnLog = true) } }
        }
    }

    override fun onStart() {
        super.onStart()
        MacroService.start(this)
        requestMissingRuntimePermissions()
    }

    /** 只弹还没给的危险权限；拒绝过的不再反复骚扰，权限页里有入口。 */
    private fun requestMissingRuntimePermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.RECEIVE_SMS)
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
        }.filter { ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
    }

    companion object {
        const val EXTRA_OPEN_LOG = "open_log"
    }
}

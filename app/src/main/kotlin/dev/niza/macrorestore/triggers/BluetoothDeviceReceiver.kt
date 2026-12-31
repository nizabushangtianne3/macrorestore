package dev.niza.macrorestore.triggers

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 蓝牙设备建立/断开 ACL 连接（MacroDroid「蓝牙事件」里的设备连接/断开）：派发 bluetooth_device(bt_state/bt_name/bt_address)。 */
class BluetoothDeviceReceiver(private val dispatch: (TriggerContextInfo) -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = runCatching { intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) }.getOrNull() ?: return
        val name = runCatching { device.name }.getOrNull().orEmpty()
        val address = runCatching { device.address }.getOrNull().orEmpty()
        val state = if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) "connected" else "disconnected"
        dispatch(TriggerContextInfo("bluetooth_device", variables = mapOf("bt_state" to state, "bt_name" to name, "bt_address" to address)))
    }
}

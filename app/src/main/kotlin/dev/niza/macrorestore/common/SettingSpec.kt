package dev.niza.macrorestore.common

/**
 * 一条「设备状态」的规格：WiFi 开关、自动旋转、亮度、媒体音量、环境光……
 * 触发器/约束/动作三张目录都从这张表生成：开关类（开/关/任意变化）、多值类（铃声模式、定位模式）、数值类（高于/低于/等于）。
 * 读写实现在 [SettingIO]（Android），匹配与求值只经 [SystemState.settingValue]，便于单测。
 */
enum class SettingKind { Toggle, Multi, Number }

data class SettingSpec(
    val id: String,
    val name: String,
    val kind: SettingKind,
    val category: String,
    val icon: String,
    val values: List<ChoiceOption> = listOf(ChoiceOption("on", "开启"), ChoiceOption("off", "关闭")),
    val writable: Boolean = false,
    /** 写入需要 WRITE_SECURE_SETTINGS（只能用 ADB 授予）。 */
    val secure: Boolean = false,
    /** 写入需要「勿扰」访问权。 */
    val policy: Boolean = false,
    val unit: String = "",
    val help: String = "",
) {
    val triggerTypeId: String get() = "state_$id"
    val constraintTypeId: String get() = "state_$id"
    val actionTypeId: String get() = "set_$id"
}

object SettingSpecs {
    private val onOff = listOf(ChoiceOption("on", "开启"), ChoiceOption("off", "关闭"))

    val all: List<SettingSpec> = listOf(
        // 连接
        SettingSpec("wifi_enabled", "WiFi 开关", SettingKind.Toggle, "connectivity", "📶", writable = true, help = "Android 10+ 普通应用不能直接开关 WiFi"),
        SettingSpec("data", "移动数据", SettingKind.Toggle, "connectivity", "📶", help = "切换需要 root/助手；读取需要电话权限"),
        SettingSpec("bluetooth", "蓝牙开关", SettingKind.Toggle, "connectivity", "🔵", writable = true),
        SettingSpec("airplane_mode", "飞行模式", SettingKind.Toggle, "connectivity", "✈️", writable = true, secure = true),
        SettingSpec("gps", "GPS 定位", SettingKind.Toggle, "connectivity", "🛰️", writable = true, secure = true),
        SettingSpec("location_mode", "定位模式", SettingKind.Multi, "connectivity", "🛰️", values = listOf(ChoiceOption("off", "关闭"), ChoiceOption("device", "仅设备"), ChoiceOption("battery", "省电"), ChoiceOption("high", "高精度")), writable = true, secure = true),
        SettingSpec("hotspot", "WiFi 热点", SettingKind.Toggle, "connectivity", "📡"),
        SettingSpec("nfc", "NFC", SettingKind.Toggle, "connectivity", "📶"),
        SettingSpec("roaming", "数据漫游", SettingKind.Toggle, "connectivity", "🌐", writable = true, secure = true),
        SettingSpec("vpn", "VPN 连接", SettingKind.Toggle, "connectivity", "🔒"),
        SettingSpec("signal", "蜂窝信号", SettingKind.Toggle, "connectivity", "📶"),
        SettingSpec("network_transport", "网络类型", SettingKind.Multi, "connectivity", "🌐", values = listOf(ChoiceOption("wifi", "WiFi"), ChoiceOption("cellular", "蜂窝"), ChoiceOption("ethernet", "以太网"), ChoiceOption("vpn", "VPN"), ChoiceOption("none", "无网络"))),
        SettingSpec("cell_type", "蜂窝网络制式", SettingKind.Multi, "connectivity", "📶", values = listOf(ChoiceOption("2g", "2G"), ChoiceOption("3g", "3G"), ChoiceOption("4g", "4G"), ChoiceOption("5g", "5G"), ChoiceOption("unknown", "未知"))),
        SettingSpec("data_used", "本月已用流量", SettingKind.Number, "connectivity", "📊", unit = "MB"),
        // 电池与电源
        SettingSpec("battery_saver", "省电模式", SettingKind.Toggle, "battery", "🔋", writable = true, secure = true),
        SettingSpec("battery_temperature", "电池温度", SettingKind.Number, "battery", "🌡️", unit = "0.1℃"),
        SettingSpec("stay_on", "充电时保持唤醒", SettingKind.Toggle, "battery", "🔌", writable = true),
        SettingSpec("ambient_display", "息屏显示", SettingKind.Toggle, "battery", "🌑", writable = true, secure = true),
        // 设备
        SettingSpec("auto_rotate", "自动旋转", SettingKind.Toggle, "device", "🔄", writable = true),
        SettingSpec("auto_sync", "自动同步", SettingKind.Toggle, "device", "🔁", writable = true),
        SettingSpec("dark_theme", "深色主题", SettingKind.Toggle, "device", "🌙", writable = true, secure = true),
        SettingSpec("auto_brightness", "自动亮度", SettingKind.Toggle, "device", "🔆", writable = true),
        SettingSpec("brightness", "屏幕亮度", SettingKind.Number, "device", "☀️", writable = true, unit = "0-255"),
        SettingSpec("screen_timeout", "屏幕超时", SettingKind.Number, "device", "⏱️", writable = true, unit = "秒"),
        SettingSpec("daydream", "屏幕保护程序", SettingKind.Toggle, "device", "📺", writable = true, secure = true),
        SettingSpec("torch", "手电筒", SettingKind.Toggle, "device", "🔦", writable = true),
        SettingSpec("camera_in_use", "相机使用中", SettingKind.Toggle, "device", "📷"),
        SettingSpec("device_locked", "设备已锁定", SettingKind.Toggle, "device", "🔒"),
        SettingSpec("in_call", "通话中", SettingKind.Toggle, "device", "📞"),
        SettingSpec("headphones", "耳机", SettingKind.Toggle, "device", "🎧"),
        SettingSpec("usb_device", "USB 设备已连接", SettingKind.Toggle, "device", "🔌"),
        SettingSpec("dock", "底座", SettingKind.Multi, "device", "🗄️", values = listOf(ChoiceOption("none", "未接入"), ChoiceOption("desk", "桌面底座"), ChoiceOption("car", "车载底座"))),
        SettingSpec("ringer_mode", "铃声模式", SettingKind.Multi, "device", "🔔", values = listOf(ChoiceOption("normal", "响铃"), ChoiceOption("vibrate", "振动"), ChoiceOption("silent", "静音")), writable = true, policy = true),
        SettingSpec("priority_mode", "勿扰模式", SettingKind.Multi, "device", "🔕", values = listOf(ChoiceOption("all", "关闭"), ChoiceOption("priority", "仅优先"), ChoiceOption("none", "完全静音"), ChoiceOption("alarms", "仅闹钟")), writable = true, policy = true),
        SettingSpec("vibrate_when_ringing", "响铃时振动", SettingKind.Toggle, "device", "📳", writable = true),
        SettingSpec("speakerphone", "扬声器", SettingKind.Toggle, "device", "🔊", writable = true),
        SettingSpec("time_since_boot", "开机时长", SettingKind.Number, "device", "⏱️", unit = "分钟"),
        SettingSpec("volume_media", "媒体音量", SettingKind.Number, "media", "🔊", writable = true, unit = "0-100%"),
        SettingSpec("volume_ring", "铃声音量", SettingKind.Number, "media", "🔔", writable = true, policy = true, unit = "0-100%"),
        SettingSpec("volume_notification", "通知音量", SettingKind.Number, "media", "🔔", writable = true, policy = true, unit = "0-100%"),
        SettingSpec("volume_alarm", "闹钟音量", SettingKind.Number, "media", "⏰", writable = true, unit = "0-100%"),
        // 传感器
        SettingSpec("light_level", "环境光", SettingKind.Number, "sensor", "💡", unit = "lux"),
        SettingSpec("proximity", "距离传感器", SettingKind.Multi, "sensor", "📐", values = listOf(ChoiceOption("near", "靠近"), ChoiceOption("far", "远离"))),
        SettingSpec("orientation", "设备方向", SettingKind.Multi, "sensor", "📲", values = listOf(ChoiceOption("portrait", "竖直"), ChoiceOption("landscape", "横放"))),
        SettingSpec("face", "手机朝向", SettingKind.Multi, "sensor", "🪞", values = listOf(ChoiceOption("up", "屏幕朝上"), ChoiceOption("down", "屏幕朝下"))),
        SettingSpec("fold_angle", "折叠角度", SettingKind.Number, "sensor", "📐", unit = "度"),
    )

    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String): SettingSpec? = byIdMap[id]

    /** 需要周期性重新评估的状态（数值/传感器），每分钟派发一次 state_tick。 */
    val polled: List<SettingSpec> = all.filter { it.kind == SettingKind.Number || it.id in setOf("proximity", "orientation", "face", "data_used") }
}

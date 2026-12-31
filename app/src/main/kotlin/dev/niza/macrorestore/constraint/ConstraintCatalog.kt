package dev.niza.macrorestore.constraint
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.TriggerCatalog

/**
 * 约束目录：宏级约束和条目级约束共用。求值只读 [ExecutionContext]（设备状态、变量、触发数据、时间）。
 */
object ConstraintCatalog {
    fun all(): List<ConstraintInfo> = listOf(
        ConstraintInfo(
            typeId = "time_range", name = "时间段", category = "time", icon = "🕒",
            fields = listOf(
                FieldSpec("start", "开始", FieldType.Time, default = "08:00", required = true),
                FieldSpec("end", "结束", FieldType.Time, default = "22:00", required = true, help = "结束早于开始表示跨午夜，如 22:00–06:00"),
            ),
            evaluate = { constraint, exec ->
                dev.niza.macrorestore.common.ScheduleCalc.inWindow(exec.now().toLocalTime(), constraint.string("start"), constraint.string("end"))
            },
            searchTerms = listOf("时间", "时段", "时间段", "time"),
        ),
        ConstraintInfo(
            typeId = "day_of_week", name = "星期", category = "time", icon = "📅",
            fields = listOf(FieldSpec("days", "生效日", FieldType.DaysOfWeek, default = "1,2,3,4,5,6,7")),
            evaluate = { constraint, exec ->
                dev.niza.macrorestore.common.ScheduleCalc.isActiveDay(
                    exec.now().dayOfWeek.value,
                    dev.niza.macrorestore.common.ScheduleCalc.parseDays(constraint.string("days")),
                )
            },
            searchTerms = listOf("星期", "周几", "工作日", "week"),
        ),
        ConstraintInfo(
            typeId = "battery_level", name = "电量高于/低于", category = "device", icon = "🔋",
            fields = listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"))), default = "above"),
                FieldSpec("level", "电量百分比", FieldType.Number, default = "20", required = true),
            ),
            evaluate = { constraint, exec ->
                val level = exec.state.batteryPercent()
                val target = constraint.int("level", 20)
                if (constraint.string("mode", "above") == "above") level >= target else level <= target
            },
            searchTerms = listOf("电量", "电池", "battery"),
        ),
        ConstraintInfo(
            typeId = "power_connected", name = "电源已连接", category = "device", icon = "🔌",
            evaluate = { _, exec -> exec.state.isCharging() },
            searchTerms = listOf("充电", "电源", "charger"),
        ),
        ConstraintInfo(
            typeId = "screen_on", name = "屏幕已点亮", category = "device", icon = "🔆",
            evaluate = { _, exec -> exec.state.isScreenOn() },
            searchTerms = listOf("屏幕", "亮屏", "screen"),
        ),
        ConstraintInfo(
            typeId = "headphones_connected", name = "耳机已连接", category = "device", icon = "🎧",
            evaluate = { _, exec -> exec.state.isHeadphonesConnected() },
            searchTerms = listOf("耳机", "headset"),
        ),
        ConstraintInfo(
            typeId = "wifi_connected", name = "WiFi 已连接", category = "connectivity", icon = "📶",
            fields = listOf(FieldSpec("ssid", "SSID（留空任意）", FieldType.Text)),
            evaluate = { constraint, exec -> exec.state.isWifiConnected() && TriggerCatalog.ssidMatches(constraint, exec.state.wifiSsid()) },
            searchTerms = listOf("无线", "wifi", "ssid"),
        ),
        ConstraintInfo(
            typeId = "bluetooth_enabled", name = "蓝牙已开启", category = "connectivity", icon = "🔵",
            evaluate = { _, exec -> exec.state.isBluetoothEnabled() },
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        ConstraintInfo(
            typeId = "foreground_app", name = "前台应用为", category = "app", icon = "📱",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            evaluate = { constraint, exec -> exec.state.foregroundPackage() == constraint.string("app") },
            searchTerms = listOf("前台", "应用", "app"),
        ),
        ConstraintInfo(
            typeId = "expression", name = "表达式", category = "variables", icon = "🧮",
            fields = listOf(
                FieldSpec(
                    "expression", "表达式", FieldType.Text, required = true,
                    help = "支持 && || ! 与 == != > >= < <=，如 {battery_level} <= 20 && {wifi_connected} == true",
                ),
            ),
            evaluate = { constraint, exec -> exec.evaluate(constraint.string("expression")) },
            searchTerms = listOf("表达式", "条件", "变量", "expression"),
        ),
    )
}

package dev.niza.macrorestore.constraint

import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.ScheduleCalc
import dev.niza.macrorestore.common.SettingKind
import dev.niza.macrorestore.common.SettingSpecs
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
    ) + stateConstraints() + extraConstraints()

    /** 由 [SettingSpecs] 生成：开关类「是开/是关」、多值类「是某值」、数值类「高于/低于/等于」。 */
    private fun stateConstraints(): List<ConstraintInfo> = SettingSpecs.all.map { spec ->
        val fields = when (spec.kind) {
            SettingKind.Toggle -> listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("on", "已开启"), ChoiceOption("off", "已关闭"))), default = "on"),
            )
            SettingKind.Multi -> listOf(FieldSpec("value", "等于", FieldType.Choice(spec.values), default = spec.values.first().id))
            SettingKind.Number -> listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"), ChoiceOption("equals", "等于"))), default = "above"),
                FieldSpec("level", "阈值（${spec.unit}）", FieldType.Number, default = "50", required = true),
            )
        }
        ConstraintInfo(
            typeId = spec.constraintTypeId,
            name = spec.name,
            category = spec.category,
            icon = spec.icon,
            fields = fields,
            evaluate = { constraint, exec -> TriggerCatalog.stateMatches(spec, constraint, exec.state) },
            searchTerms = listOf(spec.name, "状态", "设置"),
        )
    }

    private fun extraConstraints(): List<ConstraintInfo> = listOf(
        ConstraintInfo(
            typeId = "day_of_month", name = "日期（每月）", category = "time", icon = "📅",
            fields = listOf(FieldSpec("days", "日期（1-31，逗号分隔）", FieldType.Text, default = "1", required = true)),
            evaluate = { constraint, exec -> exec.now().dayOfMonth in ScheduleCalc.parseDays(constraint.string("days")) },
            searchTerms = listOf("日期", "每月", "号"),
        ),
        ConstraintInfo(
            typeId = "month_of_year", name = "月份", category = "time", icon = "🗓️",
            fields = listOf(FieldSpec("months", "月份（1-12，逗号分隔）", FieldType.Text, default = "1", required = true)),
            evaluate = { constraint, exec -> exec.now().monthValue in ScheduleCalc.parseDays(constraint.string("months")) },
            searchTerms = listOf("月份", "月", "month"),
        ),
        ConstraintInfo(
            typeId = "sun_position", name = "白天/夜间", category = "time", icon = "🌅",
            fields = listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("day", "白天"), ChoiceOption("night", "夜间"))), default = "day"),
                FieldSpec("latitude", "纬度", FieldType.Number, default = "39"),
                FieldSpec("longitude", "经度", FieldType.Number, default = "116"),
            ),
            evaluate = { constraint, exec ->
                val daytime = ScheduleCalc.isDaytime(constraint.string("latitude").toDoubleOrNull() ?: 39.0, constraint.string("longitude").toDoubleOrNull() ?: 116.0, exec.now())
                daytime == (constraint.string("mode") == "day")
            },
            searchTerms = listOf("日出", "日落", "白天", "夜间", "sun"),
        ),
        ConstraintInfo(
            typeId = "ip_address", name = "IP 地址", category = "connectivity", icon = "🌐",
            fields = listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("equals", "等于"), ChoiceOption("contains", "包含"), ChoiceOption("prefix", "前缀是"))), default = "prefix"),
                FieldSpec("address", "地址", FieldType.Text, default = "192.168", required = true),
            ),
            evaluate = { constraint, exec ->
                val ip = exec.state.settingValue("ip_address_full") ?: return@ConstraintInfo false
                val wanted = constraint.string("address")
                when (constraint.string("mode")) {
                    "equals" -> ip == wanted
                    "contains" -> ip.contains(wanted)
                    else -> ip.startsWith(wanted)
                }
            },
            searchTerms = listOf("ip", "地址", "网络"),
        ),
        ConstraintInfo(
            typeId = "macro_running", name = "宏正在运行", category = "variables", icon = "🏁",
            fields = listOf(FieldSpec("macro_id", "宏", FieldType.Macro, required = true)),
            evaluate = { constraint, exec -> exec.state.macroState(constraint.string("macro_id"))?.second == true },
            searchTerms = listOf("宏", "运行", "macro"),
        ),
        ConstraintInfo(
            typeId = "macro_enabled", name = "宏已启用", category = "variables", icon = "🏁",
            fields = listOf(FieldSpec("macro_id", "宏", FieldType.Macro, required = true)),
            evaluate = { constraint, exec -> exec.state.macroState(constraint.string("macro_id"))?.first == true },
            searchTerms = listOf("宏", "启用", "macro"),
        ),
    )
}

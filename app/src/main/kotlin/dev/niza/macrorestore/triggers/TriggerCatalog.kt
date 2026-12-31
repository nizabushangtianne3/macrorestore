package dev.niza.macrorestore.triggers
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.common.SettingKind
import dev.niza.macrorestore.common.SettingSpec
import dev.niza.macrorestore.common.SettingSpecs

import dev.niza.macrorestore.common.ItemConfig

/**
 * 触发器目录。每个条目声明它监听哪些事件（app 据此注册系统监听）和匹配规则。
 * 事件名是 app 与 core 的契约：app 的各监听器按这里的事件名派发 [TriggerContextInfo]。
 */
object TriggerCatalog {
    private val aboveBelow = listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"))
    private val timeUnits = listOf(ChoiceOption("seconds", "秒"), ChoiceOption("minutes", "分钟"), ChoiceOption("hours", "小时"))

    private fun event(vararg types: String) = types.toSet()

    fun all(): List<TriggerInfo> = listOf(
        TriggerInfo(
            typeId = "manual", name = "手动触发", category = "user_input", icon = "👆",
            eventTypes = event("manual"), matcher = { _, _, _ -> true },
            searchTerms = listOf("手动", "按钮", "fire", "运行"),
        ),
        TriggerInfo(
            typeId = "boot_completed", name = "设备启动完成", category = "device", icon = "🚀",
            eventTypes = event("boot_completed"), matcher = { _, _, _ -> true },
            searchTerms = listOf("开机", "启动", "boot"),
        ),
        TriggerInfo(
            typeId = "screen_on", name = "屏幕点亮", category = "device", icon = "🔆",
            eventTypes = event("screen_on"), matcher = { _, _, _ -> true },
            searchTerms = listOf("亮屏", "screen", "解锁"),
        ),
        TriggerInfo(
            typeId = "screen_off", name = "屏幕熄灭", category = "device", icon = "🌙",
            eventTypes = event("screen_off"), matcher = { _, _, _ -> true },
            searchTerms = listOf("灭屏", "screen", "锁屏"),
        ),
        TriggerInfo(
            typeId = "battery_level", name = "电量高于/低于", category = "battery", icon = "🔋",
            fields = listOf(
                FieldSpec("mode", "条件", FieldType.Choice(aboveBelow), default = "below"),
                FieldSpec("level", "电量百分比", FieldType.Number, default = "20", required = true),
            ),
            eventTypes = event("battery_changed"), edgeTriggered = { true },
            matcher = { trigger, _, state ->
                val level = state.batteryPercent()
                val target = trigger.int("level", 20)
                if (trigger.string("mode", "below") == "below") level <= target else level >= target
            },
            searchTerms = listOf("电量", "电池", "battery"),
        ),
        TriggerInfo(
            typeId = "power_connected", name = "电源已连接", category = "battery", icon = "🔌",
            eventTypes = event("power_connected"), matcher = { _, _, _ -> true },
            searchTerms = listOf("充电", "电源", "charger"),
        ),
        TriggerInfo(
            typeId = "power_disconnected", name = "电源已断开", category = "battery", icon = "🔌",
            eventTypes = event("power_disconnected"), matcher = { _, _, _ -> true },
            searchTerms = listOf("拔掉", "电源", "charger"),
        ),
        TriggerInfo(
            typeId = "headphones_plugged", name = "耳机已插入", category = "device", icon = "🎧",
            eventTypes = event("headphones_plugged"), matcher = { _, _, _ -> true },
            searchTerms = listOf("耳机", "headset", "有线"),
        ),
        TriggerInfo(
            typeId = "headphones_unplugged", name = "耳机已拔出", category = "device", icon = "🎧",
            eventTypes = event("headphones_unplugged"), matcher = { _, _, _ -> true },
            searchTerms = listOf("耳机", "headset"),
        ),
        TriggerInfo(
            typeId = "wifi_connected", name = "WiFi 已连接", category = "connectivity", icon = "📶",
            fields = listOf(FieldSpec("ssid", "SSID（留空匹配任意）", FieldType.Text)),
            eventTypes = event("wifi_state"), edgeTriggered = { true },
            matcher = { trigger, _, state -> state.isWifiConnected() && ssidMatches(trigger, state.wifiSsid()) },
            searchTerms = listOf("无线", "wifi", "ssid"),
        ),
        TriggerInfo(
            typeId = "wifi_disconnected", name = "WiFi 已断开", category = "connectivity", icon = "📶",
            eventTypes = event("wifi_state"), edgeTriggered = { true },
            matcher = { _, _, state -> !state.isWifiConnected() },
            searchTerms = listOf("无线", "wifi", "断开"),
        ),
        TriggerInfo(
            typeId = "bluetooth_on", name = "蓝牙已开启", category = "connectivity", icon = "🔵",
            eventTypes = event("bluetooth_state"), edgeTriggered = { true },
            matcher = { _, _, state -> state.isBluetoothEnabled() },
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        TriggerInfo(
            typeId = "bluetooth_off", name = "蓝牙已关闭", category = "connectivity", icon = "🔵",
            eventTypes = event("bluetooth_state"), edgeTriggered = { true },
            matcher = { _, _, state -> !state.isBluetoothEnabled() },
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        TriggerInfo(
            typeId = "airplane_mode_on", name = "飞行模式已开启", category = "connectivity", icon = "✈️",
            eventTypes = event("airplane_mode"), edgeTriggered = { true },
            matcher = { _, _, state -> state.isAirplaneMode() },
            searchTerms = listOf("飞行", "airplane"),
        ),
        TriggerInfo(
            typeId = "airplane_mode_off", name = "飞行模式已关闭", category = "connectivity", icon = "✈️",
            eventTypes = event("airplane_mode"), edgeTriggered = { true },
            matcher = { _, _, state -> !state.isAirplaneMode() },
            searchTerms = listOf("飞行", "airplane"),
        ),
        TriggerInfo(
            typeId = "sms_received", name = "收到短信", category = "call_sms", icon = "💬",
            fields = listOf(
                FieldSpec("sender", "发送号码（包含）", FieldType.Text),
                FieldSpec("body_contains", "内容包含", FieldType.Text),
            ),
            eventTypes = event("sms_received"),
            matcher = { trigger, context, _ ->
                contains(context["sms_sender"], trigger.string("sender")) &&
                    contains(context["sms_body"], trigger.string("body_contains"))
            },
            searchTerms = listOf("短信", "sms", "短信内容"),
        ),
        TriggerInfo(
            typeId = "call_incoming", name = "来电", category = "call_sms", icon = "📞",
            fields = listOf(FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)),
            eventTypes = event("call_state"),
            matcher = { trigger, context, _ -> context["call_state"] == "incoming" && contains(context["call_number"], trigger.string("number")) },
            searchTerms = listOf("电话", "来电", "call", "phone"),
        ),
        TriggerInfo(
            typeId = "call_outgoing", name = "去电", category = "call_sms", icon = "📞",
            fields = listOf(FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)),
            eventTypes = event("call_state"),
            matcher = { trigger, context, _ -> context["call_state"] == "outgoing" && contains(context["call_number"], trigger.string("number")) },
            searchTerms = listOf("电话", "拨号", "call", "phone"),
        ),
        TriggerInfo(
            typeId = "call_ended", name = "通话结束", category = "call_sms", icon = "📞",
            fields = listOf(FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)),
            eventTypes = event("call_state"),
            matcher = { trigger, context, _ -> context["call_state"] == "ended" && contains(context["call_number"], trigger.string("number")) },
            searchTerms = listOf("电话", "挂断", "call", "phone"),
        ),
        TriggerInfo(
            typeId = "notification_posted", name = "收到通知", category = "notification", icon = "🔔",
            fields = listOf(
                FieldSpec("app", "应用（留空任意）", FieldType.App),
                FieldSpec("text_contains", "标题或内容包含", FieldType.Text),
            ),
            eventTypes = event("notification_posted"),
            matcher = { trigger, context, _ ->
                val app = trigger.string("app")
                val needle = trigger.string("text_contains")
                (app.isEmpty() || app == context["notif_package"]) &&
                    (contains(context["notif_title"], needle) || contains(context["notif_text"], needle))
            },
            searchTerms = listOf("通知", "推送", "notification"),
        ),
        TriggerInfo(
            typeId = "timer", name = "定时周期", category = "time", icon = "⏱️",
            fields = listOf(
                FieldSpec("every", "间隔", FieldType.Number, default = "15", required = true),
                FieldSpec("unit", "单位", FieldType.Choice(timeUnits), default = "minutes"),
            ),
            eventTypes = event("timer"),
            matcher = { trigger, context, _ -> context.triggerGuid == trigger.guid },
            searchTerms = listOf("定时", "周期", "间隔", "timer", "每隔"),
        ),
        TriggerInfo(
            typeId = "day_time", name = "日期时间", category = "time", icon = "🕐",
            fields = listOf(
                FieldSpec("time", "时间", FieldType.Time, default = "08:00", required = true),
                FieldSpec("days", "重复", FieldType.DaysOfWeek, default = "1,2,3,4,5,6,7"),
            ),
            eventTypes = event("day_time"),
            matcher = { trigger, context, _ -> context.triggerGuid == trigger.guid },
            searchTerms = listOf("闹钟", "时间", "每天", "定时", "time", "alarm"),
        ),
        TriggerInfo(
            typeId = "app_opened", name = "应用打开", category = "app", icon = "📱",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            eventTypes = event("foreground_app"),
            matcher = { trigger, context, _ -> context["app_event"] == "opened" && context["app_package"] == trigger.string("app") },
            searchTerms = listOf("前台", "打开应用", "app", "应用切换"),
        ),
        TriggerInfo(
            typeId = "app_closed", name = "应用关闭", category = "app", icon = "📱",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            eventTypes = event("foreground_app"),
            matcher = { trigger, context, _ -> context["app_event"] == "closed" && context["previous_package"] == trigger.string("app") },
            searchTerms = listOf("后台", "关闭应用", "app", "应用切换"),
        ),
    ) + stateTriggers() + macroTriggers() + timeTriggers()

    /** 由 [SettingSpecs] 生成：开关类（开启/关闭/任意变化）、多值类（变为某值）、数值类（高于/低于/等于）。 */
    private fun stateTriggers(): List<TriggerInfo> = SettingSpecs.all.map { spec ->
        val fields = when (spec.kind) {
            SettingKind.Toggle -> listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("on", "开启"), ChoiceOption("off", "关闭"), ChoiceOption("any", "任意变化"))), default = "on"),
            )
            SettingKind.Multi -> listOf(FieldSpec("value", "变为", FieldType.Choice(spec.values), default = spec.values.first().id))
            SettingKind.Number -> listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"), ChoiceOption("equals", "等于"))), default = "above"),
                FieldSpec("level", "阈值（${spec.unit}）", FieldType.Number, default = "50", required = true),
            )
        }
        val appliesTo: (TriggerContextInfo) -> Boolean = { ctx -> ctx["setting"] == spec.id }
        TriggerInfo(
            typeId = spec.triggerTypeId,
            name = when (spec.kind) {
                SettingKind.Toggle -> "${spec.name}开启/关闭"
                SettingKind.Multi -> "${spec.name}变为"
                SettingKind.Number -> "${spec.name}高于/低于"
            },
            category = spec.category,
            icon = spec.icon,
            fields = fields,
            eventTypes = setOf("state_changed"),
            // 开关类选「任意变化」时每次变化都触发；其余（开/关、变为某值、高于/低于）只在条件从不满足变为满足时触发
            edgeTriggered = { trigger -> spec.kind != SettingKind.Toggle || trigger.string("mode") != "any" },
            searchTerms = listOf(spec.name),
            appliesTo = appliesTo,
            matcher = { trigger, _, state -> stateMatches(spec, trigger, state) },
        )
    }

    /** 触发器配置与当前设备状态是否相符。 */
    fun stateMatches(spec: SettingSpec, item: dev.niza.macrorestore.common.ItemConfig, state: SystemState): Boolean {
        val value = state.settingValue(spec.id) ?: return false
        return when (spec.kind) {
            SettingKind.Toggle -> if (item.string("mode", "on") == "any") true else value == item.string("mode", "on")
            SettingKind.Multi -> value == item.string("value")
            SettingKind.Number -> {
                val current = value.toDoubleOrNull() ?: return false
                val target = item.string("level").toDoubleOrNull() ?: return false
                when (item.string("mode", "above")) {
                    "below" -> current < target
                    "equals" -> current == target
                    else -> current > target
                }
            }
        }
    }

    private fun macroTriggers(): List<TriggerInfo> = listOf(
        TriggerInfo(
            typeId = "macro_finished", name = "宏运行结束", category = "app", icon = "🏁",
            fields = listOf(FieldSpec("macro_id", "宏（指定一个，避免互相触发成环）", FieldType.Macro, required = true)),
            eventTypes = setOf("macro_finished"), matcher = { trigger, ctx, _ -> trigger.string("macro_id").isNotEmpty() && trigger.string("macro_id") == ctx["macro_id"] },
            searchTerms = listOf("宏", "完成", "结束", "macro"),
        ),
        TriggerInfo(
            typeId = "macro_enabled", name = "宏已启用/禁用", category = "app", icon = "🏁",
            fields = listOf(
                FieldSpec("macro_id", "宏（留空=任何宏）", FieldType.Macro),
                FieldSpec("mode", "状态", FieldType.Choice(listOf(ChoiceOption("enabled", "已启用"), ChoiceOption("disabled", "已禁用"))), default = "enabled"),
            ),
            eventTypes = setOf("macro_enabled_changed"),
            matcher = { trigger, ctx, _ -> (trigger.string("macro_id").isEmpty() || trigger.string("macro_id") == ctx["macro_id"]) && (ctx["enabled"] == "true") == (trigger.string("mode") == "enabled") },
            searchTerms = listOf("宏", "启用", "禁用", "macro"),
        ),
        TriggerInfo(
            typeId = "engine_enabled", name = "自动化引擎已启用/禁用", category = "app", icon = "⏸",
            fields = listOf(
                FieldSpec("mode", "状态", FieldType.Choice(listOf(ChoiceOption("enabled", "已启用（恢复）"), ChoiceOption("disabled", "已禁用（暂停）"))), default = "disabled"),
            ),
            eventTypes = setOf("engine_paused_changed"),
            matcher = { trigger, ctx, _ -> (ctx["enabled"] == "true") == (trigger.string("mode") == "enabled") },
            searchTerms = listOf("引擎", "禁用", "启用", "暂停", "disable", "enable"),
        ),
        TriggerInfo(
            typeId = "invoked_by_macro", name = "被「运行宏」调用", category = "app", icon = "▶️",
            eventTypes = setOf("invoked"),
            matcher = { _, _, _ -> true },
            searchTerms = listOf("调用", "运行宏", "invoked", "run macro"),
        ),
        TriggerInfo(
            typeId = "mode_change", name = "模式切换", category = "app", icon = "🔄",
            fields = listOf(FieldSpec("mode", "模式名（留空=任何模式）", FieldType.Text)),
            eventTypes = setOf("mode_changed"),
            matcher = { trigger, ctx, _ -> trigger.string("mode").isBlank() || trigger.string("mode").equals(ctx["mode"], ignoreCase = true) },
            searchTerms = listOf("模式", "mode", "切换"),
        ),
        TriggerInfo(
            typeId = "app_started", name = "应用启动完成", category = "app", icon = "🚀",
            eventTypes = setOf("app_started"),
            matcher = { _, _, _ -> true },
            searchTerms = listOf("启动", "初始化", "start", "init"),
        ),
    )

    private fun timeTriggers(): List<TriggerInfo> = listOf(
        TriggerInfo(
            typeId = "call_missed", name = "未接来电", category = "call_sms", icon = "📞",
            fields = listOf(FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)),
            eventTypes = setOf("call_state"), matcher = { trigger, ctx, _ -> ctx["call_state"] == "missed" && contains(ctx["call_number"], trigger.string("number")) },
            searchTerms = listOf("电话", "未接", "missed"),
        ),
        TriggerInfo(
            typeId = "day_of_month", name = "每月某日", category = "time", icon = "📅",
            fields = listOf(
                FieldSpec("days", "日期（1-31，逗号分隔）", FieldType.Text, default = "1", required = true),
                FieldSpec("time", "时间", FieldType.Time, default = "00:00", required = true),
            ),
            eventTypes = setOf("day_of_month"), matcher = { trigger, ctx, _ -> ctx.triggerGuid == trigger.guid },
            searchTerms = listOf("日期", "每月", "day"),
        ),
        TriggerInfo(
            typeId = "sunrise_sunset", name = "日出/日落", category = "time", icon = "🌅",
            fields = listOf(
                FieldSpec("mode", "时刻", FieldType.Choice(listOf(ChoiceOption("sunrise", "日出"), ChoiceOption("sunset", "日落"))), default = "sunrise"),
                FieldSpec("offset", "偏移（分钟）", FieldType.Number, default = "0"),
                FieldSpec("latitude", "纬度", FieldType.Number, default = "39"),
                FieldSpec("longitude", "经度", FieldType.Number, default = "116"),
            ),
            eventTypes = setOf("sun_position"), matcher = { trigger, ctx, _ -> ctx.triggerGuid == trigger.guid },
            searchTerms = listOf("日出", "日落", "太阳", "sun"),
        ),
        TriggerInfo(
            typeId = "system_time_changed", name = "系统时间被修改", category = "time", icon = "🕒",
            eventTypes = setOf("system_time_changed"), matcher = { _, _, _ -> true },
            searchTerms = listOf("时间", "修改", "time"),
        ),
        TriggerInfo(
            typeId = "ip_address_changed", name = "IP 地址变化", category = "connectivity", icon = "🌐",
            fields = listOf(
                FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("any", "任意变化"), ChoiceOption("prefix", "新地址前缀是"), ChoiceOption("contains", "新地址包含"))), default = "any"),
                FieldSpec("address", "地址", FieldType.Text, default = "192.168"),
            ),
            eventTypes = setOf("network_changed"),
            matcher = { trigger, ctx, state ->
                val ip = state.settingValue("ip_address_full") ?: return@TriggerInfo false
                when (trigger.string("mode")) {
                    "prefix" -> ip.startsWith(trigger.string("address"))
                    "contains" -> ip.contains(trigger.string("address"))
                    else -> true
                }
            },
            searchTerms = listOf("ip", "地址", "网络", "变化"),
        ),
        TriggerInfo(
            typeId = "device_idle", name = "设备进入休眠", category = "device", icon = "😴",
            eventTypes = setOf("device_idle"), matcher = { _, _, _ -> true },
            searchTerms = listOf("休眠", "空闲", "idle", "睡眠"),
        ),
    )

    /** 空针匹配一切；否则不分大小写做包含判断。 */
    fun contains(value: String?, needle: String): Boolean = needle.isEmpty() || (value ?: "").contains(needle, ignoreCase = true)

    fun ssidMatches(item: ItemConfig, ssid: String?): Boolean {
        val wanted = item.string("ssid")
        return wanted.isEmpty() || (ssid ?: "").equals(wanted, ignoreCase = true) || (ssid ?: "").equals("\"$wanted\"", ignoreCase = true)
    }

    /** app 需要为哪些事件注册系统监听：由启用宏里启用的触发器决定。 */
    fun requiredEvents(enabledTriggers: Collection<Trigger>): Set<String> =
        enabledTriggers.mapNotNull { Catalogs.trigger(it.typeId) }.flatMap { it.eventTypes }.toSet()
}

package dev.niza.macrorestore.triggers
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.SystemState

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
            eventTypes = event("battery_changed"), edgeTriggered = true,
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
            eventTypes = event("wifi_state"), edgeTriggered = true,
            matcher = { trigger, _, state -> state.isWifiConnected() && ssidMatches(trigger, state.wifiSsid()) },
            searchTerms = listOf("无线", "wifi", "ssid"),
        ),
        TriggerInfo(
            typeId = "wifi_disconnected", name = "WiFi 已断开", category = "connectivity", icon = "📶",
            eventTypes = event("wifi_state"), edgeTriggered = true,
            matcher = { _, _, state -> !state.isWifiConnected() },
            searchTerms = listOf("无线", "wifi", "断开"),
        ),
        TriggerInfo(
            typeId = "bluetooth_on", name = "蓝牙已开启", category = "connectivity", icon = "🔵",
            eventTypes = event("bluetooth_state"), edgeTriggered = true,
            matcher = { _, _, state -> state.isBluetoothEnabled() },
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        TriggerInfo(
            typeId = "bluetooth_off", name = "蓝牙已关闭", category = "connectivity", icon = "🔵",
            eventTypes = event("bluetooth_state"), edgeTriggered = true,
            matcher = { _, _, state -> !state.isBluetoothEnabled() },
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        TriggerInfo(
            typeId = "airplane_mode_on", name = "飞行模式已开启", category = "connectivity", icon = "✈️",
            eventTypes = event("airplane_mode"), edgeTriggered = true,
            matcher = { _, _, state -> state.isAirplaneMode() },
            searchTerms = listOf("飞行", "airplane"),
        ),
        TriggerInfo(
            typeId = "airplane_mode_off", name = "飞行模式已关闭", category = "connectivity", icon = "✈️",
            eventTypes = event("airplane_mode"), edgeTriggered = true,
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

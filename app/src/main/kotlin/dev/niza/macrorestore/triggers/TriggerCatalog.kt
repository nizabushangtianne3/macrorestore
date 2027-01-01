package dev.niza.macrorestore.triggers
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.ScheduleCalc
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
            matcher = { trigger, ctx, state ->
                // 事件带了电量就用事件的（与系统广播一致），没带才读实时状态
                val level = ctx["battery_level"]?.toIntOrNull() ?: state.batteryPercent()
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
            // 事件带了 wifi_connected 就以事件为准（见 MacroService.registerWifiCallback），没带才读实时状态
            matcher = { trigger, ctx, state -> (ctx["wifi_connected"]?.toBooleanStrictOrNull() ?: state.isWifiConnected()) && ssidMatches(trigger, state.wifiSsid()) },
            searchTerms = listOf("无线", "wifi", "ssid"),
        ),
        TriggerInfo(
            typeId = "wifi_disconnected", name = "WiFi 已断开", category = "connectivity", icon = "📶",
            eventTypes = event("wifi_state"), edgeTriggered = { true },
            matcher = { _, ctx, state -> !(ctx["wifi_connected"]?.toBooleanStrictOrNull() ?: state.isWifiConnected()) },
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
            // 关闭事件里 app_package 是被关掉的应用，previous_package 是切过去的新应用（模拟器实测：回桌面关掉设置时原来比对的是桌面，永远对不上）
            matcher = { trigger, context, _ -> context["app_event"] == "closed" && context["app_package"] == trigger.string("app") },
            searchTerms = listOf("后台", "关闭应用", "app", "应用切换"),
        ),
    ) + stateTriggers() + macroTriggers() + timeTriggers() + environmentTriggers()

    private fun environmentTriggers(): List<TriggerInfo> {
        val app = FieldSpec("app", "应用包名（包含，留空任意）", FieldType.Text)
        val contains = { key: String, label: String -> FieldSpec(key, label, FieldType.Text) }
        val onOff = listOf(ChoiceOption("on", "开启"), ChoiceOption("off", "关闭"))
        fun simple(id: String, name: String, category: String, icon: String, eventType: String, fields: List<FieldSpec> = emptyList(), edge: Boolean = false, matcher: (Trigger, TriggerContextInfo, SystemState) -> Boolean = { _, _, _ -> true }, terms: List<String>) =
            TriggerInfo(typeId = id, name = name, category = category, icon = icon, fields = fields, eventTypes = setOf(eventType), edgeTriggered = { edge }, matcher = matcher, searchTerms = terms)
        return listOf(
            simple("accessibility_enabled", "无障碍服务已启用", "device", "♿", "accessibility_state", edge = true, matcher = { _, ctx, _ -> ctx["enabled"] == "true" }, terms = listOf("无障碍", "accessibility")),
            simple("accessibility_disabled", "无障碍服务已关闭", "device", "♿", "accessibility_state", edge = true, matcher = { _, ctx, _ -> ctx["enabled"] == "false" }, terms = listOf("无障碍", "accessibility")),
            simple("app_installed", "应用已安装", "app", "📥", "app_installed", listOf(app), matcher = { t, ctx, _ -> contains(ctx["app_package"], t.string("app")) }, terms = listOf("安装", "应用", "install")),
            simple("app_removed", "应用已卸载", "app", "📤", "app_removed", listOf(app), matcher = { t, ctx, _ -> contains(ctx["app_package"], t.string("app")) }, terms = listOf("卸载", "应用", "remove", "uninstall")),
            simple("app_enabled_changed", "应用被启用/禁用", "app", "🚫", "app_changed", listOf(app, FieldSpec("mode", "状态", FieldType.Choice(listOf(ChoiceOption("enabled", "已启用"), ChoiceOption("disabled", "已禁用"))), default = "enabled")), matcher = { t, ctx, _ -> contains(ctx["app_package"], t.string("app")) && (ctx["app_enabled"] == "true") == (t.string("mode") == "enabled") }, terms = listOf("启用", "禁用", "应用", "enable")),
            simple("call_active", "通话接通（摘机）", "call_sms", "📞", "call_state", matcher = { _, ctx, _ -> ctx["call_state"] == "active" }, terms = listOf("通话", "接通", "active", "offhook")),
            // MacroDroid 的 DialNumberTrigger 盯的同样是 NEW_OUTGOING_CALL：号码精确相等，make_call 为假时拦下这通电话只跑宏
            simple("dial_number", "拨打电话（号码匹配）", "call_sms", "📞", "call_state",
                listOf(
                    FieldSpec("number", "号码（精确匹配，留空任意）", FieldType.Text),
                    FieldSpec("make_call", "匹配之后", FieldType.Choice(listOf(ChoiceOption("true", "正常拨出"), ChoiceOption("false", "拦截不拨出（Android 10+ 普通应用的拦截可能被系统忽略）"))), default = "true"),
                ),
                matcher = { t, ctx, _ -> ctx["call_state"] == "outgoing" && (t.string("number").isBlank() || ctx["call_number"] == t.string("number")) },
                terms = listOf("拨号", "去电", "dial")),
            simple("device_unlocked", "设备解锁", "device", "🔓", "device_unlocked", terms = listOf("解锁", "unlock", "user_present")),
            simple("keyboard_open", "键盘弹出", "device", "⌨️", "keyboard_state", matcher = { _, ctx, _ -> ctx["keyboard"] == "open" }, terms = listOf("键盘", "弹出", "keyboard")),
            simple("keyboard_close", "键盘收起", "device", "⌨️", "keyboard_state", matcher = { _, ctx, _ -> ctx["keyboard"] == "closed" }, terms = listOf("键盘", "收起", "keyboard")),
            simple("nfc_on", "NFC 已开启", "connectivity", "📶", "nfc_state", edge = true, matcher = { _, ctx, _ -> ctx["nfc"] == "on" }, terms = listOf("NFC")),
            simple("nfc_off", "NFC 已关闭", "connectivity", "📶", "nfc_state", edge = true, matcher = { _, ctx, _ -> ctx["nfc"] == "off" }, terms = listOf("NFC")),
            simple("photo_taken", "拍了新照片", "media", "🖼️", "photo_taken", terms = listOf("照片", "拍照", "photo", "camera")),
            simple("quick_tile", "快捷设置磁贴被点击", "user_input", "🔲", "quick_tile", terms = listOf("磁贴", "快捷设置", "tile")),
            simple("screen_content", "屏幕出现文字", "app", "🔍", "window_content", listOf(FieldSpec("text", "文字", FieldType.Text, required = true)), edge = true, matcher = { t, _, state -> state.screenTextContains(t.string("text")) == true }, terms = listOf("屏幕", "文字", "内容", "screen", "content")),
            simple("sensor_shake", "摇晃设备", "sensor", "📳", "shake", terms = listOf("摇晃", "shake")),
            simple("significant_motion", "显著运动", "sensor", "🚶", "significant_motion", terms = listOf("运动", "motion")),
            simple("sensor_threshold", "传感器高于/低于", "sensor", "🌡️", "sensor_changed", listOf(FieldSpec("sensor", "传感器", FieldType.Choice(listOf(ChoiceOption("light_level", "环境光（lux）"), ChoiceOption("proximity", "距离（cm）"), ChoiceOption("acceleration", "加速度模长（m/s²）"))), default = "light_level"), FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"))), default = "above"), FieldSpec("value", "阈值", FieldType.Number, default = "100", required = true, help = "事件带原始读数 {light_level}（lux）{proximity}（cm）{acceleration}（m/s²）")), edge = true, matcher = { t, ctx, state ->
                // 事件带的是原始数值（proximity 是厘米）；退回实时状态时距离只有 near/far，比不了阈值
                val key = t.string("sensor")
                val raw = ctx[key]?.toDoubleOrNull() ?: state.settingValue(key)?.toDoubleOrNull() ?: return@simple false
                val target = t.string("value").toDoubleOrNull() ?: 0.0
                if (t.string("mode") == "above") raw > target else raw < target
            }, terms = listOf("传感器", "光照", "距离", "sensor")),
            simple("share_received", "收到分享（文本/文件）", "app", "🔁", "share_received", listOf(FieldSpec("type", "类型", FieldType.Choice(listOf(ChoiceOption("any", "任意"), ChoiceOption("text", "文本"), ChoiceOption("file", "文件"))), default = "any"), contains("contains", "内容包含")), matcher = { t, ctx, _ -> (t.string("type") == "any" || t.string("type") == ctx["share_type"]) && contains(ctx["share_text"], t.string("contains")) }, terms = listOf("分享", "接收", "share", "接收分享")),
            simple("sms_sent", "短信已发送", "call_sms", "💬", "sms_sent", listOf(FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["sms_sender"], t.string("number")) }, terms = listOf("短信", "发送", "sent")),
            simple("system_setting_changed", "系统设置项被修改", "device", "⚙️", "system_setting_changed", listOf(FieldSpec("namespace", "命名空间", FieldType.Choice(listOf(ChoiceOption("system", "System"), ChoiceOption("secure", "Secure"), ChoiceOption("global", "Global"), ChoiceOption("any", "任意"))), default = "system"), FieldSpec("key", "键（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> (t.string("namespace") == "any" || t.string("namespace") == ctx["namespace"]) && contains(ctx["key"], t.string("key")) }, terms = listOf("设置", "变化", "setting")),
            simple("toast_posted", "出现 Toast 提示", "app", "💬", "toast_posted", listOf(app, contains("text", "文字包含")), matcher = { t, ctx, _ -> contains(ctx["toast_package"], t.string("app")) && contains(ctx["toast_text"], t.string("text")) }, terms = listOf("toast", "提示")),
            simple("ui_click", "界面控件被点击", "app", "👆", "ui_click", listOf(app, contains("text", "控件文字包含")), matcher = { t, ctx, _ -> contains(ctx["click_package"], t.string("app")) && contains(ctx["click_text"], t.string("text")) }, terms = listOf("点击", "控件", "click")),
            simple("usb_tethering_on", "USB 网络共享已开启", "connectivity", "🔌", "tethering_state", edge = true, matcher = { _, ctx, _ -> ctx["usb"] == "true" }, terms = listOf("USB", "共享", "tethering")),
            simple("usb_tethering_off", "USB 网络共享已关闭", "connectivity", "🔌", "tethering_state", edge = true, matcher = { _, ctx, _ -> ctx["usb"] == "false" }, terms = listOf("USB", "共享", "tethering")),
            simple("key_pressed", "按键被按下", "user_input", "🎹", "key_pressed", listOf(FieldSpec("key", "按键", FieldType.Choice(listOf(ChoiceOption("volume_up", "音量+"), ChoiceOption("volume_down", "音量−"), ChoiceOption("media_play_pause", "播放/暂停"), ChoiceOption("media_next", "下一曲"), ChoiceOption("media_previous", "上一曲"), ChoiceOption("back", "返回"), ChoiceOption("any", "任意"))), default = "volume_up"), FieldSpec("long_press", "长按（连续按下≥3 次才算）", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false")), matcher = { t, ctx, _ -> (t.string("key") == "any" || t.string("key") == ctx["key"]) && (t.string("long_press") != "true" || (ctx["repeat"]?.toIntOrNull() ?: 0) >= 2) }, terms = listOf("按键", "音量", "volume", "key")),
            simple("webhook_received", "收到 Webhook（本机 HTTP）", "connectivity", "🌐", "webhook_received", listOf(FieldSpec("path", "路径包含（如 /api/xx，留空任意）", FieldType.Text), FieldSpec("secret", "密钥（请求头 X-Secret 或 ?secret=，留空不校验；触发器自己的密钥优先）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["webhook_path"], t.string("path")) }, terms = listOf("webhook", "http", "服务器", "api")),
            simple("weather", "天气指标高于/低于", "sensor", "🌤️", "weather_check", listOf(FieldSpec("metric", "指标", FieldType.Choice(listOf(ChoiceOption("temperature", "温度（℃）"), ChoiceOption("humidity", "湿度（%）"), ChoiceOption("wind_speed", "风速（km/h）"), ChoiceOption("precipitation", "降水量（mm）"), ChoiceOption("weather_code", "天气代码（WMO）"))), default = "temperature"), FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"), ChoiceOption("equals", "等于"))), default = "below"), FieldSpec("value", "阈值", FieldType.Number, default = "0", required = true)), edge = true, matcher = { t, _, state -> state.weatherValue(t.string("metric"))?.toDoubleOrNull()?.let { v -> val target = t.string("value").toDoubleOrNull() ?: 0.0; when (t.string("mode")) { "above" -> v > target; "below" -> v < target; else -> v == target } } == true }, terms = listOf("天气", "温度", "weather")),
            simple("location", "进入/离开位置", "device", "📍", "location_update", listOf(FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("enter", "进入"), ChoiceOption("exit", "离开"))), default = "enter"), FieldSpec("latitude", "纬度", FieldType.Text, default = "39.9", required = true), FieldSpec("longitude", "经度", FieldType.Text, default = "116.4", required = true), FieldSpec("radius", "半径（米）", FieldType.Number, default = "200", required = true)), edge = true, matcher = { t, ctx, _ ->
                val lat = ctx["latitude"]?.toDoubleOrNull() ?: return@simple false
                val lon = ctx["longitude"]?.toDoubleOrNull() ?: return@simple false
                val distance = ScheduleCalc.distanceMeters(lat, lon, t.string("latitude").toDoubleOrNull() ?: 0.0, t.string("longitude").toDoubleOrNull() ?: 0.0)
                val inside = distance <= (t.string("radius").toDoubleOrNull() ?: 200.0)
                inside == (t.string("mode") == "enter")
            }, terms = listOf("位置", "地理围栏", "经纬度", "location", "geofence")),
            simple("cell_tower", "连接到指定基站", "connectivity", "🗼", "cell_tower", listOf(FieldSpec("ids", "基站 ID（逗号分隔）", FieldType.Text, required = true)), edge = true, matcher = { t, ctx, _ -> ctx["cell_id"]?.let { id -> t.string("ids").split(',').any { it.trim() == id } } == true }, terms = listOf("基站", "cell", "tower")),
            simple("clipboard_changed", "剪贴板内容变化", "device", "📋", "clipboard_changed", listOf(contains("contains", "内容包含")), matcher = { t, ctx, _ -> contains(ctx["clipboard_text"], t.string("contains")) }, terms = listOf("剪贴板", "clipboard")),
            simple("file_changed", "文件/目录被修改", "app", "📄", "file_changed", listOf(FieldSpec("path", "路径（相对=应用外部文件目录）", FieldType.Text, required = true)), matcher = { t, ctx, _ -> contains(ctx["file_path"], t.string("path")) }, terms = listOf("文件", "变化", "file", "watch")),
            simple("fingerprint_gesture", "指纹手势", "user_input", "👆", "fingerprint_gesture", listOf(FieldSpec("gesture", "手势", FieldType.Choice(listOf(ChoiceOption("any", "任意"), ChoiceOption("swipe_up", "上滑"), ChoiceOption("swipe_down", "下滑"), ChoiceOption("swipe_left", "左滑"), ChoiceOption("swipe_right", "右滑"))), default = "any")), matcher = { t, ctx, _ -> t.string("gesture") == "any" || t.string("gesture") == ctx["gesture"] }, terms = listOf("指纹", "手势", "fingerprint")),
            simple("calendar_event", "日历事件即将/正在开始", "time", "📅", "calendar_event", listOf(contains("title", "标题包含")), matcher = { t, ctx, _ -> contains(ctx["event_title"], t.string("title")) }, terms = listOf("日历", "事件", "calendar")),
            simple("intent_received", "收到指定 Intent 广播", "app", "📨", "intent_received", listOf(FieldSpec("action", "Action（隐式广播必须填写才会动态注册接收器；留空只匹配显式发给本应用的广播）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["intent_action"], t.string("action")) }, terms = listOf("intent", "广播", "broadcast")),
            simple("locale_plugin", "Locale/Tasker 插件触发", "app", "🧩", "locale_plugin", terms = listOf("插件", "tasker", "locale")),
            simple("invoked_by", "被指定方式调用", "app", "▶️", "invoked", listOf(FieldSpec("source", "来源", FieldType.Choice(listOf(ChoiceOption("any", "任意"), ChoiceOption("scene", "场景按钮"), ChoiceOption("floating_button", "悬浮按钮"), ChoiceOption("floating_text", "悬浮文字点击"), ChoiceOption("floating_text_long_click", "悬浮文字长按"), ChoiceOption("bubble", "气泡"), ChoiceOption("option_dialog", "选择对话框"), ChoiceOption("overlay_dialog", "叠层对话框"), ChoiceOption("notification", "通知按钮"), ChoiceOption("animation_overlay", "动画叠层点击"), ChoiceOption("test_run", "试运行"), ChoiceOption("widget", "小部件按钮"), ChoiceOption("power_menu", "电源菜单设备控制"), ChoiceOption("drawer", "抽屉"))), default = "any")), matcher = { t, ctx, _ -> t.string("source") == "any" || t.string("source") == ctx["invoked_by"] }, terms = listOf("调用", "invoked", "来源")),
            simple("shortcut_pressed", "桌面快捷方式被点击", "user_input", "🔗", "shortcut_pressed", listOf(FieldSpec("shortcut", "快捷方式 ID（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["shortcut"], t.string("shortcut")) }, terms = listOf("快捷方式", "shortcut")),
            simple("media_track_changed", "播放的曲目变化", "media", "🎵", "media_track_changed", listOf(contains("contains", "曲目包含")), matcher = { t, ctx, _ -> contains(ctx["track"], t.string("contains")) }, terms = listOf("音乐", "曲目", "track", "spotify")),
            simple("music_playing", "音乐正在播放", "media", "🎵", "music_active", edge = true, matcher = { _, ctx, _ -> ctx["music_active"] == "true" }, terms = listOf("音乐", "播放", "music")),
            simple("music_stopped", "音乐停止播放", "media", "🎵", "music_active", edge = true, matcher = { _, ctx, _ -> ctx["music_active"] == "false" }, terms = listOf("音乐", "停止", "music")),
            simple("microphone_recording", "麦克风开始录音", "media", "🎙️", "microphone_recording", matcher = { _, ctx, _ -> ctx["recording"] == "true" }, terms = listOf("麦克风", "录音", "microphone")),
            simple("microphone_idle", "麦克风录音结束", "media", "🎙️", "microphone_recording", matcher = { _, ctx, _ -> ctx["recording"] == "false" }, terms = listOf("麦克风", "录音", "microphone")),
            simple("variable_changed", "全局变量变化", "variables", "📝", "variable_changed", listOf(FieldSpec("name", "变量名（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["variable_name"], t.string("name")) }, terms = listOf("变量", "变化", "variable")),
            simple("sim_changed", "SIM 卡变化", "connectivity", "SIM", "sim_changed", terms = listOf("SIM", "卡")),
            simple("overlay_shown", "场景/悬浮文字显示或隐藏", "app", "🗨", "overlay_shown", listOf(FieldSpec("kind", "类型", FieldType.Choice(listOf(ChoiceOption("scene", "场景"), ChoiceOption("floating_text", "悬浮文字"))), default = "scene"), FieldSpec("state", "状态", FieldType.Choice(onOff.map { ChoiceOption(it.id, if (it.id == "on") "显示" else "隐藏") }), default = "on")), matcher = { t, ctx, _ -> t.string("kind") == ctx["kind"] && (t.string("state") == "on") == (ctx["shown"] == "true") }, terms = listOf("场景", "悬浮", "显示")),
            // MacroDroid 的 AppActivityLaunchedTrigger：按 Activity 类名匹配（包含/正则），有「启动/关闭」两个选项，按类名去重。
            // 启动：应用打开事件或同应用内 Activity 切换事件里的新类名；关闭：应用关闭事件或切走时的旧类名
            simple(
                "app_activity_launched", "指定 Activity 启动/关闭", "app", "📱", "foreground_app",
                listOf(
                    FieldSpec("activity", "Activity 类名（包含）", FieldType.Text, required = true),
                    FieldSpec("state", "状态", FieldType.Choice(listOf(ChoiceOption("launched", "启动"), ChoiceOption("closed", "关闭"))), default = "launched"),
                ),
                matcher = { t, ctx, _ ->
                    val target = t.string("activity")
                    if (t.string("state", "launched") == "closed") {
                        when (ctx["app_event"]) {
                            "closed" -> contains(ctx["activity_class"], target)
                            "activity_launched" -> contains(ctx["previous_activity_class"], target) && !contains(ctx["activity_class"], target)
                            else -> false
                        }
                    } else {
                        ctx["app_event"] in setOf("opened", "activity_launched") && contains(ctx["activity_class"], target)
                    }
                },
                terms = listOf("activity", "界面", "打开", "activity launched"),
            ),
            simple("data_sms_received", "收到数据短信（端口）", "call_sms", "💬", "data_sms_received", listOf(FieldSpec("port", "端口", FieldType.Number, default = "1600", required = true), FieldSpec("number", "号码（包含，留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> ctx["port"] == t.string("port") && contains(ctx["sms_sender"], t.string("number")) }, terms = listOf("数据短信", "data sms", "端口")),
            // 第七批
            simple("stopwatch", "秒表到达时间", "time", "⏱", "stopwatch_check", listOf(FieldSpec("name", "秒表名", FieldType.Text, default = "default"), FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("above", "超过"), ChoiceOption("below", "低于"))), default = "above"), FieldSpec("seconds", "秒数", FieldType.Number, default = "60", required = true)), edge = true, matcher = { t, _, state ->
                val elapsed = dev.niza.macrorestore.common.Stopwatches.elapsedMs(t.string("name").ifBlank { "default" }, state.now()) / 1000.0
                val target = t.string("seconds").toDoubleOrNull() ?: 60.0
                if (t.string("mode") == "above") elapsed > target else elapsed < target
            }, terms = listOf("秒表", "stopwatch", "计时")),
            simple("bluetooth_beacon", "发现蓝牙信标", "connectivity", "📡", "beacon_seen", listOf(FieldSpec("address", "MAC 地址（留空任意）", FieldType.Text), FieldSpec("name", "设备名包含（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["beacon_address"], t.string("address")) && contains(ctx["beacon_name"], t.string("name")) }, terms = listOf("蓝牙", "信标", "BLE", "beacon", "ibeacon")),
            simple("email_received", "收到邮件", "app", "✉️", "notification_posted", listOf(FieldSpec("app", "邮件应用（留空=常见邮件应用）", FieldType.App)), matcher = { t, ctx, _ ->
                val pkg = ctx["notif_package"].orEmpty()
                val wanted = t.string("app")
                val known = listOf("com.google.android.gm", "com.microsoft.office.outlook", "com.fsck.k9", "com.tencent.androidqqmail", "com.yahoo.mobile.client.android.mail", "com.sony.email", "org.kman.AquaMail")
                (if (wanted.isBlank()) pkg in known else pkg == wanted)
            }, terms = listOf("邮件", "邮箱", "email", "mail")),
            simple("recent_apps", "打开最近任务", "user_input", "▦", "recent_apps", terms = listOf("最近", "任务", "多任务", "recent")),
            simple("drawer_open", "抽屉被打开", "app", "📋", "drawer_state", matcher = { _, ctx, _ -> ctx["drawer"] == "open" }, terms = listOf("抽屉", "drawer")),
            simple("drawer_close", "抽屉被关闭", "app", "📋", "drawer_state", matcher = { _, ctx, _ -> ctx["drawer"] == "closed" }, terms = listOf("抽屉", "drawer")),
            simple("logcat_line", "日志出现某行", "device", "📜", "logcat_line", listOf(FieldSpec("contains", "包含文字", FieldType.Text, required = true)), matcher = { t, ctx, _ -> contains(ctx["log_line"], t.string("contains")) }, terms = listOf("日志", "logcat", "系统日志")),
            simple("user_activity", "用户活动变化", "sensor", "🚶", "user_activity", listOf(FieldSpec("activity", "活动", FieldType.Choice(listOf(ChoiceOption("any", "任意"), ChoiceOption("still", "静止"), ChoiceOption("on_foot", "步行"), ChoiceOption("running", "跑步"), ChoiceOption("on_bicycle", "骑车"), ChoiceOption("in_vehicle", "乘车"), ChoiceOption("tilting", "倾斜"))), default = "any")), edge = true, matcher = { t, ctx, _ -> t.string("activity") == "any" || t.string("activity") == ctx["activity"] }, terms = listOf("活动", "步行", "跑步", "骑车", "驾驶", "activity", "motion")),
            // 第八批：设备管理器、无障碍推断、截图通知+OCR、Wear/Pebble 手机侧、Shizuku、工作资料、打开链接/文件
            simple("failed_login", "解锁失败（设备管理器）", "device", "🔐", "failed_login", terms = listOf("解锁", "失败", "密码", "login", "device admin")),
            simple("power_menu", "长按电源键菜单弹出", "user_input", "⏻", "power_menu", terms = listOf("电源", "长按", "菜单", "power")),
            simple("assistant_activated", "语音助手被唤起", "user_input", "🧠", "assistant_activated", terms = listOf("助手", "Google", "Assistant", "长按主页")),
            simple("swipe", "界面上滑动", "user_input", "👋", "swipe", listOf(FieldSpec("direction", "方向", FieldType.Choice(listOf(ChoiceOption("any", "任意"), ChoiceOption("up", "上滑"), ChoiceOption("down", "下滑"), ChoiceOption("left", "左滑"), ChoiceOption("right", "右滑"))), default = "any")), matcher = { t, ctx, _ -> t.string("direction") == "any" || t.string("direction") == ctx["direction"] }, terms = listOf("滑动", "swipe", "滚动")),
            simple("screenshot_taken", "系统截图完成（内容经 OCR）", "media", "📸", "screenshot_taken", listOf(contains("contains", "截图文字包含（留空任意）")), matcher = { t, ctx, _ -> contains(ctx["screenshot_text"], t.string("contains")) }, terms = listOf("截图", "内容", "OCR", "screenshot")),
            simple("wear_message", "手表发来消息（Wear OS）", "connectivity", "⌚", "wear_message", listOf(FieldSpec("path", "路径包含（留空任意）", FieldType.Text), contains("payload", "内容包含")), matcher = { t, ctx, _ -> contains(ctx["wear_path"], t.string("path")) && contains(ctx["wear_payload"], t.string("payload")) }, terms = listOf("手表", "Wear", "wear", "消息")),
            simple("wear_data", "手表数据项变化（含表盘点击）", "connectivity", "⌚", "wear_data", listOf(FieldSpec("path", "路径包含（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["wear_path"], t.string("path")) }, terms = listOf("手表", "Wear", "表盘", "complication", "数据")),
            simple("pebble_message", "Pebble 手表发来 AppMessage", "connectivity", "⌚", "pebble_message", listOf(FieldSpec("uuid", "手表应用 UUID（宏里配置后自动注册接收器）", FieldType.Text, required = true)), edge = false, matcher = { t, _, _ -> t.string("uuid").isNotBlank() }, terms = listOf("Pebble", "手表", "AppMessage")),
            simple("shizuku_started", "Shizuku 服务已连接", "device", "🧩", "shizuku_state", edge = true, matcher = { _, ctx, _ -> ctx["available"] == "true" }, terms = listOf("Shizuku", "ADB", "启动")),
            simple("shizuku_stopped", "Shizuku 服务已断开", "device", "🧩", "shizuku_state", edge = true, matcher = { _, ctx, _ -> ctx["available"] == "false" }, terms = listOf("Shizuku", "ADB", "停止")),
            simple("work_profile_on", "工作资料已开启", "device", "💼", "work_profile_state", edge = true, matcher = { _, ctx, _ -> ctx["work_profile_on"] == "true" }, terms = listOf("工作", "资料", "work profile")),
            simple("work_profile_off", "工作资料已关闭", "device", "💼", "work_profile_state", edge = true, matcher = { _, ctx, _ -> ctx["work_profile_on"] == "false" }, terms = listOf("工作", "资料", "work profile")),
            simple("link_opened", "链接被打开（选择本应用打开时）", "app", "🔗", "link_opened", listOf(FieldSpec("url", "URL 包含（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["open_uri"], t.string("url")) }, terms = listOf("链接", "网址", "打开", "link", "url")),
            simple("file_opened", "文件被打开（选择本应用打开时）", "app", "📄", "file_opened", listOf(FieldSpec("path", "URI 包含（留空任意）", FieldType.Text)), matcher = { t, ctx, _ -> contains(ctx["open_uri"], t.string("path")) }, terms = listOf("文件", "打开", "file", "open")),
            // 第十批（语义对齐审计）：NFC 标签、系统日志、MCP、连按电源键、每周某天、蓝牙设备连接
            simple("nfc_tag", "NFC 标签", "connectivity", "📶", "nfc_tag", listOf(contains("tag_name", "标签名包含（留空任意）")), matcher = { t, ctx, _ -> contains(ctx["tag_name"], t.string("tag_name")) }, terms = listOf("NFC", "标签", "tag")),
            simple("system_log", "系统日志出现条目", "device", "📋", "system_log", listOf(contains("text", "日志文字"), FieldSpec("mode", "匹配方式", FieldType.Choice(listOf(ChoiceOption("contains", "包含"), ChoiceOption("matches", "完全相同"))), default = "contains"), FieldSpec("regex", "正则表达式", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false"), FieldSpec("ignore_case", "忽略大小写", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "true")), matcher = { t, ctx, _ -> SystemLogMatcher.matches(ctx["log_text"].orEmpty(), t.string("text"), t.string("mode", "contains"), t.string("regex") == "true", t.string("ignore_case") != "false") }, terms = listOf("日志", "系统日志", "log")),
            simple("mcp_tool", "AI 工具 (MCP)", "app", "🤖", "mcp_request", listOf(FieldSpec("tool_name", "工具名（英文、唯一）", FieldType.Text, required = true), FieldSpec("description", "工具描述（给 AI 看）", FieldType.Text), FieldSpec("parameters", "参数 JSON Schema", FieldType.Text, default = "{\"type\":\"object\",\"properties\":{}}"), FieldSpec("wait_response", "等「HTTP 应答」动作返回结果", FieldType.Choice(listOf(ChoiceOption("true", "是"), ChoiceOption("false", "否"))), default = "true"), FieldSpec("response_text", "不等应答时直接返回的文本", FieldType.Text, default = "已执行")), matcher = { t, ctx, _ -> contains(ctx["mcp_tool"], t.string("tool_name")) }, terms = listOf("MCP", "AI", "工具", "大模型", "agent")),
            simple("power_button_presses", "连按电源键", "user_input", "⏻", "power_button_presses", listOf(FieldSpec("count", "按压次数（2-5，3.5 秒内）", FieldType.Number, default = "3", required = true)), matcher = { t, ctx, _ -> t.int("count", 3).toString() == ctx["presses"] }, terms = listOf("电源", "连按", "power")),
            simple("day_of_week", "每周某天", "time", "📅", "day_of_week", listOf(FieldSpec("days", "星期", FieldType.DaysOfWeek, default = "1,7", required = true), FieldSpec("months", "月份（1-12，逗号分隔，留空 = 全年）", FieldType.Text), FieldSpec("time", "时间", FieldType.Time, default = "09:00", required = true)), matcher = { t, ctx, _ -> ctx.triggerGuid == t.guid }, terms = listOf("星期", "每周", "weekday")),
            simple("bluetooth_device_connected", "蓝牙设备连接/断开", "connectivity", "🎧", "bluetooth_device", listOf(FieldSpec("state", "事件", FieldType.Choice(listOf(ChoiceOption("connected", "已连接"), ChoiceOption("disconnected", "已断开"), ChoiceOption("any", "任意"))), default = "connected"), contains("address", "MAC 地址包含（留空任意）"), contains("name", "设备名包含（留空任意）")), matcher = { t, ctx, _ -> (t.string("state") == "any" || t.string("state") == ctx["bt_state"]) && contains(ctx["bt_address"], t.string("address")) && contains(ctx["bt_name"], t.string("name")) }, terms = listOf("蓝牙", "设备", "连接", "bluetooth")),
        )
    }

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
            // 到点由 AlarmReceiver 按触发器类型派发（AlarmScheduler 算日出日落时刻排闹钟），事件类型就是自己的 typeId
            eventTypes = event("sunrise_sunset"), matcher = { trigger, ctx, _ -> ctx.triggerGuid == trigger.guid },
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

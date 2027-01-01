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
    ) + stateConstraints() + extraConstraints() + environmentConstraints()

    /** 第六批：读更多设备状态、调用方式、比较与定位类约束。 */
    private fun environmentConstraints(): List<ConstraintInfo> {
        val above = listOf(ChoiceOption("above", "高于"), ChoiceOption("below", "低于"))
        fun one(id: String, name: String, category: String, icon: String, fields: List<FieldSpec> = emptyList(), evaluate: (Constraint, ExecutionContext) -> Boolean, terms: List<String>) =
            ConstraintInfo(typeId = id, name = name, category = category, icon = icon, fields = fields, evaluate = evaluate, searchTerms = terms)
        fun compareNumbers(a: String, b: String, mode: String): Boolean {
            val left = a.trim().toDoubleOrNull()
            val right = b.trim().toDoubleOrNull()
            return if (left != null && right != null) {
                when (mode) { "greater" -> left > right; "less" -> left < right; "equals" -> left == right; "not_equals" -> left != right; else -> a.contains(b, ignoreCase = true) }
            } else {
                when (mode) { "greater" -> false; "less" -> false; "equals" -> a.equals(b, ignoreCase = true); "not_equals" -> !a.equals(b, ignoreCase = true); else -> a.contains(b, ignoreCase = true) }
            }
        }
        return listOf(
            one("accessibility_service", "无障碍服务已启用", "device", "♿", evaluate = { _, exec -> exec.state.accessibilityServiceEnabled() }, terms = listOf("无障碍", "accessibility")),
            one("app_enabled", "应用已启用", "app", "🚫", listOf(FieldSpec("app", "应用", FieldType.App, required = true)), { c, exec -> exec.state.appEnabled(c.string("app")) == true }, listOf("应用", "启用")),
            one("app_installed", "应用已安装", "app", "📦", listOf(FieldSpec("app", "应用", FieldType.App, required = true)), { c, exec -> exec.state.appInstalled(c.string("app")) == true }, listOf("应用", "安装")),
            one("calendar_busy", "日历有进行中的事件", "time", "📅", evaluate = { _, exec -> exec.state.calendarBusy() == true }, terms = listOf("日历", "忙", "calendar")),
            one("category_enabled", "分类里所有宏已启用", "variables", "🗂", listOf(FieldSpec("category", "分类名", FieldType.Text, required = true)), { c, exec -> exec.state.categoryEnabled(c.string("category")) == true }, listOf("分类", "启用")),
            one("cell_tower", "连接到指定基站", "connectivity", "🗼", listOf(FieldSpec("ids", "基站 ID（逗号分隔）", FieldType.Text, required = true)), { c, exec -> exec.state.cellTowerId()?.let { id -> c.string("ids").split(',').any { it.trim() == id } } == true }, listOf("基站", "cell")),
            one("clipboard_contains", "剪贴板包含", "device", "📋", listOf(FieldSpec("text", "文字", FieldType.Text, required = true)), { c, exec -> exec.state.clipboardText()?.contains(c.string("text"), ignoreCase = true) == true }, listOf("剪贴板", "clipboard")),
            one(
                "compare_value", "比较变量/值", "variables", "⚖️",
                listOf(
                    FieldSpec("a", "左值（支持 {变量}）", FieldType.Text, required = true),
                    FieldSpec("operator", "关系", FieldType.Choice(listOf(ChoiceOption("equals", "等于"), ChoiceOption("not_equals", "不等于"), ChoiceOption("contains", "包含"), ChoiceOption("greater", "大于"), ChoiceOption("less", "小于"), ChoiceOption("empty", "为空"), ChoiceOption("not_empty", "不为空"))), default = "equals"),
                    FieldSpec("b", "右值（支持 {变量}）", FieldType.Text),
                ),
                { c, exec ->
                    val a = exec.magic(c.string("a"))
                    val b = exec.magic(c.string("b"))
                    when (c.string("operator")) {
                        "empty" -> a.isBlank()
                        "not_empty" -> a.isNotBlank()
                        else -> compareNumbers(a, b, c.string("operator"))
                    }
                },
                listOf("比较", "变量", "compare", "等于"),
            ),
            one("overlay_visible", "场景/悬浮件正在显示", "app", "🗨", listOf(FieldSpec("tag", "标识（如 scene:default、fab、dim、text:default）", FieldType.Text, default = "fab")), { c, _ -> dev.niza.macrorestore.overlay.OverlayManager.has(c.string("tag").ifBlank { "fab" }) }, listOf("场景", "悬浮", "overlay")),
            one(
                "geofence", "在位置范围内", "device", "📍",
                listOf(FieldSpec("latitude", "纬度", FieldType.Text, default = "39.9", required = true), FieldSpec("longitude", "经度", FieldType.Text, default = "116.4", required = true), FieldSpec("radius", "半径（米）", FieldType.Number, default = "200", required = true)),
                { c, exec -> exec.state.lastLocation()?.let { (lat, lon) -> ScheduleCalc.distanceMeters(lat, lon, c.string("latitude").toDoubleOrNull() ?: 0.0, c.string("longitude").toDoubleOrNull() ?: 0.0) <= (c.string("radius").toDoubleOrNull() ?: 200.0) } == true },
                listOf("位置", "围栏", "geofence"),
            ),
            one("is_rooted", "设备已 root", "device", "🧰", evaluate = { _, exec -> exec.state.isRooted() == true }, terms = listOf("root", "超级权限")),
            one("adb_granted", "已授予 ADB 权限", "device", "🛠", evaluate = { _, exec -> exec.state.adbGranted() }, terms = listOf("ADB", "WRITE_SECURE_SETTINGS")),
            one("keyboard_showing", "键盘正在显示", "device", "⌨️", evaluate = { _, exec -> exec.state.keyboardVisible() }, terms = listOf("键盘", "keyboard")),
            one(
                "last_run_time", "上次运行距今", "variables", "⏱",
                listOf(FieldSpec("macro_id", "宏（留空=本宏）", FieldType.Macro), FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("within", "在 N 分钟内运行过"), ChoiceOption("ago", "已超过 N 分钟没运行"))), default = "within"), FieldSpec("minutes", "分钟", FieldType.Number, default = "10", required = true)),
                { c, exec ->
                    val id = c.string("macro_id").ifBlank { exec.macro.id }
                    val last = exec.state.lastRunTime(id)
                    if (last == null) c.string("mode") == "ago" else {
                        val diff = (exec.state.now() - last) / 60_000
                        val minutes = c.string("minutes").toLongOrNull() ?: 10
                        if (c.string("mode") == "within") diff <= minutes else diff >= minutes
                    }
                },
                listOf("上次", "运行", "last run"),
            ),
            one("launcher_foreground", "桌面在前台", "app", "🏠", evaluate = { _, exec -> exec.state.launcherForeground() }, terms = listOf("桌面", "launcher")),
            one(
                "invocation_method", "调用方式", "variables", "▶️",
                listOf(FieldSpec("method", "方式", FieldType.Choice(listOf(ChoiceOption("manual", "手动/试运行"), ChoiceOption("test_run", "试运行"), ChoiceOption("run_macro", "被「运行宏」或界面调用"), ChoiceOption("trigger", "由触发器触发"))), default = "trigger")),
                { c, exec ->
                    val invoked = exec.triggerContext["invoked_by"]
                    when (c.string("method")) {
                        "manual" -> exec.triggerContext.eventType == "manual" && invoked != "test_run"
                        "test_run" -> invoked == "test_run"
                        "run_macro" -> exec.triggerContext.eventType == "invoked"
                        else -> exec.triggerContext.eventType != "manual" && exec.triggerContext.eventType != "invoked"
                    }
                },
                listOf("调用", "方式", "invocation", "手动", "试运行"),
            ),
            one("trigger_that_invoked", "由指定触发器调用", "variables", "🎯", listOf(FieldSpec("trigger_guid", "触发器 GUID", FieldType.Text, required = true)), { c, exec -> exec.trigger?.guid == c.string("trigger_guid") }, listOf("触发器", "调用")),
            one("microphone_recording", "麦克风正在录音", "media", "🎙️", evaluate = { _, exec -> exec.state.microphoneRecording() }, terms = listOf("麦克风", "录音")),
            one("mode", "当前模式", "variables", "🔄", listOf(FieldSpec("mode", "模式名", FieldType.Text, required = true)), { c, exec -> exec.resolve("mode")?.equals(c.string("mode"), ignoreCase = true) == true }, listOf("模式", "mode")),
            one("music_active", "音乐正在播放", "media", "🎵", evaluate = { _, exec -> exec.state.musicActive() }, terms = listOf("音乐", "播放", "music")),
            one("notification_present", "存在某应用/标题的通知", "notification", "🔔", listOf(FieldSpec("match", "包名或标题包含", FieldType.Text, required = true)), { c, exec -> exec.state.notificationPresent(c.string("match")) == true }, listOf("通知", "存在")),
            one("phone_ringing", "电话正在响铃", "call_sms", "📞", evaluate = { _, _ -> dev.niza.macrorestore.triggers.CallState.ringing }, terms = listOf("来电", "响铃")),
            one(
                "sensor_value", "传感器高于/低于", "sensor", "🌡️",
                listOf(FieldSpec("sensor", "传感器", FieldType.Choice(listOf(ChoiceOption("light_level", "环境光（lux）"), ChoiceOption("proximity", "距离（cm）"), ChoiceOption("acceleration", "加速度模长（m/s²）"))), default = "light_level"), FieldSpec("mode", "条件", FieldType.Choice(above), default = "above"), FieldSpec("value", "阈值", FieldType.Number, default = "100", required = true)),
                { c, exec ->
                    val raw = exec.state.settingValue(c.string("sensor"))?.toDoubleOrNull() ?: return@one false
                    val target = c.string("value").toDoubleOrNull() ?: 0.0
                    if (c.string("mode") == "above") raw > target else raw < target
                },
                listOf("传感器", "光照", "sensor"),
            ),
            one(
                "stopwatch", "秒表读数", "variables", "⏱",
                listOf(FieldSpec("name", "秒表名", FieldType.Text, default = "default"), FieldSpec("mode", "条件", FieldType.Choice(above), default = "above"), FieldSpec("seconds", "秒数", FieldType.Number, default = "60", required = true)),
                { c, exec ->
                    val elapsed = dev.niza.macrorestore.common.Stopwatches.elapsedMs(c.string("name").ifBlank { "default" }, exec.state.now()) / 1000.0
                    val target = c.string("seconds").toDoubleOrNull() ?: 60.0
                    if (c.string("mode") == "above") elapsed > target else elapsed < target
                },
                listOf("秒表", "stopwatch"),
            ),
            one(
                "system_setting", "系统设置项等于", "device", "⚙️",
                listOf(FieldSpec("namespace", "命名空间", FieldType.Choice(listOf(ChoiceOption("system", "System"), ChoiceOption("secure", "Secure"), ChoiceOption("global", "Global"))), default = "system"), FieldSpec("key", "键", FieldType.Text, required = true), FieldSpec("value", "值", FieldType.Text, required = true)),
                { c, exec -> exec.state.rawSetting(c.string("namespace"), c.string("key"))?.equals(c.string("value"), ignoreCase = true) == true },
                listOf("设置", "setting", "secure"),
            ),
            one("trigger_enabled", "某触发器已启用", "variables", "🎯", listOf(FieldSpec("macro_id", "宏", FieldType.Macro, required = true), FieldSpec("trigger_guid", "触发器 GUID", FieldType.Text, required = true)), { c, exec -> exec.state.triggerEnabled(c.string("macro_id"), c.string("trigger_guid")) == true }, listOf("触发器", "启用")),
            one("usb_tethering", "USB 网络共享已开启", "connectivity", "🔌", evaluate = { _, exec -> exec.state.usbTethering() == true }, terms = listOf("USB", "共享", "tethering")),
            one("media_track", "当前曲目包含", "media", "🎵", listOf(FieldSpec("text", "文字", FieldType.Text, required = true)), { c, exec -> exec.state.mediaTrack()?.contains(c.string("text"), ignoreCase = true) == true }, listOf("曲目", "音乐", "track")),
            one("drawer_open", "抽屉已打开", "app", "📋", evaluate = { _, _ -> dev.niza.macrorestore.common.SpeechState.drawerOpen }, terms = listOf("抽屉", "drawer")),
            one("speaking_text", "正在语音播报", "media", "🗣", evaluate = { _, exec -> exec.state.speakingText() }, terms = listOf("播报", "TTS", "语音")),
            one(
                "logic", "逻辑组合（AND/OR/XOR/NOT）", "variables", "🧠",
                listOf(
                    FieldSpec("a", "条件 A（表达式，可空=视为真）", FieldType.Text, help = "例：{battery_level} < 20"),
                    FieldSpec("b", "条件 B（表达式）", FieldType.Text),
                    FieldSpec("c", "条件 C（表达式）", FieldType.Text),
                    FieldSpec("logic", "组合式（用 a、b、c 与 && || ^^ ! 和括号）", FieldType.Text, default = "a && b", required = true, help = "例：a && (b || !c)；异或写成 a ^^ b"),
                ),
                { c, exec ->
                    var expression = c.string("logic")
                    listOf("a", "b", "c").forEach { key ->
                        val sub = c.string(key).trim()
                        val value = if (sub.isBlank()) "true" else if (runCatching { exec.evaluate(sub) }.getOrDefault(false)) "true" else "false"
                        expression = expression.replace(Regex("\\b$key\\b"), value)
                    }
                    exec.evaluate(expression)
                },
                listOf("逻辑", "组合", "AND", "OR", "XOR", "异或", "NOT", "logic"),
            ),
            // 第八批
            // 原版 QuickTileStateConstraint：某个快捷图块处于 开/关/未激活（状态由「设置快捷设置磁贴状态」动作写）。原来映射成「磁贴已添加」——
            // sysui_qs_tiles 对 targetSdk≥34 不可读、cmd statusbar add-tile 也不回调 onTileAdded，判定不可靠（2027-01-01 约束扫测抓到）
            one(
                "quick_tile_state", "快捷图块状态", "app", "🔲",
                listOf(
                    FieldSpec("tile", "磁贴", FieldType.Choice(listOf(ChoiceOption("1", "磁贴 1"), ChoiceOption("2", "磁贴 2"), ChoiceOption("3", "磁贴 3"))), default = "1"),
                    FieldSpec("state", "状态", FieldType.Choice(listOf(ChoiceOption("on", "开"), ChoiceOption("off", "关"), ChoiceOption("inactive", "未激活"))), default = "on"),
                ),
                { c, exec -> exec.state.quickTileState(c.string("tile", "1").toIntOrNull() ?: 1) == c.string("state", "on") },
                listOf("磁贴", "快捷设置", "图块", "tile"),
            ),
            one("quick_tile_pressed", "快捷图块刚被点击（1 秒内）", "app", "🔲", evaluate = { _, _ -> dev.niza.macrorestore.triggers.QuickTiles.pressed }, terms = listOf("磁贴", "点击", "tile")),
            one("shizuku_available", "Shizuku 服务可用", "device", "🧩", evaluate = { _, _ -> dev.niza.macrorestore.common.ShizukuBridge.isAvailable() }, terms = listOf("Shizuku", "ADB")),
            one("work_profile_on", "工作资料已开启", "device", "💼", evaluate = { _, exec -> exec.state.workProfileOn() == true }, terms = listOf("工作", "资料", "work profile")),
            one("device_admin_active", "本应用是启用的设备管理器", "device", "🛡", evaluate = { _, exec -> exec.state.deviceAdminActive() }, terms = listOf("设备管理器", "admin")),
            // 第九批
            one("camera_circle_showing", "相机圈叠层显示中", "app", "⭕", evaluate = { _, _ -> dev.niza.macrorestore.overlay.OverlayManager.has("camera_circle") }, terms = listOf("相机", "圈", "叠层", "camera", "circle")),
            one("pebble_connected", "Pebble 手表已连接", "connectivity", "⌚", fields = listOf(FieldSpec("mode", "条件", FieldType.Choice(listOf(ChoiceOption("connected", "已连接"), ChoiceOption("disconnected", "未连接"))), default = "connected")), evaluate = { c, exec -> (exec.state.pebbleConnected() == true) == (c.string("mode", "connected") == "connected") }, terms = listOf("Pebble", "手表", "watch")),
        )
    }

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

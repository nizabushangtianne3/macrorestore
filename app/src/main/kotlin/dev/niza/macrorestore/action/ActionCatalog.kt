package dev.niza.macrorestore.action
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.SettingKind
import dev.niza.macrorestore.common.SettingSpecs

/**
 * 动作目录。控制流动作（If/Else/End If、Repeat/End Repeat、Stop）只在这里登记角色，由引擎执行；
 * 其余动作的执行在 app 的 ActionExecutor 里按 typeId 分派。
 */
object ActionCatalog {
    fun all(): List<ActionInfo> = listOf(
        ActionInfo(
            typeId = "if", name = "If（条件）", category = "control_flow", icon = "↳",
            fields = listOf(
                FieldSpec(
                    key = "condition", label = "条件表达式", type = FieldType.Text, required = true,
                    help = "例：{battery_level} <= 20 && {power_connected} == false",
                ),
            ),
            controlFlow = ControlFlow.If,
            searchTerms = listOf("条件", "判断", "if", "分支"),
        ),
        ActionInfo(typeId = "else", name = "Else（否则）", category = "control_flow", icon = "↳", controlFlow = ControlFlow.Else, searchTerms = listOf("否则", "else")),
        ActionInfo(typeId = "end_if", name = "End If（结束条件）", category = "control_flow", icon = "↳", controlFlow = ControlFlow.EndIf, searchTerms = listOf("结束", "endif")),
        ActionInfo(
            typeId = "repeat_start", name = "Repeat 开始（循环）", category = "control_flow", icon = "🔁",
            fields = listOf(FieldSpec("count", "循环次数", FieldType.Number, default = "3", required = true, help = "循环体内可用 {loop_index} 取当前次数")),
            controlFlow = ControlFlow.RepeatStart,
            searchTerms = listOf("循环", "重复", "loop", "for"),
        ),
        ActionInfo(typeId = "repeat_end", name = "Repeat 结束", category = "control_flow", icon = "🔁", controlFlow = ControlFlow.RepeatEnd, searchTerms = listOf("循环", "loop")),
        ActionInfo(typeId = "stop_macro", name = "停止当前宏", category = "control_flow", icon = "⏹", controlFlow = ControlFlow.Stop, searchTerms = listOf("停止", "终止", "stop", "cancel")),
        ActionInfo(
            typeId = "wait", name = "等待", category = "control_flow", icon = "⏳",
            fields = listOf(
                FieldSpec("duration", "时长", FieldType.Number, default = "5", required = true),
                FieldSpec("unit", "单位", FieldType.Choice(listOf(ChoiceOption("seconds", "秒"), ChoiceOption("minutes", "分钟"))), default = "seconds"),
            ),
            searchTerms = listOf("等待", "延时", "wait", "delay"),
        ),
        ActionInfo(
            typeId = "toast", name = "显示 Toast 提示", category = "notification", icon = "💬",
            fields = listOf(
                FieldSpec("message", "内容", FieldType.Text, required = true, help = "支持 {变量}，如 {sms_sender} 发来：{sms_body}"),
                FieldSpec("duration", "时长", FieldType.Choice(listOf(ChoiceOption("short", "短"), ChoiceOption("long", "长"))), default = "short"),
            ),
            searchTerms = listOf("提示", "toast", "气泡"),
        ),
        ActionInfo(
            typeId = "notification", name = "发送通知", category = "notification", icon = "🔔",
            fields = listOf(
                FieldSpec("title", "标题", FieldType.Text, default = "MacroRestore"),
                FieldSpec("text", "内容", FieldType.Text, required = true),
                FieldSpec("id", "通知 ID（同 ID 会覆盖）", FieldType.Number, default = "1001"),
            ),
            searchTerms = listOf("通知", "推送", "notification"),
        ),
        ActionInfo(
            typeId = "vibrate", name = "振动", category = "device", icon = "📳",
            fields = listOf(FieldSpec("duration", "时长（毫秒）", FieldType.Number, default = "500", required = true)),
            searchTerms = listOf("震动", "vibrate"),
        ),
        ActionInfo(typeId = "screen_on", name = "点亮屏幕", category = "device", icon = "🔆", searchTerms = listOf("亮屏", "唤醒", "screen")),
        ActionInfo(typeId = "screen_off", name = "熄灭屏幕（锁屏）", category = "device", icon = "🌙", searchTerms = listOf("灭屏", "锁屏", "screen")),
        ActionInfo(
            typeId = "flashlight", name = "手电筒", category = "device", icon = "🔦",
            fields = listOf(FieldSpec.onOffToggle),
            searchTerms = listOf("手电", "闪光灯", "torch", "flashlight"),
        ),
        ActionInfo(
            typeId = "ringer_mode", name = "铃声模式", category = "device", icon = "🔔",
            fields = listOf(
                FieldSpec(
                    "mode", "模式",
                    FieldType.Choice(listOf(ChoiceOption("normal", "响铃"), ChoiceOption("vibrate", "振动"), ChoiceOption("silent", "静音"))),
                    default = "normal",
                ),
            ),
            searchTerms = listOf("静音", "铃声", "ringer", "免打扰"),
        ),
        ActionInfo(
            typeId = "copy_clipboard", name = "复制到剪贴板", category = "device", icon = "📋",
            fields = listOf(FieldSpec("text", "内容", FieldType.Text, required = true)),
            searchTerms = listOf("剪贴板", "clipboard", "复制"),
        ),
        ActionInfo(
            typeId = "set_wifi", name = "设置 WiFi", category = "connectivity", icon = "📶",
            fields = listOf(FieldSpec.onOffToggle),
            searchTerms = listOf("无线", "wifi", " wlan"),
        ),
        ActionInfo(
            typeId = "open_app", name = "打开应用", category = "app", icon = "📱",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            searchTerms = listOf("启动", "打开", "app", "launch"),
        ),
        ActionInfo(
            typeId = "open_url", name = "打开网址", category = "app", icon = "🌐",
            fields = listOf(FieldSpec("url", "网址", FieldType.Text, required = true)),
            searchTerms = listOf("链接", "网页", "url", "http"),
        ),
        ActionInfo(
            typeId = "send_sms", name = "发送短信", category = "call_sms", icon = "💬",
            fields = listOf(
                FieldSpec("number", "号码", FieldType.Text, required = true),
                FieldSpec("message", "内容", FieldType.Text, required = true),
            ),
            searchTerms = listOf("短信", "sms", "发送"),
        ),
        ActionInfo(
            typeId = "speak", name = "朗读文本", category = "media", icon = "🗣️",
            fields = listOf(FieldSpec("text", "文本", FieldType.Text, required = true)),
            searchTerms = listOf("语音", "tts", "朗读", "播报"),
        ),
        ActionInfo(
            typeId = "media_volume", name = "媒体音量", category = "media", icon = "🔊",
            fields = listOf(FieldSpec("level", "音量百分比（0-100）", FieldType.Number, default = "80", required = true)),
            searchTerms = listOf("音量", "volume", "媒体"),
        ),
        ActionInfo(
            typeId = "play_tone", name = "播放提示音", category = "media", icon = "🎵",
            fields = listOf(
                FieldSpec(
                    "tone", "音调",
                    FieldType.Choice(
                        listOf(
                            ChoiceOption("beep", "单响"), ChoiceOption("beep2", "双响"), ChoiceOption("ack", "确认"),
                            ChoiceOption("nack", "错误"), ChoiceOption("ringtone", "铃声风格"),
                        ),
                    ),
                    default = "beep",
                ),
                FieldSpec("duration", "时长（毫秒）", FieldType.Number, default = "800"),
            ),
            searchTerms = listOf("提示音", "声音", "tone", "beep"),
        ),
        ActionInfo(
            typeId = "set_variable", name = "设置变量", category = "variables", icon = "📝",
            fields = listOf(
                FieldSpec("name", "变量名", FieldType.Text, required = true),
                FieldSpec("value", "值", FieldType.Text, required = true, help = "支持 {变量}，如 {battery_level}%"),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部（仅本宏）"), ChoiceOption("global", "全局"))), default = "local"),
            ),
            controlFlow = ControlFlow.SetVariable,
            searchTerms = listOf("变量", "variable", "赋值"),
        ),
    ) + settingActions() + extraActions() + macroControlActions() + dialogActions() + fileActions() + networkActions() + mediaActions() + systemActions() + uiActions()

    private fun macroControlActions() = listOf(
        ActionInfo(
            typeId = "run_macro", name = "运行宏", category = "control_flow", icon = "▶️",
            fields = listOf(
                FieldSpec("macro_id", "宏", FieldType.Macro, required = true),
                FieldSpec("wait", "等待其完成", FieldType.Choice(listOf(ChoiceOption("true", "等待"), ChoiceOption("false", "不等待"))), default = "true"),
            ),
            searchTerms = listOf("宏", "调用", "macro", "run"),
        ),
        ActionInfo(
            typeId = "set_macro_enabled", name = "启用/禁用宏", category = "control_flow", icon = "🏁",
            fields = listOf(FieldSpec("macro_id", "宏", FieldType.Macro, required = true), FieldSpec.onOffToggle),
            searchTerms = listOf("宏", "启用", "禁用", "macro"),
        ),
        ActionInfo(
            typeId = "delete_macro", name = "删除宏", category = "control_flow", icon = "🗑️",
            fields = listOf(FieldSpec("macro_id", "宏（留空=当前宏）", FieldType.Macro)),
            searchTerms = listOf("宏", "删除", "macro"),
        ),
        ActionInfo(typeId = "disable_macrodroid", name = "禁用自动化引擎（暂停全部宏）", category = "control_flow", icon = "⏸", searchTerms = listOf("禁用", "暂停", "全部", "disable")),
        ActionInfo(typeId = "enable_macrodroid", name = "启用自动化引擎（恢复）", category = "control_flow", icon = "▶️", searchTerms = listOf("启用", "恢复", "全部", "enable")),
        ActionInfo(
            typeId = "clear_variables", name = "清空变量", category = "variables", icon = "🧹",
            fields = listOf(FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"), ChoiceOption("all", "全部"))), default = "local")),
            searchTerms = listOf("变量", "清空", "clear"),
        ),
        ActionInfo(
            typeId = "delete_variable", name = "删除变量", category = "variables", icon = "🧹",
            fields = listOf(FieldSpec("name", "变量名", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("变量", "删除", "variable"),
        ),
        ActionInfo(
            typeId = "log_message", name = "写入运行日志", category = "control_flow", icon = "📝",
            fields = listOf(FieldSpec("text", "内容", FieldType.Text, required = true)),
            searchTerms = listOf("日志", "log", "记录"),
        ),
        ActionInfo(typeId = "clear_log", name = "清空运行日志", category = "control_flow", icon = "🧹", searchTerms = listOf("日志", "清空", "log")),
        ActionInfo(typeId = "break_loop", name = "跳出循环（Break）", category = "control_flow", icon = "🔁", controlFlow = ControlFlow.Break, searchTerms = listOf("循环", "跳出", "break")),
        ActionInfo(typeId = "continue_loop", name = "下一轮循环（Continue）", category = "control_flow", icon = "🔁", controlFlow = ControlFlow.Continue, searchTerms = listOf("循环", "继续", "continue")),
    )

    private fun dialogActions() = listOf(
        ActionInfo(
            typeId = "dialog_message", name = "弹出消息对话框", category = "notification", icon = "🗨️",
            fields = listOf(FieldSpec("title", "标题", FieldType.Text, default = "MacroRestore"), FieldSpec("text", "内容", FieldType.Text, required = true), FieldSpec("timeout", "自动关闭（秒，0=不自动）", FieldType.Number, default = "30")),
            searchTerms = listOf("对话框", "弹窗", "消息", "dialog"),
        ),
        ActionInfo(
            typeId = "dialog_choice", name = "选择对话框", category = "notification", icon = "🗨️",
            fields = listOf(
                FieldSpec("title", "标题", FieldType.Text, default = "请选择"),
                FieldSpec("options", "选项（每行一个）", FieldType.Text, required = true),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local"),
                FieldSpec("timeout", "超时（秒，超时结果为空）", FieldType.Number, default = "60"),
            ),
            searchTerms = listOf("对话框", "选择", "菜单", "choice"),
        ),
        ActionInfo(
            typeId = "dialog_input", name = "输入对话框", category = "notification", icon = "⌨️",
            fields = listOf(
                FieldSpec("title", "标题", FieldType.Text, default = "请输入"),
                FieldSpec("hint", "提示", FieldType.Text),
                FieldSpec("input_type", "输入类型", FieldType.Choice(listOf(ChoiceOption("text", "文本"), ChoiceOption("number", "数字"))), default = "text"),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local"),
                FieldSpec("timeout", "超时（秒，超时结果为空）", FieldType.Number, default = "120"),
            ),
            searchTerms = listOf("对话框", "输入", "input"),
        ),
        ActionInfo(
            typeId = "dialog_confirm", name = "确认对话框", category = "notification", icon = "❓",
            fields = listOf(
                FieldSpec("title", "标题", FieldType.Text, default = "确认"),
                FieldSpec("text", "内容", FieldType.Text, required = true),
                FieldSpec("variable", "结果变量（true/false）", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local"),
                FieldSpec("timeout", "超时（秒，超时为 false）", FieldType.Number, default = "60"),
            ),
            searchTerms = listOf("对话框", "确认", "是", "否", "confirm"),
        ),
    )

    private fun fileActions() = listOf(
        ActionInfo(
            typeId = "read_file", name = "读取文件", category = "app", icon = "📂",
            fields = listOf(FieldSpec("path", "路径（相对=应用外部文件目录）", FieldType.Text, required = true), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("文件", "读取", "file", "read"),
        ),
        ActionInfo(
            typeId = "write_file", name = "写入文件", category = "app", icon = "📝",
            fields = listOf(
                FieldSpec("path", "路径（相对=应用外部文件目录）", FieldType.Text, required = true),
                FieldSpec("text", "内容", FieldType.Text, required = true),
                FieldSpec("mode", "模式", FieldType.Choice(listOf(ChoiceOption("overwrite", "覆盖"), ChoiceOption("append", "追加"))), default = "overwrite"),
            ),
            searchTerms = listOf("文件", "写入", "file", "write"),
        ),
        ActionInfo(
            typeId = "file_operation", name = "文件操作（复制/移动/删除）", category = "app", icon = "📁",
            fields = listOf(
                FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("copy", "复制"), ChoiceOption("move", "移动"), ChoiceOption("delete", "删除"))), default = "copy"),
                FieldSpec("source", "源路径", FieldType.Text, required = true),
                FieldSpec("target", "目标路径（删除时忽略）", FieldType.Text),
            ),
            searchTerms = listOf("文件", "复制", "移动", "删除", "file"),
        ),
        ActionInfo(
            typeId = "open_file", name = "打开文件", category = "app", icon = "📂",
            fields = listOf(FieldSpec("path", "路径（相对=应用外部文件目录）", FieldType.Text, required = true), FieldSpec("mime", "MIME 类型（留空自动）", FieldType.Text)),
            searchTerms = listOf("文件", "打开", "file", "open"),
        ),
        ActionInfo(
            typeId = "share_text", name = "分享文本", category = "app", icon = "📤",
            fields = listOf(FieldSpec("text", "内容", FieldType.Text, required = true), FieldSpec("subject", "主题", FieldType.Text), FieldSpec("title", "选择器标题", FieldType.Text, default = "分享")),
            searchTerms = listOf("分享", "share", "发送"),
        ),
        ActionInfo(typeId = "export_log", name = "导出运行日志", category = "app", icon = "📋", fields = listOf(FieldSpec("path", "路径（默认 Documents/macrorestore-log.txt）", FieldType.Text, default = "Documents/macrorestore-log.txt")), searchTerms = listOf("日志", "导出", "log")),
    )

    private fun networkActions() = listOf(
        ActionInfo(
            typeId = "http_request", name = "HTTP 请求", category = "app", icon = "🌐",
            fields = listOf(
                FieldSpec("method", "方法", FieldType.Choice(listOf(ChoiceOption("GET", "GET"), ChoiceOption("POST", "POST"), ChoiceOption("PUT", "PUT"), ChoiceOption("DELETE", "DELETE"), ChoiceOption("HEAD", "HEAD"))), default = "GET"),
                FieldSpec("url", "URL", FieldType.Text, required = true),
                FieldSpec("headers", "请求头（每行 K: V）", FieldType.Text),
                FieldSpec("body", "请求体", FieldType.Text),
                FieldSpec("content_type", "Content-Type", FieldType.Text, default = "application/json"),
                FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "15"),
                FieldSpec("variable", "结果变量（正文；另有 _code/_error）", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local"),
            ),
            searchTerms = listOf("http", "请求", "网络", "webhook", "api"),
        ),
        ActionInfo(
            typeId = "udp_command", name = "发送 UDP 命令", category = "app", icon = "📡",
            fields = listOf(FieldSpec("host", "主机", FieldType.Text, required = true), FieldSpec("port", "端口", FieldType.Number, default = "8089", required = true), FieldSpec("message", "内容", FieldType.Text, required = true)),
            searchTerms = listOf("udp", "网络", "命令"),
        ),
    )

    private fun mediaActions() = listOf(
        ActionInfo(typeId = "take_photo", name = "拍照", category = "app", icon = "📷", fields = listOf(FieldSpec("variable", "照片路径变量", FieldType.Text, default = "photo_path"), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")), searchTerms = listOf("拍照", "相机", "photo", "camera")),
        ActionInfo(
            typeId = "record_audio", name = "录音（开始/停止）", category = "media", icon = "🎙️",
            fields = listOf(FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("start", "开始"), ChoiceOption("stop", "停止"))), default = "start"), FieldSpec("path", "保存路径（相对=应用外部文件目录）", FieldType.Text, default = "recordings/rec.m4a")),
            searchTerms = listOf("录音", "麦克风", "record", "audio"),
        ),
        ActionInfo(
            typeId = "control_media", name = "控制媒体播放", category = "media", icon = "🎵",
            fields = listOf(FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("play_pause", "播放/暂停"), ChoiceOption("next", "下一曲"), ChoiceOption("previous", "上一曲"), ChoiceOption("stop", "停止"))), default = "play_pause")),
            searchTerms = listOf("媒体", "音乐", "播放", "media"),
        ),
        ActionInfo(typeId = "say_time", name = "报时", category = "media", icon = "🕰️", searchTerms = listOf("报时", "时间", "语音", "time")),
        ActionInfo(
            typeId = "set_alarm_clock", name = "设置闹钟", category = "device", icon = "⏰",
            fields = listOf(FieldSpec("hour", "小时（0-23）", FieldType.Number, default = "7", required = true), FieldSpec("minute", "分钟（0-59）", FieldType.Number, default = "0", required = true), FieldSpec("message", "闹钟标签", FieldType.Text), FieldSpec("skip_ui", "直接设置（不开时钟应用）", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false")),
            searchTerms = listOf("闹钟", "alarm", "时钟"),
        ),
    )

    private fun systemActions() = listOf(
        ActionInfo(typeId = "make_call", name = "拨打电话", category = "call_sms", icon = "📞", fields = listOf(FieldSpec("number", "号码", FieldType.Text, required = true)), searchTerms = listOf("电话", "拨打", "call")),
        ActionInfo(typeId = "answer_call", name = "接听来电", category = "call_sms", icon = "📞", searchTerms = listOf("电话", "接听", "answer")),
        ActionInfo(typeId = "reject_call", name = "拒接来电", category = "call_sms", icon = "📞", searchTerms = listOf("电话", "拒接", "挂断", "reject")),
        ActionInfo(
            typeId = "forward_sms", name = "转发短信", category = "call_sms", icon = "💬",
            fields = listOf(FieldSpec("number", "转发到号码", FieldType.Text, required = true), FieldSpec("include_sender", "附上发件人", FieldType.Choice(listOf(ChoiceOption("true", "是"), ChoiceOption("false", "否"))), default = "true")),
            searchTerms = listOf("短信", "转发", "forward"),
        ),
        ActionInfo(typeId = "send_data_sms", name = "发送数据短信", category = "call_sms", icon = "💬", fields = listOf(FieldSpec("number", "号码", FieldType.Text, required = true), FieldSpec("port", "端口", FieldType.Number, default = "1600", required = true), FieldSpec("message", "内容", FieldType.Text, required = true)), searchTerms = listOf("短信", "数据", "data sms")),
        ActionInfo(
            typeId = "get_contacts", name = "读取联系人到变量", category = "app", icon = "👤",
            fields = listOf(FieldSpec("filter", "名字包含（留空全部）", FieldType.Text), FieldSpec("variable", "结果变量（每行 名字<号码>）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("联系人", "通讯录", "contacts"),
        ),
        ActionInfo(
            typeId = "add_calendar_event", name = "添加日历事件", category = "app", icon = "📅",
            fields = listOf(
                FieldSpec("title", "标题", FieldType.Text, required = true),
                FieldSpec("description", "描述", FieldType.Text),
                FieldSpec("start_in", "开始（距现在分钟）", FieldType.Number, default = "60"),
                FieldSpec("duration", "时长（分钟）", FieldType.Number, default = "30"),
                FieldSpec("all_day", "全天", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false"),
            ),
            searchTerms = listOf("日历", "日程", "calendar", "event"),
        ),
        ActionInfo(typeId = "clear_call_log", name = "清空通话记录", category = "call_sms", icon = "🧹", searchTerms = listOf("通话记录", "清空", "call log")),
        ActionInfo(typeId = "open_call_log", name = "打开通话记录", category = "call_sms", icon = "📋", searchTerms = listOf("通话记录", "打开")),
        ActionInfo(typeId = "open_last_photo", name = "打开最后一张照片", category = "app", icon = "🖼️", searchTerms = listOf("照片", "相册", "photo")),
        ActionInfo(typeId = "launch_home_screen", name = "回到桌面", category = "device", icon = "🏠", searchTerms = listOf("桌面", "home", "返回")),
        ActionInfo(typeId = "press_back", name = "按返回键", category = "device", icon = "↩️", searchTerms = listOf("返回", "back")),
        ActionInfo(
            typeId = "open_app_notifications", name = "打开应用通知设置", category = "app", icon = "🔔",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            searchTerms = listOf("通知", "设置", "应用"),
        ),
        ActionInfo(
            typeId = "get_installed_apps", name = "已安装应用列表到变量", category = "app", icon = "📱",
            fields = listOf(FieldSpec("variable", "结果变量（每行 名称|包名）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("应用", "列表", "installed"),
        ),
        ActionInfo(
            typeId = "kill_background_app", name = "结束后台应用", category = "app", icon = "🔪",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)),
            searchTerms = listOf("后台", "结束", "关闭应用", "kill"),
        ),
        ActionInfo(
            typeId = "open_app_activity", name = "打开指定 Activity", category = "app", icon = "📱",
            fields = listOf(FieldSpec("app", "应用包名", FieldType.App, required = true), FieldSpec("activity", "Activity 类名", FieldType.Text, required = true)),
            searchTerms = listOf("activity", "组件", "打开"),
        ),
        ActionInfo(
            typeId = "send_intent", name = "发送 Intent", category = "app", icon = "📨",
            fields = listOf(
                FieldSpec("mode", "方式", FieldType.Choice(listOf(ChoiceOption("activity", "启动 Activity"), ChoiceOption("broadcast", "广播"))), default = "activity"),
                FieldSpec("action", "Action", FieldType.Text, required = true),
                FieldSpec("data", "Data URI", FieldType.Text),
                FieldSpec("package", "包名（可选）", FieldType.Text),
                FieldSpec("mime", "MIME 类型", FieldType.Text),
                FieldSpec("extra_key", "Extra 键", FieldType.Text, default = "message"),
                FieldSpec("extra_value", "Extra 值", FieldType.Text),
            ),
            searchTerms = listOf("intent", "广播", "组件"),
        ),
        ActionInfo(
            typeId = "set_ringtone", name = "设置铃声", category = "device", icon = "🎵",
            fields = listOf(
                FieldSpec("type", "类型", FieldType.Choice(listOf(ChoiceOption("ring", "铃声"), ChoiceOption("notification", "通知"), ChoiceOption("alarm", "闹钟"))), default = "ring"),
                FieldSpec("path", "音频文件路径（相对=应用外部文件目录）", FieldType.Text, required = true),
            ),
            searchTerms = listOf("铃声", "ringtone", "通知音"),
        ),
        ActionInfo(
            typeId = "set_wallpaper", name = "设置壁纸", category = "device", icon = "🖼️",
            fields = listOf(
                FieldSpec("mode", "来源", FieldType.Choice(listOf(ChoiceOption("color", "纯色"), ChoiceOption("file", "图片文件"))), default = "color"),
                FieldSpec("color", "颜色（#RRGGBB）", FieldType.Text, default = "#3F51B5"),
                FieldSpec("path", "图片路径（相对=应用外部文件目录）", FieldType.Text),
            ),
            searchTerms = listOf("壁纸", "wallpaper"),
        ),
        ActionInfo(
            typeId = "system_setting", name = "写入系统设置项", category = "device", icon = "⚙️",
            fields = listOf(
                FieldSpec("namespace", "命名空间", FieldType.Choice(listOf(ChoiceOption("system", "System"), ChoiceOption("secure", "Secure"), ChoiceOption("global", "Global"))), default = "system"),
                FieldSpec("key", "键", FieldType.Text, required = true),
                FieldSpec("value", "值", FieldType.Text, required = true),
            ),
            searchTerms = listOf("设置", "settings", "secure", "系统"),
        ),
        ActionInfo(
            typeId = "sync_account", name = "立即同步账户", category = "device", icon = "🔁",
            fields = listOf(FieldSpec("account", "账户类型（留空全部）", FieldType.Text), FieldSpec("authorities", "授权项（逗号分隔，留空全部）", FieldType.Text)),
            searchTerms = listOf("同步", "sync", "账户"),
        ),
        ActionInfo(
            typeId = "wifi_ssid_scan", name = "扫描 WiFi SSID 到变量", category = "connectivity", icon = "📶",
            fields = listOf(FieldSpec("variable", "结果变量（每行 SSID）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("wifi", "扫描", "scan", "ssid"),
        ),
    )

    private fun uiActions() = listOf(
        ActionInfo(
            typeId = "ui_click", name = "界面点击（按文字/ID/坐标）", category = "app", icon = "👆",
            fields = listOf(
                FieldSpec("mode", "定位方式", FieldType.Choice(listOf(ChoiceOption("text", "按文字"), ChoiceOption("id", "按控件 ID"), ChoiceOption("coords", "按坐标"))), default = "text"),
                FieldSpec("value", "文字 / ID（包名:id/xxx）/ 坐标 x,y", FieldType.Text, required = true),
            ),
            searchTerms = listOf("点击", "无障碍", "click", "ui"),
        ),
        ActionInfo(
            typeId = "ui_input_text", name = "向输入框输入文字", category = "app", icon = "⌨️",
            fields = listOf(FieldSpec("text", "文字", FieldType.Text, required = true)),
            searchTerms = listOf("输入", "文字", "input", "ui"),
        ),
        ActionInfo(
            typeId = "ui_gesture", name = "手势（滑动）", category = "app", icon = "👋",
            fields = listOf(
                FieldSpec("from_x", "起点 X（像素）", FieldType.Number, default = "500", required = true),
                FieldSpec("from_y", "起点 Y（像素）", FieldType.Number, default = "1500", required = true),
                FieldSpec("to_x", "终点 X（像素）", FieldType.Number, default = "500", required = true),
                FieldSpec("to_y", "终点 Y（像素）", FieldType.Number, default = "500", required = true),
                FieldSpec("duration", "时长（毫秒）", FieldType.Number, default = "300"),
            ),
            searchTerms = listOf("滑动", "手势", "swipe", "gesture", "ui"),
        ),
        ActionInfo(
            typeId = "get_screen_text", name = "读取屏幕文字到变量", category = "app", icon = "🔍",
            fields = listOf(FieldSpec("variable", "结果变量（每行一段文字）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))), default = "local")),
            searchTerms = listOf("读屏", "文字", "screen", "ui"),
        ),
    )

    /** 由可写的 [SettingSpecs] 生成：开关类 开/关/切换，多值类 设为某值，数值类 设为某值。 */
    private fun settingActions(): List<ActionInfo> = SettingSpecs.all.filter { it.writable }.map { spec ->
        val fields = when (spec.kind) {
            SettingKind.Toggle -> listOf(FieldSpec.onOffToggle)
            SettingKind.Multi -> listOf(FieldSpec("value", "设为", FieldType.Choice(spec.values), default = spec.values.first().id))
            SettingKind.Number -> listOf(FieldSpec("level", "设为（${spec.unit}）", FieldType.Number, default = "50", required = true))
        }
        ActionInfo(
            typeId = spec.actionTypeId,
            name = "设置${spec.name}",
            category = if (spec.category == "sensor" || spec.category == "battery") "device" else spec.category,
            icon = spec.icon,
            fields = fields,
            searchTerms = listOf(spec.name, "设置", "切换") + (if (spec.secure) listOf("ADB", "安全设置") else emptyList()),
        )
    }

    private fun extraActions(): List<ActionInfo> = listOf(
        ActionInfo(
            typeId = "volume_up_down", name = "音量增大/减小", category = "media", icon = "🔊",
            fields = listOf(
                FieldSpec("stream", "音量流", FieldType.Choice(listOf(ChoiceOption("media", "媒体"), ChoiceOption("ring", "铃声"), ChoiceOption("notification", "通知"), ChoiceOption("alarm", "闹钟"))), default = "media"),
                FieldSpec("direction", "方向", FieldType.Choice(listOf(ChoiceOption("up", "增大"), ChoiceOption("down", "减小"))), default = "up"),
                FieldSpec("steps", "步数", FieldType.Number, default = "1"),
            ),
            searchTerms = listOf("音量", "volume", "增大", "减小"),
        ),
        ActionInfo(
            typeId = "keep_awake", name = "保持唤醒", category = "device", icon = "👀",
            fields = listOf(FieldSpec("minutes", "分钟（0=直到屏幕超时）", FieldType.Number, default = "5", required = true)),
            searchTerms = listOf("唤醒", "常亮", "屏幕", "awake"),
        ),
        ActionInfo(
            typeId = "force_rotation", name = "强制屏幕旋转", category = "device", icon = "🔄",
            fields = listOf(FieldSpec("mode", "方向", FieldType.Choice(listOf(ChoiceOption("auto", "自动"), ChoiceOption("portrait", "竖直"), ChoiceOption("landscape", "横放"))), default = "auto")),
            searchTerms = listOf("旋转", "横屏", "竖屏", "rotation"),
        ),
        ActionInfo(
            typeId = "set_language", name = "切换应用语言", category = "device", icon = "🈯",
            fields = listOf(FieldSpec("tag", "语言标签（如 zh-CN、en-US）", FieldType.Text, default = "zh-CN", required = true)),
            searchTerms = listOf("语言", "language", "locale"),
        ),
        ActionInfo(
            typeId = "keyboard_picker", name = "显示输入法选择器", category = "device", icon = "⌨️",
            searchTerms = listOf("输入法", "键盘", "keyboard", "ime"),
        ),
        ActionInfo(
            typeId = "expand_status_bar", name = "展开通知栏", category = "device", icon = "📥",
            searchTerms = listOf("通知栏", "状态栏", "展开", "status"),
        ),
        ActionInfo(
            typeId = "collapse_status_bar", name = "收起通知栏", category = "device", icon = "📤",
            searchTerms = listOf("通知栏", "状态栏", "收起", "status"),
        ),
    )
}

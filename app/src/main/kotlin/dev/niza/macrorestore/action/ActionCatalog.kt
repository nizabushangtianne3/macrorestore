package dev.niza.macrorestore.action
import dev.niza.macrorestore.common.ChoiceOption
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType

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
        ActionInfo(
            typeId = "set_brightness", name = "设置屏幕亮度", category = "device", icon = "☀️",
            fields = listOf(
                FieldSpec("mode", "模式", FieldType.Choice(listOf(ChoiceOption("manual", "手动"), ChoiceOption("auto", "自动"))), default = "manual"),
                FieldSpec("level", "亮度（0-255）", FieldType.Number, default = "128"),
            ),
            searchTerms = listOf("亮度", "brightness", "屏幕"),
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
            typeId = "set_bluetooth", name = "设置蓝牙", category = "connectivity", icon = "🔵",
            fields = listOf(FieldSpec.onOffToggle),
            searchTerms = listOf("蓝牙", "bluetooth"),
        ),
        ActionInfo(
            typeId = "set_airplane_mode", name = "设置飞行模式", category = "connectivity", icon = "✈️",
            fields = listOf(FieldSpec.onOffToggle),
            searchTerms = listOf("飞行", "airplane"),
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
    )
}

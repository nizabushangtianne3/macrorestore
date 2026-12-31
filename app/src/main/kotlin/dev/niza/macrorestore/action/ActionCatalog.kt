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
    ) + settingActions() + extraActions()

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

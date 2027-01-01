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
            fields = listOf(
                FieldSpec("mode", "方式", FieldType.Choice(listOf(ChoiceOption("count", "固定次数"), ChoiceOption("while", "条件满足时循环"), ChoiceOption("until", "直到条件满足"), ChoiceOption("for_each", "遍历列表每一行"))), default = "count"),
                FieldSpec("count", "循环次数", FieldType.Number, default = "3", required = true, help = "循环体内可用 {loop_index} 取当前次数"),
                FieldSpec("condition", "条件表达式（while/until 用）", FieldType.Text, help = "例：{battery_level} < 100"),
                FieldSpec("list", "列表（for_each 用，每行一项，支持 {变量}）", FieldType.Text),
                FieldSpec("item_variable", "每项存入的变量（for_each 用）", FieldType.Text, default = "item"),
            ),
            controlFlow = ControlFlow.RepeatStart,
            searchTerms = listOf("循环", "重复", "loop", "for"),
        ),
        ActionInfo(typeId = "repeat_end", name = "Repeat 结束", category = "control_flow", icon = "🔁", controlFlow = ControlFlow.RepeatEnd, searchTerms = listOf("循环", "loop")),
        ActionInfo(typeId = "stop_macro", name = "停止当前宏", category = "control_flow", icon = "⏹", controlFlow = ControlFlow.Stop, searchTerms = listOf("停止", "终止", "stop", "cancel")),
        ActionInfo(
            typeId = "cancel_active_macro", name = "取消活动宏", category = "control_flow", icon = "🛑",
            fields = listOf(
                FieldSpec("macro_id", "宏（留空=本宏）", FieldType.Macro),
                FieldSpec("scope", "实例", FieldType.Choice(listOf(ChoiceOption("all", "全部实例（含本实例）"), ChoiceOption("other", "仅其他实例（本实例继续）"))), default = "all"),
            ),
            searchTerms = listOf("取消", "活动", "宏", "实例", "cancel", "active"),
        ),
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
                FieldSpec("macro_id", "附「运行宏」按钮（可选，点击时以「通知按钮」方式调用）", FieldType.Macro),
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
                FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("set", "赋值"), ChoiceOption("invert", "布尔取反"), ChoiceOption("increment", "整数 +1"), ChoiceOption("decrement", "整数 -1"), ChoiceOption("random", "随机值"))), default = "set"),
                FieldSpec("value", "值", FieldType.Text, required = true, help = "支持 {变量}，如 {battery_level}%"),
                FieldSpec("min", "随机最小值", FieldType.Text, default = "0"),
                FieldSpec("max", "随机最大值", FieldType.Text, default = "100"),
                FieldSpec("scope", "作用域", FieldType.Choice(listOf(ChoiceOption("local", "局部（仅本宏）"), ChoiceOption("global", "全局"))), default = "local"),
            ),
            controlFlow = ControlFlow.SetVariable,
            searchTerms = listOf("变量", "variable", "赋值"),
        ),
    ) + settingActions() + extraActions() + macroControlActions() + dialogActions() + fileActions() + networkActions() + mediaActions() + systemActions() + uiActions() +
        flowActions() + dataActions() + deviceActions() + overlayActions() + visionActions() + speechActions() + aiActions() + miscActions()

    /** 第五批其余：模式、生物识别、按键事件、数字助手、应用图标/状态栏图标、应用设置、分享位置、定位频率、呼吸灯、选文件、快捷方式、脚本。 */
    private fun miscActions() = listOf(
        ActionInfo(typeId = "set_mode", name = "设置模式", category = "variables", icon = "🔄", fields = listOf(FieldSpec("mode", "模式名（如 工作/睡眠/外出）", FieldType.Text, required = true)), searchTerms = listOf("模式", "mode")),
        ActionInfo(typeId = "authenticate_user", name = "生物识别/锁屏凭据确认", category = "device", icon = "🔐", fields = listOf(FieldSpec("title", "提示", FieldType.Text, default = "确认是你本人"), FieldSpec("variable", "结果变量（true/false）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "30")), searchTerms = listOf("生物", "指纹", "人脸", "biometric", "认证")),
        ActionInfo(typeId = "input_key_event", name = "发送按键事件", category = "device", icon = "⌨️", fields = listOf(FieldSpec("key", "按键（back/home/recents/notifications/volume_up/volume_down/数字键码）", FieldType.Text, required = true)), searchTerms = listOf("按键", "key", "back")),
        ActionInfo(typeId = "set_digital_assistant", name = "切换数字助手", category = "device", icon = "🧠", fields = listOf(FieldSpec("component", "助手服务组件（包名/类名）", FieldType.Text, required = true, help = "如 com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService")), searchTerms = listOf("助手", "assistant", "语音助手")),
        ActionInfo(typeId = "set_app_icon", name = "切换桌面图标", category = "app", icon = "🎨", fields = listOf(FieldSpec("icon", "图标", FieldType.Choice(listOf(ChoiceOption("default", "默认（靛蓝）"), ChoiceOption("amber", "琥珀"))), default = "default")), searchTerms = listOf("图标", "icon", "桌面")),
        ActionInfo(typeId = "set_status_bar_icon", name = "切换常驻通知图标", category = "notification", icon = "🔖", fields = listOf(FieldSpec("icon", "图标", FieldType.Choice(listOf(ChoiceOption("default", "默认"), ChoiceOption("alt", "备用"))), default = "default")), searchTerms = listOf("状态栏", "图标", "status bar")),
        ActionInfo(typeId = "set_app_setting", name = "修改应用设置", category = "app", icon = "⚙️", fields = listOf(FieldSpec("setting", "设置项", FieldType.Choice(listOf(ChoiceOption("min_log_level", "最低日志级别"), ChoiceOption("service_notification_text", "常驻通知文字"), ChoiceOption("location_interval", "后台定位间隔（分钟）"))), default = "min_log_level"), FieldSpec("value", "值", FieldType.Text, required = true)), searchTerms = listOf("设置", "应用", "setting")),
        ActionInfo(typeId = "share_location", name = "分享当前位置", category = "app", icon = "📍", searchTerms = listOf("位置", "分享", "location", "share")),
        ActionInfo(typeId = "set_location_update_rate", name = "设置后台定位间隔", category = "device", icon = "📍", fields = listOf(FieldSpec("minutes", "间隔（分钟，0=关闭）", FieldType.Number, default = "5", required = true)), searchTerms = listOf("定位", "间隔", "location", "rate")),
        ActionInfo(typeId = "allow_led_light", name = "开关通知呼吸灯", category = "notification", icon = "💡", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("呼吸灯", "LED", "通知灯")),
        ActionInfo(typeId = "file_selection", name = "选择文件到变量", category = "app", icon = "📂", fields = listOf(FieldSpec("mime", "MIME 类型（如 image/*、*/*）", FieldType.Text, default = "*/*"), FieldSpec("variable", "结果变量（content:// URI）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("文件", "选择", "picker", "file")),
        ActionInfo(typeId = "launch_shortcut", name = "启动应用快捷方式", category = "app", icon = "🔗", fields = listOf(FieldSpec("package", "应用包名", FieldType.Text, required = true), FieldSpec("shortcut_id", "快捷方式 ID", FieldType.Text, required = true, help = "长按应用图标拖出的快捷方式；ID 由目标应用定义")), searchTerms = listOf("快捷方式", "shortcut", "启动")),
        ActionInfo(typeId = "javascript", name = "运行 JavaScript", category = "variables", icon = "🟨", fields = listOf(FieldSpec("script", "脚本（可用 vars.变量名、input；最后一行表达式作为结果）", FieldType.Text, required = true), FieldSpec("input", "输入文本（脚本里用 input）", FieldType.Text), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("脚本", "javascript", "js")),
        ActionInfo(typeId = "java_script", name = "运行 Java 代码（BeanShell）", category = "variables", icon = "☕", fields = listOf(FieldSpec("script", "Java 代码（可用 macro.setVariable/getVariable/setGlobalVariable/magic/evaluate/log、appContext；最后一个表达式作为结果）", FieldType.Text, required = true), FieldSpec("variable", "结果变量", FieldType.Text), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("Java", "BeanShell", "脚本", "代码", "script", "bsh")),
        ActionInfo(typeId = "samsung_routine", name = "启动/停止三星 Routines 例程", category = "app", icon = "📱", fields = listOf(FieldSpec("routine", "例程名称（Routines 里的「手动」例程，不区分大小写）", FieldType.Text, required = true), FieldSpec("mode", "操作", FieldType.Choice(listOf(ChoiceOption("start", "启动"), ChoiceOption("stop", "停止"), ChoiceOption("toggle", "切换"), ChoiceOption("restart", "先停止再启动"))), default = "start")), searchTerms = listOf("三星", "Samsung", "Routines", "例程", "模式")),
        ActionInfo(typeId = "nfc_write_tag", name = "写入 NFC 标签", category = "connectivity", icon = "📶", fields = listOf(FieldSpec("tag", "标签名（扫描时作为 tag_name）", FieldType.Text, required = true), FieldSpec("variable", "结果变量（写入的 URI，失败为空）", FieldType.Text), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("NFC", "标签", "写入", "tag", "write")),
        ActionInfo(typeId = "shell_script", name = "执行 Shell 命令（需 root）", category = "app", icon = "💻", fields = listOf(FieldSpec("command", "命令", FieldType.Text, required = true), FieldSpec("variable", "输出变量", FieldType.Text), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("shell", "命令", "脚本", "root", "su")),
        ActionInfo(typeId = "locale_plugin", name = "触发 Locale/Tasker 插件", category = "app", icon = "🧩", fields = listOf(FieldSpec("component", "插件组件（包名/类名）", FieldType.Text, required = true), FieldSpec("bundle", "参数（每行 键=值）", FieldType.Text)), searchTerms = listOf("插件", "tasker", "locale", "plugin")),
        // 第七批
        ActionInfo(typeId = "open_drawer", name = "打开抽屉（快速宏面板）", category = "app", icon = "📋", searchTerms = listOf("抽屉", "面板", "drawer")),
        ActionInfo(typeId = "chart_add", name = "记录图表数据点", category = "variables", icon = "📈", fields = listOf(FieldSpec("name", "图表名", FieldType.Text, default = "default"), FieldSpec("value", "数值（支持 {变量}）", FieldType.Text, required = true)), searchTerms = listOf("图表", "数据", "chart")),
        ActionInfo(typeId = "refresh_widget", name = "刷新桌面小部件", category = "app", icon = "🧩", searchTerms = listOf("小部件", "刷新", "widget")),
        ActionInfo(typeId = "check_image_on_screen", name = "屏幕上找图（模板匹配）", category = "app", icon = "🖼", fields = listOf(FieldSpec("path", "模板图片路径", FieldType.Text, required = true), FieldSpec("threshold", "差异阈值（越小越严格，默认 25）", FieldType.Number, default = "25"), FieldSpec("tap", "找到后点击中心", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false"), FieldSpec("variable", "结果变量（true/false，另有 _x/_y）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("找图", "图像", "模板", "image", "find")),
        ActionInfo(typeId = "heads_up", name = "开关悬浮通知（横幅）", category = "notification", icon = "📣", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("悬浮通知", "横幅", "heads up")),
        ActionInfo(typeId = "pin_unlock", name = "请求解除锁屏", category = "device", icon = "🔓", fields = listOf(FieldSpec("variable", "结果变量（true/false）", FieldType.Text, default = "unlocked"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "30")), searchTerms = listOf("解锁", "PIN", "锁屏", "unlock", "keyguard")),
        // 第八批：手表/Pebble 手机侧、恢复通知、音频转录
        ActionInfo(typeId = "wear_message", name = "向 Wear 手表发消息", category = "connectivity", icon = "⌚", fields = listOf(FieldSpec("path", "路径", FieldType.Text, default = "/macrorestore"), FieldSpec("payload", "内容", FieldType.Text, required = true)), searchTerms = listOf("手表", "Wear", "消息", "wear")),
        ActionInfo(typeId = "wear_data", name = "向 Wear 手表写数据项（刷新表盘）", category = "connectivity", icon = "⌚", fields = listOf(FieldSpec("path", "路径", FieldType.Text, default = "/macrorestore/data"), FieldSpec("pairs", "键值（每行 键=值）", FieldType.Text, required = true)), searchTerms = listOf("手表", "Wear", "表盘", "数据", "complication")),
        ActionInfo(typeId = "pebble_message", name = "向 Pebble 手表发 AppMessage", category = "connectivity", icon = "⌚", fields = listOf(FieldSpec("uuid", "手表应用 UUID", FieldType.Text, required = true), FieldSpec("pairs", "键值（每行 键=值，键为 Pebble 的数字 key）", FieldType.Text, required = true)), searchTerms = listOf("Pebble", "手表", "AppMessage")),
        ActionInfo(typeId = "restore_notifications", name = "恢复被清除的通知", category = "notification", icon = "🔔", searchTerms = listOf("通知", "恢复", "restore")),
        ActionInfo(typeId = "transcribe_audio", name = "音频转录为文字（OpenAI 兼容接口）", category = "app", icon = "🎵", fields = listOf(FieldSpec("path", "音频文件路径", FieldType.Text, required = true), FieldSpec("endpoint", "接口地址（/chat/completions 会被换成 /audio/transcriptions）", FieldType.Text, default = "https://api.openai.com/v1/chat/completions"), FieldSpec("key", "API Key", FieldType.Text, required = true), FieldSpec("model", "模型", FieldType.Text, default = "whisper-1"), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("转录", "语音", "音频", "transcribe", "whisper")),    )

    /** 第五批：悬浮层（需要「显示在其他应用上层」）。 */
    private fun overlayActions() = listOf(
        ActionInfo(
            typeId = "overlay_scene", name = "场景（悬浮按钮组）", category = "app", icon = "▦",
            fields = listOf(
                FieldSpec("name", "场景名（同名覆盖）", FieldType.Text, default = "default"),
                FieldSpec("buttons", "按钮（每行 标签=宏 ID）", FieldType.Text, required = true),
                FieldSpec("orientation", "排列", FieldType.Choice(listOf(ChoiceOption("vertical", "竖排"), ChoiceOption("horizontal", "横排"))), default = "vertical"),
                FieldSpec("position", "位置", FieldType.Choice(POSITIONS), default = "bottom_right"),
                FieldSpec("size", "按钮大小", FieldType.Choice(listOf(ChoiceOption("medium", "中"), ChoiceOption("large", "大"))), default = "medium"),
                FieldSpec.onOffToggle,
            ),
            searchTerms = listOf("场景", "悬浮", "按钮", "scene"),
        ),
        ActionInfo(
            typeId = "overlay_floating_text", name = "悬浮文字", category = "app", icon = "🗨",
            fields = listOf(FieldSpec("text", "文字", FieldType.Text, required = true), FieldSpec("duration", "显示秒数（0=直到清除）", FieldType.Number, default = "10"), FieldSpec("color", "背景颜色（#AARRGGBB）", FieldType.Text, default = "#CC222233"), FieldSpec("size", "字号", FieldType.Choice(listOf(ChoiceOption("small", "小"), ChoiceOption("medium", "中"), ChoiceOption("large", "大"))), default = "medium"), FieldSpec("position", "位置", FieldType.Choice(POSITIONS), default = "top"), FieldSpec("tag", "标识（同名覆盖）", FieldType.Text, default = "default"), FieldSpec("macro_id", "点击运行的宏（长按调用同一宏，来源不同）", FieldType.Macro), FieldSpec.onOffToggle),
            searchTerms = listOf("悬浮", "文字", "floating", "text"),
        ),
        ActionInfo(
            typeId = "overlay_bubble", name = "气泡通知", category = "notification", icon = "🫧",
            fields = listOf(FieldSpec("text", "内容", FieldType.Text, required = true), FieldSpec("duration", "秒数（0=直到点击）", FieldType.Number, default = "15"), FieldSpec("macro_id", "点击时运行的宏（可选）", FieldType.Macro), FieldSpec("position", "位置", FieldType.Choice(POSITIONS), default = "top_right"), FieldSpec("tag", "标识", FieldType.Text, default = "default"), FieldSpec.onOffToggle),
            searchTerms = listOf("气泡", "bubble", "悬浮"),
        ),
        ActionInfo(
            typeId = "overlay_dialog", name = "叠层对话框（阻塞）", category = "notification", icon = "🗨️",
            fields = listOf(FieldSpec("title", "标题", FieldType.Text, default = "MacroRestore"), FieldSpec("text", "内容", FieldType.Text), FieldSpec("buttons", "按钮（每行 标签=结果值）", FieldType.Text, default = "确定=ok"), FieldSpec("variable", "结果变量", FieldType.Text, default = "dialog_result"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("timeout", "超时（秒，0=一直等）", FieldType.Number, default = "60"), FieldSpec("tag", "标识", FieldType.Text, default = "default")),
            searchTerms = listOf("叠层", "对话框", "overlay", "dialog"),
        ),
        ActionInfo(typeId = "overlay_clear_dialog", name = "关闭叠层对话框", category = "notification", icon = "🧹", searchTerms = listOf("叠层", "关闭", "clear")),
        ActionInfo(typeId = "overlay_dim", name = "屏幕遮罩（调暗）", category = "device", icon = "🌑", fields = listOf(FieldSpec("level", "暗度 %", FieldType.Number, default = "50"), FieldSpec.onOffToggle), searchTerms = listOf("遮罩", "调暗", "dim")),
        ActionInfo(typeId = "overlay_block_touches", name = "拦截屏幕触摸", category = "device", icon = "✋", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("拦截", "触摸", "block", "touch")),
        ActionInfo(typeId = "overlay_floating_button", name = "悬浮按钮", category = "app", icon = "🔵", fields = listOf(FieldSpec("macro_id", "点击运行的宏", FieldType.Macro), FieldSpec("label", "按钮文字/表情", FieldType.Text, default = "⚡"), FieldSpec("position", "位置", FieldType.Choice(POSITIONS), default = "bottom_right"), FieldSpec.onOffToggle), searchTerms = listOf("悬浮", "按钮", "floating", "button")),
        ActionInfo(typeId = "overlay_edge_lighting", name = "边缘光", category = "device", icon = "🌈", fields = listOf(FieldSpec("color", "颜色", FieldType.Text, default = "#3F51B5"), FieldSpec("width", "宽度（像素）", FieldType.Number, default = "12"), FieldSpec.onOffToggle), searchTerms = listOf("边缘", "光", "edge", "lighting")),
        ActionInfo(typeId = "camera_circle", name = "相机圈（挖孔摄像头环形叠层/进度环）", category = "device", icon = "⭕", fields = listOf(FieldSpec("state", "显示/清除", FieldType.Choice(listOf(ChoiceOption("show", "显示"), ChoiceOption("clear", "清除"))), default = "show"), FieldSpec("colors", "颜色（逗号分隔，多个则渐变）", FieldType.Text, default = "#FF3D00,#FFD600"), FieldSpec("position", "位置", FieldType.Choice(listOf(ChoiceOption("auto", "自动对准挖孔（Android 10+）"), ChoiceOption("manual", "手动"))), default = "auto"), FieldSpec("x", "水平偏移（dp，右为正）", FieldType.Number, default = "0"), FieldSpec("y", "垂直偏移（dp，下为正）", FieldType.Number, default = "0"), FieldSpec("width", "宽度（dp，手动时生效）", FieldType.Number, default = "120"), FieldSpec("height", "高度（dp，手动时生效）", FieldType.Number, default = "120"), FieldSpec("thickness", "线宽（dp）", FieldType.Number, default = "6"), FieldSpec("feather", "羽化（dp）", FieldType.Number, default = "0"), FieldSpec("alpha", "不透明度（0–100）", FieldType.Number, default = "90"), FieldSpec("outline", "白色细描边", FieldType.Choice(listOf(ChoiceOption("false", "否"), ChoiceOption("true", "是"))), default = "false"), FieldSpec("progress_variable", "进度变量（全局，0–100；留空画整环）", FieldType.Text), FieldSpec("timeout", "秒后自动清除（0 = 直到清除）", FieldType.Number, default = "0")), searchTerms = listOf("相机", "圈", "挖孔", "指示", "camera", "circle", "ring")),
        ActionInfo(typeId = "overlay_animation", name = "动画/图片叠层", category = "app", icon = "🎞", fields = listOf(FieldSpec("path", "GIF/WebP/图片路径", FieldType.Text, required = true), FieldSpec("duration", "秒数", FieldType.Number, default = "5"), FieldSpec("macro_id", "点击运行的宏", FieldType.Macro), FieldSpec.onOffToggle), searchTerms = listOf("动画", "图片", "gif", "overlay")),
        ActionInfo(typeId = "capture_next_click_xy", name = "捕获下一次点击坐标", category = "app", icon = "👆", fields = listOf(FieldSpec("x_variable", "X 变量", FieldType.Text, default = "click_x"), FieldSpec("y_variable", "Y 变量", FieldType.Text, default = "click_y"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "60")), searchTerms = listOf("捕获", "点击", "坐标", "capture", "xy")),
    )

    /** 第五批：截图/录屏/像素/二维码/OCR（截图走无障碍 takeScreenshot，Android 11+）。 */
    private fun visionActions() = listOf(
        ActionInfo(typeId = "take_screenshot", name = "截图保存到文件", category = "media", icon = "📸", fields = listOf(FieldSpec("variable", "路径变量", FieldType.Text, default = "screenshot_path"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("截图", "screenshot")),
        ActionInfo(typeId = "record_video", name = "录像", category = "media", icon = "🎥", fields = listOf(FieldSpec("variable", "路径变量", FieldType.Text, default = "video_path"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("max_seconds", "最长秒数", FieldType.Number, default = "60")), searchTerms = listOf("录像", "video", "camera")),
        ActionInfo(typeId = "check_pixel_color", name = "检查屏幕像素颜色", category = "app", icon = "🎨", fields = listOf(FieldSpec("x", "X", FieldType.Number, default = "100", required = true), FieldSpec("y", "Y", FieldType.Number, default = "100", required = true), FieldSpec("color", "颜色（#RRGGBB）", FieldType.Text, required = true), FieldSpec("tolerance", "容差（0-255）", FieldType.Number, default = "20"), FieldSpec("variable", "结果变量（true/false）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("像素", "颜色", "pixel", "color")),
        ActionInfo(typeId = "read_qr_code", name = "识别二维码/条形码", category = "app", icon = "🔳", fields = listOf(FieldSpec("source", "来源", FieldType.Choice(listOf(ChoiceOption("screen", "当前屏幕截图"), ChoiceOption("file", "图片文件"))), default = "screen"), FieldSpec("path", "图片路径（file 时）", FieldType.Text), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("二维码", "条形码", "qr", "barcode", "scan")),
        ActionInfo(typeId = "generate_qr_code", name = "生成二维码图片", category = "app", icon = "🔳", fields = listOf(FieldSpec("text", "内容", FieldType.Text, required = true), FieldSpec("size", "边长（像素）", FieldType.Number, default = "512"), FieldSpec("variable", "路径变量", FieldType.Text, default = "qr_path"), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("二维码", "生成", "qr", "generate")),
        ActionInfo(typeId = "ocr", name = "图片文字识别（OCR）", category = "app", icon = "🔤", fields = listOf(FieldSpec("source", "来源", FieldType.Choice(listOf(ChoiceOption("screen", "当前屏幕截图"), ChoiceOption("file", "图片文件"))), default = "screen"), FieldSpec("path", "图片路径（file 时）", FieldType.Text), FieldSpec("contains", "只检查是否包含这段文字（留空=输出全文）", FieldType.Text), FieldSpec("variable", "结果变量（全文或 true/false）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("OCR", "文字识别", "识别", "recognize")),
    )

    private fun speechActions() = listOf(
        ActionInfo(typeId = "voice_input", name = "语音识别到变量", category = "media", icon = "🎙️", fields = listOf(FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"), FieldSpec("timeout", "最长（秒）", FieldType.Number, default = "30")), searchTerms = listOf("语音", "识别", "speech", "voice")),
        ActionInfo(typeId = "voice_search", name = "语音搜索", category = "app", icon = "🔎", searchTerms = listOf("语音", "搜索", "voice", "search")),
    )

    private fun aiActions() = listOf(
        ActionInfo(
            typeId = "ai_text", name = "AI 文本处理（OpenAI 兼容接口）", category = "app", icon = "🤖",
            fields = listOf(
                FieldSpec("mode", "任务", FieldType.Choice(listOf(ChoiceOption("custom", "自定义提示词"), ChoiceOption("rewrite", "改写"), ChoiceOption("proofread", "校对"), ChoiceOption("translate", "翻译"), ChoiceOption("summarise", "总结"), ChoiceOption("describe_image", "描述图片（视觉模型）"), ChoiceOption("summarise_macros", "总结全部宏"), ChoiceOption("query", "自由提问"))), default = "query"),
                FieldSpec("input", "输入文本（支持 {变量}）", FieldType.Text, required = true),
                FieldSpec("path", "图片路径（describe_image 用）", FieldType.Text),
                FieldSpec("endpoint", "接口地址（默认 OpenAI 兼容 /chat/completions）", FieldType.Text, default = "https://api.openai.com/v1/chat/completions"),
                FieldSpec("key", "API Key（Bearer）", FieldType.Text, required = true),
                FieldSpec("model", "模型", FieldType.Text, default = "gpt-4o-mini", required = true),
                FieldSpec("temperature", "温度（0-2）", FieldType.Text, default = "0.3"),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
                FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "60"),
            ),
            searchTerms = listOf("AI", "大模型", "LLM", "改写", "翻译", "总结", "校对", "GPT", "openai"),
        ),
    )

    val POSITIONS = listOf(
        ChoiceOption("top", "顶部居中"), ChoiceOption("bottom", "底部居中"), ChoiceOption("top_left", "左上"), ChoiceOption("top_right", "右上"),
        ChoiceOption("bottom_left", "左下"), ChoiceOption("bottom_right", "右下"), ChoiceOption("center", "屏幕中央"),
    )

    /** 第四批：需要特殊权限或走系统界面/广播的设备动作，以及通知交互与邮件/分享类动作。做不了的如实报错。 */
    private fun deviceActions() = listOf(
        ActionInfo(typeId = "set_display_density", name = "设置显示密度（dpi）", category = "device", icon = "🖥", fields = listOf(FieldSpec("dpi", "dpi（如 420、560；0=恢复默认）", FieldType.Number, default = "480", required = true)), searchTerms = listOf("密度", "dpi", "density", "显示大小")),
        ActionInfo(typeId = "set_font_scale", name = "设置字体大小", category = "device", icon = "🔤", fields = listOf(FieldSpec("scale", "缩放（0.85 / 1.0 / 1.15 / 1.3）", FieldType.Text, default = "1.0", required = true)), searchTerms = listOf("字体", "大小", "font")),
        ActionInfo(typeId = "set_invert_colors", name = "设置颜色反转", category = "device", icon = "🎨", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("反转", "颜色", "invert")),
        ActionInfo(typeId = "set_immersive_mode", name = "设置沉浸模式", category = "device", icon = "⛶", fields = listOf(FieldSpec("mode", "模式", FieldType.Choice(listOf(ChoiceOption("off", "关闭"), ChoiceOption("full", "全屏"), ChoiceOption("sticky", "粘性全屏"), ChoiceOption("nav", "隐藏导航栏"))), default = "full")), searchTerms = listOf("沉浸", "全屏", "immersive")),
        ActionInfo(typeId = "set_demo_mode", name = "设置系统演示模式", category = "device", icon = "🎭", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("演示", "demo")),
        ActionInfo(typeId = "set_keyboard", name = "切换输入法", category = "device", icon = "⌨️", fields = listOf(FieldSpec("ime_id", "输入法 ID（设置里查看，如 com.example/.IME）", FieldType.Text, required = true)), searchTerms = listOf("输入法", "键盘", "ime", "keyboard")),
        ActionInfo(typeId = "show_volume_popup", name = "显示音量面板", category = "media", icon = "🔊", fields = listOf(FieldSpec("stream", "音量流", FieldType.Choice(listOf(ChoiceOption("media", "媒体"), ChoiceOption("ring", "铃声"), ChoiceOption("notification", "通知"), ChoiceOption("alarm", "闹钟"))), default = "media")), searchTerms = listOf("音量", "面板", "volume")),
        ActionInfo(typeId = "mute_mic", name = "静音麦克风", category = "media", icon = "🎙️", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("麦克风", "静音", "microphone")),
        // 原版 SetQuickSettingsStateAction：把某个快捷图块置为 开/关/未激活（原来做成用无障碍去点磁贴文字，不是这个语义）
        ActionInfo(
            typeId = "quick_settings_toggle", name = "设置快捷设置磁贴状态", category = "device", icon = "🔲",
            fields = listOf(
                FieldSpec("tile", "磁贴", FieldType.Choice(listOf(ChoiceOption("1", "磁贴 1"), ChoiceOption("2", "磁贴 2"), ChoiceOption("3", "磁贴 3"))), default = "1"),
                FieldSpec("state", "状态", FieldType.Choice(listOf(ChoiceOption("on", "开"), ChoiceOption("off", "关"), ChoiceOption("inactive", "未激活"))), default = "on"),
            ),
            searchTerms = listOf("快捷设置", "磁贴", "图块", "quick settings", "tile"),
        ),
        ActionInfo(typeId = "toggle_hotspot", name = "开关 WiFi 热点", category = "connectivity", icon = "📡", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("热点", "hotspot", "tethering")),
        ActionInfo(typeId = "toggle_nfc", name = "开关 NFC", category = "connectivity", icon = "📶", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("NFC")),
        ActionInfo(typeId = "set_mobile_data", name = "开关移动数据", category = "connectivity", icon = "📶", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("数据", "流量", "data")),
        ActionInfo(typeId = "usb_tethering", name = "开关 USB 网络共享", category = "connectivity", icon = "🔌", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("USB", "共享", "tethering")),
        ActionInfo(typeId = "bluetooth_tethering", name = "开关蓝牙网络共享", category = "connectivity", icon = "🔵", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("蓝牙", "共享", "tethering")),
        ActionInfo(typeId = "accessibility_service_toggle", name = "启用/禁用本应用的无障碍服务", category = "device", icon = "♿", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("无障碍", "accessibility")),
        ActionInfo(typeId = "car_mode", name = "进入/退出车载模式", category = "device", icon = "🚗", fields = listOf(FieldSpec("mode", "模式", FieldType.Choice(listOf(ChoiceOption("enter", "进入"), ChoiceOption("exit", "退出"))), default = "enter")), searchTerms = listOf("车载", "car")),
        ActionInfo(typeId = "clear_app_data", name = "清除应用数据", category = "app", icon = "🧹", fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true)), searchTerms = listOf("清除", "数据", "clear")),
        ActionInfo(typeId = "disable_app", name = "启用/禁用应用", category = "app", icon = "🚫", fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true), FieldSpec.onOffToggle), searchTerms = listOf("禁用", "应用", "disable")),
        ActionInfo(typeId = "disable_camera", name = "启用/禁用相机", category = "device", icon = "📷", fields = listOf(FieldSpec.onOffToggle), searchTerms = listOf("相机", "禁用", "camera")),
        ActionInfo(typeId = "reboot", name = "重启设备", category = "device", icon = "🔁", searchTerms = listOf("重启", "reboot")),
        ActionInfo(typeId = "delete_sms", name = "删除触发本次运行的短信", category = "call_sms", icon = "🗑️", searchTerms = listOf("短信", "删除", "sms")),
        ActionInfo(
            typeId = "notification_reply", name = "回复通知（如消息应用）", category = "notification", icon = "💬",
            fields = listOf(FieldSpec("match", "匹配通知（应用包名或标题包含，留空最近一条）", FieldType.Text), FieldSpec("text", "回复内容", FieldType.Text, required = true)),
            searchTerms = listOf("通知", "回复", "reply"),
        ),
        ActionInfo(
            typeId = "notification_action", name = "点按通知上的操作按钮", category = "notification", icon = "🔔",
            fields = listOf(FieldSpec("match", "匹配通知（应用包名或标题包含，留空最近一条）", FieldType.Text), FieldSpec("index", "第几个按钮（从 1 起）", FieldType.Number, default = "1", required = true)),
            searchTerms = listOf("通知", "操作", "action"),
        ),
        ActionInfo(typeId = "clear_notifications", name = "清除通知", category = "notification", icon = "🧹", fields = listOf(FieldSpec("app", "只清除这个应用（包名，留空全部）", FieldType.App)), searchTerms = listOf("通知", "清除", "clear")),
        ActionInfo(typeId = "send_email", name = "发送邮件", category = "app", icon = "✉️", fields = listOf(FieldSpec("to", "收件人", FieldType.Text, required = true), FieldSpec("subject", "主题", FieldType.Text), FieldSpec("body", "正文", FieldType.Text)), searchTerms = listOf("邮件", "email", "mail")),
        ActionInfo(typeId = "contact_via_app", name = "通过指定应用分享文本", category = "app", icon = "📤", fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true), FieldSpec("text", "内容", FieldType.Text, required = true)), searchTerms = listOf("分享", "应用", "share")),
        ActionInfo(typeId = "whatsapp", name = "发送 WhatsApp 消息", category = "call_sms", icon = "💚", fields = listOf(FieldSpec("number", "号码（含国际区号）", FieldType.Text, required = true), FieldSpec("text", "内容", FieldType.Text)), searchTerms = listOf("whatsapp", "消息")),
        ActionInfo(
            typeId = "launch_and_press", name = "打开应用并点击按钮", category = "app", icon = "🆒",
            fields = listOf(FieldSpec("app", "应用", FieldType.App, required = true), FieldSpec("mode", "定位方式", FieldType.Choice(listOf(ChoiceOption("text", "按文字"), ChoiceOption("id", "按控件 ID"))), default = "text"), FieldSpec("value", "文字 / 控件 ID", FieldType.Text, required = true), FieldSpec("timeout", "等待界面（秒）", FieldType.Number, default = "10")),
            searchTerms = listOf("打开", "点击", "launch", "press"),
        ),
    )

    /** 第四批：流程控制其余（Else If、等待触发器、互斥锁、秒表、分类/触发器启停、宏导入导出）与数据/文本类动作。 */
    private fun flowActions() = listOf(
        ActionInfo(
            typeId = "else_if", name = "Else If（否则如果）", category = "control_flow", icon = "↳",
            fields = listOf(FieldSpec("condition", "条件表达式", FieldType.Text, required = true)),
            controlFlow = ControlFlow.ElseIf, searchTerms = listOf("条件", "否则", "elseif", "分支"),
        ),
        ActionInfo(
            typeId = "wait_until_trigger", name = "等待触发器发生", category = "control_flow", icon = "⏳",
            fields = listOf(
                FieldSpec("event", "等待的事件", FieldType.Choice(WAIT_EVENTS), default = "screen_on"),
                FieldSpec("filter", "过滤（短信发件人/应用包名/通知标题 包含）", FieldType.Text),
                FieldSpec("timeout", "超时（秒，超时继续执行并记失败）", FieldType.Number, default = "60"),
            ),
            searchTerms = listOf("等待", "触发器", "wait", "until"),
        ),
        ActionInfo(
            typeId = "mutex", name = "互斥锁：进入", category = "control_flow", icon = "🔐",
            fields = listOf(FieldSpec("name", "锁名", FieldType.Text, required = true), FieldSpec("mode", "占用中时", FieldType.Choice(listOf(ChoiceOption("wait", "等待"), ChoiceOption("skip", "跳过本宏余下部分"))), default = "wait")),
            searchTerms = listOf("互斥", "锁", "mutex", "临界"),
        ),
        ActionInfo(typeId = "mutex_end", name = "互斥锁：离开", category = "control_flow", icon = "🔓", fields = listOf(FieldSpec("name", "锁名", FieldType.Text, required = true)), searchTerms = listOf("互斥", "锁", "mutex")),
        ActionInfo(
            typeId = "stopwatch", name = "秒表", category = "control_flow", icon = "⏱",
            fields = listOf(FieldSpec("name", "秒表名", FieldType.Text, default = "default"), FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("start", "开始"), ChoiceOption("pause", "暂停"), ChoiceOption("reset", "归零"), ChoiceOption("restart", "归零并重新开始"))), default = "start"), FieldSpec("help", "读取方式", FieldType.Text, default = "用 {stopwatch_名字} 读取，格式 分:秒.毫秒")),
            searchTerms = listOf("秒表", "计时", "stopwatch", "timer"),
        ),
        ActionInfo(
            typeId = "set_category_enabled", name = "启用/禁用整个分类", category = "control_flow", icon = "🗂",
            fields = listOf(FieldSpec("category", "分类名", FieldType.Text, required = true), FieldSpec.onOffToggle),
            searchTerms = listOf("分类", "启用", "禁用", "category"),
        ),
        ActionInfo(
            typeId = "set_trigger_enabled", name = "启用/禁用某个触发器", category = "control_flow", icon = "🎯",
            fields = listOf(FieldSpec("macro_id", "宏", FieldType.Macro, required = true), FieldSpec("trigger_guid", "触发器 GUID", FieldType.Text, required = true, help = "编辑器里长按触发器可复制 GUID"), FieldSpec.onOffToggle),
            searchTerms = listOf("触发器", "启用", "禁用", "trigger"),
        ),
        ActionInfo(typeId = "export_macros", name = "导出全部宏到文件", category = "control_flow", icon = "💾", fields = listOf(FieldSpec("path", "路径（默认 Documents/macrorestore-macros.json）", FieldType.Text, default = "Documents/macrorestore-macros.json")), searchTerms = listOf("导出", "宏", "export")),
        ActionInfo(typeId = "import_macros", name = "从文件导入宏", category = "control_flow", icon = "📥", fields = listOf(FieldSpec("path", "路径（相对=应用外部文件目录）", FieldType.Text, required = true)), searchTerms = listOf("导入", "宏", "import")),
        ActionInfo(typeId = "open_log", name = "打开运行日志界面", category = "control_flow", icon = "📋", searchTerms = listOf("日志", "打开", "log")),
    )

    private fun dataActions() = listOf(
        ActionInfo(
            typeId = "text_manipulate", name = "文本处理", category = "variables", icon = "✂️",
            fields = listOf(
                FieldSpec("input", "输入文本（支持 {变量}）", FieldType.Text, required = true),
                FieldSpec("operation", "操作", FieldType.Choice(TEXT_OPERATIONS), default = "uppercase"),
                FieldSpec("params", "参数（替换 a=>b；截取 起,长；正则 模式=>替换；分割取值 分隔符=>序号；前后缀直接写）", FieldType.Text),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
            ),
            searchTerms = listOf("文本", "大小写", "替换", "正则", "text", "regex"),
        ),
        ActionInfo(
            typeId = "encrypt_text", name = "加密/解密文本（AES）", category = "variables", icon = "🔑",
            fields = listOf(
                FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("encrypt", "加密"), ChoiceOption("decrypt", "解密"))), default = "encrypt"),
                FieldSpec("input", "输入文本", FieldType.Text, required = true),
                FieldSpec("password", "密码", FieldType.Text, required = true),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
            ),
            searchTerms = listOf("加密", "解密", "AES", "encrypt", "decrypt"),
        ),
        ActionInfo(
            typeId = "json_parse", name = "解析 JSON 字段", category = "variables", icon = "🧾",
            fields = listOf(
                FieldSpec("json", "JSON 文本（支持 {变量}）", FieldType.Text, required = true),
                FieldSpec("path", "路径（点号，数组用 [索引]）", FieldType.Text, default = "result.items[0].name"),
                FieldSpec("variable", "结果变量", FieldType.Text, required = true),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
            ),
            searchTerms = listOf("json", "解析", "parse"),
        ),
        ActionInfo(
            typeId = "json_build", name = "生成 JSON 对象", category = "variables", icon = "🧾",
            fields = listOf(FieldSpec("pairs", "键值（每行 键=值）", FieldType.Text, required = true), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")),
            searchTerms = listOf("json", "生成", "build"),
        ),
        ActionInfo(
            typeId = "array_manipulate", name = "数组操作（按行存储）", category = "variables", icon = "📚",
            fields = listOf(
                FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("add", "追加"), ChoiceOption("remove", "删除（按值或序号）"), ChoiceOption("get", "取第 N 项"), ChoiceOption("join", "用分隔符连接"), ChoiceOption("size", "统计项数"), ChoiceOption("clear", "清空"))), default = "add"),
                FieldSpec("variable", "数组变量", FieldType.Text, required = true),
                FieldSpec("value", "值 / 序号", FieldType.Text),
                FieldSpec("separator", "连接分隔符（join）", FieldType.Text, default = ","),
                FieldSpec("target", "结果变量（get/join/size）", FieldType.Text),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
            ),
            searchTerms = listOf("数组", "列表", "array", "list"),
        ),
        ActionInfo(
            typeId = "dictionary_manipulate", name = "字典操作（JSON 对象存储）", category = "variables", icon = "📖",
            fields = listOf(
                FieldSpec("operation", "操作", FieldType.Choice(listOf(ChoiceOption("set", "设置键"), ChoiceOption("get", "读取键"), ChoiceOption("remove", "删除键"), ChoiceOption("clear", "清空"), ChoiceOption("keys", "列出所有键"))), default = "set"),
                FieldSpec("variable", "字典变量", FieldType.Text, required = true),
                FieldSpec("key", "键", FieldType.Text),
                FieldSpec("value", "值", FieldType.Text),
                FieldSpec("target", "结果变量（get/keys）", FieldType.Text),
                FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local"),
            ),
            searchTerms = listOf("字典", "键值", "dictionary", "map"),
        ),
        ActionInfo(typeId = "get_text_by_id", name = "读取控件文字到变量", category = "app", icon = "🔍", fields = listOf(FieldSpec("view_id", "控件 ID（包名:id/名字）", FieldType.Text, required = true), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("控件", "文字", "view", "id")),
        ActionInfo(
            typeId = "screen_contains_text", name = "屏幕是否包含文字", category = "app", icon = "🔍",
            fields = listOf(FieldSpec("text", "文字", FieldType.Text, required = true), FieldSpec("variable", "结果变量（true/false）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")),
            searchTerms = listOf("屏幕", "文字", "包含", "screen"),
        ),
        ActionInfo(typeId = "sensor_read", name = "读取传感器到变量", category = "device", icon = "🌡️", fields = listOf(FieldSpec("sensor", "传感器", FieldType.Choice(SENSORS), default = "light"), FieldSpec("variable", "结果变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("传感器", "光照", "sound", "sensor")),
        ActionInfo(typeId = "get_calendar_events", name = "读取日历事件到变量", category = "app", icon = "📅", fields = listOf(FieldSpec("days_ahead", "未来天数", FieldType.Number, default = "7"), FieldSpec("variable", "结果变量（每行 标题 | 开始 | 结束）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("日历", "事件", "calendar")),
        ActionInfo(typeId = "get_data_used", name = "读取本月已用流量到变量", category = "connectivity", icon = "📊", fields = listOf(FieldSpec("variable", "结果变量（MB）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("流量", "data", "used")),
        ActionInfo(typeId = "get_notifications", name = "读取当前通知到变量", category = "notification", icon = "🔔", fields = listOf(FieldSpec("app", "只看这个应用（包名，留空全部）", FieldType.App), FieldSpec("variable", "结果变量（每行 包名 | 标题 | 内容）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("通知", "列表", "notification")),
        ActionInfo(typeId = "connectivity_wait", name = "等待网络可用", category = "connectivity", icon = "📶", fields = listOf(FieldSpec("timeout", "超时（秒）", FieldType.Number, default = "60")), searchTerms = listOf("网络", "等待", "connectivity")),
        ActionInfo(typeId = "get_location", name = "获取当前位置到变量", category = "device", icon = "📍", fields = listOf(FieldSpec("variable", "结果变量（纬度,经度）", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")), searchTerms = listOf("位置", "定位", "location", "gps")),
        ActionInfo(
            typeId = "http_upload", name = "上传文件（HTTP 多部分表单）", category = "app", icon = "🌐",
            fields = listOf(FieldSpec("url", "URL", FieldType.Text, required = true), FieldSpec("path", "文件路径（相对=应用外部文件目录）", FieldType.Text, required = true), FieldSpec("field", "表单字段名", FieldType.Text, default = "file"), FieldSpec("variable", "响应变量", FieldType.Text, required = true), FieldSpec("scope", "作用域", FieldType.Choice(SCOPE), default = "local")),
            searchTerms = listOf("上传", "upload", "http", "文件"),
        ),
    )

    /** 「等待触发器」可选的事件：都是监听器已经派发的事件名。 */
    val WAIT_EVENTS = listOf(
        ChoiceOption("screen_on", "亮屏"), ChoiceOption("screen_off", "灭屏"), ChoiceOption("power_connected", "接上电源"), ChoiceOption("power_disconnected", "断开电源"),
        ChoiceOption("sms_received", "收到短信"), ChoiceOption("call_incoming", "来电"), ChoiceOption("call_outgoing", "去电"), ChoiceOption("call_ended", "通话结束"),
        ChoiceOption("headphones_plugged", "耳机插入"), ChoiceOption("headphones_unplugged", "耳机拔出"), ChoiceOption("wifi_connected", "WiFi 已连接"), ChoiceOption("wifi_disconnected", "WiFi 已断开"),
        ChoiceOption("bluetooth_on", "蓝牙开启"), ChoiceOption("bluetooth_off", "蓝牙关闭"), ChoiceOption("airplane_mode_on", "飞行模式开启"), ChoiceOption("airplane_mode_off", "飞行模式关闭"),
        ChoiceOption("app_opened", "应用打开"), ChoiceOption("app_closed", "应用关闭"), ChoiceOption("notification_posted", "通知发出"), ChoiceOption("foreground_app", "前台应用切换"),
        ChoiceOption("boot_completed", "开机完成"), ChoiceOption("day_time", "定时时刻"), ChoiceOption("manual", "手动触发"),
    )

    val TEXT_OPERATIONS = listOf(
        ChoiceOption("uppercase", "转大写"), ChoiceOption("lowercase", "转小写"), ChoiceOption("trim", "去首尾空白"), ChoiceOption("reverse", "反转"),
        ChoiceOption("replace", "替换（a=>b）"), ChoiceOption("replace_regex", "正则替换"), ChoiceOption("extract_regex", "正则提取（第 1 个匹配）"),
        ChoiceOption("substring", "截取（起,长）"), ChoiceOption("split_get", "分割后取第 N 项（从 1 起）"), ChoiceOption("length", "字符数"),
        ChoiceOption("prefix", "加前缀"), ChoiceOption("suffix", "加后缀"), ChoiceOption("remove_prefix", "去前缀"), ChoiceOption("remove_suffix", "去后缀"),
        ChoiceOption("base64_encode", "Base64 编码"), ChoiceOption("base64_decode", "Base64 解码"), ChoiceOption("md5", "MD5（十六进制）"), ChoiceOption("sha256", "SHA-256（十六进制）"),
        ChoiceOption("url_encode", "URL 编码"), ChoiceOption("url_decode", "URL 解码"), ChoiceOption("words", "单词数"), ChoiceOption("lines", "行数"),
    )

    val SENSORS = listOf(
        ChoiceOption("light", "环境光（lux）"), ChoiceOption("proximity", "距离（cm）"), ChoiceOption("sound_level", "环境声级（dB 近似）"),
        ChoiceOption("accelerometer", "加速度（x,y,z m/s²）"), ChoiceOption("gyroscope", "角速度（x,y,z rad/s）"), ChoiceOption("magnetic", "磁场（x,y,z μT）"),
        ChoiceOption("pressure", "气压（hPa）"), ChoiceOption("humidity", "湿度（%）"), ChoiceOption("temperature", "环境温度（℃）"), ChoiceOption("step_counter", "计步器累计步数"),
    )

    val SCOPE = listOf(ChoiceOption("local", "局部"), ChoiceOption("global", "全局"))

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
        ActionInfo(typeId = "label", name = "标签（Label）", category = "control_flow", icon = "🏷", fields = listOf(FieldSpec("name", "标签名", FieldType.Text, required = true)), controlFlow = ControlFlow.Label, searchTerms = listOf("标签", "跳转", "goto", "label")),
        ActionInfo(typeId = "goto_label", name = "跳转到标签（GoTo）", category = "control_flow", icon = "➡", fields = listOf(FieldSpec("name", "标签名（只能向后跳到同层标签）", FieldType.Text, required = true)), controlFlow = ControlFlow.Goto, searchTerms = listOf("跳转", "标签", "goto", "label")),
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
                FieldSpec("macro_id", "选择后运行这个宏（以「选择对话框」方式调用）", FieldType.Macro),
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
        ActionInfo(
            typeId = "http_server_response", name = "HTTP 应答（Webhook 双向）", category = "connectivity", icon = "🌐",
            fields = listOf(
                FieldSpec("status", "状态码", FieldType.Number, default = "200", required = true),
                FieldSpec("content_type", "Content-Type", FieldType.Text, default = "application/json"),
                FieldSpec("body", "响应体（支持 {变量}）", FieldType.Text, default = "{}"),
            ),
            searchTerms = listOf("http", "应答", "webhook", "server", "response"),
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

# MacroRestore

Android 自动化应用：**宏 = 触发器（什么时候）+ 动作（做什么）+ 约束（满足什么条件才执行）**。
由 MacroDroid 6.2.9 的 APK 反编译结果对齐还原而来：包布局、核心模型（`SelectableItem` → Trigger/Action/Constraint、
`TriggerContextInfo`）、类型注册方式、JSON 文件持久化、前台服务引擎都对着反编译结构做；代码、资源、文案全部原创。

> 反编译产物只用来**理解架构与功能目录**，没有复制进本仓库；仓库里不含 MacroDroid 的 APK、DEX、资源、图标或文案。

## 包布局（对齐 APK）

单模块 `:app`，包名 `dev.niza.macrorestore`，子包按反编译出来的 `com.arlosoft.macrodroid.*` 归位：

| 包 | 内容 | 反编译里的对应 |
| --- | --- | --- |
| `macro/` | `Macro`、`MacroEngine`、`ExecutionContext` | `macro/Macro`、宏执行与续跑逻辑 |
| `triggers/` | `Trigger`、`TriggerContextInfo`、`TriggerInfo`、`TriggerCatalog`，系统事件监听器 | `triggers/`（452 个类） |
| `action/` | `Action`、`ActionInfo`、`ActionCatalog`、`AndroidActionExecutor` | `action/`（615 个类） |
| `constraint/` | `Constraint`、`ConstraintInfo`、`ConstraintCatalog` | `constraint/`（182 个类） |
| `common/` | `SelectableItem`、字段声明、`Catalogs`、端口（`SystemState`/`ActionExecutor`/`VariableStore`）、MagicText、表达式、时间计算 | `common/SelectableItem`、`magictext` |
| `data/` | JSON 编解码、文件存储、全局变量 | `data/`、Gson 持久化 |
| `service/` | 前台服务 `MacroService` | `MacroDroidService` |
| `ui/` | Compose：宏列表、编辑器、运行日志、权限检查 | 219 个 Activity |

详细对照见 [`docs/alignment.md`](docs/alignment.md)，结构说明见 [`docs/architecture.md`](docs/architecture.md)。

## 现在能做什么

| 类别 | 数量 | 内容 |
| --- | --- | --- |
| 触发器 | 158 种 | 事件类：手动、开机、应用启动完成、亮灭屏、电源、耳机、WiFi 连接/断开/SSID、短信/数据短信/短信已发出、来电/去电/接通/挂断/未接、拨号号码、通知/通知按钮、Toast、界面点击、屏幕出现文字、定时周期、日期时间、每月某日、日出/日落、日历事件、天气指标、应用打开/关闭/指定 Activity/安装/卸载/启停、系统时间被改、系统设置项被改、IP 变化、设备休眠/解锁、SIM 变化、NFC 开关、USB 共享开关、宏结束/启停、引擎禁用/启用、模式切换、全局变量变化、被指定方式调用（场景/悬浮按钮/悬浮文字/气泡/选择对话框/叠层对话框/通知/动画叠层/试运行）、桌面快捷方式、磁贴、按键（音量/媒体）、键盘弹出/收起、摇晃/显著运动/传感器阈值、剪贴板变化、文件变化、定位进入/离开、基站、定位、曲目变化/音乐播放/停止、麦克风录音、收到分享、收到 Intent 广播、Locale/Tasker 插件、收到 Webhook（本机 HTTP 服务器，可双向应答）、场景/悬浮文字显示隐藏、无障碍服务启停、秒表到达、蓝牙信标、邮件到达、最近任务、抽屉开关、logcat 行（需 ADB 授 READ_LOGS）、用户活动（步行/跑步/骑车/静止，Play 服务）、解锁失败（设备管理器）、电源菜单/助手唤起/界面滑动（无障碍事件推断）、指纹传感器滑动（设备需支持且在系统设置开启）、NFC 标签、系统日志条目、AI 工具（MCP，本机 /mcp 端点）、连按电源键、每周某天、蓝牙设备连接/断开、系统截图完成并 OCR 其文字、Wear OS 消息与数据项/Pebble AppMessage、Shizuku 服务连接/断开、工作资料开关、链接/文件被打开（在打开方式里选本应用）。状态类（46 条规格）：WiFi/蓝牙/飞行模式/数据/热点/NFC/漫游/VPN/信号/网络类型/制式/流量、省电/电池温度/充电常亮/息屏显示、自动旋转/同步/深色/自动亮度/亮度/超时/屏保/手电筒/相机占用/锁定/通话中/耳机/USB/底座/铃声模式/勿扰/响铃振动/扬声器/开机时长/四路音量、环境光/距离/方向/朝向/折叠角 |
| 动作 | 215 种 | 25 条可写状态的「设置 X」、音量增减、保持唤醒、强制旋转、切换应用语言、输入法选择器、展开/收起通知栏、Toast、通知、振动、等待、亮屏、锁屏、手电筒、铃声模式、剪贴板、打开应用/网址、发短信、TTS、提示音；流程：If/Else If/Else/End If、Repeat（固定次数/while/until/逐行遍历）、Break/Continue、停止宏、等待触发器发生、互斥锁（等待/跳过）、秒表、运行宏（等待/不等待）、启停宏/分类/触发器、删除宏、禁用/启用引擎、宏导入导出、打开日志、清空/删除变量、写/清/导出日志；对话框：消息/选择/输入/确认；数据：文本处理 22 种操作、AES 加解密、JSON 解析/生成、数组与字典操作、读控件文字、屏幕包含文字、传感器/声级、日历事件、流量、通知列表、等待网络、定位、上传文件；文件：读/写/复制移动删除/打开/分享；网络：HTTP 请求、UDP；媒体：拍照、录音、媒体按键、报时、系统闹钟、音量面板、麦克风静音；系统：拨号/接听/拒接、转发短信/数据短信、读联系人、写日历、通话记录、最后照片、回桌面/返回、通知设置、已安装应用、结束后台应用、打开 Activity、发送 Intent、铃声、壁纸、系统设置项、账户同步、WiFi 扫描、显示密度/字体/颜色反转/沉浸/演示模式/输入法、快捷设置磁贴、热点/NFC/数据/网络共享（受限时如实报错）、无障碍开关、车载模式、清除数据/禁用应用/重启（需 root）、删短信、通知回复/点按/清除、邮件/分享/WhatsApp、打开应用并点击；界面：按文字/ID/坐标点击、输入文字、手势、读屏幕文字；悬浮层：场景、悬浮文字、气泡、叠层对话框、遮罩、拦截触摸、悬浮按钮、边缘光、动画叠层、捕获点击坐标；视觉：截图、录像、像素颜色、二维码识别/生成、OCR；语音识别；AI 文本（OpenAI 兼容接口：改写/校对/翻译/总结/描述图片/总结宏/提问）；其他：模式、生物识别、按键、数字助手、桌面/状态栏图标、应用设置、分享位置、定位间隔、呼吸灯、选文件、快捷方式、JavaScript、Shell（root）、Locale 插件、打开抽屉、记录图表数据点、刷新小部件、屏幕找图、悬浮通知开关、请求解除锁屏、标签/跳转、向 Wear 手表发消息/写数据项、向 Pebble 发 AppMessage、恢复被清除的通知、音频转录（OpenAI 兼容 /audio/transcriptions）、禁用相机（设备管理器）、运行 Java 代码（BeanShell 解释执行）、写入 NFC 标签、启停三星 Routines 例程、相机圈叠层（挖孔摄像头环形/进度环） |
| 约束 | 100 种 | 46 条状态的「是开/是关/等于/高于/低于」、时间段、星期、日期、月份、白天/夜间、IP 地址、宏运行中/已启用、电量、电源、亮屏、耳机、前台应用、表达式、无障碍已启用、应用已启用/已安装、日历忙、分类全部启用、基站、剪贴板包含、比较变量/值、悬浮件显示中、在位置范围内、已 root、已授 ADB、键盘显示中、上次运行距今、桌面在前台、调用方式/由指定触发器调用、麦克风录音中、当前模式、音乐播放中、存在通知、来电响铃、传感器阈值、秒表读数、系统设置项等于、触发器已启用、USB 共享已开启、当前曲目包含、本应用磁贴已添加/刚点击、Shizuku 可用、工作资料已开启、本应用是设备管理器、相机圈叠层显示中、Pebble 手表已连接 |

## 还原进度（全部还原的分批账本）

目标是对 MacroDroid 6.2.9 的全部功能逐类还原。账本是 `docs/coverage.json`（脚本从反编译产物生成类清单，typeId 由实现进度维护），`docs/coverage.md` 是可读版；`CoverageMatrixTest` 守着「标为已还原的类，其 typeId 必须真实存在于目录」。

| 类别 | MacroDroid 类型类 | 已还原 | 普通 App 做不到 | 待还原 |
| --- | --- | --- | --- | --- |
| 触发器 | 146 | 146 | 0 | 0 |
| 动作 | 233 | 233 | 0 | 0 |
| 约束 | 89 | 89 | 0 | 0 |

每完成一个家族就把矩阵里的类标为已还原并重新生成（只统计类名以 Trigger/Action/Constraint 结尾的类型类，jadx 放进同包的混淆辅助类不算）。MacroDroid 6.2.9 的 146 个触发器类、233 个动作类、89 个约束类在本工程里全部有对应实现（目录里 158 种触发器、215 种动作、100 种约束；另有 1 个触发器分隔符、1 个动作分隔符和 2 个动作折叠分组是编辑器用的，不算功能项；多个 MacroDroid 类可对应同一 typeId，如各 InvokedBy* 触发器按来源区分），账本里「普通 App 做不到」一栏已清零。每个类对应的 MacroDroid 中文名与本工程实现见 `docs/mapping.md`（`tools/audit-mapping.ps1` 生成）。

曾被标为「做不到」的项，最后都按可行路径做了（细节见 `docs/architecture.md`）：解锁失败走设备管理器（`AdminReceiver`）；电源菜单/助手唤起/界面滑动用无障碍窗口事件推断；截图内容由系统 UI 的截图通知触发、800 ms 后截屏并 OCR；Wear/Pebble 做手机侧（Wearable 消息/数据 API、PebbleKit 广播，手表侧配套应用不在本工程范围）；Shizuku 集成官方库；工作资料用 `UserManager.isQuietModeEnabled` 轮询；链接/文件被打开做成 `ACTION_VIEW` 入口；恢复通知按「清除通知」时的快照重发到本应用名下；音频转录走 OpenAI 兼容的 `/audio/transcriptions`；磁贴状态由 `QuickTileService` 记录；电源菜单里的「设备控制」面板经 `ControlsProviderService` 把每个宏做成按钮；指纹手势走无障碍服务的 `FingerprintGestureController`（API 26+ 公开接口，之前查错了包名）；「Java 动作」其实是 BeanShell 解释执行（MacroDroid 内嵌的同样是 bsh），不是运行时编译；三星 Routines 走它暴露给第三方应用的内容提供者；「相机圈」是 MacroDroid 自己画的挖孔摄像头环形叠层（`CameraCircleView`），不是系统隐私指示灯；Pebble 连接状态查 Pebble 官方应用的 state 提供者。

账本只证明「有映射」，不证明映射对得上——第十批按 `docs/mapping.md` 把 468 条逐一和反编译源码核对，改掉了 9 处语义错位：NFC 标签（原来映射成 NFC 开关）、系统日志条目（MacroDroid 盯的是自己的运行日志，不是 logcat）、AI 工具 MCP（MacroDroid 走自家 Firebase 云桥接，第三方用不了；本工程改为本机 `/mcp` 端点，标准 JSON-RPC：initialize / tools/list / tools/call）、连按电源键（原来只映射成亮灭屏，现在是 3.5 秒内按压计数）、星期/月份日期（补了「每周某天」触发器）、蓝牙设备连接/断开（补了 ACL 接收器）、快捷方式（补了 `ACTION_CREATE_SHORTCUT` 选宏建桌面快捷方式）、动作块（是调用可复用的宏，不是循环）、分隔符/折叠分组（编辑器用的，不算功能项）。

模拟器实测（Android 12 / API 31 x86_64）：APK 安装、冷启动 3.3 s、前台服务与无障碍服务正常；`java_script` 在应用内 ART 上跑出 `result=42 list=[on-art]`；相机圈叠层挂上/摘除并截图确认；无障碍连接时注册指纹手势回调不崩。第十批实测：亮屏/灭屏/电量/电源连接与断开/飞行模式/蓝牙开启/连按电源键/每周某天定时/系统日志/NFC 标签 Intent/桌面快捷方式运行全部触发成功；MCP 端点 initialize、tools/list、tools/call（含中文参数、宏经「HTTP 应答」回传结果）、未知工具报错、通知回 202 全部正确。实测还抓出两个老 bug 并已修：`SystemEventReceiver` 把无 data 的系统广播和带 `addDataScheme("package")` 的包事件塞在同一个 IntentFilter 里，亮屏/电量/解锁/耳机等从第二批起就一直收不到（现在拆成两个过滤器，有 Robolectric 测试守着）；Webhook 服务器按字节长度读字符流，请求体含中文时卡 15 秒超时（现在按字节读）。未实测：三星 Routines、Pebble、真机指纹手势、Wear 手表侧、蓝牙设备连接（模拟器无法配对）、WiFi 连接/断开（这台模拟器默认走 MOBILE 网络，没有 WiFi 网络可断；matcher 已改为优先用事件带的连接状态，有单元测试）。

第十一批是系统性扫测（`tools/device-sweep.ps1`，同一台 Android 12 模拟器）：每个触发器一个宏（触发即写全局变量），逐项 `adb` 刺激、`run-as` 读偏好判定；动作看系统侧的可观测副作用（短信表、`settings get`、`dumpsys`、时钟应用日志、HTTP 服务器应答体）。结果：第一批 31 个触发器触发 27 个，第二批 6 个全部触发；未触发的 4 个全是环境限制——NFC 开/关（模拟器无 NFC 硬件）、截图（这台 SystemUI 截图后不发通知）、未接来电（模拟器电话状态抖动，手动 RINGING→IDLE 验证正常）；动作 send_sms、set_brightness、force_rotation、set_immersive_mode、set_alarm_clock、vibrate、http_request、open_app、HOME、take_screenshot、media_volume、notification、write_file 生效，flashlight 模拟器无闪光灯。扫测抓出并修掉的真问题：① **19 个 `set_*` 动作在设备上全是死的**——执行器按 `set_` 前缀把动作先交给「设置项」分支，`set_alarm_clock`、`set_immersive_mode`、`set_wallpaper`、`set_macro_enabled`、`set_ringtone`、`set_display_density` 等全被判成「未知设置」，而直调处理器的单元测试一直是绿的；现在只认 `SettingSpecs` 里真实存在的 `set_<id>`，`ActionRoutingTest` 对目录里每个 `set_*` 动作跑一遍；② Webhook 服务器在没有任何宏会「HTTP 应答」时也空等 15 秒，`http_request` 动作（默认超时也是 15 秒）先超时、服务器再写响应就是 Broken pipe；现在只在有匹配的应答宏时才等（`WebhookResponderTest`）；③ 「应用关闭」的 matcher 比对的是 `previous_package`（切过去的新应用），被关的应用永远对不上；Pixel 系桌面的 `getLaunchIntentForPackage` 返回 null，回桌面被当成「没有应用在前台」，前一个应用等不到 closed（`ForegroundAppMatcherTest` + 按 HOME 角色判定桌面）；④ 「收到指定 Intent 广播」的 matcher 没用 Intent 自身的 action，清单接收器在 Android 8+ 又收不到隐式广播——改为按宏配置动态注册（`RECEIVER_EXPORTED`）并随宏列表变化重新对齐；⑤ 文件监听的目标不存在时直接失效，改为盯最近存在的祖先目录按文件名过滤；⑥ 电量读取 `getIntProperty` 在模拟器上停在 100，改读粘性 BATTERY_CHANGED；⑦ Android 11+ 包可见性：清单补 `<queries>`（SET_ALARM、相机、拨号、TTS 等），否则 `resolveActivity` 误报「没有时钟应用」；⑧ 本机 webhook 走明文 HTTP，补 `network_security_config`。扫测脚本本身踩的坑也写进了 `docs/architecture.md` 第 9 节：`adb install -r` 后无障碍服务会被系统记进 Crashed services，`settings put` 同一个值不会重新绑定，必须关→开切换一次；闹钟判据要看时钟应用日志，`dumpsys alarm` 条数不随新建变化。

第十二批把「单元测试全绿 ≠ 设备上能用」再往下压两层。① **悬空触发器审计**：新测试 `TriggerDispatchCoverageTest` 扫主代码里所有 `TriggerContextInfo("<eventType>", …)` 派发点，要求目录里每个触发器的 eventType 都有人派发——一跑就抓出 6 个「界面上能选、设备上永远不会响」的触发器，全部按反编译结果补齐：`boot_completed`（BootReceiver 原来只拉服务不派发；开机时进程还会先被无障碍服务拉起、`AppGraph.start()` 跑在接收器前面，所以接收器写完「待派发」标志要自己派发）、`sunrise_sunset`（事件类型误写成约束用的 `sun_position`，闹钟派发的是自己的 typeId）、`dial_number`（监听没人派发的 `call_outgoing`；MacroDroid 的 DialNumberTrigger 同样由 NEW_OUTGOING_CALL 驱动，号码精确匹配，可选拦截不拨出）、`photo_taken`（MediaStore 图片表观察者，新图才派发 `{photo_path}` `{photo_uri}`）、`sms_sent`（`content://sms` 观察者，和 MacroDroid 的 SMSSentDetectService 一样，新补 `READ_SMS`）、`sensor_threshold`（监听没人派发的 `sensor_changed`，距离只有 near/far 比不了阈值；现在派发光线/距离/加速度原始读数）。② **每个动作跑一遍（Phase 3）**：`CatalogExportTest` 把三张目录导成 JSON，脚本按「目录默认值 + 必填占位 + 逐项覆盖」生成 203 个动作宏（排除 12 个破坏性/需人工的），逐个 `INVOKE_MACRO`，✗ 日志经系统日志触发器收集归因：**0 崩溃**，37 个 ✗ 全是如实的权限/硬件/云端/配置限制；修掉的真缺陷：`open_call_log`/`open_last_photo` 从服务上下文 `startActivity` 少了 `FLAG_ACTIVITY_NEW_TASK`（永远打不开）、`heads_up` 写错表（MacroDroid 写 Global，写成 System 被拒）、`car_mode` 发系统专属广播被拒（改 `UiModeManager`）、`collapse_status_bar` 隐藏 API 被拒（root → 无障碍在 SystemUI 焦点时按返回 → 广播兜底，清单补 `EXPAND_STATUS_BAR`）、`clickByText` 命中不可点的标题 TextView 就放弃（改往上找可点祖先，`launch_and_press`/`ui_click` 因此可用）、`open_app_activity` 不展开 `.Activity` 简写、`sensor_read` 把「有传感器但没上报」误报成「没有传感器」。最终模拟器扫测：第一批 36 个触发器触发 33 个（未触发的 NFC×2、截图是模拟器环境限制），开机触发用真实 `adb reboot` 单独验证；Phase 3 203 个动作 0 崩溃；115 个单元测试全绿。

第十三批把剩下没在设备上刺激过的触发器全部过一遍（`tools/device-sweep.ps1 -Phase4`，69 个：`state_*` 家族、按键/快捷方式/分享/链接/文件/NFC 标签/抽屉/设置变化/剪贴板/模式/宏启停/被调用/应用启动/叠层/麦克风/活动识别/解锁失败/天气/最近任务/电源菜单/蓝牙/飞行模式/电源/时间变更/每月某日/日出日落/无障碍开关/键盘/指定 Activity/摇晃/Locale/MCP/引擎恢复）：**65/69 触发**，剩下 4 个全是模拟器环境限制（Android 12 最近任务在 Launcher3、长按电源键不弹全局操作菜单、API 31 模拟器没法经 adb 开省电、camera2 HAL 打不开相机），逐项原因写在结果表备注里。抓到并修掉的真缺陷有 10 处：`day_of_month` 用周几的解析器读「每月几号」（8 号以后全被过滤、闹钟永远排不上）；键盘收起检测不到（无障碍配置没订阅 `typeWindowsChanged`，补上并加打开期间 500 ms 轮询）；`system_setting_changed` 从不派发（观察者按 `uri.host` 判表名，而它永远是 `settings`，改按 `pathSegments[0]`）；`stay_on` 读 System 表（Android 10+ 搬到 Global）、`ambient_display` 三个世代的键「或」起来（旧键让新键为 0 的设备也读成「开」）；没有观察者的开关状态（通话中/已锁定/自动同步/扬声器/铃声模式）只在别的事件碰巧触发时才评估（加 5 秒轮询）；传感器派生的状态（横竖屏/朝向/光线/距离）要等 60 秒轮询（传感器事件到达即重评）；`ACTION_BATTERY_CHANGED` 不重评、`ACTION_POWER_SAVE_MODE_CHANGED` 没注册；清单漏声明 `PACKAGE_USAGE_STATS`（本月流量永远读不到，真机上连授权入口都没有）；设备管理器策略漏 `<watch-login/>`（系统只给声明了它的管理员投递 `ACTION_PASSWORD_FAILED`，「解锁失败」永远收不到）；前台窗口按包名去重把同包不同类的 Activity 事件丢掉（MacroDroid 按 Activity 类名去重；冷启动先来启动窗口再来真正的 Activity，「打开指定 Activity」永远等不到，改为包名变报应用打开/关闭、类名变报 `activity_launched` 并补启动/关闭选项）。环境侧也查清两类会让无障碍类检查假阴性的坏状态：模拟器跑久了 WindowManager 进入 `mCurrentFocus=null` 不再派发窗口事件（只能重启模拟器），刚开机停在锁屏也会 `mCurrentFocus=null`——注入的 `input` 派发不出去，5 秒后 ANR「Application does not have a focused window」把进程杀掉；脚本现在开机后先滑动解锁、焦点为 null 直接终止本轮。另：`am force-stop` 会清掉该应用的 `enabled_accessibility_services`，每次 force-stop 后都要重新关→开无障碍。最终 121 个单元测试全绿。

第十五批把 100 种约束逐个在设备上验证（`tools/device-sweep.ps1 -Phase6`，API 35 模拟器）：每种约束建「应满足 / 应不满足」两个宏（宏级约束 + 「运行 Java 代码」写全局变量），用 `INVOKE_MACRO` 调用（走 `launchMacroById → executeMacro`，宏级约束照常检查），在对应状态下各调用一次、最后读变量判定；59 种状态类按探针（BeanShell 读全部 `SettingSpecs` 当前值）自动判定（开关建开/关两个变体、多值每个取值一个、数值「低于极大/高于极大」），其余 41 种手写配置 + 刺激序列（电源/蓝牙/亮屏/桌面/设置前台/键盘/应用禁用/WRITE_SECURE_SETTINGS 撤销/无障碍/日历/定位/来电/录音/朗读/叠层/抽屉/剪贴板/磁贴/设备管理器/工作资料）；末尾再验引擎语义。终轮 **105/106 行通过**，唯一读不到的是折叠角（非折叠屏模拟器）。抓到并修掉的真缺陷：`app_enabled` 只排 `DISABLED` 漏了 `DISABLED_USER`；没装 Pebble 时 `pebble_connected` 的「已断开」永远为假；`power_connected` 只看 status（模拟器 `dumpsys battery unplug` 后 status 仍是 CHARGING，改按 plugged）；前台应用检测按「可启动」过滤把设置的搜索页（`com.android.settings.intelligence`，无桌面入口）丢掉、前台包名停在上一个应用，且无障碍路径与 UsageStats 兜底都排除本应用。按反编译源码补齐的引擎语义：宏级约束可选「任一满足即可」（原版 `Macro.isConstraintOrCondition`）；同一宏允许多个实例并行（原版 `canInvoke` 不看是否在运行，去掉按宏的 `Mutex`，按实例登记）；「运行宏（等待）」拒绝调用链里已在跑的目标（自己等自己 / A→B→A，原版 `invokeActionsPreventInfiniteLoop`）；「取消活动宏」能取消别的宏的全部/其他实例（原版 `CancelActiveMacroAction`）；「设置变量」补上布尔取反 / 整数 +1 / -1 / 随机值（原版 `SetVariableAction`）；快捷设置磁贴从 1 个固定磁贴改为原版的 3 个可配置磁贴 + 引擎开关磁贴，状态由「设置快捷设置磁贴状态」动作写、「快捷图块状态」约束读（原版 `MacroDroidTileService1~3` / `MacroDroidOnOffTileService` / `SetQuickSettingsStateAction` / `QuickTileStateConstraint`）。扫测脚本本身的坑：`dpm remove-active-admin` 对非 testOnly 管理器是空操作，注销只能由应用自己调 `removeActiveAdmin`（用「运行 Java 代码」动作）；`settings put secure accessibility_enabled 0` 不解绑服务，要清 `enabled_accessibility_services`；`am start -a android.settings.SETTINGS` 会把上次留在顶部的搜索页任务带回前台，要 `-f 0x10008000`；「存在通知」约束按原版不计本应用自己发的通知；布尔类约束的「应不满足」宏只能在状态翻转后调用。128 个单元测试全绿。
第十四批先修真机闪退：Debug 包装到 Android 15 手机上打开即崩，而 API 31 模拟器上 13 批扫测全绿却查不出——targetSdk≥34 的应用动态注册「不全是系统广播」的 IntentFilter 必须带 `RECEIVER_EXPORTED/RECEIVER_NOT_EXPORTED`，`SystemEventReceiver` 没带，Android 14+ 直接抛 `SecurityException` → `MacroService` 创建失败 → 闪退（拉 `system-images;android-35;google_apis;x86_64` 建 AVD 复现并验证）。随后 Phase 5（`-Phase5`）把前四批没覆盖的 47 种触发器过完：30 种能在模拟器刺激的全部触发（手动/助手/日历/基站/耳机/IP 变化/音乐播停/Pebble/屏幕文字/SIM 变化/飞行/制式/信号/数据/漫游/音量×3/Toast/蓝牙/USB 共享开关/工作资料开关/WiFi 连接断开），19 种（蓝牙设备、BLE 信标、数据短信、邮件、指纹手势、曲目变化、Shizuku、显著运动、折叠角、底座、热点、耳机状态、NFC、手电筒、USB 外设、VPN、Wear×2）写明环境限制；修掉 5 处真缺陷：Pebble 接收器只在 onCreate 注册一次且被紧随其后的重注册注销、`cell_type` 读的变量没人赋值永远「未知」、音量四路只在 60 秒轮询评估、热点开关没人赋值、蜂窝信号按强度等级判在 Android 15 上开关飞行模式都没有边沿（改按原版 `onServiceStateChanged` 的 `STATE_IN_SERVICE`）。再加 `-StartupAudit` 开机静默审计（37 个边沿宏启动后不刺激等 45 秒），抓到并修掉 5 处「开机即误触发」：USB 网络共享已关闭（`TETHER_STATE_CHANGED` 是粘性广播，注册瞬间回放）、蜂窝信号开启（StateMonitor 基线早于电话服务回调）、电量高于（`BATTERY_CHANGED` 粘性回放首次观测即派发）、WiFi 已连接（`registerNetworkCallback` 对现有网络立刻回调）、无障碍服务已启用（每次绑定 `onServiceConnected` 都派发）；原版都是先建基线再比对（`USBTetheringTrigger.lastKnownState`、`BatteryLevelTriggerReceiver.a=-1`、`SignalOnOffTrigger` 的持久化 `lmss`、`AccessibilityServiceStateTrigger` 设置观察者）。终轮只剩基站「进入范围」开机即触发——原版 `CellTowerService` 上一轮小区列表开机为空，是原版行为。125 个单元测试全绿；扫测从此必须含 API 35 镜像。

其他：

- MagicText：文本里写 `{变量}`，来源依次是 `{loop_index}`/`{macro_name}` → 局部变量 → 全局变量 → 触发上下文数据（`{sms_sender}`、`{notif_title}`、`{app_package}`……）→ 内置时间变量（`{year}` `{month}` `{day}` `{hour}` `{minute}` `{weekday_name}` `{date}` `{time}`）。
- 表达式：`&& || ! ( )` 与 `== != > >= < <=`，如 `{battery_level} <= 20 && {wifi_connected} == true`；字符串比较不分大小写。
- 边沿触发：电量、WiFi/蓝牙/飞行模式这类状态型触发器只在「不满足→满足」时触发一次。
- 同一宏允许多个实例并行（原版行为），每个实例独立登记；「运行宏（等待）」拒绝调用链里已在跑的目标（自己等自己 / A→B→A 没有尽头）；「取消活动宏」可取消别的宏的全部实例或除自己外的实例；动作失败记录后继续，不中断宏。
- 宏级约束默认「全部满足」，编辑器里约束 ≥2 个时可切「任一满足即可」（原版 `isConstraintOrCondition`）；动作自带的约束永远是「与」。
- 运行日志最多保留 300 条，界面里可隐藏调试级。
- 宏列表存为 `files/macros.json`，支持导入（按 id 合并）与导出。

## 构建

```bash
./gradlew :app:testDebugUnitTest   # 单元测试（引擎/表达式/目录 + Robolectric：存储、事件映射、闹钟）
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
pwsh -File tools/device-sweep.ps1  # 模拟器系统性扫测（第一批 37 个触发器 + 动作，末尾重启验证开机）；-Phase2 第二批；-Phase3 目录里每个动作跑一遍；-Phase4 第四批；-Phase5 第五批；-StartupAudit 开机静默审计；需要 PowerShell 7
```

环境：JDK 17、Android SDK Platform 37.1（`compileSdk 37` + `compileSdkMinor 1`）、AGP 9.5.3、Kotlin 2.5.0、Gradle 9.8.0。
`settings.gradle.kts` 在非 CI 环境把阿里云 Maven 镜像放在最前（国内直连 4 MB/s 以上），官方源在后兜底；CI 走官方源 + GCS 镜像。
推 `v*` tag 会由 GitHub Actions 跑测试、构建并发布 APK。

## 安装后要做的

首页会列出缺的权限，按需授权：通知、短信/电话、蓝牙、相机、通知监听（「收到通知」触发器）、
无障碍（「应用打开/关闭」触发器、前台应用约束、锁屏动作）、修改系统设置（亮度）、悬浮窗（后台打开应用）、精确闹钟（定时触发器）。

几处系统级限制与 MacroDroid 相同，动作会如实报告而不是假装成功：

- Android 10+ 普通应用不能直接开关 WiFi（`setWifiEnabled` 返回 false），需要 ADB/Shizuku 授权。
- 飞行模式需要 `WRITE_SECURE_SETTINGS`：`adb shell pm grant dev.niza.macrorestore android.permission.WRITE_SECURE_SETTINGS`。
- 后台打开应用/网址需要「显示在其他应用上层」。

## 路线图（与原版仍有的差距）

- 变量只有字符串一种类型：整数/小数靠表达式与「设置变量」的 +1/-1/随机值隐式转换，字典/数组由 dictionary/array 动作维护；原版的变量表按类型（布尔/整数/小数/字符串/字典）声明并按类型弹出不同的输入界面。
- 模板库（MacroDroid 云端模板）、账号同步、Pro 授权、崩溃上报依赖其服务器，不在本工程范围；导入导出是本工程自己的 JSON，不兼容 MacroDroid 的备份文件。
- 界面是 Compose 自绘（宏列表/编辑器/日志/权限/快捷设置磁贴/抽屉/小部件/磁贴），不是原版 219 个 Activity 的逐屏复刻。

## 许可

Apache License 2.0。

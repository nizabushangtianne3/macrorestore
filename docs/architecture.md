# MacroRestore 架构

按代码现状描述结构，方便找代码。路径缩写：`…/dev/niza/macrorestore/` = `app/src/main/kotlin/dev/niza/macrorestore/`。

## 1. 包布局与依赖方向

单模块 `:app`，包按反编译出来的 `com.arlosoft.macrodroid.*` 归位。依赖只能向下：

````
ui/ ─────────────┐   service/ ──┐   triggers/（监听器）──┐
                  ▼              ▼                        ▼
      macro/（Macro、MacroEngine、ExecutionContext）◄── action/（ActionExecutor 实现）
                  │
                  ▼
   triggers/ + action/ + constraint/（模型与目录） ──► common/（SelectableItem、字段声明、Catalogs、端口、MagicText、表达式、时间）
                                                            │
                                                            ▼
                                                       data/（JSON、文件存储）
````

| 包 | 放什么 |
| --- | --- |
| `common/` | `SelectableItem`（`ItemConfig` → `IdentifiedItem` → `SelectableItem`）、`FieldSpec`/`FieldType`/`ItemSummaries`、`Catalogs`、三个端口（`SystemState`/`VariableStore`/`ActionExecutor`）、`MagicText`、`Expression`、`ScheduleCalc`、`AndroidSystemState`、`Admin`（设备管理器：是否启用/申请激活/禁用相机）、`ShizukuBridge`（Shizuku 绑定/断开 → `shizuku_state` 事件，可用性给约束） |
| `triggers/` | `Trigger`、`TriggerContextInfo`、`TriggerInfo`、`TriggerCatalog`；系统事件监听：`SystemEventReceiver`、`CallMonitor`、`ManifestReceivers`（Boot/Sms/OutgoingCall/Alarm）、`AdminReceiver`（设备管理器：解锁失败 → `failed_login`）、`AlarmScheduler`、`NotificationMonitor`（曲目读取、清除通知快照、系统截图通知 → 截屏 OCR → `screenshot_taken`）、`AccessibilityMonitor`（键盘/Toast/点击/内容变化/按键/滚动、电源菜单与助手窗口推断、指纹手势 `FingerprintGestureController`、`captureScreen`）、`SystemEventReceiver`（亮灭屏/电源/耳机/蓝牙开关/飞行模式/电量/解锁/NFC/网络共享 + 连按电源键计数；无 data 的广播与带 scheme 的包事件分成两个 IntentFilter）、`ExtraMonitors`（摇晃/设置项/剪贴板/定位/基站/媒体/日历/文件/天气/工作资料）、`IntentReceivers`（Intent/Locale 插件/数据短信/收到分享/`ACTION_VIEW`）、`NfcTagActivity`（清单 NDEF_DISCOVERED：`macrorestore://tag/<名字>` → `nfc_tag`）、`BluetoothDeviceReceiver`（ACL 连接/断开 → `bluetooth_device`）、`SystemLogMatcher`、`PowerPressCounter`、`WearListenerService`（Wear 消息/数据项）与 `PebbleMessageReceiver`、`QuickTileService`、`WeatherCache` |
| `action/` | `Action`、`ActionInfo`/`ControlFlow`、`ActionCatalog`、`AndroidActionExecutor`（老分支 + 处理器链）、`ActionContext`/`ActionHandler`/`EngineConnector`/`EngineBridge`，处理器：`MacroControlActions`（含互斥锁/等待触发器/秒表/分类触发器启停/宏导入导出）、`DialogActions`、`FileActions`、`NetworkActions`、`MediaActions`、`SystemActions`（含三星 Routines 启停，逻辑在 `SamsungRoutines`：内容提供者 `externalprovider`/`routinetestprovider`）、`DeviceActions`（含 `Shell`、恢复通知、禁用相机）、`UiActions`、`DataActions`（含 `JsonPaths`、`Crypto`、`LocationFix`）、`OverlayActions`（含相机圈 `camera_circle`）、`VisionActions`（截图/录像/像素/二维码）与 `Ocr`（ML Kit，供截图内容触发器复用）、`SpeechActions`、`AiActions`（OpenAI 兼容接口：文本与 `/audio/transcriptions` 转录）、`WearableActions`（Wear 消息/数据项、Pebble AppMessage）、`MiscActions`（含 `java_script`）、`BeanShellScript`（bsh 2.0 解释器入口 + 脚本里的 `macro` 对象 `ScriptApi`） |
| `constraint/` | `Constraint`、`ConstraintInfo`、`ConstraintCatalog` |
| `macro/` | `Macro`、`MacroEngine`、`ExecutionContext`、`LogEntry`、`MacroRunResult`、`LogLevel` |
| `common/`（续） | `Stopwatches`：命名秒表，`{stopwatch_名字}` 读取 |
| `data/` | `MacroFile`/`MacroJson`、`MacroFileStore`、`SharedPreferencesVariableStore` |
| `service/` | `MacroService` 前台服务；`MacroControlsService`（电源菜单「设备控制」面板：每个启用的宏一个按钮，点了以 `power_menu` 方式调用） |
| `overlay/` | `OverlayManager`（按 tag 挂到 WindowManager）、`CameraCircleView`（挖孔摄像头环形/进度环叠层，tag `camera_circle`） |
| `notification/` | 通知渠道、`Notifier`（宏通知） |
| `action/BeanShellScript` | `Interpreter().set("macro", ScriptApi).set("appContext", ctx).eval(script)`：纯 JVM 字节码解释器，d8 后在 ART 上运行（模拟器实测）。`ScriptApi` 暴露 `setVariable/setGlobalVariable/getVariable/magic/evaluate/log`；脚本最后一行表达式写进结果变量；`EvalError`/`TargetError` 的信息进日志 |
| `ui/` | Compose 界面；`DialogBus`/`DialogHostActivity`（宏对话框宿主）、`MediatorBus`/`MediatorActivity`（替宏启动相机等并等结果）、`NfcWriteBus`/`NfcWriteActivity`（读卡模式下往标签写 URI 记录）、`ShortcutPickerActivity`（`ACTION_CREATE_SHORTCUT` 选宏建桌面快捷方式）/`ShortcutRunActivity`（快捷方式被点击 → `shortcut_pressed` 或直接运行） |
| `service/McpEndpoint` | 本机 MCP（Streamable HTTP，`POST /mcp`）：JSON-RPC `initialize`/`ping`/`tools/list`/`tools/call`，工具 = 带 `mcp_tool` 触发器的宏；`tools/call` 派发 `mcp_request` 并等「HTTP 应答」动作（触发器可不等待直接回 `response_text`）。MacroDroid 的 MCP 走自家 Firebase 云桥接，第三方用不了，这里是本机直连 |

## 2. 事件流

````
系统事件                                  界面（Compose）
  开机/亮屏/电源/耳机/蓝牙/飞行模式/电量 ─┐      宏列表 ─ 编辑器（触发器/动作/约束/变量）─ 运行日志
  短信 RECEIVE_SMS / 去电 NEW_OUTGOING_CALL │            │ 读写
  电话状态 PhoneStateListener               │            ▼
  WiFi NetworkCallback                      │      AppGraph.save → MacroFileStore（macros.json）
  通知监听 NotificationListenerService       │      AppGraph.save → MacroEngine.submit
  无障碍 TYPE_WINDOW_STATE_CHANGED          │            │
  闹钟 AlarmManager（timer / day_time）      │            ▼
            │                               │      MacroEngine
            ▼                               │        onEvent：按目录匹配触发器（边沿触发只响一次）
  AppGraph.dispatch(TriggerContextInfo) ◀───┘        → 宏级约束 → 动作序列（If/Else/Repeat/Stop 由引擎处理）
                                                     → 普通动作交给 ActionExecutor
                                                          │
                                                 AndroidActionExecutor（Toast/通知/WiFi/短信/TTS…）
````

事件名是监听器与目录的契约：监听器只负责把系统事件翻译成 `TriggerContextInfo(eventType, variables)` 派发，匹配规则留在 `TriggerCatalog`，便于单测。

## 3. 数据模型

| 类 | 作用 | 对应 MacroDroid 反编译结构 |
| --- | --- | --- |
| `Macro` | 名称、图标、分类、启用态、`triggers`、`actions`、`constraints`、局部变量 `variables` | `macro/Macro` 的同名列表 |
| `IdentifiedItem` / `SelectableItem` | 有 GUID、可启用的条目；后者再加 `constraints`（触发器/动作可挂条目约束） | `common/SelectableItem` |
| `Trigger` / `Action` / `Constraint` | 三个 `@Serializable` 数据类：`typeId` + `config: Map<String, String>`（+ 动作的 `label` 备注） | `triggers/Trigger`、`action/Action`、`constraint/Constraint` |
| `TriggerContextInfo` | 事件类型、命中的触发器 GUID、宏 id、事件自带数据、时间戳、嵌套上下文 | `triggers/TriggerContextInfo` |

配置统一用字符串表而不是每种类型一个数据类：字段由 `FieldSpec` 声明（键、标签、控件类型、默认值、是否必填、帮助），界面按声明生成表单，引擎按键读取。加一种条目不用改界面代码。

## 4. 目录与注册（`Catalogs` + 三张 `*Catalog`）

`Catalogs` 是唯一入口：三组分类、三张表，按 typeId 查找。

| 注册项 | 声明什么 |
| --- | --- |
| `TriggerInfo` | 名字、分类、图标、字段、监听哪些 `eventTypes`、是否 `edgeTriggered`、搜索词、`matcher(Trigger, TriggerContextInfo, SystemState)` |
| `ActionInfo` | 名字、分类、图标、字段、`controlFlow` 角色（`If/Else/EndIf/RepeatStart/RepeatEnd/Stop/SetVariable` 由引擎执行，`None` 交给执行器） |
| `ConstraintInfo` | 名字、分类、图标、字段、`evaluate(Constraint, ExecutionContext)` |

`CatalogTest` 守着目录的一致性：id 唯一、分类存在、每个注册项的字段键不重复、默认配置能过校验、控制流角色齐全。

## 5. 引擎语义（`macro/MacroEngine`）

- `submit(macros)` 替换宏列表；`onEvent(event)` 是所有系统事件的入口；`fireManual(id)` 只对带「手动触发」的宏生效；`runNow(macro)` 强制运行（忽略触发器，可关掉宏级约束检查），界面上的「立即运行」用它。
- **匹配**：对每个启用宏的每个触发器，事件类型在其 `eventTypes` 里且 `matcher` 为真才算命中；一次事件每个宏最多启动一次。
- **边沿触发**：`edgeTriggered` 的触发器记住上一次匹配结果，只在 false→true 时命中。电量「低于 20%」不会每掉 1% 都触发一次。
- **约束**：宏级约束不满足整次跳过（结果 `skipped`）；动作自带的约束不满足只跳过该动作。未知约束类型按不满足处理并记日志。宏级约束的组合方式 `Macro.constraintLogic`：`and`（默认）全部满足，`or` 任一满足（原版 `Macro.isConstraintOrCondition`，编辑器里多个约束时可切）。
- **控制流**：`If` 为假跳到同层 `Else` 之后或 `End If` 之后；从真分支遇到 `Else` 跳到配对的 `End If`；`Repeat 开始/结束` 之间按次数执行，`{loop_index}` 从 1 起；`停止当前宏` 置取消位，引擎在下一个动作前退出。配对按嵌套深度计算，找不到配对时跳到序列末尾。
- **并发**：同一宏允许多个实例并行（原版 `canInvoke` 不看是否在运行；第十五批起去掉按宏的 `Mutex`），每个实例登记在 `instances` 表里；`runMacroById`（动作「运行宏」等待）拒绝调用链里已在跑的目标（自己等自己 / A→B→A 没有尽头，原版 `invokeActionsPreventInfiniteLoop`），用协程上下文 `MacroCallStack` 判断。「取消活动宏」动作 = `cancelMacroInstances(macroId, except)`：取消目标宏的其他实例（取消协程 + 置 `cancelled`），`scope=all` 时本实例也置取消位、下一个动作前停。
- **失败**：动作抛异常或返回失败都记入 `failures` 与日志，宏继续执行。
- **日志**：`LogEntry` 环形保留最近 300 条，`minLogLevel` 可过滤。

## 6. 端口（`common/Ports.kt`）

| 端口 | 引擎用它做什么 | 安卓实现 |
| --- | --- | --- |
| `SystemState` | 时间、电量、充电、亮屏、WiFi/SSID、蓝牙、飞行模式、耳机、前台包名 | `common/AndroidSystemState` |
| `VariableStore` | 全局变量 | `data/SharedPreferencesVariableStore` |
| `ActionExecutor` | 执行普通动作，返回 `ActionOutcome(success, message)` | `action/AndroidActionExecutor`（主线程执行，按 typeId 分派，权限不足/系统限制如实返回失败原因） |

## 7. 安卓宿主

| 位置 | 职责 |
| --- | --- |
| `AppGraph` | 手工装配：引擎、文件存储、全局变量、调度器、执行器都是进程级单例；`save()` 写文件并 `engine.submit`；监听 `engine.macros` 变化后 `AlarmScheduler.reconcile` |
| `service/MacroService` | 前台服务（`specialUse`）：常驻通知 + 动态注册 `SystemEventReceiver`、`CallMonitor`、WiFi `NetworkCallback`、Pebble `RECEIVE_<uuid>` 接收器、蓝牙 ACL 接收器，并启动 `ShizukuBridge`。Pebble 这类非系统广播在 Android 14+ 必须用 `RECEIVER_EXPORTED` 注册，否则抛 SecurityException只在界面启动和开机时拉起 |
| `triggers/ManifestReceivers` | `BootReceiver`（开机/升级后拉服务）、`SmsReceiver`、`OutgoingCallReceiver`、`AlarmReceiver`：清单登记，进程被杀后也能把宏跑起来 |
| `triggers/AdminReceiver` | `DeviceAdminReceiver`，清单里带 `BIND_DEVICE_ADMIN` 与 `@xml/device_admin`：解锁失败派发 `failed_login`；用户需在系统设置里主动启用，`Admin.requestActivate` 会拉起系统页 |
| `triggers/WearListenerService` | `WearableListenerService`：手表侧配套应用发来的消息 → `wear_message`，数据项变化 → `wear_data`（键值展开进上下文变量） |
| `service/MacroControlsService` | `ControlsProviderService`（Android 11+）：`createPublisherForAllAvailable` 列出启用的宏，`performControlAction` 调 `launchMacroById(id, "power_menu")` |
| `common/ShizukuBridge` | `Shizuku.addBinderReceivedListener/DeadListener` → `shizuku_state(available)`；`isAvailable()` 给 `shizuku_available` 约束；`MainActivity.onStart` 在未授权时 `requestPermission` |
| `triggers/AlarmScheduler` | 把 `timer` / `day_time` 触发器的下一次时刻交给 `AlarmManager`；周期触发器以「上次排定时刻」为基准累加，睡过几个周期只补一次 |
| `triggers/NotificationMonitor` | `NotificationListenerService`，跳过自己、分组摘要、常驻通知；「清除通知」动作前记快照供「恢复通知」重发；看到 SystemUI 的截图通知后 800 ms 截屏 OCR 派发 `screenshot_taken(screenshot_text)` |
| `triggers/AccessibilityMonitor` | `TYPE_WINDOW_STATE_CHANGED` 报前台包名（opened/closed）与锁屏，窗口类名含 `GlobalActions` → `power_menu`，Google/Gemini 等助手包的 Search/Assistant 窗口 → `assistant_activated`，`TYPE_VIEW_SCROLLED` 按 scrollDelta 推方向 → `swipe(direction)`（800 ms 去抖）；服务连上时经 `getFingerprintGestureController()` 注册 `onGestureDetected` → `fingerprint_gesture(gesture)`（设备需支持且用户在系统设置开启；标志位到方向的映射沿用 MacroDroid 的实测）；界面自动化与 `captureScreen` 读屏需 `canRetrieveWindowContent` |
| `ui/` | `MacroListScreen`、`MacroEditorScreen`（四个 Tab）、`ItemDialogs`（选择器、按字段声明生成的表单、条目级约束、应用选择器）、`LogScreen`、`PermissionsCard` |

## 8. 怎么加一种触发器 / 动作 / 约束

1. **触发器**：在 `TriggerCatalog` 加一项（`typeId`、分类、字段、`eventTypes`、`matcher`，状态型打开 `edgeTriggered`）→ 在 `triggers/` 加一个监听器，把系统事件派发成同名 `eventType`。动态注册广播时注意：声明了 data scheme 的 IntentFilter 不匹配没有 data 的 Intent，`ACTION_PACKAGE_*`（带 `package:` 数据）必须和其他无 data 的广播分开注册；非系统广播（第三方应用发的自定义 action）在 Android 14+ 要用 `ContextCompat.registerReceiver(..., RECEIVER_EXPORTED)`。`CatalogTest` 会检查 id 唯一、分类存在、默认值能过校验。
   `TriggerDispatchCoverageTest` 还会扫主代码里的 `TriggerContextInfo("<eventType>", …)` 派发点，要求每个触发器的 eventType 都有人派发——第十二批它一跑就抓出 6 个「界面上能选、设备上永远不会响」的触发器（`boot_completed`、`sunrise_sunset`、`dial_number`、`photo_taken`、`sensor_threshold`、`sms_sent`）。
2. **动作**：在 `ActionCatalog` 加一项 → 在对应的 `ActionHandler`（如 `SystemActions`、`OverlayActions`）的 `handle` 里加分支（新家族就新建一个处理器并挂进 `AndroidActionExecutor` 的处理器链），权限/系统能力不足时返回 `ActionOutcome.failure("原因")`。`set_` 前缀不保留给设置项，但执行器只把 `SettingSpecs` 里真实存在的 `set_<id>` 交给设置项分支，其余一律走处理器链——`ActionRoutingTest` 对目录里每个 `set_*` 动作跑一遍，不许出现「未知设置」或「尚未实现」（第十一批前这里按前缀一刀切，19 个 `set_*` 动作在设备上全被判成「未知设置」，直调处理器的测试却全是绿的）。
3. **约束**：在 `ConstraintCatalog` 加一项，`evaluate` 只读 `ExecutionContext`（`state` 设备状态、`now()`、`resolve()` 变量、`triggerContext` 事件数据）。
4. 新字段类型：`FieldType` 加一个子类，`ItemDialogs.FieldEditor` 加对应控件。

## 9. 构建

`settings.gradle.kts` 在非 CI 环境把阿里云镜像（gradle-plugin / google / public）放在官方源之前；Gradle 只在 404 时换下一个仓库。
Robolectric 运行时下载 android-all 镜像同理（`robolectric.dependency.repo.url`）。

### 模拟器实测（没有真机时）

SDK 里的 `system-images;android-31;google_apis;x86_64` + `emulator`（WHPX）45 秒开机；AVD 放 `D:\Codex\tools\android-sdk\avd`（`ANDROID_AVD_HOME`）。流程：`adb install -r -g app-debug.apk` → `adb shell am start -W -n dev.niza.macrorestore/.ui.MainActivity` → `adb logcat -d --pid=$(adb shell pidof …)` 看有没有异常 → 想跑宏就把一份 `macros.json` 用 `run-as` 写进 `files/`、重启应用，再 `am broadcast -a dev.niza.macrorestore.INVOKE_MACRO -n ….triggers.IntentReceiver --es macro_id <id> --es source intent`；叠层用 `dumpsys window windows` 看窗口、`screencap` 截图核对；悬浮窗权限用 `appops set … SYSTEM_ALERT_WINDOW allow`，无障碍用 `settings put secure enabled_accessibility_services`。纯 .class 的 jar（如 bsh）要在设备上单独试，必须先 `d8` 成 dex 并把 jar 资源一起带上，ART 才认。 MCP 端点用 `adb forward tcp:18089 tcp:8089` 后向 `http://127.0.0.1:18089/mcp` POST JSON-RPC；NFC 标签可用 `am start -a android.nfc.action.NDEF_DISCOVERED -d macrorestore://tag/<名字>` 模拟扫描；快捷方式选择器 `am start -a android.intent.action.CREATE_SHORTCUT -n <pkg>/.ui.ShortcutPickerActivity`。

### 系统性扫测（`tools/device-sweep.ps1`，需要 PowerShell 7）

单元测试直调处理器/接收器，测不出「注册类静默失效」和「分派错位」——第十批的 IntentFilter 混用、第十一批的 `set_*` 前缀吞动作，都是模拟器扫出来的。脚本的做法：每个触发器一个宏（触发 → BeanShell 写全局变量 `sw_<名>`），装 APK、推 `macros.json`，逐项 `adb` 刺激，`run-as cat shared_prefs/global_variables.xml` 判定哪些触发了；动作按可观测副作用判定（sms 表、`settings get`、`dumpsys`、时钟应用日志、HTTP 服务器应答体）。

- `pwsh -File tools/device-sweep.ps1`：第一批 31 个触发器（屏幕/电源/包增删启/通话短信/空闲/Intent/通知/磁贴/定位/文件/秒表/应用开关/界面点击/滑动/截图/webhook）+ 排定触发器 + 一组动作；`-Phase2`：设置项状态/logcat/解锁/webhook 触发器 + 系统动作（短信、亮度、旋转、沉浸、闹钟、闪光灯、振动、HTTP、打开应用、HOME、截图）；`-SkipSetup` 跳过装包。
- 判定要看「权威来源」：闹钟看时钟应用自己的日志 `logcat -d -s AlarmClock:I`（`HandleApiCalls: Created new alarm / Updated alarm`，同一时刻已存在时是更新；`dumpsys alarm` 条数不随新建变化），截图/文件看变量（外部目录 shell 和 `run-as` 都没权限列）。
- 无障碍服务在 `adb install -r` + `am force-stop` 后会被系统记进 `Crashed services`，再 `settings put` 同一个值是空操作、不会重新绑定，应用打开/点击/滑动触发器全部收不到；必须在装包并启动应用之后「关→开」切换一次，脚本里是 `Enable-A11y`，并查 `dumpsys accessibility` 的 `Crashed services` 为空。
- 刺激手段：自动旋转 `settings put system accelerometer_rotation`，深色 `cmd uimode night yes`，电量 `dumpsys battery set level`（会发 BATTERY_CHANGED，但 `getIntProperty` 不变，读电量要走粘性广播），锁屏解锁 `locksettings set-pin 1234` + `input text`，卸载/恢复应用 `pm uninstall --user 0` / `pm install-existing`，定位 `adb emu geo fix <lon> <lat>`（定位间隔设 1 分钟，默认 5 分钟会节流），电话 `adb emu gsm call/accept/cancel`，磁贴先 `cmd statusbar expand-settings` 再 `click-tile`，doze `dumpsys deviceidle force-idle`。
- 诊断通道：「系统日志出现条目」触发器（字段是 `text`）配「运行 Java 代码」把 `{log_text}` 追加进全局变量，就能在 adb 侧读到每个动作的 ✓/✗ 原因。
- 已知环境限制：模拟器无 NFC 硬件、无闪光灯，这台 SystemUI 截图后不发通知，默认网络是 MOBILE 没有 WiFi 可断，`call_missed` 偶发（电话状态抖动）。
- `-Phase3`：目录里每个动作在设备上跑一遍。`CatalogExportTest` 把三张目录导成 `app/build/catalog/catalog.json`，脚本按「目录默认值 + 必填字段占位 + 逐项覆盖」生成 `p3_<typeId>` 宏（排除 12 个破坏性/需人工的），逐个 `INVOKE_MACRO`，✗ 日志经「系统日志出现条目」触发器收集进全局变量 `errs`（`宏名|日志`），按宏名归因；先跑普通动作，连接/显示类的放最后并恢复系统状态；最后用亮屏触发器验证 `disable_macrodroid`（暂停挡的是事件，显式调用照常能跑）。判读原则：✗ 里「权限/硬件/云端/配置」类是如实的，要追的是「未知设置 / 尚未实现 / 异常栈 / 崩溃 / 永远不返回」。
- Phase 3 抓到并修掉的真缺陷（单元测试都没覆盖到）：从服务上下文 `startActivity` 必须带 `FLAG_ACTIVITY_NEW_TASK`（通话记录/最后一张照片永远打不开）；`heads_up_notifications_enabled` 在 Global 表不在 System 表；车载模式用 `UiModeManager.enableCarMode/disableCarMode`（`ENTER_CAR_MODE` 广播 Android 10+ 只许系统发）；`StatusBarManager.collapsePanels()` 反射被隐藏 API 策略拒绝（logcat `reflection, denied`）→ root `cmd statusbar collapse` → 无障碍在 SystemUI 焦点时按返回 → `CLOSE_SYSTEM_DIALOGS` 广播兜底；`clickByText` 命中的是列表项里不可点的标题 TextView，要往上找可点击祖先；`Intent.setClassName` 不展开 `.Activity` 简写；传感器存在但 2 秒没上报别报成「没有传感器」。
- 开机时序：进程会先被无障碍服务拉起（`Application.onCreate → AppGraph.start()`），BootReceiver 在其后才写「待派发」标志，所以接收器写完标志要自己调 `dispatchPendingBootEvent()`，`start()` 里也查一次兜底。
- 模拟器刺激的坑：定位触发器是边沿的，设备已经在目标点上时再发同一个 `geo fix` 不算「进入」，先 `geo fix 0 0` 再回目标点；光线传感器要 `adb emu sensor set light N` 才上报第一个事件；Android 12 的快捷设置没有「Wi‑Fi」磁贴，叫「Internet」；设置首页重启后冷启动慢，`ui_click` 的点击要等 `mCurrentFocus` 出现 `com.android.settings` 再点。
- `-Phase4`（第十三批）：第一/二/三批没覆盖的 69 个触发器逐个刺激——`state_*` 家族、按键/快捷方式/分享/链接/文件/NFC 标签/抽屉/设置变化/剪贴板/模式/宏启停/被调用/应用启动/叠层/麦克风/活动识别/解锁失败/天气/最近任务/电源菜单/蓝牙/飞行模式/电源/时间变更/每月某日/日出日落/无障碍开关/键盘/指定 Activity/摇晃/Locale/MCP/引擎恢复。结果表与逐项归因在 `outputs/模拟器扫测结果.md`「第四批」。抓到并修掉的真缺陷：`day_of_month` 用周几的 `parseDays`（只留 1..7）解析「每月几号」，8 号以后全被过滤、闹钟永远排不上（改 `parseDaysOfMonth`，Robolectric 守着）；键盘收起检测不到（无障碍配置没订阅 `typeWindowsChanged`，IME 窗口消失时没有任何事件；补上并加「键盘打开期间每 500 ms 看一次」的兜底）；`system_setting_changed` 从不派发（观察者按 `uri.host` 判表名，而 `content://settings/<表>/<键>` 的 host 永远是 `settings`，改按 `pathSegments[0]`）；`stay_on` 读 System 表（Android 10+ 搬到 Global）、`ambient_display` 三个世代的键「或」起来（旧键 `ambient_display_enabled=1` 让 `doze_always_on=0` 的设备也读成「开」，改为新键存在就只认新键）；通话中/已锁定/自动同步/扬声器/铃声模式这些没有观察者的开关状态只在别的事件碰巧触发 `refreshAll` 时才评估（加 5 秒 `quickTicker`）；传感器派生的状态（横竖屏/朝向/光线/距离/加速度）只在 60 秒轮询评估（传感器事件到达即重评）；`ACTION_BATTERY_CHANGED` 不触发重评、`ACTION_POWER_SAVE_MODE_CHANGED` 没注册（补上，MacroDroid 的 `BatterySaverTriggerReceiver` 盯的就是后者）；清单漏声明 `PACKAGE_USAGE_STATS`（本月流量永远读不到，真机上用户连「使用情况访问」授权入口都没有）；设备管理器策略漏 `<watch-login/>`（系统只给声明了它的管理员投递 `ACTION_PASSWORD_FAILED`，「解锁失败」永远收不到，MacroDroid 同样声明了它）；前台窗口按包名去重把「同包不同类」的 Activity 事件丢掉（MacroDroid 的 `AppActivityLaunchedTrigger` 按类名去重；冷启动先来启动窗口再来真正的 Activity，「打开指定 Activity」永远等不到；改为包名变报应用打开/关闭、类名变报 `activity_launched`，并补启动/关闭选项）。
- `-Phase5`（第十四批）：前四批没覆盖的 47 种触发器——手动/助手/日历/基站/耳机/IP 变化/音乐播停/Pebble/屏幕文字/SIM 变化/飞行/制式/信号/数据/漫游/音量/Toast/蓝牙/共享/工作资料等 30 种能在模拟器刺激，19 种（蓝牙设备、BLE 信标、数据短信、邮件、指纹手势、曲目变化、Shizuku、显著运动、折叠角、底座、热点、耳机状态、NFC、手电筒、USB 外设、VPN、Wear×2）写明环境限制。抓到并修掉的真缺陷：Pebble 接收器只在 onCreate 注册一次且塞进数据短信列表、被紧随其后的重注册注销（广播入队 0 个接收器）；`cell_type` 读的 `StateMonitor.cellType` 只有声明没人赋值，永远「未知」（改按 `TelephonyManager.networkType` 实时映射）；音量四路只在 60 秒轮询评估（放进 5 秒快轮询）；热点开关没人赋值（`WIFI_AP_STATE_CHANGED` + 共享接口列表顺带更新）；蜂窝信号按信号强度等级判在 Android 15 上开关飞行模式都没有边沿（飞行模式下电话服务不发强度回调；改按原版 `onServiceStateChanged` 的 `STATE_IN_SERVICE`）。
- `-StartupAudit`（第十四批）：开机静默审计。37 个边沿宏（每个边沿触发器开/关两版 + 基站）全新安装启动后不刺激等 45 秒，读偏好看哪些自己触发。首轮抓到 4 处开机误触发并修掉：`usb_tethering_off`（`TETHER_STATE_CHANGED` 是粘性广播，注册瞬间回放一次，引擎边沿记忆默认 false 就触发了；原版 `USBTetheringTrigger` 在注册前先读 `lastKnownState` 基线，现在注册前从粘性广播/`getTetheredIfaces` 读现状，且 `tetherArray` 系统发的是 ArrayList（Android 14+ 还是懒解包值，`getStringArrayExtra` 读成 null）要两种都认）；`state_signal`（StateMonitor 先于 CallMonitor 起步读基线，电话服务没回调时读成「关」，首次回调变「开」就成了假边沿；未知必须返回 null 让首读只建基线）；`battery_level`（`BATTERY_CHANGED` 粘性回放首次观测即派发；原版 `BatteryLevelTriggerReceiver.a=-1` 首次只建基线、之后只在电量数值变化时评估）；`wifi_connected`（`registerNetworkCallback` 对现有网络立刻回调 `onAvailable`，先记注册前有没有 WiFi 网络，首个回调与之相同不派发）；`accessibility_enabled`（每次绑定 `onServiceConnected` 都派发，原版是设置表观察者只在切换时比对；伴生对象记上一次状态，首次只建基线）。终轮只有 `cell_tower` 开机即触发——原版 `CellTowerService` 上一轮小区列表开机为空，「进入范围」在范围内就触发，是原版行为。
- `-Phase6`（第十五批）：100 种约束逐个验证——每种约束两个宏（应满足/应不满足），宏级约束 + BeanShell 写全局变量，用 `INVOKE_MACRO` 调用（走 `launchMacroById → executeMacro`，宏级约束照常检查），在对应状态下各调用一次，最后读变量判定。状态类 59 种按探针（BeanShell 读全部 `SettingSpecs` 当前值）自动判定：开关建开/关两个变体、多值每个取值一个、数值「低于极大/高于极大」；其余 41 种手写配置 + 刺激序列（电源/蓝牙/亮屏/桌面/设置前台/键盘/应用禁用/WRITE_SECURE_SETTINGS 撤销/无障碍/日历/定位/来电/录音/朗读/叠层/抽屉/剪贴板/磁贴/设备管理器/工作资料）。同一脚本末尾还验引擎语义：同一宏多实例并行（两次启动计数=2）、「取消活动宏」取消其他实例后 20 秒内没有后续动作、宏级约束「或」。抓到并修掉的真缺陷：`app_enabled` 只排 `DISABLED` 漏了 `DISABLED_USER`（`pm disable-user`）；`pebble_connected` 没装 Pebble 时 `disconnected` 永远为假；`power_connected` 只看 status（模拟器 `dumpsys battery unplug` 后 status 仍是 CHARGING，改按 plugged）；前台应用检测按「可启动」过滤把设置的搜索页（`com.android.settings.intelligence`，无 LAUNCHER 入口）丢掉、前台包名停在上一个应用，且无障碍路径与 UsageStats 兜底都排除本应用（「前台应用为本应用」永远不成立）；宏级约束只支持与（原版 `isConstraintOrCondition` 有或）、同一宏串行（原版允许多实例）、「取消活动宏」只能停当前实例（原版可取消别的宏的全部/其他实例）、「设置变量」只有赋值（原版还有布尔取反/整数 ±1/随机值）、快捷设置磁贴只有 1 个固定磁贴（原版 3 个可配置 + 引擎开关，状态由「设置快捷设置磁贴状态」动作写、「快捷图块状态」约束读）。
- Phase 6 刺激经验：`settings put secure accessibility_enabled 0` 不会解绑服务（Enabled services 仍列着），要清 `enabled_accessibility_services`；`am start -a android.settings.SETTINGS` 会把上次留在顶部的搜索页任务带回前台（包名变成 intelligence），要 `-f 0x10008000` 清任务重开；「存在通知」约束按原版不计本应用自己发的通知，用 `cmd notification post -t <标题> <tag> <正文>` 从 shell 发；布尔类约束（电源/蓝牙/无障碍/ADB）的「应不满足」宏只能在状态翻转后调用，首轮在开状态就把两个都调了会假阳性；`cmd statusbar add-tile` 不回调 `onTileAdded`、`sysui_qs_tiles` 对 targetSdk≥34 不可读，所以「磁贴已添加」判定不可靠（原版也没有这个概念，改成三态）；google_apis 镜像没有 `su`（`is_rooted` 只能验不满足）；`getAllNetworks()` 对刚注册还在校验的 WiFi 偶发看不到。
- **边沿触发器的「现状不是变化」原则**：引擎的边沿记忆默认 `false`，所以任何「首次观测就派发」的源都会在开机/重启服务时误触发已满足的条件。粘性广播（`BATTERY_CHANGED`、`TETHER_STATE_CHANGED`、`DOCK_EVENT`、`HEADSET_PLUG`）、注册即回调的 API（`registerNetworkCallback`、`registerTelephonyCallback`、无障碍 `onServiceConnected`、传感器）都要先建基线再比对；基线读不到时返回 null 而不是猜一个值（`SettingIO.read` 的 null 让 `StateMonitor.refresh` 首读只记不派发）。传感器/天气/定位这类周期检查的「首次观测即满足会触发」与原版一致（`LightSensorTrigger.s_oldLightLevel` 初值 0），没动。
- **扫测必须含 API 35 镜像**：真机（Android 15）打开即闪退在 API 31 模拟器上 13 批扫测全绿——targetSdk≥34 动态注册「不全是系统广播」的过滤器必须带 `RECEIVER_EXPORTED/NOT_EXPORTED`，否则 `SecurityException` 直接把服务搞崩；`LISTEN_SIGNAL_STRENGTH` 注册成功却零回调；音量三路最大索引是 7（`--set 14` 被拒）。镜像 `system-images;android-35;google_apis;x86_64`（1.74 GB）走 fast_download 直连 5 MB/s，解压到 `D:\Codex\tools\android-sdk\system-images\android-35\google_apis\`，AVD `mr35`；启动不能加 `-no-audio`（音量会固定、`cmd media_session volume --set` 不生效）。
- Phase 5 刺激经验：模拟器 AndroidWifi 没有真实外网，联网校验失败后框架永久禁用自动连接（`NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT`），WiFi 触发器必须 `cmd wifi connect-network AndroidWifi open` 显式连接；WiFi 成为默认网络才有 IP 边沿（飞行模式造不出，eth0 不变）；制式/信号用 `cmd connectivity airplane-mode enable/disable`；Toast 用设置 → 关于手机连点版本号（这页 `uiautomator dump` 拿不到 idle，用固定坐标 540 2090）；工作资料安静模式标志只能从桌面切（抽屉 → 长按 Work 标签 → Pause work apps，`am stop-user` 不置标志），`pm create-user --profileOf 0 --managed Work` 建资料；Pebble 广播 `am broadcast -a com.getpebble.action.RECEIVE_<uuid> --es message_data ...`，宏里的接收器要随宏列表重注册且不能和别的接收器共用一个列表。
- 状态类触发器是边沿的：条件要「从不满足变为满足」才触发，启动时就已满足的条件永远不会触发。刺激前必须把状态置到基线、等轮询读到基线，再置目标值；「流量高于」的阈值要按当前流量动态设（当前值 + 1 MB）再制造真实流量。模拟器坑：`adb root` 重连期间的 `adb emu sensor set` 可能被吞，传感器刺激要在刺激前再复位一次，且基线值必须与设备当前值不同（同值不产生传感器事件，首个读数 `previous=null` 按设计不派发，就没有边沿）；`isKeyguardLocked()` 在没有安全锁时灭屏后为 false，「设备已锁定」要先 `locksettings set-pin`；`cmd power set-mode`、`settings put global low_power`、自动省电阈值都不改 `PowerManager.isPowerSaveMode`（API 31 模拟器验不了省电）；`isSpeakerphoneOn` 在无通话时卡 true（只能在新模拟器上验一次）；camera2 HAL 打不开相机（`AvailabilityCallback` 不回调）；Android 12 最近任务在 Launcher3 没有 SystemUI 的 Recents 窗口；`input --longpress KEYCODE_POWER` 是睡眠/唤醒切换、不弹 GlobalActions，做完电源菜单检查要亮屏解锁再继续，否则后面的界面类检查全在灭屏下进行。
- 物理按键：`adb shell input keyevent` 注入的事件不经过 `AccessibilityService.onKeyEvent`，要 `adb root` 后 `sendevent /dev/input/event1 1 115 1; sendevent /dev/input/event1 0 0 0; … 115 0`（event1 是 AT 键盘，KEY_VOLUMEUP=115）。
- **模拟器的两类坏状态**（都会让无障碍类检查假阴性，脚本已加焦点健康检查、焦点为 null 直接终止本轮）：① 跑了几小时后 WindowManager 进入 `mCurrentFocus=null`，不再派发 `TYPE_WINDOW_STATE_CHANGED` / `TYPE_WINDOWS_CHANGED`，`stop; start` 修不好，只能重启模拟器；② 刚开机停在锁屏也是 `mCurrentFocus=null`——只 `KEYCODE_WAKEUP` 不滑开，应用就启动在锁屏后面没有焦点窗口，注入的 `input` 派发不出去，5 秒后 ANR「Input dispatching timed out (Application does not have a focused window)」→「关闭应用」→ 进程被杀，紧随其后的检查全挂。另：`am force-stop <pkg>` 会把该应用的 `enabled_accessibility_services` 和 `accessibility_enabled` 直接清空，每次 force-stop 后都要 `Enable-A11y`（关→开切换并核对 `Crashed services` 为空）。
- 日出/日落到点验证别从 `dumpsys alarm` 猜：最晚的一条闹钟往往是别的触发器重排到下月的（每月某日 UTC 23:00 = 本机 07:00）。让应用自己调 `ScheduleCalc.nextSun` 把下一次日落写到全局变量，脚本再算「90 秒后」的偏移重推宏。
- 流量：`NetworkStatsManager.querySummaryForDevice` 需要 `PACKAGE_USAGE_STATS`（清单声明 + adb `appops set <pkg> GET_USAGE_STATS allow`），对新流量是实时的；模拟器 ping 出不去（slirp 不转发 ICMP）、`adb reverse` 走回环不计流量，用 `nc` 走 HTTP 拉阿里云镜像（请求要带 `User-Agent`，`(printf ...; sleep 2) | nc -w 30 mirrors.aliyun.com 80 | head -c 6000000`）制造真实流量。

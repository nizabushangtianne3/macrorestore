# 对齐说明

本文记录 MacroDroid 6.2.9 反编译出来的结构是怎样对齐到本项目的，以及哪些部分还没有还原。

> 本文是第二批（2026-12-31）时的对齐快照，数字与「未做」标注早已过时：最新账本见 `coverage.md`（触发器 146/146、动作 233/233、约束 89/89 全部还原），逐类语义对照见 `mapping.md`，设备上的逐项验证见 `outputs/模拟器扫测结果.md`。

## 1. 反编译对象与结果

| 项 | 值 |
| --- | --- |
| 文件 | `MacroDroid自动化助手(高)6.2.9_901000005.apk`（82 MB） |
| 包名 / 版本 | `com.arlosoft.macrodroid`，versionCode 902000009，versionName 6.2.9 |
| SDK | minSdk 24 / target 36 / compile 37 |
| 工具 | jadx 1.5.7（`--show-bad-code`），输出在 `D:\Codex\work\macrodroid-decompile-20261231\` |
| 规模 | 9 个 dex、49,392 个类、534 个类反编译出错（第三方 SDK 为主）；应用自身代码未混淆 |
| 组件 | 219 Activity、111 Service、93 Receiver、14 Provider |
| 原生库 | 仅 arm64-v8a，21 个 so |

## 2. 结构对齐

| MacroDroid 6.2.9（反编译所见） | MacroRestore |
| --- | --- |
| 包 `macro/`（`Macro` 持有触发器/动作/约束列表与局部变量）、宏执行与续跑逻辑 | `macro/Macro`、`macro/MacroEngine`、`macro/ExecutionContext` |
| `common/SelectableItem`：Trigger/Action/Constraint 的共同基类（GUID、启用态、条目级约束、MagicText、权限检查、导入导出） | `common/ItemConfig` → `IdentifiedItem` → `SelectableItem` |
| `triggers/Trigger`、`action/Action`、`constraint/Constraint` 三个基类 | 同名数据类：`typeId` + `config: Map<String, String>` |
| `triggers/TriggerContextInfo`：按事件种类携带 payload（来电、短信、通知、日历、文件、地理围栏……），有嵌套上下文 | `triggers/TriggerContextInfo(eventType, variables, nested)` |
| 每种类型一个信息项（`getItemType/getName/getIcon/分类/constructItem`），选择器按分类分组、带搜索词 | `TriggerInfo/ActionInfo/ConstraintInfo` + `Catalogs`；字段用 `FieldSpec` 声明，匹配/求值逻辑也在注册项里 |
| `Action.invokeAction`、`getRequiredPermissions`；控制流由 `computeActionScopes`/`checkActionsFlowControl` 计算；`kill()` | 引擎内 `runRange` 处理控制流；普通动作交给 `ActionExecutor`；失败不中断 |
| 宏用 Gson 序列化成 JSON 文件；Room（`MacroDroidRoomDatabase`）只存系统日志/用户日志等小表；导入导出走 `MacroExportData` | `data/MacroJson` + `MacroFileStore`（kotlinx.serialization，临时文件 + 改名）；日志在内存环形缓冲；导入按 id 合并 |
| `MacroDroidService` 前台服务 | `service/MacroService` 前台服务（specialUse） |
| `MacroDroidAccessibilityServiceJellyBean`、`NotificationService`、`StartupReceiver`、`PackageReplacedReceiver`、短信/电话相关 Service、Quick Settings 磁贴 | `triggers/AccessibilityMonitor`、`NotificationMonitor`、`BootReceiver`、`SmsReceiver`、`OutgoingCallReceiver`、`CallMonitor`、`SystemEventReceiver` |
| `action/services/*`（UploadPhoto、SendEmail、FileOperation、CameraVideoRecording……）、`triggers/services/*`（Location、Weather、CellTower、DetectedActivities……） | `action/AndroidActionExecutor` 内按 typeId 分派 |
| 219 个 Activity（列表、编辑器、各类选择器与配置页） | Compose：`MacroListScreen`、`MacroEditorScreen`、`ItemDialogs`、`LogScreen` |

## 3. 功能目录覆盖

MacroDroid 的每种类型是一个（或多个）类文件；本项目每种类型是目录里的一个注册项。对照按功能族归并：

| 功能族 | MacroDroid 中的对应 | MacroRestore |
| --- | --- | --- |
| 手动/按钮/快捷方式 | Manual trigger、Floating button、Widget pressed、Tile | `manual`（列表页「立即运行」可对任何宏强制运行） |
| 开机/升级 | StartupReceiver / PackageReplacedReceiver | `boot_completed` + `BootReceiver` |
| 屏幕亮灭 | Screen On/Off | `screen_on` / `screen_off` |
| 电量/电源 | Battery level、Power connected/disconnected | `battery_level`（边沿）、`power_connected` / `power_disconnected` |
| 耳机/底座 | Headset plug、Dock | `headphones_plugged` / `headphones_unplugged`（底座未做） |
| WiFi/蓝牙/飞行模式/热点/VPN/GPS/信号 | Connectivity 类触发器 | WiFi 连接/断开/SSID、蓝牙开关、飞行模式开关（热点、VPN、GPS、信号未做） |
| 短信 | SMS received / sent | `sms_received`（sent 未做） |
| 通话 | Incoming / outgoing / call ended | `call_incoming` / `call_outgoing` / `call_ended` |
| 通知 | Notification | `notification_posted`（应用 + 标题/内容包含） |
| 时间 | Day/Time、Regular interval、Timer、Sunrise/Sunset、Calendar | `day_time`、`timer`（Timer、日出日落、日历未做） |
| 应用 | Application opened/closed、App install/remove | `app_opened` / `app_closed`（安装/卸载未做） |
| 传感器/界面交互/位置/天气/变量变化/Webhook/HTTP | 对应各类 | 未做 |
| 动作：提示与通知 | Toast、Notification、Popup、Vibrate | `toast`、`notification`、`vibrate` |
| 动作：设备开关 | WiFi/Bluetooth/Airplane/Hotspot/GPS/Mobile data/Sync | `set_wifi`、`set_bluetooth`、`set_airplane_mode`（其余未做；WiFi/飞行模式受系统限制见 README） |
| 动作：屏幕与声音 | Brightness、Screen on/off、Flashlight、Ringer mode、Media volume、Play sound、TTS | `set_brightness`、`screen_on`、`screen_off`、`flashlight`、`ringer_mode`、`media_volume`、`play_tone`、`speak` |
| 动作：应用与通信 | Open app、Open URL、Send SMS、Email、HTTP request、Intent | `open_app`、`open_url`、`send_sms`（Email/HTTP/Intent 未做） |
| 动作：流程控制 | If/Else/End If、Repeat/End Repeat、Wait、Stop、Run Macro、Action Block | `if`/`else`/`end_if`、`repeat_start`/`repeat_end`、`wait`、`stop_macro`（Run Macro、Action Block 未做） |
| 动作：变量 | Set variable、Variable increment、Dictionary/Array 操作 | `set_variable`（字符串局部/全局变量；整数/小数/字典/数组类型未做） |
| 约束 | Time of day、Day of week、Battery、Power、Screen、Headset、WiFi/SSID、Bluetooth、Foreground app、Variable、Location、… | `time_range`、`day_of_week`、`battery_level`、`power_connected`、`screen_on`、`headphones_connected`、`wifi_connected`、`bluetooth_enabled`、`foreground_app`、`expression` |

数字对比（2026-12-31 第二批后）：MacroDroid 的类型类 147 / 268 / 89（去掉基类与配置类），本项目目录 76 / 55 / 63 个注册项，对应已还原 59 / 50 / 45 类；逐类账本见 `coverage.md`，`CatalogTest` 保证每个注册项都能从默认值构造并通过校验，`CoverageMatrixTest` 保证账本不虚报。

## 4. 尚未还原的部分

- 触发器 AND/OR 组合、宏的多实例策略、宏间调用、动作组（ActionBlock）、模板库（`templatestore`）。
- 变量类型系统（整数/小数/字典/数组）、MagicText 的完整内置变量与系统设置变量（`magictext`）。
- 场景（`scene`，106 文件）、桌面小部件（`widget`/`homescreen`）、Quick Settings 磁贴、悬浮按钮/悬浮文字、气泡引导。
- 传感器、位置/地理围栏/基站扫描、天气、日历、媒体播放、Wear、语音助手、AI、Firebase、根/Shizuku 助手通道、HTTP 服务/Webhook。
- 系统日志/用户日志的 Room 持久化（本项目只在内存保留最近 300 条）。

## 5. 法律与设计边界

本仓库是独立实现：所有代码、界面文案、图标均为原创，不含 MacroDroid 的 APK、DEX、资源、图标、文案或反编译产物；
反编译只用于理解架构与功能目录，本文记录的是结构性事实（类名、包名、数量、调用关系），不是代码。
MacroDroid 是 Ardentapps 的商标，本项目与该公司无关。

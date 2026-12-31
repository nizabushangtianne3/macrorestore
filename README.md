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

| 类别 | 数量 | 已接系统事件 / 已可执行 |
| --- | --- | --- |
| 触发器 | 22 种 | 手动、开机、亮屏/灭屏、电量高于/低于（边沿）、电源接插、耳机插拔、WiFi 连接/断开/SSID、蓝牙开关、飞行模式开关、收到短信、来电/去电/通话结束、收到通知、定时周期、日期时间、应用打开/关闭 |
| 动作 | 27 种 | Toast、通知、振动、等待、WiFi、蓝牙、飞行模式、亮度、亮屏、锁屏、手电筒、铃声模式、剪贴板、打开应用、打开网址、发短信、TTS 朗读、媒体音量、提示音、设置变量、If/Else/End If、Repeat/End Repeat、停止宏 |
| 约束 | 11 种 | 时间段（支持跨午夜）、星期、电量高于/低于、电源、亮屏、耳机、WiFi/SSID、蓝牙、前台应用、表达式 |

其他：

- MagicText：文本里写 `{变量}`，来源依次是 `{loop_index}`/`{macro_name}` → 局部变量 → 全局变量 → 触发上下文数据（`{sms_sender}`、`{notif_title}`、`{app_package}`……）→ 内置时间变量（`{year}` `{month}` `{day}` `{hour}` `{minute}` `{weekday_name}` `{date}` `{time}`）。
- 表达式：`&& || ! ( )` 与 `== != > >= < <=`，如 `{battery_level} <= 20 && {wifi_connected} == true`；字符串比较不分大小写。
- 边沿触发：电量、WiFi/蓝牙/飞行模式这类状态型触发器只在「不满足→满足」时触发一次。
- 同一宏的事件串行执行（排队的下一次触发不会并行跑两份），不同宏并行；动作失败记录后继续，不中断宏。
- 运行日志最多保留 300 条，界面里可隐藏调试级。
- 宏列表存为 `files/macros.json`，支持导入（按 id 合并）与导出。

## 构建

```bash
./gradlew :app:testDebugUnitTest   # 单元测试（引擎/表达式/目录 + Robolectric：存储、事件映射、闹钟）
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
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

## 路线图

- 触发器 AND/OR 组合宏、宏「多实例」策略、宏间调用（Run Macro）、动作组（ActionBlock）。
- 变量类型（整数/小数/字典）、`{变量}` 的更多内置变量、系统设置类动作。
- 场景（Scene）、桌面小部件、模板库。

## 许可

Apache License 2.0。

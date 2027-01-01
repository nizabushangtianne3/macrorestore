# MacroDroid 类 → 本工程实现 对照表

由 `tools/audit-mapping.ps1` 生成（2027-01-01）。「MacroDroid 文案」取自反编译产物 alues-zh-rCN/strings.xml 里 Info 类引用的 R.string 键（没有中文就退英文）；「本工程」是目录 typeId 与名称。状态类规格（Wi-Fi/蓝牙/亮度…）由 SettingSpecs 生成，名称一栏写「状态规格」。

## 触发器

| MacroDroid 类 | MacroDroid 文案 | 本工程 typeId | 本工程名称 |
| --- | --- | --- | --- |
| AccessibilityServiceStateTrigger | 无障碍服务状态 | `accessibility_enabled|accessibility_disabled` | 状态规格 |
| ActivityRecognitionTrigger | 活动识别 | `user_activity` | 用户活动变化 |
| AirplaneModeTrigger | 飞行模式已更改 | `airplane_mode_on|airplane_mode_off` | 状态规格 |
| AndroidWearTrigger | Android Wear (Wear OS) | `wear_message` | 手表发来消息（Wear OS） |
| AppActivityLaunchedTrigger | 应用 Activity 启动/关闭 | `app_activity_launched` | 指定 Activity 启动/关闭 |
| AppEnabledTrigger | 应用启用/停用 | `app_enabled_changed` | 应用被启用/禁用 |
| ApplicationInstalledRemovedTrigger | 应用安装/卸载/更新 | `app_installed|app_removed` | 状态规格 |
| ApplicationLaunchedTrigger | 应用启动/关闭 | `app_opened` | 应用打开 |
| AssistantActivatedTrigger | 语音助手已激活 | `assistant_activated` | 语音助手被唤起 |
| AutoRotateChangeTrigger | 自动旋转已更改 | `state_auto_rotate` | 状态规格 |
| AutoSyncChangeTrigger | 自动同步已更改 | `state_auto_sync` | 状态规格 |
| BatteryLevelTrigger | 电量等级 | `battery_level` | 电量高于/低于 |
| BatterySaverTrigger | 省电模式状态 | `state_battery_saver` | 状态规格 |
| BatteryTemperatureTrigger | 电池温度 | `state_battery_temperature` | 状态规格 |
| BluetoothBeaconTrigger | 蓝牙信标 | `bluetooth_beacon` | 发现蓝牙信标 |
| BluetoothTrigger | 蓝牙事件 | `bluetooth_on|bluetooth_off|bluetooth_device_connected` | 状态规格 |
| BootTrigger | 设备开机启动 | `boot_completed` | 设备启动完成 |
| CalendarTrigger | 日历日程事件 | `calendar_event` | 日历事件即将/正在开始 |
| CallActiveTrigger | 通话进行中 | `call_active` | 通话接通（摘机） |
| CallEndedTrigger | 通话结束 | `call_ended` | 通话结束 |
| CallMissedTrigger | 未接来电 | `call_missed` | 未接来电 |
| CameraFlashlightTrigger | 手电筒开启/关闭 | `state_torch` | 状态规格 |
| CameraInUseTrigger | 摄像头正在使用 | `state_camera_in_use` | 状态规格 |
| CellConnectionTypeChangeTrigger | 移动网络连接类型更改 | `state_cell_type` | 状态规格 |
| CellTowerTrigger | 基站变化 | `cell_tower` | 连接到指定基站 |
| ClipboardChangeTrigger | 剪贴板更改 | `clipboard_changed` | 剪贴板内容变化 |
| CustomSceneTrigger | 自定义场景显示/关闭 | `overlay_shown` | 场景/悬浮文字显示或隐藏 |
| DarkThemeTrigger | 深色主题更改 | `state_dark_theme` | 状态规格 |
| DataOnOffTrigger | 数据网络连接状态更改 | `state_data` | 状态规格 |
| DataSMSReceivedTrigger | 收到数据短信 | `data_sms_received` | 收到数据短信（端口） |
| DataUsedTrigger | 数据流量已使用 | `state_data_used` | 状态规格 |
| DayDreamTrigger | Daydream 屏保开启/关闭 | `state_daydream` | 状态规格 |
| DayTrigger | 星期/月份日期 | `day_of_month|day_of_week` | 状态规格 |
| DeviceUnlockedTrigger | 设备已解锁 | `device_unlocked` | 设备解锁 |
| DialNumberTrigger | 拨打电话号码 | `dial_number` | 拨打电话（号码匹配） |
| DockTrigger | 设备接入/移出底座 | `state_dock` | 状态规格 |
| DrawerOpenCloseTrigger | MacroDroid 侧边栏打开/关闭 | `drawer_open|drawer_close` | 状态规格 |
| EmailReceivedTrigger | 收到电子邮件 | `email_received` | 收到邮件 |
| EmptyTrigger | 空触发器 | `manual` | 手动触发 |
| ExternalPowerTrigger | 电源连接/断开 | `power_connected|power_disconnected` | 状态规格 |
| FailedLoginTrigger | 登录尝试失败 | `failed_login` | 解锁失败（设备管理器） |
| FileChangedTrigger | 文件发生变动 | `file_changed` | 文件/目录被修改 |
| FileOpenedTrigger | 使用 MacroDroid 打开文件 | `file_opened` | 文件被打开（选择本应用打开时） |
| FingerprintGestureTrigger | 指纹手势 | `fingerprint_gesture` | 指纹手势 |
| FlipDeviceTrigger | 翻转设备 | `state_face` | 状态规格 |
| FloatingButtonTrigger | 悬浮按钮 | `manual` | 手动触发 |
| FloatingTextClickedTrigger | 悬浮文本已点击 | `invoked_by` | 被指定方式调用 |
| FloatingTextShownHiddenTrigger | 悬浮文本显示/隐藏 | `overlay_shown` | 场景/悬浮文字显示或隐藏 |
| FoldAngleTrigger | 折叠状态 | `state_fold_angle` | 状态规格 |
| GeofenceTrigger | 地理围栏 | `location` | 进入/离开位置 |
| GoogleAssistantTrigger | Google 助理 | `assistant_activated` | 语音助手被唤起 |
| GPSEnabledTrigger | GPS 开启/关闭 | `state_gps` | 状态规格 |
| HeadphonesTrigger | 耳机插入/拔出 | `headphones_plugged|headphones_unplugged` | 状态规格 |
| HomeButtonLongPressTrigger | 长按主屏幕键 | `assistant_activated` | 语音助手被唤起 |
| HotspotTrigger | 热点开启/关闭 | `state_hotspot` | 状态规格 |
| HttpServerTrigger | HTTP 服务器请求 | `webhook_received` | 收到 Webhook（本机 HTTP） |
| IncomingCallTrigger | 来电 | `call_incoming` | 来电 |
| IncomingSMSTrigger | 收到短信 | `sms_received` | 收到短信 |
| IntentReceivedTrigger | 收到 Intent | `intent_received` | 收到指定 Intent 广播 |
| InvokedByAnimationOverlayTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByDrawerTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByFloatingTextLongClickTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByFloatingTextTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByNotificationTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByOptionDialogTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByOverlayBarTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByPowerMenuTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByQuickRunTrigger | （Info 类无文案：） | `manual` | 手动触发 |
| InvokedByRunMacroTrigger | （Info 类无文案：） | `invoked_by_macro` | 被「运行宏」调用 |
| InvokedBySceneTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByTestActionsTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| InvokedByTestMacroTrigger | （Info 类无文案：） | `invoked_by` | 被指定方式调用 |
| IpAddressChangeTrigger | IP 地址变动 | `ip_address_changed` | IP 地址变化 |
| KeyboardOpenCloseTrigger | 软键盘打开/关闭 | `keyboard_open|keyboard_close` | 状态规格 |
| LightSensorTrigger | 光线传感器 | `state_light_level` | 状态规格 |
| LinkOpenedTrigger | 通过 MacroDroid 打开链接 | `link_opened` | 链接被打开（选择本应用打开时） |
| LocalePluginTrigger | Tasker/Locale 插件 | `locale_plugin` | Locale/Tasker 插件触发 |
| LocationTrigger | 位置 | `location` | 进入/离开位置 |
| LogcatTrigger | Logcat 消息 | `logcat_line` | 日志出现某行 |
| MacroDroidEnabledTrigger | MacroDroid 已启用 | `engine_enabled` | 自动化引擎已启用/禁用 |
| MacroDroidIconLongPressShortcutTrigger | 长按 MacroDroid 图标快捷方式 | `shortcut_pressed` | 桌面快捷方式被点击 |
| MacroDroidInitialisedTrigger | MacroDroid 已初始化 | `app_started` | 应用启动完成 |
| MacroEnabledTrigger | 宏已启用 | `macro_enabled` | 宏已启用/禁用 |
| MacroFinishedTrigger | 宏运行完成 | `macro_finished` | 宏运行结束 |
| McpTrigger | AI 工具 (MCP) | `mcp_tool` | AI 工具 (MCP) |
| MediaButtonPressedTrigger | 媒体按键按下 | `key_pressed` | 按键被按下 |
| MediaButtonV2Trigger | 媒体按键 V2 | `key_pressed` | 按键被按下 |
| MediaTrackChangedTrigger | 媒体曲目发生变动 | `media_track_changed` | 播放的曲目变化 |
| MicrophoneRecordingTrigger | 麦克风录音 | `microphone_recording|microphone_idle` | 状态规格 |
| ModeEnterExitTrigger | MacroDroid 模式变更 | `mode_change` | 模式切换 |
| MusicPlayingTrigger | 音乐/声音播放中 | `music_playing|music_stopped` | 状态规格 |
| NetworkRoamingChangedTrigger | 数据漫游开始/停止 | `state_roaming` | 状态规格 |
| NetworkTransportChangeTrigger | 网络传输方式变更 | `state_network_transport` | 状态规格 |
| NFCStateTrigger | NFC 启用状态 | `state_nfc` | 状态规格 |
| NFCTrigger | NFC 标签 | `nfc_tag` | NFC 标签 |
| NotificationButtonTrigger | 通知栏按钮 | `invoked_by` | 被指定方式调用 |
| NotificationTrigger | 通知 | `notification_posted` | 收到通知 |
| OrientationTrigger | 屏幕方向 | `state_orientation` | 状态规格 |
| OutgoingCallTrigger | 呼出电话 | `call_outgoing` | 去电 |
| PebbleTrigger | Pebble 手表 | `pebble_message` | Pebble 手表发来 AppMessage |
| PhotoTakenTrigger | 拍摄照片 | `photo_taken` | 拍了新照片 |
| PowerButtonLongPressTrigger | 长按电源键 | `power_menu` | 长按电源键菜单弹出 |
| PowerButtonToggleTrigger | 连按电源键 | `power_button_presses` | 连按电源键 |
| PriorityModeTrigger | 优先模式/勿扰模式 | `state_priority_mode` | 状态规格 |
| ProximityTrigger | 距离传感器 | `state_proximity` | 状态规格 |
| QuickSettingsTileTrigger | 快捷设置磁贴 | `quick_tile` | 快捷设置磁贴被点击 |
| RecentAppsTrigger | 最近任务列表已打开 | `recent_apps` | 打开最近任务 |
| RegularIntervalTrigger | 固定间隔 | `timer` | 定时周期 |
| ScreenContentTrigger | 屏幕内容 | `screen_content` | 屏幕出现文字 |
| ScreenOnOffTrigger | 亮屏/息屏 | `screen_on|screen_off` | 状态规格 |
| ScreenshotContentTrigger | 屏幕截图内容 | `screenshot_taken` | 系统截图完成（内容经 OCR） |
| SensorTrigger | 传感器数值 | `sensor_threshold` | 传感器高于/低于 |
| ShakeDeviceTrigger | 摇晃设备 | `sensor_shake` | 摇晃设备 |
| ShareFileTrigger | 文件分享至 MacroDroid | `share_received` | 收到分享（文本/文件） |
| ShareTextTrigger | 文本分享至 MacroDroid | `share_received` | 收到分享（文本/文件） |
| ShizukuStoppedTrigger | Shizuku 已停止 | `shizuku_started|shizuku_stopped` | 状态规格 |
| ShortcutTrigger | 快捷方式已启动 | `shortcut_pressed` | 桌面快捷方式被点击 |
| SignalOnOffTrigger | 移动网络信号状态 | `state_signal` | 状态规格 |
| SilentModeTrigger | 静音模式开启/关闭 | `state_ringer_mode` | 状态规格 |
| SimChangeTrigger | SIM 卡变动 | `sim_changed` | SIM 卡变化 |
| SleepTrigger | 睡眠状态 | `device_idle` | 设备进入休眠 |
| SMSSentTrigger | 短信已发送 | `sms_sent` | 短信已发送 |
| SpotifyTrigger | Spotify | `media_track_changed` | 播放的曲目变化 |
| StopwatchTrigger | 当秒表达到配置的时间值时，此触发器将触发。 | `stopwatch` | 秒表到达时间 |
| SunriseSunsetTrigger | 日落/日出 | `sunrise_sunset` | 日出/日落 |
| SwipeTrigger | 滑动屏幕 | `swipe` | 界面上滑动 |
| SystemLogTrigger | 系统日志条目 | `system_log` | 系统日志出现条目 |
| SystemSettingTrigger | 系统设置变更 | `system_setting_changed` | 系统设置项被修改 |
| SystemTimeTrigger | 系统时间 | `system_time_changed` | 系统时间被修改 |
| TimerTrigger | 日期/时间 | `day_time` | 日期时间 |
| ToastTrigger | 弹出提示消息 | `toast_posted` | 出现 Toast 提示 |
| UIClickTrigger | UI 点击 | `ui_click` | 界面控件被点击 |
| UsbDeviceConnectionTrigger | USB 设备连接/断开 | `state_usb_device` | 状态规格 |
| USBTetheringTrigger | USB 网络共享 | `usb_tethering_on|usb_tethering_off` | 状态规格 |
| VariableTrigger | MacroDroid 变量变动 | `variable_changed` | 全局变量变化 |
| VolumeButtonTrigger | 音量键按下 | `key_pressed` | 按键被按下 |
| VolumeLongPressTrigger | 长按音量键 | `key_pressed` | 按键被按下 |
| VpnTrigger | VPN 状态变更 | `state_vpn` | 状态规格 |
| WearOSComplicationClickTrigger | Wear OS 表盘小组件点击 | `wear_data` | 手表数据项变化（含表盘点击） |
| WeatherTrigger | 天气 | `weather` | 天气指标高于/低于 |
| WebHook2wayTrigger | Webhook (带响应) | `webhook_received` | 收到 Webhook（本机 HTTP） |
| WebHookTrigger | Webhook (URL) | `webhook_received` | 收到 Webhook（本机 HTTP） |
| WidgetPressedTrigger | 微件按钮 | `manual` | 手动触发 |
| WifiConnectionTrigger | Wi-Fi 状态变更 | `wifi_connected|wifi_disconnected` | 状态规格 |
| WifiSSIDTrigger | （Info 类无文案：trigger_wifi_） | `wifi_connected` | WiFi 已连接 |
| WorkProfileTrigger | 工作资料 | `work_profile_on|work_profile_off` | 状态规格 |

## 动作

| MacroDroid 类 | MacroDroid 文案 | 本工程 typeId | 本工程名称 |
| --- | --- | --- | --- |
| AccessibilityServiceAction | 无障碍服务 | `accessibility_service_toggle` | 启用/禁用本应用的无障碍服务 |
| ActionBlockAction | 动作块 | `run_macro` | 运行宏 |
| AddCalendarEntryAction | 日历 - 添加日程 | `add_calendar_event` | 添加日历事件 |
| AiLlmQueryAction | AI 大语言模型查询 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| AllowLEDNotificationLightAction | （Info 类无文案：action_allow_） | `allow_led_light` | 开关通知呼吸灯 |
| AmbientDisplayAction | 微光显示 (息屏显示) | `set_ambient_display` | 状态规格 |
| AndroidShortcutsAction | Android 快捷方式 | `launch_shortcut` | 启动应用快捷方式 |
| AndroidWearAction | Android Wear | `wear_message|wear_data` | 状态规格 |
| AnimationOverlayAction | 动画浮层 | `overlay_animation` | 动画/图片叠层 |
| AnswerCallAction | 接听电话 | `answer_call` | 接听来电 |
| ArrayManipulationAction | 数组操作 | `array_manipulate` | 数组操作（按行存储） |
| AuthenticateUserAction | 验证用户身份 | `authenticate_user` | 生物识别/锁屏凭据确认 |
| BatterySaverAction | 省电模式 | `set_battery_saver` | 状态规格 |
| BlockTouchesAction | 阻止屏幕触摸 | `overlay_block_touches` | 拦截屏幕触摸 |
| BluetoothTetheringAction | 蓝牙网络共享 | `bluetooth_tethering` | 开关蓝牙网络共享 |
| BreakFromLoopAction | 跳出循环 | `break_loop` | 跳出循环（Break） |
| BubbleNotificationAction | 显示气泡通知 | `overlay_bubble` | 气泡通知 |
| CameraFlashLightAction | 手电筒 开/关 | `flashlight` | 手电筒 |
| CameraNotificationCircleAction | 摄像头通知圆环 | `camera_circle` | 相机圈（挖孔摄像头环形叠层/进度环） |
| CancelActiveMacroAction | 取消宏动作 | `cancel_active_macro` | 取消活动宏 |
| CaptureNextClickXYAction | 捕获下一次点击坐标 (X, Y) | `capture_next_click_xy` | 捕获下一次点击坐标 |
| CarModeAction | 驾驶模式 | `car_mode` | 进入/退出车载模式 |
| ChangeKeyboardAction | 输入法 - 设置默认 | `set_keyboard` | 切换输入法 |
| CheckImageOnScreenAction | 屏幕图像检测 | `check_image_on_screen` | 屏幕上找图（模板匹配） |
| CheckPixelColorAction | 检测像素颜色 | `check_pixel_color` | 检查屏幕像素颜色 |
| CheckTextInScreenshotAction | 检测截屏中的文本 | `ocr` | 图片文字识别（OCR） |
| CheckTextOnScreenAction | 检测屏幕文本 | `screen_contains_text` | 屏幕是否包含文字 |
| ClearAppDataAction | 清除应用数据 | `clear_app_data` | 清除应用数据 |
| ClearCallLogAction | 清除通话记录 | `clear_call_log` | 清空通话记录 |
| ClearDialogAction | 此动作将清除当前正在显示的所有 MacroDroid 对话框。 | `overlay_clear_dialog` | 关闭叠层对话框 |
| ClearDictionaryArrayEntryAction | 清除字典/数组项 | `dictionary_manipulate` | 字典操作（JSON 对象存储） |
| ClearLogAction | 清除日志 | `clear_log` | 清空运行日志 |
| ClearNotificationsAction | 清除通知 | `clear_notifications` | 清除通知 |
| ClearVariablesAction | 清空变量 | `clear_variables` | 清空变量 |
| ClipboardAction | 填充剪贴板 | `copy_clipboard` | 复制到剪贴板 |
| CloseApplicationAction | 强行停止应用 | `kill_background_app` | 结束后台应用 |
| ConditionAction | （Info 类无文案：） | `if` | If（条件） |
| ConfigureAppNotificationsAction | 配置应用通知 | `open_app_notifications` | 打开应用通知设置 |
| ConfigureWidgetButtonAction | 修改小部件按钮 | `refresh_widget` | 刷新桌面小部件 |
| ConfirmNextAction | 确认后续动作 | `dialog_confirm` | 确认对话框 |
| ConnectivityCheckAction | 网络连通性检查 | `connectivity_wait` | 等待网络可用 |
| ContactViaAppAction | 通过应用联系 | `contact_via_app` | 通过指定应用分享文本 |
| ContinueLoopAction | 继续下一次循环 | `continue_loop` | 下一轮循环（Continue） |
| ControlMediaAction | 媒体控制 | `control_media` | 控制媒体播放 |
| CreateChartAction | 生成图表 | `chart_add` | 记录图表数据点 |
| CustomSceneAction | 显示自定义界面场景 | `overlay_scene` | 场景（悬浮按钮组） |
| DarkThemeAction | 深色主题 | `set_dark_theme` | 状态规格 |
| DayDreamAction | 开启屏保/微光时钟 | `set_daydream` | 状态规格 |
| DeleteMacroAction | 删除宏 | `delete_macro` | 删除宏 |
| DeleteSMSAction | 删除短信 | `delete_sms` | 删除触发本次运行的短信 |
| DeleteVariableAction | 删除变量 | `delete_variable` | 删除变量 |
| DemoModeAction | 演示模式 | `set_demo_mode` | 设置系统演示模式 |
| DimScreenAction | 调暗屏幕 | `overlay_dim` | 屏幕遮罩（调暗） |
| DisableAppAction | 应用 开启/停用 | `disable_app` | 启用/禁用应用 |
| DisableCameraAction | 相机 开启/停用 | `disable_camera` | 启用/禁用相机 |
| DisableCategoryAction | 启用/停用类别 | `set_category_enabled` | 启用/禁用整个分类 |
| DisableMacroAction | 启用/停用宏 | `set_macro_enabled` | 启用/禁用宏 |
| DisableMacroDroidAction | 停用 MacroDroid | `disable_macrodroid|enable_macrodroid` | 状态规格 |
| DisableTriggerAction | 启用/停用触发器 | `set_trigger_enabled` | 启用/禁用某个触发器 |
| DisplayDensityAction | 显示密度 | `set_display_density` | 设置显示密度（dpi） |
| EdgeLightingAction | 边缘通知光效 | `overlay_edge_lighting` | 边缘光 |
| ElseAction | 否则 | `else` | Else（否则） |
| ElseIfConditionAction | 否则如果 | `else_if` | Else If（否则如果） |
| ElseIfConfirmedThenAction | 否则如果确认则 | `else_if|dialog_confirm` | 状态规格 |
| ElseParentAction | （Info 类无文案：） | `else` | Else（否则） |
| EmptyAction | 空动作 | `wait` | 等待 |
| EncryptDecryptTextAction | 加密/解密文本 | `encrypt_text` | 加密/解密文本（AES） |
| EndIfAction | 结束条件判断 | `end_if` | End If（结束条件） |
| EndLoopAction | 结束循环 | `repeat_end` | Repeat 结束 |
| EndParentAction | （Info 类无文案：） | `end_if` | End If（结束条件） |
| ExitActionBlockAction | 退出动作块 | `stop_macro` | 停止当前宏 |
| ExpandCollapseStatusBarAction | 展开/收起状态栏 | `expand_status_bar|collapse_status_bar` | 状态规格 |
| ExportLogAction | 导出日志 | `export_log` | 导出运行日志 |
| ExportMacrosAction | 导出宏 | `export_macros` | 导出全部宏到文件 |
| FileOperationAction | 文件操作 (旧版) | `file_operation` | 文件操作（复制/移动/删除） |
| FileOperationAllFilesAction | 文件操作 (所有文件访问) | `file_operation` | 文件操作（复制/移动/删除） |
| FileOperationV21Action | 文件操作 (存储访问框架) | `file_operation` | 文件操作（复制/移动/删除） |
| FileSelectionAction | （Info 类无文案：） | `file_selection` | 选择文件到变量 |
| FloatingButtonConfigureAction | 配置悬浮按钮 | `overlay_floating_button` | 悬浮按钮 |
| FloatingTextAction | 悬浮文本 | `overlay_floating_text` | 悬浮文字 |
| FontScaleAction | 字体缩放 | `set_font_scale` | 设置字体大小 |
| ForceLocationUpdateAction | 强制更新位置 | `get_location` | 获取当前位置到变量 |
| ForceMacroRunAction | 运行宏 | `run_macro` | 运行宏 |
| ForceScreenRotationAction | 强制屏幕旋转 | `force_rotation` | 强制屏幕旋转 |
| ForwardSMSAction | 转发短信 | `forward_sms` | 转发短信 |
| GenerateQRCodeAction | 生成二维码 | `generate_qr_code` | 生成二维码图片 |
| GetCalendarEventsAction | 获取日历日程 | `get_calendar_events` | 读取日历事件到变量 |
| GetContactsAction | 获取联系人列表 | `get_contacts` | 读取联系人到变量 |
| GetDataUsedAction | 获取流量使用量 | `get_data_used` | 读取本月已用流量到变量 |
| GetInstalledAppsAction | 获取已安装应用列表 | `get_installed_apps` | 已安装应用列表到变量 |
| GetLightLevelAction | 获取光照强度 | `sensor_read` | 读取传感器到变量 |
| GetNotificationsAction | 获取当前通知 | `get_notifications` | 读取当前通知到变量 |
| GetTextByViewIdAction | 通过视图 ID 获取文本 | `get_text_by_id` | 读取控件文字到变量 |
| GotoAction | 跳转 | `goto_label|label` | 状态规格 |
| HeadsUpNotificationsAction | 浮动通知 开启/停用 | `heads_up` | 开关悬浮通知（横幅） |
| HideSceneAction | 隐藏自定义界面场景 | `overlay_scene` | 场景（悬浮按钮组） |
| HttpRequestAction | HTTP 请求 | `http_request` | HTTP 请求 |
| HttpServerResponseAction | HTTP 服务端响应 | `http_server_response` | HTTP 应答（Webhook 双向） |
| IfConditionAction | 条件判断 | `if` | If（条件） |
| IfConfirmedThenAction | 如果确认则 | `dialog_confirm` | 确认对话框 |
| ImageDescriptionAction | 图像描述 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| ImmersiveModeAction | 沉浸模式 | `set_immersive_mode` | 设置沉浸模式 |
| ImportMacrosAction | 导入宏 | `import_macros` | 从文件导入宏 |
| InputKeyEventAction | 模拟按键事件 | `input_key_event` | 发送按键事件 |
| InvertColoursAction | 颜色反转 | `set_invert_colors` | 设置颜色反转 |
| IterateDictionaryAction | 遍历字典/数组 | `repeat_start` | Repeat 开始（循环） |
| JavaAction | Java 代码 | `java_script` | 运行 Java 代码（BeanShell） |
| JavaScriptAction | JavaScript 代码 | `javascript` | 运行 JavaScript |
| JsonOutputAction | 生成 JSON 输出 | `json_build` | 生成 JSON 对象 |
| JsonParseAction | 解析 JSON | `json_parse` | 解析 JSON 字段 |
| KeepAwakeAction | 保持设备常亮/唤醒 | `keep_awake` | 保持唤醒 |
| KillBackgroundAppAction | 结束后台进程 | `kill_background_app` | 结束后台应用 |
| LaunchActivityAction | 启动应用 | `open_app_activity` | 打开指定 Activity |
| LaunchAndPressAction | 启动并模拟点击 | `launch_and_press` | 打开应用并点击按钮 |
| LaunchAppActivityAction | 启动应用活动 | `open_app` | 打开应用 |
| LaunchHomeScreenAction | 返回主屏幕 | `launch_home_screen` | 回到桌面 |
| LaunchShortcutAction | 启动快捷方式 | `launch_shortcut` | 启动应用快捷方式 |
| LocalePluginAction | Tasker/Locale 插件 | `locale_plugin` | 触发 Locale/Tasker 插件 |
| LogAction | 记录日志事件 | `log_message` | 写入运行日志 |
| LoopAction | 循环执行动作 | `repeat_start` | Repeat 开始（循环） |
| MacroDroidDrawerAction | MacroDroid 侧边栏 | `open_drawer` | 打开抽屉（快速宏面板） |
| MacroDroidNotificationTextAction | 设置 MacroDroid 通知文本 | `set_app_setting` | 修改应用设置 |
| MacroDroidSettingAction | MacroDroid 设置 | `set_app_setting` | 修改应用设置 |
| MakeCallAction | 拨打电话 | `make_call` | 拨打电话 |
| McpResponseAction | AI 工具响应 (MCP) | `http_server_response` | HTTP 应答（Webhook 双向） |
| MessageDialogAction | 此动作可用于显示弹出消息对话框，支持自定义主题、正文内容和通知提示音。 | `dialog_message` | 弹出消息对话框 |
| MuteMicrophoneAction | 麦克风静音 | `mute_mic` | 静音麦克风 |
| MutexAction | 互斥锁 | `mutex` | 互斥锁：进入 |
| MutexEndAction | 结束互斥锁 | `mutex_end` | 互斥锁：离开 |
| NotificationAction | 显示通知 | `notification` | 发送通知 |
| NotificationInteractionAction | 通知交互 | `notification_action` | 点按通知上的操作按钮 |
| NotificationReplyAction | 自动回复通知 | `notification_reply` | 回复通知（如消息应用） |
| OCRAction | 从图片提取文本 (OCR) | `ocr` | 图片文字识别（OCR） |
| OpenCallLogAction | 打开通话记录 | `open_call_log` | 打开通话记录 |
| OpenFileAction | 打开文件 | `open_file` | 打开文件 |
| OpenLastPhotoAction | 打开最新照片 | `open_last_photo` | 打开最后一张照片 |
| OpenMacroDroidLogAction | 打开 MacroDroid 日志 | `open_log` | 打开运行日志界面 |
| OpenWebPageAction | 打开网站 | `open_url` | 打开网址 |
| OptionDialogAction | 此动作将显示一个用户配置的对话框，最多包含 3 个可触发其他宏的选项。 | `dialog_choice` | 选择对话框 |
| OverlayDialogAction | 悬浮状态条 | `overlay_dialog` | 叠层对话框（阻塞） |
| ParentAction | （Info 类无文案：） | `if` | If（条件） |
| PauseAction | 动作前等待 (暂停) | `wait` | 等待 |
| PebbleAction | Pebble 手表 | `pebble_message` | 向 Pebble 手表发 AppMessage |
| PinUnlockAction | PIN 码解锁 | `pin_unlock` | 请求解除锁屏 |
| PlaySoundAction | 播放/停止声音 | `play_tone` | 播放提示音 |
| PressBackAction | 按下返回键 | `press_back` | 按返回键 |
| ProofreadingAction | 文本校对 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| ReadFileAction | 从文件读取 | `read_file` | 读取文件 |
| ReadQRCodeAction | 读取二维码 | `read_qr_code` | 识别二维码/条形码 |
| ReadScreenContentsAction | （Info 类无文案：） | `get_screen_text` | 读取屏幕文字到变量 |
| ReadScreenshotContentsAction | （Info 类无文案：） | `ocr` | 图片文字识别（OCR） |
| ReadSoundLevelAction | 检测音量分贝 | `sensor_read` | 读取传感器到变量 |
| RebootAction | 重启/关机 | `reboot` | 重启设备 |
| RecordMicrophoneAction | 录音 | `record_audio` | 录音（开始/停止） |
| RecordVideoAction | 录制视频 | `record_video` | 录像 |
| RefreshWidgetAction | 刷新小部件 | `refresh_widget` | 刷新桌面小部件 |
| RejectCallAction | 挂断来电 | `reject_call` | 拒接来电 |
| RestoreNotificationsAction | 恢复隐藏的通知 | `restore_notifications` | 恢复被清除的通知 |
| RewriteTextAction | 文本重写 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| SamsungRoutinesAction | 三星日常程序 | `samsung_routine` | 启动/停止三星 Routines 例程 |
| SayTimeAction | 播报当前时间 | `say_time` | 报时 |
| ScreenOnAction | 屏幕开启/关闭 | `screen_on` | 点亮屏幕 |
| SecureSettingsAction | Secure Settings 插件 | `system_setting` | 写入系统设置项 |
| SelectionDialogAction | 选择列表对话框 | `dialog_choice` | 选择对话框 |
| SendDataSMSAction | 发送数据短信 | `send_data_sms` | 发送数据短信 |
| SendEmailAction | 发送电子邮件 | `send_email` | 发送邮件 |
| SendIntentAction | 发送 Intent | `send_intent` | 发送 Intent |
| SendSMSAction | 发送短信 | `send_sms` | 发送短信 |
| SensorReadAction | 读取传感器 | `sensor_read` | 读取传感器到变量 |
| SetAirplaneModeAction | 飞行模式 开启/关闭 | `set_airplane_mode` | 状态规格 |
| SetAlarmClockAction | 闹钟 | `set_alarm_clock` | 设置闹钟 |
| SetAutoRotateAction | 自动旋转屏幕 开启/关闭 | `set_auto_rotate` | 状态规格 |
| SetAutoSyncAction | 自动同步 开启/关闭 | `set_auto_sync` | 状态规格 |
| SetBluetoothAction | 配置蓝牙 | `set_bluetooth` | 状态规格 |
| SetBrightnessAction | 屏幕亮度 | `set_brightness` | 状态规格 |
| SetDataAction | 移动数据 开启/关闭 | `set_mobile_data` | 开关移动数据 |
| SetDigitalAssistantAction | 设置默认数字助理 | `set_digital_assistant` | 切换数字助手 |
| SetGPSAction | GPS 开启/停用 | `set_gps` | 状态规格 |
| SetHotspotAction | 热点 开启/关闭 | `toggle_hotspot` | 开关 WiFi 热点 |
| SetKeyboardAction | 切换输入法提示 | `keyboard_picker` | 显示输入法选择器 |
| SetKeyguardAction | 设置屏幕锁 | `screen_off` | 熄灭屏幕（锁屏） |
| SetLanguageAction | 设置系统语言 | `set_language` | 切换应用语言 |
| SetLocationModeAction | GPS 开启/停用 | `set_location_mode` | 状态规格 |
| SetLocationUpdateRateAction | 设置位置更新频率 | `set_location_update_rate` | 设置后台定位间隔 |
| SetMacroDroidIconAction | 设置 MacroDroid 图标 | `set_app_icon` | 切换桌面图标 |
| SetModeAction | 设置 MacroDroid 模式 | `set_mode` | 设置模式 |
| SetNFCAction | NFC 开启/停用 | `toggle_nfc` | 开关 NFC |
| SetNotificationBarIconAction | 设置通知栏按钮图标 | `set_status_bar_icon` | 切换常驻通知图标 |
| SetNotificationSoundAction | 设置通知提示音 | `set_ringtone` | 设置铃声 |
| SetPriorityMode | 免打扰 / 优先模式 | `set_priority_mode` | 状态规格 |
| SetQuickSettingsStateAction | 配置快捷设置图块 | `quick_settings_toggle` | 设置快捷设置磁贴状态 |
| SetRingtoneAction | 配置来电铃声 | `set_ringtone` | 设置铃声 |
| SetScreenTimeoutAction | 设置屏幕超时时间 | `set_screen_timeout` | 状态规格 |
| SetVariableAction | 设置变量 | `set_variable` | 设置变量 |
| SetVibrateAction | 振动 开启/停用 | `set_vibrate_when_ringing` | 状态规格 |
| SetVolumeAction | 调整音量 | `media_volume` | 媒体音量 |
| SetWallpaperAction | 设置壁纸 | `set_wallpaper` | 设置壁纸 |
| SetWifiAction | 配置 Wi-Fi | `set_wifi_enabled` | 状态规格 |
| ShareLocationAction | 共享位置 | `share_location` | 分享当前位置 |
| ShareTextAction | 分享文本 | `share_text` | 分享文本 |
| ShellScriptAction | Shell 脚本 | `shell_script` | 执行 Shell 命令（需 root） |
| ShowVolumePopupAction | 显示音量调节弹窗 | `show_volume_popup` | 显示音量面板 |
| SilentModeVibrateOffAction | 静音 - 关闭振动 | `ringer_mode` | 铃声模式 |
| SpeakerPhoneAction | 扬声器 (免提) 开启/关闭 | `set_speakerphone` | 状态规格 |
| SpeakTextAction | 朗读文本 | `speak` | 朗读文本 |
| StopWatchAction | 秒表 | `stopwatch` | 秒表 |
| SummariseMacrosAction | 汇总宏/动作块 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| SummariseTextAction | 文本摘要 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| SyncAccountAction | 同步账户 | `sync_account` | 立即同步账户 |
| SystemSettingAction | 系统设置 | `system_setting` | 写入系统设置项 |
| TakePictureAction | 拍照 | `take_photo` | 拍照 |
| TakeScreenshotAction | 屏幕截图 | `take_screenshot` | 截图保存到文件 |
| TerminateRunningAction | 终止当前运行实例 | `stop_macro` | 停止当前宏 |
| TextManipulationAction | 文本处理 | `text_manipulate` | 文本处理 |
| ToastAction | 此动作将显示带有自定义文本的弹出消息。  此动作支持基本 HTML，例如  &lt;b&gt;粗体&lt;/b&gt; 和  &lt;i&gt;斜体&lt;/i&gt; | `toast` | 显示 Toast 提示 |
| TouchScreenAction | 模拟点击屏幕 | `ui_click|ui_gesture` | 状态规格 |
| TranscribeAudioAction | 音频转文字 | `transcribe_audio` | 音频转录为文字（OpenAI 兼容接口） |
| TranslateTextAction | 翻译文本 | `ai_text` | AI 文本处理（OpenAI 兼容接口） |
| UDPCommandAction | UDP 命令 | `udp_command` | 发送 UDP 命令 |
| UIInteractionAction | UI 交互 | `ui_click|ui_input_text|ui_gesture` | 状态规格 |
| UpdateClipboardAction | 刷新剪贴板 | `copy_clipboard` | 复制到剪贴板 |
| UploadPhotoAction | 分享最新照片 | `http_upload` | 上传文件（HTTP 多部分表单） |
| USBTetheringAction | USB 网络共享 | `usb_tethering` | 开关 USB 网络共享 |
| VibrateAction | 设备振动 | `vibrate` | 振动 |
| VoiceInputAction | 语音输入 | `voice_input` | 语音识别到变量 |
| VoiceSearchAction | 语音搜索 | `voice_search` | 语音搜索 |
| VolumeIncrementDecrementAction | 音量 增加/减小 | `volume_up_down` | 音量增大/减小 |
| WaitUntilTriggerAction | 等待触发器触发 | `wait_until_trigger` | 等待触发器发生 |
| WearOsComplicationAction | Wear OS 表盘小部件 | `wear_data` | 向 Wear 手表写数据项（刷新表盘） |
| WebHook2wayResponseAction | 发送 Webhook 响应 | `http_server_response` | HTTP 应答（Webhook 双向） |
| WhatsAppAction | 发送 WhatsApp 消息 | `whatsapp` | 发送 WhatsApp 消息 |
| WifiSSIDScanAction | Wi-Fi SSID 扫描 | `wifi_ssid_scan` | 扫描 WiFi SSID 到变量 |
| WriteToFileAction | 写入文件 | `write_file` | 写入文件 |

## 约束

| MacroDroid 类 | MacroDroid 文案 | 本工程 typeId | 本工程名称 |
| --- | --- | --- | --- |
| AccessibilityServiceStateConstraint | 无障碍服务状态 | `accessibility_service` | 无障碍服务已启用 |
| ActionBlockInvocationMethodConstraint | 动作块调用方式 | `invocation_method` | 调用方式 |
| ActiveApplicationConstraint | 应用正在运行 | `foreground_app` | 前台应用为 |
| AirplaneModeConstraint | 飞行模式 | `state_airplane_mode` | 状态规格 |
| AmbientDisplayStateConstraint | 息屏显示状态 | `state_ambient_display` | 状态规格 |
| AppEnabledConstraint | 应用启用/停用 | `app_enabled` | 应用已启用 |
| ApplicationInstalledConstraint | 应用已安装 | `app_installed` | 应用已安装 |
| AutoRotateConstraint | 自动旋转 | `state_auto_rotate` | 状态规格 |
| AutoSyncConstraint | 自动同步 | `state_auto_sync` | 状态规格 |
| BatteryLevelConstraint | 电量等级 | `battery_level` | 电量高于/低于 |
| BatterySaverStateConstraint | 省电模式状态 | `state_battery_saver` | 状态规格 |
| BatteryTemperatureConstraint | 电池温度 | `state_battery_temperature` | 状态规格 |
| BluetoothConstraint | 蓝牙状态 | `bluetooth_enabled` | 蓝牙已开启 |
| BrightnessConstraint | 此约束用于根据设备当前的屏幕亮度设置来允许/阻止宏运行。 | `state_brightness` | 状态规格 |
| CalendarConstraint | 日历日程 | `calendar_busy` | 日历有进行中的事件 |
| CameraCircleShowingConstraint | 摄像头指示圆环正在显示 | `camera_circle_showing` | 相机圈叠层显示中 |
| CameraInUseConstraint | 摄像头使用中 | `state_camera_in_use` | 状态规格 |
| CategoryEnabledConstraint | 分类启用/停用 | `category_enabled` | 分类里所有宏已启用 |
| CellTowerConstraint | 基站 | `cell_tower` | 连接到指定基站 |
| ClipboardConstraint | 剪贴板内容 | `clipboard_contains` | 剪贴板包含 |
| CompareValueConstraint | 比较值 | `compare_value` | 比较变量/值 |
| CustomSceneConstraint | 自定义场景 | `overlay_visible` | 场景/悬浮件正在显示 |
| DarkThemeConstraint | 深色主题 | `state_dark_theme` | 状态规格 |
| DataOnOffConstraint | 移动数据开启/关闭 | `state_data` | 状态规格 |
| DataUsedConstraint | 已用流量 | `state_data_used` | 状态规格 |
| DayOfMonthConstraint | 月份中的日期 | `day_of_month` | 日期（每月） |
| DayOfWeekConstraint | 星期中的天数 | `day_of_week` | 星期 |
| DeviceLockedConstraint | 设备锁定/解锁 | `state_device_locked` | 状态规格 |
| DeviceOrientationConstraint | 设备方向 | `state_orientation` | 状态规格 |
| DrawerStateConstraint | MacroDroid 侧边栏状态 | `drawer_open` | 抽屉已打开 |
| EdgeLightShowingConstraint | 边缘通知光效正在显示 | `overlay_visible` | 场景/悬浮件正在显示 |
| ExternalPowerConstraint | 已连接外部电源 | `power_connected` | 电源已连接 |
| FaceUpDownConstraint | 设备朝向 | `state_face` | 状态规格 |
| FloatingButtonConstraint | 悬浮按钮 | `overlay_visible` | 场景/悬浮件正在显示 |
| FloatingTextConstraint | 悬浮文本 | `overlay_visible` | 场景/悬浮件正在显示 |
| FoldAngleConstraint | 折叠状态 | `state_fold_angle` | 状态规格 |
| GeofenceConstraint | 地理围栏 (位置) | `geofence` | 在位置范围内 |
| GPSEnabledConstraint | GPS 状态 | `state_gps` | 状态规格 |
| HeadphonesConnectionConstraint | 耳机连接状态 | `headphones_connected` | 耳机已连接 |
| InCallConstraint | 通话状态 | `state_in_call` | 状态规格 |
| InvocationMethodConstraint | （Info 类无文案：） | `invocation_method` | 调用方式 |
| IpAddressConstraint | IP 地址 | `ip_address` | IP 地址 |
| IsAdbHackedConstraint | ADB 提权状态 | `adb_granted` | 已授予 ADB 权限 |
| IsRoamingConstraint | 是否处于漫游状态 | `state_roaming` | 状态规格 |
| IsRootedConstraint | 已 Root 设备 | `is_rooted` | 设备已 root |
| KeyboardShowingConstraint | 软键盘正在显示 | `keyboard_showing` | 键盘正在显示 |
| LastRunTimeConstraint | 最近触发/未触发宏 | `last_run_time` | 上次运行距今 |
| LauncherIsInForegroundConstraint | 桌面启动器在前台 | `launcher_foreground` | 桌面在前台 |
| LightLevelConstraint | 光线传感器 | `state_light_level` | 状态规格 |
| LocationModeConstraint | GPS 状态 | `state_location_mode` | 状态规格 |
| LogicConstraint | 与 / 或 / 异或 / 非 | `logic` | 逻辑组合（AND/OR/XOR/NOT） |
| MacroDroidVariableConstraint | MacroDroid 变量 | `compare_value` | 比较变量/值 |
| MacroEnabledConstraint | 宏已启用/停用 | `macro_enabled` | 宏已启用 |
| MacroRunningConstraint | 宏正在运行 | `macro_running` | 宏正在运行 |
| MicrophoneRecordingConstraint | 麦克风正在录音 | `microphone_recording` | 麦克风正在录音 |
| ModeConstraint | MacroDroid 模式 | `mode` | 当前模式 |
| MonthOfYearConstraint | 一年中的月份 | `month_of_year` | 月份 |
| MusicActiveConstraint | 音乐播放中 | `music_active` | 音乐正在播放 |
| NFCStateConstraint | NFC 状态 | `state_nfc` | 状态规格 |
| NotificationPresentConstraint | 通知存在 | `notification_present` | 存在某应用/标题的通知 |
| NotificationVolumeConstraint | 通知音量 | `state_volume_notification` | 状态规格 |
| PebbleConstraint | Pebble 手表 | `pebble_connected` | Pebble 手表已连接 |
| PhoneRingingConstraint | 电话响铃中 | `phone_ringing` | 电话正在响铃 |
| PriorityModeConstraint | 优先模式 / 请勿打扰 | `state_priority_mode` | 状态规格 |
| ProximitySensorConstraint | 距离传感器 | `state_proximity` | 状态规格 |
| QuickTileStateConstraint | 快捷图块状态 | `quick_tile_state|quick_tile_pressed` | 状态规格 |
| RoamingOnOffConstraint | 漫游已启用 | `state_roaming` | 状态规格 |
| ScreenOnOffConstraint | 屏幕开启/关闭 | `screen_on` | 屏幕已点亮 |
| SensorValueConstraint | 传感器数值 | `sensor_value` | 传感器高于/低于 |
| ShizukuStateConstraint | Shizuku 状态 | `shizuku_available` | Shizuku 服务可用 |
| SignalOnOffConstraint | 移动网络信号状态 | `state_signal` | 状态规格 |
| SpeakerPhoneConstraint | 此约束可根据扬声器（免提）的启用状态来允许/阻止动作运行。请注意，扬声器状态通常仅在通话过程中有效。 | `state_speakerphone` | 状态规格 |
| SpeakingTextConstraint | 正在朗读文本 | `speaking_text` | 正在语音播报 |
| StopWatchConstraint | （Info 类无文案：） | `stopwatch` | 秒表读数 |
| SunsetSunriseConstraint | 日出/日落 | `sun_position` | 白天/夜间 |
| SystemSettingConstraint | 系统设置 | `system_setting` | 系统设置项等于 |
| TimeOfDayConstraint | 一天中的时间 | `time_range` | 时间段 |
| TimeSinceBootConstraint | 开机时长 | `state_time_since_boot` | 状态规格 |
| TorchConstraint | 手电筒开启/关闭 | `state_torch` | 状态规格 |
| TriggerEnabledConstraint | 触发器已启用 | `trigger_enabled` | 某触发器已启用 |
| TriggerThatInvokedConstraint | 触发器已触发 | `trigger_that_invoked` | 由指定触发器调用 |
| UsbDeviceConnectedConstraint | （Info 类无文案：） | `state_usb_device` | 状态规格 |
| USBTetheringConstraint | USB 网络共享状态 | `usb_tethering` | USB 网络共享已开启 |
| VolumeConstraint | 铃声音量 | `state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm` | 状态规格 |
| VolumeLevelConstraint | 音量级别 | `state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm` | 状态规格 |
| VpnConstraint | VPN 状态 | `state_vpn` | 状态规格 |
| WifiConstraint | Wi-Fi 状态 | `wifi_connected` | WiFi 已连接 |
| WifiHotSpotConstraint | Wi-Fi 热点状态 | `state_hotspot` | 状态规格 |
| WorkProfileConstraint | 工作资料 | `work_profile_on` | 工作资料已开启 |

# MacroDroid 6.2.9 功能目录清单（由反编译产物生成）

来源：`jadx-fresh/project/app/src/main`（jadx 1.5.7，`--show-bad-code --export-gradle`）。每个类型类取其源码里引用的第一个 `R.string.trigger_* / action_* / constraint_*` 资源名，再到 `values/strings.xml` 与 `values-zh-rCN/strings.xml` 取显示名。只记结构性事实，用于与 MacroRestore 的目录逐项对照（见 `alignment.md` 第 3 节）。

统计：触发器类 167 个（99 个取到显示名），动作类 276 个（188 个取到显示名），约束类 92 个（73 个取到显示名）。

## 触发器

| 类 | 字符串资源 | 英文 | 简体中文 |
| --- | --- | --- | --- |
| a | `` |  |  |
| AccessibilityServiceStateTrigger | `trigger_accessibility_service_enabled` | Accessibility Service Enabled | 无障碍服务已启用 |
| ActivityRecognitionTrigger | `trigger_activity_recognition_option_in_vehicle` | In Vehicle | 在交通工具上 |
| AirplaneModeTrigger | `trigger_airplane_mode_enabled` | Airplane Mode Enabled | 飞行模式已启用 |
| AndroidWearTrigger | `trigger_android_wear_app` | Android Wear App | Android Wear 应用 |
| AppActivityLaunchedTrigger | `trigger_app_activity_launched_activity_launched` | Activity Launched | Activity 已启动 |
| AppEnabledTrigger | `trigger_notification_any_application` | Any Application | 任何应用程序 |
| ApplicationInstalledRemovedTrigger | `trigger_notification_any_application` | Any Application | 任何应用程序 |
| ApplicationLaunchedTrigger | `trigger_application_launched_app_launched` | Application Launched | 应用已启动 |
| AssistantActivatedTrigger | `trigger_assistant_activated_opened` | Assistant Opened | 语音助手已打开 |
| AutoRotateChangeTrigger | `` |  |  |
| AutoSyncChangeTrigger | `` |  |  |
| b | `` |  |  |
| BatteryLevelTrigger | `trigger_battery_level_battery` | Battery | 电量 |
| BatterySaverTrigger | `` |  |  |
| BatteryTemperatureTrigger | `trigger_battery_temp` | Battery Temperature | 电池温度 |
| BluetoothBeaconTrigger | `` |  |  |
| BluetoothTrigger | `trigger_bluetooth_enabled` | Bluetooth Enabled | 蓝牙已开启 |
| BootTrigger | `` |  |  |
| c | `` |  |  |
| CalendarTrigger | `trigger_calendar_event_start` | Event starts | 事件开始 |
| CallActiveTrigger | `trigger_call_active` | Call Active | 通话进行中 |
| CallBasedTrigger | `` |  |  |
| CallEndedTrigger | `` |  |  |
| CallMissedTrigger | `` |  |  |
| CameraFlashlightTrigger | `trigger_torch_on_option` | Torch On | 手电筒开启 |
| CameraInUseTrigger | `trigger_camera_in_use_option` | Camera In Use | 摄像头正在使用 |
| CellConnectionTypeChangeTrigger | `trigger_cell_connection_type_change` | Cell Connection Type Change | 移动网络连接类型更改 |
| CellTowerTrigger | `trigger_cell_tower_in_range` | Enter Cell Area | 进入基站区域 |
| ClipboardChangeTrigger | `trigger_clipboard_change` | Clipboard Change | 剪贴板更改 |
| CustomSceneTrigger | `trigger_custom_scene_name_shown` | Custom Scene Shown | 自定义场景已显示 |
| d | `` |  |  |
| DarkThemeTrigger | `` |  |  |
| DataOnOffTrigger | `trigger_data_on_off_available` | Data Available | 数据网络可用 |
| DataSMSReceivedTrigger | `trigger_data_sms_received` | Data SMS Received | 收到数据短信 |
| DataUsedTrigger | `trigger_data_used` | Data Used | 数据流量已使用 |
| DayDreamTrigger | `trigger_daydream_on` | Daydream On | Daydream 屏保开启 |
| DayTrigger | `trigger_day_of_week` | Day of the week | 星期中的某天 |
| DeviceUnlockedTrigger | `` |  |  |
| DialNumberTrigger | `trigger_dial_number` | Dial Phone Number | 拨打电话号码 |
| DockTrigger | `trigger_dock_any` | Any Dock | 任意底座 |
| DrawerOpenCloseTrigger | `trigger_drawer_open_close_drawer_openend` | Drawer Opened | 侧边栏已打开 |
| e | `` |  |  |
| EmailReceivedTrigger | `trigger_email_received` | Email Received | 收到电子邮件 |
| EmptyTrigger | `trigger_empty_help` | This trigger will never fire of its own accord. It can be used for a macro that you want to invoke only with the "Run Macro" action. | 此触发器绝不会自行触发。它可用于仅希望通过“运行宏”动作调用的宏。 |
| ExternalPowerTrigger | `trigger_external_power_connected` | Power Connected | 外部电源已连接 |
| f | `` |  |  |
| FailedLoginTrigger | `trigger_failed_login_any` | Any failed login | 任何登录失败 |
| FileChangedTrigger | `trigger_file_changed` | File Changed | 文件发生变动 |
| FileOpenedTrigger | `trigger_file_opened_with_macrodroid` | File Opened with MacroDroid | 使用 MacroDroid 打开文件 |
| FingerprintGestureTrigger | `trigger_fingerprint_swipe_up` | Swipe Up | 上滑 |
| FlipDeviceTrigger | `trigger_flip_device_up_to_down` | Face Up → Face Down | 屏幕朝上 → 屏幕朝下 |
| FloatingButtonTrigger | `` |  |  |
| FloatingTextClickedTrigger | `trigger_floating_text_clicked_click` | Click | 单击 |
| FloatingTextShownHiddenTrigger | `trigger_floating_text_name_shown` | Floating Text Shown | 悬浮文本已显示 |
| FoldAngleTrigger | `trigger_fold_state_open` | Open | 已展开 |
| g | `` |  |  |
| GeofenceTrigger | `trigger_geofence_enter` | Geofence Entry | 进入地理围栏 |
| GoogleAssistantTrigger | `trigger_google_assistant_no_longer_supported` | This trigger no longer works on most modern devices. Google has replaced Google Assistant with Gemini, which does not support the equivalent functionality. | 此触发器在大多数现代设备上已不再工作。Google 已将 Google 助理替换为 Gemini，后者不支持相应的功能。 |
| GPSEnabledTrigger | `trigger_gps_enabled_enabled` | GPS Enabled | GPS 已开启 |
| h | `` |  |  |
| HeadphonesTrigger | `trigger_headphones_inserted` | Headphones Inserted | 耳机已插入 |
| HomeButtonLongPressTrigger | `` |  |  |
| HotspotTrigger | `trigger_hotspot_enabled` | Hotspot Enabled | 热点已开启 |
| HttpServerTrigger | `trigger_http_request` | HTTP Server Request | HTTP 服务器请求 |
| i | `` |  |  |
| IncomingCallTrigger | `` |  |  |
| IncomingSMSTrigger | `trigger_incoming_sms_title` | SMS Content | 短信内容 |
| IntentReceivedTrigger | `trigger_intent_received` | Intent Received | 收到 Intent |
| InvokedByAnimationOverlayTrigger | `` |  |  |
| InvokedByDrawerTrigger | `` |  |  |
| InvokedByFloatingTextLongClickTrigger | `` |  |  |
| InvokedByFloatingTextTrigger | `` |  |  |
| InvokedByNotificationTrigger | `` |  |  |
| InvokedByOptionDialogTrigger | `` |  |  |
| InvokedByOverlayBarTrigger | `` |  |  |
| InvokedByPowerMenuTrigger | `` |  |  |
| InvokedByQuickRunTrigger | `` |  |  |
| InvokedByRunMacroTrigger | `` |  |  |
| InvokedBySceneTrigger | `` |  |  |
| InvokedByTestActionsTrigger | `` |  |  |
| InvokedByTestMacroTrigger | `` |  |  |
| IpAddressChangeTrigger | `` |  |  |
| j | `` |  |  |
| k | `` |  |  |
| KeyboardOpenCloseTrigger | `trigger_keyboard_open_close_opened` | Keyboard Opened | 软键盘已打开 |
| l | `` |  |  |
| LightSensorTrigger | `trigger_light_sensor` | Light Sensor | 光线传感器 |
| LinkOpenedTrigger | `trigger_link_opened_with_macrodroid` | Link Opened with MacroDroid | 通过 MacroDroid 打开链接 |
| LocalePluginTrigger | `` |  |  |
| LocationTrigger | `trigger_location_area_entered` | Area Entered | 进入区域 |
| LogcatTrigger | `` |  |  |
| m | `` |  |  |
| MacroDroidEnabledTrigger | `` |  |  |
| MacroDroidIconLongPressShortcutTrigger | `` |  |  |
| MacroDroidInitialisedTrigger | `` |  |  |
| MacroEnabledTrigger | `` |  |  |
| MacroFinishedTrigger | `trigger_macro_finished_this_macro_warning_title` | Warning: Infinite loop | 警告：死循环 |
| McpTrigger | `trigger_mcp_invalid_tool_name` | Use 1-64 letters, numbers, underscores or hyphens | 请使用 1-64 个字母、数字、下划线或连字符 |
| MediaButtonPressedTrigger | `trigger_media_button_pressed_single_press` | Single Press | 单击 |
| MediaButtonV2Trigger | `` |  |  |
| MediaTrackChangedTrigger | `` |  |  |
| MicrophoneRecordingTrigger | `trigger_microphone_recording_started` | Recording Started | 录音已开始 |
| ModeEnterExitTrigger | `trigger_mode_enter_exit_enter` | Enter Mode | 进入模式 |
| MusicPlayingTrigger | `` |  |  |
| n | `` |  |  |
| NetworkRoamingChangedTrigger | `trigger_network_roaming_change_started` | Roaming Started | 漫游已开始 |
| NetworkTransportChangeTrigger | `trigger_network_transport_becomes` | Transport becomes | 传输方式变为 |
| NFCStateTrigger | `` |  |  |
| NFCTrigger | `trigger_nfc_write_tag` | Write New Tag | 写入新标签 |
| NotificationButtonTrigger | `trigger_notification_button_select_ok` | Select OK to configure your notification buttons. | 选择“确定”以配置您的通知按钮。 |
| NotificationTrigger | `trigger_notification_any_application` | Any Application | 任何应用程序 |
| o | `` |  |  |
| OrientationTrigger | `trigger_device_orientation_portrait` | Portrait | 竖屏 |
| OutgoingCallTrigger | `` |  |  |
| p | `` |  |  |
| PebbleTrigger | `trigger_pebble_button_pressed` | Button Pressed | 按键已按下 |
| PhotoTakenTrigger | `` |  |  |
| PowerButtonLongPressTrigger | `` |  |  |
| PowerButtonToggleTrigger | `trigger_power_button_toggle` | Power Button Toggle | 连按电源键 |
| PriorityModeTrigger | `trigger_priority_mode_all` | Allow All | 允许所有 |
| ProximityTrigger | `trigger_proximity_near` | Near | 靠近 |
| q | `` |  |  |
| QuickSettingsTileTrigger | `trigger_quick_settings_option_toggle_on` | Toggle On/Button Press | 切换为开启/按钮按下 |
| RecentAppsTrigger | `` |  |  |
| RegularIntervalTrigger | `trigger_regular_interval_text` | Interval: | 间隔： |
| ScreenContentTrigger | `trigger_screen_content_off_screen` | Off Screen | 离开屏幕 |
| ScreenOnOffTrigger | `trigger_screen_on_off_screen_on` | Screen On | 亮屏 |
| ScreenshotContentTrigger | `trigger_screen_content_off_screen` | Off Screen | 离开屏幕 |
| SensorTrigger | `trigger_sensor_value` | Sensor Value | 传感器数值 |
| SeparatorTrigger | `` |  |  |
| ShakeDeviceTrigger | `` |  |  |
| ShareFileTrigger | `trigger_file_shared_to_macrodroid` | File Shared to MacroDroid | 文件分享至 MacroDroid |
| ShareTextTrigger | `trigger_text_shared_to_macrodroid` | Text Shared to MacroDroid | 文本分享至 MacroDroid |
| ShizukuStoppedTrigger | `` |  |  |
| ShortcutTrigger | `` |  |  |
| SignalOnOffTrigger | `trigger_signal_on_off_available` | Service Available | 服务可用 |
| SilentModeTrigger | `trigger_silent_mode_enabled` | Silent Mode Enabled | 静音模式已开启 |
| SimChangeTrigger | `trigger_sim_added` | SIM Inserted | 已插入 SIM 卡 |
| SleepTrigger | `trigger_sleep_fell_asleep` | Fell Asleep | 已入睡 |
| SMSSentTrigger | `trigger_incoming_sms_title` | SMS Content | 短信内容 |
| SpotifyTrigger | `trigger_spotify_option_playback_started` | Playback Started | 播放开始 |
| StopwatchTrigger | `trigger_at` | Trigger at | 触发时间 |
| SunriseSunsetTrigger | `trigger_sunrise_sunset_option_sunrise` | Sunrise | 日出 |
| SwipeTrigger | `trigger_swipe_top_right` | Top Right | 右上 |
| SystemLogTrigger | `trigger_system_log` | System Log Entry | 系统日志条目 |
| SystemSettingTrigger | `trigger_system_setting_change` | System Setting Change | 系统设置变更 |
| SystemTimeTrigger | `trigger_system_time` | System Time | 系统时间 |
| TimerTrigger | `` |  |  |
| ToastTrigger | `trigger_pop_up_message` | Popup Message | 弹出提示消息 |
| Trigger | `` |  |  |
| TriggerContextInfo | `` |  |  |
| UIClickTrigger | `trigger_ui_click` | UI Click | UI 点击 |
| UsbDeviceConnectionTrigger | `trigger_usb_device_connected` | USB device connected | USB 设备已连接 |
| USBTetheringTrigger | `` |  |  |
| VariableTrigger | `trigger_variable_specific_change` | Specific value | 特定值 |
| VolumeButtonTrigger | `trigger_volume_button_up` | Volume Up | 音量加 |
| VolumeLongPressTrigger | `trigger_volume_button_up` | Volume Up | 音量加 |
| VpnTrigger | `` |  |  |
| WearOSComplicationClickTrigger | `` |  |  |
| WeatherTrigger | `trigger_weather_temperature` | Temperature | 温度 |
| WebHook2wayTrigger | `trigger_web_hook_2way` | Webhook (with response) | Webhook (带响应) |
| WebHookTrigger | `trigger_web_hook` | Webhook (URL) | Webhook (URL) |
| WidgetPressedTrigger | `trigger_widget_pressed_custom` | Custom | 自定义 |
| WifiConnectionTrigger | `trigger_wifi_enabled` | Wifi Enabled | Wi-Fi 已启用 |
| WifiSSIDTrigger | `trigger_wifi_` |  |  |
| WorkProfileTrigger | `trigger_work_profile_enabled` | Work Profile Enabled | 工作资料已启用 |

## 动作

| 类 | 字符串资源 | 英文 | 简体中文 |
| --- | --- | --- | --- |
| a | `` |  |  |
| a0 | `` |  |  |
| AccessibilityServiceAction | `` |  |  |
| Action | `` |  |  |
| ActionBlockAction | `action_block_not_found` | Action block not found | 未找到动作块 |
| ActionGroupAction | `action_group_action` | Action Group | 动作组 |
| ActionGroupEndAction | `` |  |  |
| AddCalendarEntryAction | `action_add_calendar_event_no_calendars` | No Calendars Found | 未找到日历 |
| AiLlmQueryAction | `action_set_variable_select` | Select Variable | 选择变量 |
| AllowLEDNotificationLightAction | `action_allow_` |  |  |
| AmbientDisplayAction | `action_ambient_display_on` | Ambient Display On | 开启微光显示 (息屏显示) |
| AndroidShortcutsAction | `action_android_shortcuts_settings` | Quick Settings | 快捷设置 |
| AndroidWearAction | `action_set_wifi` | Wifi Configure | 配置 Wi-Fi |
| AnimationOverlayAction | `action_animation_overlay` | Animation Overlay | 动画浮层 |
| AnswerCallAction | `action_answer_call_no_delay` | No Delay | 无延迟 |
| ArrayManipulationAction | `action_set_variable_select` | Select Variable | 选择变量 |
| AuthenticateUserAction | `action_set_variable_select` | Select Variable | 选择变量 |
| b | `` |  |  |
| b0 | `` |  |  |
| BatterySaverAction | `action_battery_saver_on` | Battery Saver On | 开启省电模式 |
| BlockTouchesAction | `action_block_screen_touches_enable` | Block Screen Touches | 阻止屏幕触摸 |
| BluetoothTetheringAction | `action_bluetooth_tethering_enable` | Enable Bluetooth Tethering | 开启蓝牙网络共享 |
| BreakFromLoopAction | `` |  |  |
| BubbleNotificationAction | `action_bubble_notification_permission_required_detail` | To use this feature please grant MacroDroid access to use conversation bubbles on the next screen. | 要使用此功能，请在下一屏幕中授予 MacroDroid 使用对话气泡的权限。 |
| c | `` |  |  |
| c0 | `` |  |  |
| CameraFlashLightAction | `action_camera_flash_light_light_on` | Torch On | 开启手电筒 |
| CameraNotificationCircleAction | `action_set_variable_select` | Select Variable | 选择变量 |
| CancelActiveMacroAction | `` |  |  |
| CaptureNextClickXYAction | `action_capture_next_click_xy` | Capture Next Click X,Y | 捕获下一次点击坐标 (X, Y) |
| CarModeAction | `action_car_mode_enable` | Enable Car Mode | 开启驾驶模式 |
| ChangeKeyboardAction | `` |  |  |
| ChartData | `` |  |  |
| CheckImageOnScreenAction | `action_check_image_on_screen_select_boolean_var` | Please select a boolean variable for the result | 请为结果选择一个布尔变量 |
| CheckPixelColorAction | `action_set_variable_select` | Select Variable | 选择变量 |
| CheckTextInScreenshotAction | `action_set_variable_select` | Select Variable | 选择变量 |
| CheckTextOnScreenAction | `action_set_variable_select` | Select Variable | 选择变量 |
| ClearAppDataAction | `action_launch_activity_option_enter_package_name` | Enter Package Name | 输入应用包名 |
| ClearCallLogAction | `action_clear_call_log` | Clear Call Log | 清除通话记录 |
| ClearDialogAction | `` |  |  |
| ClearDictionaryArrayEntryAction | `action_clear_variables` | Clear Variables | 清空变量 |
| ClearLogAction | `action_clear_log_option_system_log` | System Log | 系统日志 |
| ClearNotificationsAction | `action_clear_notifications` | Clear Notifications | 清除通知 |
| ClearVariablesAction | `action_clear_variables` | Clear Variables | 清空变量 |
| ClipboardAction | `action_clipboard_set_clipboard_text` | Set Clipboard Text | 设置剪贴板文本 |
| CloseApplicationAction | `action_close_application_busybox_message` | If you experience problems with this action please ensure you have BusyBox installed (Available from Google Play). | 如果在此动作中遇到问题，请确保已安装 BusyBox（可从应用商店获取）。 |
| ConditionAction | `action_if_else` | Else | 否则 |
| ConfigureAppNotificationsAction | `action_configure_app_notifications_configure` | Configure Notifications | 配置通知 |
| ConfigureWidgetButtonAction | `` |  |  |
| ConfirmNextAction | `action_confirm_next` | Confirm Next | 确认后续动作 |
| ConnectivityCheckAction | `action_set_variable_select` | Select Variable | 选择变量 |
| ContactViaAppAction | `` |  |  |
| ContinueLoopAction | `` |  |  |
| ControlMediaAction | `action_control_media_attempt_foreground_app` | Attempt Foreground App | 尝试前台应用 |
| CreateChartAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| CustomEntry | `` |  |  |
| CustomSceneAction | `action_custom_scene` | Display Custom Scene | 显示自定义界面场景 |
| d | `` |  |  |
| d0 | `` |  |  |
| DarkThemeAction | `action_dark_theme_enable` | Enable Dark Theme | 开启深色主题 |
| DayDreamAction | `action_daydream_failed` | Daydream mode cannot be started on this device | 此设备无法启动屏保模式 |
| DeleteMacroAction | `` |  |  |
| DeleteSMSAction | `` |  |  |
| DeleteVariableAction | `` |  |  |
| DemoModeAction | `action_demo_mode_on` | Demo Mode On | 开启演示模式 |
| DimScreenAction | `action_dim_screen_off` | Dimmer Off | 关闭屏幕暗化 |
| DisableAppAction | `action_launch_activity_option_enter_package_name` | Enter Package Name | 输入应用包名 |
| DisableCameraAction | `action_enable_disable_camera_enable` | Enable Camera | 启用相机 |
| DisableCategoryAction | `action_disable_category_disable` | Disable category | 停用类别 |
| DisableMacroAction | `action_disable_macro` | Enable/Disable Macro | 启用/停用宏 |
| DisableMacroDroidAction | `action_disable_macrodroid_option_prompt_password_if_enabled` | Prompt for password (if enabled) | 提示输入密码（若已启用） |
| DisableTriggerAction | `action_enable_trigger_option` | Enable Trigger | 启用触发器 |
| DisplayDensityAction | `action_display_density` | Display Density | 显示密度 |
| e | `` |  |  |
| e0 | `` |  |  |
| EdgeLightingAction | `action_edge_lighting_show_option` | Show Edge Light | 显示边缘光效 |
| ElseAction | `` |  |  |
| ElseIfConditionAction | `action_elseif_condition` | Else If | 否则如果 |
| ElseIfConfirmedThenAction | `action_else_if_confirmed_then` | Else If Confirmed Then | 否则如果确认则 |
| ElseParentAction | `` |  |  |
| EmptyAction | `` |  |  |
| EncryptDecryptTextAction | `action_set_variable_select` | Select Variable | 选择变量 |
| EndIfAction | `` |  |  |
| EndLoopAction | `` |  |  |
| EndParentAction | `` |  |  |
| ExitActionBlockAction | `` |  |  |
| ExpandCollapseStatusBarAction | `` |  |  |
| ExportLogAction | `action_clear_log_option_system_log` | System Log | 系统日志 |
| ExportMacrosAction | `action_write_to_file` | Write to File | 写入文件 |
| f | `` |  |  |
| f0 | `` |  |  |
| FileOperationAction | `action_file_operation_all_files` | All Files | 所有文件 |
| FileOperationAllFilesAction | `action_file_operation_copy` | Copy | 复制 |
| FileOperationV21Action | `action_file_operation_all_files` | All Files | 所有文件 |
| FileSelectionAction | `` |  |  |
| FloatingButtonConfigureAction | `action_floating_button_option_enable` | Floating Button Enable | 启用悬浮按钮 |
| FloatingTextAction | `action_floating_text_name_show` | Show Floating Text | 显示悬浮文本 |
| FontScaleAction | `action_font_scale` | Font Scale | 字体缩放 |
| ForceLocationUpdateAction | `action_force_location_update` | Force Location Update | 强制更新位置 |
| ForceMacroRunAction | `action_force_macro_run` | Macro Run | 运行宏 |
| ForceScreenRotationAction | `action_force_screen_rotation_portrait` | Force Portrait | 强制竖屏 |
| ForwardSMSAction | `` |  |  |
| g | `` |  |  |
| g0 | `` |  |  |
| GenerateQRCodeAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| GetCalendarEventsAction | `action_get_calendar_events` | Get Calendar Events | 获取日历日程 |
| GetContactsAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GetDataUsedAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GetInstalledAppsAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GetLightLevelAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GetNotificationsAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GetTextByViewIdAction | `action_set_variable_select` | Select Variable | 选择变量 |
| GotoAction | `` |  |  |
| h0 | `` |  |  |
| HeadsUpNotificationsAction | `action_heads_up_enable` | Enable Heads-up Notifications | 开启浮动通知 |
| HideSceneAction | `action_hide_scene` | Hide Custom Scene | 隐藏自定义界面场景 |
| HttpParam | `` |  |  |
| HttpRequestAction | `action_http_request` | HTTP Request | HTTP 请求 |
| HttpRequestConfig | `` |  |  |
| HttpServerResponseAction | `action_http_server_response_return_option_plaintext` | Plain Text | 纯文本 |
| i | `` |  |  |
| i0 | `` |  |  |
| IfConditionAction | `` |  |  |
| IfConfirmedThenAction | `action_if_confirmed_then` | If Confirmed Then | 如果确认则 |
| ImageDescriptionAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| ImmersiveModeAction | `action_immersive_mode_off` | Immersive Mode Off | 关闭沉浸模式 |
| ImportMacrosAction | `action_import_macros` | Import Macros | 导入宏 |
| InputKeyEventAction | `action_input_key_event` | Input Key Event | 模拟按键事件 |
| IntentExtra | `` |  |  |
| InvertColoursAction | `action_invert_colours_on` | Invert Colours On | 开启颜色反转 |
| IterateDictionaryAction | `action_set_variable_select` | Select Variable | 选择变量 |
| JavaAction | `` |  |  |
| JavaScriptAction | `` |  |  |
| JsonOutputAction | `action_set_variable_select` | Select Variable | 选择变量 |
| JsonParseAction | `action_json_parse` | JSON Parse | 解析 JSON |
| k | `` |  |  |
| KeepAwakeAction | `action_keep_awake_keep_awake` | Keep Awake | 保持唤醒 |
| KillBackgroundAppAction | `action_kill_background_app_android_14_warning` | This action no longer works on Android 14+, because Android now only allows an app to kill its own background processes. The Kill Application action can be used instead (requires a rooted device or Shizuku). | 此动作在 Android 14+ 上已无法使用，因为 Android 现在只允许应用结束其自身的后台进程。可改用“强行停止应用”动作（需要已 Root 的设备或 Shizuku）。 |
| LaunchActivityAction | `action_launch_activity_force_new` | Force new | 强制新建实例 |
| LaunchAndPressAction | `action_launch_and_press` | Launch and Press | 启动并模拟点击 |
| LaunchAppActivityAction | `action_launch_activity_launch` | Launch | 启动 |
| LaunchHomeScreenAction | `action_launch_home_screen_use_accessibility` | Use Accessibility Service | 使用无障碍服务 |
| LaunchShortcutAction | `action_launch_shortcut` | Launch Shortcut | 启动快捷方式 |
| LocalePluginAction | `action_locale_no_plugins_found` | No plugins found | 未找到插件 |
| LogAction | `` |  |  |
| LoopAction | `action_loop_while_do` | WHILE / DO | WHILE / DO (先判断后执行) |
| m | `` |  |  |
| MacroDroidDrawerAction | `action_macrodroid_drawer_configure_swipe_area` | Configure Swipe Area | 配置滑动触发区域 |
| MacroDroidNotificationTextAction | `action_macrodroid_notification_text` | Set MacroDroid Notification Text | 设置 MacroDroid 通知文本 |
| MacroDroidSettingAction | `action_macrodroid_settings_show_button_bar` | Show Notification Button Bar (No longer used) | 显示通知按钮栏 (已废弃) |
| MakeCallAction | `action_make_call_call` | Call: | 拨打： |
| McpResponseAction | `` |  |  |
| MessageDialogAction | `` |  |  |
| MuteMicrophoneAction | `action_mute_microphone_mute` | Mute Microphone | 麦克风静音 |
| MutexAction | `action_mutex` | Mutex | 互斥锁 |
| MutexEndAction | `` |  |  |
| n | `` |  |  |
| NotificationAction | `action_floating_text_position` | Position | 位置 |
| NotificationInteractionAction | `action_notification_interaction_action_click_content` | Click content | 点击内容 |
| NotificationReplyAction | `action_notification_reply` | Notification Reply | 自动回复通知 |
| o | `` |  |  |
| OCRAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| OpenCallLogAction | `` |  |  |
| OpenFileAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| OpenLastPhotoAction | `action_open_last_photo` | Open Last Photo | 打开最新照片 |
| OpenMacroDroidLogAction | `` |  |  |
| OpenWebPageAction | `action_open_web_page` | Open Website | 打开网站 |
| OptionDialogAction | `action_option_dialog` | Option Dialog | 选项对话框 |
| OverlayDialogAction | `` |  |  |
| p | `` |  |  |
| ParentAction | `` |  |  |
| PauseAction | `` |  |  |
| PebbleAction | `action_pebble_notification` | Display Notification | 显示通知 |
| PinUnlockAction | `action_pin_unlock_warning` | Please take care when using this action as it could enable unwanted access to your phone. | 使用此动作时请格外谨慎，因为这可能会导致他人未经授权访问你的手机。 |
| PlaySoundAction | `action_play_sound_stop_existing_sound` | [Stop Existing Sound] | [停止当前声音] |
| PressBackAction | `` |  |  |
| ProofreadingAction | `action_set_variable_select` | Select Variable | 选择变量 |
| q | `` |  |  |
| r | `` |  |  |
| ReadFileAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| ReadQRCodeAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| ReadScreenContentsAction | `action_set_variable_select` | Select Variable | 选择变量 |
| ReadScreenshotContentsAction | `action_check_text_char_set` | Character Set | 字符集 |
| ReadSoundLevelAction | `action_read_sound_level` | Read Sound Level | 检测音量分贝 |
| RebootAction | `action_reboot_reboot` | Reboot | 重启 |
| RecordMicrophoneAction | `action_record_microphone_until_cancelled` | Until Cancelled | 直到被取消 |
| RecordVideoAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| RefreshWidgetAction | `` |  |  |
| RejectCallAction | `` |  |  |
| RestoreNotificationsAction | `action_restore_hidden_notifications_restore_all` | Restore All | 恢复全部 |
| RewriteTextAction | `action_rewrite_text_style_elaborate` | Elaborate | 扩写详细 |
| s | `` |  |  |
| SamsungRoutinesAction | `action_samsung_routines` | Samsung Routines | 三星日常程序 |
| SayTimeAction | `action_say_time_12_hour_clock` | 12 hour clock | 12 小时制时钟 |
| ScreenOnAction | `action_screen_on_on` | Screen On | 开启屏幕 |
| SecureSettingsAction | `action_secure_settings_description` | Secure Settings is a third party application that can be used to configure a wide range of system settings.  You can install Secure Settings from APK Pure. | Secure Settings 是一款第三方应用，可用于配置广泛的系统设置。  你可以从 APK Pure 安装 Secure Settings。 |
| SelectionDialogAction | `action_set_variable_select` | Select Variable | 选择变量 |
| SendDataSMSAction | `action_send_data_sms` | Send Data SMS | 发送数据短信 |
| SendEmailAction | `action_send_email_to` | To: | 收件人： |
| SendIntentAction | `action_send_intent_help` | This action can be used to invoke an Android Intent.  This feature is for advanced users who understand the details of the intent they wish to invoke. | 此动作可用于发送 Android Intent。此功能面向熟悉目标 Intent 详细参数的高级用户。 |
| SendSMSAction | `action_send_sms_pre_populate` | Pre-Populate SMS | 预填充短信内容 |
| SensorReadAction | `action_set_variable_select` | Select Variable | 选择变量 |
| SeparatorAction | `` |  |  |
| SetAirplaneModeAction | `action_set_airplane_mode_options` | Airplane Mode Options | 飞行模式选项 |
| SetAlarmClockAction | `action_alarm_clock_set_alarm` | Set Alarm | 设置闹钟 |
| SetAutoRotateAction | `action_set_autorotate_on` | Auto Rotate On | 开启自动旋转 |
| SetAutoSyncAction | `action_set_autosync_on` | Auto Sync On | 开启自动同步 |
| SetBluetoothAction | `action_set_bluetooth_enable` | Enable Bluetooth | 启用蓝牙 |
| SetBrightnessAction | `action_set_brightness_auto_on` | Auto brightness on | 开启自动亮度 |
| SetDataAction | `action_set_data_on` | Mobile Data On | 开启移动数据 |
| SetDigitalAssistantAction | `` |  |  |
| SetGPSAction | `action_set_gps_on` | GPS On | 开启 GPS |
| SetHotspotAction | `action_set_hotspot_when_ap_disabled` | When AP is disabled | 当热点关闭时 |
| SetKeyboardAction | `` |  |  |
| SetKeyguardAction | `action_set_keyguard_lock_on` | Screen Lock On | 开启屏幕锁 |
| SetLanguageAction | `action_set_language` | Set language | 设置系统语言 |
| SetLocationModeAction | `action_set_location_mode_off` | Location Service Off | 关闭位置服务 |
| SetLocationUpdateRateAction | `action_set_location_update_rate` | Set Location Update Rate | 设置位置更新频率 |
| SetMacroDroidIconAction | `` |  |  |
| SetModeAction | `action_set_mode_set_mode` | Set Mode | 设置模式 |
| SetNFCAction | `action_set_nfc_on` | NFC On | 开启 NFC |
| SetNotificationBarIconAction | `action_set_notification_button_icon` | Set Button Bar Image | 设置通知栏按钮图标 |
| SetNotificationSoundAction | `` |  |  |
| SetPriorityMode | `action_set_priority_mode_all` | Allow All | 允许所有通知 |
| SetQuickSettingsStateAction | `action_set_bluetooth_invalid` | Invalid Configuration | 配置无效 |
| SetRingtoneAction | `` |  |  |
| SetScreenTimeoutAction | `action_set_screen_timeout_15s` | 15 Seconds | 15 秒 |
| SetVariableAction | `action_set_variable_invert` | INVERT | 取反 |
| SetVibrateAction | `action_set_vibrate_silent_on` | Silent (Vibrate On) | 静音 (开启振动) |
| SetVolumeAction | `action_set_volume_alarm` | Alarm | 闹钟 |
| SetWallpaperAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| SetWifiAction | `action_set_wifi_enable` | Enable Wifi | 开启 Wi-Fi |
| ShareLocationAction | `action_share_location_fail_title` | Share Location Failed | 共享位置失败 |
| ShareTextAction | `action_share_text` | Share Text | 分享文本 |
| ShellScriptAction | `action_shell_script` | Shell Script | Shell 脚本 |
| ShowVolumePopupAction | `action_set_volume_alarm` | Alarm | 闹钟 |
| SilentModeVibrateOffAction | `action_silent_vibrate_off_enable` | Enable Silent - Vibrate Off | 开启“静音 - 关闭振动” |
| SoundLevelMeter | `` |  |  |
| SpeakerPhoneAction | `action_speaker_phone_on` | SpeakerPhone On | 开启免提 |
| SpeakTextAction | `action_speak_text` | Speak Text | 朗读文本 |
| StopWatchAction | `action_control_media_pause` | Pause | 暂停 |
| SummariseMacrosAction | `action_summarise_macros_option_macros_only` | Macros Only | 仅宏 |
| SummariseTextAction | `action_set_variable_select` | Select Variable | 选择变量 |
| SyncAccountAction | `action_sync_account_select_account` | Select account | 选择账户 |
| SystemSettingAction | `action_system_setting` | System Setting | 系统设置 |
| t | `` |  |  |
| TakePictureAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| TakeScreenshotAction | `action_take_screenshot_save` | Save to device | 保存到设备 |
| TerminateRunningAction | `` |  |  |
| TextManipulationAction | `action_set_variable_select` | Select Variable | 选择变量 |
| ToastAction | `action_toast` | Popup Message | 弹出提示消息 |
| TouchScreenAction | `action_touch_screen` | Touch Screen | 模拟点击屏幕 |
| TranscribeAudioAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| TranslateTextAction | `action_set_variable_select` | Select Variable | 选择变量 |
| u | `` |  |  |
| UDPCommandAction | `action_udp_command` | UDP Command | UDP 命令 |
| UIInteractionAction | `` |  |  |
| UiInteractionConfiguration | `` |  |  |
| UpdateClipboardAction | `` |  |  |
| UploadPhotoAction | `action_upload_photo_via_intent` | Via Intent | 通过 Intent |
| USBTetheringAction | `action_usb_tethering_on` | USB Tethering On | 开启 USB 网络共享 |
| v | `` |  |  |
| VibrateAction | `action_vibrate` | Vibrate | 设备振动 |
| VoiceInputAction | `action_set_variable_select` | Select Variable | 选择变量 |
| VoiceSearchAction | `` |  |  |
| VolumeIncrementDecrementAction | `action_volume_increment_decrement_volume_up` | Volume Up | 增加音量 |
| w | `` |  |  |
| WaitUntilTriggerAction | `action_set_variable_select` | Select Variable | 选择变量 |
| WearOsComplicationAction | `action_wear_os_complication` | Wear OS Complication | Wear OS 表盘小部件 |
| WebHook2wayResponseAction | `action_http_server_response_return_option_plaintext` | Plain Text | 纯文本 |
| WhatsAppAction | `action_whats_app` | WhatsApp Send | 发送 WhatsApp 消息 |
| WifiSSIDScanAction | `action_wifi_ssid_group_by_option_heading` | Group By | 分组依据 |
| WriteToFileAction | `action_write_to_file_select_folder` | Select folder | 选择文件夹 |
| x | `` |  |  |
| y | `` |  |  |
| z | `` |  |  |

## 约束

| 类 | 字符串资源 | 英文 | 简体中文 |
| --- | --- | --- | --- |
| a | `` |  |  |
| AccessibilityServiceStateConstraint | `constraint_accessibility_service_enabled` | Accessibility Service Enabled | 无障碍服务已启用 |
| ActionBlockInvocationMethodConstraint | `constraint_action_block_test_action_block` | Test Action Block | 测试动作块 |
| ActiveApplicationConstraint | `constraint_active_application_extended_app_forground` | App foreground | 应用位于前台 |
| AirplaneModeConstraint | `constraint_airplane_mode_enabled` | Airplane Mode Enabled | 飞行模式已开启 |
| AmbientDisplayStateConstraint | `` |  |  |
| AppEnabledConstraint | `constraint_app_enabled_name` | App Enabled | 应用已启用 |
| ApplicationInstalledConstraint | `constraint_application_installed` | Application Installed | 应用已安装 |
| AutoRotateConstraint | `constraint_auto_rotate` | Auto Rotate | 自动旋转 |
| AutoSyncConstraint | `` |  |  |
| BatteryLevelConstraint | `constraint_battery_level_battery_label` | Battery | 电池 |
| BatterySaverStateConstraint | `` |  |  |
| BatteryTemperatureConstraint | `constraint_battery_temp` | Battery Temperature | 电池温度 |
| BluetoothConstraint | `constraint_bluetooth_option_enabled` | Bluetooth Enabled | 蓝牙已开启 |
| BrightnessConstraint | `` |  |  |
| CalendarConstraint | `constraint_calendar_in_event` | In Event | 在日程中 |
| CameraCircleShowingConstraint | `constraint_camera_circle_showing_showing` | Camera Circle Showing | 摄像头圆环正在显示 |
| CameraInUseConstraint | `constraint_camera_in_use_option` | Camera In Use | 摄像头使用中 |
| CategoryEnabledConstraint | `constraint_category_enabled` | Category Enabled/Disabled | 分类启用/停用 |
| CellTowerConstraint | `constraint_cell_towers_in_range` | Cell Towers In Range | 基站在范围内 |
| ClipboardConstraint | `constraint_clipboard_contents` | Clipboard Contents | 剪贴板内容 |
| CompareValueConstraint | `constraint_compare_values` | Compare Values | 比较值 |
| Constraint | `` |  |  |
| CustomSceneConstraint | `constraint_floating_text_is_showing` | Showing | 正在显示 |
| DarkThemeConstraint | `` |  |  |
| DataOnOffConstraint | `constraint_data_on_off_option_data_on` | Mobile Data On | 移动数据开启 |
| DataUsedConstraint | `constraint_data_used` | Data Used | 已用流量 |
| DayOfMonthConstraint | `constraint_day_of_month` | Day of the Month | 月份中的日期 |
| DayOfWeekConstraint | `constraint_day_of_week_select_days` | Select Days | 选择天数 |
| DeviceLockedConstraint | `constraint_device_locked_option_locked` | Device Locked | 设备已锁定 |
| DeviceOrientationConstraint | `constraint_device_orientation_portrait` | Portrait | 竖屏 |
| DrawerStateConstraint | `constraint_drawer_open` | Drawer Open | 侧边栏已打开 |
| EdgeLightShowingConstraint | `constraint_edge_light_showing_showing` | Edge Light Showing | 边缘光效正在显示 |
| ExternalPowerConstraint | `constraint_external_power_connected` | Power Connected | 电源已连接 |
| FaceUpDownConstraint | `constraint_face_up_down_option_face_up` | Face Up | 屏幕朝上 |
| FloatingButtonConstraint | `constraint_floating_text_is_showing` | Showing | 正在显示 |
| FloatingTextConstraint | `constraint_floating_text_name_shown` | Floating Text Shown | 悬浮文本正在显示 |
| FoldAngleConstraint | `constraint_fold_state_open` | Open | 展开 |
| GeofenceConstraint | `constraint_geofence_option_inside_area` | Inside Area | 在区域内 |
| GPSEnabledConstraint | `constraint_gps_enabled_enabled` | GPS Enabled | GPS 已开启 |
| HeadphonesConnectionConstraint | `constraint_headphones_connection_in` | Headphones Connected | 耳机已插入 |
| InCallConstraint | `constraint_in_call_in_call` | In Call | 通话中 |
| InvocationMethodConstraint | `constraint_custom_scene` | Custom Scene | 自定义场景 |
| IpAddressConstraint | `constraint_ip_address` | IP Address | IP 地址 |
| IsAdbHackedConstraint | `constraint_is_adb_hacked_option_hacked` | ADB Hack Applied | 已应用 ADB 提权 |
| IsRoamingConstraint | `constraint_is_roaming_option_roaming` | Roaming | 漫游中 |
| IsRootedConstraint | `` |  |  |
| KeyboardShowingConstraint | `constraint_keyboard_showing_showing` | Keyboard Showing | 软键盘正在显示 |
| LastRunTimeConstraint | `constraint_last_run_time_macros_invoked` | Macro(s) Invoked | 宏已触发 |
| LauncherIsInForegroundConstraint | `constraint_launcher_in_foreground_yes` | Launcher in foreground | 桌面启动器在前台 |
| LightLevelConstraint | `` |  |  |
| LocationModeConstraint | `` |  |  |
| LogicConstraint | `constraint_logic_and` | AND | 与 |
| MacroDroidVariableConstraint | `constraint_macrodroid_variable_no_variables` | No variables configured | 未配置变量 |
| MacroEnabledConstraint | `constraint_macro_enabled_macros_enabled` | Macro(s) Enabled | 宏已启用 |
| MacroRunningConstraint | `constraint_macro_running_option_running` | Macro Running | 宏正在运行 |
| MicrophoneRecordingConstraint | `constraint_microphone_recording_recording` | Recording | 正在录音 |
| ModeConstraint | `constraint_mode_mode` | Mode | 模式 |
| MonthOfYearConstraint | `constraint_month_of_year` | Month of the Year | 一年中的月份 |
| MusicActiveConstraint | `constraint_music_active_playing` | Music Playing | 音乐正在播放 |
| NFCStateConstraint | `constraint_nfc_state` | NFC State | NFC 状态 |
| NotificationPresentConstraint | `constraint_notification_present` | Notification Present | 通知存在 |
| NotificationVolumeConstraint | `constraint_volume_on` | Volume On | 音量开启 |
| PebbleConstraint | `constraint_pebble_connected` | Pebble Connected | Pebble 已连接 |
| PhoneRingingConstraint | `constraint_phone_ringing` | Phone Ringing | 电话响铃中 |
| PriorityModeConstraint | `constraint_priority_mode_is_in_mode` | In mode | 处于该模式 |
| ProximitySensorConstraint | `constraint_proximity_sensor_near` | Near | 接近 |
| QuickTileStateConstraint | `` |  |  |
| RoamingOnOffConstraint | `constraint_roaming_on_off_option_on` | Roaming Enabled | 漫游已启用 |
| ScreenOnOffConstraint | `constraint_screen_on_off_screen_on` | Screen On | 屏幕开启 |
| SensorValueConstraint | `constraint_sensor_value` | Sensor Value | 传感器数值 |
| SeparatorConstraint | `` |  |  |
| ShizukuStateConstraint | `constraint_shizuku_option_not_installed` | Shizuku not installed | Shizuku 未安装 |
| SignalOnOffConstraint | `constraint_signal_on_off_service_available` | Service Available | 服务可用 |
| SpeakerPhoneConstraint | `constraint_speaker_phone_on` | SpeakerPhone On | 扬声器开启 |
| SpeakingTextConstraint | `` |  |  |
| StopWatchConstraint | `constraint_stopwatch_state_running` | Running | 运行中 |
| SunsetSunriseConstraint | `` |  |  |
| SystemSettingConstraint | `` |  |  |
| TimeOfDayConstraint | `` |  |  |
| TimeSinceBootConstraint | `constraint_time_since_boot` | Time Since Boot | 开机时长 |
| TorchConstraint | `` |  |  |
| TriggerEnabledConstraint | `constraint_trigger_enabled_option_enabled` | Trigger Enabled | 触发器已启用 |
| TriggerThatInvokedConstraint | `constraint_trigger_that_invoked_not` | Trigger Not Fired | 触发器未触发 |
| UsbDeviceConnectedConstraint | `constraint_bluetooth_option_connected` | Device Connected | 设备已连接 |
| USBTetheringConstraint | `` |  |  |
| VolumeConstraint | `constraint_volume_on` | Volume On | 音量开启 |
| VolumeLevelConstraint | `constraint_volume_level` | Volume Level | 音量级别 |
| VpnConstraint | `` |  |  |
| WifiConstraint | `constraint_wifi_enabled` | Wifi Enabled | Wi-Fi 已启用 |
| WifiHotSpotConstraint | `constraint_wifi_hotspot_on` | Wifi HotSpot On | Wi-Fi 热点已开启 |
| WorkProfileConstraint | `constraint_work_profile_enabled` | Work Profile Enabled | 工作资料已启用 |


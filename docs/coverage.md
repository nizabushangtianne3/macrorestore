# 还原进度（覆盖矩阵）

由 `tools/coverage-matrix.ps1` 从反编译产物与本工程目录生成；`CoverageMatrixTest` 守着：标为已还原的类，其 typeId 必须真实存在于目录。更新于 2027-01-01。

| 类别 | MacroDroid 类型类 | 已还原 | 待还原 |
| --- | --- | --- | --- |
| 触发器 | 147 | 61 | 86 |
| 动作 | 236 | 217 | 19 |
| 约束 | 89 | 45 | 44 |

## 触发器

**已还原**：

- `AirplaneModeTrigger` → `airplane_mode_on|airplane_mode_off`
- `ApplicationLaunchedTrigger` → `app_opened`
- `AutoRotateChangeTrigger` → `state_auto_rotate`
- `AutoSyncChangeTrigger` → `state_auto_sync`
- `BatteryLevelTrigger` → `battery_level`
- `BatterySaverTrigger` → `state_battery_saver`
- `BatteryTemperatureTrigger` → `state_battery_temperature`
- `BluetoothTrigger` → `bluetooth_on|bluetooth_off`
- `BootTrigger` → `boot_completed`
- `CallEndedTrigger` → `call_ended`
- `CallMissedTrigger` → `call_missed`
- `CameraFlashlightTrigger` → `state_torch`
- `CameraInUseTrigger` → `state_camera_in_use`
- `CellConnectionTypeChangeTrigger` → `state_cell_type`
- `DarkThemeTrigger` → `state_dark_theme`
- `DataOnOffTrigger` → `state_data`
- `DataUsedTrigger` → `state_data_used`
- `DayDreamTrigger` → `state_daydream`
- `DayTrigger` → `day_of_month`
- `DockTrigger` → `state_dock`
- `EmptyTrigger` → `manual`
- `ExternalPowerTrigger` → `power_connected|power_disconnected`
- `FlipDeviceTrigger` → `state_face`
- `FloatingButtonTrigger` → `manual`
- `FoldAngleTrigger` → `state_fold_angle`
- `GPSEnabledTrigger` → `state_gps`
- `HeadphonesTrigger` → `headphones_plugged|headphones_unplugged`
- `HotspotTrigger` → `state_hotspot`
- `IncomingCallTrigger` → `call_incoming`
- `IncomingSMSTrigger` → `sms_received`
- `InvokedByQuickRunTrigger` → `manual`
- `InvokedByRunMacroTrigger` → `invoked_by_macro`
- `IpAddressChangeTrigger` → `ip_address_changed`
- `LightSensorTrigger` → `state_light_level`
- `MacroDroidEnabledTrigger` → `engine_enabled`
- `MacroDroidInitialisedTrigger` → `app_started`
- `MacroEnabledTrigger` → `macro_enabled`
- `MacroFinishedTrigger` → `macro_finished`
- `NetworkRoamingChangedTrigger` → `state_roaming`
- `NetworkTransportChangeTrigger` → `state_network_transport`
- `NFCStateTrigger` → `state_nfc`
- `NotificationTrigger` → `notification_posted`
- `OrientationTrigger` → `state_orientation`
- `OutgoingCallTrigger` → `call_outgoing`
- `PriorityModeTrigger` → `state_priority_mode`
- `ProximityTrigger` → `state_proximity`
- `RegularIntervalTrigger` → `timer`
- `ScreenOnOffTrigger` → `screen_on|screen_off`
- `SeparatorTrigger` → `manual`
- `ShortcutTrigger` → `manual`
- `SignalOnOffTrigger` → `state_signal`
- `SilentModeTrigger` → `state_ringer_mode`
- `SleepTrigger` → `device_idle`
- `SunriseSunsetTrigger` → `sunrise_sunset`
- `SystemTimeTrigger` → `system_time_changed`
- `TimerTrigger` → `timer`
- `UsbDeviceConnectionTrigger` → `state_usb_device`
- `VpnTrigger` → `state_vpn`
- `WidgetPressedTrigger` → `manual`
- `WifiConnectionTrigger` → `wifi_connected|wifi_disconnected`
- `WifiSSIDTrigger` → `wifi_connected`

**待还原**：

`AccessibilityServiceStateTrigger`、`ActivityRecognitionTrigger`、`AndroidWearTrigger`、`AppActivityLaunchedTrigger`、`AppEnabledTrigger`、`ApplicationInstalledRemovedTrigger`、`AssistantActivatedTrigger`、`BluetoothBeaconTrigger`、`CalendarTrigger`、`CallActiveTrigger`、`CellTowerTrigger`、`ClipboardChangeTrigger`、`CustomSceneTrigger`、`DataSMSReceivedTrigger`、`DeviceUnlockedTrigger`、`DialNumberTrigger`、`DrawerOpenCloseTrigger`、`EmailReceivedTrigger`、`FailedLoginTrigger`、`FileChangedTrigger`、`FileOpenedTrigger`、`FingerprintGestureTrigger`、`FloatingTextClickedTrigger`、`FloatingTextShownHiddenTrigger`、`GeofenceTrigger`、`GoogleAssistantTrigger`、`HomeButtonLongPressTrigger`、`HttpServerTrigger`、`IntentReceivedTrigger`、`InvokedByAnimationOverlayTrigger`、`InvokedByDrawerTrigger`、`InvokedByFloatingTextLongClickTrigger`、`InvokedByFloatingTextTrigger`、`InvokedByNotificationTrigger`、`InvokedByOptionDialogTrigger`、`InvokedByOverlayBarTrigger`、`InvokedByPowerMenuTrigger`、`InvokedBySceneTrigger`、`InvokedByTestActionsTrigger`、`InvokedByTestMacroTrigger`、`KeyboardOpenCloseTrigger`、`LinkOpenedTrigger`、`LocalePluginTrigger`、`LocationTrigger`、`LogcatTrigger`、`MacroDroidIconLongPressShortcutTrigger`、`McpTrigger`、`MediaButtonPressedTrigger`、`MediaButtonV2Trigger`、`MediaTrackChangedTrigger`、`MicrophoneRecordingTrigger`、`ModeEnterExitTrigger`、`MusicPlayingTrigger`、`NFCTrigger`、`NotificationButtonTrigger`、`PebbleTrigger`、`PhotoTakenTrigger`、`PowerButtonLongPressTrigger`、`PowerButtonToggleTrigger`、`QuickSettingsTileTrigger`、`RecentAppsTrigger`、`ScreenContentTrigger`、`ScreenshotContentTrigger`、`SensorTrigger`、`ShakeDeviceTrigger`、`ShareFileTrigger`、`ShareTextTrigger`、`ShizukuStoppedTrigger`、`SimChangeTrigger`、`SMSSentTrigger`、`SpotifyTrigger`、`StopwatchTrigger`、`SwipeTrigger`、`SystemLogTrigger`、`SystemSettingTrigger`、`ToastTrigger`、`UIClickTrigger`、`USBTetheringTrigger`、`VariableTrigger`、`VolumeButtonTrigger`、`VolumeLongPressTrigger`、`WearOSComplicationClickTrigger`、`WeatherTrigger`、`WebHook2wayTrigger`、`WebHookTrigger`、`WorkProfileTrigger`

## 动作

**已还原**：

- `AccessibilityServiceAction` → `accessibility_service_toggle`
- `ActionBlockAction` → `repeat_start`
- `ActionGroupAction` → `repeat_start`
- `ActionGroupEndAction` → `repeat_end`
- `AddCalendarEntryAction` → `add_calendar_event`
- `AiLlmQueryAction` → `ai_text`
- `AllowLEDNotificationLightAction` → `allow_led_light`
- `AmbientDisplayAction` → `set_ambient_display`
- `AndroidShortcutsAction` → `launch_shortcut`
- `AnimationOverlayAction` → `overlay_animation`
- `AnswerCallAction` → `answer_call`
- `ArrayManipulationAction` → `array_manipulate`
- `AuthenticateUserAction` → `authenticate_user`
- `BatterySaverAction` → `set_battery_saver`
- `BlockTouchesAction` → `overlay_block_touches`
- `BluetoothTetheringAction` → `bluetooth_tethering`
- `BreakFromLoopAction` → `break_loop`
- `BubbleNotificationAction` → `overlay_bubble`
- `CameraFlashLightAction` → `flashlight`
- `CancelActiveMacroAction` → `stop_macro`
- `CaptureNextClickXYAction` → `capture_next_click_xy`
- `CarModeAction` → `car_mode`
- `ChangeKeyboardAction` → `set_keyboard`
- `CheckPixelColorAction` → `check_pixel_color`
- `CheckTextInScreenshotAction` → `ocr`
- `CheckTextOnScreenAction` → `screen_contains_text`
- `ClearAppDataAction` → `clear_app_data`
- `ClearCallLogAction` → `clear_call_log`
- `ClearDialogAction` → `overlay_clear_dialog`
- `ClearDictionaryArrayEntryAction` → `dictionary_manipulate`
- `ClearLogAction` → `clear_log`
- `ClearNotificationsAction` → `clear_notifications`
- `ClearVariablesAction` → `clear_variables`
- `ClipboardAction` → `copy_clipboard`
- `CloseApplicationAction` → `kill_background_app`
- `ConditionAction` → `if`
- `ConfigureAppNotificationsAction` → `open_app_notifications`
- `ConfirmNextAction` → `dialog_confirm`
- `ConnectivityCheckAction` → `connectivity_wait`
- `ContactViaAppAction` → `contact_via_app`
- `ContinueLoopAction` → `continue_loop`
- `ControlMediaAction` → `control_media`
- `CustomSceneAction` → `overlay_scene`
- `DarkThemeAction` → `set_dark_theme`
- `DayDreamAction` → `set_daydream`
- `DeleteMacroAction` → `delete_macro`
- `DeleteSMSAction` → `delete_sms`
- `DeleteVariableAction` → `delete_variable`
- `DemoModeAction` → `set_demo_mode`
- `DimScreenAction` → `overlay_dim`
- `DisableAppAction` → `disable_app`
- `DisableCameraAction` → `disable_camera`
- `DisableCategoryAction` → `set_category_enabled`
- `DisableMacroAction` → `set_macro_enabled`
- `DisableMacroDroidAction` → `disable_macrodroid|enable_macrodroid`
- `DisableTriggerAction` → `set_trigger_enabled`
- `DisplayDensityAction` → `set_display_density`
- `EdgeLightingAction` → `overlay_edge_lighting`
- `ElseAction` → `else`
- `ElseIfConditionAction` → `else_if`
- `ElseIfConfirmedThenAction` → `else_if|dialog_confirm`
- `ElseParentAction` → `else`
- `EmptyAction` → `wait`
- `EncryptDecryptTextAction` → `encrypt_text`
- `EndIfAction` → `end_if`
- `EndLoopAction` → `repeat_end`
- `EndParentAction` → `end_if`
- `ExitActionBlockAction` → `break_loop`
- `ExpandCollapseStatusBarAction` → `expand_status_bar|collapse_status_bar`
- `ExportLogAction` → `export_log`
- `ExportMacrosAction` → `export_macros`
- `FileOperationAction` → `file_operation`
- `FileOperationAllFilesAction` → `file_operation`
- `FileOperationV21Action` → `file_operation`
- `FileSelectionAction` → `file_selection`
- `FloatingButtonConfigureAction` → `overlay_floating_button`
- `FloatingTextAction` → `overlay_floating_text`
- `FontScaleAction` → `set_font_scale`
- `ForceLocationUpdateAction` → `get_location`
- `ForceMacroRunAction` → `run_macro`
- `ForceScreenRotationAction` → `force_rotation`
- `ForwardSMSAction` → `forward_sms`
- `GenerateQRCodeAction` → `generate_qr_code`
- `GetCalendarEventsAction` → `get_calendar_events`
- `GetContactsAction` → `get_contacts`
- `GetDataUsedAction` → `get_data_used`
- `GetInstalledAppsAction` → `get_installed_apps`
- `GetLightLevelAction` → `sensor_read`
- `GetNotificationsAction` → `get_notifications`
- `GetTextByViewIdAction` → `get_text_by_id`
- `HideSceneAction` → `overlay_scene`
- `HttpRequestAction` → `http_request`
- `IfConditionAction` → `if`
- `IfConfirmedThenAction` → `dialog_confirm`
- `ImageDescriptionAction` → `ai_text`
- `ImmersiveModeAction` → `set_immersive_mode`
- `ImportMacrosAction` → `import_macros`
- `InputKeyEventAction` → `input_key_event`
- `InvertColoursAction` → `set_invert_colors`
- `IterateDictionaryAction` → `repeat_start`
- `JavaScriptAction` → `javascript`
- `JsonOutputAction` → `json_build`
- `JsonParseAction` → `json_parse`
- `KeepAwakeAction` → `keep_awake`
- `KillBackgroundAppAction` → `kill_background_app`
- `LaunchActivityAction` → `open_app_activity`
- `LaunchAndPressAction` → `launch_and_press`
- `LaunchAppActivityAction` → `open_app`
- `LaunchHomeScreenAction` → `launch_home_screen`
- `LaunchShortcutAction` → `launch_shortcut`
- `LocalePluginAction` → `locale_plugin`
- `LogAction` → `log_message`
- `LoopAction` → `repeat_start`
- `MacroDroidNotificationTextAction` → `set_app_setting`
- `MacroDroidSettingAction` → `set_app_setting`
- `MakeCallAction` → `make_call`
- `MessageDialogAction` → `dialog_message`
- `MuteMicrophoneAction` → `mute_mic`
- `MutexAction` → `mutex`
- `MutexEndAction` → `mutex_end`
- `NotificationAction` → `notification`
- `NotificationInteractionAction` → `notification_action`
- `NotificationReplyAction` → `notification_reply`
- `OCRAction` → `ocr`
- `OpenCallLogAction` → `open_call_log`
- `OpenFileAction` → `open_file`
- `OpenLastPhotoAction` → `open_last_photo`
- `OpenMacroDroidLogAction` → `open_log`
- `OpenWebPageAction` → `open_url`
- `OptionDialogAction` → `dialog_choice`
- `OverlayDialogAction` → `overlay_dialog`
- `ParentAction` → `if`
- `PauseAction` → `wait`
- `PlaySoundAction` → `play_tone`
- `PressBackAction` → `press_back`
- `ProofreadingAction` → `ai_text`
- `ReadFileAction` → `read_file`
- `ReadQRCodeAction` → `read_qr_code`
- `ReadScreenContentsAction` → `get_screen_text`
- `ReadScreenshotContentsAction` → `ocr`
- `ReadSoundLevelAction` → `sensor_read`
- `RebootAction` → `reboot`
- `RecordMicrophoneAction` → `record_audio`
- `RecordVideoAction` → `record_video`
- `RejectCallAction` → `reject_call`
- `RewriteTextAction` → `ai_text`
- `SayTimeAction` → `say_time`
- `ScreenOnAction` → `screen_on`
- `SecureSettingsAction` → `system_setting`
- `SelectionDialogAction` → `dialog_choice`
- `SendDataSMSAction` → `send_data_sms`
- `SendEmailAction` → `send_email`
- `SendIntentAction` → `send_intent`
- `SendSMSAction` → `send_sms`
- `SensorReadAction` → `sensor_read`
- `SeparatorAction` → `wait`
- `SetAirplaneModeAction` → `set_airplane_mode`
- `SetAlarmClockAction` → `set_alarm_clock`
- `SetAutoRotateAction` → `set_auto_rotate`
- `SetAutoSyncAction` → `set_auto_sync`
- `SetBluetoothAction` → `set_bluetooth`
- `SetBrightnessAction` → `set_brightness`
- `SetDataAction` → `set_mobile_data`
- `SetDigitalAssistantAction` → `set_digital_assistant`
- `SetGPSAction` → `set_gps`
- `SetHotspotAction` → `toggle_hotspot`
- `SetKeyboardAction` → `keyboard_picker`
- `SetKeyguardAction` → `screen_off`
- `SetLanguageAction` → `set_language`
- `SetLocationModeAction` → `set_location_mode`
- `SetLocationUpdateRateAction` → `set_location_update_rate`
- `SetMacroDroidIconAction` → `set_app_icon`
- `SetModeAction` → `set_mode`
- `SetNFCAction` → `toggle_nfc`
- `SetNotificationBarIconAction` → `set_status_bar_icon`
- `SetNotificationSoundAction` → `set_ringtone`
- `SetPriorityMode` → `set_priority_mode`
- `SetQuickSettingsStateAction` → `quick_settings_toggle`
- `SetRingtoneAction` → `set_ringtone`
- `SetScreenTimeoutAction` → `set_screen_timeout`
- `SetVariableAction` → `set_variable`
- `SetVibrateAction` → `set_vibrate_when_ringing`
- `SetVolumeAction` → `media_volume`
- `SetWallpaperAction` → `set_wallpaper`
- `SetWifiAction` → `set_wifi_enabled`
- `ShareLocationAction` → `share_location`
- `ShareTextAction` → `share_text`
- `ShellScriptAction` → `shell_script`
- `ShowVolumePopupAction` → `show_volume_popup`
- `SilentModeVibrateOffAction` → `ringer_mode`
- `SpeakerPhoneAction` → `set_speakerphone`
- `SpeakTextAction` → `speak`
- `StopWatchAction` → `stopwatch`
- `SummariseMacrosAction` → `ai_text`
- `SummariseTextAction` → `ai_text`
- `SyncAccountAction` → `sync_account`
- `SystemSettingAction` → `system_setting`
- `TakePictureAction` → `take_photo`
- `TakeScreenshotAction` → `take_screenshot`
- `TerminateRunningAction` → `stop_macro`
- `TextManipulationAction` → `text_manipulate`
- `ToastAction` → `toast`
- `TouchScreenAction` → `ui_click|ui_gesture`
- `TranslateTextAction` → `ai_text`
- `UDPCommandAction` → `udp_command`
- `UIInteractionAction` → `ui_click|ui_input_text|ui_gesture`
- `UpdateClipboardAction` → `copy_clipboard`
- `UploadPhotoAction` → `http_upload`
- `USBTetheringAction` → `usb_tethering`
- `VibrateAction` → `vibrate`
- `VoiceInputAction` → `voice_input`
- `VoiceSearchAction` → `voice_search`
- `VolumeIncrementDecrementAction` → `volume_up_down`
- `WaitUntilTriggerAction` → `wait_until_trigger`
- `WhatsAppAction` → `whatsapp`
- `WifiSSIDScanAction` → `wifi_ssid_scan`
- `WriteToFileAction` → `write_file`

**待还原**：

`AndroidWearAction`、`CameraNotificationCircleAction`、`CheckImageOnScreenAction`、`ConfigureWidgetButtonAction`、`CreateChartAction`、`GotoAction`、`HeadsUpNotificationsAction`、`HttpServerResponseAction`、`JavaAction`、`MacroDroidDrawerAction`、`McpResponseAction`、`PebbleAction`、`PinUnlockAction`、`RefreshWidgetAction`、`RestoreNotificationsAction`、`SamsungRoutinesAction`、`TranscribeAudioAction`、`WearOsComplicationAction`、`WebHook2wayResponseAction`

## 约束

**已还原**：

- `AirplaneModeConstraint` → `state_airplane_mode`
- `AmbientDisplayStateConstraint` → `state_ambient_display`
- `AutoRotateConstraint` → `state_auto_rotate`
- `AutoSyncConstraint` → `state_auto_sync`
- `BatteryLevelConstraint` → `battery_level`
- `BatterySaverStateConstraint` → `state_battery_saver`
- `BatteryTemperatureConstraint` → `state_battery_temperature`
- `BluetoothConstraint` → `bluetooth_enabled`
- `BrightnessConstraint` → `state_brightness`
- `CameraInUseConstraint` → `state_camera_in_use`
- `DarkThemeConstraint` → `state_dark_theme`
- `DataOnOffConstraint` → `state_data`
- `DataUsedConstraint` → `state_data_used`
- `DayOfMonthConstraint` → `day_of_month`
- `DayOfWeekConstraint` → `day_of_week`
- `DeviceLockedConstraint` → `state_device_locked`
- `DeviceOrientationConstraint` → `state_orientation`
- `ExternalPowerConstraint` → `power_connected`
- `FaceUpDownConstraint` → `state_face`
- `FoldAngleConstraint` → `state_fold_angle`
- `GPSEnabledConstraint` → `state_gps`
- `HeadphonesConnectionConstraint` → `headphones_connected`
- `InCallConstraint` → `state_in_call`
- `IpAddressConstraint` → `ip_address`
- `IsRoamingConstraint` → `state_roaming`
- `LightLevelConstraint` → `state_light_level`
- `LocationModeConstraint` → `state_location_mode`
- `MacroEnabledConstraint` → `macro_enabled`
- `MacroRunningConstraint` → `macro_running`
- `MonthOfYearConstraint` → `month_of_year`
- `NFCStateConstraint` → `state_nfc`
- `PriorityModeConstraint` → `state_priority_mode`
- `ProximitySensorConstraint` → `state_proximity`
- `ScreenOnOffConstraint` → `screen_on`
- `SignalOnOffConstraint` → `state_signal`
- `SunsetSunriseConstraint` → `sun_position`
- `TimeOfDayConstraint` → `time_range`
- `TimeSinceBootConstraint` → `state_time_since_boot`
- `TorchConstraint` → `state_torch`
- `UsbDeviceConnectedConstraint` → `state_usb_device`
- `VolumeConstraint` → `state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm`
- `VolumeLevelConstraint` → `state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm`
- `VpnConstraint` → `state_vpn`
- `WifiConstraint` → `wifi_connected`
- `WifiHotSpotConstraint` → `state_hotspot`

**待还原**：

`AccessibilityServiceStateConstraint`、`ActionBlockInvocationMethodConstraint`、`ActiveApplicationConstraint`、`AppEnabledConstraint`、`ApplicationInstalledConstraint`、`CalendarConstraint`、`CameraCircleShowingConstraint`、`CategoryEnabledConstraint`、`CellTowerConstraint`、`ClipboardConstraint`、`CompareValueConstraint`、`CustomSceneConstraint`、`DrawerStateConstraint`、`EdgeLightShowingConstraint`、`FloatingButtonConstraint`、`FloatingTextConstraint`、`GeofenceConstraint`、`InvocationMethodConstraint`、`IsAdbHackedConstraint`、`IsRootedConstraint`、`KeyboardShowingConstraint`、`LastRunTimeConstraint`、`LauncherIsInForegroundConstraint`、`LogicConstraint`、`MacroDroidVariableConstraint`、`MicrophoneRecordingConstraint`、`ModeConstraint`、`MusicActiveConstraint`、`NotificationPresentConstraint`、`NotificationVolumeConstraint`、`PebbleConstraint`、`PhoneRingingConstraint`、`QuickTileStateConstraint`、`RoamingOnOffConstraint`、`SensorValueConstraint`、`ShizukuStateConstraint`、`SpeakerPhoneConstraint`、`SpeakingTextConstraint`、`StopWatchConstraint`、`SystemSettingConstraint`、`TriggerEnabledConstraint`、`TriggerThatInvokedConstraint`、`USBTetheringConstraint`、`WorkProfileConstraint`

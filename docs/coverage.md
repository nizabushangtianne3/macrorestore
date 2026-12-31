# 还原进度（覆盖矩阵）

由 `tools/coverage-matrix.ps1` 从反编译产物与本工程目录生成；`CoverageMatrixTest` 守着：标为已还原的类，其 typeId 必须真实存在于目录。更新于 2027-01-01。

| 类别 | MacroDroid 类型类 | 已还原 | 待还原 |
| --- | --- | --- | --- |
| 触发器 | 147 | 61 | 86 |
| 动作 | 236 | 108 | 128 |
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

- `ActionBlockAction` → `repeat_start`
- `ActionGroupAction` → `repeat_start`
- `ActionGroupEndAction` → `repeat_end`
- `AddCalendarEntryAction` → `add_calendar_event`
- `AmbientDisplayAction` → `set_ambient_display`
- `AnswerCallAction` → `answer_call`
- `BatterySaverAction` → `set_battery_saver`
- `BreakFromLoopAction` → `break_loop`
- `CameraFlashLightAction` → `flashlight`
- `CancelActiveMacroAction` → `stop_macro`
- `ClearCallLogAction` → `clear_call_log`
- `ClearLogAction` → `clear_log`
- `ClearVariablesAction` → `clear_variables`
- `ClipboardAction` → `copy_clipboard`
- `CloseApplicationAction` → `kill_background_app`
- `ConfigureAppNotificationsAction` → `open_app_notifications`
- `ConfirmNextAction` → `dialog_confirm`
- `ContinueLoopAction` → `continue_loop`
- `ControlMediaAction` → `control_media`
- `DarkThemeAction` → `set_dark_theme`
- `DayDreamAction` → `set_daydream`
- `DeleteMacroAction` → `delete_macro`
- `DeleteVariableAction` → `delete_variable`
- `DisableMacroAction` → `set_macro_enabled`
- `DisableMacroDroidAction` → `disable_macrodroid|enable_macrodroid`
- `ElseAction` → `else`
- `EmptyAction` → `wait`
- `EndIfAction` → `end_if`
- `EndLoopAction` → `repeat_end`
- `ExpandCollapseStatusBarAction` → `expand_status_bar|collapse_status_bar`
- `ExportLogAction` → `export_log`
- `FileOperationAction` → `file_operation`
- `FileOperationAllFilesAction` → `file_operation`
- `FileOperationV21Action` → `file_operation`
- `ForceMacroRunAction` → `run_macro`
- `ForceScreenRotationAction` → `force_rotation`
- `ForwardSMSAction` → `forward_sms`
- `GetContactsAction` → `get_contacts`
- `GetInstalledAppsAction` → `get_installed_apps`
- `HttpRequestAction` → `http_request`
- `IfConditionAction` → `if`
- `IfConfirmedThenAction` → `dialog_confirm`
- `KeepAwakeAction` → `keep_awake`
- `KillBackgroundAppAction` → `kill_background_app`
- `LaunchActivityAction` → `open_app_activity`
- `LaunchAppActivityAction` → `open_app`
- `LaunchHomeScreenAction` → `launch_home_screen`
- `LogAction` → `log_message`
- `LoopAction` → `repeat_start`
- `MakeCallAction` → `make_call`
- `MessageDialogAction` → `dialog_message`
- `NotificationAction` → `notification`
- `OpenCallLogAction` → `open_call_log`
- `OpenFileAction` → `open_file`
- `OpenLastPhotoAction` → `open_last_photo`
- `OpenWebPageAction` → `open_url`
- `OptionDialogAction` → `dialog_choice`
- `PauseAction` → `wait`
- `PlaySoundAction` → `play_tone`
- `PressBackAction` → `press_back`
- `ReadFileAction` → `read_file`
- `ReadScreenContentsAction` → `get_screen_text`
- `RecordMicrophoneAction` → `record_audio`
- `RejectCallAction` → `reject_call`
- `SayTimeAction` → `say_time`
- `ScreenOnAction` → `screen_on`
- `SecureSettingsAction` → `system_setting`
- `SelectionDialogAction` → `dialog_choice`
- `SendDataSMSAction` → `send_data_sms`
- `SendIntentAction` → `send_intent`
- `SendSMSAction` → `send_sms`
- `SeparatorAction` → `wait`
- `SetAirplaneModeAction` → `set_airplane_mode`
- `SetAlarmClockAction` → `set_alarm_clock`
- `SetAutoRotateAction` → `set_auto_rotate`
- `SetAutoSyncAction` → `set_auto_sync`
- `SetBluetoothAction` → `set_bluetooth`
- `SetBrightnessAction` → `set_brightness`
- `SetGPSAction` → `set_gps`
- `SetKeyboardAction` → `keyboard_picker`
- `SetLanguageAction` → `set_language`
- `SetLocationModeAction` → `set_location_mode`
- `SetNotificationSoundAction` → `set_ringtone`
- `SetPriorityMode` → `set_priority_mode`
- `SetRingtoneAction` → `set_ringtone`
- `SetScreenTimeoutAction` → `set_screen_timeout`
- `SetVariableAction` → `set_variable`
- `SetVibrateAction` → `set_vibrate_when_ringing`
- `SetVolumeAction` → `media_volume`
- `SetWallpaperAction` → `set_wallpaper`
- `SetWifiAction` → `set_wifi_enabled`
- `ShareTextAction` → `share_text`
- `SilentModeVibrateOffAction` → `ringer_mode`
- `SpeakerPhoneAction` → `set_speakerphone`
- `SpeakTextAction` → `speak`
- `SyncAccountAction` → `sync_account`
- `SystemSettingAction` → `system_setting`
- `TakePictureAction` → `take_photo`
- `TerminateRunningAction` → `stop_macro`
- `ToastAction` → `toast`
- `TouchScreenAction` → `ui_click|ui_gesture`
- `UDPCommandAction` → `udp_command`
- `UIInteractionAction` → `ui_click|ui_input_text|ui_gesture`
- `UpdateClipboardAction` → `copy_clipboard`
- `VibrateAction` → `vibrate`
- `VolumeIncrementDecrementAction` → `volume_up_down`
- `WifiSSIDScanAction` → `wifi_ssid_scan`
- `WriteToFileAction` → `write_file`

**待还原**：

`AccessibilityServiceAction`、`AiLlmQueryAction`、`AllowLEDNotificationLightAction`、`AndroidShortcutsAction`、`AndroidWearAction`、`AnimationOverlayAction`、`ArrayManipulationAction`、`AuthenticateUserAction`、`BlockTouchesAction`、`BluetoothTetheringAction`、`BubbleNotificationAction`、`CameraNotificationCircleAction`、`CaptureNextClickXYAction`、`CarModeAction`、`ChangeKeyboardAction`、`CheckImageOnScreenAction`、`CheckPixelColorAction`、`CheckTextInScreenshotAction`、`CheckTextOnScreenAction`、`ClearAppDataAction`、`ClearDialogAction`、`ClearDictionaryArrayEntryAction`、`ClearNotificationsAction`、`ConditionAction`、`ConfigureWidgetButtonAction`、`ConnectivityCheckAction`、`ContactViaAppAction`、`CreateChartAction`、`CustomSceneAction`、`DeleteSMSAction`、`DemoModeAction`、`DimScreenAction`、`DisableAppAction`、`DisableCameraAction`、`DisableCategoryAction`、`DisableTriggerAction`、`DisplayDensityAction`、`EdgeLightingAction`、`ElseIfConditionAction`、`ElseIfConfirmedThenAction`、`ElseParentAction`、`EncryptDecryptTextAction`、`EndParentAction`、`ExitActionBlockAction`、`ExportMacrosAction`、`FileSelectionAction`、`FloatingButtonConfigureAction`、`FloatingTextAction`、`FontScaleAction`、`ForceLocationUpdateAction`、`GenerateQRCodeAction`、`GetCalendarEventsAction`、`GetDataUsedAction`、`GetLightLevelAction`、`GetNotificationsAction`、`GetTextByViewIdAction`、`GotoAction`、`HeadsUpNotificationsAction`、`HideSceneAction`、`HttpServerResponseAction`、`ImageDescriptionAction`、`ImmersiveModeAction`、`ImportMacrosAction`、`InputKeyEventAction`、`InvertColoursAction`、`IterateDictionaryAction`、`JavaAction`、`JavaScriptAction`、`JsonOutputAction`、`JsonParseAction`、`LaunchAndPressAction`、`LaunchShortcutAction`、`LocalePluginAction`、`MacroDroidDrawerAction`、`MacroDroidNotificationTextAction`、`MacroDroidSettingAction`、`McpResponseAction`、`MuteMicrophoneAction`、`MutexAction`、`MutexEndAction`、`NotificationInteractionAction`、`NotificationReplyAction`、`OCRAction`、`OpenMacroDroidLogAction`、`OverlayDialogAction`、`ParentAction`、`PebbleAction`、`PinUnlockAction`、`ProofreadingAction`、`ReadQRCodeAction`、`ReadScreenshotContentsAction`、`ReadSoundLevelAction`、`RebootAction`、`RecordVideoAction`、`RefreshWidgetAction`、`RestoreNotificationsAction`、`RewriteTextAction`、`SamsungRoutinesAction`、`SendEmailAction`、`SensorReadAction`、`SetDataAction`、`SetDigitalAssistantAction`、`SetHotspotAction`、`SetKeyguardAction`、`SetLocationUpdateRateAction`、`SetMacroDroidIconAction`、`SetModeAction`、`SetNFCAction`、`SetNotificationBarIconAction`、`SetQuickSettingsStateAction`、`ShareLocationAction`、`ShellScriptAction`、`ShowVolumePopupAction`、`StopWatchAction`、`SummariseMacrosAction`、`SummariseTextAction`、`TakeScreenshotAction`、`TextManipulationAction`、`TranscribeAudioAction`、`TranslateTextAction`、`UploadPhotoAction`、`USBTetheringAction`、`VoiceInputAction`、`VoiceSearchAction`、`WaitUntilTriggerAction`、`WearOsComplicationAction`、`WebHook2wayResponseAction`、`WhatsAppAction`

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

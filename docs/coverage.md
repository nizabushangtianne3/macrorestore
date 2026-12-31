# 还原进度（覆盖矩阵）

由 `tools/coverage-matrix.ps1` 从反编译产物与本工程目录生成；`CoverageMatrixTest` 守着：标为已还原的类，其 typeId 必须真实存在于目录。更新于 2026-12-31。

| 类别 | MacroDroid 类型类 | 已还原 | 待还原 |
| --- | --- | --- | --- |
| 触发器 | 147 | 59 | 88 |
| 动作 | 268 | 50 | 218 |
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
- `IpAddressChangeTrigger` → `ip_address_changed`
- `LightSensorTrigger` → `state_light_level`
- `MacroDroidInitialisedTrigger` → `boot_completed`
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

`AccessibilityServiceStateTrigger`、`ActivityRecognitionTrigger`、`AndroidWearTrigger`、`AppActivityLaunchedTrigger`、`AppEnabledTrigger`、`ApplicationInstalledRemovedTrigger`、`AssistantActivatedTrigger`、`BluetoothBeaconTrigger`、`CalendarTrigger`、`CallActiveTrigger`、`CellTowerTrigger`、`ClipboardChangeTrigger`、`CustomSceneTrigger`、`DataSMSReceivedTrigger`、`DeviceUnlockedTrigger`、`DialNumberTrigger`、`DrawerOpenCloseTrigger`、`EmailReceivedTrigger`、`FailedLoginTrigger`、`FileChangedTrigger`、`FileOpenedTrigger`、`FingerprintGestureTrigger`、`FloatingTextClickedTrigger`、`FloatingTextShownHiddenTrigger`、`GeofenceTrigger`、`GoogleAssistantTrigger`、`HomeButtonLongPressTrigger`、`HttpServerTrigger`、`IntentReceivedTrigger`、`InvokedByAnimationOverlayTrigger`、`InvokedByDrawerTrigger`、`InvokedByFloatingTextLongClickTrigger`、`InvokedByFloatingTextTrigger`、`InvokedByNotificationTrigger`、`InvokedByOptionDialogTrigger`、`InvokedByOverlayBarTrigger`、`InvokedByPowerMenuTrigger`、`InvokedByRunMacroTrigger`、`InvokedBySceneTrigger`、`InvokedByTestActionsTrigger`、`InvokedByTestMacroTrigger`、`KeyboardOpenCloseTrigger`、`LinkOpenedTrigger`、`LocalePluginTrigger`、`LocationTrigger`、`LogcatTrigger`、`MacroDroidEnabledTrigger`、`MacroDroidIconLongPressShortcutTrigger`、`McpTrigger`、`MediaButtonPressedTrigger`、`MediaButtonV2Trigger`、`MediaTrackChangedTrigger`、`MicrophoneRecordingTrigger`、`ModeEnterExitTrigger`、`MusicPlayingTrigger`、`NFCTrigger`、`NotificationButtonTrigger`、`PebbleTrigger`、`PhotoTakenTrigger`、`PowerButtonLongPressTrigger`、`PowerButtonToggleTrigger`、`QuickSettingsTileTrigger`、`RecentAppsTrigger`、`ScreenContentTrigger`、`ScreenshotContentTrigger`、`SensorTrigger`、`ShakeDeviceTrigger`、`ShareFileTrigger`、`ShareTextTrigger`、`ShizukuStoppedTrigger`、`SimChangeTrigger`、`SMSSentTrigger`、`SpotifyTrigger`、`StopwatchTrigger`、`SwipeTrigger`、`SystemLogTrigger`、`SystemSettingTrigger`、`ToastTrigger`、`UIClickTrigger`、`USBTetheringTrigger`、`VariableTrigger`、`VolumeButtonTrigger`、`VolumeLongPressTrigger`、`WearOSComplicationClickTrigger`、`WeatherTrigger`、`WebHook2wayTrigger`、`WebHookTrigger`、`WorkProfileTrigger`

## 动作

**已还原**：

- `ActionBlockAction` → `repeat_start`
- `ActionGroupAction` → `repeat_start`
- `ActionGroupEndAction` → `repeat_end`
- `AmbientDisplayAction` → `set_ambient_display`
- `BatterySaverAction` → `set_battery_saver`
- `CameraFlashLightAction` → `flashlight`
- `CancelActiveMacroAction` → `stop_macro`
- `ClipboardAction` → `copy_clipboard`
- `DarkThemeAction` → `set_dark_theme`
- `DayDreamAction` → `set_daydream`
- `ElseAction` → `else`
- `EmptyAction` → `wait`
- `EndIfAction` → `end_if`
- `EndLoopAction` → `repeat_end`
- `ExpandCollapseStatusBarAction` → `expand_status_bar|collapse_status_bar`
- `ForceScreenRotationAction` → `force_rotation`
- `IfConditionAction` → `if`
- `KeepAwakeAction` → `keep_awake`
- `LaunchAppActivityAction` → `open_app`
- `LoopAction` → `repeat_start`
- `NotificationAction` → `notification`
- `OpenWebPageAction` → `open_url`
- `PauseAction` → `wait`
- `PlaySoundAction` → `play_tone`
- `ScreenOnAction` → `screen_on`
- `SendSMSAction` → `send_sms`
- `SeparatorAction` → `wait`
- `SetAirplaneModeAction` → `set_airplane_mode`
- `SetAutoRotateAction` → `set_auto_rotate`
- `SetAutoSyncAction` → `set_auto_sync`
- `SetBluetoothAction` → `set_bluetooth`
- `SetBrightnessAction` → `set_brightness`
- `SetGPSAction` → `set_gps`
- `SetKeyboardAction` → `keyboard_picker`
- `SetLanguageAction` → `set_language`
- `SetLocationModeAction` → `set_location_mode`
- `SetPriorityMode` → `set_priority_mode`
- `SetScreenTimeoutAction` → `set_screen_timeout`
- `SetVariableAction` → `set_variable`
- `SetVibrateAction` → `set_vibrate_when_ringing`
- `SetVolumeAction` → `media_volume`
- `SetWifiAction` → `set_wifi_enabled`
- `SilentModeVibrateOffAction` → `ringer_mode`
- `SpeakerPhoneAction` → `set_speakerphone`
- `SpeakTextAction` → `speak`
- `TerminateRunningAction` → `stop_macro`
- `ToastAction` → `toast`
- `UpdateClipboardAction` → `copy_clipboard`
- `VibrateAction` → `vibrate`
- `VolumeIncrementDecrementAction` → `volume_up_down`

**待还原**：

`a`、`a0`、`AccessibilityServiceAction`、`AddCalendarEntryAction`、`AiLlmQueryAction`、`AllowLEDNotificationLightAction`、`AndroidShortcutsAction`、`AndroidWearAction`、`AnimationOverlayAction`、`AnswerCallAction`、`ArrayManipulationAction`、`AuthenticateUserAction`、`b`、`b0`、`BlockTouchesAction`、`BluetoothTetheringAction`、`BreakFromLoopAction`、`BubbleNotificationAction`、`c`、`c0`、`CameraNotificationCircleAction`、`CaptureNextClickXYAction`、`CarModeAction`、`ChangeKeyboardAction`、`CheckImageOnScreenAction`、`CheckPixelColorAction`、`CheckTextInScreenshotAction`、`CheckTextOnScreenAction`、`ClearAppDataAction`、`ClearCallLogAction`、`ClearDialogAction`、`ClearDictionaryArrayEntryAction`、`ClearLogAction`、`ClearNotificationsAction`、`ClearVariablesAction`、`CloseApplicationAction`、`ConditionAction`、`ConfigureAppNotificationsAction`、`ConfigureWidgetButtonAction`、`ConfirmNextAction`、`ConnectivityCheckAction`、`ContactViaAppAction`、`ContinueLoopAction`、`ControlMediaAction`、`CreateChartAction`、`CustomSceneAction`、`d`、`d0`、`DeleteMacroAction`、`DeleteSMSAction`、`DeleteVariableAction`、`DemoModeAction`、`DimScreenAction`、`DisableAppAction`、`DisableCameraAction`、`DisableCategoryAction`、`DisableMacroAction`、`DisableMacroDroidAction`、`DisableTriggerAction`、`DisplayDensityAction`、`e`、`e0`、`EdgeLightingAction`、`ElseIfConditionAction`、`ElseIfConfirmedThenAction`、`ElseParentAction`、`EncryptDecryptTextAction`、`EndParentAction`、`ExitActionBlockAction`、`ExportLogAction`、`ExportMacrosAction`、`f`、`f0`、`FileOperationAction`、`FileOperationAllFilesAction`、`FileOperationV21Action`、`FileSelectionAction`、`FloatingButtonConfigureAction`、`FloatingTextAction`、`FontScaleAction`、`ForceLocationUpdateAction`、`ForceMacroRunAction`、`ForwardSMSAction`、`g`、`g0`、`GenerateQRCodeAction`、`GetCalendarEventsAction`、`GetContactsAction`、`GetDataUsedAction`、`GetInstalledAppsAction`、`GetLightLevelAction`、`GetNotificationsAction`、`GetTextByViewIdAction`、`GotoAction`、`h0`、`HeadsUpNotificationsAction`、`HideSceneAction`、`HttpRequestAction`、`HttpServerResponseAction`、`i`、`i0`、`IfConfirmedThenAction`、`ImageDescriptionAction`、`ImmersiveModeAction`、`ImportMacrosAction`、`InputKeyEventAction`、`InvertColoursAction`、`IterateDictionaryAction`、`JavaAction`、`JavaScriptAction`、`JsonOutputAction`、`JsonParseAction`、`k`、`KillBackgroundAppAction`、`LaunchActivityAction`、`LaunchAndPressAction`、`LaunchHomeScreenAction`、`LaunchShortcutAction`、`LocalePluginAction`、`LogAction`、`m`、`MacroDroidDrawerAction`、`MacroDroidNotificationTextAction`、`MacroDroidSettingAction`、`MakeCallAction`、`McpResponseAction`、`MessageDialogAction`、`MuteMicrophoneAction`、`MutexAction`、`MutexEndAction`、`n`、`NotificationInteractionAction`、`NotificationReplyAction`、`o`、`OCRAction`、`OpenCallLogAction`、`OpenFileAction`、`OpenLastPhotoAction`、`OpenMacroDroidLogAction`、`OptionDialogAction`、`OverlayDialogAction`、`p`、`ParentAction`、`PebbleAction`、`PinUnlockAction`、`PressBackAction`、`ProofreadingAction`、`q`、`r`、`ReadFileAction`、`ReadQRCodeAction`、`ReadScreenContentsAction`、`ReadScreenshotContentsAction`、`ReadSoundLevelAction`、`RebootAction`、`RecordMicrophoneAction`、`RecordVideoAction`、`RefreshWidgetAction`、`RejectCallAction`、`RestoreNotificationsAction`、`RewriteTextAction`、`s`、`SamsungRoutinesAction`、`SayTimeAction`、`SecureSettingsAction`、`SelectionDialogAction`、`SendDataSMSAction`、`SendEmailAction`、`SendIntentAction`、`SensorReadAction`、`SetAlarmClockAction`、`SetDataAction`、`SetDigitalAssistantAction`、`SetHotspotAction`、`SetKeyguardAction`、`SetLocationUpdateRateAction`、`SetMacroDroidIconAction`、`SetModeAction`、`SetNFCAction`、`SetNotificationBarIconAction`、`SetNotificationSoundAction`、`SetQuickSettingsStateAction`、`SetRingtoneAction`、`SetWallpaperAction`、`ShareLocationAction`、`ShareTextAction`、`ShellScriptAction`、`ShowVolumePopupAction`、`StopWatchAction`、`SummariseMacrosAction`、`SummariseTextAction`、`SyncAccountAction`、`SystemSettingAction`、`t`、`TakePictureAction`、`TakeScreenshotAction`、`TextManipulationAction`、`TouchScreenAction`、`TranscribeAudioAction`、`TranslateTextAction`、`u`、`UDPCommandAction`、`UIInteractionAction`、`UploadPhotoAction`、`USBTetheringAction`、`v`、`VoiceInputAction`、`VoiceSearchAction`、`w`、`WaitUntilTriggerAction`、`WearOsComplicationAction`、`WebHook2wayResponseAction`、`WhatsAppAction`、`WifiSSIDScanAction`、`WriteToFileAction`、`x`、`y`、`z`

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

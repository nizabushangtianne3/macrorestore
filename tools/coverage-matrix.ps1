$ErrorActionPreference = 'Stop'
$java = 'D:\Codex\work\macrodroid-decompile-20261231\jadx-fresh\project\app\src\main\java\com\arlosoft\macrodroid'
$out = 'C:\Users\nizabushangtianne\Desktop\java项目\MacroRestore\docs\coverage.json'
# 已还原的类 → 本工程 typeId（按批次维护这里）
$done = @{
  trigger = @{
    AirplaneModeTrigger='airplane_mode_on|airplane_mode_off'; BatteryLevelTrigger='battery_level'; BluetoothTrigger='bluetooth_on|bluetooth_off|bluetooth_device_connected'; BootTrigger='boot_completed'
    ExternalPowerTrigger='power_connected|power_disconnected'; HeadphonesTrigger='headphones_plugged|headphones_unplugged'; IncomingCallTrigger='call_incoming'; IncomingSMSTrigger='sms_received'
    OutgoingCallTrigger='call_outgoing'; CallEndedTrigger='call_ended'; CallMissedTrigger='call_missed'; NotificationTrigger='notification_posted'; RegularIntervalTrigger='timer'; DayTimeTrigger='day_time'
    ScreenOnOffTrigger='screen_on|screen_off'; WifiConnectionTrigger='wifi_connected|wifi_disconnected'; WifiSSIDTrigger='wifi_connected'; ApplicationLaunchedTrigger='app_opened'
    ManualTrigger='manual'; FloatingButtonTrigger='manual'; WidgetPressedTrigger='manual'; ShortcutTrigger='shortcut_pressed'; InvokedByQuickRunTrigger='manual'
    MacroDroidInitialisedTrigger='app_started'; TimerTrigger='day_time'; EmptyTrigger='manual'
    AutoRotateChangeTrigger='state_auto_rotate'; AutoSyncChangeTrigger='state_auto_sync'; BatterySaverTrigger='state_battery_saver'; BatteryTemperatureTrigger='state_battery_temperature'
    DarkThemeTrigger='state_dark_theme'; DataOnOffTrigger='state_data'; DayDreamTrigger='state_daydream'; DockTrigger='state_dock'; GPSEnabledTrigger='state_gps'; HotspotTrigger='state_hotspot'
    IpAddressChangeTrigger='ip_address_changed'; NFCStateTrigger='state_nfc'; PriorityModeTrigger='state_priority_mode'; LightSensorTrigger='state_light_level'; SignalOnOffTrigger='state_signal'
    SilentModeTrigger='state_ringer_mode'; SystemTimeTrigger='system_time_changed'; NetworkRoamingChangedTrigger='state_roaming'; NetworkTransportChangeTrigger='state_network_transport'
    CellConnectionTypeChangeTrigger='state_cell_type'; VpnTrigger='state_vpn'; CameraFlashlightTrigger='state_torch'; CameraInUseTrigger='state_camera_in_use'; ProximityTrigger='state_proximity'
    OrientationTrigger='state_orientation'; FlipDeviceTrigger='state_face'; FoldAngleTrigger='state_fold_angle'; SunriseSunsetTrigger='sunrise_sunset'; SleepTrigger='device_idle'
    MacroFinishedTrigger='macro_finished'; MacroEnabledTrigger='macro_enabled'; DataUsedTrigger='state_data_used'; UsbDeviceConnectionTrigger='state_usb_device'; DayTrigger='day_of_month|day_of_week'
    MacroDroidEnabledTrigger='engine_enabled'; InvokedByRunMacroTrigger='invoked_by_macro'
    # 第六批：监听器补齐后的触发器。MacroDroidIconLongPressShortcutTrigger 对应静态快捷方式；NotificationButtonTrigger/InvokedBy* 统一为 invoked_by（按来源区分）。
    AccessibilityServiceStateTrigger='accessibility_enabled|accessibility_disabled'; AppEnabledTrigger='app_enabled_changed'; ApplicationInstalledRemovedTrigger='app_installed|app_removed'; CallActiveTrigger='call_active'
    DeviceUnlockedTrigger='device_unlocked'; DialNumberTrigger='dial_number'; KeyboardOpenCloseTrigger='keyboard_open|keyboard_close'; NFCTrigger='nfc_tag'; PhotoTakenTrigger='photo_taken'
    QuickSettingsTileTrigger='quick_tile'; ScreenContentTrigger='screen_content'; ShakeDeviceTrigger='sensor_shake'; SensorTrigger='sensor_threshold'; ShareFileTrigger='share_received'; ShareTextTrigger='share_received'
    SMSSentTrigger='sms_sent'; SystemSettingTrigger='system_setting_changed'; ToastTrigger='toast_posted'; UIClickTrigger='ui_click'; USBTetheringTrigger='usb_tethering_on|usb_tethering_off'
    VolumeButtonTrigger='key_pressed'; VolumeLongPressTrigger='key_pressed'; MediaButtonPressedTrigger='key_pressed'; MediaButtonV2Trigger='key_pressed'; PowerButtonToggleTrigger='power_button_presses'
    WebHookTrigger='webhook_received'; WebHook2wayTrigger='webhook_received'; HttpServerTrigger='webhook_received'; McpTrigger='mcp_tool'; WeatherTrigger='weather'; GeofenceTrigger='location'; LocationTrigger='location'
    CellTowerTrigger='cell_tower'; ClipboardChangeTrigger='clipboard_changed'; FileChangedTrigger='file_changed'; CalendarTrigger='calendar_event'; IntentReceivedTrigger='intent_received'; LocalePluginTrigger='locale_plugin'
    ModeEnterExitTrigger='mode_change'; MicrophoneRecordingTrigger='microphone_recording|microphone_idle'; MusicPlayingTrigger='music_playing|music_stopped'; MediaTrackChangedTrigger='media_track_changed'; SpotifyTrigger='media_track_changed'
    VariableTrigger='variable_changed'; SimChangeTrigger='sim_changed'; CustomSceneTrigger='overlay_shown'; FloatingTextShownHiddenTrigger='overlay_shown'; AppActivityLaunchedTrigger='app_activity_launched'
    DataSMSReceivedTrigger='data_sms_received'; NotificationButtonTrigger='invoked_by'; MacroDroidIconLongPressShortcutTrigger='shortcut_pressed'; InvokedBySceneTrigger='invoked_by'; InvokedByOverlayBarTrigger='invoked_by'
    InvokedByFloatingTextTrigger='invoked_by'; InvokedByFloatingTextLongClickTrigger='invoked_by'; InvokedByOptionDialogTrigger='invoked_by'; InvokedByNotificationTrigger='invoked_by'; InvokedByAnimationOverlayTrigger='invoked_by'
    InvokedByTestMacroTrigger='invoked_by'; InvokedByTestActionsTrigger='invoked_by'; FloatingTextClickedTrigger='invoked_by'
    # 第七批：秒表、蓝牙信标、邮件（按常见邮件应用通知）、最近任务、抽屉、logcat（需 ADB 授 READ_LOGS）、活动识别（Play 服务）
    StopwatchTrigger='stopwatch'; BluetoothBeaconTrigger='bluetooth_beacon'; EmailReceivedTrigger='email_received'; RecentAppsTrigger='recent_apps'; DrawerOpenCloseTrigger='drawer_open|drawer_close'
    InvokedByDrawerTrigger='invoked_by'; LogcatTrigger='logcat_line'; SystemLogTrigger='system_log'; ActivityRecognitionTrigger='user_activity'
    # 第八批：设备管理器解锁失败、电源菜单/助手/滑动（无障碍推断）、截图内容（系统 UI 通知 + 截屏 OCR）、Wear/Pebble 手机侧、Shizuku、工作资料、链接/文件打开（VIEW 入口）
    FailedLoginTrigger='failed_login'; PowerButtonLongPressTrigger='power_menu'; AssistantActivatedTrigger='assistant_activated'; GoogleAssistantTrigger='assistant_activated'; HomeButtonLongPressTrigger='assistant_activated'
    SwipeTrigger='swipe'; ScreenshotContentTrigger='screenshot_taken'; AndroidWearTrigger='wear_message'; WearOsComplicationClickTrigger='wear_data'; PebbleTrigger='pebble_message'
    ShizukuStoppedTrigger='shizuku_started|shizuku_stopped'; WorkProfileTrigger='work_profile_on|work_profile_off'; LinkOpenedTrigger='link_opened'; FileOpenedTrigger='file_opened'; InvokedByPowerMenuTrigger='invoked_by'
    # 第九批：指纹手势走无障碍服务的 FingerprintGestureController（API 26+ 公开接口）
    FingerprintGestureTrigger='fingerprint_gesture'
  }
  action = @{
    ToastAction='toast'; NotificationAction='notification'; VibrateAction='vibrate'; SetVariableAction='set_variable'; IfConditionAction='if'; ElseAction='else'; EndIfAction='end_if'
    LoopAction='repeat_start'; EndLoopAction='repeat_end'; PauseAction='wait'; TerminateRunningAction='stop_macro'; CancelActiveMacroAction='cancel_active_macro'; SetWifiAction='set_wifi_enabled'; SetBluetoothAction='set_bluetooth'
    SetAirplaneModeAction='set_airplane_mode'; SetBrightnessAction='set_brightness'; ScreenOnAction='screen_on'; CameraFlashLightAction='flashlight'; SilentModeVibrateOffAction='ringer_mode'
    ClipboardAction='copy_clipboard'; UpdateClipboardAction='copy_clipboard'; LaunchAppActivityAction='open_app'; OpenWebPageAction='open_url'; SendSMSAction='send_sms'; SpeakTextAction='speak'
    SetVolumeAction='media_volume'; PlaySoundAction='play_tone'; EmptyAction='wait'; ActionBlockAction='run_macro'
    SetAutoRotateAction='set_auto_rotate'; SetAutoSyncAction='set_auto_sync'; SetGPSAction='set_gps'; SetLocationModeAction='set_location_mode'; SetScreenTimeoutAction='set_screen_timeout'
    SetPriorityMode='set_priority_mode'; SetVibrateAction='set_vibrate_when_ringing'; VolumeIncrementDecrementAction='volume_up_down'; SpeakerPhoneAction='set_speakerphone'; DarkThemeAction='set_dark_theme'
    BatterySaverAction='set_battery_saver'; AmbientDisplayAction='set_ambient_display'; DayDreamAction='set_daydream'; KeepAwakeAction='keep_awake'; ForceScreenRotationAction='force_rotation'
    SetLanguageAction='set_language'; SetKeyboardAction='keyboard_picker'; ExpandCollapseStatusBarAction='expand_status_bar|collapse_status_bar'
    # 第三批：宏控制/对话框/文件/网络/媒体/系统/界面自动化。ConfirmNextAction、IfConfirmedThenAction 的「否则」分支结构未单独还原，按确认对话框计。
    ForceMacroRunAction='run_macro'; DisableMacroAction='set_macro_enabled'; DeleteMacroAction='delete_macro'; DisableMacroDroidAction='disable_macrodroid|enable_macrodroid'
    ClearVariablesAction='clear_variables'; DeleteVariableAction='delete_variable'; LogAction='log_message'; ClearLogAction='clear_log'; ExportLogAction='export_log'
    BreakFromLoopAction='break_loop'; ContinueLoopAction='continue_loop'; MessageDialogAction='dialog_message'; OptionDialogAction='dialog_choice'; SelectionDialogAction='dialog_choice'
    ConfirmNextAction='dialog_confirm'; IfConfirmedThenAction='dialog_confirm'; ReadFileAction='read_file'; WriteToFileAction='write_file'; FileOperationAction='file_operation'
    FileOperationAllFilesAction='file_operation'; FileOperationV21Action='file_operation'; OpenFileAction='open_file'; ShareTextAction='share_text'; HttpRequestAction='http_request'; UDPCommandAction='udp_command'
    TakePictureAction='take_photo'; RecordMicrophoneAction='record_audio'; ControlMediaAction='control_media'; SayTimeAction='say_time'; SetAlarmClockAction='set_alarm_clock'
    MakeCallAction='make_call'; AnswerCallAction='answer_call'; RejectCallAction='reject_call'; ForwardSMSAction='forward_sms'; SendDataSMSAction='send_data_sms'; GetContactsAction='get_contacts'
    AddCalendarEntryAction='add_calendar_event'; ClearCallLogAction='clear_call_log'; OpenCallLogAction='open_call_log'; OpenLastPhotoAction='open_last_photo'; LaunchHomeScreenAction='launch_home_screen'
    PressBackAction='press_back'; ConfigureAppNotificationsAction='open_app_notifications'; GetInstalledAppsAction='get_installed_apps'; KillBackgroundAppAction='kill_background_app'; CloseApplicationAction='kill_background_app'
    LaunchActivityAction='open_app_activity'; SendIntentAction='send_intent'; SetRingtoneAction='set_ringtone'; SetNotificationSoundAction='set_ringtone'; SetWallpaperAction='set_wallpaper'
    SecureSettingsAction='system_setting'; SystemSettingAction='system_setting'; SyncAccountAction='sync_account'; WifiSSIDScanAction='wifi_ssid_scan'
    UIInteractionAction='ui_click|ui_input_text|ui_gesture'; TouchScreenAction='ui_click|ui_gesture'; ReadScreenContentsAction='get_screen_text'
    # 第四批：流程控制其余、数据/文本、需要特殊权限的设备动作、通知交互与分享类。ForceLocationUpdateAction 只取定位、不分享；IterateDictionaryAction 用 for_each 循环覆盖。
    ConditionAction='if'; ElseIfConditionAction='else_if'; ElseParentAction='else'; EndParentAction='end_if'; ParentAction='if'; ElseIfConfirmedThenAction='else_if|dialog_confirm'; ExitActionBlockAction='stop_macro'
    WaitUntilTriggerAction='wait_until_trigger'; MutexAction='mutex'; MutexEndAction='mutex_end'; StopWatchAction='stopwatch'; DisableCategoryAction='set_category_enabled'; DisableTriggerAction='set_trigger_enabled'
    ExportMacrosAction='export_macros'; ImportMacrosAction='import_macros'; OpenMacroDroidLogAction='open_log'; LaunchAndPressAction='launch_and_press'
    TextManipulationAction='text_manipulate'; EncryptDecryptTextAction='encrypt_text'; JsonParseAction='json_parse'; JsonOutputAction='json_build'; ArrayManipulationAction='array_manipulate'
    ClearDictionaryArrayEntryAction='dictionary_manipulate'; IterateDictionaryAction='repeat_start'; GetTextByViewIdAction='get_text_by_id'; CheckTextOnScreenAction='screen_contains_text'
    SensorReadAction='sensor_read'; GetLightLevelAction='sensor_read'; ReadSoundLevelAction='sensor_read'; GetCalendarEventsAction='get_calendar_events'; GetDataUsedAction='get_data_used'; GetNotificationsAction='get_notifications'
    ConnectivityCheckAction='connectivity_wait'; ForceLocationUpdateAction='get_location'; UploadPhotoAction='http_upload'
    DisplayDensityAction='set_display_density'; FontScaleAction='set_font_scale'; InvertColoursAction='set_invert_colors'; ImmersiveModeAction='set_immersive_mode'; DemoModeAction='set_demo_mode'
    ChangeKeyboardAction='set_keyboard'; ShowVolumePopupAction='show_volume_popup'; MuteMicrophoneAction='mute_mic'; SetQuickSettingsStateAction='quick_settings_toggle'; SetHotspotAction='toggle_hotspot'
    SetNFCAction='toggle_nfc'; SetDataAction='set_mobile_data'; USBTetheringAction='usb_tethering'; BluetoothTetheringAction='bluetooth_tethering'; AccessibilityServiceAction='accessibility_service_toggle'
    CarModeAction='car_mode'; ClearAppDataAction='clear_app_data'; DisableAppAction='disable_app'; DisableCameraAction='disable_camera'; RebootAction='reboot'; DeleteSMSAction='delete_sms'; SetKeyguardAction='screen_off'
    NotificationReplyAction='notification_reply'; NotificationInteractionAction='notification_action'; ClearNotificationsAction='clear_notifications'; SendEmailAction='send_email'; ContactViaAppAction='contact_via_app'; WhatsAppAction='whatsapp'
    # 第五批：悬浮层、截图/录屏/像素/二维码/OCR、语音、AI 文本（OpenAI 兼容接口）、生物识别、按键、数字助手、图标切换、应用设置、分享位置、定位间隔、呼吸灯、选文件、快捷方式、JS/Shell/Locale 插件。
    CustomSceneAction='overlay_scene'; HideSceneAction='overlay_scene'; FloatingTextAction='overlay_floating_text'; BubbleNotificationAction='overlay_bubble'; OverlayDialogAction='overlay_dialog'; ClearDialogAction='overlay_clear_dialog'
    DimScreenAction='overlay_dim'; BlockTouchesAction='overlay_block_touches'; FloatingButtonConfigureAction='overlay_floating_button'; EdgeLightingAction='overlay_edge_lighting'; AnimationOverlayAction='overlay_animation'; CaptureNextClickXYAction='capture_next_click_xy'
    TakeScreenshotAction='take_screenshot'; RecordVideoAction='record_video'; CheckPixelColorAction='check_pixel_color'; ReadScreenshotContentsAction='ocr'; OCRAction='ocr'; CheckTextInScreenshotAction='ocr'; ReadQRCodeAction='read_qr_code'; GenerateQRCodeAction='generate_qr_code'
    VoiceInputAction='voice_input'; VoiceSearchAction='voice_search'
    RewriteTextAction='ai_text'; ProofreadingAction='ai_text'; TranslateTextAction='ai_text'; SummariseTextAction='ai_text'; ImageDescriptionAction='ai_text'; AiLlmQueryAction='ai_text'; SummariseMacrosAction='ai_text'
    AuthenticateUserAction='authenticate_user'; InputKeyEventAction='input_key_event'; SetDigitalAssistantAction='set_digital_assistant'; SetMacroDroidIconAction='set_app_icon'; SetNotificationBarIconAction='set_status_bar_icon'
    MacroDroidSettingAction='set_app_setting'; MacroDroidNotificationTextAction='set_app_setting'; ShareLocationAction='share_location'; SetLocationUpdateRateAction='set_location_update_rate'; AllowLEDNotificationLightAction='allow_led_light'
    FileSelectionAction='file_selection'; LaunchShortcutAction='launch_shortcut'; AndroidShortcutsAction='launch_shortcut'; JavaScriptAction='javascript'; ShellScriptAction='shell_script'; LocalePluginAction='locale_plugin'; SetModeAction='set_mode'
    HttpServerResponseAction='http_server_response'; WebHook2wayResponseAction='http_server_response'; McpResponseAction='http_server_response'
    # 第七批
    GotoAction='goto_label|label'; CheckImageOnScreenAction='check_image_on_screen'; ConfigureWidgetButtonAction='refresh_widget'; RefreshWidgetAction='refresh_widget'; CreateChartAction='chart_add'
    HeadsUpNotificationsAction='heads_up'; MacroDroidDrawerAction='open_drawer'; PinUnlockAction='pin_unlock'
    # 第八批：Wear/Pebble 手机侧消息、恢复通知（本应用清除前的快照）、音频转录（OpenAI 兼容 /audio/transcriptions）
    AndroidWearAction='wear_message|wear_data'; WearOsComplicationAction='wear_data'; PebbleAction='pebble_message'; RestoreNotificationsAction='restore_notifications'; TranscribeAudioAction='transcribe_audio'
    # 第九批：Java 动作 = BeanShell 解释执行；三星 Routines 走内容提供者；相机圈 = 自绘环形叠层
    JavaAction='java_script'; SamsungRoutinesAction='samsung_routine'; CameraNotificationCircleAction='camera_circle'
  }
  constraint = @{
    AirplaneModeConstraint='state_airplane_mode'; AutoRotateConstraint='state_auto_rotate'; AutoSyncConstraint='state_auto_sync'; BatteryLevelConstraint='battery_level'; BatterySaverStateConstraint='state_battery_saver'
    BluetoothConstraint='bluetooth_enabled'; BrightnessConstraint='state_brightness'; DarkThemeConstraint='state_dark_theme'; DataOnOffConstraint='state_data'; ExternalPowerConstraint='power_connected'
    GPSEnabledConstraint='state_gps'; HeadphonesConnectionConstraint='headphones_connected'; InCallConstraint='state_in_call'; IsRoamingConstraint='state_roaming'; LocationModeConstraint='state_location_mode'
    NFCStateConstraint='state_nfc'; PriorityModeConstraint='state_priority_mode'; ProximitySensorConstraint='state_proximity'; ScreenOnOffConstraint='screen_on'; SignalOnOffConstraint='state_signal'
    TimeSinceBootConstraint='state_time_since_boot'; TorchConstraint='state_torch'; UsbDeviceConnectedConstraint='state_usb_device'; VpnConstraint='state_vpn'; WifiConstraint='wifi_connected'
    WifiHotSpotConstraint='state_hotspot'; DayOfWeekConstraint='day_of_week'; TimeOfDayConstraint='time_range'; DayOfMonthConstraint='day_of_month'; MonthOfYearConstraint='month_of_year'
    SunsetSunriseConstraint='sun_position'; LightLevelConstraint='state_light_level'; DeviceLockedConstraint='state_device_locked'; FaceUpDownConstraint='state_face'; FoldAngleConstraint='state_fold_angle'
    DeviceOrientationConstraint='state_orientation'; VolumeLevelConstraint='state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm'; VolumeConstraint='state_volume_ring|state_volume_media|state_volume_notification|state_volume_alarm'
    DataUsedConstraint='state_data_used'; IpAddressConstraint='ip_address'; CameraInUseConstraint='state_camera_in_use'; AmbientDisplayStateConstraint='state_ambient_display'; BatteryTemperatureConstraint='state_battery_temperature'
    MacroRunningConstraint='macro_running'; MacroEnabledConstraint='macro_enabled'
    # 第六批约束
    AccessibilityServiceStateConstraint='accessibility_service'; ActionBlockInvocationMethodConstraint='invocation_method'; ActiveApplicationConstraint='foreground_app'; AppEnabledConstraint='app_enabled'; ApplicationInstalledConstraint='app_installed'
    CalendarConstraint='calendar_busy'; CategoryEnabledConstraint='category_enabled'; CellTowerConstraint='cell_tower'; ClipboardConstraint='clipboard_contains'; CompareValueConstraint='compare_value'
    CustomSceneConstraint='overlay_visible'; EdgeLightShowingConstraint='overlay_visible'; FloatingButtonConstraint='overlay_visible'; FloatingTextConstraint='overlay_visible'; GeofenceConstraint='geofence'
    InvocationMethodConstraint='invocation_method'; IsAdbHackedConstraint='adb_granted'; IsRootedConstraint='is_rooted'; KeyboardShowingConstraint='keyboard_showing'; LastRunTimeConstraint='last_run_time'
    LauncherIsInForegroundConstraint='launcher_foreground'; MacroDroidVariableConstraint='compare_value'; MicrophoneRecordingConstraint='microphone_recording'; ModeConstraint='mode'; MusicActiveConstraint='music_active'
    NotificationPresentConstraint='notification_present'; NotificationVolumeConstraint='state_volume_notification'; PhoneRingingConstraint='phone_ringing'; RoamingOnOffConstraint='state_roaming'; SensorValueConstraint='sensor_value'
    SpeakerPhoneConstraint='state_speakerphone'; StopWatchConstraint='stopwatch'; SystemSettingConstraint='system_setting'; TriggerEnabledConstraint='trigger_enabled'; TriggerThatInvokedConstraint='trigger_that_invoked'
    USBTetheringConstraint='usb_tethering'
    DrawerStateConstraint='drawer_open'; SpeakingTextConstraint='speaking_text'
    LogicConstraint='logic'
    # 第八批
    QuickTileStateConstraint='quick_tile_state|quick_tile_pressed'; ShizukuStateConstraint='shizuku_available'; WorkProfileConstraint='work_profile_on'
    CameraCircleShowingConstraint='camera_circle_showing'; PebbleConstraint='pebble_connected'
  }
}
# 现代 Android 上普通应用做不到、或依赖特定生态的条目：标为 infeasible 并写明原因，不算「待还原」也不冒充已还原。
$infeasible = @{
  trigger = @{}
  action = @{}
  constraint = @{}
}
$skip = @{ trigger=@('a','b','c','d','e','f','g','h','i','j','k','l','m','n','o','p','q','Trigger','TriggerContextInfo','CallBasedTrigger','SeparatorTrigger'); action=@('Action','ChartData','CustomEntry','HttpParam','HttpRequestConfig','IntentExtra','SoundLevelMeter','UiInteractionConfiguration','SeparatorAction','ActionGroupAction','ActionGroupEndAction'); constraint=@('a','Constraint','SeparatorConstraint') }
$entries = New-Object System.Collections.Generic.List[object]
foreach ($kind in 'trigger','action','constraint') {
  $dir = @{ trigger='triggers'; action='action'; constraint='constraint' }[$kind]; $suffix = @{ trigger='Trigger'; action='Action'; constraint='Constraint' }[$kind]
  # 只统计真正的类型类：类名以 Trigger/Action/Constraint 结尾，或已在 done 表里。jadx 把同包的混淆辅助类（a、b0、k…）也放在这些目录下，它们不是功能项。
  $files = Get-ChildItem (Join-Path $java $dir) -File -Filter *.java | Select-Object -ExpandProperty BaseName | Where-Object { ($_ -like "*$suffix" -or $done[$kind].ContainsKey($_)) -and $skip[$kind] -notcontains $_ } | Sort-Object
  foreach ($c in $files) {
    $t = $done[$kind][$c]
    $x = $infeasible[$kind][$c]
    $entries.Add([ordered]@{ kind=$kind; class=$c; status=$(if ($t) {'done'} elseif ($x) {'infeasible'} else {'pending'}); typeId=$(if ($t) {$t} else {$null}); reason=$(if ($x) {$x} else {$null}) })
  }
}
$summary = [ordered]@{}
foreach ($kind in 'trigger','action','constraint') { $k = $entries | Where-Object kind -eq $kind; $summary[$kind] = [ordered]@{ total=$k.Count; done=@($k | Where-Object status -eq 'done').Count; infeasible=@($k | Where-Object status -eq 'infeasible').Count; pending=@($k | Where-Object status -eq 'pending').Count } }
$doc = [ordered]@{ source='MacroDroid 6.2.9 (com.arlosoft.macrodroid) jadx-fresh 反编译产物；class 列表自动提取，typeId 由实现进度维护'; generatedAt=(Get-Date -Format 'yyyy-MM-dd'); summary=$summary; entries=$entries }
[IO.File]::WriteAllText($out, ($doc | ConvertTo-Json -Depth 5), (New-Object System.Text.UTF8Encoding $false))
foreach ($kind in 'trigger','action','constraint') { "{0,-11} total={1,3} done={2,3} infeasible={3,3} pending={4,3}" -f $kind, $summary[$kind].total, $summary[$kind].done, $summary[$kind].infeasible, $summary[$kind].pending }


# 可读版：汇总 + 三张「已还原 / 待还原」清单
$md = New-Object System.Text.StringBuilder
[void]$md.AppendLine('# 还原进度（覆盖矩阵）')
[void]$md.AppendLine('')
[void]$md.AppendLine("由 ``tools/coverage-matrix.ps1`` 从反编译产物与本工程目录生成；``CoverageMatrixTest`` 守着：标为已还原的类，其 typeId 必须真实存在于目录。更新于 $((Get-Date).ToString('yyyy-MM-dd'))。")
[void]$md.AppendLine('')
[void]$md.AppendLine('| 类别 | MacroDroid 类型类 | 已还原 | 普通 App 做不到 | 待还原 |')
[void]$md.AppendLine('| --- | --- | --- | --- | --- |')
foreach ($kind in 'trigger','action','constraint') { $s = $summary[$kind]; [void]$md.AppendLine(("| {0} | {1} | {2} | {3} | {4} |" -f @{trigger='触发器';action='动作';constraint='约束'}[$kind], $s.total, $s.done, $s.infeasible, $s.pending)) }
foreach ($kind in 'trigger','action','constraint') {
  [void]$md.AppendLine(''); [void]$md.AppendLine("## $(@{trigger='触发器';action='动作';constraint='约束'}[$kind])")
  [void]$md.AppendLine(''); [void]$md.AppendLine('**已还原**：'); [void]$md.AppendLine('')
  ($entries | Where-Object { $_.kind -eq $kind -and $_.status -eq 'done' } | ForEach-Object { "- ``$($_.class)`` → ``$($_.typeId)``" }) | ForEach-Object { [void]$md.AppendLine($_) }
  [void]$md.AppendLine(''); [void]$md.AppendLine('**待还原**：'); [void]$md.AppendLine('')
  ($entries | Where-Object { $_.kind -eq $kind -and $_.status -eq 'pending' } | ForEach-Object { "``$($_.class)``" }) -join '、' | ForEach-Object { [void]$md.AppendLine($_) }
  [void]$md.AppendLine(''); [void]$md.AppendLine('**普通应用做不到（原因）**：'); [void]$md.AppendLine('')
  ($entries | Where-Object { $_.kind -eq $kind -and $_.status -eq 'infeasible' } | ForEach-Object { "- ``$($_.class)``：$($_.reason)" }) | ForEach-Object { [void]$md.AppendLine($_) }
}
[IO.File]::WriteAllText('C:\Users\nizabushangtianne\Desktop\java项目\MacroRestore\docs\coverage.md', $md.ToString(), (New-Object System.Text.UTF8Encoding $false))
"docs/coverage.md written"

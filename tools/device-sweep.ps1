param(
    [string]$Adb = 'D:\Codex\tools\android-sdk\platform-tools\adb.exe',
    [string]$Pkg = 'dev.niza.macrorestore',
    [string]$Apk = (Join-Path $PSScriptRoot '..\app\build\outputs\apk\debug\app-debug.apk'),
    [string]$Work = 'D:\Codex\work\macrorestore-sweep',
    [switch]$SkipSetup,
    [switch]$Phase2,
    [switch]$Phase3,
    [switch]$SkipBoot
)
$ErrorActionPreference = 'Continue'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
New-Item -ItemType Directory -Force -Path $Work | Out-Null

# 每个触发器一个宏：触发 → BeanShell 写全局变量 sw_<名>=yes。刺激后 run-as 读 shared_prefs 判定哪些触发了。
# 这是为了抓「注册类」静默失效（例如 IntentFilter 混用 scheme、Receiver 没 REGISTER_EXPORTED）——单元测试直调 onReceive 测不出这些。
function Sh([string]$cmd) { $out = & $Adb shell $cmd 2>&1; return ($out | Out-String).Trim() }
function Adb([string[]]$arguments) { $out = & $Adb @arguments 2>&1; return ($out | Out-String).Trim() }
function Setter([string]$id, [object[]]$actions) { return [ordered]@{ id = $id; name = $id; enabled = $true; actions = $actions } }
function Act([string]$typeId, [hashtable]$config) { return [ordered]@{ guid = [guid]::NewGuid().ToString('N').Substring(0, 8); typeId = $typeId; enabled = $true; config = $config } }
function Mark([string]$id, [string]$typeId, [hashtable]$config) {
    return [ordered]@{
        id = $id; name = $id; enabled = $true
        triggers = @([ordered]@{ guid = [guid]::NewGuid().ToString('N').Substring(0, 8); typeId = $typeId; enabled = $true; config = $config })
        actions = @(Act 'java_script' @{ script = "macro.setGlobalVariable(`"$id`", `"yes`");`n`"ok`";"; variable = 'o'; scope = 'local' })
    }
}
function Invoke-Macro([string]$id) { Sh "am broadcast -a dev.niza.macrorestore.INVOKE_MACRO -n $Pkg/.triggers.IntentReceiver --es macro_id $id --es source intent" | Out-Null }
function Prefs { return (Sh "run-as $Pkg cat shared_prefs/global_variables.xml") }
function Fired([string]$id) { return (Prefs) -match "name=`"$id`"" }
# 无障碍服务必须在装包/启动应用之后「关→开」重新绑定：adb install -r + am force-stop 会让系统把它记进 Crashed services，
# 这时再 settings put 同一个值是空操作、不会重新绑定（dumpsys accessibility 一直显示 Crashed，应用打开/点击/滑动触发器全部收不到）。
function Enable-A11y {
    $component = "$Pkg/$Pkg.triggers.AccessibilityMonitor"
    Sh "settings put secure accessibility_enabled 0; settings put secure enabled_accessibility_services null" | Out-Null
    Start-Sleep 2
    Sh "settings put secure enabled_accessibility_services $component; settings put secure accessibility_enabled 1" | Out-Null
    Start-Sleep 4
    $crashed = Sh "dumpsys accessibility | grep 'Crashed services'"
    if ($crashed -match 'macrorestore') { Write-Warning "无障碍服务仍在 Crashed 列表：$crashed" }
}

$hmNow = [datetime]::ParseExact((Sh 'date +%H:%M'), 'HH:mm', $null)
$hmSoon = $hmNow.AddMinutes(2).ToString('HH:mm')
$dow = Sh 'date +%u'
$victim = (Sh "pm list packages --user 0 | grep -E 'deskclock|calculator|soundrecorder|calendar$' | head -1").Replace('package:', '')
if (-not $victim) { $victim = 'com.android.deskclock' }

if ($Phase2) {
    # 第二批：设置项状态触发器、logcat 行、解锁、短信发送，以及一组有可观测副作用的系统动作
    $macros2 = @(
        (Mark 'sw_logcat' 'logcat_line' @{ contains = 'SWEEPLOG' }),
        (Mark 'sw_autorotate' 'state_auto_rotate' @{}),
        (Mark 'sw_darktheme' 'state_dark_theme' @{}),
        (Mark 'sw_batterylow' 'battery_level' @{ mode = 'below'; level = '20' }),
        (Mark 'sw_unlocked' 'device_unlocked' @{}),
        (Mark 'sw_smssent' 'sms_sent' @{ number = '5551234' }),
        (Mark 'sw_webhook' 'webhook_received' @{ }),
        (Setter 'sw-actions2' @(
            (Act 'set_variable' @{ name = 'sw_actions2'; value = 'yes'; scope = 'global' }),
            (Act 'send_sms' @{ number = '5551234'; message = 'sweep-sent-message' }),
            (Act 'set_brightness' @{ level = '120' }),
            (Act 'force_rotation' @{ mode = 'landscape' }),
            (Act 'set_immersive_mode' @{ mode = 'full' }),
            (Act 'set_alarm_clock' @{ hour = '7'; minute = '30'; message = 'sweep-alarm'; skip_ui = 'true' }),
            (Act 'flashlight' @{ state = 'on' }),
            (Act 'vibrate' @{ duration = '400' }),
            (Act 'http_request' @{ method = 'GET'; url = 'http://127.0.0.1:8089/echo'; variable = 'hr'; scope = 'local' }),
            (Act 'set_variable' @{ name = 'sw_http_code'; value = '{hr_code}'; scope = 'global' })
        )),
        (Setter 'sw-open-settings' @((Act 'open_app' @{ app = 'com.android.settings' }))),
        (Setter 'sw-home' @((Act 'input_key_event' @{ key = 'home' }))),
        (Setter 'sw-shot' @((Act 'take_screenshot' @{ variable = 'shot'; scope = 'global' })))
    )
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    $json2 = Join-Path $Work 'macros-phase2.json'
    [IO.File]::WriteAllText($json2, ([ordered]@{ version = 1; exportedAt = 0; macros = $macros2 } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json2 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "appops set $Pkg SYSTEM_ALERT_WINDOW allow; appops set $Pkg WRITE_SETTINGS allow" | Out-Null
    Sh "pm grant $Pkg android.permission.READ_LOGS; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS" | Out-Null
    Sh "settings put system accelerometer_rotation 0" | Out-Null
    Sh "cmd uimode night no" | Out-Null
    Sh "locksettings set-pin 1234" | Out-Null
    Sh "input keyevent KEYCODE_WAKEUP" | Out-Null
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Enable-A11y
    Start-Sleep 5
    $checks2 = @(
        @{ id = 'sw_autorotate'; do = { Sh 'settings put system accelerometer_rotation 1' | Out-Null }; wait = 4; note = '开自动旋转' },
        @{ id = 'sw_darktheme'; do = { Sh 'cmd uimode night yes' | Out-Null }; wait = 4; note = '切深色主题'; after = { Sh 'cmd uimode night no' | Out-Null } },
        @{ id = 'sw_batterylow'; do = { Sh 'dumpsys battery set level 10' | Out-Null }; wait = 4; note = '电量 10%'; after = { Sh 'dumpsys battery reset' | Out-Null } },
        @{ id = 'sw_logcat'; do = { Sh 'log -t SWEEP SWEEPLOG-from-adb' | Out-Null }; wait = 4; note = '写一行 logcat' },
        @{ id = 'sw_unlocked'; do = { Sh 'input keyevent KEYCODE_SLEEP' | Out-Null; Start-Sleep 2; Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 2; Sh 'input swipe 540 1800 540 600' | Out-Null; Start-Sleep 2; Sh 'input text 1234' | Out-Null; Start-Sleep 1; Sh 'input keyevent 66' | Out-Null }; wait = 5; note = '锁屏后输 PIN 解锁' },
        @{ id = 'sw_webhook'; do = { & $Adb forward tcp:18089 tcp:8089 | Out-Null; Invoke-Macro 'sw-actions2'; Start-Sleep 5 }; wait = 1; note = '宏里 http_request 打本机服务器' }
    )
    $results2 = New-Object System.Collections.Generic.List[object]
    # 闹钟基线必须在任何动作宏运行之前取（sw-actions2 是在下面 sw_webhook 那一步里触发的），否则增量永远是 0
    # 闹钟判据用时钟应用自己的日志（HandleApiCalls: Created new alarm / Updated alarm，同一时刻已存在时是更新）；dumpsys alarm 的条数不随新建闹钟变化，不能用。
    $alarmBefore = Sh "logcat -d -s AlarmClock:I 2>/dev/null | grep -c -E 'HandleApiCalls: (Created new|Updated) alarm'"
    foreach ($c in $checks2) {
        & $c.do
        Start-Sleep $c.wait
        if ($c.after) { & $c.after }
        $results2.Add([pscustomobject]@{ 触发器 = $c.id; 刺激 = $c.note; 结果 = $(if (Fired $c.id) { '触发' } else { '未触发' }) })
    }
    $sms = Sh "content query --uri content://sms --projection address,body,type 2>/dev/null | grep -c sweep-sent-message"
    $bright = Sh "settings get system screen_brightness"
    $rot = Sh "settings get system user_rotation"
    $auto = Sh "settings get system accelerometer_rotation"
    $policy = Sh "settings get global policy_control"
    $alarm = [int](Sh "logcat -d -s AlarmClock:I 2>/dev/null | grep -c -E 'HandleApiCalls: (Created new|Updated) alarm'") - [int]$alarmBefore
    $torch = Sh "dumpsys camera 2>/dev/null | grep -i -c -E 'torch.*on|TorchMode.*ON|torch on'"
    $vib = Sh "dumpsys vibrator_manager 2>/dev/null | grep -c dev.niza.macrorestore"
    $shot = Sh "ls /sdcard/Android/data/$Pkg/files/Pictures/ 2>/dev/null | grep -c screenshot"
    Invoke-Macro 'sw-open-settings'; Start-Sleep 4
    $resumed = (Sh "dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity") -replace '.*u0 ', ''
    Invoke-Macro 'sw-home'; Start-Sleep 3
    $resumedHome = (Sh "dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity") -replace '.*u0 ', ''
    Invoke-Macro 'sw-shot'; Start-Sleep 5
    $shotVar = [regex]::Match((Prefs), 'name="shot">([^<]*)<').Groups[1].Value
    $actions2 = @(
        [pscustomobject]@{ 动作 = 'send_sms'; 观察 = "sms 表里 sweep-sent-message 条数=$sms"; 结果 = $(if ([int]($sms -replace '\D', '') -ge 1) { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'set_brightness 120'; 观察 = "screen_brightness=$bright"; 结果 = $(if ($bright.Trim() -eq '120') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'force_rotation landscape'; 观察 = "user_rotation=$rot accelerometer_rotation=$auto"; 结果 = $(if ($rot.Trim() -eq '1') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'set_immersive_mode full'; 观察 = "policy_control=$policy"; 结果 = $(if ($policy -match 'immersive') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'set_alarm_clock 7:30'; 观察 = "时钟应用日志 HandleApiCalls 新建/更新闹钟条数增量=$alarm"; 结果 = $(if ($alarm -ge 1) { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'flashlight on'; 观察 = "dumpsys camera 里 torch 开的行数=$torch（模拟器无闪光灯时为 0）"; 结果 = $(if ([int]($torch -replace '\D', '') -ge 1) { '生效' } else { '环境限制' }) }
        [pscustomobject]@{ 动作 = 'vibrate 400ms'; 观察 = "dumpsys vibrator_manager 里本应用的行数=$vib"; 结果 = $(if ([int]($vib -replace '\D', '') -ge 1) { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'http_request → 本机服务器'; 观察 = "sw_http_code=$([regex]::Match((Prefs), 'sw_http_code">([^<]*)<').Groups[1].Value) sw_webhook=$([bool]((Prefs) -match 'sw_webhook'))"; 结果 = $(if ([regex]::Match((Prefs), 'sw_http_code">([^<]*)<').Groups[1].Value -eq '200') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'open_app 设置'; 观察 = "resumed=$resumed"; 结果 = $(if ($resumed -match 'com.android.settings') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'input_key_event HOME'; 观察 = "resumed=$resumedHome"; 结果 = $(if ($resumedHome -match 'launcher|nexuslauncher|Launcher') { '生效' } else { '未生效' }) }
        [pscustomobject]@{ 动作 = 'take_screenshot'; 观察 = "变量 shot=$shotVar（外部目录 shell 无权限列目录，以变量为准）"; 结果 = $(if ($shotVar -match 'screenshot') { '生效' } else { '未生效' }) }
    )
    Write-Output ''
    $results2 | Format-Table -AutoSize | Out-String -Width 160
    $actions2 | Format-Table -AutoSize | Out-String -Width 160
    Sh "locksettings clear --old 1234" | Out-Null
    Sh "settings put global policy_control null; settings put system user_rotation 0" | Out-Null
    $log = Sh "logcat -d --pid=`$(pidof $Pkg) | grep -E 'Exception|FATAL' | grep -v AppOps | head -5"
    if ($log) { Write-Output '--- 应用进程异常 ---'; Write-Output $log }
    exit 0
}

if ($Phase3) {
    # 第三批：目录里每个动作在设备上跑一遍。配置 = 目录默认值 + 必填字段占位 + 逐项覆盖；✗ 日志经「系统日志出现条目」触发器
    # 收集进全局变量 errs（每行 宏名|日志），按宏名 p3_<typeId> 归因。目的不是「全绿」：需要权限/硬件/云端/人工的失败是如实的，
    # 要抓的是「未知设置 / 尚未实现 / 异常栈 / 崩溃 / 永远不返回」这类实现缺陷。目录来自 CatalogExportTest 导出的 catalog.json。
    $catalogPath = Join-Path $PSScriptRoot '..\app\build\catalog\catalog.json'
    if (-not (Test-Path $catalogPath)) { throw "找不到 $catalogPath，先跑 gradle :app:testDebugUnitTest --tests CatalogExportTest" }
    $catalog = Get-Content $catalogPath -Raw | ConvertFrom-Json
    $excluded = [ordered]@{
        reboot = '会重启设备'; clear_app_data = '清应用数据'; disable_app = '禁用应用'; delete_macro = '删除宏'; disable_camera = '禁用相机'
        take_photo = '要人在相机界面按快门'; record_video = '要人在相机界面录像'; overlay_block_touches = '挡住所有触摸（adb input 也点不动）'
        file_selection = '弹系统选择器一直等'; accessibility_service_toggle = '会关掉自己的无障碍服务，影响后面的动作'
        disable_macrodroid = '暂停引擎，循环结束后单独验证'; enable_macrodroid = '循环结束后单独验证'
    }
    # 会改连接/显示状态、影响后面动作的，挪到循环最后跑，跑完恢复
    $late = @('set_airplane_mode', 'set_wifi', 'set_wifi_enabled', 'set_bluetooth', 'set_gps', 'set_location_mode', 'set_roaming', 'set_mobile_data', 'toggle_hotspot', 'toggle_nfc', 'usb_tethering', 'bluetooth_tethering', 'set_battery_saver', 'set_display_density', 'set_font_scale', 'set_language', 'force_rotation', 'set_airplane_mode')
    $placeholder = @{
        text = 'p3'; message = 'p3'; body = 'p3'; value = 'p3'; input = 'abc'; password = 'pw'; key = 'p3'; variable = 'p3v'; name = 'p3'; title = 'p3'
        command = 'echo p3'; script = '1+1'; condition = '{battery_level} >= 0'; number = '5551234'; path = 'sweep.txt'; source = 'sweep.txt'; target = 'sweep-copy.txt'
        url = 'http://127.0.0.1:8089/echo'; app = 'com.android.settings'; package = 'com.android.settings'; activity = 'com.android.settings/.homepage.SettingsHomepageActivity'
        macro_id = 'p3-target'; json = '{"a":1}'; pairs = 'a=1,b=2'; timeout = '3'; duration = '1'; dpi = '420'; scale = '1.0'; tag = 'en-US'; label = 'WiFi'
        mode = 'on'; buttons = '确定=ok'; color = '#FFFFFF'; action = 'android.settings.SETTINGS'; x = '100'; y = '100'; size = '128'; minutes = '1'; count = '1'
    }
    $overrides = @{
        run_macro = @{ macro_id = 'p3-target'; wait = 'true' }; set_macro_enabled = @{ macro_id = 'p3-target'; state = 'off' }
        set_trigger_enabled = @{ macro_id = 'p3-target'; trigger_guid = 'p3'; state = 'on' }; set_category_enabled = @{ category = 'device'; state = 'on' }
        http_request = @{ method = 'GET'; url = 'http://127.0.0.1:8089/echo'; variable = 'p3v'; scope = 'local'; timeout = '5' }
        http_upload = @{ url = 'http://127.0.0.1:8089/echo'; path = 'sweep.txt'; field = 'file'; variable = 'p3v'; scope = 'local' }
        udp_command = @{ host = '127.0.0.1'; port = '8089'; message = 'p3' }
        send_sms = @{ number = '5551234'; message = 'p3-sms' }; send_data_sms = @{ number = '5551234'; port = '1600'; message = 'p3' }
        forward_sms = @{ number = '5551234'; include_sender = 'true' }; whatsapp = @{ number = '5551234'; text = 'p3' }
        make_call = @{ number = '5551234' }; send_email = @{ to = 'p3@example.com'; subject = 'p3'; body = 'p3' }
        contact_via_app = @{ app = 'com.android.settings'; text = 'p3' }; kill_background_app = @{ app = 'com.android.settings' }
        open_app = @{ app = 'com.android.settings' }; open_app_notifications = @{ app = 'com.android.settings' }
        open_app_activity = @{ app = 'com.android.settings'; activity = '.homepage.SettingsHomepageActivity' }
        launch_and_press = @{ app = 'com.android.settings'; mode = 'text'; value = 'Network'; timeout = '10' }
        send_intent = @{ mode = 'activity'; action = 'android.settings.SETTINGS' }
        shell_script = @{ command = 'echo p3'; variable = 'p3v'; scope = 'local' }; javascript = @{ script = '1+1'; variable = 'p3v'; scope = 'local' }
        java_script = @{ script = '"ok"'; variable = 'p3v'; scope = 'local' }
        text_manipulate = @{ input = 'abc'; operation = 'uppercase'; variable = 'p3v'; scope = 'local' }
        encrypt_text = @{ operation = 'encrypt'; input = 'abc'; password = 'pw'; variable = 'p3v'; scope = 'local' }
        json_parse = @{ json = '{"a":1}'; path = 'a'; variable = 'p3v'; scope = 'local' }; json_build = @{ pairs = 'a=1,b=2'; variable = 'p3v'; scope = 'local' }
        array_manipulate = @{ operation = 'add'; variable = 'p3arr'; value = 'x'; scope = 'local' }
        dictionary_manipulate = @{ operation = 'set'; variable = 'p3dict'; key = 'k'; value = 'v'; scope = 'local' }
        chart_add = @{ name = 'p3'; value = '3' }; log_message = @{ text = 'p3' }; set_variable = @{ name = 'p3v'; value = 'p3'; scope = 'local' }
        delete_variable = @{ name = 'p3v'; scope = 'local' }; system_setting = @{ namespace = 'system'; key = 'screen_brightness'; value = '120' }
        set_app_setting = @{ setting = 'min_log_level'; value = 'debug' }; set_mode = @{ mode = 'p3' }
        set_language = @{ tag = 'en-US' }; set_display_density = @{ dpi = '420' }; set_font_scale = @{ scale = '1.0' }
        set_invert_colors = @{ state = 'off' }; set_demo_mode = @{ state = 'off' }; set_priority_mode = @{ value = 'all' }
        set_wallpaper = @{ mode = 'color'; color = '#00FF00' }; set_alarm_clock = @{ hour = '7'; minute = '30'; message = 'p3'; skip_ui = 'true' }
        set_digital_assistant = @{ component = '' }; set_airplane_mode = @{ state = 'on' }; force_rotation = @{ mode = 'landscape' }
        set_battery_saver = @{ state = 'on' }; set_daydream = @{ state = 'on' }; set_ambient_display = @{ state = 'on' }
        wait = @{ duration = '1'; unit = 'seconds' }; wait_until_trigger = @{ event = 'screen_on'; timeout = '3' }
        connectivity_wait = @{ timeout = '3' }; capture_next_click_xy = @{ x_variable = 'cx'; y_variable = 'cy'; scope = 'local'; timeout = '3' }
        dialog_message = @{ title = 'p3'; text = 'p3'; timeout = '3' }; dialog_input = @{ title = 'p3'; variable = 'p3v'; scope = 'local'; timeout = '3' }
        dialog_choice = @{ title = 'p3'; timeout = '3' }; dialog_confirm = @{ title = 'p3'; timeout = '3' }
        voice_input = @{ variable = 'p3v'; scope = 'local'; timeout = '3' }; authenticate_user = @{ title = 'p3'; variable = 'p3v'; scope = 'local'; timeout = '3' }
        pin_unlock = @{ variable = 'p3v'; scope = 'local'; timeout = '3' }
        overlay_floating_text = @{ text = 'p3'; duration = '2' }; overlay_bubble = @{ text = 'p3'; duration = '2' }
        overlay_dialog = @{ title = 'p3'; text = 'p3'; timeout = '3' }; overlay_scene = @{ name = 'p3'; buttons = '确定=ok' }
        overlay_dim = @{ level = '50'; state = 'on' }; camera_circle = @{ state = 'show' }
        file_operation = @{ operation = 'copy'; source = 'sweep.txt'; target = 'sweep-copy.txt' }
        open_file = @{ path = 'sweep.txt'; mime = 'text/plain' }; write_file = @{ path = 'sweep.txt'; text = 'p3'; mode = 'overwrite' }
        read_file = @{ path = 'sweep.txt'; variable = 'p3v'; scope = 'local' }
        ui_click = @{ mode = 'text'; value = 'Network' }; ui_input_text = @{ text = 'p3' }
        check_pixel_color = @{ x = '100'; y = '100'; color = '#FFFFFF'; tolerance = '20'; variable = 'p3v'; scope = 'local' }
        generate_qr_code = @{ text = 'p3'; variable = 'qr_path'; scope = 'local' }; check_image_on_screen = @{ path = 'sweep.txt'; variable = 'p3v'; scope = 'local' }
        get_text_by_id = @{ view_id = 'p3'; variable = 'p3v'; scope = 'local' }; screen_contains_text = @{ text = 'Settings'; variable = 'p3v'; scope = 'local' }
        quick_settings_toggle = @{ label = 'Internet' }; input_key_event = @{ key = 'home' }; launch_shortcut = @{ package = 'com.android.settings'; shortcut_id = 'p3' }
        add_calendar_event = @{ title = 'p3'; description = 'p3'; start_in = '60'; duration = '30' }; get_contacts = @{ variable = 'p3v'; scope = 'local' }
        get_installed_apps = @{ variable = 'p3v'; scope = 'local' }; get_screen_text = @{ variable = 'p3v'; scope = 'local' }
        sensor_read = @{ sensor = 'light'; variable = 'p3v'; scope = 'local' }; get_location = @{ variable = 'p3v'; scope = 'local' }
        get_calendar_events = @{ days_ahead = '7'; variable = 'p3v'; scope = 'local' }; get_notifications = @{ variable = 'p3v'; scope = 'local' }
        get_data_used = @{ variable = 'p3v'; scope = 'local' }; wifi_ssid_scan = @{ variable = 'p3v'; scope = 'local' }
        share_text = @{ text = 'p3' }; speak = @{ text = 'p3' }; media_volume = @{ level = '33' }; keep_awake = @{ minutes = '1' }
        record_audio = @{ operation = 'start'; path = 'recordings/rec.m4a' }; transcribe_audio = @{ path = 'recordings/rec.m4a'; key = 'p3' }
        ai_text = @{ mode = 'query'; input = 'p3'; key = 'p3'; variable = 'p3v'; scope = 'local'; timeout = '3' }
        ocr = @{ source = 'screen'; variable = 'p3v'; scope = 'local' }; read_qr_code = @{ source = 'screen'; variable = 'p3v'; scope = 'local' }
        label = @{ name = 'p3' }; goto_label = @{ name = 'p3' }; if = @{ condition = '{battery_level} >= 0' }; repeat_start = @{ mode = 'count'; count = '1' }
        mutex = @{ name = 'p3'; mode = 'wait' }; mutex_end = @{ name = 'p3' }
        clear_variables = @{ scope = 'local' }; delete_sms = @{}; notification_reply = @{ match = 'p3'; text = 'p3' }; notification_action = @{ match = 'p3'; index = '1' }
        export_macros = @{ path = 'Documents/macrorestore-macros.json' }; import_macros = @{ path = 'Documents/macrorestore-macros.json' }
    }
    $delays = @{ ocr = 8; read_qr_code = 6; ai_text = 6; transcribe_audio = 6; http_request = 3; http_upload = 3; take_screenshot = 3; get_location = 3; wait = 2; record_audio = 2; connectivity_wait = 4; wait_until_trigger = 4; capture_next_click_xy = 4; dialog_message = 4; dialog_input = 4; dialog_choice = 4; dialog_confirm = 4; voice_input = 4; authenticate_user = 4; pin_unlock = 4; launch_and_press = 11; set_display_density = 3; set_language = 3; speak = 3; say_time = 3; generate_qr_code = 3; check_image_on_screen = 4; screen_contains_text = 3; get_screen_text = 3; get_text_by_id = 3; run_macro = 3; set_airplane_mode = 4; set_wifi = 4; set_wifi_enabled = 4; set_bluetooth = 4; set_battery_saver = 3 }
    # 动作宏：p3_<typeId>，只含这一个动作
    $p3macros = New-Object System.Collections.Generic.List[object]
    $p3macros.Add([ordered]@{ id = 'p3-err'; name = 'p3-err'; enabled = $true
        triggers = @([ordered]@{ guid = 'p3errt'; typeId = 'system_log'; enabled = $true; config = @{ text = '✗' } })
        actions = @(Act 'java_script' @{ script = 'String p = macro.getVariable("errs"); String t = macro.getVariable("log_text"); macro.setGlobalVariable("errs", (p == null ? "" : p) + macro.getVariable("log_macro") + "|" + t + "\n"); return "ok";'; variable = 'o'; scope = 'local' }) })
    $p3macros.Add((Setter 'p3-target' @((Act 'set_variable' @{ name = 'p3_target_ran'; value = 'yes'; scope = 'global' }))))
    $ordered = @($catalog.actions | Where-Object { -not $excluded.Contains($_.typeId) -and $late -notcontains $_.typeId }) + @($catalog.actions | Where-Object { -not $excluded.Contains($_.typeId) -and $late -contains $_.typeId })
    foreach ($info in $ordered) {
        $config = @{}
        foreach ($field in $info.fields) {
            $value = if ($overrides.ContainsKey($info.typeId) -and $overrides[$info.typeId].ContainsKey($field.key)) { $overrides[$info.typeId][$field.key] }
                     elseif ($placeholder.ContainsKey($field.key) -and $field.default -eq '') { $placeholder[$field.key] }
                     else { $field.default }
            $config[$field.key] = "$value"
        }
        if ($overrides.ContainsKey($info.typeId)) { foreach ($k in $overrides[$info.typeId].Keys) { $config[$k] = "$($overrides[$info.typeId][$k])" } }
        $p3macros.Add((Setter "p3_$($info.typeId)" @((Act $info.typeId $config))))
    }
    # 收尾宏：把循环里打开的覆盖层/模式关掉
    $p3macros.Add((Setter 'p3-cleanup' @(
        (Act 'record_audio' @{ operation = 'stop' }), (Act 'overlay_scene' @{ name = 'p3'; state = 'off' }), (Act 'overlay_floating_button' @{ state = 'off' }),
        (Act 'overlay_edge_lighting' @{ state = 'off' }), (Act 'overlay_dim' @{ state = 'off' }), (Act 'camera_circle' @{ state = 'hide' }),
        (Act 'car_mode' @{ mode = 'exit' }), (Act 'mute_mic' @{ state = 'off' }), (Act 'set_immersive_mode' @{ mode = 'off' }), (Act 'heads_up' @{ state = 'off' }),
        (Act 'set_macro_enabled' @{ macro_id = 'p3-target'; state = 'on' }), (Act 'overlay_clear_dialog' @{})
    )))
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json; run-as $Pkg sh -c 'echo p3 > files/sweep.txt'" | Out-Null
    $json3 = Join-Path $Work 'macros-phase3.json'
    [IO.File]::WriteAllText($json3, ([ordered]@{ version = 1; exportedAt = 0; macros = $p3macros } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json3 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "appops set $Pkg SYSTEM_ALERT_WINDOW allow; appops set $Pkg WRITE_SETTINGS allow; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS; pm grant $Pkg android.permission.READ_LOGS" | Out-Null
    Sh "settings put system accelerometer_rotation 0; input keyevent KEYCODE_WAKEUP" | Out-Null
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Enable-A11y
    Start-Sleep 3
    $assistantBefore = Sh 'settings get secure assistant'; $voiceBefore = Sh 'settings get secure voice_interaction_service'
    Write-Output "第三批：目录 $($catalog.actions.Count) 个动作，排除 $($excluded.Count) 个，逐个执行 $($ordered.Count) 个（约 $([int]($ordered.Count * 2 / 60)) 分钟）…"
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $index = 0
    foreach ($info in $ordered) {
        $index++
        Invoke-Macro "p3_$($info.typeId)"
        $delay = if ($delays.ContainsKey($info.typeId)) { $delays[$info.typeId] } else { 1.5 }
        Start-Sleep -Milliseconds ([int]($delay * 1000))
        if ($info.typeId -eq 'make_call') { Sh 'input keyevent KEYCODE_ENDCALL' | Out-Null }
        if ($index % 25 -eq 0) { Sh 'input keyevent KEYCODE_HOME' | Out-Null; Write-Output ("  … {0}/{1}  {2:mm\:ss}" -f $index, $ordered.Count, $watch.Elapsed) }
    }
    Invoke-Macro 'p3-cleanup'; Start-Sleep 3
    # 引擎暂停/恢复单独验证：暂停时 p3-target 不该跑，恢复后该跑
    $prefsFile = Sh "run-as $Pkg cat shared_prefs/global_variables.xml"
    # 偏好 XML 里换行是 &#10;、引号是 &quot;，先还原
    $errsRaw = [regex]::Match($prefsFile, 'name="errs">([^<]*)<').Groups[1].Value.Replace('&#10;', "`n").Replace('&quot;', '"').Replace('&lt;', '<').Replace('&gt;', '>').Replace('&amp;', '&')
    $errs = @{}
    foreach ($line in ($errsRaw -split "`n")) {
        $sep = $line.IndexOf('|')
        if ($sep -le 0) { continue }
        $macroId = $line.Substring(0, $sep).Trim(); $reason = $line.Substring($sep + 1).Trim()
        if ($macroId -like 'p3_*') { if (-not $errs.ContainsKey($macroId)) { $errs[$macroId] = New-Object System.Collections.Generic.List[string] }; $errs[$macroId].Add($reason) }
    }
    $rows = foreach ($info in $ordered) {
        $reasons = if ($errs.ContainsKey("p3_$($info.typeId)")) { ($errs["p3_$($info.typeId)"] -join ' / ') -replace '^✗ ', '' } else { '' }
        [pscustomobject]@{ 动作 = $info.typeId; 名称 = $info.name; 结果 = $(if ($reasons) { '✗' } else { '无报错' }); 原因 = $reasons }
    }
    $rows | Format-Table -AutoSize | Out-String -Width 220
    $rows | Export-Csv -NoTypeInformation -Encoding UTF8 (Join-Path $Work 'phase3-results.csv')
    Write-Output "排除（未执行）：$(($excluded.GetEnumerator() | ForEach-Object { "$($_.Key)（$($_.Value)）" }) -join '、')"
    $fatal = Sh "logcat -d -b crash | grep -c 'dev.niza.macrorestore'"
    Write-Output "crash 缓冲区里本应用的条目：$fatal"
    $exceptions = Sh "logcat -d --pid=`$(pidof $Pkg) | grep -E 'Exception' | grep -v -E 'AppOps|Broken pipe' | head -8"
    if ($exceptions) { Write-Output '--- 应用进程异常 ---'; Write-Output $exceptions }
    # 暂停/恢复引擎：暂停挡的是「事件触发」，显式调用（INVOKE_MACRO / 界面按钮）照常能跑——否则没法手动恢复。所以用亮屏触发器验证。
    $pausedMacro = [ordered]@{ id = 'p3-disable'; name = 'p3-disable'; enabled = $true; actions = @((Act 'disable_macrodroid' @{})) }
    $enableMacro = [ordered]@{ id = 'p3-enable'; name = 'p3-enable'; enabled = $true; actions = @((Act 'enable_macrodroid' @{})) }
    $screenOnMacro = [ordered]@{ id = 'p3-screenon'; name = 'p3-screenon'; enabled = $true
        triggers = @([ordered]@{ guid = 'p3so'; typeId = 'screen_on'; enabled = $true; config = @{} })
        actions = @((Act 'set_variable' @{ name = 'p3_screenon_ran'; value = 'yes'; scope = 'global' })) }
    $json4 = Join-Path $Work 'macros-phase3-pause.json'
    [IO.File]::WriteAllText($json4, ([ordered]@{ version = 1; exportedAt = 0; macros = @($pausedMacro, $enableMacro, $screenOnMacro) } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json4 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml; am force-stop $Pkg; am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Start-Sleep 3
    Invoke-Macro 'p3-disable'; Start-Sleep 1
    Sh 'input keyevent KEYCODE_SLEEP' | Out-Null; Start-Sleep 2; Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 3
    $firedWhilePaused = [bool]((Sh "run-as $Pkg cat shared_prefs/global_variables.xml 2>/dev/null") -match 'p3_screenon_ran')
    Invoke-Macro 'p3-enable'; Start-Sleep 1
    Sh 'input keyevent KEYCODE_SLEEP' | Out-Null; Start-Sleep 2; Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 3
    $firedAfterEnable = [bool]((Sh "run-as $Pkg cat shared_prefs/global_variables.xml 2>/dev/null") -match 'p3_screenon_ran')
    Write-Output ("disable_macrodroid：暂停时亮屏事件触发={0}（应为 False）；enable_macrodroid：恢复后触发={1}（应为 True）" -f $firedWhilePaused, $firedAfterEnable)
    # 恢复系统状态
    Sh "settings put global airplane_mode_on 0; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false; svc wifi enable; svc bluetooth enable; settings put global low_power 0; settings put secure assistant $assistantBefore; settings put secure voice_interaction_service $voiceBefore; settings put system accelerometer_rotation 1; settings put global policy_control null; cmd uimode night no; wm density reset; settings put system screen_brightness 120; input keyevent KEYCODE_HOME" | Out-Null
    Sh "cmd location set-location-enabled true" | Out-Null
    exit 0
}


$macros = @(
    (Mark 'sw_intent' 'intent_received' @{ action = 'dev.niza.macrorestore.SWEEP' }),
    (Mark 'sw_varchanged' 'variable_changed' @{ name = 'sweep_var' }),
    (Mark 'sw_macrofinished' 'macro_finished' @{ macro_id = 'sw-var-setter' }),
    (Mark 'sw_screenoff' 'screen_off' @{}),
    (Mark 'sw_screenon' 'screen_on' @{}),
    (Mark 'sw_power2' 'power_button_presses' @{ count = '2' }),
    (Mark 'sw_appremoved' 'app_removed' @{}),
    (Mark 'sw_appinstalled' 'app_installed' @{}),
    # shell 对系统应用执行 pm disable 会被拒（SecurityException），禁用这一项在模拟器上验不了
    (Mark 'sw_appenabled' 'app_enabled_changed' @{ app = $victim; mode = 'enabled' }),
    (Mark 'sw_nfcoff' 'nfc_off' @{}),
    (Mark 'sw_nfcon' 'nfc_on' @{}),
    (Mark 'sw_sms' 'sms_received' @{ body_contains = 'sweep' }),
    (Mark 'sw_smssent' 'sms_sent' @{ number = '5551234' }),
    (Mark 'sw_callincoming' 'call_incoming' @{}),
    (Mark 'sw_callactive' 'call_active' @{}),
    (Mark 'sw_callended' 'call_ended' @{}),
(Mark 'sw_callmissed' 'call_missed' @{}),
    (Mark 'sw_callmissed' 'call_missed' @{}),
    (Mark 'sw_calloutgoing' 'call_outgoing' @{}),
    (Mark 'sw_dial' 'dial_number' @{ number = '5551234' }),
    (Mark 'sw_photo' 'photo_taken' @{}),
    (Mark 'sw_sensor' 'sensor_threshold' @{ sensor = 'proximity'; mode = 'below'; value = '3' }),
    (Mark 'sw_boot' 'boot_completed' @{}),
    (Mark 'sw_idle' 'device_idle' @{}),
    (Mark 'sw_appopened' 'app_opened' @{ app = 'com.android.settings' }),
    (Mark 'sw_appclosed' 'app_closed' @{ app = 'com.android.settings' }),
    (Mark 'sw_uiclick' 'ui_click' @{ app = 'com.android.settings'; text = '' }),
    (Mark 'sw_swipe' 'swipe' @{ direction = 'any' }),
    (Mark 'sw_screenshot' 'screenshot_taken' @{}),
    (Mark 'sw_notification' 'notification_posted' @{ text_contains = 'SweepBody' }),
    (Mark 'sw_tile' 'quick_tile' @{}),
    (Mark 'sw_location' 'location' @{ mode = 'enter'; latitude = '37.0'; longitude = '-122.0'; radius = '5000' }),
    (Mark 'sw_file' 'file_changed' @{ path = '/data/data/dev.niza.macrorestore/files/sweep-internal.txt' }),
    (Mark 'sw_stopwatch' 'stopwatch' @{ name = 'sw'; mode = 'above'; seconds = '2' }),
    (Mark 'sw_timer' 'timer' @{ every = '1'; unit = 'minutes' }),
    (Mark 'sw_daytime' 'day_time' @{ time = $hmSoon; days = '1,2,3,4,5,6,7' }),
    (Mark 'sw_dayofweek' 'day_of_week' @{ days = $dow; months = ''; time = $hmSoon }),
    [ordered]@{
        id = 'sw_webhook'; name = 'sw_webhook'; enabled = $true
        triggers = @([ordered]@{ guid = 'wh'; typeId = 'webhook_received'; enabled = $true; config = @{} })
        actions = @((Act 'java_script' @{ script = "macro.setGlobalVariable(`"sw_webhook`", `"yes`");`n`"ok`";"; variable = 'o'; scope = 'local' }), (Act 'http_server_response' @{ status = '200'; content_type = 'text/plain'; body = 'pong-sweep' }))
    },
    (Setter 'sw-var-setter' @((Act 'java_script' @{ script = "macro.setGlobalVariable(`"sweep_var`", `"1`");`n`"ok`";"; variable = 'o'; scope = 'local' }))),
    (Setter 'sw-stopwatch-starter' @((Act 'stopwatch' @{ name = 'sw'; operation = 'start' }))),
    (Setter 'sw-sms-sender' @((Act 'send_sms' @{ number = '5551234'; message = 'sweep-sent' }))),
    (Setter 'sw-actions' @(
        (Act 'notification' @{ title = 'SweepAction'; text = 'from macro'; id = '4242' }),
        (Act 'write_file' @{ path = 'sweep_out.txt'; text = 'written-by-macro'; mode = 'overwrite' }),
        (Act 'media_volume' @{ level = '33' }),
        (Act 'set_variable' @{ name = 'sw_actions'; value = 'yes'; scope = 'global' })
    ))
)
$file = [ordered]@{ version = 1; exportedAt = 0; macros = $macros }
$jsonPath = Join-Path $Work 'macros.json'
[IO.File]::WriteAllText($jsonPath, ($file | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))

if (-not $SkipSetup) {
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    Get-Content $jsonPath -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "appops set $Pkg SYSTEM_ALERT_WINDOW allow" | Out-Null
    Sh "cmd notification allow_listener $Pkg/$Pkg.triggers.NotificationMonitor" | Out-Null
    Sh "svc wifi enable" | Out-Null
    Sh "input keyevent KEYCODE_WAKEUP" | Out-Null
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Enable-A11y
    Start-Sleep 4
}
$volumeBefore = (Sh "dumpsys audio 2>/dev/null | grep -c -E 'setStreamVolume\(stream:STREAM_MUSIC index:4 .* from dev.niza.macrorestore'")
Invoke-Macro 'sw-var-setter'

$checks = @(
    @{ id = 'sw_varchanged'; do = {}; wait = 2; note = '另一宏改全局变量' }
    @{ id = 'sw_macrofinished'; do = {}; wait = 0; note = '任一宏结束' }
    @{ id = 'sw_screenoff'; do = { Sh 'input keyevent KEYCODE_SLEEP' | Out-Null }; wait = 2; note = '灭屏' }
    @{ id = 'sw_screenon'; do = { Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null }; wait = 2; note = '亮屏' }
    @{ id = 'sw_power2'; do = { Sh 'input keyevent 26; input keyevent 26' | Out-Null }; wait = 2; note = '连按电源键 2 次' }
    @{ id = 'sw_appremoved'; do = { Sh "pm uninstall --user 0 $victim" | Out-Null }; wait = 3; note = "卸载 $victim" }
    @{ id = 'sw_appinstalled'; do = { Sh "pm install-existing $victim" | Out-Null }; wait = 3; note = "恢复 $victim" }
    @{ id = 'sw_appenabled'; do = { Sh "pm enable $victim" | Out-Null }; wait = 3; note = '启用应用' }
    @{ id = 'sw_nfcoff'; do = { Sh 'svc nfc disable' | Out-Null }; wait = 3; note = '关 NFC' }
    @{ id = 'sw_nfcon'; do = { Sh 'svc nfc enable' | Out-Null }; wait = 3; note = '开 NFC' }
    @{ id = 'sw_sms'; do = { Adb @('emu', 'sms', 'send', '5551234', 'sweep') | Out-Null }; wait = 4; note = '模拟器收短信' }
    @{ id = 'sw_smssent'; do = { Invoke-Macro 'sw-sms-sender' }; wait = 6; note = '本应用发一条短信（content://sms 观察者）' }
    @{ id = 'sw_callincoming'; do = { Adb @('emu', 'gsm', 'call', '5551234') | Out-Null }; wait = 4; note = '模拟器来电' }
    @{ id = 'sw_callmissed'; do = { Adb @('emu', 'gsm', 'cancel', '5551234') | Out-Null }; wait = 4; note = '不接直接挂断 = 未接来电' }
    @{ id = 'sw_callended'; do = { Adb @('emu', 'gsm', 'call', '5551234') | Out-Null; Start-Sleep 3; Adb @('emu', 'gsm', 'accept', '5551234') | Out-Null; Start-Sleep 3; Adb @('emu', 'gsm', 'cancel', '5551234') | Out-Null }; wait = 4; note = '接听后挂断 = 通话结束' }
    @{ id = 'sw_callactive'; do = {}; wait = 0; note = '上一步接听时已摘机' }
    @{ id = 'sw_calloutgoing'; do = { Sh 'am start -a android.intent.action.CALL -d tel:5551234' | Out-Null }; wait = 4; note = '拨号'; after = { Adb @('emu', 'gsm', 'cancel', '5551234') | Out-Null } }
    @{ id = 'sw_dial'; do = {}; wait = 0; note = '上一步拨的就是 5551234（dial_number 精确匹配）' }
    @{ id = 'sw_idle'; do = { Sh 'dumpsys battery unplug' | Out-Null; Start-Sleep 1; Sh 'dumpsys deviceidle force-idle' | Out-Null }; wait = 5; note = '强制 doze'; after = { Sh 'dumpsys deviceidle unforce' | Out-Null; Sh 'dumpsys battery reset' | Out-Null } }
    @{ id = 'sw_intent'; do = { Sh "am broadcast -a dev.niza.macrorestore.SWEEP --es k v" | Out-Null }; wait = 2; note = '隐式广播（action 按宏配置动态注册）' }
    @{ id = 'sw_notification'; do = { Sh "cmd notification post -t SweepTitle sweeptag SweepBody" | Out-Null }; wait = 3; note = '系统发通知' }
    @{ id = 'sw_tile'; do = { Sh "cmd statusbar add-tile $Pkg/$Pkg.triggers.QuickTileService; cmd statusbar expand-settings" | Out-Null; Start-Sleep 4; Sh "cmd statusbar click-tile $Pkg/$Pkg.triggers.QuickTileService; cmd statusbar collapse" | Out-Null }; wait = 3; note = '展开快捷设置让磁贴服务绑定后点磁贴' }
    @{ id = 'sw_location'; do = { Adb @('emu', 'geo', 'fix', '0', '0') | Out-Null; Start-Sleep 3; Adb @('emu', 'geo', 'fix', '-122.0', '37.0') | Out-Null }; wait = 65; note = 'GPS 先挪到远点再回到目标点（边沿触发：设备已在点上时不算进入；定位间隔 1 分钟）' }
    @{ id = 'sw_file'; do = { Sh "run-as $Pkg sh -c 'echo hello > files/sweep-internal.txt'" | Out-Null }; wait = 3; note = '写应用内部文件（触发器配置先于文件存在）' }
    @{ id = 'sw_photo'; do = { $shot = "/sdcard/Pictures/sweep-$([DateTimeOffset]::Now.ToUnixTimeSeconds()).png"; Sh "screencap -p $shot; am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$shot" | Out-Null }; wait = 5; note = '截屏到相册目录并通知媒体库（MediaStore 观察者）' }
    @{ id = 'sw_sensor'; do = { Adb @('emu', 'sensor', 'set', 'proximity', '0') | Out-Null }; wait = 3; note = '模拟器距离传感器 0 cm（低于 3）'; after = { Adb @('emu', 'sensor', 'set', 'proximity', '10') | Out-Null } }
    @{ id = 'sw_stopwatch'; do = { Invoke-Macro 'sw-stopwatch-starter' }; wait = 6; note = '秒表 2 秒' }
    @{ id = 'sw_appopened'; do = { Sh 'am start -a android.settings.SETTINGS' | Out-Null }; wait = 3; note = '打开设置' }
    @{ id = 'sw_uiclick'; do = { $deadline = (Get-Date).AddSeconds(12); while ((Get-Date) -lt $deadline -and ((Sh 'dumpsys window | grep -m1 mCurrentFocus') -notmatch 'com.android.settings')) { Start-Sleep 1 }; Start-Sleep 2; Sh 'input tap 540 700' | Out-Null }; wait = 2; note = '点设置首页第一个列表项（540,700；uiautomator 看到的是可点击的行，标题 TextView 自己不可点）' }
    @{ id = 'sw_swipe'; do = { Sh 'input swipe 540 1700 540 500' | Out-Null }; wait = 2; note = '上滑' }
    @{ id = 'sw_screenshot'; do = { Sh 'input keyevent KEYCODE_SYSRQ' | Out-Null }; wait = 6; note = '系统截图' }
    @{ id = 'sw_appclosed'; do = { Sh 'input keyevent HOME' | Out-Null }; wait = 3; note = '回桌面' }
    @{ id = 'sw_webhook'; do = { & $Adb forward tcp:18089 tcp:8089 | Out-Null; try { $script:webhookBody = (Invoke-WebRequest -Uri 'http://127.0.0.1:18089/sweep' -TimeoutSec 20).Content } catch { $script:webhookBody = "ERR $($_.Exception.Message)" } }; wait = 1; note = 'HTTP webhook 双向' }
)
$results = New-Object System.Collections.Generic.List[object]
foreach ($c in $checks) {
    $before = Fired $c.id
    & $c.do
    Start-Sleep $c.wait
    if ($c.after) { & $c.after }
    $after = Fired $c.id
    $results.Add([pscustomobject]@{ 触发器 = $c.id; 刺激 = $c.note; 结果 = $(if ($after) { '触发' } else { '未触发' }); 已提前触发 = $before })
}
Invoke-Macro 'sw-actions'
Start-Sleep 4
$notif = Sh "dumpsys notification --noredact | grep -c 'SweepAction'"
$written = Sh "cat /sdcard/Android/data/$Pkg/files/sweep_out.txt"
$volumeAfter = (Sh "dumpsys audio 2>/dev/null | grep -c -E 'setStreamVolume\(stream:STREAM_MUSIC index:4 .* from dev.niza.macrorestore'")
$actions = @(
    [pscustomobject]@{ 动作 = 'notification'; 观察 = "dumpsys 里 SweepAction 条数=$notif"; 结果 = $(if ([int]($notif -replace '\D', '') -ge 1) { '生效' } else { '未生效' }) }
    [pscustomobject]@{ 动作 = 'write_file'; 观察 = "文件内容=$written"; 结果 = $(if ($written -match 'written-by-macro') { '生效' } else { '未生效' }) }
    [pscustomobject]@{ 动作 = 'media_volume 33%'; 观察 = "AudioService 里本应用 setStreamVolume(STREAM_MUSIC, index 4) 的记录数 $volumeBefore → $volumeAfter"; 结果 = $(if ($volumeBefore -ne $volumeAfter) { '生效' } else { '未生效' }) }
    [pscustomobject]@{ 动作 = 'set_variable'; 观察 = 'sw_actions'; 结果 = $(if (Fired 'sw_actions') { '生效' } else { '未生效' }) }
    [pscustomobject]@{ 动作 = 'webhook 应答体'; 观察 = $script:webhookBody; 结果 = $(if ($script:webhookBody -eq 'pong-sweep') { '生效' } else { '未生效' }) }
)
Write-Output ''
$results | Format-Table -AutoSize | Out-String -Width 160
$actions | Format-Table -AutoSize | Out-String -Width 160
# 定时类：等到（设备时钟）排定时刻过去再查
$nowDev = [datetime]::ParseExact((Sh 'date +%H:%M:%S'), 'HH:mm:ss', $null)
$targetDev = [datetime]::ParseExact($hmSoon, 'HH:mm', $null).AddSeconds(40)
$waitSec = [int]($targetDev - $nowDev).TotalSeconds
if ($waitSec -gt 0 -and $waitSec -lt 180) { Write-Output "等待定时触发器：$waitSec 秒（设备时间到 $($targetDev.ToString('HH:mm:ss'))）"; Start-Sleep $waitSec }
foreach ($id in 'sw_timer', 'sw_daytime', 'sw_dayofweek') { $results.Add([pscustomobject]@{ 触发器 = $id; 刺激 = '排定 ' + $hmSoon; 结果 = $(if (Fired $id) { '触发' } else { '未触发' }); 已提前触发 = $false }) }
# 开机完成：重启模拟器。BootReceiver 把「待派发」记进偏好 → 拉起服务 → 宏加载完再派发 boot_completed；宏在 files/、全局变量在 prefs，重启不丢
if (-not $SkipBoot) {
    Write-Output '重启模拟器验证「设备启动完成」…'
    Adb @('reboot') | Out-Null
    $deadline = (Get-Date).AddMinutes(4); $booted = $false
    while ((Get-Date) -lt $deadline) {
        Start-Sleep 5
        if ((Sh 'getprop sys.boot_completed' 2>$null) -eq '1') { $booted = $true; break }
    }
    Start-Sleep 25
    $results.Add([pscustomobject]@{ 触发器 = 'sw_boot'; 刺激 = "adb reboot（boot_completed=$booted）"; 结果 = $(if (Fired 'sw_boot') { '触发' } else { '未触发' }); 已提前触发 = $false })
}
Write-Output ''
$results | Format-Table -AutoSize | Out-String -Width 160
$missing = @($results | Where-Object 结果 -eq '未触发')
"未触发 $($missing.Count)/$($results.Count)：$($missing.触发器 -join ', ')"
$log = Sh "logcat -d --pid=`$(pidof $Pkg) | grep -E 'Exception|FATAL' | grep -v AppOps | head -5"
if ($log) { Write-Output '--- 应用进程异常 ---'; Write-Output $log }

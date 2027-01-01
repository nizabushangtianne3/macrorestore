param(
    [string]$Adb = 'D:\Codex\tools\android-sdk\platform-tools\adb.exe',
    [string]$Pkg = 'dev.niza.macrorestore',
    [string]$Apk = (Join-Path $PSScriptRoot '..\app\build\outputs\apk\debug\app-debug.apk'),
    [string]$Work = 'D:\Codex\work\macrorestore-sweep',
    [switch]$SkipSetup,
    [switch]$Phase2,
    [switch]$Phase3,
    [switch]$Phase4,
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
function Unlock-Device([string]$Pin = '') {
    # 亮屏、滑开锁屏、有 PIN 就输 PIN。锁屏后面启动的应用没有焦点窗口：无障碍窗口事件不派发，注入的 input 派发不出去会 ANR 杀掉应用
    Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 1
    Sh 'input swipe 540 1800 540 600' | Out-Null; Start-Sleep 1
    if ($Pin) { Sh "input text $Pin; input keyevent 66" | Out-Null; Start-Sleep 2 }
    $focusLine = Sh "dumpsys window | grep -m1 mCurrentFocus"
    if ($focusLine -match 'mCurrentFocus=null') { Write-Warning "解锁后焦点仍为 null（$focusLine）：窗口状态事件不会派发，界面类检查会假阴性" }
    $inputFocus = Sh "dumpsys input | grep -A1 'FocusedWindows:' | tail -1"
    if ($inputFocus -notmatch 'name=') { Write-Warning "InputDispatcher 的 FocusedWindows 为空（$inputFocus）：input tap/swipe/keyevent 送不到任何窗口，界面类检查会假阴性；重启模拟器" }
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
    Sh "input keyevent KEYCODE_WAKEUP; sleep 1; input swipe 540 1800 540 600; sleep 1" | Out-Null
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
    Sh "settings put system accelerometer_rotation 0; input keyevent KEYCODE_WAKEUP; sleep 1; input swipe 540 1800 540 600; sleep 1" | Out-Null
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

if ($Phase4) {
    # 第四批：第一/二批没覆盖、但模拟器上能刺激的触发器逐个过一遍：state_* 家族、按键/快捷方式/分享/链接/文件/NFC 标签/抽屉/
    # 设置变化/剪贴板/模式/宏启停/被调用/应用启动/叠层/麦克风/活动识别/解锁失败/天气/最近任务/电源菜单/蓝牙/飞行模式/电源/
    # 时间变更/每月某日/日出日落/无障碍开关/键盘/指定 Activity/摇晃/Locale 插件/系统日志/MCP/引擎恢复。同一套「标记宏 + 刺激 + 读偏好」。
    $hmNow4 = [datetime]::ParseExact((Sh 'date +%H:%M'), 'HH:mm', $null)
    $hmSoon4 = $hmNow4.AddMinutes(2).ToString('HH:mm')
    $dom4 = Sh 'date +%d'
    $errCollector = [ordered]@{ id = 'p4-err'; name = 'p4-err'; enabled = $true
        triggers = @([ordered]@{ guid = 'p4e'; typeId = 'system_log'; enabled = $true; config = @{ text = '✗' } })
        actions = @(Act 'java_script' @{ script = 'String p = macro.getVariable("errs"); String t = macro.getVariable("log_text"); macro.setGlobalVariable("errs", (p == null ? "" : p) + macro.getVariable("log_macro") + "|" + t + "\n"); return "ok";'; variable = 'o'; scope = 'local' }) }
    $macros4 = @(
        $errCollector,
        [ordered]@{ id = 'p4-target'; name = 'p4-target'; enabled = $false
            triggers = @([ordered]@{ guid = 'p4t'; typeId = 'invoked_by_macro'; enabled = $true; config = @{} })
            actions = @((Act 'set_variable' @{ name = 'sw_invokemacro'; value = 'yes'; scope = 'global' })) },
        [ordered]@{ id = 'sw_mcp'; name = 'sw_mcp'; enabled = $true
            triggers = @([ordered]@{ guid = 'p4m'; typeId = 'mcp_tool'; enabled = $true; config = @{ tool_name = 'p4_tool'; description = 'p4'; wait_response = 'false'; response_text = 'ok' } })
            actions = @((Act 'set_variable' @{ name = 'sw_mcp'; value = 'yes'; scope = 'global' })) },
        (Mark 'sw_invokedby' 'invoked_by' @{ source = 'any' }),
        (Mark 'sw_keypressed' 'key_pressed' @{ key = 'volume_up' }),
        (Mark 'sw_shortcut' 'shortcut_pressed' @{ shortcut = '' }),
        (Mark 'sw_share' 'share_received' @{ type = 'any' }),
        (Mark 'sw_link' 'link_opened' @{ url = '' }),
        (Mark 'sw_fileopen' 'file_opened' @{}),
        (Mark 'sw_nfctag' 'nfc_tag' @{ tag_name = '' }),
        (Mark 'sw_draweropen' 'drawer_open' @{}), (Mark 'sw_drawerclose' 'drawer_close' @{}),
        (Mark 'sw_settingchanged' 'system_setting_changed' @{ namespace = 'system'; key = 'screen_brightness' }),
        (Mark 'sw_clipboard' 'clipboard_changed' @{}),
        (Mark 'sw_mode' 'mode_change' @{ mode = '' }),
        (Mark 'sw_macroenabled' 'macro_enabled' @{ macro_id = 'p4-target'; mode = 'enabled' }),
        (Mark 'sw_engineenabled' 'engine_enabled' @{ mode = 'enabled' }),
        (Mark 'sw_appstarted' 'app_started' @{}),
        (Mark 'sw_overlay' 'overlay_shown' @{ kind = 'floating_text'; state = 'on' }),
        (Mark 'sw_micrec' 'microphone_recording' @{}), (Mark 'sw_micidle' 'microphone_idle' @{}),
        (Mark 'sw_useractivity' 'user_activity' @{ activity = 'any' }),
        (Mark 'sw_failedlogin' 'failed_login' @{}),
        (Mark 'sw_weather' 'weather' @{ metric = 'temperature'; mode = 'above'; value = '-100' }),
        (Mark 'sw_recent' 'recent_apps' @{}), (Mark 'sw_powermenu' 'power_menu' @{}),
        (Mark 'sw_btoff' 'bluetooth_off' @{}), (Mark 'sw_bton' 'bluetooth_on' @{}),
        (Mark 'sw_airon' 'airplane_mode_on' @{}), (Mark 'sw_airoff' 'airplane_mode_off' @{}),
        (Mark 'sw_pwron' 'power_connected' @{}), (Mark 'sw_pwroff' 'power_disconnected' @{}),
        (Mark 'sw_st_screen_timeout' 'state_screen_timeout' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_st_auto_brightness' 'state_auto_brightness' @{ mode = 'on' }),
        (Mark 'sw_st_brightness' 'state_brightness' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_st_stay_on' 'state_stay_on' @{ mode = 'on' }),
        (Mark 'sw_st_ambient' 'state_ambient_display' @{ mode = 'on' }),
        (Mark 'sw_st_daydream' 'state_daydream' @{ mode = 'on' }),
        (Mark 'sw_st_battery_saver' 'state_battery_saver' @{ mode = 'on' }),
        (Mark 'sw_st_battery_temp' 'state_battery_temperature' @{ mode = 'above'; level = '30' }),
        (Mark 'sw_st_camera' 'state_camera_in_use' @{ mode = 'on' }),
        (Mark 'sw_st_locked' 'state_device_locked' @{ mode = 'on' }),
        (Mark 'sw_st_in_call' 'state_in_call' @{ mode = 'on' }),
        (Mark 'sw_st_ringer' 'state_ringer_mode' @{ value = 'vibrate' }),
        (Mark 'sw_st_dnd' 'state_priority_mode' @{ value = 'priority' }),
        (Mark 'sw_st_speaker' 'state_speakerphone' @{ mode = 'on' }),
        (Mark 'sw_st_vibrate_ring' 'state_vibrate_when_ringing' @{ mode = 'on' }),
        (Mark 'sw_st_volume' 'state_volume_media' @{ mode = 'above'; level = '70' }),
        (Mark 'sw_st_light' 'state_light_level' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_st_proximity' 'state_proximity' @{ value = 'near' }),
        (Mark 'sw_st_orientation' 'state_orientation' @{ value = 'landscape' }),
        (Mark 'sw_st_face' 'state_face' @{ value = 'down' }),
        (Mark 'sw_st_gps_off' 'state_gps' @{ mode = 'off' }),
        (Mark 'sw_st_location_mode' 'state_location_mode' @{ value = 'off' }),
        (Mark 'sw_st_transport' 'state_network_transport' @{ value = 'none' }),
        (Mark 'sw_st_boot_minutes' 'state_time_since_boot' @{ mode = 'above'; level = '0' }),
        # 阈值在推宏前按「当前本月流量 + 1 MB」填（它是边沿的，启动时就已满足的条件永远不会触发）
        (Mark 'sw_st_data_used' 'state_data_used' @{ mode = 'above'; level = '999999' }),
        (Mark 'sw_st_wifi_off' 'state_wifi_enabled' @{ mode = 'off' }),
        (Mark 'sw_st_autosync' 'state_auto_sync' @{ mode = 'off' }),
        (Mark 'sw_keyboardopen' 'keyboard_open' @{}), (Mark 'sw_keyboardclose' 'keyboard_close' @{}),
        (Mark 'sw_activity' 'app_activity_launched' @{ activity = 'SettingsHomepageActivity' }),
        (Mark 'sw_shake' 'sensor_shake' @{}),
        (Mark 'sw_locale' 'locale_plugin' @{}),
        (Mark 'sw_syslog' 'system_log' @{ text = 'P4LOG' }),
        (Mark 'sw_systemtime' 'system_time_changed' @{}),
        (Mark 'sw_dayofmonth' 'day_of_month' @{ days = $dom4; time = $hmSoon4 }),
        (Mark 'sw_sunrise' 'sunrise_sunset' @{ mode = 'sunset'; offset = '0'; latitude = '39'; longitude = '116' }),
        (Mark 'sw_a11yoff' 'accessibility_disabled' @{}), (Mark 'sw_a11yon' 'accessibility_enabled' @{}),
        (Setter 'p4-open-drawer' @((Act 'open_drawer' @{}))),
        (Setter 'p4-copy-clip' @((Act 'copy_clipboard' @{ text = 'p4-clip' }))),
        (Setter 'p4-set-mode' @((Act 'set_mode' @{ mode = 'p4mode' }))),
        (Setter 'p4-enable-target' @((Act 'set_macro_enabled' @{ macro_id = 'p4-target'; state = 'on' }))),
        (Setter 'p4-disable' @((Act 'disable_macrodroid' @{}))), (Setter 'p4-enable' @((Act 'enable_macrodroid' @{}))),
        (Setter 'p4-run-target' @((Act 'run_macro' @{ macro_id = 'p4-target'; wait = 'true' }))),
        (Setter 'p4-overlay' @((Act 'overlay_floating_text' @{ text = 'p4'; duration = '2' }))),
        (Setter 'p4-rec-start' @((Act 'record_audio' @{ operation = 'start'; path = 'recordings/p4.m4a' }))),
        (Setter 'p4-rec-stop' @((Act 'record_audio' @{ operation = 'stop' }))),
        (Setter 'p4-ringer' @((Act 'ringer_mode' @{ mode = 'vibrate' }))),
        (Setter 'p4-speaker-on' @((Act 'set_speakerphone' @{ state = 'on' }))), (Setter 'p4-speaker-off' @((Act 'set_speakerphone' @{ state = 'off' }))),
        (Setter 'p4-volume' @((Act 'media_volume' @{ level = '80' }))),
        (Setter 'p4-autosync' @((Act 'set_auto_sync' @{ state = 'off' }))),
        (Setter 'p4-autosync-on' @((Act 'set_auto_sync' @{ state = 'on' }))),
        (Setter 'p4-log' @((Act 'log_message' @{ text = 'P4LOG' }))),
        (Setter 'p4-sunset-probe' @((Act 'java_script' @{ script = 'import dev.niza.macrorestore.common.ScheduleCalc; java.time.ZonedDateTime z = ScheduleCalc.INSTANCE.nextSun(39.0, 116.0, false, 0, java.time.ZonedDateTime.now()); String s = "" + z.toInstant().toEpochMilli(); macro.setGlobalVariable("sunset_ms", s); return s;'; variable = 'o'; scope = 'local' }))),
        (Setter 'p4-data-probe' @((Act 'java_script' @{ script = 'import dev.niza.macrorestore.common.SettingIO; String s = "" + SettingIO.INSTANCE.read(appContext, "data_used"); macro.setGlobalVariable("data_mb", s); return s;'; variable = 'o'; scope = 'local' })))
    )
    $timeBefore = [long](Sh 'date +%s')
    # 状态类触发器是边沿的：条件要「从不满足变为满足」才触发。上一轮跑完设备停在了目标值上，再置一次目标值不算变化，
    # 所以启动前先把所有开关类设置复位到基线（关/低），电池温度设 25℃，让后面的刺激都是真正的边沿
    Sh "settings put secure doze_always_on 0; settings put secure screensaver_enabled 0; settings put system vibrate_when_ringing 0; settings put global stay_on_while_plugged_in 0; settings put system screen_brightness_mode 0; settings put global low_power 0; settings put system screen_off_timeout 60000; settings put system screen_brightness 120; dumpsys battery set temp 250; cmd media_session volume --stream 3 --set 5" | Out-Null
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    # 「使用情况访问」是特殊权限（appop GET_USAGE_STATS），adb 直接放行；清单里必须声明 PACKAGE_USAGE_STATS 用户才有授权入口（扫测抓到漏声明）
    Sh "appops set $Pkg GET_USAGE_STATS allow" | Out-Null
    # 先用探针宏读一次本月流量（MB），给「流量高于」触发器设阈值：当前值 + 1
    $probeJson = Join-Path $Work 'macros-p4-probe.json'
    [IO.File]::WriteAllText($probeJson, ([ordered]@{ version = 1; exportedAt = 0; macros = @($macros4 | Where-Object { $_.id -eq 'p4-data-probe' }) } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Sh "run-as $Pkg rm -f files/macros.json" | Out-Null
    Get-Content $probeJson -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "am force-stop $Pkg; am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Start-Sleep 4; Invoke-Macro 'p4-data-probe'; Start-Sleep 2
    $mbText = [regex]::Match((Prefs).Replace('&amp;', '&'), 'name="data_mb">([^<]*)<').Groups[1].Value
    $dataLevel4 = if ($mbText -match '^\d+$') { [int]$mbText + 1 } else { 999999 }
    Write-Output "本月流量当前 $mbText MB → 「流量高于」阈值设为 $dataLevel4 MB"
    $macros4 | Where-Object { $_.id -eq 'sw_st_data_used' } | ForEach-Object { $_.triggers[0].config.level = "$dataLevel4" }
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    $json5 = Join-Path $Work 'macros-phase4.json'
    [IO.File]::WriteAllText($json5, ([ordered]@{ version = 1; exportedAt = 0; macros = $macros4 } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json5 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    # 物理按键要经内核输入设备发（sendevent 需要 adb root）；光线先设低，让「光线高于」是真正的边沿
    Adb @('root') | Out-Null; Start-Sleep 3; Adb @('wait-for-device') | Out-Null
    Adb @('emu', 'sensor', 'set', 'light', '10') | Out-Null
    # 刚开机的模拟器停在锁屏（mCurrentFocus=null）：只 WAKEUP 不滑开的话应用启动在锁屏后面、没有焦点窗口，
    # 注入的 input 事件派发不出去 → ANR「Input dispatching timed out (Application does not have a focused window)」→ 进程被杀
    Sh "appops set $Pkg SYSTEM_ALERT_WINDOW allow; appops set $Pkg WRITE_SETTINGS allow; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS; pm grant $Pkg android.permission.READ_LOGS; cmd notification allow_listener $Pkg/$Pkg.triggers.NotificationMonitor; cmd location set-location-enabled true; svc bluetooth enable; svc wifi enable; input keyevent KEYCODE_WAKEUP; sleep 1; input swipe 540 1800 540 600; sleep 1" | Out-Null
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Enable-A11y
    Start-Sleep 5
    # 应用自己的动作把没有 shell 命令的开关回基线（扬声器关、自动同步开），等状态读数稳定
    Invoke-Macro 'p4-speaker-off'; Invoke-Macro 'p4-autosync-on'
    Start-Sleep 7
    # 环境健康检查：模拟器跑久了 WindowManager 会进入「没有窗口持有焦点」的坏状态（mCurrentFocus=null），
    # 此时系统不再发 TYPE_WINDOW_STATE_CHANGED / TYPE_WINDOWS_CHANGED，应用打开/关闭、指定 Activity、最近任务等全静默失效；只有重启模拟器能恢复
    $focusLine = Sh "dumpsys window | grep -m1 mCurrentFocus"
    if ($focusLine -match 'mCurrentFocus=null') {
        Write-Warning "模拟器焦点状态异常（$focusLine）：窗口状态事件不会派发，注入的 input 会 ANR 并杀掉应用；先尝试再解锁一次"
        Sh 'input keyevent KEYCODE_WAKEUP; input swipe 540 1800 540 600' | Out-Null; Start-Sleep 3
        $focusLine = Sh "dumpsys window | grep -m1 mCurrentFocus"
        if ($focusLine -match 'mCurrentFocus=null') {
            Write-Output '焦点仍为 null（WindowManager 已坏或锁屏没解开），终止本轮，不产出假结果；重启模拟器后再跑'
            Adb @('unroot') | Out-Null
            exit 2
        }
    }
    $inputFocus = Sh "dumpsys input | grep -A1 'FocusedWindows:' | tail -1"
    if ($inputFocus -notmatch 'name=') {
        Write-Output "InputDispatcher 的 FocusedWindows 为空（$inputFocus，input 事件送不到窗口），终止本轮，不产出假结果；重启模拟器后再跑"
        Adb @('unroot') | Out-Null
        exit 2
    }
    $results4 = New-Object System.Collections.Generic.List[object]
    $checks4 = @(
        @{ id = 'sw_keypressed'; do = { Sh 'sendevent /dev/input/event1 1 115 1; sendevent /dev/input/event1 0 0 0; sleep 0.2; sendevent /dev/input/event1 1 115 0; sendevent /dev/input/event1 0 0 0' | Out-Null }; wait = 3; note = '内核输入设备发物理音量+ 键（adb shell input 注入的事件不经过无障碍按键过滤；需 adb root）' }
        @{ id = 'sw_shortcut'; do = { Sh "am start -n $Pkg/.ui.ShortcutRunActivity --es macro_id sw_shortcut" | Out-Null }; wait = 3; note = '桌面快捷方式入口 ShortcutRunActivity' }
        @{ id = 'sw_share'; do = { Sh "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT p4share -n $Pkg/.triggers.ShareReceiverActivity" | Out-Null }; wait = 3; note = '分享文本到本应用' }
        @{ id = 'sw_link'; do = { Sh "am start -a android.intent.action.VIEW -d https://example.com/p4 -n $Pkg/.triggers.ShareReceiverActivity" | Out-Null }; wait = 3; note = '打开链接到本应用' }
        @{ id = 'sw_fileopen'; do = { Sh "am start -a android.intent.action.VIEW -d content://settings/system -n $Pkg/.triggers.ShareReceiverActivity" | Out-Null }; wait = 3; note = '打开 content:// 文件到本应用' }
        @{ id = 'sw_nfctag'; do = { Sh "am start -a android.nfc.action.NDEF_DISCOVERED -d macrorestore://tag/p4 -n $Pkg/.triggers.NfcTagActivity" | Out-Null }; wait = 3; note = 'NFC 标签 Intent' }
        @{ id = 'sw_draweropen'; do = { Invoke-Macro 'p4-open-drawer' }; wait = 3; note = 'open_drawer 动作' }
        @{ id = 'sw_drawerclose'; do = { Sh 'input keyevent KEYCODE_BACK' | Out-Null }; wait = 3; note = '返回关掉抽屉' }
        @{ id = 'sw_settingchanged'; do = { Sh 'settings put system screen_brightness 123' | Out-Null }; wait = 3; note = 'settings put system screen_brightness' }
        @{ id = 'sw_clipboard'; do = { Invoke-Macro 'p4-copy-clip' }; wait = 3; note = 'copy_clipboard 动作' }
        @{ id = 'sw_mode'; do = { Invoke-Macro 'p4-set-mode' }; wait = 3; note = 'set_mode 动作' }
        @{ id = 'sw_macroenabled'; do = { Invoke-Macro 'p4-enable-target' }; wait = 3; note = 'set_macro_enabled 启用 p4-target' }
        @{ id = 'sw_invokemacro'; do = { Invoke-Macro 'p4-run-target' }; wait = 3; note = 'run_macro 调用 p4-target' }
        @{ id = 'sw_invokedby'; do = { Sh "am broadcast -a dev.niza.macrorestore.INVOKE_MACRO -n $Pkg/.triggers.IntentReceiver --es macro_id sw_invokedby --es source intent" | Out-Null }; wait = 3; note = 'INVOKE_MACRO 广播' }
        @{ id = 'sw_overlay'; do = { Invoke-Macro 'p4-overlay' }; wait = 3; note = 'overlay_floating_text 动作' }
        @{ id = 'sw_micrec'; do = { Invoke-Macro 'p4-rec-start' }; wait = 3; note = 'record_audio start' }
        @{ id = 'sw_micidle'; do = { Invoke-Macro 'p4-rec-stop' }; wait = 3; note = 'record_audio stop' }
        @{ id = 'sw_syslog'; do = { Invoke-Macro 'p4-log' }; wait = 3; note = 'log_message 动作' }
        @{ id = 'sw_mcp'; do = { & $Adb forward tcp:18089 tcp:8089 | Out-Null; try { $script:mcpBody = (Invoke-WebRequest -Uri 'http://127.0.0.1:18089/mcp' -Method Post -ContentType 'application/json' -Body '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"p4_tool","arguments":{}}}' -TimeoutSec 20).Content } catch { $script:mcpBody = "ERR $($_.Exception.Message)" } }; wait = 3; note = 'MCP tools/call' }
        @{ id = 'sw_recent'; do = { Sh 'input keyevent KEYCODE_APP_SWITCH' | Out-Null }; wait = 3; note = '最近任务键'; after = { Sh 'input keyevent KEYCODE_BACK' | Out-Null }; env = '环境限制：Android 12 的最近任务在 Launcher3（Quickstep），没有 SystemUI 的 RecentsActivity 窗口事件；MacroDroid 同样只认 SystemUI 的 Recents' }
        # 这台模拟器上长按电源键是「睡眠/唤醒切换」（没有 GlobalActions 全局操作菜单），刺激后屏幕是灭的，必须亮屏解锁，否则后面的界面类检查全在灭屏下进行
        @{ id = 'sw_powermenu'; do = { Sh 'input keyevent KEYCODE_WAKEUP; input keyevent --longpress KEYCODE_POWER' | Out-Null }; wait = 3; note = '长按电源键'; after = { Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 1; Sh 'input swipe 540 1800 540 600' | Out-Null }; env = '环境限制：模拟器 input --longpress KEYCODE_POWER 是睡眠/唤醒切换，不弹全局操作菜单（GlobalActions 窗口）' }
        @{ id = 'sw_shake'; do = { Adb @('emu', 'sensor', 'set', 'acceleration', '0:0:25') | Out-Null }; wait = 3; note = '加速度模长 25'; after = { Adb @('emu', 'sensor', 'set', 'acceleration', '0:9.81:0') | Out-Null } }
        @{ id = 'sw_activity'; do = { Sh 'input keyevent KEYCODE_WAKEUP; input swipe 540 1800 540 600; am force-stop com.android.settings' | Out-Null; Start-Sleep 1; Sh 'am start -W -n com.android.settings/.homepage.SettingsHomepageActivity' | Out-Null }; wait = 3; note = '先亮屏解锁、强制停止设置，再打开 SettingsHomepageActivity（灭屏时 am start 能启动但窗口事件不派发；设置已在搜索页时直接 am start 只把旧任务拉到前台）'; after = { Sh 'input keyevent KEYCODE_HOME' | Out-Null } }
        @{ id = 'sw_keyboardopen'; do = { Sh 'am start -a android.settings.SETTINGS' | Out-Null; Start-Sleep 3; Sh 'input tap 540 700' | Out-Null }; wait = 3; note = '点设置首页搜索框（540,700）弹键盘' }
        @{ id = 'sw_keyboardclose'; do = { Sh 'input keyevent KEYCODE_BACK' | Out-Null }; wait = 2; note = '返回收键盘'; after = { Sh 'input keyevent KEYCODE_HOME' | Out-Null } }
        @{ id = 'sw_locale'; do = { Sh "am broadcast -a com.twofortyfouram.locale.intent.action.FIRE_SETTING -n $Pkg/.triggers.LocalePluginReceiver" | Out-Null }; wait = 3; note = 'Locale/Tasker FIRE_SETTING 广播' }
        @{ id = 'sw_btoff'; do = { Sh 'svc bluetooth disable' | Out-Null }; wait = 5; note = '关蓝牙' }
        @{ id = 'sw_bton'; do = { Sh 'svc bluetooth enable' | Out-Null }; wait = 5; note = '开蓝牙' }
        @{ id = 'sw_airon'; do = { Sh 'cmd connectivity airplane-mode enable' | Out-Null }; wait = 6; note = '开飞行模式' }
        @{ id = 'sw_airoff'; do = { Sh 'cmd connectivity airplane-mode disable' | Out-Null }; wait = 8; note = '关飞行模式' }
        @{ id = 'sw_pwron'; do = { Sh 'dumpsys battery unplug' | Out-Null; Start-Sleep 3; Sh 'dumpsys battery set ac 1; dumpsys battery set status 2' | Out-Null }; wait = 4; note = '先 dumpsys battery unplug 再 set ac 1 + status 2（模拟器默认已接 AC，不先拔掉就不是边沿）'; after = { Sh 'dumpsys battery reset' | Out-Null } }
        @{ id = 'sw_pwroff'; do = { Sh 'dumpsys battery unplug' | Out-Null }; wait = 3; note = 'dumpsys battery unplug'; after = { Sh 'dumpsys battery reset' | Out-Null } }
        @{ id = 'sw_systemtime'; do = { $t = [long](Sh 'date +%s') * 1000 + 60000; Sh "cmd alarm set-time $t" | Out-Null }; wait = 4; note = 'cmd alarm set-time（+60 秒）' }
        @{ id = 'sw_st_screen_timeout'; do = { Sh 'settings put system screen_off_timeout 120000' | Out-Null }; wait = 3; note = 'screen_off_timeout 120 s' }
        @{ id = 'sw_st_auto_brightness'; do = { Sh 'settings put system screen_brightness_mode 1' | Out-Null }; wait = 3; note = '自动亮度开' }
        @{ id = 'sw_st_brightness'; do = { Sh 'settings put system screen_brightness 222' | Out-Null }; wait = 3; note = '亮度 222' }
        @{ id = 'sw_st_stay_on'; do = { Sh 'settings put global stay_on_while_plugged_in 3' | Out-Null }; wait = 3; note = '充电时保持唤醒' }
        @{ id = 'sw_st_ambient'; do = { Sh 'settings put secure doze_always_on 0' | Out-Null; Start-Sleep 6; Sh 'settings put secure doze_always_on 1' | Out-Null }; wait = 4; note = 'doze_always_on 0（等开关轮询读到基线）→ 1'; after = { Sh 'settings put secure doze_always_on 0' | Out-Null } }
        @{ id = 'sw_st_daydream'; do = { Sh 'settings put secure screensaver_enabled 1' | Out-Null }; wait = 3; note = '屏保开' }
        @{ id = 'sw_st_battery_saver'; do = { Sh 'cmd power set-mode 1' | Out-Null }; wait = 5; note = '省电模式开'; after = { Sh 'cmd power set-mode 0' | Out-Null }; env = '环境限制：API 31 模拟器上 cmd power set-mode、settings put global low_power、自动省电阈值都不改 PowerManager.isPowerSaveMode（已逐个验证）；读数与 MacroDroid 一样走 isPowerSaveMode' }
        @{ id = 'sw_st_battery_temp'; do = { Sh 'dumpsys battery set temp 250' | Out-Null; Start-Sleep 2; Sh 'dumpsys battery set temp 350' | Out-Null }; wait = 4; note = '电池温度 25℃ → 35℃（读数已除以 10 为摄氏度；阈值 30；ACTION_BATTERY_CHANGED 即重评）'; after = { Sh 'dumpsys battery reset' | Out-Null } }
        @{ id = 'sw_st_camera'; do = { Sh 'am start -a android.media.action.STILL_IMAGE_CAMERA' | Out-Null }; wait = 5; note = '打开相机'; after = { Sh 'input keyevent KEYCODE_HOME' | Out-Null }; env = '环境限制：模拟器 camera2 HAL 打不开相机，CameraManager.AvailabilityCallback 不回调' }
        # 设备已锁定读的是 KeyguardManager.isKeyguardLocked（= MacroDroid 的 inKeyguardRestrictedInputMode）：没有安全锁时灭屏后为 false，所以要先设 PIN
        @{ id = 'sw_st_locked'; do = { Sh 'locksettings set-pin 1234' | Out-Null; Start-Sleep 6; Sh 'input keyevent KEYCODE_SLEEP' | Out-Null }; wait = 7; note = '设 PIN 1234（等开关轮询读到基线 off）→ 灭屏（开关类 5 秒轮询，等 7 秒）'; after = { Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 2; Sh 'input text 1234; input keyevent 66' | Out-Null; Start-Sleep 2; Sh 'locksettings clear --old 1234' | Out-Null } }
        @{ id = 'sw_st_in_call'; do = { Adb @('emu', 'gsm', 'call', '5551234') | Out-Null; Start-Sleep 3; Adb @('emu', 'gsm', 'accept', '5551234') | Out-Null }; wait = 4; note = '接听来电（摘机）'; after = { Adb @('emu', 'gsm', 'cancel', '5551234') | Out-Null } }
        @{ id = 'sw_st_dnd'; do = { Sh 'cmd notification set_dnd priority' | Out-Null }; wait = 4; note = '勿扰：仅优先'; after = { Sh 'cmd notification set_dnd off' | Out-Null } }
        @{ id = 'sw_st_vibrate_ring'; do = { Sh 'settings put system vibrate_when_ringing 1' | Out-Null }; wait = 3; note = '响铃时振动开' }
        @{ id = 'sw_st_light'; do = { Adb @('emu', 'sensor', 'set', 'light', '0') | Out-Null; Start-Sleep 5; Adb @('emu', 'sensor', 'set', 'light', '400') | Out-Null }; wait = 5; note = '光线 0 → 400 lux（刺激前先回基线 0，无论启动时是几都构成边沿；等 5 秒让传感器事件送达）' }
        # 基线值要和设备当前值不同才会有传感器事件：首个读数（previous=null）按设计不派发，没有基线就没有边沿
        @{ id = 'sw_st_proximity'; do = { Adb @('emu', 'sensor', 'set', 'proximity', '10') | Out-Null; Start-Sleep 3; Adb @('emu', 'sensor', 'set', 'proximity', '0') | Out-Null }; wait = 4; note = '距离 10 cm（远）→ 0 cm（近）'; after = { Adb @('emu', 'sensor', 'set', 'proximity', '5') | Out-Null } }
        @{ id = 'sw_st_orientation'; do = { Adb @('emu', 'sensor', 'set', 'acceleration', '9.81:0:0') | Out-Null }; wait = 4; note = '竖放 → 横放（传感器事件到达即重评）' }
        @{ id = 'sw_st_face'; do = { Adb @('emu', 'sensor', 'set', 'acceleration', '0:0:-9.81') | Out-Null }; wait = 4; note = '屏幕朝下'; after = { Adb @('emu', 'sensor', 'set', 'acceleration', '0:9.81:0') | Out-Null } }
        @{ id = 'sw_st_gps_off'; do = { Sh 'cmd location set-location-enabled false' | Out-Null }; wait = 4; note = '定位总开关关'; after = { Sh 'cmd location set-location-enabled true' | Out-Null } }
        @{ id = 'sw_st_location_mode'; do = { Sh 'settings put secure location_mode 0' | Out-Null }; wait = 4; note = 'location_mode 0' }
        @{ id = 'sw_st_transport'; do = { Sh 'cmd connectivity airplane-mode enable' | Out-Null }; wait = 6; note = '飞行模式（网络类型变 none）'; after = { Sh 'cmd connectivity airplane-mode disable' | Out-Null } }
        @{ id = 'sw_st_wifi_off'; do = { Sh 'svc wifi disable' | Out-Null }; wait = 6; note = 'WiFi 关'; after = { Sh 'svc wifi enable' | Out-Null } }
        @{ id = 'sw_st_ringer'; do = { Invoke-Macro 'p4-ringer' }; wait = 3; note = 'ringer_mode 动作 → 振动' }
        @{ id = 'sw_st_speaker'; do = { Invoke-Macro 'p4-speaker-on' }; wait = 3; note = 'set_speakerphone 动作开'; after = { Invoke-Macro 'p4-speaker-off' }; env = '环境限制：API 31 模拟器 AudioManager.isSpeakerphoneOn 卡在 true（无通话时 setSpeakerphoneOn(false) 不生效，基线回不去）' }
        @{ id = 'sw_st_volume'; do = { Invoke-Macro 'p4-volume' }; wait = 3; note = 'media_volume 80%' }
        @{ id = 'sw_st_autosync'; do = { Invoke-Macro 'p4-autosync' }; wait = 3; note = 'set_auto_sync 关' }
        @{ id = 'sw_st_boot_minutes'; do = {}; wait = 0; note = '轮询：开机分钟数 > 0' }
        @{ id = 'sw_st_data_used'; do = { Sh "(printf 'GET /ubuntu/ls-lR.gz HTTP/1.0\r\nHost: mirrors.aliyun.com\r\nUser-Agent: Mozilla/5.0 curl/8.5.0\r\n\r\n'; sleep 2) | nc -w 30 mirrors.aliyun.com 80 | head -c 6000000" | Out-Null }; wait = 0; note = "阿里云镜像 HTTP 拉 6 MB（阈值 = 启动时本月流量 + 1 MB = $dataLevel4；等分钟轮询）" }
    )
    foreach ($c in $checks4) {
        & $c.do
        Start-Sleep $c.wait
        if ($c.after) { & $c.after }
        $results4.Add([pscustomobject]@{ 触发器 = $c.id; 刺激 = $c.note; 结果 = $(if (Fired $c.id) { '触发' } else { '未触发' }); 备注 = $(if ($c.env) { $c.env } else { '' }) })
    }
    # 数值类状态触发器靠每分钟的轮询/state_tick 发现变化，等一轮再看
    Write-Output '等待轮询周期（70 秒）让数值类状态触发器评估…'
    Start-Sleep 70
    foreach ($r in $results4) { if ($r.触发器 -like 'sw_st_*' -and $r.结果 -eq '未触发') { $r.结果 = $(if (Fired $r.触发器) { '触发' } else { '未触发' }) } }
    # 引擎暂停→恢复：恢复时派发 engine_paused_changed(enabled=true)
    Invoke-Macro 'p4-disable'; Start-Sleep 1; Invoke-Macro 'p4-enable'; Start-Sleep 3
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_engineenabled'; 刺激 = 'disable_macrodroid → enable_macrodroid'; 结果 = $(if (Fired 'sw_engineenabled') { '触发' } else { '未触发' }); 备注 = '' })
    # 应用启动完成：重启应用（a11y 要重新绑定）
    Sh "am force-stop $Pkg; am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Enable-A11y; Start-Sleep 5
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_appstarted'; 刺激 = '强制停止后重新启动应用'; 结果 = $(if (Fired 'sw_appstarted') { '触发' } else { '未触发' }); 备注 = '' })
    # 活动识别 / 天气：启动后 10–25 秒才有结果
    Start-Sleep 25
    foreach ($id in 'sw_useractivity', 'sw_weather') { $results4.Add([pscustomobject]@{ 触发器 = $id; 刺激 = '启动后等 25 秒（活动识别回调 / 天气拉取）'; 结果 = $(if (Fired $id) { '触发' } else { '未触发' }); 备注 = '' }) }
    # 每月某日：先等到排定时刻（要在后面的重启应用之前，force-stop 会取消闹钟）
    $nowDev = [datetime]::ParseExact((Sh 'date +%H:%M:%S'), 'HH:mm:ss', $null)
    $targetDev = [datetime]::ParseExact($hmSoon4, 'HH:mm', $null).AddSeconds(40)
    $waitSec = [int]($targetDev - $nowDev).TotalSeconds
    if ($waitSec -gt 0 -and $waitSec -lt 180) { Write-Output "等待每月某日触发器：$waitSec 秒"; Start-Sleep $waitSec }
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_dayofmonth'; 刺激 = "排定 $hmSoon4（今天 $($dom4) 号）"; 结果 = $(if (Fired 'sw_dayofmonth') { '触发' } else { '未触发' }); 备注 = '' })
    # 解锁失败：设为设备管理器 + 设 PIN，输错一次 → ACTION_PASSWORD_FAILED
    # （设备管理器策略里必须声明 <watch-login/>，系统才给这个管理员投递 PASSWORD_FAILED——扫测抓到漏声明，MacroDroid 同样声明了它）
    $dpmOut = Sh "dpm set-active-admin $Pkg/.triggers.AdminReceiver; locksettings set-pin 1234"
    Sh 'input keyevent KEYCODE_SLEEP' | Out-Null; Start-Sleep 2; Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 2; Sh 'input swipe 540 1800 540 600' | Out-Null; Start-Sleep 2
    Sh 'input text 0000; input keyevent 66' | Out-Null; Start-Sleep 4
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_failedlogin'; 刺激 = '设备管理器 + PIN 1234，输错 0000'; 结果 = $(if (Fired 'sw_failedlogin') { '触发' } else { '未触发' }); 备注 = "dpm/locksettings 输出：$($dpmOut -replace '\s+', ' ')" })
    Sh 'input text 1234; input keyevent 66' | Out-Null; Start-Sleep 2; Sh 'locksettings clear --old 1234' | Out-Null; Sh "dpm remove-active-admin $Pkg/.triggers.AdminReceiver" | Out-Null
    # 日出/日落：让应用自己用 ScheduleCalc.nextSun 算出下一次日落（写到全局变量 sunset_ms），再把偏移改成「90 秒后」重新推宏。
    # 原来从 dumpsys alarm 里取「最晚的一条闹钟」当日落——那其实是每月某日重排到下月的闹钟（设备 UTC 23:00 = 本机 07:00），偏移算成了 -44617 分钟。
    Invoke-Macro 'p4-sunset-probe'; Start-Sleep 2
    $sunsetText = [regex]::Match((Prefs), 'name="sunset_ms">([^<]*)<').Groups[1].Value
    $sunsetMs = if ($sunsetText -match '^\d+$') { [long]$sunsetText } else { 0 }
    if ($sunsetMs) {
        $nowMs = [long](Sh 'date +%s') * 1000
        $offset = [int][math]::Floor(($nowMs + 90000 - $sunsetMs) / 60000)
        $macros4 | Where-Object { $_.id -eq 'sw_sunrise' } | ForEach-Object { $_.triggers[0].config.offset = "$offset" }
        [IO.File]::WriteAllText($json5, ([ordered]@{ version = 1; exportedAt = 0; macros = $macros4 } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
        Get-Content $json5 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
        Sh "am force-stop $Pkg; am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Enable-A11y
        Write-Output "下一次日落 $([DateTimeOffset]::FromUnixTimeMilliseconds($sunsetMs).ToLocalTime().ToString('MM-dd HH:mm:ss'))（本机时区），设备 $(Sh 'date +%H:%M:%S')，偏移改为 $offset 分钟 → 约 90 秒后到点"
        Start-Sleep 110
        $results4.Add([pscustomobject]@{ 触发器 = 'sw_sunrise'; 刺激 = "日落时刻 + 偏移 $offset 分钟（约 90 秒后）"; 结果 = $(if (Fired 'sw_sunrise') { '触发' } else { '未触发' }); 备注 = 'nextSun 由应用自算并写全局变量，不再从 dumpsys alarm 猜' })
    } else {
        $results4.Add([pscustomobject]@{ 触发器 = 'sw_sunrise'; 刺激 = '探针没算出日落时刻'; 结果 = '未验证'; 备注 = '' })
    }
    # 无障碍开关（放最后：关掉会影响其他监听）
    Sh "settings put secure accessibility_enabled 0; settings put secure enabled_accessibility_services null" | Out-Null; Start-Sleep 4
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_a11yoff'; 刺激 = '关闭无障碍服务'; 结果 = $(if (Fired 'sw_a11yoff') { '触发' } else { '未触发' }); 备注 = '' })
    Enable-A11y
    $results4.Add([pscustomobject]@{ 触发器 = 'sw_a11yon'; 刺激 = '重新开启无障碍服务'; 结果 = $(if (Fired 'sw_a11yon') { '触发' } else { '未触发' }); 备注 = '' })
    Write-Output ''
    $results4 | Format-Table -AutoSize | Out-String -Width 160
    $results4 | Export-Csv -Encoding UTF8 (Join-Path $Work 'phase4-results.csv')
    $missing4 = @($results4 | Where-Object { $_.结果 -ne '触发' })
    "未触发 $($missing4.Count)/$($results4.Count)：$(($missing4 | ForEach-Object { $_.触发器 }) -join ', ')"
    Write-Output "MCP 应答：$script:mcpBody"
    $prefs4 = (Prefs).Replace('&#10;', "`n")
    $errs4 = [regex]::Match($prefs4, 'name="errs">([^<]*)<').Groups[1].Value
    if ($errs4.Trim()) { Write-Output '--- 本批 ✗ 日志 ---'; Write-Output $errs4.Trim() }
    # 恢复系统状态
    Sh "settings put system screen_brightness 120; settings put system screen_brightness_mode 0; settings put system screen_off_timeout 60000; settings put global stay_on_while_plugged_in 0; settings put secure doze_always_on 0; settings put secure screensaver_enabled 0; settings put system vibrate_when_ringing 0; settings put secure location_mode 3; cmd power set-mode 0; dumpsys battery reset; cmd notification set_dnd off; svc bluetooth enable; svc wifi enable; cmd location set-location-enabled true; locksettings clear --old 1234; input keyevent KEYCODE_HOME" | Out-Null
    Sh "cmd alarm set-time $($timeBefore * 1000)" | Out-Null
    Adb @('unroot') | Out-Null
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
    @{ id = 'sw_power2'; do = { Sh 'input keyevent 26; input keyevent 26' | Out-Null }; wait = 2; note = '连按电源键 2 次'; after = { Unlock-Device '1234' } }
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
    @{ id = 'sw_appopened'; do = { Unlock-Device '1234'; Sh 'am start -W -a android.settings.SETTINGS' | Out-Null }; wait = 3; note = '打开设置（先解锁：前面的灭屏/电源键步骤后锁屏带 PIN 一直挡着）' }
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

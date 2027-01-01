param(
    [string]$Adb = 'D:\Codex\tools\android-sdk\platform-tools\adb.exe',
    [string]$Pkg = 'dev.niza.macrorestore',
    [string]$Apk = (Join-Path $PSScriptRoot '..\app\build\outputs\apk\debug\app-debug.apk'),
    [string]$Work = 'D:\Codex\work\macrorestore-sweep',
    [switch]$SkipSetup,
    [switch]$Phase2,
    [switch]$Phase3,
    [switch]$Phase4,
    [switch]$Phase5,
    [switch]$Phase6,
    [switch]$StartupAudit,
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
# 注销设备管理器：`dpm remove-active-admin` 对非 testOnly 管理器是空操作（shell 无权删别人的管理员，2027-01-01 实测 dumpsys device_policy 里一直是启用的），
# 只有应用自己能调 DevicePolicyManager.removeActiveAdmin——用「运行 Java 代码」动作在应用进程里执行。
$dpmRemoveScript = 'android.app.admin.DevicePolicyManager dpm = (android.app.admin.DevicePolicyManager) appContext.getSystemService(android.content.Context.DEVICE_POLICY_SERVICE);' + "`n" +
    'dpm.removeActiveAdmin(new android.content.ComponentName(appContext, dev.niza.macrorestore.triggers.AdminReceiver.class));' + "`n" + 'return "removed";'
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
function Ui-HasFocus { $f = Sh "dumpsys window | grep -m1 mCurrentFocus"; return ($f -notmatch 'mCurrentFocus=null') }
function Assert-DeviceHealthy([string]$stage) {
    $focusLine = Sh "dumpsys window | grep -m1 mCurrentFocus"
    if ($focusLine -match 'mCurrentFocus=null') { Write-Output "[$stage] 焦点为 null（$focusLine），终止本轮，不产出假结果；重启模拟器后再跑"; Adb @('unroot') | Out-Null; exit 2 }
    $inputFocus = Sh "dumpsys input | grep -A1 'FocusedWindows:' | tail -1"
    if ($inputFocus -notmatch 'name=') { Write-Output "[$stage] InputDispatcher 的 FocusedWindows 为空（$inputFocus），终止本轮，不产出假结果；重启模拟器后再跑"; Adb @('unroot') | Out-Null; exit 2 }
}
# uiautomator 找节点（text= 或 content-desc= 精确匹配）并点中心；返回是否点到
function Ui-Tap([string]$attr, [string]$value, [int]$times = 1) {
    Sh 'uiautomator dump /sdcard/ui.xml >/dev/null 2>&1' | Out-Null
    $xml = (Sh 'cat /sdcard/ui.xml') -join ''
    $esc = [regex]::Escape($value)
    $m = [regex]::Match($xml, "<node[^>]*$attr=`"$esc`"[^>]*?bounds=`"\[(\d+),(\d+)\]\[(\d+),(\d+)\]`"")
    if (-not $m.Success) { return $false }
    $x = [int](([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2); $y = [int](([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2)
    for ($i = 0; $i -lt $times; $i++) { Sh "input tap $x $y" | Out-Null; Start-Sleep -Milliseconds 400 }
    return $true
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
        (Setter 'p4-dpm-remove' @((Act 'java_script' @{ script = $dpmRemoveScript }))),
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
    Sh 'input text 1234; input keyevent 66' | Out-Null; Start-Sleep 2; Sh 'locksettings clear --old 1234' | Out-Null
    Invoke-Macro 'p4-dpm-remove'; Start-Sleep 2   # 应用自己注销设备管理器（dpm remove-active-admin 是空操作）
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


if ($Phase6) {
    # 第十五批：100 种约束逐个在设备上验证。每种约束两个宏：应满足 / 应不满足，宏级约束 + 「运行 Java 代码」写全局变量 cs_<名>=yes；
    # 用 INVOKE_MACRO 调用（走 launchMacroById → executeMacro，宏级约束照常检查），在对应状态下各调用一次，最后读变量判定。
    # 状态类 59 种按探针读到的当前值自动判定（开关建开/关两个变体、多值每个取值一个、数值「低于极大/高于极大」）；其余 41 种手写配置 + 刺激。
    $Work = 'D:\Codex\work\macrorestore-sweep6'
    New-Item -ItemType Directory -Force -Path $Work | Out-Null
    $catalogPath = Join-Path $PSScriptRoot '..\app\build\catalog\catalog.json'
    if (-not (Test-Path $catalogPath)) { throw "找不到 $catalogPath，先跑 gradle :app:testDebugUnitTest --tests CatalogExportTest" }
    $catalog = Get-Content $catalogPath -Raw | ConvertFrom-Json
    function Cons([string]$typeId, [hashtable]$config) { return [ordered]@{ guid = [guid]::NewGuid().ToString('N').Substring(0, 8); typeId = $typeId; enabled = $true; config = $config } }
    function CMacro([string]$id, [string]$typeId, [hashtable]$config) {
        return [ordered]@{
            id = $id; name = $id; enabled = $true
            triggers = @([ordered]@{ guid = 'g1'; typeId = 'manual'; enabled = $true; config = @{} })
            constraints = @(Cons $typeId $config)
            actions = @(Act 'java_script' @{ script = "macro.setGlobalVariable(`"$id`", `"yes`");`n`"ok`";"; variable = 'o'; scope = 'local' })
        }
    }
    function Invoke-Cs([string]$id) { Invoke-Macro $id; Start-Sleep -Milliseconds 1200 }
    $results6 = New-Object System.Collections.Generic.List[object]
    function Check([string]$typeId, [string]$satId, [string]$unsatId, [string]$note = '') {
        $sat = [bool](Fired $satId); $unsat = [bool](Fired $unsatId)
        $verdict = if ($sat -and -not $unsat) { '通过' } elseif (-not $sat -and -not $unsat) { '✗ 应满足的没触发' } else { '✗ 应不满足的触发了' }
        $results6.Add([pscustomobject]@{ 约束 = $typeId; 应满足 = $satId.Replace('cs_', ''); 应不满足 = $unsatId.Replace('cs_', ''); 满足时触发 = $sat; 不满足时触发 = $unsat; 结果 = $verdict; 备注 = $note })
    }
    function Check-Sat([string]$typeId, [string]$satId, [string]$note) {
        $sat = [bool](Fired $satId)
        $results6.Add([pscustomobject]@{ 约束 = $typeId; 应满足 = $satId.Replace('cs_', ''); 应不满足 = '（模拟器造不出不满足态）'; 满足时触发 = $sat; 不满足时触发 = '-'; 结果 = $(if ($sat) { '通过（仅验满足）' } else { '✗ 应满足的没触发' }); 备注 = $note })
    }
    function Check-Unsat([string]$typeId, [string]$unsatId, [string]$note) {
        $unsat = [bool](Fired $unsatId)
        $results6.Add([pscustomobject]@{ 约束 = $typeId; 应满足 = '（模拟器造不出满足态）'; 应不满足 = $unsatId.Replace('cs_', ''); 满足时触发 = '-'; 不满足时触发 = $unsat; 结果 = $(if ($unsat) { '✗ 应不满足的触发了' } else { '通过（仅验不满足）' }); 备注 = $note })
    }
    $now = [datetime]::ParseExact((Sh 'date +%H:%M'), 'HH:mm', $null)
    $hm = { param($d) $d.ToString('HH:mm') }
    $dow = [int](Sh 'date +%u'); $dom = [int](Sh 'date +%d'); $mon = [int](Sh 'date +%m')
    $other = { param($v, $max) if ($v -ge $max) { 1 } else { $v + 1 } }
    $victim6 = (Sh "pm list packages --user 0 | grep -E 'calculator|soundrecorder|deskclock' | head -1").Replace('package:', '')
    $probe = 'java.util.List all = dev.niza.macrorestore.common.SettingSpecs.INSTANCE.getAll(); StringBuilder sb = new StringBuilder(); for (int i = 0; i < all.size(); i++) { dev.niza.macrorestore.common.SettingSpec s = (dev.niza.macrorestore.common.SettingSpec) all.get(i); String v = dev.niza.macrorestore.common.SettingIO.INSTANCE.read(appContext, s.getId()); sb.append(s.getId()).append("=").append(v == null ? "null" : v).append("\n"); } sb.append("daytime=").append(dev.niza.macrorestore.common.ScheduleCalc.INSTANCE.isDaytime(39.0, 116.0, java.time.ZonedDateTime.now())).append("\n"); java.util.List cells = ((android.telephony.TelephonyManager) appContext.getSystemService("phone")).getAllCellInfo(); for (int i = 0; cells != null && i < cells.size(); i++) { android.telephony.CellInfo ci = (android.telephony.CellInfo) cells.get(i); if (ci.isRegistered()) { sb.append("cell=").append(ci.getClass().getSimpleName()).append(":").append(ci.getCellIdentity()).append("\n"); } } macro.setGlobalVariable("csprobe", sb.toString()); return "ok";'
    $macros6 = New-Object System.Collections.Generic.List[object]
    # 辅助宏：被约束引用/制造状态的
    $macros6.Add((Setter 'cs-longrun' @((Act 'wait' @{ duration = '8'; unit = 'seconds' }))))
    $macros6.Add([ordered]@{ id = 'cs-enabled'; name = 'cs-enabled'; enabled = $true; triggers = @(); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-disabled'; name = 'cs-disabled'; enabled = $false; triggers = @(); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-cat-on'; name = 'cs-cat-on'; category = 'csA'; enabled = $true; triggers = @(); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-cat-off'; name = 'cs-cat-off'; category = 'csB'; enabled = $false; triggers = @(); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-trigen'; name = 'cs-trigen'; enabled = $true; triggers = @([ordered]@{ guid = 'tg1'; typeId = 'manual'; enabled = $true; config = @{} }, [ordered]@{ guid = 'tg2'; typeId = 'manual'; enabled = $false; config = @{} }); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-never'; name = 'cs-never'; enabled = $true; triggers = @(); actions = @() })
    $macros6.Add([ordered]@{ id = 'cs-never2'; name = 'cs-never2'; enabled = $true; triggers = @(); actions = @() })
    $macros6.Add((Setter 'cs-clip' @((Act 'copy_clipboard' @{ text = 'SweepClip42' }))))
    $macros6.Add((Setter 'cs-notif' @((Act 'notification' @{ title = 'MRConstraintNotif'; text = 'cs'; id = '6101' }))))
    $macros6.Add((Setter 'cs-mode-set' @((Act 'set_mode' @{ mode = 'home' }))))
    $macros6.Add((Setter 'cs-mode-clear' @((Act 'set_mode' @{ mode = '' }))))
    $macros6.Add((Setter 'cs-speak' @((Act 'speak' @{ text = 'This is a deliberately long sentence used by the constraint sweep to keep the text to speech engine busy for a while, so that the music active and speaking text constraints can be evaluated while the engine is still talking about several things.' }))))
    $macros6.Add((Setter 'cs-sw-start' @((Act 'stopwatch' @{ name = 'default'; operation = 'start' }))))
    $macros6.Add((Setter 'cs-sw-reset' @((Act 'stopwatch' @{ name = 'default'; operation = 'reset' }))))
    $macros6.Add((Setter 'cs-rec-start' @((Act 'record_audio' @{ operation = 'start'; path = 'recordings/cs.m4a' }))))
    $macros6.Add((Setter 'cs-rec-stop' @((Act 'record_audio' @{ operation = 'stop' }))))
    $macros6.Add((Setter 'cs-fab-on' @((Act 'overlay_floating_button' @{ macro_id = 'cs-never'; label = 'MR'; state = 'on' }))))
    $macros6.Add((Setter 'cs-fab-off' @((Act 'overlay_floating_button' @{ state = 'off' }))))
    $macros6.Add((Setter 'cs-circle-on' @((Act 'camera_circle' @{ state = 'show' }))))
    $macros6.Add((Setter 'cs-circle-off' @((Act 'camera_circle' @{ state = 'clear' }))))
    $macros6.Add((Setter 'cs-drawer' @((Act 'open_drawer' @{}))))
    $macros6.Add((Setter 'cs-probe' @((Act 'java_script' @{ script = $probe; variable = 'o'; scope = 'local' }))))
    # ---- 状态类：每个变体一个宏，按探针值判定 ----
    $stateSpecs = @($catalog.constraints | Where-Object { $_.typeId -like 'state_*' })
    foreach ($spec in $stateSpecs) {
        $modeField = $spec.fields | Where-Object { $_.key -eq 'mode' -and $_.options -and (@($_.options | ForEach-Object { $_[0] }) -contains 'on') } | Select-Object -First 1
        $valueField = $spec.fields | Where-Object { $_.key -eq 'value' } | Select-Object -First 1
        if ($modeField) { foreach ($o in $modeField.options) { $macros6.Add((CMacro "cs_$($spec.typeId)__$($o[0])" $spec.typeId @{ mode = $o[0] })) } }
        elseif ($valueField) { foreach ($o in $valueField.options) { $macros6.Add((CMacro "cs_$($spec.typeId)__$($o[0])" $spec.typeId @{ value = $o[0] })) } }
        else {
            $macros6.Add((CMacro "cs_$($spec.typeId)__below" $spec.typeId @{ mode = 'below'; level = '999999999' }))
            $macros6.Add((CMacro "cs_$($spec.typeId)__above" $spec.typeId @{ mode = 'above'; level = '999999999' }))
        }
    }
    # ---- 其余 41 种：应满足 / 应不满足（在对应状态下各调用一次，最后统一判定） ----
    $macros6.Add((CMacro 'cs_time_range__sat' 'time_range' @{ start = (& $hm $now.AddMinutes(-5)); end = (& $hm $now.AddMinutes(5)) }))
    $macros6.Add((CMacro 'cs_time_range__unsat' 'time_range' @{ start = (& $hm $now.AddMinutes(120)); end = (& $hm $now.AddMinutes(180)) }))
    $macros6.Add((CMacro 'cs_day_of_week__sat' 'day_of_week' @{ days = "$dow" }))
    $macros6.Add((CMacro 'cs_day_of_week__unsat' 'day_of_week' @{ days = "$(& $other $dow 7)" }))
    $macros6.Add((CMacro 'cs_day_of_month__sat' 'day_of_month' @{ days = "$dom" }))
    $macros6.Add((CMacro 'cs_day_of_month__unsat' 'day_of_month' @{ days = "$(& $other $dom 31)" }))
    $macros6.Add((CMacro 'cs_month_of_year__sat' 'month_of_year' @{ months = "$mon" }))
    $macros6.Add((CMacro 'cs_month_of_year__unsat' 'month_of_year' @{ months = "$(& $other $mon 12)" }))
    $macros6.Add((CMacro 'cs_sun_position__day' 'sun_position' @{ mode = 'day' }))
    $macros6.Add((CMacro 'cs_sun_position__night' 'sun_position' @{ mode = 'night' }))
    $macros6.Add((CMacro 'cs_battery_level__sat' 'battery_level' @{ mode = 'above'; level = '1' }))
    $macros6.Add((CMacro 'cs_battery_level__unsat' 'battery_level' @{ mode = 'below'; level = '50' }))
    foreach ($c in 'power_connected', 'screen_on') { $macros6.Add((CMacro "cs_${c}__sat" $c @{})); $macros6.Add((CMacro "cs_${c}__unsat" $c @{})) }
    $macros6.Add((CMacro 'cs_headphones_connected__unsat' 'headphones_connected' @{}))
    $macros6.Add((CMacro 'cs_wifi_connected__sat' 'wifi_connected' @{ ssid = 'AndroidWifi' }))
    $macros6.Add((CMacro 'cs_wifi_connected__unsat' 'wifi_connected' @{ ssid = 'NopeWifi' }))
    $macros6.Add((CMacro 'cs_bluetooth_enabled__sat' 'bluetooth_enabled' @{}))
    $macros6.Add((CMacro 'cs_bluetooth_enabled__unsat' 'bluetooth_enabled' @{}))
    $macros6.Add((CMacro 'cs_foreground_app__sat' 'foreground_app' @{ app = 'com.android.settings' }))
    $macros6.Add((CMacro 'cs_foreground_app__unsat' 'foreground_app' @{ app = 'dev.niza.macrorestore' }))
    $macros6.Add((CMacro 'cs_foreground_app__sat2' 'foreground_app' @{ app = 'dev.niza.macrorestore' }))
    $macros6.Add((CMacro 'cs_foreground_app__unsat2' 'foreground_app' @{ app = 'com.android.settings' }))
    $macros6.Add((CMacro 'cs_expression__sat' 'expression' @{ expression = '1 == 1' }))
    $macros6.Add((CMacro 'cs_expression__unsat' 'expression' @{ expression = '1 == 2' }))
    $macros6.Add((CMacro 'cs_ip_address__sat' 'ip_address' @{ mode = 'prefix'; address = '10.' }))
    $macros6.Add((CMacro 'cs_ip_address__unsat' 'ip_address' @{ mode = 'prefix'; address = '192.168' }))
    $macros6.Add((CMacro 'cs_cell_tower__sat' 'cell_tower' @{ ids = '47108' }))
    $macros6.Add((CMacro 'cs_cell_tower__unsat' 'cell_tower' @{ ids = '1' }))
    $macros6.Add((CMacro 'cs_macro_running__sat' 'macro_running' @{ macro_id = 'cs-longrun' }))
    $macros6.Add((CMacro 'cs_macro_running__unsat' 'macro_running' @{ macro_id = 'cs-longrun' }))
    $macros6.Add((CMacro 'cs_macro_enabled__sat' 'macro_enabled' @{ macro_id = 'cs-enabled' }))
    $macros6.Add((CMacro 'cs_macro_enabled__unsat' 'macro_enabled' @{ macro_id = 'cs-disabled' }))
    $macros6.Add((CMacro 'cs_accessibility_service__sat' 'accessibility_service' @{}))
    $macros6.Add((CMacro 'cs_accessibility_service__unsat' 'accessibility_service' @{}))
    $macros6.Add((CMacro 'cs_app_enabled__sat' 'app_enabled' @{ app = $victim6 }))
    $macros6.Add((CMacro 'cs_app_enabled__unsat' 'app_enabled' @{ app = $victim6 }))
    $macros6.Add((CMacro 'cs_app_installed__sat' 'app_installed' @{ app = 'com.android.settings' }))
    $macros6.Add((CMacro 'cs_app_installed__unsat' 'app_installed' @{ app = 'com.example.nope' }))
    $macros6.Add((CMacro 'cs_calendar_busy__sat' 'calendar_busy' @{}))
    $macros6.Add((CMacro 'cs_calendar_busy__unsat' 'calendar_busy' @{}))
    $macros6.Add((CMacro 'cs_category_enabled__sat' 'category_enabled' @{ category = 'csA' }))
    $macros6.Add((CMacro 'cs_category_enabled__unsat' 'category_enabled' @{ category = 'csB' }))
    $macros6.Add((CMacro 'cs_clipboard_contains__sat' 'clipboard_contains' @{ text = 'SweepClip' }))
    $macros6.Add((CMacro 'cs_clipboard_contains__unsat' 'clipboard_contains' @{ text = 'NopeClip' }))
    $macros6.Add((CMacro 'cs_compare_value__sat' 'compare_value' @{ a = '1'; operator = 'equals'; b = '1' }))
    $macros6.Add((CMacro 'cs_compare_value__unsat' 'compare_value' @{ a = '1'; operator = 'equals'; b = '2' }))
    $macros6.Add((CMacro 'cs_overlay_visible__sat' 'overlay_visible' @{ tag = 'fab' }))
    $macros6.Add((CMacro 'cs_overlay_visible__unsat' 'overlay_visible' @{ tag = 'fab' }))
    $macros6.Add((CMacro 'cs_overlay_visible__sat2' 'overlay_visible' @{ tag = 'camera_circle' }))
    $macros6.Add((CMacro 'cs_overlay_visible__unsat2' 'overlay_visible' @{ tag = 'camera_circle' }))
    $macros6.Add((CMacro 'cs_geofence__sat' 'geofence' @{ latitude = '39.9'; longitude = '116.4'; radius = '2000' }))
    $macros6.Add((CMacro 'cs_geofence__unsat' 'geofence' @{ latitude = '0'; longitude = '0'; radius = '100' }))
    $macros6.Add((CMacro 'cs_is_rooted__unsat' 'is_rooted' @{}))
    $macros6.Add((CMacro 'cs_adb_granted__sat' 'adb_granted' @{}))
    $macros6.Add((CMacro 'cs_adb_granted__unsat' 'adb_granted' @{}))
    $macros6.Add((CMacro 'cs_keyboard_showing__sat' 'keyboard_showing' @{}))
    $macros6.Add((CMacro 'cs_keyboard_showing__unsat' 'keyboard_showing' @{}))
    $macros6.Add((CMacro 'cs_last_run_time__sat' 'last_run_time' @{ macro_id = 'cs-never'; mode = 'within'; minutes = '5' }))
    $macros6.Add((CMacro 'cs_last_run_time__unsat' 'last_run_time' @{ macro_id = 'cs-never'; mode = 'ago'; minutes = '5' }))
    $macros6.Add((CMacro 'cs_last_run_time__sat2' 'last_run_time' @{ macro_id = 'cs-never2'; mode = 'ago'; minutes = '1' }))
    $macros6.Add((CMacro 'cs_last_run_time__unsat2' 'last_run_time' @{ macro_id = 'cs-never2'; mode = 'within'; minutes = '1' }))
    $macros6.Add((CMacro 'cs_launcher_foreground__sat' 'launcher_foreground' @{}))
    $macros6.Add((CMacro 'cs_launcher_foreground__unsat' 'launcher_foreground' @{}))
    $macros6.Add((CMacro 'cs_invocation_method__sat' 'invocation_method' @{ method = 'run_macro' }))
    $macros6.Add((CMacro 'cs_invocation_method__unsat' 'invocation_method' @{ method = 'trigger' }))
    $macros6.Add((CMacro 'cs_trigger_that_invoked__sat' 'trigger_that_invoked' @{ trigger_guid = 'g1' }))
    $macros6.Add((CMacro 'cs_trigger_that_invoked__unsat' 'trigger_that_invoked' @{ trigger_guid = 'zz' }))
    foreach ($c in 'microphone_recording', 'music_active', 'speaking_text', 'phone_ringing', 'drawer_open', 'quick_tile_pressed', 'work_profile_on', 'device_admin_active', 'camera_circle_showing') {
        $macros6.Add((CMacro "cs_${c}__sat" $c @{})); $macros6.Add((CMacro "cs_${c}__unsat" $c @{}))
    }
    $macros6.Add((CMacro 'cs_mode__sat' 'mode' @{ mode = 'home' }))
    $macros6.Add((CMacro 'cs_mode__unsat' 'mode' @{ mode = 'away' }))
    $macros6.Add((CMacro 'cs_notification_present__sat' 'notification_present' @{ match = 'MRConstraintNotif' }))
    $macros6.Add((CMacro 'cs_notification_present__unsat' 'notification_present' @{ match = 'NopeNotif' }))
    $macros6.Add((CMacro 'cs_sensor_value__sat' 'sensor_value' @{ sensor = 'acceleration'; mode = 'above'; value = '1' }))
    $macros6.Add((CMacro 'cs_sensor_value__unsat' 'sensor_value' @{ sensor = 'acceleration'; mode = 'above'; value = '100' }))
    $macros6.Add((CMacro 'cs_stopwatch__sat' 'stopwatch' @{ name = 'default'; mode = 'below'; seconds = '3600' }))
    $macros6.Add((CMacro 'cs_stopwatch__unsat' 'stopwatch' @{ name = 'default'; mode = 'above'; seconds = '3600' }))
    $macros6.Add((CMacro 'cs_system_setting__sat' 'system_setting' @{ namespace = 'system'; key = 'screen_brightness_mode'; value = '0' }))
    $macros6.Add((CMacro 'cs_system_setting__unsat' 'system_setting' @{ namespace = 'system'; key = 'screen_brightness_mode'; value = '1' }))
    $macros6.Add((CMacro 'cs_trigger_enabled__sat' 'trigger_enabled' @{ macro_id = 'cs-trigen'; trigger_guid = 'tg1' }))
    $macros6.Add((CMacro 'cs_trigger_enabled__unsat' 'trigger_enabled' @{ macro_id = 'cs-trigen'; trigger_guid = 'tg2' }))
    $macros6.Add((CMacro 'cs_usb_tethering__unsat' 'usb_tethering' @{}))
    $macros6.Add((CMacro 'cs_media_track__unsat' 'media_track' @{ text = 'NopeTrack' }))
    $macros6.Add((CMacro 'cs_logic__sat' 'logic' @{ a = '1 == 1'; b = '2 == 2'; logic = 'a && b' }))
    $macros6.Add((CMacro 'cs_logic__unsat' 'logic' @{ a = '1 == 1'; b = '2 == 2'; logic = 'a && !b' }))
    $macros6.Add((CMacro 'cs_shizuku_available__unsat' 'shizuku_available' @{}))
    # 快捷图块状态：动作置 on / inactive 后各查一次
    $macros6.Add((CMacro 'cs_quick_tile_state__sat' 'quick_tile_state' @{ tile = '1'; state = 'on' }))
    $macros6.Add((CMacro 'cs_quick_tile_state__unsat' 'quick_tile_state' @{ tile = '1'; state = 'inactive' }))
    $macros6.Add((CMacro 'cs_quick_tile_state__inactive' 'quick_tile_state' @{ tile = '1'; state = 'inactive' }))
    $macros6.Add((Setter 'cs-tile-on' @((Act 'quick_settings_toggle' @{ tile = '1'; state = 'on' }))))
    $macros6.Add((Setter 'cs-tile-inactive' @((Act 'quick_settings_toggle' @{ tile = '1'; state = 'inactive' }))))
    # 设备管理器：dpm remove-active-admin 对非 testOnly 管理器是空操作，注销只能由应用自己调 removeActiveAdmin
    $macros6.Add((Setter 'cs-dpm-remove' @((Act 'java_script' @{ script = $dpmRemoveScript }))))
    # 引擎语义：同一宏多实例并行、「取消活动宏」按实例取消、宏级约束的「或」组合
    $engStart = 'String p = macro.getVariable("eng_started"); int n = (p == null || p.isEmpty()) ? 0 : Integer.parseInt(p); macro.setGlobalVariable("eng_started", String.valueOf(n + 1)); return "ok";'
    $engDone = 'macro.setGlobalVariable("eng_long_done", "yes"); return "ok";'
    $engCancel = 'macro.setGlobalVariable("eng_cancel", "yes"); return "ok";'
    $engOr = 'macro.setGlobalVariable("cs_engine_or", "yes"); return "ok";'
    $engAnd = 'macro.setGlobalVariable("cs_engine_and", "yes"); return "ok";'
    $macros6.Add([ordered]@{ id = 'eng-long'; name = 'eng-long'; enabled = $true; triggers = @(); actions = @(
        (Act 'java_script' @{ script = $engStart; variable = 'o'; scope = 'local' }),
        (Act 'wait' @{ duration = '20'; unit = 'seconds' }),
        (Act 'java_script' @{ script = $engDone; variable = 'o'; scope = 'local' })) })
    $macros6.Add((Setter 'eng-cancel' @((Act 'cancel_active_macro' @{ macro_id = 'eng-long'; scope = 'other' }), (Act 'java_script' @{ script = $engCancel; variable = 'o'; scope = 'local' }))))
    $macros6.Add([ordered]@{ id = 'eng-or'; name = 'eng-or'; enabled = $true; constraintLogic = 'or'; triggers = @(); constraints = @((Cons 'expression' @{ expression = '1 == 2' }), (Cons 'expression' @{ expression = '2 == 2' })); actions = @((Act 'java_script' @{ script = $engOr; variable = 'o'; scope = 'local' })) })
    $macros6.Add([ordered]@{ id = 'eng-and'; name = 'eng-and'; enabled = $true; triggers = @(); constraints = @((Cons 'expression' @{ expression = '1 == 2' }), (Cons 'expression' @{ expression = '2 == 2' })); actions = @((Act 'java_script' @{ script = $engAnd; variable = 'o'; scope = 'local' })) })
    $macros6.Add((CMacro 'cs_pebble_connected__sat' 'pebble_connected' @{ mode = 'disconnected' }))
    $macros6.Add((CMacro 'cs_pebble_connected__unsat' 'pebble_connected' @{ mode = 'connected' }))

    # ---- 安装与基线状态：亮屏解锁、桌面在前台、WiFi/蓝牙开、接 AC、无障碍开、WRITE_SECURE_SETTINGS 已授予、无日历事件/工作资料/磁贴 ----
    Adb @('root') | Out-Null; Start-Sleep 3; Adb @('wait-for-device') | Out-Null
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    $json6 = Join-Path $Work 'macros-phase6.json'
    [IO.File]::WriteAllText($json6, ([ordered]@{ version = 1; exportedAt = 0; macros = $macros6 } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json6 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "content delete --uri content://com.android.calendar/events; content delete --uri content://com.android.calendar/calendars; for u in `$(pm list users | grep -oE 'UserInfo\{[0-9]+:Work' | grep -oE '[0-9]+'); do pm remove-user `$u 2>/dev/null; done; cmd statusbar remove-tile $Pkg/$Pkg.triggers.QuickTileService1 2>/dev/null; dpm remove-active-admin $Pkg/$Pkg.triggers.AdminReceiver 2>/dev/null; cmd notification allow_listener $Pkg/$Pkg.triggers.NotificationMonitor; appops set $Pkg SYSTEM_ALERT_WINDOW allow; appops set $Pkg WRITE_SETTINGS allow; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS; pm grant $Pkg android.permission.READ_PHONE_STATE; pm grant $Pkg android.permission.ACCESS_FINE_LOCATION; pm grant $Pkg android.permission.READ_CALENDAR; pm grant $Pkg android.permission.RECORD_AUDIO; pm grant $Pkg android.permission.POST_NOTIFICATIONS; settings put system screen_brightness_mode 0; svc bluetooth enable; cmd location set-location-enabled true; locksettings clear --old 1234 2>/dev/null; input keyevent KEYCODE_HOME" | Out-Null
    if ((Sh 'cmd wifi status') -notmatch 'Wifi is connected') {
        Sh 'svc wifi enable' | Out-Null; Start-Sleep 3
        Sh 'cmd wifi connect-network AndroidWifi open' | Out-Null
        for ($i = 0; $i -lt 20 -and (Sh 'cmd wifi status') -notmatch 'Wifi is connected'; $i++) { Start-Sleep 2 }
    }
    # 无障碍：先关、杀干净进程、再开（活进程里关→开会走一遍「已启用→已禁用→已启用」，见 -StartupAudit 注释）
    $a11yComponent = "$Pkg/$Pkg.triggers.AccessibilityMonitor"
    Sh "settings put secure accessibility_enabled 0; settings put secure enabled_accessibility_services null" | Out-Null; Start-Sleep 2
    Sh "am force-stop $Pkg" | Out-Null; Start-Sleep 1
    Sh "settings put secure enabled_accessibility_services $a11yComponent; settings put secure accessibility_enabled 1" | Out-Null; Start-Sleep 6
    Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 1
    Sh 'input swipe 540 1800 540 600' | Out-Null; Start-Sleep 1
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Start-Sleep 10
    Assert-DeviceHealthy '启动后'
    Invoke-Cs 'cs-probe'
    $probeValues = @{}
    $m = [regex]::Match((Prefs), '(?s)<string name="csprobe">(.*?)</string>')
    if ($m.Success) { $body = [System.Net.WebUtility]::HtmlDecode($m.Groups[1].Value); foreach ($pair in ($body -split "`n")) { if ($pair -match '^([^=]+)=(.*)$') { $probeValues[$Matches[1]] = $Matches[2].Trim() } } }
    Write-Output "探针：$($probeValues.Count) 项；daytime=$($probeValues['daytime'])；cell=$($probeValues['cell'])；ip=$($probeValues['ip_address_full'])"
    # ---- 阶段一：当前状态下应满足 / 应不满足的 ----
    foreach ($id in 'cs_time_range__sat', 'cs_time_range__unsat', 'cs_day_of_week__sat', 'cs_day_of_week__unsat', 'cs_day_of_month__sat', 'cs_day_of_month__unsat',
        'cs_month_of_year__sat', 'cs_month_of_year__unsat', 'cs_sun_position__day', 'cs_sun_position__night', 'cs_battery_level__sat', 'cs_battery_level__unsat',
        'cs_power_connected__sat', 'cs_screen_on__sat', 'cs_headphones_connected__unsat', 'cs_wifi_connected__sat', 'cs_wifi_connected__unsat',
        'cs_bluetooth_enabled__sat', 'cs_expression__sat', 'cs_expression__unsat', 'cs_compare_value__sat', 'cs_compare_value__unsat', 'cs_ip_address__sat', 'cs_ip_address__unsat',
        'cs_cell_tower__sat', 'cs_cell_tower__unsat', 'cs_macro_enabled__sat', 'cs_macro_enabled__unsat', 'cs_accessibility_service__sat',
        'cs_app_installed__sat', 'cs_app_installed__unsat', 'cs_calendar_busy__unsat', 'cs_category_enabled__sat', 'cs_category_enabled__unsat', 'cs_is_rooted__unsat',
        'cs_adb_granted__sat', 'cs_last_run_time__sat2', 'cs_last_run_time__unsat2', 'cs_invocation_method__sat', 'cs_invocation_method__unsat',
        'cs_trigger_that_invoked__sat', 'cs_trigger_that_invoked__unsat', 'cs_mode__unsat', 'cs_notification_present__unsat', 'cs_phone_ringing__unsat',
        'cs_sensor_value__sat', 'cs_sensor_value__unsat', 'cs_stopwatch__unsat', 'cs_system_setting__sat', 'cs_system_setting__unsat', 'cs_trigger_enabled__sat',
        'cs_trigger_enabled__unsat', 'cs_usb_tethering__unsat', 'cs_media_track__unsat', 'cs_drawer_open__unsat', 'cs_logic__sat', 'cs_logic__unsat',
        'cs_shizuku_available__unsat', 'cs_quick_tile_pressed__unsat', 'cs_work_profile_on__unsat',
        'cs_camera_circle_showing__unsat', 'cs_overlay_visible__sat', 'cs_overlay_visible__unsat', 'cs_overlay_visible__sat2', 'cs_overlay_visible__unsat2',
        'cs_geofence__unsat', 'cs_pebble_connected__sat', 'cs_pebble_connected__unsat', 'cs_app_enabled__sat') { Invoke-Cs $id }
    # ---- 阶段二：制造状态 ----
    Invoke-Cs 'cs-never'
    Invoke-Cs 'cs_last_run_time__sat'; Invoke-Cs 'cs_last_run_time__unsat'
    Invoke-Macro 'cs-longrun'
    Invoke-Cs 'cs_macro_running__sat'
    Start-Sleep 12
    Invoke-Cs 'cs_macro_running__unsat'
    Invoke-Cs 'cs-mode-set'
    Invoke-Cs 'cs_mode__sat'
    Invoke-Cs 'cs-mode-clear'
    Invoke-Cs 'cs-sw-start'
    Invoke-Cs 'cs_stopwatch__sat'
    Invoke-Cs 'cs-sw-reset'
    Sh 'cmd notification post -t MRConstraintNotif cs_tag cs' | Out-Null; Start-Sleep 2
    Invoke-Cs 'cs_notification_present__sat'
    Adb @('emu', 'gsm', 'call', '5551234') | Out-Null; Start-Sleep 5
    Invoke-Cs 'cs_phone_ringing__sat'
    Adb @('emu', 'gsm', 'cancel', '5551234') | Out-Null; Start-Sleep 5
    Invoke-Cs 'cs_phone_ringing__unsat'
    Invoke-Cs 'cs-rec-start'; Start-Sleep 3
    Invoke-Cs 'cs_microphone_recording__sat'
    Invoke-Cs 'cs-rec-stop'; Start-Sleep 3
    Invoke-Cs 'cs_microphone_recording__unsat'
    Invoke-Macro 'cs-speak'; Start-Sleep 4
    Invoke-Cs 'cs_music_active__sat'; Invoke-Cs 'cs_speaking_text__sat'
    Start-Sleep 40
    Invoke-Cs 'cs_music_active__unsat'; Invoke-Cs 'cs_speaking_text__unsat'
    Invoke-Cs 'cs-fab-on'; Start-Sleep 2
    Invoke-Cs 'cs_overlay_visible__sat'
    Invoke-Cs 'cs-fab-off'; Start-Sleep 2
    Invoke-Cs 'cs_overlay_visible__unsat'
    Invoke-Cs 'cs-circle-on'; Start-Sleep 2
    Invoke-Cs 'cs_camera_circle_showing__sat'; Invoke-Cs 'cs_overlay_visible__sat2'
    Invoke-Cs 'cs-circle-off'; Start-Sleep 2
    Invoke-Cs 'cs_camera_circle_showing__unsat'; Invoke-Cs 'cs_overlay_visible__unsat2'
    Invoke-Cs 'cs-drawer'; Start-Sleep 3
    Invoke-Cs 'cs_drawer_open__sat'
    Sh 'input keyevent KEYCODE_BACK' | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_drawer_open__unsat'
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs-clip'; Start-Sleep 1
    Invoke-Cs 'cs_clipboard_contains__sat'; Invoke-Cs 'cs_clipboard_contains__unsat'
    Invoke-Cs 'cs_foreground_app__sat2'; Invoke-Cs 'cs_foreground_app__unsat2'
    Invoke-Cs 'cs-tile-on'; Start-Sleep 1
    Invoke-Cs 'cs_quick_tile_state__sat'
    Invoke-Cs 'cs_quick_tile_state__unsat'      # 磁贴是 on，约束要 inactive → 不满足
    Invoke-Cs 'cs-tile-inactive'; Start-Sleep 1
    Invoke-Cs 'cs_quick_tile_state__inactive'   # 磁贴 inactive，约束 inactive → 满足
    Sh 'cmd statusbar add-tile dev.niza.macrorestore/.triggers.QuickTileService1' | Out-Null; Start-Sleep 3
    Sh 'cmd statusbar click-tile dev.niza.macrorestore/.triggers.QuickTileService1' | Out-Null
    Invoke-Macro 'cs_quick_tile_pressed__sat'
    Start-Sleep 4
    Invoke-Cs 'cs_quick_tile_pressed__unsat'
    Sh 'cmd statusbar remove-tile dev.niza.macrorestore/.triggers.QuickTileService1' | Out-Null
    Invoke-Cs 'cs-dpm-remove'; Start-Sleep 2
    Invoke-Cs 'cs_device_admin_active__unsat'   # 已注销 → 不满足
    Sh "dpm set-active-admin $Pkg/$Pkg.triggers.AdminReceiver" | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_device_admin_active__sat'     # 已启用 → 满足
    Invoke-Cs 'cs-dpm-remove'                   # 收尾注销（否则留着影响后面 pm uninstall）
    Sh 'pm create-user --profileOf 0 --managed Work' | Out-Null; Start-Sleep 2
    $workId6 = (Sh "pm list users | grep -oE 'UserInfo\{[0-9]+:Work' | grep -oE '[0-9]+' | head -1")
    Sh "am start-user -w $workId6" | Out-Null; Start-Sleep 6
    Invoke-Cs 'cs_work_profile_on__sat'
    Sh "pm remove-user $workId6" | Out-Null
    Sh 'dumpsys battery unplug' | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_power_connected__unsat'
    Sh 'dumpsys battery reset' | Out-Null
    Sh 'svc bluetooth disable' | Out-Null; Start-Sleep 6
    Invoke-Cs 'cs_bluetooth_enabled__unsat'
    Sh 'svc bluetooth enable' | Out-Null
    Sh 'input keyevent KEYCODE_SLEEP' | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_screen_on__unsat'
    Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null; Start-Sleep 2; Sh 'input swipe 540 1800 540 600' | Out-Null; Start-Sleep 2
    Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_launcher_foreground__sat'
    Sh 'am start -W -a android.settings.SETTINGS -f 0x10008000' | Out-Null; Start-Sleep 4   # 清任务重开：否则带回上次留在顶部的搜索页（包名是 com.android.settings.intelligence）
    Invoke-Cs 'cs_launcher_foreground__unsat'
    Invoke-Cs 'cs_foreground_app__sat'; Invoke-Cs 'cs_foreground_app__unsat'
    $tapped = Ui-Tap 'text' 'Search settings'; Start-Sleep 3
    Invoke-Cs 'cs_keyboard_showing__sat'
    Sh 'input keyevent KEYCODE_BACK' | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_keyboard_showing__unsat'
    Sh "pm disable-user --user 0 $victim6" | Out-Null; Start-Sleep 3
    Invoke-Cs 'cs_app_enabled__unsat'
    Sh "pm enable $victim6" | Out-Null; Start-Sleep 3
    Sh 'pm revoke dev.niza.macrorestore android.permission.WRITE_SECURE_SETTINGS' | Out-Null; Start-Sleep 5
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Start-Sleep 5
    Invoke-Cs 'cs_adb_granted__unsat'
    Sh 'pm grant dev.niza.macrorestore android.permission.WRITE_SECURE_SETTINGS' | Out-Null
    Sh 'settings put secure enabled_accessibility_services null; settings put secure accessibility_enabled 0' | Out-Null; Start-Sleep 4
    Invoke-Cs 'cs_accessibility_service__unsat'
    Sh "settings put secure accessibility_enabled 1; settings put secure enabled_accessibility_services $a11yComponent" | Out-Null; Start-Sleep 5
    $nowMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    Sh "content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=mr%40local&account_type=LOCAL' --bind account_name:s:mr@local --bind account_type:s:LOCAL --bind name:s:MR --bind calendar_displayName:s:MR --bind ownerAccount:s:mr@local --bind visible:i:1 --bind sync_events:i:1; content insert --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name=mr%40local&account_type=LOCAL' --bind calendar_id:i:1 --bind title:s:MR-CS --bind dtstart:l:$($nowMs - 120000) --bind dtend:l:$($nowMs + 600000) --bind eventTimezone:s:UTC" | Out-Null
    Start-Sleep 3
    Invoke-Cs 'cs_calendar_busy__sat'
    Adb @('emu', 'geo', 'fix', '116.4', '39.9') | Out-Null; Start-Sleep 12
    Invoke-Cs 'cs_geofence__sat'
    # 状态类：全部变体各调用一次
    foreach ($id in @($macros6 | Where-Object { $_.id -like 'cs_state_*' } | ForEach-Object { $_.id })) { Invoke-Cs $id }
    Sh "content delete --uri content://com.android.calendar/events; content delete --uri content://com.android.calendar/calendars; for u in `$(pm list users | grep -oE 'UserInfo\{[0-9]+:Work' | grep -oE '[0-9]+'); do pm remove-user `$u 2>/dev/null; done; dumpsys battery reset; svc bluetooth enable; cmd statusbar remove-tile dev.niza.macrorestore/.triggers.QuickTileService1 2>/dev/null; input keyevent KEYCODE_HOME" | Out-Null
    # ---- 引擎语义：同一宏多实例并行、取消活动宏、宏级约束「或」 ----
    Invoke-Macro 'eng-long'; Start-Sleep 1; Invoke-Macro 'eng-long'; Start-Sleep 3
    $startedTwice = (Prefs) -match 'name="eng_started">2<'
    Invoke-Cs 'eng-cancel'; Start-Sleep 2
    Start-Sleep 20
    $stillNotDone = -not ((Prefs) -match 'name="eng_long_done"')
    $results6.Add([pscustomobject]@{ 约束 = '引擎：多实例并行'; 应满足 = 'eng-long 两次启动 → eng_started=2'; 应不满足 = '-'; 满足时触发 = $startedTwice; 不满足时触发 = $false; 结果 = $(if ($startedTwice) { '通过' } else { '✗ 第二次启动被串行化/拒绝' }); 备注 = '原版允许同一宏多个实例并行' })
    $results6.Add([pscustomobject]@{ 约束 = '引擎：取消活动宏'; 应满足 = 'eng-cancel 取消 eng-long 的其他实例'; 应不满足 = 'eng_long_done 不应出现'; 满足时触发 = [bool](Fired 'eng_cancel'); 不满足时触发 = (-not $stillNotDone); 结果 = $(if ((Fired 'eng_cancel') -and $stillNotDone) { '通过' } else { '✗ 取消后实例仍然跑完了' }); 备注 = '20 秒后仍无 eng_long_done' })
    Invoke-Cs 'eng-or'; Invoke-Cs 'eng-and'
    $results6.Add([pscustomobject]@{ 约束 = '引擎：宏级约束或'; 应满足 = 'eng-or（1==2 或 2==2）'; 应不满足 = 'eng-and（与）'; 满足时触发 = [bool](Fired 'cs_engine_or'); 不满足时触发 = [bool](Fired 'cs_engine_and'); 结果 = $(if ((Fired 'cs_engine_or') -and -not (Fired 'cs_engine_and')) { '通过' } else { '✗ 或/与组合不对' }); 备注 = '原版 isConstraintOrCondition' })
    # ---- 判定 ----
    Check 'time_range' 'cs_time_range__sat' 'cs_time_range__unsat' "应满足窗口 $(& $hm $now.AddMinutes(-5))–$(& $hm $now.AddMinutes(5))"
    Check 'day_of_week' 'cs_day_of_week__sat' 'cs_day_of_week__unsat' "今天周$dow"
    Check 'day_of_month' 'cs_day_of_month__sat' 'cs_day_of_month__unsat' "今天 $dom 号"
    Check 'month_of_year' 'cs_month_of_year__sat' 'cs_month_of_year__unsat' "本月 $mon 月"
    if ($probeValues['daytime'] -eq 'true') { Check 'sun_position' 'cs_sun_position__day' 'cs_sun_position__night' '探针 isDaytime=true（39/116）' } else { Check 'sun_position' 'cs_sun_position__night' 'cs_sun_position__day' '探针 isDaytime=false（39/116）' }
    Check 'battery_level' 'cs_battery_level__sat' 'cs_battery_level__unsat' '模拟器电量 100%'
    Check 'power_connected' 'cs_power_connected__sat' 'cs_power_connected__unsat' '接 AC 满足 / dumpsys battery unplug 不满足'
    Check 'screen_on' 'cs_screen_on__sat' 'cs_screen_on__unsat' '亮屏满足 / KEYCODE_SLEEP 不满足'
    Check-Unsat 'headphones_connected' 'cs_headphones_connected__unsat' '模拟器没有耳机'
    Check 'wifi_connected' 'cs_wifi_connected__sat' 'cs_wifi_connected__unsat' "探针 wifi=$($probeValues['wifi_enabled'])"
    Check 'bluetooth_enabled' 'cs_bluetooth_enabled__sat' 'cs_bluetooth_enabled__unsat' ''
    Check 'expression' 'cs_expression__sat' 'cs_expression__unsat' ''
    Check 'ip_address' 'cs_ip_address__sat' 'cs_ip_address__unsat' "当前 IP $($probeValues['ip_address_full'])"
    Check 'cell_tower' 'cs_cell_tower__sat' 'cs_cell_tower__unsat' "探针 $($probeValues['cell'])"
    Check 'macro_enabled' 'cs_macro_enabled__sat' 'cs_macro_enabled__unsat' ''
    Check 'accessibility_service' 'cs_accessibility_service__sat' 'cs_accessibility_service__unsat' ''
    Check 'app_installed' 'cs_app_installed__sat' 'cs_app_installed__unsat' ''
    Check 'calendar_busy' 'cs_calendar_busy__sat' 'cs_calendar_busy__unsat' '无事件不满足 / 插入进行中的事件满足'
    Check 'category_enabled' 'cs_category_enabled__sat' 'cs_category_enabled__unsat' ''
    Check 'clipboard_contains' 'cs_clipboard_contains__sat' 'cs_clipboard_contains__unsat' '本应用前台 copy_clipboard 后'
    Check 'compare_value' 'cs_compare_value__sat' 'cs_compare_value__unsat' ''
    Check 'overlay_visible' 'cs_overlay_visible__sat' 'cs_overlay_visible__unsat' 'tag=fab'
    Check 'overlay_visible' 'cs_overlay_visible__sat2' 'cs_overlay_visible__unsat2' 'tag=camera_circle'
    Check 'geofence' 'cs_geofence__sat' 'cs_geofence__unsat' 'geo fix 116.4 39.9'
    Check-Unsat 'is_rooted' 'cs_is_rooted__unsat' 'google_apis 镜像没有 su：只能验未 root 时约束不满足'
    Check 'adb_granted' 'cs_adb_granted__sat' 'cs_adb_granted__unsat' '授予 / pm revoke WRITE_SECURE_SETTINGS'
    Check 'keyboard_showing' 'cs_keyboard_showing__sat' 'cs_keyboard_showing__unsat' "设置搜索框（点到=$tapped）"
    Check 'last_run_time' 'cs_last_run_time__sat' 'cs_last_run_time__unsat' '刚运行过的宏：within 满足、ago 不满足'
    Check 'last_run_time' 'cs_last_run_time__sat2' 'cs_last_run_time__unsat2' '从未运行的宏：ago 满足、within 不满足'
    Check 'launcher_foreground' 'cs_launcher_foreground__sat' 'cs_launcher_foreground__unsat' 'HOME 后满足 / 设置在前台不满足'
    Check 'invocation_method' 'cs_invocation_method__sat' 'cs_invocation_method__unsat' 'INVOKE_MACRO 走 invoked 事件'
    Check 'trigger_that_invoked' 'cs_trigger_that_invoked__sat' 'cs_trigger_that_invoked__unsat' ''
    Check 'microphone_recording' 'cs_microphone_recording__sat' 'cs_microphone_recording__unsat' 'record_audio start/stop'
    Check 'mode' 'cs_mode__sat' 'cs_mode__unsat' 'set_mode home'
    Check 'music_active' 'cs_music_active__sat' 'cs_music_active__unsat' 'speak 长句期间 / 结束后'
    Check 'speaking_text' 'cs_speaking_text__sat' 'cs_speaking_text__unsat' 'speak 长句期间 / 结束后'
    Check 'notification_present' 'cs_notification_present__sat' 'cs_notification_present__unsat' 'cmd notification post（本应用自己发的通知按原版不计）'
    Check 'phone_ringing' 'cs_phone_ringing__sat' 'cs_phone_ringing__unsat' 'adb emu gsm call / cancel'
    Check 'sensor_value' 'cs_sensor_value__sat' 'cs_sensor_value__unsat' "加速度探针 $($probeValues['acceleration'])"
    Check 'stopwatch' 'cs_stopwatch__sat' 'cs_stopwatch__unsat' '刚启动的秒表'
    Check 'system_setting' 'cs_system_setting__sat' 'cs_system_setting__unsat' 'screen_brightness_mode=0'
    Check 'trigger_enabled' 'cs_trigger_enabled__sat' 'cs_trigger_enabled__unsat' ''
    Check-Unsat 'usb_tethering' 'cs_usb_tethering__unsat' '模拟器开不了 USB 共享'
    Check-Unsat 'media_track' 'cs_media_track__unsat' '模拟器没有媒体应用'
    Check 'drawer_open' 'cs_drawer_open__sat' 'cs_drawer_open__unsat' 'open_drawer 动作 / BACK'
    Check 'logic' 'cs_logic__sat' 'cs_logic__unsat' ''
    Check 'quick_tile_state' 'cs_quick_tile_state__sat' 'cs_quick_tile_state__unsat' '磁贴 on：约束 on 满足 / 约束 inactive 不满足'
    Check-Sat 'quick_tile_state' 'cs_quick_tile_state__inactive' '磁贴 inactive、约束 inactive 满足'
    Check 'quick_tile_pressed' 'cs_quick_tile_pressed__sat' 'cs_quick_tile_pressed__unsat' 'click-tile 后立即 / 4 秒后'
    Check-Unsat 'shizuku_available' 'cs_shizuku_available__unsat' '需要 Shizuku 应用'
    Check 'work_profile_on' 'cs_work_profile_on__sat' 'cs_work_profile_on__unsat' 'pm create-user --managed Work'
    Check 'device_admin_active' 'cs_device_admin_active__sat' 'cs_device_admin_active__unsat' '应用自己 removeActiveAdmin 后不满足 / dpm set-active-admin 后满足'
    Check 'camera_circle_showing' 'cs_camera_circle_showing__sat' 'cs_camera_circle_showing__unsat' ''
    Check 'pebble_connected' 'cs_pebble_connected__sat' 'cs_pebble_connected__unsat' 'mode=disconnected 在没手表时为真'
    Check 'foreground_app' 'cs_foreground_app__sat' 'cs_foreground_app__unsat' '设置在前台'
    Check 'foreground_app' 'cs_foreground_app__sat2' 'cs_foreground_app__unsat2' '本应用在前台'
    Check 'app_enabled' 'cs_app_enabled__sat' 'cs_app_enabled__unsat' "pm disable-user $victim6 前后"
    foreach ($spec in $stateSpecs) {
        $key = $spec.typeId.Substring(6)
        $ids = @($macros6 | Where-Object { $_.id -like "cs_$($spec.typeId)__*" } | ForEach-Object { $_.id })
        $fired = @($ids | Where-Object { Fired $_ })
        $value = $probeValues[$key]
        if ($ids -contains "cs_$($spec.typeId)__below") {
            $sat = $fired -contains "cs_$($spec.typeId)__below"; $unsat = $fired -contains "cs_$($spec.typeId)__above"
            $verdict = if ($sat -and -not $unsat) { '通过' } elseif (-not $sat -and -not $unsat) { "读不到（$value）" } else { '✗ 应不满足的触发了' }
            $results6.Add([pscustomobject]@{ 约束 = $spec.typeId; 应满足 = 'below 999999999'; 应不满足 = 'above 999999999'; 满足时触发 = $sat; 不满足时触发 = $unsat; 结果 = $verdict; 备注 = "探针 $key=$value" })
        } else {
            $expectedId = if ($value -and $value -ne 'null' -and ($ids -contains "cs_$($spec.typeId)__${value}")) { "cs_$($spec.typeId)__${value}" } else { '' }
            $sat = (-not $expectedId) -or ($fired -contains $expectedId)
            $unsat = @($fired | Where-Object { $_ -ne $expectedId }).Count -gt 0
            $verdict = if (-not $expectedId) { "读不到（$value）" } elseif ($sat -and -not $unsat) { '通过' } elseif (-not $sat) { '✗ 应满足的没触发' } else { '✗ 应不满足的触发了' }
            $results6.Add([pscustomobject]@{ 约束 = $spec.typeId; 应满足 = $(if ($expectedId) { $value } else { '-' }); 应不满足 = '其余取值'; 满足时触发 = $sat; 不满足时触发 = $unsat; 结果 = $verdict; 备注 = "探针 $key=$value" })
        }
    }
    Write-Output ''
    $results6 | Format-Table -AutoSize | Out-String -Width 190
    $results6 | Export-Csv -Encoding UTF8 (Join-Path $Work 'phase6-results.csv')
    $pass6 = @($results6 | Where-Object { $_.结果 -like '通过*' }).Count; $bad6 = @($results6 | Where-Object { $_.结果 -like '✗*' }); $na6 = @($results6 | Where-Object { $_.结果 -like '读不到*' })
    "通过 $pass6 / $($results6.Count)；✗ $($bad6.Count)：$(($bad6 | ForEach-Object { $_.约束 }) -join ', ')；读不到 $($na6.Count)：$(($na6 | ForEach-Object { $_.约束 }) -join ', ')"
    Adb @('unroot') | Out-Null
    exit 0
}

if ($StartupAudit) {
    # 开机静默审计（2027-01-01）：边沿类触发器每个建「开/关」两版宏，全新安装启动后不做任何刺激等 45 秒，读偏好看哪些自己触发了。
    # 抓到过：USB 网络共享已关闭（TETHER_STATE_CHANGED 是粘性广播，注册瞬间回放）、蜂窝信号开启（StateMonitor 基线早于电话服务回调，
    # 等级 -1 读成「关」）、电量高于（BATTERY_CHANGED 粘性回放首次观测即派发）、WiFi 已连接（registerNetworkCallback 对现有网络立刻回调）、
    # 无障碍服务已启用（每次绑定 onServiceConnected 都派发）。基站「进入范围」开机即触发是原版行为（CellTowerService 上一轮小区列表开机为空），不算缺陷。
    $Work = 'D:\Codex\work\macrorestore-startup'
    New-Item -ItemType Directory -Force -Path $Work | Out-Null
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    $macrosS = @(
        (Mark 'su_celltower' 'cell_tower' @{ ids = '47108' }),
        (Mark 'su_airplane_on' 'airplane_mode_on' @{}), (Mark 'su_airplane_off' 'airplane_mode_off' @{}),
        (Mark 'su_battery_above' 'battery_level' @{ mode = 'above'; level = '50' }), (Mark 'su_battery_below' 'battery_level' @{ mode = 'below'; level = '50' }),
        (Mark 'su_bluetooth_on' 'bluetooth_on' @{}), (Mark 'su_bluetooth_off' 'bluetooth_off' @{}),
        (Mark 'su_wifi_connected' 'wifi_connected' @{}), (Mark 'su_wifi_disconnected' 'wifi_disconnected' @{}),
        (Mark 'su_a11y_enabled' 'accessibility_enabled' @{}), (Mark 'su_a11y_disabled' 'accessibility_disabled' @{}),
        (Mark 'su_music_playing' 'music_playing' @{}), (Mark 'su_music_stopped' 'music_stopped' @{}),
        (Mark 'su_nfc_on' 'nfc_on' @{}), (Mark 'su_nfc_off' 'nfc_off' @{}),
        (Mark 'su_usb_on' 'usb_tethering_on' @{}), (Mark 'su_usb_off' 'usb_tethering_off' @{}),
        (Mark 'su_work_on' 'work_profile_on' @{}), (Mark 'su_work_off' 'work_profile_off' @{}),
        (Mark 'su_shizuku_started' 'shizuku_started' @{}), (Mark 'su_shizuku_stopped' 'shizuku_stopped' @{}),
        (Mark 'su_st_signal_on' 'state_signal' @{ mode = 'on' }), (Mark 'su_st_signal_off' 'state_signal' @{ mode = 'off' }),
        (Mark 'su_st_wifi_on' 'state_wifi_enabled' @{ mode = 'on' }), (Mark 'su_st_wifi_off' 'state_wifi_enabled' @{ mode = 'off' }),
        (Mark 'su_st_bluetooth_on' 'state_bluetooth' @{ mode = 'on' }), (Mark 'su_st_bluetooth_off' 'state_bluetooth' @{ mode = 'off' }),
        (Mark 'su_st_airplane_on' 'state_airplane_mode' @{ mode = 'on' }), (Mark 'su_st_airplane_off' 'state_airplane_mode' @{ mode = 'off' }),
        (Mark 'su_st_hotspot_on' 'state_hotspot' @{ mode = 'on' }), (Mark 'su_st_hotspot_off' 'state_hotspot' @{ mode = 'off' }),
        (Mark 'su_st_data_on' 'state_data' @{ mode = 'on' }), (Mark 'su_st_data_off' 'state_data' @{ mode = 'off' }),
        (Mark 'su_st_nfc_on' 'state_nfc' @{ mode = 'on' }), (Mark 'su_st_nfc_off' 'state_nfc' @{ mode = 'off' }),
        (Mark 'su_st_roaming_on' 'state_roaming' @{ mode = 'on' }), (Mark 'su_st_roaming_off' 'state_roaming' @{ mode = 'off' })
    )
    $jsonS = Join-Path $Work 'macros-startup.json'
    [IO.File]::WriteAllText($jsonS, ([ordered]@{ version = 1; exportedAt = 0; macros = $macrosS } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $jsonS -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "pm grant $Pkg android.permission.READ_PHONE_STATE; pm grant $Pkg android.permission.ACCESS_FINE_LOCATION; pm grant $Pkg android.permission.WRITE_SETTINGS; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS" | Out-Null
    Sh 'svc bluetooth enable' | Out-Null
    # WiFi 要在启动应用之前连好：cmd wifi connect-network 对已连网络会重连（onLost→onAvailable），启动后再连就是「WiFi 已连接/断开」的刺激
    if ((Sh 'cmd wifi status') -notmatch 'Wifi is connected') {
        Sh 'svc wifi enable' | Out-Null; Start-Sleep 3
        Sh 'cmd wifi connect-network AndroidWifi open' | Out-Null
        for ($i = 0; $i -lt 20 -and (Sh 'cmd wifi status') -notmatch 'Wifi is connected'; $i++) { Start-Sleep 2 }
    }
    # 无障碍不能在进程活着时切换：2027-01-01 logcat 实测，「关」阶段系统照样拉起进程绑定，紧接着解绑、再绑定，
    # 活进程里走了一遍「已启用→已禁用→已启用」，那是脚本自己造的真刺激。先关、force-stop 杀干净进程、再开：绑定拉起全新进程，onServiceConnected 只建基线
    $a11yComponent = "$Pkg/$Pkg.triggers.AccessibilityMonitor"
    Sh "settings put secure accessibility_enabled 0; settings put secure enabled_accessibility_services null" | Out-Null
    Start-Sleep 2
    Sh "am force-stop $Pkg" | Out-Null
    Start-Sleep 1
    Sh "settings put secure enabled_accessibility_services $a11yComponent; settings put secure accessibility_enabled 1" | Out-Null
    Start-Sleep 6
    $crashed = Sh "dumpsys accessibility | grep 'Crashed services'"
    if ($crashed -match 'macrorestore') { Write-Warning "无障碍服务仍在 Crashed 列表：$crashed" }
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Start-Sleep 45
    $prefsS = Prefs
    $rows = foreach ($macro in $macrosS) { [pscustomobject]@{ 触发器 = $macro.triggers[0].typeId; 配置 = (($macro.triggers[0].config.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" }) -join ','); 结果 = $(if ($prefsS -match "name=`"$($macro.id)`"") { '开机即触发' } else { '静默' }) } }
    Write-Output ''
    $rows | Format-Table -AutoSize | Out-String -Width 170
    $rows | Export-Csv -Encoding UTF8 (Join-Path $Work 'startup-audit.csv')
    $noisy = @($rows | Where-Object { $_.结果 -eq '开机即触发' })
    "开机静默 45 秒：$($rows.Count) 个边沿宏里 $($noisy.Count) 个自己触发：$(($noisy | ForEach-Object { $_.触发器 + '(' + $_.配置 + ')' }) -join ', ')"
    Adb @('unroot') | Out-Null
    exit 0
}

if ($Phase5) {
    # 第十四批：前四批没覆盖的 47 种触发器。能在模拟器上刺激的 31 种逐个过（部分系统广播要 adb root 才能发受保护广播），
    # 需要硬件/第三方生态的 16 种直接写明环境限制。同一套「标记宏 + 刺激 + 读偏好」。
    $Work = 'D:\Codex\work\macrorestore-sweep5'
    New-Item -ItemType Directory -Force -Path $Work | Out-Null
    $errCollector = [ordered]@{ id = 'p5-err'; name = 'p5-err'; enabled = $true
        triggers = @([ordered]@{ guid = 'p5e'; typeId = 'system_log'; enabled = $true; config = @{ text = '✗' } })
        actions = @(Act 'java_script' @{ script = 'String p = macro.getVariable("errs"); String t = macro.getVariable("log_text"); macro.setGlobalVariable("errs", (p == null ? "" : p) + macro.getVariable("log_macro") + "|" + t + "\n"); return "ok";'; variable = 'o'; scope = 'local' }) }
    $envNote = '环境限制：需要'
    $macros5 = @(
        (Mark 'sw_manual' 'manual' @{}),
        $errCollector,
        (Mark 'sw_assistant' 'assistant_activated' @{}),
        (Mark 'sw_calendarev' 'calendar_event' @{ title = 'MR' }),
        (Mark 'sw_celltower' 'cell_tower' @{ ids = '47108' }),
        (Mark 'sw_headphonesin' 'headphones_plugged' @{}), (Mark 'sw_headphonesout' 'headphones_unplugged' @{}),
        (Mark 'sw_ipchange' 'ip_address_changed' @{ mode = 'any' }),
        (Mark 'sw_musicplaying' 'music_playing' @{}), (Mark 'sw_musicstopped' 'music_stopped' @{}),
        (Mark 'sw_pebble' 'pebble_message' @{ uuid = 'p5' }),
        (Mark 'sw_screencontent' 'screen_content' @{ text = 'Network' }),
        (Mark 'sw_simchanged' 'sim_changed' @{}),
        (Mark 'sw_st_airplane' 'state_airplane_mode' @{ mode = 'on' }),
        (Mark 'sw_st_bluetooth' 'state_bluetooth' @{ mode = 'on' }),
        (Mark 'sw_st_celltype' 'state_cell_type' @{ value = '3g' }),
        (Mark 'sw_st_data' 'state_data' @{ mode = 'off' }),
        (Mark 'sw_st_roaming' 'state_roaming' @{ mode = 'on' }),
        (Mark 'sw_st_signal' 'state_signal' @{ mode = 'on' }),
        (Mark 'sw_st_valarm' 'state_volume_alarm' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_st_vnotif' 'state_volume_notification' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_st_vring' 'state_volume_ring' @{ mode = 'above'; level = '50' }),
        (Mark 'sw_toast' 'toast_posted' @{ app = 'com.android.settings'; text = '' }),
        (Mark 'sw_usbtrethon' 'usb_tethering_on' @{}), (Mark 'sw_usbrethoff' 'usb_tethering_off' @{}),
        (Mark 'sw_wificonn' 'wifi_connected' @{ ssid = '' }), (Mark 'sw_wifidisc' 'wifi_disconnected' @{}),
        (Mark 'sw_workoff' 'work_profile_off' @{}), (Mark 'sw_workon' 'work_profile_on' @{}),
        (Setter 'p5-speak' @((Act 'speak' @{ text = 'MacroRestore 第十四批扫测，朗读一段较长的文字，让音乐活跃状态维持足够久，以便三秒一次的轮询能观察到。' })))
    )
    Adb @('install', '-r', '-g', (Resolve-Path $Apk).Path) | Out-Null
    Sh "appops set $Pkg GET_USAGE_STATS allow" | Out-Null
    Adb @('root') | Out-Null; Start-Sleep 3; Adb @('wait-for-device') | Out-Null
    Unlock-Device
    # 基线：WiFi/蓝牙/热点/飞行模式关，三路音量低，数据开、漫游关，工作资料停止（安静模式 = 关），日历里放一个 4 分钟后开始的事件
    $nowMs = [long](([datetimeoffset]::UtcNow.ToUnixTimeMilliseconds()))
    # 工作资料：没有就建（已存在会报错，忽略）；音量三路先置低（模拟器要去掉 -no-audio 启动，否则音量固定、set 不生效）
    Sh "pm create-user --profileOf 0 --managed Work 2>/dev/null; svc wifi disable; svc bluetooth disable; cmd wifi stop-softap 2>/dev/null; cmd connectivity airplane-mode disable; svc data enable; setprop gsm.operator.isroaming false; cmd media_session volume --stream 2 --set 1; cmd media_session volume --stream 5 --set 1; cmd media_session volume --stream 4 --set 1; am stop-user -w 10 2>/dev/null; content delete --uri content://com.android.calendar/events; content delete --uri content://com.android.calendar/calendars; content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=mr%40local&account_type=LOCAL' --bind account_name:s:mr@local --bind account_type:s:LOCAL --bind name:s:MR --bind calendar_displayName:s:MR --bind ownerAccount:s:mr@local --bind visible:i:1 --bind sync_events:i:1; content insert --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name=mr%40local&account_type=LOCAL' --bind calendar_id:i:1 --bind title:s:MR-Sweep --bind dtstart:l:$($nowMs + 240000) --bind dtend:l:$($nowMs + 600000) --bind eventTimezone:s:UTC" | Out-Null
    Sh "am force-stop $Pkg" | Out-Null
    Sh "run-as $Pkg rm -f shared_prefs/global_variables.xml files/macros.json" | Out-Null
    $json6 = Join-Path $Work 'macros-phase5.json'
    [IO.File]::WriteAllText($json6, ([ordered]@{ version = 1; exportedAt = 0; macros = $macros5 } | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding $false))
    Get-Content $json6 -Raw | & $Adb shell "run-as $Pkg sh -c 'cat > files/macros.json'"
    Sh "pm grant $Pkg android.permission.READ_PHONE_STATE; pm grant $Pkg android.permission.ACCESS_FINE_LOCATION; pm grant $Pkg android.permission.READ_CALENDAR; pm grant $Pkg android.permission.RECEIVE_SMS; pm grant $Pkg android.permission.WRITE_SETTINGS; pm grant $Pkg android.permission.WRITE_SECURE_SETTINGS" | Out-Null
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null
    Enable-A11y
    Start-Sleep 8
    Assert-DeviceHealthy '启动后'
    $results5 = New-Object System.Collections.Generic.List[object]
    function Note([string]$id, [string]$stimulus, [string]$note = '') {
        $results5.Add([pscustomobject]@{ 触发器 = $id; 刺激 = $stimulus; 结果 = $(if (Fired $id) { '触发' } else { '未触发' }); 备注 = $note })
    }
    # 手动触发 = 界面上的「立即运行」按钮（MacroDroid 的播放按钮同理，直接运行宏）
    Sh "am start -W -n $Pkg/.ui.MainActivity" | Out-Null; Start-Sleep 3
    $tapped = Ui-Tap 'content-desc' '立即运行'
    Start-Sleep 3
    Note 'sw_manual' "打开宏列表，点第一张卡片（sw_manual）的「立即运行」（点到=$tapped）"
    # 助手唤起：打开 Google 搜索窗口
    Sh 'am start -a android.intent.action.ASSIST' | Out-Null; Start-Sleep 4
    Note 'sw_assistant' 'am start -a android.intent.action.ASSIST（Google 搜索窗口）'
    Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 2
    # 屏幕出现文字：设置首页有「Network & internet」
    Sh 'am start -W -a android.settings.SETTINGS' | Out-Null; Start-Sleep 4
    # 设置页冷启动慢时窗口内容事件晚到（第六轮偶发未触发、手动热启动复测即触发）：没触发就回桌面热启动再开一次
    if (-not (Fired 'sw_screencontent')) { Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 1; Sh 'am start -W -a android.settings.SETTINGS' | Out-Null; Start-Sleep 4 }
    Note 'sw_screencontent' '打开设置（屏幕含 Network）'
    Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 2
    # Toast：设置 → 关于手机 → 滚到底 → 连点「Build number」6 次，设置自己弹 Toast（这页 uiautomator 拿不到 idle，用固定坐标：pixel_5 1080x2340）
    Sh 'am start -W -a android.settings.DEVICE_INFO_SETTINGS' | Out-Null; Start-Sleep 4
    Sh 'am force-stop com.android.settings' | Out-Null; Start-Sleep 1
    Sh 'am start -W -a android.settings.DEVICE_INFO_SETTINGS' | Out-Null; Start-Sleep 4
    Sh 'input swipe 540 1800 540 500; sleep 1; for i in 1 2 3 4 5 6; do input tap 540 2090; sleep 0.4; done' | Out-Null
    Start-Sleep 3
    Note 'sw_toast' '设置 → 关于手机 → 滚到底 → 连点「Build number」6 次（设置弹「You are now … developer」Toast）'
    Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 2
    # 飞行模式开 → 飞行模式状态 on、蜂窝信号失效（等级 0）；再关 → 制式从 unknown 回到 3g、信号恢复
    Sh 'cmd connectivity airplane-mode enable' | Out-Null; Start-Sleep 8
    Note 'sw_st_airplane' 'cmd connectivity airplane-mode enable'
    Sh 'cmd connectivity airplane-mode disable' | Out-Null; Start-Sleep 10
    Note 'sw_st_celltype' '飞行模式关 → 蜂窝网络类型回到 HSPA（3g）'
    Note 'sw_st_signal' '飞行模式关 → 蜂窝信号恢复（等级 > 0；开关类 5 秒轮询）'
    Sh 'svc data disable' | Out-Null; Start-Sleep 7
    Note 'sw_st_data' 'svc data disable'
    Sh 'svc data enable' | Out-Null; Start-Sleep 4
    Sh 'setprop gsm.operator.isroaming true' | Out-Null; Start-Sleep 7
    Note 'sw_st_roaming' 'setprop gsm.operator.isroaming true（开关类 5 秒轮询）'
    Sh 'setprop gsm.operator.isroaming false' | Out-Null; Start-Sleep 4
    Sh "am broadcast -a android.telephony.action.CARRIER_CONFIG_CHANGED" | Out-Null; Start-Sleep 3
    Note 'sw_simchanged' 'root 发 CARRIER_CONFIG_CHANGED 广播'
    Note 'sw_celltower' '启动时 dispatchCell 读到已注册小区 47108'
    Note 'sw_calendarev' "启动时日历检查发现 4 分钟后开始的 MR-Sweep（10 分钟窗口）"
    Sh 'svc bluetooth enable' | Out-Null; Start-Sleep 7
    Note 'sw_st_bluetooth' 'svc bluetooth enable'
    Sh "cmd media_session volume --stream 2 --set 7" | Out-Null; Start-Sleep 7
    Note 'sw_st_vring' 'cmd media_session volume --stream 2 --set 7（铃声音量最大 = 100%；三路最大索引都是 7，超出会被拒）'
    Sh "cmd media_session volume --stream 5 --set 7" | Out-Null; Start-Sleep 7
    Note 'sw_st_vnotif' 'cmd media_session volume --stream 5 --set 7（通知音量最大）'
    Sh "cmd media_session volume --stream 4 --set 7" | Out-Null; Start-Sleep 7
    Note 'sw_st_valarm' 'cmd media_session volume --stream 4 --set 7（闹钟音量最大）'
    Sh 'cmd media_session volume --stream 2 --set 1; cmd media_session volume --stream 5 --set 1; cmd media_session volume --stream 4 --set 1' | Out-Null
    Sh 'am broadcast -a android.intent.action.HEADSET_PLUG --ei state 1 --es name MR-Headset' | Out-Null; Start-Sleep 3
    Note 'sw_headphonesin' 'root 发 HEADSET_PLUG（state=1）'
    Sh 'am broadcast -a android.intent.action.HEADSET_PLUG --ei state 0 --es name MR-Headset' | Out-Null; Start-Sleep 3
    Note 'sw_headphonesout' 'root 发 HEADSET_PLUG（state=0）'
    # 模拟器的 AndroidWifi 没有真实外网，联网校验失败几次后框架会把自动连接永久禁用（NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT），要显式连接
    Sh 'svc wifi enable; sleep 3; cmd wifi connect-network AndroidWifi open' | Out-Null; Start-Sleep 15
    Note 'sw_wificonn' 'cmd wifi connect-network AndroidWifi open（显式连接）'
    Note 'sw_ipchange' 'WiFi 成为默认网络 → 活动网络 IPv4 变化（mode=any）'
    Sh 'svc wifi disable' | Out-Null; Start-Sleep 8
    Note 'sw_wifidisc' 'svc wifi disable'
    Sh 'am broadcast -a android.net.conn.TETHER_STATE_CHANGED --esa tetherArray rndis0' | Out-Null; Start-Sleep 3
    Note 'sw_usbtrethon' 'root 发 TETHER_STATE_CHANGED（tetherArray=rndis0）'
    Sh 'am broadcast -a android.net.conn.TETHER_STATE_CHANGED --esa tetherArray wlan0' | Out-Null; Start-Sleep 3
    Note 'sw_usbrethoff' 'root 发 TETHER_STATE_CHANGED（tetherArray=wlan0，非 USB）'
    # 工作资料的「安静模式」标志只能从桌面切（MacroDroid 同样读 isQuietModeEnabled）：抽屉 → 长按 Work 标签 → Pause work apps → 再点 Unpause
    $workId = (Sh "pm list users | grep -oE 'UserInfo\{[0-9]+:Work' | grep -oE '[0-9]+' | head -1")
    Sh "am start-user -w $workId" | Out-Null; Start-Sleep 8
    Sh 'input keyevent KEYCODE_HOME; sleep 1; input swipe 540 2000 540 800; sleep 2; input swipe 777 737 777 737 1500; sleep 2; input tap 750 2140' | Out-Null; Start-Sleep 10
    Note 'sw_workoff' "工作资料（用户 $workId）运行中 → 桌面 Work 标签 → Pause work apps（安静模式开；5 秒轮询）"
    Sh 'input tap 777 737; sleep 2; input tap 540 1143' | Out-Null; Start-Sleep 10
    Note 'sw_workon' '桌面 Work 标签 → Unpause（安静模式关）'
    Sh 'input keyevent KEYCODE_HOME' | Out-Null; Start-Sleep 1
    Invoke-Macro 'p5-speak'; Start-Sleep 6
    Note 'sw_musicplaying' 'speak 动作朗读长文本（TTS 走媒体流；3 秒轮询）'
    Start-Sleep 30
    Note 'sw_musicstopped' '朗读结束后 isMusicActive 变 false'
    Sh "am broadcast -a com.getpebble.action.RECEIVE_p5 --es message_data '[{`"1`":`"p5`"}]'" | Out-Null; Start-Sleep 3
    Note 'sw_pebble' 'root 发 PebbleKit RECEIVE_p5 广播（message_data）'
    foreach ($pair in @(
        @('bluetooth_device_connected', '蓝牙设备连接（ACL）：模拟器无法配对，且广播需要 BluetoothDevice extra'),
        @('bluetooth_beacon', 'BLE 信标：模拟器周围没有信标可扫'),
        @('data_sms_received', '数据短信（端口寻址）：需要真实短信带 pdus，模拟器 sms send 不支持端口'),
        @('email_received', '收到邮件：模拟器没有邮件应用'),
        @('fingerprint_gesture', '指纹手势：模拟器没有指纹传感器'),
        @('media_track_changed', '曲目变化：需要带 MediaSession 的媒体类通知，模拟器没有音乐应用'),
        @('shizuku_started', 'Shizuku 启动：需要 Shizuku 应用'), @('shizuku_stopped', 'Shizuku 停止：需要 Shizuku 应用'),
        @('significant_motion', '显著运动传感器：模拟器没有 TYPE_SIGNIFICANT_MOTION'),
        @('state_fold_angle', '折叠角度：模拟器没有铰链角度传感器'),
        @('state_dock', '底座：读的是系统的粘性 DOCK_EVENT 广播，shell 发的广播不粘性，需要真实底座'),
        @('state_hotspot', '热点：模拟器 WiFi HAL 不支持 SoftAp（dumpsys wifi 里 SoftApManagers:0，cmd wifi start-softap 起不来）'),
        @('state_headphones', '耳机状态：AudioService 不随广播变化，模拟器没有耳机'),
        @('state_nfc', 'NFC：模拟器没有 NFC 适配器'),
        @('state_torch', '手电筒：模拟器没有闪光灯'),
        @('state_usb_device', 'USB 外设：模拟器没有 USB 设备'),
        @('state_vpn', 'VPN：需要 VPN 应用'),
        @('wear_data', 'Wear 数据：需要 Wear OS 手表/Play 服务'), @('wear_message', 'Wear 消息：需要 Wear OS 手表/Play 服务')
    )) { $results5.Add([pscustomobject]@{ 触发器 = $pair[0]; 刺激 = '无'; 结果 = '环境限制'; 备注 = $pair[1] }) }
    Write-Output ''
    $results5 | Format-Table -AutoSize | Out-String -Width 170
    $results5 | Export-Csv -Encoding UTF8 (Join-Path $Work 'phase5-results.csv')
    $fired5 = @($results5 | Where-Object { $_.结果 -eq '触发' }).Count; $miss5 = @($results5 | Where-Object { $_.结果 -eq '未触发' })
    "触发 $fired5 / 可刺激 $($results5.Count - 19)；未触发 $($miss5.Count)：$(($miss5 | ForEach-Object { $_.触发器 }) -join ', ')"
    $prefs5 = (Prefs).Replace('&#10;', "`n")
    $errs5 = [regex]::Match($prefs5, 'name="errs">([^<]*)<').Groups[1].Value
    if ($errs5.Trim()) { Write-Output '--- 本批 ✗ 日志 ---'; Write-Output $errs5.Trim() }
    # 恢复系统状态
    Sh "svc wifi enable; svc bluetooth disable; cmd connectivity airplane-mode disable; svc data enable; setprop gsm.operator.isroaming false; cmd wifi stop-softap 2>/dev/null; content delete --uri content://com.android.calendar/events; content delete --uri content://com.android.calendar/calendars; for u in `$(pm list users | grep -oE 'UserInfo\{[0-9]+:Work' | grep -oE '[0-9]+'); do pm remove-user `$u 2>/dev/null; done; input keyevent KEYCODE_HOME" | Out-Null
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
    @{ id = 'sw_tile'; do = { Sh "cmd statusbar add-tile $Pkg/$Pkg.triggers.QuickTileService1; cmd statusbar expand-settings" | Out-Null; Start-Sleep 4; Sh "cmd statusbar click-tile $Pkg/$Pkg.triggers.QuickTileService1; cmd statusbar collapse" | Out-Null }; wait = 3; note = '展开快捷设置让磁贴服务绑定后点磁贴' }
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

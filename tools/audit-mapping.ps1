$ErrorActionPreference = 'Stop'
# 语义对照表：每个 MacroDroid 类型类 → 反编译 Info 类引用的 R.string 键 → zh-rCN 文案 → 本工程 typeId 与目录名称。
# 账本（coverage.json）只证明「有映射」；这张表用来逐条核对映射在语义上对不对。
$java = 'D:\Codex\work\macrodroid-decompile-20261231\jadx-fresh\project\app\src\main'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$coverage = Get-Content (Join-Path $root 'docs/coverage.json') -Raw | ConvertFrom-Json

$strings = @{}
foreach ($file in 'values-zh-rCN/strings.xml', 'values/strings.xml') {
    $path = Join-Path $java "res/$file"
    if (-not (Test-Path $path)) { continue }
    foreach ($m in [regex]::Matches([IO.File]::ReadAllText($path), '<string name="([^"]+)">(.*?)</string>', 'Singleline')) {
        $value = $m.Groups[2].Value -replace '<[^>]+>', '' -replace '\\n', ' ' -replace '&amp;', '&' -replace '&quot;', '"' -replace "\\'", "'"
        if ($file -like 'values-zh*' -or -not $strings.ContainsKey($m.Groups[1].Value)) { $strings[$m.Groups[1].Value] = $value }
    }
}

$names = @{ trigger = @{}; action = @{}; constraint = @{} }
$catalogFiles = @{ trigger = 'triggers/TriggerCatalog.kt'; action = 'action/ActionCatalog.kt'; constraint = 'constraint/ConstraintCatalog.kt' }
foreach ($kind in 'trigger', 'action', 'constraint') {
    $text = [IO.File]::ReadAllText((Join-Path $root "app/src/main/kotlin/dev/niza/macrorestore/$($catalogFiles[$kind])"))
    foreach ($m in [regex]::Matches($text, '(?:simple|one)\(\s*"([^"]+)"\s*,\s*"([^"]+)"')) { $names[$kind][$m.Groups[1].Value] = $m.Groups[2].Value }
    foreach ($m in [regex]::Matches($text, 'Info\(\s*typeId\s*=\s*"([^"]+)"\s*,\s*name\s*=\s*"([^"]+)"')) { $names[$kind][$m.Groups[1].Value] = $m.Groups[2].Value }
}

$md = New-Object System.Text.StringBuilder
[void]$md.AppendLine('# MacroDroid 类 → 本工程实现 对照表')
[void]$md.AppendLine('')
[void]$md.AppendLine("由 ``tools/audit-mapping.ps1`` 生成（$((Get-Date).ToString('yyyy-MM-dd'))）。「MacroDroid 文案」取自反编译产物 `values-zh-rCN/strings.xml` 里 Info 类引用的 `R.string` 键（没有中文就退英文）；「本工程」是目录 typeId 与名称。状态类规格（Wi-Fi/蓝牙/亮度…）由 `SettingSpecs` 生成，名称一栏写「状态规格」。")
foreach ($kind in 'trigger', 'action', 'constraint') {
    $label = @{ trigger = '触发器'; action = '动作'; constraint = '约束' }[$kind]
    [void]$md.AppendLine(''); [void]$md.AppendLine("## $label"); [void]$md.AppendLine('')
    [void]$md.AppendLine('| MacroDroid 类 | MacroDroid 文案 | 本工程 typeId | 本工程名称 |')
    [void]$md.AppendLine('| --- | --- | --- | --- |')
    $packageDir = @{ trigger = 'triggers'; action = 'action'; constraint = 'constraint' }[$kind]
    $infoDir = Join-Path $java "java/com/arlosoft/macrodroid/$packageDir/info"
    foreach ($e in ($coverage.entries | Where-Object kind -eq $kind | Sort-Object class)) {
        $infoPath = Join-Path $infoDir "$($e.class)Info.java"
        $text = ''
        $keys = @()
        if (Test-Path $infoPath) {
            $text = [IO.File]::ReadAllText($infoPath)
            $keys = @([regex]::Matches($text, "R\.string\.($kind`_[a-z0-9_]+)") | ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique)
        }
        $nameKey = $keys | Where-Object { $_ -notmatch '_(help|option|options|title|desc|description|summary|hint|warning|message|dialog|picker|not_|error|invalid|required|toast)$' -and $_ -notmatch '_option_' } | Sort-Object Length | Select-Object -First 1
        $mdName = if ($nameKey) { $strings[$nameKey] } else { '' }
        if (-not $mdName) { $mdName = if ($keys.Count) { ($keys | ForEach-Object { $strings[$_] } | Where-Object { $_ } | Select-Object -First 1) } else { '' } }
        if (-not $mdName) { $mdName = "（Info 类无文案：$($keys -join ',')）" }
        $ours = $names[$kind][$e.typeId]
        if (-not $ours) { $ours = '状态规格' }
        $mdName = $mdName.Replace('|', '｜')
        $ours = $ours.Replace('|', '｜')
        [void]$md.AppendLine("| $($e.class) | $mdName | ``$($e.typeId)`` | $ours |")
    }
}
[IO.File]::WriteAllText((Join-Path $root 'docs/mapping.md'), $md.ToString(), (New-Object System.Text.UTF8Encoding $false))
"docs/mapping.md written: $($md.Length) chars"

# =============================================================================
# check_r1_save_regression.ps1 — R1（富文本保存丢失）端到端保存回归检查
# =============================================================================
# 用 adb 驱动模拟器完成一次真实用户路径：
#   播种脚本独占的 Markdown 测试文件 → 列表打开 → 编辑模式输入内容
#   → 切富文本追加内容 → 切预览 → 保存 → 强制停止 App → 重新打开 → 读回磁盘内容
# 断言保存后的磁盘内容与重开后一致，且包含键入的全部标记；失败时输出卡住步骤。
#
# 前置条件：
#   - 已连接且启动完成的一次性模拟器（默认 emulator-5554），adb 在 PATH 中
#   - 脚本拒绝真机；不会自动卸载应用，不会清除应用数据
#   - 目标包必须是 debuggable 构建（脚本用 run-as 读内部存储断言内容）；
#     release 包在模拟器上会被 AntiDebug 判定 SUSPICIOUS 并禁用写入，无法用于本检查。
#     构建示例：./gradlew.bat :app:assembleProductionDebug
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts/check_r1_save_regression.ps1
#   powershell -ExecutionPolicy Bypass -File scripts/check_r1_save_regression.ps1 `
#       -Apk app/build/outputs/apk/production/debug/app-production-debug.apk
#   可选参数：-Serial（默认 emulator-5554）、-Package（默认 com.draftpeek）、
#             -Apk（仅覆盖安装，失败即停止）、-TimeoutSec（单步等待上限，默认 20）、
#             -ArtifactDir（失败截图目录）
#   清理边界：仅删除本脚本创建的 r1_check_*.md、/sdcard/r1_ui.xml、
#             /sdcard/r1_fail_*.png 与 %TEMP%/r1_ui.xml；宿主 artifact 保留。
#
# 退出码：0 = PASS；1 = FAIL（日志含失败步骤与最后一个界面快照路径）
# =============================================================================

[CmdletBinding()]
param(
    [string]$Serial = "emulator-5554",
    [string]$Package = "com.draftpeek",
    [string]$Apk = "",
    [int]$TimeoutSec = 20,
    [string]$ArtifactDir = ""
)

$ErrorActionPreference = "Stop"
$Pkg = $Package
$script:StepNo = 0
$script:LastXml = ""
$script:FileName = ""
$script:ExpectedContent = ""
$script:RemoteArtifacts = @()
$script:RunId = "r1_" + (Get-Date -Format "yyyyMMdd_HHmmss")

if ([string]::IsNullOrWhiteSpace($ArtifactDir)) {
    $ArtifactDir = Join-Path (Get-Location) "build\r1-save-regression"
}
if (-not (Test-Path $ArtifactDir)) { New-Item -ItemType Directory -Path $ArtifactDir -Force | Out-Null }

function Write-Info([string]$Message) { Write-Host "[INFO] $Message" -ForegroundColor Cyan }
function Write-Ok([string]$Message)   { Write-Host "[ OK ] $Message" -ForegroundColor Green }
function Write-Err([string]$Message)  { Write-Host "[FAIL] $Message" -ForegroundColor Red }

function Invoke-Adb {
    param([string[]]$AdbArgs, [switch]$AllowFail)
    $output = & adb -s $Serial @AdbArgs 2>&1
    $code = $LASTEXITCODE
    $text = ($output | Out-String).Trim()
    if ($code -ne 0 -and -not $AllowFail) {
        throw "adb $($AdbArgs -join ' ') 失败（exit=$code）：$text"
    }
    return [pscustomobject]@{ Code = $code; Text = $text }
}

function Add-RemoteArtifact([string]$Path) {
    if ($script:RemoteArtifacts -notcontains $Path) { $script:RemoteArtifacts += $Path }
}

function Assert-EmulatorOnly {
    $props = Invoke-Adb @("shell", "getprop", "ro.kernel.qemu")
    $hardware = (Invoke-Adb @("shell", "getprop", "ro.hardware")).Text
    $model = (Invoke-Adb @("shell", "getprop", "ro.product.model")).Text
    $isEmulator = $props.Text.Trim() -eq "1" -or
        $hardware -match "(?i)ranchu|goldfish|emulator" -or
        $model -match "(?i)emulator|sdk_gphone"
    if (-not $isEmulator) {
        throw "安全拒绝：$Serial 不是可识别的一次性模拟器（qemu=$($props.Text), hardware=$hardware, model=$model）。本脚本不会在真机上安装、创建文件或卸载应用。"
    }
    Write-Info "一次性模拟器检查通过：qemu=$($props.Text), hardware=$hardware, model=$model"
}

function Wait-AnyLabel {
    param([string[]]$Values, [int]$Seconds = -1)
    if ($Seconds -lt 0) { $Seconds = $TimeoutSec }
    foreach ($attr in @("content-desc", "text")) {
        $node = Wait-AnyNode -Values $Values -Attr $attr -Seconds $Seconds
        if ($null -ne $node) { return $node }
    }
    return $null
}

function Find-AnyLabel([string]$Xml, [string[]]$Values) {
    foreach ($attr in @("content-desc", "text")) {
        foreach ($value in $Values) {
            $nodes = @(Find-Nodes -Xml $Xml -Value $value -Attr $attr)
            if ($nodes.Count -gt 0) { return $nodes[0] }
        }
    }
    return $null
}

function Find-EditorInputNode([string]$Xml) {
    foreach ($class in @("io.github.rosemoe.sora.widget.CodeEditor", "android.widget.EditText", "android.widget.ScrollView")) {
        $escaped = [regex]::Escape($class)
        $pattern = '<node[^>]*class="' + $escaped + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
        $candidates = @()
        foreach ($m in [regex]::Matches($Xml, $pattern)) {
            $l = [int]$m.Groups[1].Value; $t = [int]$m.Groups[2].Value
            $r = [int]$m.Groups[3].Value; $b = [int]$m.Groups[4].Value
            if ($r -le $l -or $b -le $t) { continue }
            $candidates += [pscustomobject]@{
                X = [int](($l + $r) / 2); Y = [int](($t + $b) / 2)
                L = $l; T = $t; R = $r; B = $b
                Area = ($r - $l) * ($b - $t)
            }
        }
        if ($candidates.Count -gt 0) {
            return $candidates | Sort-Object -Property Area -Descending | Select-Object -First 1
        }
    }
    return $null
}

function Wait-EditorInput([int]$Seconds = -1) {
    if ($Seconds -lt 0) { $Seconds = $TimeoutSec }
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        $xml = Get-UiXml
        Dismiss-AnrIfPresent $xml
        $node = Find-EditorInputNode $xml
        if ($null -ne $node) { return $node }
        Start-Sleep -Milliseconds 700
    } while ((Get-Date) -lt $deadline)
    return $null
}

function Get-ContentHash([string]$Content) {
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($Content)
        $hash = $sha.ComputeHash($bytes)
        return [Convert]::ToHexString($hash).ToLowerInvariant()
    } finally {
        $sha.Dispose()
    }
}

function Remove-TestArtifacts {
    if ($script:FileName) {
        Invoke-Adb @("shell", "run-as", $Pkg, "rm", "-f", "files/user_files/$($script:FileName).md") -AllowFail | Out-Null
    }
    foreach ($remote in @("/sdcard/r1_ui.xml") + @($script:RemoteArtifacts)) {
        Invoke-Adb @("shell", "rm", "-f", $remote) -AllowFail | Out-Null
    }
    $localDump = Join-Path $env:TEMP "r1_ui.xml"
    if (Test-Path -LiteralPath $localDump) { Remove-Item -LiteralPath $localDump -Force -ErrorAction SilentlyContinue }
}

function Get-UiXml {
    Add-RemoteArtifact "/sdcard/r1_ui.xml"
    $local = Join-Path $env:TEMP "r1_ui.xml"
    $lastError = ""
    for ($attempt = 1; $attempt -le 3; $attempt++) {
        Invoke-Adb @("shell", "rm", "-f", "/sdcard/r1_ui.xml") -AllowFail | Out-Null
        $dump = Invoke-Adb @("shell", "uiautomator", "dump", "/sdcard/r1_ui.xml") -AllowFail
        if ($dump.Code -eq 0) {
            $pull = Invoke-Adb @("pull", "/sdcard/r1_ui.xml", $local) -AllowFail
            if ($pull.Code -eq 0) {
                $raw = [System.IO.File]::ReadAllText($local)
                # uiautomator 对 & < > 做 XML 转义；解码后再按可见文本匹配
                $script:LastXml = $raw.Replace("&amp;", "&").Replace("&lt;", "<").Replace("&gt;", ">").Replace("&quot;", '"')
                return $script:LastXml
            }
            $lastError = "拉取 UI dump 失败：$($pull.Text)"
        } else {
            $lastError = "uiautomator dump 失败：$($dump.Text)"
        }
        Start-Sleep -Milliseconds 500
    }
    throw $lastError
}

# 若系统 ANR 弹窗挡住界面（慢速模拟器首次启动常见），点 Wait 继续
function Dismiss-AnrIfPresent([string]$Xml) {
    if ($Xml -match "isn't responding" -or $Xml -match "没有响应") {
        $wait = Find-Nodes -Xml $Xml -Value "Wait"
        if ($wait.Count -eq 0) { $wait = Find-Nodes -Xml $Xml -Value "等待" }
        if ($wait.Count -gt 0) {
            Tap-Node $wait[0]
            Start-Sleep -Milliseconds 600
        }
    }
}

# 返回所有匹配节点的屏幕坐标（bounds 中心点）；Attr 可选 text / content-desc
function Find-Nodes {
    param([string]$Xml, [string]$Value, [string]$Attr = "text")
    $escaped = [regex]::Escape($Value)
    $pattern = '<node[^>]*' + $Attr + '="' + $escaped + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
    $result = @()
    foreach ($m in [regex]::Matches($Xml, $pattern)) {
        $l = [int]$m.Groups[1].Value; $t = [int]$m.Groups[2].Value
        $r = [int]$m.Groups[3].Value; $b = [int]$m.Groups[4].Value
        $result += [pscustomobject]@{
            X = [int](($l + $r) / 2); Y = [int](($t + $b) / 2)
            L = $l; T = $t; R = $r; B = $b
        }
    }
    return $result
}

function Find-ClassNode {
    param([string]$Xml, [string]$Class)
    $escaped = [regex]::Escape($Class)
    $pattern = '<node[^>]*class="' + $escaped + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
    $m = [regex]::Match($Xml, $pattern)
    if (-not $m.Success) { return $null }
    $l = [int]$m.Groups[1].Value; $t = [int]$m.Groups[2].Value
    $r = [int]$m.Groups[3].Value; $b = [int]$m.Groups[4].Value
    return [pscustomobject]@{ X = [int](($l + $r) / 2); Y = [int](($t + $b) / 2); L = $l; T = $t; R = $r; B = $b }
}

function Tap-Point([int]$X, [int]$Y) {
    Invoke-Adb @("shell", "input", "tap", "$X", "$Y") | Out-Null
}

function Tap-Node($Node) {
    if ($null -eq $Node) { throw "目标节点不存在，无法点击" }
    Tap-Point $Node.X $Node.Y
}

# 等待某文本/内容描述出现，返回节点；超时返回 $null
function Wait-Node {
    param([string]$Value, [string]$Attr = "text", [int]$Seconds = -1, [scriptblock]$Filter = $null)
    if ($Seconds -lt 0) { $Seconds = $TimeoutSec }
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        $xml = Get-UiXml
        Dismiss-AnrIfPresent $xml
        $nodes = Find-Nodes -Xml $xml -Value $Value -Attr $Attr
        if ($Filter) { $nodes = @($nodes | Where-Object $Filter) }
        if ($nodes.Count -gt 0) { return $nodes[0] }
        Start-Sleep -Milliseconds 700
    } while ((Get-Date) -lt $deadline)
    return $null
}

function Wait-AnyNode {
    param([string[]]$Values, [string]$Attr = "text", [int]$Seconds = -1)
    if ($Seconds -lt 0) { $Seconds = $TimeoutSec }
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        $xml = Get-UiXml
        Dismiss-AnrIfPresent $xml
        foreach ($v in $Values) {
            $nodes = Find-Nodes -Xml $xml -Value $v -Attr $Attr
            if ($nodes.Count -gt 0) { return [pscustomobject]@{ Value = $v; Node = $nodes[0] } }
        }
        Start-Sleep -Milliseconds 700
    } while ((Get-Date) -lt $deadline)
    return $null
}

function Type-Ascii([string]$Text) {
    # adb input text 用 %s 表示空格；本脚本只使用字母/数字/下划线/空格
    $encoded = $Text -replace " ", "%s"
    Invoke-Adb @("shell", "input", "text", $encoded) | Out-Null
}

function Save-Diagnostic([string]$Tag) {
    try {
        $name = "r1_fail_$Tag.png"
        $remote = "/sdcard/$name"
        Add-RemoteArtifact $remote
        Invoke-Adb @("shell", "screencap", "-p", $remote) -AllowFail | Out-Null
        Invoke-Adb @("pull", $remote, (Join-Path $ArtifactDir $name)) -AllowFail | Out-Null
        $xmlPath = Join-Path $ArtifactDir "r1_fail_$Tag.xml"
        $script:LastXml | Set-Content -Path $xmlPath -Encoding UTF8
        Write-Err "诊断快照：$(Join-Path $ArtifactDir $name) ／ $xmlPath"
    } catch {
        Write-Err "诊断快照保存失败：$($_.Exception.Message)"
    }
}

function Step {
    param([string]$Name, [scriptblock]$Body)
    $script:StepNo++
    Write-Host ("[STEP {0}] {1} ..." -f $script:StepNo, $Name)
    try {
        & $Body
        Write-Ok ("[STEP {0}] {1}" -f $script:StepNo, $Name)
    } catch {
        Write-Err ("[STEP {0}] {1} — {2}" -f $script:StepNo, $Name, $_.Exception.Message)
        throw
    }
}

function Get-RemoteFileContent([string]$Name) {
    $cat = Invoke-Adb @("shell", "run-as", $Pkg, "cat", "files/user_files/$Name") -AllowFail
    if ($cat.Code -ne 0) { return "" }
    return $cat.Text
}

function Write-RemoteFileContent([string]$Name, [string]$Content) {
    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = "adb"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    foreach ($arg in @("-s", $Serial, "shell", "run-as", $Pkg, "tee", "files/user_files/$Name")) {
        $psi.ArgumentList.Add($arg)
    }
    $process = [System.Diagnostics.Process]::Start($psi)
    $process.StandardInput.Write($Content)
    $process.StandardInput.Close()
    $stdout = $process.StandardOutput.ReadToEnd()
    $stderr = $process.StandardError.ReadToEnd()
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) {
        throw "写入测试文件失败：exit=$($process.ExitCode) stderr=$stderr"
    }
}

function Wait-RemoteContent([string]$Name, [string[]]$Markers, [int]$Seconds = -1) {
    if ($Seconds -lt 0) { $Seconds = $TimeoutSec }
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        $content = Get-RemoteFileContent $Name
        if (-not [string]::IsNullOrWhiteSpace($content)) {
            $allPresent = $true
            foreach ($marker in $Markers) {
                if (-not $content.Contains($marker)) { $allPresent = $false; break }
            }
            if ($allPresent) { return $content }
        }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $deadline)
    return ""
}

# ---------------------------------------------------------------------------
# 主流程
# ---------------------------------------------------------------------------
Write-Host "=== DraftPeek R1 保存回归检查 ===" -ForegroundColor Cyan
Write-Host "runId=$script:RunId  device=$Serial  package=$Pkg"

try {
    Step "检查设备、系统启动状态与一次性模拟器边界" {
        $devices = (& adb devices 2>&1 | Out-String)
        $deviceLine = ($devices -split "`r?`n" | Where-Object { $_.Trim() -match "^$([regex]::Escape($Serial))\s+device$" })
        if ($deviceLine.Count -eq 0) {
            throw "未找到已授权设备 $Serial。当前 adb devices：`n$devices"
        }
        $boot = (Invoke-Adb @("shell", "getprop", "sys.boot_completed")).Text
        if ($boot -ne "1") { throw "设备尚未启动完成（sys.boot_completed=$boot）" }
        Assert-EmulatorOnly
        $props = Invoke-Adb @("shell", "getprop", "ro.build.version.release")
        Write-Info "Android $($props.Text)"
    }

    if (-not [string]::IsNullOrWhiteSpace($Apk)) {
        Step "仅覆盖安装待测 APK：$Apk" {
            if (-not (Test-Path $Apk)) { throw "APK 不存在：$Apk" }
            $installed = Invoke-Adb @("install", "-r", $Apk)
            if ($installed.Code -ne 0) {
                throw "覆盖安装失败，脚本不会自动卸载或清除数据；请只在一次性模拟器上人工处理签名冲突后重试。exit=$($installed.Code)"
            }
            Write-Info $installed.Text
        }
    }

    Step "确认目标包为 debuggable 构建（run-as 可用）" {
        $runAs = Invoke-Adb @("shell", "run-as", $Pkg, "true") -AllowFail
        if ($runAs.Code -ne 0) {
            throw "run-as 不可用。release 包在模拟器上会被安全门控禁用写入，无法做保存回归；请安装 debuggable 包（:app:assembleProductionDebug）"
        }
        $ver = Invoke-Adb @("shell", "dumpsys", "package", $Pkg) -AllowFail
        $m = [regex]::Match($ver.Text, "versionName=([^\s]+)")
        if ($m.Success) { Write-Info "已安装版本：$($m.Groups[1].Value)" }
    }

    $script:FileName = "r1_check_" + (Get-Date -Format "yyyyMMdd_HHmmss")
    $seedContent = "R1_SEED_" + $script:RunId

    Step "播种脚本独占的 Markdown 测试文件" {
        Invoke-Adb @("shell", "run-as", $Pkg, "mkdir", "-p", "files/user_files") | Out-Null
        Write-RemoteFileContent "$($script:FileName).md" $seedContent
        $seeded = Get-RemoteFileContent "$($script:FileName).md"
        if ($seeded.Trim() -ne $seedContent) { throw "测试种子文件回读失败" }
        Write-Info "测试文件：$($script:FileName).md"
    }

    Step "冷启动应用（force-stop 后重新拉起）" {
        Invoke-Adb @("shell", "am", "force-stop", $Pkg) | Out-Null
        Start-Sleep -Milliseconds 600
        Invoke-Adb @("shell", "monkey", "-p", $Pkg, "-c", "android.intent.category.LAUNCHER", "1") -AllowFail | Out-Null
        $entry = Wait-AnyNode -Values @("Files", "Agree & Start", "Skip") -Seconds 30
        if (-not $entry) { throw "启动 30s 内未出现文件页或首次启动引导" }
        Write-Info "首屏命中：$($entry.Value)"
    }

    Step "处理首次启动引导与条款（如出现）" {
        $xml = Get-UiXml
        $skip = Find-Nodes -Xml $xml -Value "Skip"
        if ($skip.Count -gt 0) {
            Tap-Node $skip[0]
            Start-Sleep -Seconds 1
            $xml = Get-UiXml
        }
        $agree = Find-Nodes -Xml $xml -Value "Agree & Start"
        if ($agree.Count -eq 0) { Write-Info "无需处理（已有用户数据）"; return }
        $checkbox = Find-Nodes -Xml $xml -Value "I have read and agree to the User Agreement, Privacy Policy and the terms above"
        if ($checkbox.Count -gt 0) { Tap-Node $checkbox[0]; Start-Sleep -Milliseconds 400 }
        $agree = Find-Nodes -Xml (Get-UiXml) -Value "Agree & Start"
        if ($agree.Count -eq 0) { throw "同意条款按钮消失，无法继续" }
        Tap-Node $agree[0]
        $ok = Wait-Node -Value "Files" -Seconds 15
        if (-not $ok) { throw "同意条款后未回到文件页" }
    }

    Step "从文件列表打开测试 Markdown" {
        $xml = Get-UiXml
        $target = @(Find-Nodes -Xml $xml -Value "$($script:FileName).md")
        if ($target.Count -eq 0) { $target = @(Find-Nodes -Xml $xml -Value $script:FileName) }
        if ($target.Count -eq 0) {
            $recent = Find-AnyLabel $xml @("Recent", "最近")
            if ($null -ne $recent) {
                Tap-Node $recent
                Start-Sleep -Seconds 1
                $xml = Get-UiXml
                $target = @(Find-Nodes -Xml $xml -Value "$($script:FileName).md")
                if ($target.Count -eq 0) { $target = @(Find-Nodes -Xml $xml -Value $script:FileName) }
            }
        }
        if ($target.Count -eq 0) { throw "文件列表未找到测试文件 $($script:FileName).md" }
        Tap-Node $target[0]
        $editor = Wait-AnyLabel -Values @("富文本", "富文字", "Rich Text", "リッチテキスト", "리치 텍스트", "预览", "預覽", "Preview", "プレビュー", "미리보기", "编辑", "編輯", "Edit", "編集", "편집") -Seconds 20
        if (-not $editor) { throw "打开测试文件后未进入编辑器" }
        Write-Info "编辑器已打开（命中模式标签：$($editor.Value)）"
        $editMode = Wait-AnyLabel -Values @("编辑", "編輯", "Edit", "編集", "편집") -Seconds 10
        if (-not $editMode) { throw "找不到 Edit 模式标签" }
        Tap-Node $editMode.Node
        $nativeInput = Wait-EditorInput -Seconds 15
        if (-not $nativeInput) { throw "切到 Edit 后未找到原生 CodeEditor" }
        Start-Sleep -Milliseconds 600
    }

    $token = "R1_SAVE_CHECK_" + (Get-Date -Format "HHmmss")
    $second = "SECOND_LINE"

    Step "编辑模式输入内容：$token" {
        $editorInput = Wait-EditorInput -Seconds 15
        if (-not $editorInput) { throw "未找到原生编辑器输入节点（CodeEditor/EditText）" }
        Tap-Node $editorInput
        Start-Sleep -Milliseconds 500
        Invoke-Adb @("shell", "input", "keyevent", "123") | Out-Null  # MOVE_END
        Type-Ascii $token
        Invoke-Adb @("shell", "input", "keyevent", "66") | Out-Null  # Enter
        Type-Ascii $second
        Start-Sleep -Milliseconds 900
        $xml = Get-UiXml
        # Sora 原生编辑器可能不向可访问性暴露正文，此处仅作提示；权威断言在保存后的磁盘内容
        if ($xml -notmatch [regex]::Escape($token)) {
            Write-Info "编辑区未暴露文本（原生编辑器可访问性），以富文本/保存后断言为准"
        }
    }

    Step "切换富文本并追加内容（R1 触发路径）" {
        $wysiwyg = Wait-AnyLabel -Values @("富文本", "富文字", "Rich Text", "リッチテキスト", "리치 텍스트") -Seconds 10
        if (-not $wysiwyg) { throw "找不到富文本模式标签" }
        Tap-Node $wysiwyg.Node
        $editorInput = Wait-EditorInput -Seconds 15
        if (-not $editorInput) { throw "富文本编辑器未加载（未找到 EditText 输入节点）" }
        Tap-Node $editorInput
        Start-Sleep -Milliseconds 600
        Invoke-Adb @("shell", "input", "keyevent", "123") | Out-Null  # MOVE_END
        Type-Ascii "_RICH_EDIT"
        Start-Sleep -Milliseconds 900
        $xml = Get-UiXml
        if ($xml -notmatch "RICH_EDIT") { Write-Info "富文本正文未暴露到可访问性树，以保存后磁盘断言为准" }
    }

    Step "切到预览（保存前视图）" {
        $preview = Wait-AnyLabel -Values @("预览", "預覽", "Preview", "プレビュー", "미리보기") -Seconds 10
        if (-not $preview) { throw "找不到预览模式标签" }
        Tap-Node $preview.Node
        Start-Sleep -Seconds 1
        $xml = Get-UiXml
        # 预览是 WebView：若可访问性未暴露文本，以保存后的磁盘内容为准
        if ($xml -notmatch [regex]::Escape($token)) {
            Write-Info "预览层未暴露文本（WebView 可访问性），内容一致性以保存后磁盘断言为准"
        }
    }

    Step "保存" {
        $save = Wait-AnyLabel -Values @("保存", "儲存", "Save", "저장") -Seconds 10
        if (-not $save) { throw "找不到保存按钮（content-desc/text）" }
        Tap-Node $save.Node
        $content = Wait-RemoteContent "$($script:FileName).md" @($token, "RICH_EDIT") -Seconds 20
        if ([string]::IsNullOrWhiteSpace($content)) { throw "保存后磁盘内容为空或缺少 R1 标记（富文本/预览保存未正确落盘）" }
        $script:ExpectedContent = $content
        Write-Info "已保存内容：chars=$($content.Length) sha256=$(Get-ContentHash $content)"
    }

    Step "强制停止应用" {
        Invoke-Adb @("shell", "am", "force-stop", $Pkg) | Out-Null
        $deadline = (Get-Date).AddSeconds(10)
        do {
            Start-Sleep -Milliseconds 500
            $appPid = (Invoke-Adb @("shell", "pidof", $Pkg) -AllowFail).Text
            if ([string]::IsNullOrWhiteSpace($appPid)) { return }
        } while ((Get-Date) -lt $deadline)
        throw "force-stop 后 10s 内进程仍存活（pid=$appPid）"
    }

    $editorLabels = @("富文本", "富文字", "Rich Text", "リッチテキスト", "리치 텍스트", "预览", "預覽", "Preview", "プレビュー", "미리보기", "编辑", "編輯", "Edit", "編集", "편집")

    Step "重新打开应用并找回文件" {
        Invoke-Adb @("shell", "monkey", "-p", $Pkg, "-c", "android.intent.category.LAUNCHER", "1") -AllowFail | Out-Null
        if (-not (Wait-AnyLabel -Values (@("Files", "New file", "新建文件") + $editorLabels) -Seconds 30)) {
            throw "重开后 30s 内未出现文件页或编辑器"
        }
        $xml = Get-UiXml
        # 路径 A：重开后直接恢复到编辑器
        if ($null -ne (Find-AnyLabel $xml $editorLabels)) {
            Write-Info "重开后自动恢复到编辑器"
            return
        }
        # 路径 B：文件页 / Recent 列表中找到文件（列表可能省略扩展名）
        $target = @(Find-Nodes -Xml $xml -Value "$($script:FileName).md")
        if ($target.Count -eq 0) { $target = @(Find-Nodes -Xml $xml -Value $script:FileName) }
        if ($target.Count -eq 0) {
            $recent = Find-AnyLabel $xml @("Recent", "最近")
            if ($null -ne $recent) {
                Tap-Node $recent
                Start-Sleep -Seconds 1
                $xml = Get-UiXml
                $target = @(Find-Nodes -Xml $xml -Value "$($script:FileName).md")
                if ($target.Count -eq 0) { $target = @(Find-Nodes -Xml $xml -Value $script:FileName) }
            }
        }
        if ($target.Count -eq 0) { throw "重开后找不到文件 $($script:FileName).md（Files/Recent 均未命中）" }
        Tap-Node $target[0]
        if (-not (Wait-AnyLabel -Values $editorLabels -Seconds 20)) {
            throw "点击文件后未进入编辑器"
        }
        Start-Sleep -Milliseconds 800
    }

    Step "读取重开后的文件内容并断言一致" {
        $reopened = Get-RemoteFileContent "$($script:FileName).md"
        $normalizedExpected = ($script:ExpectedContent -replace "`r`n", "`n").Trim()
        $normalizedActual = ($reopened -replace "`r`n", "`n").Trim()
        if ($normalizedActual -ne $normalizedExpected) {
            throw "重开后内容与保存前不一致。expectedChars=$($normalizedExpected.Length) expectedSha256=$(Get-ContentHash $normalizedExpected) actualChars=$($normalizedActual.Length) actualSha256=$(Get-ContentHash $normalizedActual)"
        }
        if ($normalizedActual -notmatch "RICH_EDIT") { throw "重开后内容缺少富文本追加内容" }
        Write-Info "重开后内容：chars=$($normalizedActual.Length) sha256=$(Get-ContentHash $normalizedActual)"
    }

    Write-Host ""
    Write-Host "RESULT: PASS  (R1 保存 → 强停 → 重开 内容一致)" -ForegroundColor Green
    exit 0
} catch {
    Write-Host ""
    Write-Err $_.Exception.Message
    Save-Diagnostic ("step" + $script:StepNo)
    Write-Host "RESULT: FAIL  (卡在 STEP $($script:StepNo))" -ForegroundColor Red
    exit 1
} finally {
    Remove-TestArtifacts
}

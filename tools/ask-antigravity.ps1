# Windows PowerShell 5.1 / PowerShell 7
[CmdletBinding(DefaultParameterSetName='Review')]
param(
    [Parameter(ParameterSetName='Review')]
    [ValidateSet('Android','Windows','Recovery','WorkLedger','UXSimplify','Workflow','JournalLink','All')]
    [string] $Task = 'Android',
    [Parameter(ParameterSetName='Review')][switch] $Preview,
    [Parameter(ParameterSetName='Review')][switch] $SaveReport,
    [Parameter(Mandatory,ParameterSetName='Check')][switch] $Check,
    [Parameter(Mandatory,ParameterSetName='Probe')][switch] $Probe
)

$ErrorActionPreference = 'Stop'
$brief = '你负责向内生长 1.10 的独立验收设计。只用本段事实，不读取本地文件，不联网，不调用工具，不操作电脑，不生成命令。写出两条有区分度的回归测试，每条包含前置、操作、预期结果和失败信号。中文，不超过 350 字，不声称实测。'
$queue = [ordered]@{
    Android = '安卓 332dp 宽，待办画卷下方有专注、记进展、完成按钮。手记有展开和静读，静读可调整字号并恢复进度。底部浮动导航。检查大字号与深色模式、长标题和长文滚动时的误触或遮挡。'
    Windows = 'Windows 侧栏点击日期打开计划，点击进度切换已完成与全部。单击标题预览，拖动排序，空格操作选中项，Esc 返回。检查高 DPI、键盘焦点、切换筛选后操作对象是否错位。'
    Recovery = '安卓与 Windows 离线运行。提前结束专注按秒统计，暂停和放弃不计。任务有多个提醒，JSON 备份可迁移。检查同名不同截止日期的任务、恢复后重复提醒和跨端时长单位。'
    WorkLedger = '工作对照单汇总近七天的耗神环节和工具替代。默认只显示环节、强度和时间，可额外包含原因、工具与备注。检查同名记录、跨端重复恢复、分享前的隐私边界。'
    JournalLink = '同名待办各有独立编号。Windows 从已完成待办写手记，已有大窗草稿时保留快记和原草稿，重开编辑后应保留任务编号和创建时间。阅读手记可查看关联待办，原待办已删时留在手记。安卓从筛选后的旧手记打开待办，再点相关手记应回到原文，仍可翻阅同任务其他记录。请分别设计 Windows 和安卓的反例，尤其注意重复标题和历史筛选。'
    UXSimplify = '用户需要在三秒内记事、一眼看清今日重点，专注中能看到下一步。检查触控、键盘和窄屏下的误触、遮挡与焦点丢失。'
    Workflow = '本地评审先预览公开问题，再由用户核对服务条款和训练设置。双轮评审只传建议摘要。检查未确认、敏感输入、程序缺失和超时会不会被当成成功。'
}
$tasks = if ($Task -eq 'All') { @('Android','Windows','Recovery') } else { @($Task) }
if ($Preview) {
    foreach ($name in $tasks) { Write-Output "[$name] $brief $($queue[$name])" }
    return
}

# Use an installed native executable. Reject copies in this checkout.
$cli = Get-Command -Name agy.exe -CommandType Application -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (!$cli -and $env:LOCALAPPDATA) {
    $fallback = Join-Path $env:LOCALAPPDATA 'agy\bin\agy.exe'
    if (Test-Path -LiteralPath $fallback -PathType Leaf) { $cli = Get-Item -LiteralPath $fallback }
}
if (!$cli) { throw '未找到 agy.exe。请运行 winget install --id Google.AntigravityCLI --exact --source winget，重新打开 PowerShell 并运行 agy 登录。' }
$exe = if ($cli -is [IO.FileInfo]) { $cli.FullName } else { $cli.Source }
$here = (Get-Location).ProviderPath
$repo = Split-Path -Parent $PSScriptRoot
if (($here -and (Split-Path -Parent $exe) -eq $here) -or
    $exe.StartsWith($PSScriptRoot + '\', [StringComparison]::OrdinalIgnoreCase) -or
    ((Test-Path -LiteralPath (Join-Path $repo '.git')) -and
      $exe.StartsWith($repo + '\', [StringComparison]::OrdinalIgnoreCase))) {
    throw '拒绝从当前目录或脚本目录启动 agy.exe。请使用已安装的 Antigravity CLI。'
}

# Use a fresh empty working directory. No checkout, browser session or API key is passed in the prompt.
$work = Join-Path ([IO.Path]::GetTempPath()) ('grow-agy-' + [guid]::NewGuid().ToString('N'))
[void][IO.Directory]::CreateDirectory($work)
$priorEncoding = [Console]::OutputEncoding
Push-Location -LiteralPath $work
try {
    [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
    $helpText = (& $exe --help | Out-String)
    if ($LASTEXITCODE -ne 0 -or $helpText -notmatch '(?m)(?:^|\s)-p(?:,|\s)' -or
        $helpText -notmatch '--print-timeout\b') {
        throw '当前 agy.exe 不支持所需的单次调用或超时参数。可用 -Preview 查看任务。'
    }
    $flags = @('--print-timeout', '120s')
    if ($helpText -match '--disable-slash-commands\b') { $flags += '--disable-slash-commands' }
    if ($Check) {
        Write-Output "AGY_CLI_OK $exe"
        Write-Output '命令行参数可用。未检查账号，未发送请求。使用 -Probe 验证登录。'
        return
    }
    if ($Probe) {
        $probeText = (& $exe -p '只回复 OK' @flags | Out-String).Trim()
        if ($LASTEXITCODE -ne 0 -or $probeText -cne 'OK') {
            throw '未收到预期的 OK。请在 PowerShell 单独运行 agy 完成登录，检查额度后重试。'
        }
        Write-Output 'AGY_PROBE_OK'
        return
    }
    if ($SaveReport) {
        $folder = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'GrowReview'
        [void][IO.Directory]::CreateDirectory($folder)
        $file = 'review-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,8) + '.txt'
        $report = Join-Path $folder $file
        Write-Host "本地评审记录 $report"
    }
    foreach ($name in $tasks) {
        $prompt = "$brief $($queue[$name])"
        $reply = (& $exe -p $prompt @flags | Out-String).Trim()
        if ($LASTEXITCODE -ne 0 -or !$reply) { throw "Antigravity 的 $name 任务未返回有效结果，退出码 $LASTEXITCODE。" }
        $plain = $reply -replace '[\p{Cf}\x00-\x08\x0B\x0C\x0E-\x1F\x7F-\x9F]', ''
        if ([string]::IsNullOrWhiteSpace($plain)) { throw "$name 未收到可显示的答复。" }
        $entry = "[$name] $plain"
        if ($SaveReport) {
            [IO.File]::AppendAllText($report, $entry + [Environment]::NewLine + [Environment]::NewLine, [Text.UTF8Encoding]::new($true))
        }
        Write-Output $entry
    }
} finally {
    [Console]::OutputEncoding = $priorEncoding
    Pop-Location
    if (!(Get-ChildItem -Force -LiteralPath $work)) {
        [IO.Directory]::Delete($work)
    }
}

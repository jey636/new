# Windows PowerShell 5.1 / PowerShell 7
# Automated Antigravity x Codex collaboration workflow with mandatory pre-use ToS & Data-Training gate.
# Rule: 使用 AI 工具前，查看服务条款和数据设置，了解输入的内容是否会被用于训练，再决定输入什么。
[CmdletBinding()]
param(
    [ValidateSet('UXSimplify', 'WorkLedger', 'Workflow', 'All')]
    [string] $Topic = 'WorkLedger',
    [string] $CustomBrief = '',
    [switch] $TwoRound,
    [switch] $IncludeAntigravity,
    [switch] $SkipLocalChecks,
    [switch] $Preview,
    [switch] $ConfirmDataPolicy
)

$ErrorActionPreference = 'Stop'
$winPs = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
$askCodex = Join-Path $PSScriptRoot 'ask-codex.ps1'
$askAgy = Join-Path $PSScriptRoot 'ask-antigravity.ps1'

function Invoke-LocalSuite([string] $ScriptFile, [string] $PassPattern) {
    try {
        $out = @(& $winPs -NoProfile -NonInteractive -STA -ExecutionPolicy Bypass -File $ScriptFile 2>&1)
        if ($LASTEXITCODE -eq 0 -and ($out -match $PassPattern)) { return 'PASS' }
        $out | Select-Object -Last 6 | ForEach-Object { Write-Warning "$_" }
    } catch {
        Write-Warning $_.Exception.Message
    }
    return 'FAIL'
}

$unitStatus = 'SKIPPED'
$uiStatus = 'SKIPPED'
if (!$SkipLocalChecks) {
    $unitStatus = Invoke-LocalSuite (Join-Path $PSScriptRoot '..\grow-personal\scripts\test-windows-unit.ps1') '^WINDOWS_UNIT_PASS '
    $uiStatus = Invoke-LocalSuite (Join-Path $PSScriptRoot 'test-windows-ui.ps1') '^WINFORMS_PASS '
}

Write-Output "LOCAL_CHECKS UNIT=$unitStatus UI=$uiStatus"

$preUseChecklist = @(
    '=== AI 协同工作流 · 使用前服务条款与数据设置核对 ==='
    '[1] 服务条款 (ToS)：已确认当前账号适用个人版或企业/API 条款，知悉输入输出归属与留存规则。'
    '[2] 训练数据设置：已检查 Data Controls（如 Improve the model for everyone 开关），了解输入内容是否会被用于模型训练。'
    '[3] 输入边界决定：仅发送脱敏后的公开功能结构与测试通过状态（UNIT/UI），绝不上传个人待办、手记、照片、路径或密钥。'
) -join [Environment]::NewLine

if ($Preview) {
    Write-Output $preUseChecklist
    if ($CustomBrief) {
        & $askCodex -CustomBrief $CustomBrief -Preview
    } else {
        & $askCodex -Topic $Topic -Preview
    }
    return
}

if (!$ConfirmDataPolicy) {
    throw ($preUseChecklist + [Environment]::NewLine + '请先查看 AI 工具的服务条款与数据训练设置，确认输入边界后加 -ConfirmDataPolicy 运行（或加 -Preview 仅本地预览）。')
}

$round1 = if ($CustomBrief) {
    @(& $askCodex -CustomBrief $CustomBrief -ConfirmDataPolicy)
} else {
    @(& $askCodex -Topic $Topic -ConfirmDataPolicy)
}

Write-Output '=== 第 1 轮 · Codex 独立评审建议 ==='
foreach ($line in $round1) { Write-Output $line }

$agyNotes = @()
if ($IncludeAntigravity -and (Test-Path -LiteralPath $askAgy)) {
    $agyCmd = $null
    try { $agyCmd = Get-Command -Name agy.exe, agy -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1 } catch {}
    if ($agyCmd) {
        $agyNotes = @(& $askAgy -Task Windows)
        Write-Output '=== 并行视角 · Antigravity CLI 评审建议 ==='
        foreach ($line in $agyNotes) { Write-Output $line }
    }
}

if ($TwoRound -and $round1.Count -gt 0) {
    $joined = (($round1 + $agyNotes) -join ' ') -replace '\s+', ' '
    if ($joined.Length -gt 600) { $joined = $joined.Substring(0, 600) }
    $round2Brief = "本地自动化状态 UNIT=$unitStatus UI=$uiStatus。基于上一轮公开设计评审摘要（$joined），请收敛出 3 条可直接落地且不破坏现有测试契约的最终检查项。"
    $round2 = @(& $askCodex -CustomBrief $round2Brief -ConfirmDataPolicy)
    Write-Output '=== 第 2 轮 · Antigravity x Codex 交叉收敛清单（仅供人工采纳，不自动执行） ==='
    foreach ($line in $round2) { Write-Output $line }
}

if (!$SkipLocalChecks -and ($unitStatus -ne 'PASS' -or $uiStatus -ne 'PASS')) {
    throw 'Windows 本地检查未通过，外部模型建议不能替代或覆盖测试结果。'
}

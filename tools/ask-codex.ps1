# Windows PowerShell 5.1 / PowerShell 7
# Privacy-gated non-interactive Codex collaboration adapter.
# Before invoking any external AI tool, review its Terms of Service and Data Controls
# to verify whether inputs may be used for model training, and only send public/sanitized text.
[CmdletBinding()]
param(
    [ValidateSet('UXSimplify', 'WorkLedger', 'Workflow', 'All')]
    [string] $Topic = 'UXSimplify',
    [string] $CustomBrief = '',
    [switch] $Preview,
    [switch] $ConfirmDataPolicy
)

$ErrorActionPreference = 'Stop'

$policyNotice = @(
    '【AI 工具使用前 · 服务条款与训练数据自检】'
    '1. 请先确认当前 OpenAI / Codex 账号的服务条款与数据设置（Settings -> Data Controls -> Improve the model for everyone，或企业/API 零训练承诺），了解输入内容是否会被用于模型训练。'
    '2. 严禁传入个人任务原文、私密手记、客户/同事隐私、路径凭证、Cookie 或密钥；本脚本仅在空白临时目录以只读无状态模式（--ephemeral -s read-only）发送公开产品规格。'
    '3. 如仅查看将要发送的内容，请加 -Preview；确认知悉数据策略并继续交流，请加 -ConfirmDataPolicy。'
) -join [Environment]::NewLine

$systemRule = '你是「向内生长」(Android + Windows 离线个人专注与计划软件) 的联合工程与交互顾问，正在与 Antigravity 协同评审。只依据本段公开设计说明回答，不读取任何文件，不联网，不输出可执行危险命令。中文回答，条理紧凑，控制在 280 字以内。'

$prompts = [ordered]@{
    UXSimplify = '当前界面曾存在较多装饰与多排入口堆叠。请结合真实高频使用场景（3 秒记事、一眼看清今日重点、不打断专注），给出 3 条最关键的「做减法」界面改造建议与必须保留的防误触底线。'
    WorkLedger = '软件内新增真实职场复盘功能：记录一周内工作中哪些环节最耗神、哪些环节已被软件或机器替代，并一键生成可拿给同事对照的精简对照单（不含私人手记与日程）。请给出最轻便的录入结构、同事对照单字段白名单和防隐私泄露设计。'
    Workflow   = '项目已有本地评审脚本 ask-deepseek.ps1 与 ask-antigravity.ps1。现增强自动化工作流，实现 Antigravity 与 Codex 共同交流评审，并把「使用 AI 工具前先查看服务条款与训练数据设置 + 敏感内容拦截」固化进外部协作脚本与 CI 契约测试。请给出 3 条高可靠工程实践与值得补充的自动化契约断言。'
}

function Test-SensitivePayload([string] $Text) {
    if ([string]::IsNullOrWhiteSpace($Text)) { return }
    $patterns = @(
        @{ Regex = '(?i)\b(sk-[a-z0-9_\-]{12,}|ghp_[a-z0-9]{20,}|github_pat_[a-z0-9_]{20,}|AIza[0-9A-Za-z_\-]{20,})\b'; Reason = '疑似 API 密钥或令牌' },
        @{ Regex = '(?i)\b(bearer\s+[a-z0-9._\-]{12,}\b|cookie\s*[:=]|password\s*[:=]|BEGIN\s+[A-Z ]*PRIVATE\s+KEY\b)'; Reason = '疑似认证凭据或私钥' },
        @{ Regex = '(?i)[a-z]:\\users\\[^\s]+'; Reason = '包含本机用户目录路径' },
        @{ Regex = '(?i)\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b'; Reason = '包含电子邮箱地址' },
        @{ Regex = '"grow-personal-backup-v1"|"shared_prefs"'; Reason = '疑似原始个人备份数据' }
    )
    foreach ($rule in $patterns) {
        if ($Text -match $rule.Regex) {
            throw "输入安全门禁已拦截（$($rule.Reason)）。请先脱敏并确认数据训练设置后再发送。"
        }
    }
    foreach ($m in [regex]::Matches($Text, '[A-Za-z0-9+/]{24,}={0,2}')) {
        $cand = $m.Value
        if (($cand.Length % 4) -ne 0) { continue }
        $decoded = ''
        try { $decoded = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($cand)) } catch { continue }
        foreach ($rule in $patterns) {
            if ($decoded -match $rule.Regex) {
                throw "输入安全门禁已拦截（Base64 编码的$($rule.Reason)）。请先脱敏并确认数据训练设置后再发送。"
            }
        }
    }
}

$selected = if ($CustomBrief) {
    Test-SensitivePayload $CustomBrief
    [ordered]@{ Custom = $CustomBrief.Trim() }
} elseif ($Topic -eq 'All') {
    $prompts
} else {
    [ordered]@{ $Topic = $prompts[$Topic] }
}

foreach ($entry in $selected.GetEnumerator()) {
    Test-SensitivePayload $entry.Value
}

if ($Preview) {
    Write-Output $policyNotice
    foreach ($entry in $selected.GetEnumerator()) {
        Write-Output "[$($entry.Key)] $systemRule $($entry.Value)"
    }
    return
}

if (!$ConfirmDataPolicy) {
    throw ($policyNotice + [Environment]::NewLine + '未指定 -ConfirmDataPolicy，已停止调用外部 AI 工具。可先用 -Preview 审阅将发送的公开内容。')
}

# Resolve official installed Codex CLI, never a workspace-local wrapper.
$cli = $null
try {
    $cli = Get-Command -Name codex.exe -CommandType Application -ErrorAction SilentlyContinue |
        Select-Object -First 1
} catch {}
if (!$cli) {
    $fallback = Join-Path $env:LOCALAPPDATA 'Programs\OpenAI\Codex\bin\codex.exe'
    if (Test-Path -LiteralPath $fallback) {
        $cli = Get-Item -LiteralPath $fallback
    }
}
if (!$cli) {
    throw '未找到 Codex CLI（codex.exe）。请先安装并登录 Codex，或使用 -Preview 预览协作议题。'
}
$exe = if ($cli.PSObject.Properties['Source'] -and $cli.Source) { $cli.Source } else { $cli.FullName }
$here = (Get-Location).ProviderPath
if (($here -and (Split-Path -Parent $exe) -eq $here) -or
    $exe.StartsWith($PSScriptRoot + '\', [StringComparison]::OrdinalIgnoreCase) -or
    $exe.StartsWith((Split-Path -Parent $PSScriptRoot) + '\', [StringComparison]::OrdinalIgnoreCase)) {
    throw '拒绝从当前仓库或脚本目录启动 codex.exe。请使用系统安装的官方 Codex CLI。'
}

$work = Join-Path ([IO.Path]::GetTempPath()) ('grow-codex-' + [guid]::NewGuid().ToString('N'))
[void][IO.Directory]::CreateDirectory($work)
Push-Location -LiteralPath $work
try {
    $prevEap = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $helpText = (& $exe exec --help 2>&1 | Out-String)
    } finally {
        $ErrorActionPreference = $prevEap
    }
    if ($LASTEXITCODE -ne 0 -or $helpText -notmatch '--ephemeral\b' -or
        $helpText -notmatch '--skip-git-repo-check\b' -or $helpText -notmatch '--output-last-message\b') {
        throw '当前 codex.exe 不支持所需的只读无状态参数（exec --ephemeral --skip-git-repo-check -o）。'
    }
    $utf8Bytes = [Text.UTF8Encoding]::new($false)
    foreach ($entry in $selected.GetEnumerator()) {
        $outFile = Join-Path $work ("reply-$($entry.Key).txt")
        $fullPrompt = "$systemRule`n`n$($entry.Value)"
        $psi = [Diagnostics.ProcessStartInfo]::new($exe)
        $psi.Arguments = ('exec -s read-only --ephemeral --skip-git-repo-check -C "{0}" -o "{1}" -' -f $work, $outFile)
        $psi.WorkingDirectory = $work
        $psi.UseShellExecute = $false
        $psi.RedirectStandardInput = $true
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $psi.CreateNoWindow = $true
        $proc = [Diagnostics.Process]::Start($psi)
        $payload = $utf8Bytes.GetBytes($fullPrompt)
        $proc.StandardInput.BaseStream.Write($payload, 0, $payload.Length)
        $proc.StandardInput.Close()
        $stdoutTask = $proc.StandardOutput.ReadToEndAsync()
        $stderrTask = $proc.StandardError.ReadToEndAsync()
        if (!$proc.WaitForExit(180000)) {
            try { $proc.Kill() } catch {}
            throw "Codex 的 $($entry.Key) 评审超时（超过 180 秒）。"
        }
        $diag = ($stdoutTask.GetAwaiter().GetResult() + "`n" + $stderrTask.GetAwaiter().GetResult()).Trim()
        if ($proc.ExitCode -ne 0 -or !(Test-Path -LiteralPath $outFile)) {
            throw "Codex 的 $($entry.Key) 评审未返回有效结果，退出码 $($proc.ExitCode)。$diag"
        }
        $reply = ([IO.File]::ReadAllText($outFile, [Text.Encoding]::UTF8)).Trim()
        Remove-Item -LiteralPath $outFile -Force -ErrorAction SilentlyContinue
        if (!$reply) {
            throw "Codex 的 $($entry.Key) 评审返回空白内容。"
        }
        $plain = $reply -replace '[\p{Cf}\x00-\x08\x0B\x0C\x0E-\x1F\x7F-\x9F]', ''
        if ([string]::IsNullOrWhiteSpace($plain)) { throw 'Codex 未返回可显示的内容。' }
        Write-Output "[$($entry.Key)] $plain"
    }
} finally {
    Pop-Location
    if (Test-Path -LiteralPath $work) {
        Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
    }
}

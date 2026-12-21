# Offline contract & privacy-gate test for tools/ask-codex.ps1 and tools/collab-review.ps1
# Works identically in Windows PowerShell 5.1 and PowerShell 7 without network or real AI calls.
$ErrorActionPreference = 'Stop'
$ask = Join-Path $PSScriptRoot 'ask-codex.ps1'
$collab = Join-Path $PSScriptRoot 'collab-review.ps1'

# 1. Offline -Preview must show ToS/training notice and all 3 public topics without invoking any CLI
$preview = @(& $ask -Preview -Topic All)
if ($preview.Count -ne 4 -or $preview[0] -notmatch '服务条款' -or $preview[2] -notmatch '同事对照') {
    throw 'Preview output missing policy notice or topics'
}
$collabPreview = @(& $collab -Preview -SkipLocalChecks -Topic WorkLedger -IncludeAntigravity)
if (($collabPreview -join ' ') -notmatch 'Antigravity · 仅发送预设议题.*\[WorkLedger\].*同名记录') { throw 'Missing Antigravity topic preview' }
if (($collabPreview -join "`n") -notmatch 'LOCAL_CHECKS UNIT=SKIPPED' -or ($collabPreview -join "`n") -notmatch '训练数据设置') {
    throw 'Collab preview missing local status or pre-use policy checklist'
}

# 2. Missing -ConfirmDataPolicy must fail closed before resolving any CLI
$unconfirmed = $false
try { & $ask -Topic UXSimplify } catch { $unconfirmed = $_.Exception.Message.Contains('ConfirmDataPolicy') }
if (!$unconfirmed) { throw 'ask-codex must block calls when -ConfirmDataPolicy is omitted' }

$collabUnconfirmed = $false
try { & $collab -SkipLocalChecks -Topic UXSimplify } catch { $collabUnconfirmed = $_.Exception.Message.Contains('ConfirmDataPolicy') }
if (!$collabUnconfirmed) { throw 'collab-review must block calls when -ConfirmDataPolicy is omitted' }

# 3. Sensitive-payload redaction gate (plain & Base64 secrets, paths, emails, raw backups)
$b64Secret = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes('token=sk-proj-1234567890abcdefghij'))
$badSamples = @(
    'Cookie: name=example',
    'password: example',
    '测试密钥 sk-proj-1234567890abcdefghij',
    '令牌 ghp_1234567890abcdefghij123456',
    '路径 C:\Users\alice\Documents\diary.json',
    '联系邮箱 colleague@example.com',
    '原始备份 {"schema":"grow-personal-backup-v1"}',
    "编码凭据 $b64Secret"
)
foreach ($sample in $badSamples) {
    $blocked = $false
    try { & $ask -CustomBrief $sample -Preview } catch { $blocked = $_.Exception.Message.Contains('输入安全门禁已拦截') }
    if (!$blocked) { throw "Sensitive payload was not blocked: $sample" }
}

# 4. Compile native mock codex.exe via Framework csc.exe (compatible with PS 5.1 & PS 7)
$testDir = Join-Path ([IO.Path]::GetTempPath()) ('grow-codex-mock-' + [guid]::NewGuid().ToString('N'))
$fakeAppData = Join-Path $testDir 'localappdata'
$binDir = Join-Path $testDir 'bin'
[void][IO.Directory]::CreateDirectory($binDir)
[void][IO.Directory]::CreateDirectory($fakeAppData)

$beforeCwd = (Get-Location).ProviderPath
$oldPath = $env:PATH
$oldLocalAppData = $env:LOCALAPPDATA

try {
    $fakeExe = Join-Path $binDir 'codex.exe'
    $csSource = @'
using System;
using System.IO;
using System.Text;

class CodexMock {
    static int Main(string[] a) {
        if (a.Length == 1 && a[0] == "--help") {
            Console.WriteLine("-p, --print --print-timeout");
            return 0;
        }
        if (a.Length == 4 && a[0] == "-p" && a[1].Contains("同名记录") &&
            a[2] == "--print-timeout" && a[3] == "120s") {
            Console.WriteLine("AGY_LEDGER_REVIEW");
            return 0;
        }
        if (a.Length == 2 && a[0] == "exec" && a[1] == "--help") {
            Console.WriteLine("--ephemeral --skip-git-repo-check -o, --output-last-message");
            return 0;
        }
        if (a.Length != 10 || a[0] != "exec" || a[1] != "-s" || a[2] != "read-only" ||
            a[3] != "--ephemeral" || a[4] != "--skip-git-repo-check" ||
            a[5] != "-C" || a[7] != "-o" || a[9] != "-") {
            Console.Error.WriteLine("bad args: " + string.Join("|", a));
            return 21;
        }
        string cwd = Path.GetFullPath(Directory.GetCurrentDirectory()).TrimEnd('\\');
        string argCwd = Path.GetFullPath(a[6]).TrimEnd('\\');
        if (!string.Equals(cwd, argCwd, StringComparison.OrdinalIgnoreCase)) return 22;
        if (Directory.GetFileSystemEntries(cwd).Length != 0) return 23;

        string prompt = new StreamReader(Console.OpenStandardInput(), Encoding.UTF8).ReadToEnd();
        if (!prompt.Contains("向内生长")) return 24;
        if (prompt.Contains("FORCE_INVISIBLE")) {
            File.WriteAllText(a[8], ((char)27).ToString(), new UTF8Encoding(false));
            return 0;
        }
        if (prompt.Contains("AGY_LEDGER_REVIEW") && prompt.Contains("精简卡片")) {
            File.WriteAllText(a[8], "BOTH_REVIEWS_RECEIVED", new UTF8Encoding(false));
            return 0;
        }
        if (prompt.Contains("FORCE_EXIT_17")) {
            Console.Error.WriteLine("mock failure");
            return 17;
        }
        if (prompt.Contains("FORCE_EMPTY_REPLY")) {
            File.WriteAllText(a[8], "   \r\n", new UTF8Encoding(false));
            return 0;
        }
        File.WriteAllText(a[8], "精简卡片 $(throw 'must never execute') " + (char)27 + "通过" + new string('a', 700), new UTF8Encoding(false));
        return 0;
    }
}
'@
    $csPath = Join-Path $testDir 'codex_mock.cs'
    [IO.File]::WriteAllText($csPath, $csSource, [Text.UTF8Encoding]::new($true))
    & "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo "/out:$fakeExe" $csPath
    if ($LASTEXITCODE) { throw 'Failed to compile codex.exe mock' }

    $env:PATH = $binDir
    $env:LOCALAPPDATA = $fakeAppData

    # Positive single-topic call: inert output, control-char stripping, UTF-8 roundtrip, CWD & temp cleanup
    $reply = [string](& $ask -Topic WorkLedger -ConfirmDataPolicy)
    if (!$reply.Contains('[WorkLedger]') -or !$reply.Contains('$(throw') -or $reply.Contains([char]27) -or !$reply.Contains('通过')) {
        throw "Unexpected sanitized output: $reply"
    }
    if ((Get-Location).ProviderPath -ne $beforeCwd) { throw 'Working directory leaked after ask-codex' }

    # Non-zero exit and empty output fail closed
    foreach ($badBrief in @('FORCE_EXIT_17', 'FORCE_EMPTY_REPLY', 'FORCE_INVISIBLE')) {
        $failedClosed = $false
        try { & $ask -CustomBrief $badBrief -ConfirmDataPolicy } catch { $failedClosed = $true }
        if (!$failedClosed) { throw "Expected failure for $badBrief" }
    }

    # Two-round collab-review orchestration test
    $collabOut = @(& $collab -SkipLocalChecks -Topic UXSimplify -TwoRound -ConfirmDataPolicy)
    $joinedCollab = $collabOut -join "`n"
    if ($joinedCollab -notmatch '第 1 轮' -or $joinedCollab -notmatch '第 2 轮' -or $joinedCollab -match [char]27) {
        throw 'Two-round collab-review failed contract check'
    }

    $agyMissing = $false
    try { & $collab -SkipLocalChecks -Topic WorkLedger -IncludeAntigravity -ConfirmDataPolicy } catch { $agyMissing = $_.Exception.Message.Contains('未找到 agy.exe') }
    if (!$agyMissing) { throw 'Explicit Antigravity request silently skipped' }
    Copy-Item -LiteralPath $fakeExe -Destination (Join-Path $binDir 'agy.exe')
    $joint = @(& $collab -SkipLocalChecks -Topic WorkLedger -IncludeAntigravity -TwoRound -ConfirmDataPolicy)
    if ($joint[-1] -notmatch 'BOTH_REVIEWS_RECEIVED') { throw 'One review was dropped before round two' }

    # Fallback resolution via LOCALAPPDATA\Programs\OpenAI\Codex\bin\codex.exe when PATH has no codex
    $env:PATH = ''
    $fallbackBin = Join-Path $fakeAppData 'Programs\OpenAI\Codex\bin'
    [void][IO.Directory]::CreateDirectory($fallbackBin)
    Copy-Item -LiteralPath $fakeExe -Destination (Join-Path $fallbackBin 'codex.exe') -Force
    $fbReply = [string](& $ask -Topic Workflow -ConfirmDataPolicy)
    if (!$fbReply.Contains('[Workflow]')) { throw 'LOCALAPPDATA fallback resolution failed' }

    # Missing CLI fails closed when neither PATH nor LOCALAPPDATA has codex.exe
    Remove-Item -LiteralPath $fallbackBin -Recurse -Force
    $missingFailed = $false
    try { & $ask -Topic UXSimplify -ConfirmDataPolicy } catch { $missingFailed = $_.Exception.Message.Contains('未找到 Codex CLI') }
    if (!$missingFailed) { throw 'Missing codex.exe should fail closed' }

    Write-Output 'CODEX_MOCK_PASS preview=ok policy_gate=ok redaction=ok utf8=ok inert=ok two_round=ok agy_joint=ok fallback=ok missing=ok'
} finally {
    $env:PATH = $oldPath
    $env:LOCALAPPDATA = $oldLocalAppData
    Remove-Item -LiteralPath $testDir -Recurse -Force -ErrorAction SilentlyContinue
}

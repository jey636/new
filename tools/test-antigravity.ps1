$ErrorActionPreference = 'Stop'
$client = Join-Path $PSScriptRoot 'ask-antigravity.ps1'
$preview = @(& $client -Preview -Task All)
if ($preview.Count -ne 3 -or $preview[0] -notmatch '332dp' -or $preview[2] -notmatch 'JSON') { throw 'Bad work queue' }
$testDir = Join-Path ([IO.Path]::GetTempPath()) ('grow-mock-' + [guid]::NewGuid().ToString('N'))
$before = (Get-Location).ProviderPath
$oldPath = $env:PATH
$oldAppData = $env:LOCALAPPDATA
[void][IO.Directory]::CreateDirectory($testDir)
try {
    $fake = Join-Path $testDir 'agy.exe'
    $source = @'
using System;
using System.IO;
class Mock {
    static int Main(string[] a) {
        if (a.Length == 1 && a[0] == "--help") {
            Console.WriteLine("-p, --print --new-project --disable-slash-commands --print-timeout");
            return 0;
        }
        if (Directory.GetFileSystemEntries(".").Length != 0 || a.Length != 5 ||
            a[0] != "-p" || a[2] != "--print-timeout" ||
            a[3] != "120s" || a[4] != "--disable-slash-commands") return 19;
        if (a[1] == "只回复 OK") {
            Console.WriteLine(Environment.GetEnvironmentVariable("GROW_TEST_BAD_REPLY") == "1" ? "not OK" : "OK");
            return 0;
        }
        if (a[1].Contains("同名待办") && a[1].Contains("旧手记") && a[1].Contains("Windows")) {
            Console.WriteLine("journal-review");
            return 0;
        }
        if (a[1].Contains("JSON")) return 11;
        if (a[1].Contains("DPI")) return 0;
        if (!a[1].Contains("332dp") || !a[1].Contains("安卓")) return 12;
        Console.WriteLine("review $(throw 'must never run') " + (char)27 + "end");
        return 0;
    }
}
'@
    $cs = Join-Path $testDir 'mock.cs'
    [IO.File]::WriteAllText($cs, $source, [Text.UTF8Encoding]::new($true))
    & "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo "/out:$fake" $cs
    if ($LASTEXITCODE) { throw 'Failed to compile mock' }
    $env:PATH = $testDir
    $journal = @(& $client -Task JournalLink -Preview)
    if ($journal.Count -ne 1 -or $journal[0] -notmatch '同名待办.*旧手记') { throw 'Missing journal review' }
    if ((& $client -Task JournalLink) -cne '[JournalLink] journal-review') { throw 'Unexpected journal reply' }
    $checked = @(& $client -Check)
    if ($checked[0] -notlike 'AGY_CLI_OK *' -or $checked.Count -ne 2) { throw 'Bad local probe' }
    if ((& $client -Probe) -cne 'AGY_PROBE_OK') { throw 'No exact OK' }
    try {
        $env:GROW_TEST_BAD_REPLY = "1"
        $badProbe = $false
        try { & $client -Probe } catch { $badProbe = $_.Exception.Message.Contains('未收到预期') }
        if (!$badProbe) { throw 'Failed to reject a non-OK probe' }
    } finally { Remove-Item Env:GROW_TEST_BAD_REPLY -ErrorAction SilentlyContinue }
    $reports = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'GrowReview'
    $old = @(Get-ChildItem -LiteralPath $reports -Filter 'review-*.txt' -ErrorAction SilentlyContinue | ForEach-Object FullName)
    $result = & $client -SaveReport
    $new = @(Get-ChildItem -LiteralPath $reports -Filter 'review-*.txt' | Where-Object { $_.FullName -notin $old })
    if ($new.Count -ne 1 -or [IO.File]::ReadAllText($new[0].FullName).Trim() -cne $result) { throw 'Wrong report contents' }
    Remove-Item -LiteralPath $new[0].FullName
    if (!$result.Contains('$(throw') -or $result.Contains([char]27)) { throw 'Output must stay inert' }
    foreach ($taskName in 'Windows','Recovery') {
        $rejected = $false
        try { & $client -Task $taskName } catch { $rejected = $_.Exception.Message.Contains($taskName) }
        if (!$rejected) { throw "Accepted invalid reply for $taskName" }
    }
    if ((Get-Location).ProviderPath -ne $before) { throw 'Working directory leaked' }
    $env:PATH = ''
    $env:LOCALAPPDATA = $testDir
    $fallback = Join-Path $testDir 'agy\bin'
    [void][IO.Directory]::CreateDirectory($fallback)
    Copy-Item -LiteralPath $fake -Destination $fallback
    $local = @(& $client -Check)
    if ($local[0] -ne "AGY_CLI_OK $fallback\agy.exe") { throw 'Default installation not found' }
    Remove-Item -LiteralPath (Join-Path $fallback 'agy.exe')
    $missing = $false
    try { & $client } catch { $missing = $_.Exception.Message.Contains('未找到') }
    if (!$missing) { throw 'Should fail closed if agy.exe is unavailable' }
    Write-Output 'AGY_MOCK_PASS check probe report preview queue arguments unicode cwd output nonzero empty missing'
} finally {
    $env:PATH = $oldPath
    $env:LOCALAPPDATA = $oldAppData
    Remove-Item -LiteralPath $testDir -Recurse -Force
}

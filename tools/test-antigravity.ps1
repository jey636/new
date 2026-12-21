$ErrorActionPreference = 'Stop'
$client = Join-Path $PSScriptRoot 'ask-antigravity.ps1'
$preview = @(& $client -Preview -Task All)
if ($preview.Count -ne 3 -or $preview[0] -notmatch '332dp' -or $preview[2] -notmatch 'JSON') { throw 'Bad work queue' }
$testDir = Join-Path ([IO.Path]::GetTempPath()) ('grow-mock-' + [guid]::NewGuid().ToString('N'))
$before = (Get-Location).ProviderPath
$oldPath = $env:PATH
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
        if (Directory.GetFileSystemEntries(".").Length != 0 || a.Length != 6 ||
            a[0] != "-p" || a[2] != "--new-project" || a[3] != "--print-timeout" ||
            a[4] != "120s" || a[5] != "--disable-slash-commands") return 19;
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
    $result = & $client
    if (!$result.Contains('$(throw') -or $result.Contains([char]27)) { throw 'Output must stay inert' }
    foreach ($taskName in 'Windows','Recovery') {
        $rejected = $false
        try { & $client -Task $taskName } catch { $rejected = $_.Exception.Message.Contains($taskName) }
        if (!$rejected) { throw "Accepted invalid reply for $taskName" }
    }
    if ((Get-Location).ProviderPath -ne $before) { throw 'Working directory leaked' }
    $env:PATH = ''
    $missing = $false
    try { & $client } catch { $missing = $_.Exception.Message.Contains('未找到') }
    if (!$missing) { throw 'Should fail closed if agy.exe is unavailable' }
    Write-Output 'AGY_MOCK_PASS preview queue arguments unicode cwd output nonzero empty missing'
} finally {
    $env:PATH = $oldPath
    Remove-Item -LiteralPath $testDir -Recurse -Force
}

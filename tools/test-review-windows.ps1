$ErrorActionPreference = 'Stop'
$root = Join-Path ([IO.Path]::GetTempPath()) ('grow-test-' + [guid]::NewGuid())
$bin = Join-Path $root 'tools'
$scripts = Join-Path $root 'grow-personal\scripts'
$original = $env:Path
try {
    [void][IO.Directory]::CreateDirectory($bin)
    [void][IO.Directory]::CreateDirectory($scripts)
    foreach ($file in 'review-windows.ps1','ask-deepseek.ps1') {
        Copy-Item (Join-Path $PSScriptRoot $file) $bin
    }
    $env:Path = $bin
    Set-Content -LiteralPath (Join-Path $bin 'dsh.ps1') -Value @'
if ($args.Count -ne 2 -or $args[0] -ne 'headless' -or $args[1] -match 'PRIVATE') { throw 'Unsafe request' }
if (@(Get-ChildItem -Force).Count) { throw 'Not isolated' }
Add-Content -LiteralPath (Join-Path $PSScriptRoot 'calls') -Value $args[1] -Encoding UTF8
Write-Output 'throw "Never run model output"'
'@ -Encoding UTF8
    $runner = Join-Path $bin 'review-windows.ps1'
    $calls = Join-Path $bin 'calls'
    $ui = Join-Path $bin 'test-windows-ui.ps1'
    Set-Content -LiteralPath (Join-Path $scripts 'test-windows-unit.ps1') -Value 'Write-Host "WINDOWS_UNIT_PASS PRIVATE"' -Encoding UTF8
    Set-Content -LiteralPath $ui -Value 'Write-Host "WINFORMS_PASS PRIVATE"' -Encoding UTF8
    $q = & $runner -Preview
    if ((Test-Path $calls) -or $q -notmatch 'UNIT=PASS UI=PASS' -or $q -match 'PRIVATE') { throw 'Unexpected preview' }
    $reply = & $runner
    if ($reply -notlike 'throw *' -or @(Get-Content $calls).Count -ne 1) { throw 'Expected one review' }
    foreach ($invalid in 'Write-Host "PRIVATE"','Write-Host "WINFORMS_PASS PRIVATE"; exit 9') {
        Set-Content -LiteralPath $ui -Value $invalid -Encoding UTF8
        $failed = $false
        try { $null = & $runner } catch {
            if ($_.Exception.Message -notlike 'Windows 检查未通过*') { throw }
            $failed = $true
        }
        if (!$failed -or (Get-Content $calls -Tail 1) -notmatch 'UNIT=PASS UI=FAIL') { throw 'Failure hidden' }
    }
    Write-Host 'WINDOWS_REVIEW_MOCK_OK'
} finally {
    $env:Path = $original
    if (Test-Path $root) { Remove-Item -LiteralPath $root -Force -Recurse }
}

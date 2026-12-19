# Run from a trusted checkout on Windows. Keep test logs local.
[CmdletBinding()]
param([switch]$Preview)
$ErrorActionPreference = 'Stop'
$ps = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'

function Test-GrowCheck([string]$File, [string]$Marker) {
    try {
        $output = @(& $ps -NoProfile -NonInteractive -STA -File $File 2>&1)
        if ($LASTEXITCODE -eq 0 -and ($output -match $Marker)) { return 'PASS' }
        $output | Select-Object -Last 8 | ForEach-Object { Write-Warning "$_" }
    } catch {
        Write-Warning $_.Exception.Message
    }
    return 'FAIL'
}

$unit = Test-GrowCheck (Join-Path $PSScriptRoot '..\grow-personal\scripts\test-windows-unit.ps1') '^WINDOWS_UNIT_PASS '
$ui = Test-GrowCheck (Join-Path $PSScriptRoot 'test-windows-ui.ps1') '^WINFORMS_PASS '
Write-Host "UNIT=$unit UI=$ui"
& (Join-Path $PSScriptRoot 'ask-deepseek.ps1') -Topic Windows -Unit $unit -UI $ui -Preview:$Preview
if ($unit -ne 'PASS' -or $ui -ne 'PASS') { throw 'Windows 检查未通过，模型建议不能覆盖测试结果。' }

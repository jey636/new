$ErrorActionPreference='Stop'
$script = Join-Path $PSScriptRoot 'ask-deepseek.ps1'
$expected = & $script -Preview
if(!$expected.Contains('1.3') -or $expected -match 'sk-[a-zA-Z0-9]{8}'){throw 'Unexpected question'}
$temp = Join-Path ([IO.Path]::GetTempPath()) ('dsh-test-' + [guid]::NewGuid().ToString('N'))
[void][IO.Directory]::CreateDirectory($temp)
$original = $env:Path
$cwd = (Get-Location).Path
try {
    $mock = Join-Path $temp 'dsh.ps1'
    Set-Content -LiteralPath $mock -Value @'
if($args.Count -ne 2 -or $args[0] -cne 'headless'){throw 'Unexpected argument list'}
if(@(Get-ChildItem -Force).Count){throw 'Expected empty directory'}
Write-Output $args[1]
Write-Output 'throw "this is output only"'
'@ -Encoding UTF8
    $env:Path = $temp
    $ux = & $script -Topic Usability -Preview
    $review = @(& $script -Topic Usability)
    if (!$ux.Contains('单手操作') -or $review.Count -ne 2 -or $review[0] -cne $ux -or $ux -ceq $expected) { throw 'Wrong UX prompt' }
    $result = @(& $script)
    if ($result.Count -ne 2 -or $result[0] -cne $expected -or $result[1] -notlike 'throw *'){throw 'Wrong call or response'}
    Set-Content -LiteralPath $mock -Value 'exit 7' -Encoding UTF8
    $reported = $false
    try { & $script } catch { $reported = $_.Exception.Message.Contains('7'); if (!$reported) { throw } }
    if(!$reported -or (Get-Location).Path -ne $cwd){throw 'Expected failure or location not restored'}
    Write-Host 'DSH_ADAPTER_OK mock=only'
} finally {
    $env:Path = $original
    [IO.File]::Delete($mock)
    [IO.Directory]::Delete($temp)
}
exit 0

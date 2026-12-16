# Windows PowerShell 5.1 / PowerShell 7
[CmdletBinding()]
param([switch]$Preview)

$ErrorActionPreference = 'Stop'
$question = '你是向内生长 Android 项目的独立发布审查员。仅根据下列公开事实分析，不读取文件、不操作电脑。1.2 和 1.3 包名相同签名不同，Android 拒绝覆盖。1.3 在一次性构建机签名，缓存未保存，目前没有可验证的原私钥。1.4 已修编译，应用内会检查包名、版本、签名。JSON 备份有任务、手记、待办集、专注记录、部分照片，不含草稿和定时工作计划。目标是保留手机数据，不再反复换包。请给出两条可行路径、最容易忽略的丢数据风险和三条可自动化的验收测试。只输出中文建议，250字以内。'
if ($Preview) {
    Write-Output $question
    return
}

# Send only this fixed, public question. Never pipe the answer into a shell.
$cli = Get-Command -Name dsh -CommandType Application,ExternalScript -ErrorAction SilentlyContinue | Select-Object -First 1
if (!$cli) { throw '当前 PowerShell 找不到 dsh。请先在此终端确认 dsh --help 可用。' }
$work = Join-Path ([IO.Path]::GetTempPath()) ('grow-review-' + [guid]::NewGuid().ToString('N'))
[void][IO.Directory]::CreateDirectory($work)
Push-Location -LiteralPath $work
try {
    $global:LASTEXITCODE = 0
    & $cli.Source headless $question
    if ($global:LASTEXITCODE -ne 0) { throw "DSH 调用失败，退出码 $global:LASTEXITCODE。请检查本机 DSH 凭证与额度。" }
} finally {
    Pop-Location
    # Only remove the empty scratch directory we created.
    if ([IO.Directory]::Exists($work) -and ![IO.Directory]::GetFileSystemEntries($work).Length) {
        [IO.Directory]::Delete($work)
    }
}

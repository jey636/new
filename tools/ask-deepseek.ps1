# Windows PowerShell 5.1 / PowerShell 7
[CmdletBinding()]
param(
    [switch]$Preview,
    [ValidateSet('Release','Usability','Windows')][string]$Topic='Release',
    [ValidateSet('PASS','FAIL','NOT_RUN')][string]$Unit='NOT_RUN',
    [ValidateSet('PASS','FAIL','NOT_RUN')][string]$UI='NOT_RUN'
)

$ErrorActionPreference = 'Stop'
$question = '你是向内生长 Android 项目的独立发布审查员。仅根据下列公开事实分析，不读取文件、不操作电脑。1.2 和 1.3 包名相同签名不同，Android 拒绝覆盖。1.3 在一次性构建机签名，缓存未保存，目前没有可验证的原私钥。1.4 已修编译，应用内会检查包名、版本、签名。JSON 备份有任务、手记、待办集、专注记录、部分照片，不含草稿和定时工作计划。目标是保留手机数据，不再反复换包。请给出两条可行路径、最容易忽略的丢数据风险和三条可自动化的验收测试。只输出中文建议，250字以内。'
if ($Topic -eq 'Usability') {
    $question = '请只依据以下公开设计做独立评审。不要读取文件、调用工具、执行命令或访问网络。向内生长是安卓与 Windows 离线待办应用。首页突出新建、查找和排计划，旧计划可按搜索结果重新安排，保存前显示总时长，截止和提醒保持原样。安卓待办和我的有可搜索、可置顶的工具面板，Windows 侧栏有快捷操作，支持 Ctrl+Shift+P。功能包括提醒、专注、手记、复盘、备份。针对首次使用、单手操作和键盘操作，按影响列出三处易误解的地方，分别给最小改动和可复现的验收步骤。注明未经实测，限三百字。'
}
if ($Topic -eq 'Windows') {
    $question = "仅依据本段公开说明做测试评审，不读文件、不调用工具、不访问网络。向内生长 Windows 待办应用支持 Ctrl+Shift+P 搜索操作，Esc 取消、Enter 打开。排计划支持批量改期，保留原提醒。验收结果为 UNIT=$Unit UI=$UI。UNIT 检查本地存储、备份与提醒契约，UI 检查快捷搜索、切换视图、改期和撤销。FAIL 仅表示验收未通过或无法运行，不能据此断言根因。优先给出一个可复现的排查步骤和一个值得补的边界测试，写清预期结果。只回复建议，不输出命令，限 180 字。"
}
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

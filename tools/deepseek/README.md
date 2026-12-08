# 在 Windows 的 Codex 里调用 DeepSeek

需要 Git、Python 3.11 或更新版本、Codex CLI，以及自己的 DeepSeek API Key。每次调用会把传给工具的文本发送至 DeepSeek 官方 API，并使用你的 API 余额。服务只提供一个工具 `ask_deepseek`，通过本地标准输入输出通信。它不需要打开端口或启动 DSH 网页。

在 PowerShell 中从一个方便存放工具的位置运行以下命令。保留克隆出的工具目录，Codex 通过绝对路径启动服务。

```powershell
git clone --branch tools/deepseek-mcp --single-branch https://github.com/jey636/new.git grow-deepseek-tools
cd grow-deepseek-tools\tools\deepseek
py -3 -m venv .venv
$python = (Resolve-Path '.\.venv\Scripts\python.exe').Path
$server = (Resolve-Path '.\server.py').Path
& $python -m pip install "mcp>=1.12,<2"
& $python test_server.py
codex mcp add deepseek-local -- $python $server
```

打开 `%USERPROFILE%\.codex\config.toml`（自定义过 CODEX_HOME 时使用该目录）。在刚生成的 `[mcp_servers.deepseek-local]` 小节内加一行，保留原有 command 和 args。

```toml
env_vars = ["DEEPSEEK_API_KEY", "DEEPSEEK_MODEL"]
```

如果之前只把密钥保存到了 DSH 网页，以下命令会单独为当前 PowerShell 窗口设置密钥。输入时屏幕会隐藏字符。

```powershell
if (-not $env:DEEPSEEK_API_KEY) {
    $secret = Read-Host 'DeepSeek API Key' -AsSecureString
    $env:DEEPSEEK_API_KEY = [System.Net.NetworkCredential]::new('', $secret).Password
    Remove-Variable secret
}
```

从同一窗口进入你的项目目录，运行 `codex` 开一个新会话，输入「调用 deepseek-local 的 ask_deepseek，提示词是『只回复 OK』，把实际返回给我」。默认模型为 `deepseek-v4-flash`。如账号使用其他模型，在启动 Codex 前将 `$env:DEEPSEEK_MODEL` 设为账号支持的模型 ID。删除注册可运行 `codex mcp remove deepseek-local`。

## 接手向内生长

电脑端可让本地 Codex 检出项目、运行测试，再把相关代码片段交给 DeepSeek 审阅。手机上可在 DSHGO 打开同一条 PR 链接。产品同时支持 Windows 和 Android。开发顺序是 [构建修复 #1](https://github.com/jey636/new/pull/1)、[任务表单 #2](https://github.com/jey636/new/pull/2)、[CSV 导入 #3](https://github.com/jey636/new/pull/3)。

可直接交给 DeepSeek 的下一项工作：

> 查看 PR #3 的最新差异和检查结果。Android 已增加“同名、不同截止时间”的 CSV 回归用例。沿 Windows 备份导入路径审查这两条任务能否同时保留。给出对应文件、函数和可重复执行的最小验证步骤。如果已有测试，指出具体断言。只读，最多回复五行。

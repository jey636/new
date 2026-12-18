# Windows PowerShell 5.1 and .NET Framework 4.7.2+ or PowerShell 7.
[CmdletBinding()]
param([switch]$CopyForGitHub)

$ErrorActionPreference = 'Stop'
$repo = 'jey636/new'
$secret = 'GROW_ANDROID_SIGNING_V1'
$dir = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'GrowSigning'
$backup = Join-Path $dir 'grow-release.pfx'
if (-not (Test-Path -LiteralPath $backup)) {
    $password = Read-Host '为签名备份设置独立口令（至少 16 位，存入密码管理器）' -AsSecureString
    $confirm = Read-Host '再次输入口令' -AsSecureString
    if ($password.Length -lt 16 -or [Net.NetworkCredential]::new('', $password).Password -cne [Net.NetworkCredential]::new('', $confirm).Password) {
        throw '口令太短或不匹配'
    }
    [void][IO.Directory]::CreateDirectory($dir)
    $rsa = [Security.Cryptography.RSACng]::new(3072)
    try {
        $request = [Security.Cryptography.X509Certificates.CertificateRequest]::new(
            'CN=Grow Personal Release', $rsa, [Security.Cryptography.HashAlgorithmName]::SHA256,
            [Security.Cryptography.RSASignaturePadding]::Pkcs1)
        $now = [DateTimeOffset]::UtcNow
        $certificate = $request.CreateSelfSigned($now.AddDays(-1), $now.AddYears(40))
        try {
            $bytes = $certificate.Export([Security.Cryptography.X509Certificates.X509ContentType]::Pfx, $password)
            $file = [IO.File]::Open($backup, 'CreateNew', 'Write', 'None')
            try { $file.Write($bytes, 0, $bytes.Length) } finally { $file.Dispose() }
        } finally { $certificate.Dispose() }
    } finally { $rsa.Dispose() }
} else {
    $password = Read-Host '使用已有签名，请输入备份口令' -AsSecureString
}
$flags = [Security.Cryptography.X509Certificates.X509KeyStorageFlags]::Exportable -bor [Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet
$cert = [Security.Cryptography.X509Certificates.X509Certificate2]::new($backup, $password, $flags)
try {
    if (-not $cert.HasPrivateKey) { throw '备份缺少签名私钥' }
    $hash = [Security.Cryptography.SHA256]::Create()
    try { $fingerprint = [BitConverter]::ToString($hash.ComputeHash($cert.RawData)).Replace('-', '').ToLowerInvariant() }
    finally { $hash.Dispose() }
    Write-Host "签名证书 SHA-256  $fingerprint"
    Write-Host "备份已验证，请将 $backup 另存到安全的离线位置，妥善保存口令。"
    # Use a separate, random transport password. Never send the local password.
    $random = [byte[]]::new(32)
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($random) } finally { $rng.Dispose() }
    $transport = [BitConverter]::ToString($random).Replace('-', '')
    $pfx = $cert.Export([Security.Cryptography.X509Certificates.X509ContentType]::Pfx, $transport)
    $payload = $transport + '.' + [Convert]::ToBase64String($pfx)
    if ($CopyForGitHub) {
        Write-Host "仅将剪贴板内容粘贴到 $repo 的 Actions Secret（名称 $secret），不要发送给任何人。"
        Write-Host '请先关闭剪贴板历史和跨设备同步。'
        [void](Read-Host '准备好后按回车复制')
        Set-Clipboard -Value $payload
        try { [void](Read-Host '保存 Secret 后按回车清空剪贴板') }
        finally { if ((Get-Clipboard -Raw).Trim() -ceq $payload) { Set-Clipboard -Value ' ' } }
    } else {
        $gh = (Get-Command gh.exe -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
        $names = & $gh secret list --repo $repo --json name --jq '.[].name'
        if ($LASTEXITCODE -ne 0) { throw '请先用 gh auth login 登录仓库管理员账号' }
        if ($names -contains $secret) { throw '仓库已有签名，停止以免覆盖' }
        $payload | & $gh secret set $secret --repo $repo
        if ($LASTEXITCODE -ne 0) { throw '写入失败，已保留本机签名备份' }
        Write-Host '已保存到 GitHub Actions。'
        & $gh workflow run publish-stable.yml --ref main --repo $repo
        if ($LASTEXITCODE -ne 0) { throw '密钥已保存，请到 Actions 手动运行 Publish stable clients' }
        Write-Host '发布检查已启动。'
    }
} finally {
    $cert.Dispose()
    $payload = $transport = $pfx = $null
}

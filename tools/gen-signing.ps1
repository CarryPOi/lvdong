param(
    [string]$StorePassword = "lvdong123",
    [string]$Alias = "lvdong",
    [string]$DName = "CN=LuDong, OU=Personal, O=LuDong, L=Beijing, ST=Beijing, C=CN"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$ksDir = Join-Path $root "phone-app\keystore"
$ks = Join-Path $ksDir "lvdong.jks"
$p12 = Join-Path $ksDir "lvdong.p12"
$pem = Join-Path $ksDir "lvdong.pem"

# keytool：优先 JAVA_HOME
$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\keytool.exe" } else { "keytool" }
$openssl = "C:\Program Files\Git\usr\bin\openssl.exe"
if (-not (Test-Path $openssl)) { $openssl = "openssl" }

New-Item -ItemType Directory -Force -Path $ksDir | Out-Null

if (-not (Test-Path $ks)) {
    Write-Host "生成 keystore: $ks"
    & $keytool -genkeypair -alias $Alias -keyalg RSA -keysize 2048 -validity 10000 `
        -keystore $ks -storetype JKS -storepass $StorePassword -keypass $StorePassword `
        -dname $DName
} else {
    Write-Host "keystore 已存在，跳过生成：$ks"
}

Write-Host "导出 p12 / pem ..."
if (Test-Path $p12) { Remove-Item -Force $p12 }
& $keytool -importkeystore -srckeystore $ks -srcstoretype JKS -srcstorepass $StorePassword `
    -destkeystore $p12 -deststoretype PKCS12 -deststorepass $StorePassword `
    -srcalias $Alias -destalias $Alias
& $openssl pkcs12 -nodes -in $p12 -passin "pass:$StorePassword" -out $pem

$content = Get-Content $pem -Raw
$priv = [regex]::Match($content, "(?s)-----BEGIN PRIVATE KEY-----.*?-----END PRIVATE KEY-----").Value
$cert = [regex]::Match($content, "(?s)-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----").Value
if (-not $priv -or -not $cert) { throw "未能从 pem 中提取私钥或证书" }

foreach ($envName in @("debug", "release")) {
    $dir = Join-Path $root "watch-app\sign\$envName"
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    Set-Content -Path (Join-Path $dir "private.pem") -Value ($priv + "`n") -NoNewline -Encoding ascii
    Set-Content -Path (Join-Path $dir "certificate.pem") -Value ($cert + "`n") -NoNewline -Encoding ascii
}

Write-Host "完成："
Get-ChildItem $ksDir | Select-Object Name, Length
Get-ChildItem (Join-Path $root "watch-app\sign") -Recurse -File | Select-Object FullName, Length

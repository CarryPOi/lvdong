param(
    [string]$BackupPath = "C:\Users\Administrator\Desktop\lvdong-secrets-20261206.bin",
    [string]$TargetDir = "",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
if (-not $TargetDir) { $TargetDir = $root }
if (-not (Test-Path $BackupPath)) { throw "备份不存在：$BackupPath" }

$keystoreDir = Join-Path $TargetDir "phone-app\keystore"
$signDir = Join-Path $TargetDir "watch-app\sign"
if (-not $Force -and ((Test-Path $keystoreDir) -or (Test-Path $signDir))) {
    throw "目标已存在签名材料，确需覆盖请加 -Force"
}

Add-Type -AssemblyName System.Security
$enc = [System.IO.File]::ReadAllBytes($BackupPath)
$bytes = [System.Security.Cryptography.ProtectedData]::Unprotect(
    $enc, $null, [System.Security.Cryptography.DataProtectionScope]::CurrentUser
)

$tar = Join-Path $env:TEMP "lvdong-secrets-restore.tar.gz"
[System.IO.File]::WriteAllBytes($tar, $bytes)
New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
& tar -xzf $tar -C $TargetDir
Remove-Item $tar -Force

Write-Host "已恢复到：$TargetDir"
Write-Host "包含：phone-app/keystore、phone-app/keystore.properties、watch-app/sign"

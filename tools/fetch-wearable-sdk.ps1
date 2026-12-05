param(
    [string]$Dest = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
if (-not $Dest) { $Dest = Join-Path $root "phone-app\app\libs" }
New-Item -ItemType Directory -Force -Path $Dest | Out-Null

$url = "https://cdn.cnbj3-fusion.fds.api.mi-img.com/quickapp-vela/interconnect_dev_test_demo.zip"
$expected = "9C40FD1C5409BB948523D503AF71E2978AE522C35636AFE7D64F474C0F6BC195"
$tmpZip = Join-Path $env:TEMP "lvdong-interconnect-demo.zip"

Write-Host "下载官方 interconnect demo ..."
Invoke-WebRequest -Uri $url -OutFile $tmpZip -TimeoutSec 300

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($tmpZip)
try {
    $entry = $archive.Entries |
        Where-Object { $_.Name -eq "xms-wearable-lib_1.4_release.aar" } |
        Select-Object -First 1
    if (-not $entry) { throw "demo zip 中未找到 xms-wearable-lib_1.4_release.aar" }
    $target = Join-Path $Dest "xms-wearable-lib_1.4_release.aar"
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
} finally {
    $archive.Dispose()
}

$hash = (Get-FileHash $target -Algorithm SHA256).Hash
if ($hash -ne $expected) {
    throw "AAR 哈希不匹配：$hash（期望 $expected）"
}
Write-Host "OK: $target"
Write-Host "SHA-256: $hash"

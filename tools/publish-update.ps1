param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [Parameter(Mandatory = $true)][string]$Tag,
    [string]$Notes = "稳定性改进与细节优化",
    [string]$Repo = "CarryPOi/lvdong",
    [int]$MinSupportedVersionCode = 0,
    [switch]$Mandatory,
    [switch]$Draft
)

$ErrorActionPreference = "Stop"

function Find-Aapt {
    $sdk = $env:ANDROID_HOME
    if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
    if (-not $sdk) {
        $candidate = Join-Path $env:LOCALAPPDATA "Android\Sdk"
        if (Test-Path $candidate) { $sdk = $candidate }
    }
    if (-not $sdk) { throw "找不到 Android SDK：请设置 ANDROID_HOME" }
    $found = Get-ChildItem (Join-Path $sdk "build-tools") -Recurse -Filter "aapt.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1
    if (-not $found) { throw "找不到 aapt.exe（Android SDK build-tools）" }
    return $found.FullName
}

$apkPath = (Resolve-Path $Apk).Path
if (-not (Test-Path $apkPath)) { throw "APK 不存在：$apkPath" }

$aapt = Find-Aapt
$badging = & $aapt dump badging $apkPath 2>&1 | Out-String
$versionCode = [regex]::Match($badging, "versionCode='(\d+)'").Groups[1].Value
$versionName = [regex]::Match($badging, "versionName='([^']+)'").Groups[1].Value
$packageName = [regex]::Match($badging, "package: name='([^']+)'").Groups[1].Value
if (-not $versionCode -or -not $versionName -or -not $packageName) {
    throw "无法从 APK 读取 versionCode/versionName/packageName"
}

$size = (Get-Item $apkPath).Length
$sha256 = (Get-FileHash $apkPath -Algorithm SHA256).Hash.ToLower()
$assetApk = "lvdong-$versionName.apk"
$apkUrl = "https://github.com/$Repo/releases/download/$Tag/$assetApk"

$dist = Join-Path (Split-Path $PSScriptRoot -Parent) "dist"
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Copy-Item $apkPath (Join-Path $dist $assetApk) -Force

$changelog = @($Notes -split "`r?`n" | ForEach-Object { $_.Trim() } | Where-Object { $_ })
if ($changelog.Count -eq 0) { $changelog = @("稳定性改进与细节优化") }

$manifest = [ordered]@{
    schema = 1
    packageName = $packageName
    versionCode = [int]$versionCode
    versionName = $versionName
    minSupportedVersionCode = [int]$MinSupportedVersionCode
    apkUrl = $apkUrl
    sha256 = $sha256
    sizeBytes = [long]$size
    publishedAt = (Get-Date).ToString("yyyy-MM-ddTHH:mm:sszzz")
    changelog = $changelog
    mandatory = [bool]$Mandatory
}
$manifestPath = Join-Path $dist "update.json"
$json = $manifest | ConvertTo-Json -Depth 6
[IO.File]::WriteAllText($manifestPath, $json, (New-Object Text.UTF8Encoding($false)))

Write-Host "APK    : $apkPath"
Write-Host "包名   : $packageName"
Write-Host "版本   : $versionName ($versionCode)"
Write-Host "大小   : $size bytes"
Write-Host "SHA256 : $sha256"
Write-Host "清单   : $manifestPath"

$token = $env:GITHUB_TOKEN
if (-not $token) { $token = $env:GH_TOKEN }

if (-not $token) {
    Write-Host ""
    Write-Host "未设置 GITHUB_TOKEN，未自动创建 Release。手动步骤："
    Write-Host "1. 在 GitHub 创建 Release，tag 用 $Tag"
    Write-Host "2. 上传资产 $(Join-Path $dist $assetApk)（资产名必须为 $assetApk）"
    Write-Host "3. 上传资产 $manifestPath（资产名必须为 update.json）"
    Write-Host "4. 发布后 App 的默认源：https://github.com/$Repo/releases/latest/download/update.json"
    exit 0
}

$headers = @{
    Authorization = "Bearer $token"
    "User-Agent" = "lvdong-release-script"
    Accept = "application/vnd.github+json"
}

$body = @{
    tag_name = $Tag
    target_commitish = "main"
    name = "律动 $Tag"
    body = $Notes
    draft = [bool]$Draft
    prerelease = $false
} | ConvertTo-Json -Depth 4

try {
    $release = Invoke-RestMethod -Method Post `
        -Uri "https://api.github.com/repos/$Repo/releases" `
        -Headers $headers -ContentType "application/json; charset=utf-8" -Body $body
} catch {
    $existing = Invoke-RestMethod -Method Get `
        -Uri "https://api.github.com/repos/$Repo/releases/tags/$Tag" -Headers $headers
    if (-not $existing) { throw }
    $release = $existing
    Write-Host "Release $Tag 已存在，继续上传/覆盖资产。"
}

function Upload-Asset([string]$Path, [string]$Name, [string]$ContentType) {
    $url = "https://uploads.github.com/repos/$Repo/releases/$($release.id)/assets?name=$([uri]::EscapeDataString($Name))"
    Invoke-RestMethod -Method Post -Uri $url -Headers $headers -ContentType $ContentType -InFile $Path | Out-Null
    Write-Host "已上传：$Name"
}

# 已存在同名资产时先删除（GitHub 不允许重复资产名）
$assets = Invoke-RestMethod -Method Get -Uri "https://api.github.com/repos/$Repo/releases/$($release.id)/assets" -Headers $headers
foreach ($a in @($assets)) {
    if ($a.name -eq $assetApk -or $a.name -eq "update.json") {
        Invoke-RestMethod -Method Delete `
            -Uri "https://api.github.com/repos/$Repo/releases/assets/$($a.id)" -Headers $headers | Out-Null
    }
}

Upload-Asset (Join-Path $dist $assetApk) $assetApk "application/vnd.android.package-archive"
Upload-Asset $manifestPath "update.json" "application/json"

Write-Host ""
Write-Host "完成：https://github.com/$Repo/releases/tag/$Tag"
Write-Host "默认更新清单：https://github.com/$Repo/releases/latest/download/update.json"

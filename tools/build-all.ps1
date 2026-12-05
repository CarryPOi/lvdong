param(
    [switch]$SkipWatch,
    [switch]$SkipPhone,
    [switch]$Debug
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$dist = Join-Path $root "dist"
New-Item -ItemType Directory -Force -Path $dist | Out-Null

if (-not $SkipPhone) {
    Write-Host "==> 构建手机 App" -ForegroundColor Cyan
    Push-Location (Join-Path $root "phone-app")
    try {
        $task = if ($Debug) { ":app:assembleDebug" } else { ":app:assembleDebug" }
        & .\gradlew.bat $task --console=plain
        $apk = Join-Path $root "phone-app\app\build\outputs\apk\debug\app-debug.apk"
        if (Test-Path $apk) {
            Copy-Item $apk (Join-Path $dist "lvdong-phone.apk") -Force
            Write-Host "APK -> dist\lvdong-phone.apk"
        }
    } finally {
        Pop-Location
    }
}

if (-not $SkipWatch) {
    Write-Host "==> 构建手环快应用" -ForegroundColor Cyan
    Push-Location (Join-Path $root "watch-app")
    try {
        if (-not (Test-Path "node_modules")) { npm install --no-audit --no-fund }
        npx --no-install aiot release
        $rpk = Get-ChildItem "dist\*.rpk" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($rpk) {
            Copy-Item $rpk.FullName (Join-Path $dist "com.lvdong.fit.rpk") -Force
            Write-Host "RPK -> dist\com.lvdong.fit.rpk ($($rpk.Length) bytes)"
        }
    } finally {
        Pop-Location
    }
}

Write-Host "==> 产物" -ForegroundColor Green
Get-ChildItem $dist | Select-Object Name, Length

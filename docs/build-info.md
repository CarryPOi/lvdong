# 构建信息

## 版本

- 版本号：`1.8.0`（手机端）
- 基线 tag：`v1.0.0-baseline`
- 仓库：https://github.com/CarryPOi/lvdong
- 基线 commit：见 `git log --oneline -1`

## 产物哈希（2026-12-06）

| 文件 | SHA-256 |
|---|---|
| `dist/lvdong-phone.apk` | `05F1764AF64A4DF8AAC4CDFE3DB7E2AC5463A834467B72AF9F0377417CA01268` |
| GitHub Release `lvdong-1.8.0.apk` | `15E4029F5BA05CA993124C583E391D530B984F0A493DBA37D5A2970ECD94507B` |
| `dist/com.lvdong.fit.rpk` | `32DE8CC36F63F6713A6EE2949BEC0B2F8A8AFE02AEA48187302E49BCC744BB38` |
| `phone-app/app/libs/xms-wearable-lib_1.4_release.aar` | `9C40FD1C5409BB948523D503AF71E2978AE522C35636AFE7D64F474C0F6BC195` |

> v1.8.0 修复：通知栏 logo、千克小数输入、输入法适配、动作休息可编辑、休息提示音/震动、本组计时。
> v1.7.0 新增：首页今日训练计划、周计划多时段、首组开始计时、休息自动结束+震动、训练成果页、历史全程动作色段图、通知栏新图标。
> v1.5.0 起手机端支持应用内在线升级：默认读取 GitHub Releases 的 `latest/download/update.json`，
> 下载后校验 SHA-256、包名、versionCode 与签名证书，再调起系统安装器。
> 已发布：https://github.com/CarryPOi/lvdong/releases/tag/v1.8.0
> 发布流程见 [release.md](release.md)。


## 公开仓库不包含

- `watch-app/sign/`、`phone-app/keystore/`、`phone-app/keystore.properties`（签名材料）
- `phone-app/app/libs/*.aar`（小米穿戴 SDK，按下面的脚本获取）
- `dist/`、`*.apk`、`*.rpk`、官方 interconnect demo、`node_modules/`、构建产物

## 签名密钥备份

- 路径：`%USERPROFILE%\Desktop\lvdong-secrets-20261206.bin`
- SHA-256：`C5381A4D85F9777F99D44BBB923997BB01B4DF9F858B67FF85478DAEA0CAD214`
- 加密方式：Windows DPAPI（CurrentUser），只有当前 Windows 账户能解密
- 恢复：

```powershell
powershell -File tools/restore-secrets.ps1 `
  -BackupPath "$env:USERPROFILE\Desktop\lvdong-secrets-20261206.bin" -Force
```

> 换机、重装系统、更换 Windows 账户前，请先做一份可跨机的加密备份（例如 7z/openssl 带口令）。
> DPAPI 备份无法在新机器上解密。

## 从源码重建

```powershell
# 1) 取回小米 SDK AAR（校验 SHA-256）
powershell -File tools/fetch-wearable-sdk.ps1

# 2) 恢复签名（或运行 tools/gen-signing.ps1 重新生成，签名会变）
powershell -File tools/restore-secrets.ps1 `
  -BackupPath "$env:USERPROFILE\Desktop\lvdong-secrets-20261206.bin" -Force

# 3) 构建
cd phone-app;  .\gradlew.bat :app:assembleDebug
cd watch-app;  npm install; npx aiot release
```

> 重新生成签名后，已安装的 APK 与 rpk 必须两端重装，否则 interconnect 报「签名不正确」。

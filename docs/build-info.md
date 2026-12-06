# 构建信息

## 版本

- 版本号：`1.9.0`（手机端，versionCode 10）
- 基线 tag：`v1.0.0-baseline`
- 仓库：https://github.com/CarryPOi/lvdong
- 基线 commit：见 `git log --oneline -1`

## 产物哈希（2026-12-06）

| 文件 | SHA-256 |
|---|---|
| `dist/lvdong-phone.apk` | `43130859122AC748A7012ED793600F7DAEAA19828CE6545755C9BD1BF61FC78A` |
| GitHub Release `lvdong-1.9.0.apk` | `B4F0044308EB35386230096E428AA468111A97448133DC5C523D1B98ED1389FE` |
| `dist/com.lvdong.fit.rpk` | `32DE8CC36F63F6713A6EE2949BEC0B2F8A8AFE02AEA48187302E49BCC744BB38` |
| `phone-app/app/libs/xms-wearable-lib_1.4_release.aar` | `9C40FD1C5409BB948523D503AF71E2978AE522C35636AFE7D64F474C0F6BC195` |

> v1.9.0 新增：AI 教练（生成计划并自动排期 / 训练分析 / 数据建议 / 问答）、数据页（档案·体重曲线·围度·容量·PR·周目标）、
> 历史页总览重做（周仪表盘 + 12 周热力图 + 按月分组）、组间休息 10–600 秒自定义、周计划时段开始/结束可留空、训练中记录实际次数与重量。
> 本机 APK 与 CI APK 的哈希不同（构建环境不同），版本号与签名一致。
> v1.8.0 修复：通知栏 logo、千克小数输入、输入法适配、动作休息可编辑、休息提示音/震动、本组计时。
> v1.7.0 新增：首页今日训练计划、周计划多时段、首组开始计时、休息自动结束+震动、训练成果页、历史全程动作色段图、通知栏新图标。
> v1.5.0 起手机端支持应用内在线升级：默认读取 GitHub Releases 的 `latest/download/update.json`，
> 下载后校验 SHA-256、包名、versionCode 与签名证书，再调起系统安装器。
> 已发布：https://github.com/CarryPOi/lvdong/releases/tag/v1.9.0
> 发布流程见 [release.md](release.md)。


## 本地构建注意

- 工程目录含中文（`律动`）时，Gradle 8.9 的测试 worker 会把 classpath 写进 `@argfile`，Windows 编码不一致会导致 JVM 找不到测试类（`ClassNotFoundException`）。
- 本地跑单测请用 ASCII 路径的目录联接：`cmd /c mklink /J C:\lvb "<工程目录>"`，然后在 `C:\lvb\phone-app` 下执行 `gradlew`。
- CI 在 Ubuntu 上路径是 ASCII，不受影响。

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

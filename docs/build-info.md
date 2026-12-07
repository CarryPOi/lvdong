# 构建信息

## 版本

- 版本号：`1.10.2`（手机端，versionCode 15）
- 基线 tag：`v1.0.0-baseline`
- 仓库：https://github.com/CarryPOi/lvdong
- 基线 commit：见 `git log --oneline -1`

## 产物哈希（2026-12-07）

| 文件 | SHA-256 |
|---|---|
| `dist/lvdong-phone.apk` | `67A72877F5E42DD506369A7A21138C614DC388B09EA3BD509F023ACACAC7EB15` |
| GitHub Release `lvdong-1.10.2.apk` | `333DDE9695163282D0951558F057D807FC731EF80EB5F7DC8851E40180227C69` |
| `dist/com.lvdong.fit.rpk` | `32DE8CC36F63F6713A6EE2949BEC0B2F8A8AFE02AEA48187302E49BCC744BB38` |

> v1.10.2 修复：AI 计划输出上限过低导致「无法解析」；提高输出预算、截断自动重试一次、明确提示；解析器兼容 BOM/围栏/单对象/`4×7` 简写，失败可查看原始返回。
> v1.10.1 优化：设备兼容性文案去小米化、显示已连接设备名、设置页「支持哪些设备？」说明、README 设备与平台支持。
> v1.10.0 新增：冷启动进场动画；心率公式计算（Keytel 卡路里、区间时长、有效训练、每周消耗）；
> 心率区间说明表 + 最大心率手填/年龄估算；休息提醒走闹钟通道、加长加强、强度、3 秒预告、测试按钮；训练中屏幕常亮。
> v1.9.2 修复：每组明细「休息」改为「组后休息」（第一组也显示、跳过休息显示「跳过」）；训练页新增「本次动作」列表；
> AI 设置支持从 `/models` 获取模型列表下拉选择（自定义服务商仍可手填）。
> v1.9.1 修复：AI 支持多套独立计划并分别排期；移除已废弃的小米穿戴 SDK / 手环快应用通道与「下发手环失败」提示；
> 修复计划编辑器输入数字时输入法被收起（`key()` 误用）；AI 数据授权加「推荐开启」；修复历史详情心率线越出坐标轴；
> AI 聊天输入上限 300 → 2000 字；关于页新增 QQ 邮箱反馈入口。
> v1.9.0 新增：AI 教练（生成计划并自动排期 / 训练分析 / 数据建议 / 问答）、数据页（档案·体重曲线·围度·容量·PR·周目标）、
> 历史页总览重做（周仪表盘 + 12 周热力图 + 按月分组）、组间休息 10–600 秒自定义、周计划时段开始/结束可留空、训练中记录实际次数与重量。
> 本机 APK 与 CI APK 的哈希不同（构建环境不同），版本号与签名一致。
> v1.8.0 修复：通知栏 logo、千克小数输入、输入法适配、动作休息可编辑、休息提示音/震动、本组计时。
> v1.7.0 新增：首页今日训练计划、周计划多时段、首组开始计时、休息自动结束+震动、训练成果页、历史全程动作色段图、通知栏新图标。
> v1.5.0 起手机端支持应用内在线升级：默认读取 GitHub Releases 的 `latest/download/update.json`，
> 下载后校验 SHA-256、包名、versionCode 与签名证书，再调起系统安装器。
> 已发布：https://github.com/CarryPOi/lvdong/releases/tag/v1.10.2
> 发布流程见 [release.md](release.md)。


## 本地构建注意

- 工程目录含中文（`律动`）时，Gradle 8.9 的测试 worker 会把 classpath 写进 `@argfile`，Windows 编码不一致会导致 JVM 找不到测试类（`ClassNotFoundException`）。
- 本地跑单测请用 ASCII 路径的目录联接：`cmd /c mklink /J C:\lvb "<工程目录>"`，然后在 `C:\lvb\phone-app` 下执行 `gradlew`。
- CI 在 Ubuntu 上路径是 ASCII，不受影响。

## 公开仓库不包含

- `watch-app/sign/`、`phone-app/keystore/`、`phone-app/keystore.properties`（签名材料）
- `dist/`、`*.apk`、`*.rpk`、官方 interconnect demo、`node_modules/`、构建产物

> v1.9.1 起手机端已移除小米穿戴 SDK（AAR）与手环快应用通道，构建不再需要额外下载 AAR。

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
# 1) 恢复签名（或运行 tools/gen-signing.ps1 重新生成，签名会变）
powershell -File tools/restore-secrets.ps1 `
  -BackupPath "$env:USERPROFILE\Desktop\lvdong-secrets-20261206.bin" -Force

# 2) 构建手机端（不再需要小米穿戴 AAR）
cd phone-app;  .\gradlew.bat :app:assembleDebug
```

> `watch-app/` 是 v1.1–v1.3 的旧快应用，v1.9.1 起手机端已不再与它通信，仅作历史保留。




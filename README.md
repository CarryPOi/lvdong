# 律动 · 小米手环9 训练监测

用手环当"表头"、手机当"大脑"的力量训练记录系统：

- **手环（Vela 快应用 `com.lvdong.fit.rpk`）**：显示心率、当前训练动作、训练时长、北京时间，提供「记录一组 / 撤销 / 换动作 / 暂停 / 结束」按钮。
- **手机（Android `com.lvdong.fit`）**：读取手环官方「心率广播」，实时同步到手环；负责会话状态、组次记录、本地存储、心率曲线/区间分布/历史统计与 CSV 导出。

> 为什么心率要绕一圈？小米手环9 的快应用**没有开放心率 API**（官方 `@system.sensor` 只有加速度/罗盘/气压）。但手环固件 1.3.206 起支持官方「心率广播」，手机可以按标准 BLE 心率服务读到手环实时心率，再经官方 interconnect 通道推回手环显示。这样既不碰未公开接口，也不依赖逆向协议。

## 组成

```
watch-app/   Vela 快应用（JS + ux，单页状态机），用 aiot-toolkit 打包成 rpk
phone-app/   Android 原生 Kotlin + Compose，内嵌小米穿戴第三方 APP 能力开放 SDK
tools/       签名与一键构建脚本
docs/        架构、协议、安装、排障、可行性调研
```

## 快速开始

### 1. 手机端

```powershell
cd phone-app
.\gradlew.bat :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

安装前请确认手机已安装并登录「小米运动健康」，手环已与它配对连接。

### 2. 手环端

```powershell
cd watch-app
npm install
npx aiot build       # 生成 build/ 目标代码
npx aiot release     # 生成 dist/com.lvdong.fit.rpk（使用 sign/release 的证书）
```

### 3. 安装 rpk

小米运动健康 → 我的 → 关于 → 连点「关于」进入 **Debug** → 第三方应用 → 输入包名 `com.lvdong.fit` → **Install third app** → 选择本地 rpk。

详见 [安装说明](docs/install.md)。

### 4. 开始训练

1. 手环「设置 → 心率广播」打开（固件需 ≥ 1.3.206）。
2. 手机打开「律动」，点「扫描心率广播」并连接手环。
3. 手环打开「律动」快应用，点「开始训练」。
4. 之后在任一端都能记录组数、换动作、暂停/结束；手机端实时出曲线，训练结束自动落盘。

没有手环也能体验：手机端打开「演示模式」，全部界面与图表可用。

## 界面预览

以下截图来自本机 Pixel_4 模拟器（Android 17，演示模式，无手环硬件）：

| 演示模式 · 实时心率 | 训练台 · 记录一组 |
| --- | --- |
| ![演示模式](docs/screen-demo.png) | ![训练台](docs/screen-train.png) |

| 组记录与组间休息 | 历史 |
| --- | --- |
| ![组记录](docs/screen-sets.png) | ![历史](docs/screen-history.png) |

| 详情：心率曲线 / 区间分布 / 动作汇总 |
| --- |
| ![详情](docs/screen-detail.png) |

## 已验证 / 待真机验证

已在本机完成：

- 手机端 `:app:assembleDebug` 构建通过，`aapt` 校验包名 `com.lvdong.fit`、minSdk 26、targetSdk 35；`apksigner` 证书 SHA-256 与 `watch-app/sign/release/certificate.pem` 一致（`3d99…f37c`）。
- 手环端 `aiot release` 打包通过：`com.lvdong.fit.rpk`（15.8 KB），manifest 含 `system.interconnect/brightness/vibrator/storage/prompt`，`designWidth=192`。
- 单元测试覆盖协议编解码、心率字节解析、区间计算、会话聚合、CSV 导出；`lintDebug` 通过。
- 模拟器端到端（演示模式）：启动 → 开训练 → 记录 3 组 → 组间休息 → 结束 → 历史 → 详情曲线，均正常，见上方截图。

仍需真机联调（需要你的手环/手机）：

- 手环与手机的签名配对、`interconnect` 双向通信
- 手环「心率广播」读取，以及它与小米运动健康主连接能否并发
- 手环端快应用的实际渲染、常亮与触控手感

## 构建与测试说明

```powershell
# 手机端
cd phone-app
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug

# 手环端
cd watch-app
npm install
npx aiot release     # 产物 dist/com.lvdong.fit.release.1.0.0.rpk
```

> 工程目录含中文「律动」时：AGP 需要 `android.overridePathCheck=true`（已写入 `gradle.properties`）；
> 而 JUnit 测试在中文路径下会 `ClassNotFoundException`，请用 ASCII 软链接跑测试：
> `cmd /c mklink /J C:\lvdong "C:\Users\Administrator\Desktop\律动"`，然后
> `cd C:\lvdong\phone-app; .\gradlew.bat :app:testDebugUnitTest`。
>
> `tools/tap_text.py` 可用 uiautomator 文本定位并点击，便于无手环时做 UI 回归。

## 从源码重建（公开仓库）

仓库**不包含**签名私钥与小米穿戴 SDK AAR：

```powershell
# 1) 取回官方 SDK AAR（自动校验 SHA-256）
powershell -File tools/fetch-wearable-sdk.ps1

# 2) 恢复签名材料（本地 DPAPI 备份）
powershell -File tools/restore-secrets.ps1 `
  -BackupPath C:\Users\Administrator\Desktop\lvdong-secrets-20261206.bin -Force
```

也可以用 `tools/gen-signing.ps1` 重新生成一套签名，但这会改变证书：已安装的 APK 与 rpk 必须两端重装。
详细哈希与备份说明见 [docs/build-info.md](docs/build-info.md)。

## 关键约束

- **同包名 + 同签名**：rpk 的 `manifest.json` `package` 必须等于 APK 的 `applicationId`，且 rpk 使用 `sign/*/private.pem` + `certificate.pem` 与 APK 的 keystore 同源，否则 interconnect 会报「签名不正确」。本仓库已统一为 `com.lvdong.fit`。
- **手环快应用无网络/无 BLE GATT/无心率 API**：所有联网与心率都必须由手机承担。
- **单次连接**：手环与小米运动健康的连接由官方 App 维护，本 App 不抢占配对，只读取心率广播外设。

## 文档

- [架构](docs/architecture.md)
- [通信协议](docs/protocol.md)
- [安装与签名](docs/install.md)
- [排障](docs/troubleshooting.md)
- [可行性调研（含米坛/官方依据）](docs/feasibility.md)

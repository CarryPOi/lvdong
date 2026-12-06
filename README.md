# 律动 · 训练记录（Android + 小米手环 9 心率广播）

**v1.5.0 起，手机端是主控，并支持应用内在线升级**：在手机上建计划、开始/结束每一组、看实时心率/进度/时间轴；训练结束自动落盘，历史里看曲线与每组明细。手环只负责官方「心率广播」，不再依赖手环快应用。

> 为什么不是手环主控？小米手环 9 的快应用没有可用的连续心率接口：`@service.health.get_hr()` 只能按需测量，`subscribe` 类接口实测全部失败。官方的连续心率只能由手机读取手环「心率广播」拿到。继续在快应用里做只会得到间歇采样和重启风险，所以 v1.4 把控制与记录放到手机端。

## 当前功能

- **计划**：新建/编辑/删除；动作、组数、每组次数/重量、默认组间休息。
- **按计划训练**：开始本组 → 结束本组 → 自动组间休息 → 跳过休息 → 下一组；支持跳过本组、换动作、暂停、结束。
- **计时口径**：总时长（不含暂停）、训练时长（纯做组）、休息总时长、每组时长/组前休息、每动作 wall/active。
- **心率**：手机 BLE 读取手环官方心率广播（标准服务 `180D / 2A37`），按组统计平均/最高；无手环可用「演示模式」。
- **训练页**：ECG 示意波形、当前动作/组进度、本组与休息计时、整场时间轴（做组/休息/未进行 + NOW）。
- **历史/详情**：总时长/训练时长/休息、心率曲线、区间分布、动作汇总、每组明细、CSV 导出。
- **在线升级**：设置里检查新版本 → 下载 → 校验 SHA-256/签名 → 调起系统安装器；支持自动检查、仅 Wi-Fi、自定义更新源。
- **兼容**：旧版本训练记录做了空字段兼容，不会因缺新字段崩溃。

> ECG 是按当前 BPM 合成的示意波形（每拍一个 P-QRS-T），不是医疗级原始心电；手环心率广播只提供 BPM。

## 界面预览

以下为 v1.5.0 本机 Pixel_4 模拟器实机截图（演示模式，无手环硬件）：

| 训练首页 | 训练进行页 |
| --- | --- |
| ![训练首页](docs/mockups/final-home.png) | ![训练进行页](docs/mockups/final-train.png) |

| 计划编辑器 | 训练详情 |
| --- | --- |
| ![计划编辑器](docs/mockups/app-editor.png) | ![训练详情](docs/mockups/app-detail2.png) |

| 历史 | 设置 |
| --- | --- |
| ![历史](docs/mockups/app-history2.png) | ![设置](docs/mockups/app-settings2.png) |

| 发现新版本 | 在线升级设置 |
| --- | --- |
| ![发现新版本](docs/mockups/app-update-avail3.png) | ![在线升级设置](docs/mockups/app-settings-update2.png) |

## 快速开始

### 1. 安装手机端

```powershell
cd phone-app
.\gradlew.bat :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk（v1.5.0）
```

安装前请确认手机已安装并登录「小米运动健康」，手环已与它配对连接。
覆盖安装即可；若提示签名冲突，先卸载旧版（会清掉旧记录；新版数据格式已兼容）。

> **v1.4.0 没有更新器**：必须手动安装一次 v1.5.0；之后才能用应用内在线升级。
> 在线升级需要允许「律动」安装未知应用；系统安装器会再确认一次，这是 Android 侧载限制。

### 2. 打开手环心率广播

手环「设置 → 心率广播」打开（固件建议 ≥ 1.3.206）。手机保持蓝牙开启。

### 3. 连接并训练

1. 手机打开「律动」→ 设置 → 扫描 → 连接手环心率广播。
2. 「计划」里编辑默认训练，或新建一套。
3. 回「训练」→ 开始训练 → 开始本组/结束本组；休息自动开始，可跳过。
4. 结束训练 → 「历史」看详情，或导出 CSV。

没有手环也能体验：设置里打开「演示模式」，全部界面与图表可用。

## 在线升级

v1.5.0 起：

1. 设置 → 「软件更新」→ 检查更新。
2. 发现新版本后查看更新内容，点「下载并安装」。
3. App 下载 APK，校验 SHA-256、包名、versionCode、签名证书。
4. 校验通过后调起系统安装器，用户确认安装；训练计划与历史保留。
5. 首次需要允许「安装未知应用」；之后系统会记住。

默认更新源是 GitHub Releases 的 `latest/download/update.json`。国内网络不稳定时，可在设置 → 更新源里改成 OSS/Gitee/自建静态站的 HTTPS 清单地址。

关闭「仅 Wi-Fi 下载」后可用移动网络下载；训练进行中不会弹更新，也不允许安装。

发布新版本见 [docs/release.md](docs/release.md)。

> 首次上线前需要在 GitHub 创建一个 Release，并上传 `dist/lvdong-1.5.0.apk`（资产名必须一致）和
> `dist/update.json`；否则默认更新源会 404。可以用 `tools/publish-update.ps1` 自动完成。

## 数据口径

- `总时长` = 结束 − 开始 − 暂停总时长（含休息）。
- `训练时长` = 所有组时长之和（不含休息）。
- `休息总时长` = 所有组间休息之和。
- 每组 `组时长 = 结束 − 开始`；`组前休息 = 本组开始 − 上一组结束`。
- 每动作 `wall = 最后一组结束 − 第一组开始`（含组间休息）；`active = 该动作所有组时长之和`。
- 每组平均/最高心率取该组起止时间内的采样。

## 构建与测试

```powershell
# 手机端
cd phone-app
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

v1.5.0 已通过：单元测试（含更新清单校验）、`lintDebug`、`assembleDebug`、`assembleRelease`。

> 工程目录含中文「律动」时：AGP 需要 `android.overridePathCheck=true`（已写入 `gradle.properties`）；
> JUnit 在中文路径下可能 `ClassNotFoundException`，可用 ASCII 软链接跑测试：
> `cmd /c mklink /J C:\lvdong "<项目目录>"`，然后
> `cd C:\lvdong\phone-app; .\gradlew.bat :app:testDebugUnitTest`。

## 仓库结构

```
phone-app/       Android 原生 Kotlin + Compose（v1.5 主程序）
  core/          模型、心率解析、区间、协议
  data/          会话引擎、计划/训练存储、CSV
  ble/           手环心率广播读取
  update/        在线升级：清单、下载、校验、PackageInstaller
  ui/            简约白 Compose UI、ECG/时间轴/心率图、更新卡片
watch-app/       手环端 Vela 快应用（v1.1–v1.3，保留但 v1.5 不再必需）
watch-probe/     手环心率探针（诊断用）
docs/            架构、协议、安装、排障、可行性、构建信息、发布、UI 视觉稿
tools/           签名、SDK 获取、构建与发布脚本
```

手环 rpk 仍保留在仓库里，可继续安装使用；但 v1.5 的手机端不依赖它。连续心率由手机读取手环心率广播获得。

## 已验证 / 待真机

已在 Pixel_4 模拟器（Android 17，演示模式）验证：

- 计划编辑/保存、按计划开始、开始/结束组、组间休息、跳过休息、结束训练。
- 训练页 ECG/进度/时间轴/计时，历史列表、详情曲线/区间/动作汇总/每组明细。
- **在线升级完整链路**：v1.5.0 → 检查到 v1.5.1 → 下载 → 哈希/签名校验 → 系统安装器 → 升级成功 → 计划/历史保留。
- 安装未知应用授权引导、仅 Wi-Fi 下载拦截、失败重试。
- `testDebugUnitTest`、`lintDebug`、`assembleDebug` 全部通过。

仍需在你的真机 + 手环上验证：

- 手环心率广播与小米运动健康主连接并发、长时间（20 分钟以上）稳定性。
- 锁屏/放口袋时前台服务与 BLE 不断连。
- 真实训练的计时/休息与秒表误差。

## 已知边界

- 在线升级必须经过系统安装器确认，**不能静默安装**；这是 Android 侧载限制。
- 默认 GitHub Releases 在国内可能不稳定；设置里可换 HTTPS 自定义源。
- 换签名 keystore 后旧版本无法在线升级，必须卸载重装。
- 手环端连续心率不可得；**手机不在身边就没有连续心率**（手环本机只能按需 `get_hr()`，LED 间歇闪）。
- ECG 是按 BPM 合成的示意波形，不是原始心电。
- 每个动作的休息覆盖尚未在编辑器展开，目前继承计划默认休息。
- CSV 目前是基础字段；计划名/休息/组目标等扩展列在后续版本补。
- 手环快应用不再参与 v1.5 的控制与记录；仓库里的 rpk 仅作为旧版本保留。

## 文档

- [架构](docs/architecture.md)
- [通信协议](docs/protocol.md)
- [安装与签名](docs/install.md)
- [发布与在线升级](docs/release.md)
- [排障](docs/troubleshooting.md)
- [可行性调研（含手环心率结论）](docs/feasibility.md)
- [构建信息与哈希](docs/build-info.md)
- [简约白 UI 视觉稿](docs/mockups/00-light-board-v2.png)

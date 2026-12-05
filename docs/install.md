# 安装与签名

interconnect 的硬性前提：**手机 App 与手环 rpk 同包名 + 同签名**。本工程统一为：

| 项 | 值 |
|---|---|
| 包名 / applicationId | `com.lvdong.fit` |
| 手机签名 | `phone-app/keystore/lvdong.jks`（alias `lvdong`，口令见 `keystore.properties`） |
| 手环签名 | `watch-app/sign/debug|release/private.pem` + `certificate.pem`（由同一 jks 导出） |

> 重新生成或更换证书后，**必须同时**重装 APK 和 rpk（先卸载旧 rpk），否则会报「签名不正确」。

## 0. 前置条件

- 小米手环9 标准版，固件 ≥ **1.3.206**（手环「设置」里应出现「心率广播」）。
- 手机安装并登录「小米运动健康」，手环已与它配对且显示已连接。
- 手机 Android 8.0+（推荐 12+），允许安装未知来源 APK。
- 开发机构建：JDK 17+（本机 21）、Android SDK 35、Node 18+。

## 1. 生成签名（已生成，可跳过）

```powershell
pwsh tools/gen-signing.ps1 -StorePassword lvdong123
```

脚本会：
1. `keytool -genkeypair` 生成 `lvdong.jks`；
2. 转 `p12`，再用 `openssl pkcs12` 导出 pem；
3. 拆分私钥/证书到 `watch-app/sign/debug` 与 `sign/release`。

校验两边证书一致：

```powershell
keytool -list -v -keystore phone-app/keystore/lvdong.jks -storepass lvdong123 | Select-String SHA256
"C:\Program Files\Git\usr\bin\openssl.exe" x509 -in watch-app/sign/debug/certificate.pem -fingerprint -sha256 -noout
```

两条 SHA256 必须一致。

## 2. 构建

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/build-all.ps1
# 或者分别执行：
cd phone-app;  .\gradlew.bat :app:assembleDebug
cd watch-app;  npm install; npx aiot release
```

`aiot release` 的产物名是 `com.lvdong.fit.release.1.0.0.rpk`；`build-all.ps1` 会统一复制为：

- `dist/lvdong-phone.apk`
- `dist/com.lvdong.fit.rpk`

> 工程目录含中文时，AGP 需要 `android.overridePathCheck=true`（已配置）；JUnit 单元测试在中文路径下会
> `ClassNotFoundException`，请用 ASCII junction 跑测试（见 README「构建与测试说明」）。

## 3. 安装手机 App

```powershell
adb install -r phone-app/app/build/outputs/apk/debug/app-debug.apk
```

首次打开授予：蓝牙（附近设备）、通知。Android 12 以下还需定位权限（BLE 扫描的系统要求）。

建议把「律动」加入电池优化白名单/允许自启动，避免训练中前台服务被杀。

## 4. 安装手环 rpk

前提：手机端 APK 已安装（同包名同签名），小米运动健康已登录且手环已连接。

**方式 A：官方 Debug（能用就用）**

1. 小米运动健康 → 我的 → 关于。
2. **连点这一页的 App Logo / 版本号 7~10 次**（不是点「关于」这两个字），直到出现「已进入开发者模式」的提示；返回「关于」页，底部会出现 **Debug** 入口。
3. Debug → 第三方应用 → 输入包名 `com.lvdong.fit` → `Install third app` → 选择本地 `dist/com.lvdong.fit.rpk`。
4. 成功后有 Toast，手环应用列表出现「律动」。

> 小米运动健康较新版本（约 3.16 起）在部分机型/渠道包上移除或隐藏了这个入口。
> 如果连点 7~10 次毫无反应，或 Debug 里没有「第三方应用」，不要刷机、不要换账号，
> 直接走方式 B/C——这只是官方把入口藏了，不是 rpk 有问题。

**方式 B：AstroBox（推荐替代，免 root）**

1. 在电脑或另一台安卓设备安装 [AstroBox](https://astrobox.usea.quest/)，手机保持小米运动健康与手环连接。
2. 设备页选择小米手环9 → 连接。若提示需要 AuthKey：小米运动健康 → 我的 → 关于 →
   连点 Logo 触发「迁移日志」，按 AstroBox 指引上传日志提取；也可用手机端「表盘自定义工具」读取。
3. 设备页 → 安装 → 选择本地文件 `dist/com.lvdong.fit.rpk`（支持本地 .rpk 离线安装）。
4. 装完在手环应用列表打开「律动」。

> 必须安装我们这份**已签名**的 rpk。不要用会二次签名/重打包的“二改版”，否则
> interconnect 会报「签名不正确」，手环与手机就通不了。

**电脑版 vs 手机版 AstroBox 怎么选**

| | 手机版 AstroBox | 电脑版 AstroBox |
| --- | --- | --- |
| 蓝牙宿主 | 手机自己的蓝牙 | 电脑的蓝牙适配器（需支持 BLE） |
| 手环绑定 | 与小米运动健康同一台手机，装完重开即可 | 手环要「连接新手机」绑到电脑，**装完必须再绑回手机** |
| 文件操作 | 手机文件选择器，选 `dist/com.lvdong.fit.rpk` | 拖拽更方便，适合反复装 |
| 系统要求 | Android 10+（建议 15+） | Windows 10 20H2+ / macOS 14+ / Linux |
| 适合场景 | **推荐**：装完立刻联调 | 手机版闪退、或手边只有电脑 |

> 关键：AstroBox 只负责「把 rpk 推到手环」，**它不维持手机 App 与手环的通信**。
> 装完后必须让「小米运动健康」重新成为手环的连接方（手环 → 设置 → 我的设备 → 连接新手机 →
> 用手机上的小米运动健康连回），否则 `interconnect` 不通，手环会一直显示「未连接手机」。
> 电脑版装完尤其容易忘这一步。

**方式 C：米坛「表盘自定义工具」**

米坛社区「表盘自定义工具」→ 切换设备为小米手环9 → 快应用安装 → 选择 rpk → 蓝牙安装。
该工具需登录米坛账号；手环对快应用数量有上限（约 20 个），装不下时可用“表盘打包”方式绕过
（[米坛教程](https://www.bandbbs.cn/threads/17611/)）。

**方式 D：root + Wearable-Debug（进阶，不推荐）**

需要 root/Xposed 或 LSPatch，用模块给国际版小米运动健康补出安装入口；步骤与风险都更高，
仅在 A/B/C 全不可用时考虑。

装完后：手环应用列表出现「律动」即成功；若装完打不开，先按包名卸载再装，
或修改 `watch-app/src/manifest.json` 的 `versionCode` 重新打包。

## 5. 打开心率广播

手环：设置 → 心率广播 → 开启（部分固件在「设置 → 更多设置」）。

验证：手机用 nRF Connect 扫描，应能看到一个带 `180D` 服务的设备，订阅 `2A37` 后有心率数值。

## 6. 联调顺序

1. 手机打开「律动」→ 顶部应显示「手环通道正常」、设备名。
2. 点「扫描心率广播」→ 列表出现设备 → 点按连接 → 心率数字开始跳动。
3. 手环打开「律动」→ 首页应显示「手机已连接」。
4. 点「开始训练」→ 两端同时进入训练台；手机曲线开始绘制。
5. 手环上点「记录一组」→ 手机训练台出现「第 1 组」。
6. 「结束训练」→ 手环显示小结，手机历史里出现记录。

## 7. 验收清单

- [ ] 手环首页 3 秒内显示连接状态
- [ ] 手环心率与手机端一致（延迟 ≤ 2s）
- [ ] 手环北京时间准确，训练时长与手机一致（误差 ≤ 1s）
- [ ] 记录一组 ≤ 300ms 出现在手机
- [ ] 暂停期间时长不增长，心率采样暂停
- [ ] 断连后手环计时继续，重连后状态恢复
- [ ] 结束训练后历史/曲线/CSV 正常
- [ ] 息屏 10 分钟后心率仍持续采集（前台服务存活）

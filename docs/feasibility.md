# 可行性调研（2026-12）

## 结论

小米手环9 是 **Vela OS**，支持第三方 `.rpk` 快应用（JS + ux + 触控 UI），也能与 Android 三方 App 通过官方 `system.interconnect` 双向通信。因此「手环显示心率/动作/按钮/计时/北京时间 + 手机收集并出图」可以完整实现，但有两条硬约束：

1. **快应用没有心率 API**。官方 `@system.sensor` 只提供加速度、罗盘、气压；`@service.health`、`dataman`、`topic` 等可绕过但未公开，米坛实测（手环10）调用 `service.health.nativeInst` 可导致设备重启。→ 心率改为手机读官方「心率广播」再回推。
2. **interconnect 要求 rpk 与 APK 同包名 + 同签名**。→ 工程统一 `com.lvdong.fit`，rpk 用 APK keystore 导出的 pem 签名。

## 依据

| 事实 | 依据 |
|---|---|
| 手环9 支持快应用；安装路径：小米运动健康 → 关于 → Debug → 第三方应用 → Install third app | [Vela FAQ](https://iot.mi.com/vela/quickapp/zh/guide/other/faq.html)、[米坛安装教程](https://www.bandbbs.cn/threads/17611/) |
| 手环9 会限制快应用数量/内存，社区用「表盘打包」绕过；表盘自定义工具可蓝牙安装 rpk | [米坛：跨越内存限制安装快应用](https://www.bandbbs.cn/threads/17611/) |
| `system.interconnect` 用于手环 ↔ 手机 App 通信；包名与签名必须一致 | [官方 interconnect 文档](https://iot.mi.com/vela/quickapp/zh/features/network/interconnect.html) |
| 手机端 SDK：`Wearable.getNodeApi/getMessageApi/getServiceApi/getAuthApi`，消息为 `byte[]` | 官方《小米穿戴第三方 APP 能力开放接口文档 1.4》，随 interconnect demo 分发；[镜像](https://gdwpa.org/5b1cb70347b1386d/41a287210af43afb.html) |
| 社区已有手环9 快应用 + 手机 App 的 interconnect 实例（课程表同步器、腕上浏览器连接器等） | [小爱课程表](https://www.bandbbs.cn/threads/12396/)、[腕上浏览器](https://www.bandbbs.cn/resources/8176/)、[喵喵电子书](https://www.bandbbs.cn/threads/22122/) |
| 手环9 固件 1.3.206 新增「心率广播」，把实时心率开放给其他兼容设备/应用 | [IT之家/新浪转载](https://finance.sina.cn/tech/2025-06-29/detail-infctefr1113838.d.html)、[HypeRate 手环支持说明](https://github.com/alipymanbu/Android/blob/master/%e5%ae%98%e7%bd%91%e7%89%88APP%e4%b8%8b%e8%bd%bd/hyperate/%e5%b0%8f%e7%b1%b3%e6%89%8b%e7%8e%af%e6%94%af%e6%8c%81%e6%83%85%e5%86%b5%e4%b8%8e%e5%bc%80%e5%90%af%e6%ad%a5%e9%aa%a4.md) |
| 社区实测：`@system.sensor` 无计步/心率；`service.health` 未公开且调用可致重启 | [米坛：关于快应用读取心率/步数数据的问题反馈](https://www.bandbbs.cn/threads/27530/) |
| 心率广播是标准 GATT：服务 `180D`，特征 `2A37` | [Gadgetbridge 支持列表](https://gadgetbridge.org/blog/release-0_83_0/)、[心率监测开源项目](https://github.com/XiaochangXu/HeartRateMonitor) |
| 快应用可保持屏幕常亮 `brightness.setKeepScreenOn` | [Vela brightness 文档](https://iot.mi.com/vela/quickapp/zh/features/system/brightness.html) |
| 后台运行仅支持 audio/request/geolocation，且 9 系不支持 fetch/request | [Vela 后台运行](https://iot.mi.com/vela/quickapp/zh/guide/framework/other/background-running.html)、[VoidTerminal-Vela](https://gitea.com/sisheng-mirror-4/VoidTerminal-Vela) |

## 备选路径（未采用）

- **Gadgetbridge 协议直连**：Gadgetbridge 0.82 起实验支持手环9，可拿心率/运动数据；但需要用户装 Gadgetbridge 并通过其 Intent API 桥接，链路更绕，且不能解决"手环上自定义界面"。
- **手环端直接读心率**：`@service.health` 未公开、有重启风险，不采用。
- **换硬件（Wear OS / Zepp OS）**：可实现完整的表端 App，但需要另购设备，且小米手环9 的社区生态更成熟、成本最低。

## 待真机确认项

1. interconnect 在**手环9 标准版**上的稳定性（社区案例多在 9 Pro/10，但 9 也有课程表等实例）。
2. 心率广播与小米运动健康主连接**能否并发**（同一手机两条 BLE 链路）。若不能，需改为「训练时断开小米运动健康」或采用手环端未公开心率接口。
3. 手环端息屏/后台对快应用的影响，以及 `setKeepScreenOn` 在 9 上的实际表现。
4. 小米运动健康 Debug 模式安装 rpk 的可用版本范围。

## 真机实测结论（2026-12-06，Band 9 标准版）

- **`@system.health`：NULL**（模块不存在，`require` 返回 null，不抛异常）。
- **`@service.health`：可用**。`require('@service.health')` 成功；无 `init()` 方法；直接 `get_hr()` 在 1Hz 下稳定返回心率（实测 60 次调用、0 错误、静息 70 BPM）。
- `@system.sensor.subscribeHeartRate`：模块存在、可订阅，但本次未拿到有效数据；不作为主路径。
- 结论：手环端用 `@service.health.get_hr()` 做本机心率，**不需要「心率广播」**，也不需要 `init`/`subscribe`/`nativeInst`。仍需 try/catch 与 0 值回退。

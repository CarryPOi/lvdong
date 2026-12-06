# 架构

## 数据流

```
┌──────────────────────────── 小米手环9（Vela 快应用） ────────────────────────────┐
│  index.ux（单页状态机：home / train / actions / summary）                        │
│   · 北京时间、训练时长：由手机下发的 ts 校准，本地 setInterval 每 200ms 平滑刷新   │
│   · 心率：手机下发（本机不读心率）                                                │
│   · 触控：记录/撤销/换动作/暂停/结束 → 事件帧                                     │
│  bridge.js：@system.interconnect 收发 JSON，失败重发带 cid                        │
└───────────────────────────────────┬──────────────────────────────────────────────┘
                                    │ interconnect（BLE，经小米运动健康）
┌───────────────────────────────────▼──────────────────────────────────────────────┐
│  小米运动健康（系统/官方 App，持有手环主连接）                                      │
└───────────────────────────────────┬──────────────────────────────────────────────┘
                                    │ 小米穿戴第三方 APP 能力开放 SDK（AAR）
┌───────────────────────────────────▼──────────────────────────────────────────────┐
│  手机 App（Kotlin + Compose）                                                     │
│   WearableBridge   NodeApi / ServiceApi / AuthApi / MessageApi                   │
│   HeartRateClient  BLE central 读 0x180D/0x2A37（手环「心率广播」）                │
│   Engine           单例状态机：会话、组次、区间、1Hz 下发 state、落盘               │
│   TrainingService  前台服务（connectedDevice），息屏不断采                        │
│   SessionStore     一次训练一个 JSON（原子写）                                     │
│   CsvExporter      组记录 + 心率采样 → 单文件 CSV                                 │
└──────────────────────────────────────────────────────────────────────────────────┘
```

## 手环端状态机

`home → train ⇄ actions`，`train → summary → home`。

- `home`：连接状态、开始训练（未连接手机时提示）。
- `train`：心率、区间、动作、已完成组数、时长、组间休息；常亮（`brightness.setKeepScreenOn`）。
- `actions`：动作列表（手机下发，兜底内置 9 个动作）。
- `summary`：时长/平均/最高/组数，返回首页。

计时策略：手环每秒自走，收到手机 `state` 帧时以手机 `elapsedMs` 为准校正；断连时计时不中断，事件入队（最多 40 条，落 `storage`），重连后按 `cid` 补发，手机端去重。

## 手机端分层

| 包 | 职责 |
|---|---|
| `core` | 数据模型、协议编解码、心率字节解析、区间计算（无 Android 依赖，可单测） |
| `ble` | 扫描、连接、订阅心率通知、断线指数退避重连 |
| `wear` | 官方 SDK 封装，节点发现、消息收发、拉起手环页 |
| `data` | Engine 状态机、持久化、CSV、设置 |
| `service` | 前台服务与常驻通知 |
| `ui` | Compose 页面、自绘图表 |

## 线程模型

- BLE 回调与 SDK 回调统一 post 到主线程；Engine 用 `MutableStateFlow` 暴露状态。
- 会话可变数据由 `synchronized(lock)` 保护；落盘在 `Dispatchers.IO`。
- 1Hz 心跳既刷新 UI（时长/休息倒计时），也向手环下发全量 `state` 快照；丢帧不会累积误差。

## 存储

`filesDir/sessions/<sessionId>.json`，每个文件包含：
`id / startedAtMs / endedAtMs / elapsedMs / maxHr / exerciseOrder / sets[] / hr[]`。
写入先写 `.tmp` 再 rename，避免半截文件。

设置存 `SharedPreferences`：最大心率、组间休息、动作库、上次心率设备地址、在线更新选项。

## 关键设计取舍

1. **全量快照而非增量事件**：手环 UI 只需渲染最新状态，重连/丢包自愈。
2. **手机是会话唯一事实源**：手环只做展示与输入，避免两端状态冲突。
3. **心率只用官方广播**：不碰 `@service.health`/`dataman` 等未公开接口（米坛有调用导致手环重启的案例）。
4. **单页快应用**：Vela 各页面是独立 VM，跨页共享状态脆弱；单页 + `if` 切换最稳。

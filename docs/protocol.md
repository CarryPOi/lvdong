# 通信协议 v1

传输：Vela 快应用 `@system.interconnect` ↔ 小米穿戴 SDK `MessageApi`（`byte[]`，UTF-8 JSON）。
手机 → 手环、手环 → 手机 都直接传 JSON 对象序列化后的字节/字符串。

## 通用字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `v` | int | 协议版本，当前 `1` |
| `t` | string | 帧类型 |
| `ts` | long | 发送方 epoch 毫秒（手机时间用于校准手环时钟） |
| `seq` | int | 发送序号（调试用） |
| `cid` | string | 客户端唯一 id，仅上行事件；重发时不变，手机据此去重 |

## 手环 → 手机

| `t` | 附加字段 | 说明 |
|---|---|---|
| `hello` | `app`, `ver` | 打开快应用即发，手机回 `exercises` + `state` |
| `start` | `exId` | 开始训练 |
| `record` | `exId` | 记录一组 |
| `undo` | — | 撤销上一组 |
| `pick` | `exId` | 切换动作 |
| `pause` / `resume` | — | 暂停 / 继续 |
| `end` | — | 结束并请求小结 |

示例：

```json
{"v":1,"t":"record","cid":"1765000000000-12","seq":12,"ts":1765000000000,"exId":"squat"}
```

## 手机 → 手环

### state（1Hz 全量快照）

```json
{
  "v": 1, "t": "state", "ts": 1765000001234,
  "hr": 128, "zoneName": "燃脂", "zoneColor": "#22c55e",
  "exerciseId": "squat", "exerciseName": "深蹲",
  "setIndex": 2, "totalSets": 2,
  "paused": false, "elapsedMs": 65000, "restLeftMs": 12000,
  "connected": true,
  "exercises": [{"id":"squat","name":"深蹲"}]
}
```

### exercises（动作库）

```json
{"v":1,"t":"exercises","ts":1765000001234,"list":[{"id":"squat","name":"深蹲"}]}
```

### summary（训练小结）

```json
{"v":1,"t":"summary","ts":1765000001234,"durationMs":1800000,"avgHr":126,"maxHr":171,"sets":12,"exerciseCount":3}
```

### ack（事件确认）

```json
{"v":1,"t":"ack","ts":1765000001234,"cid":"1765000000000-12","ok":true,"msg":""}
```

## 约定

- 手环只信任 `state` 中的 `elapsedMs` / `restLeftMs` / `hr`，其余字段用于展示。
- 手环时钟 = `本地 Date.now() + (state.ts - 收到 state 的本地时刻)`，保证显示北京时间。
- 未知帧静默忽略；`v` 不匹配只打日志，不中断会话。
- 单帧建议 ≤ 4KB；心率 1Hz、动作库 ≤ 50 项时远低于该值。

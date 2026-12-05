/**
 * 手环本机心率：Band 9 实测可用的是 @service.health.get_hr()（未公开接口）。
 * 只调 get_hr，不调 init/subscribe/nativeInst，避免触发不稳定路径。
 */
let health = null
let status = 'null'

try {
  health = require('@service.health')
  status = health ? 'ok' : 'null'
} catch (e) {
  status = 'err'
}

const recent = []

export function readHr() {
  if (!health) return 0
  try {
    let v = 0
    if (typeof health.get_hr === 'function') {
      v = health.get_hr()
    } else if (typeof health.getHr === 'function') {
      v = health.getHr()
    }
    const n = Number(v)
    if (!isFinite(n) || n <= 0) return 0
    recent.push(n)
    while (recent.length > 5) recent.shift()
    const sorted = recent.slice().sort(function (a, b) { return a - b })
    return Math.round(sorted[Math.floor(sorted.length / 2)])
  } catch (e) {
    return 0
  }
}

export function hrStatus() {
  return status
}

const ZONES = [
  { name: '热身', color: '#38bdf8', min: 0.0, max: 0.6 },
  { name: '燃脂', color: '#22c55e', min: 0.6, max: 0.7 },
  { name: '有氧', color: '#facc15', min: 0.7, max: 0.8 },
  { name: '无氧', color: '#f97316', min: 0.8, max: 0.9 },
  { name: '极限', color: '#ef4444', min: 0.9, max: 9.9 }
]

export function zoneOf(bpm, maxHr) {
  if (!bpm || bpm <= 0) return { name: '待机', color: '#475569' }
  const m = maxHr && maxHr > 0 ? maxHr : 190
  const pct = bpm / m
  for (let i = 0; i < ZONES.length; i++) {
    if (pct < ZONES[i].max) return ZONES[i]
  }
  return ZONES[ZONES.length - 1]
}

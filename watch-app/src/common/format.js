/**
 * 时间与数值格式化工具。所有时间按北京时间（UTC+8，无夏令时）显示。
 */

const BEIJING_OFFSET_MS = 8 * 60 * 60 * 1000

export function pad2(n) {
  return n < 10 ? '0' + n : '' + n
}

/** 毫秒 -> HH:mm:ss */
export function formatDuration(ms) {
  if (!ms || ms < 0) ms = 0
  const totalSec = Math.floor(ms / 1000)
  const h = Math.floor(totalSec / 3600)
  const m = Math.floor((totalSec % 3600) / 60)
  const s = totalSec % 60
  return pad2(h) + ':' + pad2(m) + ':' + pad2(s)
}

/** 毫秒 -> mm:ss（组间休息） */
export function formatRest(ms) {
  if (!ms || ms < 0) ms = 0
  const totalSec = Math.ceil(ms / 1000)
  const m = Math.floor(totalSec / 60)
  const s = totalSec % 60
  return pad2(m) + ':' + pad2(s)
}

/** epoch 毫秒 -> 北京时间 HH:mm:ss */
export function beijingClock(epochMs) {
  const d = new Date(epochMs + BEIJING_OFFSET_MS)
  return pad2(d.getUTCHours()) + ':' + pad2(d.getUTCMinutes()) + ':' + pad2(d.getUTCSeconds())
}

export default { pad2, formatDuration, formatRest, beijingClock }

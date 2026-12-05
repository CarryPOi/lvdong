/**
 * 手环 -> 手机 的通道封装。
 *
 * 手环侧没有蓝牙 GATT，也没有网络；与手机 App 的通信只能走
 * @system.interconnect（经小米运动健康已有的 BLE 链路）。
 * 协议为 JSON：手环 connect.send({data: 对象})，手机端按 UTF-8 解析；
 * 手机 sendMessage(byte[]) 到手环后 onmessage 的 data.data 是字符串。
 *
 * 每帧带客户端唯一 id（cid），失败重发时 cid 不变，手机端据此去重。
 */
import interconnect from '@system.interconnect'

const VERSION = 1

function safeParse(raw) {
  if (raw == null) return null
  if (typeof raw === 'object') return raw
  if (typeof raw !== 'string') return null
  let text = raw.trim()
  if (!text) return null
  // 部分 SDK 会把 JSON 再包一层字符串
  if (text.charAt(0) === '"' && text.charAt(text.length - 1) === '"') {
    try {
      text = JSON.parse(text)
    } catch (e) {
      // ignore
    }
  }
  try {
    return JSON.parse(text)
  } catch (e) {
    console.log('[bridge] 无法解析消息: ' + text)
    return null
  }
}

export function createBridge(handlers) {
  const connect = interconnect.instance()
  const h = handlers || {}

  let seq = 0
  let opened = false

  function emit(name, arg) {
    const fn = h[name]
    if (typeof fn === 'function') {
      try {
        fn(arg)
      } catch (e) {
        console.log('[bridge] handler error ' + name + ': ' + e)
      }
    }
  }

  connect.onopen = function () {
    opened = true
    emit('open')
  }
  connect.onclose = function (data) {
    opened = false
    emit('close', data)
  }
  connect.onerror = function (data) {
    opened = false
    emit('error', data)
  }
  connect.onmessage = function (data) {
    const msg = safeParse(data && data.data)
    if (msg) emit('message', msg)
  }

  function ready(callback) {
    connect.getReadyState({
      success: function (data) {
        const ok = data && data.status === 1
        opened = ok
        if (typeof callback === 'function') callback(ok)
      },
      fail: function () {
        opened = false
        if (typeof callback === 'function') callback(false)
      }
    })
  }

  function rawSend(frame, onResult) {
    connect.send({
      data: frame,
      success: function () {
        opened = true
        if (typeof onResult === 'function') onResult(true, frame)
      },
      fail: function (data, code) {
        opened = false
        if (typeof onResult === 'function') onResult(false, frame)
        emit('sendfail', { frame: frame, data: data, code: code })
      }
    })
  }

  function build(type, payload) {
    const frame = {
      v: VERSION,
      t: type,
      seq: ++seq,
      cid: Date.now() + '-' + seq,
      ts: Date.now()
    }
    if (payload) {
      for (const k in payload) {
        if (Object.prototype.hasOwnProperty.call(payload, k)) frame[k] = payload[k]
      }
    }
    return frame
  }

  function send(type, payload, onResult) {
    const frame = build(type, payload)
    rawSend(frame, onResult)
    return frame
  }

  return {
    send: send,
    resend: rawSend,
    ready: ready,
    isOpened: function () {
      return opened
    }
  }
}

export default createBridge

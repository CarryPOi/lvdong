import storage from '@system.storage'

function parse(text) {
  try {
    return JSON.parse(text)
  } catch (e) {
    return null
  }
}

export function load(key, callback) {
  try {
    storage.get({
      key: key,
      success: function (data) {
        callback(parse(data && data.data))
      },
      fail: function () {
        callback(null)
      }
    })
  } catch (e) {
    callback(null)
  }
}

export function save(key, value, callback) {
  try {
    storage.set({
      key: key,
      value: JSON.stringify(value),
      success: function () {
        if (callback) callback(true)
      },
      fail: function () {
        if (callback) callback(false)
      }
    })
  } catch (e) {
    if (callback) callback(false)
  }
}

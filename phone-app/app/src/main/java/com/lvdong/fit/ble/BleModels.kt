package com.lvdong.fit.ble

/** BLE 扫描到的心率设备。 */
data class BleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val hasHeartRateService: Boolean
)

sealed class BleState {
    data object Idle : BleState()
    data object Scanning : BleState()
    data class Connecting(val address: String) : BleState()
    data object Connected : BleState()
    data class Failed(val message: String) : BleState()
}

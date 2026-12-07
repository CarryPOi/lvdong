package com.lvdong.fit.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.lvdong.fit.core.HrParser
import java.util.UUID

/**
 * 标准 BLE 心率采集客户端。
 *
 * 数据源是设备的「心率广播」：设备作为外设广播 GATT 服务 0x180D，
 * 特征 0x2A37 以 notify 推送心率。手机作为 central 连接并订阅。
 * 不绑定品牌：任何广播标准心率服务的设备都可连接（当前实测小米手环 9）。
 *
 * 若扫描不到心率服务，说明设备没有开启「心率广播」或使用了私有协议。
 */
class HeartRateClient(
    private val context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onDevices(devices: List<BleDevice>)
        fun onState(state: BleState)
        fun onHeartRate(bpm: Int, rrMs: Int?, contact: Boolean?)
    }

    companion object {
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val SCAN_TIMEOUT_MS = 12_000L
        private const val RECONNECT_DELAY_MS = 3_000L
        private const val MAX_RECONNECT = 5
    }

    private val main = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? by lazy {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    private var scannerCallback: ScanCallback? = null
    private var scanning = false
    private var broadScanTried = false
    private val found = LinkedHashMap<String, BleDevice>()
    private var gatt: BluetoothGatt? = null
    private var currentAddress: String? = null
    private var manualClose = false
    private var reconnectAttempts = 0

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                reconnectAttempts = 0
                main.post { listener.onState(BleState.Connecting(g.device.address)) }
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                closeGattQuietly()
                if (manualClose) {
                    main.post { listener.onState(BleState.Idle) }
                    return
                }
                if (reconnectAttempts < MAX_RECONNECT && currentAddress != null) {
                    reconnectAttempts++
                    main.post {
                        listener.onState(BleState.Failed("心率连接断开，正在重连(${reconnectAttempts}/$MAX_RECONNECT)"))
                    }
                    val addr = currentAddress
                    main.postDelayed({ if (!manualClose && addr != null) connect(addr) }, RECONNECT_DELAY_MS)
                } else {
                    main.post { listener.onState(BleState.Failed("心率连接断开，请重新连接")) }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                main.post { listener.onState(BleState.Failed("发现服务失败：$status")) }
                return
            }
            val service = g.getService(HR_SERVICE)
            val ch = service?.getCharacteristic(HR_MEASUREMENT)
            if (ch == null) {
                main.post {
                    listener.onState(BleState.Failed("未找到心率服务：请在设备设置中开启心率广播"))
                }
                return
            }
            enableNotifications(g, ch)
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid == CCCD) {
                main.post {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        listener.onState(BleState.Connected)
                    } else {
                        listener.onState(BleState.Failed("订阅心率通知失败：$status"))
                    }
                }
            }
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristic(characteristic, value)
        }

        // Android 12 及以下走这个回调
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            handleCharacteristic(characteristic, characteristic.value ?: return)
        }
    }

    private fun handleCharacteristic(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        if (characteristic.uuid != HR_MEASUREMENT) return
        val reading = HrParser.parse(value) ?: return
        main.post { listener.onHeartRate(reading.bpm, reading.rrMs, reading.contactDetected) }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
        if (!g.setCharacteristicNotification(ch, true)) {
            main.post { listener.onState(BleState.Failed("开启心率通知失败")) }
            return
        }
        val desc = ch.getDescriptor(CCCD)
        if (desc == null) {
            // 部分设备没有 CCCD，直接视为已连接
            main.post { listener.onState(BleState.Connected) }
            return
        }
        desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        g.writeDescriptor(desc)
    }

    fun hasScanPermission(): Boolean {
        val scan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val connect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            PackageManager.PERMISSION_GRANTED
        }
        return scan == PackageManager.PERMISSION_GRANTED && connect == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startScan(broad: Boolean = false) {
        if (!hasScanPermission()) {
            listener.onState(BleState.Failed("缺少蓝牙权限"))
            return
        }
        val a = adapter
        if (a == null || !a.isEnabled) {
            listener.onState(BleState.Failed("蓝牙未开启，请先打开手机蓝牙"))
            return
        }
        val sc = a.bluetoothLeScanner
        if (sc == null) {
            listener.onState(BleState.Failed("蓝牙低功耗扫描不可用"))
            return
        }
        stopScan()
        found.clear()
        listener.onDevices(emptyList())
        if (broad) broadScanTried = true

        val filters = if (broad) null else {
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE)).build())
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .build()

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { handleResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                main.post {
                    scanning = false
                    listener.onState(BleState.Failed("扫描失败 code=$errorCode"))
                }
            }
        }
        scannerCallback = cb
        scanning = true
        listener.onState(BleState.Scanning)
        sc.startScan(filters, settings, cb)

        main.postDelayed({
            if (!scanning) return@postDelayed
            stopScan()
            if (found.isEmpty() && !broad && !broadScanTried) {
                broadScanTried = true
                listener.onState(BleState.Failed("未发现心率广播设备，正在重试全量扫描…"))
                main.postDelayed({ if (!manualClose) startScan(broad = true) }, 800)
            } else if (found.isEmpty()) {
                listener.onState(
                    BleState.Failed("没找到心率广播设备：请开启设备的「心率广播」，小米手环需保持小米运动健康连接")
                )
            } else {
                listener.onState(BleState.Idle)
            }
        }, SCAN_TIMEOUT_MS)
    }

    @SuppressLint("MissingPermission")
    private fun handleResult(result: ScanResult) {
        val record = result.scanRecord
        val hasHr = record?.serviceUuids?.any { it.uuid == HR_SERVICE } == true ||
            result.scanRecord?.bytes?.let { containsHeartRateService(it) } == true
        val name = record?.deviceName ?: result.device?.name ?: ""
        if (!hasHr && name.isEmpty()) return
        val device = BleDevice(
            name = name,
            address = result.device.address,
            rssi = result.rssi,
            hasHeartRateService = hasHr
        )
        val prev = found[device.address]
        if (prev == null || prev.rssi < device.rssi) {
            found[device.address] = device
            main.post {
                listener.onDevices(
                    found.values.sortedWith(
                        compareByDescending<BleDevice> { it.hasHeartRateService }
                            .thenByDescending { it.rssi }
                    )
                )
            }
        }
    }

    private fun containsHeartRateService(data: ByteArray): Boolean {
        // 解析广播数据中的 16-bit Service UUID 列表（0x03/0x02）
        var i = 0
        while (i < data.size) {
            val len = data[i].toInt() and 0xFF
            if (len == 0 || i + len >= data.size) break
            val type = data[i + 1].toInt() and 0xFF
            if (type == 0x02 || type == 0x03) {
                var j = i + 2
                while (j + 1 < i + 1 + len && j + 1 < data.size) {
                    val uuid = (data[j].toInt() and 0xFF) or ((data[j + 1].toInt() and 0xFF) shl 8)
                    if (uuid == 0x180D) return true
                    j += 2
                }
            }
            i += len + 1
        }
        return false
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanning) return
        scanning = false
        val sc = adapter?.bluetoothLeScanner
        val cb = scannerCallback
        if (sc != null && cb != null) {
            try {
                sc.stopScan(cb)
            } catch (e: Exception) {
                // ignore
            }
        }
        scannerCallback = null
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        if (!hasScanPermission()) {
            listener.onState(BleState.Failed("缺少蓝牙权限"))
            return
        }
        stopScan()
        manualClose = false
        currentAddress = address
        closeGattQuietly()
        listener.onState(BleState.Connecting(address))
        val device = try {
            adapter?.getRemoteDevice(address)
        } catch (e: Exception) {
            null
        }
        if (device == null) {
            listener.onState(BleState.Failed("找不到该设备，请重新扫描"))
            return
        }
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        manualClose = true
        stopScan()
        closeGattQuietly()
        listener.onState(BleState.Idle)
    }

    @SuppressLint("MissingPermission")
    private fun closeGattQuietly() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (e: Exception) {
            // ignore
        }
        gatt = null
    }
}

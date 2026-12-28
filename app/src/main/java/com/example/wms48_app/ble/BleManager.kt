package com.example.wms48_app.ble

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
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.example.wms48_app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.UUID

enum class BleConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
}

data class BleDeviceInfo(
    val address: String,
    val name: String?,
    val rssi: Int,
)

data class BleError(
    @param:StringRes val resId: Int,
    val args: List<Any> = emptyList(),
)

/**
 * Shared singleton BLE manager usable from every screen.
 *
 * Call [initialize] once with a [Context] (e.g. in `MainActivity.onCreate`) before
 * invoking scanning, connection, read, or write operations.
 */
object BleManager {
    private const val MAX_UINT8 = 0xFF
    private const val MAX_UINT32 = 0xFFFF_FFFFL

    private val lock = Any()
    private var appContext: Context? = null
    private var bluetoothManager: BluetoothManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothGatt: BluetoothGatt? = null

    private val pendingOperations = ArrayDeque<() -> Boolean>()
    private var isOperationInProgress = false
    private var autoConnectFirst = false

    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<BleDeviceInfo>>(emptyList())
    val scannedDevices: StateFlow<List<BleDeviceInfo>> = _scannedDevices.asStateFlow()

    private val _connectedDevice = MutableStateFlow<BleDeviceInfo?>(null)
    val connectedDevice: StateFlow<BleDeviceInfo?> = _connectedDevice.asStateFlow()

    private val _servicesDiscovered = MutableStateFlow(false)
    val servicesDiscovered: StateFlow<Boolean> = _servicesDiscovered.asStateFlow()

    private val _characteristicValues = MutableStateFlow<Map<UUID, ByteArray>>(emptyMap())
    val characteristicValues: StateFlow<Map<UUID, ByteArray>> = _characteristicValues.asStateFlow()

    private val _lastResponse = MutableStateFlow<ByteArray?>(null)
    val lastResponse: StateFlow<ByteArray?> = _lastResponse.asStateFlow()

    private val _lastEvent = MutableStateFlow<ByteArray?>(null)
    val lastEvent: StateFlow<ByteArray?> = _lastEvent.asStateFlow()

    private val _lastSceneIndex = MutableStateFlow<Int?>(null)
    val lastSceneIndex: StateFlow<Int?> = _lastSceneIndex.asStateFlow()

    private val _lastUnixTime = MutableStateFlow<Long?>(null)
    val lastUnixTime: StateFlow<Long?> = _lastUnixTime.asStateFlow()

    private val _lastError = MutableStateFlow<BleError?>(null)
    val lastError: StateFlow<BleError?> = _lastError.asStateFlow()

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val manager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothManager = manager
        bluetoothAdapter = manager?.adapter
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasPermissions(context: Context): Boolean =
        requiredPermissions().all { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun hasPermission(permission: String): Boolean {
        val ctx = appContext ?: return false
        return ContextCompat.checkSelfPermission(ctx, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun hasConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    fun startScan(
        filterByServiceUuid: Boolean = true,
        autoConnectFirst: Boolean = false,
    ): Boolean {
        val adapter = bluetoothAdapter ?: run {
            _lastError.value = BleError(R.string.ble_error_adapter_unavailable)
            return false
        }
        if (!adapter.isEnabled) {
            _lastError.value = BleError(R.string.ble_error_bluetooth_disabled)
            return false
        }
        if (!hasScanPermission()) {
            _lastError.value = BleError(R.string.ble_error_scan_permission_missing)
            return false
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            _lastError.value = BleError(R.string.ble_error_scanner_unavailable)
            return false
        }

        _lastError.value = null
        _scannedDevices.value = emptyList()
        synchronized(lock) {
            this.autoConnectFirst = autoConnectFirst
        }

        val filters = if (filterByServiceUuid) {
            listOf(
                ScanFilter.Builder()
                    .setServiceUuid(ParcelUuid(BleProtocol.WMS_SERVICE))
                    .build(),
            )
        } else {
            emptyList()
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        return try {
            scanner.startScan(filters, settings, scanCallback)
            _isScanning.value = true
            true
        } catch (_: SecurityException) {
            synchronized(lock) {
                this.autoConnectFirst = false
            }
            _lastError.value = BleError(R.string.ble_error_scan_permission_denied)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        synchronized(lock) {
            autoConnectFirst = false
        }
        if (!_isScanning.value) return
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner != null && hasScanPermission()) {
            try {
                scanner.stopScan(scanCallback)
            } catch (_: SecurityException) {
                _lastError.value = BleError(R.string.ble_error_scan_permission_denied)
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String): Boolean {
        val ctx = appContext ?: run {
            _lastError.value = BleError(R.string.ble_error_not_initialized)
            return false
        }
        val adapter = bluetoothAdapter ?: run {
            _lastError.value = BleError(R.string.ble_error_adapter_unavailable)
            return false
        }
        if (!hasConnectPermission()) {
            _lastError.value = BleError(R.string.ble_error_connect_permission_missing)
            return false
        }

        return try {
            val device = adapter.getRemoteDevice(address)
            connectInternal(ctx, device)
        } catch (_: IllegalArgumentException) {
            _lastError.value = BleError(R.string.ble_error_invalid_address, listOf(address))
            false
        } catch (_: SecurityException) {
            _lastError.value = BleError(R.string.ble_error_connect_permission_denied)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice): Boolean {
        val ctx = appContext ?: run {
            _lastError.value = BleError(R.string.ble_error_not_initialized)
            return false
        }
        if (!hasConnectPermission()) {
            _lastError.value = BleError(R.string.ble_error_connect_permission_missing)
            return false
        }
        return try {
            connectInternal(ctx, device)
        } catch (_: SecurityException) {
            _lastError.value = BleError(R.string.ble_error_connect_permission_denied)
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectInternal(context: Context, device: BluetoothDevice): Boolean {
        stopScan()
        disconnect()
        _lastError.value = null
        _servicesDiscovered.value = false
        _connectionState.value = BleConnectionState.CONNECTING
        _connectedDevice.value = BleDeviceInfo(
            address = device.address,
            name = safeDeviceName(device),
            rssi = 0,
        )
        bluetoothGatt = device.connectGatt(
            context,
            false,
            gattCallback,
            BluetoothDevice.TRANSPORT_LE,
        )
        return bluetoothGatt != null
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        val gatt: BluetoothGatt?
        synchronized(lock) {
            pendingOperations.clear()
            isOperationInProgress = false
            gatt = bluetoothGatt
            bluetoothGatt = null
        }

        if (gatt != null && hasConnectPermission()) {
            try {
                _connectionState.value = BleConnectionState.DISCONNECTING
                gatt.disconnect()
                gatt.close()
            } catch (_: SecurityException) {
                _lastError.value = BleError(R.string.ble_error_connect_permission_denied)
            }
        }
        _servicesDiscovered.value = false
        _connectedDevice.value = null
        _connectionState.value = BleConnectionState.DISCONNECTED
    }

    fun clearError() {
        _lastError.value = null
    }

    // -------------------------------------------------------------------------
    // Generic write methods (bytes, byte, uint8, String, int16, int32, uint32, float, Number)
    // -------------------------------------------------------------------------


    fun writeBytes(
        characteristicUuid: UUID,
        value: ByteArray,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        val writeType = if (withResponse) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val payload = value.copyOf()
        return enqueueOperation {
            performWrite(serviceUuid, characteristicUuid, payload, writeType)
        }
    }

    fun writeByte(
        characteristicUuid: UUID,
        value: Byte,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean = writeBytes(characteristicUuid, byteArrayOf(value), serviceUuid, withResponse)

    /** Writes an unsigned 8-bit integer (`0..255`) as 1 byte. */
    fun writeUInt8(
        characteristicUuid: UUID,
        value: Int,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        if (value !in 0..MAX_UINT8) {
            _lastError.value = BleError(R.string.ble_error_uint8_out_of_range, listOf(value))
            return false
        }
        return writeByte(characteristicUuid, (value and MAX_UINT8).toByte(), serviceUuid, withResponse)
    }

    fun writeString(
        characteristicUuid: UUID,
        value: String,
        charset: Charset = Charsets.UTF_8,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean = writeBytes(characteristicUuid, value.toByteArray(charset), serviceUuid, withResponse)

    /** Writes a 16-bit signed integer (2 bytes). */
    fun writeInt16(
        characteristicUuid: UUID,
        value: Short,
        byteOrder: ByteOrder = ByteOrder.LITTLE_ENDIAN,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        val bytes = ByteBuffer.allocate(Short.SIZE_BYTES).order(byteOrder).putShort(value).array()
        return writeBytes(characteristicUuid, bytes, serviceUuid, withResponse)
    }

    /** Writes a 32-bit signed integer (4 bytes). */
    fun writeInt32(
        characteristicUuid: UUID,
        value: Int,
        byteOrder: ByteOrder = ByteOrder.LITTLE_ENDIAN,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        val bytes = ByteBuffer.allocate(Int.SIZE_BYTES).order(byteOrder).putInt(value).array()
        return writeBytes(characteristicUuid, bytes, serviceUuid, withResponse)
    }

    /** Writes a 32-bit unsigned integer (`0..0xFFFF_FFFF`) as 4 bytes. */
    fun writeUInt32(
        characteristicUuid: UUID,
        value: Long,
        byteOrder: ByteOrder = ByteOrder.LITTLE_ENDIAN,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        if (value !in 0L..MAX_UINT32) {
            _lastError.value = BleError(
                R.string.ble_error_uint32_out_of_range,
                listOf(MAX_UINT32, value),
            )
            return false
        }
        val bytes = ByteBuffer.allocate(Int.SIZE_BYTES)
            .order(byteOrder)
            .putInt(value.toInt())
            .array()
        return writeBytes(characteristicUuid, bytes, serviceUuid, withResponse)
    }

    /** Writes a 32-bit floating-point number (4 bytes). */
    fun writeFloat(
        characteristicUuid: UUID,
        value: Float,
        byteOrder: ByteOrder = ByteOrder.LITTLE_ENDIAN,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        val bytes = ByteBuffer.allocate(Float.SIZE_BYTES).order(byteOrder).putFloat(value).array()
        return writeBytes(characteristicUuid, bytes, serviceUuid, withResponse)
    }

    /**
     * Writes any standard numeric type ([Byte], [Short], [Int], [Long], [Float], [Double])
     * using its exact binary width and the given [byteOrder].
     */
    fun writeNumber(
        characteristicUuid: UUID,
        value: Number,
        byteOrder: ByteOrder = ByteOrder.LITTLE_ENDIAN,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
        withResponse: Boolean = true,
    ): Boolean {
        val bytes = when (value) {
            is Byte -> byteArrayOf(value)
            is Short -> ByteBuffer.allocate(Short.SIZE_BYTES).order(byteOrder).putShort(value).array()
            is Int -> ByteBuffer.allocate(Int.SIZE_BYTES).order(byteOrder).putInt(value).array()
            is Long -> ByteBuffer.allocate(Long.SIZE_BYTES).order(byteOrder).putLong(value).array()
            is Float -> ByteBuffer.allocate(Float.SIZE_BYTES).order(byteOrder).putFloat(value).array()
            is Double -> ByteBuffer.allocate(Double.SIZE_BYTES).order(byteOrder).putDouble(value).array()
            else -> {
                _lastError.value = BleError(
                    R.string.ble_error_unsupported_number_type,
                    listOf(value::class.simpleName.orEmpty()),
                )
                return false
            }
        }
        return writeBytes(characteristicUuid, bytes, serviceUuid, withResponse)
    }

    // -------------------------------------------------------------------------
    // Generic read & notification methods
    // -------------------------------------------------------------------------

    fun readCharacteristic(
        characteristicUuid: UUID,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
    ): Boolean = enqueueOperation {
        performRead(serviceUuid, characteristicUuid)
    }

    fun enableNotifications(
        characteristicUuid: UUID,
        enable: Boolean = true,
        serviceUuid: UUID = BleProtocol.WMS_SERVICE,
    ): Boolean = enqueueOperation {
        performSetNotification(serviceUuid, characteristicUuid, enable)
    }

    // -------------------------------------------------------------------------
    // WMS protocol convenience methods
    // -------------------------------------------------------------------------

    fun setSceneIndex(index: Int): Boolean =
        writeUInt8(BleProtocol.SCENE_INDEX_CHAR, index)

    fun readSceneIndex(): Boolean =
        readCharacteristic(BleProtocol.SCENE_INDEX_CHAR)

    fun sendSceneCommand(command: ByteArray, response : Boolean = true): Boolean =
        writeBytes(BleProtocol.COMMAND_SCENE_CHAR, command, withResponse = response)

    fun sendSceneCommand(command: String): Boolean =
        writeString(BleProtocol.COMMAND_SCENE_CHAR, command)

    fun sendCommand(command: ByteArray): Boolean =
        writeBytes(BleProtocol.COMMAND_CHAR, command)

    fun sendCommand(command: String): Boolean =
        writeString(BleProtocol.COMMAND_CHAR, command)

    fun readResponse(): Boolean =
        readCharacteristic(BleProtocol.RESPONSE_CHAR)

    fun readEvent(): Boolean =
        readCharacteristic(BleProtocol.EVENT_CHAR)

    fun subscribeToEvents(enable: Boolean = true): Boolean =
        enableNotifications(BleProtocol.EVENT_CHAR, enable)

    fun setUnixTime(epochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean =
        writeUInt32(BleProtocol.UNIX_TIME_CHAR, epochSeconds)

    fun readUnixTime(): Boolean =
        readCharacteristic(BleProtocol.UNIX_TIME_CHAR)

    // -------------------------------------------------------------------------
    // Internal GATT queue & operations
    // -------------------------------------------------------------------------

    private fun enqueueOperation(operation: () -> Boolean): Boolean {
        val gatt = synchronized(lock) { bluetoothGatt }
        if (gatt == null || _connectionState.value != BleConnectionState.CONNECTED) {
            _lastError.value = BleError(R.string.ble_error_not_connected)
            return false
        }
        if (!hasConnectPermission()) {
            _lastError.value = BleError(R.string.ble_error_connect_permission_missing)
            return false
        }

        val shouldRunNow: Boolean
        synchronized(lock) {
            pendingOperations.addLast(operation)
            shouldRunNow = !isOperationInProgress
            if (shouldRunNow) {
                isOperationInProgress = true
            }
        }
        if (shouldRunNow) {
            runNextOperation()
        }
        return true
    }

    private fun runNextOperation() {
        while (true) {
            val next = synchronized(lock) {
                if (pendingOperations.isEmpty()) {
                    isOperationInProgress = false
                    return
                }
                pendingOperations.removeFirst()
            }
            val started = next()
            if (started) {
                return
            }
        }
    }

    private fun onOperationFinished() {
        runNextOperation()
    }

    private fun findCharacteristic(
        serviceUuid: UUID,
        characteristicUuid: UUID,
    ): BluetoothGattCharacteristic? {
        val gatt = synchronized(lock) { bluetoothGatt } ?: run {
            _lastError.value = BleError(R.string.ble_error_not_connected)
            return null
        }
        val service = gatt.getService(serviceUuid) ?: run {
            _lastError.value = BleError(R.string.ble_error_service_not_found, listOf(serviceUuid.toString()))
            return null
        }
        return service.getCharacteristic(characteristicUuid) ?: run {
            _lastError.value = BleError(
                R.string.ble_error_characteristic_not_found,
                listOf(characteristicUuid.toString()),
            )
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun performWrite(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        value: ByteArray,
        writeType: Int,
    ): Boolean {
        val gatt = synchronized(lock) { bluetoothGatt } ?: return false
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid) ?: return false

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val status = gatt.writeCharacteristic(characteristic, value, writeType)
                if (status != BluetoothStatusCodes.SUCCESS) {
                    _lastError.value = BleError(R.string.ble_error_write_failed_status, listOf(status))
                    false
                } else {
                    true
                }
            } else {
                writeCharacteristicLegacy(gatt, characteristic, value, writeType)
            }
        } catch (_: SecurityException) {
            _lastError.value = BleError(R.string.ble_error_write_permission_denied)
            false
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun writeCharacteristicLegacy(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        writeType: Int,
    ): Boolean {
        characteristic.writeType = writeType
        characteristic.value = value
        val started = gatt.writeCharacteristic(characteristic)
        if (!started) {
            _lastError.value = BleError(R.string.ble_error_write_start_failed)
        }
        return started
    }

    @SuppressLint("MissingPermission")
    private fun performRead(
        serviceUuid: UUID,
        characteristicUuid: UUID,
    ): Boolean {
        val gatt = synchronized(lock) { bluetoothGatt } ?: return false
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid) ?: return false

        return try {
            val started = gatt.readCharacteristic(characteristic)
            if (!started) {
                _lastError.value = BleError(R.string.ble_error_read_start_failed)
            }
            started
        } catch (_: SecurityException) {
            _lastError.value = BleError(R.string.ble_error_read_permission_denied)
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun performSetNotification(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        enable: Boolean,
    ): Boolean {
        val gatt = synchronized(lock) { bluetoothGatt } ?: return false
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid) ?: return false

        return try {
            if (!gatt.setCharacteristicNotification(characteristic, enable)) {
                _lastError.value = BleError(
                    R.string.ble_error_notification_toggle_failed,
                    listOf(characteristicUuid.toString()),
                )
                return false
            }
            val descriptor = characteristic.getDescriptor(BleProtocol.CCCD) ?: return false
            val descriptorValue = if (enable) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val status = gatt.writeDescriptor(descriptor, descriptorValue)
                if (status != BluetoothStatusCodes.SUCCESS) {
                    _lastError.value = BleError(
                        R.string.ble_error_descriptor_write_failed_status,
                        listOf(status),
                    )
                    false
                } else {
                    true
                }
            } else {
                writeDescriptorLegacy(gatt, descriptor, descriptorValue)
            }
        } catch (_: SecurityException) {
            _lastError.value = BleError(R.string.ble_error_notification_permission_denied)
            false
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun writeDescriptorLegacy(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray,
    ): Boolean {
        descriptor.value = value
        val started = gatt.writeDescriptor(descriptor)
        if (!started) {
            _lastError.value = BleError(R.string.ble_error_descriptor_write_start_failed)
        }
        return started
    }

    private fun handleCharacteristicValue(uuid: UUID, value: ByteArray) {
        val copy = value.copyOf()
        _characteristicValues.update { current -> current + (uuid to copy) }
        when (uuid) {
            BleProtocol.RESPONSE_CHAR -> _lastResponse.value = copy
            BleProtocol.EVENT_CHAR -> _lastEvent.value = copy
            BleProtocol.SCENE_INDEX_CHAR -> {
                if (copy.isNotEmpty()) {
                    _lastSceneIndex.value = copy[0].toInt() and MAX_UINT8
                }
            }
            BleProtocol.UNIX_TIME_CHAR -> {
                if (copy.size >= Int.SIZE_BYTES) {
                    val unsigned = ByteBuffer.wrap(copy)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int
                        .toLong() and MAX_UINT32
                    _lastUnixTime.value = unsigned
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String? =
        if (hasConnectPermission()) {
            try {
                device.name
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }

    // -------------------------------------------------------------------------
    // Callbacks
    // -------------------------------------------------------------------------

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val info = BleDeviceInfo(
                address = device.address,
                name = safeDeviceName(device) ?: result.scanRecord?.deviceName,
                rssi = result.rssi,
            )
            _scannedDevices.update { current ->
                val index = current.indexOfFirst { it.address == info.address }
                if (index >= 0) {
                    current.toMutableList().apply { this[index] = info }
                } else {
                    current + info
                }
            }
            val shouldConnect = synchronized(lock) {
                if (autoConnectFirst) {
                    autoConnectFirst = false
                    true
                } else {
                    false
                }
            }
            if (shouldConnect) {
                connect(info.address)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            synchronized(lock) {
                autoConnectFirst = false
            }
            _isScanning.value = false
            _lastError.value = BleError(R.string.ble_error_scan_failed, listOf(errorCode))
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val isCurrentGatt = synchronized(lock) { bluetoothGatt === gatt }

            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED && isCurrentGatt) {
                _lastError.value = BleError(R.string.ble_error_gatt_connection, listOf(status))
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (!isCurrentGatt) return
                    _connectionState.value = BleConnectionState.CONNECTED
                    if (hasConnectPermission()) {
                        try {
                            gatt.discoverServices()
                        } catch (_: SecurityException) {
                            _lastError.value = BleError(R.string.ble_error_connect_permission_denied)
                        }
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (isCurrentGatt) {
                        synchronized(lock) {
                            pendingOperations.clear()
                            isOperationInProgress = false
                            if (bluetoothGatt === gatt) {
                                bluetoothGatt = null
                            }
                        }
                    }
                    if (hasConnectPermission()) {
                        try {
                            gatt.close()
                        } catch (_: SecurityException) {
                        }
                    }
                    if (isCurrentGatt) {
                        _servicesDiscovered.value = false
                        _connectedDevice.value = null
                        _connectionState.value = BleConnectionState.DISCONNECTED
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _servicesDiscovered.value = true
                val eventChar = gatt.getService(BleProtocol.WMS_SERVICE)
                    ?.getCharacteristic(BleProtocol.EVENT_CHAR)
                if (eventChar != null && eventChar.getDescriptor(BleProtocol.CCCD) != null) {
                    subscribeToEvents(true)
                }
            } else {
                _lastError.value = BleError(R.string.ble_error_service_discovery_failed, listOf(status))
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _lastError.value = BleError(
                    R.string.ble_error_write_char_failed,
                    listOf(characteristic.uuid.toString(), status),
                )
            }
            onOperationFinished()
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleCharacteristicValue(characteristic.uuid, value)
            } else {
                _lastError.value = BleError(
                    R.string.ble_error_read_char_failed,
                    listOf(characteristic.uuid.toString(), status),
                )
            }
            onOperationFinished()
        }

        @Deprecated("Used on API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    characteristic.value?.let { handleCharacteristicValue(characteristic.uuid, it) }
                } else {
                    _lastError.value = BleError(
                        R.string.ble_error_read_char_failed,
                        listOf(characteristic.uuid.toString(), status),
                    )
                }
                onOperationFinished()
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicValue(characteristic.uuid, value)
        }

        @Deprecated("Used on API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                characteristic.value?.let { handleCharacteristicValue(characteristic.uuid, it) }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _lastError.value = BleError(
                    R.string.ble_error_descriptor_write_failed,
                    listOf(descriptor.uuid.toString(), status),
                )
            }
            onOperationFinished()
        }
    }
}

/** Formats a byte array as uppercase space-separated hex bytes (e.g. `"0A FF 12"`). */
fun ByteArray.toHexString(): String = joinToString(" ") { "%02X".format(it) }

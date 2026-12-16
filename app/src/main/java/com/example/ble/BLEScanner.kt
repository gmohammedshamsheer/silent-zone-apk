package com.example.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.data.ScanPowerMode
import com.example.data.SettingsManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class BleBeaconPacket(
    val deviceName: String,
    val deviceAddress: String,
    val rssi: Int,
    val timestampMs: Long
)

data class BleScannerState(
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val hasScanPermission: Boolean = false,
    val isLocationEnabledIfNeeded: Boolean = true,
    val isScanning: Boolean = false,
    val beaconDetected: Boolean = false,
    val detectedBeaconName: String? = null,
    val detectedBeaconAddress: String? = null,
    val lastPacketTimestampMs: Long? = null,
    val scanErrorMessage: String? = null
)

class BLEScanner(
    private val context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _scannerState = MutableStateFlow(readInitialEnvironmentState())
    val scannerState: StateFlow<BleScannerState> = _scannerState.asStateFlow()

    private val _beaconPackets = MutableSharedFlow<BleBeaconPacket>(extraBufferCapacity = 64)
    val beaconPackets: SharedFlow<BleBeaconPacket> = _beaconPackets.asSharedFlow()

    @Volatile
    private var targetBeaconName: String = "SilentZone"

    @Volatile
    private var targetMacFilter: String = ""

    @Volatile
    private var activeScanner: BluetoothLeScanner? = null

    @Volatile
    private var isCurrentlyScanning: Boolean = false

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { handleScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            isCurrentlyScanning = false
            val reason = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "BLE scan already active."
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED ->
                    "Android failed to register BLE scanner. Toggle Bluetooth or restart monitoring."
                SCAN_FAILED_FEATURE_UNSUPPORTED ->
                    "BLE scanning feature is unsupported on this hardware."
                SCAN_FAILED_INTERNAL_ERROR ->
                    "Internal Bluetooth stack error occurred."
                5 /* SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES */ ->
                    "Bluetooth chip scan slots exhausted by other apps."
                6 /* SCAN_FAILED_SCANNING_TOO_FREQUENTLY */ ->
                    "Android throttled BLE scans (too frequent restarts). Wait 30 seconds."
                else -> "BLE scan failed with error code $errorCode."
            }
            _scannerState.value = _scannerState.value.copy(
                isScanning = false,
                scanErrorMessage = reason
            )
        }
    }

    fun refreshEnvironmentState(): BleScannerState {
        val updated = readInitialEnvironmentState().copy(
            isScanning = isCurrentlyScanning,
            beaconDetected = _scannerState.value.beaconDetected,
            detectedBeaconName = _scannerState.value.detectedBeaconName,
            detectedBeaconAddress = _scannerState.value.detectedBeaconAddress,
            lastPacketTimestampMs = _scannerState.value.lastPacketTimestampMs,
            scanErrorMessage = if (isCurrentlyScanning) _scannerState.value.scanErrorMessage else null
        )
        _scannerState.value = updated
        return updated
    }

    private fun readInitialEnvironmentState(): BleScannerState {
        val adapter = bluetoothAdapter
        val supported = adapter != null &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val enabled = adapter?.isEnabled == true
        val hasPerm = hasRequiredBlePermissions()
        val locOk = isLocationEnabledIfNeeded()
        return BleScannerState(
            isBluetoothSupported = supported,
            isBluetoothEnabled = enabled,
            hasScanPermission = hasPerm,
            isLocationEnabledIfNeeded = locOk
        )
    }

    fun hasRequiredBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scanGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
            val connectGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            scanGranted && connectGranted
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isLocationEnabledIfNeeded(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return true
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun updateFilterConfig(beaconName: String, macFilter: String) {
        targetBeaconName = beaconName.trim()
        targetMacFilter = SettingsManager.normalizeMac(macFilter)
    }

    @SuppressLint("MissingPermission")
    fun startScanning(
        beaconName: String,
        macFilter: String,
        scanPowerMode: ScanPowerMode
    ): Boolean {
        updateFilterConfig(beaconName, macFilter)
        val env = readInitialEnvironmentState()

        if (!env.isBluetoothSupported) {
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "Bluetooth Low Energy hardware is not supported on this device."
            )
            return false
        }
        if (!env.hasScanPermission) {
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Nearby Devices (Bluetooth Scan & Connect) permission is required."
                } else {
                    "Location permission is required by Android for BLE scanning."
                }
            )
            return false
        }
        if (!env.isBluetoothEnabled) {
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "Bluetooth is turned OFF. Please enable Bluetooth to scan for ESP32."
            )
            return false
        }
        if (!env.isLocationEnabledIfNeeded) {
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "Location Services must be turned ON for BLE scanning on Android 11 and older."
            )
            return false
        }

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "BluetoothLeScanner unavailable. Ensure Bluetooth is fully enabled."
            )
            return false
        }

        // Stop any prior session cleanly before starting with updated ScanSettings
        if (isCurrentlyScanning) {
            stopScanningInternal()
        }

        val androidScanMode = when (scanPowerMode) {
            ScanPowerMode.LOW_LATENCY -> ScanSettings.SCAN_MODE_LOW_LATENCY
            ScanPowerMode.BALANCED -> ScanSettings.SCAN_MODE_BALANCED
            ScanPowerMode.LOW_POWER -> ScanSettings.SCAN_MODE_LOW_POWER
        }

        val settings = ScanSettings.Builder()
            .setScanMode(androidScanMode)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setReportDelay(0L)
            .build()

        return try {
            // Scan without hardware ScanFilter so software matching handles case-insensitive names,
            // ScanRecord vs BluetoothDevice.name differences across Vivo/Android OEMs, and optional MAC filter.
            scanner.startScan(null, settings, scanCallback)
            activeScanner = scanner
            isCurrentlyScanning = true
            _scannerState.value = env.copy(
                isScanning = true,
                scanErrorMessage = null
            )
            true
        } catch (se: SecurityException) {
            isCurrentlyScanning = false
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "BLE permission denied by system: ${se.localizedMessage ?: "SecurityException"}"
            )
            false
        } catch (e: Exception) {
            isCurrentlyScanning = false
            _scannerState.value = env.copy(
                isScanning = false,
                scanErrorMessage = "Failed to start BLE scan: ${e.localizedMessage ?: "Unknown error"}"
            )
            false
        }
    }

    fun stopScanning() {
        stopScanningInternal()
        _scannerState.value = readInitialEnvironmentState().copy(
            isScanning = false,
            beaconDetected = false,
            detectedBeaconName = null,
            detectedBeaconAddress = null,
            lastPacketTimestampMs = null,
            scanErrorMessage = null
        )
    }

    fun markBeaconLost() {
        _scannerState.value = _scannerState.value.copy(
            beaconDetected = false
        )
    }

    @SuppressLint("MissingPermission")
    private fun stopScanningInternal() {
        val scanner = activeScanner ?: bluetoothAdapter?.bluetoothLeScanner
        if (isCurrentlyScanning && scanner != null) {
            try {
                scanner.stopScan(scanCallback)
            } catch (_: SecurityException) {
                // Ignore if permissions were revoked mid-scan
            } catch (_: IllegalStateException) {
                // Ignore if Bluetooth adapter already turned off
            }
        }
        isCurrentlyScanning = false
        activeScanner = null
    }

    private fun handleScanResult(result: ScanResult) {
        val deviceAddress = result.device?.address?.uppercase().orEmpty()
        val recordName = result.scanRecord?.deviceName?.trim().orEmpty()
        val fallbackName = if (recordName.isNotEmpty()) {
            recordName
        } else {
            try {
                result.device?.name?.trim().orEmpty()
            } catch (_: SecurityException) {
                ""
            }
        }

        val macOk = targetMacFilter.isEmpty() || deviceAddress.equals(targetMacFilter, ignoreCase = true)
        val nameMatch = matchesConfiguredBeacon(fallbackName, deviceAddress, targetBeaconName, targetMacFilter)
        if (!(nameMatch || (isIBeacon(result) && macOk))) {
            return
        }

        val nowMs = clockMs()
        val displayName = fallbackName.ifEmpty { targetBeaconName.ifEmpty { "ESP32 Beacon" } }

        _scannerState.value = _scannerState.value.copy(
            isScanning = true,
            beaconDetected = true,
            detectedBeaconName = displayName,
            detectedBeaconAddress = deviceAddress,
            lastPacketTimestampMs = nowMs,
            scanErrorMessage = null
        )

        _beaconPackets.tryEmit(
            BleBeaconPacket(
                deviceName = displayName,
                deviceAddress = deviceAddress,
                rssi = result.rssi,
                timestampMs = nowMs
            )
        )
    }

    private fun isIBeacon(result: ScanResult): Boolean {
        val d = result.scanRecord?.getManufacturerSpecificData(0x004C) ?: return false
        return d.size >= 23 && d[0] == 0x02.toByte() && d[1] == 0x15.toByte()
    }

    companion object {
        fun matchesConfiguredBeacon(
            advertisedName: String,
            deviceAddress: String,
            expectedName: String,
            expectedMacFilter: String
        ): Boolean {
            val cleanExpectedName = expectedName.trim()
            val cleanExpectedMac = SettingsManager.normalizeMac(expectedMacFilter)

            if (cleanExpectedName.isEmpty() && cleanExpectedMac.isEmpty()) {
                return false
            }

            val nameMatches = if (cleanExpectedName.isEmpty()) {
                true
            } else {
                advertisedName.equals(cleanExpectedName, ignoreCase = true)
            }

            val macMatches = if (cleanExpectedMac.isEmpty()) {
                true
            } else {
                deviceAddress.equals(cleanExpectedMac, ignoreCase = true)
            }

            return nameMatches && macMatches
        }
    }
}

package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes

object Band11ForegroundSync {
    private const val PREF = "myband_foreground_health_sync"
    private const val LEGACY_WORK = "myband.periodic_health_sync"
    private const val INTERVAL = 60_000L
    private const val WAIT_INTERVAL = 2_000L
    private const val RETRY_INTERVAL = 15_000L
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private var legacyWorkCancelled = false
    private var nextConnectAt = 0L
    private var manualSyncAddress: String? = null
    private var initializedAddress: String? = null
    private var nextSyncAt = 0L
    private var lastRequestAt = -WAIT_INTERVAL
    private var needsHistory = true
    private val update = Runnable { tick() }

    fun savedBand(): GBDevice? {
        val bands = GBApplication.app().deviceManager.devices.filter { it.type == DeviceType.MIBAND11 }
        return bands.firstOrNull { it.state == GBDevice.State.INITIALIZED } ?: bands.firstOrNull()
    }

    fun isEnabled(): Boolean = GBApplication.getPrefs().getBoolean(PREF, true)

    fun setEnabled(enabled: Boolean) {
        GBApplication.getPrefs().preferences.edit().putBoolean(PREF, enabled).apply()
        if (enabled && foreground) {
            nextSyncAt = 0L
            handler.removeCallbacks(update)
            handler.post(update)
        }
    }

    fun start() {
        if (!legacyWorkCancelled) {
            WorkManager.getInstance(GBApplication.getContext()).cancelUniqueWork(LEGACY_WORK)
            legacyWorkCancelled = true
        }
        foreground = true
        nextSyncAt = 0L
        nextConnectAt = 0L
        needsHistory = true
        handler.removeCallbacks(update)
        handler.post(update)
    }

    fun stop() {
        foreground = false
        handler.removeCallbacks(update)
    }

    private fun hasBluetoothPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(GBApplication.getContext(), Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    fun requestSyncNow(band: GBDevice) {
        manualSyncAddress = band.address
        nextConnectAt = 0L
        handler.removeCallbacks(update)
        tick()
    }

    private fun syncNow(band: GBDevice): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (band.type != DeviceType.MIBAND11 || band.state != GBDevice.State.INITIALIZED ||
            band.isBusy || !hasBluetoothPermission() || now - lastRequestAt < WAIT_INTERVAL
        ) return false
        lastRequestAt = now
        nextSyncAt = now + INTERVAL
        val dataTypes = if (needsHistory) RecordedDataTypes.TYPE_SYNC else RecordedDataTypes.TYPE_TODAY
        needsHistory = false
        GBApplication.deviceService(band).onFetchRecordedData(dataTypes)
        return true
    }

    @SuppressLint("MissingPermission")
    private fun tick() {
        if (!foreground) return
        val band = manualSyncAddress?.let { GBApplication.app().deviceManager.getDeviceByAddress(it) } ?: savedBand()
        val now = SystemClock.elapsedRealtime()
        val readyAddress = band?.takeIf { it.state == GBDevice.State.INITIALIZED }?.address
        if (readyAddress != initializedAddress) {
            initializedAddress = readyAddress
            nextSyncAt = 0L
            needsHistory = true
        }
        if (band != null && hasBluetoothPermission()) {
            val manual = manualSyncAddress == band.address
            if (band.state == GBDevice.State.NOT_CONNECTED && now >= nextConnectAt &&
                (manual || GBApplication.getPrefs().getAutoReconnect(band)) &&
                GBApplication.getContext().getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
            ) {
                nextConnectAt = now + RETRY_INTERVAL
                GBApplication.deviceService(band).connect()
            } else if (readyAddress != null && (manual || isEnabled() && now >= nextSyncAt) && syncNow(band)) {
                manualSyncAddress = null
            }
        }
        handler.postDelayed(update, WAIT_INTERVAL)
    }
}

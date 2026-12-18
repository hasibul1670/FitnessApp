/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import java.util.concurrent.TimeUnit

class Band11BackgroundSync(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (!isEnabled()) return Result.success()
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val band = GBApplication.app().deviceManager.devices
            .firstOrNull { it.type == DeviceType.MIBAND11 && it.isInitialized && !it.isBusy }
            ?: return Result.success()
        return try {
            GBApplication.deviceService(band).onFetchRecordedData(RecordedDataTypes.TYPE_SYNC)
            Result.success()
        } catch (_: IllegalStateException) {
            Result.retry()
        } catch (_: SecurityException) {
            // Bluetooth permission can be revoked after the check above.
            Result.success()
        }
    }

    companion object {
        private const val NAME = "myband.periodic_health_sync"
        private const val PREF = "myband_periodic_health_sync"

        @JvmStatic
        fun isEnabled(): Boolean = GBApplication.getPrefs().getBoolean(PREF, false)

        fun setEnabled(context: Context, enabled: Boolean) {
            GBApplication.getPrefs().preferences.edit().putBoolean(PREF, enabled).apply()
            val work = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<Band11BackgroundSync>(1, TimeUnit.HOURS).build()
                work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                work.cancelUniqueWork(NAME)
            }
        }
    }
}

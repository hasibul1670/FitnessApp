/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Finishes any old scheduled work that starts before the foreground scheduler cancels it. */
class Band11BackgroundSync(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result = Result.success()
}

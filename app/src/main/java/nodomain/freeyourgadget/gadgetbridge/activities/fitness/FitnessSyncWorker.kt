package nodomain.freeyourgadget.gadgetbridge.activities.fitness

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import nodomain.freeyourgadget.gadgetbridge.R
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class FitnessSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val fitness = FitnessData(applicationContext)
        if (!fitness.connected || !fitness.automatic || fitness.useBand) return Result.success()
        return try {
            val today = LocalDate.now()
            fitness.sync(today.minusDays(1), today, background = true)
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: SecurityException) {
            Result.success()
        } catch (exception: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "zenpulse.health_connect.import"

        fun applySchedule(context: Context) {
            val fitness = FitnessData(context)
            val work = WorkManager.getInstance(context)
            if (fitness.automatic && fitness.connected && !fitness.useBand) {
                work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<FitnessSyncWorker>(15, TimeUnit.MINUTES).build())
            } else {
                work.cancelUniqueWork(NAME)
            }
        }
    }
}

internal object FitnessGoalNotifications {
    private const val CHANNEL = "zenpulse_fitness_goals"

    @Synchronized
    fun check(context: Context, data: FitnessData, date: LocalDate, day: FitnessDay) {
        if (!data.prefs.getBoolean("notify", false)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val goals = data.goals
        val achieved = mapOf(
            "Steps" to ((day.steps ?: -1) >= goals.steps),
            "Distance" to ((day.meters ?: data.estimatedDistance(day.steps) ?: -1.0) >= goals.meters),
            "Active calories" to ((day.calories ?: -1.0) >= goals.calories),
            "Active time" to ((day.stepActiveSeconds ?: day.walkingSeconds ?: -1) >= goals.minutes * 60L),
        )
        val reached = achieved.filter { (goal, met) ->
            met && !data.prefs.getBoolean("goal.$date.$goal", false)
        }.keys
        if (reached.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Fitness goals", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(6041, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Daily goal reached").setContentText(reached.joinToString()).setAutoCancel(true).build())
        data.prefs.edit { reached.forEach { putBoolean("goal.$date.$it", true) } }
    }
}

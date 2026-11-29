package com.example.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.repository.HydrationBackupData
import com.example.data.repository.HydrationRepository
import com.example.data.repository.HydrationShift
import java.util.concurrent.TimeUnit

enum class HydrationNotificationReason {
    SHOULD_NOTIFY,
    DISABLED,
    SILENCED_WORKOUT_ACTIVE,
    OUTSIDE_WINDOW,
    DAILY_GOAL_REACHED,
    SHIFT_GOAL_REACHED
}

data class HydrationNotificationDecision(
    val shouldNotify: Boolean,
    val reason: HydrationNotificationReason,
    val shift: HydrationShift? = null,
    val shiftConsumedMl: Int = 0,
    val shiftTargetMl: Int = 0,
    val todayTotalMl: Int = 0,
    val dailyGoalMl: Int = 0
)

/**
 * Gerenciador de notificacoes de hidratacao via WorkManager (sobrevive a reboot),
 * respeitando janela horaria 06:00-22:00, anti-spam por cota de turno, silencio durante
 * treinos ativos (MAX RUN / MAX GYM) e acoes diretas (+250 ml / +500 ml).
 */
object HydrationReminderManager {

    const val CHANNEL_ID = "hydration_reminder_channel_v1"
    const val NOTIFICATION_ID = 4201
    const val WORK_NAME = "hydration_periodic_reminder_work"

    const val ACTION_ADD_250_ML = "com.example.action.HYDRATION_ADD_250"
    const val ACTION_ADD_500_ML = "com.example.action.HYDRATION_ADD_500"

    private const val REQUEST_CODE_OPEN_APP = 42010
    private const val REQUEST_CODE_ADD_250 = 42011
    private const val REQUEST_CODE_ADD_500 = 42012

    fun isWithinNotificationWindow(hourOfDay: Int): Boolean {
        return HydrationShift.fromNotificationHour(hourOfDay) != null
    }

    fun isAnyWorkoutActive(): Boolean {
        return MainActivity.isRunningSessionActive ||
            RunningTrackingService.isServiceRunning ||
            WorkoutForegroundService.isWorkoutActive ||
            WorkoutForegroundService.isServiceRunning
    }

    fun evaluateNotificationDecision(
        data: HydrationBackupData,
        nowMillis: Long = System.currentTimeMillis(),
        isWorkoutActive: Boolean = isAnyWorkoutActive()
    ): HydrationNotificationDecision {
        val config = data.config
        if (!config.enabled || !config.isValid) {
            return HydrationNotificationDecision(
                shouldNotify = false,
                reason = HydrationNotificationReason.DISABLED,
                dailyGoalMl = config.dailyGoalMl
            )
        }
        if (isWorkoutActive) {
            return HydrationNotificationDecision(
                shouldNotify = false,
                reason = HydrationNotificationReason.SILENCED_WORKOUT_ACTIVE,
                dailyGoalMl = config.dailyGoalMl
            )
        }
        val hour = HydrationRepository.resolveHourOfDay(nowMillis)
        val shift = HydrationShift.fromNotificationHour(hour)
            ?: return HydrationNotificationDecision(
                shouldNotify = false,
                reason = HydrationNotificationReason.OUTSIDE_WINDOW,
                dailyGoalMl = config.dailyGoalMl
            )

        val todayRecord = HydrationRepository.getTodayRecord(data, nowMillis)
        val todayTotalMl = todayRecord.totalMl
        val dailyGoalMl = config.dailyGoalMl
        val shiftTargetMl = config.targetMlForShift(shift)
        val shiftConsumedMl = todayRecord.consumedForShift(shift)

        if (todayTotalMl >= dailyGoalMl) {
            return HydrationNotificationDecision(
                shouldNotify = false,
                reason = HydrationNotificationReason.DAILY_GOAL_REACHED,
                shift = shift,
                shiftConsumedMl = shiftConsumedMl,
                shiftTargetMl = shiftTargetMl,
                todayTotalMl = todayTotalMl,
                dailyGoalMl = dailyGoalMl
            )
        }

        if (shiftTargetMl <= 0 || shiftConsumedMl >= shiftTargetMl) {
            return HydrationNotificationDecision(
                shouldNotify = false,
                reason = HydrationNotificationReason.SHIFT_GOAL_REACHED,
                shift = shift,
                shiftConsumedMl = shiftConsumedMl,
                shiftTargetMl = shiftTargetMl,
                todayTotalMl = todayTotalMl,
                dailyGoalMl = dailyGoalMl
            )
        }

        return HydrationNotificationDecision(
            shouldNotify = true,
            reason = HydrationNotificationReason.SHOULD_NOTIFY,
            shift = shift,
            shiftConsumedMl = shiftConsumedMl,
            shiftTargetMl = shiftTargetMl,
            todayTotalMl = todayTotalMl,
            dailyGoalMl = dailyGoalMl
        )
    }

    fun schedulePeriodicReminders(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<HydrationReminderWorker>(
                1L,
                TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun cancelReminders(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
        cancelActiveNotification(context)
    }

    fun cancelActiveNotification(context: Context) {
        runCatching {
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lembrete de Hidratação",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Lembretes inteligentes de consumo de água por turno (06:00 às 22:00)"
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun dispatchReminderIfEligible(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        isWorkoutActive: Boolean = isAnyWorkoutActive()
    ): Boolean {
        val appContext = context.applicationContext
        val data = HydrationRepository.getState(appContext, nowMillis)
        val decision = evaluateNotificationDecision(
            data = data,
            nowMillis = nowMillis,
            isWorkoutActive = isWorkoutActive
        )
        if (!decision.shouldNotify) {
            return false
        }
        if (!hasNotificationPermission(appContext)) {
            return false
        }

        ensureChannel(appContext)
        val shift = decision.shift ?: return false
        val remainingShiftMl = (decision.shiftTargetMl - decision.shiftConsumedMl).coerceAtLeast(0)

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val add250Intent = Intent(appContext, HydrationActionReceiver::class.java).apply {
            action = ACTION_ADD_250_ML
        }
        val add250PendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_ADD_250,
            add250Intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val add500Intent = Intent(appContext, HydrationActionReceiver::class.java).apply {
            action = ACTION_ADD_500_ML
        }
        val add500PendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_ADD_500,
            add500Intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Lembrete de Hidratação"
        val body = "${shift.displayLabel}: ${decision.shiftConsumedMl}/${decision.shiftTargetMl} ml " +
            "(faltam $remainingShiftMl ml). Hoje: ${decision.todayTotalMl}/${decision.dailyGoalMl} ml."

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_run_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "+250 ml", add250PendingIntent)
            .addAction(0, "+500 ml", add500PendingIntent)
            .build()

        return runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}

class HydrationReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        HydrationReminderManager.dispatchReminderIfEligible(applicationContext)
        return Result.success()
    }
}

class HydrationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val amountMl = when (intent?.action) {
            HydrationReminderManager.ACTION_ADD_250_ML -> 250
            HydrationReminderManager.ACTION_ADD_500_ML -> 500
            else -> 0
        }
        if (amountMl > 0) {
            HydrationRepository.addIntake(context.applicationContext, amountMl)
            HydrationReminderManager.cancelActiveNotification(context.applicationContext)
        }
    }
}

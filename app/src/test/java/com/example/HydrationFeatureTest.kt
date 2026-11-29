package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.HydrationBackupData
import com.example.data.repository.HydrationConfig
import com.example.data.repository.HydrationDayRecord
import com.example.data.repository.HydrationRepository
import com.example.data.repository.HydrationShift
import com.example.services.HydrationActionReceiver
import com.example.services.HydrationNotificationReason
import com.example.services.HydrationReminderManager
import com.example.services.RunningTrackingService
import com.example.services.WorkoutForegroundService
import com.example.utils.AppBackupManager
import com.example.utils.AppBackupPayload
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HydrationFeatureTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(HydrationRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        HydrationRepository.resetInMemoryCacheForTests()
        MainActivity.isRunningSessionActive = false
        RunningTrackingService.isServiceRunning = false
        WorkoutForegroundService.isWorkoutActive = false
        WorkoutForegroundService.isServiceRunning = false
    }

    @After
    fun tearDown() {
        MainActivity.isRunningSessionActive = false
        RunningTrackingService.isServiceRunning = false
        WorkoutForegroundService.isWorkoutActive = false
        WorkoutForegroundService.isServiceRunning = false
        HydrationRepository.resetInMemoryCacheForTests()
    }

    private fun millisAt(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, monthZeroBased)
        cal.set(Calendar.DAY_OF_MONTH, day)
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun shiftMlCalculationAndValidationRequiresExact100PercentAndValidGoalRange() {
        val defaultConfig = HydrationConfig(
            enabled = true,
            dailyGoalMl = 2500,
            morningPercent = 40,
            afternoonPercent = 40,
            eveningPercent = 20
        )
        assertTrue(defaultConfig.isValid)
        assertEquals(Triple(1000, 1000, 500), defaultConfig.shiftTargetsMl())
        assertEquals(1000, defaultConfig.targetMlForShift(HydrationShift.MORNING))
        assertEquals(1000, defaultConfig.targetMlForShift(HydrationShift.AFTERNOON))
        assertEquals(500, defaultConfig.targetMlForShift(HydrationShift.EVENING))

        // Soma exata com percentuais quebrados e zero no turno da noite
        val split33 = HydrationRepository.computeShiftTargetsMl(3000, 33, 33, 34)
        assertEquals(3000, split33.first + split33.second + split33.third)

        val noEvening = HydrationRepository.computeShiftTargetsMl(2501, 50, 50, 0)
        assertEquals(0, noEvening.third)
        assertEquals(2501, noEvening.first + noEvening.second + noEvening.third)

        // Validacao de soma != 100% deve falhar
        val invalidSum = HydrationConfig(
            enabled = true,
            dailyGoalMl = 2500,
            morningPercent = 40,
            afternoonPercent = 40,
            eveningPercent = 15
        )
        assertFalse(invalidSum.isPercentSumValid)
        assertTrue(HydrationRepository.saveConfig(context, invalidSum).isFailure)

        // Validacao de meta fora da faixa [500, 10000] deve falhar
        assertTrue(
            HydrationRepository.saveConfig(context, defaultConfig.copy(dailyGoalMl = 450)).isFailure
        )
        assertTrue(
            HydrationRepository.saveConfig(context, defaultConfig.copy(dailyGoalMl = 10500)).isFailure
        )

        // Configuracao valida salva com sucesso
        val saved = HydrationRepository.saveConfig(context, defaultConfig.copy(dailyGoalMl = 3000))
        assertTrue(saved.isSuccess)
        assertEquals(3000, saved.getOrThrow().config.dailyGoalMl)
        assertTrue(saved.getOrThrow().config.hasBeenConfigured)
    }

    @Test
    fun intakeAdd250And500AndUndoUpdatesTotalsShiftsAndStateFlow() {
        val morningTime = millisAt(2026, Calendar.NOVEMBER, 28, 9, 15)
        val afternoonTime = millisAt(2026, Calendar.NOVEMBER, 28, 15, 30)

        HydrationRepository.saveConfig(
            context = context,
            config = HydrationConfig(enabled = true, dailyGoalMl = 2500),
            nowMillis = morningTime
        )

        HydrationRepository.addIntake(context, 250, nowMillis = morningTime)
        HydrationRepository.addIntake(context, 500, nowMillis = afternoonTime)

        val stateAfterAdd = HydrationRepository.state.value
        val today = HydrationRepository.getTodayRecord(stateAfterAdd, afternoonTime)
        assertEquals(750, today.totalMl)
        assertEquals(250, today.morningMl)
        assertEquals(500, today.afternoonMl)
        assertEquals(0, today.eveningMl)
        assertEquals(2, today.entries.size)

        // Desfazer remove o ultimo lancamento (+500 ml da tarde)
        val afterUndo1 = HydrationRepository.undoLastIntake(context, nowMillis = afternoonTime)
        val todayUndo1 = HydrationRepository.getTodayRecord(afterUndo1, afternoonTime)
        assertEquals(250, todayUndo1.totalMl)
        assertEquals(250, todayUndo1.morningMl)
        assertEquals(0, todayUndo1.afternoonMl)
        assertEquals(1, todayUndo1.entries.size)

        // Segundo desfazer zera o dia; terceiro desfazer e seguro (no-op)
        HydrationRepository.undoLastIntake(context, nowMillis = afternoonTime)
        val afterUndo3 = HydrationRepository.undoLastIntake(context, nowMillis = afternoonTime)
        val todayEmpty = HydrationRepository.getTodayRecord(afterUndo3, afternoonTime)
        assertEquals(0, todayEmpty.totalMl)
        assertTrue(todayEmpty.entries.isEmpty())
    }

    @Test
    fun historyAutomaticPruningKeepsAtMostLast7Days() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 28, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayMillis = baseCal.timeInMillis

        // Cria 10 dias consecutivos (D-9 ate Hoje)
        val rawRecords = (9 downTo 0).map { daysAgo ->
            val cal = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            HydrationDayRecord(
                dateKey = HydrationRepository.formatDateKey(cal.timeInMillis),
                goalMl = 2500,
                totalMl = (10 - daysAgo) * 200,
                morningMl = (10 - daysAgo) * 200
            )
        }

        val pruned = HydrationRepository.normalizeAndPrune(
            HydrationBackupData(
                config = HydrationConfig(enabled = true, dailyGoalMl = 2500),
                dailyHistory = rawRecords
            ),
            nowMillis = todayMillis
        )

        assertEquals(7, pruned.dailyHistory.size)
        assertEquals("2026-11-22", pruned.dailyHistory.first().dateKey)
        assertEquals("2026-11-28", pruned.dailyHistory.last().dateKey)

        val summary = HydrationRepository.buildLast7DaysSummary(pruned, nowMillis = todayMillis)
        assertEquals(7, summary.size)
        assertTrue(summary.last().isToday)
        assertEquals("2026-11-28", summary.last().dateKey)
    }

    @Test
    fun notificationWindowEnforces06To22AndAntiSpamSuppressesMetShiftOrActiveWorkout() {
        val config = HydrationConfig(
            enabled = true,
            hasBeenConfigured = true,
            dailyGoalMl = 2500,
            morningPercent = 40,   // 1000 ml
            afternoonPercent = 40, // 1000 ml
            eveningPercent = 20    // 500 ml
        )
        val morning09 = millisAt(2026, Calendar.NOVEMBER, 28, 9, 0)
        HydrationRepository.saveConfig(context, config, nowMillis = morning09)

        // Fora da janela (05:59 e 22:00) NUNCA notifica
        val early0559 = millisAt(2026, Calendar.NOVEMBER, 28, 5, 59)
        val night2200 = millisAt(2026, Calendar.NOVEMBER, 28, 22, 0)
        val stateEmpty = HydrationRepository.getState(context, morning09)

        val earlyDecision = HydrationReminderManager.evaluateNotificationDecision(stateEmpty, early0559, isWorkoutActive = false)
        assertFalse(earlyDecision.shouldNotify)
        assertEquals(HydrationNotificationReason.OUTSIDE_WINDOW, earlyDecision.reason)

        val nightDecision = HydrationReminderManager.evaluateNotificationDecision(stateEmpty, night2200, isWorkoutActive = false)
        assertFalse(nightDecision.shouldNotify)
        assertEquals(HydrationNotificationReason.OUTSIDE_WINDOW, nightDecision.reason)

        // Dentro da janela (09:00) abaixo da cota da Manha -> deve notificar
        val morningNeed = HydrationReminderManager.evaluateNotificationDecision(stateEmpty, morning09, isWorkoutActive = false)
        assertTrue(morningNeed.shouldNotify)
        assertEquals(HydrationShift.MORNING, morningNeed.shift)

        // Atinge a cota da Manha (1000 ml) -> suprime novas notificacoes na Manha
        HydrationRepository.addIntake(context, 500, nowMillis = morning09)
        HydrationRepository.addIntake(context, 500, nowMillis = morning09)
        val stateMorningMet = HydrationRepository.getState(context, morning09)

        val morning1030 = millisAt(2026, Calendar.NOVEMBER, 28, 10, 30)
        val morningSuppressed = HydrationReminderManager.evaluateNotificationDecision(stateMorningMet, morning1030, isWorkoutActive = false)
        assertFalse(morningSuppressed.shouldNotify)
        assertEquals(HydrationNotificationReason.SHIFT_GOAL_REACHED, morningSuppressed.reason)

        // Quando inicia a Tarde (13:00) com 0 ml na Tarde -> volta a notificar
        val afternoon1300 = millisAt(2026, Calendar.NOVEMBER, 28, 13, 0)
        val afternoonNeed = HydrationReminderManager.evaluateNotificationDecision(stateMorningMet, afternoon1300, isWorkoutActive = false)
        assertTrue(afternoonNeed.shouldNotify)
        assertEquals(HydrationShift.AFTERNOON, afternoonNeed.shift)

        // Silencio em corrida ativa (MAX RUN) e treino ativo (MAX GYM)
        MainActivity.isRunningSessionActive = true
        val duringRun = HydrationReminderManager.evaluateNotificationDecision(stateMorningMet, afternoon1300)
        assertFalse(duringRun.shouldNotify)
        assertEquals(HydrationNotificationReason.SILENCED_WORKOUT_ACTIVE, duringRun.reason)
        MainActivity.isRunningSessionActive = false

        WorkoutForegroundService.isWorkoutActive = true
        val duringGym = HydrationReminderManager.evaluateNotificationDecision(stateMorningMet, afternoon1300)
        assertFalse(duringGym.shouldNotify)
        assertEquals(HydrationNotificationReason.SILENCED_WORKOUT_ACTIVE, duringGym.reason)
        WorkoutForegroundService.isWorkoutActive = false

        // Meta diaria atingida -> suprime na Noite tambem
        HydrationRepository.addIntake(context, 1500, nowMillis = afternoon1300)
        val stateDailyMet = HydrationRepository.getState(context, afternoon1300)
        val evening1900 = millisAt(2026, Calendar.NOVEMBER, 28, 19, 0)
        val dailyMetDecision = HydrationReminderManager.evaluateNotificationDecision(stateDailyMet, evening1900, isWorkoutActive = false)
        assertFalse(dailyMetDecision.shouldNotify)
        assertEquals(HydrationNotificationReason.DAILY_GOAL_REACHED, dailyMetDecision.reason)
    }

    @Test
    fun notificationActionReceiverAddsVolumeAndDismissesNotification() {
        val receiver = HydrationActionReceiver()
        HydrationRepository.saveConfig(
            context,
            HydrationConfig(enabled = true, dailyGoalMl = 3000)
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        receiver.onReceive(context, Intent(HydrationReminderManager.ACTION_ADD_250_ML))
        receiver.onReceive(context, Intent(HydrationReminderManager.ACTION_ADD_500_ML))

        val today = HydrationRepository.getTodayRecord(HydrationRepository.state.value)
        assertEquals(750, today.totalMl)
        assertEquals(2, today.entries.size)
        assertNull(shadowNm.getNotification(HydrationReminderManager.NOTIFICATION_ID))
    }

    @Test
    fun backupAndRestorePreservesHydrationAndSupportsLegacyBackupsWithoutHydrationBlock() {
        val nowMillis = millisAt(2026, Calendar.NOVEMBER, 28, 14, 0)
        val config = HydrationConfig(
            enabled = true,
            hasBeenConfigured = true,
            dailyGoalMl = 3500,
            morningPercent = 35,
            afternoonPercent = 45,
            eveningPercent = 20
        )
        HydrationRepository.saveConfig(context, config, nowMillis = nowMillis)
        HydrationRepository.addIntake(context, 500, nowMillis = nowMillis)

        val exportedHydration = HydrationRepository.exportForBackup(context, nowMillis = nowMillis)
        val payload = AppBackupPayload(
            appVersion = "5.9.0",
            hydration = exportedHydration
        )
        val json = AppBackupManager.serializeBackup(payload)
        val parsed = AppBackupManager.parseBackup(json).getOrThrow()

        assertEquals(3500, parsed.hydration?.config?.dailyGoalMl)
        assertEquals(35, parsed.hydration?.config?.morningPercent)
        assertEquals(45, parsed.hydration?.config?.afternoonPercent)
        assertEquals(20, parsed.hydration?.config?.eveningPercent)
        assertEquals(1, parsed.hydration?.dailyHistory?.size)
        assertEquals(500, parsed.hydration?.dailyHistory?.first()?.totalMl)

        // Limpa storage local e restaura do backup
        context.getSharedPreferences(HydrationRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        HydrationRepository.resetInMemoryCacheForTests()

        val restored = HydrationRepository.restoreFromBackup(context, parsed.hydration!!, nowMillis = nowMillis)
        assertTrue(restored.config.enabled)
        assertEquals(3500, restored.config.dailyGoalMl)
        assertEquals(500, HydrationRepository.getTodayRecord(restored, nowMillis).totalMl)

        // Compatibilidade retroativa: JSON legado sem o campo "hydration"
        val legacyJson = """
            {
              "backupVersion": 1,
              "exportedAtMillis": 1700000000000,
              "appVersion": "5.8.0",
              "runningSessions": [],
              "workouts": []
            }
        """.trimIndent()
        val legacyParsed = AppBackupManager.parseBackup(legacyJson)
        assertTrue(legacyParsed.isSuccess)
        assertNull(legacyParsed.getOrThrow().hydration)
    }
}

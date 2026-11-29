package com.example

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.example.services.RunTracker
import com.example.services.RunningTrackingService
import com.example.utils.BatteryOptimizationHelper
import com.example.utils.CrashLog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OutdoorRunReliabilityTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        RunningTrackingService.clearStartPending()
        MainActivity.isRunningSessionActive = false
        MainActivity.isWristGuardEnabled = true
        MainActivity.isAppInForeground = false
        MainActivity.intentionalExternalNavUntilElapsedMs = 0L
        MainActivity.intentionalExternalNavStartedAtMs = 0L
        RunTracker.reset()
        app.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        CrashLog.getCrashLogFile(app).delete()
    }

    @After
    fun tearDown() {
        RunningTrackingService.clearStartPending()
        MainActivity.isRunningSessionActive = false
        MainActivity.isWristGuardEnabled = true
        MainActivity.isAppInForeground = false
        MainActivity.intentionalExternalNavUntilElapsedMs = 0L
        MainActivity.intentionalExternalNavStartedAtMs = 0L
        RunTracker.reset()
        app.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        CrashLog.getCrashLogFile(app).delete()
    }

    @Test
    fun startPendingProtectsRunningServiceInCancelOrphanNotificationsAndExpiresAfterWindow() {
        val shadowApp = Shadows.shadowOf(app)
        // Limpa fila de servicos parados acumulados antes do teste
        while (shadowApp.nextStoppedService != null) { /* drain */ }

        val now = SystemClock.elapsedRealtime()
        RunningTrackingService.markStartPending(nowElapsedMs = now)
        assertTrue(RunningTrackingService.isStartPendingActive(nowElapsedMs = now + 1_000L))

        // Mesmo com isRunningActive = false, cancelOrphanNotifications NAO pode parar RunningTrackingService durante startPending
        MainActivity.cancelOrphanNotifications(
            context = app,
            isWorkoutActive = false,
            isRunningActive = false
        )

        val stoppedDuringPending = mutableListOf<String>()
        while (true) {
            val next = shadowApp.nextStoppedService ?: break
            stoppedDuringPending.add(next.component?.className.orEmpty())
        }
        assertFalse(
            "RunningTrackingService must not be stopped while startPending is active",
            stoppedDuringPending.any { it.contains("RunningTrackingService") }
        )
        assertTrue(
            "startPending must remain active when protected from cancelOrphanNotifications",
            RunningTrackingService.startPending
        )

        // Apos expirar a janela de tolerancia (5s), startPending expira automaticamente
        assertFalse(
            RunningTrackingService.isStartPendingActive(
                nowElapsedMs = now + RunningTrackingService.START_PENDING_WINDOW_MS + 1L
            )
        )
        assertFalse(RunningTrackingService.startPending)

        // Agora sem startPending e sem corrida ativa, cancelOrphanNotifications deve encerrar RunningTrackingService
        MainActivity.cancelOrphanNotifications(
            context = app,
            isWorkoutActive = false,
            isRunningActive = false
        )
        val stoppedAfterExpiry = mutableListOf<String>()
        while (true) {
            val next = shadowApp.nextStoppedService ?: break
            stoppedAfterExpiry.add(next.component?.className.orEmpty())
        }
        assertTrue(
            "RunningTrackingService should be stopped once startPending expired and no run is active",
            stoppedAfterExpiry.any { it.contains("RunningTrackingService") }
        )
    }

    @Test
    fun wristGuardBlocksFocusRecoveryWhenScreenOffOrDeviceLockedAndAllowsWhenInteractiveAndUnlocked() {
        val powerManager = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguardManager = app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val shadowPm = Shadows.shadowOf(powerManager)
        val shadowKm = Shadows.shadowOf(keyguardManager)

        MainActivity.isRunningSessionActive = true
        MainActivity.isWristGuardEnabled = true
        MainActivity.isAppInForeground = false
        MainActivity.intentionalExternalNavUntilElapsedMs = 0L

        // 1) Tela apagada + desbloqueado -> BLOQUEADO
        shadowPm.setIsInteractive(false)
        shadowKm.setKeyguardLocked(false)
        assertFalse(
            "Wrist guard must NOT recover focus when screen is off",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = true)
        )
        assertFalse(
            "Wrist guard must NOT schedule recovery when screen is off",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = false)
        )

        // 2) Tela acesa + aparelho bloqueado -> BLOQUEADO
        shadowPm.setIsInteractive(true)
        shadowKm.setKeyguardLocked(true)
        assertFalse(
            "Wrist guard must NOT recover focus when device is locked",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = true)
        )

        // 3) Tela apagada + aparelho bloqueado -> BLOQUEADO
        shadowPm.setIsInteractive(false)
        shadowKm.setKeyguardLocked(true)
        assertFalse(
            "Wrist guard must NOT recover focus when screen is off and locked",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = true)
        )

        // 4) Tela acesa + aparelho desbloqueado -> PERMITIDO
        shadowPm.setIsInteractive(true)
        shadowKm.setKeyguardLocked(false)
        assertTrue(
            "Wrist guard must remain active when screen is on and unlocked",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = true)
        )

        // 5) Navegacao externa intencional (ex.: permissoes / bateria / Spotify) -> BLOQUEADO
        MainActivity.markIntentionalExternalNavigation(30_000L)
        assertFalse(
            "Wrist guard must yield during intentional external navigation",
            MainActivity.shouldAllowWristGuardFocusRecovery(app, requireNotInForeground = true)
        )
    }

    @Test
    fun crashLogPreservesRecentEntriesDropsExpiredAndCapsSizeAt100Kb() {
        val crashFile = File(app.filesDir, CrashLog.CRASH_LOG_FILE_NAME)
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val nowMillis = 1_760_000_000_000L
        val tenDaysAgo = nowMillis - (10L * 24L * 60L * 60L * 1000L)
        val oneHourAgo = nowMillis - (60L * 60L * 1000L)

        // Parte 1: Preserva entrada recente e descarta entrada > 7 dias
        val expiredEntry = buildString {
            append("=== UNCAUGHT CRASH ===\n")
            append("Data/Hora: ").append(fmt.format(Date(tenDaysAgo))).append("\n")
            append("StackTrace:\nOLD_EXPIRED_CRASH_MARKER\n")
            append("=====================\n\n")
        }
        val recentEntry = buildString {
            append("=== SWALLOWED EXCEPTION ===\n")
            append("Data/Hora: ").append(fmt.format(Date(oneHourAgo))).append("\n")
            append("Origem: OutdoorTest\n")
            append("StackTrace:\nRECENT_VALID_CRASH_MARKER\n")
            append("===========================\n\n")
        }
        crashFile.writeText(expiredEntry + recentEntry, Charsets.UTF_8)

        CrashLog.maintainCrashLog(crashFile, nowMillis = nowMillis)

        assertTrue("last_crash.txt must be preserved when recent entries exist", crashFile.exists())
        val afterAgePrune = crashFile.readText(Charsets.UTF_8)
        assertFalse("Expired entry (>7 days) must be removed", afterAgePrune.contains("OLD_EXPIRED_CRASH_MARKER"))
        assertTrue("Recent entry must be preserved", afterAgePrune.contains("RECENT_VALID_CRASH_MARKER"))

        // Parte 2: Rotacao por tamanho (~100 KB), descartando entradas mais antigas e mantendo as mais recentes
        val payloadChunk = "X".repeat(12_000)
        val multiEntries = buildString {
            for (i in 1..15) {
                val ts = nowMillis - ((16 - i) * 60_000L)
                append("=== SWALLOWED EXCEPTION ===\n")
                append("Data/Hora: ").append(fmt.format(Date(ts))).append("\n")
                append("Origem: Entry_$i\n")
                append("StackTrace:\nMARKER_ENTRY_$i\n").append(payloadChunk).append("\n")
                append("===========================\n\n")
            }
        }
        crashFile.writeText(multiEntries, Charsets.UTF_8)
        assertTrue(crashFile.length() > CrashLog.MAX_CRASH_LOG_BYTES)

        CrashLog.maintainCrashLog(
            crashFile,
            nowMillis = nowMillis,
            maxBytes = CrashLog.MAX_CRASH_LOG_BYTES
        )

        assertTrue(crashFile.exists())
        val cappedBytes = crashFile.readBytes()
        assertTrue(
            "Crash log size (${cappedBytes.size}) must not exceed ${CrashLog.MAX_CRASH_LOG_BYTES} bytes",
            cappedBytes.size <= CrashLog.MAX_CRASH_LOG_BYTES
        )
        val cappedText = String(cappedBytes, Charsets.UTF_8)
        assertFalse("Oldest entry must be dropped when exceeding 100 KB", cappedText.contains("MARKER_ENTRY_1\n"))
        assertTrue("Newest entry must be preserved after size cap", cappedText.contains("MARKER_ENTRY_15\n"))

        // Parte 3: Arquivo apenas com entradas expiradas (>7 dias) e limpo
        crashFile.writeText(expiredEntry, Charsets.UTF_8)
        CrashLog.maintainCrashLog(crashFile, nowMillis = nowMillis)
        assertFalse("File with only expired entries should be cleaned up", crashFile.exists())
    }

    @Test
    fun runTrackerMonotonicClockTracksElapsedTimeIndependentOfUiTicksAndDiscountsPauses() {
        RunTracker.reset()

        val t0 = 1_000_000L
        RunTracker.startSessionClock(nowElapsedMs = t0, forceReset = true)
        assertEquals(0L, RunTracker.getSessionElapsedMs(t0))

        // Simula 15 minutos com tela apagada no bolso sem nenhum tick da UI
        val tAfter15Min = t0 + 900_000L
        assertEquals(900_000L, RunTracker.getSessionElapsedMs(tAfter15Min))
        assertEquals(900, RunTracker.getSessionElapsedSeconds(tAfter15Min))

        // Pausa de 2 minutos: tempo congelado durante a pausa
        RunTracker.pauseSessionClock(nowElapsedMs = tAfter15Min)
        val tAfter2MinPause = tAfter15Min + 120_000L
        assertEquals(900_000L, RunTracker.getSessionElapsedMs(tAfter2MinPause))

        // Retoma e corre mais 5 minutos (sem ticks de UI) -> total ativo = 20 minutos (1200s)
        RunTracker.resumeSessionClock(nowElapsedMs = tAfter2MinPause)
        val tAfterMore5Min = tAfter2MinPause + 300_000L
        assertEquals(1_200_000L, RunTracker.getSessionElapsedMs(tAfterMore5Min))
        assertEquals(1_200, RunTracker.getSessionElapsedSeconds(tAfterMore5Min))

        // Salto de bloco (setSessionClockElapsedMs) continua avancando monotonicamente
        RunTracker.setSessionClockElapsedMs(targetElapsedMs = 1_500_000L, nowElapsedMs = tAfterMore5Min)
        assertEquals(1_560_000L, RunTracker.getSessionElapsedMs(tAfterMore5Min + 60_000L))
    }

    @Test
    fun batteryOptimizationHelperPromptsOnlyOncePerInstall() {
        val powerManager = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val shadowPm = Shadows.shadowOf(powerManager)

        // Quando app NAO esta isento e nunca mostrou dialogo -> deve mostrar
        shadowPm.setIgnoringBatteryOptimizations(app.packageName, false)
        assertTrue(BatteryOptimizationHelper.shouldShowBatteryOptimizationPrompt(app))

        // Apos persistir escolha do usuario -> nao exibe novamente
        BatteryOptimizationHelper.markPromptHandled(app)
        assertFalse(BatteryOptimizationHelper.shouldShowBatteryOptimizationPrompt(app))

        // Em instalacao limpa onde o app JA esta isento -> nao exibe dialogo
        app.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        shadowPm.setIgnoringBatteryOptimizations(app.packageName, true)
        assertFalse(BatteryOptimizationHelper.shouldShowBatteryOptimizationPrompt(app))
    }
}

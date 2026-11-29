package com.example

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.engine.FreeRunRaceMode
import com.example.services.RunTracker
import com.example.services.RunningTrackingService
import com.example.ui.screens.startOutdoorTrackingServiceWithRollback
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.CrashLog
import com.example.utils.RunModeSelectionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RunModeAndStartHardeningTest {

    private lateinit var app: Application
    private lateinit var context: Context
    private val viewModelStores = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        context.getSharedPreferences(RunModeSelectionStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        RunningTrackingService.clearStartPending()
        MainActivity.isRunningSessionActive = false
        RunTracker.reset()
        CrashLog.getCrashLogFile(context).delete()
    }

    @After
    fun tearDown() {
        viewModelStores.forEach { runCatching { it.clear() } }
        viewModelStores.clear()
        RunningTrackingService.clearStartPending()
        MainActivity.isRunningSessionActive = false
        RunTracker.reset()
        RunModeSelectionStore.clearSelection(context)
        CrashLog.getCrashLogFile(context).delete()
    }

    private fun createMainViewModel(): MainViewModel {
        val store = ViewModelStore()
        viewModelStores.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(app) as T
            }
        }
        return ViewModelProvider(store, factory)[MainViewModel::class.java]
    }

    @Test
    fun persistedRunModeSurvivesReinitializationAcrossAllModes() {
        // Instalacao limpa inicia no modo padrao Planilha
        assertFalse(RunModeSelectionStore.hasSavedSelection(context))
        val defaultSelection = RunModeSelectionStore.loadSelection(context)
        assertTrue(defaultSelection.isPlanilhaDefault)
        assertNull(defaultSelection.freeRaceMode)
        assertFalse(defaultSelection.isTrack400mSelected)
        assertNull(defaultSelection.rxWorkoutCode)

        // Seleciona Corrida Livre e valida persistencia em SharedPreferences
        RunModeSelectionStore.saveSelection(
            context = context,
            freeRaceMode = FreeRunRaceMode.FREE_RUN,
            isTrack400mSelected = false,
            rxWorkoutCode = null
        )
        assertTrue(RunModeSelectionStore.hasSavedSelection(context))
        val rawPrefsValue = context.getSharedPreferences(
            RunModeSelectionStore.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(RunModeSelectionStore.KEY_LAST_SELECTED_RUN_MODE, null)
        assertEquals(RunModeSelectionStore.MODE_FREE_RUN, rawPrefsValue)

        // Simula reabertura do app / modulo apos crash sem concluir ou descartar
        val restoredFreeRun = RunModeSelectionStore.loadSelection(context)
        assertEquals(FreeRunRaceMode.FREE_RUN, restoredFreeRun.freeRaceMode)
        assertFalse(restoredFreeRun.isTrack400mSelected)
        assertNull(restoredFreeRun.rxWorkoutCode)
        assertFalse(restoredFreeRun.isPlanilhaDefault)

        // Valida Meta 5K, Meta 10K, Pista 400m e RX-PRO
        RunModeSelectionStore.saveSelection(context, FreeRunRaceMode.RACE_5K, false, null)
        assertEquals(FreeRunRaceMode.RACE_5K, RunModeSelectionStore.loadSelection(context).freeRaceMode)

        RunModeSelectionStore.saveSelection(context, FreeRunRaceMode.RACE_10K, false, null)
        assertEquals(FreeRunRaceMode.RACE_10K, RunModeSelectionStore.loadSelection(context).freeRaceMode)

        RunModeSelectionStore.saveSelection(context, null, true, null)
        val restoredTrack = RunModeSelectionStore.loadSelection(context)
        assertTrue(restoredTrack.isTrack400mSelected)
        assertNull(restoredTrack.freeRaceMode)

        RunModeSelectionStore.saveSelection(context, null, false, "RX-02")
        val restoredRx = RunModeSelectionStore.loadSelection(context)
        assertEquals("RX-02", restoredRx.rxWorkoutCode)
        assertNull(restoredRx.freeRaceMode)
        assertFalse(restoredRx.isTrack400mSelected)
    }

    @Test
    fun clearingPersistedRunModeOnSaveOrDiscardReturnsToPlanilhaDefault() {
        // Usuario alterna para Corrida Livre
        RunModeSelectionStore.saveSelection(
            context = context,
            freeRaceMode = FreeRunRaceMode.FREE_RUN,
            isTrack400mSelected = false,
            rxWorkoutCode = null
        )
        assertEquals(FreeRunRaceMode.FREE_RUN, RunModeSelectionStore.loadSelection(context).freeRaceMode)

        // Ao concluir e salvar ou descartar, limpa a chave
        RunModeSelectionStore.clearSelection(context)

        assertFalse(RunModeSelectionStore.hasSavedSelection(context))
        val rawAfterClear = context.getSharedPreferences(
            RunModeSelectionStore.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(RunModeSelectionStore.KEY_LAST_SELECTED_RUN_MODE, null)
        assertNull(rawAfterClear)

        // Proxima abertura volta para Planilha padrao
        val restoredDefault = RunModeSelectionStore.loadSelection(context)
        assertTrue(restoredDefault.isPlanilhaDefault)
        assertNull(restoredDefault.freeRaceMode)
        assertFalse(restoredDefault.isTrack400mSelected)
        assertNull(restoredDefault.rxWorkoutCode)
    }

    @Test
    fun startOutdoorServiceCatchPerformsFullRollbackOfPendingAndHudFlags() {
        val viewModel = createMainViewModel()
        var sawPendingBeforeThrow = false
        var sawActivityActiveBeforeThrow = false
        var sawHudActiveBeforeThrow = false

        val started = startOutdoorTrackingServiceWithRollback(
            context = context,
            viewModel = viewModel,
            sessionId = "session-rollback-test",
            resetMetrics = true,
            hasLocationPermission = { true },
            startTrackerAction = { _, _ -> /* no-op em teste unitario */ },
            startForegroundServiceAction = { _, _ ->
                sawPendingBeforeThrow = RunningTrackingService.isStartPendingActive()
                sawActivityActiveBeforeThrow = MainActivity.isRunningSessionActive
                sawHudActiveBeforeThrow = viewModel.isRunningHudActive.value
                throw IllegalStateException("ForegroundServiceStartNotAllowedException simulado")
            }
        )

        // Antes de startForegroundService lancar erro, todas as flags estavam ativas sincronamente
        assertTrue(sawPendingBeforeThrow)
        assertTrue(sawActivityActiveBeforeThrow)
        assertTrue(sawHudActiveBeforeThrow)

        // No catch, todas as flags devem ser revertidas completamente
        assertFalse(started)
        assertFalse(RunningTrackingService.isStartPendingActive())
        assertFalse(MainActivity.isRunningSessionActive)
        assertFalse(viewModel.isRunningHudActive.value)
        assertTrue(CrashLog.getCrashLogFile(context).exists())
    }

    @Test
    fun startOutdoorServiceSuccessKeepsFlagsSynchronouslyActive() {
        val viewModel = createMainViewModel()
        var launchedAction: String? = null
        var launchedSessionId: String? = null

        val started = startOutdoorTrackingServiceWithRollback(
            context = context,
            viewModel = viewModel,
            sessionId = "session-ok-123",
            resetMetrics = true,
            hasLocationPermission = { true },
            startTrackerAction = { _, _ -> /* no-op */ },
            startForegroundServiceAction = { _, intent ->
                launchedAction = intent.action
                launchedSessionId = intent.getStringExtra(RunningTrackingService.EXTRA_SESSION_ID)
            }
        )

        assertTrue(started)
        assertEquals(RunningTrackingService.ACTION_START, launchedAction)
        assertEquals("session-ok-123", launchedSessionId)
        assertTrue(RunningTrackingService.isStartPendingActive())
        assertTrue(MainActivity.isRunningSessionActive)
        assertTrue(viewModel.isRunningHudActive.value)
    }

    @Test
    fun consecutiveRunsAlwaysResetMonotonicClockWithoutInheritingPreviousDuration() {
        val run1Start = 100_000L
        RunTracker.startSessionClock(nowElapsedMs = run1Start, forceReset = true)
        assertEquals(15 * 60_000L, RunTracker.getSessionElapsedMs(run1Start + 15 * 60_000L))

        // Cenario 1: encerramento/descarte completo via reset() seguido de segunda corrida
        RunTracker.reset()
        assertEquals(0L, RunTracker.getSessionElapsedMs(run1Start + 20 * 60_000L))

        val run2Start = 2_000_000L
        RunTracker.startSessionClock(nowElapsedMs = run2Start, forceReset = true)
        assertEquals(0L, RunTracker.getSessionElapsedMs(run2Start))
        assertEquals(12_000L, RunTracker.getSessionElapsedMs(run2Start + 12_000L))

        // Cenario 2: parada via stop() (sem reset previo) e inicio de nova corrida com forceReset = true
        RunTracker.stop()
        val run3Start = 5_000_000L
        RunTracker.startSessionClock(nowElapsedMs = run3Start, forceReset = true)
        assertEquals(0L, RunTracker.getSessionElapsedMs(run3Start))
        assertEquals(5_000L, RunTracker.getSessionElapsedMs(run3Start + 5_000L))

        // Cenario 3: start(resetMetrics = true) apos sessao anterior parada com tempo acumulado
        val beforeStart = SystemClock.elapsedRealtime()
        RunTracker.startSessionClock(nowElapsedMs = beforeStart - 600_000L, forceReset = true)
        assertTrue(RunTracker.getSessionElapsedMs(beforeStart) >= 600_000L)
        RunTracker.stop()
        // Mesmo com tempo anterior acumulado, startSessionClock(forceReset = true) zera imediatamente
        RunTracker.startSessionClock(nowElapsedMs = beforeStart, forceReset = true)
        assertEquals(0L, RunTracker.getSessionElapsedMs(beforeStart))
    }
}

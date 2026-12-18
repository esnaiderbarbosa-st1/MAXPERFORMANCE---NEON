@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.RecordedKmSplit
import com.example.data.model.RunningSession
import com.example.data.model.deduplicatedRunningSessions
import com.example.data.model.toJsonString
import com.example.data.model.toRecordedKmSplits
import com.example.engine.RunningBlockType
import com.example.engine.RunningProgramManager
import com.example.engine.RunningWorkoutPlan
import com.example.services.HeartRateBleManager
import com.example.services.RunTracker
import com.example.services.RunningTrackingService
import com.example.ui.components.WorkoutStepByStepExplainerDialog
import com.example.ui.theme.RunColors
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.AudioSynth
import java.util.Locale
import java.util.UUID

private val START_TEXT_COLOR = Color.White

internal fun startOutdoorTrackingServiceWithRollback(
    context: Context,
    viewModel: MainViewModel,
    sessionId: String? = null,
    resetMetrics: Boolean = true,
    hasLocationPermission: () -> Boolean = { RunTracker.hasLocationPermission(context) },
    startTrackerAction: (Context, Boolean) -> Unit = { ctx, reset -> RunTracker.start(ctx, resetMetrics = reset) },
    startForegroundServiceAction: (Context, Intent) -> Unit = { ctx, intent ->
        ContextCompat.startForegroundService(ctx, intent)
    }
): Boolean {
    if (!hasLocationPermission()) {
        return false
    }
    // Sincroniza flag transitoria e estado de corrida ativa ANTES de startForegroundService
    // para impedir que onResume()/cancelOrphanNotifications encerre o servico durante o arranque.
    RunningTrackingService.markStartPending()
    com.example.MainActivity.isRunningSessionActive = true
    viewModel.isRunningHudActive.value = true
    RunTracker.startSessionClock(forceReset = resetMetrics)
    runCatching {
        startTrackerAction(context, resetMetrics)
    }
    return try {
        val intent = Intent(context, RunningTrackingService::class.java).apply {
            action = RunningTrackingService.ACTION_START
            sessionId?.takeIf { it.isNotBlank() }?.let {
                putExtra(RunningTrackingService.EXTRA_SESSION_ID, it)
            }
        }
        startForegroundServiceAction(context, intent)
        true
    } catch (e: Throwable) {
        RunningTrackingService.clearStartPending()
        com.example.MainActivity.isRunningSessionActive = false
        viewModel.isRunningHudActive.value = false
        runCatching { RunTracker.stop() }
        com.example.utils.CrashLog.record(e, "RunningModuleScreen.startOutdoorService", context)
        false
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RunningModuleScreen(viewModel: MainViewModel) {
    val userProfile by viewModel.userProfile.collectAsState()
    val rawRunningHistory by viewModel.runningSessions.collectAsState()
    val runningHistory = remember(rawRunningHistory) {
        rawRunningHistory.deduplicatedRunningSessions().sortedByDescending { it.date }
    }
    val runningShoes by viewModel.runningShoes.collectAsState()
    val officialRaces by viewModel.officialRaces.collectAsState()
    val gymWorkoutSessions by viewModel.gymWorkoutSessions.collectAsState()
    val upcomingRaces by viewModel.upcomingRaces.collectAsState()
    var showHybridCoachModal by rememberSaveable { mutableStateOf(false) }
    var showOfficialRacesVaultDialog by remember { mutableStateOf(false) }
    var showManualOfficialRaceDialog by remember { mutableStateOf(false) }
    var sessionToSaveAsOfficialRace by remember { mutableStateOf<RunningSession?>(null) }
    val context = LocalContext.current

    // GPS & RunTracker State
    val runTrackState by RunTracker.state.collectAsState()
    var showGpsStatusDialog by remember { mutableStateOf(false) }
    var measuredDistanceMeters by rememberSaveable { mutableIntStateOf(0) }

    fun startOutdoorService(sessionId: String? = null, resetMetrics: Boolean = true): Boolean {
        return startOutdoorTrackingServiceWithRollback(
            context = context,
            viewModel = viewModel,
            sessionId = sessionId,
            resetMetrics = resetMetrics
        )
    }

    fun stopOutdoorService() {
        runCatching {
            context.stopService(Intent(context, RunningTrackingService::class.java))
        }
        RunningTrackingService.stopServiceAndClearNotification(context)
    }

    // TTS preguiçoso (lazy) e isolado: NUNCA instancia TextToSpeech ao abrir a aba ou trocar de tela
    // (evitando o "duck" mudo de 0.5s no Spotify). Só é criado se uma sessão ativa realmente precisar falar.
    var preWorkoutTts by remember { mutableStateOf<TextToSpeech?>(null) }
    var pendingPreWorkoutSpeech by remember { mutableStateOf<String?>(null) }
    DisposableEffect(context) {
        onDispose {
            val activeTts = preWorkoutTts
            if (activeTts != null) {
                runCatching {
                    activeTts.stop()
                    activeTts.shutdown()
                }
                preWorkoutTts = null
                if (com.example.MainActivity.isRunningSessionActive) {
                    AudioSynth.abandonAudioFocus(context)
                }
            }
        }
    }

    fun speakPreWorkoutAlert(message: String) {
        if (!com.example.MainActivity.isRunningSessionActive || !viewModel.coachVoiceEnabled.value || message.isBlank()) return
        val engine = preWorkoutTts
        if (engine != null) {
            runCatching {
                AudioSynth.requestAudioFocus(context)
                val status = engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "pre_workout_gps_${System.currentTimeMillis()}")
                if (status != TextToSpeech.SUCCESS) {
                    AudioSynth.abandonAudioFocus(context)
                }
            }.onFailure {
                AudioSynth.abandonAudioFocus(context)
            }
        } else {
            pendingPreWorkoutSpeech = message
            runCatching {
                var ttsInstance: TextToSpeech? = null
                ttsInstance = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            runCatching {
                                ttsInstance?.setAudioAttributes(
                                    android.media.AudioAttributes.Builder()
                                        .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                            }
                        }
                        runCatching {
                            ttsInstance?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {}
                                override fun onDone(utteranceId: String?) {
                                    AudioSynth.abandonAudioFocus(context)
                                }
                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    AudioSynth.abandonAudioFocus(context)
                                }
                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    AudioSynth.abandonAudioFocus(context)
                                }
                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    if (!interrupted) {
                                        AudioSynth.abandonAudioFocus(context)
                                    }
                                }
                            })
                        }
                        runCatching { ttsInstance?.language = Locale.forLanguageTag("pt-BR") }
                        preWorkoutTts = ttsInstance
                        pendingPreWorkoutSpeech?.let { msg ->
                            pendingPreWorkoutSpeech = null
                            if (com.example.MainActivity.isRunningSessionActive) {
                                runCatching {
                                    AudioSynth.requestAudioFocus(context)
                                    val speakStatus = ttsInstance?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "pre_workout_gps_alert")
                                    if (speakStatus != TextToSpeech.SUCCESS) {
                                        AudioSynth.abandonAudioFocus(context)
                                    }
                                }.onFailure {
                                    AudioSynth.abandonAudioFocus(context)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Onboarding & Anamnese Fisiológica / RX-PRO Library State
    var anamnesisVersion by remember { mutableIntStateOf(0) }
    val anamnesisProfile = remember(context, anamnesisVersion, userProfile.baselinePaceMinPerKm) {
        com.example.ui.components.RunnerAnamnesisManager.loadProfile(context, userProfile.baselinePaceMinPerKm)
    }
    val runnerCalibration = remember(anamnesisProfile, userProfile.idade, runningHistory, userProfile.baselinePaceMinPerKm, userProfile.fcMaxCalibradaBpm) {
        com.example.ui.components.RunnerAnamnesisManager.calculateCalibration(
            profile = anamnesisProfile,
            athleteAge = userProfile.idade,
            history = runningHistory,
            baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            calibratedMaxHrBpm = userProfile.fcMaxCalibradaBpm
        )
    }
    val initialSavedRunMode = remember(context) {
        com.example.utils.RunModeSelectionStore.loadSelection(context)
    }
    val hasInitialSavedRunMode = remember(context) {
        com.example.utils.RunModeSelectionStore.hasSavedSelection(context)
    }
    var showAnamnesisModal by rememberSaveable { mutableStateOf(false) }
    var showRxWorkoutLibraryModal by rememberSaveable { mutableStateOf(false) }
    var selectedRxWorkoutCode by rememberSaveable { mutableStateOf(initialSavedRunMode.rxWorkoutCode) }
    val selectedRxWorkout = remember(selectedRxWorkoutCode) {
        com.example.ui.components.RunnerAnamnesisManager.RX_PRO_WORKOUT_CATALOG.firstOrNull { it.code == selectedRxWorkoutCode }
    }

    val needsPaceOnboarding = userProfile.baselinePaceMinPerKm == null && !anamnesisProfile.isConfigured
    var hasDismissedPaceOnboarding by remember { mutableStateOf(false) }
    var showPaceOnboardingSheet by remember { mutableStateOf(false) }

    LaunchedEffect(anamnesisProfile.isConfigured, needsPaceOnboarding) {
        if (viewModel.isRunningHudActive.value) return@LaunchedEffect
        if (!anamnesisProfile.isConfigured && !com.example.ui.components.RunnerAnamnesisManager.hasAutoShownOnce(context)) {
            com.example.ui.components.RunnerAnamnesisManager.markAutoShownOnce(context)
            hasDismissedPaceOnboarding = true
            showAnamnesisModal = true
        } else if (needsPaceOnboarding && !hasDismissedPaceOnboarding) {
            showPaceOnboardingSheet = true
        }
    }

    // Bluetooth & Heart Rate State
    val bleManager = remember { HeartRateBleManager.getInstance(context) }
    val hrConnectionState by bleManager.connectionState.collectAsState()
    val currentBpm by bleManager.currentBpm.collectAsState()
    val discoveredDevices by bleManager.discoveredDevices.collectAsState()
    val isScanningBle by bleManager.isScanning.collectAsState()
    val connectedDeviceName by bleManager.connectedDeviceName.collectAsState()
    var showHrPairingSheet by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val allGranted = perms.values.all { it }
        if (allGranted) {
            showHrPairingSheet = true
            bleManager.startScan()
        } else {
            Toast.makeText(
                context,
                "Permissoes de Bluetooth/Localizacao necessarias para localizar a cinta BLE",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestBlePermissionsAndOpenSheet() {
        if (bleManager.hasRequiredBlePermissions()) {
            showHrPairingSheet = true
            bleManager.startScan()
        } else {
            blePermissionLauncher.launch(bleManager.requiredBlePermissions())
        }
    }

    // Active session state — Padrão obrigatório: Ar Livre (isIndoor = false / OUTDOOR) e GPS Habilitado (isGpsEnabled = true)
    var isHUDActive by rememberSaveable { mutableStateOf(false) }
    var activePlan by rememberSaveable { mutableStateOf<RunningWorkoutPlan?>(null) }
    var selectedFreeRaceMode by rememberSaveable { mutableStateOf(initialSavedRunMode.freeRaceMode) }
    var isTrack400mSelected by rememberSaveable {
        mutableStateOf(
            if (hasInitialSavedRunMode) {
                initialSavedRunMode.isTrack400mSelected
            } else {
                val initialProgramId = viewModel.selectedRunningProgramId.value
                initialProgramId == "fartlek_intervals" || initialProgramId == "tiros_10x400m"
            }
        )
    }
    fun applyRunModeSelection(
        freeRaceMode: com.example.engine.FreeRunRaceMode?,
        track400m: Boolean,
        rxCode: String?
    ) {
        selectedFreeRaceMode = freeRaceMode
        isTrack400mSelected = track400m
        selectedRxWorkoutCode = rxCode
        com.example.utils.RunModeSelectionStore.saveSelection(
            context = context,
            freeRaceMode = freeRaceMode,
            isTrack400mSelected = track400m,
            rxWorkoutCode = rxCode
        )
    }
    fun resetRunModeSelectionToDefault() {
        com.example.utils.RunModeSelectionStore.clearSelection(context)
        selectedFreeRaceMode = null
        isTrack400mSelected = false
        selectedRxWorkoutCode = null
        RunTracker.setTrack400mCalibrationMode(false)
    }
    var isGentleModeSession by rememberSaveable { mutableStateOf(false) }
    var isIndoor by rememberSaveable { mutableStateOf(false) }
    var isGpsEnabled by rememberSaveable { mutableStateOf(true) }
    var selectedEnvironment by rememberSaveable { mutableStateOf("OUTDOOR") } // "OUTDOOR" or "TREADMILL"
    var showEnvironmentSheet by remember { mutableStateOf(false) }
    var showSystemGpsDisabledDialog by remember { mutableStateOf(false) }
    var pendingAutoStartAfterGpsSettings by rememberSaveable { mutableStateOf(false) }
    var showBatteryOptPromptDialog by remember { mutableStateOf(false) }
    var pendingAutoStartAfterBatteryOpt by rememberSaveable { mutableStateOf(false) }
    var showSummaryDialog by rememberSaveable { mutableStateOf(false) }
    var wasSessionAutoSaved by rememberSaveable { mutableStateOf(false) }
    var showRecoverCompletedWorkoutDialog by rememberSaveable { mutableStateOf(false) }
    var autoSavedSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var autoSavedSessionTimestamp by rememberSaveable { mutableLongStateOf(0L) }
    var showShoesBottomSheet by remember { mutableStateOf(false) }
    var showReminderConfigDialog by remember { mutableStateOf(false) }
    var isDailyReminderEnabled by remember {
        mutableStateOf(com.example.services.RunningDailyReminderManager.isReminderEnabled(context))
    }
    var dailyReminderHour by remember {
        mutableIntStateOf(com.example.services.RunningDailyReminderManager.getReminderTime(context).first)
    }
    var dailyReminderMinute by remember {
        mutableIntStateOf(com.example.services.RunningDailyReminderManager.getReminderTime(context).second)
    }
    var completedDurationSec by rememberSaveable { mutableIntStateOf(0) }
    var completedSkippedIndices by remember { mutableStateOf(setOf<Int>()) }
    var selectedDayNumberForSession by rememberSaveable { mutableIntStateOf(1) }
    val coachVoiceEnabled by viewModel.coachVoiceEnabled.collectAsState()
    val runHudFaceStyle by viewModel.runHudFaceStyle.collectAsState()

    var completedMainRunDurationSec by rememberSaveable { mutableIntStateOf(0) }
    var completedMainRunDistanceMeters by rememberSaveable { mutableIntStateOf(0) }
    var completedRecordedSplits by remember { mutableStateOf<List<RecordedKmSplit>>(emptyList()) }
    var completedHrTimelineStr by rememberSaveable { mutableStateOf("") }
    var completedRoutePointsJson by rememberSaveable { mutableStateOf<String?>(null) }
    val activePreRunCheckIn by viewModel.activePreRunCheckIn.collectAsState()
    var showPreRunCheckInDialog by rememberSaveable { mutableStateOf(false) }
    var pendingStartEnv by rememberSaveable { mutableStateOf("OUTDOOR") }
    var pendingStartGentle by rememberSaveable { mutableStateOf(false) }
    var latestRpeCr10 by remember { mutableStateOf<Int?>(null) }
    var latestSrpeLoadUa by remember { mutableStateOf<Int?>(null) }
    var latestExecutionAudit by remember { mutableStateOf<com.example.data.model.SessionExecutionAudit?>(null) }

    // Launcher exclusivo para o diálogo informativo de status do GPS - NUNCA inicia o treino nem o serviço
    val gpsDialogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            isGpsEnabled = true
            Toast.makeText(context, "Permissão de GPS ativada", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Permissão de GPS negada", Toast.LENGTH_SHORT).show()
        }
        // REGRA ABSOLUTA: JAMAIS inicia corrida ou dispara o Foreground Service!
    }

    fun proceedStartOutdoorWorkoutNow() {
        autoSavedSessionId = UUID.randomUUID().toString()
        autoSavedSessionTimestamp = System.currentTimeMillis()
        RunTracker.clearActiveWorkoutCheckpoint(context)
        RunTracker.reset()
        RunTracker.startSessionClock(forceReset = true)
        val started = startOutdoorService(autoSavedSessionId, resetMetrics = true)
        isHUDActive = started
    }

    // Funcao centralizada de Auto-Start imediato de GPS no clique de "INICIAR"
    fun startOutdoorWorkoutNowWithSystemCheck() {
        isIndoor = false
        isGpsEnabled = true
        selectedEnvironment = "OUTDOOR"
        if (!RunTracker.isSystemGpsEnabled(context)) {
            speakPreWorkoutAlert("Atenção: ative a localização do celular para registrar a distância")
            showSystemGpsDisabledDialog = true
            return
        }
        if (com.example.utils.BatteryOptimizationHelper.shouldShowBatteryOptimizationPrompt(context)) {
            showBatteryOptPromptDialog = true
            return
        }
        proceedStartOutdoorWorkoutNow()
    }

    var hasRequestedActivityRecognitionOnce by rememberSaveable { mutableStateOf(false) }

    fun buildRunStartPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACTIVITY_RECOGNITION
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    fun needsActivityRecognitionRequest(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !hasRequestedActivityRecognitionOnce &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) != PackageManager.PERMISSION_GRANTED
    }

    // Launcher acionado automaticamente quando o usuário clica em INICIAR e a permissão ainda não foi concedida
    val workoutStartLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                RunTracker.hasLocationPermission(context)
        if (selectedEnvironment == "OUTDOOR") {
            if (granted) {
                isGpsEnabled = true
                startOutdoorWorkoutNowWithSystemCheck()
            } else {
                Toast.makeText(context, "Sem permissão de GPS • Treino em modo cronômetro", Toast.LENGTH_SHORT).show()
                autoSavedSessionId = UUID.randomUUID().toString()
                autoSavedSessionTimestamp = System.currentTimeMillis()
                RunTracker.reset()
                RunTracker.startSessionClock(forceReset = true)
                isHUDActive = true
            }
        } else {
            autoSavedSessionId = UUID.randomUUID().toString()
            autoSavedSessionTimestamp = System.currentTimeMillis()
            RunTracker.reset()
            RunTracker.startSessionClock(forceReset = true)
            isHUDActive = true
        }
    }

    fun executeWorkoutStartWithAutoGps(env: String = selectedEnvironment, gentle: Boolean = isGentleModeSession) {
        selectedEnvironment = env
        isIndoor = (env == "TREADMILL")
        isGpsEnabled = (env == "OUTDOOR")
        isGentleModeSession = gentle
        showEnvironmentSheet = false
        latestRpeCr10 = null
        latestSrpeLoadUa = null
        latestExecutionAudit = null
        autoSavedSessionId = UUID.randomUUID().toString()
        autoSavedSessionTimestamp = System.currentTimeMillis()
        RunTracker.clearActiveWorkoutCheckpoint(context)
        RunTracker.reset()

        if (gentle) {
            activePlan = RunningProgramManager.getGentleWalkPlan()
        }

        if (env == "OUTDOOR") {
            if (RunTracker.hasLocationPermission(context) && !needsActivityRecognitionRequest()) {
                startOutdoorWorkoutNowWithSystemCheck()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    hasRequestedActivityRecognitionOnce = true
                }
                com.example.MainActivity.markIntentionalExternalNavigation()
                workoutStartLocationPermissionLauncher.launch(buildRunStartPermissions())
            }
        } else {
            if (needsActivityRecognitionRequest()) {
                hasRequestedActivityRecognitionOnce = true
                com.example.MainActivity.markIntentionalExternalNavigation()
                workoutStartLocationPermissionLauncher.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION))
            } else {
                RunTracker.startSessionClock(forceReset = true)
                isHUDActive = true
            }
        }
    }

    fun triggerWorkoutStartWithAutoGps(
        env: String = selectedEnvironment,
        gentle: Boolean = isGentleModeSession,
        freeRaceMode: com.example.engine.FreeRunRaceMode? = selectedFreeRaceMode,
        sessionType: String? = activePlan?.sessionType,
        plan: RunningWorkoutPlan? = activePlan,
        programId: String? = viewModel.selectedRunningProgramId.value
    ) {
        pendingStartEnv = env
        pendingStartGentle = gentle
        showEnvironmentSheet = false
        val effectiveSessionType = sessionType ?: plan?.sessionType
        val effectiveDisplayTitle = plan?.let { planRef ->
            RunningProgramManager.getDisplayTitleForSessionType(
                sessionType = effectiveSessionType,
                isGentleMode = gentle,
                weekNumber = planRef.weekNumber,
                dayNumber = selectedDayNumberForSession
            )
        }
        if (!RunningProgramManager.shouldShowPreRunAnamnesis(
                freeRaceMode = freeRaceMode,
                sessionType = effectiveSessionType,
                planTitle = plan?.title,
                displayTitle = effectiveDisplayTitle,
                weekNumber = plan?.weekNumber,
                programId = programId
            )
        ) {
            showPreRunCheckInDialog = false
            showAnamnesisModal = false
            showPaceOnboardingSheet = false
            viewModel.setActivePreRunCheckIn(null)
            executeWorkoutStartWithAutoGps(env = env, gentle = gentle)
        } else {
            showPreRunCheckInDialog = true
        }
    }

    // Quando o usuario volta das Configuracoes de Localizacao ou Bateria do Android, inicia automaticamente
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, pendingAutoStartAfterGpsSettings, pendingAutoStartAfterBatteryOpt, activePlan) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (pendingAutoStartAfterBatteryOpt && activePlan != null) {
                    pendingAutoStartAfterBatteryOpt = false
                    showBatteryOptPromptDialog = false
                    if (RunTracker.isSystemGpsEnabled(context)) {
                        proceedStartOutdoorWorkoutNow()
                    } else {
                        showSystemGpsDisabledDialog = true
                    }
                } else if (pendingAutoStartAfterGpsSettings && activePlan != null && RunTracker.isSystemGpsEnabled(context)) {
                    pendingAutoStartAfterGpsSettings = false
                    showSystemGpsDisabledDialog = false
                    if (com.example.utils.BatteryOptimizationHelper.shouldShowBatteryOptimizationPrompt(context)) {
                        showBatteryOptPromptDialog = true
                    } else {
                        if (autoSavedSessionId.isNullOrBlank()) {
                            autoSavedSessionId = UUID.randomUUID().toString()
                            autoSavedSessionTimestamp = System.currentTimeMillis()
                        }
                        RunTracker.reset()
                        RunTracker.startSessionClock(forceReset = true)
                        val started = startOutdoorService(autoSavedSessionId, resetMetrics = true)
                        isHUDActive = started
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isHUDActive) {
        viewModel.isRunningHudActive.value = isHUDActive
        if (isHUDActive) {
            if (RunningTrackingService.isServiceRunning) {
                RunningTrackingService.clearStartPending()
            }
            runCatching {
                bleManager.resetSessionStats()
                bleManager.startTimelineRecording()
            }
            if (selectedEnvironment == "OUTDOOR") {
                if (RunTracker.hasLocationPermission(context) && !RunningTrackingService.isServiceRunning && !RunningTrackingService.isStartPendingActive()) {
                    if (!startOutdoorService(autoSavedSessionId, resetMetrics = false)) {
                        isHUDActive = false
                    }
                }
            }
        } else {
            runCatching { bleManager.stopTimelineRecording() }
            stopOutdoorService()
        }
    }

    LaunchedEffect(Unit) {
        if (isTrack400mSelected) {
            RunTracker.setTrack400mCalibrationMode(true)
        }
        // Garante que a modalidade padrao nasca sempre como Ar Livre (isIndoor = false) e GPS ativo (isGpsEnabled = true)
        if (!isHUDActive && !showSummaryDialog && !RunningTrackingService.isStartPendingActive()) {
            isIndoor = false
            isGpsEnabled = true
            selectedEnvironment = "OUTDOOR"
            stopOutdoorService()
            // Se o app foi fechado/reiniciado após Pausar ou Parar (pendingSummarySave == true),
            // restaura automaticamente o RunningSummaryDialog com 100% dos dados, mapa GPS e parciais intactos!
            RunTracker.recoverUnfinishedWorkoutCheckpointIfNeeded(
                context = context,
                onRestorePendingSummary = { snapshot ->
                    val currentProgId = viewModel.selectedRunningProgramId.value
                    val restoredPlan = runCatching {
                        val freeRaceMode = com.example.engine.FreeRunRaceMode.fromSessionType(snapshot.sessionType)
                        when {
                            snapshot.isGentleMode -> RunningProgramManager.getGentleWalkPlan()
                            freeRaceMode != null -> RunningProgramManager.getFreeOrRacePlan(freeRaceMode)
                                .copy(weekNumber = 0, sessionType = snapshot.sessionType)
                            snapshot.weekNumber <= 0 -> RunningProgramManager.getFreeOrRacePlan(
                                com.example.engine.FreeRunRaceMode.FREE_RUN
                            ).copy(weekNumber = 0, sessionType = snapshot.sessionType)
                            RunningProgramManager.isTrack400mSessionType(snapshot.sessionType) ->
                                RunningProgramManager.getTrack400mPlan(weekNumber = snapshot.weekNumber)
                                    .copy(sessionType = snapshot.sessionType)
                            else -> RunningProgramManager.getPlanForProgram(
                                currentProgId,
                                snapshot.weekNumber,
                                snapshot.dayNumber
                            ).copy(sessionType = snapshot.sessionType)
                        }
                    }.getOrElse {
                        RunningProgramManager.getPlanForProgram("road_to_5k", snapshot.weekNumber, snapshot.dayNumber)
                    }
                    activePlan = restoredPlan
                    autoSavedSessionId = snapshot.sessionId
                    autoSavedSessionTimestamp = snapshot.startTimestampMs
                    selectedDayNumberForSession = snapshot.dayNumber
                    selectedEnvironment = snapshot.environment
                    isIndoor = (snapshot.environment == "TREADMILL")
                    isGpsEnabled = (snapshot.environment == "OUTDOOR")
                    isGentleModeSession = snapshot.isGentleMode
                    completedDurationSec = snapshot.elapsedSec
                    measuredDistanceMeters = snapshot.distanceMeters
                    completedMainRunDurationSec = snapshot.mainRunDurationSec
                    completedMainRunDistanceMeters = snapshot.mainRunDistanceMeters
                    completedRecordedSplits = snapshot.kmSplitsJson.toRecordedKmSplits()
                    completedHrTimelineStr = snapshot.hrTimeline ?: ""
                    completedRoutePointsJson = snapshot.routePointsJson
                    completedSkippedIndices = snapshot.skippedIndices
                    wasSessionAutoSaved = false
                    showSummaryDialog = true
                    Toast.makeText(
                        context,
                        "Treino recuperado intacto! Confirme os dados abaixo para salvar.",
                        Toast.LENGTH_LONG
                    ).show()
                },
                onRecovered = { recoveredSession ->
                    viewModel.saveRunningSession(recoveredSession)
                    resetRunModeSelectionToDefault()
                    Toast.makeText(
                        context,
                        "Treino anterior recuperado e salvo no Histórico!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }

    val currentProgress = remember(runningHistory) {
        RunningProgramManager.calculateCurrentProgress(runningHistory)
    }
    val manualPlanOverride by viewModel.manualPlanDayOverride.collectAsState()
    val effectivePlanWeek = manualPlanOverride?.first ?: currentProgress.weekNumber
    val effectivePlanDay = manualPlanOverride?.second ?: currentProgress.dayNumber

    var selectedWeek by rememberSaveable(effectivePlanWeek) { mutableIntStateOf(effectivePlanWeek) }
    var selectedDay by rememberSaveable(effectivePlanDay) { mutableIntStateOf(effectivePlanDay) }
    var recentSessionToDelete by remember { mutableStateOf<RunningSession?>(null) }

    if (isHUDActive && activePlan != null) {
        val defaultShoeNameForHud = remember(runningShoes) {
            val activeShoe = runningShoes.firstOrNull { it.isDefault && !it.isRetired }
                ?: runningShoes.firstOrNull { !it.isRetired }
            activeShoe?.fullDisplayName() ?: ""
        }
        RunningHUD(
            plan = activePlan!!,
            dayNumber = selectedDayNumberForSession,
            sessionIdForCheckpoint = autoSavedSessionId ?: "auto_checkpoint_session",
            sessionStartTimestampMs = autoSavedSessionTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis(),
            defaultShoeName = defaultShoeNameForHud,
            environment = selectedEnvironment,
            baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            athleteAge = userProfile.idade.takeIf { it in 10..100 },
            calibratedMaxHrBpm = userProfile.fcMaxCalibradaBpm,
            calibratedLt1Bpm = userProfile.limiarLt1Bpm,
            calibratedLt2Bpm = userProfile.limiarLt2Bpm,
            isGentleMode = isGentleModeSession,
            coachVoiceEnabled = coachVoiceEnabled,
            hudFaceStyle = runHudFaceStyle,
            onEnvironmentChanged = { newEnv ->
                selectedEnvironment = newEnv
                isIndoor = (newEnv == "TREADMILL")
                isGpsEnabled = (newEnv == "OUTDOOR")
                if (newEnv == "OUTDOOR") {
                    if (RunTracker.hasLocationPermission(context) && !needsActivityRecognitionRequest()) {
                        if (!startOutdoorService(autoSavedSessionId, resetMetrics = false)) {
                            isHUDActive = false
                        }
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            hasRequestedActivityRecognitionOnce = true
                        }
                        com.example.MainActivity.markIntentionalExternalNavigation()
                        workoutStartLocationPermissionLauncher.launch(buildRunStartPermissions())
                    }
                } else {
                    stopOutdoorService()
                }
            },
            onFinishSession = { duration, skippedIndices, mainDur, mainDist, recSplits, hrStr ->
                val rawGpsMeters = runTrackState.distanceMeters
                val fallbackDistMeters = RunTracker.estimateFallbackDistanceMeters(
                    plan = activePlan,
                    durationSec = duration,
                    skippedIndices = skippedIndices,
                    baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm
                )
                // Proíbe invenção de distância em modo AR LIVRE (OUTDOOR): se o GPS marcou 0m, exibe 0,00 km honestamente!
                val effectiveInitialDistMeters = if (selectedEnvironment == "OUTDOOR") {
                    rawGpsMeters
                } else {
                    when {
                        rawGpsMeters >= 50 -> rawGpsMeters
                        duration >= 60 -> fallbackDistMeters
                        else -> rawGpsMeters
                    }
                }
                val effectiveInitialMainDist = if (selectedEnvironment == "OUTDOOR" && rawGpsMeters <= 0) {
                    0
                } else {
                    mainDist
                }

                val finalSplitsForSummary = if (effectiveInitialDistMeters > 0) recSplits else emptyList()
                val routeJson = if (RunTracker.recordedPoints.isNotEmpty() && effectiveInitialDistMeters > 0) {
                    RunTracker.getRoutePointsJson()
                } else null
                val blockLogsJson = RunTracker.getBlockUnintendedWalkJson()

                completedDurationSec = duration
                completedSkippedIndices = skippedIndices
                completedMainRunDurationSec = mainDur
                completedMainRunDistanceMeters = effectiveInitialMainDist
                completedRecordedSplits = finalSplitsForSummary
                completedHrTimelineStr = hrStr
                completedRoutePointsJson = routeJson
                measuredDistanceMeters = effectiveInitialDistMeters

                // TRAVA DE SEGURANÇA DA PLANILHA & ORDEM SEGURA DE DESLIGAMENTO:
                // 1) Persiste IMEDIATAMENTE o snapshot completo em disco com pendingSummarySave = true ANTES de parar o serviço!
                // 2) JAMAIS apaga o checkpoint aqui; a limpeza ocorre exclusivamente após confirmar "Salvar" ou "Descartar Treino".
                wasSessionAutoSaved = false
                runCatching {
                    RunTracker.saveActiveWorkoutCheckpoint(
                        context = context,
                        sessionId = autoSavedSessionId ?: UUID.randomUUID().toString().also { autoSavedSessionId = it },
                        startTimestampMs = autoSavedSessionTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        weekNumber = activePlan?.weekNumber ?: 1,
                        dayNumber = selectedDayNumberForSession,
                        sessionType = activePlan?.sessionType ?: "INTERVAL",
                        environment = selectedEnvironment,
                        isGentleMode = isGentleModeSession,
                        shoeName = defaultShoeNameForHud,
                        elapsedSec = duration.coerceAtLeast(1),
                        distanceMeters = effectiveInitialDistMeters,
                        fallbackEstimatedMeters = fallbackDistMeters,
                        mainRunDurationSec = mainDur,
                        mainRunDistanceMeters = effectiveInitialMainDist,
                        routePointsJson = routeJson,
                        kmSplitsJson = if (finalSplitsForSummary.isNotEmpty()) finalSplitsForSummary.toJsonString() else null,
                        hrTimeline = hrStr,
                        workoutBlockLogsJson = blockLogsJson,
                        skippedIndices = skippedIndices,
                        pendingSummarySave = true,
                        forceImmediateSave = true
                    )
                }

                runCatching { stopOutdoorService() }
                runCatching { RunTracker.stop() }
                isHUDActive = false
                showSummaryDialog = true
            },
            onCancelSession = {
                stopOutdoorService()
                RunTracker.clearActiveWorkoutCheckpoint(context)
                RunTracker.reset()
                resetRunModeSelectionToDefault()
                autoSavedSessionId = null
                isHUDActive = false
                activePlan = null
                isGentleModeSession = false
            }
        )
    } else {
        val selectedProgramId by viewModel.selectedRunningProgramId.collectAsState()
        val currentAppMode by viewModel.appMode.collectAsState()
        val fatigueAdvisoryState by viewModel.fatigueAdvisoryState.collectAsState()
        val currentProgramInfo = remember(selectedProgramId) {
            RunningProgramManager.getProgramById(selectedProgramId)
        }
        val condensedFontFamily = remember {
            FontFamily(
                android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)
            )
        }
        var includeWarmupWithStrides by rememberSaveable { mutableStateOf(false) }
        val activeSelectedPlan = remember(
            selectedProgramId,
            selectedWeek,
            selectedDay,
            isTrack400mSelected,
            includeWarmupWithStrides,
            selectedRxWorkout,
            runnerCalibration
        ) {
            val basePlan = when {
                selectedRxWorkout != null -> {
                    selectedRxWorkout.toRunningWorkoutPlan(runnerCalibration)
                }
                selectedProgramId == "tiros_10x400m" -> {
                    RunningProgramManager.getPlanForProgram("tiros_10x400m", selectedWeek, selectedDay)
                }
                isTrack400mSelected -> {
                    RunningProgramManager.getTrack400mPlan(weekNumber = selectedWeek)
                }
                else -> {
                    RunningProgramManager.getPlanForProgram(selectedProgramId, selectedWeek, selectedDay)
                }
            }
            RunningProgramManager.applyWarmupWithStrides(basePlan, includeWarmupWithStrides)
        }

        com.example.ui.components.ProvideRunFontScale {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RunColors.bg)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 72.dp)
                ) {
                    // A. Top bar (~56dp)
                    item {
                        RunningModuleTopBar(
                            currentAppMode = currentAppMode,
                            runTrackState = runTrackState,
                            hrConnectionState = hrConnectionState,
                            currentBpm = currentBpm,
                            isDailyReminderEnabled = isDailyReminderEnabled,
                            coachVoiceEnabled = coachVoiceEnabled,
                            onSelectAppMode = { viewModel.setAppMode(it) },
                            onOpenGpsStatusDialog = { showGpsStatusDialog = true },
                            onOpenHrPairingSheet = { requestBlePermissionsAndOpenSheet() },
                            onOpenReminderConfigDialog = { showReminderConfigDialog = true },
                            onOpenHybridCoachModal = { showHybridCoachModal = true }
                        )
                    }

                    // B. Card do treino do dia (com Banner Proativo de Supercompensação integrado)
                    item {
                        val warmupBlock = activeSelectedPlan.blocks.firstOrNull { it.type == RunningBlockType.WARMUP }
                        val cooldownBlock = activeSelectedPlan.blocks.lastOrNull { it.type == RunningBlockType.COOL_DOWN }
                        val middleBlocks = activeSelectedPlan.blocks.filter {
                            it.type == RunningBlockType.RUN || it.type == RunningBlockType.WALK
                        }
                        val warmupMins = (warmupBlock?.durationSec ?: 300) / 60
                        val cooldownMins = (cooldownBlock?.durationSec ?: 300) / 60
                        val middleTotalSec = middleBlocks.sumOf { it.durationSec }
                        val middleMinsLabel = RunningProgramManager.formatDurationMin(middleTotalSec)

                        val middleSummaryText = remember(middleBlocks) {
                            RunningProgramManager.formatMiddleBlocksSummary(middleBlocks)
                        }

                        LaunchedEffect(selectedWeek, selectedDay, currentProgramInfo.title, middleSummaryText, runningHistory) {
                            com.example.services.RunningDailyReminderManager.syncWorkoutContextAndSchedule(
                                context = context,
                                weekNumber = selectedWeek,
                                dayNumber = selectedDay,
                                programTitle = currentProgramInfo.title,
                                workoutSummary = middleSummaryText,
                                sessions = runningHistory
                            )
                        }

                        val isDayCompleted = remember(runningHistory, selectedWeek, selectedDay) {
                            runningHistory.any { it.weekNumber == selectedWeek && it.dayNumber == selectedDay && !it.isGentleMode }
                        }

                        var showWorkoutStepByStepExplainer by rememberSaveable { mutableStateOf(false) }

                        if (showWorkoutStepByStepExplainer) {
                            val planForExplainer = selectedFreeRaceMode?.let {
                                RunningProgramManager.getFreeOrRacePlan(it)
                            } ?: activeSelectedPlan
                            WorkoutStepByStepExplainerDialog(
                                plan = planForExplainer,
                                weekNumber = selectedWeek,
                                dayNumber = selectedDay,
                                programTitle = currentProgramInfo.title,
                                freeRaceMode = selectedFreeRaceMode,
                                isTrack400mMode = isTrack400mSelected,
                                onDismiss = {
                                    showWorkoutStepByStepExplainer = false
                                    AudioSynth.playTickSound()
                                },
                                onStartWorkoutNow = {
                                    showWorkoutStepByStepExplainer = false
                                    val chosenFreeRace = selectedFreeRaceMode
                                    if (chosenFreeRace != null) {
                                        val freePlan = RunningProgramManager.getFreeOrRacePlan(chosenFreeRace)
                                        activePlan = freePlan
                                        selectedDayNumberForSession = 1
                                        isIndoor = false
                                        isGpsEnabled = true
                                        isGentleModeSession = false
                                        selectedEnvironment = "OUTDOOR"
                                        showPreRunCheckInDialog = false
                                        viewModel.setActivePreRunCheckIn(null)
                                        AudioSynth.playTickSound()
                                        triggerWorkoutStartWithAutoGps(
                                            env = "OUTDOOR",
                                            gentle = false,
                                            freeRaceMode = chosenFreeRace,
                                            sessionType = freePlan.sessionType,
                                            plan = freePlan,
                                            programId = selectedProgramId
                                        )
                                    } else {
                                        activePlan = activeSelectedPlan
                                        selectedDayNumberForSession = selectedDay
                                        AudioSynth.playTickSound()
                                        val targetEnv = if (isIndoor) "TREADMILL" else "OUTDOOR"
                                        triggerWorkoutStartWithAutoGps(
                                            env = targetEnv,
                                            gentle = isGentleModeSession,
                                            freeRaceMode = null,
                                            sessionType = activeSelectedPlan.sessionType,
                                            plan = activeSelectedPlan,
                                            programId = selectedProgramId
                                        )
                                    }
                                },
                                onOpenRecoveryDialog = {
                                    showWorkoutStepByStepExplainer = false
                                    showRecoverCompletedWorkoutDialog = true
                                    AudioSynth.playTickSound()
                                }
                            )
                        }

                        RunningDailyWorkoutCard(
                            activeSelectedPlan = activeSelectedPlan,
                            warmupMins = warmupMins,
                            cooldownMins = cooldownMins,
                            middleMinsLabel = middleMinsLabel,
                            middleSummaryText = middleSummaryText,
                            isDayCompleted = isDayCompleted,
                            fatigueAdvisoryState = fatigueAdvisoryState,
                            selectedFreeRaceMode = selectedFreeRaceMode,
                            isTrack400mSelected = isTrack400mSelected,
                            selectedWeek = selectedWeek,
                            selectedDay = selectedDay,
                            baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
                            onAcceptFatigueRest = { viewModel.acceptFatigueRestDay() },
                            onOverrideFatigueTrain = { viewModel.overrideFatigueAndTrain() },
                            onOpenExplainer = { showWorkoutStepByStepExplainer = true },
                            onPrevDay = {
                                if (selectedDay > 1) {
                                    selectedDay--
                                } else if (selectedWeek > 1) {
                                    selectedWeek--
                                    selectedDay = 3
                                }
                                viewModel.setManualPlanDayOverride(selectedWeek, selectedDay)
                                AudioSynth.playTickSound()
                            },
                            onNextDay = {
                                if (selectedDay < 3) {
                                    selectedDay++
                                } else if (selectedWeek < 10) {
                                    selectedWeek++
                                    selectedDay = 1
                                }
                                viewModel.setManualPlanDayOverride(selectedWeek, selectedDay)
                                AudioSynth.playTickSound()
                            }
                        )
                    }

                    // C, D, E & F. Chip Resumo + Música, Botão START, Métricas Globais e Atividades Recentes
                    item {
                        var showRunConfigDialog by rememberSaveable { mutableStateOf(false) }

                        val totalDistMeters = runningHistory.sumOf { it.distanceMeters }
                        val totalKm = totalDistMeters / 1000f
                        val totalKmDisplay = if (runningHistory.isEmpty()) "0,0" else String.format(Locale.US, "%.1f", totalKm).replace('.', ',')

                        val totalSec = runningHistory.sumOf { it.durationSec }
                        val hrs = totalSec / 3600
                        val mins = (totalSec % 3600) / 60
                        val secs = totalSec % 60
                        val totalTimeDisplay = if (runningHistory.isEmpty()) "00:00:00" else String.format("%02d:%02d:%02d", hrs, mins, secs)

                        val modalitySummaryLabel = when {
                            selectedFreeRaceMode == com.example.engine.FreeRunRaceMode.FREE_RUN -> "Corrida Livre"
                            selectedFreeRaceMode == com.example.engine.FreeRunRaceMode.RACE_5K -> "Meta 5K"
                            selectedFreeRaceMode == com.example.engine.FreeRunRaceMode.RACE_10K -> "Meta 10K"
                            selectedRxWorkout != null -> selectedRxWorkout.code
                            isTrack400mSelected -> "Pista 400m"
                            else -> "Planilha"
                        }
                        val isTrack400mCalibrationOn = runTrackState.isTrack400mCalibrationEnabled || isTrack400mSelected
                        val envSummaryLabel = when {
                            isGentleModeSession -> "Modo Leve"
                            isIndoor || selectedEnvironment == "TREADMILL" -> "Esteira"
                            isTrack400mCalibrationOn -> "Pista 400m"
                            else -> "Ar Livre"
                        }
                        val warmupSuffix = if (includeWarmupWithStrides && selectedFreeRaceMode == null) " • +Aquec." else ""

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RunColors.bg),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val screenWidth = maxWidth
                            val buttonDiameter = (screenWidth * 0.62f).coerceIn(196.dp, 290.dp)

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    RunningStartQuickControlsRow(
                                        modalitySummaryLabel = modalitySummaryLabel,
                                        envSummaryLabel = envSummaryLabel,
                                        warmupSuffix = warmupSuffix,
                                        isTrack400mCalibrationOn = isTrack400mCalibrationOn,
                                        onOpenRunConfigDialog = { showRunConfigDialog = true },
                                        onToggleTrack400mCalibration = {
                                            AudioSynth.playTickSound()
                                            val nextTrackMode = !isTrack400mCalibrationOn
                                            RunTracker.setTrack400mCalibrationMode(nextTrackMode)
                                            if (nextTrackMode) {
                                                isIndoor = false
                                                isGpsEnabled = true
                                                selectedEnvironment = "OUTDOOR"
                                            }
                                        }
                                    )

                                    if (showRunConfigDialog) {
                                        RunningConfigModalDialog(
                                            initialFreeRaceMode = selectedFreeRaceMode,
                                            initialTrack400mSelected = isTrack400mSelected,
                                            initialRxWorkoutCode = selectedRxWorkoutCode,
                                            initialWeek = selectedWeek,
                                            initialDay = selectedDay,
                                            initialIsIndoor = isIndoor,
                                            initialIsGpsEnabled = isGpsEnabled,
                                            initialIsGentleMode = isGentleModeSession,
                                            initialEnvironment = selectedEnvironment,
                                            initialTrack400mCalibration = isTrack400mCalibrationOn,
                                            initialIncludeWarmupWithStrides = includeWarmupWithStrides,
                                            selectedProgramId = selectedProgramId,
                                            anamnesisProfile = anamnesisProfile,
                                            runnerCalibration = runnerCalibration,
                                            onDismiss = { showRunConfigDialog = false },
                                            onOpenRxLibraryModal = {
                                                showRunConfigDialog = false
                                                showRxWorkoutLibraryModal = true
                                            },
                                            onOpenAnamnesisModal = {
                                                showRunConfigDialog = false
                                                showAnamnesisModal = true
                                            },
                                            onConfirmSelection = { result ->
                                                applyRunModeSelection(
                                                    freeRaceMode = result.freeRaceMode,
                                                    track400m = result.track400mSelected,
                                                    rxCode = result.rxWorkoutCode
                                                )
                                                isIndoor = result.isIndoor
                                                isGpsEnabled = result.isGpsEnabled
                                                isGentleModeSession = result.isGentleMode
                                                selectedEnvironment = result.environment
                                                includeWarmupWithStrides = result.includeWarmupWithStrides
                                                RunTracker.setTrack400mCalibrationMode(result.track400mCalibration)

                                                if (result.week != selectedWeek || result.day != selectedDay) {
                                                    selectedWeek = result.week
                                                    selectedDay = result.day
                                                    if (result.freeRaceMode == null && !result.track400mSelected && result.rxWorkoutCode == null) {
                                                        viewModel.setManualPlanDayOverride(result.week, result.day)
                                                    }
                                                }

                                                if (result.activateRunToMaintain) {
                                                    viewModel.selectRunningProgram("run_to_maintain")
                                                    val updated = anamnesisProfile.copy(
                                                        goal = com.example.ui.components.RunnerGoalOption.GOAL_MAINTAIN,
                                                        availableDaysPerWeek = 3,
                                                        isConfigured = true
                                                    )
                                                    com.example.ui.components.RunnerAnamnesisManager.saveProfile(context, updated)
                                                    anamnesisVersion++
                                                    Toast.makeText(
                                                        context,
                                                        "Modo Run to Maintain ativado (3x/semana integrado à Musculação)",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }

                                                val confirmedFreeRace = result.freeRaceMode
                                                if (confirmedFreeRace != null) {
                                                    activePlan = RunningProgramManager.getFreeOrRacePlan(confirmedFreeRace)
                                                    showPreRunCheckInDialog = false
                                                    viewModel.setActivePreRunCheckIn(null)
                                                }

                                                showRunConfigDialog = false
                                                AudioSynth.playTickSound()
                                            }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    RunningStartButtonOrb(
                                        buttonDiameter = buttonDiameter,
                                        selectedFreeRaceMode = selectedFreeRaceMode,
                                        selectedRxWorkout = selectedRxWorkout,
                                        isTrack400mSelected = isTrack400mSelected,
                                        selectedWeek = selectedWeek,
                                        selectedDay = selectedDay,
                                        condensedFontFamily = condensedFontFamily,
                                        startTextColor = START_TEXT_COLOR,
                                        onStartClick = {
                                            val chosenFreeRace = selectedFreeRaceMode
                                            if (chosenFreeRace != null) {
                                                val freePlan = RunningProgramManager.getFreeOrRacePlan(chosenFreeRace)
                                                activePlan = freePlan
                                                selectedDayNumberForSession = 1
                                                isIndoor = false
                                                isGpsEnabled = true
                                                isGentleModeSession = false
                                                selectedEnvironment = "OUTDOOR"
                                                showPreRunCheckInDialog = false
                                                viewModel.setActivePreRunCheckIn(null)
                                                AudioSynth.playTickSound()
                                                triggerWorkoutStartWithAutoGps(
                                                    env = "OUTDOOR",
                                                    gentle = false,
                                                    freeRaceMode = chosenFreeRace,
                                                    sessionType = freePlan.sessionType,
                                                    plan = freePlan,
                                                    programId = selectedProgramId
                                                )
                                            } else {
                                                activePlan = activeSelectedPlan
                                                selectedDayNumberForSession = selectedDay
                                                AudioSynth.playTickSound()
                                                val targetEnv = if (isIndoor) "TREADMILL" else "OUTDOOR"
                                                triggerWorkoutStartWithAutoGps(
                                                    env = targetEnv,
                                                    gentle = isGentleModeSession,
                                                    freeRaceMode = null,
                                                    sessionType = activeSelectedPlan.sessionType,
                                                    plan = activeSelectedPlan,
                                                    programId = selectedProgramId
                                                )
                                            }
                                        }
                                    )

                                    Spacer(modifier = Modifier.height(18.dp))

                                    RunningGlobalMetricsAndRecentSection(
                                        runningHistory = runningHistory,
                                        officialRaces = officialRaces,
                                        totalKmDisplay = totalKmDisplay,
                                        totalTimeDisplay = totalTimeDisplay,
                                        condensedFontFamily = condensedFontFamily,
                                        onOpenRecoverCompletedWorkout = { showRecoverCompletedWorkoutDialog = true },
                                        onSelectSessionDetail = { session ->
                                            viewModel.selectedDetailSession.value = session
                                            viewModel.selectedShareSession.value = session
                                            AudioSynth.playTickSound()
                                            viewModel.navigateToScreen(AppScreen.RUNNING_DETAIL)
                                        },
                                        onRequestDeleteSession = { session ->
                                            recentSessionToDelete = session
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet: Seletor de Ambiente (Ao Ar Livre vs Na Esteira vs Modo Leve)
    if (showEnvironmentSheet && activePlan != null) {
        RunningEnvironmentBottomSheet(
            onConfirm = { env, gentle ->
                triggerWorkoutStartWithAutoGps(
                    env = env,
                    gentle = gentle,
                    freeRaceMode = selectedFreeRaceMode,
                    sessionType = activePlan?.sessionType,
                    plan = activePlan,
                    programId = viewModel.selectedRunningProgramId.value
                )
            },
            onDismiss = { showEnvironmentSheet = false }
        )
    }

    // Alerta Imediato quando a Localização/GPS do Sistema está Desligada na Barra do Android
    if (showSystemGpsDisabledDialog) {
        RunningSystemGpsDisabledDialog(
            onActivateLocationSettings = {
                AudioSynth.playTickSound()
                pendingAutoStartAfterGpsSettings = true
                com.example.MainActivity.markIntentionalExternalNavigation(30_000L)
                runCatching {
                    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }.onFailure {
                    Toast.makeText(context, "Ative a localização na barra superior do Android", Toast.LENGTH_LONG).show()
                }
            },
            onCancel = {
                showSystemGpsDisabledDialog = false
                pendingAutoStartAfterGpsSettings = false
            },
            onStartWithoutGps = {
                showSystemGpsDisabledDialog = false
                pendingAutoStartAfterGpsSettings = false
                isHUDActive = true
            }
        )
    }

    // Dialogo unico explicativo para isencao de otimizacao de bateria (evita corte de GPS com tela apagada)
    if (showBatteryOptPromptDialog) {
        RunningBatteryOptimizationDialog(
            onAllowBackground = {
                AudioSynth.playTickSound()
                com.example.utils.BatteryOptimizationHelper.markPromptHandled(context)
                showBatteryOptPromptDialog = false
                val openedSettings = com.example.utils.BatteryOptimizationHelper.requestIgnoreBatteryOptimizationsSafely(context)
                if (openedSettings) {
                    pendingAutoStartAfterBatteryOpt = true
                } else {
                    pendingAutoStartAfterBatteryOpt = false
                    proceedStartOutdoorWorkoutNow()
                }
            },
            onContinueAnyway = {
                AudioSynth.playTickSound()
                com.example.utils.BatteryOptimizationHelper.markPromptHandled(context)
                showBatteryOptPromptDialog = false
                pendingAutoStartAfterBatteryOpt = false
                proceedStartOutdoorWorkoutNow()
            }
        )
    }

    val paceCalibrationMode by viewModel.paceCalibrationMode.collectAsState()
    val lastPaceCalibrationTimestamp by viewModel.lastPaceCalibrationTimestamp.collectAsState()
    val runningPaceAnalysis = remember(
        runningHistory,
        userProfile.idade,
        userProfile.baselinePaceMinPerKm,
        lastPaceCalibrationTimestamp,
        paceCalibrationMode
    ) {
        RunningProgramManager.analyzeRealPaceCalibration(
            history = runningHistory,
            userAge = userProfile.idade,
            currentBaselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            lastCalibrationTimestamp = lastPaceCalibrationTimestamp,
            calibrationMode = paceCalibrationMode
        )
    }

    // Bottom Sheet: Calibração de Ritmo (5 km)
    if (showPaceOnboardingSheet) {
        RunningPaceOnboardingBottomSheet(
            onConfirm = { baselinePace ->
                viewModel.saveRunnerBaselinePace(baselinePace)
                hasDismissedPaceOnboarding = true
                showPaceOnboardingSheet = false
            },
            onDismiss = {
                hasDismissedPaceOnboarding = true
                showPaceOnboardingSheet = false
            },
            currentBaselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            paceAnalysis = runningPaceAnalysis,
            isAutoCalibrationEnabled = paceCalibrationMode == com.example.engine.PaceCalibrationMode.AUTO_14_DAYS,
            onToggleAutoCalibration = { enabled ->
                viewModel.setPaceAutoCalibrationEnabled(enabled)
            }
        )
    }

    // Modal: Anamnese e Calibração Fisiológica (VAM, LT2, Zonas Z1-Z5 e Projeção de Prova)
    if (showAnamnesisModal) {
        com.example.ui.components.RunnerAnamnesisModal(
            initialProfile = anamnesisProfile,
            athleteAge = userProfile.idade,
            runningHistory = runningHistory,
            baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            calibratedMaxHrBpm = userProfile.fcMaxCalibradaBpm,
            onSaveProfile = { savedProfile, newBaselinePaceMin, recommendedProgramId ->
                com.example.ui.components.RunnerAnamnesisManager.saveProfile(context, savedProfile)
                viewModel.saveRunnerBaselinePace(newBaselinePaceMin)
                if (savedProfile.goal == com.example.ui.components.RunnerGoalOption.GOAL_MAINTAIN) {
                    viewModel.selectRunningProgram("run_to_maintain")
                } else {
                    viewModel.selectRunningProgram(recommendedProgramId)
                }
                anamnesisVersion++
                showAnamnesisModal = false
                Toast.makeText(
                    context,
                    "Perfil calibrado! Limiar LT2 atualizado.",
                    Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = {
                showAnamnesisModal = false
            }
        )
    }

    // Modal: Biblioteca Oficial de Treinos Estruturados (RX-PRO)
    if (showRxWorkoutLibraryModal) {
        com.example.ui.components.RxProWorkoutLibraryModal(
            calibration = runnerCalibration,
            selectedRxCode = selectedRxWorkoutCode,
            onSelectRxWorkout = { rxWorkout ->
                applyRunModeSelection(
                    freeRaceMode = null,
                    track400m = false,
                    rxCode = rxWorkout.code
                )
                showRxWorkoutLibraryModal = false
                Toast.makeText(
                    context,
                    "Treino ${rxWorkout.code} carregado no painel! Toque em START para iniciar.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSelectStandardProgramCatalog = {
                showRxWorkoutLibraryModal = false
                viewModel.showRunningProgramsCatalog.value = true
            },
            onDismiss = {
                showRxWorkoutLibraryModal = false
            }
        )
    }

    // Bottom Sheet: Gestão de Revezamento de Tênis
    if (showShoesBottomSheet) {
        RunningShoesBottomSheet(
            shoes = runningShoes,
            onAddShoe = { viewModel.addRunningShoe(it) },
            onUpdateShoe = { viewModel.updateRunningShoe(it) },
            onSetDefault = { viewModel.setDefaultRunningShoe(it) },
            onRetireShoe = { viewModel.retireRunningShoe(it) },
            onDeleteShoe = { viewModel.deleteRunningShoe(it) },
            onDismiss = { showShoesBottomSheet = false }
        )
    }

    // Modal do Botão "Coach" (Topo da Tela): Consolidação de Carga Híbrida & Polimento TAF + Voz do Coach
    if (showHybridCoachModal) {
        val hybridCoachSummary = remember(runningHistory, gymWorkoutSessions, upcomingRaces, activePreRunCheckIn) {
            com.example.engine.HybridLoadCoachEngine.evaluateHybridState(
                runningSessions = runningHistory,
                gymSessions = gymWorkoutSessions,
                upcomingRaces = upcomingRaces,
                activePreRunCheckIn = activePreRunCheckIn
            )
        }
        com.example.ui.components.HybridCoachModalDialog(
            summary = hybridCoachSummary,
            coachVoiceEnabled = coachVoiceEnabled,
            onToggleCoachVoice = { newVoice ->
                viewModel.setCoachVoiceEnabled(newVoice)
                AudioSynth.playTickSound()
                val msg = if (newVoice) "Orientação de voz do Coach ativada" else "Voz do Coach desativada"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onQuickSetTafDay = { dayOfNov ->
                val cal = java.util.Calendar.getInstance().apply {
                    timeInMillis = hybridCoachSummary.targetRaceEvent.raceDateMillis
                    set(java.util.Calendar.YEAR, 2026)
                    set(java.util.Calendar.MONTH, java.util.Calendar.NOVEMBER)
                    set(java.util.Calendar.DAY_OF_MONTH, dayOfNov)
                }
                val updatedEvent = hybridCoachSummary.targetRaceEvent.copy(
                    raceDateMillis = cal.timeInMillis
                )
                viewModel.saveUpcomingRaceEvent(updatedEvent)
                AudioSynth.playTickSound()
                Toast.makeText(
                    context,
                    "Data do ${updatedEvent.raceName} ajustada para $dayOfNov/11/2026!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenPlanningTafTab = {
                viewModel.runningPlanningSubTab.value = 1
                viewModel.navigateToScreen(com.example.ui.viewmodel.AppScreen.WORKOUTS)
            },
            onDismiss = { showHybridCoachModal = false }
        )
    }

    // Modal: Configuração do Lembrete Diário de Corrida (Regra 8)
    if (showReminderConfigDialog) {
        RunningDailyReminderConfigDialog(
            runningHistory = runningHistory,
            isDailyReminderEnabled = isDailyReminderEnabled,
            dailyReminderHour = dailyReminderHour,
            onToggleEnabled = { enabled ->
                isDailyReminderEnabled = enabled
                com.example.services.RunningDailyReminderManager.setReminderConfig(
                    context = context,
                    enabled = enabled,
                    hourOfDay = dailyReminderHour,
                    minute = dailyReminderMinute
                )
            },
            onSelectHour = { h ->
                dailyReminderHour = h
                dailyReminderMinute = 0
                com.example.services.RunningDailyReminderManager.setReminderConfig(
                    context = context,
                    enabled = isDailyReminderEnabled,
                    hourOfDay = h,
                    minute = 0
                )
                AudioSynth.playTickSound()
            },
            onDismiss = { showReminderConfigDialog = false }
        )
    }

    // Modal Largo com Scroll Completo: Catálogo de Programas e Treinos de Corrida (Coach)
    val showCatalogSheet by viewModel.showRunningProgramsCatalog.collectAsState()
    val currentCatalogProgramId by viewModel.selectedRunningProgramId.collectAsState()
    if (showCatalogSheet) {
        RunningProgramsCatalogDialog(
            currentCatalogProgramId = currentCatalogProgramId,
            onSelectProgram = { prog ->
                if (prog.id == "free_regenerative") {
                    applyRunModeSelection(
                        freeRaceMode = null,
                        track400m = false,
                        rxCode = null
                    )
                    showPreRunCheckInDialog = false
                    viewModel.setActivePreRunCheckIn(null)
                } else {
                    applyRunModeSelection(
                        freeRaceMode = null,
                        track400m = (prog.id == "fartlek_intervals" || prog.id == "tiros_10x400m"),
                        rxCode = null
                    )
                }
                viewModel.selectRunningProgram(prog.id)
                viewModel.showRunningProgramsCatalog.value = false
                AudioSynth.playTickSound()
            },
            onDismiss = { viewModel.showRunningProgramsCatalog.value = false }
        )
    }

    // Modal de Status do GPS
    if (showGpsStatusDialog) {
        RunningGpsStatusDialog(
            runTrackState = runTrackState,
            onRequestLocationPermission = {
                showGpsStatusDialog = false
                gpsDialogPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onDismiss = { showGpsStatusDialog = false }
        )
    }

    // Modal Rápido Pré-Corrida: "Prontidão Expressa" (apenas treinos estruturados; bloqueado em Corrida Livre/Prova)
    if (showPreRunCheckInDialog) {
        val planRef = activePlan
        val preRunTitle = remember(planRef, selectedDayNumberForSession, isGentleModeSession) {
            if (planRef != null) {
                RunningProgramManager.getDisplayTitleForSessionType(
                    sessionType = planRef.sessionType,
                    isGentleMode = isGentleModeSession,
                    weekNumber = planRef.weekNumber,
                    dayNumber = selectedDayNumberForSession
                )
            } else {
                "Sessão de Corrida"
            }
        }
        val canShowPreRunDialog = RunningProgramManager.shouldShowPreRunAnamnesis(
            freeRaceMode = selectedFreeRaceMode,
            sessionType = planRef?.sessionType,
            planTitle = planRef?.title,
            displayTitle = preRunTitle,
            weekNumber = planRef?.weekNumber,
            programId = currentCatalogProgramId
        )
        if (canShowPreRunDialog) {
            PreRunExpressReadinessDialog(
                workoutTitle = preRunTitle,
                onSkipAndStart = { skippedCheckIn ->
                    viewModel.setActivePreRunCheckIn(skippedCheckIn)
                    showPreRunCheckInDialog = false
                    executeWorkoutStartWithAutoGps(env = pendingStartEnv, gentle = pendingStartGentle)
                },
                onConfirmAndStart = { completedCheckIn ->
                    viewModel.setActivePreRunCheckIn(completedCheckIn)
                    showPreRunCheckInDialog = false
                    executeWorkoutStartWithAutoGps(env = pendingStartEnv, gentle = pendingStartGentle)
                },
                onDismiss = {
                    showPreRunCheckInDialog = false
                }
            )
        } else {
            LaunchedEffect(Unit) {
                showPreRunCheckInDialog = false
            }
        }
    }

    // Modal de Resumo Pós-Corrida
    if (showSummaryDialog && activePlan != null) {
        RunningPostRunSummaryCoordinator(
            context = context,
            viewModel = viewModel,
            plan = activePlan!!,
            selectedDayNumberForSession = selectedDayNumberForSession,
            completedDurationSec = completedDurationSec,
            selectedEnvironment = selectedEnvironment,
            isGentleModeSession = isGentleModeSession,
            measuredDistanceMeters = measuredDistanceMeters,
            completedSkippedIndices = completedSkippedIndices,
            runningShoes = runningShoes,
            userProfile = userProfile,
            completedMainRunDurationSec = completedMainRunDurationSec,
            completedMainRunDistanceMeters = completedMainRunDistanceMeters,
            completedRecordedSplits = completedRecordedSplits,
            completedHrTimelineStr = completedHrTimelineStr,
            completedRoutePointsJson = completedRoutePointsJson,
            wasSessionAutoSaved = wasSessionAutoSaved,
            runningHistory = runningHistory,
            bleManager = bleManager,
            connectedDeviceName = connectedDeviceName,
            autoSavedSessionId = autoSavedSessionId,
            autoSavedSessionTimestamp = autoSavedSessionTimestamp,
            activePreRunCheckIn = activePreRunCheckIn,
            latestRpeCr10 = latestRpeCr10,
            latestSrpeLoadUa = latestSrpeLoadUa,
            latestExecutionAudit = latestExecutionAudit,
            selectedWeek = selectedWeek,
            selectedDay = selectedDay,
            onAnamnesisVersionIncrement = { anamnesisVersion++ },
            onUpdateScientificTelemetry = { rpeCr10Val, sRpeUaVal, auditVal ->
                latestRpeCr10 = rpeCr10Val
                latestSrpeLoadUa = sRpeUaVal
                latestExecutionAudit = auditVal
            },
            onSessionSavedCleanup = {
                RunTracker.reset()
                resetRunModeSelectionToDefault()
                autoSavedSessionId = null
                completedRoutePointsJson = null
                viewModel.setActivePreRunCheckIn(null)
                showSummaryDialog = false
                activePlan = null
                isGentleModeSession = false
            },
            onDiscardOrDismissCleanup = { _ ->
                RunTracker.clearActiveWorkoutCheckpoint(context)
                RunTracker.reset()
                resetRunModeSelectionToDefault()
                autoSavedSessionId = null
                completedRoutePointsJson = null
                viewModel.setActivePreRunCheckIn(null)
                showSummaryDialog = false
                activePlan = null
                isGentleModeSession = false
            }
        )
    }

    // Diálogo de confirmação para excluir treino direto da lista de "Atividades recentes" (restaurando o dia da planilha)
    recentSessionToDelete?.let { sessionToDelete ->
        RunningDeleteRecentSessionDialog(
            sessionToDelete = sessionToDelete,
            onConfirmDelete = {
                viewModel.deleteRunningSession(sessionToDelete.id)
                recentSessionToDelete = null
                Toast.makeText(
                    context,
                    "Treino excluído • Dia da planilha restaurado!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { recentSessionToDelete = null }
        )
    }

    // Modal de Registro / Recuperação de Treino Realizado da Planilha (ex: W1D3)
    if (showRecoverCompletedWorkoutDialog) {
        val currentProgId by viewModel.selectedRunningProgramId.collectAsState()
        val defaultShoeForRecover = remember(runningShoes) {
            val activeShoe = runningShoes.firstOrNull { it.isDefault && !it.isRetired }
                ?: runningShoes.firstOrNull { !it.isRetired }
            activeShoe?.fullDisplayName() ?: ""
        }
        com.example.ui.components.RecoverCompletedWorkoutDialog(
            programId = currentProgId,
            initialWeek = currentProgress.weekNumber,
            initialDay = currentProgress.dayNumber,
            baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
            defaultShoeName = defaultShoeForRecover,
            onDismiss = {
                showRecoverCompletedWorkoutDialog = false
                AudioSynth.playTickSound()
            },
            onConfirmRegister = { weekNum, dayNum, sessType, durSec, distM, env, shoe ->
                val avgPace = if (distM > 0) ((durSec * 1000) / distM) else 0
                val recoveredSession = RunningSession(
                    id = UUID.randomUUID().toString(),
                    date = System.currentTimeMillis(),
                    weekNumber = weekNum,
                    dayNumber = dayNum,
                    sessionType = sessType,
                    durationSec = durSec,
                    distanceMeters = distM,
                    avgPaceSecPerKm = avgPace,
                    rpe = 6,
                    notes = "Treino da planilha registrado concluído (S$weekNum·D$dayNum)",
                    environment = env,
                    painResponse = null,
                    isGentleMode = false,
                    shoeName = shoe.trim().ifBlank { null }
                )
                viewModel.saveRunningSession(recoveredSession)
                RunTracker.persistSessionDirectlyToDb(context, recoveredSession)
                com.example.services.RunningDailyReminderManager.markRunCompletedToday(context)
                showRecoverCompletedWorkoutDialog = false
                AudioSynth.playTickSound()
                Toast.makeText(
                    context,
                    "Semana $weekNum · Dia $dayNum salvo no Histórico!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Modal de Pareamento BLE
    if (showHrPairingSheet) {
        RunningBleHeartRatePairingSheet(
            bleManager = bleManager,
            hrConnectionState = hrConnectionState,
            currentBpm = currentBpm,
            connectedDeviceName = connectedDeviceName,
            isScanningBle = isScanningBle,
            discoveredDevices = discoveredDevices,
            onDismiss = { showHrPairingSheet = false }
        )
    }

    // Modal de Troféus & Provas Oficiais (PRs + Modo VS + Histórico de Provas)
    if (showOfficialRacesVaultDialog) {
        com.example.ui.components.OfficialRacesVaultDialog(
            officialRaces = officialRaces,
            runningSessions = runningHistory,
            runningShoes = runningShoes,
            userProfile = userProfile,
            onSaveRace = { record -> viewModel.saveOfficialRaceRecord(record) },
            onDeleteRace = { raceId -> viewModel.deleteOfficialRaceRecord(raceId) },
            onOpenLinkedSession = { targetSession ->
                showOfficialRacesVaultDialog = false
                viewModel.selectRunningDetailSession(targetSession)
                viewModel.navigateToScreen(AppScreen.RUNNING_DETAIL)
            },
            onDismiss = { showOfficialRacesVaultDialog = false }
        )
    }

    // Modal de Conversão 1-Toque ou Cadastro Manual de Prova Oficial
    if (showManualOfficialRaceDialog || sessionToSaveAsOfficialRace != null) {
        val targetSess = sessionToSaveAsOfficialRace
        val existingLinked = remember(officialRaces, targetSess?.id) {
            if (targetSess != null) officialRaces.firstOrNull { it.linkedRunSessionId == targetSess.id } else null
        }
        com.example.ui.components.SaveOfficialRaceDialog(
            initialSession = targetSess,
            existingRecord = existingLinked,
            userProfile = userProfile,
            availableShoes = runningShoes,
            onSave = { record ->
                viewModel.saveOfficialRaceRecord(record)
                showManualOfficialRaceDialog = false
                sessionToSaveAsOfficialRace = null
                Toast.makeText(
                    context,
                    "Prova oficial salva: ${record.raceName}!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = {
                showManualOfficialRaceDialog = false
                sessionToSaveAsOfficialRace = null
            }
        )
    }
}

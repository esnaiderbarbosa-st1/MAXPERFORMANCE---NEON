package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.RecordedKmSplit
import com.example.data.model.safeRoundToInt
import com.example.data.model.toJsonString
import com.example.data.model.toRecordedKmSplits
import com.example.engine.RunningBlock
import com.example.engine.RunningBlockType
import com.example.engine.RunningProgramManager
import com.example.engine.RunningWorkoutPlan
import com.example.services.HeartRateBleManager
import com.example.services.HrConnectionState
import com.example.services.RunTracker
import com.example.services.RunTrackerStatus
import com.example.services.RunningTrackingService
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RunningHUD(
    plan: RunningWorkoutPlan,
    dayNumber: Int = 1,
    sessionIdForCheckpoint: String = "auto_checkpoint_session",
    sessionStartTimestampMs: Long = 0L,
    defaultShoeName: String = "",
    environment: String = "OUTDOOR",
    baselinePaceMinPerKm: Float? = null,
    athleteAge: Int? = null,
    calibratedMaxHrBpm: Int? = null,
    calibratedLt1Bpm: Int? = null,
    calibratedLt2Bpm: Int? = null,
    isGentleMode: Boolean = false,
    coachVoiceEnabled: Boolean = true,
    hudFaceStyle: com.example.data.model.RunHudFaceStyle = com.example.data.model.RunHudFaceStyle.CLEAN_PRO,
    onEnvironmentChanged: (String) -> Unit = {},
    onFinishSession: (
        durationSec: Int,
        skippedIndices: Set<Int>,
        mainRunDurationSec: Int,
        mainRunDistanceMeters: Int,
        recordedSplits: List<RecordedKmSplit>,
        hrTimelineStr: String
    ) -> Unit,
    onCancelSession: () -> Unit
) {
    val context = LocalContext.current
    val bleManager = remember { HeartRateBleManager.getInstance(context) }

    var mainRunDurationSeconds by rememberSaveable { mutableIntStateOf(0) }
    var mainRunDistanceMeters by rememberSaveable { mutableIntStateOf(0) }
    var lastTrackedGpsMeters by rememberSaveable { mutableIntStateOf(0) }
    var savedSplitsJson by rememberSaveable { mutableStateOf("") }
    val liveRecordedSplits = remember {
        mutableStateListOf<RecordedKmSplit>().apply {
            if (savedSplitsJson.isNotBlank()) {
                addAll(savedSplitsJson.toRecordedKmSplits())
            }
        }
    }
    var lastSplitDistanceMeters by rememberSaveable { mutableIntStateOf(0) }
    var lastSplitElapsedSec by rememberSaveable { mutableIntStateOf(0) }
    val splitHrSamples = remember { mutableListOf<Int>() }

    // Escudo de Foco em 3 Camadas (Modo Munhequeira / Anti-Câmera Motorola)
    val activity = remember(context) {
        context as? android.app.Activity ?: (context as? android.content.ContextWrapper)?.baseContext as? android.app.Activity
    }
    var isWristLockActive by rememberSaveable { mutableStateOf(true) } // Habilitado por padrão na corrida
    var isScreenPinned by rememberSaveable { mutableStateOf(false) }
    var isSystemGpsProviderOn by remember { mutableStateOf(RunTracker.isSystemGpsEnabled(context)) }
    var hasAnnouncedSystemGpsOffInHud by rememberSaveable { mutableStateOf(false) }
    var isLiveMapEnabled by rememberSaveable { mutableStateOf(false) }
    var isLiveMapCompactCard by rememberSaveable { mutableStateOf(true) }
    var liveMapLayerStyle by rememberSaveable { mutableStateOf(com.example.ui.components.LiveRunMapLayerStyle.SATELLITE) }
    var isLiveMap3d by rememberSaveable { mutableStateOf(false) }
    var liveMapRecenterTrigger by remember { mutableIntStateOf(0) }
    var hasUserPannedLiveMap by remember { mutableStateOf(false) }
    val hudScope = rememberCoroutineScope()

    LaunchedEffect(isWristLockActive) {
        com.example.MainActivity.isWristGuardEnabled = isWristLockActive
    }

    var accumulatedElapsedMs by rememberSaveable { mutableLongStateOf(RunTracker.getSessionElapsedMs()) }
    var lastTickRealtime by rememberSaveable { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    // Camada 1 (Flags de Janela de Alta Prioridade) + Camada 2 (Auto-Recuperação de Foco em 450ms)
    val hudLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(hudLifecycleOwner, activity) {
        com.example.MainActivity.isWristGuardEnabled = isWristLockActive
        com.example.MainActivity.updateRunningSessionWindowShield(activity, true)

        val lifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE ||
                event == androidx.lifecycle.Lifecycle.Event.ON_STOP
            ) {
                if (com.example.MainActivity.shouldAllowWristGuardFocusRecovery(
                        context = context,
                        requireNotInForeground = false
                    )
                ) {
                    hudScope.launch {
                        delay(450L)
                        runCatching {
                            if (com.example.MainActivity.shouldAllowWristGuardFocusRecovery(
                                    context = context,
                                    requireNotInForeground = true
                                )
                            ) {
                                val frontIntent = Intent(context, com.example.MainActivity::class.java).apply {
                                    addFlags(
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                            Intent.FLAG_ACTIVITY_NEW_TASK
                                    )
                                }
                                context.startActivity(frontIntent)
                            }
                        }
                    }
                }
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isSystemGpsProviderOn = RunTracker.isSystemGpsEnabled(context)
                com.example.MainActivity.updateRunningSessionWindowShield(activity, true)
                // Re-sincroniza cronometro imediatamente com o relogio monotonico do RunTracker ao reacender a tela
                val resumedNow = SystemClock.elapsedRealtime()
                accumulatedElapsedMs = RunTracker.getSessionElapsedMs(resumedNow)
                lastTickRealtime = resumedNow
                if (environment == "OUTDOOR" &&
                    isSystemGpsProviderOn &&
                    RunTracker.hasLocationPermission(context) &&
                    !RunTracker.isCurrentlyPaused() &&
                    !RunningTrackingService.userRequestedStopFromNotification.value
                ) {
                    runCatching { RunTracker.resumeTrackingIfStopped(context) }
                }
                runCatching {
                    val isMusicActiveNow = (context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager)?.isMusicActive == true
                    RunTracker.updateSystemMusicPlayingState(isMusicActiveNow)
                    com.example.services.MediaMetadataListenerService.refreshMediaSessions(context)
                }
            }
        }
        hudLifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            runCatching { hudLifecycleOwner.lifecycle.removeObserver(lifecycleObserver) }
            com.example.MainActivity.updateRunningSessionWindowShield(activity, false)
        }
    }

    val blocks = plan.blocks
    var skippedBlockIndices by rememberSaveable { mutableStateOf(setOf<Int>()) }
    val freeRaceMode = remember(plan.sessionType) {
        com.example.engine.FreeRunRaceMode.fromSessionType(plan.sessionType)
    }
    val isTrack400mMode = remember(plan.sessionType) {
        RunningProgramManager.isTrack400mSessionType(plan.sessionType)
    }
    val isFreeOrRaceMode = freeRaceMode != null
    val raceTargetMeters = freeRaceMode?.targetDistanceMeters
    var hasAnnouncedFinal500mSprint by rememberSaveable { mutableStateOf(false) }
    var hasAnnouncedRaceTargetReached by rememberSaveable { mutableStateOf(false) }

    // Estados do Modo Intervalado de Pista 400m (Laps por Distância + Descanso com Disparo Manual)
    var trackLapNumber by rememberSaveable { mutableIntStateOf(1) }
    var isTrackInRestState by rememberSaveable { mutableStateOf(false) }
    var isTrackRestPaused by rememberSaveable { mutableStateOf(false) }
    var trackLapStartGpsMeters by rememberSaveable { mutableIntStateOf(0) }
    var trackLapElapsedSec by rememberSaveable { mutableIntStateOf(0) }
    var trackRestElapsedSec by rememberSaveable { mutableIntStateOf(0) }
    var trackTargetRestSec by rememberSaveable { mutableIntStateOf(120) } // 2:00 sugerido de recuperação (ajustável +30s)
    var showHudFullscreenHrModal by remember { mutableStateOf(false) }

    val activeWorkoutDurationSec = remember(blocks, skippedBlockIndices) {
        blocks.indices.filter { it !in skippedBlockIndices }.sumOf { blocks[it].durationSec }
    }

    var isPaused by rememberSaveable { mutableStateOf(false) }
    var showExitConfirmationDialog by rememberSaveable { mutableStateOf(false) }

    var lastAnnouncedBlockIndex by rememberSaveable { mutableIntStateOf(-1) }
    var lastAnnouncedSecLeft by rememberSaveable { mutableIntStateOf(-1) }
    var hasFinishedSession by rememberSaveable { mutableStateOf(false) }

    val runTrackState by RunTracker.state.collectAsState()
    val mediaTrackInfo by RunTracker.mediaTrackInfo.collectAsState()
    var showMediaMetadataPermissionDialog by rememberSaveable { mutableStateOf(false) }

    // Escuta MediaSession ativa (YouTube Music, Spotify, Deezer, Samsung Music) + AudioPlaybackCallback + Broadcasts OEM
    DisposableEffect(context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        runCatching {
            RunTracker.updateSystemMusicPlayingState(audioManager?.isMusicActive == true)
            com.example.services.MediaMetadataListenerService.refreshMediaSessions(context)
        }

        val playbackCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            object : android.media.AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) {
                    super.onPlaybackConfigChanged(configs)
                    val activeNow = audioManager?.isMusicActive == true
                    RunTracker.updateSystemMusicPlayingState(activeNow)
                    com.example.services.MediaMetadataListenerService.refreshMediaSessions(context)
                }
            }.also { cb ->
                runCatching { audioManager?.registerAudioPlaybackCallback(cb, null) }
            }
        } else null

        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val extras = intent.extras
                val track = intent.getStringExtra("track")
                    ?: intent.getStringExtra("title")
                    ?: intent.getStringExtra("song")
                    ?: intent.getStringExtra("android.media.metadata.TITLE")
                    ?: extras?.getCharSequence("track")?.toString()
                    ?: extras?.getCharSequence("title")?.toString()
                val artist = intent.getStringExtra("artist")
                    ?: intent.getStringExtra("author")
                    ?: intent.getStringExtra("albumArtist")
                    ?: intent.getStringExtra("android.media.metadata.ARTIST")
                    ?: extras?.getCharSequence("artist")?.toString()
                val isPlaying = when {
                    intent.hasExtra("playing") -> intent.getBooleanExtra("playing", false)
                    intent.hasExtra("playstate") -> intent.getBooleanExtra("playstate", false)
                    intent.hasExtra("isPlaying") -> intent.getBooleanExtra("isPlaying", false)
                    else -> audioManager?.isMusicActive
                }
                RunTracker.updateMediaTrackInfo(track, artist, isPlaying)
                com.example.services.MediaMetadataListenerService.refreshMediaSessions(context)
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction("com.android.music.metachanged")
            addAction("com.android.music.playstatechanged")
            addAction("com.android.music.playbackcomplete")
            addAction("com.android.music.queuechanged")
            addAction("com.spotify.music.metadatachanged")
            addAction("com.spotify.music.playbackstatechanged")
            addAction("com.sec.android.app.music.metachanged")
            addAction("com.sec.android.app.music.playstatechanged")
            addAction("com.samsung.sec.android.MusicPlayer.metachanged")
            addAction("com.google.android.music.metachanged")
            addAction("com.google.android.music.playstatechanged")
            addAction("com.google.android.apps.youtube.music.metachanged")
            addAction("deezer.android.app.metachanged")
            addAction("com.amazon.mp3.metachanged")
            addAction("com.miui.player.metachanged")
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playbackCallback != null) {
                runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
            }
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Câmera ao Vivo durante a Corrida (Estilo Relive): captura foto sem pausar o treino e anexa ao ponto GPS e Km atuais
    // Persiste o caminho da captura via rememberSaveable + SharedPreferences para sobreviver a recomposições e recriação ao retornar da câmera
    var pendingCameraCapturePath by rememberSaveable(sessionIdForCheckpoint) {
        mutableStateOf(
            runCatching {
                com.example.ui.components.RunRoutePhotoManager.loadPendingLiveCameraCapturePath(context, sessionIdForCheckpoint)
            }.getOrNull()
        )
    }
    var livePhotoCount by remember(sessionIdForCheckpoint) {
        mutableIntStateOf(
            runCatching {
                com.example.ui.components.RunRoutePhotoManager.loadPhotosForSession(context, sessionIdForCheckpoint).size
            }.getOrDefault(0)
        )
    }
    val liveRunCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val resolvedPath = pendingCameraCapturePath
            ?: com.example.ui.components.RunRoutePhotoManager.loadPendingLiveCameraCapturePath(context, sessionIdForCheckpoint)
        val file = resolvedPath?.let { java.io.File(it) }
        if (captured && file != null && file.exists() && file.length() > 0L) {
            val lastGps = RunTracker.recordedPoints.lastOrNull()
            val estTotalDistM = maxOf(
                (activeWorkoutDurationSec.coerceAtLeast(900) / 60) * 145,
                runTrackState.distanceMeters + 300,
                1500
            )
            val updatedPins = com.example.ui.components.RunRoutePhotoManager.addLiveCameraPhotoToSession(
                context = context,
                sessionId = sessionIdForCheckpoint,
                capturedUri = android.net.Uri.fromFile(file),
                currentLat = lastGps?.latitude ?: 0.0,
                currentLon = lastGps?.longitude ?: 0.0,
                currentDistanceMeters = runTrackState.distanceMeters,
                estimatedTotalDistanceMeters = estTotalDistM,
                currentPaceSecPerKm = runTrackState.currentPaceSecPerKm
            )
            livePhotoCount = updatedPins.size
            pendingCameraCapturePath = null
            com.example.ui.components.RunRoutePhotoManager.clearPendingLiveCameraCapturePath(context, sessionIdForCheckpoint)
            val kmNow = String.format(Locale("pt", "BR"), "%.2f", runTrackState.distanceMeters / 1000f)
            Toast.makeText(
                context,
                "Foto salva no Km $kmNow do percurso! Ela aparecerá no voo Cine 3D.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            if (!captured && file != null && file.exists() && file.length() == 0L) {
                runCatching { file.delete() }
            }
            pendingCameraCapturePath = null
            com.example.ui.components.RunRoutePhotoManager.clearPendingLiveCameraCapturePath(context, sessionIdForCheckpoint)
        }
    }

    fun releaseScreenPinningIfNeeded() {
        if (isScreenPinned || com.example.MainActivity.isScreenPinningActive) {
            runCatching { activity?.stopLockTask() }
            isScreenPinned = false
            com.example.MainActivity.isScreenPinningActive = false
        }
        com.example.MainActivity.updateRunningSessionWindowShield(activity, false)
    }

    fun finishSessionWithMetrics(elapsedSec: Int) {
        runCatching { releaseScreenPinningIfNeeded() }
        runCatching {
            val currentGpsM = runTrackState.distanceMeters
            val remainingDist = currentGpsM - lastSplitDistanceMeters
            val remainingSec = (elapsedSec - lastSplitElapsedSec).coerceAtLeast(1)
            if (remainingDist >= 30) {
                val fracLabel = String.format(Locale.US, "%.2f km", remainingDist / 1000.0)
                val pace = ((remainingSec.toDouble() / remainingDist.toDouble()) * 1000.0).safeRoundToInt()
                val avgBpm = if (splitHrSamples.isNotEmpty()) splitHrSamples.average().safeRoundToInt() else bleManager.currentBpm.value.takeIf { it > 0 }
                liveRecordedSplits.add(
                    RecordedKmSplit(
                        splitNumber = liveRecordedSplits.size + 1,
                        splitLabel = fracLabel,
                        distanceMeters = remainingDist,
                        durationSec = remainingSec,
                        paceSecPerKm = pace,
                        avgHr = avgBpm
                    )
                )
            }
        }
        onFinishSession(
            elapsedSec.coerceAtLeast(1),
            skippedBlockIndices,
            mainRunDurationSeconds,
            mainRunDistanceMeters,
            liveRecordedSplits.toList(),
            runCatching { bleManager.getHrTimelineString() }.getOrDefault("")
        )
    }

    fun calculateBlockInfo(elapsedSec: Int): Pair<Int, Int> {
        if (isGentleMode || isFreeOrRaceMode || isTrack400mMode || blocks.isEmpty()) {
            return Pair(0, elapsedSec)
        }
        var acc = 0
        var foundIdx = -1
        var secLeft = 0
        for (i in blocks.indices) {
            if (i in skippedBlockIndices) continue
            val bSec = blocks[i].durationSec
            if (elapsedSec < acc + bSec) {
                foundIdx = i
                secLeft = (acc + bSec) - elapsedSec
                break
            }
            acc += bSec
        }
        return if (foundIdx == -1) {
            val lastActive = blocks.indices.lastOrNull { it !in skippedBlockIndices } ?: (blocks.size - 1).coerceAtLeast(0)
            Pair(lastActive, 0)
        } else {
            Pair(foundIdx, secLeft)
        }
    }

    // Garante que o cronometro monotonico do RunTracker esteja ancorado independente da UI
    LaunchedEffect(sessionIdForCheckpoint) {
        RunTracker.startSessionClock(initialOffsetMs = accumulatedElapsedMs, forceReset = false)
        val now = SystemClock.elapsedRealtime()
        accumulatedElapsedMs = RunTracker.getSessionElapsedMs(now)
        lastTickRealtime = now
    }

    // Computacao do tempo decorrido baseada no relogio monotonico do RunTracker (SystemClock.elapsedRealtime descontando pausas)
    // Usando derivedStateOf para recompor a UI apenas a cada 1 segundo inteiro
    val totalElapsedSeconds by remember(isPaused) {
        derivedStateOf {
            // Le accumulatedElapsedMs/lastTickRealtime para assinar atualizacoes de tick/resume, mas deriva do relogio real
            val anchorTick = lastTickRealtime
            val syncedMs = RunTracker.getSessionElapsedMs(maxOf(SystemClock.elapsedRealtime(), anchorTick))
            val effectiveMs = maxOf(accumulatedElapsedMs, syncedMs)
            (effectiveMs / 1000L).toInt()
        }
    }

    val (currentBlockIndex, secondsLeftInBlock) = remember(totalElapsedSeconds, blocks, skippedBlockIndices, isGentleMode, isFreeOrRaceMode) {
        calculateBlockInfo(totalElapsedSeconds)
    }

    val currentBlock = blocks.getOrNull(currentBlockIndex) ?: blocks.lastOrNull() ?: RunningBlock(RunningBlockType.RUN, 60, "Treino")

    val notificationStopRequested by RunningTrackingService.userRequestedStopFromNotification.collectAsState()

    LaunchedEffect(notificationStopRequested) {
        if (notificationStopRequested && !hasFinishedSession) {
            RunningTrackingService.clearUserRequestedStopFlag()
            hasFinishedSession = true
            finishSessionWithMetrics(totalElapsedSeconds)
        }
    }

    LaunchedEffect(isPaused, environment, isGentleMode) {
        if (isPaused) {
            RunTracker.pause()
        } else {
            RunTracker.resume()
            if (environment == "OUTDOOR" &&
                RunTracker.hasLocationPermission(context) &&
                !RunningTrackingService.userRequestedStopFromNotification.value
            ) {
                runCatching { RunTracker.resumeTrackingIfStopped(context) }
            }
        }
    }

    // Target Speed calculation for treadmill using calibrated baseline pace
    val targetPaceMinutes = remember(plan.weekNumber, baselinePaceMinPerKm, isGentleMode) {
        if (isGentleMode) {
            13.3f // ~4.5 km/h para caminhada leve
        } else {
            RunningProgramManager.calculateTargetPaceForWeek(plan.weekNumber, baselinePaceMinPerKm)
        }
    }
    val targetSpeedKmh = remember(targetPaceMinutes) {
        String.format(Locale.US, "%.1f", 60f / targetPaceMinutes.coerceAtLeast(1.0f))
    }

    // Haptic & Sound trigger helper (Sino de Boxe real R.raw.sino_boxe na virada de bloco/tiro)
    fun triggerBlockTransitionFeedback() {
        try {
            com.example.utils.MaxSoundManager.playBoxingBell(context)
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                if (v.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(500)
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore if vibration permissions or hardware unavailable
        }
    }

    // Haptic reminder for pause (two short pulses ~120ms, pause ~120ms, NO tick sound)
    fun triggerPauseReminderFeedback() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                if (v.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 120, 120), -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(longArrayOf(0, 120, 120, 120), -1)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    // Haptic feedback for slow pace (2 long pulses: ~400ms each)
    fun triggerSlowPaceFeedback() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                if (v.hasVibrator()) {
                    val pattern = longArrayOf(0, 400, 200, 400)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(pattern, -1)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    // Haptic feedback for fast pace (3 short quick pulses: ~100ms each)
    fun triggerFastPaceFeedback() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                if (v.hasVibrator()) {
                    val pattern = longArrayOf(0, 100, 100, 100, 100, 100)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(pattern, -1)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    // TextToSpeech setup for Coach Voice com inicialização preguiçosa (lazy) e UtteranceProgressListener para liberar Audio Ducking (Regra 7)
    // Só instancia o motor TTS e solicita AudioFocus quando isRunningSessionActive == true e no exato milissegundo em que uma frase real precisar ser falada.
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var isInitializingTts by remember { mutableStateOf(false) }
    var lastCriticalSpeechRealtimeMs by remember { mutableLongStateOf(0L) }
    var pendingDeferredSplitAnnouncement by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        com.example.MainActivity.isRunningSessionActive = true
        onDispose {
            try {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            } catch (_: Exception) {}
            ttsEngine = null
            isInitializingTts = false
            AudioSynth.abandonAudioFocus(context)
        }
    }

    // Watchdog periódico dedicado (Regra 7): restaura o foco de áudio da música
    // caso tts.isSpeaking seja false por mais de 500ms (exclusivo durante sessão de corrida ativa)
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(200L)
            if (com.example.MainActivity.isRunningSessionActive) {
                val speaking = try {
                    ttsEngine?.isSpeaking == true
                } catch (_: Exception) {
                    false
                }
                AudioSynth.checkDuckingWatchdog(context, isTtsSpeaking = speaking)
            }
        }
    }

    /**
     * Regra 1 & Regra 4: Hierarquia Estrita, Isolamento Exclusivo do MAX RUN e Inicialização Lazy de TTS.
     * - SÓ pode instanciar TTS ou disparar AudioFocus quando `MainActivity.isRunningSessionActive == true`.
     * - Inicializa o TTS apenas no exato milissegundo em que a primeira frase real precisar ser falada.
     */
    fun speakCoach(
        message: String,
        isHighPriority: Boolean = true
    ) {
        if (!com.example.MainActivity.isRunningSessionActive || !coachVoiceEnabled || message.isBlank()) return
        val engine = ttsEngine
        if (engine != null) {
            try {
                if (isHighPriority) {
                    lastCriticalSpeechRealtimeMs = SystemClock.elapsedRealtime()
                    AudioSynth.requestAudioFocus(context)
                    val speakStatus = engine.speak(
                        message,
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "running_coach_crit_${System.currentTimeMillis()}"
                    )
                    if (speakStatus != TextToSpeech.SUCCESS) {
                        AudioSynth.abandonAudioFocus(context)
                    }
                } else {
                    AudioSynth.requestAudioFocus(context)
                    val speakStatus = engine.speak(
                        message,
                        TextToSpeech.QUEUE_ADD,
                        null,
                        "running_coach_sec_${System.currentTimeMillis()}"
                    )
                    if (speakStatus != TextToSpeech.SUCCESS) {
                        AudioSynth.abandonAudioFocus(context)
                    }
                }
            } catch (_: Exception) {
                AudioSynth.abandonAudioFocus(context)
            }
            return
        }

        if (!isInitializingTts) {
            isInitializingTts = true
            runCatching {
                var tts: TextToSpeech? = null
                tts = TextToSpeech(context.applicationContext) { status ->
                    isInitializingTts = false
                    runCatching {
                        if (status == TextToSpeech.SUCCESS && com.example.MainActivity.isRunningSessionActive) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                tts?.setAudioAttributes(
                                    android.media.AudioAttributes.Builder()
                                        .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                            }
                            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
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
                            val ptBr = Locale.forLanguageTag("pt-BR")
                            val result = tts?.setLanguage(ptBr)
                            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts?.language = Locale.US
                            }
                            ttsEngine = tts
                            if (com.example.MainActivity.isRunningSessionActive && coachVoiceEnabled) {
                                try {
                                    lastCriticalSpeechRealtimeMs = SystemClock.elapsedRealtime()
                                    AudioSynth.requestAudioFocus(context)
                                    val speakStatus = tts?.speak(
                                        message,
                                        if (isHighPriority) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                                        null,
                                        "running_coach_init_${System.currentTimeMillis()}"
                                    )
                                    if (speakStatus != TextToSpeech.SUCCESS) {
                                        AudioSynth.abandonAudioFocus(context)
                                    }
                                } catch (_: Exception) {
                                    AudioSynth.abandonAudioFocus(context)
                                }
                            }
                        } else {
                            runCatching { tts?.shutdown() }
                        }
                    }.onFailure {
                        AudioSynth.abandonAudioFocus(context)
                    }
                }
            }.onFailure {
                isInitializingTts = false
            }
        }
    }

    // Watchdog contínuo de GPS no HUD: garante que o motor GPS esteja ativo do segundo 0 (aquecimento + tiros)
    // e monitora se o usuário desligou a localização na barra do Android
    LaunchedEffect(environment, isGentleMode, isPaused, ttsEngine) {
        if (environment == "OUTDOOR" && !isPaused) {
            while (isActive) {
                val sysGps = RunTracker.isSystemGpsEnabled(context)
                isSystemGpsProviderOn = sysGps
                if (!sysGps) {
                    if (!hasAnnouncedSystemGpsOffInHud && ttsEngine != null) {
                        hasAnnouncedSystemGpsOffInHud = true
                        speakCoach(
                            "Atenção: ative a localização do celular para registrar a distância",
                            isHighPriority = true
                        )
                    }
                } else {
                    hasAnnouncedSystemGpsOffInHud = false
                    if (RunTracker.hasLocationPermission(context) &&
                        !RunTracker.isCurrentlyTracking() &&
                        !RunTracker.isCurrentlyPaused() &&
                        !RunningTrackingService.userRequestedStopFromNotification.value
                    ) {
                        runCatching { RunTracker.resumeTrackingIfStopped(context) }
                    }
                }
                delay(2000L)
            }
        }
    }

    var lastPaceAlertRealtime by remember { mutableLongStateOf(0L) }
    var paceOutOfZoneSinceRealtimeMs by remember { mutableLongStateOf(0L) }
    var highHrInFirstHalfSinceRealtimeMs by remember { mutableLongStateOf(0L) }
    var recoveryHighHrSinceRealtimeMs by remember { mutableLongStateOf(0L) }
    var lastPraisedBlockIndex by rememberSaveable { mutableIntStateOf(-1) }
    var currentBlockStartElapsedSec by remember { mutableIntStateOf(0) }
    var hasEnteredMainWorkoutPhase by rememberSaveable { mutableStateOf(false) }
    var mainWorkoutStartDistanceMeters by rememberSaveable { mutableIntStateOf(0) }
    var mainWorkoutStartTimeSec by rememberSaveable { mutableIntStateOf(0) }
    var lastHalfKmCheckpointIndex by rememberSaveable { mutableIntStateOf(-1) } // 0 -> 500m, 1 -> 1500m, 2 -> 2500m...
    var lastDistanceOrTimeMilestoneSec by rememberSaveable { mutableIntStateOf(0) }
    var lastThreeMinCheckpointSlot by rememberSaveable { mutableIntStateOf(0) }

    // (A) Cronometro derivado do relogio monotonico do RunTracker (independente da UI viva)
    LaunchedEffect(isPaused, isGentleMode) {
        if (!isPaused) {
            RunTracker.startSessionClock(initialOffsetMs = accumulatedElapsedMs, forceReset = false)
            var secondAccumulatorMs = 0L
            while (!isPaused) {
                delay(250L)
                val now = SystemClock.elapsedRealtime()
                val currentElapsedMs = RunTracker.getSessionElapsedMs(now)
                val delta = (currentElapsedMs - accumulatedElapsedMs).coerceAtLeast(0L)
                lastTickRealtime = now
                accumulatedElapsedMs = currentElapsedMs
                secondAccumulatorMs += delta

                val elapsedSec = (currentElapsedMs / 1000L).toInt()

                // Watchdog de Audio Ducking também verificado a cada tick
                val isCurrentlySpeaking = try { ttsEngine?.isSpeaking == true } catch (_: Exception) { false }
                AudioSynth.checkDuckingWatchdog(context, isTtsSpeaking = isCurrentlySpeaking)

                // Identifica se estamos em fase de corrida ativa/principal (exclui Aquecimento e Desaquecimento)
                val (activeBlockIdx, secLeft) = calculateBlockInfo(elapsedSec)
                val activeBlock = blocks.getOrNull(activeBlockIdx) ?: blocks.lastOrNull()
                val activeBlockTypeName = when {
                    isTrack400mMode -> if (isTrackInRestState) "WALK" else "RUN"
                    isFreeOrRaceMode -> "RUN"
                    else -> activeBlock?.type?.name ?: if (isGentleMode) "WALK" else "RUN"
                }
                val isWarmupOrCooldownPhase = !isGentleMode && !isFreeOrRaceMode && !isTrack400mMode && RunTracker.isWarmupOrCooldown(activeBlockTypeName)
                val isMainRunPhase = if (isTrack400mMode) !isTrackInRestState else (isGentleMode || isFreeOrRaceMode || !isWarmupOrCooldownPhase)
                RunTracker.updateCurrentPhase(
                    blockTypeName = activeBlockTypeName,
                    blockIdx = if (isFreeOrRaceMode || isTrack400mMode) liveRecordedSplits.size else activeBlockIdx
                )

                val currentGpsM = runTrackState.distanceMeters

                // 0. Verifica transição de bloco ANTES do gatilho de 1 km para garantir isolamento imediato entre Aquecimento e Treino Principal
                if (!isGentleMode && !isFreeOrRaceMode && !isTrack400mMode) {
                    if (activeWorkoutDurationSec > 0 && elapsedSec >= activeWorkoutDurationSec) {
                        if (!hasFinishedSession) {
                            hasFinishedSession = true
                            showExitConfirmationDialog = false
                            val endedOnMainWithoutCooldown = activeBlock?.type != RunningBlockType.COOL_DOWN
                            triggerBlockTransitionFeedback()
                            if (endedOnMainWithoutCooldown) {
                                speakCoach(RunTracker.buildCoolDownTransitionAnnouncement(5), isHighPriority = true)
                            } else {
                                speakCoach("Treino concluído! Excelente!", isHighPriority = true)
                            }
                            finishSessionWithMetrics(elapsedSec)
                        }
                        break
                    }

                    if (activeBlockIdx != lastAnnouncedBlockIndex) {
                        lastAnnouncedBlockIndex = activeBlockIdx
                        currentBlockStartElapsedSec = elapsedSec
                        paceOutOfZoneSinceRealtimeMs = 0L
                        highHrInFirstHalfSinceRealtimeMs = 0L
                        recoveryHighHrSinceRealtimeMs = 0L
                        if (activeBlockIdx in blocks.indices) {
                            val nextB = blocks[activeBlockIdx]
                            // No exato instante em que o treino transita do Aquecimento (WARMUP) para o 1º bloco do Treino Principal (RUN/WALK),
                            // registra o marco zero do bloco principal (mainWorkoutStartDistanceMeters e mainWorkoutStartTimeSec)
                            // para que o 1º km do Áudio Coach meça exclusivamente 1,00 km inteiro dentro do Treino Principal!
                            if (nextB.type != RunningBlockType.WARMUP &&
                                nextB.type != RunningBlockType.COOL_DOWN &&
                                !hasEnteredMainWorkoutPhase
                            ) {
                                hasEnteredMainWorkoutPhase = true
                                mainWorkoutStartDistanceMeters = currentGpsM
                                mainWorkoutStartTimeSec = elapsedSec
                                mainRunDistanceMeters = 0
                                mainRunDurationSeconds = 0
                                lastTrackedGpsMeters = currentGpsM
                                lastSplitDistanceMeters = currentGpsM
                                lastSplitElapsedSec = elapsedSec
                                splitHrSamples.clear()
                                liveRecordedSplits.clear()
                                savedSplitsJson = "[]"
                                RunTracker.resetMainBlockPaceWindow()
                            }
                            val coolDownAnnouncement = RunTracker.onBlockTransition(
                                newBlockTypeName = nextB.type.name,
                                isTransitionFromLastMainToCoolDown = nextB.type == RunningBlockType.COOL_DOWN,
                                coolDownDurationSeconds = nextB.durationSec,
                                blockIdx = activeBlockIdx
                            )
                            val nextLabel = when (nextB.type) {
                                RunningBlockType.RUN -> "Correr!"
                                RunningBlockType.WALK -> "Caminhar!"
                                RunningBlockType.COOL_DOWN -> {
                                    coolDownAnnouncement ?: RunTracker.buildCoolDownTransitionAnnouncement(5)
                                }
                                RunningBlockType.WARMUP -> "Aquecimento!"
                            }
                            triggerBlockTransitionFeedback()
                            speakCoach(nextLabel, isHighPriority = true)
                        }
                    }
                }

                val secondsInCurrentBlock = (elapsedSec - currentBlockStartElapsedSec).coerceAtLeast(0)
                val isInTransitionShieldWindow = !isGentleMode && !isFreeOrRaceMode && !isTrack400mMode && RunTracker.isWithinBlockTransitionWindow(
                    blockElapsedSeconds = secondsInCurrentBlock,
                    blockRemainingSeconds = secLeft
                )

                // Incrementa duração da corrida ativa e contadores de Lap 400m / Descanso
                if (secondAccumulatorMs >= 1000L) {
                    val elapsedWholeSeconds = (secondAccumulatorMs / 1000L).toInt().coerceAtLeast(1)
                    secondAccumulatorMs %= 1000L
                    if (isMainRunPhase) {
                        mainRunDurationSeconds += elapsedWholeSeconds
                    }
                    if (isTrack400mMode) {
                        if (isTrackInRestState) {
                            if (!isTrackRestPaused) {
                                trackRestElapsedSec += elapsedWholeSeconds
                            }
                        } else {
                            trackLapElapsedSec += elapsedWholeSeconds
                        }
                    }
                    val curBpm = bleManager.currentBpm.value
                    if (curBpm > 0) {
                        splitHrSamples.add(curBpm)
                    }
                    runCatching {
                        val isSysMusicActive = (context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager)?.isMusicActive == true
                        RunTracker.updateSystemMusicPlayingState(isSysMusicActive)
                        if (isSysMusicActive && mediaTrackInfo.track.isBlank()) {
                            com.example.services.MediaMetadataListenerService.refreshMediaSessions(context)
                        }
                    }
                    if (elapsedSec >= 60 && elapsedSec % 5 == 0) {
                        val estFallback = RunTracker.estimateFallbackDistanceMeters(
                            plan = plan,
                            durationSec = elapsedSec,
                            skippedIndices = skippedBlockIndices,
                            baselinePaceMinPerKm = baselinePaceMinPerKm
                        )
                        RunTracker.saveActiveWorkoutCheckpoint(
                            context = context,
                            sessionId = sessionIdForCheckpoint,
                            startTimestampMs = sessionStartTimestampMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            weekNumber = plan.weekNumber,
                            dayNumber = dayNumber,
                            sessionType = plan.sessionType,
                            environment = environment,
                            isGentleMode = isGentleMode,
                            shoeName = defaultShoeName,
                            elapsedSec = elapsedSec,
                            distanceMeters = runTrackState.distanceMeters,
                            fallbackEstimatedMeters = estFallback,
                            mainRunDurationSec = mainRunDurationSeconds,
                            mainRunDistanceMeters = mainRunDistanceMeters,
                            routePointsJson = if (RunTracker.recordedPoints.isNotEmpty()) RunTracker.getRoutePointsJson() else null,
                            kmSplitsJson = savedSplitsJson,
                            hrTimeline = runCatching { bleManager.getHrTimelineString() }.getOrDefault(""),
                            workoutBlockLogsJson = RunTracker.getBlockUnintendedWalkJson(),
                            skippedIndices = skippedBlockIndices,
                            pendingSummarySave = false,
                            forceImmediateSave = false
                        )
                    }
                }

                // Incrementa metros reais percorridos na fase principal (Work/Run)
                if (currentGpsM > lastTrackedGpsMeters) {
                    val deltaM = currentGpsM - lastTrackedGpsMeters
                    lastTrackedGpsMeters = currentGpsM
                    if (isMainRunPhase) {
                        mainRunDistanceMeters += deltaM
                    }
                }

                // MODO PISTA 400M: Verifica se atingiu exatamente 400 metros na Lap atual
                if (isTrack400mMode && !isTrackInRestState) {
                    val lapDistM = (currentGpsM - trackLapStartGpsMeters).coerceAtLeast(0)
                    if (lapDistM >= 400) {
                        val completedLapNum = trackLapNumber
                        val lapDurSec = trackLapElapsedSec.coerceAtLeast(1)
                        val lapPaceSecPerKm = ((lapDurSec * 1000.0) / 400.0).roundToInt()
                        val avgBpm = if (splitHrSamples.isNotEmpty()) splitHrSamples.average().toInt() else bleManager.currentBpm.value.takeIf { it > 0 }
                        liveRecordedSplits.add(
                            RecordedKmSplit(
                                splitNumber = completedLapNum,
                                splitLabel = "LAP $completedLapNum (400m)",
                                distanceMeters = 400,
                                durationSec = lapDurSec,
                                paceSecPerKm = lapPaceSecPerKm,
                                avgHr = avgBpm,
                                phaseTag = "LAP_400M|REST:0"
                            )
                        )
                        savedSplitsJson = liveRecordedSplits.toJsonString()
                        lastSplitDistanceMeters = currentGpsM
                        lastSplitElapsedSec = elapsedSec
                        splitHrSamples.clear()

                        isTrackInRestState = true
                        trackRestElapsedSec = 0
                        triggerBlockTransitionFeedback()
                        speakCoach(
                            RunTracker.buildTrack400mLapAnnouncement(completedLapNum, lapDurSec),
                            isHighPriority = true
                        )
                    }
                }

                // Gravação real de splits km a km (1.0 km, 2.0 km, etc.):
                // Em treinos estruturados com aquecimento, mede EXCLUSIVAMENTE a distância percorrida dentro do Treino Principal
                // (cada 1.000m completos a partir de mainWorkoutStartDistanceMeters / lastSplitDistanceMeters), nunca misturando
                // metros do aquecimento com o tempo do 1º tiro!
                val canRecordFullKmSplits = !isTrack400mMode && (
                    isFreeOrRaceMode || isGentleMode || (hasEnteredMainWorkoutPhase && !isWarmupOrCooldownPhase)
                )
                val nextKmTarget = if (isFreeOrRaceMode || isGentleMode) {
                    ((lastSplitDistanceMeters / 1000) + 1) * 1000
                } else {
                    mainWorkoutStartDistanceMeters + ((liveRecordedSplits.size + 1) * 1000)
                }
                if (canRecordFullKmSplits && currentGpsM >= nextKmTarget) {
                    val splitIdx = liveRecordedSplits.size + 1
                    val deltaDist = (currentGpsM - lastSplitDistanceMeters).coerceAtLeast(1)
                    val deltaTime = (elapsedSec - lastSplitElapsedSec).coerceAtLeast(1)
                    val rawPace = ((deltaTime.toDouble() / deltaDist.toDouble()) * 1000.0).roundToInt()
                    val mainWorkoutElapsedSec = (elapsedSec - mainWorkoutStartTimeSec).coerceAtLeast(1)
                    val mainWorkoutDistM = (currentGpsM - mainWorkoutStartDistanceMeters).coerceAtLeast(1)
                    val mainAvgPaceSec = ((mainWorkoutElapsedSec * 1000.0) / mainWorkoutDistM.toDouble()).roundToInt().coerceAtLeast(170)
                    // Trava de sanidade física: nunca registra ou anuncia parcial de 1 km mais rápida que 2'50"/km (170s/km)
                    val pace = if (rawPace < 170) maxOf(170, mainAvgPaceSec) else rawPace
                    val avgBpm = if (splitHrSamples.isNotEmpty()) splitHrSamples.average().toInt() else bleManager.currentBpm.value.takeIf { it > 0 }
                    liveRecordedSplits.add(
                        RecordedKmSplit(
                            splitNumber = splitIdx,
                            splitLabel = "${splitIdx},0 km",
                            distanceMeters = deltaDist.coerceAtLeast(1000),
                            durationSec = deltaTime,
                            paceSecPerKm = pace,
                            avgHr = avgBpm,
                            phaseTag = activeBlockTypeName
                        )
                    )
                    savedSplitsJson = liveRecordedSplits.toJsonString()
                    lastSplitDistanceMeters = currentGpsM
                    lastSplitElapsedSec = elapsedSec
                    lastDistanceOrTimeMilestoneSec = elapsedSec
                    splitHrSamples.clear()

                    // Anúncio de Voz (TTS) a cada 1.0 km concluído
                    if (isFreeOrRaceMode) {
                        val avgPaceSec = if (currentGpsM > 0) ((elapsedSec * 1000L) / currentGpsM).toInt().coerceAtLeast(170) else pace
                        val liveHr = bleManager.currentBpm.value.takeIf { it > 0 } ?: avgBpm
                        val splitMsg = RunTracker.buildFreeOrRaceKmSplitAnnouncement(
                            kmNumber = splitIdx,
                            splitPaceSecPerKm = pace,
                            globalAvgPaceSecPerKm = avgPaceSec,
                            totalElapsedSec = elapsedSec,
                            currentBpm = liveHr
                        )
                        if (isCurrentlySpeaking || (now - lastCriticalSpeechRealtimeMs < 2500L)) {
                            pendingDeferredSplitAnnouncement = splitMsg
                        } else {
                            speakCoach(splitMsg, isHighPriority = false)
                        }
                    } else if (!isWarmupOrCooldownPhase) {
                        val splitMsg = RunTracker.buildKmSplitAnnouncement(splitIdx, pace, mainAvgPaceSec)
                        if (isInTransitionShieldWindow || isCurrentlySpeaking || (now - lastCriticalSpeechRealtimeMs < 2500L)) {
                            pendingDeferredSplitAnnouncement = splitMsg
                        } else {
                            speakCoach(splitMsg, isHighPriority = false)
                        }
                    }
                }

                // Checkpoints intermediários de Voz na Corrida Livre / Modo Leve
                if ((isFreeOrRaceMode || isGentleMode) && !isTrack400mMode) {
                    val nextHalfKmIndex = lastHalfKmCheckpointIndex + 1
                    val nextHalfKmTargetMeters = (nextHalfKmIndex * 1000) + 500
                    val isFinal500mSprintMark = raceTargetMeters != null && nextHalfKmTargetMeters == (raceTargetMeters - 500)

                    if (currentGpsM >= nextHalfKmTargetMeters && currentGpsM < nextHalfKmTargetMeters + 350) {
                        lastHalfKmCheckpointIndex = nextHalfKmIndex
                        lastDistanceOrTimeMilestoneSec = elapsedSec
                        if (!isFinal500mSprintMark) {
                            val avgPaceSec = if (currentGpsM > 0) ((elapsedSec * 1000L) / currentGpsM).toInt() else (runTrackState.currentPaceSecPerKm ?: 0)
                            val recentPace = runTrackState.currentPaceSecPerKm?.takeIf { it > 0 } ?: avgPaceSec
                            val liveHr = bleManager.currentBpm.value.takeIf { it > 0 }
                            val halfKmMsg = RunTracker.buildFreeRunHalfKmOrTimeCheckpointAnnouncement(
                                distanceMeters = nextHalfKmTargetMeters,
                                recentPaceSecPerKm = recentPace,
                                sessionAvgPaceSecPerKm = avgPaceSec,
                                currentBpm = liveHr,
                                isGentleMode = isGentleMode,
                                isTimeTriggered = false
                            )
                            if (isCurrentlySpeaking || (now - lastCriticalSpeechRealtimeMs < 2500L)) {
                                pendingDeferredSplitAnnouncement = halfKmMsg
                            } else {
                                speakCoach(halfKmMsg, isHighPriority = false)
                            }
                        }
                    } else if (elapsedSec >= 180) {
                        val currentThreeMinSlot = elapsedSec / 180
                        if (currentThreeMinSlot > lastThreeMinCheckpointSlot) {
                            lastThreeMinCheckpointSlot = currentThreeMinSlot
                            val secSinceLastMilestone = elapsedSec - lastDistanceOrTimeMilestoneSec
                            val avgSpeedMps = if (elapsedSec > 0 && currentGpsM > 0) {
                                currentGpsM.toFloat() / elapsedSec.toFloat()
                            } else 0f
                            val metersToNextFullKm = (nextKmTarget - currentGpsM).coerceAtLeast(0)
                            val estSecToNextFullKm = if (avgSpeedMps > 0.4f) {
                                (metersToNextFullKm / avgSpeedMps).roundToInt()
                            } else 999

                            if (secSinceLastMilestone >= 90 && estSecToNextFullKm >= 60) {
                                lastDistanceOrTimeMilestoneSec = elapsedSec
                                val avgPaceSec = if (currentGpsM > 0) ((elapsedSec * 1000L) / currentGpsM).toInt() else (runTrackState.currentPaceSecPerKm ?: 600)
                                val recentPace = runTrackState.currentPaceSecPerKm?.takeIf { it > 0 } ?: avgPaceSec
                                val liveHr = bleManager.currentBpm.value.takeIf { it > 0 }
                                val timeCheckpointMsg = RunTracker.buildFreeRunHalfKmOrTimeCheckpointAnnouncement(
                                    distanceMeters = currentGpsM,
                                    recentPaceSecPerKm = recentPace,
                                    sessionAvgPaceSecPerKm = avgPaceSec,
                                    currentBpm = liveHr,
                                    isGentleMode = isGentleMode,
                                    isTimeTriggered = true,
                                    elapsedMinutes = (currentThreeMinSlot * 3)
                                )
                                if (isCurrentlySpeaking || (now - lastCriticalSpeechRealtimeMs < 2500L)) {
                                    pendingDeferredSplitAnnouncement = timeCheckpointMsg
                                } else {
                                    speakCoach(timeCheckpointMsg, isHighPriority = false)
                                }
                            }
                        }
                    }
                }

                // Alerta de Reta Final de Prova (5K / 10K)
                if (isFreeOrRaceMode && raceTargetMeters != null) {
                    val final500mThreshold = (raceTargetMeters - 500).coerceAtLeast(500)
                    if (!hasAnnouncedFinal500mSprint && currentGpsM in final500mThreshold until raceTargetMeters) {
                        hasAnnouncedFinal500mSprint = true
                        triggerBlockTransitionFeedback()
                        speakCoach(
                            RunTracker.buildRaceFinal500mAnnouncement(raceTargetMeters),
                            isHighPriority = true
                        )
                    }
                    if (!hasAnnouncedRaceTargetReached && currentGpsM >= raceTargetMeters) {
                        hasAnnouncedRaceTargetReached = true
                        triggerBlockTransitionFeedback()
                        speakCoach(
                            RunTracker.buildRaceFinishLineAnnouncement(raceTargetMeters, elapsedSec),
                            isHighPriority = true
                        )
                    }
                }

                // Dispara anúncio de split adiado assim que sair da janela de 10s pós-transição
                if (pendingDeferredSplitAnnouncement != null &&
                    !isInTransitionShieldWindow &&
                    !isCurrentlySpeaking &&
                    (now - lastCriticalSpeechRealtimeMs >= 2500L)
                ) {
                    val deferredMsg = pendingDeferredSplitAnnouncement
                    pendingDeferredSplitAnnouncement = null
                    if (deferredMsg != null && !isWarmupOrCooldownPhase) {
                        speakCoach(deferredMsg, isHighPriority = false)
                    }
                }

                if (!isGentleMode && !isFreeOrRaceMode && !isTrack400mMode) {
                    // Contagem regressiva 5, 4, 3, 2, 1 (Prioridade Máxima - Regra 4), TICs secos em 3, 2, 1 e aviso "Tic-Tic" aos 10s
                    if (secLeft != lastAnnouncedSecLeft) {
                        lastAnnouncedSecLeft = secLeft
                        if (secLeft == 10) {
                            RunTracker.triggerTenSecondWarning(
                                context = context,
                                blockIdx = activeBlockIdx,
                                blockRemainingSeconds = secLeft
                            )
                        } else if (secLeft in 1..5) {
                            if (secLeft in 1..3) {
                                com.example.utils.MaxSoundManager.playRestCountdownTick(context)
                            }
                            speakCoach("$secLeft", isHighPriority = true)
                        }
                    }

                    // ÁUDIO COACH RESPEITANDO A ENERGIA DO ATLETA (FIM DO "DESACELERE" PODANDO O RITMO):
                    // 1) Em Blocos de Estímulo / Tiro (RUN): PROIBIDO mandar "Desacelere um pouco" por correr mais rápido que o pace alvo!
                    //    Se estiver mais rápido ou dentro do alvo, elogia o esforço ("Excelente ritmo, mantendo forte no alvo!") ou mantém silêncio focado.
                    //    Só emite alerta de cautela por esforço excessivo se estiver na 1ª metade do treino e FC real > 185 bpm (> 96% FCmáx) por > 45s seguidos.
                    // 2) Em Blocos de Rodagem Leve / Recuperação (Z2, EASY, RECOVERY, WALK): usa a Frequência Cardíaca como juiz principal (só pede cautela se BPM > 160 bpm).
                    val updatedSecondsInBlock = (elapsedSec - currentBlockStartElapsedSec).coerceAtLeast(0)
                    val isPaceGracePeriodActive = RunTracker.isInPaceGracePeriod(
                        totalElapsedSeconds = elapsedSec,
                        blockElapsedSeconds = updatedSecondsInBlock,
                        blockTypeName = activeBlockTypeName
                    )
                    val isPaceBlockedByTransitionWindow = RunTracker.isWithinBlockTransitionWindow(
                        blockElapsedSeconds = updatedSecondsInBlock,
                        blockRemainingSeconds = secLeft
                    )

                    val currentPace = runTrackState.currentPaceSecPerKm
                    val liveBpm = bleManager.currentBpm.value
                    val highHrVoiceAlertThresholdBpm = com.example.data.model.calculateHighHrVoiceAlertThresholdBpm(
                        calibratedMaxHrBpm = calibratedMaxHrBpm,
                        ageYears = athleteAge
                    )
                    val toleranceMs = RunTracker.PACE_OUT_OF_ZONE_TOLERANCE_SECONDS * 1000L
                    val isEasyOrZ2Session = plan.sessionType.uppercase() in listOf("Z2", "EASY", "RECOVERY", "REGENERATIVE")

                    if (!isWarmupOrCooldownPhase &&
                        !isPaceGracePeriodActive &&
                        !isPaceBlockedByTransitionWindow &&
                        activeBlock?.type == RunningBlockType.RUN &&
                        !isEasyOrZ2Session
                    ) {
                        // A) Guarda de Segurança Cardiovascular na 1ª metade do treino: FC > 95% da FCmáx efetiva (calibrada ou por idade) por > 45s contínuos
                        val isFirstHalfOfWorkout = activeWorkoutDurationSec > 0 && elapsedSec < (activeWorkoutDurationSec / 2)
                        if (isFirstHalfOfWorkout && liveBpm > highHrVoiceAlertThresholdBpm) {
                            if (highHrInFirstHalfSinceRealtimeMs == 0L) {
                                highHrInFirstHalfSinceRealtimeMs = now
                            }
                            if (!isCurrentlySpeaking &&
                                (now - highHrInFirstHalfSinceRealtimeMs) >= toleranceMs &&
                                (now - lastPaceAlertRealtime) >= toleranceMs
                            ) {
                                lastPaceAlertRealtime = now
                                highHrInFirstHalfSinceRealtimeMs = now
                                speakCoach("Atenção ao pulso elevado, respire fundo para sustentar até o final", isHighPriority = false)
                            }
                        } else {
                            highHrInFirstHalfSinceRealtimeMs = 0L
                        }

                        // B) Controle de Pace no Tiro: avisa apenas se cair abaixo do ritmo mínimo ("Acelere um pouco") ou elogia se estiver forte no alvo
                        if (currentPace != null && currentPace > 0) {
                            val calibratedTargetSec = (targetPaceMinutes * 60f).toInt()
                            val (minP, maxP) = if (baselinePaceMinPerKm != null) {
                                Pair((calibratedTargetSec - 25).coerceAtLeast(150), calibratedTargetSec + 25)
                            } else {
                                Pair(activeBlock.minPaceSecPerKm, activeBlock.maxPaceSecPerKm)
                            }
                            val isTooSlow = maxP != null && currentPace > maxP + 10
                            val isStrongOnTarget = minP != null && currentPace < minP - 10
                            if (isTooSlow) {
                                if (paceOutOfZoneSinceRealtimeMs == 0L) {
                                    paceOutOfZoneSinceRealtimeMs = now
                                }
                                val continuousOutOfZoneMs = now - paceOutOfZoneSinceRealtimeMs
                                if (!isCurrentlySpeaking &&
                                    continuousOutOfZoneMs >= toleranceMs &&
                                    now - lastPaceAlertRealtime >= toleranceMs
                                ) {
                                    lastPaceAlertRealtime = now
                                    paceOutOfZoneSinceRealtimeMs = now
                                    triggerSlowPaceFeedback()
                                    speakCoach("Acelere um pouco", isHighPriority = false)
                                }
                            } else if (isStrongOnTarget && (liveBpm <= 0 || liveBpm <= highHrVoiceAlertThresholdBpm)) {
                                if (paceOutOfZoneSinceRealtimeMs == 0L) {
                                    paceOutOfZoneSinceRealtimeMs = now
                                }
                                val continuousStrongMs = now - paceOutOfZoneSinceRealtimeMs
                                if (!isCurrentlySpeaking &&
                                    lastPraisedBlockIndex != activeBlockIdx &&
                                    continuousStrongMs >= toleranceMs &&
                                    now - lastPaceAlertRealtime >= toleranceMs
                                ) {
                                    lastPraisedBlockIndex = activeBlockIdx
                                    lastPaceAlertRealtime = now
                                    paceOutOfZoneSinceRealtimeMs = now
                                    speakCoach("Excelente ritmo, mantendo forte no alvo!", isHighPriority = false)
                                }
                            } else {
                                paceOutOfZoneSinceRealtimeMs = 0L
                            }
                        } else {
                            paceOutOfZoneSinceRealtimeMs = 0L
                        }
                    } else if (!isWarmupOrCooldownPhase &&
                        !isPaceBlockedByTransitionWindow &&
                        updatedSecondsInBlock >= 20 &&
                        (activeBlock?.type == RunningBlockType.WALK || isEasyOrZ2Session)
                    ) {
                        // Em Blocos de Rodagem Leve / Recuperação (Z2, EASY, RECOVERY, WALK):
                        // Usa a Frequência Cardíaca como juiz principal: se FC <= 160 bpm, NÃO pede para desacelerar.
                        // Só pede para aliviar o passo se o BPM não estiver baixando ou passar do teto leve (> 160 bpm) por > 45s.
                        paceOutOfZoneSinceRealtimeMs = 0L
                        highHrInFirstHalfSinceRealtimeMs = 0L
                        if (liveBpm > 160) {
                            if (recoveryHighHrSinceRealtimeMs == 0L) {
                                recoveryHighHrSinceRealtimeMs = now
                            }
                            if (!isCurrentlySpeaking &&
                                (now - recoveryHighHrSinceRealtimeMs) >= toleranceMs &&
                                (now - lastPaceAlertRealtime) >= toleranceMs
                            ) {
                                lastPaceAlertRealtime = now
                                recoveryHighHrSinceRealtimeMs = now
                                speakCoach("Alivie levemente o passo para recuperar os batimentos", isHighPriority = false)
                            }
                        } else {
                            recoveryHighHrSinceRealtimeMs = 0L
                        }
                    } else {
                        paceOutOfZoneSinceRealtimeMs = 0L
                        highHrInFirstHalfSinceRealtimeMs = 0L
                        recoveryHighHrSinceRealtimeMs = 0L
                    }
                }
            }
        }
    }

    // Lembrete periódico de pausa (a cada 60s contínuos em pausa: voz + vibração)
    LaunchedEffect(isPaused) {
        if (isPaused) {
            var pauseDurationMs = 0L
            while (isPaused) {
                delay(1000L)
                pauseDurationMs += 1000L
                if (pauseDurationMs >= 60000L) {
                    pauseDurationMs = 0L
                    triggerPauseReminderFeedback()
                    if (coachVoiceEnabled) {
                        speakCoach("Treino pausado")
                    }
                }
            }
        }
    }

    var isUnlocked by rememberSaveable { mutableStateOf(false) } // ESTADO TRAVADO por padrão!
    var lastInteractionTime by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    // Trava automaticamente após 5 s sem interação
    LaunchedEffect(isUnlocked, lastInteractionTime) {
        if (isUnlocked) {
            delay(5000L)
            isUnlocked = false
        }
    }

    // Trava de segurança: intercepta SEMPRE o botão Voltar do sistema durante o treino
    val hudContext = LocalContext.current
    BackHandler(enabled = true) {
        if (isUnlocked) {
            // Destravado: exibe diálogo de confirmação para encerrar
            showExitConfirmationDialog = true
        } else {
            // Travado: bloqueia saída acidental e emite feedback auditivo e visual
            AudioSynth.playTickSound(hudContext)
            Toast.makeText(
                hudContext,
                "Tela bloqueada contra toques acidentais. Toque no cadeado para destravar.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val stateColor = when {
        isGentleMode -> RunColors.phaseWalk
        isTrack400mMode && isTrackInRestState -> Color(0xFF00E5FF)
        isTrack400mMode -> Color(0xFF00E676)
        isFreeOrRaceMode && hasAnnouncedRaceTargetReached -> Color(0xFFFFD600)
        isFreeOrRaceMode -> Color(0xFF00E676)
        else -> when (currentBlock.type) {
            RunningBlockType.RUN -> RunColors.phaseRun
            RunningBlockType.WARMUP -> RunColors.phaseWarmup
            RunningBlockType.COOL_DOWN -> RunColors.phaseCooldown
            RunningBlockType.WALK -> RunColors.phaseWalk
        }
    }

    val liveRecordedGpsPoints = remember(runTrackState.recordedPointsCount, totalElapsedSeconds) {
        RunTracker.recordedPoints
    }

    val launchLiveCameraCapture: () -> Unit = {
        AudioSynth.playTickSound()
        runCatching {
            com.example.MainActivity.markIntentionalExternalNavigation(60_000L)
            val dir = java.io.File(context.filesDir, "run_route_photos")
            if (!dir.exists()) dir.mkdirs()
            val photoFile = java.io.File(
                dir,
                "live_cam_${sessionIdForCheckpoint}_${System.currentTimeMillis()}.jpg"
            )
            pendingCameraCapturePath = photoFile.absolutePath
            com.example.ui.components.RunRoutePhotoManager.savePendingLiveCameraCapturePath(
                context = context,
                sessionId = sessionIdForCheckpoint,
                filePath = photoFile.absolutePath
            )
            val photoUri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            liveRunCameraLauncher.launch(photoUri)
        }.onFailure {
            pendingCameraCapturePath = null
            com.example.ui.components.RunRoutePhotoManager.clearPendingLiveCameraCapturePath(context, sessionIdForCheckpoint)
            Toast.makeText(
                context,
                "Não foi possível abrir a câmera agora.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RunColors.bg)
    ) {
        // 0. Modo Mapa em Tempo Real ao Fundo (Estilo Strava — Opcional ON/OFF, Custo Zero)
        if (isLiveMapEnabled) {
            com.example.ui.components.LiveRunningMapBackground(
                currentLat = runTrackState.currentLatitude,
                currentLon = runTrackState.currentLongitude,
                currentBearingDegrees = runTrackState.currentBearingDegrees,
                recordedPoints = liveRecordedGpsPoints,
                layerStyle = liveMapLayerStyle,
                is3dMode = isLiveMap3d,
                recenterTrigger = liveMapRecenterTrigger,
                onUserPanDetected = { hasUserPannedLiveMap = true },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Overlay de Brilho nas Bordas da Tela (Screen Edge Glow) para feedback de Pace
        val targetPaceSecPerKm = targetPaceMinutes * 60f
        ScreenEdgeGlow(
            blockType = currentBlock.type,
            environment = environment,
            currentPaceSecPerKm = runTrackState.currentPaceSecPerKm,
            targetPaceSecPerKm = targetPaceSecPerKm,
            isGentleMode = isGentleMode,
            isFreeRunMode = isFreeOrRaceMode
        )

        val isStructuredPlanWorkout = !isFreeOrRaceMode && !isGentleMode && !isTrack400mMode
        val displayedDistanceMeters = if (isStructuredPlanWorkout && hasEnteredMainWorkoutPhase) {
            mainRunDistanceMeters
        } else {
            runTrackState.distanceMeters
        }
        val distanceLabelText = when {
            isStructuredPlanWorkout && hasEnteredMainWorkoutPhase -> "DISTÂNCIA PRINCIPAL"
            isStructuredPlanWorkout && currentBlock.type == RunningBlockType.WARMUP -> "DISTÂNCIA AQUEC."
            else -> "DISTÂNCIA TOTAL"
        }
        val distStr = remember(displayedDistanceMeters) {
            String.format(Locale.US, "%.2f km", displayedDistanceMeters / 1000f)
        }
        val isolatedBlockAvgPace = if (isStructuredPlanWorkout && hasEnteredMainWorkoutPhase && mainRunDistanceMeters >= 20 && mainRunDurationSeconds > 0) {
            ((mainRunDurationSeconds * 1000) / mainRunDistanceMeters)
        } else null
        val effectiveHudPace = runTrackState.currentPaceSecPerKm ?: isolatedBlockAvgPace
        val paceStr = remember(effectiveHudPace) {
            if (effectiveHudPace != null && effectiveHudPace in 120..1800) {
                val pMin = effectiveHudPace / 60
                val pSec = effectiveHudPace % 60
                String.format(Locale.US, "%d'%02d\"", pMin, pSec)
            } else {
                "--'--"
            }
        }
        val badgeText = when {
            isTrack400mMode && isTrackInRestState -> "AGUARDANDO LARGADA DA PRÓXIMA LAP"
            isTrack400mMode -> "LAP $trackLapNumber • TIRO 400M"
            isFreeOrRaceMode && hasAnnouncedRaceTargetReached -> "META CONCLUÍDA"
            isFreeOrRaceMode && raceTargetMeters != null &&
                runTrackState.distanceMeters >= (raceTargetMeters - 500) -> "SPRINT FINAL 500M!"
            isFreeOrRaceMode && raceTargetMeters != null -> "RITMO DE PROVA"
            isFreeOrRaceMode -> "EM CURSO"
            else -> when (currentBlock.type) {
                RunningBlockType.WARMUP -> "AQUECIMENTO"
                RunningBlockType.COOL_DOWN -> "DESAQUECIMENTO"
                RunningBlockType.RUN -> "CORRIDA"
                RunningBlockType.WALK -> "CAMINHADA"
            }
        }
        val formattedBlockTimer = remember(secondsLeftInBlock, isFreeOrRaceMode, isTrack400mMode, isTrackInRestState, trackLapElapsedSec, trackRestElapsedSec) {
            when {
                isTrack400mMode && isTrackInRestState -> {
                    val mins = trackRestElapsedSec / 60
                    val secs = trackRestElapsedSec % 60
                    String.format(Locale.US, "%02d:%02d", mins, secs)
                }
                isTrack400mMode -> {
                    val mins = trackLapElapsedSec / 60
                    val secs = trackLapElapsedSec % 60
                    String.format(Locale.US, "%02d:%02d", mins, secs)
                }
                isFreeOrRaceMode -> {
                    val hrs = secondsLeftInBlock / 3600
                    val mins = (secondsLeftInBlock % 3600) / 60
                    val secs = secondsLeftInBlock % 60
                    String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
                }
                else -> {
                    val mins = secondsLeftInBlock / 60
                    val secs = secondsLeftInBlock % 60
                    String.format("%02d:%02d", mins, secs)
                }
            }
        }
        val hrState by bleManager.connectionState.collectAsState()
        val hrBpm by bleManager.currentBpm.collectAsState()
        val isHrLive = hrBpm > 0
        val hrZoneHeartColor = when {
            !isHrLive -> Color(0xFFFF4D4D)
            hrBpm < 115 -> Color(0xFF38BDF8)
            hrBpm < 135 -> Color(0xFF00E676)
            hrBpm < 153 -> Color(0xFFFFD600)
            hrBpm < 170 -> Color(0xFFFF9100)
            else -> Color(0xFFFF1744)
        }
        val gpsStatusText = remember(runTrackState.status, isHrLive, hrState) {
            val gpsPart = when (runTrackState.status) {
                RunTrackerStatus.GOOD -> "GPS OK"
                RunTrackerStatus.SEARCHING -> "Buscando GPS..."
                RunTrackerStatus.WEAK -> "GPS fraco"
                RunTrackerStatus.NO_PERMISSION -> "Sem permissão GPS"
                else -> "GPS inativo"
            }
            val hrPart = when {
                isHrLive -> " • BLE OK"
                hrState == HrConnectionState.CONNECTING -> " • BLE conectando..."
                else -> ""
            }
            gpsPart + hrPart
        }

        val isTrack400mActiveInHud = (runTrackState.isTrack400mCalibrationEnabled || isTrack400mMode) && environment == "OUTDOOR"
        val lapSnapCooldownSec = remember(totalElapsedSeconds, runTrackState.distanceMeters, runTrackState.trackCurrentLapNumber) {
            RunTracker.getManualLapSnapCooldownRemainingSec()
        }
        val handleManualSnapLap400m: () -> Unit = {
            val effectiveSecForPace = if (isStructuredPlanWorkout && hasEnteredMainWorkoutPhase) {
                mainRunDurationSeconds.coerceAtLeast(1)
            } else {
                totalElapsedSeconds.coerceAtLeast(1)
            }
            val snappedMeters = RunTracker.snapDistanceToTrack400mMultiple(
                elapsedSec = effectiveSecForPace,
                currentDisplayedMeters = displayedDistanceMeters
            )
            if (snappedMeters != null) {
                AudioSynth.playTickSound()
                if (isStructuredPlanWorkout && hasEnteredMainWorkoutPhase) {
                    mainRunDistanceMeters = snappedMeters
                    lastTrackedGpsMeters = RunTracker.state.value.distanceMeters
                }
                val completedLaps = snappedMeters / 400
                Toast.makeText(
                    context,
                    "Volta $completedLaps aferida: ${snappedMeters}m (Pace calibrado)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        if (isLiveMapEnabled) {
            RunningHudFullscreenLiveMapOverlay(
                stateColor = stateColor,
                badgeText = badgeText,
                isHrLive = isHrLive,
                hrBpm = hrBpm,
                hrZoneHeartColor = hrZoneHeartColor,
                gpsStatusText = gpsStatusText,
                runTrackState = runTrackState,
                liveMapLayerStyle = liveMapLayerStyle,
                isLiveMap3d = isLiveMap3d,
                hasUserPannedLiveMap = hasUserPannedLiveMap,
                liveRecordedGpsPoints = liveRecordedGpsPoints,
                blocks = blocks,
                currentBlockIndex = currentBlockIndex,
                skippedBlockIndices = skippedBlockIndices,
                isStructuredPlanWorkout = isStructuredPlanWorkout,
                isTrack400mActiveInHud = isTrack400mActiveInHud,
                displayedDistanceMeters = displayedDistanceMeters,
                lapSnapCooldownSec = lapSnapCooldownSec,
                formattedBlockTimer = formattedBlockTimer,
                isFreeOrRaceMode = isFreeOrRaceMode,
                distStr = distStr,
                paceStr = paceStr,
                onToggleLayerStyle = {
                    AudioSynth.playTickSound()
                    liveMapLayerStyle = if (liveMapLayerStyle == com.example.ui.components.LiveRunMapLayerStyle.STREET_LIGHT) {
                        com.example.ui.components.LiveRunMapLayerStyle.SATELLITE
                    } else {
                        com.example.ui.components.LiveRunMapLayerStyle.STREET_LIGHT
                    }
                },
                onToggle3d = {
                    AudioSynth.playTickSound()
                    isLiveMap3d = !isLiveMap3d
                },
                onRecenter = {
                    AudioSynth.playTickSound()
                    hasUserPannedLiveMap = false
                    liveMapRecenterTrigger++
                },
                onSnapLap400m = handleManualSnapLap400m,
                onCloseMap = {
                    AudioSynth.playTickSound()
                    isLiveMapEnabled = false
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // a) & b) Cabeçalho de Status/Pílulas e Painel de Fase (Pista 400m / Prova / Barra de Blocos)
                RunningHudHeaderAndPhaseSection(
                    plan = plan,
                    environment = environment,
                    isLiveMapEnabled = isLiveMapEnabled,
                    isTrack400mMode = isTrack400mMode,
                    isFreeOrRaceMode = isFreeOrRaceMode,
                    isGentleMode = isGentleMode,
                    freeRaceModeLabel = freeRaceMode?.hudHeaderLabel,
                    raceTargetMeters = raceTargetMeters,
                    hasAnnouncedRaceTargetReached = hasAnnouncedRaceTargetReached,
                    isSystemGpsProviderOn = isSystemGpsProviderOn,
                    runTrackState = runTrackState,
                    trackLapNumber = trackLapNumber,
                    isTrackInRestState = isTrackInRestState,
                    isTrackRestPaused = isTrackRestPaused,
                    trackLapStartGpsMeters = trackLapStartGpsMeters,
                    trackTargetRestSec = trackTargetRestSec,
                    liveRecordedSplits = liveRecordedSplits,
                    blocks = blocks,
                    currentBlockIndex = currentBlockIndex,
                    skippedBlockIndices = skippedBlockIndices,
                    totalElapsedSeconds = totalElapsedSeconds,
                    baselinePaceMinPerKm = baselinePaceMinPerKm,
                    onEnvironmentChanged = onEnvironmentChanged,
                    onToggleTrackRestPause = {
                        AudioSynth.playTickSound()
                        isTrackRestPaused = !isTrackRestPaused
                    },
                    onAdd30sTrackRest = {
                        AudioSynth.playTickSound()
                        trackTargetRestSec += 30
                    },
                    onStartNextLap400m = {
                        AudioSynth.playTickSound()
                        if (liveRecordedSplits.isNotEmpty()) {
                            val lastIdx = liveRecordedSplits.lastIndex
                            val lastSplit = liveRecordedSplits[lastIdx]
                            liveRecordedSplits[lastIdx] = lastSplit.copy(
                                phaseTag = "LAP_400M|REST:$trackRestElapsedSec"
                            )
                            savedSplitsJson = liveRecordedSplits.toJsonString()
                        }
                        trackLapNumber++
                        trackLapStartGpsMeters = runTrackState.distanceMeters
                        trackLapElapsedSec = 0
                        trackRestElapsedSec = 0
                        isTrackRestPaused = false
                        trackTargetRestSec = 120
                        isTrackInRestState = false
                        triggerBlockTransitionFeedback()
                        speakCoach(
                            RunTracker.buildTrack400mStartAnnouncement(trackLapNumber),
                            isHighPriority = true
                        )
                    },
                    onManualFinishLap400m = {
                        AudioSynth.playTickSound()
                        val completedLapNum = trackLapNumber
                        val lapDurSec = trackLapElapsedSec.coerceAtLeast(1)
                        val lapPaceSecPerKm = ((lapDurSec * 1000.0) / 400.0).roundToInt()
                        val avgBpm = if (splitHrSamples.isNotEmpty()) splitHrSamples.average().toInt() else bleManager.currentBpm.value.takeIf { it > 0 }
                        liveRecordedSplits.add(
                            RecordedKmSplit(
                                splitNumber = completedLapNum,
                                splitLabel = "LAP $completedLapNum (400m)",
                                distanceMeters = 400,
                                durationSec = lapDurSec,
                                paceSecPerKm = lapPaceSecPerKm,
                                avgHr = avgBpm,
                                phaseTag = "LAP_400M|REST:0"
                            )
                        )
                        savedSplitsJson = liveRecordedSplits.toJsonString()
                        lastSplitDistanceMeters = runTrackState.distanceMeters
                        lastSplitElapsedSec = totalElapsedSeconds
                        splitHrSamples.clear()
                        isTrackInRestState = true
                        trackRestElapsedSec = 0
                        triggerBlockTransitionFeedback()
                        speakCoach(
                            RunTracker.buildTrack400mLapAnnouncement(completedLapNum, lapDurSec),
                            isHighPriority = true
                        )
                    }
                )

                // c..g) Painel Central de Métricas
                RunningHudCenterMetricsSection(
                    isLiveMapEnabled = false,
                    isLiveMapCompactCard = false,
                    stateColor = stateColor,
                    badgeText = badgeText,
                    gpsStatusText = gpsStatusText,
                    runTrackerStatus = runTrackState.status,
                    isTrack400mMode = isTrack400mMode,
                    isTrackInRestState = isTrackInRestState,
                    isFreeOrRaceMode = isFreeOrRaceMode,
                    isPaused = isPaused,
                    hudFaceStyle = hudFaceStyle,
                    formattedBlockTimer = formattedBlockTimer,
                    paceStr = paceStr,
                    distStr = distStr,
                    distanceLabelText = distanceLabelText,
                    isHrLive = isHrLive,
                    hrBpm = hrBpm,
                    hrZoneHeartColor = hrZoneHeartColor,
                    mediaIsPlaying = mediaTrackInfo.isPlaying,
                    livePhotoCount = livePhotoCount,
                    isTrack400mActiveInHud = isTrack400mActiveInHud,
                    displayedDistanceMeters = displayedDistanceMeters,
                    lapSnapCooldownSec = lapSnapCooldownSec,
                    blocks = blocks,
                    currentBlockIndex = currentBlockIndex,
                    skippedBlockIndices = skippedBlockIndices,
                    isStructuredPlanWorkout = isStructuredPlanWorkout,
                    onSetLiveMapCompactCard = { compact ->
                        AudioSynth.playTickSound()
                        isLiveMapCompactCard = compact
                    },
                    onSnapLap400m = handleManualSnapLap400m,
                    onOpenFullscreenHrModal = {
                        AudioSynth.playTickSound()
                        showHudFullscreenHrModal = true
                    },
                    onLaunchLiveCamera = launchLiveCameraCapture,
                    modifier = Modifier
                )

                // h) Barra Inferior de Botões / Controles (Player de Música + Pular Bloco + Cadeado / Pausar / Parar)
                RunningHudBottomControlsSection(
                    isLiveMapEnabled = isLiveMapEnabled,
                    isLiveMapCompactCard = isLiveMapCompactCard,
                    mediaTrackDisplayLabel = mediaTrackInfo.displayLabel,
                    mediaTrackHasTitle = mediaTrackInfo.track.isNotBlank(),
                    mediaIsPlaying = mediaTrackInfo.isPlaying,
                    isGentleMode = isGentleMode,
                    isFreeOrRaceMode = isFreeOrRaceMode,
                    currentBlockIndex = currentBlockIndex,
                    blocks = blocks,
                    currentBlockType = currentBlock.type,
                    isUnlocked = isUnlocked,
                    isPaused = isPaused,
                    livePhotoCount = livePhotoCount,
                    onSkipCurrentBlock = {
                        AudioSynth.playTickSound()
                        lastInteractionTime = SystemClock.elapsedRealtime()
                        val now = SystemClock.elapsedRealtime()
                        val newSkipped = skippedBlockIndices + currentBlockIndex
                        var targetEffectiveSec = 0
                        var foundNext = false
                        for (i in blocks.indices) {
                            if (i in newSkipped) continue
                            if (i > currentBlockIndex) {
                                foundNext = true
                                break
                            }
                            targetEffectiveSec += blocks[i].durationSec
                        }
                        if (!foundNext) {
                            targetEffectiveSec = activeWorkoutDurationSec
                        }
                        accumulatedElapsedMs = targetEffectiveSec * 1000L
                        lastTickRealtime = now
                        RunTracker.setSessionClockElapsedMs(targetEffectiveSec * 1000L, now)
                        skippedBlockIndices = newSkipped
                    },
                    onLaunchLiveCamera = launchLiveCameraCapture,
                    onUnlock = {
                        AudioSynth.playTickSound()
                        isUnlocked = true
                        lastInteractionTime = SystemClock.elapsedRealtime()
                    },
                    onLock = {
                        AudioSynth.playTickSound()
                        isUnlocked = false
                    },
                    onToggleLiveMap = {
                        AudioSynth.playTickSound()
                        val turningOn = !isLiveMapEnabled
                        isLiveMapEnabled = turningOn
                        if (turningOn) {
                            isLiveMapCompactCard = true
                            hasUserPannedLiveMap = false
                            liveMapRecenterTrigger++
                        }
                    },
                    onTogglePause = {
                        AudioSynth.playTickSound()
                        lastInteractionTime = SystemClock.elapsedRealtime()
                        if (!isPaused) {
                            val now = SystemClock.elapsedRealtime()
                            RunTracker.pause()
                            val pausedElapsedMs = RunTracker.getSessionElapsedMs(now)
                            accumulatedElapsedMs = pausedElapsedMs
                            lastTickRealtime = now
                            isPaused = true
                            val pausedElapsedSec = (pausedElapsedMs / 1000L).toInt().coerceAtLeast(1)
                            val estFallback = RunTracker.estimateFallbackDistanceMeters(
                                plan = plan,
                                durationSec = pausedElapsedSec,
                                skippedIndices = skippedBlockIndices,
                                baselinePaceMinPerKm = baselinePaceMinPerKm
                            )
                            runCatching {
                                RunTracker.saveActiveWorkoutCheckpoint(
                                    context = context,
                                    sessionId = sessionIdForCheckpoint,
                                    startTimestampMs = sessionStartTimestampMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                    weekNumber = plan.weekNumber,
                                    dayNumber = dayNumber,
                                    sessionType = plan.sessionType,
                                    environment = environment,
                                    isGentleMode = isGentleMode,
                                    shoeName = defaultShoeName,
                                    elapsedSec = pausedElapsedSec,
                                    distanceMeters = runTrackState.distanceMeters,
                                    fallbackEstimatedMeters = estFallback,
                                    mainRunDurationSec = mainRunDurationSeconds,
                                    mainRunDistanceMeters = mainRunDistanceMeters,
                                    routePointsJson = if (RunTracker.recordedPoints.isNotEmpty()) RunTracker.getRoutePointsJson() else null,
                                    kmSplitsJson = liveRecordedSplits.toJsonString(),
                                    hrTimeline = runCatching { bleManager.getHrTimelineString() }.getOrDefault(""),
                                    workoutBlockLogsJson = RunTracker.getBlockUnintendedWalkJson(),
                                    skippedIndices = skippedBlockIndices,
                                    pendingSummarySave = true,
                                    forceImmediateSave = true
                                )
                            }
                        } else {
                            RunTracker.resume()
                            lastTickRealtime = SystemClock.elapsedRealtime()
                            accumulatedElapsedMs = RunTracker.getSessionElapsedMs(lastTickRealtime)
                            isPaused = false
                        }
                    },
                    onConfirmFinish = {
                        finishSessionWithMetrics(totalElapsedSeconds)
                    },
                    onUserInteraction = {
                        lastInteractionTime = SystemClock.elapsedRealtime()
                    }
                )
            }
        }
    }

    // (C) Diálogos de Confirmação, Monitor Cardíaco em Tela Cheia e Permissão de Mídia
    RunningHudDialogsSection(
        showExitConfirmationDialog = showExitConfirmationDialog,
        showHudFullscreenHrModal = showHudFullscreenHrModal,
        showMediaMetadataPermissionDialog = showMediaMetadataPermissionDialog,
        totalElapsedSeconds = totalElapsedSeconds,
        bleManager = bleManager,
        athleteAge = athleteAge,
        calibratedMaxHrBpm = calibratedMaxHrBpm,
        calibratedLt1Bpm = calibratedLt1Bpm,
        calibratedLt2Bpm = calibratedLt2Bpm,
        onDismissExitDialog = { showExitConfirmationDialog = false },
        onConfirmFinishFromExitDialog = {
            showExitConfirmationDialog = false
            finishSessionWithMetrics(totalElapsedSeconds)
        },
        onDiscardFromExitDialog = {
            showExitConfirmationDialog = false
            AudioSynth.playTickSound()
            releaseScreenPinningIfNeeded()
            onCancelSession()
        },
        onDismissFullscreenHrModal = { showHudFullscreenHrModal = false },
        onDismissMediaPermissionDialog = { showMediaMetadataPermissionDialog = false }
    )
}

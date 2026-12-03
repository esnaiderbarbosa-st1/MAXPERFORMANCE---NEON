@file:OptIn(ExperimentalFoundationApi::class)

package com.example.ui.screens

import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.model.RunHudFaceStyle
import com.example.data.model.toHrTimelineList
import com.example.engine.RunningBlock
import com.example.engine.RunningBlockType
import com.example.services.HeartRateBleManager
import com.example.services.RunTrackerStatus
import com.example.ui.components.VectorCameraIcon
import com.example.ui.components.VectorMapWithPinIcon
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun HoldToStopButton(
    onConfirm: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMs: Long = 1500L
) {
    val context = LocalContext.current
    var isHolding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var showHint by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var hintJob by remember { mutableStateOf<Job?>(null) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .semantics {
                    contentDescription = "Segure para parar o treino"
                    onLongClick("Parar treino") {
                        onConfirm()
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onInteraction()
                            hintJob?.cancel()
                            showHint = false

                            isHolding = true
                            progress = 0f
                            val startTime = SystemClock.elapsedRealtime()
                            holdJob?.cancel()
                            holdJob = scope.launch {
                                while (isActive) {
                                    val elapsed = SystemClock.elapsedRealtime() - startTime
                                    progress = (elapsed.toFloat() / holdDurationMs).coerceIn(0f, 1f)
                                    if (elapsed >= holdDurationMs) {
                                        isHolding = false
                                        progress = 1f
                                        try {
                                            val vibrator = ContextCompat.getSystemService(context, Vibrator::class.java)
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                vibrator?.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
                                            } else {
                                                @Suppress("DEPRECATION")
                                                vibrator?.vibrate(100)
                                            }
                                        } catch (_: Exception) {}
                                        AudioSynth.playTickSound()
                                        onConfirm()
                                        break
                                    }
                                    delay(16L)
                                }
                            }
                            try {
                                awaitRelease()
                            } finally {
                                val pressDuration = SystemClock.elapsedRealtime() - startTime
                                holdJob?.cancel()
                                holdJob = null
                                isHolding = false
                                val completed = progress >= 1f
                                progress = 0f

                                if (!completed && pressDuration < 300L) {
                                    hintJob?.cancel()
                                    hintJob = scope.launch {
                                        showHint = true
                                        delay(2000L)
                                        showHint = false
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = RunColors.surface,
                border = BorderStroke(1.5.dp, RunColors.border)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Segure para parar o treino",
                        tint = RunColors.alert,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            if (isHolding && progress > 0f) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = RunColors.alert,
                    strokeWidth = 3.dp,
                    trackColor = Color.Transparent
                )
            }
        }

        Text(
            text = if (showHint) "Segure para encerrar o treino" else "Parar",
            color = if (showHint) RunColors.alert else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible
        )
    }
}

@Composable
internal fun RunningHudCenterMetricsSection(
    isLiveMapEnabled: Boolean,
    isLiveMapCompactCard: Boolean,
    stateColor: Color,
    badgeText: String,
    gpsStatusText: String,
    runTrackerStatus: RunTrackerStatus,
    isTrack400mMode: Boolean,
    isTrackInRestState: Boolean,
    isFreeOrRaceMode: Boolean,
    isPaused: Boolean,
    hudFaceStyle: RunHudFaceStyle,
    formattedBlockTimer: String,
    paceStr: String,
    distStr: String,
    distanceLabelText: String,
    isHrLive: Boolean,
    hrBpm: Int,
    hrZoneHeartColor: Color,
    mediaIsPlaying: Boolean,
    livePhotoCount: Int,
    isTrack400mActiveInHud: Boolean,
    displayedDistanceMeters: Int,
    lapSnapCooldownSec: Int,
    blocks: List<RunningBlock>,
    currentBlockIndex: Int,
    skippedBlockIndices: Set<Int>,
    isStructuredPlanWorkout: Boolean,
    onSetLiveMapCompactCard: (Boolean) -> Unit,
    onSnapLap400m: () -> Unit,
    onOpenFullscreenHrModal: () -> Unit,
    onLaunchLiveCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (isLiveMapEnabled && isLiveMapCompactCard) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Bottom
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Surface(
                color = Color(0xEC0B111C),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, stateColor.copy(alpha = 0.45f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("strava_live_map_bottom_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = stateColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                            Text(
                                text = "• $gpsStatusText",
                                color = if (runTrackerStatus == RunTrackerStatus.GOOD) RunColors.phaseWalk else RunColors.phaseWarmup,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Surface(
                            onClick = { onSetLiveMapCompactCard(false) },
                            color = Color(0xFF151E2E),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("btn_expand_hud_from_map")
                        ) {
                            Text(
                                text = "⤢ Expandir",
                                color = Color(0xFF00E5FF),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    HudTrack400mLiveCalibrationCard(
                        isEnabled = isTrack400mActiveInHud,
                        displayedDistanceMeters = displayedDistanceMeters,
                        cooldownRemainingSec = lapSnapCooldownSec,
                        onSnapLap400m = onSnapLap400m
                    )

                    HudNextBlockIndicatorPill(
                        blocks = blocks,
                        currentBlockIndex = currentBlockIndex,
                        skippedBlockIndices = skippedBlockIndices,
                        isStructuredWorkout = isStructuredPlanWorkout
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = formattedBlockTimer,
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = if (isFreeOrRaceMode) "TEMPO" else "TEMPO BLOCO",
                                color = RunColors.textSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(RunColors.border))

                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = paceStr,
                                color = Color(0xFF00E676),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "RITMO / KM",
                                color = RunColors.textSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(RunColors.border))

                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = distStr,
                                color = RunColors.brandText,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "DISTÂNCIA",
                                color = RunColors.textSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onOpenFullscreenHrModal,
                            color = if (isHrLive) hrZoneHeartColor.copy(alpha = 0.16f) else Color(0xFF151922),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isHrLive) hrZoneHeartColor.copy(alpha = 0.55f) else Color(0xFF262D3D))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isHrLive) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Batimentos",
                                    tint = hrZoneHeartColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isHrLive) "$hrBpm" else "--",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Surface(
                            color = Color(0xFF151922),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF262D3D))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        AudioSynth.playTickSound()
                                        MainActivity.dispatchMediaKeyEvent(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.SkipPrevious, contentDescription = "Anterior", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        AudioSynth.playTickSound()
                                        MainActivity.dispatchMediaKeyEvent(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = if (mediaIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color(0xFF00E676),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        AudioSynth.playTickSound()
                                        MainActivity.dispatchMediaKeyEvent(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "Próxima", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        AudioSynth.playTickSound()
                                        MainActivity.openMusicOrSpotifyPlayer(context)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = "Abrir Música", tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Surface(
                            onClick = onLaunchLiveCamera,
                            color = if (livePhotoCount > 0) Color(0xFF271A07) else Color(0xFF151922),
                            shape = if (livePhotoCount > 0) RoundedCornerShape(20.dp) else CircleShape,
                            border = BorderStroke(
                                1.2.dp,
                                if (livePhotoCount > 0) Color(0xFFFBBF24).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (livePhotoCount > 0) 10.dp else 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                VectorCameraIcon(
                                    modifier = Modifier.size(17.dp),
                                    tint = Color.White
                                )
                                if (livePhotoCount > 0) {
                                    Text(
                                        text = "$livePhotoCount",
                                        color = Color(0xFFFBBF24),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = if (isLiveMapEnabled) {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xD90A101A))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                    .padding(12.dp)
            } else {
                Modifier.fillMaxWidth()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLiveMapEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        onClick = { onSetLiveMapCompactCard(true) },
                        color = Color(0xFF151E2E),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("btn_collapse_hud_to_map_card")
                    ) {
                        Text(
                            text = "⤡ Recolher p/ Mapa",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = badgeText,
                color = stateColor,
                fontSize = if (isTrack400mMode && isTrackInRestState) 16.sp else 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
                maxLines = 1,
                softWrap = false
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RunHudStyledMetricValue(
                    text = formattedBlockTimer,
                    faceStyle = hudFaceStyle,
                    fontSize = if (isFreeOrRaceMode) 52.sp else 62.sp,
                    defaultColor = Color.White.copy(alpha = if (isPaused) 0.5f else 1f),
                    retroColor = Color(0xFF00E676).copy(alpha = if (isPaused) 0.5f else 1f),
                    isPrimaryChrono = true,
                    modifier = Modifier.testTag("hud_main_timer_display")
                )
                if (isPaused) {
                    Surface(
                        color = RunColors.brandText,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = "PAUSADO",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenFullscreenHrModal,
                color = if (isHrLive) {
                    hrZoneHeartColor.copy(alpha = 0.14f)
                } else {
                    Color(0xFF151922)
                },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (isHrLive) hrZoneHeartColor.copy(alpha = 0.55f) else Color(0xFF262D3D)
                ),
                modifier = Modifier
                    .clickable(onClick = onOpenFullscreenHrModal)
                    .testTag("hud_bpm_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isHrLive) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Abrir Monitor Cardíaco em Tela Cheia",
                        tint = hrZoneHeartColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (isHrLive) "$hrBpm bpm" else "-- bpm",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Surface(
                color = RunColors.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, RunColors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RunHudStyledMetricValue(
                            text = distStr,
                            faceStyle = hudFaceStyle,
                            fontSize = if (hudFaceStyle == RunHudFaceStyle.CLEAN_PRO) 38.sp else 32.sp,
                            defaultColor = RunColors.brandText,
                            retroColor = Color(0xFF00E676),
                            isPrimaryChrono = false,
                            modifier = Modifier.testTag("hud_total_distance_display")
                        )
                        Text(distanceLabelText, color = RunColors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(48.dp)
                            .background(RunColors.border)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RunHudStyledMetricValue(
                            text = paceStr,
                            faceStyle = hudFaceStyle,
                            fontSize = if (hudFaceStyle == RunHudFaceStyle.CLEAN_PRO) 38.sp else 32.sp,
                            defaultColor = Color.White,
                            retroColor = Color(0xFFFFD600),
                            isPrimaryChrono = false,
                            modifier = Modifier.testTag("hud_current_pace_display")
                        )
                        Text(
                            text = if (isFreeOrRaceMode) "RITMO ATUAL" else "PACE DO BLOCO",
                            color = RunColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HudTrack400mLiveCalibrationCard(
                isEnabled = isTrack400mActiveInHud,
                displayedDistanceMeters = displayedDistanceMeters,
                cooldownRemainingSec = lapSnapCooldownSec,
                onSnapLap400m = onSnapLap400m
            )

            HudNextBlockIndicatorPill(
                blocks = blocks,
                currentBlockIndex = currentBlockIndex,
                skippedBlockIndices = skippedBlockIndices,
                isStructuredWorkout = isStructuredPlanWorkout
            )

            Surface(
                color = RunColors.surface,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = gpsStatusText,
                    color = if (runTrackerStatus == RunTrackerStatus.GOOD) RunColors.phaseWalk else RunColors.phaseWarmup,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
internal fun RunningHudBottomControlsSection(
    isLiveMapEnabled: Boolean,
    isLiveMapCompactCard: Boolean,
    mediaTrackDisplayLabel: String,
    mediaTrackHasTitle: Boolean,
    mediaIsPlaying: Boolean,
    isGentleMode: Boolean,
    isFreeOrRaceMode: Boolean,
    currentBlockIndex: Int,
    blocks: List<RunningBlock>,
    currentBlockType: RunningBlockType,
    isUnlocked: Boolean,
    isPaused: Boolean,
    livePhotoCount: Int,
    onSkipCurrentBlock: () -> Unit,
    onLaunchLiveCamera: () -> Unit,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    onToggleLiveMap: () -> Unit,
    onTogglePause: () -> Unit,
    onConfirmFinish: () -> Unit,
    onUserInteraction: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isLiveMapEnabled || !isLiveMapCompactCard) {
            Surface(
                color = Color(0xFF151922),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF262D3D)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_media_controls_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                AudioSynth.playTickSound()
                                MainActivity.openMusicOrSpotifyPlayer(context)
                            }
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Abrir Player de Música",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = mediaTrackDisplayLabel,
                            color = when {
                                mediaTrackHasTitle -> Color.White
                                mediaIsPlaying -> Color(0xFF00E5FF)
                                else -> RunColors.textSecondary
                            },
                            fontSize = 12.sp,
                            fontWeight = if (mediaTrackHasTitle || mediaIsPlaying) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f)
                                .basicMarquee()
                                .testTag("hud_media_track_title")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                MainActivity.dispatchMediaKeyEvent(
                                    context,
                                    KeyEvent.KEYCODE_MEDIA_PREVIOUS
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Faixa Anterior",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                MainActivity.dispatchMediaKeyEvent(
                                    context,
                                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (mediaIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play / Pause Música",
                                tint = Color(0xFF00E676),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                MainActivity.dispatchMediaKeyEvent(
                                    context,
                                    KeyEvent.KEYCODE_MEDIA_NEXT
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Próxima Faixa",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        val canShowSkipBlockPill = !isGentleMode &&
            !isFreeOrRaceMode &&
            currentBlockIndex in blocks.indices &&
            (currentBlockType == RunningBlockType.WARMUP || isUnlocked)

        if (canShowSkipBlockPill) {
            Surface(
                onClick = onSkipCurrentBlock,
                color = Color(0xFF151922),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .testTag("hud_skip_block_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Pular etapa do treino",
                        tint = RunColors.brandText,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (currentBlockType == RunningBlockType.WARMUP) "Pular aquecimento" else "Pular bloco",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (!isUnlocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onLaunchLiveCamera,
                    color = if (livePhotoCount > 0) Color(0xFF271A07) else Color(0xFF151922),
                    shape = if (livePhotoCount > 0) RoundedCornerShape(24.dp) else CircleShape,
                    border = BorderStroke(
                        1.2.dp,
                        if (livePhotoCount > 0) Color(0xFFFBBF24).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.72f)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(min = 48.dp)
                        .testTag("hud_live_camera_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (livePhotoCount > 0) 12.dp else 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VectorCameraIcon(
                            modifier = Modifier.size(21.dp),
                            tint = Color.White
                        )
                        if (livePhotoCount > 0) {
                            Text(
                                text = "$livePhotoCount",
                                color = Color(0xFFFBBF24),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onUnlock,
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = RunColors.surface,
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.5.dp, RunColors.border),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Destravar controles do treino",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleLiveMap,
                        color = if (isLiveMapEnabled) Color(0xFF0C273D) else Color(0xFF151922),
                        shape = CircleShape,
                        border = BorderStroke(
                            1.2.dp,
                            if (isLiveMapEnabled) Color(0xFF00E676).copy(alpha = 0.85f) else Color(0xFF00E5FF).copy(alpha = 0.8f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hud_toggle_live_map_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            VectorMapWithPinIcon(
                                modifier = Modifier.size(22.dp),
                                tint = Color.White,
                                pinColor = if (isLiveMapEnabled) Color(0xFF00E676) else Color(0xFF00E5FF)
                            )
                        }
                    }
                    Text(
                        text = "Mapa",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(
                        onClick = onLock,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = RunColors.surface,
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.5.dp, RunColors.border),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = "Travar controles do treino",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "Travar",
                        color = RunColors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleLiveMap,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("hud_toggle_live_map_button_unlocked"),
                        shape = CircleShape,
                        color = if (isLiveMapEnabled) Color(0xFF0C273D) else RunColors.surface,
                        border = BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.75f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            VectorMapWithPinIcon(
                                modifier = Modifier.size(26.dp),
                                tint = Color.White,
                                pinColor = Color(0xFF00E5FF)
                            )
                        }
                    }
                    Text(
                        text = "Mapa",
                        color = Color(0xFF00E5FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onTogglePause,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = RunColors.surface,
                        border = BorderStroke(1.5.dp, RunColors.border)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Retomar treino" else "Pausar treino",
                                tint = RunColors.alert,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isPaused) "Retomar" else "Pausar",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                HoldToStopButton(
                    onConfirm = onConfirmFinish,
                    onInteraction = onUserInteraction
                )
            }
        }
    }
}

@Composable
internal fun RunningHudDialogsSection(
    showExitConfirmationDialog: Boolean,
    showHudFullscreenHrModal: Boolean,
    showMediaMetadataPermissionDialog: Boolean,
    totalElapsedSeconds: Int,
    bleManager: HeartRateBleManager,
    athleteAge: Int? = null,
    calibratedMaxHrBpm: Int? = null,
    calibratedLt1Bpm: Int? = null,
    calibratedLt2Bpm: Int? = null,
    onDismissExitDialog: () -> Unit,
    onConfirmFinishFromExitDialog: () -> Unit,
    onDiscardFromExitDialog: () -> Unit,
    onDismissFullscreenHrModal: () -> Unit,
    onDismissMediaPermissionDialog: () -> Unit
) {
    val context = LocalContext.current

    if (showExitConfirmationDialog) {
        val formattedElapsed = String.format(
            Locale.US,
            "%02d:%02d",
            totalElapsedSeconds / 60,
            totalElapsedSeconds % 60
        )

        AlertDialog(
            onDismissRequest = onDismissExitDialog,
            title = {
                Text(
                    text = "Encerrar treino?",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "Tempo decorrido: $formattedElapsed\n\nDeseja encerrar a sessão atual?",
                        color = RunColors.textSecondary,
                        fontSize = 14.sp
                    )
                    HoldToStopButton(
                        onConfirm = onConfirmFinishFromExitDialog,
                        onInteraction = {}
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDiscardFromExitDialog,
                        border = BorderStroke(1.dp, RunColors.alert)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Descartar treino",
                            tint = RunColors.alert,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "DESCARTAR TREINO",
                            color = RunColors.alert,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = {
                            onDismissExitDialog()
                            AudioSynth.playTickSound()
                        }
                    ) {
                        Text(
                            text = "CONTINUAR",
                            color = RunColors.brandText,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            containerColor = RunColors.surface
        )
    }

    if (showHudFullscreenHrModal) {
        val hudLiveBpm by bleManager.currentBpm.collectAsState()
        val hudHrSamples = remember(hudLiveBpm, totalElapsedSeconds) {
            bleManager.getHrTimelineString().toHrTimelineList()
        }
        FullscreenHeartRateModal(
            currentBpm = hudLiveBpm,
            avgBpm = bleManager.getAverageBpm(),
            maxBpm = bleManager.getMaxBpm(),
            athleteAge = athleteAge,
            calibratedMaxHrBpm = calibratedMaxHrBpm,
            calibratedLt1Bpm = calibratedLt1Bpm,
            calibratedLt2Bpm = calibratedLt2Bpm,
            hrSamples = hudHrSamples,
            durationSeconds = totalElapsedSeconds,
            onDismiss = onDismissFullscreenHrModal
        )
    }

    if (showMediaMetadataPermissionDialog) {
        AlertDialog(
            onDismissRequest = onDismissMediaPermissionDialog,
            title = {
                Text(
                    text = "Exibir nome da música no HUD",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Para o MAX ler automaticamente o título da faixa e o artista do YouTube Music, Spotify ou Deezer em tempo real, ative a permissão de leitura de mídia/notificações para o app (basta fazer 1 única vez).",
                    color = RunColors.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissMediaPermissionDialog()
                        AudioSynth.playTickSound()
                        MainActivity.openNotificationListenerSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RunColors.brand,
                        contentColor = Color.White
                    )
                ) {
                    Text("Ativar agora (1x)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDismissMediaPermissionDialog()
                        AudioSynth.playTickSound()
                        MainActivity.openMusicOrSpotifyPlayer(context)
                    }
                ) {
                    Text("Abrir Player", color = RunColors.brandText, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = RunColors.surface
        )
    }
}

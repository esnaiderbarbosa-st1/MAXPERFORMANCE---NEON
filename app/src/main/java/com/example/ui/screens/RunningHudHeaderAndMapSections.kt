package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.data.model.RecordedKmSplit
import com.example.engine.RunningBlock
import com.example.engine.RunningBlockType
import com.example.engine.RunningWorkoutPlan
import com.example.services.RunTrackState
import com.example.services.RunTracker
import com.example.services.RunTrackerStatus
import com.example.ui.components.LiveRunMapLayerStyle
import com.example.ui.components.VectorCenterTargetIcon
import com.example.ui.components.VectorMapLayersIcon
import com.example.ui.components.VectorMapWithPinIcon
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun RunningHudFullscreenLiveMapOverlay(
    stateColor: Color,
    badgeText: String,
    isHrLive: Boolean,
    hrBpm: Int,
    hrZoneHeartColor: Color,
    gpsStatusText: String,
    runTrackState: RunTrackState,
    liveMapLayerStyle: LiveRunMapLayerStyle,
    isLiveMap3d: Boolean,
    hasUserPannedLiveMap: Boolean,
    liveRecordedGpsPoints: List<RunTracker.RecordedGpsPoint>,
    blocks: List<RunningBlock>,
    currentBlockIndex: Int,
    skippedBlockIndices: Set<Int>,
    isStructuredPlanWorkout: Boolean,
    isTrack400mActiveInHud: Boolean,
    displayedDistanceMeters: Int,
    lapSnapCooldownSec: Int,
    formattedBlockTimer: String,
    isFreeOrRaceMode: Boolean,
    distStr: String,
    paceStr: String,
    onToggleLayerStyle: () -> Unit,
    onToggle3d: () -> Unit,
    onRecenter: () -> Unit,
    onSnapLap400m: () -> Unit,
    onCloseMap: () -> Unit
) {
    // MODO MAPA AO VIVO EM TELA CHEIA COM MINI-HUD COMPACTO (SEM FUNDO ESCURO COBRINDO O MAPA)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Topo Flutuante Compacto: Status + Alternância Satélite/Ruas + 2D/3D + Centralizar + Aviso GPS + Próximo Bloco
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = Color(0xE60A101A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = stateColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                            if (isHrLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = hrZoneHeartColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "$hrBpm bpm",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                        Text(
                            text = gpsStatusText,
                            color = if (runTrackState.status == RunTrackerStatus.GOOD) RunColors.phaseWalk else RunColors.phaseWarmup,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = onToggleLayerStyle,
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF152238),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.75f)),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("btn_live_map_layers")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                VectorMapLayersIcon(
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFF00E5FF)
                                )
                                Text(
                                    text = if (liveMapLayerStyle == LiveRunMapLayerStyle.STREET_LIGHT) "Ruas" else "Satélite",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Surface(
                            onClick = onToggle3d,
                            shape = RoundedCornerShape(10.dp),
                            color = if (isLiveMap3d) Color(0xFF082F49) else Color(0xFF151922),
                            border = BorderStroke(
                                1.dp,
                                if (isLiveMap3d) Color(0xFF00E676) else Color(0xFF475569)
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("btn_live_map_3d_toggle")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Text(
                                    text = if (isLiveMap3d) "3D" else "2D",
                                    color = if (isLiveMap3d) Color(0xFF00E676) else Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Surface(
                            onClick = onRecenter,
                            shape = CircleShape,
                            color = if (hasUserPannedLiveMap) Color(0xFF082F49) else Color(0xFF151922),
                            border = BorderStroke(
                                1.dp,
                                if (hasUserPannedLiveMap) Color(0xFFFFD600) else Color(0xFF38BDF8).copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("btn_live_map_recenter")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                VectorCenterTargetIcon(
                                    modifier = Modifier.size(18.dp),
                                    tint = if (hasUserPannedLiveMap) Color(0xFFFFD600) else Color.White
                                )
                            }
                        }
                    }
                }
            }

            if (liveRecordedGpsPoints.size < 2) {
                Surface(
                    color = Color(0xE60F172A),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_map_waiting_gps_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        VectorMapWithPinIcon(
                            modifier = Modifier.size(15.dp),
                            tint = Color(0xFF38BDF8),
                            pinColor = Color(0xFF00E676)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Aguardando deslocamento GPS para desenhar o traçado...",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            HudNextBlockIndicatorPill(
                blocks = blocks,
                currentBlockIndex = currentBlockIndex,
                skippedBlockIndices = skippedBlockIndices,
                isStructuredWorkout = isStructuredPlanWorkout
            )
        }

        // Área central 100% livre para visualização e interação com o Mapa ao Vivo
        Spacer(modifier = Modifier.weight(1f))

        // Mini-HUD Flutuante Compacto no Rodapé: Tempo, Distância, Pace Atual e Botão Voltar para Métricas / Fechar Mapa
        Surface(
            color = Color(0xF00B111C),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.2.dp, stateColor.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("strava_live_map_bottom_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HudTrack400mLiveCalibrationCard(
                    isEnabled = isTrack400mActiveInHud,
                    displayedDistanceMeters = displayedDistanceMeters,
                    cooldownRemainingSec = lapSnapCooldownSec,
                    onSnapLap400m = onSnapLap400m
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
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
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(32.dp)
                            .background(RunColors.border)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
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
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(32.dp)
                            .background(RunColors.border)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = paceStr,
                            color = Color(0xFF00E676),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "PACE ATUAL",
                            color = RunColors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = onCloseMap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("btn_live_map_close"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF152238),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = 0.75f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Voltar para Métricas / Fechar Mapa",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "VOLTAR PARA MÉTRICAS / FECHAR MAPA",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun RunningHudLiveMapFloatingControls(
    liveMapLayerStyle: LiveRunMapLayerStyle,
    isLiveMap3d: Boolean,
    hasUserPannedLiveMap: Boolean,
    onCycleLayerStyle: () -> Unit,
    onToggle3d: () -> Unit,
    onRecenter: () -> Unit,
    onCloseMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            onClick = onCycleLayerStyle,
            shape = CircleShape,
            color = Color(0xE60F172A),
            border = BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = 0.7f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(44.dp)
                .testTag("btn_live_map_layers")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                VectorMapLayersIcon(
                    modifier = Modifier.size(20.dp),
                    tint = Color(0xFF00E5FF)
                )
            }
        }

        Surface(
            onClick = onToggle3d,
            shape = CircleShape,
            color = if (isLiveMap3d) Color(0xE6082F49) else Color(0xE60F172A),
            border = BorderStroke(
                1.2.dp,
                if (isLiveMap3d) Color(0xFF00E676) else Color(0xFF475569)
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(44.dp)
                .testTag("btn_live_map_3d_toggle")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = if (isLiveMap3d) "3D" else "2D",
                    color = if (isLiveMap3d) Color(0xFF00E676) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        Surface(
            onClick = onRecenter,
            shape = CircleShape,
            color = if (hasUserPannedLiveMap) Color(0xE6082F49) else Color(0xE60F172A),
            border = BorderStroke(
                1.2.dp,
                if (hasUserPannedLiveMap) Color(0xFFFFD600) else Color(0xFF38BDF8).copy(alpha = 0.65f)
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(44.dp)
                .testTag("btn_live_map_recenter")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                VectorCenterTargetIcon(
                    modifier = Modifier.size(20.dp),
                    tint = if (hasUserPannedLiveMap) Color(0xFFFFD600) else Color.White
                )
            }
        }

        Surface(
            onClick = onCloseMap,
            shape = CircleShape,
            color = Color(0xE60F172A),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(40.dp)
                .testTag("btn_live_map_close")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Desligar Mapa ao Vivo",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun RunningHudHeaderAndPhaseSection(
    plan: RunningWorkoutPlan,
    environment: String,
    isLiveMapEnabled: Boolean,
    isTrack400mMode: Boolean,
    isFreeOrRaceMode: Boolean,
    isGentleMode: Boolean,
    freeRaceModeLabel: String?,
    raceTargetMeters: Int?,
    hasAnnouncedRaceTargetReached: Boolean,
    isSystemGpsProviderOn: Boolean,
    runTrackState: RunTrackState,
    trackLapNumber: Int,
    isTrackInRestState: Boolean,
    isTrackRestPaused: Boolean,
    trackLapStartGpsMeters: Int,
    trackTargetRestSec: Int,
    liveRecordedSplits: List<RecordedKmSplit>,
    blocks: List<RunningBlock>,
    currentBlockIndex: Int,
    skippedBlockIndices: Set<Int>,
    totalElapsedSeconds: Int,
    baselinePaceMinPerKm: Float?,
    onEnvironmentChanged: (String) -> Unit,
    onToggleTrackRestPause: () -> Unit,
    onAdd30sTrackRest: () -> Unit,
    onStartNextLap400m: () -> Unit,
    onManualFinishLap400m: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = if (isLiveMapEnabled) {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xD90A101A))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        } else {
            Modifier.fillMaxWidth()
        },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    isTrack400mMode -> "INTERVALADO • PISTA 400M"
                    isFreeOrRaceMode -> freeRaceModeLabel ?: "CORRIDA LIVRE"
                    isGentleMode -> "MODO LEVE"
                    else -> "SEMANA ${plan.weekNumber}"
                },
                color = if (isFreeOrRaceMode && hasAnnouncedRaceTargetReached) Color(0xFFFFD600) else RunColors.brandText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (environment == "TREADMILL") RunColors.phaseWarmup.copy(alpha = 0.2f) else RunColors.brand.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.clickable {
                        val nextEnv = if (environment == "TREADMILL") "OUTDOOR" else "TREADMILL"
                        onEnvironmentChanged(nextEnv)
                        AudioSynth.playTickSound()
                    }
                ) {
                    Text(
                        text = if (environment == "TREADMILL") "ESTEIRA ⇄" else "AR LIVRE ⇄",
                        color = if (environment == "TREADMILL") RunColors.phaseWarmup else RunColors.brandText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                if (environment == "OUTDOOR") {
                    val isTrackCalibOn = runTrackState.isTrack400mCalibrationEnabled || isTrack400mMode
                    Surface(
                        color = if (isTrackCalibOn) Color(0xFF00E676).copy(alpha = 0.22f) else Color(0xFF151922),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isTrackCalibOn) Color(0xFF00E676) else Color(0xFF262D3D)
                        ),
                        modifier = Modifier
                            .clickable {
                                AudioSynth.playTickSound()
                                RunTracker.setTrack400mCalibrationMode(!runTrackState.isTrack400mCalibrationEnabled)
                            }
                            .testTag("hud_top_toggle_pista_400m")
                    ) {
                        Text(
                            text = if (isTrackCalibOn) "PISTA 400M ✓" else "PISTA 400M",
                            color = if (isTrackCalibOn) Color(0xFF00E676) else RunColors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            when {
                isTrack400mMode -> {
                    Text(
                        text = "LAP $trackLapNumber • ${liveRecordedSplits.size} concl.",
                        color = Color(0xFF00E676),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                raceTargetMeters != null -> {
                    val curKm = String.format(Locale.US, "%.2f", runTrackState.distanceMeters / 1000f).replace('.', ',')
                    val targetKm = String.format(Locale.US, "%.2f", raceTargetMeters / 1000f).replace('.', ',')
                    Text(
                        text = "$curKm / $targetKm km",
                        color = if (hasAnnouncedRaceTargetReached) Color(0xFFFFD600) else Color(0xFF00E5FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                isFreeOrRaceMode || isGentleMode -> {
                    Text(
                        text = "Livre",
                        color = RunColors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                else -> {
                    Text(
                        text = "Bloco ${currentBlockIndex + 1}/${blocks.size}",
                        color = RunColors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (environment == "OUTDOOR" && !isSystemGpsProviderOn) {
            Surface(
                onClick = {
                    AudioSynth.playTickSound()
                    MainActivity.markIntentionalExternalNavigation(30_000L)
                    runCatching {
                        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                },
                color = Color(0xFFFF5252).copy(alpha = 0.18f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFFF5252)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LOCALIZAÇÃO DO CELULAR DESLIGADA • TOQUE PARA ATIVAR",
                        color = Color(0xFFFF5252),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (isTrack400mMode) {
            val currentLapDistM = if (isTrackInRestState) {
                400
            } else {
                (runTrackState.distanceMeters - trackLapStartGpsMeters).coerceIn(0, 400)
            }
            val lapProgress = (currentLapDistM / 400f).coerceIn(0f, 1f)

            Surface(
                color = Color(0xFF151922),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (isTrackInRestState) Color(0xFF00E5FF) else Color(0xFF00E676).copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_track_400m_panel")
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
                        Text(
                            text = if (isTrackInRestState) {
                                "LAP $trackLapNumber CONCLUÍDA • DESCANSO ATIVO"
                            } else {
                                "LAP $trackLapNumber EM ANDAMENTO: $currentLapDistM m / 400 m"
                            },
                            color = if (isTrackInRestState) Color(0xFF00E5FF) else Color(0xFF00E676),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = if (isTrackInRestState) {
                                val tgtM = trackTargetRestSec / 60
                                val tgtS = trackTargetRestSec % 60
                                String.format(Locale.US, "Alvo: %02d:%02d", tgtM, tgtS)
                            } else {
                                "${(lapProgress * 100).roundToInt()}%"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF0D0F14))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(lapProgress)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF00B0FF), Color(0xFF00E676))
                                    )
                                )
                        )
                    }

                    if (isTrackInRestState) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onToggleTrackRestPause,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("btn_pause_resume_track_rest"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = if (isTrackRestPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = null,
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isTrackRestPaused) "RETOMAR DESCANSO" else "PAUSAR DESCANSO",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onAdd30sTrackRest,
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("btn_add_30s_track_rest"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFFFD600).copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "+30s",
                                    color = Color(0xFFFFD600),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Button(
                            onClick = onStartNextLap400m,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("btn_iniciar_proxima_lap_400m"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                        ) {
                            Text(
                                text = "INICIAR LAP ${trackLapNumber + 1} (400M)",
                                color = Color(0xFF06101E),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onManualFinishLap400m,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .testTag("btn_fechar_lap_400m_manual"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "FECHAR LAP $trackLapNumber (400M) NA LINHA",
                                color = Color(0xFF00E5FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            if (liveRecordedSplits.isNotEmpty()) {
                Track400mLapsTableCard(
                    splits = liveRecordedSplits.toList(),
                    title = "LAPS DE 400M REALIZADAS"
                )
            }
        } else if (isFreeOrRaceMode) {
            val currentDistM = runTrackState.distanceMeters
            val globalAvgPaceSec = if (currentDistM >= 25 && totalElapsedSeconds > 0) {
                ((totalElapsedSeconds * 1000L) / currentDistM).toInt()
            } else {
                runTrackState.currentPaceSecPerKm
            }
            val globalAvgPaceStr = if (globalAvgPaceSec != null && globalAvgPaceSec in 120..1800) {
                String.format(Locale.US, "%d'%02d\"/km", globalAvgPaceSec / 60, globalAvgPaceSec % 60)
            } else {
                "--'--\"/km"
            }

            Surface(
                color = Color(0xFF151922),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (hasAnnouncedRaceTargetReached) Color(0xFFFFD600) else Color(0xFF00E5FF).copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_free_or_race_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (raceTargetMeters != null) {
                        val progressFraction = (currentDistM.toFloat() / raceTargetMeters.toFloat()).coerceIn(0f, 1f)
                        val pctInt = ((currentDistM.toFloat() / raceTargetMeters.toFloat()) * 100f).roundToInt()
                        val curKmStr = String.format(Locale.US, "%.2f", currentDistM / 1000f).replace('.', ',')
                        val targetKmStr = String.format(Locale.US, "%.2f", raceTargetMeters / 1000f).replace('.', ',')
                        val raceShortLabel = if (raceTargetMeters == 5000) "5K" else "10K"
                        val projectedFinishSec = if (globalAvgPaceSec != null && globalAvgPaceSec in 120..1800) {
                            ((raceTargetMeters / 1000.0) * globalAvgPaceSec).roundToInt()
                        } else {
                            val refSec = ((baselinePaceMinPerKm ?: 6.0f) * 60f).roundToInt()
                            ((raceTargetMeters / 1000.0) * refSec).roundToInt()
                        }
                        val projHrs = projectedFinishSec / 3600
                        val projMins = (projectedFinishSec % 3600) / 60
                        val projSecs = projectedFinishSec % 60
                        val projTimeStr = if (projHrs > 0) {
                            String.format(Locale.US, "%d:%02d:%02d", projHrs, projMins, projSecs)
                        } else {
                            String.format(Locale.US, "%02d:%02d", projMins, projSecs)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$curKmStr / $targetKmStr km • $pctInt%",
                                color = if (hasAnnouncedRaceTargetReached) Color(0xFFFFD600) else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Projeção $raceShortLabel: $projTimeStr",
                                color = Color(0xFFFFD600),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF0D0F14))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction)
                                    .fillMaxHeight()
                                    .background(
                                        if (hasAnnouncedRaceTargetReached) {
                                            Brush.horizontalGradient(listOf(Color(0xFFFFD600), Color(0xFF00E676)))
                                        } else {
                                            Brush.horizontalGradient(listOf(Color(0xFF00B0FF), Color(0xFF00E676)))
                                        }
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ritmo Médio Global: $globalAvgPaceStr",
                            color = Color(0xFF00E5FF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "Parciais 1K: ${liveRecordedSplits.size}",
                            color = Color(0xFF00E676),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else if (!isGentleMode) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(RunColors.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    blocks.forEachIndexed { index, b ->
                        val isCurrent = index == currentBlockIndex
                        val isPast = index < currentBlockIndex
                        val isSkipped = index in skippedBlockIndices
                        val isCompleted = isPast || isSkipped
                        val blockColor = when (b.type) {
                            RunningBlockType.WARMUP -> RunColors.phaseWarmup
                            RunningBlockType.RUN -> RunColors.phaseRun
                            RunningBlockType.WALK -> RunColors.phaseWalk
                            RunningBlockType.COOL_DOWN -> RunColors.phaseCooldown
                        }
                        val alpha = if (isCurrent) 1f else if (isCompleted) 0.15f else 0.45f
                        Box(
                            modifier = Modifier
                                .weight(b.durationSec.toFloat().coerceAtLeast(30f))
                                .fillMaxHeight()
                                .background(blockColor.copy(alpha = alpha))
                                .then(
                                    if (isCurrent) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp))
                                    else if (isCompleted) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
                                    else Modifier.border(0.5.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(3.dp))
                                )
                        )
                    }
                }
            }
        }
    }
}

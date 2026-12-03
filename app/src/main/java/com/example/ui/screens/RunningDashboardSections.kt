@file:OptIn(ExperimentalFoundationApi::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.data.model.AppMode
import com.example.engine.FreeRunRaceMode
import com.example.engine.RunningBlock
import com.example.engine.RunningBlockType
import com.example.engine.RunningProgramManager
import com.example.engine.RunningWorkoutPlan
import com.example.services.HrConnectionState
import com.example.services.RunTrackState
import com.example.services.RunTracker
import com.example.services.RunTrackerStatus
import com.example.services.recommendation.FatigueAdvisoryState
import com.example.ui.components.AppModeSegmentedToggle
import com.example.ui.components.RunFontScaleManager
import com.example.ui.components.RxWorkoutTemplate
import com.example.ui.components.SmartFatigueModeSwitcher
import com.example.ui.components.rememberRunUiFontScale
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun RunningModuleTopBar(
    currentAppMode: AppMode,
    runTrackState: RunTrackState,
    hrConnectionState: HrConnectionState,
    currentBpm: Int,
    isDailyReminderEnabled: Boolean,
    coachVoiceEnabled: Boolean,
    onSelectAppMode: (AppMode) -> Unit,
    onOpenGpsStatusDialog: () -> Unit,
    onOpenHrPairingSheet: () -> Unit,
    onOpenReminderConfigDialog: () -> Unit,
    onOpenHybridCoachModal: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Toggle de Modo: MUSCULAÇÃO / CORRIDA
        AppModeSegmentedToggle(
            currentMode = currentAppMode,
            onModeSelected = onSelectAppMode
        )

        Spacer(modifier = Modifier.width(6.dp))

        // Direita: GPS + Monitor Cardíaco BLE + Lembrete + Coach
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.wrapContentWidth(unbounded = false)
        ) {
            val hasGpsPerm = RunTracker.hasLocationPermission(context)
            val isSysGpsOn = RunTracker.isSystemGpsEnabled(context)
            val (gpsIconTint, gpsDescription) = when {
                !hasGpsPerm -> Pair(RunColors.alert, "GPS Sem Permissão")
                !isSysGpsOn -> Pair(RunColors.alert, "Localização Desligada")
                runTrackState.status == RunTrackerStatus.WEAK -> Pair(RunColors.alert, "GPS Sinal Fraco")
                runTrackState.status == RunTrackerStatus.SEARCHING -> Pair(RunColors.brandText, "Buscando GPS")
                runTrackState.status == RunTrackerStatus.GOOD -> Pair(RunColors.phaseWalk, "GPS OK")
                else -> Pair(RunColors.phaseWalk, "GPS Ativo (Auto-Start)")
            }

            // GPS Icon (Apenas status informativo; o auto-start já ocorre ao clicar em START)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A1A22))
                    .border(1.dp, gpsIconTint.copy(alpha = 0.35f), CircleShape)
                    .clickable { onOpenGpsStatusDialog() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GpsFixed,
                    contentDescription = gpsDescription,
                    tint = gpsIconTint,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Monitor Cardíaco BLE (Abre Modal Fullscreen de Frequência Cardíaca e Zonas)
            if (hrConnectionState == HrConnectionState.CONNECTED && currentBpm > 0) {
                Surface(
                    onClick = {
                        AudioSynth.playTickSound()
                        onOpenHrPairingSheet()
                    },
                    color = Color(0xFF1A1A22),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .height(32.dp)
                        .clickable {
                            AudioSynth.playTickSound()
                            onOpenHrPairingSheet()
                        }
                        .testTag("top_bar_hr_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Monitor cardíaco conectado (Abrir Zonas)",
                            tint = Color(0xFFFF4D4D),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$currentBpm",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A1A22))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                        .clickable {
                            AudioSynth.playTickSound()
                            onOpenHrPairingSheet()
                        }
                        .testTag("top_bar_hr_icon"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FavoriteBorder,
                        contentDescription = "Abrir Monitor Cardíaco em Tela Cheia",
                        tint = if (hrConnectionState == HrConnectionState.CONNECTING) Color(0xFFFFB300) else Color(0xFF8E8E93),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Lembrete Diário de Corrida
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A1A22))
                    .border(
                        1.dp,
                        if (isDailyReminderEnabled) RunColors.brand.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                        CircleShape
                    )
                    .clickable {
                        AudioSynth.playTickSound()
                        onOpenReminderConfigDialog()
                    }
                    .testTag("running_daily_reminder_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDailyReminderEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    contentDescription = "Lembrete diário de corrida",
                    tint = if (isDailyReminderEnabled) RunColors.brandText else RunColors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Coach Híbrido & Polimento TAF (Abre Modal de Carga Híbrida + Voz do Coach)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(32.dp)
                    .wrapContentWidth(unbounded = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1A1A22))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    .clickable {
                        AudioSynth.playTickSound()
                        onOpenHybridCoachModal()
                    }
                    .testTag("top_bar_hybrid_coach_button")
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Coach",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (coachVoiceEnabled) RunColors.brand else Color.DarkGray)
                )
            }
        }
    }
}

@Composable
internal fun RunningDailyWorkoutCard(
    activeSelectedPlan: RunningWorkoutPlan,
    warmupMins: Int,
    cooldownMins: Int,
    middleMinsLabel: String,
    middleSummaryText: String,
    isDayCompleted: Boolean,
    fatigueAdvisoryState: FatigueAdvisoryState,
    selectedFreeRaceMode: FreeRunRaceMode?,
    isTrack400mSelected: Boolean,
    selectedWeek: Int,
    selectedDay: Int,
    baselinePaceMinPerKm: Float?,
    onAcceptFatigueRest: () -> Unit,
    onOverrideFatigueTrain: () -> Unit,
    onOpenExplainer: () -> Unit,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit
) {
    val hapticFeedback = LocalHapticFeedback.current

    if (fatigueAdvisoryState.isTriggered) {
        SmartFatigueModeSwitcher(
            advisory = fatigueAdvisoryState,
            onAcceptRest = {
                AudioSynth.playTickSound()
                onAcceptFatigueRest()
            },
            onOverrideTrain = {
                AudioSynth.playTickSound()
                onOverrideFatigueTrain()
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
    }

    Surface(
        color = RunColors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (fatigueAdvisoryState.isRestDayAccepted || selectedFreeRaceMode != null) 1.5.dp else 1.dp,
            color = when {
                fatigueAdvisoryState.isRestDayAccepted -> Color(0xFF10B981).copy(alpha = 0.7f)
                selectedFreeRaceMode != null -> Color(0xFF00E5FF).copy(alpha = 0.75f)
                else -> RunColors.border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    AudioSynth.playTickSound()
                    onOpenExplainer()
                }
            )
            .testTag("card_unified_running_session")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Topo limpo com apenas "Ver etapas ⓘ" centralizado e em tom neutro
            val activeMode = selectedFreeRaceMode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ver etapas ⓘ",
                    color = RunColors.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            AudioSynth.playTickSound()
                            onOpenExplainer()
                        }
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .testTag("btn_open_workout_explainer")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (activeMode == null) {
                if (isTrack400mSelected) {
                    // MODO INTERVALADO DE PISTA 400M (Laps por Distância + Descanso com Disparo Manual)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0D0F14), RoundedCornerShape(10.dp))
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "400 m",
                                color = Color(0xFF00E676),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Distância da Lap",
                                color = RunColors.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(30.dp),
                            thickness = 1.dp,
                            color = RunColors.border
                        )

                        Column(
                            modifier = Modifier.weight(1.25f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "2:00 (Manual)",
                                color = Color(0xFF00E5FF),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Descanso / Largada",
                                color = RunColors.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    // 3 Colunas sem corte de texto: Aquecimento | Treino | Desaquec.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Coluna 1: Aquecimento
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$warmupMins Min",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Aquecimento",
                                color = RunColors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(30.dp),
                            thickness = 1.dp,
                            color = RunColors.border
                        )

                        // Coluna 2: Treino Principal
                        Column(
                            modifier = Modifier
                                .weight(1.75f)
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$middleMinsLabel Min",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = middleSummaryText,
                                color = RunColors.brandText,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(30.dp),
                            thickness = 1.dp,
                            color = RunColors.border
                        )

                        // Coluna 3: Desaquec. (rótulo enxuto para nunca cortar)
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$cooldownMins Min",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Desaquec.",
                                color = RunColors.textSecondary.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Barra segmentada de 6dp com pequenos espaços (2dp) entre as fases
                    val totalPlanDuration = activeSelectedPlan.blocks.sumOf { it.durationSec.toLong() }.toFloat().coerceAtLeast(1f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(RunColors.bg)
                    ) {
                        val canvasWidth = size.width
                        val canvasHeight = size.height
                        var currentX = 0f
                        val gapPx = 2.dp.toPx()

                        activeSelectedPlan.blocks.forEach { block ->
                            val blockColor = when (block.type) {
                                RunningBlockType.WARMUP -> RunColors.phaseWarmup
                                RunningBlockType.RUN -> RunColors.phaseRun
                                RunningBlockType.WALK -> RunColors.phaseWalk
                                RunningBlockType.COOL_DOWN -> RunColors.phaseCooldown
                            }
                            val rawWidth = (block.durationSec.toFloat() / totalPlanDuration) * canvasWidth
                            val blockWidth = (rawWidth - gapPx).coerceAtLeast(1f)
                            drawRect(
                                color = blockColor,
                                topLeft = Offset(x = currentX, y = 0f),
                                size = Size(width = blockWidth, height = canvasHeight)
                            )
                            currentX += rawWidth
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Navegador de dias com alvos de toque >= 48.dp e fonte >= 14.sp SemiBold
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = selectedWeek > 1 || selectedDay > 1) {
                                    onPrevDay()
                                }
                                .testTag("btn_plan_prev_day"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "<",
                                color = if (selectedWeek > 1 || selectedDay > 1) Color.White else Color.DarkGray,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isDayCompleted || fatigueAdvisoryState.isRestDayAccepted) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Dia Concluído / Protegido",
                                    tint = if (fatigueAdvisoryState.isRestDayAccepted) Color(0xFF10B981) else RunColors.phaseWalk,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = "Semana $selectedWeek · Dia $selectedDay de 3",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = selectedWeek < 10 || selectedDay < 3) {
                                    onNextDay()
                                }
                                .testTag("btn_plan_next_day"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ">",
                                color = if (selectedWeek < 10 || selectedDay < 3) Color.White else Color.DarkGray,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                // MODO ULTRA-MINIMALISTA: LIVRE | 5K | 10K
                val targetMeters = activeMode.targetDistanceMeters
                val refPaceMinPerKm = baselinePaceMinPerKm ?: 6.0f
                val refPaceTotalSec = (refPaceMinPerKm * 60f).roundToInt().coerceAtLeast(180)
                val refPaceFormatted = String.format(
                    Locale.US,
                    "%d'%02d\"/km",
                    refPaceTotalSec / 60,
                    refPaceTotalSec % 60
                )
                val predictedTotalSec = if (targetMeters != null) {
                    ((targetMeters / 1000f) * refPaceMinPerKm * 60f).roundToInt()
                } else null
                val predictedStr = predictedTotalSec?.let { totalS ->
                    val h = totalS / 3600
                    val m = (totalS % 3600) / 60
                    val s = totalS % 60
                    if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                    else String.format(Locale.US, "%02d:%02d", m, s)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D0F14), RoundedCornerShape(10.dp))
                        .padding(vertical = 12.dp, horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Coluna 1: Distância Alvo ("Livre", "5,00 km" ou "10,00 km")
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (targetMeters != null) {
                                String.format(Locale.US, "%.2f km", targetMeters / 1000f).replace('.', ',')
                            } else {
                                "Livre"
                            },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "Distância Alvo",
                            color = RunColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        thickness = 1.dp,
                        color = RunColors.border
                    )

                    // Coluna 2: Pace de Referência (Livre) ou Projeção Estimada de Tempo (5K / 10K)
                    Column(
                        modifier = Modifier.weight(1.25f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (predictedStr != null) "~$predictedStr" else refPaceFormatted,
                            color = if (predictedStr != null) Color(0xFFFFD600) else Color(0xFF00E676),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = if (predictedStr != null) "Projeção Estimada" else "Pace de Referência",
                            color = RunColors.brandText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RunningStartQuickControlsRow(
    modalitySummaryLabel: String,
    envSummaryLabel: String,
    warmupSuffix: String,
    isTrack400mCalibrationOn: Boolean,
    onOpenRunConfigDialog: () -> Unit,
    onToggleTrack400mCalibration: () -> Unit
) {
    val context = LocalContext.current
    // (+) à esquerda do pill Resumo Clicável + Ícone de Música + (-) à direita na mesma linha
    val currentFontScale = rememberRunUiFontScale()
    val canIncreaseFont = currentFontScale < 1.34f
    val canDecreaseFont = currentFontScale > 1.01f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Botão Circular (+) para aumentar a fonte (mesmo padrão visual do botão de música)
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(RunColors.surface.copy(alpha = 0.9f))
                .border(1.dp, RunColors.border, CircleShape)
                .clickable {
                    AudioSynth.playTickSound()
                    RunFontScaleManager.stepScale(context, +1)
                }
                .testTag("btn_run_font_scale_increase"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Aumentar fonte",
                tint = if (canIncreaseFont) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }

        Surface(
            onClick = {
                onOpenRunConfigDialog()
                AudioSynth.playTickSound()
            },
            color = RunColors.surface.copy(alpha = 0.95f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, RunColors.brandText.copy(alpha = 0.45f)),
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(min = 44.dp)
                .testTag("btn_open_run_config_modal")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "$modalitySummaryLabel • $envSummaryLabel$warmupSuffix • Alterar",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = RunColors.brandText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Botão Circular Compacto de Música / Spotify na mesma linha
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(RunColors.surface.copy(alpha = 0.9f))
                .border(1.dp, RunColors.border, CircleShape)
                .clickable {
                    AudioSynth.playTickSound()
                    MainActivity.openMusicOrSpotifyPlayer(context)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = "Música de Corrida",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        // Botão Circular (-) para diminuir a fonte (à direita do ícone da música)
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(RunColors.surface.copy(alpha = 0.9f))
                .border(1.dp, RunColors.border, CircleShape)
                .clickable {
                    AudioSynth.playTickSound()
                    RunFontScaleManager.stepScale(context, -1)
                }
                .testTag("btn_run_font_scale_decrease"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = "Diminuir fonte",
                tint = if (canDecreaseFont) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Toggle Rápido "Pista 400m (TAF)" na tela Início (calibragem anti-overshoot de curva + aferição de volta 400m)
    Surface(
        onClick = onToggleTrack400mCalibration,
        color = if (isTrack400mCalibrationOn) Color(0xFF00E676).copy(alpha = 0.16f) else Color(0xFF151922),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isTrack400mCalibrationOn) 1.4.dp else 1.dp,
            color = if (isTrack400mCalibrationOn) Color(0xFF00E676) else Color(0xFF262D3D)
        ),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .testTag("quick_toggle_pista_400m_taf")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Flag,
                contentDescription = null,
                tint = if (isTrack400mCalibrationOn) Color(0xFF00E676) else RunColors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isTrack400mCalibrationOn) {
                    "Pista 400m (TAF) • Ativo"
                } else {
                    "Pista 400m (TAF)"
                },
                color = if (isTrack400mCalibrationOn) Color(0xFF00E676) else Color(0xFFB0B8C4),
                fontSize = 12.sp,
                fontWeight = if (isTrack400mCalibrationOn) FontWeight.Black else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun RunningStartButtonOrb(
    buttonDiameter: Dp,
    selectedFreeRaceMode: FreeRunRaceMode?,
    selectedRxWorkout: RxWorkoutTemplate?,
    isTrack400mSelected: Boolean,
    selectedWeek: Int,
    selectedDay: Int,
    condensedFontFamily: FontFamily,
    startTextColor: Color,
    onStartClick: () -> Unit
) {
    // C. Botão START + Glow com 2 Anéis Chapados Estáticos (AUTO-START GPS IMEDIATO)
    Box(
        modifier = Modifier.size(buttonDiameter + 32.dp),
        contentAlignment = Alignment.Center
    ) {
        // Anel Glow 1 (Externo)
        Box(
            modifier = Modifier
                .size(buttonDiameter + 32.dp)
                .clip(CircleShape)
                .background(RunColors.brand.copy(alpha = 0.12f))
        )

        // Anel Glow 2 (Interno)
        Box(
            modifier = Modifier
                .size(buttonDiameter + 16.dp)
                .clip(CircleShape)
                .background(RunColors.brand.copy(alpha = 0.22f))
        )

        // Botão Círculo Principal START (Zero Cliques Extras: Inicia direto com GPS Automático em Ar Livre!)
        Box(
            modifier = Modifier
                .size(buttonDiameter)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF3B82F6), RunColors.brand)
                    )
                )
                .border(2.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .clickable(onClick = onStartClick)
                .testTag("btn_iniciar_corrida"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "START",
                    color = startTextColor,
                    fontSize = 36.sp,
                    lineHeight = 36.sp,
                    fontFamily = condensedFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        selectedFreeRaceMode != null -> selectedFreeRaceMode.startBadgeLabel
                        selectedRxWorkout != null -> selectedRxWorkout.code.take(10)
                        isTrack400mSelected -> "400M"
                        else -> "W$selectedWeek D$selectedDay"
                    },
                    color = startTextColor,
                    fontSize = when {
                        selectedRxWorkout != null -> 22.sp
                        selectedFreeRaceMode != null || isTrack400mSelected -> 28.sp
                        else -> 36.sp
                    },
                    lineHeight = 34.sp,
                    fontFamily = condensedFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

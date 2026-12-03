package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.FreeRunRaceMode
import com.example.ui.components.PhysiologicalCalibrationSummary
import com.example.ui.components.ProvideRunFontScale
import com.example.ui.components.RunConfigModalRxAndAnamnesisSection
import com.example.ui.components.RunFontScaleToggleButton
import com.example.ui.components.RunnerAnamnesisManager
import com.example.ui.components.RunnerAnamnesisProfile
import com.example.ui.components.RunnerGoalOption
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth

internal data class RunningConfigSelectionResult(
    val freeRaceMode: FreeRunRaceMode?,
    val track400mSelected: Boolean,
    val rxWorkoutCode: String?,
    val week: Int,
    val day: Int,
    val isIndoor: Boolean,
    val isGpsEnabled: Boolean,
    val isGentleMode: Boolean,
    val environment: String,
    val track400mCalibration: Boolean,
    val includeWarmupWithStrides: Boolean,
    val activateRunToMaintain: Boolean
)

@Composable
internal fun RunningConfigModalDialog(
    initialFreeRaceMode: FreeRunRaceMode?,
    initialTrack400mSelected: Boolean,
    initialRxWorkoutCode: String?,
    initialWeek: Int,
    initialDay: Int,
    initialIsIndoor: Boolean,
    initialIsGpsEnabled: Boolean,
    initialIsGentleMode: Boolean,
    initialEnvironment: String,
    initialTrack400mCalibration: Boolean,
    initialIncludeWarmupWithStrides: Boolean,
    selectedProgramId: String,
    anamnesisProfile: RunnerAnamnesisProfile,
    runnerCalibration: PhysiologicalCalibrationSummary,
    onDismiss: () -> Unit,
    onOpenRxLibraryModal: () -> Unit,
    onOpenAnamnesisModal: () -> Unit,
    onConfirmSelection: (RunningConfigSelectionResult) -> Unit
) {
    // Estado pendente anti-erro: só aplica ao confirmar no rodapé fixo; "X" fecha sem aplicar
    var draftFreeRaceMode by remember { mutableStateOf(initialFreeRaceMode) }
    var draftTrack400mSelected by remember { mutableStateOf(initialTrack400mSelected) }
    var draftRxWorkoutCode by remember { mutableStateOf(initialRxWorkoutCode) }
    var draftWeek by remember { mutableIntStateOf(initialWeek) }
    var draftDay by remember { mutableIntStateOf(initialDay) }
    var draftIndoor by remember { mutableStateOf(initialIsIndoor) }
    var draftGpsEnabled by remember { mutableStateOf(initialIsGpsEnabled) }
    var draftGentleMode by remember { mutableStateOf(initialIsGentleMode) }
    var draftEnvironment by remember { mutableStateOf(initialEnvironment) }
    var draftTrack400mCalibration by remember { mutableStateOf(initialTrack400mCalibration) }
    var draftIncludeWarmupWithStrides by remember { mutableStateOf(initialIncludeWarmupWithStrides) }
    var draftActivateRunToMaintain by remember { mutableStateOf(false) }

    val draftRxWorkout = remember(draftRxWorkoutCode) {
        RunnerAnamnesisManager.RX_PRO_WORKOUT_CATALOG.firstOrNull {
            it.code == draftRxWorkoutCode
        }
    }
    val draftIsRunToMaintainActive = draftActivateRunToMaintain ||
        selectedProgramId == "run_to_maintain" ||
        anamnesisProfile.goal == RunnerGoalOption.GOAL_MAINTAIN

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ProvideRunFontScale {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                val maxModalHeight = (maxHeight * 0.90f).coerceIn(360.dp, 680.dp)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF070B14),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .heightIn(max = maxModalHeight)
                        .testTag("dialog_run_config")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // ZONA 1: TOPO FIXO (Título + Escala de Fonte + Botão X cancelar)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Configuração da Corrida",
                                color = Color.White,
                                fontSize = 17.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            RunFontScaleToggleButton(compact = false)
                            Spacer(modifier = Modifier.width(2.dp))
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    AudioSynth.playTickSound()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_dismiss_run_config_modal")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar sem aplicar",
                                    tint = RunColors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = Color(0xFF1E293B),
                            thickness = 1.dp
                        )

                        // ZONA 2: MIOLO ROLÁVEL (compacto e sem FlowRow sob verticalScroll)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 1. Modalidade do Treino (grade determinística de chips >= 48dp)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "1. MODALIDADE DO TREINO",
                                    color = RunColors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )

                                val isPlanSelected = draftFreeRaceMode == null && !draftTrack400mSelected && draftRxWorkout == null
                                val isFreeSelected = draftFreeRaceMode == FreeRunRaceMode.FREE_RUN
                                val is5kSelected = draftFreeRaceMode == FreeRunRaceMode.RACE_5K
                                val is10kSelected = draftFreeRaceMode == FreeRunRaceMode.RACE_10K
                                val isTrackSelected = draftFreeRaceMode == null && draftTrack400mSelected

                                // Linha 1: Planilha | Corrida Livre
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            draftFreeRaceMode = null
                                            draftTrack400mSelected = false
                                            draftRxWorkoutCode = null
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (isPlanSelected) RunColors.brand.copy(alpha = 0.24f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isPlanSelected) 1.5.dp else 1.dp,
                                            color = if (isPlanSelected) RunColors.brandText else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("pill_mode_planilha")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Planilha",
                                                color = if (isPlanSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 14.sp,
                                                fontWeight = if (isPlanSelected) FontWeight.Black else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            draftFreeRaceMode = FreeRunRaceMode.FREE_RUN
                                            draftTrack400mSelected = false
                                            draftRxWorkoutCode = null
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftGentleMode = false
                                            draftEnvironment = "OUTDOOR"
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (isFreeSelected) Color(0xFF00D4FF).copy(alpha = 0.18f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isFreeSelected) 1.5.dp else 1.dp,
                                            color = if (isFreeSelected) Color(0xFF00D4FF) else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("pill_mode_free_run")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Corrida Livre",
                                                color = if (isFreeSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 14.sp,
                                                fontWeight = if (isFreeSelected) FontWeight.Black else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Linha 2: Meta 5K | Meta 10K
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            draftFreeRaceMode = FreeRunRaceMode.RACE_5K
                                            draftTrack400mSelected = false
                                            draftRxWorkoutCode = null
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftGentleMode = false
                                            draftEnvironment = "OUTDOOR"
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (is5kSelected) Color(0xFF00B0FF).copy(alpha = 0.24f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (is5kSelected) 1.5.dp else 1.dp,
                                            color = if (is5kSelected) Color(0xFF00D4FF) else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("pill_mode_race_5k")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Meta 5K",
                                                color = if (is5kSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 14.sp,
                                                fontWeight = if (is5kSelected) FontWeight.Black else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            draftFreeRaceMode = FreeRunRaceMode.RACE_10K
                                            draftTrack400mSelected = false
                                            draftRxWorkoutCode = null
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftGentleMode = false
                                            draftEnvironment = "OUTDOOR"
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (is10kSelected) Color(0xFF00B0FF).copy(alpha = 0.24f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (is10kSelected) 1.5.dp else 1.dp,
                                            color = if (is10kSelected) Color(0xFF00D4FF) else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("pill_mode_race_10k")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Meta 10K",
                                                color = if (is10kSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 14.sp,
                                                fontWeight = if (is10kSelected) FontWeight.Black else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Linha 3: Pista 400m
                                Surface(
                                    onClick = {
                                        draftFreeRaceMode = null
                                        draftTrack400mSelected = true
                                        draftTrack400mCalibration = true
                                        draftRxWorkoutCode = null
                                        draftIndoor = false
                                        draftGpsEnabled = true
                                        draftGentleMode = false
                                        draftEnvironment = "OUTDOOR"
                                        AudioSynth.playTickSound()
                                    },
                                    color = if (isTrackSelected) Color(0xFF00E676).copy(alpha = 0.22f) else Color(0xFF151922),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isTrackSelected) 1.5.dp else 1.dp,
                                        color = if (isTrackSelected) Color(0xFF00E676) else Color(0xFF232A38)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("toggle_track_400m_mode")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "Pista 400m",
                                            color = if (isTrackSelected) Color.White else Color(0xFFB0B8C4),
                                            fontSize = 14.sp,
                                            fontWeight = if (isTrackSelected) FontWeight.Black else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (draftFreeRaceMode == null && !draftTrack400mSelected && draftRxWorkout == null) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "SEMANA E DIA DA PLANILHA",
                                        color = RunColors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                    (1..10).toList().chunked(4).forEach { weekRow ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            weekRow.forEach { w ->
                                                val isSelected = draftWeek == w
                                                Surface(
                                                    onClick = {
                                                        draftWeek = w
                                                        AudioSynth.playTickSound()
                                                    },
                                                    color = if (isSelected) RunColors.brand.copy(alpha = 0.25f) else Color(0xFF151922),
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(
                                                        width = if (isSelected) 1.5.dp else 1.dp,
                                                        color = if (isSelected) RunColors.brandText else Color(0xFF232A38)
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 46.dp)
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                                    ) {
                                                        Text(
                                                            text = "Sem $w",
                                                            color = if (isSelected) Color.White else Color(0xFFB0B8C4),
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(4 - weekRow.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        (1..3).forEach { d ->
                                            val isSelected = draftDay == d
                                            Surface(
                                                onClick = {
                                                    draftDay = d
                                                    AudioSynth.playTickSound()
                                                },
                                                color = if (isSelected) RunColors.brand.copy(alpha = 0.25f) else Color(0xFF151922),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) RunColors.brandText else Color(0xFF232A38)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 46.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = "Dia $d",
                                                        color = if (isSelected) Color.White else Color(0xFFB0B8C4),
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 1A-2. Catálogo RX-PRO & Run to Maintain + Recalibração de Anamnese
                            RunConfigModalRxAndAnamnesisSection(
                                selectedRxWorkout = draftRxWorkout,
                                isRunToMaintainActive = draftIsRunToMaintainActive,
                                calibration = runnerCalibration,
                                onOpenRxLibraryModal = onOpenRxLibraryModal,
                                onClearRxWorkout = {
                                    draftRxWorkoutCode = null
                                },
                                onActivateRunToMaintain = {
                                    draftFreeRaceMode = null
                                    draftTrack400mSelected = false
                                    draftRxWorkoutCode = null
                                    draftActivateRunToMaintain = true
                                },
                                onOpenAnamnesisModal = onOpenAnamnesisModal
                            )

                            // 2. Ambiente e Intensidade (grade 2x2 determinística)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "2. AMBIENTE E INTENSIDADE",
                                    color = RunColors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )

                                val isOutdoorSelected = !draftGentleMode && !draftIndoor && draftEnvironment == "OUTDOOR" && !draftTrack400mCalibration
                                val isTrack400mEnvSelected = !draftGentleMode && !draftIndoor && draftEnvironment == "OUTDOOR" && draftTrack400mCalibration
                                val isTreadmillSelected = !draftGentleMode && (draftIndoor || draftEnvironment == "TREADMILL")

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftGentleMode = false
                                            draftEnvironment = "OUTDOOR"
                                            draftTrack400mCalibration = false
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (isOutdoorSelected) RunColors.brand.copy(alpha = 0.24f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isOutdoorSelected) 1.5.dp else 1.dp,
                                            color = if (isOutdoorSelected) RunColors.brandText else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Ar Livre (GPS)",
                                                color = if (isOutdoorSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isOutdoorSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftGentleMode = false
                                            draftEnvironment = "OUTDOOR"
                                            draftTrack400mCalibration = true
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (isTrack400mEnvSelected) Color(0xFF00E676).copy(alpha = 0.22f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isTrack400mEnvSelected) 1.5.dp else 1.dp,
                                            color = if (isTrack400mEnvSelected) Color(0xFF00E676) else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("modal_toggle_pista_400m_taf")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Pista 400m (TAF)",
                                                color = if (isTrack400mEnvSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isTrack400mEnvSelected) FontWeight.Black else FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            draftIndoor = true
                                            draftGpsEnabled = false
                                            draftGentleMode = false
                                            draftEnvironment = "TREADMILL"
                                            draftTrack400mCalibration = false
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (isTreadmillSelected) RunColors.brand.copy(alpha = 0.24f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isTreadmillSelected) 1.5.dp else 1.dp,
                                            color = if (isTreadmillSelected) RunColors.brandText else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Esteira (Indoor)",
                                                color = if (isTreadmillSelected) Color.White else Color(0xFFB0B8C4),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isTreadmillSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            draftGentleMode = true
                                            draftIndoor = false
                                            draftGpsEnabled = true
                                            draftEnvironment = "OUTDOOR"
                                            AudioSynth.playTickSound()
                                        },
                                        color = if (draftGentleMode) RunColors.phaseWalk.copy(alpha = 0.22f) else Color(0xFF151922),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (draftGentleMode) 1.5.dp else 1.dp,
                                            color = if (draftGentleMode) RunColors.phaseWalk else Color(0xFF232A38)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Modo Leve",
                                                color = if (draftGentleMode) RunColors.phaseWalk else Color(0xFFB0B8C4),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (draftGentleMode) FontWeight.Bold else FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Preparação
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "3. PREPARAÇÃO",
                                    color = RunColors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF151922))
                                        .clickable {
                                            draftIncludeWarmupWithStrides = !draftIncludeWarmupWithStrides
                                            AudioSynth.playTickSound()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .testTag("toggle_warmup_4x20s_strides"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Incluir Aquecimento + educativos (5 min)",
                                        color = if (draftIncludeWarmupWithStrides) Color.White else RunColors.textSecondary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = draftIncludeWarmupWithStrides,
                                        onCheckedChange = {
                                            draftIncludeWarmupWithStrides = it
                                            AudioSynth.playTickSound()
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = RunColors.brand,
                                            uncheckedThumbColor = Color.Gray,
                                            uncheckedTrackColor = Color(0xFF1F2430)
                                        )
                                    )
                                }
                            }
                        }

                        // ZONA 3: RODAPÉ FIXO (fora do scroll, sempre visível mesmo em 120%+)
                        HorizontalDivider(
                            color = Color(0xFF1E293B),
                            thickness = 1.dp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A101D))
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Button(
                                onClick = {
                                    onConfirmSelection(
                                        RunningConfigSelectionResult(
                                            freeRaceMode = draftFreeRaceMode,
                                            track400mSelected = draftTrack400mSelected,
                                            rxWorkoutCode = draftRxWorkoutCode,
                                            week = draftWeek,
                                            day = draftDay,
                                            isIndoor = draftIndoor,
                                            isGpsEnabled = draftGpsEnabled,
                                            isGentleMode = draftGentleMode,
                                            environment = draftEnvironment,
                                            track400mCalibration = draftTrack400mCalibration,
                                            includeWarmupWithStrides = draftIncludeWarmupWithStrides,
                                            activateRunToMaintain = draftActivateRunToMaintain
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF00D4FF),
                                    contentColor = Color(0xFF040812)
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("btn_close_run_config_modal")
                            ) {
                                Text(
                                    text = "Confirmar seleção",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

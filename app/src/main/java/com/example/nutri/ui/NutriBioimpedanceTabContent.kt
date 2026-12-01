package com.example.nutri.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.data.NutriBioimpedanceAnalyzer
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriFitdaysImageExtractor
import com.example.nutri.models.BioAnalysisScenario
import com.example.nutri.models.BioRecalibrationProposal
import com.example.nutri.models.BioimpedanceDelta
import com.example.nutri.models.BioimpedanceEntry
import com.example.nutri.viewmodel.NutriUiState
import kotlinx.coroutines.launch

/**
 * Controlador de estado e modais da sub-aba Bioimpedancia dentro do Historico.
 * Usa o seletor de midia nativo sem permissoes (Android Photo Picker - PickVisualMedia).
 */
@Composable
fun BioimpedanceTabHost(
    uiState: NutriUiState,
    onAddOrUpdateBioEntry: (
        entryId: String?,
        dateKey: String,
        weightKg: Double,
        bodyFatPercent: Double,
        muscleMassKg: Double,
        visceralFat: Double?,
        bodyWaterPercent: Double,
        segmentalNotes: String,
        sourceLabel: String
    ) -> Unit,
    onDeleteBioEntry: (String) -> Unit,
    onApplyRecalibration: () -> Unit,
    onDismissRecalibration: () -> Unit,
    onResetCustomTargets: () -> Unit,
    content: @Composable (
        isExtractingImage: Boolean,
        onImportFitdaysClick: () -> Unit,
        onOpenManualNew: () -> Unit,
        onEditEntry: (BioimpedanceEntry) -> Unit,
        onOpenRecalibrationModal: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<BioimpedanceEntry?>(null) }
    var aiDraft by remember { mutableStateOf<NutriFitdaysImageExtractor.ExtractedFitdaysDraft?>(null) }
    var dialogNotice by remember { mutableStateOf<String?>(null) }
    var dialogSourceLabel by remember { mutableStateOf("Manual") }
    var isExtractingImage by remember { mutableStateOf(false) }
    var showRecalibrationDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExtractingImage = true
        scope.launch {
            val outcome = NutriFitdaysImageExtractor.extractFromImageUri(context, uri)
            isExtractingImage = false
            editingEntry = null
            aiDraft = outcome.draft
            dialogNotice = outcome.notice
            dialogSourceLabel = if (outcome.usedAi) "Print Fitdays (IA)" else "Manual"
            showEntryDialog = true
        }
    }

    content(
        isExtractingImage,
        {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        {
            editingEntry = null
            aiDraft = null
            dialogNotice = null
            dialogSourceLabel = "Manual"
            showEntryDialog = true
        },
        { entry ->
            editingEntry = entry
            aiDraft = null
            dialogNotice = null
            dialogSourceLabel = entry.sourceLabel
            showEntryDialog = true
        },
        {
            showRecalibrationDialog = true
        }
    )

    if (showEntryDialog) {
        BioimpedanceEntryDialog(
            defaultDateKey = uiState.todayDateKey,
            editingEntry = editingEntry,
            aiDraft = aiDraft,
            noticeMessage = dialogNotice,
            sourceLabel = dialogSourceLabel,
            onSave = { id, date, weight, bf, muscle, visceral, water, notes, source ->
                onAddOrUpdateBioEntry(id, date, weight, bf, muscle, visceral, water, notes, source)
                showEntryDialog = false
            },
            onDismiss = { showEntryDialog = false }
        )
    }

    if (showRecalibrationDialog && uiState.bioProposal.hasTargetAdjustment) {
        BioRecalibrationConfirmDialog(
            proposal = uiState.bioProposal,
            onApplyAdjustment = {
                onApplyRecalibration()
                showRecalibrationDialog = false
            },
            onKeepCurrentTargets = {
                onDismissRecalibration()
                showRecalibrationDialog = false
            },
            onDismiss = { showRecalibrationDialog = false }
        )
    }
}

fun LazyListScope.bioimpedanceTabItems(
    uiState: NutriUiState,
    isExtractingImage: Boolean,
    onImportFitdaysClick: () -> Unit,
    onOpenManualNew: () -> Unit,
    onEditEntry: (BioimpedanceEntry) -> Unit,
    onDeleteBioEntry: (String) -> Unit,
    onOpenRecalibrationModal: () -> Unit,
    onDismissRecalibration: () -> Unit,
    onResetCustomTargets: () -> Unit
) {
    item(key = "bio_actions_bar") {
        BioActionsCard(
            isExtractingImage = isExtractingImage,
            onImportFitdaysClick = onImportFitdaysClick,
            onOpenManualNew = onOpenManualNew
        )
    }

    item(key = "bio_evolution_summary") {
        BioEvolutionSummaryCard(
            uiState = uiState,
            onResetCustomTargets = onResetCustomTargets
        )
    }

    item(key = "bio_recalibration_card") {
        BioRecalibrationCard(
            proposal = uiState.bioProposal,
            isActionPending = uiState.isBioProposalActionPending,
            onReviewAndApply = onOpenRecalibrationModal,
            onKeepCurrent = onDismissRecalibration
        )
    }

    item(key = "bio_history_section_title") {
        Text(
            text = "MEDICOES SALVAS (${uiState.bioEntries.size})",
            color = NutriColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }

    val descendingEntries = uiState.bioEntries.reversed()
    items(descendingEntries, key = { it.id }) { entry ->
        BioMeasurementItemCard(
            entry = entry,
            onEdit = { onEditEntry(entry) },
            onDelete = { onDeleteBioEntry(entry.id) }
        )
    }
}

@Composable
private fun BioActionsCard(
    isExtractingImage: Boolean,
    onImportFitdaysClick: () -> Unit,
    onOpenManualNew: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "REGISTRO FITDAYS 8 ELETRODOS",
                color = NutriColors.MaxCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportFitdaysClick,
                    enabled = !isExtractingImage,
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("btn_import_fitdays_print")
                ) {
                    if (isExtractingImage) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LENDO PRINT...", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    } else {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Importar Print Fitdays",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("IMPORTAR PRINT", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }

                OutlinedButton(
                    onClick = onOpenManualNew,
                    enabled = !isExtractingImage,
                    border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_new_manual_bio")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Novo Registro Manual",
                        tint = NutriColors.MaxCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("MANUAL", color = NutriColors.MaxCyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun BioEvolutionSummaryCard(
    uiState: NutriUiState,
    onResetCustomTargets: () -> Unit
) {
    val latest = uiState.bioLatest
    val baseline = uiState.bioBaseline
    val deltaBase = uiState.bioDeltaFromBaseline
    val deltaPrev = uiState.bioDeltaFromPrevious
    val waterFloor = NutriBioimpedanceAnalyzer.waterFloorFor(uiState.activeProfileId)
    val isLowWater = latest.bodyWaterPercent < waterFloor

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bio_evolution_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PAINEL EVOLUTIVO (${uiState.activeProfileId.displayName.uppercase()})",
                        color = NutriColors.AccentBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "Ultima medicao: ${NutriCalculator.formatDateBr(latest.dateKey)}",
                        color = NutriColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NutriColors.SurfaceElevated)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Base ${NutriCalculator.formatDateBr(baseline.dateKey)}",
                        color = NutriColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Indicadores principais da ultima medicao
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioMetricTile(
                    label = "Peso",
                    value = "${NutriCalculator.formatDec(latest.weightKg)} kg",
                    deltaText = deltaBase?.let { "${NutriBioimpedanceAnalyzer.signedDec(it.weightDeltaKg)} kg" },
                    isPositive = (deltaBase?.weightDeltaKg ?: 0.0) <= 0.0,
                    modifier = Modifier.weight(1f)
                )
                BioMetricTile(
                    label = "Gordura (BF)",
                    value = "${NutriCalculator.formatDec(latest.bodyFatPercent)}%",
                    deltaText = deltaBase?.let { "${NutriBioimpedanceAnalyzer.signedDec(it.bodyFatDeltaPct)}% BF" },
                    isPositive = (deltaBase?.bodyFatDeltaPct ?: 0.0) <= 0.0,
                    modifier = Modifier.weight(1f)
                )
                BioMetricTile(
                    label = "Musculo",
                    value = "${NutriCalculator.formatDec(latest.muscleMassKg)} kg",
                    deltaText = deltaBase?.let { "${NutriBioimpedanceAnalyzer.signedDec(it.muscleMassDeltaKg)} kg" },
                    isPositive = (deltaBase?.muscleMassDeltaKg ?: 0.0) >= 0.0,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioMetricTile(
                    label = "Agua Corporal",
                    value = "${NutriCalculator.formatDec(latest.bodyWaterPercent)}%",
                    deltaText = deltaBase?.let { "${NutriBioimpedanceAnalyzer.signedDec(it.bodyWaterDeltaPct)}%" }
                        ?: if (isLowWater) "Abaixo de ${NutriCalculator.formatDec(waterFloor)}%" else "OK",
                    isPositive = !isLowWater,
                    modifier = Modifier.weight(1f)
                )
                BioMetricTile(
                    label = "Gordura Visceral",
                    value = latest.visceralFat?.let { NutriCalculator.formatDec(it) } ?: "--",
                    deltaText = deltaBase?.visceralFatDelta?.let {
                        "${NutriBioimpedanceAnalyzer.signedDec(it)} visceral"
                    },
                    isPositive = (deltaBase?.visceralFatDelta ?: 0.0) <= 0.0,
                    modifier = Modifier.weight(1f)
                )
            }

            // Comparacao direta com a medicao anterior (quando houver >= 3 medicoes)
            if (deltaPrev != null && uiState.bioEntries.size >= 3) {
                HorizontalDivider(color = NutriColors.Border)
                DeltaStripRow(
                    title = "vs. Medicao Anterior (${deltaPrev.daysBetween}d)",
                    delta = deltaPrev
                )
            } else if (deltaBase != null) {
                HorizontalDivider(color = NutriColors.Border)
                DeltaStripRow(
                    title = "vs. Linha de Base (${deltaBase.daysBetween}d)",
                    delta = deltaBase
                )
            }

            if (uiState.profileConfig.customTargetsOverride != null) {
                HorizontalDivider(color = NutriColors.Border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "META RECALIBRADA ATIVA",
                            color = NutriColors.MaxCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                        val t = uiState.profileConfig.customTargetsOverride
                        Text(
                            text = "${NutriCalculator.formatInt(t.calories)} kcal | P:${NutriCalculator.formatDec(t.proteinG)}g C:${NutriCalculator.formatDec(t.carbsG)}g G:${NutriCalculator.formatDec(t.fatG)}g",
                            color = NutriColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = onResetCustomTargets,
                        modifier = Modifier.testTag("btn_reset_recalibrated_target")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Restaurar meta padrao",
                            tint = NutriColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PADRAO", color = NutriColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BioMetricTile(
    label: String,
    value: String,
    deltaText: String?,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NutriColors.SurfaceMuted)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = NutriColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            color = NutriColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black
        )
        if (!deltaText.isNullOrBlank()) {
            Text(
                text = deltaText,
                color = if (isPositive) NutriColors.AccentBright else NutriColors.FatAmber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DeltaStripRow(
    title: String,
    delta: BioimpedanceDelta
) {
    val viscPart = delta.visceralFatDelta?.let {
        " | ${NutriBioimpedanceAnalyzer.signedDec(it)} visceral"
    } ?: ""
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = NutriColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${NutriBioimpedanceAnalyzer.signedDec(delta.weightDeltaKg)} kg | " +
                "${NutriBioimpedanceAnalyzer.signedDec(delta.bodyFatDeltaPct)}% BF | " +
                "${NutriBioimpedanceAnalyzer.signedDec(delta.muscleMassDeltaKg)} kg musculo$viscPart",
            color = NutriColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun BioRecalibrationCard(
    proposal: BioRecalibrationProposal,
    isActionPending: Boolean,
    onReviewAndApply: () -> Unit,
    onKeepCurrent: () -> Unit
) {
    val isAlert = proposal.scenario == BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION ||
        proposal.scenario == BioAnalysisScenario.PLATEAU
    val borderColor = when {
        proposal.scenario == BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION -> NutriColors.FatAmber
        proposal.scenario == BioAnalysisScenario.PLATEAU -> NutriColors.MaxBlue
        else -> NutriColors.Accent.copy(alpha = 0.5f)
    }
    val headerTint = when {
        proposal.scenario == BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION -> NutriColors.FatAmber
        proposal.scenario == BioAnalysisScenario.PLATEAU -> NutriColors.MaxCyan
        else -> NutriColors.AccentBright
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bio_recalibration_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isAlert) Icons.Default.Warning else Icons.Default.CheckCircle,
                    contentDescription = "Analise de recalibragem",
                    tint = headerTint,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RECALIBRAGEM ASSISTIDA (CICLO 3-4 SEMANAS)",
                        color = headerTint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.7.sp
                    )
                    Text(
                        text = proposal.title,
                        color = NutriColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = proposal.summary,
                color = NutriColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = proposal.guidance,
                color = NutriColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )

            if (proposal.hasTargetAdjustment) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(NutriColors.SurfaceMuted)
                        .padding(10.dp)
                ) {
                    val kcalSign = if (proposal.deltaCalories >= 0) "+${proposal.deltaCalories}" else "${proposal.deltaCalories}"
                    Text(
                        text = "Proposta: ${NutriCalculator.formatInt(proposal.currentTargets.calories)} -> " +
                            "${NutriCalculator.formatInt(proposal.suggestedTargets.calories)} kcal ($kcalSign kcal) | " +
                            "Carb ${NutriCalculator.formatDec(proposal.currentTargets.carbsG)}g -> ${NutriCalculator.formatDec(proposal.suggestedTargets.carbsG)}g | " +
                            "Prot ${NutriCalculator.formatDec(proposal.suggestedTargets.proteinG)}g",
                        color = NutriColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isActionPending) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onReviewAndApply,
                            colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("btn_apply_recalibration")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("APLICAR AJUSTE", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(
                            onClick = onKeepCurrent,
                            border = BorderStroke(1.dp, NutriColors.Border),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_keep_current_target")
                        ) {
                            Text("MANTER META ATUAL", color = NutriColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Text(
                        text = "Decisao registrada para esta medicao. Nenhuma alteracao pendente.",
                        color = NutriColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BioMeasurementItemCard(
    entry: BioimpedanceEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NutriColors.Surface,
        border = BorderStroke(
            1.dp,
            if (entry.isBaseline) NutriColors.MaxBlue.copy(alpha = 0.5f) else NutriColors.Border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bio_entry_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        text = NutriCalculator.formatDateBr(entry.dateKey),
                        color = NutriColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (entry.isBaseline) NutriColors.MaxBlue.copy(alpha = 0.2f)
                                else NutriColors.SurfaceElevated
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (entry.isBaseline) "LINHA DE BASE" else entry.sourceLabel.uppercase(),
                            color = if (entry.isBaseline) NutriColors.MaxCyan else NutriColors.TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("btn_edit_bio_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar medicao",
                            tint = NutriColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (!entry.isBaseline) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("btn_delete_bio_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Excluir medicao",
                                tint = NutriColors.Danger,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            val visceralPart = entry.visceralFat?.let { " | Visceral: ${NutriCalculator.formatDec(it)}" } ?: ""
            Text(
                text = "Peso: ${NutriCalculator.formatDec(entry.weightKg)} kg | " +
                    "BF: ${NutriCalculator.formatDec(entry.bodyFatPercent)}% | " +
                    "Musculo: ${NutriCalculator.formatDec(entry.muscleMassKg)} kg",
                color = NutriColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Agua Corporal: ${NutriCalculator.formatDec(entry.bodyWaterPercent)}%$visceralPart",
                color = NutriColors.Water,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (entry.segmentalNotes.isNotBlank()) {
                Text(
                    text = entry.segmentalNotes,
                    color = NutriColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

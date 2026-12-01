package com.example.nutri.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nutri.data.NutriBioimpedanceAnalyzer
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriFitdaysImageExtractor
import com.example.nutri.models.BioRecalibrationProposal
import com.example.nutri.models.BioimpedanceEntry

/**
 * Formulario de lancamento manual ou revisao de print Fitdays (IA) de bioimpedancia.
 */
@Composable
fun BioimpedanceEntryDialog(
    defaultDateKey: String,
    editingEntry: BioimpedanceEntry? = null,
    aiDraft: NutriFitdaysImageExtractor.ExtractedFitdaysDraft? = null,
    noticeMessage: String? = null,
    sourceLabel: String = "Manual",
    onSave: (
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
    onDismiss: () -> Unit
) {
    val initialDateKey = editingEntry?.dateKey ?: aiDraft?.dateKey ?: defaultDateKey
    var dateText by remember(initialDateKey) {
        mutableStateOf(NutriCalculator.formatDateBr(initialDateKey))
    }
    var weightText by remember(editingEntry, aiDraft) {
        mutableStateOf(
            formatInputNumber(editingEntry?.weightKg ?: aiDraft?.weightKg)
        )
    }
    var bodyFatText by remember(editingEntry, aiDraft) {
        mutableStateOf(
            formatInputNumber(editingEntry?.bodyFatPercent ?: aiDraft?.bodyFatPercent)
        )
    }
    var muscleText by remember(editingEntry, aiDraft) {
        mutableStateOf(
            formatInputNumber(editingEntry?.muscleMassKg ?: aiDraft?.muscleMassKg)
        )
    }
    var visceralText by remember(editingEntry, aiDraft) {
        mutableStateOf(
            formatInputNumber(editingEntry?.visceralFat ?: aiDraft?.visceralFat)
        )
    }
    var waterText by remember(editingEntry, aiDraft) {
        mutableStateOf(
            formatInputNumber(editingEntry?.bodyWaterPercent ?: aiDraft?.bodyWaterPercent)
        )
    }
    var segmentalNotes by remember(editingEntry, aiDraft) {
        mutableStateOf(editingEntry?.segmentalNotes ?: aiDraft?.segmentalNotes.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NutriColors.Accent,
        unfocusedBorderColor = NutriColors.Border,
        focusedTextColor = NutriColors.TextPrimary,
        unfocusedTextColor = NutriColors.TextPrimary,
        focusedLabelColor = NutriColors.AccentBright,
        unfocusedLabelColor = NutriColors.TextSecondary,
        cursorColor = NutriColors.AccentBright
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .testTag("bio_entry_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(1.dp, NutriColors.Accent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonitorWeight,
                            contentDescription = "Registro de Bioimpedancia",
                            tint = NutriColors.AccentBright,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "BIOIMPEDANCIA FITDAYS 8 ELETRODOS",
                                color = NutriColors.AccentBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = when {
                                    editingEntry != null -> "Editar Medicao"
                                    aiDraft != null -> "Revisar Print Fitdays"
                                    else -> "Novo Registro Manual"
                                },
                                color = NutriColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_bio_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar formulario de bioimpedancia",
                            tint = NutriColors.TextSecondary
                        )
                    }
                }

                if (!noticeMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (aiDraft != null) NutriColors.MaxBlue.copy(alpha = 0.14f)
                                else NutriColors.FatAmberBg
                            )
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = if (aiDraft != null) NutriColors.MaxCyan else NutriColors.FatAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = noticeMessage,
                            color = NutriColors.TextPrimary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                OutlinedTextField(
                    value = dateText,
                    onValueChange = {
                        dateText = it
                        validationError = null
                    },
                    enabled = editingEntry?.isBaseline != true,
                    label = { Text("Data da medicao (DD/MM/AAAA)") },
                    placeholder = { Text("Ex: 21/12/2026", color = NutriColors.TextMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bio_date")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = it
                            validationError = null
                        },
                        label = { Text("Peso (kg)") },
                        placeholder = { Text("85,5", color = NutriColors.TextMuted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_bio_weight")
                    )
                    OutlinedTextField(
                        value = bodyFatText,
                        onValueChange = {
                            bodyFatText = it
                            validationError = null
                        },
                        label = { Text("Gordura (%)") },
                        placeholder = { Text("22,4", color = NutriColors.TextMuted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_bio_fat")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = muscleText,
                        onValueChange = {
                            muscleText = it
                            validationError = null
                        },
                        label = { Text("Massa Muscular (kg)") },
                        placeholder = { Text("63,5", color = NutriColors.TextMuted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_bio_muscle")
                    )
                    OutlinedTextField(
                        value = waterText,
                        onValueChange = {
                            waterText = it
                            validationError = null
                        },
                        label = { Text("Agua Corporal (%)") },
                        placeholder = { Text("53,2", color = NutriColors.TextMuted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_bio_water")
                    )
                }

                OutlinedTextField(
                    value = visceralText,
                    onValueChange = {
                        visceralText = it
                        validationError = null
                    },
                    label = { Text("Gordura Visceral (opcional)") },
                    placeholder = { Text("Ex: 11,0", color = NutriColors.TextMuted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bio_visceral")
                )

                OutlinedTextField(
                    value = segmentalNotes,
                    onValueChange = { segmentalNotes = it },
                    label = { Text("Observacoes segmentares (tronco, bracos, pernas)") },
                    placeholder = { Text("Ex: Tronco alto, bracos/pernas equilibrados", color = NutriColors.TextMuted) },
                    minLines = 2,
                    maxLines = 3,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bio_segmental")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = NutriColors.Danger,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(color = NutriColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, NutriColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("CANCELAR", color = NutriColors.TextSecondary, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val parsedDate = parseDateInputToIso(dateText)
                            val w = parseDecimalInput(weightText)
                            val bf = parseDecimalInput(bodyFatText)
                            val mm = parseDecimalInput(muscleText)
                            val water = parseDecimalInput(waterText)
                            val visc = if (visceralText.isBlank()) null else parseDecimalInput(visceralText)

                            when {
                                parsedDate == null -> validationError = "Informe a data no formato DD/MM/AAAA."
                                w == null || w !in 25.0..250.0 -> validationError = "Informe um peso valido (kg)."
                                bf == null || bf !in 3.0..70.0 -> validationError = "Informe um % de gordura valido."
                                mm == null || mm !in 15.0..120.0 -> validationError = "Informe a massa muscular valida (kg)."
                                water == null || water !in 25.0..80.0 -> validationError = "Informe o % de agua corporal valido."
                                visceralText.isNotBlank() && (visc == null || visc !in 1.0..40.0) ->
                                    validationError = "Gordura visceral invalida (1 a 40)."
                                else -> onSave(
                                    editingEntry?.id,
                                    parsedDate,
                                    w,
                                    bf,
                                    mm,
                                    visc,
                                    water,
                                    segmentalNotes.trim(),
                                    editingEntry?.sourceLabel ?: sourceLabel
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("btn_save_bio_entry")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

/**
 * Modal de confirmacao obrigatoria para aplicar ou descartar uma proposta de recalibragem.
 * O MAX NUTRI nunca altera metas sem esta aprovacao explicita do usuario.
 */
@Composable
fun BioRecalibrationConfirmDialog(
    proposal: BioRecalibrationProposal,
    onApplyAdjustment: () -> Unit,
    onKeepCurrentTargets: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("bio_recalibration_confirm_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(
                1.dp,
                if (proposal.lowHydrationAlert) NutriColors.FatAmber else NutriColors.Accent
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Revisar recalibragem de metas",
                        tint = if (proposal.lowHydrationAlert) NutriColors.FatAmber else NutriColors.AccentBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CONFIRMACAO MANUAL DE META",
                            color = NutriColors.AccentBright,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.7.sp
                        )
                        Text(
                            text = proposal.title,
                            color = NutriColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = proposal.guidance,
                    color = NutriColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NutriColors.SurfaceMuted,
                    border = BorderStroke(1.dp, NutriColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ComparisonRow(
                            label = "Calorias",
                            currentValue = "${NutriCalculator.formatInt(proposal.currentTargets.calories)} kcal",
                            suggestedValue = "${NutriCalculator.formatInt(proposal.suggestedTargets.calories)} kcal",
                            changed = proposal.deltaCalories != 0
                        )
                        ComparisonRow(
                            label = "Proteinas (piso seguro)",
                            currentValue = "${NutriCalculator.formatDec(proposal.currentTargets.proteinG)} g",
                            suggestedValue = "${NutriCalculator.formatDec(proposal.suggestedTargets.proteinG)} g",
                            changed = proposal.deltaProteinG != 0.0
                        )
                        ComparisonRow(
                            label = "Carboidratos",
                            currentValue = "${NutriCalculator.formatDec(proposal.currentTargets.carbsG)} g",
                            suggestedValue = "${NutriCalculator.formatDec(proposal.suggestedTargets.carbsG)} g",
                            changed = proposal.deltaCarbsG != 0.0
                        )
                        ComparisonRow(
                            label = "Gorduras",
                            currentValue = "${NutriCalculator.formatDec(proposal.currentTargets.fatG)} g",
                            suggestedValue = "${NutriCalculator.formatDec(proposal.suggestedTargets.fatG)} g",
                            changed = false
                        )
                        ComparisonRow(
                            label = "Meta de Agua",
                            currentValue = "${NutriCalculator.formatInt(proposal.currentTargets.waterMl)} ml",
                            suggestedValue = "${NutriCalculator.formatInt(proposal.suggestedTargets.waterMl)} ml",
                            changed = proposal.deltaWaterMl != 0
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onKeepCurrentTargets,
                        border = BorderStroke(1.dp, NutriColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_dialog_keep_current_target")
                    ) {
                        Text(
                            text = "MANTER ATUAL",
                            color = NutriColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onApplyAdjustment,
                        colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("btn_dialog_apply_target")
                    ) {
                        Text(
                            text = "APLICAR AJUSTE",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    currentValue: String,
    suggestedValue: String,
    changed: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = NutriColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$currentValue -> ",
            color = NutriColors.TextMuted,
            fontSize = 11.sp
        )
        Text(
            text = suggestedValue,
            color = if (changed) NutriColors.AccentBright else NutriColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (changed) FontWeight.Black else FontWeight.SemiBold
        )
    }
}

private fun formatInputNumber(value: Double?): String {
    if (value == null) return ""
    return NutriCalculator.formatDec(value)
}

private fun parseDecimalInput(raw: String): Double? {
    return raw.trim().replace(",", ".").toDoubleOrNull()
}

private fun parseDateInputToIso(raw: String): String? {
    val clean = raw.trim()
    if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(clean)) {
        return clean
    }
    val brMatch = Regex("^(\\d{2})/(\\d{2})/(\\d{4})$").matchEntire(clean) ?: return null
    val day = brMatch.groupValues[1].toIntOrNull() ?: return null
    val month = brMatch.groupValues[2].toIntOrNull() ?: return null
    val year = brMatch.groupValues[3].toIntOrNull() ?: return null
    if (day !in 1..31 || month !in 1..12 || year !in 2020..2100) return null
    return "%04d-%02d-%02d".format(year, month, day)
}

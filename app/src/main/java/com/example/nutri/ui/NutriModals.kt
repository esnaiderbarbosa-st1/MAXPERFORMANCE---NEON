package com.example.nutri.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriSubstitutionTable
import com.example.nutri.models.FitRecipeInfo
import com.example.nutri.models.FoodItem
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.SubstitutionFood
import com.example.nutri.models.SupplementItem

@Composable
fun FitRecipeModal(
    recipe: FitRecipeInfo,
    onDismiss: () -> Unit
) {
    var selectedMethod by remember { mutableIntStateOf(0) } // 0 = Air Fryer 180 C, 1 = Forno 200 C

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("nutri_fit_recipe_modal"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(1.dp, NutriColors.Accent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NutriColors.Accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restaurant,
                                contentDescription = "Receita Fit",
                                tint = NutriColors.AccentBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "RECEITA FIT",
                                color = NutriColors.AccentBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = recipe.title,
                                color = NutriColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_recipe_modal")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar receita",
                            tint = NutriColors.TextSecondary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = NutriColors.MaxCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Tempo medio de preparo: ${recipe.prepMinutes} min",
                        color = NutriColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Ingredientes
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NutriColors.SurfaceMuted)
                        .border(1.dp, NutriColors.Border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ingredientes da sua porcao",
                        color = NutriColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    recipe.ingredientsSummary.forEach { ing ->
                        Text(
                            text = "- $ing",
                            color = NutriColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                // Seletor Air Fryer 180 C vs Forno 200 C
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val methods = listOf("Air Fryer 180 C", "Forno 200 C")
                    methods.forEachIndexed { idx, label ->
                        val active = selectedMethod == idx
                        Surface(
                            onClick = { selectedMethod = idx },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_recipe_method_$idx"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) NutriColors.Accent.copy(alpha = 0.20f) else NutriColors.SurfaceMuted,
                            border = BorderStroke(
                                1.dp,
                                if (active) NutriColors.Accent else NutriColors.Border
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = if (active) NutriColors.AccentBright else NutriColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    color = if (active) NutriColors.TextPrimary else NutriColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NutriColors.SurfaceElevated)
                        .border(1.dp, NutriColors.Border, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (selectedMethod == 0) "Modo de Preparo - Air Fryer (180 C)" else "Modo de Preparo - Forno (200 C)",
                        color = NutriColors.AccentBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (selectedMethod == 0) recipe.airFryerInstructions else recipe.ovenInstructions,
                        color = NutriColors.TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }

                Text(
                    text = "Dica pratica: ${recipe.chefTip}",
                    color = NutriColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "ENTENDI",
                        color = Color.Black,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineSubstitutionModal(
    meal: ResolvedMeal,
    activeSubstitutions: Map<String, com.example.nutri.models.ItemSubstitution>,
    onApplySubstitution: (originalItem: FoodItem, replacement: SubstitutionFood) -> Unit,
    onClearSubstitution: (itemId: String) -> Unit,
    onOpenEatOutForMeal: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val substitutableOriginals = remember(meal) {
        meal.selectedOption.items.filter { it.isSubstitutable }
    }
    var selectedOriginal by remember(meal) {
        mutableStateOf(substitutableOriginals.firstOrNull())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("nutri_substitution_modal"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.5f))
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
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Substituir alimento offline",
                            tint = NutriColors.MaxCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "SUBSTITUICAO OFFLINE",
                                color = NutriColors.MaxCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = meal.slot.title,
                                color = NutriColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_sub_modal")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar substituicao",
                            tint = NutriColors.TextSecondary
                        )
                    }
                }

                if (substitutableOriginals.isEmpty()) {
                    Text(
                        text = "Nenhum item substituivel disponivel nesta opcao.",
                        color = NutriColors.TextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        text = "1. Escolha o item da refeicao que deseja trocar:",
                        color = NutriColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        substitutableOriginals.forEach { orig ->
                            val subKey = NutriCalculator.substitutionKey(meal.slot.id, orig.id)
                            val currentSub = activeSubstitutions[subKey]
                            val isSelected = selectedOriginal?.id == orig.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) NutriColors.MaxBlue.copy(alpha = 0.16f)
                                        else NutriColors.SurfaceMuted
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) NutriColors.MaxBlue else NutriColors.Border,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedOriginal = orig }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("sub_source_item_${orig.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${orig.name} (${orig.grams}${orig.unitLabel})",
                                        color = NutriColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (currentSub != null) {
                                            "Atual: ${currentSub.replacementName} (${currentSub.grams}g)"
                                        } else {
                                            "${orig.category.label} | ${orig.calories} kcal | P:${NutriCalculator.formatDec(orig.proteinG)}g C:${NutriCalculator.formatDec(orig.carbsG)}g G:${NutriCalculator.formatDec(orig.fatG)}g"
                                        },
                                        color = if (currentSub != null) NutriColors.AccentBright else NutriColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (currentSub != null) {
                                    IconButton(
                                        onClick = { onClearSubstitution(orig.id) },
                                        modifier = Modifier.testTag("btn_revert_sub_${orig.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Restaurar alimento original",
                                            tint = NutriColors.FatAmber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = NutriColors.Border)

                    val activeOrig = selectedOriginal
                    if (activeOrig != null) {
                        val candidates = remember(activeOrig.category) {
                            NutriSubstitutionTable.optionsForCategory(activeOrig.category)
                        }
                        Text(
                            text = "2. Equivalencias oficiais (${activeOrig.category.label}):",
                            color = NutriColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 290.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(candidates, key = { it.id }) { candidate ->
                                val preview = remember(activeOrig.id, candidate.id) {
                                    NutriSubstitutionTable.calculateEquivalent(activeOrig, candidate)
                                }
                                Surface(
                                    onClick = {
                                        onApplySubstitution(activeOrig, candidate)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = NutriColors.SurfaceElevated,
                                    border = BorderStroke(1.dp, NutriColors.Border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sub_candidate_${candidate.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = candidate.name,
                                                color = NutriColors.TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${preview.calories} kcal | P:${NutriCalculator.formatDec(preview.proteinG)}g  C:${NutriCalculator.formatDec(preview.carbsG)}g  G:${NutriCalculator.formatDec(preview.fatG)}g",
                                                color = NutriColors.TextSecondary,
                                                fontSize = 11.sp
                                            )
                                            if (candidate.note.isNotBlank()) {
                                                Text(
                                                    text = candidate.note,
                                                    color = NutriColors.TextMuted,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(NutriColors.Accent.copy(alpha = 0.18f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "${preview.grams}g",
                                                color = NutriColors.AccentBright,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (onOpenEatOutForMeal != null) {
                    HorizontalDivider(color = NutriColors.Border)
                    OutlinedButton(
                        onClick = onOpenEatOutForMeal,
                        border = BorderStroke(1.dp, NutriColors.FatAmber.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_sub_modal_eat_out")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = "Comi fora ou self-service nesta refeicao",
                            tint = NutriColors.FatAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "COMI FORA / SELF-SERVICE NESTA REFEICAO",
                            color = NutriColors.FatAmber,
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
fun SupplementEditorDialog(
    initial: SupplementItem?,
    onSave: (name: String, dose: String, timeLabel: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var dose by remember(initial) { mutableStateOf(initial?.dose ?: "") }
    var timeLabel by remember(initial) { mutableStateOf(initial?.timeLabel ?: "08:00") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NutriColors.Accent,
        unfocusedBorderColor = NutriColors.Border,
        focusedTextColor = NutriColors.TextPrimary,
        unfocusedTextColor = NutriColors.TextPrimary,
        focusedLabelColor = NutriColors.AccentBright,
        unfocusedLabelColor = NutriColors.TextSecondary,
        cursorColor = NutriColors.AccentBright
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriColors.Surface,
        title = {
            Text(
                text = if (initial == null) "Novo Suplemento" else "Editar Suplemento",
                color = NutriColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do suplemento") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_supplement_name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dose,
                        onValueChange = { dose = it },
                        label = { Text("Dose") },
                        placeholder = { Text("Ex: 5g", color = NutriColors.TextMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_supplement_dose")
                    )
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text("Horario") },
                        placeholder = { Text("18:45", color = NutriColors.TextMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("input_supplement_time")
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Observacao (opcional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        onSave(name.trim(), dose.trim(), timeLabel.trim(), note.trim())
                    }
                },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                modifier = Modifier.testTag("btn_save_supplement")
            ) {
                Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCELAR", color = NutriColors.TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun BackupJsonPasteDialog(
    isExportMode: Boolean,
    initialJson: String,
    onCopyExport: (String) -> Unit,
    onImportJson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var jsonText by remember(initialJson) { mutableStateOf(initialJson) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriColors.Surface,
        title = {
            Text(
                text = if (isExportMode) "Exportar Backup JSON" else "Importar Backup JSON",
                color = NutriColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isExportMode) {
                        "Backup completo offline do MAX NUTRI (perfis, configuracoes, suplementos e historico)."
                    } else {
                        "Cole abaixo o conteudo JSON de um backup valido do MAX NUTRI."
                    },
                    color = NutriColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { if (!isExportMode) jsonText = it },
                    readOnly = isExportMode,
                    minLines = 6,
                    maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NutriColors.Accent,
                        unfocusedBorderColor = NutriColors.Border,
                        focusedTextColor = NutriColors.TextPrimary,
                        unfocusedTextColor = NutriColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_backup_json")
                )
            }
        },
        confirmButton = {
            if (isExportMode) {
                Button(
                    onClick = { onCopyExport(jsonText) },
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("btn_copy_backup_json")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("COPIAR JSON", color = Color.Black, fontWeight = FontWeight.Black)
                }
            } else {
                Button(
                    onClick = { onImportJson(jsonText) },
                    enabled = jsonText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                    modifier = Modifier.testTag("btn_confirm_import_json")
                ) {
                    Text("IMPORTAR", color = Color.Black, fontWeight = FontWeight.Black)
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, NutriColors.Border)
            ) {
                Text("FECHAR", color = NutriColors.TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

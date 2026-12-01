package com.example.nutri.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriEatOutEstimator
import com.example.nutri.data.NutriIngredientCatalog
import com.example.nutri.models.ResolvedMeal
import kotlinx.coroutines.launch

@Composable
fun EatOutSelfServiceModal(
    availableMeals: List<ResolvedMeal>,
    initialTargetMealId: String?,
    onConfirm: (
        targetMealId: String?,
        description: String,
        scaleWeightGrams: Int?,
        estimation: NutriEatOutEstimator.EstimationResult
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTargetMealId by remember(initialTargetMealId) { mutableStateOf(initialTargetMealId) }
    var description by remember { mutableStateOf("") }
    var scaleWeightText by remember { mutableStateOf("") }
    var aiRefinedEstimation by remember { mutableStateOf<NutriEatOutEstimator.EstimationResult?>(null) }
    var isRefiningAi by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val parsedWeight = scaleWeightText.trim().toIntOrNull()?.takeIf { it > 0 }
    val offlineEstimate = remember(description, parsedWeight) {
        if (description.isBlank() && parsedWeight == null) {
            null
        } else {
            NutriEatOutEstimator.estimateOffline(description, parsedWeight)
        }
    }

    // Sempre que usuario editar texto ou peso, limpa refinamento IA antigo para manter coerencia
    LaunchedEffect(description, parsedWeight) {
        aiRefinedEstimation = null
    }

    val activeEstimate = aiRefinedEstimation ?: offlineEstimate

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
                .testTag("nutri_eat_out_modal"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NutriColors.MaxBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restaurant,
                                contentDescription = "Comi fora ou self-service",
                                tint = NutriColors.MaxCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "COMI FORA / SELF-SERVICE",
                                color = NutriColors.MaxCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "Estimativa com ancoragem na balanca",
                                color = NutriColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_eat_out_modal")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar modal Comi Fora",
                            tint = NutriColors.TextSecondary
                        )
                    }
                }

                // Seletor de refeicao substituida ou Lancamento Avulso
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Qual refeicao substituir?",
                        color = NutriColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TargetMealChip(
                            label = "Lancamento Avulso",
                            selected = selectedTargetMealId == null,
                            onClick = { selectedTargetMealId = null },
                            testTag = "eat_out_target_avulso"
                        )
                        availableMeals.forEach { meal ->
                            TargetMealChip(
                                label = "${meal.slot.timeLabel} ${meal.slot.title}",
                                selected = selectedTargetMealId == meal.slot.id,
                                onClick = { selectedTargetMealId = meal.slot.id },
                                testTag = "eat_out_target_${meal.slot.id}"
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("O que colocou no prato?") },
                    placeholder = {
                        Text(
                            text = "Ex: 2 colheres de arroz, 1 concha rasa de feijao, 2 fatias de maminha, salada verde",
                            color = NutriColors.TextMuted,
                            fontSize = 12.sp
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_eat_out_description")
                )

                OutlinedTextField(
                    value = scaleWeightText,
                    onValueChange = { raw ->
                        scaleWeightText = raw.filter { it.isDigit() }.take(4)
                    },
                    label = { Text("Peso total na balanca (g) - opcional") },
                    placeholder = { Text("Ex: 320", color = NutriColors.TextMuted) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Scale,
                            contentDescription = null,
                            tint = NutriColors.MaxCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_eat_out_weight")
                )

                // Previa em tempo real da estimativa
                if (activeEstimate != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NutriColors.SurfaceMuted)
                            .border(1.dp, NutriColors.Border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    append("PREVIA ")
                                    append(if (activeEstimate.usedAiRefinement) "(IA GEMINI)" else "(OFFLINE)")
                                    if (activeEstimate.anchoredToScaleWeight) {
                                        append(" | ANCORADO ${activeEstimate.totalEstimatedGrams}g")
                                    } else {
                                        append(" | ~${activeEstimate.totalEstimatedGrams}g")
                                    }
                                },
                                color = NutriColors.AccentBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = "${activeEstimate.totals.calories} kcal",
                                color = NutriColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "P: ${NutriCalculator.formatDec(activeEstimate.totals.proteinG)}g",
                                color = NutriColors.Protein,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "C: ${NutriCalculator.formatDec(activeEstimate.totals.carbsG)}g",
                                color = NutriColors.Carbs,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "G: ${NutriCalculator.formatDec(activeEstimate.totals.fatG)}g",
                                color = if (activeEstimate.totals.fatG >= 15.0) NutriColors.FatAmber else NutriColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        HorizontalDivider(color = NutriColors.Border)

                        activeEstimate.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.name} (${item.estimatedGrams}g)",
                                    color = NutriColors.TextPrimary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${item.calories} kcal | G:${NutriCalculator.formatDec(item.fatG)}g",
                                    color = NutriColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (description.isBlank() || isRefiningAi) return@OutlinedButton
                            isRefiningAi = true
                            scope.launch {
                                val refined = NutriEatOutEstimator.estimateWithOptionalAiRefinement(
                                    description = description,
                                    scaleWeightGrams = parsedWeight
                                )
                                aiRefinedEstimation = refined
                                isRefiningAi = false
                            }
                        },
                        enabled = description.isNotBlank() && !isRefiningAi,
                        border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(0.95f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_eat_out_ai_refine")
                    ) {
                        if (isRefiningAi) {
                            CircularProgressIndicator(
                                color = NutriColors.MaxCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = NutriColors.MaxCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRefiningAi) "Refinando..." else "Refinar IA",
                            color = NutriColors.MaxCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            val finalEst = activeEstimate ?: return@Button
                            onConfirm(selectedTargetMealId, description, parsedWeight, finalEst)
                        },
                        enabled = activeEstimate != null && !isRefiningAi,
                        colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_confirm_eat_out")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "CONFIRMAR PRATO",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetMealChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NutriColors.Accent.copy(alpha = 0.2f) else NutriColors.SurfaceMuted)
            .border(
                1.dp,
                if (selected) NutriColors.Accent else NutriColors.Border,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) NutriColors.AccentBright else NutriColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun QuickOutOfStockModal(
    outOfStockIngredientIds: Set<String>,
    onToggleOutOfStock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ingredients = remember {
        NutriIngredientCatalog.quickStockToggleIds.mapNotNull { NutriIngredientCatalog.findById(it) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("nutri_quick_stock_modal"),
            shape = RoundedCornerShape(20.dp),
            color = NutriColors.Surface,
            border = BorderStroke(1.dp, NutriColors.FatAmber.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = "Controle Sem Estoque",
                            tint = NutriColors.FatAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "CONTROLE SEM ESTOQUE",
                                color = NutriColors.FatAmber,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "Marque itens em falta em casa",
                                color = NutriColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_quick_stock")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar controle de estoque",
                            tint = NutriColors.TextSecondary
                        )
                    }
                }

                Text(
                    text = "Itens marcados como Sem Estoque priorizam alternativas no cardapio de Hoje e sobem para o topo da Lista de Feira.",
                    color = NutriColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(ingredients, key = { it.id }) { ing ->
                        val isMissing = ing.id in outOfStockIngredientIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isMissing) NutriColors.FatAmberBg else NutriColors.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (isMissing) NutriColors.FatAmber else NutriColors.Border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onToggleOutOfStock(ing.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("quick_stock_item_${ing.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ing.displayName,
                                    color = NutriColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = ing.aisle.title,
                                    color = NutriColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isMissing) {
                                    Icon(
                                        imageVector = Icons.Default.RemoveShoppingCart,
                                        contentDescription = null,
                                        tint = NutriColors.FatAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isMissing) "SEM ESTOQUE" else "OK",
                                    color = if (isMissing) NutriColors.FatAmber else NutriColors.AccentBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("CONCLUIR", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
        }
    }
}

package com.example.nutri.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriEatOutEstimator
import com.example.nutri.models.DailyBalanceSummary
import com.example.nutri.models.EatOutMealEntry
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FitRecipeInfo
import com.example.nutri.models.FoodItem
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.RebalanceRecommendation
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.models.SubstitutionFood
import com.example.nutri.viewmodel.NutriUiState
import kotlin.math.roundToInt

@Composable
fun NutriTodayScreen(
    uiState: NutriUiState,
    onToggleMealExpanded: (String) -> Unit,
    onToggleMealCompleted: (String) -> Unit,
    onSelectMealOption: (String, Int) -> Unit,
    onApplySubstitution: (String, FoodItem, SubstitutionFood) -> Unit,
    onClearSubstitution: (String, String) -> Unit,
    onToggleSplitLunchRice: () -> Unit,
    onToggleAlyneCoffee: (isBreakfast: Boolean, enabled: Boolean) -> Unit,
    onToggleWholeMilkOpen: (Boolean) -> Unit,
    onSetRoutineOverride: (RoutineModeOverride) -> Unit,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onConfirmEatOut: (
        targetMealId: String?,
        description: String,
        scaleWeightGrams: Int?,
        estimation: NutriEatOutEstimator.EstimationResult
    ) -> Unit,
    onRemoveEatOutEntry: (String) -> Unit,
    onDismissRebalance: () -> Unit,
    onToggleOutOfStock: (String) -> Unit,
    onCopyWhatsAppSummary: () -> Unit
) {
    var activeRecipeModal by remember { mutableStateOf<FitRecipeInfo?>(null) }
    var activeSubMeal by remember { mutableStateOf<ResolvedMeal?>(null) }
    var showEatOutModal by remember { mutableStateOf(false) }
    var eatOutTargetMealId by remember { mutableStateOf<String?>(null) }
    var showQuickStockModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nutri_today_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Card de Saldo Diario em Tempo Real
        item(key = "balance_card") {
            DailyBalanceHeroCard(
                profileId = uiState.activeProfileId,
                routineMode = uiState.effectiveRoutineMode,
                dateKey = uiState.todayDateKey,
                balance = uiState.balance
            )
        }

        // 2. Recomendacao discreta de rebalanceamento apos Comi Fora / Self-Service
        uiState.latestRebalanceRecommendation?.let { rec ->
            item(key = "rebalance_card") {
                RebalanceRecommendationCard(
                    recommendation = rec,
                    onDismiss = onDismissRebalance
                )
            }
        }

        // 3. Barra de atalhos Fase 2: Comi Fora / Self-Service + Controle Sem Estoque
        item(key = "phase2_quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        eatOutTargetMealId = null
                        showEatOutModal = true
                    },
                    border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_eat_out_today")
                ) {
                    Icon(
                        imageVector = Icons.Default.Restaurant,
                        contentDescription = "Comi fora ou self-service",
                        tint = NutriColors.MaxCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Comi fora / Self-service",
                        color = NutriColors.MaxCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val oosCount = uiState.outOfStockIngredientIds.size
                OutlinedButton(
                    onClick = { showQuickStockModal = true },
                    border = BorderStroke(
                        1.dp,
                        if (oosCount > 0) NutriColors.FatAmber.copy(alpha = 0.8f) else NutriColors.Border
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_quick_stock_today")
                ) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = "Controle Sem Estoque",
                        tint = if (oosCount > 0) NutriColors.FatAmber else NutriColors.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (oosCount > 0) "Sem estoque ($oosCount)" else "Estoque",
                        color = if (oosCount > 0) NutriColors.FatAmber else NutriColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Controles rapidos de rotina e chave Leite Integral (Esnaider)
        if (uiState.activeProfileId == NutriProfileId.ESNAIDER) {
            item(key = "esnaider_quick_controls") {
                EsnaiderQuickDietStrip(
                    effectiveRoutineMode = uiState.effectiveRoutineMode,
                    routineOverride = uiState.profileConfig.routineModeOverride,
                    wholeMilkPowderOpen = uiState.profileConfig.wholeMilkPowderOpen,
                    onSelectRoutine = onSetRoutineOverride,
                    onToggleWholeMilkOpen = onToggleWholeMilkOpen
                )
            }
        }

        // 5. Hidratacao rapida (+250 ml / +500 ml / Desfazer)
        item(key = "hydration_card") {
            HydrationQuickCard(
                waterMl = uiState.balance.waterMl,
                targetMl = uiState.balance.targets.waterMl,
                progress = uiState.balance.waterProgress,
                canUndo = uiState.todayLog.waterHistorySteps.isNotEmpty(),
                onAddWater = onAddWater,
                onUndoWater = onUndoWater
            )
        }

        // 6. Cabecalho da lista de refeicoes
        item(key = "meals_section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "REFEICOES DO DIA",
                    color = NutriColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "${uiState.balance.completedMealsCount}/${uiState.balance.totalMealsCount} concluidas (${uiState.balance.adherencePercent}%)",
                    color = NutriColors.AccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 7. Cards Sanfona de Refeicoes
        items(uiState.resolvedMeals, key = { it.slot.id }) { meal ->
            val isExpanded = meal.slot.id in uiState.expandedMealIds
            val alyneCoffeeChecked = when (meal.slot.id) {
                "aly_cafe" -> uiState.todayLog.alyneBreakfastSkimMilkCoffee
                "aly_jantar" -> uiState.todayLog.alyneDinnerSkimMilkCoffee
                else -> false
            }
            MealAccordionCard(
                meal = meal,
                isExpanded = isExpanded,
                isLunchRiceSplitActive = uiState.todayLog.splitLunchRice,
                alyneCoffeeChecked = alyneCoffeeChecked,
                onToggleExpanded = { onToggleMealExpanded(meal.slot.id) },
                onToggleCompleted = { onToggleMealCompleted(meal.slot.id) },
                onSelectOption = { optIdx -> onSelectMealOption(meal.slot.id, optIdx) },
                onOpenSubstitution = { activeSubMeal = meal },
                onOpenRecipe = { recipe -> activeRecipeModal = recipe },
                onToggleSplitLunchRice = onToggleSplitLunchRice,
                onToggleAlyneCoffee = { enabled ->
                    onToggleAlyneCoffee(meal.slot.id == "aly_cafe", enabled)
                },
                onRemoveEatOutOverride = { entryId -> onRemoveEatOutEntry(entryId) }
            )
        }

        // 8. Lancamentos Avulsos "Comi Fora" (se existirem)
        if (uiState.standaloneEatOutEntries.isNotEmpty()) {
            item(key = "standalone_eat_out_header") {
                Text(
                    text = "LANCAMENTOS AVULSOS (COMI FORA)",
                    color = NutriColors.MaxCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }
            items(uiState.standaloneEatOutEntries, key = { it.id }) { entry ->
                StandaloneEatOutCard(
                    entry = entry,
                    onRemove = { onRemoveEatOutEntry(entry.id) }
                )
            }
        }

        // 9. Botao Copiar Resumo WhatsApp (1 toque, sem emojis)
        item(key = "whatsapp_copy_btn") {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onCopyWhatsAppSummary,
                colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_copy_whatsapp_summary")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar resumo para WhatsApp",
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "COPIAR RESUMO WHATSAPP",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    activeRecipeModal?.let { recipe ->
        FitRecipeModal(
            recipe = recipe,
            onDismiss = { activeRecipeModal = null }
        )
    }

    activeSubMeal?.let { meal ->
        val freshMeal = uiState.resolvedMeals.firstOrNull { it.slot.id == meal.slot.id } ?: meal
        OfflineSubstitutionModal(
            meal = freshMeal,
            activeSubstitutions = uiState.todayLog.substitutionsByMealAndItemKey,
            onApplySubstitution = { orig, rep ->
                onApplySubstitution(freshMeal.slot.id, orig, rep)
            },
            onClearSubstitution = { itemId ->
                onClearSubstitution(freshMeal.slot.id, itemId)
            },
            onOpenEatOutForMeal = {
                activeSubMeal = null
                eatOutTargetMealId = freshMeal.slot.id
                showEatOutModal = true
            },
            onDismiss = { activeSubMeal = null }
        )
    }

    if (showEatOutModal) {
        EatOutSelfServiceModal(
            availableMeals = uiState.resolvedMeals,
            initialTargetMealId = eatOutTargetMealId,
            onConfirm = { targetId, desc, weight, estimation ->
                onConfirmEatOut(targetId, desc, weight, estimation)
                showEatOutModal = false
            },
            onDismiss = { showEatOutModal = false }
        )
    }

    if (showQuickStockModal) {
        QuickOutOfStockModal(
            outOfStockIngredientIds = uiState.outOfStockIngredientIds,
            onToggleOutOfStock = onToggleOutOfStock,
            onDismiss = { showQuickStockModal = false }
        )
    }
}

@Composable
private fun RebalanceRecommendationCard(
    recommendation: RebalanceRecommendation,
    onDismiss: () -> Unit
) {
    val accent = if (recommendation.isFatWarning) NutriColors.FatAmber else NutriColors.MaxCyan
    val bg = if (recommendation.isFatWarning) NutriColors.FatAmberBg else NutriColors.SurfaceElevated

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nutri_rebalance_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (recommendation.isFatWarning) Icons.Default.Warning else Icons.Default.Tune,
                        contentDescription = "Recomendacao de rebalanceamento",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = recommendation.title,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dispensar recomendacao",
                        tint = NutriColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = recommendation.summary,
                color = NutriColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = recommendation.actionHint,
                color = NutriColors.TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun StandaloneEatOutCard(
    entry: EatOutMealEntry,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("standalone_eat_out_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = entry.description,
                    color = NutriColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val wt = entry.scaleWeightGrams?.let { " | ${it}g balanca" } ?: ""
                Text(
                    text = "${entry.totals.calories} kcal (P:${NutriCalculator.formatDec(entry.totals.proteinG)}g C:${NutriCalculator.formatDec(entry.totals.carbsG)}g G:${NutriCalculator.formatDec(entry.totals.fatG)}g)$wt",
                    color = NutriColors.MaxCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("btn_remove_eat_out_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remover lancamento avulso",
                    tint = NutriColors.Danger,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DailyBalanceHeroCard(
    profileId: NutriProfileId,
    routineMode: EffectiveRoutineMode,
    dateKey: String,
    balance: DailyBalanceSummary
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = NutriColors.Surface,
        border = BorderStroke(
            1.dp,
            if (balance.isFatAmberAlertActive) NutriColors.FatAmber.copy(alpha = 0.65f)
            else NutriColors.Border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nutri_daily_balance_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NutriColors.SurfaceElevated.copy(alpha = 0.7f),
                            NutriColors.Surface
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${profileId.displayName.uppercase()} | ${NutriCalculator.formatDateBr(dateKey)}",
                        color = NutriColors.AccentBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = if (profileId == NutriProfileId.ESNAIDER) routineMode.label else "Plano Diario Personalizado",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${NutriCalculator.formatInt(balance.consumed.calories)} / ${NutriCalculator.formatInt(balance.targets.calories)}",
                        color = NutriColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    val remLabel = if (balance.remainingCalories >= 0) {
                        "Restam ${NutriCalculator.formatInt(balance.remainingCalories)} kcal"
                    } else {
                        "Excedente ${NutriCalculator.formatInt(-balance.remainingCalories)} kcal"
                    }
                    Text(
                        text = remLabel,
                        color = if (balance.remainingCalories >= 0) NutriColors.TextSecondary else NutriColors.FatAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            LinearProgressIndicator(
                progress = { balance.caloriesProgress.coerceIn(0f, 1f) },
                color = NutriColors.Accent,
                trackColor = NutriColors.Border,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MacroProgressColumn(
                    label = "Proteina",
                    consumedG = balance.consumed.proteinG,
                    targetG = balance.targets.proteinG,
                    remainingG = balance.remainingProteinG,
                    progress = balance.proteinProgress,
                    barColor = NutriColors.Protein,
                    modifier = Modifier.weight(1f),
                    testTag = "macro_bar_protein"
                )
                MacroProgressColumn(
                    label = "Carbo",
                    consumedG = balance.consumed.carbsG,
                    targetG = balance.targets.carbsG,
                    remainingG = balance.remainingCarbsG,
                    progress = balance.carbsProgress,
                    barColor = NutriColors.Carbs,
                    modifier = Modifier.weight(1f),
                    testTag = "macro_bar_carbs"
                )
                MacroProgressColumn(
                    label = "Gordura",
                    consumedG = balance.consumed.fatG,
                    targetG = balance.targets.fatG,
                    remainingG = balance.remainingFatG,
                    progress = balance.fatProgress,
                    barColor = if (balance.isFatAmberAlertActive) NutriColors.FatAmber else NutriColors.FatNormal,
                    highlightAmber = balance.isFatAmberAlertActive,
                    modifier = Modifier.weight(1f),
                    testTag = "macro_bar_fat"
                )
            }

            if (balance.isFatAmberAlertActive) {
                val pct = (balance.fatProgress * 100f).roundToInt()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(NutriColors.FatAmberBg)
                        .border(1.dp, NutriColors.FatAmber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("nutri_fat_amber_alert"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Alerta de gordura em ambar",
                        tint = NutriColors.FatAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Atencao: Gordura em $pct% do teto (${NutriCalculator.formatDec(balance.consumed.fatG)}g / ${NutriCalculator.formatDec(balance.targets.fatG)}g). Priorize proteinas magras.",
                        color = NutriColors.FatAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MacroProgressColumn(
    label: String,
    consumedG: Double,
    targetG: Double,
    remainingG: Double,
    progress: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    highlightAmber: Boolean = false,
    testTag: String
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlightAmber) NutriColors.FatAmberBg else NutriColors.SurfaceMuted)
            .border(
                1.dp,
                if (highlightAmber) NutriColors.FatAmber.copy(alpha = 0.65f) else NutriColors.Border,
                RoundedCornerShape(10.dp)
            )
            .padding(8.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (highlightAmber) NutriColors.FatAmber else NutriColors.TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${(progress * 100f).roundToInt()}%",
                color = if (highlightAmber) NutriColors.FatAmber else NutriColors.TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black
            )
        }
        Text(
            text = "${NutriCalculator.formatDec(consumedG)} / ${NutriCalculator.formatDec(targetG)}g",
            color = NutriColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = barColor,
            trackColor = NutriColors.Border,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Text(
            text = if (remainingG >= 0) "Falta ${NutriCalculator.formatDec(remainingG)}g" else "+${NutriCalculator.formatDec(-remainingG)}g",
            color = if (highlightAmber) NutriColors.FatAmber else NutriColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun EsnaiderQuickDietStrip(
    effectiveRoutineMode: EffectiveRoutineMode,
    routineOverride: RoutineModeOverride,
    wholeMilkPowderOpen: Boolean,
    onSelectRoutine: (RoutineModeOverride) -> Unit,
    onToggleWholeMilkOpen: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isWorkday = effectiveRoutineMode == EffectiveRoutineMode.WORKDAY
                RoutineChip(
                    label = "Seg-Sex (Trabalho)",
                    selected = isWorkday,
                    onClick = { onSelectRoutine(RoutineModeOverride.WORKDAY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_routine_workday")
                )
                RoutineChip(
                    label = "FDS (Casa)",
                    selected = !isWorkday,
                    onClick = { onSelectRoutine(RoutineModeOverride.WEEKEND) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_routine_weekend")
                )
                if (routineOverride != RoutineModeOverride.AUTO) {
                    Text(
                        text = "Auto",
                        color = NutriColors.MaxCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectRoutine(RoutineModeOverride.AUTO) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("btn_routine_auto")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (wholeMilkPowderOpen) NutriColors.FatAmberBg else NutriColors.SurfaceMuted
                    )
                    .border(
                        1.dp,
                        if (wholeMilkPowderOpen) NutriColors.FatAmber.copy(alpha = 0.55f) else NutriColors.Border,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = if (wholeMilkPowderOpen) NutriColors.FatAmber else NutriColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Leite em Po Integral aberto",
                            color = if (wholeMilkPowderOpen) NutriColors.FatAmber else NutriColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (wholeMilkPowderOpen) {
                                "Desconto ativo em mucarela e pasta de amendoim"
                            } else {
                                "Ative para descontar gordura/kcal automaticamente"
                            },
                            color = NutriColors.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
                Switch(
                    checked = wholeMilkPowderOpen,
                    onCheckedChange = onToggleWholeMilkOpen,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = NutriColors.FatAmber,
                        uncheckedThumbColor = NutriColors.TextSecondary,
                        uncheckedTrackColor = NutriColors.Border
                    ),
                    modifier = Modifier.testTag("switch_whole_milk_today")
                )
            }
        }
    }
}

@Composable
private fun RoutineChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NutriColors.Accent.copy(alpha = 0.18f) else NutriColors.SurfaceMuted)
            .border(
                1.dp,
                if (selected) NutriColors.Accent else NutriColors.Border,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) NutriColors.AccentBright else NutriColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HydrationQuickCard(
    waterMl: Int,
    targetMl: Int,
    progress: Float,
    canUndo: Boolean,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nutri_hydration_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = "Hidratacao diaria",
                        tint = NutriColors.Water,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Hidratacao",
                        color = NutriColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${NutriCalculator.formatInt(waterMl)} / ${NutriCalculator.formatInt(targetMl)} ml",
                    color = NutriColors.Water,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black
                )
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = NutriColors.Water,
                trackColor = NutriColors.Border,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onAddWater(250) },
                    border = BorderStroke(1.dp, NutriColors.Water.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_water_add_250")
                ) {
                    Text("+250 ml", color = NutriColors.Water, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onAddWater(500) },
                    border = BorderStroke(1.dp, NutriColors.Water.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_water_add_500")
                ) {
                    Text("+500 ml", color = NutriColors.Water, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onUndoWater,
                    enabled = canUndo,
                    border = BorderStroke(1.dp, NutriColors.Border),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_water_undo")
                ) {
                    Icon(
                        imageVector = Icons.Default.Undo,
                        contentDescription = "Desfazer agua",
                        tint = if (canUndo) NutriColors.TextPrimary else NutriColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MealAccordionCard(
    meal: ResolvedMeal,
    isExpanded: Boolean,
    isLunchRiceSplitActive: Boolean,
    alyneCoffeeChecked: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSelectOption: (Int) -> Unit,
    onOpenSubstitution: () -> Unit,
    onOpenRecipe: (FitRecipeInfo) -> Unit,
    onToggleSplitLunchRice: () -> Unit,
    onToggleAlyneCoffee: (Boolean) -> Unit,
    onRemoveEatOutOverride: (String) -> Unit
) {
    val eatOut = meal.eatOutOverride

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (meal.isCompleted) NutriColors.SurfaceMuted else NutriColors.Surface,
        border = BorderStroke(
            1.dp,
            when {
                eatOut != null -> NutriColors.MaxBlue.copy(alpha = 0.65f)
                meal.isCompleted -> NutriColors.Success.copy(alpha = 0.5f)
                meal.autoSwitchedDueToOutOfStock -> NutriColors.FatAmber.copy(alpha = 0.6f)
                else -> NutriColors.Border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("meal_card_${meal.slot.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = {
                        if (eatOut != null) {
                            onRemoveEatOutOverride(eatOut.id)
                        } else {
                            onToggleCompleted()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_check_meal_${meal.slot.id}")
                ) {
                    Icon(
                        imageVector = if (meal.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (meal.isCompleted) "Desmarcar refeicao" else "Marcar refeicao consumida",
                        tint = if (meal.isCompleted) NutriColors.Success else NutriColors.TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = meal.slot.timeLabel,
                            color = NutriColors.AccentBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = meal.slot.title,
                            color = NutriColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val subtitlePrefix = if (eatOut != null) "Comi Fora" else meal.selectedOption.label
                    Text(
                        text = "$subtitlePrefix | ${meal.totals.calories} kcal (P:${NutriCalculator.formatDec(meal.totals.proteinG)}g C:${NutriCalculator.formatDec(meal.totals.carbsG)}g G:${NutriCalculator.formatDec(meal.totals.fatG)}g)",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Recolher detalhes" else "Expandir detalhes",
                    tint = NutriColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = NutriColors.Border)

                    // Seletor Opcao 1 / Opcao 2 / Opcao 3 (Receita Fit) com sinalizacao Sem Estoque
                    if (eatOut == null && meal.slot.options.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            meal.slot.options.forEachIndexed { idx, opt ->
                                val selected = idx == meal.selectedOptionIndex
                                val missingList = meal.missingIngredientsByOption[idx].orEmpty()
                                val hasMissing = missingList.isNotEmpty()
                                val shortLabel = when {
                                    opt.recipe != null -> "Op 3 Fit"
                                    else -> opt.label
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                selected -> NutriColors.MaxBlue.copy(alpha = 0.20f)
                                                hasMissing -> NutriColors.FatAmberBg
                                                else -> NutriColors.SurfaceMuted
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                selected -> NutriColors.MaxBlue
                                                hasMissing -> NutriColors.FatAmber.copy(alpha = 0.65f)
                                                else -> NutriColors.Border
                                            },
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onSelectOption(idx) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("btn_meal_${meal.slot.id}_opt_$idx"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = shortLabel,
                                        color = when {
                                            selected -> NutriColors.MaxCyan
                                            hasMissing -> NutriColors.FatAmber
                                            else -> NutriColors.TextSecondary
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (hasMissing) {
                                        Text(
                                            text = "Falta: ${missingList.first()}",
                                            color = NutriColors.FatAmber,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Interruptor rapido da Alyne: Cafe c/ 20g Leite em Po Desnatado
                    if (eatOut == null && meal.slot.supportsAlyneCoffeeToggle) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(NutriColors.SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (alyneCoffeeChecked) NutriColors.Accent else NutriColors.Border,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalCafe,
                                    contentDescription = null,
                                    tint = if (alyneCoffeeChecked) NutriColors.AccentBright else NutriColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = "Cafe c/ 20g de Leite em Po Desnatado",
                                        color = NutriColors.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Reduz proporcionalmente cuscuz, aveia ou pao",
                                        color = NutriColors.TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Switch(
                                checked = alyneCoffeeChecked,
                                onCheckedChange = onToggleAlyneCoffee,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = NutriColors.Accent
                                ),
                                modifier = Modifier.testTag("switch_alyne_coffee_${meal.slot.id}")
                            )
                        }
                    }

                    // Atalho rapido "Dividir porcao de arroz" no Almoco
                    if (eatOut == null && meal.slot.supportsRiceSplit) {
                        Surface(
                            onClick = onToggleSplitLunchRice,
                            shape = RoundedCornerShape(10.dp),
                            color = if (isLunchRiceSplitActive) NutriColors.MaxBlue.copy(alpha = 0.16f) else NutriColors.SurfaceMuted,
                            border = BorderStroke(
                                1.dp,
                                if (isLunchRiceSplitActive) NutriColors.MaxCyan else NutriColors.Border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("btn_split_lunch_rice")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CallSplit,
                                        contentDescription = "Dividir porcao de arroz",
                                        tint = if (isLunchRiceSplitActive) NutriColors.MaxCyan else NutriColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isLunchRiceSplitActive) {
                                            "Arroz dividido (Almoco + Jantar)"
                                        } else {
                                            "Dividir porcao de arroz com Jantar"
                                        },
                                        color = if (isLunchRiceSplitActive) NutriColors.MaxCyan else NutriColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (isLunchRiceSplitActive) "ATIVO" else "ATIVAR",
                                    color = if (isLunchRiceSplitActive) NutriColors.AccentBright else NutriColors.TextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    // Badges de ajustes ativos / faltas / Comi fora
                    if (meal.adjustmentBadges.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            meal.adjustmentBadges.forEach { badge ->
                                Text(
                                    text = badge,
                                    color = NutriColors.FatAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(NutriColors.FatAmberBg)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Lista de alimentos da refeicao
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        meal.resolvedItems.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NutriColors.SurfaceMuted)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.name} - ${item.grams}${item.unitLabel}",
                                        color = NutriColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (!item.note.isNullOrBlank()) {
                                        Text(
                                            text = item.note,
                                            color = NutriColors.AccentBright,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${item.calories} kcal",
                                        color = NutriColors.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "P:${NutriCalculator.formatDec(item.proteinG)} C:${NutriCalculator.formatDec(item.carbsG)} G:${NutriCalculator.formatDec(item.fatG)}",
                                        color = NutriColors.TextMuted,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    // Modal de Receita Fit quando Opcao 3 estiver selecionada
                    val recipe = if (eatOut == null) meal.selectedOption.recipe else null
                    if (recipe != null) {
                        OutlinedButton(
                            onClick = { onOpenRecipe(recipe) },
                            border = BorderStroke(1.dp, NutriColors.Accent.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_recipe_${meal.slot.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = "Abrir modo de preparo da receita fit",
                                tint = NutriColors.AccentBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Modo de Preparo (Forno 200 C / Air Fryer 180 C)",
                                color = NutriColors.AccentBright,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Acoes finais do card
                    if (eatOut != null) {
                        OutlinedButton(
                            onClick = { onRemoveEatOutOverride(eatOut.id) },
                            border = BorderStroke(1.dp, NutriColors.Danger.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_undo_eat_out_${meal.slot.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Undo,
                                contentDescription = null,
                                tint = NutriColors.Danger,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Remover Self-Service e Restaurar Plano",
                                color = NutriColors.Danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenSubstitution,
                                border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_substitute_${meal.slot.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = NutriColors.MaxCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Substituir (Offline)",
                                    color = NutriColors.MaxCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = onToggleCompleted,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (meal.isCompleted) NutriColors.SurfaceElevated else NutriColors.Accent
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_complete_meal_${meal.slot.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = if (meal.isCompleted) NutriColors.TextPrimary else Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (meal.isCompleted) "Desmarcar" else "Consumida",
                                    color = if (meal.isCompleted) NutriColors.TextPrimary else Color.Black,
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
}

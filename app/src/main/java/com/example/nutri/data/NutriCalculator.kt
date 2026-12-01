package com.example.nutri.data

import com.example.nutri.models.DailyBalanceSummary
import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EatOutMealEntry
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FoodCategory
import com.example.nutri.models.FoodItem
import com.example.nutri.models.HistoryDaySummary
import com.example.nutri.models.MacroTotals
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.models.SupplementItem
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Motor puro e deterministico do MAX NUTRI (Fase 1 + Fase 2):
 * - Resolve rotina (Trabalho vs FDS)
 * - Aplica chave temporaria "Leite em Po Integral aberto" (Esnaider)
 * - Aplica interruptor "Cafe c/ 20g Leite em Po Desnatado" (Alyne)
 * - Aplica atalho "Dividir porcao de arroz" (Almoco -> Jantar)
 * - Aplica substituicoes offline
 * - Integra controle "Sem Estoque" (sinalizando opcoes dependentes e priorizando alternativa disponivel)
 * - Integra lancamentos "Comi Fora / Self-Service" (substituindo refeicao ou avulso)
 * - Calcula saldo diario, alerta de gordura >= 80% e resumo WhatsApp sem emojis
 */
object NutriCalculator {

    private val ptBrSymbols = DecimalFormatSymbols(Locale("pt", "BR"))
    private val oneDecFormat = DecimalFormat("0.0", ptBrSymbols)
    private val intFormat = DecimalFormat("#,##0", ptBrSymbols)

    fun substitutionKey(mealId: String, itemId: String): String = "$mealId::$itemId"

    fun resolveRoutineMode(
        override: RoutineModeOverride,
        dayOfWeekCalendar: Int
    ): EffectiveRoutineMode = when (override) {
        RoutineModeOverride.WORKDAY -> EffectiveRoutineMode.WORKDAY
        RoutineModeOverride.WEEKEND -> EffectiveRoutineMode.WEEKEND
        RoutineModeOverride.AUTO -> {
            if (dayOfWeekCalendar == Calendar.SATURDAY || dayOfWeekCalendar == Calendar.SUNDAY) {
                EffectiveRoutineMode.WEEKEND
            } else {
                EffectiveRoutineMode.WORKDAY
            }
        }
    }

    fun resolveMeals(
        profileId: NutriProfileId,
        routineMode: EffectiveRoutineMode,
        config: NutriProfileConfig,
        log: DailyNutriLog,
        outOfStockIngredientIds: Set<String> = emptySet()
    ): List<ResolvedMeal> {
        val slots = NutriPlansCatalog.mealPlanFor(profileId, routineMode)
        val eatOutByTargetMeal = log.eatOutEntries
            .filter { !it.targetMealId.isNullOrBlank() }
            .associateBy { it.targetMealId!! }

        // Calcula porcao de arroz transferida caso "Dividir porcao de arroz" esteja ativo no almoco
        var transferredRiceItem: FoodItem? = null
        if (log.splitLunchRice) {
            val lunchSlot = slots.firstOrNull { it.supportsRiceSplit }
            if (lunchSlot != null && !eatOutByTargetMeal.containsKey(lunchSlot.id)) {
                val lunchOptIdx = (log.selectedOptionByMealId[lunchSlot.id] ?: 0)
                    .coerceIn(0, lunchSlot.options.lastIndex)
                val lunchOption = lunchSlot.options[lunchOptIdx]
                val baseRice = lunchOption.items.firstOrNull { it.isRiceForSplit }
                if (baseRice != null) {
                    val sub = log.substitutionsByMealAndItemKey[substitutionKey(lunchSlot.id, baseRice.id)]
                    val effectiveRice = if (sub != null) {
                        baseRice.copy(
                            name = sub.replacementName,
                            grams = sub.grams,
                            calories = sub.calories,
                            proteinG = sub.proteinG,
                            carbsG = sub.carbsG,
                            fatG = sub.fatG
                        )
                    } else {
                        baseRice
                    }
                    val halfGrams = effectiveRice.grams / 2
                    val halfRatio = if (effectiveRice.grams > 0) halfGrams.toDouble() / effectiveRice.grams.toDouble() else 0.5
                    transferredRiceItem = FoodItem(
                        id = "${effectiveRice.id}_split_transfer",
                        name = "${effectiveRice.name} (metade do Almoco)",
                        grams = halfGrams,
                        unitLabel = effectiveRice.unitLabel,
                        category = FoodCategory.CARB,
                        calories = (effectiveRice.calories * halfRatio).roundToInt(),
                        proteinG = roundOneDecimal(effectiveRice.proteinG * halfRatio),
                        carbsG = roundOneDecimal(effectiveRice.carbsG * halfRatio),
                        fatG = roundOneDecimal(effectiveRice.fatG * halfRatio),
                        isSubstitutable = false,
                        note = "Transferido do Almoco mantendo o total diario"
                    )
                }
            }
        }

        return slots.map { slot ->
            // Mapeia ingredientes "Sem Estoque" por opcao da refeicao
            val missingByOption = mutableMapOf<Int, List<String>>()
            if (outOfStockIngredientIds.isNotEmpty()) {
                slot.options.forEachIndexed { idx, opt ->
                    val missingNames = opt.items.mapNotNull { rawItem ->
                        val sub = log.substitutionsByMealAndItemKey[substitutionKey(slot.id, rawItem.id)]
                        val effectiveItem = if (sub != null) {
                            rawItem.copy(name = sub.replacementName)
                        } else {
                            rawItem
                        }
                        val ingId = NutriIngredientCatalog.resolveBaseIngredientId(effectiveItem)
                        if (ingId != null && ingId in outOfStockIngredientIds) {
                            NutriIngredientCatalog.displayNameFor(ingId)
                        } else {
                            null
                        }
                    }.distinct()
                    if (missingNames.isNotEmpty()) {
                        missingByOption[idx] = missingNames
                    }
                }
            }

            val preferredIdx = (log.selectedOptionByMealId[slot.id] ?: 0)
                .coerceIn(0, slot.options.lastIndex)

            // Prioriza automaticamente uma opcao alternativa disponivel se a preferida depender de item Sem Estoque
            val preferredMissing = missingByOption[preferredIdx].orEmpty()
            var effectiveOptIdx = preferredIdx
            var autoSwitched = false
            val badges = mutableListOf<String>()

            if (preferredMissing.isNotEmpty()) {
                val availableAlternative = slot.options.indices.firstOrNull { idx ->
                    missingByOption[idx].isNullOrEmpty()
                }
                if (availableAlternative != null && availableAlternative != preferredIdx) {
                    effectiveOptIdx = availableAlternative
                    autoSwitched = true
                    badges.add(
                        "Opcao ${preferredIdx + 1} indisponivel (Falta: ${preferredMissing.joinToString(", ")}) - priorizada Opcao ${availableAlternative + 1}"
                    )
                } else {
                    badges.add("Falta: ${preferredMissing.joinToString(", ")} - use Substituir (Offline)")
                }
            }

            val option = slot.options[effectiveOptIdx]
            val eatOutOverride = eatOutByTargetMeal[slot.id]

            // Se esta refeicao foi substituida por um registro "Comi Fora / Self-Service"
            if (eatOutOverride != null) {
                val eatOutFoodItems = eatOutOverride.items.mapIndexed { idx, plateItem ->
                    FoodItem(
                        id = "${eatOutOverride.id}_item_$idx",
                        name = plateItem.name,
                        grams = plateItem.estimatedGrams,
                        category = FoodCategory.FREE,
                        calories = plateItem.calories,
                        proteinG = plateItem.proteinG,
                        carbsG = plateItem.carbsG,
                        fatG = plateItem.fatG,
                        isSubstitutable = false,
                        note = plateItem.rawClause
                    )
                }
                val weightLabel = eatOutOverride.scaleWeightGrams?.let { " (${it}g balanca)" } ?: ""
                val aiLabel = if (eatOutOverride.usedAiRefinement) " | Refinado IA" else " | Offline"
                val eatOutBadges = buildList {
                    add("Comi fora / Self-service$weightLabel$aiLabel")
                    eatOutOverride.rebalanceRecommendation?.let { rec ->
                        add(rec.actionHint)
                    }
                }
                return@map ResolvedMeal(
                    slot = slot,
                    selectedOptionIndex = effectiveOptIdx,
                    selectedOption = option,
                    resolvedItems = eatOutFoodItems,
                    totals = eatOutOverride.totals,
                    isCompleted = true,
                    hasSubstitutions = true,
                    adjustmentBadges = eatOutBadges,
                    missingIngredientsByOption = missingByOption,
                    autoSwitchedDueToOutOfStock = autoSwitched,
                    eatOutOverride = eatOutOverride
                )
            }

            var hasSub = false

            val isAlyneCoffeeActiveForThisMeal = profileId == NutriProfileId.ALYNE && (
                (slot.id == "aly_cafe" && log.alyneBreakfastSkimMilkCoffee) ||
                    (slot.id == "aly_jantar" && log.alyneDinnerSkimMilkCoffee)
                )

            val isEsnaiderWholeMilkActive = profileId == NutriProfileId.ESNAIDER && config.wholeMilkPowderOpen

            val resolvedItems = mutableListOf<FoodItem>()

            for (rawItem in option.items) {
                var item = rawItem

                // 1. Aplica substituicao offline se existir para este item
                val sub = log.substitutionsByMealAndItemKey[substitutionKey(slot.id, rawItem.id)]
                if (sub != null) {
                    hasSub = true
                    item = item.copy(
                        name = sub.replacementName,
                        grams = sub.grams,
                        calories = sub.calories,
                        proteinG = sub.proteinG,
                        carbsG = sub.carbsG,
                        fatG = sub.fatG,
                        note = "Substituicao offline de ${rawItem.name}"
                    )
                }

                // 2. Aplica divisao de arroz no Almoco (reduz metade, mantendo o total no Jantar)
                if (log.splitLunchRice && slot.supportsRiceSplit && item.isRiceForSplit && transferredRiceItem != null) {
                    val keepGrams = item.grams - transferredRiceItem.grams
                    item = item.copy(
                        grams = keepGrams,
                        calories = item.calories - transferredRiceItem.calories,
                        proteinG = roundOneDecimal(item.proteinG - transferredRiceItem.proteinG),
                        carbsG = roundOneDecimal(item.carbsG - transferredRiceItem.carbsG),
                        fatG = roundOneDecimal(item.fatG - transferredRiceItem.fatG),
                        note = "Porcao dividida (50% enviado ao Jantar)"
                    )
                    badges.add("Arroz dividido: metade transferida para o Jantar")
                }

                // 3. Aplica desconto de gordura/calorias da chave "Leite em Po Integral aberto" (Esnaider)
                if (isEsnaiderWholeMilkActive && sub == null) {
                    when (item.wholeMilkDiscountTag) {
                        NutriPlansCatalog.TAG_WHOLE_MILK_MUCARELA -> {
                            val newGrams = max(0, item.grams / 2)
                            val ratio = if (item.grams > 0) newGrams.toDouble() / item.grams.toDouble() else 0.0
                            item = item.copy(
                                grams = newGrams,
                                calories = (item.calories * ratio).roundToInt(),
                                proteinG = roundOneDecimal(item.proteinG * ratio),
                                carbsG = roundOneDecimal(item.carbsG * ratio),
                                fatG = roundOneDecimal(item.fatG * ratio),
                                note = "Reduzido de ${rawItem.grams}g (Leite em Po Integral aberto)"
                            )
                            badges.add("Ajuste Leite Integral: mucarela reduzida para compensar gordura")
                        }
                        NutriPlansCatalog.TAG_WHOLE_MILK_PEANUT -> {
                            val reduction = minOf(7, item.grams)
                            val newGrams = max(0, item.grams - reduction)
                            val ratio = if (item.grams > 0) newGrams.toDouble() / item.grams.toDouble() else 0.0
                            item = item.copy(
                                grams = newGrams,
                                calories = (item.calories * ratio).roundToInt(),
                                proteinG = roundOneDecimal(item.proteinG * ratio),
                                carbsG = roundOneDecimal(item.carbsG * ratio),
                                fatG = roundOneDecimal(item.fatG * ratio),
                                note = "Reduzido de ${rawItem.grams}g (Leite em Po Integral aberto)"
                            )
                            badges.add("Ajuste Leite Integral: pasta de amendoim reduzida (-${reduction}g)")
                        }
                    }
                }

                // 4. Aplica reducao proporcional de carboidrato (cuscuz/aveia/pao) na chave da Alyne
                if (isAlyneCoffeeActiveForThisMeal && item.alyneCoffeeCarbTag != null) {
                    val reductionGrams = when (item.alyneCoffeeCarbTag) {
                        NutriPlansCatalog.TAG_ALYNE_CARB_CUSCUZ -> 40
                        NutriPlansCatalog.TAG_ALYNE_CARB_AVEIA -> 18
                        NutriPlansCatalog.TAG_ALYNE_CARB_PAO -> 20
                        else -> 0
                    }
                    if (reductionGrams > 0 && item.grams > 0) {
                        val effectiveReduction = minOf(reductionGrams, item.grams)
                        val newGrams = max(0, item.grams - effectiveReduction)
                        val ratio = newGrams.toDouble() / item.grams.toDouble()
                        item = item.copy(
                            grams = newGrams,
                            calories = (item.calories * ratio).roundToInt(),
                            proteinG = roundOneDecimal(item.proteinG * ratio),
                            carbsG = roundOneDecimal(item.carbsG * ratio),
                            fatG = roundOneDecimal(item.fatG * ratio),
                            note = "Reduzido de ${rawItem.grams}g (-${effectiveReduction}g p/ compensar leite desnatado)"
                        )
                    }
                }

                if (item.grams > 0 || item.category == FoodCategory.FREE) {
                    resolvedItems.add(item)
                }
            }

            // Adiciona 20g de Leite em Po Integral no Cafe da Manha do Esnaider quando a chave estiver aberta
            if (isEsnaiderWholeMilkActive && (slot.id == "esn_cafe" || slot.id == "esn_fds_cafe")) {
                resolvedItems.add(
                    FoodItem(
                        id = "${slot.id}_whole_milk_powder",
                        name = "Leite em Po Integral (no cafe)",
                        grams = 20,
                        category = FoodCategory.FAT_DAIRY,
                        calories = 99,
                        proteinG = 5.2,
                        carbsG = 7.6,
                        fatG = 5.4,
                        isSubstitutable = false,
                        note = "Chave temporaria ativa - gordura compensada no plano"
                    )
                )
            }

            // Adiciona Cafe c/ 20g Leite em Po Desnatado na refeicao da Alyne quando chave ativa
            if (isAlyneCoffeeActiveForThisMeal) {
                resolvedItems.add(
                    FoodItem(
                        id = "${slot.id}_alyne_skim_milk_coffee",
                        name = "Cafe c/ Leite em Po Desnatado",
                        grams = 20,
                        category = FoodCategory.FAT_DAIRY,
                        calories = 72,
                        proteinG = 7.0,
                        carbsG = 10.4,
                        fatG = 0.2,
                        isSubstitutable = false,
                        note = "Carboidrato compensado automaticamente na refeicao"
                    )
                )
                badges.add("Cafe c/ 20g Leite em Po Desnatado ativo (carboidrato ajustado)")
            }

            // Adiciona metade do arroz no Jantar quando "Dividir porcao de arroz" estiver ativo
            if (log.splitLunchRice && slot.isDinnerRiceReceiver && transferredRiceItem != null) {
                resolvedItems.add(transferredRiceItem)
                badges.add("+${transferredRiceItem.grams}g de arroz transferidos do Almoco")
            }

            val totals = resolvedItems.fold(MacroTotals()) { acc, food ->
                acc + MacroTotals(
                    calories = food.calories,
                    proteinG = food.proteinG,
                    carbsG = food.carbsG,
                    fatG = food.fatG
                )
            }.let {
                it.copy(
                    proteinG = roundOneDecimal(it.proteinG),
                    carbsG = roundOneDecimal(it.carbsG),
                    fatG = roundOneDecimal(it.fatG)
                )
            }

            ResolvedMeal(
                slot = slot,
                selectedOptionIndex = effectiveOptIdx,
                selectedOption = option,
                resolvedItems = resolvedItems,
                totals = totals,
                isCompleted = slot.id in log.completedMealIds,
                hasSubstitutions = hasSub,
                adjustmentBadges = badges.distinct(),
                missingIngredientsByOption = missingByOption,
                autoSwitchedDueToOutOfStock = autoSwitched,
                eatOutOverride = null
            )
        }
    }

    fun calculateDailyBalance(
        profileId: NutriProfileId,
        resolvedMeals: List<ResolvedMeal>,
        waterMl: Int,
        standaloneEatOutEntries: List<EatOutMealEntry> = emptyList(),
        targetsOverride: com.example.nutri.models.MacroTargets? = null
    ): DailyBalanceSummary {
        val targets = targetsOverride ?: NutriPlansCatalog.targetsFor(profileId)
        val completedMeals = resolvedMeals.filter { it.isCompleted }

        val mealsConsumed = completedMeals.fold(MacroTotals()) { acc, meal ->
            acc + meal.totals
        }
        val standaloneConsumed = standaloneEatOutEntries
            .filter { it.targetMealId.isNullOrBlank() }
            .fold(MacroTotals()) { acc, entry -> acc + entry.totals }

        val consumed = (mealsConsumed + standaloneConsumed).let {
            it.copy(
                proteinG = roundOneDecimal(it.proteinG),
                carbsG = roundOneDecimal(it.carbsG),
                fatG = roundOneDecimal(it.fatG)
            )
        }

        val plannedTotal = (resolvedMeals.fold(MacroTotals()) { acc, meal -> acc + meal.totals } + standaloneConsumed).let {
            it.copy(
                proteinG = roundOneDecimal(it.proteinG),
                carbsG = roundOneDecimal(it.carbsG),
                fatG = roundOneDecimal(it.fatG)
            )
        }

        val calProgress = if (targets.calories > 0) consumed.calories.toFloat() / targets.calories.toFloat() else 0f
        val protProgress = if (targets.proteinG > 0.0) (consumed.proteinG / targets.proteinG).toFloat() else 0f
        val carbProgress = if (targets.carbsG > 0.0) (consumed.carbsG / targets.carbsG).toFloat() else 0f
        val fatProgress = if (targets.fatG > 0.0) (consumed.fatG / targets.fatG).toFloat() else 0f
        val waterProgress = if (targets.waterMl > 0) waterMl.toFloat() / targets.waterMl.toFloat() else 0f

        val isFatAmberAlert = consumed.fatG + 1e-6 >= targets.fatAlertThresholdG
        val totalMeals = resolvedMeals.size
        val adherence = if (totalMeals > 0) {
            ((completedMeals.size.toDouble() / totalMeals.toDouble()) * 100.0).roundToInt()
        } else {
            0
        }

        return DailyBalanceSummary(
            targets = targets,
            consumed = consumed,
            plannedTotal = plannedTotal,
            remainingCalories = targets.calories - consumed.calories,
            remainingProteinG = roundOneDecimal(targets.proteinG - consumed.proteinG),
            remainingCarbsG = roundOneDecimal(targets.carbsG - consumed.carbsG),
            remainingFatG = roundOneDecimal(targets.fatG - consumed.fatG),
            caloriesProgress = calProgress,
            proteinProgress = protProgress,
            carbsProgress = carbProgress,
            fatProgress = fatProgress,
            isFatAmberAlertActive = isFatAmberAlert,
            completedMealsCount = completedMeals.size,
            totalMealsCount = totalMeals,
            adherencePercent = adherence,
            waterMl = waterMl,
            waterProgress = waterProgress
        )
    }

    fun buildHistorySummary(
        log: DailyNutriLog,
        config: NutriProfileConfig,
        outOfStockIngredientIds: Set<String> = emptySet()
    ): HistoryDaySummary {
        val resolved = resolveMeals(
            profileId = log.profileId,
            routineMode = log.routineSnapshot,
            config = config,
            log = log,
            outOfStockIngredientIds = outOfStockIngredientIds
        )
        val balance = calculateDailyBalance(
            profileId = log.profileId,
            resolvedMeals = resolved,
            waterMl = log.waterMl,
            standaloneEatOutEntries = log.eatOutEntries.filter { it.targetMealId.isNullOrBlank() },
            targetsOverride = config.customTargetsOverride
        )
        return HistoryDaySummary(
            dateKey = log.dateKey,
            routineMode = log.routineSnapshot,
            consumed = balance.consumed,
            targets = balance.targets,
            waterMl = log.waterMl,
            completedMealsCount = balance.completedMealsCount,
            totalMealsCount = balance.totalMealsCount,
            adherencePercent = balance.adherencePercent
        )
    }

    /**
     * Gera resumo limpo para WhatsApp (100% livre de emojis).
     */
    fun buildWhatsAppSummary(
        dateKey: String,
        profileId: NutriProfileId,
        routineMode: EffectiveRoutineMode,
        config: NutriProfileConfig,
        balance: DailyBalanceSummary,
        resolvedMeals: List<ResolvedMeal>,
        activeSupplements: List<SupplementItem>,
        completedSupplementIds: List<String>,
        standaloneEatOutEntries: List<EatOutMealEntry> = emptyList()
    ): String {
        val formattedDate = formatDateBr(dateKey)
        val fatPct = (balance.fatProgress * 100f).roundToInt()
        val sb = StringBuilder()

        sb.appendLine("MAX NUTRI - Resumo Diario ($formattedDate)")
        sb.appendLine("Perfil: ${profileId.displayName} | Rotina: ${routineMode.label}")
        if (profileId == NutriProfileId.ESNAIDER && config.wholeMilkPowderOpen) {
            sb.appendLine("Ajuste ativo: Leite em Po Integral aberto")
        }
        sb.appendLine()
        sb.appendLine("SALDO NUTRICIONAL")
        sb.appendLine(
            "Calorias: ${formatInt(balance.consumed.calories)} / ${formatInt(balance.targets.calories)} kcal " +
                "(Restante: ${formatInt(balance.remainingCalories)} kcal)"
        )
        sb.appendLine(
            "Proteinas: ${formatDec(balance.consumed.proteinG)} / ${formatDec(balance.targets.proteinG)} g"
        )
        sb.appendLine(
            "Carboidratos: ${formatDec(balance.consumed.carbsG)} / ${formatDec(balance.targets.carbsG)} g"
        )
        val fatAlertTag = if (balance.isFatAmberAlertActive) " [ALERTA >= 80%]" else ""
        sb.appendLine(
            "Gorduras: ${formatDec(balance.consumed.fatG)} / ${formatDec(balance.targets.fatG)} g ($fatPct%)$fatAlertTag"
        )
        sb.appendLine(
            "Agua: ${formatInt(balance.waterMl)} / ${formatInt(balance.targets.waterMl)} ml"
        )
        sb.appendLine()
        sb.appendLine("REFEICOES (${balance.completedMealsCount}/${balance.totalMealsCount} concluidas - ${balance.adherencePercent}%)")
        for (meal in resolvedMeals) {
            val status = if (meal.isCompleted) "[OK]" else "[PENDENTE]"
            val subTag = when {
                meal.eatOutOverride != null -> " [Comi Fora]"
                meal.hasSubstitutions -> " [Substituido]"
                else -> ""
            }
            sb.appendLine(
                "$status ${meal.slot.timeLabel} ${meal.slot.title} (${meal.selectedOption.label}$subTag) - " +
                    "${meal.totals.calories} kcal (P:${formatDec(meal.totals.proteinG)}g C:${formatDec(meal.totals.carbsG)}g G:${formatDec(meal.totals.fatG)}g)"
            )
        }

        val looseEntries = standaloneEatOutEntries.filter { it.targetMealId.isNullOrBlank() }
        if (looseEntries.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("COMI FORA / AVULSO (${looseEntries.size})")
            for (entry in looseEntries) {
                val wt = entry.scaleWeightGrams?.let { " (${it}g)" } ?: ""
                sb.appendLine(
                    "[OK] ${entry.description}$wt - ${entry.totals.calories} kcal " +
                        "(P:${formatDec(entry.totals.proteinG)}g C:${formatDec(entry.totals.carbsG)}g G:${formatDec(entry.totals.fatG)}g)"
                )
            }
        }

        if (activeSupplements.isNotEmpty()) {
            val doneSupps = activeSupplements.count { it.id in completedSupplementIds }
            sb.appendLine()
            sb.appendLine("SUPLEMENTOS ($doneSupps/${activeSupplements.size} concluidos)")
            for (sup in activeSupplements) {
                val status = if (sup.id in completedSupplementIds) "[OK]" else "[PENDENTE]"
                sb.appendLine("$status ${sup.timeLabel} ${sup.name} (${sup.dose})")
            }
        }

        return sb.toString().trimEnd()
    }

    fun formatDateBr(dateKey: String): String {
        val parts = dateKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dateKey
    }

    fun formatDec(value: Double): String = oneDecFormat.format(value)

    fun formatInt(value: Int): String = intFormat.format(value)

    private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}

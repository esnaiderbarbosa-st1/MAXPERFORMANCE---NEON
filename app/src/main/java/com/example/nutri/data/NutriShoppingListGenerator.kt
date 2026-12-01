package com.example.nutri.data

import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.NutriShoppingConfig
import com.example.nutri.models.OptionMixMode
import com.example.nutri.models.ShoppingAisle
import com.example.nutri.models.ShoppingListItem
import com.example.nutri.models.ShoppingListResult
import com.example.nutri.models.ShoppingListSection
import com.example.nutri.models.ShoppingScope
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Gerador 100% offline da Lista de Feira do MAX NUTRI:
 * - Modo Casa (Esnaider + Alyne) ou individual
 * - Periodo 15 dias (padrao quinzenal) ou 7 dias, respeitando 5 dias uteis + 2 FDS por semana
 * - Proporcao Opcao 1 / Opcao 2 (100% Op1, 50/50 ou 100% Op2)
 * - Conversao pratica de mercado (cru/cozido + unidades comerciais)
 * - Agrupamento por corredor com prioridade maxima "EM FALTA" para itens sem estoque
 * - Exportacao limpa para WhatsApp (100% sem emojis)
 */
object NutriShoppingListGenerator {

    private val ptBr = DecimalFormatSymbols(Locale("pt", "BR"))
    private val kgFormat = DecimalFormat("0.00", ptBr)

    fun generate(
        shoppingConfig: NutriShoppingConfig,
        esnaiderConfig: NutriProfileConfig,
        alyneBreakfastCoffee: Boolean,
        alyneDinnerCoffee: Boolean,
        outOfStockIngredientIds: Set<String>
    ): ShoppingListResult {
        val periodDays = if (shoppingConfig.periodDays == 7) 7 else 15
        val weekendDays = (periodDays / 7) * 2
        val workDays = periodDays - weekendDays

        val totalsCookedByIngredient = mutableMapOf<String, Double>()

        val includeEsnaider = shoppingConfig.scope == ShoppingScope.HOUSEHOLD ||
            shoppingConfig.scope == ShoppingScope.ESNAIDER_ONLY
        val includeAlyne = shoppingConfig.scope == ShoppingScope.HOUSEHOLD ||
            shoppingConfig.scope == ShoppingScope.ALYNE_ONLY

        if (includeEsnaider) {
            accumulateProfile(
                profileId = NutriProfileId.ESNAIDER,
                routineMode = EffectiveRoutineMode.WORKDAY,
                daysCount = workDays,
                config = esnaiderConfig,
                sampleLog = DailyNutriLog("plan", NutriProfileId.ESNAIDER, routineSnapshot = EffectiveRoutineMode.WORKDAY),
                optionMix = shoppingConfig.optionMix,
                accumulator = totalsCookedByIngredient
            )
            accumulateProfile(
                profileId = NutriProfileId.ESNAIDER,
                routineMode = EffectiveRoutineMode.WEEKEND,
                daysCount = weekendDays,
                config = esnaiderConfig,
                sampleLog = DailyNutriLog("plan", NutriProfileId.ESNAIDER, routineSnapshot = EffectiveRoutineMode.WEEKEND),
                optionMix = shoppingConfig.optionMix,
                accumulator = totalsCookedByIngredient
            )
        }

        if (includeAlyne) {
            val alyneLog = DailyNutriLog(
                dateKey = "plan",
                profileId = NutriProfileId.ALYNE,
                alyneBreakfastSkimMilkCoffee = alyneBreakfastCoffee,
                alyneDinnerSkimMilkCoffee = alyneDinnerCoffee
            )
            accumulateProfile(
                profileId = NutriProfileId.ALYNE,
                routineMode = EffectiveRoutineMode.WORKDAY,
                daysCount = periodDays,
                config = NutriProfileConfig(NutriProfileId.ALYNE),
                sampleLog = alyneLog,
                optionMix = shoppingConfig.optionMix,
                accumulator = totalsCookedByIngredient
            )
        }

        // Garante que qualquer item marcado como "Sem estoque" entre na lista com prioridade EM FALTA
        for (missingId in outOfStockIngredientIds) {
            val def = NutriIngredientCatalog.findById(missingId) ?: continue
            val current = totalsCookedByIngredient[missingId] ?: 0.0
            if (current <= 0.0) {
                totalsCookedByIngredient[missingId] = def.defaultRestockAmount / def.cookedToRawFactor
            }
        }

        val checkedSet = shoppingConfig.checkedIngredientIds.toSet()

        val builtItems = totalsCookedByIngredient.entries.mapNotNull { (ingId, cookedAmount) ->
            if (cookedAmount <= 0.0) return@mapNotNull null
            val def = NutriIngredientCatalog.findById(ingId) ?: return@mapNotNull null
            val isOutOfStock = ingId in outOfStockIngredientIds
            val rawAmount = cookedAmount * def.cookedToRawFactor

            val formattedQty = formatPurchaseQuantity(rawAmount, def.unitMeasureLabel)
            val commercialSummary = formatCommercialUnits(ingId, rawAmount, def.commercialUnitName, def.commercialUnitSize)

            ShoppingListItem(
                ingredientId = ingId,
                displayName = def.displayName,
                aisle = if (isOutOfStock) ShoppingAisle.OUT_OF_STOCK_PRIORITY else def.aisle,
                isOutOfStockPriority = isOutOfStock,
                isChecked = ingId in checkedSet,
                cookedOrReadyAmount = cookedAmount,
                purchaseRawAmount = rawAmount,
                formattedPurchaseQuantity = formattedQty,
                commercialUnitSummary = commercialSummary,
                conversionNote = def.conversionNote,
                isWeeklyPerishable = def.isWeeklyPerishable
            )
        }

        val groupedSections = builtItems
            .groupBy { it.aisle }
            .entries
            .sortedBy { it.key.sortOrder }
            .map { (aisle, items) ->
                ShoppingListSection(
                    aisle = aisle,
                    items = items.sortedWith(compareBy<ShoppingListItem> { it.isChecked }.thenBy { it.displayName })
                )
            }

        return ShoppingListResult(
            config = shoppingConfig.copy(periodDays = periodDays),
            workDaysIncluded = workDays,
            weekendDaysIncluded = weekendDays,
            sections = groupedSections,
            totalItemsCount = builtItems.size,
            checkedItemsCount = builtItems.count { it.isChecked },
            outOfStockCount = builtItems.count { it.isOutOfStockPriority }
        )
    }

    /**
     * Gera texto limpo para WhatsApp organizado por corredor e 100% livre de emojis.
     */
    fun buildWhatsAppShoppingText(result: ShoppingListResult): String {
        val sb = StringBuilder()
        sb.appendLine("MAX NUTRI - Lista de Feira (${result.config.periodDays} dias)")
        sb.appendLine("Modo: ${result.config.scope.label} | Mix: ${result.config.optionMix.label}")
        sb.appendLine("Base semanal: ${result.workDaysIncluded} dias uteis + ${result.weekendDaysIncluded} dias FDS")

        for (section in result.sections) {
            sb.appendLine()
            sb.appendLine("[${section.aisle.title.uppercase(Locale.US)}]")
            for (item in section.items) {
                val mark = if (item.isChecked) "[OK]" else "[ ]"
                val unitPart = if (!item.commercialUnitSummary.isNullOrBlank()) {
                    " (${item.commercialUnitSummary})"
                } else {
                    ""
                }
                val priorityTag = if (item.isOutOfStockPriority) " [EM FALTA]" else ""
                sb.appendLine("$mark ${item.displayName}: ${item.formattedPurchaseQuantity}$unitPart$priorityTag")
            }
        }

        return sb.toString().trimEnd()
    }

    private fun accumulateProfile(
        profileId: NutriProfileId,
        routineMode: EffectiveRoutineMode,
        daysCount: Int,
        config: NutriProfileConfig,
        sampleLog: DailyNutriLog,
        optionMix: OptionMixMode,
        accumulator: MutableMap<String, Double>
    ) {
        if (daysCount <= 0) return
        val slots = NutriPlansCatalog.mealPlanFor(profileId, routineMode)

        val optWeights: List<Pair<Int, Double>> = when (optionMix) {
            OptionMixMode.OPTION_1_ONLY -> listOf(0 to 1.0)
            OptionMixMode.SPLIT_50_50 -> listOf(0 to 0.5, 1 to 0.5)
            OptionMixMode.OPTION_2_ONLY -> listOf(1 to 1.0)
        }

        for ((optIdx, weight) in optWeights) {
            val selectedMap = slots.associate { slot ->
                val safeIdx = optIdx.coerceAtMost(slot.options.lastIndex)
                slot.id to safeIdx
            }
            val resolvedMeals = NutriCalculator.resolveMeals(
                profileId = profileId,
                routineMode = routineMode,
                config = config,
                log = sampleLog.copy(selectedOptionByMealId = selectedMap)
            )
            for (meal in resolvedMeals) {
                for (food in meal.resolvedItems) {
                    val ingId = NutriIngredientCatalog.resolveBaseIngredientId(food) ?: continue
                    val qty = food.grams.toDouble() * daysCount.toDouble() * weight
                    accumulator[ingId] = (accumulator[ingId] ?: 0.0) + qty
                }
            }
        }
    }

    private fun formatPurchaseQuantity(amount: Double, unitLabel: String): String {
        val rounded = (amount / 10.0).roundToInt() * 10
        return when {
            unitLabel == "ml" && rounded >= 1000 -> "${kgFormat.format(rounded / 1000.0)} L"
            unitLabel == "ml" -> "${rounded} ml"
            rounded >= 1000 -> "${kgFormat.format(rounded / 1000.0)} kg"
            else -> "${rounded.coerceAtLeast(10)} g"
        }
    }

    private fun formatCommercialUnits(
        ingredientId: String,
        rawAmount: Double,
        unitName: String?,
        unitSize: Double?
    ): String? {
        if (unitName == null || unitSize == null || unitSize <= 0.0) return null
        val units = ceil(rawAmount / unitSize).toInt().coerceAtLeast(1)
        return when (ingredientId) {
            NutriIngredientCatalog.ING_OVOS -> {
                val pentes = ceil(units / 30.0).toInt().coerceAtLeast(1)
                val penteLabel = if (pentes == 1) "1 pente de 30" else "$pentes pentes de 30"
                "$units un ($penteLabel)"
            }
            NutriIngredientCatalog.ING_BEBIDA_LACTEA -> {
                val label = if (units == 1) "caixinha 250 ml" else "caixinhas 250 ml"
                "$units $label"
            }
            NutriIngredientCatalog.ING_ATUM -> {
                val label = if (units == 1) "lata 120g" else "latas 120g"
                "$units $label"
            }
            NutriIngredientCatalog.ING_BANANA -> "~$units un"
            else -> {
                val plural = if (units == 1) unitName else "${unitName.replace("pacote", "pacotes").replace("pote", "potes")}"
                "$units $plural"
            }
        }
    }
}

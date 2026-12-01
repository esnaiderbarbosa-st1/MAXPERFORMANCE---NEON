package com.example.nutri.models

enum class NutriProfileId(val displayName: String) {
    ESNAIDER("Esnaider"),
    ALYNE("Alyne")
}

enum class RoutineModeOverride(val label: String) {
    AUTO("Automatico (Dia da semana)"),
    WORKDAY("Seg-Sex (Trabalho)"),
    WEEKEND("Fim de Semana (Casa)")
}

enum class EffectiveRoutineMode(val label: String) {
    WORKDAY("Seg-Sex (Trabalho)"),
    WEEKEND("Fim de Semana (Casa)")
}

enum class FoodCategory(val label: String) {
    PROTEIN("Proteinas"),
    CARB("Carboidratos"),
    FAT_DAIRY("Gorduras e Laticinios"),
    FREE("Complementos")
}

enum class NutriTab(val label: String) {
    TODAY("Hoje"),
    SHOPPING("Feira"),
    SUPPLEMENTS("Suplementos"),
    HISTORY("Historico"),
    CONFIG("Config")
}

enum class HistorySubTab(val label: String) {
    DAILY("Diario"),
    BIOIMPEDANCE("Bioimpedancia")
}

enum class BioAnalysisScenario {
    BASELINE_ONLY,
    HEALTHY_FAT_LOSS,
    PLATEAU,
    MUSCLE_LOSS_OR_LOW_HYDRATION
}

enum class ShoppingAisle(val title: String, val sortOrder: Int) {
    OUT_OF_STOCK_PRIORITY("EM FALTA (Prioridade)", 0),
    BUTCHER_FISH("Acougue & Peixaria", 1),
    DAIRY_EGGS("Frios, Ovos & Laticinios", 2),
    GROCERY_GRAINS("Mercearia & Graos", 3),
    PRODUCE_WEEKLY("Hortifruti & Pereciveis (reposicao semanal)", 4)
}

enum class ShoppingScope(val label: String) {
    HOUSEHOLD("Casa (Esnaider + Alyne)"),
    ESNAIDER_ONLY("Somente Esnaider"),
    ALYNE_ONLY("Somente Alyne")
}

enum class OptionMixMode(val label: String, val shortLabel: String) {
    OPTION_1_ONLY("100% Opcao 1", "100% Op 1"),
    SPLIT_50_50("50% Op 1 / 50% Op 2", "50/50"),
    OPTION_2_ONLY("100% Opcao 2", "100% Op 2")
}

data class MacroTargets(
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val waterMl: Int
) {
    val fatAlertThresholdG: Double
        get() = fatG * 0.80
}

data class MacroTotals(
    val calories: Int = 0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0
) {
    operator fun plus(other: MacroTotals): MacroTotals = MacroTotals(
        calories = calories + other.calories,
        proteinG = proteinG + other.proteinG,
        carbsG = carbsG + other.carbsG,
        fatG = fatG + other.fatG
    )
}

data class FoodItem(
    val id: String,
    val name: String,
    val grams: Int,
    val unitLabel: String = "g",
    val category: FoodCategory,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val isSubstitutable: Boolean = true,
    val isRiceForSplit: Boolean = false,
    val wholeMilkDiscountTag: String? = null,
    val alyneCoffeeCarbTag: String? = null,
    val note: String? = null
)

data class FitRecipeInfo(
    val id: String,
    val title: String,
    val prepMinutes: Int,
    val ingredientsSummary: List<String>,
    val ovenInstructions: String,
    val airFryerInstructions: String,
    val chefTip: String
)

data class MealOption(
    val index: Int,
    val label: String,
    val subtitle: String,
    val items: List<FoodItem>,
    val recipe: FitRecipeInfo? = null
)

data class MealSlot(
    val id: String,
    val timeLabel: String,
    val title: String,
    val options: List<MealOption>,
    val supportsRiceSplit: Boolean = false,
    val supportsAlyneCoffeeToggle: Boolean = false,
    val isDinnerRiceReceiver: Boolean = false
)

data class SubstitutionFood(
    val id: String,
    val name: String,
    val category: FoodCategory,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val note: String = ""
)

data class ItemSubstitution(
    val replacementFoodId: String,
    val replacementName: String,
    val grams: Int,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
)

data class SupplementItem(
    val id: String,
    val name: String,
    val dose: String,
    val timeLabel: String,
    val isActive: Boolean = true,
    val note: String = ""
)

data class EstimatedPlateItem(
    val name: String,
    val rawClause: String,
    val estimatedGrams: Int,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
)

data class RebalanceRecommendation(
    val title: String,
    val summary: String,
    val actionHint: String,
    val isFatWarning: Boolean = false,
    val deltaCalories: Int = 0,
    val deltaProteinG: Double = 0.0,
    val deltaCarbsG: Double = 0.0,
    val deltaFatG: Double = 0.0
)

data class EatOutMealEntry(
    val id: String,
    val targetMealId: String? = null,
    val targetMealLabel: String = "Lancamento Avulso",
    val description: String,
    val scaleWeightGrams: Int? = null,
    val items: List<EstimatedPlateItem> = emptyList(),
    val totals: MacroTotals = MacroTotals(),
    val usedAiRefinement: Boolean = false,
    val rebalanceRecommendation: RebalanceRecommendation? = null,
    val timestampMs: Long = 0L
)

data class BaseIngredientDef(
    val id: String,
    val displayName: String,
    val aisle: ShoppingAisle,
    val cookedToRawFactor: Double = 1.0,
    val conversionNote: String = "",
    val commercialUnitName: String? = null,
    val commercialUnitSize: Double? = null,
    val unitMeasureLabel: String = "g",
    val defaultRestockAmount: Double = 500.0,
    val isWeeklyPerishable: Boolean = false
)

data class NutriShoppingConfig(
    val scope: ShoppingScope = ShoppingScope.HOUSEHOLD,
    val periodDays: Int = 15,
    val optionMix: OptionMixMode = OptionMixMode.OPTION_1_ONLY,
    val checkedIngredientIds: List<String> = emptyList()
)

data class ShoppingListItem(
    val ingredientId: String,
    val displayName: String,
    val aisle: ShoppingAisle,
    val isOutOfStockPriority: Boolean,
    val isChecked: Boolean,
    val cookedOrReadyAmount: Double,
    val purchaseRawAmount: Double,
    val formattedPurchaseQuantity: String,
    val commercialUnitSummary: String?,
    val conversionNote: String,
    val isWeeklyPerishable: Boolean
)

data class ShoppingListSection(
    val aisle: ShoppingAisle,
    val items: List<ShoppingListItem>
)

data class ShoppingListResult(
    val config: NutriShoppingConfig,
    val workDaysIncluded: Int,
    val weekendDaysIncluded: Int,
    val sections: List<ShoppingListSection>,
    val totalItemsCount: Int,
    val checkedItemsCount: Int,
    val outOfStockCount: Int
)

data class DailyNutriLog(
    val dateKey: String,
    val profileId: NutriProfileId,
    val completedMealIds: List<String> = emptyList(),
    val selectedOptionByMealId: Map<String, Int> = emptyMap(),
    val substitutionsByMealAndItemKey: Map<String, ItemSubstitution> = emptyMap(),
    val waterMl: Int = 0,
    val waterHistorySteps: List<Int> = emptyList(),
    val completedSupplementIds: List<String> = emptyList(),
    val splitLunchRice: Boolean = false,
    val alyneBreakfastSkimMilkCoffee: Boolean = false,
    val alyneDinnerSkimMilkCoffee: Boolean = false,
    val routineSnapshot: EffectiveRoutineMode = EffectiveRoutineMode.WORKDAY,
    val eatOutEntries: List<EatOutMealEntry> = emptyList()
)

data class BioimpedanceEntry(
    val id: String,
    val dateKey: String, // yyyy-MM-dd
    val weightKg: Double,
    val bodyFatPercent: Double,
    val muscleMassKg: Double,
    val visceralFat: Double? = null,
    val bodyWaterPercent: Double,
    val segmentalNotes: String = "",
    val isBaseline: Boolean = false,
    val sourceLabel: String = "Manual",
    val timestampMs: Long = 0L
)

data class BioimpedanceDelta(
    val weightDeltaKg: Double,
    val bodyFatDeltaPct: Double,
    val muscleMassDeltaKg: Double,
    val visceralFatDelta: Double? = null,
    val bodyWaterDeltaPct: Double,
    val daysBetween: Int
)

data class BioRecalibrationProposal(
    val scenario: BioAnalysisScenario,
    val title: String,
    val summary: String,
    val guidance: String,
    val currentTargets: MacroTargets,
    val suggestedTargets: MacroTargets,
    val hasTargetAdjustment: Boolean,
    val deltaCalories: Int,
    val deltaCarbsG: Double,
    val deltaProteinG: Double,
    val deltaWaterMl: Int,
    val referenceMeasurementId: String,
    val daysSinceReference: Int,
    val lowHydrationAlert: Boolean
)

data class NutriProfileConfig(
    val profileId: NutriProfileId,
    val routineModeOverride: RoutineModeOverride = RoutineModeOverride.AUTO,
    val wholeMilkPowderOpen: Boolean = false,
    val customTargetsOverride: MacroTargets? = null,
    val lastCalibrationDateKey: String? = null,
    val lastCalibrationNote: String? = null,
    val dismissedProposalForEntryId: String? = null
)

data class NutriAppState(
    val schemaVersion: Int = 3,
    val activeProfileId: NutriProfileId = NutriProfileId.ESNAIDER,
    val profileConfigs: Map<String, NutriProfileConfig> = emptyMap(),
    val supplementsByProfile: Map<String, List<SupplementItem>> = emptyMap(),
    val logsByProfileAndDate: Map<String, DailyNutriLog> = emptyMap(),
    val outOfStockIngredientIds: List<String> = emptyList(),
    val shoppingConfig: NutriShoppingConfig = NutriShoppingConfig(),
    val bioimpedanceByProfile: Map<String, List<BioimpedanceEntry>> = emptyMap()
)

data class ResolvedMeal(
    val slot: MealSlot,
    val selectedOptionIndex: Int,
    val selectedOption: MealOption,
    val resolvedItems: List<FoodItem>,
    val totals: MacroTotals,
    val isCompleted: Boolean,
    val hasSubstitutions: Boolean,
    val adjustmentBadges: List<String>,
    val missingIngredientsByOption: Map<Int, List<String>> = emptyMap(),
    val autoSwitchedDueToOutOfStock: Boolean = false,
    val eatOutOverride: EatOutMealEntry? = null
)

data class DailyBalanceSummary(
    val targets: MacroTargets,
    val consumed: MacroTotals,
    val plannedTotal: MacroTotals,
    val remainingCalories: Int,
    val remainingProteinG: Double,
    val remainingCarbsG: Double,
    val remainingFatG: Double,
    val caloriesProgress: Float,
    val proteinProgress: Float,
    val carbsProgress: Float,
    val fatProgress: Float,
    val isFatAmberAlertActive: Boolean,
    val completedMealsCount: Int,
    val totalMealsCount: Int,
    val adherencePercent: Int,
    val waterMl: Int,
    val waterProgress: Float
)

data class HistoryDaySummary(
    val dateKey: String,
    val routineMode: EffectiveRoutineMode,
    val consumed: MacroTotals,
    val targets: MacroTargets,
    val waterMl: Int,
    val completedMealsCount: Int,
    val totalMealsCount: Int,
    val adherencePercent: Int
)

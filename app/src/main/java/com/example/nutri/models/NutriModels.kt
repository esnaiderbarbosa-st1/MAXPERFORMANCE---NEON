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
    SUPPLEMENTS("Suplementos"),
    HISTORY("Historico"),
    CONFIG("Config")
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
    val routineSnapshot: EffectiveRoutineMode = EffectiveRoutineMode.WORKDAY
)

data class NutriProfileConfig(
    val profileId: NutriProfileId,
    val routineModeOverride: RoutineModeOverride = RoutineModeOverride.AUTO,
    val wholeMilkPowderOpen: Boolean = false
)

data class NutriAppState(
    val schemaVersion: Int = 1,
    val activeProfileId: NutriProfileId = NutriProfileId.ESNAIDER,
    val profileConfigs: Map<String, NutriProfileConfig> = emptyMap(),
    val supplementsByProfile: Map<String, List<SupplementItem>> = emptyMap(),
    val logsByProfileAndDate: Map<String, DailyNutriLog> = emptyMap()
)

data class ResolvedMeal(
    val slot: MealSlot,
    val selectedOptionIndex: Int,
    val selectedOption: MealOption,
    val resolvedItems: List<FoodItem>,
    val totals: MacroTotals,
    val isCompleted: Boolean,
    val hasSubstitutions: Boolean,
    val adjustmentBadges: List<String>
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

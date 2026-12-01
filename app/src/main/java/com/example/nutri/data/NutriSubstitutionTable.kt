package com.example.nutri.data

import com.example.nutri.models.FoodCategory
import com.example.nutri.models.FoodItem
import com.example.nutri.models.ItemSubstitution
import com.example.nutri.models.SubstitutionFood
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tabela oficial offline de equivalencias nutricionais do MAX NUTRI (base TACO/rotulos oficiais).
 * Valores padronizados por 100g do alimento preparado (ou po no caso de whey/leite em po).
 */
object NutriSubstitutionTable {

    val allFoods: List<SubstitutionFood> = listOf(
        // PROTEINAS
        SubstitutionFood(
            id = "sub_frango",
            name = "Peito de Frango grelhado/desfiado",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 159.0,
            proteinPer100g = 32.0,
            carbsPer100g = 0.0,
            fatPer100g = 2.5,
            note = "Referencia magra principal"
        ),
        SubstitutionFood(
            id = "sub_patinho_musculo",
            name = "Patinho ou Musculo magro grelhado",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 170.0,
            proteinPer100g = 30.0,
            carbsPer100g = 0.0,
            fatPer100g = 5.0,
            note = "Carne vermelha magra"
        ),
        SubstitutionFood(
            id = "sub_bife_pa",
            name = "Bife de Pa sem osso grelhado",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 185.0,
            proteinPer100g = 28.5,
            carbsPer100g = 0.0,
            fatPer100g = 7.2,
            note = "Atencao a gordura se proximo de 80%"
        ),
        SubstitutionFood(
            id = "sub_tilapia_merluza",
            name = "Tilapia ou Merluza grelhada",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 128.0,
            proteinPer100g = 26.0,
            carbsPer100g = 0.0,
            fatPer100g = 2.7,
            note = "Digestao leve e baixa gordura"
        ),
        SubstitutionFood(
            id = "sub_atum_natural",
            name = "Atum solido ao natural (drenado)",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 116.0,
            proteinPer100g = 25.5,
            carbsPer100g = 0.0,
            fatPer100g = 1.0,
            note = "Pratico e baixissima gordura"
        ),
        SubstitutionFood(
            id = "sub_ovos",
            name = "Ovos inteiros cozidos/mexidos",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 143.0,
            proteinPer100g = 12.6,
            carbsPer100g = 1.0,
            fatPer100g = 9.5,
            note = "Aprox. 50g por unidade; eleva gordura"
        ),
        SubstitutionFood(
            id = "sub_whey",
            name = "Whey Protein Concentrado",
            category = FoodCategory.PROTEIN,
            kcalPer100g = 400.0,
            proteinPer100g = 80.0,
            carbsPer100g = 10.0,
            fatPer100g = 5.7,
            note = "Alta densidade proteica (entra na conta de macros)"
        ),

        // CARBOIDRATOS
        SubstitutionFood(
            id = "sub_arroz_branco",
            name = "Arroz branco cozido",
            category = FoodCategory.CARB,
            kcalPer100g = 128.0,
            proteinPer100g = 2.5,
            carbsPer100g = 28.0,
            fatPer100g = 0.3,
            note = "Base classica do almoco e jantar"
        ),
        SubstitutionFood(
            id = "sub_cuscuz",
            name = "Cuscuz de milho cozido",
            category = FoodCategory.CARB,
            kcalPer100g = 113.0,
            proteinPer100g = 2.3,
            carbsPer100g = 25.0,
            fatPer100g = 0.6,
            note = "Otimo volume e saciedade"
        ),
        SubstitutionFood(
            id = "sub_tapioca",
            name = "Goma de Tapioca hidratada",
            category = FoodCategory.CARB,
            kcalPer100g = 333.0,
            proteinPer100g = 1.1,
            carbsPer100g = 82.2,
            fatPer100g = 0.2,
            note = "Carboidrato rapido e sem gordura"
        ),
        SubstitutionFood(
            id = "sub_aveia",
            name = "Aveia em flocos",
            category = FoodCategory.CARB,
            kcalPer100g = 380.0,
            proteinPer100g = 14.0,
            carbsPer100g = 58.3,
            fatPer100g = 7.3,
            note = "Rica em fibras; soma pequena gordura"
        ),
        SubstitutionFood(
            id = "sub_pao_caseiro",
            name = "Pao caseiro / forma",
            category = FoodCategory.CARB,
            kcalPer100g = 260.0,
            proteinPer100g = 8.0,
            carbsPer100g = 50.0,
            fatPer100g = 3.0,
            note = "Pratico para cafe e lanche"
        ),
        SubstitutionFood(
            id = "sub_batata",
            name = "Batata inglesa cozida",
            category = FoodCategory.CARB,
            kcalPer100g = 86.0,
            proteinPer100g = 1.8,
            carbsPer100g = 20.0,
            fatPer100g = 0.1,
            note = "Alta saciedade por caloria"
        ),
        SubstitutionFood(
            id = "sub_mandioca",
            name = "Mandioca cozida",
            category = FoodCategory.CARB,
            kcalPer100g = 125.0,
            proteinPer100g = 0.6,
            carbsPer100g = 30.1,
            fatPer100g = 0.3,
            note = "Energia estavel para treinos longos"
        ),

        // GORDURAS / LATICINIOS
        SubstitutionFood(
            id = "sub_mucarela",
            name = "Queijo Mucarela",
            category = FoodCategory.FAT_DAIRY,
            kcalPer100g = 300.0,
            proteinPer100g = 22.0,
            carbsPer100g = 3.0,
            fatPer100g = 22.5,
            note = "Fonte mista de proteina e gordura"
        ),
        SubstitutionFood(
            id = "sub_pasta_amendoim",
            name = "Pasta de Amendoim integral",
            category = FoodCategory.FAT_DAIRY,
            kcalPer100g = 600.0,
            proteinPer100g = 26.7,
            carbsPer100g = 20.0,
            fatPer100g = 50.0,
            note = "Alta densidade calorica e lipidica"
        ),
        SubstitutionFood(
            id = "sub_leite_po_desnatado",
            name = "Leite em Po Desnatado",
            category = FoodCategory.FAT_DAIRY,
            kcalPer100g = 360.0,
            proteinPer100g = 35.0,
            carbsPer100g = 52.0,
            fatPer100g = 1.0,
            note = "Praticamente isento de gordura"
        ),
        SubstitutionFood(
            id = "sub_leite_po_integral",
            name = "Leite em Po Integral",
            category = FoodCategory.FAT_DAIRY,
            kcalPer100g = 496.0,
            proteinPer100g = 26.0,
            carbsPer100g = 38.0,
            fatPer100g = 27.0,
            note = "Contem gordura; vigiar teto diario"
        )
    )

    fun optionsForCategory(category: FoodCategory): List<SubstitutionFood> {
        return allFoods.filter { it.category == category }
    }

    fun findById(id: String): SubstitutionFood? = allFoods.find { it.id == id }

    /**
     * Calcula a gramatura equivalente preservando o macro dominante da categoria:
     * - PROTEIN: iguala gramas de proteina
     * - CARB: iguala gramas de carboidrato
     * - FAT_DAIRY: iguala calorias do item original
     */
    fun calculateEquivalent(original: FoodItem, replacement: SubstitutionFood): ItemSubstitution {
        val rawGrams = when (original.category) {
            FoodCategory.PROTEIN -> {
                if (replacement.proteinPer100g > 0.0 && original.proteinG > 0.0) {
                    (original.proteinG / replacement.proteinPer100g) * 100.0
                } else {
                    original.grams.toDouble()
                }
            }
            FoodCategory.CARB -> {
                if (replacement.carbsPer100g > 0.0 && original.carbsG > 0.0) {
                    (original.carbsG / replacement.carbsPer100g) * 100.0
                } else {
                    original.grams.toDouble()
                }
            }
            FoodCategory.FAT_DAIRY -> {
                if (replacement.kcalPer100g > 0.0 && original.calories > 0) {
                    (original.calories.toDouble() / replacement.kcalPer100g) * 100.0
                } else {
                    original.grams.toDouble()
                }
            }
            FoodCategory.FREE -> original.grams.toDouble()
        }

        val step = if (original.category == FoodCategory.FAT_DAIRY) 5 else 5
        val minGrams = if (original.category == FoodCategory.FAT_DAIRY) 5 else 10
        val roundedGrams = max(minGrams, ((rawGrams / step).roundToInt() * step))
        val factor = roundedGrams / 100.0

        return ItemSubstitution(
            replacementFoodId = replacement.id,
            replacementName = replacement.name,
            grams = roundedGrams,
            calories = (replacement.kcalPer100g * factor).roundToInt(),
            proteinG = roundOneDecimal(replacement.proteinPer100g * factor),
            carbsG = roundOneDecimal(replacement.carbsPer100g * factor),
            fatG = roundOneDecimal(replacement.fatPer100g * factor)
        )
    }

    private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}

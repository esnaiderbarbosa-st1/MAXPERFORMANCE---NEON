package com.example.nutri.data

import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FitRecipeInfo
import com.example.nutri.models.FoodCategory
import com.example.nutri.models.FoodItem
import com.example.nutri.models.MacroTargets
import com.example.nutri.models.MealOption
import com.example.nutri.models.MealSlot
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.SupplementItem

/**
 * Catalogo offline oficial da Fase 1 do MAX NUTRI:
 * - Metas e planos completos de Esnaider (Seg-Sex Trabalho e Fim de Semana Casa)
 * - Metas e plano completo de Alyne
 * - Receita Fit (Cestinha de Pao com Frango e Ovo)
 * - Lista inicial de suplementos por perfil
 */
object NutriPlansCatalog {

    const val TAG_WHOLE_MILK_MUCARELA = "whole_milk_mucarela"
    const val TAG_WHOLE_MILK_PEANUT = "whole_milk_peanut"

    const val TAG_ALYNE_CARB_CUSCUZ = "alyne_carb_cuscuz"
    const val TAG_ALYNE_CARB_AVEIA = "alyne_carb_aveia"
    const val TAG_ALYNE_CARB_PAO = "alyne_carb_pao"

    val ESNAIDER_TARGETS = MacroTargets(
        calories = 1830,
        proteinG = 202.0,
        carbsG = 157.0,
        fatG = 44.0,
        waterMl = 3000
    )

    val ALYNE_TARGETS = MacroTargets(
        calories = 1315,
        proteinG = 130.0,
        carbsG = 120.0,
        fatG = 35.0,
        waterMl = 2500
    )

    fun targetsFor(profileId: NutriProfileId): MacroTargets = when (profileId) {
        NutriProfileId.ESNAIDER -> ESNAIDER_TARGETS
        NutriProfileId.ALYNE -> ALYNE_TARGETS
    }

    fun defaultSupplementsFor(profileId: NutriProfileId): List<SupplementItem> = when (profileId) {
        NutriProfileId.ESNAIDER -> listOf(
            SupplementItem(
                id = "sup_esn_termo_08",
                name = "Termogenico Abelhinha (1a dose)",
                dose = "1 capsula",
                timeLabel = "08:00",
                note = "Tomar apos o cafe da manha"
            ),
            SupplementItem(
                id = "sup_esn_termo_14",
                name = "Termogenico Abelhinha (2a dose)",
                dose = "1 capsula",
                timeLabel = "14:00",
                note = "Evitar apos 15:00 para preservar sono"
            ),
            SupplementItem(
                id = "sup_esn_core_pre",
                name = "Core Pre-Workout",
                dose = "1 scoop",
                timeLabel = "17:00",
                note = "Pre-treino (20 a 30 min antes)"
            ),
            SupplementItem(
                id = "sup_esn_glutamina",
                name = "Glutamina",
                dose = "5g",
                timeLabel = "17:00",
                note = "Opcional - nao altera macros"
            ),
            SupplementItem(
                id = "sup_esn_testo_black",
                name = "Testo Black",
                dose = "1 dose",
                timeLabel = "17:00",
                note = "Opcional - nao altera macros"
            ),
            SupplementItem(
                id = "sup_esn_creatina",
                name = "Creatina",
                dose = "5g",
                timeLabel = "18:45",
                note = "Uso diario continuo (inclusive FDS)"
            )
        )
        NutriProfileId.ALYNE -> listOf(
            SupplementItem(
                id = "sup_aly_creatina",
                name = "Creatina",
                dose = "3-5g",
                timeLabel = "18:45",
                note = "Uso diario continuo com agua ou refeicao"
            )
        )
    }

    private fun fitBasketRecipe(paoGrams: Int, frangoGrams: Int, mucarelaGrams: Int): FitRecipeInfo {
        val ingredients = buildList {
            add("${paoGrams}g de pao caseiro ou de forma (retire as cascas se preferir)")
            add("${frangoGrams}g de peito de frango cozido e desfiado temperado")
            add("1 ovo inteiro (50g)")
            if (mucarelaGrams > 0) {
                add("${mucarelaGrams}g de queijo mucarela ralado por cima")
            }
            add("Sal, oregano, cebolinha e pimenta-do-reino a gosto")
        }
        return FitRecipeInfo(
            id = "recipe_cestinha_fit",
            title = "Cestinha de Pao com Frango e Ovo",
            prepMinutes = 15,
            ingredientsSummary = ingredients,
            ovenInstructions = "Pre-aqueca o forno a 200 C por 5 minutos. Pressione o pao em forminha de silicone ou ramekin untado formando uma cestinha. Distribua o frango desfiado nas bordas, quebre o ovo no centro, tempere e finalize com a mucarela. Asse a 200 C por 15 a 18 minutos ate dourar e firmar a clara.",
            airFryerInstructions = "Pre-aqueca a Air Fryer a 180 C por 3 minutos. Molde o pao na forminha de silicone, adicione o frango desfiado temperado e quebre o ovo por cima (cubra com a mucarela se constar na porcao). Asse a 180 C por 10 a 12 minutos (8 a 10 min para gema cremosa).",
            chefTip = "Fure levemente a gema com um palito se preferir totalmente cozida e evite excesso de liquido no frango para manter a base crocante."
        )
    }

    fun mealPlanFor(
        profileId: NutriProfileId,
        routineMode: EffectiveRoutineMode
    ): List<MealSlot> = when (profileId) {
        NutriProfileId.ESNAIDER -> when (routineMode) {
            EffectiveRoutineMode.WORKDAY -> esnaiderWorkdayMeals()
            EffectiveRoutineMode.WEEKEND -> esnaiderWeekendMeals()
        }
        NutriProfileId.ALYNE -> alyneMeals()
    }

    /**
     * Esnaider Seg-Sex (Trabalho): 5 refeicoes (inclui Colacao 10:00 com Italac Whey 15g 250ml).
     * Soma Opcao 1: ~1.830 kcal | 202g Prot | 157g Carb | 44g Gord.
     */
    private fun esnaiderWorkdayMeals(): List<MealSlot> = listOf(
        MealSlot(
            id = "esn_cafe",
            timeLabel = "07:00",
            title = "Cafe da Manha",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Pao + Frango desfiado + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "esn_cafe_op1_frango",
                            name = "Peito de Frango desfiado",
                            grams = 95,
                            category = FoodCategory.PROTEIN,
                            calories = 151,
                            proteinG = 30.4,
                            carbsG = 0.0,
                            fatG = 2.4
                        ),
                        FoodItem(
                            id = "esn_cafe_op1_pao",
                            name = "Pao caseiro",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 156,
                            proteinG = 4.8,
                            carbsG = 30.0,
                            fatG = 1.8
                        ),
                        FoodItem(
                            id = "esn_cafe_op1_mucarela",
                            name = "Queijo Mucarela",
                            grams = 20,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 60,
                            proteinG = 4.4,
                            carbsG = 0.6,
                            fatG = 4.5,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_MUCARELA
                        ),
                        FoodItem(
                            id = "esn_cafe_op1_cafe",
                            name = "Cafe preto sem acucar",
                            grams = 150,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 0,
                            proteinG = 0.0,
                            carbsG = 0.0,
                            fatG = 0.0,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Cuscuz + Ovo + Frango desfiado",
                    items = listOf(
                        FoodItem(
                            id = "esn_cafe_op2_cuscuz",
                            name = "Cuscuz de milho cozido",
                            grams = 120,
                            category = FoodCategory.CARB,
                            calories = 136,
                            proteinG = 2.8,
                            carbsG = 30.0,
                            fatG = 0.7
                        ),
                        FoodItem(
                            id = "esn_cafe_op2_frango",
                            name = "Peito de Frango desfiado",
                            grams = 90,
                            category = FoodCategory.PROTEIN,
                            calories = 143,
                            proteinG = 28.8,
                            carbsG = 0.0,
                            fatG = 2.3
                        ),
                        FoodItem(
                            id = "esn_cafe_op2_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        ),
                        FoodItem(
                            id = "esn_cafe_op2_mucarela",
                            name = "Queijo Mucarela",
                            grams = 10,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 30,
                            proteinG = 2.2,
                            carbsG = 0.3,
                            fatG = 2.3,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_MUCARELA
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo",
                    items = listOf(
                        FoodItem(
                            id = "esn_cafe_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 156,
                            proteinG = 4.8,
                            carbsG = 30.0,
                            fatG = 1.8
                        ),
                        FoodItem(
                            id = "esn_cafe_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 85,
                            category = FoodCategory.PROTEIN,
                            calories = 135,
                            proteinG = 27.2,
                            carbsG = 0.0,
                            fatG = 2.1
                        ),
                        FoodItem(
                            id = "esn_cafe_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        ),
                        FoodItem(
                            id = "esn_cafe_op3_mucarela",
                            name = "Queijo Mucarela ralado",
                            grams = 10,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 30,
                            proteinG = 2.2,
                            carbsG = 0.3,
                            fatG = 2.3,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_MUCARELA
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 60, frangoGrams = 85, mucarelaGrams = 10)
                )
            )
        ),
        MealSlot(
            id = "esn_colacao",
            timeLabel = "10:00",
            title = "Colacao (Trabalho)",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Bebida Lactea Italac Whey 15g (250 ml)",
                    items = listOf(
                        FoodItem(
                            id = "esn_colacao_op1_italac",
                            name = "Bebida Lactea Italac Whey 15g",
                            grams = 250,
                            unitLabel = "ml",
                            category = FoodCategory.PROTEIN,
                            calories = 140,
                            proteinG = 15.0,
                            carbsG = 16.0,
                            fatG = 2.0
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Whey Protein + Banana Prata",
                    items = listOf(
                        FoodItem(
                            id = "esn_colacao_op2_whey",
                            name = "Whey Protein Concentrado",
                            grams = 20,
                            category = FoodCategory.PROTEIN,
                            calories = 80,
                            proteinG = 16.0,
                            carbsG = 2.0,
                            fatG = 1.1
                        ),
                        FoodItem(
                            id = "esn_colacao_op2_banana",
                            name = "Banana prata",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 54,
                            proteinG = 0.7,
                            carbsG = 13.8,
                            fatG = 0.1
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "esn_almoco",
            timeLabel = "12:30",
            title = "Almoco",
            supportsRiceSplit = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Peito de Frango + Arroz + Feijao + Salada",
                    items = listOf(
                        FoodItem(
                            id = "esn_alm_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 185,
                            category = FoodCategory.PROTEIN,
                            calories = 294,
                            proteinG = 59.2,
                            carbsG = 0.0,
                            fatG = 4.6
                        ),
                        FoodItem(
                            id = "esn_alm_op1_arroz",
                            name = "Arroz branco cozido",
                            grams = 200,
                            category = FoodCategory.CARB,
                            calories = 256,
                            proteinG = 5.0,
                            carbsG = 56.0,
                            fatG = 0.6,
                            isRiceForSplit = true
                        ),
                        FoodItem(
                            id = "esn_alm_op1_feijao",
                            name = "Feijao carioca cozido",
                            grams = 80,
                            category = FoodCategory.CARB,
                            calories = 61,
                            proteinG = 3.8,
                            carbsG = 11.2,
                            fatG = 0.4
                        ),
                        FoodItem(
                            id = "esn_alm_op1_azeite",
                            name = "Salada verde + Azeite extra virgem",
                            grams = 5,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 45,
                            proteinG = 0.0,
                            carbsG = 2.0,
                            fatG = 4.5,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Patinho grelhado + Arroz + Feijao + Legumes",
                    items = listOf(
                        FoodItem(
                            id = "esn_alm_op2_patinho",
                            name = "Patinho ou Musculo magro grelhado",
                            grams = 190,
                            category = FoodCategory.PROTEIN,
                            calories = 323,
                            proteinG = 57.0,
                            carbsG = 0.0,
                            fatG = 9.5
                        ),
                        FoodItem(
                            id = "esn_alm_op2_arroz",
                            name = "Arroz branco cozido",
                            grams = 200,
                            category = FoodCategory.CARB,
                            calories = 256,
                            proteinG = 5.0,
                            carbsG = 56.0,
                            fatG = 0.6,
                            isRiceForSplit = true
                        ),
                        FoodItem(
                            id = "esn_alm_op2_feijao",
                            name = "Feijao carioca cozido",
                            grams = 80,
                            category = FoodCategory.CARB,
                            calories = 61,
                            proteinG = 3.8,
                            carbsG = 11.2,
                            fatG = 0.4
                        ),
                        FoodItem(
                            id = "esn_alm_op2_legumes",
                            name = "Legumes no vapor (sem oleo)",
                            grams = 100,
                            category = FoodCategory.FREE,
                            calories = 25,
                            proteinG = 1.0,
                            carbsG = 5.0,
                            fatG = 0.2,
                            isSubstitutable = false
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "esn_lanche",
            timeLabel = "16:00",
            title = "Lanche da Tarde (Pre-Treino)",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Whey + Aveia + Pasta de Amendoim",
                    items = listOf(
                        FoodItem(
                            id = "esn_lan_op1_whey",
                            name = "Whey Protein Concentrado",
                            grams = 35,
                            category = FoodCategory.PROTEIN,
                            calories = 140,
                            proteinG = 28.0,
                            carbsG = 3.5,
                            fatG = 2.0
                        ),
                        FoodItem(
                            id = "esn_lan_op1_aveia",
                            name = "Aveia em flocos",
                            grams = 30,
                            category = FoodCategory.CARB,
                            calories = 114,
                            proteinG = 4.2,
                            carbsG = 17.5,
                            fatG = 2.2
                        ),
                        FoodItem(
                            id = "esn_lan_op1_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 20,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 120,
                            proteinG = 5.3,
                            carbsG = 4.0,
                            fatG = 10.0,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_PEANUT
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Tapioca + Frango desfiado + Pasta de Amendoim",
                    items = listOf(
                        FoodItem(
                            id = "esn_lan_op2_tapioca",
                            name = "Goma de Tapioca hidratada",
                            grams = 35,
                            category = FoodCategory.CARB,
                            calories = 117,
                            proteinG = 0.4,
                            carbsG = 28.8,
                            fatG = 0.1
                        ),
                        FoodItem(
                            id = "esn_lan_op2_frango",
                            name = "Peito de Frango desfiado",
                            grams = 100,
                            category = FoodCategory.PROTEIN,
                            calories = 159,
                            proteinG = 32.0,
                            carbsG = 0.0,
                            fatG = 2.5
                        ),
                        FoodItem(
                            id = "esn_lan_op2_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 90,
                            proteinG = 4.0,
                            carbsG = 3.0,
                            fatG = 7.5,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_PEANUT
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "esn_jantar",
            timeLabel = "20:00",
            title = "Jantar (Pos-Treino)",
            isDinnerRiceReceiver = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Peito de Frango + Arroz + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "esn_jan_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 120,
                            category = FoodCategory.PROTEIN,
                            calories = 191,
                            proteinG = 38.4,
                            carbsG = 0.0,
                            fatG = 3.0
                        ),
                        FoodItem(
                            id = "esn_jan_op1_arroz",
                            name = "Arroz branco cozido",
                            grams = 55,
                            category = FoodCategory.CARB,
                            calories = 70,
                            proteinG = 1.4,
                            carbsG = 15.4,
                            fatG = 0.2
                        ),
                        FoodItem(
                            id = "esn_jan_op1_mucarela",
                            name = "Queijo Mucarela",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 45,
                            proteinG = 3.3,
                            carbsG = 0.5,
                            fatG = 3.4
                        ),
                        FoodItem(
                            id = "esn_jan_op1_legumes",
                            name = "Salada e legumes assados",
                            grams = 100,
                            category = FoodCategory.FREE,
                            calories = 15,
                            proteinG = 0.8,
                            carbsG = 2.5,
                            fatG = 0.2,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Tilapia grelhada + Batata cozida + Azeite",
                    items = listOf(
                        FoodItem(
                            id = "esn_jan_op2_tilapia",
                            name = "Tilapia ou Merluza grelhada",
                            grams = 160,
                            category = FoodCategory.PROTEIN,
                            calories = 205,
                            proteinG = 41.6,
                            carbsG = 0.0,
                            fatG = 4.3
                        ),
                        FoodItem(
                            id = "esn_jan_op2_batata",
                            name = "Batata inglesa cozida",
                            grams = 100,
                            category = FoodCategory.CARB,
                            calories = 86,
                            proteinG = 1.8,
                            carbsG = 20.0,
                            fatG = 0.1
                        ),
                        FoodItem(
                            id = "esn_jan_op2_azeite",
                            name = "Azeite extra virgem",
                            grams = 5,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 45,
                            proteinG = 0.0,
                            carbsG = 0.0,
                            fatG = 5.0,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo",
                    items = listOf(
                        FoodItem(
                            id = "esn_jan_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 40,
                            category = FoodCategory.CARB,
                            calories = 104,
                            proteinG = 3.2,
                            carbsG = 20.0,
                            fatG = 1.2
                        ),
                        FoodItem(
                            id = "esn_jan_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 105,
                            category = FoodCategory.PROTEIN,
                            calories = 167,
                            proteinG = 33.6,
                            carbsG = 0.0,
                            fatG = 2.6
                        ),
                        FoodItem(
                            id = "esn_jan_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 40, frangoGrams = 105, mucarelaGrams = 0)
                )
            )
        )
    )

    /**
     * Esnaider Fim de Semana (Casa): 4 refeicoes (sem Colacao das 10:00), porcoes ajustadas
     * para preservar a meta diaria de 1.830 kcal | 202g Prot | 157g Carb | 44g Gord.
     */
    private fun esnaiderWeekendMeals(): List<MealSlot> = listOf(
        MealSlot(
            id = "esn_fds_cafe",
            timeLabel = "08:30",
            title = "Cafe da Manha (Casa)",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Pao + Frango desfiado + Ovo + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_cafe_op1_frango",
                            name = "Peito de Frango desfiado",
                            grams = 105,
                            category = FoodCategory.PROTEIN,
                            calories = 167,
                            proteinG = 33.6,
                            carbsG = 0.0,
                            fatG = 2.6
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op1_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op1_pao",
                            name = "Pao caseiro",
                            grams = 75,
                            category = FoodCategory.CARB,
                            calories = 195,
                            proteinG = 6.0,
                            carbsG = 37.5,
                            fatG = 2.3
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op1_mucarela",
                            name = "Queijo Mucarela",
                            grams = 20,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 60,
                            proteinG = 4.4,
                            carbsG = 0.6,
                            fatG = 4.5,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_MUCARELA
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Cuscuz + Frango desfiado + 2 Ovos",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_cafe_op2_cuscuz",
                            name = "Cuscuz de milho cozido",
                            grams = 150,
                            category = FoodCategory.CARB,
                            calories = 170,
                            proteinG = 3.5,
                            carbsG = 37.5,
                            fatG = 0.9
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op2_frango",
                            name = "Peito de Frango desfiado",
                            grams = 105,
                            category = FoodCategory.PROTEIN,
                            calories = 167,
                            proteinG = 33.6,
                            carbsG = 0.0,
                            fatG = 2.6
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op2_ovos",
                            name = "Ovos inteiros (2 un)",
                            grams = 100,
                            category = FoodCategory.PROTEIN,
                            calories = 143,
                            proteinG = 12.6,
                            carbsG = 1.0,
                            fatG = 9.5
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo (Reforcada)",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_cafe_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 75,
                            category = FoodCategory.CARB,
                            calories = 195,
                            proteinG = 6.0,
                            carbsG = 37.5,
                            fatG = 2.3
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 110,
                            category = FoodCategory.PROTEIN,
                            calories = 175,
                            proteinG = 35.2,
                            carbsG = 0.0,
                            fatG = 2.8
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        ),
                        FoodItem(
                            id = "esn_fds_cafe_op3_mucarela",
                            name = "Queijo Mucarela ralado",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 45,
                            proteinG = 3.3,
                            carbsG = 0.5,
                            fatG = 3.4,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_MUCARELA
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 75, frangoGrams = 110, mucarelaGrams = 15)
                )
            )
        ),
        MealSlot(
            id = "esn_fds_almoco",
            timeLabel = "13:00",
            title = "Almoco (Casa)",
            supportsRiceSplit = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Peito de Frango + Arroz + Feijao + Salada",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_alm_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 200,
                            category = FoodCategory.PROTEIN,
                            calories = 318,
                            proteinG = 64.0,
                            carbsG = 0.0,
                            fatG = 5.0
                        ),
                        FoodItem(
                            id = "esn_fds_alm_op1_arroz",
                            name = "Arroz branco cozido",
                            grams = 220,
                            category = FoodCategory.CARB,
                            calories = 282,
                            proteinG = 5.5,
                            carbsG = 61.6,
                            fatG = 0.7,
                            isRiceForSplit = true
                        ),
                        FoodItem(
                            id = "esn_fds_alm_op1_feijao",
                            name = "Feijao carioca cozido",
                            grams = 90,
                            category = FoodCategory.CARB,
                            calories = 68,
                            proteinG = 4.3,
                            carbsG = 12.6,
                            fatG = 0.5
                        ),
                        FoodItem(
                            id = "esn_fds_alm_op1_azeite",
                            name = "Salada verde + Azeite extra virgem",
                            grams = 4,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 36,
                            proteinG = 0.0,
                            carbsG = 2.0,
                            fatG = 3.6,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Bife de Pa ou Patinho + Arroz + Feijao",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_alm_op2_patinho",
                            name = "Patinho ou Musculo magro grelhado",
                            grams = 210,
                            category = FoodCategory.PROTEIN,
                            calories = 357,
                            proteinG = 63.0,
                            carbsG = 0.0,
                            fatG = 10.5
                        ),
                        FoodItem(
                            id = "esn_fds_alm_op2_arroz",
                            name = "Arroz branco cozido",
                            grams = 220,
                            category = FoodCategory.CARB,
                            calories = 282,
                            proteinG = 5.5,
                            carbsG = 61.6,
                            fatG = 0.7,
                            isRiceForSplit = true
                        ),
                        FoodItem(
                            id = "esn_fds_alm_op2_feijao",
                            name = "Feijao carioca cozido",
                            grams = 90,
                            category = FoodCategory.CARB,
                            calories = 68,
                            proteinG = 4.3,
                            carbsG = 12.6,
                            fatG = 0.5
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "esn_fds_lanche",
            timeLabel = "16:30",
            title = "Lanche da Tarde",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Whey + Aveia + Pasta de Amendoim",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_lan_op1_whey",
                            name = "Whey Protein Concentrado",
                            grams = 40,
                            category = FoodCategory.PROTEIN,
                            calories = 160,
                            proteinG = 32.0,
                            carbsG = 4.0,
                            fatG = 2.3
                        ),
                        FoodItem(
                            id = "esn_fds_lan_op1_aveia",
                            name = "Aveia em flocos",
                            grams = 35,
                            category = FoodCategory.CARB,
                            calories = 133,
                            proteinG = 4.9,
                            carbsG = 20.4,
                            fatG = 2.6
                        ),
                        FoodItem(
                            id = "esn_fds_lan_op1_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 90,
                            proteinG = 4.0,
                            carbsG = 3.0,
                            fatG = 7.5,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_PEANUT
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Tapioca + Atum ao Natural",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_lan_op2_tapioca",
                            name = "Goma de Tapioca hidratada",
                            grams = 35,
                            category = FoodCategory.CARB,
                            calories = 117,
                            proteinG = 0.4,
                            carbsG = 28.8,
                            fatG = 0.1
                        ),
                        FoodItem(
                            id = "esn_fds_lan_op2_atum",
                            name = "Atum solido ao natural (drenado)",
                            grams = 140,
                            category = FoodCategory.PROTEIN,
                            calories = 162,
                            proteinG = 35.7,
                            carbsG = 0.0,
                            fatG = 1.4
                        ),
                        FoodItem(
                            id = "esn_fds_lan_op2_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 90,
                            proteinG = 4.0,
                            carbsG = 3.0,
                            fatG = 7.5,
                            wholeMilkDiscountTag = TAG_WHOLE_MILK_PEANUT
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "esn_fds_jantar",
            timeLabel = "20:30",
            title = "Jantar (Casa)",
            isDinnerRiceReceiver = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Peito de Frango + Arroz + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_jan_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 115,
                            category = FoodCategory.PROTEIN,
                            calories = 183,
                            proteinG = 36.8,
                            carbsG = 0.0,
                            fatG = 2.9
                        ),
                        FoodItem(
                            id = "esn_fds_jan_op1_arroz",
                            name = "Arroz branco cozido",
                            grams = 55,
                            category = FoodCategory.CARB,
                            calories = 70,
                            proteinG = 1.4,
                            carbsG = 15.4,
                            fatG = 0.2
                        ),
                        FoodItem(
                            id = "esn_fds_jan_op1_mucarela",
                            name = "Queijo Mucarela",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 45,
                            proteinG = 3.3,
                            carbsG = 0.5,
                            fatG = 3.4
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Tilapia grelhada + Mandioca cozida",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_jan_op2_tilapia",
                            name = "Tilapia ou Merluza grelhada",
                            grams = 155,
                            category = FoodCategory.PROTEIN,
                            calories = 198,
                            proteinG = 40.3,
                            carbsG = 0.0,
                            fatG = 4.2
                        ),
                        FoodItem(
                            id = "esn_fds_jan_op2_mandioca",
                            name = "Mandioca cozida",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 75,
                            proteinG = 0.4,
                            carbsG = 18.1,
                            fatG = 0.2
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo",
                    items = listOf(
                        FoodItem(
                            id = "esn_fds_jan_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 40,
                            category = FoodCategory.CARB,
                            calories = 104,
                            proteinG = 3.2,
                            carbsG = 20.0,
                            fatG = 1.2
                        ),
                        FoodItem(
                            id = "esn_fds_jan_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 100,
                            category = FoodCategory.PROTEIN,
                            calories = 159,
                            proteinG = 32.0,
                            carbsG = 0.0,
                            fatG = 2.5
                        ),
                        FoodItem(
                            id = "esn_fds_jan_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 40, frangoGrams = 100, mucarelaGrams = 0)
                )
            )
        )
    )

    /**
     * Alyne: meta diaria 1.315 kcal | 130g Prot | 120g Carb | 35g Gord | 2.500 ml agua.
     * Cafe da Manha e Jantar suportam interruptor rapido "Cafe c/ 20g de Leite em Po Desnatado".
     */
    private fun alyneMeals(): List<MealSlot> = listOf(
        MealSlot(
            id = "aly_cafe",
            timeLabel = "07:30",
            title = "Cafe da Manha",
            supportsAlyneCoffeeToggle = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Cuscuz + 2 Ovos + Frango desfiado",
                    items = listOf(
                        FoodItem(
                            id = "aly_cafe_op1_cuscuz",
                            name = "Cuscuz de milho cozido",
                            grams = 100,
                            category = FoodCategory.CARB,
                            calories = 113,
                            proteinG = 2.3,
                            carbsG = 25.0,
                            fatG = 0.6,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_CUSCUZ
                        ),
                        FoodItem(
                            id = "aly_cafe_op1_ovos",
                            name = "Ovos inteiros (2 un)",
                            grams = 100,
                            category = FoodCategory.PROTEIN,
                            calories = 143,
                            proteinG = 12.6,
                            carbsG = 1.0,
                            fatG = 9.5
                        ),
                        FoodItem(
                            id = "aly_cafe_op1_frango",
                            name = "Peito de Frango desfiado",
                            grams = 40,
                            category = FoodCategory.PROTEIN,
                            calories = 64,
                            proteinG = 12.8,
                            carbsG = 0.0,
                            fatG = 1.0
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Mingau de Aveia + Whey + Pasta de Amendoim",
                    items = listOf(
                        FoodItem(
                            id = "aly_cafe_op2_aveia",
                            name = "Aveia em flocos",
                            grams = 40,
                            category = FoodCategory.CARB,
                            calories = 152,
                            proteinG = 5.6,
                            carbsG = 23.3,
                            fatG = 2.9,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_AVEIA
                        ),
                        FoodItem(
                            id = "aly_cafe_op2_whey",
                            name = "Whey Protein Concentrado",
                            grams = 25,
                            category = FoodCategory.PROTEIN,
                            calories = 100,
                            proteinG = 20.0,
                            carbsG = 2.5,
                            fatG = 1.4
                        ),
                        FoodItem(
                            id = "aly_cafe_op2_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 10,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 60,
                            proteinG = 2.7,
                            carbsG = 2.0,
                            fatG = 5.0
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo",
                    items = listOf(
                        FoodItem(
                            id = "aly_cafe_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 50,
                            category = FoodCategory.CARB,
                            calories = 130,
                            proteinG = 4.0,
                            carbsG = 25.0,
                            fatG = 1.5,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_PAO
                        ),
                        FoodItem(
                            id = "aly_cafe_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 60,
                            category = FoodCategory.PROTEIN,
                            calories = 95,
                            proteinG = 19.2,
                            carbsG = 0.0,
                            fatG = 1.5
                        ),
                        FoodItem(
                            id = "aly_cafe_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 50, frangoGrams = 60, mucarelaGrams = 0)
                )
            )
        ),
        MealSlot(
            id = "aly_almoco",
            timeLabel = "12:30",
            title = "Almoco",
            supportsRiceSplit = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Peito de Frango + Arroz + Feijao + Salada",
                    items = listOf(
                        FoodItem(
                            id = "aly_alm_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 125,
                            category = FoodCategory.PROTEIN,
                            calories = 199,
                            proteinG = 40.0,
                            carbsG = 0.0,
                            fatG = 3.1
                        ),
                        FoodItem(
                            id = "aly_alm_op1_arroz",
                            name = "Arroz branco cozido",
                            grams = 140,
                            category = FoodCategory.CARB,
                            calories = 179,
                            proteinG = 3.5,
                            carbsG = 39.2,
                            fatG = 0.4,
                            isRiceForSplit = true
                        ),
                        FoodItem(
                            id = "aly_alm_op1_feijao",
                            name = "Feijao carioca cozido",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 46,
                            proteinG = 2.9,
                            carbsG = 8.4,
                            fatG = 0.3
                        ),
                        FoodItem(
                            id = "aly_alm_op1_azeite",
                            name = "Salada verde + Azeite extra virgem",
                            grams = 5,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 45,
                            proteinG = 0.0,
                            carbsG = 1.0,
                            fatG = 4.5,
                            isSubstitutable = false
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Tilapia grelhada + Batata cozida + Feijao",
                    items = listOf(
                        FoodItem(
                            id = "aly_alm_op2_tilapia",
                            name = "Tilapia ou Merluza grelhada",
                            grams = 155,
                            category = FoodCategory.PROTEIN,
                            calories = 198,
                            proteinG = 40.3,
                            carbsG = 0.0,
                            fatG = 4.2
                        ),
                        FoodItem(
                            id = "aly_alm_op2_batata",
                            name = "Batata inglesa cozida",
                            grams = 190,
                            category = FoodCategory.CARB,
                            calories = 163,
                            proteinG = 3.4,
                            carbsG = 38.0,
                            fatG = 0.2
                        ),
                        FoodItem(
                            id = "aly_alm_op2_feijao",
                            name = "Feijao carioca cozido",
                            grams = 60,
                            category = FoodCategory.CARB,
                            calories = 46,
                            proteinG = 2.9,
                            carbsG = 8.4,
                            fatG = 0.3
                        ),
                        FoodItem(
                            id = "aly_alm_op2_azeite",
                            name = "Azeite extra virgem",
                            grams = 5,
                            unitLabel = "ml",
                            category = FoodCategory.FREE,
                            calories = 45,
                            proteinG = 0.0,
                            carbsG = 0.0,
                            fatG = 5.0,
                            isSubstitutable = false
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "aly_lanche",
            timeLabel = "16:00",
            title = "Lanche da Tarde",
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Whey + Banana Prata + Pasta de Amendoim",
                    items = listOf(
                        FoodItem(
                            id = "aly_lan_op1_whey",
                            name = "Whey Protein Concentrado",
                            grams = 25,
                            category = FoodCategory.PROTEIN,
                            calories = 100,
                            proteinG = 20.0,
                            carbsG = 2.5,
                            fatG = 1.4
                        ),
                        FoodItem(
                            id = "aly_lan_op1_banana",
                            name = "Banana prata",
                            grams = 65,
                            category = FoodCategory.CARB,
                            calories = 59,
                            proteinG = 0.8,
                            carbsG = 15.0,
                            fatG = 0.1
                        ),
                        FoodItem(
                            id = "aly_lan_op1_pasta",
                            name = "Pasta de Amendoim integral",
                            grams = 10,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 60,
                            proteinG = 2.7,
                            carbsG = 2.0,
                            fatG = 5.0
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Bebida Lactea Whey 15g + Ovo cozido",
                    items = listOf(
                        FoodItem(
                            id = "aly_lan_op2_italac",
                            name = "Bebida Lactea Italac Whey 15g",
                            grams = 250,
                            unitLabel = "ml",
                            category = FoodCategory.PROTEIN,
                            calories = 140,
                            proteinG = 15.0,
                            carbsG = 16.0,
                            fatG = 2.0
                        ),
                        FoodItem(
                            id = "aly_lan_op2_ovo",
                            name = "Ovo inteiro cozido (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        )
                    )
                )
            )
        ),
        MealSlot(
            id = "aly_jantar",
            timeLabel = "19:30",
            title = "Jantar",
            supportsAlyneCoffeeToggle = true,
            isDinnerRiceReceiver = true,
            options = listOf(
                MealOption(
                    index = 0,
                    label = "Opcao 1",
                    subtitle = "Pao + Frango grelhado + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "aly_jan_op1_pao",
                            name = "Pao caseiro",
                            grams = 50,
                            category = FoodCategory.CARB,
                            calories = 130,
                            proteinG = 4.0,
                            carbsG = 25.0,
                            fatG = 1.5,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_PAO
                        ),
                        FoodItem(
                            id = "aly_jan_op1_frango",
                            name = "Peito de Frango grelhado",
                            grams = 80,
                            category = FoodCategory.PROTEIN,
                            calories = 127,
                            proteinG = 25.6,
                            carbsG = 0.0,
                            fatG = 2.0
                        ),
                        FoodItem(
                            id = "aly_jan_op1_mucarela",
                            name = "Queijo Mucarela",
                            grams = 20,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 60,
                            proteinG = 4.4,
                            carbsG = 0.6,
                            fatG = 4.5
                        )
                    )
                ),
                MealOption(
                    index = 1,
                    label = "Opcao 2",
                    subtitle = "Cuscuz + Patinho moido + Mucarela",
                    items = listOf(
                        FoodItem(
                            id = "aly_jan_op2_cuscuz",
                            name = "Cuscuz de milho cozido",
                            grams = 100,
                            category = FoodCategory.CARB,
                            calories = 113,
                            proteinG = 2.3,
                            carbsG = 25.0,
                            fatG = 0.6,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_CUSCUZ
                        ),
                        FoodItem(
                            id = "aly_jan_op2_patinho",
                            name = "Patinho ou Musculo magro grelhado",
                            grams = 90,
                            category = FoodCategory.PROTEIN,
                            calories = 153,
                            proteinG = 27.0,
                            carbsG = 0.0,
                            fatG = 4.5
                        ),
                        FoodItem(
                            id = "aly_jan_op2_mucarela",
                            name = "Queijo Mucarela",
                            grams = 15,
                            category = FoodCategory.FAT_DAIRY,
                            calories = 45,
                            proteinG = 3.3,
                            carbsG = 0.5,
                            fatG = 3.4
                        )
                    )
                ),
                MealOption(
                    index = 2,
                    label = "Opcao 3 (Receita Fit)",
                    subtitle = "Cestinha de Pao com Frango e Ovo",
                    items = listOf(
                        FoodItem(
                            id = "aly_jan_op3_pao",
                            name = "Pao caseiro para cestinha",
                            grams = 50,
                            category = FoodCategory.CARB,
                            calories = 130,
                            proteinG = 4.0,
                            carbsG = 25.0,
                            fatG = 1.5,
                            alyneCoffeeCarbTag = TAG_ALYNE_CARB_PAO
                        ),
                        FoodItem(
                            id = "aly_jan_op3_frango",
                            name = "Peito de Frango desfiado temperado",
                            grams = 70,
                            category = FoodCategory.PROTEIN,
                            calories = 111,
                            proteinG = 22.4,
                            carbsG = 0.0,
                            fatG = 1.8
                        ),
                        FoodItem(
                            id = "aly_jan_op3_ovo",
                            name = "Ovo inteiro (1 un)",
                            grams = 50,
                            category = FoodCategory.PROTEIN,
                            calories = 72,
                            proteinG = 6.3,
                            carbsG = 0.5,
                            fatG = 4.8
                        )
                    ),
                    recipe = fitBasketRecipe(paoGrams = 50, frangoGrams = 70, mucarelaGrams = 0)
                )
            )
        )
    )
}

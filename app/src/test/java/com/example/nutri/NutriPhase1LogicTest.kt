package com.example.nutri

import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriPlansCatalog
import com.example.nutri.data.NutriSubstitutionTable
import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FoodCategory
import com.example.nutri.models.FoodItem
import com.example.nutri.models.MealOption
import com.example.nutri.models.MealSlot
import com.example.nutri.models.MacroTotals
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.repository.NutriRepository
import com.example.nutri.viewmodel.NutriViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Calendar

class NutriPhase1LogicTest {

    private fun fixedCalendar(year: Int, monthZeroBased: Int, day: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
    }

    private fun dummyMeal(id: String, kcal: Int, p: Double, c: Double, g: Double, completed: Boolean): ResolvedMeal {
        val food = FoodItem(
            id = "${id}_food",
            name = "Item $id",
            grams = 100,
            category = FoodCategory.PROTEIN,
            calories = kcal,
            proteinG = p,
            carbsG = c,
            fatG = g
        )
        val option = MealOption(index = 0, label = "Opcao 1", subtitle = "", items = listOf(food))
        val slot = MealSlot(id = id, timeLabel = "12:00", title = "Refeicao $id", options = listOf(option))
        return ResolvedMeal(
            slot = slot,
            selectedOptionIndex = 0,
            selectedOption = option,
            resolvedItems = listOf(food),
            totals = MacroTotals(kcal, p, c, g),
            isCompleted = completed,
            hasSubstitutions = false,
            adjustmentBadges = emptyList()
        )
    }

    @Test
    fun dailyBalanceAndFat80PercentAlert_esnaiderAndAlyne() {
        // Esnaider: teto 44.0g -> 80% = 35.2g
        val esnBelow = NutriCalculator.calculateDailyBalance(
            profileId = NutriProfileId.ESNAIDER,
            resolvedMeals = listOf(dummyMeal("m1", 1200, 140.0, 100.0, 35.1, completed = true)),
            waterMl = 1500
        )
        assertFalse("Esnaider abaixo de 35.2g nao deve acionar alerta ambar", esnBelow.isFatAmberAlertActive)
        assertEquals(1830 - 1200, esnBelow.remainingCalories)

        val esnAtThreshold = NutriCalculator.calculateDailyBalance(
            profileId = NutriProfileId.ESNAIDER,
            resolvedMeals = listOf(dummyMeal("m1", 1450, 160.0, 120.0, 35.2, completed = true)),
            waterMl = 2000
        )
        assertTrue("Esnaider em 35.2g (80% de 44g) deve acionar alerta ambar", esnAtThreshold.isFatAmberAlertActive)

        // Alyne: teto 35.0g -> 80% = 28.0g
        val alyBelow = NutriCalculator.calculateDailyBalance(
            profileId = NutriProfileId.ALYNE,
            resolvedMeals = listOf(dummyMeal("a1", 900, 95.0, 80.0, 27.9, completed = true)),
            waterMl = 1250
        )
        assertFalse("Alyne abaixo de 28.0g nao deve acionar alerta ambar", alyBelow.isFatAmberAlertActive)
        assertEquals(1315 - 900, alyBelow.remainingCalories)

        val alyAtThreshold = NutriCalculator.calculateDailyBalance(
            profileId = NutriProfileId.ALYNE,
            resolvedMeals = listOf(dummyMeal("a1", 1050, 100.0, 90.0, 28.0, completed = true)),
            waterMl = 2500
        )
        assertTrue("Alyne em 28.0g (80% de 35g) deve acionar alerta ambar", alyAtThreshold.isFatAmberAlertActive)
    }

    @Test
    fun esnaiderWorkdayVsWeekendSwitch_andWholeMilkPowderDiscount() {
        // 2026-11-30 e segunda-feira (WORKDAY)
        assertEquals(
            EffectiveRoutineMode.WORKDAY,
            NutriCalculator.resolveRoutineMode(RoutineModeOverride.AUTO, Calendar.MONDAY)
        )
        assertEquals(
            EffectiveRoutineMode.WEEKEND,
            NutriCalculator.resolveRoutineMode(RoutineModeOverride.AUTO, Calendar.SATURDAY)
        )
        assertEquals(
            EffectiveRoutineMode.WEEKEND,
            NutriCalculator.resolveRoutineMode(RoutineModeOverride.WEEKEND, Calendar.WEDNESDAY)
        )

        val workdayMeals = NutriCalculator.resolveMeals(
            profileId = NutriProfileId.ESNAIDER,
            routineMode = EffectiveRoutineMode.WORKDAY,
            config = NutriProfileConfig(NutriProfileId.ESNAIDER),
            log = DailyNutriLog("2026-11-30", NutriProfileId.ESNAIDER)
        )
        assertEquals(5, workdayMeals.size)
        val colacao = workdayMeals.find { it.slot.id == "esn_colacao" }
        assertNotNull("Seg-Sex deve incluir a Colacao das 10:00", colacao)
        assertEquals("10:00", colacao!!.slot.timeLabel)
        assertTrue(colacao.resolvedItems.any { it.name.contains("Italac Whey 15g") && it.grams == 250 })

        val weekendMeals = NutriCalculator.resolveMeals(
            profileId = NutriProfileId.ESNAIDER,
            routineMode = EffectiveRoutineMode.WEEKEND,
            config = NutriProfileConfig(NutriProfileId.ESNAIDER),
            log = DailyNutriLog("2026-12-05", NutriProfileId.ESNAIDER, routineSnapshot = EffectiveRoutineMode.WEEKEND)
        )
        assertEquals(4, weekendMeals.size)
        assertTrue("Fim de Semana nao deve conter Colacao das 10:00", weekendMeals.none { it.slot.id == "esn_colacao" })

        // Chave "Leite em Po Integral aberto" deve adicionar 20g leite no cafe e descontar mucarela e pasta de amendoim
        val withWholeMilk = NutriCalculator.resolveMeals(
            profileId = NutriProfileId.ESNAIDER,
            routineMode = EffectiveRoutineMode.WORKDAY,
            config = NutriProfileConfig(NutriProfileId.ESNAIDER, wholeMilkPowderOpen = true),
            log = DailyNutriLog("2026-11-30", NutriProfileId.ESNAIDER)
        )
        val cafeBase = workdayMeals.first { it.slot.id == "esn_cafe" }
        val cafeWhole = withWholeMilk.first { it.slot.id == "esn_cafe" }
        val lancheBase = workdayMeals.first { it.slot.id == "esn_lanche" }
        val lancheWhole = withWholeMilk.first { it.slot.id == "esn_lanche" }

        assertTrue(cafeWhole.resolvedItems.any { it.name.contains("Leite em Po Integral") && it.grams == 20 })
        val mucarelaBase = cafeBase.resolvedItems.first { it.id == "esn_cafe_op1_mucarela" }.grams
        val mucarelaDiscounted = cafeWhole.resolvedItems.first { it.id == "esn_cafe_op1_mucarela" }.grams
        assertTrue("Mucarela deve ser reduzida quando Leite Integral esta aberto", mucarelaDiscounted < mucarelaBase)

        val pastaBase = lancheBase.resolvedItems.first { it.id == "esn_lan_op1_pasta" }.grams
        val pastaDiscounted = lancheWhole.resolvedItems.first { it.id == "esn_lan_op1_pasta" }.grams
        assertTrue("Pasta de amendoim deve ser reduzida quando Leite Integral esta aberto", pastaDiscounted < pastaBase)
    }

    @Test
    fun alyneSkimMilkCoffeeToggle_reducesCuscuzAveiaAndPaoProportionally() {
        val baseConfig = NutriProfileConfig(NutriProfileId.ALYNE)

        // 1. Cafe Opcao 1 (Cuscuz 100g -> 60g) + Jantar Opcao 1 (Pao 50g -> 30g)
        val logOff = DailyNutriLog("2026-11-30", NutriProfileId.ALYNE)
        val logOn = logOff.copy(
            alyneBreakfastSkimMilkCoffee = true,
            alyneDinnerSkimMilkCoffee = true
        )

        val mealsOff = NutriCalculator.resolveMeals(NutriProfileId.ALYNE, EffectiveRoutineMode.WORKDAY, baseConfig, logOff)
        val mealsOn = NutriCalculator.resolveMeals(NutriProfileId.ALYNE, EffectiveRoutineMode.WORKDAY, baseConfig, logOn)

        val cafeOff = mealsOff.first { it.slot.id == "aly_cafe" }
        val cafeOn = mealsOn.first { it.slot.id == "aly_cafe" }
        val cuscuzOff = cafeOff.resolvedItems.first { it.id == "aly_cafe_op1_cuscuz" }.grams
        val cuscuzOn = cafeOn.resolvedItems.first { it.id == "aly_cafe_op1_cuscuz" }.grams
        assertEquals(100, cuscuzOff)
        assertEquals(60, cuscuzOn)
        assertTrue(cafeOn.resolvedItems.any { it.name.contains("Leite em Po Desnatado") && it.grams == 20 })

        val jantarOff = mealsOff.first { it.slot.id == "aly_jantar" }
        val jantarOn = mealsOn.first { it.slot.id == "aly_jantar" }
        val paoOff = jantarOff.resolvedItems.first { it.id == "aly_jan_op1_pao" }.grams
        val paoOn = jantarOn.resolvedItems.first { it.id == "aly_jan_op1_pao" }.grams
        assertEquals(50, paoOff)
        assertEquals(30, paoOn)
        assertTrue(jantarOn.resolvedItems.any { it.name.contains("Leite em Po Desnatado") && it.grams == 20 })

        // 2. Cafe Opcao 2 (Aveia 40g -> 22g)
        val logAveiaOn = logOn.copy(selectedOptionByMealId = mapOf("aly_cafe" to 1))
        val mealsAveia = NutriCalculator.resolveMeals(NutriProfileId.ALYNE, EffectiveRoutineMode.WORKDAY, baseConfig, logAveiaOn)
        val aveiaOn = mealsAveia.first { it.slot.id == "aly_cafe" }.resolvedItems.first { it.id == "aly_cafe_op2_aveia" }.grams
        assertEquals(22, aveiaOn)
    }

    @Test
    fun offlineSubstitution_recalculatesMacrosAndWhatsAppSummaryHasNoEmojis() {
        val tempDir = Files.createTempDirectory("nutri_test_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val monday = fixedCalendar(2026, Calendar.NOVEMBER, 30)
        val vm = NutriViewModel(repository = repo, calendarProvider = { monday })

        // Almoco inicial (Frango 185g + Arroz 200g)
        val initialLunch = vm.uiState.value.resolvedMeals.first { it.slot.id == "esn_almoco" }
        val originalChicken = initialLunch.selectedOption.items.first { it.id == "esn_alm_op1_frango" }
        val originalRice = initialLunch.selectedOption.items.first { it.id == "esn_alm_op1_arroz" }

        // Substituir Frango por Bife de Pa sem osso (mais gordura, proteina equivalente)
        val bifePa = NutriSubstitutionTable.findById("sub_bife_pa")!!
        vm.applyOfflineSubstitution("esn_almoco", originalChicken, bifePa)

        // Substituir Arroz por Mandioca cozida (carboidrato equivalente)
        val mandioca = NutriSubstitutionTable.findById("sub_mandioca")!!
        vm.applyOfflineSubstitution("esn_almoco", originalRice, mandioca)

        val updatedLunch = vm.uiState.value.resolvedMeals.first { it.slot.id == "esn_almoco" }
        assertTrue(updatedLunch.hasSubstitutions)
        assertTrue(
            "Trocar frango por bife de pa deve aumentar a gordura calculada do card",
            updatedLunch.totals.fatG > initialLunch.totals.fatG
        )
        val subCarbItem = updatedLunch.resolvedItems.first { it.id == originalRice.id }
        assertEquals("Mandioca cozida", subCarbItem.name)
        assertEquals(originalRice.carbsG, subCarbItem.carbsG, 3.0)

        // Marcar refeicao como consumida -> recolhe card e atualiza saldo
        vm.toggleMealCompleted("esn_almoco")
        assertFalse("Ao marcar consumida, card deve recolher automaticamente", "esn_almoco" in vm.uiState.value.expandedMealIds)
        assertEquals(updatedLunch.totals.calories, vm.uiState.value.balance.consumed.calories)

        // Marcar suplementos opcionais NAO deve alterar calorias ou macros
        val kcalBeforeSupp = vm.uiState.value.balance.consumed.calories
        val protBeforeSupp = vm.uiState.value.balance.consumed.proteinG
        vm.toggleSupplementCompleted("sup_esn_creatina")
        assertEquals(kcalBeforeSupp, vm.uiState.value.balance.consumed.calories)
        assertEquals(protBeforeSupp, vm.uiState.value.balance.consumed.proteinG, 0.01)

        // Hidratacao +250 +500 e desfazer
        vm.addWater(250)
        vm.addWater(500)
        assertEquals(750, vm.uiState.value.balance.waterMl)
        vm.undoLastWater()
        assertEquals(250, vm.uiState.value.balance.waterMl)

        // Resumo WhatsApp limpo e 100% sem emojis
        val summary = vm.buildWhatsAppSummaryText()
        assertTrue(summary.contains("MAX NUTRI - Resumo Diario (30/11/2026)"))
        assertTrue(summary.contains("Perfil: Esnaider"))
        assertTrue(summary.contains("Almoco"))
        assertTrue(summary.contains("[Substituido]"))
        assertTrue(summary.contains("Agua: 250 / 3.000 ml"))
        assertFalse("Resumo WhatsApp nao pode conter emojis ou caracteres fora do BMP", containsEmoji(summary))

        // Backup JSON round-trip
        val exported = vm.exportBackupJson()
        val importResult = vm.importBackupJson(exported)
        assertTrue(importResult.isSuccess)
        assertTrue(stateFile.exists())

        tempDir.deleteRecursively()
    }

    @Test
    fun splitLunchRice_preservesDailyTotalCaloriesAndCarbs() {
        val config = NutriProfileConfig(NutriProfileId.ESNAIDER)
        val logNormal = DailyNutriLog(
            dateKey = "2026-11-30",
            profileId = NutriProfileId.ESNAIDER,
            completedMealIds = listOf("esn_almoco", "esn_jantar"),
            splitLunchRice = false
        )
        val logSplit = logNormal.copy(splitLunchRice = true)

        val mealsNormal = NutriCalculator.resolveMeals(NutriProfileId.ESNAIDER, EffectiveRoutineMode.WORKDAY, config, logNormal)
        val mealsSplit = NutriCalculator.resolveMeals(NutriProfileId.ESNAIDER, EffectiveRoutineMode.WORKDAY, config, logSplit)

        val balNormal = NutriCalculator.calculateDailyBalance(NutriProfileId.ESNAIDER, mealsNormal, 0)
        val balSplit = NutriCalculator.calculateDailyBalance(NutriProfileId.ESNAIDER, mealsSplit, 0)

        assertEquals(balNormal.consumed.calories, balSplit.consumed.calories)
        assertEquals(balNormal.consumed.carbsG, balSplit.consumed.carbsG, 0.1)

        val lunchSplitRice = mealsSplit.first { it.slot.id == "esn_almoco" }.resolvedItems.first { it.isRiceForSplit }
        assertEquals(100, lunchSplitRice.grams)
        val dinnerTransferred = mealsSplit.first { it.slot.id == "esn_jantar" }.resolvedItems.firstOrNull { it.id.endsWith("_split_transfer") }
        assertNotNull(dinnerTransferred)
        assertEquals(100, dinnerTransferred!!.grams)
    }

    private fun containsEmoji(text: String): Boolean {
        return text.codePoints().anyMatch { cp ->
            cp > 0xFFFF || // Supplementary Plane (emojis modernos)
                (cp in 0x2600..0x27BF) || // Misc symbols & Dingbats
                cp == 0xFE0F // Emoji variation selector
        }
    }
}

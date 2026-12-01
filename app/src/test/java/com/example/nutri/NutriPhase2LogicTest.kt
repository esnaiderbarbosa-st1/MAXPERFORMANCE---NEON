package com.example.nutri

import com.example.nutri.data.NutriEatOutEstimator
import com.example.nutri.data.NutriIngredientCatalog
import com.example.nutri.data.NutriShoppingListGenerator
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.OptionMixMode
import com.example.nutri.models.ShoppingAisle
import com.example.nutri.models.ShoppingScope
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

class NutriPhase2LogicTest {

    private fun fixedCalendar(year: Int, monthZeroBased: Int, day: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
        }
    }

    @Test
    fun eatOutSelfService_anchorsExactScaleWeight_andTriggersFatRebalanceRecommendation() {
        val tempDir = Files.createTempDirectory("nutri_p2_eatout_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val monday = fixedCalendar(2026, Calendar.NOVEMBER, 30)
        val vm = NutriViewModel(repository = repo, calendarProvider = { monday })

        val plateText = "2 colheres de arroz, 1 concha rasa de feijao, 2 fatias de maminha, salada verde"
        val unanchored = NutriEatOutEstimator.estimateOffline(plateText, scaleWeightGrams = null)
        val anchored = NutriEatOutEstimator.estimateOffline(plateText, scaleWeightGrams = 320)

        assertFalse(unanchored.anchoredToScaleWeight)
        assertTrue("Deve ancorar exatamente no peso informado na balanca", anchored.anchoredToScaleWeight)
        assertEquals(320, anchored.totalEstimatedGrams)
        assertEquals(320, anchored.items.sumOf { it.estimatedGrams })
        assertEquals(4, anchored.items.size)
        assertTrue(anchored.totals.calories > 200)
        assertTrue(anchored.totals.proteinG > 20.0)
        assertTrue(anchored.totals.fatG > 10.0)

        // Confirmar substituindo o Almoco do Esnaider (original magro com peito de frango)
        vm.confirmEatOutMeal(
            targetMealId = "esn_almoco",
            description = plateText,
            scaleWeightGrams = 320,
            estimation = anchored
        )

        val stateAfter = vm.uiState.value
        val lunchAfter = stateAfter.resolvedMeals.first { it.slot.id == "esn_almoco" }
        assertTrue("Refeicao substituida deve ser marcada como concluida", lunchAfter.isCompleted)
        assertNotNull("Refeicao deve exibir registro de Comi Fora", lunchAfter.eatOutOverride)
        assertFalse("Card concluido deve recolher", "esn_almoco" in stateAfter.expandedMealIds)
        assertEquals(anchored.totals.calories, stateAfter.balance.consumed.calories)
        assertEquals(anchored.totals.fatG, stateAfter.balance.consumed.fatG, 0.1)

        val rec = stateAfter.latestRebalanceRecommendation
        assertNotNull("Deve gerar recomendacao de rebalanceamento apos Comi Fora", rec)
        assertTrue("Maminha no self-service deve acionar alerta de gordura vs almoco magro", rec!!.isFatWarning)
        assertTrue(
            "Recomendacao deve orientar reducao de mucarela/pasta de amendoim ou proteina magra",
            rec.actionHint.contains("mucarela", ignoreCase = true) ||
                rec.actionHint.contains("pasta de amendoim", ignoreCase = true)
        )

        // Testar lancamento avulso somando ao saldo do dia
        val snackEst = NutriEatOutEstimator.estimateOffline("2 ovos cozidos", scaleWeightGrams = 100)
        vm.confirmEatOutMeal(
            targetMealId = null,
            description = "2 ovos cozidos",
            scaleWeightGrams = 100,
            estimation = snackEst
        )
        assertEquals(1, vm.uiState.value.standaloneEatOutEntries.size)
        assertEquals(
            anchored.totals.calories + snackEst.totals.calories,
            vm.uiState.value.balance.consumed.calories
        )

        // Resumo diario para WhatsApp deve incluir Comi Fora e manter zero emojis
        val dailyWhatsApp = vm.buildWhatsAppSummaryText()
        assertTrue(dailyWhatsApp.contains("[Comi Fora]"))
        assertTrue(dailyWhatsApp.contains("COMI FORA / AVULSO (1)"))
        assertFalse("Resumo diario WhatsApp nao pode conter emojis", containsEmoji(dailyWhatsApp))

        // Remover lancamento avulso restaura saldo
        val standaloneId = vm.uiState.value.standaloneEatOutEntries.first().id
        vm.removeEatOutEntry(standaloneId)
        assertTrue(vm.uiState.value.standaloneEatOutEntries.isEmpty())
        assertEquals(anchored.totals.calories, vm.uiState.value.balance.consumed.calories)

        tempDir.deleteRecursively()
    }

    @Test
    fun outOfStockControl_autoSwitchesMealOption_prioritizesShoppingList_andRestoresOnRestockCheck() {
        val tempDir = Files.createTempDirectory("nutri_p2_stock_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val monday = fixedCalendar(2026, Calendar.NOVEMBER, 30)
        val vm = NutriViewModel(repository = repo, calendarProvider = { monday })

        // Antes: Esnaider Cafe da Manha usa Opcao 0 (Pao caseiro + Ovos + Mucarela)
        val cafeBefore = vm.uiState.value.resolvedMeals.first { it.slot.id == "esn_cafe" }
        assertEquals(0, cafeBefore.selectedOptionIndex)
        assertFalse(cafeBefore.autoSwitchedDueToOutOfStock)

        // Marcar Pao Caseiro como "Sem estoque"
        vm.toggleOutOfStock(NutriIngredientCatalog.ING_PAO_CASEIRO)

        val stateMissing = vm.uiState.value
        assertTrue(NutriIngredientCatalog.ING_PAO_CASEIRO in stateMissing.outOfStockIngredientIds)

        val cafeMissing = stateMissing.resolvedMeals.first { it.slot.id == "esn_cafe" }
        val missingOpt0 = cafeMissing.missingIngredientsByOption[0].orEmpty()
        assertTrue("Opcao 0 deve indicar falta de Pao Caseiro", missingOpt0.any { it.contains("Pao", ignoreCase = true) })
        assertEquals("Card deve priorizar automaticamente a Opcao 2 (indice 1) disponivel", 1, cafeMissing.selectedOptionIndex)
        assertTrue(cafeMissing.autoSwitchedDueToOutOfStock)

        // Na Lista de Feira, Pao Caseiro deve subir para o topo em EM FALTA (Prioridade)
        val firstSection = stateMissing.shoppingList.sections.firstOrNull()
        assertNotNull(firstSection)
        assertEquals(ShoppingAisle.OUT_OF_STOCK_PRIORITY, firstSection!!.aisle)
        assertTrue(firstSection.items.any { it.ingredientId == NutriIngredientCatalog.ING_PAO_CASEIRO && it.isOutOfStockPriority })
        assertEquals(1, stateMissing.shoppingList.outOfStockCount)

        // Ciclo de reposicao: dar check como comprado na Lista de Feira remove "Sem estoque" e restaura cardapio
        vm.toggleShoppingItemChecked(NutriIngredientCatalog.ING_PAO_CASEIRO)

        val stateRestocked = vm.uiState.value
        assertFalse(
            "Dar check de compra na feira deve limpar status Sem Estoque automaticamente",
            NutriIngredientCatalog.ING_PAO_CASEIRO in stateRestocked.outOfStockIngredientIds
        )
        assertEquals(0, stateRestocked.shoppingList.outOfStockCount)
        assertTrue(
            "Secao EM FALTA deve desaparecer quando todos os itens faltantes forem comprados",
            stateRestocked.shoppingList.sections.none { it.aisle == ShoppingAisle.OUT_OF_STOCK_PRIORITY }
        )

        val cafeRestored = stateRestocked.resolvedMeals.first { it.slot.id == "esn_cafe" }
        assertEquals("Card deve restaurar para Opcao 1 (indice 0)", 0, cafeRestored.selectedOptionIndex)
        assertFalse(cafeRestored.autoSwitchedDueToOutOfStock)

        tempDir.deleteRecursively()
    }

    @Test
    fun household15DayShoppingList_appliesRawConversionsCommercialUnitsAndZeroEmojiWhatsAppExport() {
        val tempDir = Files.createTempDirectory("nutri_p2_shop_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val monday = fixedCalendar(2026, Calendar.NOVEMBER, 30)
        val vm = NutriViewModel(repository = repo, calendarProvider = { monday })

        // Padrao inicial: Casa (Esnaider + Alyne), 15 dias, 100% Opcao 1
        val defaultList = vm.uiState.value.shoppingList
        assertEquals(ShoppingScope.HOUSEHOLD, defaultList.config.scope)
        assertEquals(15, defaultList.config.periodDays)
        assertEquals(OptionMixMode.OPTION_1_ONLY, defaultList.config.optionMix)
        assertEquals(11, defaultList.workDaysIncluded)
        assertEquals(4, defaultList.weekendDaysIncluded)

        // No padrao 100% Opcao 1 (11 dias uteis), Esnaider consome exatamente 11 caixinhas de Italac Whey 15g
        val bebidaOp1 = defaultList.sections.flatMap { it.items }.firstOrNull { it.ingredientId == NutriIngredientCatalog.ING_BEBIDA_LACTEA }
        assertNotNull("Lista da casa deve incluir Bebida Lactea Italac Whey 15g", bebidaOp1)
        assertEquals("11 caixinhas 250 ml", bebidaOp1!!.commercialUnitSummary)

        // Alternar proporcao para 50/50 para incluir tambem itens da Opcao 2 (incluindo +2 caixinhas de FDS Op2)
        vm.setShoppingOptionMix(OptionMixMode.SPLIT_50_50)
        val splitList = vm.uiState.value.shoppingList
        assertEquals(OptionMixMode.SPLIT_50_50, splitList.config.optionMix)

        val allItems = splitList.sections.flatMap { it.items }

        // Conversao carne cozida -> crua (~1.35x)
        val frango = allItems.firstOrNull { it.ingredientId == NutriIngredientCatalog.ING_FRANGO }
        assertNotNull("Lista da casa deve incluir Peito de Frango", frango)
        assertEquals(frango!!.cookedOrReadyAmount * 1.35, frango.purchaseRawAmount, 0.5)
        assertTrue(frango.formattedPurchaseQuantity.contains("kg"))

        // Conversao arroz cozido -> cru (~0.40x)
        val arroz = allItems.firstOrNull { it.ingredientId == NutriIngredientCatalog.ING_ARROZ }
        assertNotNull("Lista da casa deve incluir Arroz Branco", arroz)
        assertEquals(arroz!!.cookedOrReadyAmount * 0.40, arroz.purchaseRawAmount, 0.5)

        // Unidades comerciais: Ovos (un + pente de 30) e Bebida Lactea Italac (13 caixinhas no mix 50/50)
        val ovos = allItems.firstOrNull { it.ingredientId == NutriIngredientCatalog.ING_OVOS }
        assertNotNull("Lista da casa deve incluir Ovos", ovos)
        assertTrue(ovos!!.commercialUnitSummary!!.contains("pente"))

        val bebida = allItems.firstOrNull { it.ingredientId == NutriIngredientCatalog.ING_BEBIDA_LACTEA }
        assertNotNull("Lista da casa deve incluir Bebida Lactea Italac Whey 15g", bebida)
        assertEquals("13 caixinhas 250 ml", bebida!!.commercialUnitSummary)

        // Verificar agrupamento de corredores ordenados
        val aisles = splitList.sections.map { it.aisle }
        assertTrue(aisles.contains(ShoppingAisle.BUTCHER_FISH))
        assertTrue(aisles.contains(ShoppingAisle.DAIRY_EGGS))
        assertTrue(aisles.contains(ShoppingAisle.GROCERY_GRAINS))
        assertTrue(aisles.contains(ShoppingAisle.PRODUCE_WEEKLY))

        // Alternar para 7 dias (5 uteis + 2 FDS) em 100% Opcao 1 -> 5 caixinhas exatas
        vm.setShoppingOptionMix(OptionMixMode.OPTION_1_ONLY)
        vm.setShoppingPeriodDays(7)
        val sevenDayList = vm.uiState.value.shoppingList
        assertEquals(5, sevenDayList.workDaysIncluded)
        assertEquals(2, sevenDayList.weekendDaysIncluded)
        val bebida7d = sevenDayList.sections.flatMap { it.items }.first { it.ingredientId == NutriIngredientCatalog.ING_BEBIDA_LACTEA }
        assertEquals("5 caixinhas 250 ml", bebida7d.commercialUnitSummary)

        // Alternar para individual (Alyne) nao deve incluir Bebida Lactea do Esnaider
        vm.setShoppingScope(ShoppingScope.ALYNE_ONLY)
        val alyneItems = vm.uiState.value.shoppingList.sections.flatMap { it.items }
        assertTrue(alyneItems.none { it.ingredientId == NutriIngredientCatalog.ING_BEBIDA_LACTEA })

        // Exportacao WhatsApp da Lista de Feira: limpa, organizada por corredor, zero emojis
        vm.setShoppingScope(ShoppingScope.HOUSEHOLD)
        vm.setShoppingPeriodDays(15)
        val whatsappText = vm.buildWhatsAppShoppingText()
        assertTrue(whatsappText.contains("MAX NUTRI - Lista de Feira (15 dias)"))
        assertTrue(whatsappText.contains("Casa (Esnaider + Alyne)"))
        assertTrue(whatsappText.contains("ACOUGUE & PEIXARIA"))
        assertTrue(whatsappText.contains("FRIOS, OVOS & LATICINIOS"))
        assertTrue(whatsappText.contains("MERCEARIA & GRAOS"))
        assertFalse("Lista de feira para WhatsApp nao pode conter emojis", containsEmoji(whatsappText))

        tempDir.deleteRecursively()
    }

    @Test
    fun phase1JsonState_deserializesWithFullBackwardsCompatibility() {
        val tempDir = Files.createTempDirectory("nutri_p2_compat_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)

        // Payload legado da Fase 1 (sem outOfStockIngredientIds, shoppingConfig ou eatOutEntries)
        val legacyPhase1Json = """
            {
              "schemaVersion": 1,
              "activeProfileId": "ALYNE",
              "profileConfigs": {
                "ESNAIDER": {
                  "profileId": "ESNAIDER",
                  "routineModeOverride": "WORKDAY",
                  "wholeMilkPowderOpen": true
                },
                "ALYNE": {
                  "profileId": "ALYNE",
                  "routineModeOverride": "AUTO",
                  "wholeMilkPowderOpen": false
                }
              },
              "supplementsByProfile": {},
              "logsByProfileAndDate": {
                "ALYNE_2026-11-30": {
                  "dateKey": "2026-11-30",
                  "profileId": "ALYNE",
                  "routineSnapshot": "WORKDAY",
                  "completedMealIds": ["aly_cafe"],
                  "selectedOptionByMealId": {"aly_cafe": 0},
                  "substitutionsByMealAndItemKey": {},
                  "waterMl": 750,
                  "waterHistorySteps": [250, 500],
                  "completedSupplementIds": [],
                  "alyneBreakfastSkimMilkCoffee": true,
                  "alyneDinnerSkimMilkCoffee": false,
                  "splitLunchRice": false
                }
              }
            }
        """.trimIndent()
        stateFile.writeText(legacyPhase1Json)

        val repo = NutriRepository(stateFile)
        val loaded = repo.loadState()

        assertEquals(NutriProfileId.ALYNE, loaded.activeProfileId)
        assertTrue(loaded.profileConfigs["ESNAIDER"]?.wholeMilkPowderOpen == true)
        assertEquals(750, loaded.logsByProfileAndDate["ALYNE_2026-11-30"]?.waterMl)
        assertTrue(loaded.logsByProfileAndDate["ALYNE_2026-11-30"]?.eatOutEntries?.isEmpty() == true)
        assertTrue(loaded.outOfStockIngredientIds.isEmpty())
        assertEquals(ShoppingScope.HOUSEHOLD, loaded.shoppingConfig.scope)
        assertEquals(15, loaded.shoppingConfig.periodDays)

        // Carregar no ViewModel deve funcionar sem erros
        val vm = NutriViewModel(repository = repo, calendarProvider = { fixedCalendar(2026, Calendar.NOVEMBER, 30) })
        assertEquals(NutriProfileId.ALYNE, vm.uiState.value.activeProfileId)
        assertEquals(750, vm.uiState.value.balance.waterMl)
        assertTrue(vm.uiState.value.shoppingList.totalItemsCount > 5)

        tempDir.deleteRecursively()
    }

    private fun containsEmoji(text: String): Boolean {
        return text.codePoints().anyMatch { cp ->
            cp > 0xFFFF ||
                (cp in 0x2600..0x27BF) ||
                cp == 0xFE0F
        }
    }
}

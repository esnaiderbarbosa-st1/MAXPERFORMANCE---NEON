package com.example.nutri

import com.example.nutri.data.NutriBioimpedanceAnalyzer
import com.example.nutri.data.NutriIngredientCatalog
import com.example.nutri.models.BioAnalysisScenario
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.ShoppingScope
import com.example.nutri.repository.NutriRepository
import com.example.nutri.viewmodel.NutriViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Calendar

class NutriPhase3LogicTest {

    private fun fixedCalendar(year: Int, monthZeroBased: Int, day: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
    }

    @Test
    fun baselines30Nov2026_presentForEsnaiderAndAlyne_andComputesDeltasOnNewMeasurement() {
        val tempDir = Files.createTempDirectory("nutri_p3_base_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val vm = NutriViewModel(repository = repo, calendarProvider = { fixedCalendar(2026, Calendar.DECEMBER, 21) })

        // 1. Verificar Linha de Base Esnaider (30/11/2026)
        val esnBase = vm.uiState.value.bioBaseline
        assertTrue(esnBase.isBaseline)
        assertEquals("2026-11-30", esnBase.dateKey)
        assertEquals(87.3, esnBase.weightKg, 0.01)
        assertEquals(23.6, esnBase.bodyFatPercent, 0.01)
        assertEquals(63.3, esnBase.muscleMassKg, 0.01)
        assertEquals(12.0, esnBase.visceralFat!!, 0.01)
        assertEquals(52.7, esnBase.bodyWaterPercent, 0.01)

        // 2. Adicionar nova medicao apos 21 dias e validar deltas exatos
        vm.addOrUpdateBioEntry(
            dateKey = "2026-12-21",
            weightKg = 85.5,
            bodyFatPercent = 22.4,
            muscleMassKg = 63.7,
            visceralFat = 11.0,
            bodyWaterPercent = 53.5,
            segmentalNotes = "Tronco reduzindo gordura; membros preservados"
        )

        val delta = vm.uiState.value.bioDeltaFromBaseline
        assertNotNull(delta)
        assertEquals(-1.8, delta!!.weightDeltaKg, 0.01)
        assertEquals(-1.2, delta.bodyFatDeltaPct, 0.01)
        assertEquals(0.4, delta.muscleMassDeltaKg, 0.01)
        assertEquals(-1.0, delta.visceralFatDelta!!, 0.01)
        assertEquals(0.8, delta.bodyWaterDeltaPct, 0.01)
        assertEquals(21, delta.daysBetween)

        // Protecao da Linha de Base: tentar excluir nao deve remover
        val countBefore = vm.uiState.value.bioEntries.size
        assertEquals(2, countBefore)
        vm.deleteBioEntry(esnBase.id)
        assertEquals("Linha de base nao pode ser excluida", 2, vm.uiState.value.bioEntries.size)

        // Excluir medicao nao-baseline funciona normalmente
        val latestNonBaseline = vm.uiState.value.bioLatest
        assertFalse(latestNonBaseline.isBaseline)
        vm.deleteBioEntry(latestNonBaseline.id)
        assertEquals(1, vm.uiState.value.bioEntries.size)

        // 3. Verificar Linha de Base Alyne (30/11/2026)
        vm.selectProfile(NutriProfileId.ALYNE)
        val alyBase = vm.uiState.value.bioBaseline
        assertTrue(alyBase.isBaseline)
        assertEquals("2026-11-30", alyBase.dateKey)
        assertEquals(69.9, alyBase.weightKg, 0.01)
        assertEquals(40.7, alyBase.bodyFatPercent, 0.01)
        assertEquals(38.9, alyBase.muscleMassKg, 0.01)
        assertNull(alyBase.visceralFat)
        assertEquals(43.8, alyBase.bodyWaterPercent, 0.01)

        tempDir.deleteRecursively()
    }

    @Test
    fun recalibrationAnalyzer_coversHealthyFatLoss_plateau21Days_andMuscleOrLowWater_withMandatoryManualConfirmation() {
        val tempDir = Files.createTempDirectory("nutri_p3_recal_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)
        val repo = NutriRepository(stateFile)
        val vm = NutriViewModel(repository = repo, calendarProvider = { fixedCalendar(2026, Calendar.DECEMBER, 24) })

        // CENARIO 1: Perda de gordura saudavel preservando massa muscular -> manter meta atual
        vm.addOrUpdateBioEntry(
            dateKey = "2026-12-21",
            weightKg = 85.4,
            bodyFatPercent = 22.1,
            muscleMassKg = 63.4,
            visceralFat = 11.0,
            bodyWaterPercent = 53.2
        )
        val healthyProposal = vm.uiState.value.bioProposal
        assertEquals(BioAnalysisScenario.HEALTHY_FAT_LOSS, healthyProposal.scenario)
        assertFalse("Evolucao saudavel nao deve sugerir mudanca de meta", healthyProposal.hasTargetAdjustment)
        assertEquals(1830, vm.uiState.value.balance.targets.calories)

        // CENARIO 2: Plato (>= 21 dias sem reducao relevante de peso/gordura)
        vm.addOrUpdateBioEntry(
            dateKey = "2027-01-14", // 24 dias apos 2026-12-21
            weightKg = 85.2,        // delta -0.2 kg (plato)
            bodyFatPercent = 22.0,  // delta -0.1% (plato)
            muscleMassKg = 63.4,    // preservado
            visceralFat = 11.0,
            bodyWaterPercent = 53.0
        )
        val plateauProposal = vm.uiState.value.bioProposal
        assertEquals(BioAnalysisScenario.PLATEAU, plateauProposal.scenario)
        assertTrue(plateauProposal.hasTargetAdjustment)
        assertTrue("Reducao de plato deve estar entre -100 e -150 kcal", plateauProposal.deltaCalories in -150..-100)
        assertEquals("Piso seguro de proteina deve ser preservado", 202.0, plateauProposal.suggestedTargets.proteinG, 0.01)
        assertTrue("Ajuste de plato deve ocorrer via carboidratos", plateauProposal.deltaCarbsG < 0.0)

        // CONFIRMACAO MANUAL OBRIGATORIA: antes de confirmar, meta ativa permanece 1830 kcal
        assertEquals("App NUNCA pode alterar meta automaticamente", 1830, vm.uiState.value.balance.targets.calories)
        assertTrue(vm.uiState.value.isBioProposalActionPending)

        // Confirmacao explicita do usuario -> aplica nova meta e persiste
        vm.applyBioRecalibrationProposal()
        assertEquals(plateauProposal.suggestedTargets.calories, vm.uiState.value.balance.targets.calories)
        assertEquals(plateauProposal.suggestedTargets.carbsG, vm.uiState.value.balance.targets.carbsG, 0.01)
        assertFalse(vm.uiState.value.isBioProposalActionPending)

        // Recarregar ViewModel a partir do disco confirma persistencia da meta calibrada
        val reloadedVm = NutriViewModel(repository = NutriRepository(stateFile), calendarProvider = { fixedCalendar(2027, Calendar.JANUARY, 15) })
        assertEquals(plateauProposal.suggestedTargets.calories, reloadedVm.uiState.value.balance.targets.calories)

        // CENARIO 3A (Esnaider): Queda de massa muscular e agua < 50% -> alerta + alivio no deficit (+100 a +150 kcal em carb)
        reloadedVm.addOrUpdateBioEntry(
            dateKey = "2027-02-05",
            weightKg = 84.0,
            bodyFatPercent = 21.8,
            muscleMassKg = 62.5, // queda de -0.9 kg
            visceralFat = 10.5,
            bodyWaterPercent = 48.8 // abaixo de 50% Esnaider
        )
        val muscleAlert = reloadedVm.uiState.value.bioProposal
        assertEquals(BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION, muscleAlert.scenario)
        assertTrue(muscleAlert.hasTargetAdjustment)
        assertTrue(muscleAlert.lowHydrationAlert)
        assertTrue("Alivio no deficit deve adicionar entre +100 e +150 kcal", muscleAlert.deltaCalories in 100..150)
        assertTrue("Alivio deve ocorrer via carboidratos", muscleAlert.deltaCarbsG > 0.0)
        assertTrue("Deve sugerir reforco de hidratacao", muscleAlert.deltaWaterMl > 0)

        // Usuario escolhe "Manter Meta Atual" -> meta nao muda
        val caloriesBeforeDismiss = reloadedVm.uiState.value.balance.targets.calories
        reloadedVm.dismissBioRecalibrationProposal()
        assertEquals(caloriesBeforeDismiss, reloadedVm.uiState.value.balance.targets.calories)
        assertFalse(reloadedVm.uiState.value.isBioProposalActionPending)

        // CENARIO 3B (Alyne): Agua corporal baixa (< 45%) -> alerta de hidratacao + alivio (+100 kcal), sem auto-aplicar
        reloadedVm.selectProfile(NutriProfileId.ALYNE)
        reloadedVm.addOrUpdateBioEntry(
            dateKey = "2026-12-22",
            weightKg = 68.5,
            bodyFatPercent = 39.6,
            muscleMassKg = 38.9,
            visceralFat = null,
            bodyWaterPercent = 43.4 // abaixo de 45% Alyne
        )
        val alyneAlert = reloadedVm.uiState.value.bioProposal
        assertEquals(BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION, alyneAlert.scenario)
        assertTrue(alyneAlert.lowHydrationAlert)
        assertEquals(100, alyneAlert.deltaCalories)
        assertEquals("Meta da Alyne nao deve mudar antes de confirmacao manual", 1315, reloadedVm.uiState.value.balance.targets.calories)

        reloadedVm.applyBioRecalibrationProposal()
        assertEquals(1415, reloadedVm.uiState.value.balance.targets.calories)
        assertEquals(145.0, reloadedVm.uiState.value.balance.targets.carbsG, 0.01)

        tempDir.deleteRecursively()
    }

    @Test
    fun phase1AndPhase2JsonState_loadsWithoutDataLossAndSeedsBaselines() {
        val tempDir = Files.createTempDirectory("nutri_p3_compat_").toFile()
        val stateFile = File(tempDir, NutriRepository.STATE_FILE_NAME)

        // Payload legado da Fase 2 (contendo logs Fase 1 + estoque/feira/eatOut Fase 2, sem bioimpedanceByProfile)
        val legacyPhase2Json = """
            {
              "schemaVersion": 2,
              "activeProfileId": "ESNAIDER",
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
                "ESNAIDER_2026-11-30": {
                  "dateKey": "2026-11-30",
                  "profileId": "ESNAIDER",
                  "routineSnapshot": "WORKDAY",
                  "completedMealIds": ["esn_cafe", "esn_almoco"],
                  "selectedOptionByMealId": {"esn_cafe": 0},
                  "substitutionsByMealAndItemKey": {},
                  "waterMl": 1500,
                  "waterHistorySteps": [500, 500, 500],
                  "completedSupplementIds": ["sup_esn_creatina"],
                  "alyneBreakfastSkimMilkCoffee": false,
                  "alyneDinnerSkimMilkCoffee": false,
                  "splitLunchRice": true,
                  "eatOutEntries": [
                    {
                      "id": "eatout_legacy1",
                      "targetMealId": null,
                      "targetMealLabel": "Lancamento Avulso",
                      "description": "2 ovos cozidos",
                      "scaleWeightGrams": 100,
                      "items": [],
                      "totals": {
                        "calories": 155,
                        "proteinG": 12.6,
                        "carbsG": 1.0,
                        "fatG": 10.8
                      },
                      "usedAiRefinement": false,
                      "rebalanceRecommendation": null,
                      "timestampMs": 1700000000000
                    }
                  ]
                }
              },
              "outOfStockIngredientIds": ["ing_pao_caseiro"],
              "shoppingConfig": {
                "scope": "HOUSEHOLD",
                "periodDays": 15,
                "optionMix": "SPLIT_50_50",
                "checkedIngredientIds": ["ing_arroz"]
              }
            }
        """.trimIndent()
        stateFile.writeText(legacyPhase2Json)

        val repo = NutriRepository(stateFile)
        val loaded = repo.loadState()

        // Dados Fase 1 preservados
        assertEquals(NutriProfileId.ESNAIDER, loaded.activeProfileId)
        assertTrue(loaded.profileConfigs["ESNAIDER"]?.wholeMilkPowderOpen == true)
        val legacyLog = loaded.logsByProfileAndDate["ESNAIDER_2026-11-30"]
        assertNotNull(legacyLog)
        assertEquals(1500, legacyLog!!.waterMl)
        assertTrue(legacyLog.splitLunchRice)

        // Dados Fase 2 preservados
        assertEquals(1, legacyLog.eatOutEntries.size)
        assertEquals(155, legacyLog.eatOutEntries.first().totals.calories)
        assertTrue(NutriIngredientCatalog.ING_PAO_CASEIRO in loaded.outOfStockIngredientIds)
        assertEquals(ShoppingScope.HOUSEHOLD, loaded.shoppingConfig.scope)
        assertEquals(15, loaded.shoppingConfig.periodDays)

        // Baselines Fase 3 populadas automaticamente sem perda de dados
        val esnBio = loaded.bioimpedanceByProfile["ESNAIDER"].orEmpty()
        val alyBio = loaded.bioimpedanceByProfile["ALYNE"].orEmpty()
        assertEquals(1, esnBio.size)
        assertEquals(87.3, esnBio.first().weightKg, 0.01)
        assertEquals(NutriBioimpedanceAnalyzer.BASELINE_DATE_KEY, esnBio.first().dateKey)
        assertEquals(1, alyBio.size)
        assertEquals(69.9, alyBio.first().weightKg, 0.01)
        assertEquals(43.8, alyBio.first().bodyWaterPercent, 0.01)

        // ViewModel sobe normalmente com todos os dados intactos
        val vm = NutriViewModel(repository = repo, calendarProvider = { fixedCalendar(2026, Calendar.NOVEMBER, 30) })
        assertEquals(1500, vm.uiState.value.balance.waterMl)
        assertEquals(1, vm.uiState.value.standaloneEatOutEntries.size)
        assertEquals(87.3, vm.uiState.value.bioBaseline.weightKg, 0.01)

        tempDir.deleteRecursively()
    }
}

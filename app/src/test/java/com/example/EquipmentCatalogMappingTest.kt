package com.example

import com.example.constants.TemplatesAndExercises
import com.example.ui.components.resolveBiomechanicDrawableCandidates
import com.example.utils.WeightCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentCatalogMappingTest {

    private data class ExpectedEquipmentSpec(
        val name: String,
        val expectedCategory: String,
        val expectedPrimaryMuscle: String,
        val expectedSecondarySubset: List<String>,
        val expectedDetailedEquipment: String,
        val expectedInferredEquipment: String,
        val expectedDrawableKey: String
    )

    private val expectedNineMachines = listOf(
        ExpectedEquipmentSpec(
            name = "Elevação Lateral Articulada (Disco — Total Health)",
            expectedCategory = "Ombros",
            expectedPrimaryMuscle = "Deltóide lateral",
            expectedSecondarySubset = listOf("Deltóide anterior", "Deltóide posterior", "Trapézio superior"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_elevacao_lateral"
        ),
        ExpectedEquipmentSpec(
            name = "Remada Baixa Articulada (Disco — Banco Inclinado Total Health)",
            expectedCategory = "Costas",
            expectedPrimaryMuscle = "Grande dorsal (latíssimo do dorso)",
            expectedSecondarySubset = listOf("Romboides", "Trapézio médio", "Bíceps braquial"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_remada_apoio_peito"
        ),
        ExpectedEquipmentSpec(
            name = "Elevação Pélvica em Pé (Booty Builder Standing Hip Thrust)",
            expectedCategory = "Pernas",
            expectedPrimaryMuscle = "Glúteo máximo",
            expectedSecondarySubset = listOf("Isquiotibiais", "Core", "Lombar"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_elevacao_pelvica"
        ),
        ExpectedEquipmentSpec(
            name = "Agachamento Articulado (Movement Power Assisted Squat)",
            expectedCategory = "Pernas",
            expectedPrimaryMuscle = "Quadríceps",
            expectedSecondarySubset = listOf("Glúteo máximo", "Adutores", "Isquiotibiais"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_agachamento_hack_machine"
        ),
        ExpectedEquipmentSpec(
            name = "V-Squat / Agachamento V (Total Health)",
            expectedCategory = "Pernas",
            expectedPrimaryMuscle = "Quadríceps",
            expectedSecondarySubset = listOf("Glúteo máximo", "Isquiotibiais", "Adutores"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_agachamento_pendulo"
        ),
        ExpectedEquipmentSpec(
            name = "Elevação Pélvica Articulada (Disco — Total Health)",
            expectedCategory = "Pernas",
            expectedPrimaryMuscle = "Glúteo máximo",
            expectedSecondarySubset = listOf("Isquiotibiais", "Core"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_elevacao_pelvica"
        ),
        ExpectedEquipmentSpec(
            name = "Flexora Sentada Articulada (Disco — Total Health)",
            expectedCategory = "Pernas",
            expectedPrimaryMuscle = "Isquiotibiais",
            expectedSecondarySubset = listOf("Gastrocnêmio (panturrilha)", "Glúteo máximo"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_cadeira_flexora_sentado"
        ),
        ExpectedEquipmentSpec(
            name = "Remada Sentada Articulada (Disco — Ultrawod)",
            expectedCategory = "Costas",
            expectedPrimaryMuscle = "Dorsal / meio das costas (trapézio médio, romboides e latíssimo)",
            expectedSecondarySubset = listOf("Bíceps braquial", "Deltóide posterior", "Antebraço"),
            expectedDetailedEquipment = "Máquina Articulada / Anilhas",
            expectedInferredEquipment = "Máquina",
            expectedDrawableKey = "ex_remada_na_maquina"
        ),
        ExpectedEquipmentSpec(
            name = "Smith Dual System Decline (RRX — Total Health)",
            expectedCategory = "Peito",
            expectedPrimaryMuscle = "Peitoral maior (porção inferior/esternal)",
            expectedSecondarySubset = listOf("Tríceps braquial", "Deltóide anterior"),
            expectedDetailedEquipment = "Barra / Smith",
            expectedInferredEquipment = "Smith",
            expectedDrawableKey = "ex_supino_declinado_barra"
        )
    )

    @Test
    fun allNineNewMachinesExistInCatalogWithMusclesEquipmentAndDrawables() {
        val all = TemplatesAndExercises.ALL_EXERCISES
        assertEquals(all.distinctBy { it.name }.size, all.size)

        expectedNineMachines.forEach { spec ->
            val found = all.firstOrNull { it.name == spec.name }
            assertNotNull("Missing equipment in ALL_EXERCISES: ${spec.name}", found)
            found!!

            assertEquals(spec.expectedCategory, found.category)
            assertEquals(spec.expectedPrimaryMuscle, found.primaryMuscle)
            spec.expectedSecondarySubset.forEach { sec ->
                assertTrue(
                    "Missing secondary muscle '$sec' for ${spec.name}: ${found.secondaryMuscles}",
                    found.secondaryMuscles.contains(sec)
                )
            }
            assertEquals(spec.expectedDrawableKey, found.illustrationId)

            val detailedCat = WeightCalculator.inferDetailedEquipmentCategory(found.name, found.equipment)
            assertEquals("Wrong detailed category for ${spec.name}", spec.expectedDetailedEquipment, detailedCat)

            val inferredEq = WeightCalculator.inferEquipment(found.name, found.equipment)
            assertEquals("Wrong inferred equipment for ${spec.name}", spec.expectedInferredEquipment, inferredEq)

            val candidates = resolveBiomechanicDrawableCandidates(
                exerciseName = found.name,
                muscleGroup = found.category,
                explicitIllustrationId = found.illustrationId
            )
            assertTrue(
                "Missing expected drawable ${spec.expectedDrawableKey} in $candidates",
                candidates.contains(spec.expectedDrawableKey)
            )
            assertEquals(spec.expectedDrawableKey, candidates.first())
        }
    }

    @Test
    fun bootyBuilderArticulatedRdlMachine_catalogLoadsPerSideTotalAndLinkedRdlHistory() {
        com.example.data.repository.ExerciseHistoryRepository.clearCache()
        com.example.data.repository.ExerciseHistoryRepository.clearAiOverrides()

        val name = "Terra Romeno na Máquina Articulada (Booty Builder Reverse Lunge / Plate-Loaded)"
        val found = TemplatesAndExercises.ALL_EXERCISES.firstOrNull { it.id == "pernas_booty_builder_terra_romeno_articulado" }
        assertNotNull("New articulated RDL machine must exist in ALL_EXERCISES", found)
        found!!

        assertEquals(name, found.name)
        assertEquals("Pernas", found.category)
        assertEquals("Posteriores de coxa (isquiotibiais) e glúteos", found.primaryMuscle)
        assertTrue(found.secondaryMuscles.contains("Eretores da espinha / lombar"))
        assertTrue(found.secondaryMuscles.contains("Core"))
        assertTrue(found.description.contains("Pernas #13"))
        assertEquals("sub_rdl", found.substitutionGroupId)
        assertEquals("PLATE_LOADED_MACHINE", found.weightProfile)
        assertTrue(found.equipmentTypes.contains(com.example.data.model.EquipmentType.PLATE_LOADED))
        assertEquals("ex_stiff", found.illustrationId)

        assertEquals("Máquina", WeightCalculator.inferEquipment(found.name, found.equipment))
        assertEquals("Máquina Articulada / Anilhas", WeightCalculator.inferDetailedEquipmentCategory(found.name, found.equipment))
        assertEquals(0.0f, WeightCalculator.defaultStartingWeightForExercise(found.name, found.equipment), 0.01f)

        // Protocol resolution does not clash with barbell RDL
        val resolvedMachine = com.example.data.repository.WorkoutProtocolsRepository.resolveCatalogExercise("Terra Romeno na Máquina Articulada")
        assertEquals("pernas_booty_builder_terra_romeno_articulado", resolvedMachine?.id)
        val resolvedBarbellRdl = com.example.data.repository.WorkoutProtocolsRepository.resolveCatalogExercise("Terra Romeno com Barra (RDL)")
        assertEquals("costas_16", resolvedBarbellRdl?.id)

        // Per-side vs Total load calculations (0 kg base and 10 kg configurable base)
        assertEquals(40.0, WeightCalculator.calculatePlateLoadedTotalWeight(listOf(20.0), baseTareKg = 0.0, isTotalMode = false), 0.01)
        assertEquals(20.0, WeightCalculator.calculatePlateLoadedTotalWeight(listOf(20.0), baseTareKg = 0.0, isTotalMode = true), 0.01)
        assertEquals(50.0, WeightCalculator.calculatePlateLoadedTotalWeight(listOf(20.0), baseTareKg = 10.0, isTotalMode = false), 0.01)
        assertEquals(listOf(20.0), WeightCalculator.decomposePlateLoadedTarget(40.0, baseTareKg = 0.0, isTotalMode = false))
        assertEquals(listOf(20.0, 20.0), WeightCalculator.decomposePlateLoadedTarget(40.0, baseTareKg = 0.0, isTotalMode = true))

        // 1) No history -> starts at 0 kg
        val noHistorySuggestion = com.example.data.repository.ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = emptyList(),
            exerciseNameOrId = found.name,
            equipment = found.equipment,
            targetReps = 10
        )
        assertEquals(0f, noHistorySuggestion.suggestedWeightKg, 0.01f)
        assertEquals("default", noHistorySuggestion.strategyId)

        // 2) Linked RDL barbell history (60 kg total barbell -> 40 kg plate equivalent on machine)
        val rdlExercise = com.example.data.model.WorkoutExercise(
            id = "ex_rdl_hist",
            exerciseId = "costas_16",
            name = "Terra Romeno com Barra (RDL)",
            category = "Posterior de Coxa",
            equipment = "Barra",
            sets = listOf(
                com.example.data.model.WorkoutSet(id = "s1", index = 1, reps = 10, weight = 60f, completed = true),
                com.example.data.model.WorkoutSet(id = "s2", index = 2, reps = 10, weight = 60f, completed = true),
                com.example.data.model.WorkoutSet(id = "s3", index = 3, reps = 10, weight = 60f, completed = true)
            )
        )
        val rdlHistory = listOf(
            com.example.data.model.WorkoutHistoryEntry(
                id = "hist_rdl",
                workoutId = "w_fb_c",
                workoutName = "Full Body C",
                date = 1_700_000_000_000L,
                durationSeconds = 2400L,
                totalWeight = 1800f,
                exercisesCompletedCount = 1,
                exercisesJson = com.example.utils.JsonUtils.serializeWorkoutExercises(listOf(rdlExercise))
            )
        )
        val linkedSuggestion = com.example.data.repository.ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = rdlHistory,
            exerciseNameOrId = found.name,
            equipment = found.equipment,
            targetReps = 10
        )
        assertEquals("linked_variation_rdl", linkedSuggestion.strategyId)
        assertEquals(40f, linkedSuggestion.suggestedWeightKg, 0.01f)

        // 3) Direct machine history at 30 kg hitting target reps progresses to 35 kg
        val directMachineEx = com.example.data.model.WorkoutExercise(
            id = "ex_bb_rdl_hist",
            exerciseId = found.id,
            name = found.name,
            category = found.category,
            equipment = found.equipment,
            sets = listOf(
                com.example.data.model.WorkoutSet(id = "m1", index = 1, reps = 10, weight = 30f, completed = true),
                com.example.data.model.WorkoutSet(id = "m2", index = 2, reps = 10, weight = 30f, completed = true)
            )
        )
        val directHistory = rdlHistory + com.example.data.model.WorkoutHistoryEntry(
            id = "hist_bb_rdl",
            workoutId = "w_fb_c_2",
            workoutName = "Full Body C",
            date = 1_700_100_000_000L,
            durationSeconds = 2400L,
            totalWeight = 600f,
            exercisesCompletedCount = 1,
            exercisesJson = com.example.utils.JsonUtils.serializeWorkoutExercises(listOf(directMachineEx))
        )
        val directSuggestion = com.example.data.repository.ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = directHistory,
            exerciseNameOrId = found.name,
            equipment = found.equipment,
            targetReps = 10
        )
        assertTrue(directSuggestion.progressionApplied)
        assertEquals(30f, directSuggestion.previousWeightKg, 0.01f)
        assertEquals(35f, directSuggestion.suggestedWeightKg, 0.01f)

        // 4) Barbell RDL stays isolated from machine-only history
        val barbellSuggestion = com.example.data.repository.ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = listOf(directHistory.last()),
            exerciseNameOrId = "Terra Romeno com Barra (RDL)",
            equipment = "Barra",
            targetReps = 10
        )
        assertEquals("default", barbellSuggestion.strategyId)
    }
}

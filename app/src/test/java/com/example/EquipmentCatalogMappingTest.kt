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
}

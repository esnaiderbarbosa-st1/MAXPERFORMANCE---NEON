package com.example.nutri.data

import com.example.nutri.models.BioAnalysisScenario
import com.example.nutri.models.BioRecalibrationProposal
import com.example.nutri.models.BioimpedanceDelta
import com.example.nutri.models.BioimpedanceEntry
import com.example.nutri.models.MacroTargets
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Motor de Bioimpedancia Fitdays (8 Eletrodos) e Recalibragem Assistida do MAX NUTRI.
 * - Fornece as linhas de base oficiais (30/11/2026) para Esnaider e Alyne.
 * - Calcula deltas evolutivos contra a linha de base e contra a medicao anterior.
 * - Avalia ciclos de 3 a 4 semanas (plateaus >= 21 dias, perda de gordura saudavel ou
 *   queda de massa muscular / hidratacao baixa) e gera propostas de recalibragem que
 *   EXIGEM confirmacao manual do usuario antes de alterar qualquer meta.
 */
object NutriBioimpedanceAnalyzer {

    const val BASELINE_DATE_KEY = "2026-11-30"
    const val PLATEAU_MIN_DAYS = 21

    const val ESNAIDER_MIN_WATER_PCT = 50.0
    const val ALYNE_MIN_WATER_PCT = 45.0

    private const val MUSCLE_LOSS_THRESHOLD_KG = -0.5
    private const val WEIGHT_PLATEAU_THRESHOLD_KG = -0.4
    private const val BODY_FAT_PLATEAU_THRESHOLD_PCT = -0.4

    private const val ESNAIDER_SAFE_PROTEIN_FLOOR_G = 185.0
    private const val ALYNE_SAFE_PROTEIN_FLOOR_G = 120.0
    private const val ESNAIDER_MIN_CARBS_G = 80.0
    private const val ALYNE_MIN_CARBS_G = 70.0

    fun defaultBaselineFor(profileId: NutriProfileId): BioimpedanceEntry = when (profileId) {
        NutriProfileId.ESNAIDER -> BioimpedanceEntry(
            id = "bio_baseline_esnaider",
            dateKey = BASELINE_DATE_KEY,
            weightKg = 87.3,
            bodyFatPercent = 23.6,
            muscleMassKg = 63.3,
            visceralFat = 12.0,
            bodyWaterPercent = 52.7,
            segmentalNotes = "Linha de base Fitdays 8 eletrodos (30/11/2026).",
            isBaseline = true,
            sourceLabel = "Linha de Base",
            timestampMs = 1L
        )
        NutriProfileId.ALYNE -> BioimpedanceEntry(
            id = "bio_baseline_alyne",
            dateKey = BASELINE_DATE_KEY,
            weightKg = 69.9,
            bodyFatPercent = 40.7,
            muscleMassKg = 38.9,
            visceralFat = null,
            bodyWaterPercent = 43.8,
            segmentalNotes = "Linha de base Fitdays 8 eletrodos (30/11/2026).",
            isBaseline = true,
            sourceLabel = "Linha de Base",
            timestampMs = 1L
        )
    }

    fun activeTargetsFor(profileId: NutriProfileId, config: NutriProfileConfig): MacroTargets {
        return config.customTargetsOverride ?: NutriPlansCatalog.targetsFor(profileId)
    }

    fun waterFloorFor(profileId: NutriProfileId): Double = when (profileId) {
        NutriProfileId.ESNAIDER -> ESNAIDER_MIN_WATER_PCT
        NutriProfileId.ALYNE -> ALYNE_MIN_WATER_PCT
    }

    fun sortChronological(entries: List<BioimpedanceEntry>): List<BioimpedanceEntry> {
        return entries.sortedWith(
            compareBy<BioimpedanceEntry> { it.dateKey }
                .thenByDescending { it.isBaseline }
                .thenBy { it.timestampMs }
        )
    }

    fun computeDelta(
        reference: BioimpedanceEntry,
        current: BioimpedanceEntry
    ): BioimpedanceDelta {
        val visceralDelta = if (reference.visceralFat != null && current.visceralFat != null) {
            roundOneDecimal(current.visceralFat - reference.visceralFat)
        } else {
            null
        }
        return BioimpedanceDelta(
            weightDeltaKg = roundOneDecimal(current.weightKg - reference.weightKg),
            bodyFatDeltaPct = roundOneDecimal(current.bodyFatPercent - reference.bodyFatPercent),
            muscleMassDeltaKg = roundOneDecimal(current.muscleMassKg - reference.muscleMassKg),
            visceralFatDelta = visceralDelta,
            bodyWaterDeltaPct = roundOneDecimal(current.bodyWaterPercent - reference.bodyWaterPercent),
            daysBetween = daysBetween(reference.dateKey, current.dateKey)
        )
    }

    fun daysBetween(startDateKey: String, endDateKey: String): Int {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val start = sdf.parse(startDateKey)?.time ?: return 0
            val end = sdf.parse(endDateKey)?.time ?: return 0
            ((end - start) / 86_400_000L).toInt()
        }.getOrDefault(0)
    }

    /**
     * Avalia a evolucao entre a penultima medicao (ou linha de base) e a medicao mais recente.
     * Nunca altera metas automaticamente: apenas retorna uma proposta revisavel.
     */
    fun analyze(
        profileId: NutriProfileId,
        entries: List<BioimpedanceEntry>,
        currentTargets: MacroTargets
    ): BioRecalibrationProposal {
        val sorted = sortChronological(entries)
        val latest = sorted.lastOrNull() ?: defaultBaselineFor(profileId)
        val waterFloor = waterFloorFor(profileId)
        val lowHydration = latest.bodyWaterPercent < waterFloor

        if (sorted.size < 2) {
            val hydrationNote = if (lowHydration) {
                "Atencao inicial: agua corporal em ${NutriCalculator.formatDec(latest.bodyWaterPercent)}% (abaixo de ${NutriCalculator.formatDec(waterFloor)}%). Priorize bater a meta diaria de hidratacao (${NutriCalculator.formatInt(currentTargets.waterMl)} ml)."
            } else {
                "Hidratacao inicial dentro da faixa de referencia (${NutriCalculator.formatDec(latest.bodyWaterPercent)}%)."
            }
            return BioRecalibrationProposal(
                scenario = BioAnalysisScenario.BASELINE_ONLY,
                title = "Linha de Base Registrada",
                summary = "Aguardando proxima medicao Fitdays (ciclo recomendado de 3 a 4 semanas) para avaliar evolucao.",
                guidance = hydrationNote,
                currentTargets = currentTargets,
                suggestedTargets = currentTargets,
                hasTargetAdjustment = false,
                deltaCalories = 0,
                deltaCarbsG = 0.0,
                deltaProteinG = 0.0,
                deltaWaterMl = 0,
                referenceMeasurementId = latest.id,
                daysSinceReference = 0,
                lowHydrationAlert = lowHydration
            )
        }

        val reference = sorted[sorted.size - 2]
        val delta = computeDelta(reference, latest)
        val daysElapsed = delta.daysBetween

        val muscleDropDetected = delta.muscleMassDeltaKg <= MUSCLE_LOSS_THRESHOLD_KG
        val safeProteinFloor = if (profileId == NutriProfileId.ESNAIDER) {
            ESNAIDER_SAFE_PROTEIN_FLOOR_G
        } else {
            ALYNE_SAFE_PROTEIN_FLOOR_G
        }
        val minCarbsFloor = if (profileId == NutriProfileId.ESNAIDER) {
            ESNAIDER_MIN_CARBS_G
        } else {
            ALYNE_MIN_CARBS_G
        }

        // Cenario 3 (Prioridade de seguranca): Queda de massa muscular ou hidratacao baixa
        if (muscleDropDetected || lowHydration) {
            val reliefKcal = if (profileId == NutriProfileId.ESNAIDER) 120 else 100
            val reliefCarbsG = roundOneDecimal(reliefKcal / 4.0)
            val targetProtein = max(currentTargets.proteinG, safeProteinFloor)
            val deltaProtein = roundOneDecimal(targetProtein - currentTargets.proteinG)
            val deltaWater = if (lowHydration) 250 else 0

            val suggested = currentTargets.copy(
                calories = currentTargets.calories + reliefKcal + (deltaProtein * 4.0).roundToInt(),
                proteinG = targetProtein,
                carbsG = roundOneDecimal(currentTargets.carbsG + reliefCarbsG),
                waterMl = currentTargets.waterMl + deltaWater
            )

            val reasons = mutableListOf<String>()
            if (muscleDropDetected) {
                reasons.add("queda de massa muscular (${signedDec(delta.muscleMassDeltaKg)} kg)")
            }
            if (lowHydration) {
                reasons.add(
                    "agua corporal baixa (${NutriCalculator.formatDec(latest.bodyWaterPercent)}% < ${NutriCalculator.formatDec(waterFloor)}%)"
                )
            }

            return BioRecalibrationProposal(
                scenario = BioAnalysisScenario.MUSCLE_LOSS_OR_LOW_HYDRATION,
                title = "Alerta: Proteger Massa Muscular e Hidratacao",
                summary = "Detectado: ${reasons.joinToString(" e ")} em $daysElapsed dia(s).",
                guidance = "Evite cortar mais calorias agora. Sugerimos aliviar levemente o deficit (+${reliefKcal} kcal em carboidratos), garantir o piso proteico e reforcar a ingestao de agua.",
                currentTargets = currentTargets,
                suggestedTargets = suggested,
                hasTargetAdjustment = true,
                deltaCalories = suggested.calories - currentTargets.calories,
                deltaCarbsG = reliefCarbsG,
                deltaProteinG = deltaProtein,
                deltaWaterMl = deltaWater,
                referenceMeasurementId = latest.id,
                daysSinceReference = daysElapsed,
                lowHydrationAlert = lowHydration
            )
        }

        // Cenario 2: Plato (>= 21 dias sem reducao relevante de peso ou % gordura)
        val noRelevantWeightDrop = delta.weightDeltaKg > WEIGHT_PLATEAU_THRESHOLD_KG
        val noRelevantFatDrop = delta.bodyFatDeltaPct > BODY_FAT_PLATEAU_THRESHOLD_PCT
        if (daysElapsed >= PLATEAU_MIN_DAYS && noRelevantWeightDrop && noRelevantFatDrop) {
            val rawCutKcal = if (profileId == NutriProfileId.ESNAIDER) 120 else 100
            val desiredCarbCut = roundOneDecimal(rawCutKcal / 4.0)
            val actualCarbs = max(minCarbsFloor, roundOneDecimal(currentTargets.carbsG - desiredCarbCut))
            val actualCarbDelta = roundOneDecimal(actualCarbs - currentTargets.carbsG) // negativo
            val actualKcalDelta = (actualCarbDelta * 4.0).roundToInt()
            val preservedProtein = max(currentTargets.proteinG, safeProteinFloor)

            val suggested = currentTargets.copy(
                calories = currentTargets.calories + actualKcalDelta,
                proteinG = preservedProtein,
                carbsG = actualCarbs
            )

            return BioRecalibrationProposal(
                scenario = BioAnalysisScenario.PLATEAU,
                title = "Plato Detectado ($daysElapsed dias)",
                summary = "Variacao em $daysElapsed dias: peso ${signedDec(delta.weightDeltaKg)} kg e gordura ${signedDec(delta.bodyFatDeltaPct)}%.",
                guidance = "Sem reducao relevante apos 3 semanas. Sugerimos leve ajuste de ${actualKcalDelta} kcal reduzindo apenas carboidratos (${signedDec(actualCarbDelta)}g), preservando integralmente o piso seguro de proteina (${NutriCalculator.formatDec(preservedProtein)}g).",
                currentTargets = currentTargets,
                suggestedTargets = suggested,
                hasTargetAdjustment = actualKcalDelta != 0,
                deltaCalories = actualKcalDelta,
                deltaCarbsG = actualCarbDelta,
                deltaProteinG = roundOneDecimal(preservedProtein - currentTargets.proteinG),
                deltaWaterMl = 0,
                referenceMeasurementId = latest.id,
                daysSinceReference = daysElapsed,
                lowHydrationAlert = false
            )
        }

        // Cenario 1: Evolucao saudavel (perda de gordura preservando massa muscular) ou ciclo em andamento
        val isFatLossConfirmed = delta.bodyFatDeltaPct <= BODY_FAT_PLATEAU_THRESHOLD_PCT ||
            delta.weightDeltaKg <= WEIGHT_PLATEAU_THRESHOLD_KG
        val title = if (isFatLossConfirmed) {
            "Evolucao Saudavel: Manter Meta Atual"
        } else {
            "Ciclo em Andamento ($daysElapsed dias): Manter Meta"
        }
        val summary = "Comparado a ${NutriCalculator.formatDateBr(reference.dateKey)}: " +
            "peso ${signedDec(delta.weightDeltaKg)} kg | gordura ${signedDec(delta.bodyFatDeltaPct)}% | " +
            "musculo ${signedDec(delta.muscleMassDeltaKg)} kg."
        val guidance = if (isFatLossConfirmed) {
            "Reducao consistente de peso/gordura com preservacao da massa muscular e hidratacao adequada. Mantenha a meta atual do plano."
        } else {
            "Massa muscular e hidratacao preservadas. Aguarde completar pelo menos $PLATEAU_MIN_DAYS dias de ciclo consistente antes de ajustar calorias."
        }

        return BioRecalibrationProposal(
            scenario = BioAnalysisScenario.HEALTHY_FAT_LOSS,
            title = title,
            summary = summary,
            guidance = guidance,
            currentTargets = currentTargets,
            suggestedTargets = currentTargets,
            hasTargetAdjustment = false,
            deltaCalories = 0,
            deltaCarbsG = 0.0,
            deltaProteinG = 0.0,
            deltaWaterMl = 0,
            referenceMeasurementId = latest.id,
            daysSinceReference = daysElapsed,
            lowHydrationAlert = false
        )
    }

    fun signedDec(value: Double): String {
        val rounded = roundOneDecimal(value)
        return when {
            rounded > 0.0 -> "+${NutriCalculator.formatDec(rounded)}"
            rounded < 0.0 -> NutriCalculator.formatDec(rounded)
            else -> "0,0"
        }
    }

    private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}

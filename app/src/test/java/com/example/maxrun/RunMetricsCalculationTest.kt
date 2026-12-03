package com.example.maxrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunMetricsCalculationTest {

    @Test
    fun calculateRealSplits_returnsDistinctRealPacesInsteadOfGlobalAverage() {
        val points = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 120_000L, distanceMeters = 500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 240_000L, distanceMeters = 1000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 390_000L, distanceMeters = 1500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 540_000L, distanceMeters = 2000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 720_000L, distanceMeters = 2500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 900_000L, distanceMeters = 3000.0, isMainBlock = true)
        )

        val kmSplits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = false
        )

        assertEquals(3, kmSplits.size)

        assertEquals(1, kmSplits[0].index)
        assertEquals(1000.0, kmSplits[0].distanceMeters, 0.01)
        assertEquals(240L, kmSplits[0].durationSec)
        assertEquals(240L, kmSplits[0].paceSecPerKm)

        assertEquals(2, kmSplits[1].index)
        assertEquals(1000.0, kmSplits[1].distanceMeters, 0.01)
        assertEquals(300L, kmSplits[1].durationSec)
        assertEquals(300L, kmSplits[1].paceSecPerKm)

        assertEquals(3, kmSplits[2].index)
        assertEquals(1000.0, kmSplits[2].distanceMeters, 0.01)
        assertEquals(360L, kmSplits[2].durationSec)
        assertEquals(360L, kmSplits[2].paceSecPerKm)

        val quarterKmSplits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 250.0,
            onlyMainBlock = false
        )

        assertEquals(12, quarterKmSplits.size)
        assertEquals(60L, quarterKmSplits[0].durationSec)
        assertEquals(240L, quarterKmSplits[0].paceSecPerKm)
        assertEquals(75L, quarterKmSplits[4].durationSec)
        assertEquals(300L, quarterKmSplits[4].paceSecPerKm)
        assertEquals(90L, quarterKmSplits[8].durationSec)
        assertEquals(360L, quarterKmSplits[8].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_strictMainBlockFilterExcludesWarmupAndCooldown() {
        val points = listOf(
            // Warmup: 0m -> 1000m in 420s (7:00/km)
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = false),
            GpsTrackPoint(timestampMs = 210_000L, distanceMeters = 500.0, isMainBlock = false),
            GpsTrackPoint(timestampMs = 420_000L, distanceMeters = 1000.0, isMainBlock = false),
            // Main block: 1000m -> 3000m (2000m total)
            GpsTrackPoint(timestampMs = 420_000L, distanceMeters = 1000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 535_000L, distanceMeters = 1500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 650_000L, distanceMeters = 2000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 775_000L, distanceMeters = 2500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 900_000L, distanceMeters = 3000.0, isMainBlock = true),
            // Cooldown: 3000m -> 4000m in 450s (7:30/km)
            GpsTrackPoint(timestampMs = 1_125_000L, distanceMeters = 3500.0, isMainBlock = false),
            GpsTrackPoint(timestampMs = 1_350_000L, distanceMeters = 4000.0, isMainBlock = false)
        )

        val mainSplits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = true
        )

        assertEquals(2, mainSplits.size)

        assertEquals(1, mainSplits[0].index)
        assertEquals(1000.0, mainSplits[0].distanceMeters, 0.01)
        assertEquals(230L, mainSplits[0].durationSec)
        assertEquals(230L, mainSplits[0].paceSecPerKm)

        assertEquals(2, mainSplits[1].index)
        assertEquals(1000.0, mainSplits[1].distanceMeters, 0.01)
        assertEquals(250L, mainSplits[1].durationSec)
        assertEquals(250L, mainSplits[1].paceSecPerKm)

        val totalMainDistance = mainSplits.sumOf { it.distanceMeters }
        val totalMainDuration = mainSplits.sumOf { it.durationSec }
        assertEquals(2000.0, totalMainDistance, 0.01)
        assertEquals(480L, totalMainDuration)
    }

    @Test
    fun calculateRealSplits_usesRawMillisecondsWithoutPrematureRoundingOn250mSplit() {
        // 250 m in 61.4 s (61400 ms): exact pace = 61.4 * 4 = 245.6 s/km -> 246 s/km (NOT 61 * 4 = 244)
        val points = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 61_400L, distanceMeters = 250.0, isMainBlock = true)
        )

        val splits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 250.0,
            onlyMainBlock = false
        )

        assertEquals(1, splits.size)
        assertEquals(61L, splits[0].durationSec)
        assertEquals(246L, splits[0].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_ignoresTinyPartialBelowThresholdAndEmitsAboveThreshold() {
        // 1003 m with 1000 m split -> threshold = max(20.0, 50.0) = 50.0 m -> 3 m remainder ignored
        val belowThresholdPoints = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 300_000L, distanceMeters = 1000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 301_000L, distanceMeters = 1003.0, isMainBlock = true)
        )
        val splitsBelow = calculateRealSplits(
            points = belowThresholdPoints,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = false
        )
        assertEquals(1, splitsBelow.size)
        assertEquals(1000.0, splitsBelow[0].distanceMeters, 0.01)

        // 1060 m with 1000 m split -> 60 m >= 50.0 m -> partial split emitted with raw-ms pace
        val aboveThresholdPoints = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 300_000L, distanceMeters = 1000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 318_600L, distanceMeters = 1060.0, isMainBlock = true)
        )
        val splitsAbove = calculateRealSplits(
            points = aboveThresholdPoints,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = false
        )
        assertEquals(2, splitsAbove.size)
        assertEquals(60.0, splitsAbove[1].distanceMeters, 0.01)
        assertEquals(19L, splitsAbove[1].durationSec)
        assertEquals(310L, splitsAbove[1].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_doesNotInflateSplitTimeAcrossPauseOrMiddleNonMainGap() {
        // Explicit stationary pause of 120s in the middle of a 1000 m split
        val pausePoints = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 150_000L, distanceMeters = 500.0, isMainBlock = true),
            // 120s pause with ~0m movement
            GpsTrackPoint(timestampMs = 270_000L, distanceMeters = 500.2, isMainBlock = true),
            GpsTrackPoint(timestampMs = 420_000L, distanceMeters = 1000.2, isMainBlock = true)
        )

        val pauseSplits = calculateRealSplits(
            points = pausePoints,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = false
        )
        assertEquals(1, pauseSplits.size)
        assertEquals(300L, pauseSplits[0].durationSec)
        assertEquals(300L, pauseSplits[0].paceSecPerKm)

        // Non-main-block interruption in the middle when onlyMainBlock == true
        val middleGapPoints = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 120_000L, distanceMeters = 500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 180_000L, distanceMeters = 550.0, isMainBlock = false),
            GpsTrackPoint(timestampMs = 300_000L, distanceMeters = 600.0, isMainBlock = false),
            GpsTrackPoint(timestampMs = 360_000L, distanceMeters = 600.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 480_000L, distanceMeters = 1100.0, isMainBlock = true)
        )

        val gapSplits = calculateRealSplits(
            points = middleGapPoints,
            splitDistanceMeters = 1000.0,
            onlyMainBlock = true
        )
        assertEquals(1, gapSplits.size)
        assertEquals(240L, gapSplits[0].durationSec)
        assertEquals(240L, gapSplits[0].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_handlesEmptyUnorderedDuplicateAndInvalidSplitDistance() {
        assertTrue(calculateRealSplits(emptyList(), 1000.0, onlyMainBlock = false).isEmpty())

        val singlePoint = listOf(GpsTrackPoint(0L, 0.0, true))
        assertTrue(calculateRealSplits(singlePoint, 1000.0, onlyMainBlock = false).isEmpty())

        val unorderedWithDuplicates = listOf(
            GpsTrackPoint(timestampMs = 240_000L, distanceMeters = 1000.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 120_000L, distanceMeters = 500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 120_000L, distanceMeters = 500.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true)
        )

        assertTrue(calculateRealSplits(unorderedWithDuplicates, 0.0, onlyMainBlock = false).isEmpty())
        assertTrue(calculateRealSplits(unorderedWithDuplicates, -500.0, onlyMainBlock = false).isEmpty())

        val splits = calculateRealSplits(unorderedWithDuplicates, 1000.0, onlyMainBlock = false)
        assertEquals(1, splits.size)
        assertEquals(240L, splits[0].durationSec)
        assertEquals(240L, splits[0].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_doesNotDoubleCountOnDistanceRegression() {
        // Sequence 0 -> 250 -> 240 -> 260 -> 500 m must total 500 m (NOT 510 m).
        // With splitDistanceMeters = 250.0, emits exactly 2 splits of 250 m each.
        // Also verify 0 -> 250 -> 240 -> 260 m with splitDistanceMeters = 500.0 totals 260 m (NOT 270 m).
        val points = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 60_000L, distanceMeters = 250.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 62_000L, distanceMeters = 240.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 65_000L, distanceMeters = 260.0, isMainBlock = true)
        )

        val splits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 500.0,
            onlyMainBlock = false
        )

        assertEquals(1, splits.size)
        assertEquals(260.0, splits[0].distanceMeters, 0.01)
        assertEquals(65L, splits[0].durationSec)
        assertEquals(250L, splits[0].paceSecPerKm)
    }

    @Test
    fun calculateRealSplits_advancesDistanceOnSameTimestampWithPositiveDelta() {
        // Two consecutive points share timestampMs = 60_000L while distance advances 200 -> 250 m.
        // Segment must advance distance with 0 ms elapsed time rather than being discarded.
        val points = listOf(
            GpsTrackPoint(timestampMs = 0L, distanceMeters = 0.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 60_000L, distanceMeters = 200.0, isMainBlock = true),
            GpsTrackPoint(timestampMs = 60_000L, distanceMeters = 250.0, isMainBlock = true)
        )

        val splits = calculateRealSplits(
            points = points,
            splitDistanceMeters = 250.0,
            onlyMainBlock = false
        )

        assertEquals(1, splits.size)
        assertEquals(250.0, splits[0].distanceMeters, 0.01)
        assertEquals(60L, splits[0].durationSec)
        assertEquals(240L, splits[0].paceSecPerKm)
    }

    @Test
    fun calculateCadenceAndStride_enforcesMainBlockCoherenceAndSafeFallbacks() {
        // 1. mainBlockSteps is null while mainBlockDurationSec is provided -> uses session totals.
        val missingMainSteps = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = null,
            mainBlockDurationSec = 600L,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = null,
            maxWindowStrideCm = null,
            mainBlockDistanceMeters = 2500.0
        )
        assertEquals(180, missingMainSteps.avgCadencePpm)
        assertNull(missingMainSteps.maxCadencePpm)
        assertEquals(125, missingMainSteps.avgStrideCm)
        assertNull(missingMainSteps.maxStrideCm)

        // 2. mainBlockSteps != null with mainBlockDurationSec == null -> falls back to session totals for BOTH.
        val missingMainDuration = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = 1860,
            mainBlockDurationSec = null,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = null,
            maxWindowStrideCm = null,
            mainBlockDistanceMeters = 2600.0
        )
        assertEquals(180, missingMainDuration.avgCadencePpm)
        assertEquals(125, missingMainDuration.avgStrideCm)
        assertNull(missingMainDuration.maxCadencePpm)
        assertNull(missingMainDuration.maxStrideCm)

        // 3. mainBlockSteps and mainBlockDurationSec present, but mainBlockDistanceMeters == null
        // -> must NOT mix main block cadence with total stride; falls back to session totals for BOTH.
        val missingMainDistance = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = 1860,
            mainBlockDurationSec = 600L,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = null,
            maxWindowStrideCm = null,
            mainBlockDistanceMeters = null
        )
        assertEquals(180, missingMainDistance.avgCadencePpm)
        assertEquals(125, missingMainDistance.avgStrideCm)

        // 4. All three main block metrics provided -> BOTH cadence and stride calculated from main block.
        // Main block: 1860 steps in 600s -> 186 ppm; 2604 m / 1860 steps -> 140 cm.
        val coherentMainBlock = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = 1860,
            mainBlockDurationSec = 600L,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = 198,
            maxWindowStrideCm = 148,
            mainBlockDistanceMeters = 2604.0
        )
        assertEquals(186, coherentMainBlock.avgCadencePpm)
        assertEquals(198, coherentMainBlock.maxCadencePpm)
        assertEquals(140, coherentMainBlock.avgStrideCm)
        assertEquals(148, coherentMainBlock.maxStrideCm)
    }
}

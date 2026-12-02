package com.example.maxrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun calculateCadenceAndStride_neverMixesDivisorsAndNeverDuplicatesAvgToMax() {
        // Scenario 1: mainBlockSteps is null while mainBlockDurationSec is provided.
        // Must NOT divide totalSteps (3600) by mainBlockDurationSec (600) -> 360 ppm.
        // Must fall back to totalSteps / totalDurationSec (3600 / 1200) -> 180 ppm.
        // Without window peaks, max values must remain null.
        val fallbackResult = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = null,
            mainBlockDurationSec = 600L,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = null,
            maxWindowStrideCm = null
        )

        assertEquals(180, fallbackResult.avgCadencePpm)
        assertNull(fallbackResult.maxCadencePpm)
        assertEquals(125, fallbackResult.avgStrideCm)
        assertNull(fallbackResult.maxStrideCm)

        // Scenario 2: both mainBlockSteps and mainBlockDurationSec provided, plus real window peaks.
        val mainBlockResult = calculateCadenceAndStride(
            totalSteps = 3600,
            totalDurationSec = 1200L,
            mainBlockSteps = 1860,
            mainBlockDurationSec = 600L,
            totalDistanceMeters = 4500.0,
            maxWindowCadencePpm = 198,
            maxWindowStrideCm = 142
        )

        assertEquals(186, mainBlockResult.avgCadencePpm)
        assertEquals(198, mainBlockResult.maxCadencePpm)
        assertEquals(125, mainBlockResult.avgStrideCm)
        assertEquals(142, mainBlockResult.maxStrideCm)
    }
}

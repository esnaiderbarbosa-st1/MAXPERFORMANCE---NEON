package com.example.maxrun

import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class GpsTrackPoint(
    val timestampMs: Long,
    val distanceMeters: Double,
    val isMainBlock: Boolean
)

data class SplitResult(
    val index: Int,
    val distanceMeters: Double,
    val durationSec: Long,
    val paceSecPerKm: Long
)

data class CadenceStrideResult(
    val avgCadencePpm: Int?,
    val maxCadencePpm: Int?,
    val avgStrideCm: Int?,
    val maxStrideCm: Int?
)

private const val PAUSE_MIN_DURATION_MS = 10_000L
private const val PAUSE_MAX_DISPLACEMENT_METERS = 1.0
private const val SLOW_PAUSE_MIN_DURATION_MS = 15_000L
private const val SLOW_PAUSE_MAX_SPEED_MPS = 0.15

fun calculateRealSplits(
    points: List<GpsTrackPoint>,
    splitDistanceMeters: Double,
    onlyMainBlock: Boolean
): List<SplitResult> {
    if (splitDistanceMeters <= 0.0 || points.size < 2) return emptyList()

    val sortedPoints = points.sortedWith(
        compareBy<GpsTrackPoint> { it.timestampMs }.thenBy { it.distanceMeters }
    )

    val splits = mutableListOf<SplitResult>()
    var splitIndex = 1
    var splitAccumDist = 0.0
    var splitAccumMs = 0.0

    var prevPoint = sortedPoints.first()
    var maxDistanceSeen = prevPoint.distanceMeters

    for (i in 1 until sortedPoints.size) {
        val currPoint = sortedPoints[i]

        if (onlyMainBlock && (!prevPoint.isMainBlock || !currPoint.isMainBlock)) {
            maxDistanceSeen = maxOf(maxDistanceSeen, currPoint.distanceMeters)
            prevPoint = currPoint
            continue
        }

        val deltaMs = (currPoint.timestampMs - prevPoint.timestampMs).coerceAtLeast(0L)
        val segDist = (currPoint.distanceMeters - maxDistanceSeen).coerceAtLeast(0.0)
        maxDistanceSeen = maxOf(maxDistanceSeen, currPoint.distanceMeters)

        if (deltaMs == 0L && segDist <= 0.0) {
            prevPoint = currPoint
            continue
        }

        val isPauseGap = (deltaMs >= PAUSE_MIN_DURATION_MS && segDist <= PAUSE_MAX_DISPLACEMENT_METERS) ||
            (deltaMs >= SLOW_PAUSE_MIN_DURATION_MS && (segDist / (deltaMs / 1000.0)) < SLOW_PAUSE_MAX_SPEED_MPS)
        if (isPauseGap) {
            prevPoint = currPoint
            continue
        }

        if (segDist <= 0.0) {
            splitAccumMs += deltaMs.toDouble()
            prevPoint = currPoint
            continue
        }

        var remSegDist = segDist
        var remSegMs = deltaMs.toDouble()

        while (splitAccumDist + remSegDist + 1e-6 >= splitDistanceMeters) {
            val neededDist = (splitDistanceMeters - splitAccumDist).coerceAtLeast(0.0)
            val fraction = (neededDist / remSegDist).coerceIn(0.0, 1.0)
            val usedMs = remSegMs * fraction

            val rawMs = (splitAccumMs + usedMs).roundToLong().coerceAtLeast(0L)
            val splitDurationSec = (rawMs / 1000.0).roundToLong()
            val paceSecPerKm = ((rawMs / 1000.0) * 1000.0 / splitDistanceMeters).roundToLong()

            splits.add(
                SplitResult(
                    index = splitIndex,
                    distanceMeters = splitDistanceMeters,
                    durationSec = splitDurationSec,
                    paceSecPerKm = paceSecPerKm
                )
            )

            splitIndex++
            remSegDist = (remSegDist - neededDist).coerceAtLeast(0.0)
            remSegMs = (remSegMs - usedMs).coerceAtLeast(0.0)
            splitAccumDist = 0.0
            splitAccumMs = 0.0
            if (remSegDist <= 1e-6) break
        }

        splitAccumDist += remSegDist
        splitAccumMs += remSegMs
        prevPoint = currPoint
    }

    val minPartialDistanceMeters = maxOf(20.0, splitDistanceMeters * 0.05)
    if (splitAccumDist >= minPartialDistanceMeters) {
        val rawMs = splitAccumMs.roundToLong().coerceAtLeast(0L)
        val remainingDurationSec = (rawMs / 1000.0).roundToLong()
        val paceSecPerKm = ((rawMs / 1000.0) * 1000.0 / splitAccumDist).roundToLong()
        splits.add(
            SplitResult(
                index = splitIndex,
                distanceMeters = splitAccumDist,
                durationSec = remainingDurationSec,
                paceSecPerKm = paceSecPerKm
            )
        )
    }

    return splits
}

fun calculateCadenceAndStride(
    totalSteps: Int,
    totalDurationSec: Long,
    mainBlockSteps: Int?,
    mainBlockDurationSec: Long?,
    totalDistanceMeters: Double,
    maxWindowCadencePpm: Int?,
    maxWindowStrideCm: Int?,
    mainBlockDistanceMeters: Double? = null
): CadenceStrideResult {
    val useMainBlock = mainBlockSteps != null &&
        mainBlockSteps > 0 &&
        mainBlockDurationSec != null &&
        mainBlockDurationSec > 0L &&
        mainBlockDistanceMeters != null &&
        mainBlockDistanceMeters > 0.0

    val effectiveSteps: Int
    val effectiveDurationSec: Long
    val effectiveDistanceMeters: Double

    if (useMainBlock) {
        effectiveSteps = mainBlockSteps!!
        effectiveDurationSec = mainBlockDurationSec!!
        effectiveDistanceMeters = mainBlockDistanceMeters!!
    } else {
        effectiveSteps = totalSteps
        effectiveDurationSec = totalDurationSec
        effectiveDistanceMeters = totalDistanceMeters
    }

    val avgCadencePpm = if (effectiveSteps > 0 && effectiveDurationSec > 0L) {
        ((effectiveSteps.toDouble() / effectiveDurationSec.toDouble()) * 60.0).roundToInt()
    } else {
        null
    }

    val avgStrideCm = if (effectiveSteps > 0 && effectiveDistanceMeters > 0.0) {
        ((effectiveDistanceMeters * 100.0) / effectiveSteps.toDouble()).roundToInt()
    } else {
        null
    }

    val maxCadencePpm = maxWindowCadencePpm?.takeIf { it > 0 }
    val maxStrideCm = maxWindowStrideCm?.takeIf { it > 0 }

    return CadenceStrideResult(
        avgCadencePpm = avgCadencePpm,
        maxCadencePpm = maxCadencePpm,
        avgStrideCm = avgStrideCm,
        maxStrideCm = maxStrideCm
    )
}

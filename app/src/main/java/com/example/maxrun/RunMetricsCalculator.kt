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

fun calculateRealSplits(
    points: List<GpsTrackPoint>,
    splitDistanceMeters: Double,
    onlyMainBlock: Boolean
): List<SplitResult> {
    if (splitDistanceMeters <= 0.0) return emptyList()

    val scopedPoints = if (onlyMainBlock) {
        points.filter { it.isMainBlock }
    } else {
        points
    }.sortedBy { it.timestampMs }

    if (scopedPoints.size < 2) return emptyList()

    val baseDistance = scopedPoints.first().distanceMeters
    val baseTimestampMs = scopedPoints.first().timestampMs

    val splits = mutableListOf<SplitResult>()
    var splitIndex = 1
    var splitStartDistance = 0.0
    var splitStartTimestampMs = baseTimestampMs
    var nextMilestoneDistance = splitDistanceMeters

    var prevDistance = 0.0
    var prevTimestampMs = baseTimestampMs

    for (i in 1 until scopedPoints.size) {
        val point = scopedPoints[i]
        val currDistance = (point.distanceMeters - baseDistance).coerceAtLeast(prevDistance)
        val currTimestampMs = point.timestampMs.coerceAtLeast(prevTimestampMs)

        while (currDistance + 1e-6 >= nextMilestoneDistance) {
            val segmentDistance = currDistance - prevDistance
            val fraction = if (segmentDistance > 0.0) {
                ((nextMilestoneDistance - prevDistance) / segmentDistance).coerceIn(0.0, 1.0)
            } else {
                1.0
            }
            val crossingTimestampMs = prevTimestampMs +
                ((currTimestampMs - prevTimestampMs) * fraction).roundToLong()

            val splitDist = nextMilestoneDistance - splitStartDistance
            val splitDurationSec = ((crossingTimestampMs - splitStartTimestampMs)
                .coerceAtLeast(0L) / 1000.0)
                .roundToLong()
            val paceSecPerKm = if (splitDist > 0.0) {
                ((splitDurationSec * 1000.0) / splitDist).roundToLong()
            } else {
                0L
            }

            splits.add(
                SplitResult(
                    index = splitIndex,
                    distanceMeters = splitDist,
                    durationSec = splitDurationSec,
                    paceSecPerKm = paceSecPerKm
                )
            )

            splitIndex++
            splitStartDistance = nextMilestoneDistance
            splitStartTimestampMs = crossingTimestampMs
            nextMilestoneDistance = splitIndex * splitDistanceMeters
        }

        prevDistance = currDistance
        prevTimestampMs = currTimestampMs
    }

    val remainingDistance = prevDistance - splitStartDistance
    if (remainingDistance >= 1.0) {
        val remainingDurationSec = ((prevTimestampMs - splitStartTimestampMs)
            .coerceAtLeast(0L) / 1000.0)
            .roundToLong()
        val paceSecPerKm = ((remainingDurationSec * 1000.0) / remainingDistance).roundToLong()
        splits.add(
            SplitResult(
                index = splitIndex,
                distanceMeters = remainingDistance,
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
    maxWindowStrideCm: Int?
): CadenceStrideResult {
    val avgCadencePpm = when {
        mainBlockSteps != null && mainBlockDurationSec != null &&
            mainBlockSteps > 0 && mainBlockDurationSec > 0L -> {
            ((mainBlockSteps.toDouble() / mainBlockDurationSec.toDouble()) * 60.0).roundToInt()
        }
        totalSteps > 0 && totalDurationSec > 0L -> {
            ((totalSteps.toDouble() / totalDurationSec.toDouble()) * 60.0).roundToInt()
        }
        else -> null
    }

    val avgStrideCm = if (totalSteps > 0 && totalDistanceMeters > 0.0) {
        ((totalDistanceMeters * 100.0) / totalSteps.toDouble()).roundToInt()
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

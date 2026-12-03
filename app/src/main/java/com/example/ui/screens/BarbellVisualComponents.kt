package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class PlateColor(val weight: Float, val color: Color) {
    BLUE_20KG(20.0f, Color(0xFF1976D2)),
    YELLOW_15KG(15.0f, Color(0xFFFBC02D)),
    GRAY_10KG(10.0f, Color(0xFF757575)),
    WHITE_5KG(5.0f, Color(0xFFE0E0E0)),
    GREEN_2_5KG(2.5f, Color(0xFF388E3C))
}

fun decomposeWeight(weight: Float): List<PlateColor> {
    val barWeight = 20.0f
    if (weight <= barWeight) return emptyList()
    var remainingPerSide = (weight - barWeight) / 2.0f
    val plates = mutableListOf<PlateColor>()
    val availablePlates = PlateColor.values()
    for (plate in availablePlates) {
        while (remainingPerSide >= plate.weight - 0.01f) {
            plates.add(plate)
            remainingPerSide -= plate.weight
        }
    }
    return plates
}

@Composable
fun BarbellVisual(
    weight: Float,
    modifier: Modifier = Modifier
) {
    val plates = remember(weight) {
        decomposeWeight(weight)
    }

    fun plateHeight(plate: PlateColor): Dp = when (plate) {
        PlateColor.BLUE_20KG -> 34.dp
        PlateColor.YELLOW_15KG -> 31.dp
        PlateColor.GRAY_10KG -> 27.dp
        PlateColor.WHITE_5KG -> 24.dp
        PlateColor.GREEN_2_5KG -> 20.dp
    }

    val plateWidth = 6.5.dp
    val plateSpacing = 1.dp
    val shaftWidth = 7.dp
    val collarWidth = 3.dp
    val minSleeveRemaining = 14.dp
    val platesTotalWidth = if (plates.isEmpty()) 0.dp else (plates.size * 7.5).dp
    val totalWidth = shaftWidth + collarWidth + platesTotalWidth + minSleeveRemaining

    Box(
        modifier = modifier.height(36.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(totalWidth)
                .height(2.5.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color(0xFF8E8E93))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Spacer(modifier = Modifier.width(shaftWidth))

            Box(
                modifier = Modifier
                    .width(collarWidth)
                    .height(12.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color(0xFF75757A))
                    .border(0.5.dp, Color.Black.copy(alpha = 0.6f), RoundedCornerShape(1.dp))
            )

            if (plates.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(plateSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    plates.forEach { plate ->
                        Box(
                            modifier = Modifier
                                .width(plateWidth)
                                .height(plateHeight(plate))
                                .clip(RoundedCornerShape(2.dp))
                                .background(plate.color)
                                .border(0.6.dp, Color.Black.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(minSleeveRemaining))
        }
    }
}

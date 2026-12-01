package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppMode
import com.example.ui.theme.Primary

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun AppModeSegmentedToggle(
    currentMode: AppMode,
    onModeSelected: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRunning = currentMode == AppMode.RUNNING
    val isBodybuilding = currentMode == AppMode.BODYBUILDING
    val isNutrition = currentMode == AppMode.NUTRITION
    val nutriAccent = Color(0xFF10B981)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50.dp))
            .background(com.example.ui.theme.RunColors.surface)
            .border(1.dp, com.example.ui.theme.RunColors.border, RoundedCornerShape(50.dp))
            .padding(2.dp)
            .testTag("app_mode_toggle")
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // MAX RUN
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isRunning) com.example.ui.theme.RunColors.border else Color.Transparent)
                    .clickable {
                        if (!isRunning) {
                            com.example.utils.AudioSynth.playTickSound()
                            onModeSelected(AppMode.RUNNING)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_running"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MAX RUN",
                    fontSize = 10.sp,
                    fontWeight = if (isRunning) FontWeight.Bold else FontWeight.Medium,
                    color = if (isRunning) com.example.ui.theme.RunColors.brandText else com.example.ui.theme.RunColors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // MAX GYM
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isBodybuilding) com.example.ui.theme.RunColors.border else Color.Transparent)
                    .clickable {
                        if (!isBodybuilding) {
                            com.example.utils.AudioSynth.playTickSound()
                            onModeSelected(AppMode.BODYBUILDING)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_bodybuilding"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MAX GYM",
                    fontSize = 10.sp,
                    fontWeight = if (isBodybuilding) FontWeight.Bold else FontWeight.Medium,
                    color = if (isBodybuilding) Primary else com.example.ui.theme.RunColors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // MAX NUTRI
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isNutrition) nutriAccent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable {
                        if (!isNutrition) {
                            com.example.utils.AudioSynth.playTickSound()
                            onModeSelected(AppMode.NUTRITION)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_nutrition"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isNutrition) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(nutriAccent)
                        )
                    }
                    Text(
                        text = "MAX NUTRI",
                        fontSize = 10.sp,
                        fontWeight = if (isNutrition) FontWeight.Bold else FontWeight.Medium,
                        color = if (isNutrition) nutriAccent else com.example.ui.theme.RunColors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

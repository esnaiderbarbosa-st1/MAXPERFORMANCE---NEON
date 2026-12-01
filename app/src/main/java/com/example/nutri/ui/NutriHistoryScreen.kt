package com.example.nutri.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.data.NutriCalculator
import com.example.nutri.models.HistoryDaySummary
import com.example.nutri.viewmodel.NutriUiState
import kotlin.math.roundToInt

@Composable
fun NutriHistoryScreen(
    uiState: NutriUiState
) {
    val days = uiState.historyDays
    val avgAdherence = if (days.isNotEmpty()) {
        days.map { it.adherencePercent }.average().roundToInt()
    } else {
        0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nutri_history_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "history_summary_header") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NutriColors.Surface,
                border = BorderStroke(1.dp, NutriColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "HISTORICO (ULTIMOS 30 DIAS)",
                            color = NutriColors.AccentBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = "${uiState.activeProfileId.displayName} | ${days.size} dia(s) registrado(s)",
                            color = NutriColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$avgAdherence%",
                            color = NutriColors.AccentBright,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Aderencia media",
                            color = NutriColors.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        if (days.isEmpty()) {
            item(key = "history_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NutriColors.Surface,
                    border = BorderStroke(1.dp, NutriColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = NutriColors.TextMuted,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Nenhum dia registrado ainda",
                            color = NutriColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Marque suas refeicoes e agua na aba Hoje para gerar o historico offline.",
                            color = NutriColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(days, key = { it.dateKey }) { day ->
                HistoryDayCard(day = day)
            }
        }
    }
}

@Composable
private fun HistoryDayCard(day: HistoryDaySummary) {
    val fatPct = if (day.targets.fatG > 0) (day.consumed.fatG / day.targets.fatG) * 100.0 else 0.0
    val fatAlert = fatPct >= 80.0

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NutriColors.Surface,
        border = BorderStroke(1.dp, NutriColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_day_card_${day.dateKey}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = NutriCalculator.formatDateBr(day.dateKey),
                        color = NutriColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = day.routineMode.label,
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NutriColors.Accent.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${day.adherencePercent}% (${day.completedMealsCount}/${day.totalMealsCount})",
                        color = NutriColors.AccentBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (day.adherencePercent / 100f).coerceIn(0f, 1f) },
                color = NutriColors.Accent,
                trackColor = NutriColors.Border,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${NutriCalculator.formatInt(day.consumed.calories)} / ${NutriCalculator.formatInt(day.targets.calories)} kcal",
                    color = NutriColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = NutriColors.Water,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${NutriCalculator.formatInt(day.waterMl)} / ${NutriCalculator.formatInt(day.targets.waterMl)} ml",
                        color = NutriColors.Water,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "P: ${NutriCalculator.formatDec(day.consumed.proteinG)}g",
                    color = NutriColors.Protein,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "C: ${NutriCalculator.formatDec(day.consumed.carbsG)}g",
                    color = NutriColors.Carbs,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "G: ${NutriCalculator.formatDec(day.consumed.fatG)}g",
                    color = if (fatAlert) NutriColors.FatAmber else NutriColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

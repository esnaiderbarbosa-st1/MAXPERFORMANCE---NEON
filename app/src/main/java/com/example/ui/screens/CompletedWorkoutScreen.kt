package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GymExerciseRecord
import com.example.data.model.GymSetRecord
import com.example.data.model.GymWorkoutSession
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Success
import com.example.ui.theme.Surface
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.customViewForScrollCapture
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CompletedWorkoutScreen(viewModel: MainViewModel) {
    val summary by viewModel.lastCompletedWorkoutSummary.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val gymSessions by viewModel.gymWorkoutSessions.collectAsState()
    val runningSessions by viewModel.runningSessions.collectAsState()
    var showGymDetailDialog by remember { mutableStateOf(false) }

    val activeGymSession = remember(summary, gymSessions) {
        gymSessions.firstOrNull() ?: summary?.let { sum ->
            GymWorkoutSession(
                id = "session_${System.currentTimeMillis()}",
                date = System.currentTimeMillis(),
                workoutName = sum.workoutName,
                durationSeconds = sum.durationSeconds,
                totalVolumeKg = sum.totalVolume,
                totalSets = sum.totalPlannedSets,
                completedSets = sum.setsCompletedCount,
                exercises = sum.completedExercises
                    .filter { ex -> ex.sets.any { it.completed } }
                    .map { ex ->
                        GymExerciseRecord(
                            name = ex.name,
                            equipment = ex.equipment,
                            category = ex.category,
                            sets = ex.sets.filter { it.completed }.map { s ->
                                GymSetRecord(
                                    setIndex = s.index,
                                    weight = s.weight,
                                    reps = s.reps,
                                    completed = s.completed
                                )
                            },
                            notes = ex.notes
                        )
                    },
                notes = sum.completedExercises
                    .filter { ex -> ex.sets.any { it.completed } && ex.notes.isNotBlank() }
                    .joinToString(separator = " • ") { "${it.name}: ${it.notes}" }
            )
        }
    }

    val maxHighlights = remember(summary, activeGymSession) {
        val completedExs = summary?.completedExercises?.filter { ex -> ex.sets.any { it.completed } }
        if (completedExs != null && completedExs.isNotEmpty()) {
            completedExs.mapNotNull { ex ->
                val maxSet = ex.sets.filter { it.completed }.maxByOrNull { it.weight }
                if (maxSet != null && maxSet.weight > 0f) {
                    Triple(ex.name, maxSet.weight, maxSet.reps)
                } else null
            }.sortedByDescending { it.second }.take(4)
        } else {
            activeGymSession?.exercises
                ?.filter { ex -> ex.sets.any { it.completed } }
                ?.mapNotNull { ex ->
                    val maxSet = ex.sets.filter { it.completed }.maxByOrNull { it.weight }
                    if (maxSet != null && maxSet.weight > 0f) {
                        Triple(ex.name, maxSet.weight, maxSet.reps)
                    } else null
                }?.sortedByDescending { it.second }?.take(4) ?: emptyList()
        }
    }

    val ptBr = Locale.forLanguageTag("pt-BR")
    val dateTodayStr = remember {
        SimpleDateFormat("dd MMM yyyy", ptBr).format(Date())
    }

    com.example.ui.components.MaxBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
                .customViewForScrollCapture(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(24.dp))
                    Text(
                        text = dateTodayStr,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Opções",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = summary?.workoutName ?: "Treino Concluído",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 26.sp
                )

                val durationSec = summary?.durationSeconds ?: 0
                val endTimeMs = System.currentTimeMillis()
                val startTimeMs = endTimeMs - (durationSec * 1000L)
                val timeFormat = SimpleDateFormat("HH:mm", ptBr)
                val startTimeStr = timeFormat.format(Date(startTimeMs))
                val endTimeStr = timeFormat.format(Date(endTimeMs))
                val gymName = userProfile?.localTreino ?: "Academia padrão"

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "$startTimeStr - $endTimeStr  •",
                        color = OnSurfaceDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = Primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = gymName,
                        color = OnSurfaceDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val duration = summary?.durationSeconds ?: 0
                    val hours = duration / 3600
                    val mins = (duration % 3600) / 60
                    val secs = duration % 60
                    val durationStr = if (hours > 0) {
                        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
                    } else {
                        String.format(Locale.US, "%02d:%02d", mins, secs)
                    }

                    val durationMins = duration / 60.0
                    val kcalVal = if (durationMins > 0) (durationMins * 7.5).toInt() else 0

                    val volume = summary?.totalVolume ?: 0f
                    val athleteWeight = (userProfile.peso).coerceAtLeast(35f)
                    val biometricRatio = if (athleteWeight > 0f) volume / athleteWeight else 0f
                    val biometricRatioStr = String.format(ptBr, "%.1fx peso corporal", biometricRatio)

                    val volumeStr = if (volume >= 1000f) {
                        String.format(ptBr, "%.1f t (%,.0f kg)", volume / 1000f, volume)
                    } else {
                        String.format(ptBr, "%.0f kg", volume)
                    }

                    val exCount = summary?.exercisesCompletedCount ?: 0
                    val setsCount = summary?.setsCompletedCount ?: 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Duração", color = OnSurfaceDim, fontSize = 11.sp)
                            Text(durationStr, color = Color(0xFFFFD54F), fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Energia", color = OnSurfaceDim, fontSize = 11.sp)
                            Text("$kcalVal Kcal", color = Color(0xFFFF5252), fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tempo médio de descanso", color = OnSurfaceDim, fontSize = 11.sp, maxLines = 1, softWrap = false)
                            Text("1:30", color = Color(0xFF3DDC97), fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tempo mediano de descanso", color = OnSurfaceDim, fontSize = 11.sp, maxLines = 1, softWrap = false)
                            Text("1:30", color = Color(0xFFB388FF), fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1.3f)) {
                            Text("Volume & Carga Biométrica", color = OnSurfaceDim, fontSize = 11.sp)
                            Text(volumeStr, color = Color(0xFF40C4FF), fontSize = 15.sp, fontWeight = FontWeight.Black)
                            Text(biometricRatioStr, color = Color(0xFF0EA5E9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(modifier = Modifier.weight(0.7f)) {
                            Text("Registros", color = OnSurfaceDim, fontSize = 11.sp)
                            Text("$setsCount séries", color = Color(0xFFB2FF59), fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Músculos", color = OnSurfaceDim, fontSize = 11.sp)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("Musculação", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exercícios", color = OnSurfaceDim, fontSize = 11.sp)
                            Text("$exCount", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            if (maxHighlights.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Surface),
                    border = BorderStroke(1.dp, Color(0xFFFACC15).copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = Color(0xFFFACC15),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Destaques de Cargas Máximas",
                                color = Color(0xFFFACC15),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                        maxHighlights.forEach { (exName, maxWeight, reps) ->
                            val wStr = if (maxWeight % 1f == 0f) "${maxWeight.toInt()}" else String.format(ptBr, "%.1f", maxWeight)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = exName,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$wStr kg × $reps reps",
                                    color = Color(0xFFFACC15),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic
                                )
                            }
                        }
                    }
                }
            }

            val activeWorkoutVal = viewModel.activeWorkout.value
            val activeExercisesVal = viewModel.activeExercises.value
            val isEarlyVal = summary?.isEarly == true
            val feedbackMessages = if (activeWorkoutVal != null) {
                viewModel.generateWorkoutFeedbackMessage(
                    activeWorkoutVal,
                    activeExercisesVal,
                    summary?.durationSeconds ?: 0,
                    isEarlyVal
                )
            } else {
                listOf("Parabéns pelo treino! Mantenha a consistência para otimizar sua hipertrofia.")
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Primary.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("card_resumo_ia")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Resumo de IA",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    feedbackMessages.forEach { msg ->
                        Text(
                            text = msg,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            val currentContext = LocalContext.current
            activeGymSession?.let { targetGymSession ->
                com.example.ui.components.AiPhysiologistCard(
                    sessionId = targetGymSession.id,
                    isRunningMode = false,
                    initialCachedReport = targetGymSession.aiCoachReport,
                    initialAdjustmentsJson = targetGymSession.aiLoadAdjustmentsJson,
                    isLightMode = false,
                    onGenerateAnalysis = { checkIn, forceCloud ->
                        val result = com.example.services.ai.AiPhysiologistAnalyzer.analyzeGymSession(
                            context = currentContext,
                            session = targetGymSession,
                            allGymSessions = gymSessions,
                            recentRunningSessions = runningSessions,
                            userProfile = userProfile,
                            checkIn = checkIn,
                            forceCloudRegenerate = forceCloud
                        )
                        val adjJson = com.example.services.ai.GymLoadAdjustment.listToJson(result.loadAdjustments)
                        viewModel.saveGymSessionAiReport(targetGymSession, result.reportText, adjJson)
                        result
                    },
                    onApplyLoadAdjustments = { adjustments ->
                        viewModel.applyAiLoadAdjustmentsToNextWorkout(targetGymSession.workoutName, adjustments)
                    }
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Exercícios",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )

                val completedExs = (summary?.completedExercises ?: emptyList()).filter { ex ->
                    ex.sets.any { it.completed }
                }
                if (completedExs.isEmpty()) {
                    Text(
                        text = "Nenhum detalhamento individual salvo para esta sessão.",
                        color = OnSurfaceDim,
                        fontSize = 12.sp
                    )
                } else {
                    completedExs.forEach { ex ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Surface)
                                    .border(1.dp, Color.White.copy(0.08f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = 2.dp, y = 2.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Success),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = ex.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )

                                val completedSets = ex.sets.filter { it.completed }
                                if (completedSets.isEmpty()) {
                                    Text("Nenhuma série concluída", color = OnSurfaceDim, fontSize = 12.sp)
                                } else {
                                    val isBw = com.example.utils.WeightCalculator.isBodyweightExercise(null, ex.name, ex.equipment)
                                    val isPerDumbbell = com.example.utils.WeightCalculator.isPerDumbbellWeight(null, ex.name, ex.equipment)
                                    completedSets.forEach { set ->
                                        val setLineText = if (isBw && set.weight <= 0.05f) {
                                            "Peso Corporal x ${set.reps} reps"
                                        } else {
                                            val wStr = com.example.utils.WeightCalculator.formatStepNumber(set.weight)
                                            val unitStr = if (isPerDumbbell) "kg (cada halter)" else "kg"
                                            "$wStr $unitStr x ${set.reps} reps"
                                        }
                                        Text(
                                            text = setLineText,
                                            color = OnSurfaceDim,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                if (ex.notes.isNotBlank()) {
                                    Surface(
                                        color = Color(0xFF0F1E29),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(0.5.dp, Color(0xFF0EA5E9).copy(alpha = 0.3f)),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EditNote,
                                                contentDescription = null,
                                                tint = Color(0xFF00B0FF),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Feedback de Campo: ${ex.notes}",
                                                color = Color(0xFFE0F2FE),
                                                fontSize = 11.sp,
                                                fontStyle = FontStyle.Italic
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val context = LocalContext.current
            if (activeGymSession != null) {
                val gymCardBitmap by produceState<Bitmap?>(
                    initialValue = null,
                    activeGymSession,
                    userProfile.nome
                ) {
                    value = try {
                        com.example.utils.GymShareCardGenerator.generateGymReportBitmap(
                            context = context,
                            session = activeGymSession,
                            athleteName = userProfile.nome.ifBlank { "Atleta" }
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val currentGymBitmap = gymCardBitmap
                if (currentGymBitmap != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Surface),
                        border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                com.example.utils.AudioSynth.playTickSound()
                                showGymDetailDialog = true
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SHARE CARD EXCLUSIVO MAX GYM",
                                    color = Color(0xFF0EA5E9),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic
                                )
                                Text(
                                    text = "Toque para ampliar / compartilhar",
                                    color = OnSurfaceDim,
                                    fontSize = 10.sp
                                )
                            }
                            Image(
                                bitmap = currentGymBitmap.asImageBitmap(),
                                contentDescription = "Share Card MAX GYM",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        com.example.utils.AudioSynth.playTickSound()
                        showGymDetailDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_summary_button")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Card MAX GYM",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "COMPARTILHAR SHARE CARD MAX GYM",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            com.example.utils.AudioSynth.playTickSound()
                            if (activeGymSession != null) {
                                val reportText = com.example.data.repository.GymHistoryRepository.exportToTextReport(
                                    session = activeGymSession,
                                    athleteName = userProfile.nome.ifBlank { "Atleta" },
                                    athleteWeightKg = userProfile.peso,
                                    gymName = userProfile.localTreino
                                )
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Relatório MAX GYM", reportText)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Relatório .TXT copiado com sucesso!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        border = BorderStroke(1.dp, Color(0xFF0EA5E9)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = Color(0xFF0EA5E9),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Copiar Relatório .TXT",
                            color = Color(0xFF0EA5E9),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            com.example.utils.AudioSynth.playTickSound()
                            if (activeGymSession != null) {
                                val reportText = com.example.data.repository.GymHistoryRepository.exportToTextReport(
                                    session = activeGymSession,
                                    athleteName = userProfile.nome.ifBlank { "Atleta" },
                                    athleteWeightKg = userProfile.peso,
                                    gymName = userProfile.localTreino
                                )
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, reportText)
                                    type = "text/plain"
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Exportar Relatório .TXT")
                                context.startActivity(shareIntent)
                            }
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Exportar .TXT",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Button(
                    onClick = {
                        viewModel.lastCompletedWorkoutSummary.value = null
                        viewModel.activeScreen.value = AppScreen.HOME
                        com.example.utils.AudioSynth.playTickSound()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC6FF00)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finish_summary_button")
                ) {
                    Text(
                        text = "Concluído",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(modifier = Modifier.height(48.dp))
        }
    }

    if (showGymDetailDialog && activeGymSession != null) {
        com.example.ui.components.GymSessionDetailDialog(
            session = activeGymSession,
            athleteName = userProfile.nome.ifBlank { "Atleta" },
            athleteWeightKg = userProfile.peso,
            gymName = userProfile.localTreino,
            userProfile = userProfile,
            allGymSessions = gymSessions,
            recentRunningSessions = runningSessions,
            onApplyLoadAdjustments = { adjustments ->
                viewModel.applyAiLoadAdjustmentsToNextWorkout(activeGymSession.workoutName, adjustments)
            },
            onDismiss = { showGymDetailDialog = false }
        )
    }
}

fun getPhysiologicalAdjustmentText(ex: WorkoutExercise, activeWorkout: Workout?): String? {
    val firstSet = ex.sets.firstOrNull()
    if (firstSet != null && firstSet.baseWeight != null && firstSet.baseWeight != firstSet.weight) {
        val diff = firstSet.weight - firstSet.baseWeight!!
        return if (diff > 0) {
            "Ajuste fisiológico: Carga otimizada (+${String.format(Locale.US, "%.1f", diff)}kg) por prioridade na sequência."
        } else {
            "Ajuste fisiológico: Carga ajustada (${String.format(Locale.US, "%.1f", diff)}kg) devido à fadiga acumulada."
        }
    }
    if (ex.exerciseId.startsWith("low_impact_") || ex.name.contains("Baixo Impacto")) {
        return "Ajuste fisiológico: Exercício substituído por equivalência biomecânica."
    }
    if (ex.exerciseId.startsWith("sub_") || ex.name.contains("Substituto")) {
        return "Ajuste fisiológico: Equipamento indisponível na academia (substituição dinâmica)."
    }
    val desc = activeWorkout?.description ?: ""
    val name = activeWorkout?.name ?: ""
    if (desc.contains("loads reduced") || desc.contains("weight reduced") || name.contains("Hard Floor Intensity") || name.contains("Recovery Return")) {
        return "Ajuste fisiológico: Carga reduzida para recuperação ativa."
    }
    if (desc.contains("real Deload") || desc.contains("volume reduced") || name.contains("Deload")) {
        return "Ajuste fisiológico: Volume de séries reduzido para recuperação ativa."
    }
    if (desc.contains("Hard Ceiling")) {
        return "Ajuste fisiológico: Carga bloqueada (teto de volume fisiológico atingido)."
    }
    return null
}

@Composable
internal fun SessionSummaryChip(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

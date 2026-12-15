package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.example.data.model.GymProfile
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.services.WorkoutServiceState
import com.example.ui.components.ExerciseCardWithState
import com.example.ui.components.WarmUpPreparationCard
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Success
import com.example.ui.theme.Surface
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.AudioSynth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun PlayerPreSessionSection(
    viewModel: MainViewModel,
    activeW: Workout?,
    activeExs: List<WorkoutExercise>,
    currentIndex: Int,
    gymFontScale: Float,
    workoutDurationSeconds: Long,
    isRestActive: Boolean,
    restRemaining: Int,
    restTotal: Int,
    gymProfiles: List<GymProfile>,
    activeGymProfile: GymProfile?,
    onOpenPauseDialog: () -> Unit,
    onOpenRestPickerForIndex: (Int) -> Unit,
    onOpenDefaultRestPicker: () -> Unit,
    onOpenAddExerciseDialog: () -> Unit,
    onOpenReplaceExerciseForIndex: (Int) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val isRecalculatingSession by viewModel.isRecalculatingSession.collectAsState()
    var showAdjustmentsBottomSheet by remember { mutableStateOf(false) }
    var warmUpSkipped by remember { mutableStateOf(false) }
    var warmUpCompleted by remember { mutableStateOf(false) }
    var isStartingTransition by remember { mutableStateOf(false) }
    var nearbyGymProfileToPrompt by remember { mutableStateOf<GymProfile?>(null) }
    var showNearbyGymDialog by remember { mutableStateOf(false) }
    var showGymSelectorBottomSheet by remember { mutableStateOf(false) }

    val preSessionFlowState by viewModel.workoutFlowState.collectAsState()
    val isSessionAlreadyStarted = MainViewModel.isGymSessionStarted(
        flowState = preSessionFlowState,
        workoutDurationSeconds = workoutDurationSeconds,
        isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
        isRestTimerActive = isRestActive,
        restTimeRemaining = restRemaining,
        exercises = activeExs
    )

    val onStartWorkoutWithFeedback: () -> Unit = {
        if (isSessionAlreadyStarted) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            try {
                AudioSynth.playTickSound()
            } catch (e: Exception) {}
            viewModel.resumeActiveWorkoutFromList()
        } else if (!isStartingTransition) {
            isStartingTransition = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                AudioSynth.playTickSound()
            } catch (e: Exception) {}

            coroutineScope.launch {
                delay(350)
                val hasLocationPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                if (hasLocationPermission && gymProfiles.isNotEmpty()) {
                    viewModel.checkNearbyGymProfile(context) { nearby ->
                        if (nearby != null) {
                            nearbyGymProfileToPrompt = nearby
                            showNearbyGymDialog = true
                            isStartingTransition = false
                        } else {
                            viewModel.confirmAndStartWorkout()
                            isStartingTransition = false
                        }
                    }
                } else {
                    if (gymProfiles.isNotEmpty()) {
                        showGymSelectorBottomSheet = true
                        isStartingTransition = false
                    } else {
                        viewModel.confirmAndStartWorkout()
                        isStartingTransition = false
                    }
                }
            }
        }
    }

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val density = LocalDensity.current.density
    val listState = rememberLazyListState()

    var selectedExerciseForOverflowIndex by remember { mutableStateOf<Int?>(null) }
    var showExerciseActionVideoDialog by remember { mutableStateOf<String?>(null) }
    var showExerciseActionHistoryDialog by remember { mutableStateOf<String?>(null) }
    var showExerciseActionNoteDialog by remember { mutableStateOf<String?>(null) }

    val warmupEx = remember(activeExs) {
        activeExs.find { it.blockType.equals("Aquecimento", ignoreCase = true) || it.name.contains("Aquecimento", ignoreCase = true) }
    }
    val mainExercises = remember(activeExs) {
        val filtered = activeExs.filterNot { it.blockType.equals("Aquecimento", ignoreCase = true) || it.name.contains("Aquecimento", ignoreCase = true) }
        if (filtered.isNotEmpty()) filtered else activeExs
    }

    val localMainExercises = remember { mutableStateListOf<WorkoutExercise>() }
    LaunchedEffect(mainExercises, draggingIndex) {
        if (draggingIndex == null) {
            localMainExercises.clear()
            localMainExercises.addAll(mainExercises)
        }
    }

    fun mainExerciseStableKey(ex: WorkoutExercise): String =
        "sess_ex_${ex.id.ifBlank { ex.sets.firstOrNull()?.id ?: ex.exerciseId }}_${ex.name}"

    val showWarmUpStage = !isSessionAlreadyStarted && warmupEx != null && !warmUpSkipped && !warmUpCompleted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0F14))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. TOP HEADER BAR
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    onOpenPauseDialog()
                    AudioSynth.playTickSound()
                },
                modifier = Modifier.size(48.dp).testTag("session_adjustment_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = Color.White
                )
            }

            Text(
                text = if (showWarmUpStage) "Preparação" else "Sessão de Hoje",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val pct = kotlin.math.round(gymFontScale * 100f).toInt()
                Surface(
                    color = Color(0xFF151922),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("presession_gym_font_scale_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "A-",
                            color = if (gymFontScale > 0.86f) Color.White else Color.White.copy(alpha = 0.35f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = gymFontScale > 0.86f) {
                                    AudioSynth.playTickSound()
                                    viewModel.adjustGymFontScale(-0.10f)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "$pct%",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    AudioSynth.playTickSound()
                                    viewModel.resetGymFontScale()
                                }
                                .padding(horizontal = 3.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "A+",
                            color = if (gymFontScale < 1.39f) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.35f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = gymFontScale < 1.39f) {
                                    AudioSynth.playTickSound()
                                    viewModel.adjustGymFontScale(0.10f)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                Button(
                    onClick = { viewModel.cancelPreSession() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("session_adjustment_end_button")
                ) {
                    Text(
                        text = "CANCELAR",
                        color = OnSurfaceDim,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 2. SESSION IDENTITY (WORKOUT NAME & REC ENGINE NOTE)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = activeW?.name?.uppercase() ?: "TREINO RECOMENDADO",
                color = Color(0xFF00B0FF),
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Success,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Plano de Treino Recomendado",
                    color = Success,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Seu treino foi preparado considerando seu histórico, recuperação e objetivo.",
                color = OnSurfaceDim,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        // 3. SESSION SUMMARY CHIPS
        val totalSets = mainExercises.sumOf { it.sets.size }
        val estimatedTimeMins = (totalSets * 2.5f + 4f).toInt().coerceAtLeast(20)
        val volumeText = if (totalSets > 22) "Volume Alto" else if (totalSets > 10) "Volume Médio" else "Volume Leve"
        val distinctCategories = mainExercises.map { it.category }.distinct()
        val focusText = if (distinctCategories.isNotEmpty()) {
            distinctCategories.take(2).joinToString(" + ") { cat ->
                cat.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            }
        } else {
            "Geral"
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SessionSummaryChip(text = "$estimatedTimeMins min")
            SessionSummaryChip(text = "${mainExercises.size} exercícios")
            SessionSummaryChip(text = volumeText)
            SessionSummaryChip(text = focusText)
        }

        // 4. MAIN ACTION: INICIAR TREINO BUTTON
        AnimatedVisibility(
            visible = !showWarmUpStage,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Button(
                onClick = onStartWorkoutWithFeedback,
                enabled = !isStartingTransition,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    contentColor = Color(0xFF06101E)
                ),
                contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF00B0FF), Color(0xFF00E5FF))
                        )
                    )
                    .testTag("iniciar_treino_main_button")
            ) {
                if (isStartingTransition) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color(0xFF06101E),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "INICIANDO SESSÃO...",
                            color = Color(0xFF06101E),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = if (isSessionAlreadyStarted) "Continuar Treino" else "Iniciar Treino",
                            tint = Color(0xFF06101E),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (isSessionAlreadyStarted) "CONTINUAR TREINO" else "INICIAR TREINO",
                            color = Color(0xFF06101E),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 4.5 FIXED REST TIMER BAR
        var preSessionLiveRestRemaining by remember(restRemaining, isRestActive) {
            val physical = WorkoutServiceState.computeRemainingRestSeconds()
            mutableIntStateOf(
                if (WorkoutServiceState.isRestTimerActive.value &&
                    WorkoutServiceState.restEndElapsedRealtime > 0L
                ) physical else restRemaining
            )
        }
        LaunchedEffect(isRestActive, restRemaining) {
            while (WorkoutServiceState.isRestTimerActive.value &&
                WorkoutServiceState.restEndElapsedRealtime > 0L
            ) {
                preSessionLiveRestRemaining = WorkoutServiceState.computeRemainingRestSeconds()
                delay(200L)
            }
        }
        val effectivePreSessionRestRemaining = if (WorkoutServiceState.isRestTimerActive.value &&
            WorkoutServiceState.restEndElapsedRealtime > 0L
        ) {
            preSessionLiveRestRemaining
        } else {
            restRemaining
        }
        val showFixedRestOverlay = MainViewModel.shouldShowRestTimer(
            isRestTimerActive = isRestActive,
            restRemainingSeconds = effectivePreSessionRestRemaining
        )
        val activeRestExercise = MainViewModel.resolveActiveRestExercise(
            activeExercises = activeExs,
            currentIndex = currentIndex
        )

        AnimatedVisibility(
            visible = showFixedRestOverlay,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val safeRestTotal = restTotal.coerceAtLeast(effectivePreSessionRestRemaining).coerceAtLeast(1)
            val restProgress = (effectivePreSessionRestRemaining.toFloat() / safeRestTotal.toFloat()).coerceIn(0f, 1f)
            val remMins = (effectivePreSessionRestRemaining / 60).coerceAtLeast(0)
            val remSecs = (effectivePreSessionRestRemaining % 60).coerceAtLeast(0)
            val formattedCountdown = String.format(Locale.US, "%02d:%02d", remMins, remSecs)
            val isEndingSoon = effectivePreSessionRestRemaining in 1..5
            val accentColor = if (isEndingSoon) Color(0xFFFF1744) else Color(0xFF00E5FF)
            val nextSetIdx = activeRestExercise?.sets?.indexOfFirst { !it.completed }?.takeIf { it >= 0 }
            val nextSetSubtitle = when {
                activeRestExercise == null -> "Toque para voltar ao exercício ativo"
                nextSetIdx != null -> "${activeRestExercise.name} • Próx.: Série ${nextSetIdx + 1}/${activeRestExercise.sets.size}"
                else -> "${activeRestExercise.name} • Voltar ao exercício"
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag("presession_fixed_rest_overlay"),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151924)),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { restProgress },
                        color = accentColor,
                        trackColor = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    try {
                                        AudioSynth.playTickSound()
                                    } catch (e: Exception) {}
                                    viewModel.resumeActiveWorkoutFromList()
                                }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                                .testTag("presession_rest_overlay_return_area"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = "Cronômetro de descanso",
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = formattedCountdown,
                                        color = accentColor,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "DESCANSO",
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                                Text(
                                    text = nextSetSubtitle,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Voltar ao exercício ativo",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Button(
                            onClick = { viewModel.modifyRestTimer(15) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF252B3B)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("presession_rest_plus_15_button")
                        ) {
                            Text(
                                text = "+15s",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { viewModel.skipRestTimer() },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("presession_rest_skip_button")
                        ) {
                            Text(
                                text = "Pular",
                                color = Color(0xFF06101E),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // 5. STAGE CONTENT: WARM-UP PREPARATION CARD OR MAIN EXERCISES LIST
        if (showWarmUpStage && warmupEx != null) {
            AnimatedVisibility(
                visible = showWarmUpStage,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically() + slideOutHorizontally(targetOffsetX = { -it })
            ) {
                WarmUpPreparationCard(
                    warmupExercise = warmupEx,
                    targetExerciseName = mainExercises.firstOrNull()?.name ?: warmupEx.name,
                    estimatedTimeMins = estimatedTimeMins,
                    totalExercisesCount = mainExercises.size,
                    muscleGroupFocus = focusText,
                    onStartWarmUp = { warmUpCompleted = true },
                    onSkip = { warmUpSkipped = true }
                )
            }
        } else {
            AnimatedVisibility(
                visible = !showWarmUpStage,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val hitItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        offset.y.toInt() in item.offset..(item.offset + item.size)
                                    }
                                    val hitIdx = if (hitItem != null) {
                                        localMainExercises.indexOfFirst { mainExerciseStableKey(it) == hitItem.key }
                                    } else -1

                                    if (hitIdx != -1) {
                                        draggingIndex = hitIdx
                                        dragOffsetY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        try {
                                            AudioSynth.playTickSound()
                                        } catch (e: Exception) {}
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    val currentIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffsetY += dragAmount.y

                                    val currentEx = localMainExercises.getOrNull(currentIdx) ?: return@detectDragGesturesAfterLongPress
                                    val currentKey = mainExerciseStableKey(currentEx)
                                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                                    val currentItemInfo = visibleItems.find { it.key == currentKey } ?: return@detectDragGesturesAfterLongPress
                                    val draggedCenterY = currentItemInfo.offset + (currentItemInfo.size / 2f) + dragOffsetY

                                    if (dragOffsetY > 0f && currentIdx < localMainExercises.lastIndex) {
                                        val nextEx = localMainExercises[currentIdx + 1]
                                        val nextItemInfo = visibleItems.find { it.key == mainExerciseStableKey(nextEx) }
                                        if (nextItemInfo != null) {
                                            val nextCenterY = nextItemInfo.offset + (nextItemInfo.size / 2f)
                                            if (draggedCenterY > nextCenterY) {
                                                val moved = localMainExercises.removeAt(currentIdx)
                                                localMainExercises.add(currentIdx + 1, moved)
                                                val stepDistance = (nextItemInfo.offset + nextItemInfo.size) - (currentItemInfo.offset + currentItemInfo.size)
                                                dragOffsetY -= stepDistance
                                                draggingIndex = currentIdx + 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    } else if (dragOffsetY < 0f && currentIdx > 0) {
                                        val prevEx = localMainExercises[currentIdx - 1]
                                        val prevItemInfo = visibleItems.find { it.key == mainExerciseStableKey(prevEx) }
                                        if (prevItemInfo != null) {
                                            val prevCenterY = prevItemInfo.offset + (prevItemInfo.size / 2f)
                                            if (draggedCenterY < prevCenterY) {
                                                val moved = localMainExercises.removeAt(currentIdx)
                                                localMainExercises.add(currentIdx - 1, moved)
                                                val stepDistance = currentItemInfo.offset - prevItemInfo.offset
                                                dragOffsetY += stepDistance
                                                draggingIndex = currentIdx - 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }

                                    val layoutInfo = listState.layoutInfo
                                    val itemTop = currentItemInfo.offset + dragOffsetY
                                    val itemBottom = itemTop + currentItemInfo.size
                                    val edgeMargin = 48f * density
                                    if (itemTop < layoutInfo.viewportStartOffset + edgeMargin && listState.canScrollBackward) {
                                        coroutineScope.launch { listState.scrollBy(-12f * density) }
                                    } else if (itemBottom > layoutInfo.viewportEndOffset - edgeMargin && listState.canScrollForward) {
                                        coroutineScope.launch { listState.scrollBy(12f * density) }
                                    }
                                },
                                onDragEnd = {
                                    if (draggingIndex != null) {
                                        val newFullOrder = buildList {
                                            if (warmupEx != null && mainExercises.size < activeExs.size) {
                                                add(warmupEx)
                                            }
                                            addAll(localMainExercises)
                                        }
                                        viewModel.commitReorderedSessionExercises(newFullOrder)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    draggingIndex = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = null
                                    dragOffsetY = 0f
                                }
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(
                        items = localMainExercises,
                        key = { _, ex -> mainExerciseStableKey(ex) }
                    ) { idx, ex ->
                        val isCurrentDragging = draggingIndex == idx
                        val translationY = if (isCurrentDragging) dragOffsetY else 0f
                        val realIdx = activeExs.indexOfFirst { mainExerciseStableKey(it) == mainExerciseStableKey(ex) }.let { if (it != -1) it else idx }

                        val isExCompleted = ex.sets.isNotEmpty() && ex.sets.all { it.completed }
                        val isExCurrent = isSessionAlreadyStarted && (realIdx == currentIndex)

                        ExerciseCardWithState(
                            exercise = ex,
                            index = idx + 1,
                            isCurrent = isExCurrent,
                            isCompleted = isExCompleted,
                            isUpcoming = !isExCompleted && !isExCurrent,
                            adjustmentText = getPhysiologicalAdjustmentText(ex, activeW),
                            onClick = {
                                if (isSessionAlreadyStarted) {
                                    viewModel.resumeActiveWorkoutFromList(targetExerciseIndex = realIdx)
                                } else {
                                    viewModel.confirmAndStartWorkout()
                                    viewModel.currentExerciseIndex.value = realIdx
                                    viewModel.isPreSessionActive.value = false
                                }
                                try {
                                    AudioSynth.playTickSound()
                                } catch (e: Exception) {}
                            },
                            onOverflowClick = {
                                selectedExerciseForOverflowIndex = realIdx
                                try {
                                    AudioSynth.playTickSound()
                                } catch (e: Exception) {}
                            },
                            onSelectAlternative = { optionName ->
                                viewModel.selectExerciseAlternative(realIdx, optionName)
                                try {
                                    AudioSynth.playTickSound()
                                } catch (e: Exception) {}
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!isCurrentDragging) Modifier.animateItem() else Modifier)
                                .zIndex(if (isCurrentDragging) 100f else 1f)
                                .graphicsLayer {
                                    this.translationY = translationY
                                    this.scaleX = if (isCurrentDragging) 1.03f else 1f
                                    this.scaleY = if (isCurrentDragging) 1.03f else 1f
                                    this.shadowElevation = if (isCurrentDragging) 16f else 0f
                                }
                                .background(
                                    if (isCurrentDragging) Primary.copy(alpha = 0.12f) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                        )
                    }

                    // 6. DISCRETE FOOTER FOR SETTINGS
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                showAdjustmentsBottomSheet = true
                                AudioSynth.playTickSound()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OnSurfaceDim),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("personalize_session_button")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Personalizar sessão",
                                    tint = OnSurfaceDim,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "PERSONALIZAR SESSÃO",
                                    color = OnSurfaceDim,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showAdjustmentsBottomSheet) {
        PlayerAdjustmentsBottomSheetDialog(
            viewModel = viewModel,
            activeExs = activeExs,
            currentIndex = currentIndex,
            onOpenDefaultRestPicker = onOpenDefaultRestPicker,
            onOpenAddExerciseDialog = onOpenAddExerciseDialog,
            onOpenRestPickerForIndex = onOpenRestPickerForIndex,
            onOpenReplaceExerciseForIndex = onOpenReplaceExerciseForIndex,
            onDismiss = { showAdjustmentsBottomSheet = false }
        )
    }

    selectedExerciseForOverflowIndex?.let { overflowIdx ->
        val overflowEx = activeExs.getOrNull(overflowIdx)
        if (overflowEx != null) {
            PlayerExerciseOverflowMenuDialog(
                overflowEx = overflowEx,
                onDismiss = { selectedExerciseForOverflowIndex = null },
                onReplace = {
                    val targetIdx = selectedExerciseForOverflowIndex ?: overflowIdx
                    selectedExerciseForOverflowIndex = null
                    onOpenReplaceExerciseForIndex(targetIdx)
                },
                onMoveToEnd = {
                    val targetIdx = selectedExerciseForOverflowIndex ?: overflowIdx
                    selectedExerciseForOverflowIndex = null
                    if (targetIdx in activeExs.indices && targetIdx < activeExs.lastIndex) {
                        viewModel.reorderActiveWorkoutExercises(targetIdx, activeExs.lastIndex)
                    }
                },
                onShowVideo = {
                    val name = overflowEx.name
                    selectedExerciseForOverflowIndex = null
                    showExerciseActionVideoDialog = name
                },
                onShowHistory = {
                    val name = overflowEx.name
                    selectedExerciseForOverflowIndex = null
                    showExerciseActionHistoryDialog = name
                },
                onShowNotes = {
                    val name = overflowEx.name
                    selectedExerciseForOverflowIndex = null
                    showExerciseActionNoteDialog = name
                },
                onRemove = {
                    val targetIdx = selectedExerciseForOverflowIndex ?: overflowIdx
                    selectedExerciseForOverflowIndex = null
                    if (targetIdx in activeExs.indices) {
                        viewModel.removeExerciseFromActiveWorkout(targetIdx)
                    }
                }
            )
        }
    }

    showExerciseActionVideoDialog?.let { exName ->
        PlayerExerciseActionVideoDialog(
            exerciseName = exName,
            onDismiss = { showExerciseActionVideoDialog = null }
        )
    }

    showExerciseActionHistoryDialog?.let { exName ->
        PlayerExerciseActionHistoryDialog(
            exerciseName = exName,
            onDismiss = { showExerciseActionHistoryDialog = null }
        )
    }

    showExerciseActionNoteDialog?.let { exName ->
        val initialNote = remember(exName, activeExs) {
            activeExs.firstOrNull { it.name.trim().equals(exName.trim(), ignoreCase = true) }?.notes ?: ""
        }
        PlayerExerciseActionNoteDialog(
            exerciseName = exName,
            initialNote = initialNote,
            onSaveNote = { noteText ->
                viewModel.updateExerciseNotesByName(exName, noteText)
                showExerciseActionNoteDialog = null
            },
            onDismiss = { showExerciseActionNoteDialog = null }
        )
    }

    if (showNearbyGymDialog && nearbyGymProfileToPrompt != null) {
        val nearby = nearbyGymProfileToPrompt!!
        PlayerNearbyGymDialog(
            nearbyGym = nearby,
            onConfirm = {
                viewModel.selectGymProfile(nearby)
                viewModel.confirmAndStartWorkout()
                showNearbyGymDialog = false
            },
            onSwitchGym = {
                showNearbyGymDialog = false
                showGymSelectorBottomSheet = true
            },
            onDismiss = { showNearbyGymDialog = false }
        )
    }

    if (showGymSelectorBottomSheet) {
        PlayerGymSelectorDialog(
            gymProfiles = gymProfiles,
            activeGymProfile = activeGymProfile,
            onSelectGym = { chosenProfile ->
                viewModel.selectGymProfile(chosenProfile)
                viewModel.confirmAndStartWorkout()
                showGymSelectorBottomSheet = false
            },
            onDismiss = { showGymSelectorBottomSheet = false }
        )
    }

    if (isRecalculatingSession) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(color = Primary, modifier = Modifier.size(28.dp))
                    Text(
                        text = "Recalculando cargas fisiológicas...",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (isStartingTransition) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Primary.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = Primary,
                        modifier = Modifier.size(36.dp),
                        strokeWidth = 3.dp
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Iniciando Sessão",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sincronizando cargas e ativando cronômetro...",
                            color = OnSurfaceDim,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

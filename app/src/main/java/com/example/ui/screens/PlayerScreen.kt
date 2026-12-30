package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutQuad
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.constants.TemplatesAndExercises
import com.example.data.model.Exercise
import com.example.data.model.TelemetryEventType
import com.example.services.HeartRateBleManager
import com.example.services.telemetry.Telemetry
import com.example.ui.components.*
import com.example.ui.theme.Error
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Success
import com.example.ui.theme.Surface
import com.example.ui.theme.SurfaceBright
import com.example.ui.theme.SurfaceDim
import com.example.ui.theme.specularRimBorder
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkoutFlowState
import com.example.utils.AudioSynth
import com.example.utils.JsonUtils
import com.example.utils.WeightCalculator
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(viewModel: MainViewModel) {
    val gymFontScale by viewModel.gymFontScale.collectAsState()
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * gymFontScale).coerceIn(0.75f, 1.65f)
        )
    ) {
        PlayerScreenContent(viewModel = viewModel, gymFontScale = gymFontScale)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerScreenContent(viewModel: MainViewModel, gymFontScale: Float) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context as? Activity ?: (context as? ContextWrapper)?.baseContext as? Activity
        try {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            Log.d("MAX_PERFORMANCE_DEBUG", "KEEP_SCREEN_ON flag added")
            Telemetry.log(TelemetryEventType.SCREEN_KEEP_ON_ENABLED)
        } catch (e: Exception) {
            Telemetry.log(TelemetryEventType.ERROR, mapOf("error" to (e.message ?: "Unknown error while enabling keep screen on")))
        }
        onDispose {
            try {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                Log.d("MAX_PERFORMANCE_DEBUG", "KEEP_SCREEN_ON flag cleared")
                Telemetry.log(TelemetryEventType.SCREEN_KEEP_ON_DISABLED)
            } catch (e: Exception) {
                Telemetry.log(TelemetryEventType.ERROR, mapOf("error" to (e.message ?: "Unknown error while disabling keep screen on")))
            }
        }
    }

    val activeW by viewModel.activeWorkout.collectAsState()
    val activeExs by viewModel.activeExercises.collectAsState()
    val currentIndex by viewModel.currentExerciseIndex.collectAsState()
    val workoutDurationState = viewModel.workoutDurationSeconds.collectAsState()

    val showGymSavePrompt by viewModel.showGymSavePrompt.collectAsState()
    val showGymRegistrationFromWorkout by viewModel.showGymRegistrationFromWorkout.collectAsState()
    val exercisesToSaveInGym by viewModel.exercisesToSaveInGym.collectAsState()

    val activePrCelebration by viewModel.activePrCelebration.collectAsState()
    val activeRpePrompt by viewModel.activeRpePrompt.collectAsState()
    val prSetIds by viewModel.prSetIds.collectAsState()
    val fastSetWarning by viewModel.fastSetWarningMessage.collectAsState()

    // Auto-dismiss fast set warning after 3.5 seconds
    LaunchedEffect(fastSetWarning) {
        if (fastSetWarning != null) {
            delay(3500)
            viewModel.fastSetWarningMessage.value = null
        }
    }

    // Auto-dismiss PR celebration after 3 seconds
    LaunchedEffect(activePrCelebration) {
        if (activePrCelebration != null) {
            delay(3000)
            viewModel.dismissPrCelebration(activePrCelebration!!)
        }
    }

    // Rest timer (00:00 alert is triggered authoritatively by WorkoutForegroundService or MainViewModel.startTicker)
    val restTimeRemaining by viewModel.restTimeRemaining.collectAsState()
    val isRestActive by viewModel.isRestTimerActive.collectAsState()
    val restRemaining = restTimeRemaining
    val restActive = isRestActive
    val restTotal by viewModel.restTimeTotal.collectAsState()

    // TEMPO timer
    val isTempoActive by viewModel.isTempoTimerActive.collectAsState()
    val tempoRemaining by viewModel.tempoTimeRemaining.collectAsState()
    val tempoTotal by viewModel.tempoTimeTotal.collectAsState()

    // BLE Heart Rate Monitor (In-Workout Connection Support)
    val bleManager = remember { HeartRateBleManager.getInstance(context) }
    val currentBpm by bleManager.currentBpm.collectAsState()
    var showHrPairingSheet by remember { mutableStateOf(false) }

    val blePermissionLauncherInWorkout = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val allGranted = perms.values.all { it }
        if (allGranted) {
            showHrPairingSheet = true
            bleManager.startScan()
        } else {
            Toast.makeText(
                context,
                "Permissoes de Bluetooth/Localizacao necessarias para parear a cinta BLE",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestBlePermissionsAndOpenSheetInWorkout() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        val allGranted = perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            showHrPairingSheet = true
            bleManager.startScan()
        } else {
            blePermissionLauncherInWorkout.launch(perms)
        }
    }

    if (showHrPairingSheet) {
        BleHeartRatePairingBottomSheet(
            bleManager = bleManager,
            onDismiss = { showHrPairingSheet = false }
        )
    }

    val isPreSessionActive by viewModel.isPreSessionActive.collectAsState()
    val customExList by viewModel.customExercises.collectAsState()
    val progressionSuggestions by viewModel.exerciseProgressionSuggestions.collectAsState()

    val combinedExercises = remember(customExList) {
        val defaultList = TemplatesAndExercises.ALL_EXERCISES
        val customList = customExList.map { entity ->
            Exercise(
                id = entity.id,
                name = entity.name,
                category = entity.category,
                description = entity.description,
                isCustom = true
            )
        }
        defaultList + customList
    }

    var replaceExerciseIndex by remember { mutableStateOf<Int?>(null) }
    var exerciseSearchQuery by remember { mutableStateOf("") }

    // For editing weight/reps
    var editingSetIndices by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showWeightSheetForSet by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editWeightStr by remember { mutableStateOf("") }
    var editRepsStr by remember { mutableStateOf("") }
    var editTargetField by remember { mutableStateOf("") }

    var activeTab by remember { mutableStateOf(0) } // 0 = Séries, 1 = Instruções, 2 = Análises
    var showFinishConfirmation by remember { mutableStateOf(false) }

    var showRestPicker by remember { mutableStateOf(false) }
    var restPickerExerciseIndex by remember { mutableStateOf<Int?>(null) }
    var showAddExerciseDialog by remember { mutableStateOf(false) }
    var addExerciseSearchQuery by remember { mutableStateOf("") }
    var showDefaultRestPicker by remember { mutableStateOf(false) }
    var showWeightsDialog by remember { mutableStateOf(false) }

    val gymProfiles by viewModel.gymProfiles.collectAsState()
    val activeGymProfile by viewModel.activeGymProfile.collectAsState()

    var newGymNameFromWorkout by remember { mutableStateOf("") }
    var newGymLatStrFromWorkout by remember { mutableStateOf("") }
    var newGymLngStrFromWorkout by remember { mutableStateOf("") }
    var selectedWorkoutGymExercises by remember(exercisesToSaveInGym) { mutableStateOf(emptySet<String>()) }
    var detectLocationAutoFromWorkout by remember { mutableStateOf(false) }
    var showPermissionRationaleFromWorkout by remember { mutableStateOf(false) }
    var onPermissionGrantedFromWorkoutCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var onPermissionDeniedFromWorkoutCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    val locationPermissionLauncherFromWorkout = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            onPermissionGrantedFromWorkoutCallback?.invoke()
        } else {
            onPermissionDeniedFromWorkoutCallback?.invoke()
        }
    }

    val restPickerIndex = restPickerExerciseIndex ?: currentIndex
    if (showRestPicker && activeW != null && restPickerIndex in activeExs.indices) {
        val currentEx = activeExs[restPickerIndex]
        PlayerRestPickerDialog(
            restPickerKey = restPickerIndex,
            exerciseName = currentEx.name,
            initialSeconds = currentEx.restTimeSeconds,
            onSave = { seconds ->
                viewModel.updateExerciseRestTime(restPickerIndex, seconds)
                showRestPicker = false
                restPickerExerciseIndex = null
            },
            onDismiss = {
                showRestPicker = false
                restPickerExerciseIndex = null
            }
        )
    }

    if (showDefaultRestPicker) {
        val currentDefaultRest by viewModel.sessionDefaultRestSeconds.collectAsState()
        PlayerDefaultRestPickerDialog(
            initialSeconds = currentDefaultRest,
            onSave = { seconds ->
                viewModel.setSessionDefaultRestSeconds(seconds)
                showDefaultRestPicker = false
            },
            onDismiss = { showDefaultRestPicker = false }
        )
    }

    if (showAddExerciseDialog) {
        PlayerAddExerciseDialog(
            viewModel = viewModel,
            searchQuery = addExerciseSearchQuery,
            onSearchQueryChange = { addExerciseSearchQuery = it },
            onDismiss = { showAddExerciseDialog = false }
        )
    }

    val activeGymPrompt by viewModel.activeGymPrompt.collectAsState()
    if (false && activeGymPrompt != null) {
        val (exerciseName, load) = activeGymPrompt!!
        PlayerGymConfigPromptDialog(
            exerciseName = exerciseName,
            load = load,
            onConfirm = { viewModel.confirmGymConfig(exerciseName, load) },
            onDismiss = { viewModel.dismissGymConfigPrompt(exerciseName) }
        )
    }

    if (activeW == null || activeExs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Transparent), contentAlignment = Alignment.Center) {
            Text("Nenhuma sessão de treino ativa.", color = OnSurfaceDim)
        }
        return
    }

    // Replacement Exercise Flow BottomSheet
    replaceExerciseIndex?.let { index ->
        val currentWorkoutEx = activeExs.getOrNull(index)
        if (currentWorkoutEx != null) {
            FlowSubstitutionBottomSheet(
                currentExercise = currentWorkoutEx,
                allExercisesList = combinedExercises,
                onSelectExercise = { selectedEx ->
                    viewModel.replaceExerciseInActiveWorkout(index, selectedEx)
                    replaceExerciseIndex = null
                    exerciseSearchQuery = ""
                    AudioSynth.playTickSound()
                },
                onCreateAndReplaceCustomExercise = { customName, equipmentCategory, useLbs ->
                    viewModel.createAndReplaceCustomExerciseInActiveWorkout(
                        index = index,
                        name = customName,
                        equipmentCategory = equipmentCategory,
                        useLbs = useLbs
                    )
                    replaceExerciseIndex = null
                    exerciseSearchQuery = ""
                },
                onDismiss = {
                    replaceExerciseIndex = null
                    exerciseSearchQuery = ""
                }
            )
        }
    }

    // Weight Adjustment Visual Bottom Sheet
    showWeightSheetForSet?.let { (exIndex, setIndex) ->
        val ex = activeExs.getOrNull(exIndex)
        val set = ex?.sets?.getOrNull(setIndex)
        if (ex != null && set != null) {
            WeightAdjustmentBottomSheet(
                targetWeight = set.weight.toDouble(),
                equipment = ex.equipment,
                exerciseName = ex.name,
                onConfirm = { finalWeight ->
                    viewModel.setSetMetrics(exIndex, setIndex, set.reps, finalWeight.toFloat())
                    showWeightSheetForSet = null
                },
                onDismiss = {
                    showWeightSheetForSet = null
                }
            )
        } else {
            showWeightSheetForSet = null
        }
    }

    // Weight/Reps Inline Edit Dialog
    editingSetIndices?.let { indices ->
        val (exIndex, setIndex) = indices
        val ex = activeExs.getOrNull(exIndex)
        val set = ex?.sets?.getOrNull(setIndex)
        if (ex != null && set != null) {
            PlayerInlineSetEditDialog(
                editingKey = indices,
                ex = ex,
                set = set,
                targetField = editTargetField,
                initialWeightStr = editWeightStr,
                initialRepsStr = editRepsStr,
                onSaveWeight = { w -> viewModel.setSetMetrics(exIndex, setIndex, set.reps, w) },
                onSaveReps = { r -> viewModel.setSetMetrics(exIndex, setIndex, r, set.weight) },
                onDismiss = { editingSetIndices = null }
            )
        } else {
            editingSetIndices = null
        }
    }

    if (showWeightsDialog && activeW != null) {
        val currentEx = activeExs.getOrNull(currentIndex)
        if (currentEx != null) {
            PlayerWeightsCalibrationDialog(
                currentEx = currentEx,
                onSaveCalibration = { selectedCategory, weightToApply ->
                    viewModel.updateExerciseEquipmentByName(
                        exerciseName = currentEx.name,
                        equipmentCategory = selectedCategory,
                        applyWeightToUncompletedSets = weightToApply
                    )
                    showWeightsDialog = false
                },
                onDismiss = { showWeightsDialog = false }
            )
        }
    }

    var showPauseWorkoutDialog by remember { mutableStateOf(false) }

    if (showPauseWorkoutDialog) {
        PlayerPauseWorkoutDialog(
            onConfirmPause = {
                showPauseWorkoutDialog = false
                viewModel.pauseActiveSessionAndExit()
            },
            onDismiss = { showPauseWorkoutDialog = false }
        )
    }

    val isAnyPanelOpen = showWeightsDialog || showRestPicker || showDefaultRestPicker || (activeTab != 0)
    BackHandler(enabled = isAnyPanelOpen) {
        when {
            showWeightsDialog -> {
                showWeightsDialog = false
                AudioSynth.playTickSound()
            }
            showRestPicker -> {
                showRestPicker = false
                restPickerExerciseIndex = null
                AudioSynth.playTickSound()
            }
            showDefaultRestPicker -> {
                showDefaultRestPicker = false
                AudioSynth.playTickSound()
            }
            activeTab != 0 -> {
                activeTab = 0
                AudioSynth.playTickSound()
            }
        }
    }

    BackHandler(enabled = activeW != null && !isAnyPanelOpen) {
        if (isPreSessionActive) {
            showPauseWorkoutDialog = true
        } else {
            viewModel.isPreSessionActive.value = true
        }
    }

    val playerLifecycleOwner = LocalLifecycleOwner.current

    // Recálculo imediato de remainingSeconds e workoutDurationSeconds a partir do relógio físico (SystemClock.elapsedRealtime())
    // no exato milissegundo em que a tela é desbloqueada (ON_RESUME)
    DisposableEffect(playerLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncTimersFromPhysicalClockOnResume()
            }
        }
        playerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            playerLifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isPreSessionActive) {
        viewModel.syncTimersFromPhysicalClockOnResume()
    }

    if (isPreSessionActive) {
        PlayerPreSessionSection(
            viewModel = viewModel,
            activeW = activeW,
            activeExs = activeExs,
            currentIndex = currentIndex,
            gymFontScale = gymFontScale,
            workoutDurationSeconds = workoutDurationState.value,
            isRestActive = isRestActive,
            restRemaining = restRemaining,
            restTotal = restTotal,
            gymProfiles = gymProfiles,
            activeGymProfile = activeGymProfile,
            onOpenPauseDialog = { showPauseWorkoutDialog = true },
            onOpenRestPickerForIndex = { idx ->
                restPickerExerciseIndex = idx
                showRestPicker = true
            },
            onOpenDefaultRestPicker = { showDefaultRestPicker = true },
            onOpenAddExerciseDialog = { showAddExerciseDialog = true },
            onOpenReplaceExerciseForIndex = { idx ->
                replaceExerciseIndex = idx
                exerciseSearchQuery = ""
                AudioSynth.playTickSound()
            }
        )
        return
    }

    val displayExercises = remember(activeExs) {
        val filtered = activeExs.filterNot { it.blockType.equals("Aquecimento", ignoreCase = true) || it.name.contains("Aquecimento", ignoreCase = true) }
        if (filtered.isNotEmpty()) filtered else activeExs
    }

    val currentEx = displayExercises.getOrNull(currentIndex) ?: displayExercises.firstOrNull()
    if (currentEx == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Transparent), contentAlignment = Alignment.Center) {
            Text("Nenhuma sessão de treino ativa.", color = OnSurfaceDim)
        }
        return
    }

    val currentSetIndex = remember(currentEx.sets) {
        val firstUncompleted = currentEx.sets.indexOfFirst { !it.completed }
        if (firstUncompleted != -1) firstUncompleted else (currentEx.sets.size - 1).coerceAtLeast(0)
    }

    val lastSetCompletionMs by viewModel.lastSetCompletionTimeMs.collectAsState()
    var isSetCooldownActive by remember { mutableStateOf(false) }
    var showActiveExerciseNoteDialog by remember { mutableStateOf(false) }
    LaunchedEffect(lastSetCompletionMs) {
        if (lastSetCompletionMs > 0L) {
            val elapsed = System.currentTimeMillis() - lastSetCompletionMs
            if (elapsed in 0..500L) {
                isSetCooldownActive = true
                delay(500L - elapsed)
                isSetCooldownActive = false
            }
        }
    }

    val (histMaxWeight, histMaxReps) = remember(currentEx.name) {
        viewModel.getHistoricalMaxForExercise(currentEx.name)
    }
    val lastCompletedSet = remember(viewModel.history, currentEx.name) {
        viewModel.history.value
            .sortedByDescending { it.date }
            .asSequence()
            .mapNotNull { entry ->
                val exercises = try {
                    JsonUtils.parseWorkoutExercises(entry.exercisesJson)
                } catch (e: Exception) {
                    emptyList()
                }
                exercises.find { it.name.equals(currentEx.name, ignoreCase = true) }
            }
            .flatMap { it.sets }
            .firstOrNull { it.completed }
    }

    val workoutFlowState by viewModel.workoutFlowState.collectAsState()
    var showSessionStartedBanner by remember { mutableStateOf(false) }
    LaunchedEffect(workoutFlowState) {
        if (workoutFlowState == WorkoutFlowState.Running && workoutDurationState.value < 6) {
            showSessionStartedBanner = true
            delay(3500)
            showSessionStartedBanner = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showSessionStartedBanner,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = tween(400, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(400)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(350)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                .zIndex(200f)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF161922),
                border = specularRimBorder(width = 1.dp, topAlpha = 0.35f, bottomAlpha = 0.08f),
                shadowElevation = 12.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(Primary, shape = CircleShape)
                    )
                    Column {
                        Text(
                            text = "Sessão Ativa: Bom Treino!",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Cronômetro iniciado • Cargas configuradas",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // FLOW STATE HEADER & HERO CARDS
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                val activeWorkoutObj by viewModel.activeWorkout.collectAsState()
                val completedSetsForHeader = activeExs.flatMap { it.sets }.count { it.completed }

                FlowStateHeader(
                    workoutName = activeWorkoutObj?.name ?: "Treino de Hoje",
                    currentIndex = currentIndex,
                    totalExercises = displayExercises.size,
                    completedSetsCount = completedSetsForHeader,
                    onBackClick = {
                        viewModel.isPreSessionActive.value = true
                        AudioSynth.playTickSound()
                    },
                    onFinishClick = {
                        viewModel.tryFinishActiveWorkout(onShowPartialConfirmation = { showFinishConfirmation = true })
                    },
                    currentBpm = currentBpm,
                    onHrClick = {
                        AudioSynth.playTickSound()
                        requestBlePermissionsAndOpenSheetInWorkout()
                    },
                    fontScale = gymFontScale,
                    onDecreaseFontScale = { viewModel.adjustGymFontScale(-0.10f) },
                    onIncreaseFontScale = { viewModel.adjustGymFontScale(0.10f) },
                    onResetFontScale = { viewModel.resetGymFontScale() }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. Warmup Card (if warmup block)
                    if (currentEx.blockType.equals("Aquecimento", ignoreCase = true) || currentEx.name.contains("Aquecimento", ignoreCase = true)) {
                        FlowWarmupCard(
                            warmupExerciseName = currentEx.name,
                            setsInfo = "${currentEx.sets.size} séries de preparação",
                            onSkipWarmup = {
                                if (currentIndex < displayExercises.lastIndex) {
                                    viewModel.currentExerciseIndex.value = currentIndex + 1
                                    AudioSynth.playTickSound()
                                }
                            }
                        )
                    }

                    // 2. Protagonist Current Exercise Card
                    FlowCurrentExerciseCard(
                        currentExercise = currentEx,
                        onOpenReplacementSheet = {
                            replaceExerciseIndex = currentIndex
                            exerciseSearchQuery = ""
                            AudioSynth.playTickSound()
                        },
                        onSelectAlternativeOption = { optionName ->
                            val realIdx = activeExs.indexOfFirst {
                                it.id == currentEx.id && it.name == currentEx.name
                            }.let { if (it != -1) it else currentIndex }
                            viewModel.selectExerciseAlternative(realIdx, optionName)
                            AudioSynth.playTickSound()
                        }
                    )
                }

                // 3 ACTION CHIPS BELOW HERO IMAGE (Dark + Blue/Cyan Oficial)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // DESCANSO CHIP
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .fillMaxHeight()
                            .clickable {
                                if (showRestPicker) {
                                    showRestPicker = false
                                    restPickerExerciseIndex = null
                                } else {
                                    restPickerExerciseIndex = currentIndex
                                    showRestPicker = true
                                    activeTab = 0
                                    showWeightsDialog = false
                                }
                                AudioSynth.playTickSound()
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (showRestPicker) Primary.copy(alpha = 0.22f) else Color(0xFF1E2430)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        border = if (showRestPicker) BorderStroke(1.dp, Primary) else specularRimBorder(width = 1.dp, topAlpha = 0.26f, bottomAlpha = 0.05f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Timer, null, tint = Primary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "DESCANSO",
                                color = if (showRestPicker) Color(0xFF29B6F6) else Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // ANÁLISES CHIP
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .fillMaxHeight()
                            .clickable {
                                activeTab = if (activeTab == 2) 0 else 2
                                if (activeTab == 2) {
                                    showRestPicker = false
                                    showWeightsDialog = false
                                }
                                AudioSynth.playTickSound()
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (activeTab == 2) Primary.copy(alpha = 0.22f) else Color(0xFF1E2430)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        border = if (activeTab == 2) BorderStroke(1.dp, Primary) else specularRimBorder(width = 1.dp, topAlpha = 0.26f, bottomAlpha = 0.05f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Analytics, null, tint = Primary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "ANÁLISES",
                                color = if (activeTab == 2) Color(0xFF29B6F6) else Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // CARGAS CHIP
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .fillMaxHeight()
                            .clickable {
                                showWeightsDialog = !showWeightsDialog
                                if (showWeightsDialog) {
                                    showRestPicker = false
                                    activeTab = 0
                                }
                                AudioSynth.playTickSound()
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (showWeightsDialog) Primary.copy(alpha = 0.22f) else Color(0xFF1E2430)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        border = if (showWeightsDialog) BorderStroke(1.dp, Primary) else specularRimBorder(width = 1.dp, topAlpha = 0.26f, bottomAlpha = 0.05f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Tune, null, tint = Primary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "CARGAS",
                                color = if (showWeightsDialog) Color(0xFF29B6F6) else Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val listState = rememberLazyListState()
            val autoCenterActiveSet = true

            LaunchedEffect(currentIndex, currentSetIndex) {
                if (autoCenterActiveSet && activeTab == 0 && currentEx.sets.isNotEmpty()) {
                    val isAbdominalEx = currentEx.category.lowercase() == "abdominais" || currentEx.category.lowercase() == "abdominal"
                    val hasTempoTimer = currentEx.executionType == "TEMPO" || isAbdominalEx
                    val baseHeaderItemsCount = if (hasTempoTimer) 3 else 2
                    val targetItemIndex = (baseHeaderItemsCount + currentSetIndex).coerceIn(0, (baseHeaderItemsCount + currentEx.sets.size - 1).coerceAtLeast(0))

                    val viewportHeight = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
                    val scrollOffset = if (viewportHeight > 0) -viewportHeight / 3 else 0
                    try {
                        listState.animateScrollToItem(index = targetItemIndex, scrollOffset = scrollOffset)
                    } catch (_: Exception) {}
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Transparent)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 140.dp, top = 4.dp)
            ) {
                // TAB 0: SERIES SET TABLE with Inline editing
                if (activeTab == 0) {
                    val isAbdominalEx = currentEx.category.lowercase() == "abdominais" || currentEx.category.lowercase() == "abdominal"
                    if (currentEx.executionType == "TEMPO" || isAbdominalEx) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceDim),
                                border = BorderStroke(1.dp, Primary.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Timer,
                                            contentDescription = "Tempo",
                                            tint = Primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        val formattedTempoStr = remember(tempoRemaining) {
                                            val mins = tempoRemaining / 60
                                            val secs = tempoRemaining % 60
                                            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                                        }
                                        Text(
                                            text = formattedTempoStr,
                                            color = Color.White,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Black,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.resetTempoTimer()
                                                AudioSynth.playTickSound()
                                            },
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text("Zerar", color = Color.White, fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = {
                                                if (isTempoActive) {
                                                    viewModel.pauseTempoTimer()
                                                } else {
                                                    if (tempoRemaining <= 0) {
                                                        viewModel.startTempoTimer(tempoTotal.coerceAtLeast(60))
                                                    } else {
                                                        viewModel.resumeTempoTimer()
                                                    }
                                                }
                                                AudioSynth.playTickSound()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isTempoActive) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = if (isTempoActive) "Pausar" else "Iniciar",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = if (isTempoActive) "PAUSAR" else "INICIAR",
                                                    color = Color.Black,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // "Séries Eficazes" header
                    item {
                        val exProgressionSuggestion = progressionSuggestions[currentEx.name.trim().lowercase()]
                        val currentWorkingWeight = currentEx.sets.firstOrNull { !it.completed }?.weight
                            ?: currentEx.sets.firstOrNull()?.weight
                            ?: 0f
                        val showProgressionBadge = exProgressionSuggestion != null &&
                            exProgressionSuggestion.progressionApplied &&
                            exProgressionSuggestion.deltaKg > 0f &&
                            currentWorkingWeight > exProgressionSuggestion.previousWeightKg

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Séries Eficazes",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (showProgressionBadge && exProgressionSuggestion != null) {
                                val deltaFormatted = WeightCalculator.formatStepNumber(exProgressionSuggestion.deltaKg)
                                Surface(
                                    color = Success.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, Success.copy(alpha = 0.42f)),
                                    modifier = Modifier.testTag("progression_suggestion_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                            contentDescription = "Progressão conservadora de carga sugerida",
                                            tint = Success,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "+$deltaFormatted kg sugerido",
                                            color = Success,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Table Header: SÉRIE | CARGA (KG) | REPS | OK
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SÉRIE",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp,
                                modifier = Modifier.width(44.dp),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )

                            Text(
                                text = "CARGA (KG)",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )

                            Text(
                                text = "REPS",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )

                            Text(
                                text = "OK",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp,
                                modifier = Modifier.width(40.dp),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        HorizontalDivider(color = Color(0xFF00B0FF).copy(alpha = 0.15f), thickness = 1.dp)
                    }

                    // The list of compact series sets
                    itemsIndexed(
                        items = currentEx.sets,
                        key = { _, set -> set.id }
                    ) { setIndex, set ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    viewModel.deleteSetFromExercise(currentIndex, setIndex)
                                    AudioSynth.playTickSound()
                                    true
                                } else {
                                    false
                                }
                            }
                        )

                        val isActive = setIndex == currentSetIndex
                        val isCompleted = set.completed
                        val eqConfigVer by WeightCalculator.equipmentConfigVersion.collectAsState()
                        val weightStep = remember(currentEx.name, currentEx.equipment, set.weight, eqConfigVer) {
                            WeightCalculator.getSavedWeightStep(
                                context = context,
                                exerciseName = currentEx.name,
                                fallbackEquipment = currentEx.equipment,
                                currentWeight = set.weight
                            )
                        }
                        val formattedWeightStr = remember(set.weight) {
                            WeightCalculator.formatStepNumber(set.weight)
                        }
                        val (displayWeightMain, displayWeightUnit) = remember(currentEx.name, currentEx.equipment, set.weight, eqConfigVer) {
                            WeightCalculator.formatWeightDisplayPairForSet(
                                context = context,
                                exerciseName = currentEx.name,
                                fallbackEquipment = currentEx.equipment,
                                weightKg = set.weight
                            )
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = true,
                            backgroundContent = {
                                if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                    val color = when (dismissState.targetValue) {
                                        SwipeToDismissBoxValue.EndToStart -> Error
                                        else -> Color.Transparent
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(vertical = 1.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(color),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Excluir Série",
                                            tint = Color.White,
                                            modifier = Modifier.padding(end = 16.dp).size(20.dp)
                                        )
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize())
                                }
                            }
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = if (isActive) 56.dp else 48.dp)
                                    .then(
                                        if (isCompleted && !isActive) Modifier.alpha(0.65f)
                                        else Modifier
                                    ),
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        isActive -> Color(0xFF00B0FF).copy(alpha = 0.14f)
                                        isCompleted -> Color(0xFF11151D)
                                        else -> Color(0xFF161922)
                                    }
                                ),
                                shape = RoundedCornerShape(12.dp),
                                border = when {
                                    isActive -> BorderStroke(
                                        1.8.dp,
                                        Brush.linearGradient(
                                            colors = listOf(Color(0xFF00E5FF), Color(0xFF00B0FF))
                                        )
                                    )
                                    isCompleted -> BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.25f))
                                    else -> specularRimBorder(width = 1.dp, topAlpha = 0.22f, bottomAlpha = 0.04f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = if (isActive) 8.dp else 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // 1. Badge da Série
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp, 32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = isCompleted || !isSetCooldownActive) {
                                                viewModel.toggleSetCompletion(currentIndex, setIndex)
                                            }
                                            .testTag("set_badge_box_${setIndex}")
                                            .then(
                                                when {
                                                    isActive -> Modifier
                                                        .background(
                                                            brush = Brush.verticalGradient(
                                                                colors = listOf(Color(0xFF29B6F6), Color(0xFF00B0FF))
                                                            )
                                                        )
                                                        .border(
                                                            BorderStroke(
                                                                1.dp,
                                                                Brush.verticalGradient(
                                                                    colors = listOf(
                                                                        Color(0xFF80D8FF).copy(alpha = 0.7f),
                                                                        Color(0xFF0288D1).copy(alpha = 0.25f)
                                                                    )
                                                                )
                                                            ),
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                    isCompleted -> Modifier
                                                        .background(Color(0xFF00E676).copy(alpha = 0.18f))
                                                        .border(1.dp, Color(0xFF00E676).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                    else -> Modifier
                                                        .background(Color(0xFF1E2430))
                                                        .border(specularRimBorder(1.dp, 0.22f, 0.04f), RoundedCornerShape(8.dp))
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "S${set.index}",
                                            color = when {
                                                isActive -> Color.Black
                                                isCompleted -> Color(0xFF00E676)
                                                else -> Color.White
                                            },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }

                                    // 2. Controle de Peso (- valor +)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .clickable {
                                                    viewModel.updateSetMetrics(currentIndex, setIndex, repsDelta = 0, weightDelta = -weightStep)
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = "Diminuir Peso",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }

                                        BoxWithConstraints(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .height(38.dp)
                                                .padding(horizontal = 2.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isActive) Color(0xFF00B0FF).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                                                .clickable {
                                                    editingSetIndices = Pair(currentIndex, setIndex)
                                                    editTargetField = "weight"
                                                    editWeightStr = formattedWeightStr
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val isBwZero = displayWeightMain == "Peso Corporal"
                                            val isLbs = displayWeightUnit.startsWith("(")
                                            val currentDensity = LocalDensity.current
                                            val showWeightUnit = displayWeightUnit.isNotEmpty() &&
                                                (isLbs || displayWeightMain.length <= 5)
                                            val baseWeightSp = when {
                                                isBwZero -> 11f
                                                isLbs -> 15.5f
                                                displayWeightMain.length <= 2 -> 19.5f
                                                displayWeightMain.length == 3 -> if (maxWidth < 72.dp) 16.5f else 18.5f
                                                displayWeightMain.length == 4 -> if (maxWidth < 78.dp) 14.5f else 16.5f
                                                else -> if (maxWidth < 84.dp) 13.5f else 15f
                                            }
                                            val fontScaleCompensation = if (!isBwZero && currentDensity.fontScale > 1.05f) {
                                                (1.05f / currentDensity.fontScale).coerceAtLeast(0.68f)
                                            } else {
                                                1f
                                            }
                                            var autoShrinkFactor by remember(displayWeightMain, displayWeightUnit, maxWidth, currentDensity.fontScale) {
                                                mutableFloatStateOf(1f)
                                            }
                                            val effectiveWeightSize = (baseWeightSp * fontScaleCompensation * autoShrinkFactor).coerceAtLeast(10f).sp
                                            val effectiveUnitSize = ((if (isLbs) 9.5f else 10.5f) * fontScaleCompensation * autoShrinkFactor).coerceAtLeast(8f).sp

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = displayWeightMain,
                                                    color = if (isBwZero) Color(0xFF29B6F6) else Color.White,
                                                    fontSize = effectiveWeightSize,
                                                    lineHeight = if (isBwZero) 11.5.sp else TextUnit.Unspecified,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    textAlign = TextAlign.Center,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                                    maxLines = if (isBwZero) 2 else 1,
                                                    softWrap = isBwZero,
                                                    onTextLayout = { layoutResult ->
                                                        if (!isBwZero && layoutResult.hasVisualOverflow && autoShrinkFactor > 0.62f) {
                                                            autoShrinkFactor = (autoShrinkFactor * 0.88f).coerceAtLeast(0.62f)
                                                        }
                                                    }
                                                )
                                                if (showWeightUnit) {
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    Text(
                                                        text = displayWeightUnit,
                                                        color = Color(0xFF38BDF8),
                                                        fontSize = effectiveUnitSize,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        onTextLayout = { layoutResult ->
                                                            if (layoutResult.hasVisualOverflow && autoShrinkFactor > 0.62f) {
                                                                autoShrinkFactor = (autoShrinkFactor * 0.88f).coerceAtLeast(0.62f)
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                            if (prSetIds.contains(set.id)) {
                                                Icon(
                                                    imageVector = Icons.Default.EmojiEvents,
                                                    contentDescription = "Recorde Pessoal",
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 2.dp, end = 2.dp)
                                                        .size(10.dp)
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .clickable {
                                                    viewModel.updateSetMetrics(currentIndex, setIndex, repsDelta = 0, weightDelta = weightStep)
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Aumentar Peso",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }

                                    // 3. Controle de Repetições (- reps +)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .clickable {
                                                    viewModel.updateSetMetrics(currentIndex, setIndex, repsDelta = -1, weightDelta = 0f)
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = "Diminuir Repetições",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 2.dp)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isActive) Color(0xFF00B0FF).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                                                .clickable {
                                                    editingSetIndices = Pair(currentIndex, setIndex)
                                                    editTargetField = "reps"
                                                    editRepsStr = "${set.reps}"
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                val repsStr = "${set.reps}"
                                                val isEachSide = WeightCalculator.isEachSideReps(
                                                    context,
                                                    currentEx.name,
                                                    currentEx.equipment
                                                )
                                                val repsFontSize = when {
                                                    repsStr.length <= 3 -> 19.5.sp
                                                    repsStr.length == 4 -> 17.sp
                                                    else -> 15.sp
                                                }
                                                Text(
                                                    text = repsStr,
                                                    color = Color.White,
                                                    fontSize = repsFontSize,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val showRepsUnit = isEachSide || repsStr.length < 4
                                                if (showRepsUnit) {
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    Text(
                                                        text = if (isEachSide) "reps/lado" else "reps",
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .clickable {
                                                    viewModel.updateSetMetrics(currentIndex, setIndex, repsDelta = 1, weightDelta = 0f)
                                                    AudioSynth.playTickSound()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Aumentar Repetições",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }

                                    // 4. Botão Check de concluir série
                                    Box(
                                        modifier = Modifier
                                            .size(if (isActive) 38.dp else 34.dp)
                                            .clip(CircleShape)
                                            .alpha(if (!isCompleted && isSetCooldownActive) 0.45f else 1f)
                                            .background(
                                                when {
                                                    isCompleted -> Color(0xFF00E676)
                                                    isActive -> Color(0xFF00B0FF).copy(alpha = 0.22f)
                                                    else -> Color.White.copy(alpha = 0.06f)
                                                }
                                            )
                                            .border(
                                                width = if (isActive) 2.dp else if (isCompleted) 1.5.dp else 1.dp,
                                                color = when {
                                                    isCompleted -> Color(0xFF00E676)
                                                    isActive -> Color(0xFF00E5FF)
                                                    else -> Color.White.copy(alpha = 0.15f)
                                                },
                                                shape = CircleShape
                                            )
                                            .clickable(enabled = isCompleted || !isSetCooldownActive) {
                                                viewModel.toggleSetCompletion(currentIndex, setIndex)
                                            }
                                            .testTag("set_toggle_box_${setIndex}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = if (isCompleted) "Série Concluída" else "Concluir Série",
                                            tint = if (isCompleted) Color.Black else if (isActive) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.4f),
                                            modifier = Modifier.size(if (isActive) 20.dp else 18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // "+ Adicionar Série"
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addSetToExercise(currentIndex)
                                    AudioSynth.playTickSound()
                                }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Adicionar Série",
                                tint = Primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Adicionar Série",
                                color = Primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Preview Discreto do Próximo Exercício
                        val nextExercise = displayExercises.getOrNull(currentIndex + 1)
                        Surface(
                            color = Color(0xFF151922),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 4.dp)
                                .clickable(enabled = nextExercise != null) {
                                    if (nextExercise != null) {
                                        viewModel.currentExerciseIndex.value = currentIndex + 1
                                        AudioSynth.playTickSound()
                                    }
                                }
                                .testTag("next_exercise_discreet_preview_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Próximo Exercício",
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    val previewText = if (nextExercise != null) {
                                        val nextSetsCount = nextExercise.sets.size.coerceAtLeast(1)
                                        val nextReps = nextExercise.sets.firstOrNull()?.reps ?: 10
                                        "A SEGUIR (${currentIndex + 2}/${displayExercises.size}): ${nextExercise.name} • ${nextSetsCount}x${nextReps}"
                                    } else {
                                        "Último exercício da sessão"
                                    }
                                    Text(
                                        text = previewText,
                                        color = if (nextExercise != null) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        softWrap = true,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (nextExercise != null) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = Color(0xFF00B0FF).copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(0.5.dp, Color(0xFF00E5FF).copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .clickable {
                                                viewModel.swapExerciseOrderInActiveWorkout(currentIndex, currentIndex + 1)
                                            }
                                            .testTag("swap_with_next_exercise_btn")
                                    ) {
                                        Text(
                                            text = "Inverter",
                                            color = Color(0xFF00E5FF),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // PR Card, Last Series, Recommended Rest and Substituir button
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Card 1: Recorde Pessoal (PR)
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 68.dp)
                                        .fillMaxHeight()
                                        .wrapContentHeight(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                                    border = specularRimBorder(width = 1.dp, topAlpha = 0.28f, bottomAlpha = 0.04f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 68.dp)
                                            .background(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color(0xFF161922), Color(0xFF11151D))
                                                )
                                            )
                                            .drawBehind {
                                                drawRect(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            Primary.copy(alpha = 0.14f),
                                                            Color.Transparent
                                                        ),
                                                        center = Offset(size.width * 0.5f, 0f),
                                                        radius = size.width * 0.9f
                                                    )
                                                )
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "RECORDE",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.3.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = if (histMaxWeight > 0f) "${histMaxWeight.toInt()} kg x $histMaxReps" else "--",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Card 2: Última Série
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 68.dp)
                                        .fillMaxHeight()
                                        .wrapContentHeight(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                                    border = specularRimBorder(width = 1.dp, topAlpha = 0.28f, bottomAlpha = 0.04f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 68.dp)
                                            .background(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color(0xFF161922), Color(0xFF11151D))
                                                )
                                            )
                                            .drawBehind {
                                                drawRect(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            Primary.copy(alpha = 0.14f),
                                                            Color.Transparent
                                                        ),
                                                        center = Offset(size.width * 0.5f, 0f),
                                                        radius = size.width * 0.9f
                                                    )
                                                )
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "ÚLTIMA",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.3.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val lastText = if (lastCompletedSet != null) {
                                                "${WeightCalculator.formatStepNumber(lastCompletedSet.weight)} kg x ${lastCompletedSet.reps}"
                                            } else {
                                                "--"
                                            }
                                            var lastCardScale by remember(lastText) { mutableFloatStateOf(1f) }
                                            Text(
                                                text = lastText,
                                                color = Color.White,
                                                fontSize = (14.5f * lastCardScale).coerceAtLeast(10f).sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                onTextLayout = { layoutResult ->
                                                    if (layoutResult.hasVisualOverflow && lastCardScale > 0.7f) {
                                                        lastCardScale = (lastCardScale * 0.9f).coerceAtLeast(0.7f)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                // Card 3: Descanso Recomendado
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 68.dp)
                                        .fillMaxHeight()
                                        .wrapContentHeight()
                                        .clickable {
                                            restPickerExerciseIndex = currentIndex
                                            showRestPicker = true
                                            AudioSynth.playTickSound()
                                        },
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                                    border = specularRimBorder(width = 1.dp, topAlpha = 0.28f, bottomAlpha = 0.04f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 68.dp)
                                            .background(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color(0xFF161922), Color(0xFF11151D))
                                                )
                                            )
                                            .drawBehind {
                                                drawRect(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            Primary.copy(alpha = 0.14f),
                                                            Color.Transparent
                                                        ),
                                                        center = Offset(size.width * 0.5f, 0f),
                                                        radius = size.width * 0.9f
                                                    )
                                                )
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "DESCANSO",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.3.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "${currentEx.restTimeSeconds}s",
                                                    color = Color.White,
                                                    fontSize = 14.5.sp,
                                                    lineHeight = 18.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.ArrowDropDown,
                                                    contentDescription = "Configurar descanso",
                                                    tint = Color(0xFF29B6F6),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Substituir & Anotar Feedback Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        replaceExerciseIndex = currentIndex
                                        exerciseSearchQuery = ""
                                        AudioSynth.playTickSound()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E2430)),
                                    border = specularRimBorder(width = 1.dp, topAlpha = 0.28f, bottomAlpha = 0.04f),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .wrapContentHeight()
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapHoriz,
                                            contentDescription = "Substituir exercício",
                                            tint = Primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "SUBSTITUIR",
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        showActiveExerciseNoteDialog = true
                                        AudioSynth.playTickSound()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (currentEx.notes.isNotBlank()) Color(0xFF0F3B4B) else Color(0xFF1E2330)
                                    ),
                                    border = BorderStroke(1.dp, if (currentEx.notes.isNotBlank()) Color(0xFF0EA5E9) else Color.White.copy(alpha = 0.12f)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 38.dp)
                                        .wrapContentHeight()
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EditNote,
                                            contentDescription = "Anotar feedback",
                                            tint = if (currentEx.notes.isNotBlank()) Color(0xFF0EA5E9) else Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (currentEx.notes.isNotBlank()) "NOTA REGISTRADA" else "ANOTAR FEEDBACK",
                                            color = if (currentEx.notes.isNotBlank()) Color(0xFF38BDF8) else Color(0xFFFBF7F4),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (currentEx.notes.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF0F1E29),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.5.dp, Color(0xFF0EA5E9).copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showActiveExerciseNoteDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EditNote,
                                            contentDescription = null,
                                            tint = Color(0xFF00B0FF),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = currentEx.notes,
                                            color = Color(0xFFE0F2FE),
                                            fontSize = 11.sp,
                                            fontStyle = FontStyle.Italic,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(96.dp))
                        }
                    }
                }

                // TAB 1: VÍDEO & INSTRUCTIONS
                if (activeTab == 1) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Demonstração da Execução", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(10.dp))

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                    colors = CardDefaults.cardColors(containerColor = SurfaceBright),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color.Black.copy(alpha = 0.4f), Color.Black.copy(alpha = 0.85f))
                                                )
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .background(Primary.copy(alpha = 0.15f), shape = CircleShape)
                                                    .border(1.5.dp, Primary, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayCircle,
                                                    contentDescription = "Demonstração de Execução",
                                                    tint = Primary,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                            Text("Guia de Execução Técnica", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Text("Postura, amplitude e controle do movimento", color = OnSurfaceDim, fontSize = 11.sp)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text("Descrição do Exercício", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Este exercício foca nos músculos estabilizadores e exige cadência rigorosa (recomenda-se 2s na descida e 1s na subida rápida). Atente-se à postura para poupar articulações.",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Musculatura Ativada", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Foco Primário: ${currentEx.category}\nFoco Secundário: Ombros, Estabilizadores",
                                    color = OnSurfaceDim,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // TAB 2: ANALYSIS (Cargas, volume cumulativo)
                if (activeTab == 2) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable {
                                    activeTab = 0
                                    AudioSynth.playTickSound()
                                },
                            colors = CardDefaults.cardColors(containerColor = Primary.copy(alpha = 0.15f)),
                            border = BorderStroke(1.dp, Primary.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
                                    Text("Voltar ao Exercício (Execução de Séries)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("SÉRIES ↩", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    item {
                        val eqConfigVer by WeightCalculator.equipmentConfigVersion.collectAsState()
                        val refW = currentEx.sets.maxOfOrNull { it.weight } ?: 20f
                        val savedCat = remember(currentEx.name, currentEx.equipment, eqConfigVer) {
                            WeightCalculator.getSavedEquipmentCategory(context, currentEx.name, currentEx.equipment)
                        }
                        val savedStep = remember(currentEx.name, currentEx.equipment, refW, eqConfigVer) {
                            WeightCalculator.getSavedWeightStep(context, currentEx.name, currentEx.equipment, refW)
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                val completedSets = currentEx.sets.filter { it.completed }
                                val volume = completedSets.sumOf { (it.reps * it.weight).toDouble() }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Volume da Sessão Ativa", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Surface(
                                        onClick = {
                                            showWeightsDialog = true
                                            AudioSynth.playTickSound()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Primary.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "$savedCat • ${WeightCalculator.formatStepPillText(savedStep)}",
                                            color = Primary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))

                                if (completedSets.isEmpty()) {
                                    Text("Volume nesta Sessão: 0 kg", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Marque séries como concluídas na aba SÉRIES para computar o volume desta sessão.", color = OnSurfaceDim, fontSize = 11.sp)
                                } else {
                                    Text("Volume Acumulado nesta Sessão: ${volume.toInt()} kg", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Média de Repetições: ${String.format(Locale.getDefault(), "%.1f", completedSets.map { it.reps }.average())} reps", color = OnSurfaceDim, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Week-by-week progress history
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Progresso Semanal (Histórico)", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(12.dp))

                                val weeklyProgress = viewModel.getWeeklyProgressForExercise(currentEx.name)
                                if (weeklyProgress.isEmpty()) {
                                    Text(
                                        text = "Nenhum histórico anterior para este exercício ainda. Complete e salve esta sessão para iniciar o registro semanal!",
                                        color = OnSurfaceDim,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    val maxVolume = weeklyProgress.map { it.totalVolume }.maxOrNull() ?: 1f
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        weeklyProgress.forEach { progress ->
                                            val fraction = if (maxVolume > 0f) progress.totalVolume / maxVolume else 0f
                                            val animatedFraction by animateFloatAsState(
                                                targetValue = fraction,
                                                animationSpec = tween(600, easing = EaseInOutQuad),
                                                label = "bar_growth"
                                            )
                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Default.Event,
                                                            contentDescription = "Semana",
                                                            tint = Primary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Text(progress.weekLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    Text("${progress.totalVolume.toInt()} kg", color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(8.dp)
                                                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(4.dp))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(animatedFraction.coerceIn(0.01f, 1f))
                                                            .fillMaxHeight()
                                                            .background(
                                                                brush = Brush.horizontalGradient(
                                                                    colors = listOf(Primary.copy(alpha = 0.6f), Primary)
                                                                ),
                                                                shape = RoundedCornerShape(4.dp)
                                                            )
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Carga Máxima: ${progress.maxWeight.toInt()} kg", color = OnSurfaceDim, fontSize = 10.sp)
                                                    Text("${progress.totalSets} séries concluídas", color = OnSurfaceDim, fontSize = 10.sp)
                                                }
                                            }
                                        }

                                        if (weeklyProgress.size >= 2) {
                                            val last = weeklyProgress.last()
                                            val prev = weeklyProgress[weeklyProgress.size - 2]
                                            val percentChange = if (prev.totalVolume > 0f) {
                                                ((last.totalVolume - prev.totalVolume) / prev.totalVolume) * 100
                                            } else 0f

                                            Spacer(modifier = Modifier.height(6.dp))
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                                            Spacer(modifier = Modifier.height(6.dp))

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (percentChange >= 0f) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                                    contentDescription = "Tendência",
                                                    tint = if (percentChange >= 0f) Success else Error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = if (percentChange >= 0f) {
                                                        "Evolução: +${String.format(Locale.getDefault(), "%.1f", percentChange)}% de volume em relação à semana anterior!"
                                                    } else {
                                                        "Volume reduziu ${String.format(Locale.getDefault(), "%.1f", percentChange)}% em relação à semana passada. Mantenha a constância!"
                                                    },
                                                    color = if (percentChange >= 0f) Success else Color.LightGray,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val hasPendingSets = currentEx.sets.any { !it.completed }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            SurfaceDim.copy(alpha = 0.95f),
                            SurfaceDim
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeTab == 0) {
                val physicalRestRemaining = if (com.example.services.WorkoutServiceState.isRestTimerActive.value &&
                    com.example.services.WorkoutServiceState.restEndElapsedRealtime > 0L
                ) {
                    com.example.services.WorkoutServiceState.computeRemainingRestSeconds()
                } else {
                    restRemaining
                }
                val showPlayerRestOverlay = MainViewModel.shouldShowRestTimer(
                    isRestTimerActive = restActive,
                    restRemainingSeconds = physicalRestRemaining
                )
                if (showPlayerRestOverlay) {
                    FlowRestOverlay(
                        restRemaining = physicalRestRemaining,
                        restTotal = restTotal,
                        nextExercise = displayExercises.getOrNull(currentIndex + 1),
                        onModifyRest = { delta -> viewModel.modifyRestTimer(delta) },
                        onSkipRest = { viewModel.skipRestTimer() },
                        currentBpm = currentBpm
                    )
                } else if (hasPendingSets) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!isSetCooldownActive) {
                                    val nextUncompletedSetIndex = currentEx.sets.indexOfFirst { !it.completed }
                                    if (nextUncompletedSetIndex != -1) {
                                        viewModel.toggleSetCompletion(currentIndex, nextUncompletedSetIndex)
                                    }
                                }
                            },
                            enabled = !isSetCooldownActive,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent
                            ),
                            contentPadding = PaddingValues(0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .alpha(if (isSetCooldownActive) 0.55f else 1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = if (isSetCooldownActive) {
                                            listOf(Color(0xFF1E3A5F), Color(0xFF13263E))
                                        } else {
                                            listOf(Color(0xFF29B6F6), Color(0xFF00B0FF))
                                        }
                                    )
                                )
                                .border(
                                    BorderStroke(
                                        1.dp,
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFF80D8FF).copy(alpha = if (isSetCooldownActive) 0.25f else 0.65f),
                                                Color(0xFF0288D1).copy(alpha = 0.2f)
                                            )
                                        )
                                    ),
                                    RoundedCornerShape(12.dp)
                                )
                                .testTag("register_set_button")
                        ) {
                            Text(
                                text = if (isSetCooldownActive) "SÉRIE REGISTRADA ✓" else "REGISTRAR SÉRIE",
                                color = if (isSetCooldownActive) Color.White else Color.Black,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }

                        val allCompleted = currentEx.sets.isNotEmpty() && currentEx.sets.all { it.completed }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E2430))
                                .border(specularRimBorder(1.dp, 0.28f, 0.05f), RoundedCornerShape(12.dp))
                                .clickable {
                                    currentEx.sets.forEachIndexed { sIdx, s ->
                                        if (!s.completed) {
                                            viewModel.toggleSetCompletion(currentIndex, sIdx)
                                        }
                                    }
                                    AudioSynth.playTickSound()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = "Concluir Tudo",
                                tint = if (allCompleted) Primary else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (activeTab == 0 && !hasPendingSets) {
                val isLast = currentIndex == activeExs.lastIndex
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.isPreSessionActive.value = true
                            AudioSynth.playTickSound()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("return_to_session_button")
                    ) {
                        Text(
                            text = "SESSÃO DE HOJE",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = {
                            if (isLast) {
                                viewModel.tryFinishActiveWorkout(onShowPartialConfirmation = { showFinishConfirmation = true })
                            } else {
                                viewModel.currentExerciseIndex.value += 1
                                AudioSynth.playTickSound()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isLast) Success else Primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("next_exercise_button")
                    ) {
                        Text(
                            text = if (isLast) "CONCLUIR TREINO" else "PRÓXIMO EXERCÍCIO",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            if (activeTab == 2) {
                Button(
                    onClick = {
                        activeTab = 0
                        AudioSynth.playTickSound()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("return_to_exercise_from_analysis_bottom_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("VOLTAR AO EXERCÍCIO (SÉRIES)", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        if (showFinishConfirmation) {
            val completedSetsCount = activeExs.flatMap { it.sets }.count { it.completed }
            val completedExsCount = activeExs.count { ex -> ex.sets.any { s -> s.completed } }
            PlayerFinishConfirmationDialog(
                completedSetsCount = completedSetsCount,
                completedExsCount = completedExsCount,
                totalExercisesCount = activeExs.size,
                onAbandon = {
                    showFinishConfirmation = false
                    viewModel.cancelActiveWorkout()
                },
                onConfirmFinish = {
                    showFinishConfirmation = false
                    viewModel.finishActiveWorkout(isEarly = completedSetsCount > 0, autoCompleteIfEmpty = false)
                },
                onDismiss = { showFinishConfirmation = false }
            )
        }

        // Fast Set Warning floating alert
        AnimatedVisibility(
            visible = fastSetWarning != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (activePrCelebration != null) 96.dp else 16.dp)
                .padding(horizontal = 16.dp)
                .zIndex(98f)
        ) {
            fastSetWarning?.let { message ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2411)),
                    border = BorderStroke(1.5.dp, Color(0xFFFFB300)),
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(12.dp, RoundedCornerShape(14.dp))
                        .testTag("fast_set_warning_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0xFFFFB300).copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Alerta",
                                tint = Color(0xFFFFB300),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = message,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.fastSetWarningMessage.value = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // PR Celebration floating notification
        AnimatedVisibility(
            visible = activePrCelebration != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
                .padding(horizontal = 16.dp)
                .zIndex(99f)
        ) {
            activePrCelebration?.let { celebration ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B4B)),
                    border = BorderStroke(1.5.dp, Color(0xFFFFD700)),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    modifier = Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(Color(0xFFFFD700).copy(alpha = 0.15f), CircleShape)
                                .border(1.dp, Color(0xFFFFD700), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Recorde Pessoal",
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = celebration.exerciseName,
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = celebration.value.uppercase(Locale.getDefault()),
                                color = Color(0xFFFFD700),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = if (celebration.isWeightPR) "CARGA MÁXIMA" else "REPETIÇÕES MÁXIMAS",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
            }
        }

        PlayerRpePromptOverlay(
            activeRpePrompt = activeRpePrompt,
            onRecordRpe = { exIdx, sIdx, rpeValue ->
                viewModel.recordRpeForSet(exIdx, sIdx, rpeValue)
            }
        )

        if (showActiveExerciseNoteDialog) {
            PlayerActiveExerciseNoteDialog(
                exercise = currentEx,
                onSaveNote = { noteInput ->
                    val realIdx = activeExs.indexOfFirst { it.name.trim().equals(currentEx.name.trim(), ignoreCase = true) }
                        .takeIf { it != -1 } ?: currentIndex
                    viewModel.updateExerciseNotes(realIdx, noteInput)
                    showActiveExerciseNoteDialog = false
                },
                onDismiss = { showActiveExerciseNoteDialog = false }
            )
        }

        if (showGymSavePrompt) {
            val activeGym = activeGymProfile
            PlayerGymSavePromptDialog(
                activeGym = activeGym,
                onConfirmSave = {
                    viewModel.showGymSavePrompt.value = false
                    if (activeGym != null) {
                        val mergedExercises = (activeGym.availableExercisesIds + exercisesToSaveInGym).distinct()
                        val updatedGym = activeGym.copy(availableExercisesIds = mergedExercises)
                        viewModel.updateGymProfile(updatedGym)
                        viewModel.finalizeActiveWorkoutAndNavigateToCompleted()
                    } else {
                        viewModel.showGymRegistrationFromWorkout.value = true
                    }
                },
                onDismiss = {
                    viewModel.showGymSavePrompt.value = false
                    viewModel.finalizeActiveWorkoutAndNavigateToCompleted()
                }
            )
        }

        if (showPermissionRationaleFromWorkout) {
            PlayerLocationPermissionRationaleDialog(
                onGrant = {
                    showPermissionRationaleFromWorkout = false
                    locationPermissionLauncherFromWorkout.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                onDismiss = {
                    showPermissionRationaleFromWorkout = false
                    detectLocationAutoFromWorkout = false
                }
            )
        }

        if (showGymRegistrationFromWorkout) {
            PlayerGymRegistrationDialog(
                viewModel = viewModel,
                combinedExercises = combinedExercises,
                newGymName = newGymNameFromWorkout,
                onNewGymNameChange = { newGymNameFromWorkout = it },
                newGymLatStr = newGymLatStrFromWorkout,
                onNewGymLatStrChange = { newGymLatStrFromWorkout = it },
                newGymLngStr = newGymLngStrFromWorkout,
                onNewGymLngStrChange = { newGymLngStrFromWorkout = it },
                selectedWorkoutGymExercises = selectedWorkoutGymExercises,
                onSelectedWorkoutGymExercisesChange = { selectedWorkoutGymExercises = it },
                detectLocationAuto = detectLocationAutoFromWorkout,
                onDetectLocationAutoChange = { detectLocationAutoFromWorkout = it },
                onRequestLocationPermission = { onGranted, onDenied ->
                    onPermissionGrantedFromWorkoutCallback = onGranted
                    onPermissionDeniedFromWorkoutCallback = onDenied
                    showPermissionRationaleFromWorkout = true
                },
                onDismiss = {
                    viewModel.showGymRegistrationFromWorkout.value = false
                    viewModel.finalizeActiveWorkoutAndNavigateToCompleted()
                }
            )
        }
    }
}

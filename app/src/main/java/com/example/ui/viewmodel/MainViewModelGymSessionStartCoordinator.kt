package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import com.example.data.model.CustomExerciseEntity
import com.example.data.model.Exercise
import com.example.data.model.TelemetryEventType
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutSessionEntity
import com.example.data.model.WorkoutSessionStatus
import com.example.data.model.WorkoutSet
import com.example.data.model.WorkoutTimeUtils
import com.example.data.repository.ExerciseHistoryRepository
import com.example.data.repository.LoadProgressionSuggestion
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.data.repository.WorkoutSessionRecoveryCoordinator
import com.example.engine.DecisionCatalog
import com.example.engine.QuickWorkoutProvider
import com.example.engine.UserPreferences
import com.example.engine.WorkoutContext
import com.example.engine.WorkoutEngine
import com.example.services.WorkoutForegroundService
import com.example.services.WorkoutServiceState
import com.example.services.recommendation.engine001.TrainingEngine001
import com.example.services.telemetry.PerformanceMonitor
import com.example.services.telemetry.SessionPrepStepState
import com.example.services.telemetry.Telemetry
import com.example.utils.AudioSynth
import com.example.utils.CrashLog
import com.example.utils.GymAudioEngine
import com.example.utils.JsonUtils
import com.example.utils.MaxSoundManager
import com.example.utils.WeightCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max

internal fun MainViewModel.getSavedRestTimeForExerciseImpl(exerciseName: String, defaultSeconds: Int): Int {
    val prefs = getApplication<Application>().getSharedPreferences("exercise_preferences", Context.MODE_PRIVATE)
    val key = "rest_time_${exerciseName.trim().lowercase()}"
    return prefs.getInt(key, defaultSeconds)
}

internal fun MainViewModel.saveRestTimeForExerciseImpl(exerciseName: String, seconds: Int) {
    val prefs = getApplication<Application>().getSharedPreferences("exercise_preferences", Context.MODE_PRIVATE)
    val key = "rest_time_${exerciseName.trim().lowercase()}"
    prefs.edit().putInt(key, seconds).apply()
}

internal fun MainViewModel.syncSoundPrefsWithServiceImpl() {
    if (WorkoutForegroundService.isServiceRunning) {
        try {
            val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                action = WorkoutForegroundService.ACTION_UPDATE_SOUND_PREFS
                putExtra(WorkoutForegroundService.EXTRA_SOUND_OPTION, restSoundOption.value)
                putExtra(WorkoutForegroundService.EXTRA_SOUND_ENABLED, restSoundEnabled.value)
            }
            sendServiceCommandImpl(intent)
        } catch (_: Exception) {}
    }
}

internal fun MainViewModel.sendServiceCommandImpl(intent: Intent) {
    val canStartForeground = intent.action == WorkoutForegroundService.ACTION_START_WORKOUT ||
        intent.action == WorkoutForegroundService.ACTION_START_REST
    val previousWorkoutActive = WorkoutForegroundService.isWorkoutActive
    try {
        val isRunning = WorkoutForegroundService.isServiceRunning
        if (!canStartForeground && (!isRunning || !WorkoutForegroundService.isWorkoutActive)) {
            return
        }
        if (canStartForeground) {
            WorkoutForegroundService.isWorkoutActive = true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && canStartForeground && !isRunning) {
            getApplication<Application>().startForegroundService(intent)
        } else {
            getApplication<Application>().startService(intent)
        }
    } catch (e: Exception) {
        if (canStartForeground) {
            WorkoutForegroundService.isWorkoutActive = previousWorkoutActive
        }
        CrashLog.record(e, "MainViewModel.sendServiceCommand")
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to send command to foreground service: ${intent.action}", e)
    }
}

internal fun MainViewModel.triggerRestTimerImpl(seconds: Int) {
    WorkoutServiceState.startRestClock(seconds)

    val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
        action = WorkoutForegroundService.ACTION_START_REST
        putExtra(WorkoutForegroundService.EXTRA_REST_DURATION, seconds)
    }
    sendServiceCommandImpl(intent)
}

internal fun MainViewModel.modifyRestTimerImpl(secondsDelta: Int) {
    if (isRestTimerActive.value) {
        WorkoutServiceState.modifyRestClock(secondsDelta)
        val newRemaining = restTimeRemaining.value
        if (newRemaining <= 0) {
            WorkoutServiceState.resetTimers()
            val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                action = WorkoutForegroundService.ACTION_SKIP_REST
            }
            sendServiceCommandImpl(intent)
        } else {
            val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                action = WorkoutForegroundService.ACTION_MODIFY_REST
                putExtra(WorkoutForegroundService.EXTRA_REST_DURATION, secondsDelta)
            }
            sendServiceCommandImpl(intent)
        }
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.skipRestTimerImpl() {
    WorkoutServiceState.resetTimers()
    GymAudioEngine.stopAllAndRelease(getApplication<Application>())
    val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
        action = WorkoutForegroundService.ACTION_SKIP_REST
    }
    sendServiceCommandImpl(intent)
    AudioSynth.playTickSound()
}

internal fun MainViewModel.syncTimersFromPhysicalClockOnResumeImpl() {
    val restJustCompleted = WorkoutServiceState.recalculateNowFromPhysicalClock()
    if (restJustCompleted) {
        GymAudioEngine.playRestFinishedAlert(
            context = getApplication<Application>(),
            soundOptionOverride = restSoundOption.value,
            soundEnabledOverride = restSoundEnabled.value
        )
    }
}

internal fun MainViewModel.startTickerImpl() {
    tickerJob?.cancel()
    if (!WorkoutServiceState.isWorkoutClockRunning) {
        WorkoutServiceState.startOrSyncWorkoutClock(workoutDurationSeconds.value)
    }
    tickerJob = viewModelScope.launch {
        while (true) {
            delay(250L)
            if (!WorkoutForegroundService.isServiceRunning) {
                val nowElapsed = SystemClock.elapsedRealtime()
                workoutDurationSeconds.value = WorkoutServiceState.computeWorkoutDurationSeconds(nowElapsed)

                if (isRestTimerActive.value) {
                    val remaining = WorkoutServiceState.computeRemainingRestSeconds(nowElapsed)
                    restTimeRemaining.value = remaining
                    if (remaining in 1..3 && WorkoutServiceState.lastCountdownBeepSec != remaining) {
                        WorkoutServiceState.lastCountdownBeepSec = remaining
                        GymAudioEngine.playRestCountdownBeep(
                            context = getApplication<Application>(),
                            secondRemaining = remaining,
                            soundEnabledOverride = restSoundEnabled.value
                        )
                    }
                    if (remaining <= 0) {
                        GymAudioEngine.playRestFinishedAlert(
                            context = getApplication<Application>(),
                            soundOptionOverride = restSoundOption.value,
                            soundEnabledOverride = restSoundEnabled.value
                        )
                        WorkoutServiceState.resetTimers()
                    }
                }

                if (isTempoTimerActive.value) {
                    val remTempo = if (WorkoutServiceState.tempoEndElapsedRealtime > 0L) {
                        max(0, ((WorkoutServiceState.tempoEndElapsedRealtime - nowElapsed + 999L) / 1000L).toInt())
                    } else {
                        (tempoTimeRemaining.value - 1).coerceAtLeast(0)
                    }
                    tempoTimeRemaining.value = remTempo
                    if (remTempo <= 0) {
                        GymAudioEngine.playRestFinishedAlert(
                            context = getApplication<Application>(),
                            soundOptionOverride = restSoundOption.value,
                            soundEnabledOverride = restSoundEnabled.value
                        )
                        tempoTimeRemaining.value = 0
                        isTempoTimerActive.value = false
                        WorkoutServiceState.tempoEndElapsedRealtime = 0L
                    }
                }
            }
        }
    }
}

internal fun MainViewModel.addExerciseToActiveWorkoutImpl(exercise: Exercise) {
    val isTempo = exercise.category.equals("Cardio", ignoreCase = true) ||
        exercise.name.contains("Prancha", ignoreCase = true) ||
        exercise.name.contains("Corrida", ignoreCase = true) ||
        exercise.name.contains("Bicicleta", ignoreCase = true)

    val executionTypeStr = if (isTempo) "TEMPO" else "REPS"
    val defaultReps = if (isTempo) 30 else 10

    val progressionDetails = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
        history = history.value,
        exerciseNameOrId = exercise.id.ifEmpty { exercise.name },
        equipment = exercise.equipment,
        gymProfile = activeGymProfile.value,
        progressionType = "Linear",
        targetReps = defaultReps,
        userProfile = userProfile.value
    )
    val suggestedWeight = progressionDetails.suggestedWeightKg
    if (!isTempo && progressionDetails.progressionApplied && progressionDetails.deltaKg > 0f) {
        val key = exercise.name.trim().lowercase()
        if (key.isNotEmpty()) {
            exerciseProgressionSuggestions.value = exerciseProgressionSuggestions.value + (key to progressionDetails)
        }
    }

    val exerciseIdInWorkout = "ex_${UUID.randomUUID()}"
    val setsList = (1..3).map { index ->
        WorkoutSet(
            id = "set_${exerciseIdInWorkout}_$index",
            index = index,
            reps = defaultReps,
            weight = suggestedWeight,
            baseWeight = suggestedWeight,
            completed = false
        )
    }

    val newWorkoutExercise = WorkoutExercise(
        id = exerciseIdInWorkout,
        exerciseId = exercise.id,
        name = exercise.name,
        category = exercise.category,
        sets = setsList,
        restTimeSeconds = sessionDefaultRestSeconds.value,
        progressionType = "Linear",
        executionType = executionTypeStr
    )

    val currentList = activeExercises.value.toMutableList()
    currentList.add(newWorkoutExercise)
    activeExercises.value = currentList

    persistActiveSessionToRoom()
    saveActiveSession()
}

internal fun MainViewModel.startWorkoutSessionImpl(workout: Workout, forceStart: Boolean) {
    if (isStartingWorkoutSession && !forceStart) return

    val hasInMemoryActive = activeWorkout.value != null &&
        (workoutFlowState.value == WorkoutFlowState.Running || isPreSessionActive.value)
    if (hasInMemoryActive && !forceStart) {
        if (activeWorkout.value?.id == workout.id) {
            activeScreen.value = AppScreen.PLAYER
            return
        } else {
            showActiveSessionPrompt.value = true
            workoutErrorMessage.value = "Você já possui um treino em andamento (${activeWorkout.value?.name}). Retome ou descarte a sessão ativa antes de iniciar outro treino."
            return
        }
    }

    isStartingWorkoutSession = true

    val gymContextName = activeGymProfile.value?.name ?: "Sem Contexto"
    val prepTrace = PerformanceMonitor.startSessionPrepTrace(
        workoutId = workout.id,
        workoutName = workout.name,
        gymContext = gymContextName
    )

    sessionPrepStatus.value = SessionPrepStepState(
        isPreparing = true,
        currentStepText = "Preparando seu treino...",
        completedSteps = emptyList()
    )

    viewModelScope.launch(Dispatchers.Default) {
        try {
            if (!isSessionRecoveryCompleted.get()) {
                val resolved = checkActiveSessionsInternalImpl()
                if (!resolved || !isSessionRecoveryCompleted.get()) {
                    withContext(Dispatchers.Main.immediate) {
                        workoutErrorMessage.value = "Não foi possível verificar sessões pendentes no momento. Tente novamente antes de iniciar um novo treino."
                        sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                    }
                    prepTrace.finishTrace(isSuccess = false, errorMessage = "Recuperação de sessões pendente ou falhou")
                    return@launch
                }
                if (showActiveSessionPrompt.value || activeSessionsList.value.isNotEmpty()) {
                    withContext(Dispatchers.Main.immediate) {
                        workoutErrorMessage.value = "Você possui um treino em andamento. Retome ou descarte a sessão antes de iniciar um novo treino."
                        sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                    }
                    prepTrace.finishTrace(isSuccess = false, errorMessage = "Sessão pendente encontrada durante retentativa de recuperação")
                    return@launch
                }
            }

            val activeSessions = repository.getAllActiveWorkoutSessions()
            if (activeSessions.isNotEmpty()) {
                val validSessions = activeSessions.filter {
                    WorkoutSessionRecoveryCoordinator.parseAndSanitizeExercises(it.exercisesJson) != null
                }
                val chosen = if (validSessions.isNotEmpty()) {
                    WorkoutSessionRecoveryCoordinator.pickMostRecentActiveSession(validSessions)
                } else {
                    null
                }
                val toArchive = if (chosen != null) {
                    activeSessions.filter { it.id != chosen.id }
                } else {
                    activeSessions
                }

                var archivedCount = 0
                val archivedNamesList = mutableListOf<String>()
                if (toArchive.isNotEmpty()) {
                    val archiveTimestamp = System.currentTimeMillis()
                    val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
                    android.util.Log.w(
                        "MAX_PERFORMANCE_DEBUG",
                        "Reconciliando sessões em startWorkoutSession: mantendo ${chosen?.id ?: "nenhuma"} e arquivando ${toArchive.size} antigas/corrompidas."
                    )
                    for (oldSession in toArchive) {
                        val dur = WorkoutTimeUtils.calculateSafeDurationSeconds(
                            startTimeMonotonic = oldSession.startTimeMonotonic,
                            fallbackStartMillis = oldSession.startTime,
                            monotonicStartTimeNanos = oldSession.monotonicStartTimeNanos,
                            persistedDurationSeconds = oldSession.durationSeconds,
                            currentBootCount = currentBootCount
                        )
                        val updated = repository.updateWorkoutSessionStatusVersioned(
                            sessionId = oldSession.id,
                            status = WorkoutSessionStatus.NAO_REALIZADO.rawValue,
                            newVersion = oldSession.version + 1,
                            completedAt = archiveTimestamp,
                            durationSeconds = dur
                        )
                        if (updated) {
                            archivedCount++
                            archivedNamesList.add(oldSession.workoutName)
                        }
                    }
                }

                if (chosen != null) {
                    val notifyMsg = if (archivedCount > 0) {
                        val archivedNames = archivedNamesList.joinToString(", ")
                        if (archivedCount == 1) {
                            "Uma sessão anterior incompleta ($archivedNames) foi arquivada automaticamente."
                        } else {
                            "$archivedCount sessões anteriores incompletas foram arquivadas automaticamente."
                        }
                    } else {
                        null
                    }
                    withContext(Dispatchers.Main.immediate) {
                        activeSessionsList.value = listOf(chosen)
                        currentSessionId.value = chosen.id
                        isMultipleActiveSessionsConflict.value = false
                        showActiveSessionPrompt.value = true
                        if (notifyMsg != null) {
                            sessionArchivedNotification.value = notifyMsg
                        }
                        workoutErrorMessage.value = "Você possui um treino em andamento. Retome ou descarte a sessão antes de iniciar um novo treino."
                        sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                    }
                    prepTrace.finishTrace(isSuccess = false, errorMessage = "Sessão ativa existente bloqueou novo treino")
                    return@launch
                }
            }

            if (!forceStart) {
                val warningEval = TrainingEngine001.evaluateSessionRecoveryWarning(workout, history.value)
                if (warningEval != null) {
                    withContext(Dispatchers.Main.immediate) {
                        workoutWarningState.value = WorkoutWarningData(
                            workout = workout,
                            muscleName = warningEval.muscleOrWorkoutName,
                            lastTrainedDateStr = warningEval.lastTrainedDateStr,
                            daysAgo = warningEval.daysAgo,
                            isFullBodyWarning = warningEval.isFullBodyWarning,
                            lastWorkoutName = warningEval.lastWorkoutName,
                            targetWorkoutName = warningEval.targetWorkoutName,
                            customMessage = warningEval.formattedMessage
                        )
                        sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                        isStartingWorkoutSession = false
                    }
                    return@launch
                }
            }

            withContext(Dispatchers.Main.immediate) {
                workoutWarningState.value = null
            }

            sessionPrepStatus.value = SessionPrepStepState(
                isPreparing = true,
                currentStepText = "avaliando recuperação...",
                completedSteps = listOf("Preparando seu treino")
            )

            android.util.Log.d("MAX_PERFORMANCE_DEBUG", "Iniciando sessão: ${workout.id} - ${workout.name}")

            val list = prepTrace.measureStep({ prepTrace.jsonParsingNanos = it }) {
                val rawExercises = JsonUtils.parseWorkoutExercises(workout.exercisesJson)
                WorkoutProtocolsRepository.ensureCalfAndTrapsInExercises(
                    workoutName = workout.name,
                    exercises = rawExercises
                )
            }

            if (list.isEmpty()) {
                withContext(Dispatchers.Main.immediate) {
                    workoutErrorMessage.value = "Este treino está corrompido ou não possui exercícios definidos."
                    sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                }
                prepTrace.finishTrace(isSuccess = false, errorMessage = "Treino corrompido ou vazio")
                return@launch
            }

            val isRestoredSession = activeExercises.value.isNotEmpty() &&
                sharedPrefs.getBoolean("has_active_session", false) &&
                activeWorkout.value?.id == workout.id

            prepTrace.isCacheHit = isRestoredSession

            if (isRestoredSession) {
                withContext(Dispatchers.Main.immediate) {
                    activeScreen.value = AppScreen.PLAYER
                    sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                    if (workoutFlowState.value == WorkoutFlowState.Running && !isPreSessionActive.value) {
                        startTickerImpl()
                    }
                }
                prepTrace.finishTrace(isSuccess = true)
                return@launch
            }

            sessionPrepStatus.value = SessionPrepStepState(
                isPreparing = true,
                currentStepText = "ajustando cargas...",
                completedSteps = listOf("Preparando seu treino", "✓ avaliando recuperação")
            )

            val computedProgressionSuggestions = mutableMapOf<String, LoadProgressionSuggestion>()

            val resolvedWorkout = if (isRestoredSession) {
                activeWorkout.value ?: workout
            } else {
                val defaultRest = sessionDefaultRestSeconds.value
                val gymConfigsMap = _gymConfigs.value
                val histValue = history.value
                val activeGym = activeGymProfile.value

                val originalExercises = prepTrace.measureStep({ prepTrace.hydrationNanos = it }) {
                    list.map { ex ->
                        val savedRest = getSavedRestTimeForExerciseImpl(
                            ex.name,
                            if (ex.restTimeSeconds > 0) ex.restTimeSeconds else defaultRest
                        )
                        val gymConfig = gymConfigsMap[ex.name]
                        val targetRepsForEx = ex.sets.firstOrNull()?.reps?.takeIf { it > 0 } ?: 10

                        var historicalWeight = 0f
                        var progressionDetails: LoadProgressionSuggestion? = null
                        try {
                            progressionDetails = ExerciseHistoryRepository
                                .getSuggestedLoadDetailsForExercise(
                                    history = histValue,
                                    exerciseNameOrId = ex.name.ifEmpty { ex.exerciseId },
                                    equipment = ex.equipment,
                                    gymProfile = activeGym,
                                    progressionType = ex.progressionType,
                                    targetReps = targetRepsForEx,
                                    isLowerBodyCompound = ex.exerciseType.lowercase().contains("composto") &&
                                        (ex.category.lowercase().contains("perna") || ex.category.lowercase().contains("glúteo")),
                                    userProfile = userProfile.value
                                )
                            historicalWeight = progressionDetails.suggestedWeightKg
                        } catch (e: Exception) {
                            Telemetry.log(
                                TelemetryEventType.ERROR,
                                mapOf("error" to (e.message ?: "Failed loading last weight for ${ex.name}"))
                            )
                        }

                        val isTempoExercise = ex.executionType.equals("TEMPO", ignoreCase = true)
                        if (!isTempoExercise && gymConfig?.defaultLoad == null &&
                            progressionDetails != null && progressionDetails.progressionApplied && progressionDetails.deltaKg > 0f
                        ) {
                            val badgeKey = ex.name.trim().lowercase()
                            if (badgeKey.isNotEmpty()) {
                                computedProgressionSuggestions[badgeKey] = progressionDetails
                            }
                        }
                        val freshSets = ex.sets.mapIndexed { idx, s ->
                            val exerciseDefault = WeightCalculator.defaultStartingWeightForExercise(
                                ex.name,
                                ex.equipment,
                                userProfile.value
                            )
                            val defaultWeight = when {
                                isTempoExercise -> s.weight
                                historicalWeight > 0f -> historicalWeight
                                exerciseDefault > 0f -> exerciseDefault
                                else -> 0f
                            }
                            val rawFinal = gymConfig?.defaultLoad ?: defaultWeight
                            val finalWeight = if (isTempoExercise || (historicalWeight > 0f && gymConfig?.defaultLoad == null)) {
                                rawFinal
                            } else {
                                WeightCalculator.roundToAvailableWeight(rawFinal, ex.equipment, activeGym)
                            }
                            s.copy(
                                id = "set_session_${UUID.randomUUID()}_${idx + 1}",
                                index = if (s.index <= 0) idx + 1 else s.index,
                                completed = false,
                                weight = finalWeight,
                                baseWeight = finalWeight
                            )
                        }

                        ex.copy(sets = freshSets, restTimeSeconds = savedRest)
                    }
                }

                val baseWorkoutWithHistoricalLoads = workout.copy(
                    exercisesJson = JsonUtils.serializeWorkoutExercises(originalExercises)
                )

                var currentTonnage = 0f
                originalExercises.forEach { ex ->
                    ex.sets.forEach { s ->
                        currentTonnage += WeightCalculator.calculateSetVolumeKg(
                            getApplication<Application>(),
                            ex.name,
                            ex.equipment,
                            s.weight,
                            s.reps
                        )
                    }
                }

                val musclesInWorkout = originalExercises.map { it.category }.distinct()
                val relevantRecoveries = recoveryList.value.filter { it.name in musclesInWorkout }
                val avgRecoveryPercent = if (relevantRecoveries.isNotEmpty()) {
                    relevantRecoveries.map { it.recoveryPercent }.average().toFloat()
                } else {
                    1.0f
                }
                val recoveryProfile = avgRecoveryPercent.toDouble() * 10.0
                val fatigueLevel = (1.0f - avgRecoveryPercent.coerceIn(0.0f, 1.0f)) * 10.0
                val recuperacaoAlta = (recoveryProfile >= 8.5)

                val last14DaysMs = 14L * 24L * 60L * 60L * 1000L
                val now = System.currentTimeMillis()
                val workoutsInLast14Days = histValue.count { now - it.date <= last14DaysMs }
                val targetWorkouts14Days = userProfile.value.metaSemanal * 2
                val adherenceRate = if (targetWorkouts14Days > 0) {
                    workoutsInLast14Days.toDouble() / targetWorkouts14Days.toDouble()
                } else {
                    1.0
                }

                val last4WeeksTonnages = histValue.filter { it.workoutId == workout.id }.take(4).map { it.totalWeight }.ifEmpty { listOf(currentTonnage) }
                val lastSessionForWorkout = histValue.firstOrNull { it.workoutId == workout.id }
                val repsAlvoBatidas = lastSessionForWorkout?.let { last ->
                    val lastExs = try { JsonUtils.parseWorkoutExercises(last.exercisesJson) } catch (_: Exception) { emptyList() }
                    if (lastExs.isEmpty()) true
                    else lastExs.all { ex -> ex.sets.all { s -> s.completed } }
                } ?: true

                val returnSessionsRemaining = sharedPrefs.getInt("return_sessions_remaining_${workout.id}", 0)
                val consecutiveFloorWeeks = sharedPrefs.getInt("consecutive_floor_weeks_${workout.id}", 0)

                val currentWorkoutContext = WorkoutContext(
                    durationMinutes = 60,
                    objective = "Hipertrofia",
                    gymProfile = activeGym,
                    technique = "Linear",
                    userPreferences = UserPreferences(
                        level = userProfile.value.nivelExperiencia,
                        preferredFocus = "Hipertrofia"
                    ),
                    experience = userProfile.value.nivelExperiencia,
                    availableTime = 60,
                    fatigueLevel = fatigueLevel,
                    recoveryProfile = recoveryProfile,
                    lastWorkoutDate = histValue.firstOrNull()?.date,
                    treinosTotaisHistorico = histValue.size,
                    metaSemanal = userProfile.value.metaSemanal,
                    adherenceRate = adherenceRate,
                    recuperacaoAlta = recuperacaoAlta,
                    repsAlvoBatidas = repsAlvoBatidas,
                    tonelagemAtual = currentTonnage,
                    last4WeeksTonnages = last4WeeksTonnages,
                    consecutiveFloorWeeks = consecutiveFloorWeeks,
                    returnSessionsRemaining = returnSessionsRemaining
                )

                sessionPrepStatus.value = SessionPrepStepState(
                    isPreparing = true,
                    currentStepText = "organizando sequência...",
                    completedSteps = listOf("Preparando seu treino", "✓ avaliando recuperação", "✓ ajustando cargas")
                )

                val resolved = prepTrace.measureStep({ prepTrace.decisionEngineNanos = it }) {
                    DecisionCatalog.resolveWorkout(currentWorkoutContext, baseWorkoutWithHistoricalLoads)
                }

                prepTrace.workoutBuilderNanos = prepTrace.decisionEngineNanos

                sharedPrefs.edit()
                    .putInt("return_sessions_remaining_${workout.id}", currentWorkoutContext.returnSessionsRemaining)
                    .putInt("consecutive_floor_weeks_${workout.id}", currentWorkoutContext.consecutiveFloorWeeks)
                    .apply()

                resolved
            }

            val freshList = if (isRestoredSession) {
                activeExercises.value
            } else {
                try {
                    JsonUtils.parseWorkoutExercises(resolvedWorkout.exercisesJson).map { ex ->
                        ex.copy(sets = ex.sets.map { s -> s.copy(completed = false, rpe = "") })
                    }
                } catch (_: Exception) {
                    emptyList()
                }
            }

            if (freshList.isEmpty()) {
                withContext(Dispatchers.Main.immediate) {
                    workoutErrorMessage.value = "O treino não possui nenhum exercício válido ou compatível disponível."
                    sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                }
                prepTrace.finishTrace(isSuccess = false, errorMessage = "Exercícios válidos vazios")
                return@launch
            }

            prepTrace.exerciseCount = freshList.size

            sessionPrepStatus.value = SessionPrepStepState(
                isPreparing = true,
                currentStepText = "pronto",
                completedSteps = listOf("Preparando seu treino", "✓ avaliando recuperação", "✓ ajustando cargas", "✓ organizando sequência")
            )

            prepTrace.measureStep({ prepTrace.navigationNanos = it }) {
                withContext(Dispatchers.Main.immediate) {
                    activeWorkout.value = resolvedWorkout
                    activeExercises.value = freshList
                    if (!isRestoredSession) {
                        exerciseProgressionSuggestions.value = computedProgressionSuggestions.toMap()
                    }
                    currentExerciseIndex.value = 0
                    workoutDurationSeconds.value = 0L
                    isRestTimerActive.value = false
                    isPreSessionActive.value = true
                    workoutErrorMessage.value = null
                    fastSetWarningMessage.value = null
                    lastSetCompletionTimes.clear()
                    workoutFlowState.value = WorkoutFlowState.Idle
                    activeScreen.value = AppScreen.PLAYER
                    sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
                    AudioSynth.playTickSound()
                }
            }

            prepTrace.finishTrace(isSuccess = true)

            Telemetry.log(
                TelemetryEventType.WORKOUT_STARTED,
                mapOf("workout_id" to workout.id, "workout_name" to workout.name)
            )
        } catch (e: Exception) {
            android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Crash evitado ao iniciar treino", e)
            withContext(Dispatchers.Main.immediate) {
                workoutErrorMessage.value = "Não foi possível iniciar o treino: ${e.localizedMessage ?: "Erro desconhecido"}"
                sessionPrepStatus.value = SessionPrepStepState(isPreparing = false)
            }
            prepTrace.finishTrace(isSuccess = false, errorMessage = e.message)
        } finally {
            isStartingWorkoutSession = false
        }
    }
}

internal fun MainViewModel.replaceExerciseInActiveWorkoutImpl(index: Int, newExercise: Exercise) {
    val currentExs = activeExercises.value.toMutableList()
    if (index in currentExs.indices) {
        val oldEx = currentExs[index]
        val newEquip = newExercise.equipment.ifBlank { oldEx.equipment }
        val targetRepsForEx = oldEx.sets.firstOrNull()?.reps?.takeIf { it > 0 } ?: 10
        val progressionDetails = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = history.value,
            exerciseNameOrId = newExercise.name.ifEmpty { newExercise.id },
            equipment = newEquip,
            gymProfile = activeGymProfile.value,
            progressionType = oldEx.progressionType,
            targetReps = targetRepsForEx,
            userProfile = userProfile.value
        )
        val resolvedHistoricalWeight = progressionDetails.suggestedWeightKg
        val fallbackWeight = WeightCalculator.defaultStartingWeightForExercise(
            newExercise.name,
            newEquip,
            userProfile.value
        )
        val targetWeight = if (resolvedHistoricalWeight > 0f) resolvedHistoricalWeight else fallbackWeight
        val updatedMap = exerciseProgressionSuggestions.value.toMutableMap()
        updatedMap.remove(oldEx.name.trim().lowercase())
        if (progressionDetails.progressionApplied && progressionDetails.deltaKg > 0f) {
            val newKey = newExercise.name.trim().lowercase()
            if (newKey.isNotEmpty()) {
                updatedMap[newKey] = progressionDetails
            }
        }
        exerciseProgressionSuggestions.value = updatedMap
        val updatedSets = oldEx.sets.map { s ->
            s.copy(
                weight = targetWeight,
                baseWeight = targetWeight,
                completed = false
            )
        }
        currentExs[index] = oldEx.copy(
            exerciseId = newExercise.id,
            name = newExercise.name,
            category = newExercise.category,
            equipment = newEquip,
            sets = updatedSets
        )
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
        saveActiveSession()
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.selectExerciseAlternativeImpl(index: Int, selectedOptionName: String) {
    val cleanSelection = selectedOptionName.trim()
    if (cleanSelection.isEmpty()) return

    val currentExs = activeExercises.value.toMutableList()
    if (index !in currentExs.indices) return

    val oldEx = currentExs[index]
    if (oldEx.name.trim().equals(cleanSelection, ignoreCase = true)) return

    val completedSets = oldEx.sets.filter { it.completed }
    val uncompletedSets = oldEx.sets.filter { !it.completed }
    if (completedSets.isNotEmpty() && uncompletedSets.isEmpty()) return

    val allSlotOptions = WorkoutProtocolsRepository.getSelectableOptions(oldEx)
    val remainingAlternatives = allSlotOptions.filterNot {
        it.equals(cleanSelection, ignoreCase = true)
    }
    val newAlternatives = if (remainingAlternatives.isEmpty()) {
        null
    } else {
        "ou " + remainingAlternatives.joinToString(", ")
    }

    val catalogMatch = WorkoutProtocolsRepository.resolveCatalogExercise(cleanSelection)
    val newEquip = catalogMatch?.equipment?.takeIf { it.isNotBlank() }
        ?: WeightCalculator.inferEquipment(cleanSelection, oldEx.equipment)
    val newExerciseId = catalogMatch?.id
        ?: "alt_${cleanSelection.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}"
    val isTempoOption = catalogMatch?.movementPattern.equals("ISOMETRICO", ignoreCase = true) ||
        cleanSelection.contains("prancha", ignoreCase = true) ||
        cleanSelection.contains("isomét", ignoreCase = true) ||
        cleanSelection.contains("isomet", ignoreCase = true)
    val newExecutionType = if (isTempoOption) "TEMPO" else "REPS"

    val targetRepsForEx = uncompletedSets.firstOrNull { it.reps > 0 }?.reps
        ?: oldEx.sets.firstOrNull { it.reps > 0 }?.reps
        ?: oldEx.maxReps?.takeIf { it > 0 }
        ?: 10
    val tempoFallbackDuration = oldEx.targetDurationSeconds?.takeIf { it > 0 }
        ?: catalogMatch?.averageExecutionTime?.takeIf { it > 0 }
        ?: 45

    val progressionDetails = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
        history = history.value,
        exerciseNameOrId = cleanSelection,
        equipment = newEquip,
        gymProfile = activeGymProfile.value,
        progressionType = oldEx.progressionType,
        targetReps = targetRepsForEx,
        userProfile = userProfile.value
    )

    val gymConfig = _gymConfigs.value[cleanSelection]
    val fallbackWeight = WeightCalculator.defaultStartingWeightForExercise(
        cleanSelection,
        newEquip,
        userProfile.value
    )
    val historicalOrDefault = if (progressionDetails.suggestedWeightKg > 0f) {
        progressionDetails.suggestedWeightKg
    } else {
        fallbackWeight
    }
    val targetWeight = when {
        newExecutionType == "TEMPO" -> 0f
        gymConfig?.defaultLoad != null -> gymConfig.defaultLoad
        progressionDetails.suggestedWeightKg > 0f -> historicalOrDefault
        else -> WeightCalculator.roundToAvailableWeight(historicalOrDefault, newEquip, activeGymProfile.value)
    }

    val updatedMap = exerciseProgressionSuggestions.value.toMutableMap()
    updatedMap.remove(oldEx.name.trim().lowercase())
    if (newExecutionType != "TEMPO" &&
        gymConfig?.defaultLoad == null &&
        progressionDetails.progressionApplied &&
        progressionDetails.deltaKg > 0f
    ) {
        val newKey = cleanSelection.lowercase()
        if (newKey.isNotEmpty()) {
            updatedMap[newKey] = progressionDetails
        }
    }
    exerciseProgressionSuggestions.value = updatedMap

    val updatedNotes = WorkoutProtocolsRepository.buildExerciseNotes(
        tip = oldEx.tip,
        alternatives = newAlternatives
    )

    val executionTypeChanged = !oldEx.executionType.equals(newExecutionType, ignoreCase = true)
    val newExBaseSets = uncompletedSets.mapIndexed { sIdx, s ->
        val resolvedReps = if (newExecutionType == "TEMPO") {
            0
        } else {
            if (s.reps > 0) s.reps else targetRepsForEx
        }
        val resolvedDuration = if (newExecutionType == "TEMPO") {
            s.durationSeconds?.takeIf { it > 0 } ?: tempoFallbackDuration
        } else {
            null
        }
        val resolvedTargetRepRange = if (executionTypeChanged) {
            if (newExecutionType == "TEMPO") "${tempoFallbackDuration}s" else "$targetRepsForEx"
        } else {
            s.targetRepRange
        }
        s.copy(
            id = "set_alt_${UUID.randomUUID()}_${sIdx + 1}",
            index = sIdx + 1,
            weight = targetWeight,
            baseWeight = targetWeight,
            reps = resolvedReps,
            durationSeconds = resolvedDuration,
            targetRepRange = resolvedTargetRepRange,
            completed = false,
            rpe = ""
        )
    }

    val savedRest = getSavedRestTimeForExerciseImpl(cleanSelection, oldEx.restTimeSeconds)

    val newExercise = oldEx.copy(
        id = if (completedSets.isNotEmpty()) "${oldEx.id}_alt_${UUID.randomUUID().toString().take(6)}" else oldEx.id,
        exerciseId = newExerciseId,
        name = cleanSelection,
        equipment = newEquip,
        exerciseType = catalogMatch?.exerciseType?.takeIf { it.isNotBlank() } ?: oldEx.exerciseType,
        executionType = newExecutionType,
        repRange = if (executionTypeChanged) {
            if (newExecutionType == "TEMPO") "${tempoFallbackDuration}s" else "$targetRepsForEx"
        } else {
            oldEx.repRange
        },
        minReps = if (newExecutionType == "TEMPO") null else if (executionTypeChanged) targetRepsForEx else oldEx.minReps,
        maxReps = if (newExecutionType == "TEMPO") null else if (executionTypeChanged) targetRepsForEx else oldEx.maxReps,
        targetDurationSeconds = if (newExecutionType == "TEMPO") tempoFallbackDuration else null,
        illustrationId = catalogMatch?.illustrationId,
        alternatives = newAlternatives,
        notes = updatedNotes,
        restTimeSeconds = savedRest,
        sets = newExBaseSets
    )

    if (completedSets.isNotEmpty()) {
        val finalizedOld = oldEx.copy(
            sets = completedSets.mapIndexed { idx, s -> s.copy(index = idx + 1) },
            alternatives = null,
            notes = oldEx.tip?.trim().orEmpty()
        )
        currentExs[index] = finalizedOld
        currentExs.add(index + 1, newExercise)
        activeExercises.value = currentExs
        if (currentExerciseIndex.value == index) {
            currentExerciseIndex.value = index + 1
        }
    } else {
        currentExs[index] = newExercise
        activeExercises.value = currentExs
    }

    activeWorkout.value?.let { currentWorkout ->
        activeWorkout.value = currentWorkout.copy(
            exercisesJson = JsonUtils.serializeWorkoutExercises(activeExercises.value)
        )
    }
    persistActiveSessionToRoom()
    saveActiveSession()
    try {
        AudioSynth.playTickSound()
    } catch (_: Exception) {}
}

internal fun MainViewModel.swapExerciseOrderInActiveWorkoutImpl(fromIndex: Int, toIndex: Int) {
    val currentExs = activeExercises.value.toMutableList()
    if (fromIndex in currentExs.indices && toIndex in currentExs.indices && fromIndex != toIndex) {
        val temp = currentExs[fromIndex]
        currentExs[fromIndex] = currentExs[toIndex]
        currentExs[toIndex] = temp
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
        saveActiveSession()
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.createAndReplaceCustomExerciseInActiveWorkoutImpl(
    index: Int,
    name: String,
    equipmentCategory: String,
    useLbs: Boolean
) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return

    val appContext = getApplication<Application>()
    val defaultStepKg = WeightCalculator.defaultStepForCategory(equipmentCategory, 20f)
    WeightCalculator.saveExerciseEquipmentConfig(
        context = appContext,
        exerciseName = cleanName,
        category = equipmentCategory,
        stepKg = defaultStepKg,
        isCustomStep = true,
        useLbs = useLbs,
        stepLbs = 10f
    )

    val currentExs = activeExercises.value.toMutableList()
    val oldEx = currentExs.getOrNull(index)
    val targetMuscleCategory = oldEx?.category?.ifBlank { "Geral" } ?: "Geral"
    val newCustomId = "custom_${UUID.randomUUID()}"
    val unitLabel = if (useLbs) "Placas em Libras (LBS)" else "Quilos (KG)"

    viewModelScope.launch {
        val entity = CustomExerciseEntity(
            id = newCustomId,
            name = cleanName,
            category = targetMuscleCategory,
            description = "Equipamento: $equipmentCategory • Unidade nativa: $unitLabel",
            difficulty = "Intermediário"
        )
        repository.addCustomExercise(entity)
    }

    if (oldEx != null) {
        val isBodyweight = equipmentCategory.contains("Peso Corporal", ignoreCase = true)
        val adaptedSets = oldEx.sets.map { s ->
            val initialWeight = when {
                isBodyweight -> 0f
                useLbs && s.weight <= 0f -> (50f * WeightCalculator.LBS_TO_KG)
                else -> s.weight
            }
            s.copy(weight = initialWeight)
        }
        currentExs[index] = oldEx.copy(
            exerciseId = newCustomId,
            name = cleanName,
            category = targetMuscleCategory,
            equipment = equipmentCategory,
            sets = adaptedSets
        )
        activeExercises.value = currentExs
        saveActiveSession()
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.resumeActiveWorkoutFromListImpl(targetExerciseIndex: Int? = null): Boolean {
    syncTimersFromPhysicalClockOnResumeImpl()
    val resumed = MainViewModel.resumeActiveWorkoutFromListState(
        flowState = workoutFlowState.value,
        workoutDurationSeconds = workoutDurationSeconds.value,
        isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
        isRestTimerActive = isRestTimerActive.value,
        restTimeRemaining = restTimeRemaining.value,
        exercises = activeExercises.value,
        isPreSessionActiveFlow = isPreSessionActive,
        currentExerciseIndexFlow = currentExerciseIndex,
        targetExerciseIndex = targetExerciseIndex
    )
    if (resumed) {
        if (!WorkoutServiceState.isWorkoutClockRunning) {
            WorkoutServiceState.startOrSyncWorkoutClock(workoutDurationSeconds.value)
        }
        if (tickerJob?.isActive != true) {
            startTickerImpl()
        }
        val workout = activeWorkout.value
        if (workout != null && !WorkoutForegroundService.isServiceRunning) {
            val previousWorkoutActive = WorkoutForegroundService.isWorkoutActive
            try {
                WorkoutForegroundService.isWorkoutActive = true
                val serviceIntent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                    action = WorkoutForegroundService.ACTION_START_WORKOUT
                    putExtra(WorkoutForegroundService.EXTRA_WORKOUT_NAME, workout.name)
                    putExtra(WorkoutForegroundService.EXTRA_SOUND_OPTION, restSoundOption.value)
                    putExtra(WorkoutForegroundService.EXTRA_SOUND_ENABLED, restSoundEnabled.value)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    getApplication<Application>().startForegroundService(serviceIntent)
                } else {
                    getApplication<Application>().startService(serviceIntent)
                }
            } catch (e: Exception) {
                WorkoutForegroundService.isWorkoutActive = previousWorkoutActive
                CrashLog.record(e, "MainViewModel.resumeActiveWorkoutFromList.startForegroundService")
            }
        }
    }
    return resumed
}

internal fun MainViewModel.confirmAndStartWorkoutImpl() {
    if (workoutFlowState.value == WorkoutFlowState.Running) {
        resumeActiveWorkoutFromListImpl()
        saveActiveSession()
        return
    }

    if (!isSessionRecoveryCompleted.get()) {
        if (!isConfirmingWorkoutStart.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val resolved = checkActiveSessionsInternalImpl()
                if (!resolved || !isSessionRecoveryCompleted.get()) {
                    workoutErrorMessage.value = "Não foi possível verificar sessões pendentes no momento. Tente novamente antes de iniciar o treino."
                    return@launch
                }
                if (showActiveSessionPrompt.value || activeSessionsList.value.isNotEmpty()) {
                    workoutErrorMessage.value = "Você possui um treino em andamento. Retome ou descarte a sessão antes de iniciar um novo treino."
                    return@launch
                }
                executeConfirmAndStartWorkoutInternalImpl()
            } finally {
                isConfirmingWorkoutStart.set(false)
            }
        }
        return
    }

    executeConfirmAndStartWorkoutInternalImpl()
}

internal fun MainViewModel.executeConfirmAndStartWorkoutInternalImpl() {
    if (!isSessionRecoveryCompleted.get()) return

    val method = selectedTrainingMethod.value
    val adjustedExercises = activeExercises.value.map { ex ->
        val updatedSets = method.applyMethod(ex.sets).map { s -> s.copy(completed = false, rpe = "") }
        ex.copy(sets = updatedSets)
    }
    activeExercises.value = adjustedExercises

    isPreSessionActive.value = false
    workoutFlowState.value = WorkoutFlowState.Running
    currentExerciseIndex.value = 0
    WorkoutServiceState.startOrSyncWorkoutClock(0L)
    WorkoutServiceState.resetTimers()

    val sessionId = UUID.randomUUID().toString()
    currentSessionId.value = sessionId
    val startTime = System.currentTimeMillis()
    val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())

    WorkoutSessionRecoveryCoordinator.saveSessionMetadata(
        sharedPrefs = sharedPrefs,
        sessionId = sessionId,
        startTimeMillis = startTime,
        bootCount = currentBootCount
    )

    val workout = activeWorkout.value
    if (workout != null) {
        val sessionEntity = WorkoutSessionEntity(
            id = sessionId,
            workoutId = workout.id,
            workoutName = workout.name,
            status = WorkoutSessionStatus.ATIVO.rawValue,
            startTime = startTime,
            endTime = null,
            completedAt = null,
            durationSeconds = 0L,
            exercisesJson = JsonUtils.serializeWorkoutExercises(adjustedExercises),
            version = 1,
            startTimeMonotonic = SystemClock.elapsedRealtime(),
            monotonicStartTimeNanos = System.nanoTime()
        )
        viewModelScope.launch(Dispatchers.IO) {
            sessionUpdateMutex.withLock {
                try {
                    repository.saveWorkoutSession(sessionEntity)
                } catch (e: Exception) {
                    android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to save WorkoutSessionEntity to Room", e)
                }
            }
        }
        val previousWorkoutActive = WorkoutForegroundService.isWorkoutActive
        try {
            WorkoutForegroundService.isWorkoutActive = true
            val serviceIntent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                action = WorkoutForegroundService.ACTION_START_WORKOUT
                putExtra(WorkoutForegroundService.EXTRA_WORKOUT_NAME, workout.name)
                putExtra(WorkoutForegroundService.EXTRA_SOUND_OPTION, restSoundOption.value)
                putExtra(WorkoutForegroundService.EXTRA_SOUND_ENABLED, restSoundEnabled.value)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getApplication<Application>().startForegroundService(serviceIntent)
            } else {
                getApplication<Application>().startService(serviceIntent)
            }
        } catch (e: Exception) {
            WorkoutForegroundService.isWorkoutActive = previousWorkoutActive
            CrashLog.record(e, "MainViewModel.confirmAndStartWorkout.startForegroundService")
            android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to start foreground service in confirmAndStartWorkout", e)
        }
    }

    saveActiveSession()
    startTickerImpl()
    MaxSoundManager.playWorkoutStarted(getApplication<Application>())
}

internal fun MainViewModel.cancelPreSessionImpl() {
    tickerJob?.cancel()
    WorkoutServiceState.clearWorkoutClock()
    WorkoutServiceState.resetTimers()
    GymAudioEngine.stopAllAndRelease(getApplication<Application>())
    WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())
    activeWorkout.value = null
    activeExercises.value = emptyList()
    exerciseProgressionSuggestions.value = emptyMap()
    isPreSessionActive.value = false
    workoutFlowState.value = WorkoutFlowState.Idle
    activeScreen.value = AppScreen.HOME
    saveActiveSession()
}

internal fun MainViewModel.pauseActiveSessionAndExitImpl() {
    tickerJob?.cancel()
    persistActiveSessionToRoom()
    saveActiveSession()
    WorkoutServiceState.clearWorkoutClock()
    WorkoutServiceState.resetTimers()
    GymAudioEngine.stopAllAndRelease(getApplication<Application>())
    WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())
    activeScreen.value = AppScreen.HOME
}

internal fun MainViewModel.finalizeActiveWorkoutAndNavigateToCompletedImpl() {
    tickerJob?.cancel()
    isRestTimerActive.value = false
    restTimeRemaining.value = 0
    isTempoTimerActive.value = false
    tempoTimeRemaining.value = 0
    try {
        GymAudioEngine.stopAllAndRelease(getApplication<Application>())
    } catch (e: Exception) {
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to stop sounds in finalizeActiveWorkoutAndNavigateToCompleted", e)
    }
    WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())
    activeWorkout.value = null
    activeExercises.value = emptyList()
    exerciseProgressionSuggestions.value = emptyMap()
    workoutFlowState.value = WorkoutFlowState.Finished
    activeScreen.value = AppScreen.CONCLUIDO
}

internal fun MainViewModel.generateAndStartExpressWorkoutImpl(
    durationMinutes: Int,
    objective: String,
    muscleGroup: String,
    technique: String,
    includeWarmup: Boolean
) {
    viewModelScope.launch {
        try {
            val workout = withContext(Dispatchers.Default) {
                val provider = QuickWorkoutProvider(
                    durationMinutes = durationMinutes,
                    objective = objective,
                    gymProfile = activeGymProfile.value,
                    technique = technique,
                    userPreferences = UserPreferences(
                        level = userProfile.value.nivelExperiencia,
                        preferredFocus = objective
                    ),
                    muscleGroup = muscleGroup
                )
                val context = provider.build().copy(includeWarmup = includeWarmup)
                WorkoutEngine.generate(context)
            }
            startWorkoutSession(workout)
        } catch (e: Exception) {
            android.util.Log.e("MainViewModel", "Erro ao gerar treino expresso", e)
            workoutErrorMessage.value = e.message ?: "Erro ao gerar treino expresso"
        }
    }
}

internal fun MainViewModel.generateExpressWorkoutImpl(
    durationMinutes: Int,
    objective: String,
    muscleGroup: String,
    technique: String,
    includeWarmup: Boolean
): Workout {
    val provider = QuickWorkoutProvider(
        durationMinutes = durationMinutes,
        objective = objective,
        gymProfile = activeGymProfile.value,
        technique = technique,
        userPreferences = UserPreferences(
            level = userProfile.value.nivelExperiencia,
            preferredFocus = objective
        ),
        muscleGroup = muscleGroup
    )
    val context = provider.build().copy(includeWarmup = includeWarmup)
    return WorkoutEngine.generate(context)
}

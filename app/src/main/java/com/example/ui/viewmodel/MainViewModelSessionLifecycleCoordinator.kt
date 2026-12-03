package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.example.constants.TemplatesAndExercises
import com.example.data.model.ActiveWorkoutSession
import com.example.data.model.GymExerciseRecord
import com.example.data.model.GymSetRecord
import com.example.data.model.GymWorkoutSession
import com.example.data.model.TelemetryEventType
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.model.WorkoutSessionEntity
import com.example.data.model.WorkoutSessionStatus
import com.example.data.model.WorkoutSet
import com.example.data.model.WorkoutTimeUtils
import com.example.data.repository.GymHistoryRepository
import com.example.data.repository.WorkoutSessionRecoveryCoordinator
import com.example.engine.WorkoutEngine
import com.example.services.WorkoutForegroundService
import com.example.services.WorkoutServiceState
import com.example.services.telemetry.Telemetry
import com.example.utils.AudioSynth
import com.example.utils.GymAudioEngine
import com.example.utils.JsonUtils
import com.example.utils.MaxSoundManager
import com.example.utils.RecoveryAndTrophies
import com.example.utils.WeightCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

internal fun MainViewModel.checkActiveSessionsImpl() {
    if (!isRecoveryInFlight.compareAndSet(false, true)) return
    viewModelScope.launch {
        try {
            checkActiveSessionsInternalImpl()
        } finally {
            isRecoveryInFlight.set(false)
        }
    }
}

internal suspend fun MainViewModel.checkActiveSessionsInternalImpl(): Boolean {
    val override = startupRecoveryResolverOverride
    return if (override != null) {
        runStartupRecovery(override)
    } else {
        runStartupRecovery {
            WorkoutSessionRecoveryCoordinator.resolveStartupRecovery(
                repository = repository,
                sharedPrefs = sharedPrefs,
                currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
            )
        }
    }
}

internal suspend fun MainViewModel.runStartupRecoveryImpl(
    resolver: suspend () -> WorkoutSessionRecoveryCoordinator.StartupRecoveryOutcome
): Boolean {
    return try {
        val outcome = withContext(Dispatchers.IO) {
            sessionUpdateMutex.withLock {
                resolver()
            }
        }
        if (!outcome.isDecisionValid) {
            android.util.Log.e(
                "MAX_PERFORMANCE_DEBUG",
                "Recuperação de sessão retornou estado inválido (${outcome.source}); mantendo auto-save bloqueado."
            )
            return false
        }

        withContext(Dispatchers.Main) {
            val active = outcome.activeSession
            if (active != null) {
                activeSessionsList.value = listOf(active)
                currentSessionId.value = active.id
                isMultipleActiveSessionsConflict.value = false
                if (workoutFlowState.value != WorkoutFlowState.Running || activeWorkout.value == null) {
                    showActiveSessionPrompt.value = true
                }
                if (outcome.archivedNotificationMessage != null) {
                    sessionArchivedNotification.value = outcome.archivedNotificationMessage
                }
            } else {
                activeSessionsList.value = emptyList()
                if (workoutFlowState.value != WorkoutFlowState.Running) {
                    currentSessionId.value = null
                }
                isMultipleActiveSessionsConflict.value = false
                showActiveSessionPrompt.value = false
            }
        }
        isSessionRecoveryCompleted.set(true)
        setupActiveSessionAutoSave()
        true
    } catch (ce: CancellationException) {
        currentCoroutineContext().ensureActive()
        android.util.Log.e(
            "MAX_PERFORMANCE_DEBUG",
            "Cancelamento interno de infraestrutura durante recuperação de sessões; mantendo auto-save bloqueado para preservar fallback",
            ce
        )
        false
    } catch (e: Exception) {
        android.util.Log.e(
            "MAX_PERFORMANCE_DEBUG",
            "Erro inesperado durante recuperação de sessões; mantendo auto-save bloqueado para preservar fallback",
            e
        )
        false
    }
}

internal fun MainViewModel.finishActiveWorkoutImpl(isEarly: Boolean, autoCompleteIfEmpty: Boolean) {
    viewModelScope.launch {
        try {
            val workout = activeWorkout.value ?: return@launch
            var exercises = activeExercises.value

            var totalWeightLifted = 0f
            var completedCount = 0
            for (ex in exercises) {
                for (s in ex.sets) {
                    if (s.completed) {
                        totalWeightLifted += WeightCalculator.calculateSetVolumeKg(
                            getApplication<Application>(),
                            ex.name,
                            ex.equipment,
                            s.weight,
                            s.reps
                        )
                        completedCount++
                    }
                }
            }

            if (completedCount == 0 && autoCompleteIfEmpty && exercises.isNotEmpty()) {
                exercises = exercises.map { ex ->
                    ex.copy(sets = ex.sets.map { s -> s.copy(completed = true) })
                }
                activeExercises.value = exercises
                for (ex in exercises) {
                    for (s in ex.sets) {
                        totalWeightLifted += WeightCalculator.calculateSetVolumeKg(
                            getApplication<Application>(),
                            ex.name,
                            ex.equipment,
                            s.weight,
                            s.reps
                        )
                        completedCount++
                    }
                }
            }

            if (completedCount == 0) {
                showNoSetsDialog.value = true
                return@launch
            }

            val completedExsCount = exercises.count { ex -> ex.sets.any { s -> s.completed } }

            val totalPlannedSetsVal = exercises.sumOf { it.sets.size }
            var estSecs = 0
            for (ex in exercises) {
                estSecs += 60
                for (s in ex.sets) {
                    estSecs += 45 + (ex.restTimeSeconds)
                }
            }
            var fatigueUsedVal = 0.0
            for (ex in exercises) {
                val baseEx = TemplatesAndExercises.BASE_EXERCISES.firstOrNull {
                    it.id == ex.exerciseId || it.name.trim().equals(ex.name.trim(), ignoreCase = true)
                }
                if (baseEx != null) {
                    fatigueUsedVal += baseEx.fatigueCost
                }
            }
            val userLvl = userProfile.value?.nivelExperiencia?.lowercase() ?: "iniciante"
            val fatigueLimitVal = if (userLvl.contains("iniciante") || userLvl.contains("basic")) 5.5
            else if (userLvl.contains("avançado") || userLvl.contains("advanced")) 12.0
            else 8.5

            val finalJson = JsonUtils.serializeWorkoutExercises(exercises)

            val finishSid = currentSessionId.value
            val finishTime = System.currentTimeMillis()
            val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
            val savedBootCount = WorkoutSessionRecoveryCoordinator.readSavedBootCount(sharedPrefs)

            var roomTransitionSucceeded = false
            var canonicalSessionId: String? = null
            var resolvedFinishDuration = maxOf(0L, workoutDurationSeconds.value)

            withContext(Dispatchers.IO) {
                sessionUpdateMutex.withLock {
                    try {
                        val sessionDb = if (finishSid != null) {
                            repository.getWorkoutSessionById(finishSid)
                        } else {
                            repository.getActiveWorkoutSession()
                        }
                        val finishDur = if (sessionDb != null) {
                            WorkoutTimeUtils.calculateSafeDurationSeconds(
                                startTimeMonotonic = sessionDb.startTimeMonotonic,
                                fallbackStartMillis = sessionDb.startTime,
                                monotonicStartTimeNanos = sessionDb.monotonicStartTimeNanos,
                                persistedDurationSeconds = maxOf(sessionDb.durationSeconds, workoutDurationSeconds.value),
                                savedBootCount = savedBootCount,
                                currentBootCount = currentBootCount
                            )
                        } else {
                            maxOf(0L, workoutDurationSeconds.value)
                        }
                        val targetId = finishSid ?: sessionDb?.id
                        if (targetId != null) {
                            val success = if (sessionDb != null) {
                                repository.updateWorkoutSessionStatusExercisesAndDurationVersioned(
                                    sessionId = targetId,
                                    status = WorkoutSessionStatus.CONCLUIDO.rawValue,
                                    newVersion = sessionDb.version + 1,
                                    completedAt = finishTime,
                                    durationSeconds = finishDur,
                                    exercisesJson = finalJson
                                )
                            } else {
                                repository.updateWorkoutSessionStatus(
                                    sessionId = targetId,
                                    status = WorkoutSessionStatus.CONCLUIDO.rawValue,
                                    endTime = finishTime,
                                    durationSeconds = finishDur
                                )
                            }
                            if (success) {
                                roomTransitionSucceeded = true
                                canonicalSessionId = targetId
                                resolvedFinishDuration = finishDur
                                WorkoutEngine.clearCache()
                                withContext(Dispatchers.Main) {
                                    homeRecommendationVersion.value += 1
                                    lastSetCompletionTimes.clear()
                                }
                            } else {
                                android.util.Log.e(
                                    "MAX_PERFORMANCE_DEBUG",
                                    "Falha na transicao para CONCLUIDO no Room (status nao era ATIVO ou conflito de versao) para $targetId; gravacao em GymHistoryRepository cancelada."
                                )
                            }
                        } else {
                            val fallbackId = "hist_${UUID.randomUUID()}"
                            val fallbackDur = maxOf(60L, workoutDurationSeconds.value)
                            val fallbackSession = WorkoutSessionEntity(
                                id = fallbackId,
                                workoutId = workout.id,
                                workoutName = workout.name,
                                status = WorkoutSessionStatus.CONCLUIDO.rawValue,
                                startTime = maxOf(1L, finishTime - (workoutDurationSeconds.value * 1000L)),
                                endTime = finishTime,
                                completedAt = finishTime,
                                durationSeconds = fallbackDur,
                                exercisesJson = finalJson
                            )
                            repository.saveWorkoutSession(fallbackSession)
                            roomTransitionSucceeded = true
                            canonicalSessionId = fallbackId
                            resolvedFinishDuration = fallbackDur
                            WorkoutEngine.clearCache()
                            withContext(Dispatchers.Main) {
                                homeRecommendationVersion.value += 1
                                lastSetCompletionTimes.clear()
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        android.util.Log.e(
                            "MAX_PERFORMANCE_DEBUG",
                            "Failed updating session to CONCLUIDO in Room; aborting GymHistoryRepository write",
                            e
                        )
                        roomTransitionSucceeded = false
                    }
                }
            }

            if (!roomTransitionSucceeded || canonicalSessionId == null) {
                workoutErrorMessage.value = "Não foi possível concluir o treino no banco local. Tente novamente."
                return@launch
            }

            val confirmedSessionId = canonicalSessionId!!

            lastCompletedWorkoutSummary.value = CompletedWorkoutSummary(
                workoutName = workout.name,
                durationSeconds = resolvedFinishDuration.toInt(),
                totalVolume = totalWeightLifted,
                exercisesCompletedCount = completedExsCount,
                setsCompletedCount = completedCount,
                isEarly = isEarly,
                totalPlannedSets = totalPlannedSetsVal,
                estimatedDurationSeconds = estSecs,
                fatigueUsed = fatigueUsedVal,
                fatigueLimit = fatigueLimitVal,
                completedExercises = exercises
            )

            val historyEntry = WorkoutHistoryEntry(
                id = confirmedSessionId,
                workoutId = workout.id,
                workoutName = workout.name,
                date = finishTime,
                durationSeconds = resolvedFinishDuration,
                totalWeight = totalWeightLifted,
                exercisesCompletedCount = completedExsCount,
                exercisesJson = finalJson
            )

            var saveSucceeded = false
            try {
                repository.addHistoryEntry(historyEntry)
                saveSucceeded = true
            } catch (dbEx: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "DB Error adding history entry", dbEx)
            }

            try {
                val gymSession = GymWorkoutSession(
                    id = confirmedSessionId,
                    date = historyEntry.date,
                    workoutName = workout.name,
                    durationSeconds = resolvedFinishDuration.toInt(),
                    totalVolumeKg = totalWeightLifted,
                    totalSets = totalPlannedSetsVal,
                    completedSets = completedCount,
                    exercises = exercises.map { ex ->
                        GymExerciseRecord(
                            name = ex.name,
                            equipment = ex.equipment,
                            category = ex.category,
                            sets = ex.sets.map { s ->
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
                    notes = exercises.filter { it.notes.isNotBlank() }
                        .joinToString(separator = " | ") { "${it.name}: ${it.notes}" }
                )
                GymHistoryRepository.saveSession(getApplication<Application>(), gymSession)
            } catch (gymEx: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Error saving GymWorkoutSession", gymEx)
            }

            if (saveSucceeded) {
                Telemetry.log(
                    TelemetryEventType.WORKOUT_FINISHED,
                    mapOf("workout_id" to workout.id, "workout_name" to workout.name, "duration_seconds" to resolvedFinishDuration)
                )

                try {
                    val currentHist = repository.historyFlow.first()
                    val calculatedRecovery = RecoveryAndTrophies.calculateRecovery(currentHist)
                    Telemetry.log(
                        TelemetryEventType.RECOVERY_UPDATED,
                        mapOf("recovery_status" to calculatedRecovery.map { "${it.name}:${it.recoveryPercent}" })
                    )
                } catch (e: Exception) {
                    Telemetry.log(
                        TelemetryEventType.ERROR,
                        mapOf("message" to "Recovery calculation failed", "error" to (e.localizedMessage ?: "Unknown"))
                    )
                }

                Telemetry.log(
                    TelemetryEventType.HOME_REFRESHED,
                    mapOf("previous_screen" to "PLAYER", "current_screen" to "HOME")
                )
            }

            try {
                val originalWorkout = activeWorkout.value
                if (originalWorkout != null) {
                    val templateExs = JsonUtils.parseWorkoutExercises(originalWorkout.exercisesJson).toMutableList()
                    var anyUpdated = false

                    for (i in templateExs.indices) {
                        val tempEx = templateExs[i]
                        val activeEx = exercises.find { it.exerciseId == tempEx.exerciseId || it.name.equals(tempEx.name, ignoreCase = true) }
                        if (activeEx != null) {
                            val updatedSets = tempEx.sets.mapIndexed { setIdx, tempSet ->
                                val activeSet = activeEx.sets.getOrNull(setIdx)
                                if (activeSet != null && activeSet.completed) {
                                    val matchingBaseEx = TemplatesAndExercises.ALL_EXERCISES.find {
                                        it.id == tempEx.exerciseId || it.name.equals(tempEx.name, ignoreCase = true)
                                    }
                                    val increment = matchingBaseEx?.weightIncrement ?: 2.5f
                                    when (activeSet.rpe) {
                                        "3+", "Fácil", "Leve" -> {
                                            anyUpdated = true
                                            tempSet.copy(
                                                weight = activeSet.weight + increment,
                                                reps = (activeSet.reps + 1).coerceAtMost(20)
                                            )
                                        }
                                        "1-2", "Moderado" -> {
                                            anyUpdated = true
                                            if (activeSet.reps >= 14) {
                                                tempSet.copy(weight = activeSet.weight + increment, reps = 10)
                                            } else {
                                                tempSet.copy(weight = activeSet.weight, reps = activeSet.reps + 2)
                                            }
                                        }
                                        "Difícil", "Difícil (Ideal)", "Alto" -> {
                                            anyUpdated = true
                                            tempSet.copy(weight = activeSet.weight, reps = activeSet.reps)
                                        }
                                        "Máximo", "Máximo / Falha", "Muito Alto" -> {
                                            anyUpdated = true
                                            if (activeSet.reps < tempSet.reps && activeSet.weight >= increment) {
                                                tempSet.copy(weight = (activeSet.weight - increment).coerceAtLeast(0f))
                                            } else {
                                                tempSet.copy(weight = activeSet.weight, reps = activeSet.reps)
                                            }
                                        }
                                        else -> tempSet
                                    }
                                } else {
                                    tempSet
                                }
                            }
                            templateExs[i] = tempEx.copy(sets = updatedSets)
                        }
                    }

                    if (anyUpdated) {
                        val updatedJson = JsonUtils.serializeWorkoutExercises(templateExs)
                        val updatedWorkout = originalWorkout.copy(exercisesJson = updatedJson)
                        try {
                            repository.createWorkout(updatedWorkout)
                        } catch (dbEx: Exception) {
                            android.util.Log.e("MAX_PERFORMANCE_DEBUG", "DB Error updating workout template", dbEx)
                        }
                        android.util.Log.d("MAX_PERFORMANCE_DEBUG", "Workout template '${originalWorkout.name}' updated with RPE progression!")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Error applying RPE progression: ${e.message}", e)
            }

            WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())

            exercisesToSaveInGym.value = exercises.map { it.exerciseId }
            workoutFlowState.value = WorkoutFlowState.Finished
            isRestTimerActive.value = false
            isTempoTimerActive.value = false
            tickerJob?.cancel()
            showGymSavePrompt.value = true

            currentSessionId.value = null
            activeSessionsList.value = emptyList()
            showActiveSessionPrompt.value = false
            clearSavedActiveSessionImpl()

            val activeGym = activeGymProfile.value
            if (activeGym != null) {
                val merged = (activeGym.availableExercisesIds + exercises.map { it.exerciseId }).distinct()
                updateGymProfile(activeGym.copy(availableExercisesIds = merged))
            }
            isPreSessionActive.value = false
            showGymSavePrompt.value = false
            finalizeActiveWorkoutAndNavigateToCompleted()

            try {
                MaxSoundManager.playWorkoutFinished(getApplication<Application>())
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed playing workout finished sound", e)
            }
        } catch (globalEx: Exception) {
            android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Global error inside finishActiveWorkout", globalEx)
            tickerJob?.cancel()
            activeWorkout.value = null
            activeExercises.value = emptyList()
            exerciseProgressionSuggestions.value = emptyMap()
            workoutFlowState.value = WorkoutFlowState.Finished
            activeScreen.value = AppScreen.CONCLUIDO
        }
    }
}

internal fun MainViewModel.endWorkoutAsNotPerformedImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            withContext(Dispatchers.Main) {
                tickerJob?.cancel()
                try {
                    MaxSoundManager.stopAllSounds()
                } catch (_: Exception) {}
                WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())
            }

            val sid = currentSessionId.value
            val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
            val savedBootCount = WorkoutSessionRecoveryCoordinator.readSavedBootCount(sharedPrefs)
            sessionUpdateMutex.withLock {
                val sessionDb = sid?.let { repository.getWorkoutSessionById(it) } ?: repository.getActiveWorkoutSession()
                if (sessionDb != null) {
                    val finishTime = System.currentTimeMillis()
                    val durationSec = WorkoutTimeUtils.calculateSafeDurationSeconds(
                        startTimeMonotonic = sessionDb.startTimeMonotonic,
                        fallbackStartMillis = sessionDb.startTime,
                        monotonicStartTimeNanos = sessionDb.monotonicStartTimeNanos,
                        persistedDurationSeconds = maxOf(sessionDb.durationSeconds, workoutDurationSeconds.value),
                        savedBootCount = savedBootCount,
                        currentBootCount = currentBootCount
                    )
                    val success = repository.updateWorkoutSessionStatusVersioned(
                        sessionId = sessionDb.id,
                        status = WorkoutSessionStatus.NAO_REALIZADO.rawValue,
                        newVersion = sessionDb.version + 1,
                        completedAt = finishTime,
                        durationSeconds = durationSec
                    )
                    if (!success) {
                        android.util.Log.e("MainViewModel", "Falha ao transicionar para NAO_REALIZADO (status não era ATIVO ou versão em conflito)")
                    }
                }
            }

            withContext(Dispatchers.Main) {
                currentSessionId.value = null
                activeSessionsList.value = emptyList()
                showActiveSessionPrompt.value = false
                clearSavedActiveSessionImpl()
                activeWorkout.value = null
                activeExercises.value = emptyList()
                exerciseProgressionSuggestions.value = emptyMap()
                workoutFlowState.value = WorkoutFlowState.Abandoned
                showNoSetsDialog.value = false
                activeScreen.value = AppScreen.HOME
            }
            checkActiveSessionsInternalImpl()
        } catch (e: Exception) {
            android.util.Log.e("MainViewModel", "Erro ao encerrar treino não realizado", e)
            withContext(Dispatchers.Main) {
                showNoSetsDialog.value = false
                activeScreen.value = AppScreen.HOME
            }
        }
    }
}

internal fun MainViewModel.requestDiscardCurrentActiveSessionImpl() {
    val sid = currentSessionId.value
    viewModelScope.launch(Dispatchers.IO) {
        val session = sid?.let { repository.getWorkoutSessionById(it) }
            ?: repository.getActiveWorkoutSession()
            ?: activeSessionsList.value.firstOrNull()
        withContext(Dispatchers.Main) {
            if (session != null) {
                sessionToDiscardConfirm.value = session
            } else {
                cancelActiveWorkoutDirect()
            }
        }
    }
}

internal fun MainViewModel.executeDiscardSessionImpl() {
    val session = sessionToDiscardConfirm.value ?: return
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val discardTime = System.currentTimeMillis()
            val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
            val savedBootCount = WorkoutSessionRecoveryCoordinator.readSavedBootCount(sharedPrefs)
            val shouldClearPrefs: Boolean
            sessionUpdateMutex.withLock {
                val fresh = repository.getWorkoutSessionById(session.id) ?: session
                val durationSec = WorkoutTimeUtils.calculateSafeDurationSeconds(
                    startTimeMonotonic = fresh.startTimeMonotonic,
                    fallbackStartMillis = fresh.startTime,
                    monotonicStartTimeNanos = fresh.monotonicStartTimeNanos,
                    persistedDurationSeconds = fresh.durationSeconds,
                    savedBootCount = savedBootCount,
                    currentBootCount = currentBootCount
                )
                val success = repository.updateWorkoutSessionStatusVersioned(
                    sessionId = fresh.id,
                    status = WorkoutSessionStatus.DESCARTADO.rawValue,
                    newVersion = fresh.version + 1,
                    completedAt = discardTime,
                    durationSeconds = durationSec
                )
                if (!success) {
                    android.util.Log.e("MainViewModel", "Falha na transição para DESCARTADO (status não era ATIVO ou versão em conflito)")
                }
                val prefsSid = sharedPrefs.getString(
                    WorkoutSessionRecoveryCoordinator.KEY_ACTIVE_SESSION_ID,
                    null
                )
                shouldClearPrefs = prefsSid == session.id ||
                    currentSessionId.value == session.id ||
                    repository.getAllActiveWorkoutSessions().isEmpty()
            }

            if (currentSessionId.value == session.id) {
                withContext(Dispatchers.Main) {
                    cancelActiveWorkoutDirect()
                }
            } else if (shouldClearPrefs) {
                clearSavedActiveSessionImpl()
            }

            withContext(Dispatchers.Main) {
                sessionToDiscardConfirm.value = null
            }
            checkActiveSessionsInternalImpl()
        } catch (e: Exception) {
            android.util.Log.e("MainViewModel", "Erro ao descartar sessão", e)
            withContext(Dispatchers.Main) {
                sessionToDiscardConfirm.value = null
            }
        }
    }
}

internal fun MainViewModel.cancelActiveWorkoutDirectImpl() {
    tickerJob?.cancel()
    isRestTimerActive.value = false
    restTimeRemaining.value = 0
    isTempoTimerActive.value = false
    tempoTimeRemaining.value = 0
    try {
        GymAudioEngine.stopAllAndRelease(getApplication<Application>())
    } catch (_: Exception) {}

    WorkoutForegroundService.stopServiceAndClearNotifications(getApplication<Application>())

    currentSessionId.value = null
    activeSessionsList.value = emptyList()
    showActiveSessionPrompt.value = false
    clearSavedActiveSessionImpl()
    activeWorkout.value = null
    activeExercises.value = emptyList()
    exerciseProgressionSuggestions.value = emptyMap()
    workoutFlowState.value = WorkoutFlowState.Abandoned
    activeScreen.value = AppScreen.HOME
    AudioSynth.playTickSound()
}

internal fun MainViewModel.tryFinishActiveWorkoutImpl(onShowPartialConfirmation: () -> Unit) {
    val exercises = activeExercises.value
    if (exercises.isEmpty()) {
        cancelActiveWorkout()
        return
    }
    val allCompleted = exercises.all { ex -> ex.sets.any { s -> s.completed } }
    if (allCompleted) {
        finishActiveWorkout(isEarly = false)
    } else {
        onShowPartialConfirmation()
    }
}

internal fun getFlowStateStringImpl(flowState: WorkoutFlowState): String {
    return when (flowState) {
        is WorkoutFlowState.Idle -> "Idle"
        is WorkoutFlowState.Running -> "Running"
        is WorkoutFlowState.Finished -> "Finished"
        is WorkoutFlowState.Abandoned -> "Abandoned"
    }
}

internal fun parseFlowStateImpl(flowStateStr: String?): WorkoutFlowState {
    return when (flowStateStr) {
        "Idle" -> WorkoutFlowState.Idle
        "Running" -> WorkoutFlowState.Running
        "Finished" -> WorkoutFlowState.Finished
        "Abandoned" -> WorkoutFlowState.Abandoned
        else -> WorkoutFlowState.Idle
    }
}

internal fun MainViewModel.getActiveWorkoutSessionImpl(): ActiveWorkoutSession? {
    val workout = activeWorkout.value ?: return null
    val exercises = activeExercises.value
    val index = currentExerciseIndex.value
    val duration = workoutDurationSeconds.value
    val flowState = workoutFlowState.value

    val completedExs = exercises.filter { ex -> ex.sets.any { s -> s.completed } }.map { it.exerciseId }
    val completedSetsList: List<String> = exercises.flatMap { ex: WorkoutExercise ->
        ex.sets.filter { s: WorkoutSet -> s.completed }.map { s: WorkoutSet -> s.id }
    }
    val weightsList: List<String> = exercises.flatMap { ex: WorkoutExercise ->
        ex.sets.map { s: WorkoutSet -> "${ex.exerciseId}:${s.index}:${s.weight}" }
    }
    val repsList: List<String> = exercises.flatMap { ex: WorkoutExercise ->
        ex.sets.map { s: WorkoutSet -> "${ex.exerciseId}:${s.index}:${s.reps}" }
    }
    val timersStr = "restActive=${isRestTimerActive.value},tempoActive=${isTempoTimerActive.value}"
    val restStatusStr = "${restTimeRemaining.value}:${restTimeTotal.value}"
    val progression = exercises.firstOrNull()?.progressionType ?: "Linear"
    val order = exercises.map { it.exerciseId }
    val stateStr = if (flowState == WorkoutFlowState.Running) "ACTIVE" else "INACTIVE"
    val exercisesJson = JsonUtils.serializeWorkoutExercises(exercises)
    val workoutJson = try {
        JsonUtils.moshi.adapter(Workout::class.java).toJson(workout)
    } catch (_: Exception) {
        ""
    }

    val sessionId = currentSessionId.value
        ?: sharedPrefs.getString("active_session_id", null)
        ?: UUID.randomUUID().toString()
    val startTime = sharedPrefs.getLong("active_session_start_time", System.currentTimeMillis())

    return ActiveWorkoutSession(
        workoutId = workout.id,
        sessionId = sessionId,
        startTime = startTime,
        currentExerciseIndex = index,
        completedExercises = completedExs,
        completedSets = completedSetsList,
        weightsUsed = weightsList,
        repsPerformed = repsList,
        timers = timersStr,
        restStatus = restStatusStr,
        progressionChosen = progression,
        exerciseOrder = order,
        elapsedTime = duration,
        sessionState = stateStr,
        exercisesJson = exercisesJson,
        workoutName = workout.name,
        workoutJson = workoutJson
    )
}

internal fun MainViewModel.saveActiveSessionImpl() {
    if (!isSessionRecoveryCompleted.get()) return

    val workout = activeWorkout.value
    val exercises = activeExercises.value
    val index = currentExerciseIndex.value
    val duration = workoutDurationSeconds.value
    val flowState = workoutFlowState.value
    val isRestActive = isRestTimerActive.value
    val restRemaining = restTimeRemaining.value
    val restTotal = restTimeTotal.value
    val isTempoActive = isTempoTimerActive.value
    val tempoRemaining = tempoTimeRemaining.value
    val tempoTotal = tempoTimeTotal.value
    val isPreActive = isPreSessionActive.value

    if (workout == null || flowState == WorkoutFlowState.Finished || flowState == WorkoutFlowState.Abandoned) {
        if (workout == null && flowState == WorkoutFlowState.Idle &&
            (showActiveSessionPrompt.value || activeSessionsList.value.isNotEmpty())
        ) {
            return
        }
        WorkoutSessionRecoveryCoordinator.clearFallbackPrefs(sharedPrefs)
        return
    }

    if (isPreActive || flowState != WorkoutFlowState.Running || exercises.isEmpty()) {
        return
    }

    val session = getActiveWorkoutSession() ?: return
    val editor = sharedPrefs.edit()
    val sessionJson = JsonUtils.serializeActiveWorkoutSession(session)
    editor.putString("active_workout_session_json", sessionJson)
    editor.putString("active_session_id", session.sessionId)
    editor.putLong("active_session_start_time", session.startTime)
    val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
    if (currentBootCount != null) {
        editor.putInt(
            WorkoutSessionRecoveryCoordinator.KEY_ACTIVE_SESSION_BOOT_COUNT,
            currentBootCount
        )
    }

    val exercisesJson = JsonUtils.serializeWorkoutExercises(exercises)
    val hydratedWorkout = workout.copy(exercisesJson = exercisesJson)
    val workoutJson = try {
        JsonUtils.moshi.adapter(Workout::class.java).toJson(hydratedWorkout)
    } catch (_: Exception) {
        null
    }

    editor.putString("active_workout_json", workoutJson)
    editor.putString("active_exercises_json", exercisesJson)
    editor.putInt("active_current_exercise_index", index)
    editor.putLong("active_workout_duration_seconds", duration)
    editor.putBoolean("active_is_rest_timer_active", isRestActive)
    editor.putInt("active_rest_time_remaining", restRemaining)
    editor.putInt("active_rest_time_total", restTotal)
    editor.putBoolean("active_is_tempo_timer_active", isTempoActive)
    editor.putInt("active_tempo_time_remaining", tempoRemaining)
    editor.putInt("active_tempo_time_total", tempoTotal)
    editor.putBoolean("active_is_pre_session_active", false)
    editor.putString("active_workout_flow_state", getFlowStateString(flowState))
    editor.putLong("active_session_timestamp", System.currentTimeMillis())
    editor.putInt("active_session_default_rest_seconds", sessionDefaultRestSeconds.value)
    editor.putBoolean("has_active_session", true)
    editor.apply()
}

internal fun MainViewModel.clearSavedActiveSessionImpl() {
    WorkoutSessionRecoveryCoordinator.clearFallbackPrefs(sharedPrefs)
}

internal fun MainViewModel.restoreActiveSessionImpl(targetSessionId: String?) {
    viewModelScope.launch {
        try {
            val sid = targetSessionId ?: currentSessionId.value ?: activeSessionsList.value.firstOrNull()?.id
            val currentBootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
            val allWorkouts = repository.workoutsFlow.first()

            val payload = withContext(Dispatchers.IO) {
                sessionUpdateMutex.withLock {
                    WorkoutSessionRecoveryCoordinator.resolveSessionForRestore(
                        repository = repository,
                        sharedPrefs = sharedPrefs,
                        allWorkouts = allWorkouts,
                        targetSessionId = sid,
                        currentBootCount = currentBootCount
                    )
                }
            }

            if (payload == null) {
                activeSessionsList.value = emptyList()
                currentSessionId.value = null
                showActiveSessionPrompt.value = false
                isMultipleActiveSessionsConflict.value = false
                activeScreen.value = AppScreen.HOME
                android.util.Log.w("MAX_PERFORMANCE_DEBUG", "Nenhuma sessão ativa válida disponível para restauração (encerrada, ausente ou corrompida).")
                return@launch
            }

            currentSessionId.value = payload.sessionId
            activeWorkout.value = payload.workout
            activeExercises.value = payload.exercises
            currentExerciseIndex.value = payload.currentExerciseIndex
            sessionDefaultRestSeconds.value = payload.defaultRestSeconds

            WorkoutServiceState.startOrSyncWorkoutClock(payload.elapsedDurationSeconds)
            WorkoutServiceState.resetTimers()

            isPreSessionActive.value = false
            workoutFlowState.value = WorkoutFlowState.Running
            showActiveSessionPrompt.value = false
            activeSessionsList.value = emptyList()
            isMultipleActiveSessionsConflict.value = false

            WorkoutSessionRecoveryCoordinator.saveSessionMetadata(
                sharedPrefs = sharedPrefs,
                sessionId = payload.sessionId,
                startTimeMillis = payload.startTimeMillis,
                bootCount = currentBootCount
            )

            activeScreen.value = AppScreen.PLAYER
            startTickerImpl()
            saveActiveSession()
            android.util.Log.d(
                "MAX_PERFORMANCE_DEBUG",
                "Sessão de treino ativa restaurada com sucesso (${payload.source}): ${payload.workout.name}"
            )
        } catch (ce: CancellationException) {
            currentCoroutineContext().ensureActive()
            throw ce
        } catch (e: Exception) {
            android.util.Log.w("MAX_PERFORMANCE_DEBUG", "Falha ao restaurar sessão ativa", e)
            showActiveSessionPrompt.value = false
            activeSessionsList.value = emptyList()
            activeScreen.value = AppScreen.HOME
        }
    }
}

internal fun MainViewModel.setupActiveSessionAutoSaveImpl() {
    if (!isSessionRecoveryCompleted.get()) return
    if (!autoSaveInitialized.compareAndSet(false, true)) return
    viewModelScope.launch {
        activeWorkout.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        activeExercises.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        currentExerciseIndex.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        isRestTimerActive.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        isTempoTimerActive.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        isPreSessionActive.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        sessionDefaultRestSeconds.drop(1).collect { saveActiveSession() }
    }
    viewModelScope.launch {
        workoutFlowState.drop(1).collect { saveActiveSession() }
    }
}

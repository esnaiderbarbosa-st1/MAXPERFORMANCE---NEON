package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.lifecycle.viewModelScope
import com.example.data.model.ProgressionType
import com.example.data.model.SetType
import com.example.data.model.TelemetryEventType
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutSessionEntity
import com.example.data.model.WorkoutSessionStatus
import com.example.data.model.WorkoutSessionValidator
import com.example.data.model.WorkoutSet
import com.example.data.model.WorkoutTimeUtils
import com.example.data.repository.WorkoutSessionRecoveryCoordinator
import com.example.services.WorkoutForegroundService
import com.example.services.WorkoutServiceState
import com.example.services.recommendation.engine001.TrainingEngine001
import com.example.services.telemetry.Telemetry
import com.example.utils.AudioSynth
import com.example.utils.JsonUtils
import com.example.utils.WeightCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.util.UUID

internal fun MainViewModel.recordRpeForSetImpl(exerciseIndex: Int, setIndex: Int, rpeValue: String) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val currentSets = ex.sets.toMutableList()
        if (setIndex in currentSets.indices) {
            val set = currentSets[setIndex]
            currentSets[setIndex] = set.copy(rpe = rpeValue)
            currentExs[exerciseIndex] = ex.copy(sets = currentSets)
            activeExercises.value = currentExs
            android.util.Log.d("MAX_PERFORMANCE_DEBUG", "Recorded RPE '$rpeValue' for ${ex.name} Set #${setIndex + 1}")

            if (currentSets.all { it.completed }) {
                val nextIncompleteIdx = currentExs.indexOfFirst { exercise ->
                    exercise.sets.any { !it.completed }
                }
                if (nextIncompleteIdx != -1) {
                    currentExerciseIndex.value = nextIncompleteIdx
                }
                isPreSessionActive.value = false
            }
            persistActiveSessionToRoom()
            saveActiveSession()
        }
    }
    activeRpePrompt.value = null
}

internal fun MainViewModel.persistActiveSessionToRoomImpl() {
    if (!isSessionRecoveryCompleted.get()) return
    if (workoutFlowState.value != WorkoutFlowState.Running) return
    val sid = currentSessionId.value
    val exs = activeExercises.value
    val wrk = activeWorkout.value
    if (wrk == null || exs.isEmpty()) return

    try {
        WorkoutSessionValidator.validateExercises(exs)
    } catch (e: Exception) {
        android.util.Log.e("MainViewModel", "Validação de exercícios falhou antes de persistir", e)
        return
    }

    val serialized = JsonUtils.serializeWorkoutExercises(exs)
    val durationCheckpoint = maxOf(
        0L,
        WorkoutServiceState.computeWorkoutDurationSeconds(),
        workoutDurationSeconds.value
    )
    viewModelScope.launch(Dispatchers.IO) {
        sessionUpdateMutex.withLock {
            try {
                val targetSid = sid ?: run {
                    val activeSessions = repository.getAllActiveWorkoutSessions()
                    activeSessions.firstOrNull()?.id
                }

                if (targetSid != null) {
                    currentSessionId.value = targetSid
                    val currentDb = repository.getWorkoutSessionById(targetSid)
                    if (currentDb == null) {
                        android.util.Log.w("MainViewModel", "Sessão $targetSid não encontrada no Room")
                        return@withLock
                    }
                    if (currentDb.status != WorkoutSessionStatus.ATIVO.rawValue) {
                        android.util.Log.w("MainViewModel", "Não é permitido alterar séries em sessão com status '${currentDb.status}'")
                        return@withLock
                    }

                    val safeDuration = maxOf(currentDb.durationSeconds, durationCheckpoint)
                    val updated = repository.updateWorkoutSessionExercisesAndDurationOptimistic(
                        sessionId = targetSid,
                        exercisesJson = serialized,
                        durationSeconds = safeDuration,
                        expectedVersion = currentDb.version
                    )
                    if (!updated) {
                        android.util.Log.w("MainViewModel", "Conflito de versão ao persistir séries para $targetSid (versão esperada: ${currentDb.version}). Buscando versão atualizada no banco...")
                        val freshDb = repository.getWorkoutSessionById(targetSid)
                        if (freshDb != null && freshDb.status == WorkoutSessionStatus.ATIVO.rawValue) {
                            repository.updateWorkoutSessionExercisesAndDurationOptimistic(
                                sessionId = targetSid,
                                exercisesJson = serialized,
                                durationSeconds = maxOf(freshDb.durationSeconds, durationCheckpoint),
                                expectedVersion = freshDb.version
                            )
                        }
                    }
                } else {
                    val newSid = UUID.randomUUID().toString()
                    val startTime = System.currentTimeMillis()
                    currentSessionId.value = newSid
                    val newSession = WorkoutSessionEntity(
                        id = newSid,
                        workoutId = wrk.id,
                        workoutName = wrk.name,
                        status = WorkoutSessionStatus.ATIVO.rawValue,
                        startTime = startTime,
                        durationSeconds = durationCheckpoint,
                        exercisesJson = serialized,
                        version = 1,
                        startTimeMonotonic = SystemClock.elapsedRealtime(),
                        monotonicStartTimeNanos = System.nanoTime()
                    )
                    repository.saveWorkoutSession(newSession)
                    WorkoutSessionRecoveryCoordinator.saveSessionMetadata(
                        sharedPrefs = sharedPrefs,
                        sessionId = newSid,
                        startTimeMillis = startTime,
                        bootCount = WorkoutTimeUtils.readBootCount(getApplication<Application>())
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to persist active session to Room", e)
            }
        }
    }
}

internal fun MainViewModel.updateExerciseNotesImpl(exerciseIndex: Int, notes: String) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        currentExs[exerciseIndex] = ex.copy(notes = notes)
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
    }
}

internal fun MainViewModel.updateExerciseNotesByNameImpl(exerciseName: String, notes: String) {
    val currentExs = activeExercises.value.toMutableList()
    val idx = currentExs.indexOfFirst { it.name.trim().equals(exerciseName.trim(), ignoreCase = true) }
    if (idx != -1) {
        updateExerciseNotes(idx, notes)
    }
}

internal fun MainViewModel.updateExerciseEquipmentByNameImpl(
    exerciseName: String,
    equipmentCategory: String,
    applyWeightToUncompletedSets: Float?
) {
    val currentExs = activeExercises.value.toMutableList()
    val idx = currentExs.indexOfFirst { it.name.trim().equals(exerciseName.trim(), ignoreCase = true) }
    if (idx != -1) {
        val ex = currentExs[idx]
        val updatedSets = if (applyWeightToUncompletedSets != null) {
            ex.sets.map { s ->
                if (!s.completed) s.copy(weight = applyWeightToUncompletedSets) else s
            }
        } else {
            ex.sets
        }
        currentExs[idx] = ex.copy(equipment = equipmentCategory, sets = updatedSets)
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
    }
}

internal fun MainViewModel.toggleSetCompletionImpl(exerciseIndex: Int, setIndex: Int) {
    try {
        val currentExs = activeExercises.value.toMutableList()
        if (exerciseIndex in currentExs.indices) {
            val ex = currentExs[exerciseIndex]
            val currentSets = ex.sets.toMutableList()
            if (setIndex in currentSets.indices) {
                val set = currentSets[setIndex]
                val wasCompleted = set.completed

                val now = System.currentTimeMillis()
                if (!wasCompleted) {
                    if (now - lastSetCompletionTimestamp < 500L) {
                        return
                    }
                    lastSetCompletionTimestamp = now
                    lastSetCompletionTimeMs.value = now
                }

                currentSets[setIndex] = set.copy(completed = !wasCompleted)
                currentExs[exerciseIndex] = ex.copy(sets = currentSets)
                activeExercises.value = currentExs

                persistActiveSessionToRoom()

                if (!wasCompleted) {
                    val completionNow = System.currentTimeMillis()
                    val exerciseKey = ex.exerciseId.ifBlank { ex.name }
                    val lastTime = lastSetCompletionTimes[exerciseKey]
                    if (lastTime != null && (completionNow - lastTime) < 15_000L) {
                        fastSetWarningMessage.value = "Série registrada muito rápido. Confira os dados."
                    }
                    lastSetCompletionTimes[exerciseKey] = completionNow

                    try {
                        AudioSynth.playTickSound()
                    } catch (e: Exception) {
                        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to play tick sound", e)
                    }

                    try {
                        triggerRestTimerImpl(ex.restTimeSeconds)
                    } catch (e: Exception) {
                        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to trigger rest timer", e)
                    }

                    try {
                        val (histMaxWeight, _) = getHistoricalMaxForExercise(ex.name)
                        val histMaxRepsAtCurrentWeight = getHistoricalMaxRepsForWeight(ex.name, set.weight)

                        val otherCompletedSets = currentSets.filterIndexed { idx, s -> s.completed && idx != setIndex }
                        val sessionMaxWeight = otherCompletedSets.map { it.weight }.maxOrNull() ?: 0f
                        val sessionMaxRepsAtCurrentWeight = otherCompletedSets.filter { it.weight == set.weight }.map { it.reps }.maxOrNull() ?: 0

                        val overallMaxWeight = maxOf(histMaxWeight, sessionMaxWeight)
                        val overallMaxRepsAtCurrentWeight = maxOf(histMaxRepsAtCurrentWeight, sessionMaxRepsAtCurrentWeight)

                        val isWeightPR = set.weight > overallMaxWeight || (overallMaxWeight == 0f && set.weight > 0f)
                        val isRepsPR = !isWeightPR && (
                            (overallMaxRepsAtCurrentWeight > 0 && set.reps > overallMaxRepsAtCurrentWeight) ||
                                (overallMaxRepsAtCurrentWeight == 0 && set.weight == overallMaxWeight && overallMaxWeight > 0f)
                            )

                        if (isWeightPR || isRepsPR) {
                            prSetIds.value = prSetIds.value + set.id

                            val formattedMaxWeight = if (overallMaxWeight % 1 == 0f) "${overallMaxWeight.toInt()} kg" else "$overallMaxWeight kg"
                            val formattedSetWeight = if (set.weight % 1 == 0f) "${set.weight.toInt()} kg" else "${set.weight} kg"

                            val previousValue = if (isWeightPR) {
                                if (overallMaxWeight > 0f) formattedMaxWeight else "Nenhum"
                            } else {
                                if (overallMaxRepsAtCurrentWeight > 0) "$overallMaxRepsAtCurrentWeight reps" else "Nenhum"
                            }
                            val newValue = if (isWeightPR) formattedSetWeight else "${set.reps} reps"

                            // Regra de Significancia do Toast de PR:
                            // Exibe toast expansivo apenas quando o aumento for significativo;
                            // aumentos menores recebem apenas o selo discreto na propria serie.
                            val isSignificantPR = if (isWeightPR) {
                                overallMaxWeight == 0f || (set.weight >= overallMaxWeight * 1.05f)
                            } else {
                                set.reps >= (overallMaxRepsAtCurrentWeight + 2)
                            }

                            if (isSignificantPR) {
                                activePrCelebration.value = PrCelebration(
                                    exerciseName = ex.name,
                                    isWeightPR = isWeightPR,
                                    value = newValue,
                                    previousValue = previousValue,
                                    exerciseIndex = exerciseIndex,
                                    setIndex = setIndex,
                                    setId = set.id,
                                    reps = set.reps,
                                    weight = set.weight
                                )
                            }
                        }

                        val allSetsCompletedNow = currentSets.all { it.completed }
                        if (allSetsCompletedNow && !wasCompleted) {
                            val lastSetIndex = currentSets.lastIndex
                            val lastSet = currentSets[lastSetIndex]
                            activeRpePrompt.value = RpePrompt(
                                exerciseIndex = exerciseIndex,
                                setIndex = lastSetIndex,
                                exerciseName = ex.name,
                                reps = lastSet.reps,
                                weight = lastSet.weight,
                                setId = lastSet.id
                            )
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed during PR check or RPE flow", e)
                    }
                }
            }
        }
    } catch (e: Exception) {
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "CRITICAL: crash caught in toggleSetCompletion", e)
    }
}

internal fun MainViewModel.updateSetMetricsImpl(exerciseIndex: Int, setIndex: Int, repsDelta: Int, weightDelta: Float) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val currentSets = ex.sets.toMutableList()
        if (setIndex in currentSets.indices) {
            val set = currentSets[setIndex]
            val oldReps = set.reps
            val oldWeight = set.weight
            val newReps = (oldReps + repsDelta).coerceAtLeast(1)
            val inferredEq = WeightCalculator.inferEquipment(ex.name, ex.equipment)
            val hasCustomStep = WeightCalculator.hasExplicitCustomStep(getApplication<Application>(), ex.name)
            val savedCategory = WeightCalculator.getSavedEquipmentCategory(getApplication<Application>(), ex.name, ex.equipment)
            val isDumbbell = savedCategory.contains("halter", ignoreCase = true) ||
                inferredEq.contains("halter", ignoreCase = true) ||
                ex.equipment.contains("halter", ignoreCase = true)
            val newWeight = when {
                weightDelta == 0f -> {
                    if (isDumbbell && !hasCustomStep) WeightCalculator.roundToAvailableWeight(oldWeight, "Halteres") else oldWeight
                }
                hasCustomStep -> {
                    (java.lang.Math.round((oldWeight + weightDelta) * 100f) / 100f).coerceAtLeast(0f)
                }
                isDumbbell -> WeightCalculator.stepWeightForEquipment(
                    currentWeight = oldWeight,
                    increase = weightDelta > 0f,
                    equipment = "Halteres",
                    exerciseName = ex.name,
                    context = getApplication<Application>()
                )
                else -> (java.lang.Math.round((oldWeight + weightDelta) * 100f) / 100f).coerceAtLeast(0f)
            }

            currentSets[setIndex] = set.copy(reps = newReps, weight = newWeight)

            val distinctWeights = ex.sets.map { it.weight }.distinct()
            val isProgressiveLoad = distinctWeights.size > 1 ||
                ex.progressionType.equals("Carga", ignoreCase = true) ||
                ex.progressionType.contains("progress", ignoreCase = true)

            for (i in (setIndex + 1) until currentSets.size) {
                val subSet = currentSets[i]
                if (subSet.completed) continue
                var subReps = subSet.reps
                var subWeight = subSet.weight

                if (repsDelta != 0) {
                    subReps = newReps
                }

                if (weightDelta != 0f) {
                    val rawSubWeight = if (isProgressiveLoad) {
                        val ratio = if (oldWeight > 0f) newWeight / oldWeight else 1f
                        (java.lang.Math.round(subSet.weight * ratio * 100f) / 100f).coerceAtLeast(0f)
                    } else {
                        (java.lang.Math.round(newWeight * 100f) / 100f).coerceAtLeast(0f)
                    }
                    subWeight = if (isDumbbell && !hasCustomStep) {
                        WeightCalculator.roundToAvailableWeight(rawSubWeight, "Halteres")
                    } else {
                        rawSubWeight
                    }
                }

                currentSets[i] = subSet.copy(reps = subReps, weight = subWeight)
            }

            currentExs[exerciseIndex] = ex.copy(sets = currentSets)
            activeExercises.value = currentExs
            persistActiveSessionToRoom()
            AudioSynth.playTickSound()

            if (weightDelta != 0f && !_promptedExercises.value.contains(ex.name) && !_gymConfigs.value.containsKey(ex.name)) {
                activeGymPrompt.value = Pair(ex.name, newWeight)
            }
        }
    }
}

internal fun MainViewModel.setSetMetricsImpl(exerciseIndex: Int, setIndex: Int, reps: Int, weight: Float) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val currentSets = ex.sets.toMutableList()
        if (setIndex in currentSets.indices) {
            val set = currentSets[setIndex]
            val oldReps = set.reps
            val oldWeight = set.weight
            val newReps = reps.coerceAtLeast(1)
            val inferredEq = WeightCalculator.inferEquipment(ex.name, ex.equipment)
            val isDumbbell = inferredEq.contains("halter", ignoreCase = true) || ex.equipment.contains("halter", ignoreCase = true)
            val newWeight = if (isDumbbell) {
                WeightCalculator.roundToAvailableWeight(weight.coerceAtLeast(1f), "Halteres")
            } else {
                weight.coerceAtLeast(0f)
            }

            currentSets[setIndex] = set.copy(reps = newReps, weight = newWeight)

            if (set.setType == SetType.STANDARD) {
                for (i in (setIndex + 1) until currentSets.size) {
                    val subSet = currentSets[i]
                    if (!subSet.completed) {
                        var subReps = subSet.reps
                        var subWeight = subSet.weight

                        if (newReps != oldReps) {
                            subReps = newReps
                        }
                        if (newWeight != oldWeight) {
                            subWeight = newWeight
                        }
                        currentSets[i] = subSet.copy(reps = subReps, weight = subWeight)
                    }
                }
            }

            currentExs[exerciseIndex] = ex.copy(sets = currentSets)
            activeExercises.value = currentExs
            persistActiveSessionToRoom()
            AudioSynth.playTickSound()

            if (newWeight != oldWeight && !_promptedExercises.value.contains(ex.name) && !_gymConfigs.value.containsKey(ex.name)) {
                activeGymPrompt.value = Pair(ex.name, newWeight)
            }
        }
    }
}

internal fun MainViewModel.updateExerciseSetTypeImpl(exerciseIndex: Int, newType: SetType) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val updatedSets = ex.sets.map { it.copy(setType = newType) }
        currentExs[exerciseIndex] = ex.copy(sets = updatedSets)
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.updateExerciseRestTimeImpl(exerciseIndex: Int, restSeconds: Int) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        currentExs[exerciseIndex] = ex.copy(restTimeSeconds = restSeconds)
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
        AudioSynth.playTickSound()

        saveRestTimeForExerciseImpl(ex.name, restSeconds)

        if (isRestTimerActive.value) {
            val currentRemaining = WorkoutServiceState.computeRemainingRestSeconds()
            val elapsedRestSeconds = (restTimeTotal.value - currentRemaining).coerceAtLeast(0)
            val newRemainingSeconds = (restSeconds - elapsedRestSeconds).coerceAtLeast(1)
            WorkoutServiceState.startRestClock(newRemainingSeconds)
            restTimeTotal.value = restSeconds

            try {
                val intent = Intent(getApplication<Application>(), WorkoutForegroundService::class.java).apply {
                    action = WorkoutForegroundService.ACTION_MODIFY_REST
                    putExtra(WorkoutForegroundService.EXTRA_REST_DURATION, 0)
                }
                sendServiceCommandImpl(intent)
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to update rest duration in service", e)
            }
        }
    }
}

internal fun MainViewModel.updateExerciseProgressionImpl(exerciseId: String, newProgression: String) {
    try {
        val mappedProgression = ProgressionType.fromString(newProgression)
        val currentExs = activeExercises.value.toMutableList()
        var updated = false
        for (i in currentExs.indices) {
            val ex = currentExs[i]
            if (ex.id == exerciseId || ex.exerciseId == exerciseId) {
                ex.progressionType = mappedProgression.displayName
                currentExs[i] = ex
                updated = true
            }
        }
        if (updated) {
            activeExercises.value = currentExs
            persistActiveSessionToRoom()
            Telemetry.log(
                TelemetryEventType.PROGRESSION_CHANGED,
                mapOf(
                    "exerciseId" to exerciseId,
                    "newProgression" to mappedProgression.name
                )
            )
        }
    } catch (e: Exception) {
        Telemetry.log(
            TelemetryEventType.ERROR,
            mapOf(
                "error" to (e.message ?: "Failed to update exercise progression"),
                "exerciseId" to exerciseId,
                "newProgression" to newProgression
            )
        )
    }
}

internal fun MainViewModel.deleteSetFromExerciseImpl(exerciseIndex: Int, setIndex: Int) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val currentSets = ex.sets.toMutableList()
        if (setIndex in currentSets.indices && currentSets.size > 1) {
            currentSets.removeAt(setIndex)
            val reindexedSets = currentSets.mapIndexed { index, s -> s.copy(index = index + 1) }
            currentExs[exerciseIndex] = ex.copy(sets = reindexedSets)
            activeExercises.value = currentExs
            persistActiveSessionToRoom()
            AudioSynth.playTickSound()
        }
    }
}

internal fun MainViewModel.addSetToExerciseImpl(exerciseIndex: Int) {
    val currentExs = activeExercises.value.toMutableList()
    if (exerciseIndex in currentExs.indices) {
        val ex = currentExs[exerciseIndex]
        val currentSets = ex.sets.toMutableList()
        val lastSet = currentSets.lastOrNull() ?: WorkoutSet("s_${UUID.randomUUID()}", 0, 10, 20f)
        val newSet = WorkoutSet(
            id = "set_${UUID.randomUUID()}",
            index = currentSets.size + 1,
            reps = lastSet.reps,
            weight = lastSet.weight,
            completed = false
        )
        currentSets.add(newSet)
        currentExs[exerciseIndex] = ex.copy(sets = currentSets)
        activeExercises.value = currentExs
        persistActiveSessionToRoom()
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.commitReorderedSessionExercisesImpl(newOrderedList: List<WorkoutExercise>) {
    if (newOrderedList.isEmpty()) return
    val currentActiveEx = activeExercises.value.getOrNull(currentExerciseIndex.value)
    val recalculatedList = TrainingEngine001.calculateLoadsForSession(
        exercises = newOrderedList,
        context = getApplication<Application>()
    )
    activeExercises.value = recalculatedList
    if (currentActiveEx != null) {
        val mappedIdx = recalculatedList.indexOfFirst { ex ->
            (currentActiveEx.id.isNotBlank() && ex.id == currentActiveEx.id) ||
                (ex.exerciseId == currentActiveEx.exerciseId && ex.name.equals(currentActiveEx.name, ignoreCase = true))
        }
        if (mappedIdx != -1) {
            currentExerciseIndex.value = mappedIdx
        }
    }
    persistActiveSessionToRoom()
    saveActiveSession()
    val msg = "Sequência alterada: cargas reajustadas para a nova curva de fadiga"
    fastSetWarningMessage.value = msg
    viewModelScope.launch {
        delay(3500)
        if (fastSetWarningMessage.value == msg) {
            fastSetWarningMessage.value = null
        }
    }
    try {
        Toast.makeText(getApplication<Application>(), msg, Toast.LENGTH_SHORT).show()
        AudioSynth.playTickSound()
    } catch (_: Exception) {}
}

internal fun MainViewModel.reorderActiveWorkoutExercisesImpl(fromIndex: Int, toIndex: Int) {
    val currentList = activeExercises.value.toMutableList()
    if (fromIndex in currentList.indices && toIndex in currentList.indices && fromIndex != toIndex) {
        val item = currentList.removeAt(fromIndex)
        currentList.add(toIndex, item)
        commitReorderedSessionExercises(currentList)
    }
}

internal fun MainViewModel.removeExerciseFromActiveWorkoutImpl(index: Int) {
    val currentList = activeExercises.value.toMutableList()
    if (index in currentList.indices) {
        currentList.removeAt(index)
        activeExercises.value = currentList
        persistActiveSessionToRoom()
        saveActiveSession()
        try {
            AudioSynth.playTickSound()
        } catch (_: Exception) {}
    }
}

internal fun MainViewModel.optimizeActiveWorkoutSequenceImpl() {
    val currentList = activeExercises.value.toMutableList()
    if (currentList.size <= 2) return

    val optimizedList = mutableListOf<WorkoutExercise>()

    var lastPlaced = currentList.removeAt(0)
    optimizedList.add(lastPlaced)

    while (currentList.isNotEmpty()) {
        val nextIndex = currentList.indexOfFirst {
            !it.category.trim().equals(lastPlaced.category.trim(), ignoreCase = true)
        }

        val chosen = if (nextIndex != -1) {
            currentList.removeAt(nextIndex)
        } else {
            currentList.removeAt(0)
        }
        optimizedList.add(chosen)
        lastPlaced = chosen
    }

    val originalExercises = activeWorkout.value?.let {
        try {
            JsonUtils.parseWorkoutExercises(it.exercisesJson)
        } catch (_: Exception) {
            null
        }
    } ?: emptyList()

    val updatedList = optimizedList.mapIndexed { idx, ex ->
        val isConsecutiveSameMuscle = idx > 0 && ex.category.trim().equals(optimizedList[idx - 1].category.trim(), ignoreCase = true)
        val historicalMax = getHistoricalMaxForExercise(ex.name).first

        val updatedSets = ex.sets.mapIndexed { setIdx, set ->
            val originalEx = originalExercises.find { it.exerciseId == ex.exerciseId || it.name.equals(ex.name, ignoreCase = true) }
            val originalSetWeight = originalEx?.sets?.getOrNull(setIdx)?.weight ?: set.weight
            val baselineWeight = if (historicalMax > 0f) historicalMax else originalSetWeight
            val newWeight = if (isConsecutiveSameMuscle) {
                baselineWeight * 0.9f
            } else {
                baselineWeight
            }
            val roundedWeight = (Math.round(newWeight * 10f) / 10f).toFloat()
            set.copy(weight = roundedWeight)
        }
        ex.copy(sets = updatedSets)
    }

    val recalculated = TrainingEngine001.calculateLoadsForSession(
        exercises = updatedList,
        context = getApplication<Application>()
    )
    activeExercises.value = recalculated
    persistActiveSessionToRoom()
    saveActiveSession()
    val msg = "Sequência alterada: cargas reajustadas para a nova curva de fadiga"
    fastSetWarningMessage.value = msg
    viewModelScope.launch {
        delay(3500)
        if (fastSetWarningMessage.value == msg) {
            fastSetWarningMessage.value = null
        }
    }
    try {
        Toast.makeText(getApplication<Application>(), msg, Toast.LENGTH_SHORT).show()
        AudioSynth.playTickSound()
    } catch (_: Exception) {}
}

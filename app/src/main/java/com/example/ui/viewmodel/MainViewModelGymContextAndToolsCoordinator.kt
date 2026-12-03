package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.Geocoder
import android.location.Location
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.example.constants.TemplatesAndExercises
import com.example.data.database.ExerciseSeeder
import com.example.data.model.CustomExerciseEntity
import com.example.data.model.Exercise
import com.example.data.model.GymEquipmentConfig
import com.example.data.model.GymExerciseRecord
import com.example.data.model.GymProfile
import com.example.data.model.GymSetRecord
import com.example.data.model.GymWorkoutSession
import com.example.data.model.UserProfileData
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.model.WorkoutProtocol
import com.example.data.repository.ExerciseHistoryRepository
import com.example.data.repository.GymHistoryRepository
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.engine.GymContextManager
import com.example.engine.HybridLoadCoachEngine
import com.example.engine.UserPreferences
import com.example.engine.WorkoutConstraints
import com.example.engine.WorkoutContext
import com.example.services.ai.AiPhysiologistAnalyzer
import com.example.services.ai.GeminiService
import com.example.services.ai.GymLoadAdjustment
import com.example.services.ai.UserFitnessContext
import com.example.services.recommendation.DecisionResult
import com.example.services.recommendation.RecommendationEngine
import com.example.utils.AudioSynth
import com.example.utils.DeveloperTools
import com.example.utils.JsonUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

internal fun mergeGymWorkoutSessionsImpl(
    repoSessions: List<GymWorkoutSession>,
    roomHistory: List<WorkoutHistoryEntry>
): List<GymWorkoutSession> {
    fun cleanGymTitle(raw: String): String =
        AiPhysiologistAnalyzer.normalizeGymWorkoutName(raw)

    val merged = repoSessions.map { s ->
        val cleaned = cleanGymTitle(s.workoutName)
        if (cleaned != s.workoutName) s.copy(workoutName = cleaned) else s
    }.toMutableList()

    for (entry in roomHistory) {
        val cleanedEntryName = cleanGymTitle(entry.workoutName)
        val alreadyExists = merged.any { s ->
            val cleanedExistingName = cleanGymTitle(s.workoutName)
            s.id == entry.id ||
                (cleanedExistingName.equals(cleanedEntryName, ignoreCase = true) &&
                    abs(s.date - entry.date) < 6 * 3600_000L)
        }
        if (!alreadyExists) {
            val parsedExs = try {
                JsonUtils.parseWorkoutExercises(entry.exercisesJson)
            } catch (_: Exception) {
                emptyList()
            }
            val actualCompletedSets = parsedExs.sumOf { ex -> ex.sets.count { it.completed } }
            val totalPlannedSets = parsedExs.sumOf { it.sets.size }
                .coerceAtLeast(actualCompletedSets.coerceAtLeast(entry.exercisesCompletedCount))
            merged.add(
                GymWorkoutSession(
                    id = entry.id,
                    date = entry.date,
                    workoutName = cleanedEntryName,
                    durationSeconds = entry.durationSeconds.toInt(),
                    totalVolumeKg = entry.totalWeight,
                    totalSets = totalPlannedSets,
                    completedSets = if (actualCompletedSets > 0) actualCompletedSets else entry.exercisesCompletedCount.coerceAtLeast(1),
                    exercises = parsedExs.map { ex ->
                        GymExerciseRecord(
                            name = ex.name,
                            equipment = ex.equipment,
                            category = ex.category,
                            sets = ex.sets.mapIndexed { sIdx, s ->
                                GymSetRecord(
                                    setIndex = sIdx + 1,
                                    weight = s.weight,
                                    reps = s.reps,
                                    completed = s.completed
                                )
                            },
                            notes = ex.notes
                        )
                    }
                )
            )
        }
    }
    return merged
        .sortedByDescending { it.date }
        .distinctBy { s ->
            "${cleanGymTitle(s.workoutName).lowercase(Locale.ROOT)}|${s.date / 3600_000L}"
        }
}

internal fun buildRecommendationDecisionImpl(
    prof: UserProfileData,
    hist: List<WorkoutHistoryEntry>,
    gym: GymProfile?
): DecisionResult {
    if (prof.nome.isBlank()) {
        return initialRecommendationDecisionPlaceholder()
    }
    val engine = RecommendationEngine()

    val exp = prof.nivelExperiencia.ifBlank { "Iniciante" }
    val dur = 60
    val obj = if (exp == "Iniciante") "Adaptação" else "Hipertrofia"
    val fatigue = if (hist.size > 8) 5.5 else 2.0
    val rec = if (hist.isNotEmpty()) 8.0 else 10.0
    val targetWeekly = prof.metaSemanal.coerceAtLeast(1)

    val context = WorkoutContext(
        durationMinutes = dur,
        objective = obj,
        gymProfile = gym,
        technique = "Linear",
        userPreferences = UserPreferences(
            level = exp,
            preferredFocus = obj
        ),
        experience = exp,
        availableTime = dur,
        fatigueLevel = fatigue,
        recoveryProfile = rec,
        injuredMuscles = emptyList(),
        constraints = WorkoutConstraints(
            busyGym = false,
            timeLimitMinutes = dur
        )
    )
    return engine.makeDecision(context, hist, targetWeekly)
}

internal fun initialRecommendationDecisionPlaceholder(): DecisionResult = DecisionResult(
    decision = "INITIAL_STATE",
    title = "INICIALIZANDO RECOMENDAÇÃO",
    description = "Carregando dados fisiológicos para formular a melhor decisão estratégica...",
    details = emptyList(),
    nextAction = "Por favor, aguarde.",
    suggestedSplit = "Carregando...",
    suggestedVolume = "Carregando...",
    suggestedIntensity = "Carregando..."
)

internal fun MainViewModel.saveGymSessionAiReportImpl(
    session: GymWorkoutSession,
    reportText: String,
    adjustmentsJson: String
) {
    viewModelScope.launch {
        val updated = session.copy(
            aiCoachReport = reportText,
            aiLoadAdjustmentsJson = adjustmentsJson
        )
        GymHistoryRepository.saveSession(getApplication<Application>(), updated)
    }
}

internal fun MainViewModel.applyAiLoadAdjustmentsToNextWorkoutImpl(
    workoutName: String,
    adjustments: List<GymLoadAdjustment>
) {
    if (adjustments.isEmpty()) return
    viewModelScope.launch {
        adjustments.forEach { adj ->
            ExerciseHistoryRepository.setAiLoadOverride(
                exerciseName = adj.exercicio,
                weightKg = adj.novaCargaSugeridaKg,
                targetReps = adj.metaReps
            )
        }
        ExerciseHistoryRepository.clearCache()

        val currentWorkouts = workouts.value
        for (workout in currentWorkouts) {
            val parsedExs = try {
                JsonUtils.parseWorkoutExercises(workout.exercisesJson)
            } catch (_: Exception) {
                emptyList()
            }
            if (parsedExs.isEmpty()) continue

            var modified = false
            val updatedExs = parsedExs.map { ex ->
                val matchAdj = adjustments.find { adj ->
                    adj.exercicio.trim().equals(ex.name.trim(), ignoreCase = true) ||
                        ex.name.contains(adj.exercicio, ignoreCase = true) ||
                        adj.exercicio.contains(ex.name, ignoreCase = true)
                }
                if (matchAdj != null && matchAdj.novaCargaSugeridaKg > 0f) {
                    modified = true
                    val updatedSets = ex.sets.map { s ->
                        s.copy(
                            weight = matchAdj.novaCargaSugeridaKg,
                            reps = if (matchAdj.metaReps > 0) matchAdj.metaReps else s.reps
                        )
                    }
                    ex.copy(sets = updatedSets)
                } else {
                    ex
                }
            }
            if (modified) {
                val updatedWorkout = workout.copy(
                    exercisesJson = JsonUtils.serializeWorkoutExercises(updatedExs)
                )
                repository.createWorkout(updatedWorkout)
            }
        }
        homeRecommendationVersion.value++
    }
}

internal fun MainViewModel.selectGymProfileImpl(profile: GymProfile?) {
    activeGymProfile.value = profile
    if (profile != null) {
        sharedPrefs.edit().putString("active_gym_profile_id", profile.id).apply()
    } else {
        sharedPrefs.edit().remove("active_gym_profile_id").apply()
    }
    GymContextManager.saveActiveGym(getApplication<Application>(), profile)
}

internal fun MainViewModel.saveGymProfileFromSessionImpl(
    name: String,
    lat: Double?,
    lng: Double?,
    usedExercisesIds: List<String>
) {
    viewModelScope.launch {
        val id = UUID.randomUUID().toString()
        val profile = GymProfile(
            id = id,
            name = name,
            latitude = lat,
            longitude = lng,
            availableExercisesIds = usedExercisesIds,
            unavailableExercisesIds = emptyList()
        )
        db.gymProfileDao().insertGymProfile(profile)
        selectGymProfile(profile)
    }
}

internal fun MainViewModel.deleteGymProfileImpl(id: String) {
    viewModelScope.launch {
        db.gymProfileDao().deleteGymProfileById(id)
        if (activeGymProfile.value?.id == id) {
            val remaining = db.gymProfileDao().getAllGymProfiles().first().filter { it.id != id }
            selectGymProfile(remaining.firstOrNull())
        }
    }
}

internal fun MainViewModel.updateGymProfileImpl(profile: GymProfile) {
    viewModelScope.launch {
        db.gymProfileDao().insertGymProfile(profile)
        if (activeGymProfile.value?.id == profile.id || activeGymProfile.value == null) {
            selectGymProfile(profile)
        }
    }
}

@SuppressLint("MissingPermission")
internal fun MainViewModel.checkNearbyGymProfileImpl(context: Context, onResult: (GymProfile?) -> Unit) {
    try {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            onResult(null)
            return
        }

        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_LOW_POWER,
            null
        ).addOnSuccessListener { location: Location? ->
            if (location != null) {
                val lat = location.latitude
                val lng = location.longitude
                val nearby = gymProfiles.value.firstOrNull { profile ->
                    if (profile.latitude != null && profile.longitude != null) {
                        val results = FloatArray(1)
                        Location.distanceBetween(lat, lng, profile.latitude, profile.longitude, results)
                        results[0] < 500f
                    } else {
                        false
                    }
                }
                onResult(nearby)
            } else {
                onResult(null)
            }
        }.addOnFailureListener {
            onResult(null)
        }
    } catch (_: Exception) {
        onResult(null)
    }
}

@SuppressLint("MissingPermission")
internal fun getCurrentLocationImpl(context: Context, onResult: (Double?, Double?) -> Unit) {
    try {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            onResult(null, null)
            return
        }

        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_LOW_POWER,
            null
        ).addOnSuccessListener { location: Location? ->
            if (location != null) {
                onResult(location.latitude, location.longitude)
            } else {
                onResult(null, null)
            }
        }.addOnFailureListener {
            onResult(null, null)
        }
    } catch (_: Exception) {
        onResult(null, null)
    }
}

internal fun MainViewModel.getNeighborhoodFromLocationImpl(
    context: Context,
    latitude: Double,
    longitude: Double,
    onResult: (String?) -> Unit
) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(latitude, longitude, 1)
            val address = addresses?.firstOrNull()
            val neighborhood = address?.subLocality ?: address?.subAdminArea
            withContext(Dispatchers.Main) {
                onResult(neighborhood)
            }
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                onResult(null)
            }
        }
    }
}

internal fun MainViewModel.loadGymConfigsImpl() {
    try {
        val sharedPref = (getApplication<Application>() as Context).getSharedPreferences("gym_profile_prefs", Context.MODE_PRIVATE)
        val json = sharedPref.getString("gym_configs_json", "") ?: ""
        if (json.isNotEmpty()) {
            val type = Types.newParameterizedType(List::class.java, GymEquipmentConfig::class.java)
            val adapter = JsonUtils.moshi.adapter<List<GymEquipmentConfig>>(type)
            val list = adapter.fromJson(json) ?: emptyList()
            _gymConfigs.value = list.associateBy { it.equipmentName }
        }
        val prompted = sharedPref.getStringSet("prompted_exercises", emptySet()) ?: emptySet()
        _promptedExercises.value = prompted.toSet()
    } catch (e: Exception) {
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to load gym configs", e)
    }
}

internal fun MainViewModel.saveGymConfigImpl(exerciseName: String, load: Float) {
    try {
        val currentGym = userProfile.value.localTreino.ifBlank { "Minha Academia" }
        val newConfig = GymEquipmentConfig(
            gymName = currentGym,
            equipmentName = exerciseName,
            defaultLoad = load,
            initialLoad = load,
            increment = 2.5f,
            barWeight = 0f,
            notes = "Salvo automaticamente como padrão da academia: $currentGym"
        )
        val updatedMap = _gymConfigs.value.toMutableMap()
        updatedMap[exerciseName] = newConfig
        _gymConfigs.value = updatedMap

        val sharedPref = (getApplication<Application>() as Context).getSharedPreferences("gym_profile_prefs", Context.MODE_PRIVATE)
        val type = Types.newParameterizedType(List::class.java, GymEquipmentConfig::class.java)
        val adapter = JsonUtils.moshi.adapter<List<GymEquipmentConfig>>(type)
        val json = adapter.toJson(updatedMap.values.toList())
        sharedPref.edit().putString("gym_configs_json", json).apply()
        android.util.Log.d("MAX_PERFORMANCE_DEBUG", "Gym config saved successfully for $exerciseName: $load kg")
    } catch (e: Exception) {
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to save gym config", e)
    }
}

internal fun MainViewModel.dismissGymConfigPromptImpl(exerciseName: String) {
    try {
        val updatedSet = _promptedExercises.value.toMutableSet()
        updatedSet.add(exerciseName)
        _promptedExercises.value = updatedSet

        val sharedPref = (getApplication<Application>() as Context).getSharedPreferences("gym_profile_prefs", Context.MODE_PRIVATE)
        sharedPref.edit().putStringSet("prompted_exercises", updatedSet).apply()
        activeGymPrompt.value = null
    } catch (e: Exception) {
        android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Failed to dismiss gym config prompt", e)
    }
}

internal fun MainViewModel.deleteGymWorkoutSessionImpl(sessionId: String) {
    viewModelScope.launch {
        val targetSession = gymWorkoutSessions.value.find { it.id == sessionId }
        GymHistoryRepository.deleteSession(getApplication<Application>(), sessionId)
        repository.deleteHistoryEntry(sessionId)
        if (targetSession != null) {
            val matchingEntries = history.value.filter { entry ->
                entry.id == sessionId ||
                    (entry.workoutName.equals(targetSession.workoutName, ignoreCase = true) &&
                        abs(entry.date - targetSession.date) < 60_000L)
            }
            matchingEntries.forEach { entry ->
                repository.deleteHistoryEntry(entry.id)
            }
        }
        ExerciseHistoryRepository.clearCache()
        homeRecommendationVersion.value++
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.resetAndClearAllHistoryImpl() {
    viewModelScope.launch {
        GymHistoryRepository.clearAllSessions(getApplication<Application>())
        repository.clearHistory()
        ExerciseHistoryRepository.clearCache()
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.triggerManualSyncImpl() {
    viewModelScope.launch {
        if (isSyncing.value) return@launch
        isSyncing.value = true
        syncStatusMessage.value = "Sincronizando pendências com a nuvem..."

        val success = repository.syncPendingActions()

        if (success) {
            syncStatusMessage.value = "Sincronização concluída com sucesso!"
            AudioSynth.playChimeSound()
        } else {
            syncStatusMessage.value = "Erro ao sincronizar. Tente mais tarde."
            AudioSynth.playTickSound()
        }

        delay(2500)
        syncStatusMessage.value = null
        isSyncing.value = false
    }
}

internal fun MainViewModel.createAndSaveCustomWorkoutImpl(
    name: String,
    description: String,
    selectedExercises: List<Exercise>
) {
    viewModelScope.launch {
        val workoutExs = selectedExercises.map { ex ->
            WorkoutExercise(
                id = "ex_${UUID.randomUUID()}",
                exerciseId = ex.id,
                name = ex.name,
                category = ex.category,
                sets = TemplatesAndExercises.createDefaultSets(ex.id, 3, 10, 20f),
                restTimeSeconds = 60,
                progressionType = "Linear"
            )
        }

        val json = JsonUtils.serializeWorkoutExercises(workoutExs)

        val newWorkout = Workout(
            id = "workout_${UUID.randomUUID()}",
            templateId = null,
            name = name,
            description = description,
            exercisesJson = json
        )

        repository.createWorkout(newWorkout)
        activeScreen.value = AppScreen.WORKOUTS
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.saveAndStartProtocolImpl(protocol: WorkoutProtocol) {
    viewModelScope.launch {
        val workout = WorkoutProtocolsRepository.convertProtocolToWorkout(protocol)
        repository.createWorkout(workout)
        _preferredWorkoutId.value = workout.id
        startWorkoutSession(workout)
    }
}

internal fun MainViewModel.importAiWorkoutImpl(aiText: String) {
    viewModelScope.launch {
        val allExs = TemplatesAndExercises.ALL_EXERCISES
        val foundExs = mutableListOf<Exercise>()
        val lines = aiText.lines()
        for (line in lines) {
            val matched = allExs.firstOrNull { ex ->
                val cleanExName = ex.name.lowercase().trim()
                line.lowercase().contains(cleanExName) || cleanExName.contains(line.lowercase().trim())
            }
            if (matched != null && !foundExs.any { it.id == matched.id }) {
                foundExs.add(matched)
            }
        }

        if (foundExs.isEmpty()) {
            for (ex in allExs) {
                if (aiText.lowercase().contains(ex.name.lowercase())) {
                    foundExs.add(ex)
                }
            }
        }

        if (foundExs.isEmpty()) {
            val lowerText = aiText.lowercase()
            val defaultCategory = when {
                lowerText.contains("perna") || lowerText.contains("agachamento") -> "Pernas"
                lowerText.contains("peito") || lowerText.contains("supino") -> "Peito"
                lowerText.contains("costas") || lowerText.contains("puxador") -> "Costas"
                lowerText.contains("ombro") || lowerText.contains("elevação") -> "Ombros"
                lowerText.contains("braço") || lowerText.contains("bíceps") || lowerText.contains("tríceps") -> "Bíceps"
                else -> "Peito"
            }
            foundExs.addAll(allExs.filter { it.category == defaultCategory }.take(4))
        }

        val name = "Treino IA - " + when {
            aiText.lowercase().contains("perna") || aiText.lowercase().contains("legs") -> "Pernas"
            aiText.lowercase().contains("peito") || aiText.lowercase().contains("push") -> "Peito e Ombros"
            aiText.lowercase().contains("costas") || aiText.lowercase().contains("pull") -> "Costas e Bíceps"
            aiText.lowercase().contains("ombro") -> "Ombros"
            aiText.lowercase().contains("braço") -> "Braços"
            else -> "Personalizado"
        }

        val description = "Treino gerado pelo Coach IA."
        createAndSaveCustomWorkout(name, description, foundExs)
    }
}

internal fun MainViewModel.toggleExerciseFavoriteImpl(id: String) {
    val current = favoriteExercisesIds.value.toMutableSet()
    if (current.contains(id)) {
        current.remove(id)
    } else {
        current.add(id)
    }
    favoriteExercisesIds.value = current
    sharedPrefs.edit().putStringSet("favorites", current).apply()
    AudioSynth.playTickSound()
}

internal fun MainViewModel.addNewCustomExerciseImpl(
    name: String,
    category: String,
    description: String,
    difficulty: String
) {
    viewModelScope.launch {
        val entity = CustomExerciseEntity(
            id = "custom_${UUID.randomUUID()}",
            name = name,
            category = category,
            description = description,
            difficulty = difficulty
        )
        repository.addCustomExercise(entity)
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.checkAiCreditsResetImpl() {
    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val savedDate = sharedPrefs.getString("ai_last_date", "")

    if (savedDate != todayStr) {
        sharedPrefs.edit()
            .putString("ai_last_date", todayStr)
            .putInt("ai_queries_today", 0)
            .apply()
        aiQueriesToday.value = 0
    } else {
        aiQueriesToday.value = sharedPrefs.getInt("ai_queries_today", 0)
    }

    loadFavoritesFromPrefs()
}

internal fun MainViewModel.queryAiCoachImpl(prompt: String) {
    viewModelScope.launch {
        checkAiCreditsResetImpl()

        if (aiQueriesToday.value >= 2) {
            aiCoachResponse.value = "Aviso: Limite diário de 2 consultas excedido! Volte amanhã para mais dicas do Coach de IA."
            AudioSynth.playTickSound()
            return@launch
        }

        isAiLoading.value = true
        aiCoachResponse.value = "Carregando conselho do Coach IA..."

        val profile = userProfile.value
        val recentHist = history.value
        val currentRecovery = recoveryList.value
        val recentCard = cardioSessions.value
        val bioHistory = getBioimpedanceHistory(profile.bioimpedanciaHistoricoJson)

        val fitnessContext = UserFitnessContext(
            profile = profile,
            recentHistory = recentHist,
            recoveryList = currentRecovery,
            bioimpedanceHistory = bioHistory,
            recentCardio = recentCard
        )

        val response = GeminiService.generateExerciseSuggestion(prompt, fitnessContext)

        val newQueriesCount = aiQueriesToday.value + 1
        sharedPrefs.edit().putInt("ai_queries_today", newQueriesCount).apply()
        aiQueriesToday.value = newQueriesCount

        aiCoachResponse.value = response
        isAiLoading.value = false
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.devResetEnvironmentImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.resetEnvironment(db, getApplication<Application>())
    }
}

internal fun MainViewModel.devSeedExercisesImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        ExerciseSeeder.seedExercises(db)
    }
}

internal fun MainViewModel.devGenerateHistoryImpl(months: Int) {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.generateHistory(db, months)
    }
}

internal fun MainViewModel.devGenerateSessionsImpl(count: Int) {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.generateHistory(db, 12, count)
    }
}

internal fun MainViewModel.devInsertFakeBioimpedanceImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.insertFakeBioimpedance(db)
    }
}

internal fun MainViewModel.devInsertFakeCardioImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.insertFakeCardio(db)
    }
}

internal fun MainViewModel.devSimulateLowRecoveryImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.simulateLowRecovery(db)
    }
}

internal fun MainViewModel.devUnlockAllTrophiesImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.unlockAllTrophies(db)
    }
}

internal fun MainViewModel.devCreateWorkoutRoutineImpl(type: String) {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.createWorkoutRoutine(db, type)
    }
}

internal fun MainViewModel.devClearWorkoutsImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.clearWorkouts(db)
    }
}

internal fun MainViewModel.devClearBioimpedanceImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.clearBioimpedance(db)
    }
}

internal fun MainViewModel.devClearRecoveryImpl() {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        DeveloperTools.clearRecovery(db)
    }
}

internal fun MainViewModel.devImportAuthorHistoryImpl(onResult: (Int) -> Unit) {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        val inserted = withContext(Dispatchers.IO) {
            DeveloperTools.importAuthorHistory(db)
        }
        onResult(inserted)
    }
}

internal fun MainViewModel.devAddDefaultTafUpcomingEventImpl(): Boolean {
    if (!com.example.BuildConfig.DEBUG) return false
    val defaultTaf = HybridLoadCoachEngine.buildDefaultTafUpcomingEvent()
    if (_upcomingRaces.value.any { it.id == defaultTaf.id }) {
        return false
    }
    saveUpcomingRaceEvent(defaultTaf)
    return true
}

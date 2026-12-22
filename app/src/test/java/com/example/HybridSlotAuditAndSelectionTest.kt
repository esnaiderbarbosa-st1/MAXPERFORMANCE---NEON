package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.constants.TemplatesAndExercises
import com.example.data.database.AppDatabase
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.model.WorkoutSet
import com.example.data.repository.ExerciseHistoryRepository
import com.example.data.repository.GymHistoryRepository
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.services.WorkoutForegroundService
import com.example.services.WorkoutServiceState
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkoutFlowState
import com.example.utils.CrashLog
import com.example.utils.JsonUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HybridSlotAuditAndSelectionTest {

    private lateinit var app: Application
    private lateinit var appPrefs: SharedPreferences
    private lateinit var gymHistoryPrefs: SharedPreferences
    private val activeStores = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()

        appPrefs = app.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE)
        appPrefs.edit().clear().commit()

        gymHistoryPrefs = app.getSharedPreferences(GymHistoryRepository.PREFS_NAME, Context.MODE_PRIVATE)
        gymHistoryPrefs.edit().clear().commit()
        GymHistoryRepository.resetForTesting()

        ExerciseHistoryRepository.clearCache()
        ExerciseHistoryRepository.clearAiOverrides()

        val appDb = AppDatabase.getDatabase(app)
        appDb.workoutSessionDao().clearAll()
        appDb.historyDao().clearAllHistory()
        appDb.runningSessionDao().clearAllRunningSessions()

        resetServiceSingleton()
    }

    @After
    fun tearDown() = runBlocking {
        activeStores.forEach { runCatching { it.clear() } }
        activeStores.clear()

        appPrefs.edit().clear().commit()
        gymHistoryPrefs.edit().clear().commit()
        GymHistoryRepository.resetForTesting()

        ExerciseHistoryRepository.clearCache()
        ExerciseHistoryRepository.clearAiOverrides()

        val appDb = AppDatabase.getDatabase(app)
        appDb.workoutSessionDao().clearAll()
        appDb.historyDao().clearAllHistory()
        appDb.runningSessionDao().clearAllRunningSessions()

        resetServiceSingleton()
    }

    private fun resetServiceSingleton() {
        WorkoutForegroundService.isServiceRunning = false
        WorkoutForegroundService.isWorkoutActive = false
        WorkoutServiceState.clearWorkoutClock()
        WorkoutServiceState.resetTimers()
        WorkoutServiceState.workoutDurationSeconds.value = 0L
    }

    private fun createMainViewModel(): MainViewModel {
        val store = ViewModelStore()
        activeStores.add(store)
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[MainViewModel::class.java]
    }

    private suspend fun awaitCondition(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                delay(20L)
            }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun audit_allProtocolsTemplatesAndCatalogHaveZeroIncompatibleHybridSlots() {
        val allowedSingleMachineSlashNames = setOf(
            "V-Squat / Agachamento V (Total Health)",
            "Terra Romeno na Máquina Articulada (Booty Builder Reverse Lunge / Plate-Loaded)"
        )

        TemplatesAndExercises.BASE_EXERCISES.forEach { catalogEx ->
            if (catalogEx.name !in allowedSingleMachineSlashNames) {
                assertFalse(
                    "Catalog exercise must not have dual slash slot: ${catalogEx.name}",
                    catalogEx.name.contains("/")
                )
            }
        }

        TemplatesAndExercises.PRE_MADE_TEMPLATES.forEach { template ->
            val exercises = JsonUtils.parseWorkoutExercises(template.exercisesJson)
            exercises.forEach { ex ->
                if (ex.name !in allowedSingleMachineSlashNames) {
                    assertFalse(
                        "Template ${template.id} has composite slash name: ${ex.name}",
                        ex.name.contains("/")
                    )
                }
                assertFalse(
                    "Template ${template.id} has slash in alternatives: ${ex.alternatives}",
                    ex.alternatives?.contains("/") == true
                )
            }
        }

        WorkoutProtocolsRepository.ALL_PROTOCOLS.forEach { protocol ->
            protocol.exercises.forEach { ex ->
                assertFalse(
                    "Protocol ${protocol.id} has composite slash name: ${ex.name}",
                    ex.name.contains(" / ")
                )
                assertFalse(
                    "Protocol ${protocol.id} has slash in alternatives: ${ex.alternatives}",
                    ex.alternatives?.contains("/") == true
                )
                assertFalse(
                    "Protocol ${protocol.id} has mixed rep/time prescription: ${ex.reps}",
                    ex.reps.contains("/")
                )

                val altOptions = WorkoutProtocolsRepository.parseAlternativeOptions(ex.alternatives)
                val allNames = listOf(ex.name) + altOptions

                // Ensure antagonistic muscle-group clashes do not coexist in a single slot
                val hasTriceps = allNames.any { it.contains("Tríceps", ignoreCase = true) || it.contains("Supino Fechado", ignoreCase = true) }
                val hasBiceps = allNames.any { it.contains("Rosca", ignoreCase = true) }
                assertFalse("Slot ${ex.name} mixes triceps and biceps", hasTriceps && hasBiceps)

                val hasShrug = allNames.any { it.contains("Encolhimento", ignoreCase = true) }
                val hasFacePull = allNames.any { it.contains("Face Pull", ignoreCase = true) }
                assertFalse("Slot ${ex.name} mixes trap shrug and face pull", hasShrug && hasFacePull)

                if (protocol.category != "MOBILIDADE") {
                    assertNotNull(
                        "Primary option '${ex.name}' in ${protocol.id} must resolve to catalog",
                        WorkoutProtocolsRepository.resolveCatalogExercise(ex.name)
                    )
                    altOptions.forEach { alt ->
                        assertNotNull(
                            "Alternative option '$alt' in ${protocol.id} must resolve to catalog",
                            WorkoutProtocolsRepository.resolveCatalogExercise(alt)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun selectExerciseAlternative_updatesIdentityLoadsAndIsolatesHistory() = runBlocking {
        val db = AppDatabase.getDatabase(app)
        val now = System.currentTimeMillis() - 3L * 24L * 60L * 60L * 1000L

        val mesaEx = WorkoutExercise(
            id = "h_mesa_1",
            exerciseId = "pernas_12",
            name = "Mesa Flexora",
            category = "Pernas",
            equipment = "Máquina",
            progressionType = "Linear",
            sets = listOf(
                WorkoutSet("s1", 1, reps = 10, weight = 40f, completed = true),
                WorkoutSet("s2", 2, reps = 10, weight = 40f, completed = true),
                WorkoutSet("s3", 3, reps = 10, weight = 40f, completed = true)
            )
        )
        val cadeiraEx = WorkoutExercise(
            id = "h_cadeira_1",
            exerciseId = "pernas_18",
            name = "Cadeira Flexora",
            category = "Pernas",
            equipment = "Máquina",
            progressionType = "Linear",
            sets = listOf(
                WorkoutSet("s1", 1, reps = 12, weight = 60f, completed = true),
                WorkoutSet("s2", 2, reps = 12, weight = 60f, completed = true),
                WorkoutSet("s3", 3, reps = 12, weight = 60f, completed = true)
            )
        )
        db.historyDao().insertHistoryEntry(
            WorkoutHistoryEntry(
                id = "hist_iso_1",
                workoutId = "w_iso_1",
                workoutName = "Lower Anterior",
                date = now,
                durationSeconds = 1800L,
                totalWeight = 3360f,
                exercisesCompletedCount = 2,
                exercisesJson = JsonUtils.serializeWorkoutExercises(listOf(mesaEx, cadeiraEx))
            )
        )

        val vm = createMainViewModel()
        awaitCondition { vm.isSessionRecoveryCompleted() && vm.history.value.isNotEmpty() }

        val pplProtocol = WorkoutProtocolsRepository.ALL_PROTOCOLS.first { it.id == "protocol_ppl_sup_inf" }
        val pplWorkout = WorkoutProtocolsRepository.convertProtocolToWorkout(pplProtocol)
        vm.startWorkoutSession(pplWorkout)
        awaitCondition { vm.isPreSessionActive.value && vm.activeExercises.value.isNotEmpty() }

        val flexoraIdx = vm.activeExercises.value.indexOfFirst { it.name == "Mesa Flexora" }
        assertTrue("PPL protocol must contain Mesa Flexora slot", flexoraIdx >= 0)
        val initialSlot = vm.activeExercises.value[flexoraIdx]
        val initialMesaWeight = initialSlot.sets.first().weight
        assertTrue("Initial weight should reflect Mesa Flexora (40-45kg), got $initialMesaWeight", initialMesaWeight in 40f..45f)

        // Explicitly switch option to Cadeira Flexora
        vm.selectExerciseAlternative(flexoraIdx, "Cadeira Flexora")
        awaitCondition {
            vm.activeExercises.value.getOrNull(flexoraIdx)?.name == "Cadeira Flexora"
        }

        val updatedSlot = vm.activeExercises.value[flexoraIdx]
        assertEquals("Cadeira Flexora", updatedSlot.name)
        assertEquals("pernas_18", updatedSlot.exerciseId)
        assertEquals("Máquina", updatedSlot.equipment)
        assertEquals("ou Mesa Flexora", updatedSlot.alternatives)
        assertFalse(updatedSlot.name.contains("/"))
        val updatedWeight = updatedSlot.sets.first().weight
        assertTrue("Updated weight should reflect Cadeira Flexora (>= 60kg), got $updatedWeight", updatedWeight >= 60f)

        // Confirm session and complete all sets for Cadeira Flexora
        vm.confirmAndStartWorkout()
        awaitCondition { vm.workoutFlowState.value == WorkoutFlowState.Running && vm.currentSessionId.value != null }

        for (setIdx in updatedSlot.sets.indices) {
            if (setIdx > 0) delay(550L)
            vm.toggleSetCompletion(flexoraIdx, setIdx)
        }
        awaitCondition {
            vm.activeExercises.value[flexoraIdx].sets.all { it.completed }
        }

        vm.finishActiveWorkout(isEarly = true)
        awaitCondition { vm.activeScreen.value == AppScreen.CONCLUIDO }

        // Verify Room history records ONLY Cadeira Flexora from this session and keeps Mesa Flexora uncontaminated at 40kg
        val allHistory = db.historyDao().getAllHistory().first()
        val latestEntry = allHistory.maxByOrNull { it.date }!!
        val loggedExercises = JsonUtils.parseWorkoutExercises(latestEntry.exercisesJson)
            .filter { ex -> ex.sets.any { it.completed } }

        assertEquals(1, loggedExercises.size)
        assertEquals("Cadeira Flexora", loggedExercises.first().name)
        assertTrue(loggedExercises.none { it.name == "Mesa Flexora" })

        val mesaMaxAfter = vm.getHistoricalMaxForExercise("Mesa Flexora").first
        assertEquals(40f, mesaMaxAfter, 0.01f)

        val latestGymSession = GymHistoryRepository.sessions.value.maxByOrNull { it.date }!!
        assertTrue(latestGymSession.exercises.any { it.name == "Cadeira Flexora" })
        assertTrue(latestGymSession.exercises.none { it.name == "Mesa Flexora" })
    }

    @Test
    fun selectExerciseAlternative_midExercisePreservesCompletedSetsUnderPreviousOption() = runBlocking {
        val vm = createMainViewModel()
        awaitCondition { vm.isSessionRecoveryCompleted() }

        val pplProtocol = WorkoutProtocolsRepository.ALL_PROTOCOLS.first { it.id == "protocol_ppl_sup_inf" }
        vm.startWorkoutSession(WorkoutProtocolsRepository.convertProtocolToWorkout(pplProtocol))
        awaitCondition { vm.isPreSessionActive.value && vm.activeExercises.value.isNotEmpty() }

        val trapIdx = vm.activeExercises.value.indexOfFirst { it.name == "Encolhimento Halteres" }
        assertTrue("PPL protocol must contain dumbbell shrug slot", trapIdx >= 0)

        vm.confirmAndStartWorkout()
        awaitCondition { vm.workoutFlowState.value == WorkoutFlowState.Running }

        // Complete Set 0 under the initial option
        vm.toggleSetCompletion(trapIdx, 0)
        awaitCondition { vm.activeExercises.value[trapIdx].sets.first().completed }

        // Switch mid-exercise to barbell shrug
        vm.selectExerciseAlternative(trapIdx, "Encolhimento com Barra")
        awaitCondition {
            vm.activeExercises.value.any { it.name == "Encolhimento com Barra" }
        }

        val currentExercises = vm.activeExercises.value
        val preservedCompletedEx = currentExercises.firstOrNull {
            it.name == "Encolhimento Halteres"
        }
        val activeSwitchedEx = currentExercises.firstOrNull {
            it.name == "Encolhimento com Barra"
        }

        assertNotNull("Completed set under original option must stay preserved", preservedCompletedEx)
        assertNotNull("Switched option must be present for remaining sets", activeSwitchedEx)
        assertEquals(1, preservedCompletedEx!!.sets.size)
        assertTrue(preservedCompletedEx.sets.all { it.completed })
        assertEquals("trapezio_3", activeSwitchedEx!!.exerciseId)
        assertTrue(activeSwitchedEx.sets.none { it.completed })
    }

    @Test
    fun commitReorderedSessionExercises_preservesExplicitlySelectedOptionAndLoads() = runBlocking {
        val vm = createMainViewModel()
        awaitCondition { vm.isSessionRecoveryCompleted() }

        val fbA = WorkoutProtocolsRepository.ALL_PROTOCOLS.first { it.id == "protocol_fb_a" }
        vm.startWorkoutSession(WorkoutProtocolsRepository.convertProtocolToWorkout(fbA))
        awaitCondition { vm.isPreSessionActive.value && vm.activeExercises.value.size >= 3 }

        val squatIdx = 0
        assertEquals("Agachamento Livre com Barra", vm.activeExercises.value[squatIdx].name)

        vm.selectExerciseAlternative(squatIdx, "Leg Press 45")
        awaitCondition { vm.activeExercises.value[squatIdx].name == "Leg Press 45" }
        val legPressBaseWeight = vm.activeExercises.value[squatIdx].sets.first().baseWeight

        val beforeReorder = vm.activeExercises.value
        val reordered = listOf(beforeReorder[1], beforeReorder[0]) + beforeReorder.drop(2)
        vm.commitReorderedSessionExercises(reordered)

        awaitCondition { vm.activeExercises.value[1].name == "Leg Press 45" }
        val moved = vm.activeExercises.value[1]
        assertEquals("Leg Press 45", moved.name)
        assertEquals("pernas_2", moved.exerciseId)
        assertEquals("Máquina", moved.equipment)
        assertEquals("ou Agachamento Livre com Barra, Agachamento no Smith", moved.alternatives)
        assertEquals(legPressBaseWeight ?: 0f, moved.sets.first().baseWeight ?: 0f, 0.01f)
        assertTrue(moved.sets.first().weight > 0f)
    }

    @Test
    fun legacyCompositeSlashHistory_doesNotPolluteIndividualExerciseLookup() {
        val legacyCompositeEx = WorkoutExercise(
            id = "legacy_composite",
            exerciseId = "legacy_stiff_flexora",
            name = "Stiff / Mesa Flexora",
            category = "Pernas",
            equipment = "Barra",
            progressionType = "Linear",
            sets = listOf(
                WorkoutSet("s1", 1, reps = 10, weight = 90f, completed = true),
                WorkoutSet("s2", 2, reps = 10, weight = 90f, completed = true)
            )
        )
        val legacyEntry = WorkoutHistoryEntry(
            id = "hist_legacy_1",
            workoutId = "w_legacy",
            workoutName = "PPL Antigo",
            date = 1_700_000_000_000L,
            durationSeconds = 2000L,
            totalWeight = 1800f,
            exercisesCompletedCount = 1,
            exercisesJson = JsonUtils.serializeWorkoutExercises(listOf(legacyCompositeEx))
        )

        val matched = ExerciseHistoryRepository.getValidSessionsForExercise(
            history = listOf(legacyEntry),
            exerciseNameOrId = "Mesa Flexora"
        )
        assertTrue("Legacy composite '/' entry must not match Mesa Flexora", matched.isEmpty())

        val suggestion = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = listOf(legacyEntry),
            exerciseNameOrId = "Mesa Flexora",
            equipment = "Máquina",
            targetReps = 12
        )
        assertEquals(
            "Suggestion must not use 90kg from legacy composite '/' entry",
            0f,
            suggestion.previousWeightKg,
            0.01f
        )
        assertTrue(
            "Suggested weight must be well below 90kg composite load",
            suggestion.suggestedWeightKg < 90f
        )
    }

    @Test
    fun selectExerciseAlternative_switchesCleanlyBetweenTempoAndReps() = runBlocking {
        val vm = createMainViewModel()
        awaitCondition { vm.isSessionRecoveryCompleted() }

        val tempoSlot = WorkoutExercise(
            id = "ex_tempo_to_reps",
            exerciseId = "abdominais_3",
            name = "Prancha Isométrica",
            category = "Abdominais",
            equipment = "Peso Corporal",
            executionType = "TEMPO",
            repRange = "30-45s",
            targetDurationSeconds = 45,
            alternatives = "ou Crunch na Máquina",
            restTimeSeconds = 45,
            sets = listOf(
                WorkoutSet("s_t1", 1, reps = 0, weight = 0f, completed = false, targetRepRange = "30-45s", durationSeconds = 45),
                WorkoutSet("s_t2", 2, reps = 0, weight = 0f, completed = false, targetRepRange = "30-45s", durationSeconds = 45)
            )
        )
        val repsSlot = WorkoutExercise(
            id = "ex_reps_to_tempo",
            exerciseId = "abdominais_6",
            name = "Crunch na Máquina",
            category = "Abdominais",
            equipment = "Máquina",
            executionType = "REPS",
            repRange = "10-15",
            minReps = 10,
            maxReps = 15,
            targetDurationSeconds = null,
            alternatives = "ou Prancha Isométrica, Prancha Lateral",
            restTimeSeconds = 60,
            sets = listOf(
                WorkoutSet("s_r1", 1, reps = 12, weight = 30f, completed = false, targetRepRange = "10-15", durationSeconds = null),
                WorkoutSet("s_r2", 2, reps = 12, weight = 30f, completed = false, targetRepRange = "10-15", durationSeconds = null)
            )
        )
        val repsNoTargetDurationSlot = WorkoutExercise(
            id = "ex_reps_to_tempo_fallback",
            exerciseId = "abdominais_2",
            name = "Elevação de Pernas Suspenso",
            category = "Abdominais",
            equipment = "Peso Corporal",
            executionType = "REPS",
            repRange = "10-15",
            targetDurationSeconds = null,
            alternatives = "ou Isometria Customizada",
            restTimeSeconds = 60,
            sets = listOf(
                WorkoutSet("s_rf1", 1, reps = 12, weight = 0f, completed = false, durationSeconds = null)
            )
        )

        val workout = Workout(
            id = "w_tempo_reps_switch",
            name = "Teste Alternância Tempo e Reps",
            exercisesJson = JsonUtils.serializeWorkoutExercises(listOf(tempoSlot, repsSlot, repsNoTargetDurationSlot))
        )

        vm.startWorkoutSession(workout, forceStart = true)
        awaitCondition { vm.isPreSessionActive.value && vm.activeExercises.value.size == 3 }
        vm.confirmAndStartWorkout()
        awaitCondition { vm.workoutFlowState.value == WorkoutFlowState.Running }

        // 1) TEMPO -> REPS mid-exercise: Set 0 stays under Prancha Isométrica (TEMPO), remaining set switches to Crunch na Máquina (REPS)
        vm.toggleSetCompletion(0, 0)
        awaitCondition { vm.activeExercises.value[0].sets.first().completed }

        vm.selectExerciseAlternative(0, "Crunch na Máquina")
        awaitCondition {
            vm.activeExercises.value.any { it.name == "Crunch na Máquina" && it.executionType == "REPS" }
        }

        val finalizedTempo = vm.activeExercises.value.first { it.name == "Prancha Isométrica" && it.id == "ex_tempo_to_reps" }
        assertEquals("TEMPO", finalizedTempo.executionType)
        assertEquals(1, finalizedTempo.sets.size)
        assertTrue(finalizedTempo.sets.first().completed)
        assertEquals(0, finalizedTempo.sets.first().reps)
        assertEquals(45, finalizedTempo.sets.first().durationSeconds)

        val switchedToReps = vm.activeExercises.value.first { it.name == "Crunch na Máquina" && it.id != "ex_reps_to_tempo" }
        assertEquals("REPS", switchedToReps.executionType)
        assertEquals("abdominais_6", switchedToReps.exerciseId)
        assertEquals("Máquina", switchedToReps.equipment)
        assertEquals(null, switchedToReps.targetDurationSeconds)
        assertTrue("REPS sets must have reps > 0", switchedToReps.sets.all { it.reps > 0 })
        assertTrue("REPS sets must clear durationSeconds", switchedToReps.sets.all { it.durationSeconds == null })
        assertTrue("REPS machine exercise must load positive weight", switchedToReps.sets.first().weight > 0f)

        // 2) REPS -> TEMPO (catalog match with averageExecutionTime = 60s)
        val repsSlotIdx = vm.activeExercises.value.indexOfFirst { it.id == "ex_reps_to_tempo" }
        assertTrue(repsSlotIdx >= 0)
        vm.selectExerciseAlternative(repsSlotIdx, "Prancha Isométrica")
        awaitCondition {
            vm.activeExercises.value[repsSlotIdx].name == "Prancha Isométrica"
        }
        val switchedToTempo = vm.activeExercises.value[repsSlotIdx]
        assertEquals("TEMPO", switchedToTempo.executionType)
        assertEquals(60, switchedToTempo.targetDurationSeconds)
        assertTrue(switchedToTempo.sets.all { it.reps == 0 && it.durationSeconds == 60 && it.weight == 0f })

        // 3) REPS -> TEMPO (custom/no catalog duration -> fallback 45s)
        val fallbackIdx = vm.activeExercises.value.indexOfFirst { it.id == "ex_reps_to_tempo_fallback" }
        assertTrue(fallbackIdx >= 0)
        vm.selectExerciseAlternative(fallbackIdx, "Isometria Customizada")
        awaitCondition {
            vm.activeExercises.value[fallbackIdx].name == "Isometria Customizada"
        }
        val switchedToTempoFallback = vm.activeExercises.value[fallbackIdx]
        assertEquals("TEMPO", switchedToTempoFallback.executionType)
        assertEquals(45, switchedToTempoFallback.targetDurationSeconds)
        assertTrue(switchedToTempoFallback.sets.all { it.reps == 0 && it.durationSeconds == 45 && it.weight == 0f })
    }

    @Test
    fun resumeActiveWorkoutFromList_rollsBackWorkoutActiveFlagWhenStartForegroundServiceThrows() = runBlocking {
        CrashLog.getCrashLogFile(app).delete()
        WorkoutForegroundService.isServiceRunning = false
        WorkoutForegroundService.isWorkoutActive = false

        var sawWorkoutActiveTrueOnThrow = false
        val throwingApp = object : Application() {
            init {
                attachBaseContext(app)
            }

            override fun getApplicationContext(): Context = app

            override fun startForegroundService(service: Intent?): ComponentName? {
                sawWorkoutActiveTrueOnThrow = WorkoutForegroundService.isWorkoutActive
                throw IllegalStateException("ForegroundServiceStartNotAllowedException simulado")
            }

            override fun startService(service: Intent?): ComponentName? {
                sawWorkoutActiveTrueOnThrow = WorkoutForegroundService.isWorkoutActive
                throw IllegalStateException("ServiceStartNotAllowedException simulado")
            }
        }

        val store = ViewModelStore()
        activeStores.add(store)
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(throwingApp)
        )[MainViewModel::class.java]
        awaitCondition { vm.isSessionRecoveryCompleted() }

        val ex = WorkoutExercise(
            id = "ex_rollback_1",
            exerciseId = "peito_1",
            name = "Supino Reto com Barra",
            category = "Peito",
            equipment = "Barra",
            sets = listOf(WorkoutSet("s_rb_1", 1, reps = 10, weight = 60f, completed = false))
        )
        val workout = Workout(
            id = "w_rollback_resume",
            name = "Teste Rollback ForegroundService",
            exercisesJson = JsonUtils.serializeWorkoutExercises(listOf(ex))
        )

        vm.startWorkoutSession(workout, forceStart = true)
        awaitCondition { vm.isPreSessionActive.value && vm.activeExercises.value.isNotEmpty() }

        vm.confirmAndStartWorkout()
        awaitCondition { vm.workoutFlowState.value == WorkoutFlowState.Running }
        assertFalse(
            "confirmAndStartWorkout rollback should leave isWorkoutActive false on exception",
            WorkoutForegroundService.isWorkoutActive
        )

        // Simulate user returning to exercise list and resuming session
        sawWorkoutActiveTrueOnThrow = false
        CrashLog.getCrashLogFile(app).delete()
        vm.isPreSessionActive.value = true

        val resumed = vm.resumeActiveWorkoutFromList(targetExerciseIndex = 0)
        assertTrue("resumeActiveWorkoutFromList must still return true", resumed)
        assertTrue(
            "isWorkoutActive must have been set to true before startForegroundService threw",
            sawWorkoutActiveTrueOnThrow
        )
        assertFalse(
            "catch block must rollback WorkoutForegroundService.isWorkoutActive to previous false",
            WorkoutForegroundService.isWorkoutActive
        )
        assertFalse("Session must leave pre-session list back to active player", vm.isPreSessionActive.value)
        assertEquals(WorkoutFlowState.Running, vm.workoutFlowState.value)
        assertTrue("CrashLog must still record the exception", CrashLog.getCrashLogFile(app).exists())
    }
}

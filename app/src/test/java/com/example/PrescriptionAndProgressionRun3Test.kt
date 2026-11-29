package com.example

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.model.GymExerciseRecord
import com.example.data.model.GymSetRecord
import com.example.data.model.GymWorkoutSession
import com.example.data.model.ProtocolExercise
import com.example.data.model.SetType
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.model.WorkoutProtocol
import com.example.data.model.WorkoutSessionStatus
import com.example.data.model.WorkoutSet
import com.example.data.repository.ExerciseHistoryRepository
import com.example.data.repository.GymHistoryRepository
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.services.WorkoutForegroundService
import com.example.services.WorkoutServiceState
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkoutFlowState
import com.example.utils.AppBackupManager
import com.example.utils.AppBackupPayload
import com.example.utils.JsonUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrescriptionAndProgressionRun3Test {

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

    private fun createMainViewModel(): Pair<MainViewModel, ViewModelStore> {
        val store = ViewModelStore()
        activeStores.add(store)
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[MainViewModel::class.java]
        return vm to store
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

    private fun buildHistoryEntry(
        id: String,
        dateMillis: Long,
        exerciseName: String,
        equipment: String = "Barra",
        sets: List<WorkoutSet>,
        exercisesCompletedCount: Int = 1,
        totalWeightOverride: Float? = null
    ): WorkoutHistoryEntry {
        val ex = WorkoutExercise(
            id = "ex_$id",
            exerciseId = exerciseName.lowercase().replace(" ", "_"),
            name = exerciseName,
            category = "Peito",
            sets = sets,
            equipment = equipment,
            progressionType = "Linear"
        )
        val computedVolume = sets.filter { it.completed }.sumOf { (it.weight * it.reps).toDouble() }.toFloat()
        return WorkoutHistoryEntry(
            id = id,
            workoutId = "w_hist_1",
            workoutName = "Upper A",
            date = dateMillis,
            durationSeconds = 2400L,
            totalWeight = totalWeightOverride ?: computedVolume,
            exercisesCompletedCount = exercisesCompletedCount,
            exercisesJson = JsonUtils.serializeWorkoutExercises(listOf(ex))
        )
    }

    @Test
    fun run3_protocolConversionPreservesRepRangeTimeRestTipsAndAlternatives() {
        val customProtocol = WorkoutProtocol(
            id = "proto_run3_full",
            name = "Protocolo Teste Run3",
            category = "FULL_BODY",
            frequency = "3x por semana",
            description = "Teste completo de preservacao de prescricao",
            exercises = listOf(
                ProtocolExercise(
                    name = "Supino Reto com Barra",
                    alternatives = "ou Supino Reto com Halteres",
                    sets = 3,
                    reps = "8-12",
                    tip = "Escapulas aduzidas e descida controlada em 3s.",
                    muscleGroup = "Peito",
                    restTimeSeconds = 105
                ),
                ProtocolExercise(
                    name = "Prancha Isométrica",
                    alternatives = "ou Prancha Lateral",
                    sets = 3,
                    reps = "45s",
                    tip = "Mantenha gluteos e core contraidos sem cair o quadril.",
                    muscleGroup = "Abdominais",
                    restTimeSeconds = 40
                ),
                ProtocolExercise(
                    name = "Prancha com Alcance",
                    alternatives = "ou Dead Bug",
                    sets = 2,
                    reps = "30-45s",
                    tip = "Evite rotacao do tronco.",
                    muscleGroup = "Abdominais",
                    restTimeSeconds = 50
                ),
                ProtocolExercise(
                    name = "Caminhada de Fazendeiro",
                    alternatives = "ou Farmer Hold",
                    sets = 2,
                    reps = "1 min",
                    tip = "Postura alta e ombros firmes.",
                    muscleGroup = "Core",
                    restTimeSeconds = 75
                )
            )
        )

        val workout = WorkoutProtocolsRepository.convertProtocolToWorkout(customProtocol)
        val parsed = JsonUtils.parseWorkoutExercises(workout.exercisesJson)
        assertEquals(4, parsed.size)

        // 1) Faixa de repeticoes "8-12" preservada sem perda + descanso real + dicas/alternativas
        val bench = parsed[0]
        assertEquals("REPS", bench.executionType)
        assertEquals("8-12", bench.repRange)
        assertEquals(8, bench.minReps)
        assertEquals(12, bench.maxReps)
        assertNull(bench.targetDurationSeconds)
        assertEquals(105, bench.restTimeSeconds)
        assertEquals("Escapulas aduzidas e descida controlada em 3s.", bench.tip)
        assertEquals("ou Supino Reto com Halteres", bench.alternatives)
        assertTrue(bench.notes.contains("Escapulas aduzidas"))
        assertTrue(bench.notes.contains("Supino Reto com Halteres"))
        assertEquals(3, bench.sets.size)
        bench.sets.forEach { set ->
            assertEquals("8-12", set.targetRepRange)
            assertNull(set.durationSeconds)
            assertTrue(set.reps in 8..12)
        }

        // 2) Prescricao por tempo "45s" tratada como TEMPO (nao 45 repeticoes!)
        val plank = parsed[1]
        assertEquals("TEMPO", plank.executionType)
        assertEquals("45s", plank.repRange)
        assertNull(plank.minReps)
        assertNull(plank.maxReps)
        assertEquals(45, plank.targetDurationSeconds)
        assertEquals(40, plank.restTimeSeconds)
        assertEquals("ou Prancha Lateral", plank.alternatives)
        assertTrue(plank.notes.contains("gluteos e core"))
        assertTrue(plank.notes.contains("Prancha Lateral"))
        plank.sets.forEach { set ->
            assertEquals(0, set.reps)
            assertEquals(45, set.durationSeconds)
            assertEquals("45s", set.targetRepRange)
        }

        // 3) Faixa de tempo "30-45s" tratada como TEMPO
        val reachPlank = parsed[2]
        assertEquals("TEMPO", reachPlank.executionType)
        assertEquals("30-45s", reachPlank.repRange)
        assertEquals(45, reachPlank.targetDurationSeconds)
        assertEquals(50, reachPlank.restTimeSeconds)
        assertTrue(reachPlank.sets.all { it.reps == 0 && it.durationSeconds == 45 })

        // 4) Prescricao em minutos "1 min" convertida para 60 segundos sem virar 1 rep
        val farmer = parsed[3]
        assertEquals("TEMPO", farmer.executionType)
        assertEquals("1 min", farmer.repRange)
        assertEquals(60, farmer.targetDurationSeconds)
        assertEquals(75, farmer.restTimeSeconds)
        assertTrue(farmer.sets.all { it.reps == 0 && it.durationSeconds == 60 })
    }

    @Test
    fun run3_builtinProtocolsPreserveDistinctRestTimesAndHybridTimePrescription() {
        val fullBodyA = WorkoutProtocolsRepository.ALL_PROTOCOLS.first { it.id == "protocol_fb_a" }
        val convertedFbA = WorkoutProtocolsRepository.convertProtocolToWorkout(fullBodyA)
        val fbAExercises = JsonUtils.parseWorkoutExercises(convertedFbA.exercisesJson)

        assertEquals(120, fbAExercises[0].restTimeSeconds) // Agachamento
        assertEquals(90, fbAExercises[1].restTimeSeconds)  // Supino
        assertEquals(75, fbAExercises[2].restTimeSeconds)  // Cadeira Flexora
        assertEquals("6-10", fbAExercises[0].repRange)
        assertEquals(6, fbAExercises[0].minReps)
        assertEquals(10, fbAExercises[0].maxReps)

        val ppl = WorkoutProtocolsRepository.ALL_PROTOCOLS.first { it.id == "protocol_ppl_sup_inf" }
        val convertedPpl = WorkoutProtocolsRepository.convertProtocolToWorkout(ppl)
        val pplExercises = JsonUtils.parseWorkoutExercises(convertedPpl.exercisesJson)
        val coreEx = pplExercises.last()
        assertEquals("TEMPO", coreEx.executionType)
        assertEquals(45, coreEx.targetDurationSeconds)
        assertEquals(45, coreEx.restTimeSeconds)
        assertTrue(coreEx.sets.all { it.reps == 0 && it.durationSeconds == 45 })
    }

    @Test
    fun run3_finishActiveWorkoutDefaultDoesNotAutoCompleteEmptySetsOrPolluteExerciseHistory() = runBlocking {
        GymHistoryRepository.clearAllSessions(app)
        assertEquals(0, GymHistoryRepository.sessions.value.size)

        val (vm, _) = createMainViewModel()
        awaitCondition { vm.isSessionRecoveryCompleted() }

        val exercises = listOf(
            WorkoutExercise(
                id = "ex_bench_empty",
                exerciseId = "supino_reto",
                name = "Supino Reto com Barra",
                category = "Peito",
                equipment = "Barra",
                restTimeSeconds = 90,
                progressionType = "Linear",
                sets = listOf(
                    WorkoutSet("s1", 1, reps = 10, weight = 90f, completed = false, setType = SetType.STANDARD),
                    WorkoutSet("s2", 2, reps = 10, weight = 90f, completed = false, setType = SetType.STANDARD)
                )
            )
        )
        val workout = Workout(
            id = "w_run3_empty_finish",
            name = "Treino Sem Registro",
            exercisesJson = JsonUtils.serializeWorkoutExercises(exercises)
        )

        vm.startWorkoutSession(workout)
        awaitCondition { vm.isPreSessionActive.value }

        vm.confirmAndStartWorkout()
        awaitCondition {
            vm.workoutFlowState.value == WorkoutFlowState.Running && vm.currentSessionId.value != null
        }
        val activeSessionId = vm.currentSessionId.value!!
        val appDb = AppDatabase.getDatabase(app)
        awaitCondition {
            runBlocking { appDb.workoutSessionDao().getSessionById(activeSessionId) != null }
        }

        // Chama finishActiveWorkout() com padrao (autoCompleteIfEmpty = false) sem nenhuma serie marcada
        vm.finishActiveWorkout()
        awaitCondition { vm.showNoSetsDialog.value }

        // Nenhuma serie deve ter sido marcada automaticamente
        assertTrue(vm.activeExercises.value.all { ex -> ex.sets.none { it.completed } })
        assertNotEquals(AppScreen.CONCLUIDO, vm.activeScreen.value)

        // Sessao no Room permanece ATIVO (nao concluida artificialmente)
        val sessionInRoom = appDb.workoutSessionDao().getSessionById(activeSessionId)
        assertNotNull(sessionInRoom)
        assertEquals(WorkoutSessionStatus.ATIVO.rawValue, sessionInRoom!!.status)

        // Historicos permanecem limpos e ExerciseHistoryRepository nao e poluido
        assertEquals(0, GymHistoryRepository.sessions.value.size)
        val historyList = appDb.historyDao().getAllHistory().first()
        assertEquals(0, historyList.size)
        val validSessions = ExerciseHistoryRepository.getValidSessionsForExercise(historyList, "Supino Reto com Barra")
        assertTrue(validSessions.isEmpty())
    }

    @Test
    fun run3_exerciseHistoryIgnoresIncompleteSessionsAndUpdatesCacheOnListMutation() {
        GymHistoryRepository.clearAllSessions(app)

        // 1) Sessao incompleta em GymHistoryRepository (completedSets == 0) deve ser ignorada
        GymHistoryRepository.saveSession(
            app,
            GymWorkoutSession(
                id = "gym_incomplete_1",
                date = 2_000_000_000_000L,
                workoutName = "Sessao Incompleta",
                durationSeconds = 600,
                totalVolumeKg = 0f,
                totalSets = 3,
                completedSets = 0,
                exercises = listOf(
                    GymExerciseRecord(
                        name = "Supino Reto com Barra",
                        equipment = "Barra",
                        category = "Peito",
                        sets = listOf(GymSetRecord(1, 200f, 10, completed = false))
                    )
                )
            )
        )

        // 2) Lista mutavel de historico com entradas invalidas/incompletas (mesma referencia mutada in-place)
        val mutableHistory = mutableListOf(
            // exercisesCompletedCount == 0 mesmo com totalWeight > 0 -> invalida
            buildHistoryEntry(
                id = "h_invalid_count",
                dateMillis = 1_700_000_001_000L,
                exerciseName = "Supino Reto com Barra",
                sets = listOf(WorkoutSet("s1", 1, reps = 10, weight = 120f, completed = true)),
                exercisesCompletedCount = 0,
                totalWeightOverride = 1200f
            ),
            // exercisesCompletedCount > 0 mas nenhuma serie realmente concluida -> invalida
            buildHistoryEntry(
                id = "h_uncompleted_sets",
                dateMillis = 1_700_000_002_000L,
                exerciseName = "Supino Reto com Barra",
                sets = listOf(
                    WorkoutSet("s1", 1, reps = 10, weight = 110f, completed = false),
                    WorkoutSet("s2", 2, reps = 10, weight = 110f, completed = false)
                ),
                exercisesCompletedCount = 1,
                totalWeightOverride = 2200f
            )
        )

        val initialValid = ExerciseHistoryRepository.getValidSessionsForExercise(
            mutableHistory,
            "Supino Reto com Barra"
        )
        assertTrue(initialValid.isEmpty())

        // 3) Mutacao IN-PLACE da mesma instancia mutableHistory: adiciona sessao valida de 60kg (3x10)
        mutableHistory.add(
            buildHistoryEntry(
                id = "h_valid_60",
                dateMillis = 1_700_000_010_000L,
                exerciseName = "Supino Reto com Barra",
                sets = listOf(
                    WorkoutSet("s1", 1, reps = 10, weight = 60f, completed = true),
                    WorkoutSet("s2", 2, reps = 10, weight = 60f, completed = true),
                    WorkoutSet("s3", 3, reps = 10, weight = 60f, completed = true)
                )
            )
        )

        val afterFirstMutation = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = mutableHistory,
            exerciseNameOrId = "Supino Reto com Barra",
            equipment = "Barra",
            progressionType = "Linear",
            targetReps = 10
        )
        assertEquals(60f, afterFirstMutation.previousWeightKg, 0.01f)
        assertEquals(62.5f, afterFirstMutation.suggestedWeightKg, 0.01f)
        assertTrue(afterFirstMutation.progressionApplied)

        // 4) Nova mutacao IN-PLACE na mesma referencia: adiciona sessao mais recente de 70kg (3x10)
        mutableHistory.add(
            buildHistoryEntry(
                id = "h_valid_70",
                dateMillis = 1_700_000_020_000L,
                exerciseName = "Supino Reto com Barra",
                sets = listOf(
                    WorkoutSet("s1", 1, reps = 10, weight = 70f, completed = true),
                    WorkoutSet("s2", 2, reps = 10, weight = 70f, completed = true),
                    WorkoutSet("s3", 3, reps = 10, weight = 70f, completed = true)
                )
            )
        )

        val afterSecondMutation = ExerciseHistoryRepository.getSuggestedLoadDetailsForExercise(
            history = mutableHistory,
            exerciseNameOrId = "Supino Reto com Barra",
            equipment = "Barra",
            progressionType = "Linear",
            targetReps = 10
        )
        assertEquals(70f, afterSecondMutation.previousWeightKg, 0.01f)
        assertEquals(72.5f, afterSecondMutation.suggestedWeightKg, 0.01f)

        // 5) Limpeza in-place da mesma referencia deve invalidar o cache imediatamente
        mutableHistory.clear()
        assertTrue(
            ExerciseHistoryRepository.getValidSessionsForExercise(
                mutableHistory,
                "Supino Reto com Barra"
            ).isEmpty()
        )
    }

    @Test
    fun run3_workoutSessionStatusFromValueNeverReturnsAtivoForInvalidOrCorruptedValues() {
        // Valores legitimos preservados
        assertEquals(WorkoutSessionStatus.ATIVO, WorkoutSessionStatus.fromValue("ATIVO"))
        assertEquals(WorkoutSessionStatus.ATIVO, WorkoutSessionStatus.fromValue(" ativo "))
        assertEquals(WorkoutSessionStatus.CONCLUIDO, WorkoutSessionStatus.fromValue("CONCLUIDO"))
        assertEquals(WorkoutSessionStatus.CONCLUIDO, WorkoutSessionStatus.fromValue("CONCLUÍDO"))
        assertEquals(WorkoutSessionStatus.DESCARTADO, WorkoutSessionStatus.fromValue("DESCARTADO"))
        assertEquals(WorkoutSessionStatus.NAO_REALIZADO, WorkoutSessionStatus.fromValue("NAO_REALIZADO"))
        assertEquals(WorkoutSessionStatus.NAO_REALIZADO, WorkoutSessionStatus.fromValue("NÃO_REALIZADO"))

        // Valores desconhecidos/corrompidos NUNCA podem retornar ATIVO
        listOf("VALOR_INVALIDO", "", "   ", null, "CORROMPIDO_XYZ", "ACTIVE").forEach { raw ->
            val resolved = WorkoutSessionStatus.fromValue(raw)
            assertNotEquals("Valor '$raw' nao deve cair em ATIVO", WorkoutSessionStatus.ATIVO, resolved)
            assertTrue("Fallback para '$raw' deve ser estado terminal", resolved.isTerminal)
        }
    }

    @Test
    fun run3_appBackupManagerRestoreClearsGymHistoryQuarantineAndRestoresHistory() = runBlocking {
        // 1) Corrompe gym_sessions_v1 e ativa quarentena
        val corruptedRaw = "{json_corrompido_run3_teste"
        gymHistoryPrefs.edit()
            .putString(GymHistoryRepository.KEY_SESSIONS_JSON, corruptedRaw)
            .commit()

        GymHistoryRepository.init(app)
        assertTrue(GymHistoryRepository.isCorruptedLockActive.value)
        assertEquals(corruptedRaw, gymHistoryPrefs.getString(GymHistoryRepository.KEY_CORRUPTED_RAW_JSON, null))
        assertFalse(
            GymHistoryRepository.saveSession(
                app,
                GymWorkoutSession(id = "blocked_while_quarantined", workoutName = "Bloqueado")
            )
        )

        // 2) Gera arquivo de backup valido com sessoes restauraveis
        val restoredSession1 = GymWorkoutSession(
            id = "backup_session_1",
            date = 1_760_000_000_000L,
            workoutName = "Full Body Restaurado A",
            durationSeconds = 2700,
            totalVolumeKg = 8500f,
            totalSets = 12,
            completedSets = 12,
            exercises = listOf(
                GymExerciseRecord(
                    name = "Supino Reto com Barra",
                    equipment = "Barra",
                    category = "Peito",
                    sets = listOf(GymSetRecord(1, 70f, 10, true))
                )
            )
        )
        val restoredSession2 = GymWorkoutSession(
            id = "backup_session_2",
            date = 1_760_100_000_000L,
            workoutName = "Full Body Restaurado B",
            durationSeconds = 3000,
            totalVolumeKg = 9200f,
            totalSets = 15,
            completedSets = 15
        )
        val payload = AppBackupPayload(
            backupVersion = AppBackupManager.CURRENT_BACKUP_VERSION,
            gymSessions = listOf(restoredSession1, restoredSession2)
        )
        val backupJson = AppBackupManager.serializeBackup(payload)
        val tempFile = File.createTempFile("max_perf_run3_backup_", ".json", app.cacheDir)
        try {
            tempFile.writeText(backupJson, Charsets.UTF_8)

            // 3) Restaura explicitamente via AppBackupManager
            val result = AppBackupManager.importBackupFromUri(app, Uri.fromFile(tempFile))
            assertTrue("Restauracao de backup deve ter sucesso", result.isSuccess)

            // 4) Quarentena limpa, chaves de quarentena removidas e sessoes restauradas
            assertFalse(GymHistoryRepository.isCorruptedLockActive.value)
            assertFalse(gymHistoryPrefs.contains(GymHistoryRepository.KEY_CORRUPTED_RAW_JSON))
            assertFalse(gymHistoryPrefs.contains(GymHistoryRepository.KEY_CORRUPTED_TIMESTAMP))
            assertEquals(2, GymHistoryRepository.sessions.value.size)
            assertTrue(GymHistoryRepository.sessions.value.any { it.id == "backup_session_1" })
            assertTrue(GymHistoryRepository.sessions.value.any { it.id == "backup_session_2" })

            // 5) Novas gravacoes funcionam e dados sobrevivem a reinicializacao
            assertTrue(
                GymHistoryRepository.saveSession(
                    app,
                    GymWorkoutSession(id = "post_restore_session", workoutName = "Pos Restauracao", completedSets = 3)
                )
            )
            GymHistoryRepository.resetForTesting()
            GymHistoryRepository.init(app)
            assertFalse(GymHistoryRepository.isCorruptedLockActive.value)
            assertEquals(3, GymHistoryRepository.sessions.value.size)
            assertTrue(GymHistoryRepository.sessions.value.any { it.id == "backup_session_1" })
            assertTrue(GymHistoryRepository.sessions.value.any { it.id == "post_restore_session" })
        } finally {
            tempFile.delete()
        }
    }
}

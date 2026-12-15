package com.example

import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutSet
import com.example.services.WorkoutServiceState
import com.example.ui.adaptive.resolveFloatingBarRestUiState
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkoutFlowState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GymRestTimerPersistenceTest {

    @Before
    fun setUp() {
        resetWorkoutServiceState()
    }

    @After
    fun tearDown() {
        resetWorkoutServiceState()
    }

    private fun resetWorkoutServiceState() {
        WorkoutServiceState.clearWorkoutClock()
        WorkoutServiceState.workoutDurationSeconds.value = 0L
        WorkoutServiceState.isRestTimerActive.value = false
        WorkoutServiceState.restTimeRemaining.value = 0
        WorkoutServiceState.restTimeTotal.value = 60
        WorkoutServiceState.restEndElapsedRealtime = 0L
        WorkoutServiceState.restEndWallClockMillis = 0L
    }

    private fun sampleExercisesWithWarmup(): List<WorkoutExercise> = listOf(
        WorkoutExercise(
            id = "ex_warmup",
            exerciseId = "warmup_1",
            name = "Aquecimento Articular Ombro",
            blockType = "Aquecimento",
            sets = listOf(WorkoutSet(id = "w1", index = 1, reps = 12, weight = 5f, completed = true))
        ),
        WorkoutExercise(
            id = "ex_main_1",
            exerciseId = "bench_press",
            name = "Supino Reto Barra",
            blockType = "Principal",
            sets = listOf(
                WorkoutSet(id = "m1_1", index = 1, reps = 10, weight = 60f, completed = true),
                WorkoutSet(id = "m1_2", index = 2, reps = 10, weight = 60f, completed = false)
            )
        ),
        WorkoutExercise(
            id = "ex_main_2",
            exerciseId = "incline_fly",
            name = "Crucifixo Inclinado Halteres",
            blockType = "Principal",
            sets = listOf(
                WorkoutSet(id = "m2_1", index = 1, reps = 12, weight = 16f, completed = false),
                WorkoutSet(id = "m2_2", index = 2, reps = 12, weight = 16f, completed = false)
            )
        )
    )

    @Test
    fun resumeFromListInStartedSession_preservesRestTimerWorkoutDurationAndSets() {
        val exercises = sampleExercisesWithWarmup()
        val isPreSessionActiveFlow = MutableStateFlow(true)
        val currentExerciseIndexFlow = MutableStateFlow(1)

        val nowElapsed = 500_000L
        val nowWall = 1_700_000_000_000L
        WorkoutServiceState.startOrSyncWorkoutClock(
            initialElapsedSec = 420L,
            nowElapsed = nowElapsed,
            nowWall = nowWall
        )
        WorkoutServiceState.isRestTimerActive.value = true
        WorkoutServiceState.restTimeTotal.value = 90
        WorkoutServiceState.restTimeRemaining.value = 75
        WorkoutServiceState.restEndElapsedRealtime = nowElapsed + 75_000L

        val resumed = MainViewModel.resumeActiveWorkoutFromListState(
            flowState = WorkoutFlowState.Running,
            workoutDurationSeconds = WorkoutServiceState.workoutDurationSeconds.value,
            isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
            isRestTimerActive = WorkoutServiceState.isRestTimerActive.value,
            restTimeRemaining = WorkoutServiceState.restTimeRemaining.value,
            exercises = exercises,
            isPreSessionActiveFlow = isPreSessionActiveFlow,
            currentExerciseIndexFlow = currentExerciseIndexFlow
        )

        assertTrue(resumed)
        assertFalse(isPreSessionActiveFlow.value)
        assertEquals(1, currentExerciseIndexFlow.value)
        assertTrue(WorkoutServiceState.isRestTimerActive.value)
        assertEquals(75, WorkoutServiceState.restTimeRemaining.value)
        assertEquals(75, WorkoutServiceState.computeRemainingRestSeconds(nowElapsed))
        assertEquals(nowElapsed + 75_000L, WorkoutServiceState.restEndElapsedRealtime)
        assertTrue(WorkoutServiceState.isWorkoutClockRunning)
        assertEquals(420L, WorkoutServiceState.workoutDurationSeconds.value)
        assertTrue(exercises[1].sets[0].completed)
    }

    @Test
    fun tapAnotherExerciseCardInStartedSession_switchesIndexWithoutResettingRestTimer() {
        val exercises = sampleExercisesWithWarmup()
        val isPreSessionActiveFlow = MutableStateFlow(true)
        val currentExerciseIndexFlow = MutableStateFlow(1)

        val nowElapsed = 800_000L
        WorkoutServiceState.startOrSyncWorkoutClock(
            initialElapsedSec = 310L,
            nowElapsed = nowElapsed,
            nowWall = 1_700_000_000_000L
        )
        WorkoutServiceState.isRestTimerActive.value = true
        WorkoutServiceState.restTimeTotal.value = 60
        WorkoutServiceState.restTimeRemaining.value = 48
        WorkoutServiceState.restEndElapsedRealtime = nowElapsed + 48_000L

        val resumed = MainViewModel.resumeActiveWorkoutFromListState(
            flowState = WorkoutFlowState.Running,
            workoutDurationSeconds = WorkoutServiceState.workoutDurationSeconds.value,
            isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
            isRestTimerActive = WorkoutServiceState.isRestTimerActive.value,
            restTimeRemaining = WorkoutServiceState.restTimeRemaining.value,
            exercises = exercises,
            isPreSessionActiveFlow = isPreSessionActiveFlow,
            currentExerciseIndexFlow = currentExerciseIndexFlow,
            targetExerciseIndex = 2
        )

        assertTrue(resumed)
        assertFalse(isPreSessionActiveFlow.value)
        assertEquals(2, currentExerciseIndexFlow.value)
        assertTrue(WorkoutServiceState.isRestTimerActive.value)
        assertEquals(48, WorkoutServiceState.restTimeRemaining.value)
        assertEquals(48, WorkoutServiceState.computeRemainingRestSeconds(nowElapsed))
        assertEquals(310L, WorkoutServiceState.workoutDurationSeconds.value)
    }

    @Test
    fun unstartedPreSession_isNotDetectedAsStartedAndDoesNotResumeWithoutStart() {
        val unstartedExercises = listOf(
            WorkoutExercise(
                id = "ex_1",
                exerciseId = "squat",
                name = "Agachamento Livre",
                blockType = "Principal",
                sets = listOf(WorkoutSet(id = "s1", index = 1, reps = 8, weight = 80f, completed = false))
            )
        )
        val isPreSessionActiveFlow = MutableStateFlow(true)
        val currentExerciseIndexFlow = MutableStateFlow(0)

        val resumed = MainViewModel.resumeActiveWorkoutFromListState(
            flowState = WorkoutFlowState.Idle,
            workoutDurationSeconds = 0L,
            isWorkoutClockRunning = false,
            isRestTimerActive = false,
            restTimeRemaining = 0,
            exercises = unstartedExercises,
            isPreSessionActiveFlow = isPreSessionActiveFlow,
            currentExerciseIndexFlow = currentExerciseIndexFlow
        )

        assertFalse(resumed)
        assertTrue(isPreSessionActiveFlow.value)
        assertEquals(0, currentExerciseIndexFlow.value)
    }

    @Test
    fun isGymSessionStarted_detectsDurationClockRestAndCompletedSetsReliably() {
        val emptySetEx = listOf(
            WorkoutExercise(
                id = "ex_1",
                name = "Supino",
                sets = listOf(WorkoutSet(id = "s1", completed = false))
            )
        )
        val completedSetEx = listOf(
            WorkoutExercise(
                id = "ex_1",
                name = "Supino",
                sets = listOf(WorkoutSet(id = "s1", completed = true))
            )
        )

        assertFalse(
            MainViewModel.isGymSessionStarted(
                flowState = WorkoutFlowState.Idle,
                workoutDurationSeconds = 0L,
                isWorkoutClockRunning = false,
                isRestTimerActive = false,
                restTimeRemaining = 0,
                exercises = emptySetEx
            )
        )
        assertTrue(
            MainViewModel.isGymSessionStarted(
                flowState = WorkoutFlowState.Idle,
                workoutDurationSeconds = 12L,
                isWorkoutClockRunning = false,
                isRestTimerActive = false,
                restTimeRemaining = 0,
                exercises = emptySetEx
            )
        )
        assertTrue(
            MainViewModel.isGymSessionStarted(
                flowState = WorkoutFlowState.Idle,
                workoutDurationSeconds = 0L,
                isWorkoutClockRunning = true,
                isRestTimerActive = false,
                restTimeRemaining = 0,
                exercises = emptySetEx
            )
        )
        assertTrue(
            MainViewModel.isGymSessionStarted(
                flowState = WorkoutFlowState.Idle,
                workoutDurationSeconds = 0L,
                isWorkoutClockRunning = false,
                isRestTimerActive = true,
                restTimeRemaining = 0,
                exercises = emptySetEx
            )
        )
        assertTrue(
            MainViewModel.isGymSessionStarted(
                flowState = WorkoutFlowState.Idle,
                workoutDurationSeconds = 0L,
                isWorkoutClockRunning = false,
                isRestTimerActive = false,
                restTimeRemaining = 0,
                exercises = completedSetEx
            )
        )
    }

    @Test
    fun resolveActiveRestExercise_alignsCorrectlyWhenWarmupExercisesPrecedeMainExercises() {
        val fullExercises = sampleExercisesWithWarmup()

        // Index 0 -> Warmup exercise
        val atZero = MainViewModel.resolveActiveRestExercise(fullExercises, 0)
        assertNotNull(atZero)
        assertEquals("Aquecimento Articular Ombro", atZero?.name)

        // Index 1 -> First main exercise
        val atOne = MainViewModel.resolveActiveRestExercise(fullExercises, 1)
        assertNotNull(atOne)
        assertEquals("Supino Reto Barra", atOne?.name)

        // Index 2 -> Second main exercise (previously misaligned/null when indexing mainExercises)
        val atTwo = MainViewModel.resolveActiveRestExercise(fullExercises, 2)
        assertNotNull(atTwo)
        assertEquals("Crucifixo Inclinado Halteres", atTwo?.name)

        // Out of bounds returns null safely
        assertNull(MainViewModel.resolveActiveRestExercise(fullExercises, 3))
        assertNull(MainViewModel.resolveActiveRestExercise(fullExercises, -1))
    }

    @Test
    fun shouldShowRestTimer_respectsActiveFlagAndPositiveRemainingSeconds() {
        assertTrue(MainViewModel.shouldShowRestTimer(isRestTimerActive = true, restRemainingSeconds = 45))
        assertTrue(MainViewModel.shouldShowRestTimer(isRestTimerActive = true, restRemainingSeconds = 0))
        assertTrue(MainViewModel.shouldShowRestTimer(isRestTimerActive = false, restRemainingSeconds = 15))
        assertFalse(MainViewModel.shouldShowRestTimer(isRestTimerActive = false, restRemainingSeconds = 0))
        assertFalse(MainViewModel.shouldShowRestTimer(isRestTimerActive = false, restRemainingSeconds = -5))
    }

    @Test
    fun resolveFloatingBarRestUiState_formatsCountdownAndVisibilityForActiveAndInactiveStates() {
        val activeState = resolveFloatingBarRestUiState(
            isRestTimerActive = true,
            restRemainingSeconds = 63,
            restTotalSeconds = 90
        )
        assertTrue(activeState.isVisible)
        assertEquals("01:03", activeState.formattedCountdown)
        assertEquals("Descanso 01:03", activeState.badgeLabel)
        assertEquals(63f / 90f, activeState.progress, 0.001f)

        val remainingOnlyState = resolveFloatingBarRestUiState(
            isRestTimerActive = false,
            restRemainingSeconds = 18,
            restTotalSeconds = 60
        )
        assertTrue(remainingOnlyState.isVisible)
        assertEquals("00:18", remainingOnlyState.formattedCountdown)
        assertEquals("Descanso 00:18", remainingOnlyState.badgeLabel)
        assertEquals(18f / 60f, remainingOnlyState.progress, 0.001f)

        val inactiveState = resolveFloatingBarRestUiState(
            isRestTimerActive = false,
            restRemainingSeconds = 0,
            restTotalSeconds = 60
        )
        assertFalse(inactiveState.isVisible)
        assertEquals("00:00", inactiveState.formattedCountdown)
        assertEquals(0f, inactiveState.progress, 0.001f)
    }

    @Test
    fun activeGymSessionProtectionEnabled_remainsTrueWhenViewingExerciseListOrOtherTab() {
        val workout = com.example.data.model.Workout(id = "w_1", name = "Push")

        assertTrue(
            MainActivity.isActiveGymSessionProtectionEnabled(
                activeWorkout = workout,
                workoutFlowState = WorkoutFlowState.Running
            )
        )
        assertFalse(
            MainActivity.isActiveGymSessionProtectionEnabled(
                activeWorkout = workout,
                workoutFlowState = WorkoutFlowState.Idle
            )
        )
        assertFalse(
            MainActivity.isActiveGymSessionProtectionEnabled(
                activeWorkout = workout,
                workoutFlowState = WorkoutFlowState.Finished
            )
        )
        assertFalse(
            MainActivity.isActiveGymSessionProtectionEnabled(
                activeWorkout = workout,
                workoutFlowState = WorkoutFlowState.Abandoned
            )
        )
        assertFalse(
            MainActivity.isActiveGymSessionProtectionEnabled(
                activeWorkout = null,
                workoutFlowState = WorkoutFlowState.Running
            )
        )
    }

    @Test
    fun physicalClockRecalculation_keepsRestActiveBeforeDeadlineAndCompletesAtZero() {
        val startElapsed = 1_000_000L
        WorkoutServiceState.startOrSyncWorkoutClock(
            initialElapsedSec = 600L,
            nowElapsed = startElapsed,
            nowWall = 1_700_000_000_000L
        )
        WorkoutServiceState.restTimeTotal.value = 60
        WorkoutServiceState.restTimeRemaining.value = 60
        WorkoutServiceState.restEndElapsedRealtime = startElapsed + 60_000L
        WorkoutServiceState.isRestTimerActive.value = true

        // Simulating user returning from exercise list 22 seconds later
        val finishedMid = WorkoutServiceState.recalculateNowFromPhysicalClock(startElapsed + 22_000L)
        assertFalse(finishedMid)
        assertTrue(WorkoutServiceState.isRestTimerActive.value)
        assertEquals(38, WorkoutServiceState.restTimeRemaining.value)
        assertEquals(622L, WorkoutServiceState.workoutDurationSeconds.value)

        // Reaching exact deadline
        val finishedEnd = WorkoutServiceState.recalculateNowFromPhysicalClock(startElapsed + 60_000L)
        assertTrue(finishedEnd)
        assertFalse(WorkoutServiceState.isRestTimerActive.value)
        assertEquals(0, WorkoutServiceState.restTimeRemaining.value)
        assertEquals(660L, WorkoutServiceState.workoutDurationSeconds.value)
    }

    @Test
    fun tempoClockPauseAndResume_preservesRemainingSecondsAndReanchorsDeadline() {
        val t0 = 2_000_000L
        WorkoutServiceState.tempoTimeTotal.value = 45
        WorkoutServiceState.tempoTimeRemaining.value = 45
        WorkoutServiceState.tempoEndElapsedRealtime = t0 + 45_000L
        WorkoutServiceState.isTempoTimerActive.value = true

        WorkoutServiceState.pauseTempoClock(nowElapsed = t0 + 15_000L)
        assertFalse(WorkoutServiceState.isTempoTimerActive.value)
        assertEquals(30, WorkoutServiceState.tempoTimeRemaining.value)
        assertEquals(0L, WorkoutServiceState.tempoEndElapsedRealtime)

        val tResume = t0 + 25_000L
        WorkoutServiceState.resumeTempoClock(nowElapsed = tResume)
        assertTrue(WorkoutServiceState.isTempoTimerActive.value)
        assertEquals(tResume + 30_000L, WorkoutServiceState.tempoEndElapsedRealtime)

        WorkoutServiceState.resetTempoClock()
        assertFalse(WorkoutServiceState.isTempoTimerActive.value)
        assertEquals(45, WorkoutServiceState.tempoTimeRemaining.value)
        assertEquals(0L, WorkoutServiceState.tempoEndElapsedRealtime)
    }
}


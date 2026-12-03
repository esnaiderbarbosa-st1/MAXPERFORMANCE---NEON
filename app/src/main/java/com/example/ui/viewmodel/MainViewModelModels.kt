package com.example.ui.viewmodel

import com.example.data.model.UserProfileData
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise

enum class AppScreen {
    HOME, WORKOUTS, PLAYER, LIBRARY, PROFILE, CARDIO, CONCLUIDO, DIARIO, BETA_LAB, RUNNING_HISTORY, SHARE_CARD, RUNNING_DETAIL, GYM, APP_SETTINGS
}

sealed interface WorkoutFlowState {
    data object Idle : WorkoutFlowState
    data object Running : WorkoutFlowState
    data object Finished : WorkoutFlowState
    data object Abandoned : WorkoutFlowState
}

sealed interface ProfileGate {
    data object Loading : ProfileGate
    data object SetupNeeded : ProfileGate
    data object Ready : ProfileGate
}

fun resolveProfileGate(profile: UserProfileData?): ProfileGate {
    return if (profile != null && profile.nome.isNotBlank()) {
        ProfileGate.Ready
    } else {
        ProfileGate.SetupNeeded
    }
}

fun normalizeWeeklyGoalDays(days: Int): Int = days.coerceIn(1, 7)

fun buildInitialUserProfile(
    name: String,
    gender: String,
    age: Int,
    heightCm: Int,
    weightKg: Float,
    weeklyGoal: Int
): UserProfileData? {
    val cleanName = name.trim()
    if (cleanName.isBlank()) return null
    val safeAge = age.coerceIn(12, 100)
    val safeHeight = heightCm.coerceIn(100, 250)
    val safeWeight = weightKg.coerceIn(25f, 300f)
    val safeGoal = normalizeWeeklyGoalDays(weeklyGoal)
    val heightMeters = safeHeight / 100f
    val calculatedImc = if (heightMeters > 0f) safeWeight / (heightMeters * heightMeters) else 0f

    return UserProfileData(
        id = "1",
        nome = cleanName,
        sexo = gender.trim(),
        idade = safeAge,
        altura = safeHeight,
        heightCm = safeHeight,
        peso = safeWeight,
        weightKg = safeWeight,
        nivelExperiencia = "Iniciante",
        localTreino = "Academia",
        metaSemanal = safeGoal,
        imc = calculatedImc
    )
}

data class PrCelebration(
    val exerciseName: String,
    val isWeightPR: Boolean,
    val value: String,
    val previousValue: String,
    val exerciseIndex: Int,
    val setIndex: Int,
    val setId: String,
    val reps: Int,
    val weight: Float
)

data class RpePrompt(
    val exerciseIndex: Int,
    val setIndex: Int,
    val exerciseName: String,
    val reps: Int,
    val weight: Float,
    val setId: String
)

data class WorkoutWarningData(
    val workout: Workout,
    val muscleName: String,
    val lastTrainedDateStr: String,
    val daysAgo: Int,
    val isFullBodyWarning: Boolean = false,
    val lastWorkoutName: String = "",
    val targetWorkoutName: String = "",
    val customMessage: String? = null
)

data class CompletedWorkoutSummary(
    val workoutName: String,
    val durationSeconds: Int,
    val totalVolume: Float,
    val exercisesCompletedCount: Int,
    val setsCompletedCount: Int,
    val isEarly: Boolean,
    val totalPlannedSets: Int,
    val estimatedDurationSeconds: Int,
    val fatigueUsed: Double,
    val fatigueLimit: Double,
    val completedExercises: List<WorkoutExercise> = emptyList()
)

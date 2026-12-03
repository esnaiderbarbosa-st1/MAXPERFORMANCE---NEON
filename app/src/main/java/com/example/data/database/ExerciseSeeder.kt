package com.example.data.database

import com.example.constants.TemplatesAndExercises
import com.example.data.model.CustomExerciseEntity

object ExerciseSeeder {
    suspend fun seedExercises(db: AppDatabase) {
        val exercises = TemplatesAndExercises.ALL_EXERCISES
        for (ex in exercises) {
            db.customExerciseDao().insertCustomExercise(
                CustomExerciseEntity(
                    id = ex.id,
                    name = ex.name,
                    category = ex.category,
                    description = ex.description,
                    difficulty = ex.difficulty
                )
            )
        }
    }
}

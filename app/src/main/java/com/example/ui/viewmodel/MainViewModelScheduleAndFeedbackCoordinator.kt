package com.example.ui.viewmodel

import com.example.data.model.CalendarDaySchedule
import com.example.data.model.CardioSession
import com.example.data.model.PeriodizedWorkoutCardData
import com.example.data.model.RunningSession
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.engine.RunningProgramManager
import com.example.services.recommendation.engine001.TrainingEngine001
import com.example.utils.JsonUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.Random

internal fun MainViewModel.generateWorkoutFeedbackMessageImpl(
    workout: Workout,
    exercises: List<WorkoutExercise>,
    durationSeconds: Int,
    isEarly: Boolean
): List<String> {
    val messages = mutableListOf<String>()

    val hasHipThrust = exercises.any { it.exerciseId == "pernas_6" || it.name.lowercase().contains("hip thrust") }
    if (hasHipThrust) {
        val alreadyDone = history.value.any { entry ->
            entry.workoutId != workout.id &&
                (entry.workoutName.lowercase().contains("hip thrust") || entry.exercisesJson.lowercase().contains("hip thrust"))
        }
        if (!alreadyDone) {
            messages.add("Biomecânica do Hip Thrust: Mantenha a tíbia estritamente vertical em relação ao solo no topo da contração de pico para máximo recrutamento do glúteo máximo e estabilidade articular do quadril, evitando sobrecarga lombar.")
        }
    }

    val hasBulgarian = exercises.any { it.exerciseId == "pernas_8" || it.name.lowercase().contains("búlgaro") || it.name.lowercase().contains("bulgaro") }
    if (hasBulgarian) {
        val bulgarianEx = exercises.firstOrNull { it.exerciseId == "pernas_8" || it.name.lowercase().contains("búlgaro") || it.name.lowercase().contains("bulgaro") }
        val allBulgarianCompleted = bulgarianEx?.sets?.all { it.completed } ?: false
        if (allBulgarianCompleted) {
            messages.add("Progressão no Agachamento Búlgaro: Excelente nível técnico demonstrado! Como você completou todas as séries propostas, sugerimos aumentar a carga em 5% a 10% na próxima sessão ou introduzir uma pausa isométrica de 2 segundos no ponto de máxima amplitude.")
        }
    }

    var rpeThresholdExceeded = false
    var repsDropped = false
    for (ex in exercises) {
        for (i in ex.sets.indices) {
            val set = ex.sets[i]
            if (set.completed) {
                val rpeVal = set.rpe.split("-").lastOrNull()?.trim()?.toDoubleOrNull()
                    ?: set.rpe.toDoubleOrNull() ?: 0.0
                if (rpeVal > 9.5) {
                    rpeThresholdExceeded = true
                }
                if (i > 0) {
                    val prevSet = ex.sets[i - 1]
                    if (prevSet.completed && set.reps < prevSet.reps - 2) {
                        repsDropped = true
                    }
                }
            }
        }
    }
    if (rpeThresholdExceeded || repsDropped) {
        messages.add("Alerta de Fadiga/Deload: Queda abrupta no rendimento de repetições ou percepção de esforço extremo (RPE > 9.5) detectados nas séries finais. Recomendamos programar uma semana de microciclo regenerativo (deload) reduzindo o volume e a intensidade em 20% para restaurar a integridade tendínea.")
    }

    var estimatedDurationSeconds = 0
    for (ex in exercises) {
        estimatedDurationSeconds += 60
        for (s in ex.sets) {
            estimatedDurationSeconds += 45 + (ex.restTimeSeconds)
        }
    }

    if (durationSeconds > 0 && estimatedDurationSeconds > 0) {
        val ratio = durationSeconds.toFloat() / estimatedDurationSeconds.toFloat()
        if (ratio < 0.65f) {
            messages.add("Diretriz de Descanso: Seu tempo de treino real foi inferior a 65% do tempo cientificamente estimado. Atenção: encurtar os intervalos de descanso recomendados reduz a remoção de metabólitos, o que deprime severamente o volume de séries efetivas devido à fadiga central residual.")
        }
    }

    if (messages.isEmpty()) {
        val defaultInsights = listOf(
            "Consistência e Volume: O volume total acumulado é o principal direcionador para hipertrofia muscular. Foque em manter uma técnica rígida antes de aumentar a carga de trabalho.",
            "Recuperação Ativa: Certifique-se de consumir proteínas e carboidratos de alta qualidade nas horas subsequentes à sessão para maximizar a ressíntese proteica muscular.",
            "Tensão Mecânica: Concentre-se na fase excêntrica de cada repetição (descida lenta de 3 a 4 segundos) para impor maior estresse e sinalização hipertrófica nas fibras musculares."
        )
        val seed = (System.currentTimeMillis() / (24 * 60 * 60 * 1000)).toInt()
        val index = Math.abs(seed) % defaultInsights.size
        messages.add(defaultInsights[index])
    }

    val seedIndex = (System.currentTimeMillis() / 60000).toInt()
    if (messages.size > 2) {
        val shuffled = messages.shuffled(Random(seedIndex.toLong()))
        return shuffled.take(2)
    }

    return messages
}

internal fun MainViewModel.getUpcoming7DaysScheduleImpl(): List<CalendarDaySchedule> {
    val prefProtoId = preferredProtocolId.value
    val isHybrid = isHybridRunningEnabled.value
    val hist = history.value
    val runHist = runningSessions.value
    val cardioHist = cardioSessions.value
    val advisory = fatigueAdvisoryState.value
    val isRestAcceptedToday = advisory.isRestDayAccepted
    val dayNames = arrayOf("DOM", "SEG", "TER", "QUA", "QUI", "SEX", "SÁB")

    val todayCalendar = Calendar.getInstance()
    val todayDow = todayCalendar.get(Calendar.DAY_OF_WEEK)
    val daysSinceMonday = if (todayDow == Calendar.SUNDAY) 6 else (todayDow - Calendar.MONDAY)

    val lastFbHist = hist.filter { h ->
        h.workoutName.contains("Full Body", ignoreCase = true) || h.workoutId.contains("protocol_fb", ignoreCase = true)
    }.maxByOrNull { it.date }

    val isFullBody = prefProtoId == "FULL_BODY" ||
        (prefProtoId != null && prefProtoId.startsWith("protocol_fb")) ||
        prefProtoId == null ||
        lastFbHist != null

    val runProgId = selectedRunningProgramId.value
    val runProgInfo = RunningProgramManager.getProgramById(runProgId)
    val runProgress = RunningProgramManager.calculateCurrentProgress(runHist)

    fun buildPastCompletedCardData(
        dateShortStr: String,
        gymEntry: WorkoutHistoryEntry?,
        runEntry: RunningSession?,
        cardioEntry: CardioSession?
    ): PeriodizedWorkoutCardData? {
        if (gymEntry != null) {
            val cleanGymTitle = TrainingEngine001.extractCleanWorkoutTitle(gymEntry.workoutName, gymEntry.workoutId)
            val combinedTitle = if (runEntry != null) "$cleanGymTitle + Corrida" else cleanGymTitle
            val exs = try {
                JsonUtils.parseWorkoutExercises(gymEntry.exercisesJson)
            } catch (_: Exception) {
                emptyList()
            }
            val muscles = exs.map { it.category }
                .filter { it.isNotBlank() && !it.equals("Geral", ignoreCase = true) }
                .distinct()
                .take(3)
                .joinToString(", ")
                .ifBlank { "Corpo Inteiro" }
            val durMins = (gymEntry.durationSeconds / 60).coerceAtLeast(1)
            val w = Workout(
                id = gymEntry.workoutId.ifBlank { "HIST_${gymEntry.id}" },
                name = combinedTitle,
                description = "Concluído em $dateShortStr",
                exercisesJson = gymEntry.exercisesJson,
                createdAt = gymEntry.date
            )
            return PeriodizedWorkoutCardData(
                workout = w,
                title = combinedTitle,
                muscleGroups = muscles,
                durationText = "$durMins min",
                sequenceTag = "$dateShortStr • Concluído ✓",
                exerciseCount = exs.size
            )
        }
        if (runEntry != null) {
            val runTitle = RunningProgramManager.getDisplayTitleForSession(runEntry)
            val distKm = String.format(Locale.getDefault(), "%.2f km", runEntry.distanceMeters / 1000f)
            val durMins = (runEntry.durationSec / 60).coerceAtLeast(1)
            val w = Workout(
                id = "WORKOUT_RUNNING_SESSION",
                templateId = "RUNNING",
                name = runTitle,
                description = "Concluído em $dateShortStr",
                exercisesJson = "[]"
            )
            return PeriodizedWorkoutCardData(
                workout = w,
                title = runTitle,
                muscleGroups = "$distKm • Sessão Aeróbica",
                durationText = "$durMins min",
                sequenceTag = "$dateShortStr • Concluído ✓",
                exerciseCount = 0
            )
        }
        if (cardioEntry != null) {
            val cardioTitle = "Cardio (${cardioEntry.type})"
            val w = Workout(
                id = "WORKOUT_CARDIO_SESSION",
                name = cardioTitle,
                description = "Concluído em $dateShortStr",
                exercisesJson = "[]"
            )
            return PeriodizedWorkoutCardData(
                workout = w,
                title = cardioTitle,
                muscleGroups = "Condicionamento Aeróbico",
                durationText = "${cardioEntry.durationMinutes} min",
                sequenceTag = "$dateShortStr • Concluído ✓",
                exerciseCount = 0
            )
        }
        return null
    }

    if (isFullBody) {
        val allFbProtocols = WorkoutProtocolsRepository.ALL_PROTOCOLS.filter { it.category == "FULL_BODY" }
        val coreFbProtocols = allFbProtocols.take(3)
        val schedule = mutableListOf<CalendarDaySchedule>()

        val lastIdx = if (lastFbHist != null) {
            when {
                lastFbHist.workoutName.contains("Full Body A", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_a", ignoreCase = true) -> 0
                lastFbHist.workoutName.contains("Full Body B", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_b", ignoreCase = true) -> 1
                lastFbHist.workoutName.contains("Full Body C", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_c", ignoreCase = true) -> 2
                lastFbHist.workoutName.contains("Full Body D", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_d", ignoreCase = true) -> 2
                else -> -1
            }
        } else -1

        val startFbIdx = if (lastIdx != -1) {
            (lastIdx + 1) % coreFbProtocols.size
        } else if (prefProtoId != null && prefProtoId.startsWith("protocol_fb_")) {
            coreFbProtocols.indexOfFirst { it.id == prefProtoId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }

        val daysSinceLastFb = if (lastFbHist != null) {
            TrainingEngine001.calculateCalendarDaysBetween(lastFbHist.date)
        } else 999
        val hoursSinceLastFb = if (lastFbHist != null) {
            (System.currentTimeMillis() - lastFbHist.date) / (1000.0 * 3600.0)
        } else 999.0

        val lastCompletedFbName = if (lastFbHist != null) {
            TrainingEngine001.extractCleanWorkoutTitle(lastFbHist.workoutName, lastFbHist.workoutId)
        } else "Full Body"
        val nextFbName = coreFbProtocols[startFbIdx % coreFbProtocols.size].name

        val todayIsPostFbRecovery = lastFbHist != null && daysSinceLastFb == 1 && hoursSinceLastFb < 48.0

        var fbCounter = startFbIdx
        var prevDayWasGym = false

        for (dayIdx in 0..6) {
            val offsetFromToday = dayIdx - daysSinceMonday
            val cal = (todayCalendar.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offsetFromToday)
            }
            val dayOfWeekConst = cal.get(Calendar.DAY_OF_WEEK)
            val dayOfWeekStr = dayNames[dayOfWeekConst - 1]
            val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            val isToday = (offsetFromToday == 0)
            val dateShortStr = SimpleDateFormat("dd/MM", Locale.getDefault()).format(cal.time)

            val startOfDay = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val endOfDay = startOfDay + (24L * 60 * 60 * 1000)

            val gymOnThisDay = hist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
            val runOnThisDay = runHist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
            val cardioOnThisDay = cardioHist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
            val completedOnThisDay = gymOnThisDay != null || runOnThisDay != null || cardioOnThisDay != null

            if (offsetFromToday < 0) {
                val pastCardData = buildPastCompletedCardData(dateShortStr, gymOnThisDay, runOnThisDay, cardioOnThisDay)
                schedule.add(
                    CalendarDaySchedule(
                        dateMillis = cal.timeInMillis,
                        dayOfWeek = dayOfWeekStr,
                        dayOfMonth = dayOfMonth,
                        isToday = false,
                        isRestDay = pastCardData == null,
                        workoutCard = pastCardData,
                        isCompleted = completedOnThisDay
                    )
                )
                continue
            }

            if (isToday) {
                if (isRestAcceptedToday) {
                    val mobWorkout = getMobilityRecoveryWorkout()
                    val restCardData = PeriodizedWorkoutCardData(
                        workout = mobWorkout,
                        title = "Mobilidade Regenerativa",
                        muscleGroups = "Recuperação do SNC e Articulações",
                        durationText = "15 min",
                        sequenceTag = "Hoje • Descanso Ativo",
                        exerciseCount = 4
                    )
                    schedule.add(
                        CalendarDaySchedule(
                            dateMillis = cal.timeInMillis,
                            dayOfWeek = dayOfWeekStr,
                            dayOfMonth = dayOfMonth,
                            isToday = true,
                            isRestDay = true,
                            workoutCard = restCardData,
                            isCompleted = true
                        )
                    )
                    prevDayWasGym = false
                    continue
                }

                if (completedOnThisDay && gymOnThisDay != null) {
                    val todayCompletedCard = buildPastCompletedCardData(dateShortStr, gymOnThisDay, runOnThisDay, cardioOnThisDay)
                    schedule.add(
                        CalendarDaySchedule(
                            dateMillis = cal.timeInMillis,
                            dayOfWeek = dayOfWeekStr,
                            dayOfMonth = dayOfMonth,
                            isToday = true,
                            isRestDay = false,
                            workoutCard = todayCompletedCard,
                            isCompleted = true
                        )
                    )
                    prevDayWasGym = true
                    continue
                }

                if (todayIsPostFbRecovery) {
                    val runTitle = "Dia de Corrida & Recuperação"
                    val runSubtitle = "Ontem: $lastCompletedFbName • Próxima musculação ($nextFbName) amanhã"
                    val runWorkout = Workout(
                        id = "WORKOUT_RUNNING_SESSION",
                        templateId = "RUNNING",
                        name = runTitle,
                        description = runSubtitle,
                        exercisesJson = "[]",
                        createdAt = System.currentTimeMillis()
                    )
                    val cardData = PeriodizedWorkoutCardData(
                        workout = runWorkout,
                        title = runTitle,
                        muscleGroups = "$runSubtitle • Semana ${runProgress.weekNumber} Dia ${runProgress.dayNumber} (${runProgInfo.title})",
                        durationText = "30-45 min",
                        sequenceTag = "Hoje • Corrida & Recuperação",
                        exerciseCount = 0
                    )
                    schedule.add(
                        CalendarDaySchedule(
                            dateMillis = cal.timeInMillis,
                            dayOfWeek = dayOfWeekStr,
                            dayOfMonth = dayOfMonth,
                            isToday = true,
                            isRestDay = false,
                            workoutCard = cardData,
                            isCompleted = completedOnThisDay
                        )
                    )
                    prevDayWasGym = false
                    continue
                }

                val targetFb = coreFbProtocols[fbCounter % coreFbProtocols.size]
                fbCounter++
                val w = WorkoutProtocolsRepository.convertProtocolToWorkout(targetFb)
                val muscles = targetFb.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
                val cardData = PeriodizedWorkoutCardData(
                    workout = w,
                    title = targetFb.name,
                    muscleGroups = muscles,
                    durationText = "45-55 min",
                    sequenceTag = "Hoje • Musculação",
                    exerciseCount = targetFb.exercises.size
                )
                schedule.add(
                    CalendarDaySchedule(
                        dateMillis = cal.timeInMillis,
                        dayOfWeek = dayOfWeekStr,
                        dayOfMonth = dayOfMonth,
                        isToday = true,
                        isRestDay = false,
                        workoutCard = cardData,
                        isCompleted = completedOnThisDay
                    )
                )
                prevDayWasGym = true
                continue
            }

            val tag = when (offsetFromToday) {
                1 -> if (isRestAcceptedToday) "Amanhã (Fila Deslocada)" else "Amanhã"
                else -> "+$offsetFromToday dias"
            }

            val isRunningOrRecoveryThisDay = prevDayWasGym

            val cardData = if (isRunningOrRecoveryThisDay) {
                prevDayWasGym = false
                if (isHybrid) {
                    val runWorkout = Workout(
                        id = "WORKOUT_RUNNING_SESSION",
                        templateId = "RUNNING",
                        name = "Dia de Corrida & Recuperação",
                        description = "Sessão aeróbica no Módulo de Corrida",
                        exercisesJson = "[]",
                        createdAt = System.currentTimeMillis()
                    )
                    PeriodizedWorkoutCardData(
                        workout = runWorkout,
                        title = "Treino de Corrida",
                        muscleGroups = "Cardio, Resistência & VO2 Max",
                        durationText = "30-45 min",
                        sequenceTag = "$tag • Corrida",
                        exerciseCount = 0
                    )
                } else {
                    null
                }
            } else {
                prevDayWasGym = true
                val targetFb = coreFbProtocols[fbCounter % coreFbProtocols.size]
                fbCounter++
                val w = WorkoutProtocolsRepository.convertProtocolToWorkout(targetFb)
                val muscles = targetFb.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
                PeriodizedWorkoutCardData(
                    workout = w,
                    title = targetFb.name,
                    muscleGroups = muscles,
                    durationText = "45-55 min",
                    sequenceTag = "$tag • Musculação",
                    exerciseCount = targetFb.exercises.size
                )
            }

            schedule.add(
                CalendarDaySchedule(
                    dateMillis = cal.timeInMillis,
                    dayOfWeek = dayOfWeekStr,
                    dayOfMonth = dayOfMonth,
                    isToday = false,
                    isRestDay = cardData == null,
                    workoutCard = cardData,
                    isCompleted = completedOnThisDay
                )
            )
        }
        return schedule
    }

    val periodizedSequence = getPeriodizedWorkoutSequence()
    val freq = userProfile.value?.metaSemanal ?: 5
    val schedule = mutableListOf<CalendarDaySchedule>()

    var workoutIndex = 0

    for (dayIdx in 0..6) {
        val offsetFromToday = dayIdx - daysSinceMonday
        val cal = (todayCalendar.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, offsetFromToday)
        }
        val dayOfWeekConst = cal.get(Calendar.DAY_OF_WEEK)
        val dayOfWeekStr = dayNames[dayOfWeekConst - 1]
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val isToday = (offsetFromToday == 0)
        val dateShortStr = SimpleDateFormat("dd/MM", Locale.getDefault()).format(cal.time)

        val startOfDay = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfDay = startOfDay + (24L * 60 * 60 * 1000)

        val gymOnThisDay = hist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
        val runOnThisDay = runHist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
        val cardioOnThisDay = cardioHist.filter { it.date in startOfDay until endOfDay }.maxByOrNull { it.date }
        val completedOnThisDay = gymOnThisDay != null || runOnThisDay != null || cardioOnThisDay != null

        if (offsetFromToday < 0) {
            val pastCardData = buildPastCompletedCardData(dateShortStr, gymOnThisDay, runOnThisDay, cardioOnThisDay)
            schedule.add(
                CalendarDaySchedule(
                    dateMillis = cal.timeInMillis,
                    dayOfWeek = dayOfWeekStr,
                    dayOfMonth = dayOfMonth,
                    isToday = false,
                    isRestDay = pastCardData == null,
                    workoutCard = pastCardData,
                    isCompleted = completedOnThisDay
                )
            )
            continue
        }

        if (isToday && isRestAcceptedToday) {
            val mobWorkout = getMobilityRecoveryWorkout()
            val restCardData = PeriodizedWorkoutCardData(
                workout = mobWorkout,
                title = "Descanso / Mobilidade Leve",
                muscleGroups = "Recuperação SNC & Articulações • Ofensiva Mantida",
                durationText = "15-20 min",
                sequenceTag = "Hoje • Descanso Ativo",
                exerciseCount = 4
            )
            schedule.add(
                CalendarDaySchedule(
                    dateMillis = cal.timeInMillis,
                    dayOfWeek = dayOfWeekStr,
                    dayOfMonth = dayOfMonth,
                    isToday = true,
                    isRestDay = true,
                    workoutCard = restCardData,
                    isCompleted = true
                )
            )
            continue
        }

        val isRestDay = if (isRestAcceptedToday && offsetFromToday == 1) {
            false
        } else {
            when (freq) {
                1, 2 -> dayOfWeekConst !in listOf(Calendar.TUESDAY, Calendar.THURSDAY)
                3 -> dayOfWeekConst !in listOf(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY)
                4 -> dayOfWeekConst in listOf(Calendar.WEDNESDAY, Calendar.SATURDAY, Calendar.SUNDAY)
                5 -> dayOfWeekConst in listOf(Calendar.SATURDAY, Calendar.SUNDAY)
                6 -> dayOfWeekConst == Calendar.SUNDAY
                else -> false
            }
        }

        val cardData = if (completedOnThisDay && isToday) {
            buildPastCompletedCardData(dateShortStr, gymOnThisDay, runOnThisDay, cardioOnThisDay)
        } else if (!isRestDay && periodizedSequence.isNotEmpty()) {
            val assigned = periodizedSequence[workoutIndex % periodizedSequence.size]
            workoutIndex++
            val tag = when (offsetFromToday) {
                0 -> "Hoje"
                1 -> if (isRestAcceptedToday) "Amanhã (Fila Deslocada)" else "Amanhã"
                else -> "+$offsetFromToday dias"
            }
            assigned.copy(sequenceTag = tag)
        } else {
            null
        }

        schedule.add(
            CalendarDaySchedule(
                dateMillis = cal.timeInMillis,
                dayOfWeek = dayOfWeekStr,
                dayOfMonth = dayOfMonth,
                isToday = isToday,
                isRestDay = isRestDay && !completedOnThisDay,
                workoutCard = cardData,
                isCompleted = completedOnThisDay
            )
        )
    }

    return schedule
}

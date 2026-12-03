package com.example.ui.viewmodel

import com.example.constants.NivelExperiencia
import com.example.constants.PremiumProtocolo
import com.example.constants.PremiumTrainings
import com.example.data.model.HeroCarouselItem
import com.example.data.model.PeriodizedWorkoutCardData
import com.example.data.model.Workout
import com.example.data.repository.WorkoutProtocolsRepository
import com.example.engine.RunningProgramManager
import com.example.services.recommendation.engine001.TrainingEngine001
import com.example.utils.FuzzySearchUtils
import com.example.utils.JsonUtils
import java.util.Calendar

internal fun MainViewModel.getSuggestedPlanWorkoutImpl(): Workout {
    if (fatigueAdvisoryState.value.isRestDayAccepted) {
        return getMobilityRecoveryWorkout()
    }
    val prefProtoId = preferredProtocolId.value
    val allProtocols = WorkoutProtocolsRepository.ALL_PROTOCOLS
    val isFullBody = prefProtoId == null || prefProtoId == "FULL_BODY" || prefProtoId.startsWith("protocol_fb")
    val isPpl = prefProtoId == "PPL" || prefProtoId == "protocol_ppl_sup_inf"
    val hybrid = isHybridRunningEnabled.value || isFullBody
    val hist = history.value
    val runningHist = runningSessions.value

    val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val lastGymEntry = hist.maxByOrNull { it.date }
    val lastFbHist = hist.filter { h ->
        h.workoutName.contains("Full Body", ignoreCase = true) || h.workoutId.contains("protocol_fb", ignoreCase = true)
    }.maxByOrNull { it.date }

    val daysSinceLastGym = if (lastGymEntry != null) {
        TrainingEngine001.calculateCalendarDaysBetween(lastGymEntry.date)
    } else 999
    val hoursSinceLastGym = if (lastGymEntry != null) {
        (System.currentTimeMillis() - lastGymEntry.date) / (1000.0 * 3600.0)
    } else 999.0
    val alreadyRanToday = runningHist.any { it.date >= todayStart }

    val shouldIntercalateRunToday = hybrid && lastGymEntry != null &&
        (daysSinceLastGym == 1 || (daysSinceLastGym == 0 && hoursSinceLastGym < 48.0 && !hist.any { it.date >= todayStart })) &&
        !alreadyRanToday

    if (shouldIntercalateRunToday) {
        return Workout(
            id = "WORKOUT_RUNNING_SESSION",
            templateId = "RUNNING",
            name = "Dia de Corrida & Recuperação - Módulo de Corrida",
            description = "Sessão aeróbica do protocolo híbrido. Alternância inteligente com musculação para máxima recuperação e condicionamento.",
            exercisesJson = "[]",
            createdAt = System.currentTimeMillis()
        )
    }

    if (isFullBody) {
        val fbProtocols = allProtocols.filter { it.category == "FULL_BODY" }.take(3)
        val lastIdx = if (lastFbHist != null) {
            when {
                lastFbHist.workoutName.contains("Full Body A", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_a", ignoreCase = true) -> 0
                lastFbHist.workoutName.contains("Full Body B", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_b", ignoreCase = true) -> 1
                lastFbHist.workoutName.contains("Full Body C", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_c", ignoreCase = true) -> 2
                lastFbHist.workoutName.contains("Full Body D", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_d", ignoreCase = true) -> 2
                else -> -1
            }
        } else {
            -1
        }

        val nextIdx = if (lastIdx != -1) {
            (lastIdx + 1) % fbProtocols.size
        } else if (prefProtoId != null && prefProtoId.startsWith("protocol_fb_")) {
            fbProtocols.indexOfFirst { it.id == prefProtoId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }

        val targetProto = fbProtocols[nextIdx]
        return WorkoutProtocolsRepository.convertProtocolToWorkout(targetProto)
    } else if (isPpl) {
        val targetProto = allProtocols.firstOrNull { it.id == "protocol_ppl_sup_inf" } ?: allProtocols.first()
        return WorkoutProtocolsRepository.convertProtocolToWorkout(targetProto)
    } else if (prefProtoId.isNotBlank()) {
        val targetProto = allProtocols.firstOrNull { it.id == prefProtoId }
        if (targetProto != null) {
            return WorkoutProtocolsRepository.convertProtocolToWorkout(targetProto)
        }
    }

    val preferredId = _preferredWorkoutId.value
    if (preferredId != null) {
        val found = workouts.value.firstOrNull { it.id == preferredId }
        if (found != null) {
            return found
        }
    }

    val (protocol, nextDayIndex) = resolveUserPeriodizedProtocolAndDayIndexImpl()
    val nextDay = protocol.dias[nextDayIndex]
    return protocol.toWorkout(nextDay.nome) ?: protocol.toWorkout(protocol.dias.first().nome)!!
}

internal fun MainViewModel.resolveUserPeriodizedProtocolAndDayIndexImpl(): Pair<PremiumProtocolo, Int> {
    val rawLevel = userProfile.value?.nivelExperiencia ?: "Iniciante"
    val normLevel = FuzzySearchUtils.normalize(rawLevel)
    val targetEnumLevel = when {
        normLevel.contains("avancado") || normLevel.contains("advanced") -> NivelExperiencia.AVANCADO
        normLevel.contains("intermediario") || normLevel.contains("medium") -> NivelExperiencia.INTERMEDIARIO
        else -> NivelExperiencia.INICIANTE
    }

    val levelMatchedProtocol = PremiumTrainings.ALL_PROTOCOLS.firstOrNull {
        it.nivel == targetEnumLevel
    } ?: PremiumTrainings.ALL_PROTOCOLS.first()

    val hist = history.value
    val lastPremium = hist.firstOrNull { it.workoutId.startsWith("premium_workout_") }

    if (lastPremium != null) {
        val foundProtocol = PremiumTrainings.ALL_PROTOCOLS.firstOrNull {
            lastPremium.workoutId.contains(it.id) ||
                (it.id == "UL_INICIANTE" && lastPremium.workoutId.contains("upper_lower_beginner")) ||
                (it.id == "UL_PROGRESSIVO" && lastPremium.workoutId.contains("upper_lower_progressive")) ||
                (it.id == "GLUTEOS_3X" && lastPremium.workoutId.contains("glute_3x_advanced"))
        }

        if (foundProtocol != null && foundProtocol.nivel == targetEnumLevel) {
            val completedDayIndex = foundProtocol.dias.indexOfFirst { dia ->
                lastPremium.workoutId.endsWith(dia.nome) || lastPremium.workoutName.contains(dia.nome)
            }
            val currentDayIndex = if (completedDayIndex != -1) {
                (completedDayIndex + 1) % foundProtocol.dias.size
            } else {
                0
            }
            return foundProtocol to currentDayIndex
        }
    }
    return levelMatchedProtocol to 0
}

internal fun MainViewModel.getPeriodizedWorkoutSequenceImpl(): List<PeriodizedWorkoutCardData> {
    val (protocol, currentDayIndex) = resolveUserPeriodizedProtocolAndDayIndexImpl()

    val mobWorkout = getMobilityRecoveryWorkout()
    val mobExs = try { JsonUtils.parseWorkoutExercises(mobWorkout.exercisesJson) } catch (_: Exception) { emptyList() }
    val mobilityCard = PeriodizedWorkoutCardData(
        workout = mobWorkout,
        title = "Mobilidade & Recuperação",
        muscleGroups = "SNC, Tendões e Articulações",
        durationText = "15 min",
        sequenceTag = "Recuperação Ativa",
        exerciseCount = mobExs.size
    )

    val prefProtoId = preferredProtocolId.value
    if (prefProtoId != null) {
        val allProtocols = WorkoutProtocolsRepository.ALL_PROTOCOLS
        val isFullBody = prefProtoId == "FULL_BODY" || prefProtoId.startsWith("protocol_fb")
        if (isFullBody) {
            val fbProtocols = allProtocols.filter { it.category == "FULL_BODY" }.take(3)
            val fbList = fbProtocols.mapIndexed { index, proto ->
                val w = WorkoutProtocolsRepository.convertProtocolToWorkout(proto)
                val letter = ('A'.code + index).toChar()
                val seqTag = when (index) {
                    0 -> "Full Body $letter (Dia 1)"
                    1 -> "Full Body $letter (Dia 2)"
                    2 -> "Full Body $letter (Dia 3)"
                    else -> "Full Body $letter (Dia 4)"
                }
                val muscles = proto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
                PeriodizedWorkoutCardData(
                    workout = w,
                    title = proto.name,
                    muscleGroups = muscles,
                    durationText = "45-55 min",
                    sequenceTag = seqTag,
                    exerciseCount = proto.exercises.size
                )
            }
            return fbList + mobilityCard
        } else {
            val targetProto = allProtocols.firstOrNull { it.id == prefProtoId }
            if (targetProto != null) {
                val w = WorkoutProtocolsRepository.convertProtocolToWorkout(targetProto)
                val muscles = targetProto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
                return listOf(
                    PeriodizedWorkoutCardData(
                        workout = w,
                        title = targetProto.name,
                        muscleGroups = muscles,
                        durationText = "45-55 min",
                        sequenceTag = "Protocolo Ativo",
                        exerciseCount = targetProto.exercises.size
                    ),
                    mobilityCard
                )
            }
        }
    }

    val savedWorkouts = workouts.value.filter { it.name.isNotBlank() }
    if (savedWorkouts.size >= 2) {
        val sorted = savedWorkouts.sortedBy { it.name }
        val customList = sorted.mapIndexed { index, w ->
            val exs = try { JsonUtils.parseWorkoutExercises(w.exercisesJson) } catch (_: Exception) { emptyList() }
            val muscles = if (exs.isNotEmpty()) {
                exs.map { it.category }
                    .filter { it.isNotBlank() && !it.equals("Geral", ignoreCase = true) }
                    .distinct()
                    .take(2)
                    .joinToString(" e ")
            } else {
                val parts = w.name.split("-", "–", ":")
                if (parts.size >= 2) parts[1].trim() else "Geral"
            }
            val duration = "${(exs.size * 7 + 15).coerceIn(40, 75)} min"
            val sequenceTag = when (index) {
                0 -> "Sugerido Hoje"
                1 -> "Próximo (Amanhã)"
                2 -> "Em 2 dias"
                else -> "Treino ${index + 1} da Ficha"
            }
            val cleanTitle = if (w.name.contains("-")) w.name.split("-")[0].trim() else w.name
            PeriodizedWorkoutCardData(
                workout = w,
                title = cleanTitle.ifBlank { "Treino ${('A'.code + index).toChar()}" },
                muscleGroups = muscles.ifBlank { "Força e Hipertrofia" },
                durationText = duration,
                sequenceTag = sequenceTag,
                exerciseCount = exs.size
            )
        }
        return customList + mobilityCard
    }

    val sequence = mutableListOf<PeriodizedWorkoutCardData>()
    val totalDays = protocol.dias.size

    for (offset in 0 until totalDays) {
        val idx = (currentDayIndex + offset) % totalDays
        val dia = protocol.dias[idx]
        val w = protocol.toWorkout(dia.nome) ?: continue
        val exs = try { JsonUtils.parseWorkoutExercises(w.exercisesJson) } catch (_: Exception) { emptyList() }

        val sequenceTag = when (offset) {
            0 -> "Sugerido Hoje"
            1 -> "Próximo (Amanhã)"
            2 -> "Em 2 dias"
            3 -> "Em 3 dias"
            else -> "Dia ${dia.ordem} da Ficha"
        }

        val letter = if (idx < 26) ('A'.code + idx).toChar().toString() else "${idx + 1}"
        val cleanTitle = "Treino $letter"

        sequence.add(
            PeriodizedWorkoutCardData(
                workout = w,
                title = cleanTitle,
                muscleGroups = dia.foco,
                durationText = "${dia.duracaoEstimada} min",
                sequenceTag = sequenceTag,
                exerciseCount = exs.size
            )
        )
    }
    sequence.add(mobilityCard)
    return sequence
}

internal fun MainViewModel.getHeroCarouselDataImpl(): Pair<List<HeroCarouselItem>, Int> {
    val prefProtoId = preferredProtocolId.value
    val isHybrid = isHybridRunningEnabled.value
    val allProtocols = WorkoutProtocolsRepository.ALL_PROTOCOLS
    val hist = history.value
    val runHist = runningSessions.value
    val advisory = fatigueAdvisoryState.value

    val lastFbHist = hist.filter { h ->
        h.workoutName.contains("Full Body", ignoreCase = true) || h.workoutId.contains("protocol_fb", ignoreCase = true)
    }.maxByOrNull { it.date }
    val lastGymHist = hist.maxByOrNull { it.date }

    val isFullBody = prefProtoId == "FULL_BODY" ||
        (prefProtoId != null && prefProtoId.startsWith("protocol_fb")) ||
        (prefProtoId == null && lastFbHist != null)

    val runProgId = selectedRunningProgramId.value
    val runProgInfo = RunningProgramManager.getProgramById(runProgId)
    val runProgress = RunningProgramManager.calculateCurrentProgress(runHist)
    val runWorkoutHeaderLabel = "Semana ${runProgress.weekNumber} • Dia ${runProgress.dayNumber} — ${runProgInfo.title}"

    fun createRunningCarouselItem(
        idx: Int = 0,
        customTitle: String = "Módulo de Corrida",
        customSubtitle: String = "Cardio, Resistência & VO2 Max",
        customBadge: String = "SESSÃO AERÓBICA",
        customDuration: String = "35-45 min",
        isSuggestedToday: Boolean = false,
        advanceGymWorkout: Workout? = null,
        advanceGymLabel: String? = null
    ): HeroCarouselItem {
        val runWorkout = Workout(
            id = "WORKOUT_RUNNING_SESSION_$idx",
            templateId = "RUNNING",
            name = "$customTitle - Módulo de Corrida",
            description = customSubtitle,
            exercisesJson = "[]",
            createdAt = System.currentTimeMillis()
        )
        return HeroCarouselItem(
            id = runWorkout.id,
            workout = runWorkout,
            isRunning = true,
            isFixedOrSuggested = isSuggestedToday,
            badgeLabel = customBadge,
            title = customTitle,
            subtitle = customSubtitle,
            durationText = customDuration,
            nextGymWorkoutToAdvance = advanceGymWorkout,
            advanceGymButtonLabel = advanceGymLabel
        )
    }

    fun createMobilityCarouselItem(): HeroCarouselItem {
        val mobWorkout = getMobilityRecoveryWorkout()
        return HeroCarouselItem(
            id = mobWorkout.id,
            workout = mobWorkout,
            isRunning = false,
            isFixedOrSuggested = advisory.isRestDayAccepted,
            badgeLabel = if (advisory.isRestDayAccepted) "DESCANSO ATIVO" else "RECUPERAÇÃO LIVRE",
            title = "Mobilidade Regenerativa",
            subtitle = "Recuperação do SNC e Articulações",
            durationText = "15 min"
        )
    }

    if (isFullBody) {
        val fbProtocols = allProtocols.filter { it.category == "FULL_BODY" }
        val coreFbRotation = fbProtocols.take(3)
        val items = mutableListOf<HeroCarouselItem>()
        var pinnedIndex = 0

        val lastFbIdx = if (lastFbHist != null) {
            when {
                lastFbHist.workoutName.contains("Full Body A", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_a", ignoreCase = true) -> 0
                lastFbHist.workoutName.contains("Full Body B", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_b", ignoreCase = true) -> 1
                lastFbHist.workoutName.contains("Full Body C", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_c", ignoreCase = true) -> 2
                lastFbHist.workoutName.contains("Full Body D", ignoreCase = true) || lastFbHist.workoutId.contains("protocol_fb_d", ignoreCase = true) -> 2
                else -> -1
            }
        } else -1

        val nextFbIdx = if (lastFbIdx != -1) {
            (lastFbIdx + 1) % coreFbRotation.size
        } else if (prefProtoId != null && prefProtoId.startsWith("protocol_fb_")) {
            fbProtocols.indexOfFirst { it.id == prefProtoId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }

        val nextFbProto = fbProtocols.getOrNull(nextFbIdx) ?: fbProtocols.first()
        val nextFbWorkout = WorkoutProtocolsRepository.convertProtocolToWorkout(nextFbProto)
        val nextFbName = nextFbProto.name

        val daysSinceLastFb = if (lastFbHist != null) {
            TrainingEngine001.calculateCalendarDaysBetween(lastFbHist.date)
        } else 999
        val hoursSinceLastFb = if (lastFbHist != null) {
            (System.currentTimeMillis() - lastFbHist.date) / (1000.0 * 3600.0)
        } else 999.0

        val lastCompletedFbName = if (lastFbHist != null) {
            TrainingEngine001.extractCleanWorkoutTitle(lastFbHist.workoutName, lastFbHist.workoutId)
        } else "Full Body"

        val isPostFullBodyRecoveryToday = lastFbHist != null && daysSinceLastFb == 1 && hoursSinceLastFb < 48.0

        if (advisory.isRestDayAccepted) {
            items.add(createMobilityCarouselItem())
        }

        if (isPostFullBodyRecoveryToday && !advisory.isRestDayAccepted) {
            val recoveryRunItem = createRunningCarouselItem(
                idx = 0,
                customTitle = "DIA DE CORRIDA & RECUPERAÇÃO",
                customSubtitle = "Ontem você concluiu o $lastCompletedFbName • Próxima musculação ($nextFbName) programada para amanhã",
                customBadge = "INTERCALAÇÃO HÍBRIDA • CORRIDA",
                customDuration = "Semana ${runProgress.weekNumber} • Dia ${runProgress.dayNumber}",
                isSuggestedToday = true,
                advanceGymWorkout = nextFbWorkout,
                advanceGymLabel = "Antecipar $nextFbName para hoje"
            )
            items.add(recoveryRunItem)
            pinnedIndex = 0
        }

        val orderedFbProtocols = buildList {
            for (i in coreFbRotation.indices) {
                add(coreFbRotation[(nextFbIdx + i) % coreFbRotation.size])
            }
            if (fbProtocols.size > 3) {
                add(fbProtocols[3])
            }
        }

        orderedFbProtocols.forEachIndexed { idx, proto ->
            val w = WorkoutProtocolsRepository.convertProtocolToWorkout(proto)
            val isPrimaryGymTarget = !advisory.isRestDayAccepted && !isPostFullBodyRecoveryToday && (idx == 0)
            val badge = when {
                advisory.isRestDayAccepted && idx == 0 -> "FILA AJUSTADA (AMANHÃ)"
                isPostFullBodyRecoveryToday && idx == 0 -> "PROGRAMADO PARA AMANHÃ"
                isPrimaryGymTarget -> "TREINO DE HOJE"
                else -> "ROTAÇÃO FULL BODY"
            }
            val muscles = proto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
            val subtitle = if (isPostFullBodyRecoveryToday && idx == 0) {
                "Programado para amanhã (pós-recuperação de 48h do $lastCompletedFbName) • $muscles"
            } else {
                muscles
            }
            val item = HeroCarouselItem(
                id = proto.id,
                workout = w,
                isRunning = false,
                isFixedOrSuggested = isPrimaryGymTarget,
                badgeLabel = badge,
                title = proto.name,
                subtitle = subtitle,
                durationText = "45-55 min"
            )
            items.add(item)
            if (isPrimaryGymTarget) {
                pinnedIndex = items.size - 1
            }
        }

        if (!isPostFullBodyRecoveryToday) {
            items.add(
                createRunningCarouselItem(
                    idx = 0,
                    customTitle = runWorkoutHeaderLabel,
                    customSubtitle = "Sessão aeróbica do MAX RUN • Cardio, Resistência & VO2 Max",
                    customBadge = "SESSÃO AERÓBICA"
                )
            )
        }
        if (!advisory.isRestDayAccepted) {
            items.add(createMobilityCarouselItem())
        }

        val finalItems = items.take(7)
        val finalPinnedIndex = if (advisory.isRestDayAccepted) 0 else pinnedIndex.coerceIn(0, (finalItems.size - 1).coerceAtLeast(0))
        return Pair(finalItems, finalPinnedIndex)
    }

    if (prefProtoId != null) {
        val targetProto = allProtocols.firstOrNull { it.id == prefProtoId } ?: allProtocols.first()
        val w = WorkoutProtocolsRepository.convertProtocolToWorkout(targetProto)
        val muscles = targetProto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")

        val daysSinceLastGym = if (lastGymHist != null) {
            TrainingEngine001.calculateCalendarDaysBetween(lastGymHist.date)
        } else 999
        val lastCompletedGymName = if (lastGymHist != null) {
            TrainingEngine001.extractCleanWorkoutTitle(lastGymHist.workoutName, lastGymHist.workoutId)
        } else "Musculação"

        val items = mutableListOf<HeroCarouselItem>()
        if (advisory.isRestDayAccepted) {
            items.add(createMobilityCarouselItem())
        }

        if (isHybrid && daysSinceLastGym == 1 && !advisory.isRestDayAccepted) {
            items.add(
                createRunningCarouselItem(
                    idx = 0,
                    customTitle = "DIA DE CORRIDA & RECUPERAÇÃO",
                    customSubtitle = "Ontem você concluiu o $lastCompletedGymName • Próxima musculação (${targetProto.name}) programada para amanhã",
                    customBadge = "INTERCALAÇÃO HÍBRIDA • CORRIDA",
                    customDuration = "Semana ${runProgress.weekNumber} • Dia ${runProgress.dayNumber}",
                    isSuggestedToday = true,
                    advanceGymWorkout = w,
                    advanceGymLabel = "Antecipar ${targetProto.name} para hoje"
                )
            )
        }

        val mainItem = HeroCarouselItem(
            id = targetProto.id,
            workout = w,
            isRunning = false,
            isFixedOrSuggested = !advisory.isRestDayAccepted && !(isHybrid && daysSinceLastGym == 1),
            badgeLabel = when {
                advisory.isRestDayAccepted -> "FILA AJUSTADA (AMANHÃ)"
                isHybrid && daysSinceLastGym == 1 -> "PROGRAMADO PARA AMANHÃ"
                else -> "PLANO FIXADO"
            },
            title = targetProto.name,
            subtitle = muscles,
            durationText = "45-55 min"
        )
        items.add(mainItem)
        if (isHybrid && daysSinceLastGym != 1) {
            items.add(createRunningCarouselItem(0))
        }
        allProtocols.filter { it.category == "FULL_BODY" }.take(2).forEach { proto ->
            val fbW = WorkoutProtocolsRepository.convertProtocolToWorkout(proto)
            val fbMuscles = proto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
            items.add(
                HeroCarouselItem(
                    id = proto.id,
                    workout = fbW,
                    isRunning = false,
                    isFixedOrSuggested = false,
                    badgeLabel = "PROTOCOLO FULL BODY",
                    title = proto.name,
                    subtitle = fbMuscles,
                    durationText = "45-55 min"
                )
            )
        }
        if (!isHybrid) {
            items.add(createRunningCarouselItem(0))
        }
        if (!advisory.isRestDayAccepted) {
            items.add(createMobilityCarouselItem())
        }
        val finalItems = items.take(7)
        return Pair(finalItems, 0)
    }

    val items = mutableListOf<HeroCarouselItem>()
    if (advisory.isRestDayAccepted) {
        items.add(createMobilityCarouselItem())
    }
    val prefWorkoutId = _preferredWorkoutId.value
    val savedWorkouts = workouts.value.filter { it.name.isNotBlank() }
    val foundCustom = if (prefWorkoutId != null) savedWorkouts.firstOrNull { it.id == prefWorkoutId } else null

    val card0 = if (foundCustom != null) {
        val exs = try { JsonUtils.parseWorkoutExercises(foundCustom.exercisesJson) } catch (_: Exception) { emptyList() }
        val muscles = exs.map { it.category }.filter { it.isNotBlank() && !it.equals("Geral", ignoreCase = true) }.distinct().take(3).joinToString(", ")
        HeroCarouselItem(
            id = foundCustom.id,
            workout = foundCustom,
            isRunning = false,
            isFixedOrSuggested = !advisory.isRestDayAccepted,
            badgeLabel = if (advisory.isRestDayAccepted) "FILA AJUSTADA (AMANHÃ)" else "PLANO FIXADO",
            title = foundCustom.name,
            subtitle = muscles.ifBlank { "Força e Hipertrofia" },
            durationText = "${(exs.size * 7 + 15).coerceIn(40, 75)} min"
        )
    } else {
        val suggested = getSuggestedPlanWorkout()
        val exs = try { JsonUtils.parseWorkoutExercises(suggested.exercisesJson) } catch (_: Exception) { emptyList() }
        val muscles = exs.map { it.category }.filter { it.isNotBlank() && !it.equals("Geral", ignoreCase = true) }.distinct().take(3).joinToString(", ")
        HeroCarouselItem(
            id = suggested.id,
            workout = suggested,
            isRunning = suggested.id.contains("RUNNING") || suggested.name.lowercase().contains("corrida"),
            isFixedOrSuggested = true,
            badgeLabel = if (advisory.isRestDayAccepted) "DESCANSO ATIVO" else "SUGERIDO HOJE",
            title = suggested.name,
            subtitle = muscles.ifBlank { "Hipertrofia & Força" },
            durationText = "${(exs.size * 7 + 15).coerceIn(40, 75)} min"
        )
    }
    if (!advisory.isRestDayAccepted || card0.id != "WORKOUT_ACTIVE_RECOVERY_MOBILITY") {
        items.add(card0)
    }

    val fbShowcase = allProtocols.filter { it.category == "FULL_BODY" }.take(3)
    fbShowcase.forEach { proto ->
        val w = WorkoutProtocolsRepository.convertProtocolToWorkout(proto)
        val muscles = proto.exercises.map { it.muscleGroup }.distinct().take(3).joinToString(", ")
        items.add(
            HeroCarouselItem(
                id = proto.id,
                workout = w,
                isRunning = false,
                isFixedOrSuggested = false,
                badgeLabel = "PROTOCOLO FULL BODY",
                title = proto.name,
                subtitle = muscles,
                durationText = "45-55 min"
            )
        )
    }

    items.add(createRunningCarouselItem(0))
    if (!advisory.isRestDayAccepted) {
        items.add(createMobilityCarouselItem())
    }

    val finalItems = items.take(7)
    val finalPinnedIndex = 0.coerceIn(0, (finalItems.size - 1).coerceAtLeast(0))
    return Pair(finalItems, finalPinnedIndex)
}

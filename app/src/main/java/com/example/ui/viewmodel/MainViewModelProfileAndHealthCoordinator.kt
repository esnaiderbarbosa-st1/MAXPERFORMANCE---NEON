package com.example.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.database.ExerciseSeeder
import com.example.data.model.BioimpedanceRecord
import com.example.data.model.CardioSession
import com.example.data.model.UserProfileData
import com.example.data.model.WorkoutHistoryEntry
import com.example.engine.WorkoutEngine
import com.example.services.ai.GeminiService
import com.example.utils.AudioSynth
import com.example.utils.JsonUtils
import com.example.utils.LevelSuggester
import com.example.utils.WeightCalculator
import com.squareup.moshi.Types
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

internal fun MainViewModel.checkLevelSuggestionImpl(profile: UserProfileData, hist: List<WorkoutHistoryEntry>) {
    val suggestion = LevelSuggester.shouldSuggestLevelUp(profile, hist)
    if (suggestion.suggest) {
        val declinedAt = sharedPrefs.getInt("level_suggestion_declined_at_workout_count", -999)
        if (declinedAt == -999 || hist.size - declinedAt >= 5) {
            showLevelUpSuggestion.value = suggestion
        } else {
            showLevelUpSuggestion.value = null
        }
    } else {
        showLevelUpSuggestion.value = null
    }
}

internal fun MainViewModel.acceptLevelUpSuggestionImpl(newLevel: String) {
    viewModelScope.launch {
        val updated = userProfile.value.copy(nivelExperiencia = newLevel)
        sharedPrefs.edit().putString("user_level", newLevel).apply()
        repository.saveProfile(updated)
        showLevelUpSuggestion.value = null
        repository.addFeedItem("Subi para o nível ${newLevel.uppercase()} no MAX PERFORMANCE! Rumo à alta performance!", null, updated.nome)
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.declineLevelUpSuggestionImpl() {
    val histSize = history.value.size
    sharedPrefs.edit().putInt("level_suggestion_declined_at_workout_count", histSize).apply()
    showLevelUpSuggestion.value = null
    AudioSynth.playTickSound()
}

internal fun MainViewModel.saveOnboardingProfileImpl(
    name: String,
    age: Int,
    weight: Float,
    height: Int,
    experience: String,
    goal: String
) {
    viewModelScope.launch {
        val current = userProfile.value
        val heightM = height / 100f
        val imcVal = if (heightM > 0) weight / (heightM * heightM) else 0f
        val updated = current.copy(
            nome = name,
            idade = age,
            peso = weight,
            altura = height,
            nivelExperiencia = experience,
            imc = imcVal,
            localTreino = if (goal == "Hipertrofia" || goal == "Força") "Academia" else "Casa"
        )
        repository.saveProfile(updated)
    }
}

internal fun MainViewModel.saveDeveloperOnboardingProfileImpl(name: String) {
    if (!com.example.BuildConfig.DEBUG) return
    viewModelScope.launch {
        val current = userProfile.value
        val weight = 82f
        val height = 178
        val heightM = height / 100f
        val imcVal = if (heightM > 0) weight / (heightM * heightM) else 0f
        val updated = current.copy(
            nome = name,
            idade = 35,
            peso = weight,
            altura = height,
            nivelExperiencia = "Intermediário",
            imc = imcVal,
            localTreino = "Academia Teste",
            sexo = "Masculino",
            metaSemanal = 5
        )
        repository.saveProfile(updated)
        ExerciseSeeder.seedExercises(db)
        setFirstLaunch(false)
    }
}

internal fun MainViewModel.runManualLevelSuggestionImpl() {
    val profile = userProfile.value
    val hist = history.value
    val totalWorkouts = hist.size
    val monthsActive = LevelSuggester.getMonthsSinceFirstWorkout(hist)
    val weightIncrease = LevelSuggester.getWeightIncreasePercentage(hist)

    val targetWorkouts = if (profile.nivelExperiencia == "Iniciante") 50 else 120
    val targetMonths = if (profile.nivelExperiencia == "Iniciante") 4 else 12
    val targetIncrease = if (profile.nivelExperiencia == "Iniciante") 15 else 25
    val nextLevelName = if (profile.nivelExperiencia == "Iniciante") "Intermediário" else "Avançado"

    if (profile.nivelExperiencia == "Avançado") {
        forceDiagnosticMessage.value = "Você já está no nível máximo: AVANÇADO! Parabéns pela consistência e força!"
        return
    }

    val suggestion = LevelSuggester.shouldSuggestLevelUp(profile, hist)
    if (suggestion.suggest) {
        showLevelUpSuggestion.value = suggestion
    } else {
        forceDiagnosticMessage.value = """
            Diagnóstico para nível $nextLevelName:
            
            • Treinos: $totalWorkouts / $targetWorkouts concluídos ${if (totalWorkouts >= targetWorkouts) "[OK]" else "[Pendente]"}
            • Meses ativo: $monthsActive / $targetMonths meses ${if (monthsActive >= targetMonths) "[OK]" else "[Pendente]"}
            • Progressão de Carga: $weightIncrease% / $targetIncrease% de aumento ${if (weightIncrease >= targetIncrease) "[OK]" else "[Pendente]"}
            
            Dica: Continue treinando duro! O app sugerirá o próximo nível assim que você atingir todas as metas acima.
        """.trimIndent()
    }
}

internal fun MainViewModel.getWeeklyProgressImpl(): Pair<Int, Int> {
    val zoneId = ZoneId.systemDefault()
    val mondayStartMillis = LocalDate.now(zoneId)
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(zoneId)
        .toInstant()
        .toEpochMilli()

    val gymCount = history.value.count { it.date >= mondayStartMillis }
    val runCount = runningSessions.value.count { it.date >= mondayStartMillis }
    val cardioCount = cardioSessions.value.count { it.date >= mondayStartMillis }
    val completedCount = gymCount + runCount + cardioCount
    val targetWeekly = userProfile.value.metaSemanal.coerceAtLeast(1)
    return Pair(completedCount, targetWeekly)
}

internal fun MainViewModel.loadPresetProfileImpl(preset: UserProfileData) {
    viewModelScope.launch {
        WeightCalculator.activeUserProfile = preset
        WorkoutEngine.clearCache()
        repository.saveProfile(preset)
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.completeInitialProfileSetupImpl(
    name: String,
    gender: String,
    age: Int,
    heightCm: Int,
    weightKg: Float,
    weeklyGoal: Int
) {
    val newProfile = buildInitialUserProfile(
        name = name,
        gender = gender,
        age = age,
        heightCm = heightCm,
        weightKg = weightKg,
        weeklyGoal = weeklyGoal
    ) ?: return

    viewModelScope.launch {
        WeightCalculator.activeUserProfile = newProfile
        WorkoutEngine.clearCache()
        repository.saveProfile(newProfile)
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.updateProfileDataImpl(
    name: String,
    gender: String,
    age: Int,
    height: Int,
    weight: Float,
    experience: String,
    location: String,
    weeklyGoal: Int,
    iconStyle: String
) {
    viewModelScope.launch {
        val updated = userProfile.value.copy(
            nome = name,
            sexo = gender,
            idade = age,
            altura = height,
            heightCm = height,
            peso = weight,
            weightKg = weight,
            nivelExperiencia = experience,
            localTreino = location,
            metaSemanal = weeklyGoal,
            iconStyle = iconStyle
        )
        WeightCalculator.activeUserProfile = updated
        WorkoutEngine.clearCache()
        repository.saveProfile(updated)
        AudioSynth.playTickSound()
    }
}

internal fun MainViewModel.saveBioimpedanceRecordImpl(record: BioimpedanceRecord) {
    viewModelScope.launch {
        val profile = userProfile.value
        val currentList = getBioimpedanceHistory(profile.bioimpedanciaHistoricoJson).toMutableList()

        val unarchived = currentList.filter { !it.archived }.sortedBy { it.date }
        if (unarchived.size >= 2) {
            val oldest = unarchived.first()
            val oldestIndex = currentList.indexOfFirst { it.id == oldest.id }
            if (oldestIndex != -1) {
                currentList[oldestIndex] = currentList[oldestIndex].copy(archived = true)
            }
        }

        currentList.add(record.copy(archived = false))

        val historyJson = serializeBioimpedanceHistory(currentList)
        val updated = profile.copy(
            peso = record.peso,
            imc = record.imc,
            percentualGordura = record.percentualGordura,
            taxaMuscular = record.taxaMuscular,
            massaMagra = record.massaMagra,
            gorduraSubcutanea = record.gorduraSubcutanea,
            gorduraVisceral = record.gorduraVisceral,
            aguaCorporal = record.aguaCorporal,
            massaMuscularEsqueletica = record.massaMuscularEsqueletica,
            massaMuscular = record.massaMuscular,
            massaOssea = record.massaOssea,
            proteina = record.proteina,
            tmb = record.tmb,
            idadeMetabolica = record.idadeMetabolica,
            bioimpedanciaHistoricoJson = historyJson
        )
        repository.saveProfile(updated)
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.deleteBioimpedanceRecordImpl(recordId: String) {
    viewModelScope.launch {
        val profile = userProfile.value
        val currentList = getBioimpedanceHistory(profile.bioimpedanciaHistoricoJson).toMutableList()
        currentList.removeAll { it.id == recordId }
        val historyJson = serializeBioimpedanceHistory(currentList)

        val latest = currentList.filter { !it.archived }.maxByOrNull { it.date }
        val updated = if (latest != null) {
            profile.copy(
                peso = latest.peso,
                imc = latest.imc,
                percentualGordura = latest.percentualGordura,
                taxaMuscular = latest.taxaMuscular,
                massaMagra = latest.massaMagra,
                gorduraSubcutanea = latest.gorduraSubcutanea,
                gorduraVisceral = latest.gorduraVisceral,
                aguaCorporal = latest.aguaCorporal,
                massaMuscularEsqueletica = latest.massaMuscularEsqueletica,
                massaMuscular = latest.massaMuscular,
                massaOssea = latest.massaOssea,
                proteina = latest.proteina,
                tmb = latest.tmb,
                idadeMetabolica = latest.idadeMetabolica,
                bioimpedanciaHistoricoJson = historyJson
            )
        } else {
            profile.copy(bioimpedanciaHistoricoJson = historyJson)
        }
        repository.saveProfile(updated)
    }
}

internal fun getBioimpedanceHistoryImpl(json: String): List<BioimpedanceRecord> {
    if (json.isEmpty() || json == "[]") return emptyList()
    return try {
        val type = Types.newParameterizedType(List::class.java, BioimpedanceRecord::class.java)
        val adapter = JsonUtils.moshi.adapter<List<BioimpedanceRecord>>(type)
        adapter.fromJson(json) ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun serializeBioimpedanceHistoryImpl(list: List<BioimpedanceRecord>): String {
    return try {
        val type = Types.newParameterizedType(List::class.java, BioimpedanceRecord::class.java)
        val adapter = JsonUtils.moshi.adapter<List<BioimpedanceRecord>>(type)
        adapter.toJson(list)
    } catch (_: Exception) {
        "[]"
    }
}

internal fun validateAndFixExtractedDataImpl(
    raw: BioimpedanceRecord,
    profile: UserProfileData
): BioimpedanceRecord {
    val errors = mutableListOf<String>()

    val peso = if (raw.peso in (profile.peso - 5.0f)..(profile.peso + 5.0f)) {
        raw.peso
    } else {
        errors.add("Peso ${raw.peso} fora do esperado (${profile.peso})")
        profile.peso
    }

    val gordura = if (raw.percentualGordura in (profile.percentualGordura - 5.0f)..(profile.percentualGordura + 5.0f)) {
        raw.percentualGordura
    } else {
        errors.add("Gordura ${raw.percentualGordura}% fora do esperado (${profile.percentualGordura}%)")
        profile.percentualGordura
    }

    val alturaMetros = profile.altura / 100.0f
    val imcCalculado = if (alturaMetros > 0) peso / (alturaMetros * alturaMetros) else profile.imc
    val imc = if (java.lang.Math.abs(raw.imc - imcCalculado) < 1.5f) raw.imc else imcCalculado

    val massaMagraEsperada = peso * (1.0f - (gordura / 100.0f))
    val massaMagra = if (raw.massaMagra > 0f && java.lang.Math.abs(raw.massaMagra - massaMagraEsperada) < 5.0f) {
        raw.massaMagra
    } else {
        massaMagraEsperada
    }

    val idadeMetabolica = if (raw.idadeMetabolica in 12..100) raw.idadeMetabolica else profile.idade

    val taxaMuscular = if (raw.taxaMuscular > 0f) raw.taxaMuscular else profile.taxaMuscular
    val gorduraSubcutanea = if (raw.gorduraSubcutanea > 0f) raw.gorduraSubcutanea else profile.gorduraSubcutanea
    val gorduraVisceral = if (raw.gorduraVisceral > 0f) raw.gorduraVisceral else profile.gorduraVisceral
    val aguaCorporal = if (raw.aguaCorporal > 0f) raw.aguaCorporal else profile.aguaCorporal
    val massaMuscularEsqueletica = if (raw.massaMuscularEsqueletica > 0f) raw.massaMuscularEsqueletica else profile.massaMuscularEsqueletica
    val massaMuscular = if (raw.massaMuscular > 0f) raw.massaMuscular else profile.massaMuscular
    val massaOssea = if (raw.massaOssea > 0f) raw.massaOssea else profile.massaOssea
    val proteina = if (raw.proteina > 0f) raw.proteina else profile.proteina
    val tmb = if (raw.tmb > 0) raw.tmb else profile.tmb

    android.util.Log.d("Bioimpedance", "Validação concluída com ${errors.size} correções. Erros: $errors")

    return raw.copy(
        peso = peso,
        imc = imc,
        percentualGordura = gordura,
        taxaMuscular = taxaMuscular,
        massaMagra = massaMagra,
        gorduraSubcutanea = gorduraSubcutanea,
        gorduraVisceral = gorduraVisceral,
        aguaCorporal = aguaCorporal,
        massaMuscularEsqueletica = massaMuscularEsqueletica,
        massaMuscular = massaMuscular,
        massaOssea = massaOssea,
        proteina = proteina,
        tmb = tmb,
        idadeMetabolica = idadeMetabolica
    )
}

internal fun parseBioimpedanceRecordFromJsonImpl(json: String): BioimpedanceRecord {
    try {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val mapAdapter = JsonUtils.moshi.adapter<Map<String, Any>>(type)
        val rootMap = mapAdapter.fromJson(json) ?: throw Exception("Formato inválido de JSON")

        if (rootMap.isEmpty()) {
            throw Exception("Nenhum dado pôde ser extraído da imagem de bioimpedância.")
        }

        val dadosEncontrados = rootMap["dados_encontrados"] as? Map<*, *>

        fun getNestedFloat(key: String, alternativeKeys: List<String>, default: Float): Float {
            if (dadosEncontrados != null) {
                for (altKey in (listOf(key) + alternativeKeys)) {
                    val field = dadosEncontrados[altKey] as? Map<*, *>
                    if (field != null) {
                        val v = field["valor"]
                        if (v != null) {
                            return (v as? Number)?.toFloat() ?: default
                        }
                    }
                }
            }
            for (altKey in (listOf(key) + alternativeKeys)) {
                val v = rootMap[altKey]
                if (v != null) {
                    return (v as? Number)?.toFloat() ?: default
                }
            }
            return default
        }

        fun getNestedInt(key: String, alternativeKeys: List<String>, default: Int): Int {
            if (dadosEncontrados != null) {
                for (altKey in (listOf(key) + alternativeKeys)) {
                    val field = dadosEncontrados[altKey] as? Map<*, *>
                    if (field != null) {
                        val v = field["valor"]
                        if (v != null) {
                            return (v as? Number)?.toInt() ?: default
                        }
                    }
                }
            }
            for (altKey in (listOf(key) + alternativeKeys)) {
                val v = rootMap[altKey]
                if (v != null) {
                    return (v as? Number)?.toInt() ?: default
                }
            }
            return default
        }

        var parsedTime = System.currentTimeMillis()
        val dateStr = (rootMap["data_extracao"] as? String) ?: (rootMap["dateStr"] as? String)
        if (!dateStr.isNullOrBlank()) {
            try {
                val formats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd", "dd/MM/yyyy HH:mm", "dd/MM/yyyy")
                for (fmt in formats) {
                    try {
                        val sdf = SimpleDateFormat(fmt, Locale.getDefault())
                        val d = sdf.parse(dateStr)
                        if (d != null) {
                            parsedTime = d.time
                            break
                        }
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }

        return BioimpedanceRecord(
            id = "bio_" + UUID.randomUUID().toString(),
            date = parsedTime,
            peso = getNestedFloat("peso", emptyList(), 0.0f),
            imc = getNestedFloat("imc", emptyList(), 0.0f),
            percentualGordura = getNestedFloat("gordura", listOf("percentualGordura"), 0.0f),
            taxaMuscular = getNestedFloat("taxa_muscular", listOf("taxaMuscular"), 0.0f),
            massaMagra = getNestedFloat("massa_magra", listOf("massaMagra"), 0.0f),
            gorduraSubcutanea = getNestedFloat("gordura_subcutanea", listOf("gorduraSubcutanea"), 0.0f),
            gorduraVisceral = getNestedFloat("gordura_visceral", listOf("gorduraVisceral"), 0.0f),
            aguaCorporal = getNestedFloat("agua_corporal", listOf("aguaCorporal"), 0.0f),
            massaMuscularEsqueletica = getNestedFloat("massa_muscular_esqueletica", listOf("massaMuscularEsqueletica"), 0.0f),
            massaMuscular = getNestedFloat("massa_muscular", listOf("massaMuscular"), 0.0f),
            massaOssea = getNestedFloat("massa_ossea", listOf("massaOssea"), 0.0f),
            proteina = getNestedFloat("proteina", emptyList(), 0.0f),
            tmb = getNestedInt("tmb", emptyList(), 0),
            idadeMetabolica = getNestedInt("idade_metabolica", listOf("idadeMetabolica"), 0)
        )
    } catch (e: Exception) {
        throw Exception(e.message ?: "Erro ao decodificar dados de bioimpedância.")
    }
}

internal fun MainViewModel.scanCardioImpl(
    base64Image: String,
    onResult: (CardioSession) -> Unit,
    onError: (String) -> Unit
) {
    viewModelScope.launch {
        isAiLoading.value = true
        try {
            val jsonString = GeminiService.extractCardioFromImage(base64Image)
            val session = parseCardioSessionFromJson(jsonString)
            onResult(session)
        } catch (e: Exception) {
            onError(e.message ?: "Erro desconhecido")
        } finally {
            isAiLoading.value = false
        }
    }
}

internal fun MainViewModel.saveCardioSessionImpl(session: CardioSession) {
    viewModelScope.launch {
        val unarchived = cardioSessions.value.filter { !it.archived }.sortedBy { it.date }
        if (unarchived.size >= 2) {
            val oldest = unarchived.first()
            repository.logCardio(oldest.copy(archived = true))
        }
        repository.logCardio(session.copy(archived = false))
        AudioSynth.playChimeSound()
    }
}

internal fun MainViewModel.logCardioActivityImpl(type: String, durationMin: Int, caloriesBurned: Int) {
    viewModelScope.launch {
        val unarchived = cardioSessions.value.filter { !it.archived }.sortedBy { it.date }
        if (unarchived.size >= 2) {
            val oldest = unarchived.first()
            repository.logCardio(oldest.copy(archived = true))
        }
        val session = CardioSession(
            id = "cardio_${UUID.randomUUID()}",
            type = type,
            durationMinutes = durationMin,
            calories = caloriesBurned,
            archived = false
        )
        repository.logCardio(session)
        AudioSynth.playChimeSound()
    }
}

internal fun parseCardioSessionFromJsonImpl(json: String): CardioSession {
    try {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val mapAdapter = JsonUtils.moshi.adapter<Map<String, Any>>(type)
        val map = mapAdapter.fromJson(json) ?: throw Exception("Formato inválido de JSON")

        if (map.isEmpty()) {
            throw Exception("Nenhum dado pôde ser extraído da imagem do smartwatch.")
        }

        fun getFloat(key: String, default: Float): Float {
            val v = map[key] ?: return default
            return (v as? Number)?.toFloat() ?: default
        }
        fun getInt(key: String, default: Int): Int {
            val v = map[key] ?: return default
            return (v as? Number)?.toInt() ?: default
        }
        fun getString(key: String, default: String): String {
            return map[key]?.toString() ?: default
        }

        val durationSeconds = getInt("durationSeconds", 0)
        val minutes = if (durationSeconds > 0) (durationSeconds / 60).coerceAtLeast(1) else getInt("durationMinutes", 0)
        val distance = getFloat("distance", 0.0f)

        if (distance <= 0.0f && durationSeconds <= 0 && minutes <= 0) {
            throw Exception("Não foi possível ler distância nem duração válidas no print de cardio.")
        }

        val dateStr = getString("date", "")
        var timestamp = System.currentTimeMillis()
        if (dateStr.isNotEmpty()) {
            try {
                val formats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd", "dd/MM/yyyy HH:mm", "dd/MM/yyyy")
                for (fmt in formats) {
                    try {
                        val sdf = SimpleDateFormat(fmt, Locale.getDefault())
                        val d = sdf.parse(dateStr)
                        if (d != null) {
                            timestamp = d.time
                            break
                        }
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }

        return CardioSession(
            id = "cardio_" + UUID.randomUUID().toString(),
            type = getString("type", "Corrida"),
            durationMinutes = minutes,
            calories = getInt("calories", 0),
            date = timestamp,
            distance = distance,
            durationSeconds = durationSeconds,
            avgHr = getInt("avgHr", 0),
            steps = getInt("steps", 0),
            pace = getString("pace", ""),
            fatBurnZone = getFloat("fatBurnZone", 0.0f),
            anaerobicZone = getFloat("anaerobicZone", 0.0f),
            limitZone = getFloat("limitZone", 0.0f)
        )
    } catch (e: Exception) {
        throw Exception(e.message ?: "Erro ao decodificar dados do smartwatch.")
    }
}

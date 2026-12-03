package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdvancedRunningMetrics
import com.example.data.model.DataConfidenceLevel
import com.example.data.model.DataSourceType
import com.example.data.model.MetricProvenance
import com.example.data.model.OfficialRaceRecord
import com.example.data.model.RunningSession
import com.example.data.model.RunningShoe
import com.example.data.model.UpcomingRaceEvent
import com.example.data.model.toGpsTrackPoints
import com.example.data.model.toOfficialRaceRecords
import com.example.data.model.toOfficialRacesJson
import com.example.data.model.toUpcomingRaceEvents
import com.example.data.model.toUpcomingRacesJson
import com.example.data.model.withRaceClassification
import com.example.engine.RunningProgramManager
import com.example.services.UpcomingRaceReminderScheduler
import com.example.utils.AudioSynth
import com.example.utils.CrashLog
import com.example.utils.JsonUtils
import com.squareup.moshi.Types
import kotlinx.coroutines.launch
import kotlin.math.round

internal fun MainViewModel.savePersistedRunningShoesImpl(shoes: List<RunningShoe>) {
    try {
        val type = Types.newParameterizedType(List::class.java, RunningShoe::class.java)
        val adapter = JsonUtils.moshi.adapter<List<RunningShoe>>(type)
        val json = adapter.toJson(shoes)
        sharedPrefs.edit()
            .putBoolean("running_shoes_initialized", true)
            .putString("running_shoes_json", json)
            .apply()
    } catch (e: Exception) {
        CrashLog.record(e, "MainViewModel.savePersistedRunningShoes")
    }
}

internal fun MainViewModel.loadPersistedRunningShoesImpl(): List<RunningShoe> {
    return try {
        if (sharedPrefs.contains("running_shoes_json")) {
            if (!sharedPrefs.getBoolean("running_shoes_initialized", false)) {
                sharedPrefs.edit().putBoolean("running_shoes_initialized", true).apply()
            }
            val json = sharedPrefs.getString("running_shoes_json", "[]") ?: "[]"
            val type = Types.newParameterizedType(List::class.java, RunningShoe::class.java)
            val adapter = JsonUtils.moshi.adapter<List<RunningShoe>>(type)
            adapter.fromJson(json) ?: emptyList()
        } else {
            savePersistedRunningShoesImpl(emptyList())
            emptyList()
        }
    } catch (e: Exception) {
        CrashLog.record(e, "MainViewModel.loadPersistedRunningShoes")
        emptyList()
    }
}

internal fun MainViewModel.loadPersistedOfficialRacesImpl(): List<OfficialRaceRecord> {
    return try {
        val vaultJson = officialRacesVaultPrefs.getString("official_races_json_v1", null)
        val mainJson = sharedPrefs.getString("official_races_json_v1", null)
        val rawJson = if (!vaultJson.isNullOrBlank() && vaultJson != "[]") vaultJson else mainJson
        val parsed = rawJson.toOfficialRaceRecords().filterNot {
            it.id.startsWith("race_from_") && it.raceName.contains("Semana 4", ignoreCase = true)
        }
        if (parsed.isNotEmpty() && (vaultJson.isNullOrBlank() || vaultJson == "[]")) {
            officialRacesVaultPrefs.edit().putString("official_races_json_v1", parsed.toOfficialRacesJson()).apply()
        }
        parsed
    } catch (e: Exception) {
        CrashLog.record(e, "MainViewModel.loadPersistedOfficialRaces")
        emptyList()
    }
}

internal fun MainViewModel.savePersistedOfficialRacesImpl(list: List<OfficialRaceRecord>) {
    try {
        val sorted = list.sortedByDescending { it.dateMillis }
        val json = sorted.toOfficialRacesJson()
        officialRacesVaultPrefs.edit().putString("official_races_json_v1", json).apply()
        sharedPrefs.edit().putString("official_races_json_v1", json).apply()
    } catch (e: Exception) {
        CrashLog.record(e, "MainViewModel.savePersistedOfficialRaces")
    }
}

internal fun MainViewModel.saveOfficialRaceRecordImpl(record: OfficialRaceRecord) {
    val current = _officialRaces.value
    val updated = (current.filter {
        it.id != record.id &&
            (record.linkedRunSessionId.isNullOrBlank() || it.linkedRunSessionId != record.linkedRunSessionId)
    } + record).sortedByDescending { it.dateMillis }
    _officialRaces.value = updated
    savePersistedOfficialRacesImpl(updated)
    record.linkedRunSessionId?.takeIf { it.isNotBlank() }?.let { linkedId ->
        updateRunningSessionClassification(
            sessionId = linkedId,
            isRace = true,
            raceName = record.raceName
        )
    }
}

internal fun MainViewModel.deleteOfficialRaceRecordImpl(raceId: String) {
    val updated = _officialRaces.value.filter { it.id != raceId }.sortedByDescending { it.dateMillis }
    _officialRaces.value = updated
    savePersistedOfficialRacesImpl(updated)
    officialRacesVaultPrefs.edit().putBoolean("deleted_race_$raceId", true).apply()
}

internal fun MainViewModel.loadPersistedUpcomingRacesImpl(): List<UpcomingRaceEvent> {
    return try {
        val json = sharedPrefs.getString("upcoming_races_json_v1", null)
        json.toUpcomingRaceEvents().sortedBy { it.raceDateMillis }
    } catch (e: Exception) {
        emptyList()
    }
}

internal fun MainViewModel.savePersistedUpcomingRacesImpl(list: List<UpcomingRaceEvent>) {
    try {
        val sorted = list.sortedBy { it.raceDateMillis }
        val json = sorted.toUpcomingRacesJson()
        sharedPrefs.edit().putString("upcoming_races_json_v1", json).apply()
    } catch (e: Exception) {
        CrashLog.record(e, "MainViewModel.savePersistedUpcomingRaces")
    }
}

internal fun MainViewModel.saveUpcomingRaceEventImpl(event: UpcomingRaceEvent) {
    val current = _upcomingRaces.value
    val updated = (current.filter { it.id != event.id } + event).sortedBy { it.raceDateMillis }
    _upcomingRaces.value = updated
    savePersistedUpcomingRacesImpl(updated)
    UpcomingRaceReminderScheduler.scheduleAlarmsForRace(getApplication<Application>(), event)
}

internal fun MainViewModel.deleteUpcomingRaceEventImpl(eventId: String) {
    val target = _upcomingRaces.value.find { it.id == eventId }
    val updated = _upcomingRaces.value.filter { it.id != eventId }.sortedBy { it.raceDateMillis }
    _upcomingRaces.value = updated
    savePersistedUpcomingRacesImpl(updated)
    if (target != null) {
        UpcomingRaceReminderScheduler.cancelAlarmsForRace(getApplication<Application>(), target)
    }
}

internal fun MainViewModel.loadPersistedPlanDayOverrideImpl(): Pair<Int, Int>? {
    val w = sharedPrefs.getInt("manual_plan_week_override", -1)
    val d = sharedPrefs.getInt("manual_plan_day_override", -1)
    return if (w in 1..10 && d in 1..3) Pair(w, d) else null
}

internal fun MainViewModel.setManualPlanDayOverrideImpl(weekNumber: Int, dayNumber: Int) {
    val safeW = weekNumber.coerceIn(1, 10)
    val safeD = dayNumber.coerceIn(1, 3)
    _manualPlanDayOverride.value = Pair(safeW, safeD)
    sharedPrefs.edit()
        .putInt("manual_plan_week_override", safeW)
        .putInt("manual_plan_day_override", safeD)
        .apply()
}

internal fun MainViewModel.clearManualPlanDayOverrideImpl() {
    _manualPlanDayOverride.value = null
    sharedPrefs.edit()
        .remove("manual_plan_week_override")
        .remove("manual_plan_day_override")
        .apply()
}

internal fun MainViewModel.updateSessionShoeImpl(sessionId: String, newShoeName: String?) {
    viewModelScope.launch {
        val currentSession = runningSessions.value.find { it.id == sessionId } ?: return@launch
        val oldShoe = currentSession.shoeName
        val trimmedNewShoe = newShoeName?.trim()?.ifBlank { null }
        if (oldShoe == trimmedNewShoe) return@launch

        val updatedSession = currentSession.copy(shoeName = trimmedNewShoe)
        repository.saveRunningSession(updatedSession)
        if (selectedDetailSession.value?.id == sessionId) {
            selectedDetailSession.value = updatedSession
        }
        if (selectedShareSession.value?.id == sessionId) {
            selectedShareSession.value = updatedSession
        }

        if (!trimmedNewShoe.isNullOrBlank()) {
            val exists = _runningShoes.value.any { shoeMatches(it, trimmedNewShoe) }
            if (!exists) {
                val newShoe = RunningShoe(
                    name = trimmedNewShoe,
                    brand = "Corrida",
                    initialDistanceKm = 0f,
                    totalDistanceKm = 0f,
                    maxDistanceKm = 600f,
                    isDefault = false
                )
                _runningShoes.value = _runningShoes.value + newShoe
            }
        }

        val updatedSessions = runningSessions.value.map { if (it.id == sessionId) updatedSession else it }
        recalculateAndPersistShoeMileage(updatedSessions)
    }
}

internal fun MainViewModel.updateRunningSessionClassificationImpl(
    sessionId: String,
    isRace: Boolean,
    raceName: String?
) {
    viewModelScope.launch {
        val currentSession = runningSessions.value.find { it.id == sessionId }
            ?: selectedDetailSession.value?.takeIf { it.id == sessionId }
            ?: return@launch
        val updatedSession = currentSession.withRaceClassification(
            isRace = isRace,
            raceName = raceName
        )
        repository.saveRunningSession(updatedSession)
        if (selectedDetailSession.value?.id == sessionId) {
            selectedDetailSession.value = updatedSession
        }
        if (selectedShareSession.value?.id == sessionId) {
            selectedShareSession.value = updatedSession
        }
    }
}

internal fun MainViewModel.saveRunningSessionAiReportImpl(sessionId: String, reportText: String) {
    viewModelScope.launch {
        val currentSession = runningSessions.value.find { it.id == sessionId }
            ?: selectedDetailSession.value?.takeIf { it.id == sessionId }
            ?: return@launch
        val updated = currentSession.copy(aiCoachReport = reportText)
        repository.saveRunningSession(updated)
        if (selectedDetailSession.value?.id == sessionId) {
            selectedDetailSession.value = updated
        }
        if (selectedShareSession.value?.id == sessionId) {
            selectedShareSession.value = updated
        }
    }
}

internal fun MainViewModel.syncWatchMetricsForRunningSessionImpl(
    sessionId: String,
    officialDistanceKm: Float,
    avgHrBpm: Int?,
    maxHrBpm: Int?,
    totalSteps: Int?,
    avgCadenceSpm: Int?,
    avgStrideCm: Int?,
    activeCaloriesKcal: Int?,
    totalCaloriesKcal: Int?
) {
    viewModelScope.launch {
        val currentSession = runningSessions.value.find { it.id == sessionId }
            ?: selectedDetailSession.value?.takeIf { it.id == sessionId }
            ?: return@launch

        val hasMainRunIsolation = currentSession.mainRunDistanceMeters != null &&
            currentSession.mainRunDistanceMeters > 0 &&
            currentSession.mainRunDurationSec != null &&
            currentSession.mainRunDurationSec > 0 &&
            (currentSession.mainRunDurationSec < currentSession.durationSec || currentSession.mainRunDistanceMeters < currentSession.distanceMeters)

        val effectiveDurationSec = (if (hasMainRunIsolation) currentSession.mainRunDurationSec!! else currentSession.durationSec).coerceAtLeast(1)
        val newEffectiveDistMeters = (officialDistanceKm.coerceAtLeast(0.05f) * 1000f).toInt().coerceAtLeast(50)

        val warmupExtraMeters = if (hasMainRunIsolation) {
            (currentSession.distanceMeters - (currentSession.mainRunDistanceMeters ?: currentSession.distanceMeters)).coerceAtLeast(0)
        } else 0
        val newTotalDistanceMeters = if (hasMainRunIsolation) {
            newEffectiveDistMeters + warmupExtraMeters
        } else {
            newEffectiveDistMeters
        }

        val newAvgPaceSecPerKm = ((effectiveDurationSec * 1000.0) / newEffectiveDistMeters.toDouble()).toInt().coerceIn(140, 1200)
        val cleanAvgHr = avgHrBpm?.takeIf { it in 45..230 } ?: currentSession.avgHr
        val cleanMaxHr = maxHrBpm?.takeIf { it in 50..240 }?.let { maxOf(it, cleanAvgHr ?: 0) } ?: currentSession.maxHr

        val speedMetersPerMin = newEffectiveDistMeters.toDouble() / (effectiveDurationSec.toDouble() / 60.0)
        val recalculatedEf = if (cleanAvgHr != null && cleanAvgHr > 0) {
            round((speedMetersPerMin / cleanAvgHr.toDouble()) * 100.0) / 100.0
        } else {
            currentSession.advancedMetrics?.efficiencyFactorMeterPerBeat
        }

        val totalSessionDurationSec = currentSession.durationSec.coerceAtLeast(effectiveDurationSec)
        val resolvedSteps = totalSteps?.takeIf { it > 0 }
            ?: if (avgCadenceSpm != null && avgCadenceSpm > 0) {
                round(avgCadenceSpm * (totalSessionDurationSec / 60f)).toInt()
            } else null

        val calcCadenceStride = if (resolvedSteps != null && resolvedSteps > 0) {
            com.example.maxrun.calculateCadenceAndStride(
                totalSteps = resolvedSteps,
                totalDurationSec = totalSessionDurationSec.toLong(),
                mainBlockSteps = null,
                mainBlockDurationSec = if (hasMainRunIsolation) effectiveDurationSec.toLong() else null,
                totalDistanceMeters = newTotalDistanceMeters.toDouble(),
                maxWindowCadencePpm = null,
                maxWindowStrideCm = null
            )
        } else null

        val resolvedCadence = avgCadenceSpm?.takeIf { it in 80..230 }
            ?: calcCadenceStride?.avgCadencePpm?.takeIf { it in 80..230 }

        val resolvedStrideCm = avgStrideCm?.takeIf { it in 40..220 }
            ?: calcCadenceStride?.avgStrideCm?.takeIf { it in 40..220 }

        val existingAdv = currentSession.advancedMetrics ?: AdvancedRunningMetrics()
        val updatedAdv = existingAdv.copy(
            efficiencyFactorMeterPerBeat = recalculatedEf,
            watchSyncedSteps = resolvedSteps ?: existingAdv.watchSyncedSteps,
            watchSyncedCadenceSpm = resolvedCadence ?: existingAdv.watchSyncedCadenceSpm,
            watchSyncedStrideCm = resolvedStrideCm ?: existingAdv.watchSyncedStrideCm,
            watchSyncedActiveKcal = activeCaloriesKcal?.takeIf { it > 0 } ?: existingAdv.watchSyncedActiveKcal,
            watchSyncedTotalKcal = totalCaloriesKcal?.takeIf { it > 0 } ?: existingAdv.watchSyncedTotalKcal
        )

        val updatedProvenance = if (cleanAvgHr != null && cleanAvgHr > 0) {
            MetricProvenance(
                source = DataSourceType.OPTICAL_PPG_WATCH,
                deviceName = "Smartwatch (Mi Fitness)",
                confidence = DataConfidenceLevel.MODERATE
            )
        } else {
            currentSession.hrProvenance
        }

        val updatedSession = currentSession.copy(
            distanceMeters = newTotalDistanceMeters,
            mainRunDistanceMeters = if (hasMainRunIsolation) newEffectiveDistMeters else currentSession.mainRunDistanceMeters,
            avgPaceSecPerKm = newAvgPaceSecPerKm,
            mainRunAvgPaceSecPerKm = if (hasMainRunIsolation) newAvgPaceSecPerKm else currentSession.mainRunAvgPaceSecPerKm,
            avgHr = cleanAvgHr,
            maxHr = cleanMaxHr,
            hrProvenance = updatedProvenance,
            advancedMetrics = updatedAdv
        )

        repository.saveRunningSession(updatedSession)
        if (selectedDetailSession.value?.id == sessionId) {
            selectedDetailSession.value = updatedSession
        }
        if (selectedShareSession.value?.id == sessionId) {
            selectedShareSession.value = updatedSession
        }

        val updatedList = runningSessions.value.map { if (it.id == sessionId) updatedSession else it }
        recalculateAndPersistShoeMileage(updatedList)
    }
}

internal fun MainViewModel.saveRunnerBaselinePaceImpl(baselinePaceMinPerKm: Float, updateTimestamp: Boolean) {
    viewModelScope.launch {
        repository.updateRunnerBaselinePace(baselinePaceMinPerKm)
        if (updateTimestamp) {
            val now = System.currentTimeMillis()
            lastPaceCalibrationTimestamp.value = now
            sharedPrefs.edit().putLong("last_pace_calibration_timestamp", now).apply()
        }
    }
}

internal fun shoeMatchesImpl(shoe: RunningShoe, sessionShoeName: String?): Boolean {
    if (sessionShoeName.isNullOrBlank()) return false
    val trimmed = sessionShoeName.trim()
    if (shoe.id.equals(trimmed, ignoreCase = true)) return true
    if (shoe.name.equals(trimmed, ignoreCase = true)) return true
    val fullBrandAndName = "${shoe.brand} ${shoe.name}".trim()
    if (fullBrandAndName.equals(trimmed, ignoreCase = true)) return true
    if (trimmed.equals("${shoe.name} ${shoe.brand}".trim(), ignoreCase = true)) return true
    if (shoe.name.length >= 3 && (trimmed.contains(shoe.name, ignoreCase = true) || shoe.name.contains(trimmed, ignoreCase = true))) {
        return true
    }
    return false
}

internal fun MainViewModel.recalculateAndPersistShoeMileageImpl(sessionsList: List<RunningSession>?) {
    val currentShoes = _runningShoes.value
    val sessions = sessionsList ?: runningSessions.value
    if (currentShoes.isEmpty()) return
    val updatedList = currentShoes.map { shoe ->
        val linkedMeters = sessions
            .filter { s -> shoeMatches(shoe, s.shoeName) }
            .sumOf { it.distanceMeters.toLong() }
        val linkedKm = (linkedMeters / 1000.0).toFloat()
        val baseInitial = shoe.initialDistanceKm.coerceAtLeast(0f)
        val calculatedTotal = baseInitial + linkedKm
        val lifespan = if (shoe.maxLifespanKm > 0f && shoe.maxLifespanKm != 600f) shoe.maxLifespanKm else shoe.maxDistanceKm
        shoe.copy(
            initialDistanceKm = baseInitial,
            totalDistanceKm = calculatedTotal,
            maxDistanceKm = lifespan,
            maxLifespanKm = lifespan
        )
    }
    _runningShoes.value = updatedList
    savePersistedRunningShoesImpl(updatedList)
}

internal fun MainViewModel.addRunningShoeImpl(shoe: RunningShoe) {
    val isFirstShoe = _runningShoes.value.isEmpty()
    val shoeToAdd = if (isFirstShoe) shoe.copy(isDefault = true) else shoe
    val newList = if (shoeToAdd.isDefault) {
        _runningShoes.value.map { it.copy(isDefault = false) } + shoeToAdd
    } else {
        _runningShoes.value + shoeToAdd
    }
    _runningShoes.value = newList
    recalculateAndPersistShoeMileage()
}

internal fun MainViewModel.updateRunningShoeImpl(updatedShoe: RunningShoe) {
    val newList = _runningShoes.value.map { shoe ->
        if (shoe.id == updatedShoe.id) updatedShoe
        else if (updatedShoe.isDefault) shoe.copy(isDefault = false)
        else shoe
    }
    _runningShoes.value = newList
    recalculateAndPersistShoeMileage()
}

internal fun MainViewModel.setDefaultRunningShoeImpl(shoeId: String) {
    val newList = _runningShoes.value.map { shoe ->
        shoe.copy(isDefault = (shoe.id == shoeId))
    }
    _runningShoes.value = newList
    savePersistedRunningShoesImpl(newList)
}

internal fun MainViewModel.retireRunningShoeImpl(shoeId: String) {
    val newList = _runningShoes.value.map { shoe ->
        if (shoe.id == shoeId) shoe.copy(isRetired = true, isDefault = false) else shoe
    }
    _runningShoes.value = newList
    savePersistedRunningShoesImpl(newList)
}

internal fun MainViewModel.deleteRunningShoeImpl(shoeId: String) {
    val newList = _runningShoes.value.filter { it.id != shoeId }
    _runningShoes.value = newList
    savePersistedRunningShoesImpl(newList)
}

internal fun MainViewModel.adjustShoeDistanceImpl(shoeName: String, deltaKm: Float) {
    if (deltaKm == 0f || shoeName.isBlank()) return
    val newList = _runningShoes.value.map { shoe ->
        if (shoeMatches(shoe, shoeName)) {
            val newInitial = (shoe.initialDistanceKm + deltaKm).coerceAtLeast(0f)
            shoe.copy(initialDistanceKm = newInitial)
        } else {
            shoe
        }
    }
    _runningShoes.value = newList
    recalculateAndPersistShoeMileage()
}

internal fun MainViewModel.saveRunningSessionImpl(session: RunningSession) {
    viewModelScope.launch {
        val alreadyExisted = runningSessions.value.any { it.id == session.id }
        repository.saveRunningSession(session)
        if (selectedDetailSession.value?.id == session.id) {
            selectedDetailSession.value = session
        }
        if (selectedShareSession.value?.id == session.id) {
            selectedShareSession.value = session
        }
        if (!session.routePointsJson.isNullOrBlank()) {
            try {
                val trackPoints = session.routePointsJson.toGpsTrackPoints(session.id)
                if (trackPoints.isNotEmpty()) {
                    db.gpsTrackPointDao().insertAll(trackPoints)
                }
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Error saving track points to Room", e)
            }
        }
        val currentList = runningSessions.value.filter { it.id != session.id } + session
        recalculateAndPersistShoeMileage(currentList)

        val isPlanSession = !alreadyExisted &&
            session.weekNumber in 1..10 &&
            !session.isGentleMode &&
            session.sessionType != "GENTLE_WALK" &&
            !RunningProgramManager.isFreeOrRaceSessionType(session.sessionType) &&
            !RunningProgramManager.isEffectiveFreeRun(session)
        if (isPlanSession) {
            val w = session.weekNumber.coerceIn(1, 10)
            val d = session.dayNumber.coerceIn(1, 3)
            val (nextW, nextD) = when {
                d == 1 -> Pair(w, 2)
                d == 2 -> Pair(w, 3)
                else -> if (w < 10) Pair(w + 1, 1) else Pair(10, 3)
            }
            setManualPlanDayOverride(nextW, nextD)
        }
    }
}

internal fun MainViewModel.deleteRunningSessionImpl(sessionId: String) {
    viewModelScope.launch {
        val deletedSession = runningSessions.value.find { it.id == sessionId }
        val remainingSessions = runningSessions.value.filter { it.id != sessionId }
        repository.deleteRunningSession(sessionId)
        recalculateAndPersistShoeMileage(remainingSessions)
        if (deletedSession != null &&
            deletedSession.weekNumber in 1..10 &&
            !deletedSession.isGentleMode &&
            deletedSession.sessionType != "GENTLE_WALK" &&
            !RunningProgramManager.isFreeOrRaceSessionType(deletedSession.sessionType) &&
            !RunningProgramManager.isEffectiveFreeRun(deletedSession)
        ) {
            setManualPlanDayOverride(deletedSession.weekNumber, deletedSession.dayNumber)
        }
        homeRecommendationVersion.value++
        AudioSynth.playTickSound()
    }
}

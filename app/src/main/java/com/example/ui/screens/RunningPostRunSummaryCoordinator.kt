package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.model.PreRunCheckIn
import com.example.data.model.RecordedKmSplit
import com.example.data.model.RunningSession
import com.example.data.model.RunningShoe
import com.example.data.model.SessionExecutionAudit
import com.example.data.model.UserProfileData
import com.example.data.model.buildExecutedIntervalsForSession
import com.example.data.model.calculateSrpeLoadUa
import com.example.data.model.resolveHrMetricProvenance
import com.example.data.model.resolveValidWeightKgOrNull
import com.example.data.model.safeRoundToInt
import com.example.data.model.toHrTimelineList
import com.example.data.model.toJsonString
import com.example.data.model.toRoutePointItems
import com.example.engine.RunningWorkoutPlan
import com.example.services.HeartRateBleManager
import com.example.services.RunTracker
import com.example.services.RunningDailyReminderManager
import com.example.services.ai.AiPhysiologistAnalyzer
import com.example.ui.components.RunRoutePhotoManager
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.AudioSynth
import java.util.UUID

@Composable
internal fun RunningPostRunSummaryCoordinator(
    context: Context,
    viewModel: MainViewModel,
    plan: RunningWorkoutPlan,
    selectedDayNumberForSession: Int,
    completedDurationSec: Int,
    selectedEnvironment: String,
    isGentleModeSession: Boolean,
    measuredDistanceMeters: Int,
    completedSkippedIndices: Set<Int>,
    runningShoes: List<RunningShoe>,
    userProfile: UserProfileData,
    completedMainRunDurationSec: Int,
    completedMainRunDistanceMeters: Int,
    completedRecordedSplits: List<RecordedKmSplit>,
    completedHrTimelineStr: String,
    completedRoutePointsJson: String?,
    wasSessionAutoSaved: Boolean,
    runningHistory: List<RunningSession>,
    bleManager: HeartRateBleManager,
    connectedDeviceName: String?,
    autoSavedSessionId: String?,
    autoSavedSessionTimestamp: Long,
    activePreRunCheckIn: PreRunCheckIn?,
    latestRpeCr10: Int?,
    latestSrpeLoadUa: Int?,
    latestExecutionAudit: SessionExecutionAudit?,
    selectedWeek: Int,
    selectedDay: Int,
    onAnamnesisVersionIncrement: () -> Unit,
    onUpdateScientificTelemetry: (Int?, Int?, SessionExecutionAudit?) -> Unit,
    onSessionSavedCleanup: () -> Unit,
    onDiscardOrDismissCleanup: (isDiscard: Boolean) -> Unit
) {
    var isSavingRun by remember { mutableStateOf(false) }
    val completedHrSamples = remember(completedHrTimelineStr) {
        completedHrTimelineStr.toHrTimelineList().filter { it in 45..230 }
    }
    val summaryAvgHr = bleManager.getAverageBpm()?.takeIf { it > 0 }
        ?: completedHrSamples.takeIf { it.isNotEmpty() }?.average()?.safeRoundToInt()
        ?: completedRecordedSplits.mapNotNull { it.avgHr?.takeIf { v -> v > 0 } }.takeIf { it.isNotEmpty() }?.average()?.safeRoundToInt()
    val summaryMaxHr = bleManager.getMaxBpm()?.takeIf { it > 0 }
        ?: completedHrSamples.maxOrNull()
        ?: summaryAvgHr

    fun buildFinalSession(
        distanceMeters: Int,
        rpe: Int,
        notes: String?,
        sessionEnv: String,
        painResponse: String?,
        shoeName: String?
    ): Pair<RunningSession, Pair<Int, String?>> {
        val effectiveMainDist = if (completedMainRunDistanceMeters > 0) {
            completedMainRunDistanceMeters
        } else if (distanceMeters > 0 && completedMainRunDurationSec in 1 until completedDurationSec) {
            val warmupCooldownSec = (completedDurationSec - completedMainRunDurationSec).coerceAtLeast(0)
            val warmupCooldownMeters = ((warmupCooldownSec * (5000.0 / 3600.0)).toInt()).coerceAtMost((distanceMeters * 0.45).toInt())
            (distanceMeters - warmupCooldownMeters).coerceAtLeast(1)
        } else 0

        val hasMainRunIsolation = effectiveMainDist > 0 && completedMainRunDurationSec > 0 &&
            (completedMainRunDurationSec < completedDurationSec || effectiveMainDist < distanceMeters)

        val mainOnlyAvgPace = if (hasMainRunIsolation && effectiveMainDist > 0) {
            ((completedMainRunDurationSec.toDouble() / effectiveMainDist.toDouble()) * 1000.0).safeRoundToInt()
        } else if (distanceMeters > 0) {
            ((completedDurationSec * 1000.0) / distanceMeters.toDouble()).safeRoundToInt()
        } else {
            0
        }
        val globalAvgPace = if (distanceMeters > 0) {
            ((completedDurationSec * 1000.0) / distanceMeters.toDouble()).safeRoundToInt()
        } else {
            mainOnlyAvgPace
        }

        val finalSplitsJson = if (completedRecordedSplits.isNotEmpty()) {
            completedRecordedSplits.toJsonString()
        } else null

        val finalHrTimeline = completedHrTimelineStr.ifBlank { bleManager.getHrTimelineString() }.ifBlank { null }
        val parsedHrSamples = finalHrTimeline.toHrTimelineList().filter { it in 45..230 }
        val resolvedAvgHr = bleManager.getAverageBpm()?.takeIf { it > 0 }
            ?: parsedHrSamples.takeIf { it.isNotEmpty() }?.average()?.safeRoundToInt()
            ?: completedRecordedSplits.mapNotNull { it.avgHr?.takeIf { v -> v > 0 } }.takeIf { it.isNotEmpty() }?.average()?.safeRoundToInt()
        val resolvedMaxHr = bleManager.getMaxBpm()?.takeIf { it > 0 }
            ?: parsedHrSamples.maxOrNull()
            ?: resolvedAvgHr
        val finalRoutePointsJson = completedRoutePointsJson?.takeIf { it.isNotBlank() }
            ?: if (RunTracker.recordedPoints.isNotEmpty()) RunTracker.getRoutePointsJson() else null

        val effectiveDistToSave = if (distanceMeters > 0) distanceMeters else measuredDistanceMeters
        val resolvedRpeCr10 = latestRpeCr10 ?: rpe.takeIf { it in 1..10 }
        val resolvedSrpeUa = latestSrpeLoadUa ?: calculateSrpeLoadUa(completedDurationSec, resolvedRpeCr10)
        val resolvedHrProvenance = resolveHrMetricProvenance(
            connectedDeviceName = connectedDeviceName,
            hasHrData = (resolvedAvgHr ?: 0) > 0 || (resolvedMaxHr ?: 0) > 0 || !finalHrTimeline.isNullOrBlank()
        )
        val session = RunningSession(
            id = autoSavedSessionId ?: UUID.randomUUID().toString(),
            date = autoSavedSessionTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis(),
            weekNumber = plan.weekNumber,
            dayNumber = selectedDayNumberForSession,
            sessionType = plan.sessionType,
            durationSec = completedDurationSec,
            distanceMeters = effectiveDistToSave,
            avgPaceSecPerKm = globalAvgPace,
            rpe = rpe.takeIf { it in 1..10 } ?: 0,
            notes = notes,
            environment = sessionEnv,
            painResponse = painResponse,
            isGentleMode = isGentleModeSession,
            shoeName = shoeName?.trim()?.ifBlank { null },
            avgHr = resolvedAvgHr,
            maxHr = resolvedMaxHr,
            mainRunDurationSec = if (hasMainRunIsolation) completedMainRunDurationSec else null,
            mainRunDistanceMeters = if (hasMainRunIsolation) effectiveMainDist else null,
            mainRunAvgPaceSecPerKm = if (hasMainRunIsolation) mainOnlyAvgPace else null,
            kmSplitsJson = finalSplitsJson,
            hrTimeline = finalHrTimeline,
            routePointsJson = finalRoutePointsJson,
            preRunCheckIn = activePreRunCheckIn,
            rpeCr10 = resolvedRpeCr10,
            sRpeLoadUa = resolvedSrpeUa,
            executionAudit = latestExecutionAudit,
            hrProvenance = resolvedHrProvenance
        ).let { draft ->
            runCatching {
                val intervals = buildExecutedIntervalsForSession(
                    session = draft,
                    liveBlockUnintendedWalkSec = RunTracker.getBlockUnintendedWalkMap()
                )
                val withIntervals = draft.copy(executedIntervals = intervals)
                val adv = AiPhysiologistAnalyzer.computeAdvancedRunningMetrics(withIntervals)
                withIntervals.copy(advancedMetrics = adv)
            }.getOrDefault(draft)
        }
        return session to (effectiveDistToSave to finalRoutePointsJson)
    }

    RunningSummaryDialog(
        weekNumber = plan.weekNumber,
        dayNumber = selectedDayNumberForSession,
        sessionType = plan.sessionType,
        durationSec = completedDurationSec,
        environment = selectedEnvironment,
        isGentleMode = isGentleModeSession,
        measuredDistanceMeters = measuredDistanceMeters,
        plan = plan,
        skippedIndices = completedSkippedIndices,
        availableShoes = runningShoes,
        userWeightKg = resolveValidWeightKgOrNull(userProfile),
        userProfile = userProfile,
        mainRunDurationSec = completedMainRunDurationSec,
        mainRunDistanceMeters = completedMainRunDistanceMeters,
        avgHr = summaryAvgHr,
        maxHr = summaryMaxHr,
        hrTimeline = completedHrTimelineStr.ifBlank { bleManager.getHrTimelineString() },
        recordedSplits = completedRecordedSplits,
        routePointsJson = completedRoutePointsJson?.takeIf { it.isNotBlank() }
            ?: if (RunTracker.recordedPoints.isNotEmpty()) RunTracker.getRoutePointsJson() else null,
        wasAutoSaved = wasSessionAutoSaved,
        athleteAge = userProfile.idade,
        baselinePaceMinPerKm = userProfile.baselinePaceMinPerKm,
        allRunningSessions = runningHistory,
        onApplyNewBaselinePace = { newPaceMin ->
            onAnamnesisVersionIncrement()
            viewModel.saveRunnerBaselinePace(newPaceMin)
            Toast.makeText(context, "Planilha e VAM atualizadas com sucesso!", Toast.LENGTH_SHORT).show()
        },
        onSaveAsOfficialRace = { record ->
            viewModel.saveOfficialRaceRecord(record)
            Toast.makeText(context, "Prova oficial salva: ${record.raceName}!", Toast.LENGTH_SHORT).show()
        },
        onSaveScientificTelemetry = onUpdateScientificTelemetry,
        onSave = { distanceMeters, rpe, notes, sessionEnv, painResponse, shoeName ->
            if (isSavingRun) return@RunningSummaryDialog
            isSavingRun = true
            val (session, routeMeta) = buildFinalSession(distanceMeters, rpe, notes, sessionEnv, painResponse, shoeName)
            val (effectiveDistToSave, finalRoutePointsJson) = routeMeta
            viewModel.saveRunningSession(session)
            RunTracker.persistSessionDirectlyToDb(context, session)
            RunTracker.clearActiveWorkoutCheckpoint(context)
            runCatching {
                RunRoutePhotoManager.migratePhotosBetweenSessionsIfNeeded(
                    context = context,
                    fromSessionId = "auto_checkpoint_session",
                    toSessionId = session.id
                )
                RunRoutePhotoManager.recalibratePhotoProgressForFinalDistance(
                    context = context,
                    sessionId = session.id,
                    finalDistanceMeters = effectiveDistToSave,
                    routeItems = finalRoutePointsJson.toRoutePointItems()
                )
            }
            RunningDailyReminderManager.markRunCompletedToday(context)
            onSessionSavedCleanup()
            viewModel.selectRunningDetailSession(session)
            viewModel.navigateToScreen(AppScreen.RUNNING_DETAIL)
        },
        onSaveAndShare = { distanceMeters, rpe, notes, sessionEnv, painResponse, shoeName ->
            if (isSavingRun) return@RunningSummaryDialog
            isSavingRun = true
            val (session, routeMeta) = buildFinalSession(distanceMeters, rpe, notes, sessionEnv, painResponse, shoeName)
            val (effectiveDistToSave, finalRoutePointsJson) = routeMeta
            viewModel.saveRunningSession(session)
            RunTracker.persistSessionDirectlyToDb(context, session)
            RunTracker.clearActiveWorkoutCheckpoint(context)
            runCatching {
                RunRoutePhotoManager.migratePhotosBetweenSessionsIfNeeded(
                    context = context,
                    fromSessionId = "auto_checkpoint_session",
                    toSessionId = session.id
                )
                RunRoutePhotoManager.recalibratePhotoProgressForFinalDistance(
                    context = context,
                    sessionId = session.id,
                    finalDistanceMeters = effectiveDistToSave,
                    routeItems = finalRoutePointsJson.toRoutePointItems()
                )
            }
            RunningDailyReminderManager.markRunCompletedToday(context)
            viewModel.selectedShareSession.value = session
            AudioSynth.playTickSound()
            viewModel.navigateToScreen(AppScreen.SHARE_CARD)
            onSessionSavedCleanup()
        },
        onDiscard = {
            autoSavedSessionId?.let { id ->
                if (runningHistory.any { it.id == id }) {
                    viewModel.deleteRunningSession(id)
                }
            }
            onDiscardOrDismissCleanup(true)
            Toast.makeText(
                context,
                "Treino descartado • Planilha mantida em Semana $selectedWeek · Dia $selectedDay",
                Toast.LENGTH_SHORT
            ).show()
        },
        onDismiss = {
            autoSavedSessionId?.let { id ->
                if (runningHistory.any { it.id == id }) {
                    viewModel.deleteRunningSession(id)
                }
            }
            onDiscardOrDismissCleanup(false)
        }
    )
}

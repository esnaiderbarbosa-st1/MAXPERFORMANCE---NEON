package com.example.nutri.repository

import android.content.Context
import com.example.nutri.data.NutriBioimpedanceAnalyzer
import com.example.nutri.data.NutriPlansCatalog
import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.NutriAppState
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File

/**
 * Persistencia 100% local e offline do MAX NUTRI em JSON dentro de context.filesDir (max_nutri_state.json).
 * Nao utiliza Room nem altera qualquer schema do banco existente.
 */
class NutriRepository(
    private val stateFile: File
) {
    constructor(context: Context) : this(File(context.filesDir, STATE_FILE_NAME))

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(NutriAppState::class.java).indent("  ")

    @Synchronized
    fun loadState(): NutriAppState {
        val loaded = runCatching {
            if (stateFile.exists() && stateFile.length() > 0L) {
                stateAdapter.fromJson(stateFile.readText(Charsets.UTF_8))
            } else {
                null
            }
        }.getOrNull()

        return ensureDefaults(loaded ?: NutriAppState())
    }

    @Synchronized
    fun saveState(state: NutriAppState): Result<Unit> = runCatching {
        val normalized = pruneOldLogs(ensureDefaults(state))
        val json = stateAdapter.toJson(normalized)
        stateFile.parentFile?.mkdirs()
        val tempFile = File(stateFile.parentFile, "${stateFile.name}.tmp")
        tempFile.writeText(json, Charsets.UTF_8)
        if (!tempFile.renameTo(stateFile)) {
            stateFile.writeText(json, Charsets.UTF_8)
            tempFile.delete()
        }
    }

    fun exportToJson(state: NutriAppState): String {
        val normalized = ensureDefaults(state)
        return stateAdapter.toJson(normalized)
    }

    fun importFromJson(rawJson: String): Result<NutriAppState> = runCatching {
        require(rawJson.isNotBlank()) { "Arquivo JSON vazio." }
        val parsed = stateAdapter.fromJson(rawJson)
            ?: throw IllegalArgumentException("Formato JSON do MAX NUTRI invalido.")
        val normalized = pruneOldLogs(ensureDefaults(parsed))
        saveState(normalized).getOrThrow()
        normalized
    }

    fun ensureDefaults(state: NutriAppState): NutriAppState {
        val configs = state.profileConfigs.toMutableMap()
        val supplements = state.supplementsByProfile.toMutableMap()
        val bioByProfile = state.bioimpedanceByProfile.toMutableMap()

        for (profile in NutriProfileId.values()) {
            if (!configs.containsKey(profile.name)) {
                configs[profile.name] = NutriProfileConfig(profileId = profile)
            }
            if (!supplements.containsKey(profile.name)) {
                supplements[profile.name] = NutriPlansCatalog.defaultSupplementsFor(profile)
            }
            val existingBio = bioByProfile[profile.name].orEmpty()
            val hasBaseline = existingBio.any { it.isBaseline }
            if (existingBio.isEmpty() || !hasBaseline) {
                val baseline = NutriBioimpedanceAnalyzer.defaultBaselineFor(profile)
                bioByProfile[profile.name] = NutriBioimpedanceAnalyzer.sortChronological(
                    listOf(baseline) + existingBio.filterNot { it.id == baseline.id }
                )
            } else {
                bioByProfile[profile.name] = NutriBioimpedanceAnalyzer.sortChronological(existingBio)
            }
        }

        return state.copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            profileConfigs = configs,
            supplementsByProfile = supplements,
            bioimpedanceByProfile = bioByProfile
        )
    }

    private fun pruneOldLogs(state: NutriAppState): NutriAppState {
        if (state.logsByProfileAndDate.size <= MAX_TOTAL_LOGS) return state
        val kept = mutableMapOf<String, DailyNutriLog>()
        for (profile in NutriProfileId.values()) {
            val prefix = "${profile.name}_"
            val profileEntries = state.logsByProfileAndDate
                .filterKeys { it.startsWith(prefix) }
                .entries
                .sortedByDescending { it.value.dateKey }
                .take(MAX_HISTORY_DAYS_PER_PROFILE)
            profileEntries.forEach { kept[it.key] = it.value }
        }
        return state.copy(logsByProfileAndDate = kept)
    }

    companion object {
        const val STATE_FILE_NAME = "max_nutri_state.json"
        const val CURRENT_SCHEMA_VERSION = 3
        const val MAX_HISTORY_DAYS_PER_PROFILE = 30
        private const val MAX_TOTAL_LOGS = 60

        fun logKey(profileId: NutriProfileId, dateKey: String): String = "${profileId.name}_$dateKey"

        fun createEmptyLog(
            profileId: NutriProfileId,
            dateKey: String,
            routineSnapshot: EffectiveRoutineMode
        ): DailyNutriLog = DailyNutriLog(
            dateKey = dateKey,
            profileId = profileId,
            routineSnapshot = routineSnapshot
        )
    }
}

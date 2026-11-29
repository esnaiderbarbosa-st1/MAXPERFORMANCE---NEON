package com.example.utils

import android.content.Context
import com.example.engine.FreeRunRaceMode

/**
 * Persiste o ultimo modo de corrida selecionado no modulo MAX RUN ate que a sessao
 * seja concluida e salva ou explicitamente descartada.
 *
 * Sem selecao salva (ou apos limpeza), o modo padrao retorna para Planilha.
 */
object RunModeSelectionStore {
    const val PREFS_NAME = "max_performance_prefs"
    const val KEY_LAST_SELECTED_RUN_MODE = "last_selected_run_mode"

    const val MODE_PLANILHA = "PLANILHA"
    const val MODE_FREE_RUN = "FREE_RUN"
    const val MODE_RACE_5K = "RACE_5K"
    const val MODE_RACE_10K = "RACE_10K"
    const val MODE_TRACK_400M = "TRACK_400M"
    private const val MODE_RX_PREFIX = "RX:"

    data class PersistedRunMode(
        val freeRaceMode: FreeRunRaceMode? = null,
        val isTrack400mSelected: Boolean = false,
        val rxWorkoutCode: String? = null
    ) {
        val isPlanilhaDefault: Boolean
            get() = freeRaceMode == null && !isTrack400mSelected && rxWorkoutCode.isNullOrBlank()
    }

    fun encode(
        freeRaceMode: FreeRunRaceMode?,
        isTrack400mSelected: Boolean,
        rxWorkoutCode: String?
    ): String {
        val cleanRx = rxWorkoutCode?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            freeRaceMode == FreeRunRaceMode.FREE_RUN -> MODE_FREE_RUN
            freeRaceMode == FreeRunRaceMode.RACE_5K -> MODE_RACE_5K
            freeRaceMode == FreeRunRaceMode.RACE_10K -> MODE_RACE_10K
            cleanRx != null -> "$MODE_RX_PREFIX$cleanRx"
            isTrack400mSelected -> MODE_TRACK_400M
            else -> MODE_PLANILHA
        }
    }

    fun decode(rawValue: String?): PersistedRunMode {
        val trimmed = rawValue?.trim().orEmpty()
        return when {
            trimmed == MODE_FREE_RUN -> PersistedRunMode(freeRaceMode = FreeRunRaceMode.FREE_RUN)
            trimmed == MODE_RACE_5K -> PersistedRunMode(freeRaceMode = FreeRunRaceMode.RACE_5K)
            trimmed == MODE_RACE_10K -> PersistedRunMode(freeRaceMode = FreeRunRaceMode.RACE_10K)
            trimmed == MODE_TRACK_400M -> PersistedRunMode(isTrack400mSelected = true)
            trimmed.startsWith(MODE_RX_PREFIX) -> {
                val code = trimmed.removePrefix(MODE_RX_PREFIX).trim()
                if (code.isNotEmpty()) PersistedRunMode(rxWorkoutCode = code) else PersistedRunMode()
            }
            else -> PersistedRunMode()
        }
    }

    fun saveSelection(
        context: Context,
        freeRaceMode: FreeRunRaceMode?,
        isTrack400mSelected: Boolean,
        rxWorkoutCode: String?
    ) {
        val encoded = encode(
            freeRaceMode = freeRaceMode,
            isTrack400mSelected = isTrack400mSelected,
            rxWorkoutCode = rxWorkoutCode
        )
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_SELECTED_RUN_MODE, encoded)
                .commit()
        }
    }

    fun loadSelection(context: Context): PersistedRunMode {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_SELECTED_RUN_MODE, null)
        }.getOrNull()
        return decode(raw)
    }

    fun hasSavedSelection(context: Context): Boolean {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .contains(KEY_LAST_SELECTED_RUN_MODE)
        }.getOrDefault(false)
    }

    fun clearSelection(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_SELECTED_RUN_MODE)
                .commit()
        }
    }
}

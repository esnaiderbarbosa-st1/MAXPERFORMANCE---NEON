package com.example.data.repository

import android.content.Context
import com.example.utils.JsonUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HydrationShift(
    val displayLabel: String,
    val timeRangeLabel: String,
    val startHour: Int,
    val endHourExclusive: Int
) {
    MORNING("Manhã", "06:00 - 12:00", 6, 12),
    AFTERNOON("Tarde", "12:00 - 18:00", 12, 18),
    EVENING("Noite", "18:00 - 22:00", 18, 22);

    companion object {
        /**
         * Turno ativo para disparos de notificacao (estritamente 06:00 as 22:00).
         * Retorna null fora do intervalo [06:00, 22:00).
         */
        fun fromNotificationHour(hourOfDay: Int): HydrationShift? {
            return when {
                hourOfDay in 6..11 -> MORNING
                hourOfDay in 12..17 -> AFTERNOON
                hourOfDay in 18..21 -> EVENING
                else -> null
            }
        }

        /**
         * Turno atribuido ao consumo manual (mesmo se registrado antes das 06h ou apos 22h,
         * garante que o volume some corretamente ao dia e ao turno correspondente).
         */
        fun fromIntakeHour(hourOfDay: Int): HydrationShift {
            return when {
                hourOfDay < 12 -> MORNING
                hourOfDay < 18 -> AFTERNOON
                else -> EVENING
            }
        }

        fun fromStorageKey(key: String?): HydrationShift {
            return entries.firstOrNull { it.name == key } ?: MORNING
        }
    }
}

data class HydrationConfig(
    val enabled: Boolean = false,
    val hasBeenConfigured: Boolean = false,
    val dailyGoalMl: Int = HydrationRepository.DEFAULT_DAILY_GOAL_ML,
    val morningPercent: Int = HydrationRepository.DEFAULT_MORNING_PERCENT,
    val afternoonPercent: Int = HydrationRepository.DEFAULT_AFTERNOON_PERCENT,
    val eveningPercent: Int = HydrationRepository.DEFAULT_EVENING_PERCENT
) {
    val percentSum: Int
        get() = morningPercent + afternoonPercent + eveningPercent

    val isPercentSumValid: Boolean
        get() = morningPercent in 0..100 &&
            afternoonPercent in 0..100 &&
            eveningPercent in 0..100 &&
            percentSum == 100

    val isGoalValid: Boolean
        get() = dailyGoalMl in HydrationRepository.MIN_DAILY_GOAL_ML..HydrationRepository.MAX_DAILY_GOAL_ML

    val isValid: Boolean
        get() = isGoalValid && isPercentSumValid

    fun shiftTargetsMl(): Triple<Int, Int, Int> {
        return HydrationRepository.computeShiftTargetsMl(
            dailyGoalMl = dailyGoalMl,
            morningPercent = morningPercent,
            afternoonPercent = afternoonPercent,
            eveningPercent = eveningPercent
        )
    }

    fun targetMlForShift(shift: HydrationShift): Int {
        val (morningMl, afternoonMl, eveningMl) = shiftTargetsMl()
        return when (shift) {
            HydrationShift.MORNING -> morningMl
            HydrationShift.AFTERNOON -> afternoonMl
            HydrationShift.EVENING -> eveningMl
        }
    }
}

data class HydrationIntakeEntry(
    val amountMl: Int,
    val timestampMillis: Long,
    val shift: String = HydrationShift.MORNING.name
)

data class HydrationDayRecord(
    val dateKey: String,
    val goalMl: Int,
    val totalMl: Int = 0,
    val morningMl: Int = 0,
    val afternoonMl: Int = 0,
    val eveningMl: Int = 0,
    val entries: List<HydrationIntakeEntry> = emptyList()
) {
    fun consumedForShift(shift: HydrationShift): Int {
        return when (shift) {
            HydrationShift.MORNING -> morningMl
            HydrationShift.AFTERNOON -> afternoonMl
            HydrationShift.EVENING -> eveningMl
        }
    }
}

data class HydrationBackupData(
    val config: HydrationConfig = HydrationConfig(),
    val dailyHistory: List<HydrationDayRecord> = emptyList()
)

data class HydrationDaySummary(
    val dateKey: String,
    val weekdayShort: String,
    val dayOfMonth: String,
    val consumedMl: Int,
    val goalMl: Int,
    val isToday: Boolean
) {
    val progressRatio: Float
        get() = if (goalMl <= 0) 0f else (consumedMl.toFloat() / goalMl.toFloat()).coerceIn(0f, 1f)

    val isGoalMet: Boolean
        get() = goalMl > 0 && consumedMl >= goalMl
}

/**
 * Repositorio de Hidratacao (Agua) persistido exclusivamente em SharedPreferences JSON,
 * sem alterar o schema Room v23. Mantem StateFlow reativo compartilhado entre Perfil e
 * acoes diretas das notificacoes.
 */
object HydrationRepository {

    const val PREFS_NAME = "max_performance_prefs"
    const val KEY_HYDRATION_STATE_JSON = "hydration_state_json_v1"

    const val MIN_DAILY_GOAL_ML = 500
    const val MAX_DAILY_GOAL_ML = 10000
    const val DEFAULT_DAILY_GOAL_ML = 2500
    const val DEFAULT_MORNING_PERCENT = 40
    const val DEFAULT_AFTERNOON_PERCENT = 40
    const val DEFAULT_EVENING_PERCENT = 20
    const val HISTORY_RETENTION_DAYS = 7

    val QUICK_GOAL_OPTIONS_ML = listOf(2000, 2500, 3000, 3500, 4000)

    private val lock = Any()
    private val stateAdapter by lazy {
        JsonUtils.moshi.adapter(HydrationBackupData::class.java)
    }

    private val _state = MutableStateFlow(HydrationBackupData())
    val state: StateFlow<HydrationBackupData> = _state.asStateFlow()

    @Volatile
    private var isInitialized = false

    fun computeShiftTargetsMl(
        dailyGoalMl: Int,
        morningPercent: Int,
        afternoonPercent: Int,
        eveningPercent: Int
    ): Triple<Int, Int, Int> {
        val safeGoal = dailyGoalMl.coerceAtLeast(0)
        val morning = (safeGoal * morningPercent) / 100
        val afternoon = (safeGoal * afternoonPercent) / 100
        val evening = (safeGoal * eveningPercent) / 100
        val remainder = safeGoal - (morning + afternoon + evening)
        return when {
            remainder == 0 -> Triple(morning, afternoon, evening)
            eveningPercent > 0 -> Triple(morning, afternoon, evening + remainder)
            afternoonPercent > 0 -> Triple(morning, afternoon + remainder, evening)
            else -> Triple(morning + remainder, afternoon, evening)
        }
    }

    fun formatDateKey(timeMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(timeMillis))
    }

    fun resolveHourOfDay(timeMillis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMillis
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun init(context: Context, nowMillis: Long = System.currentTimeMillis()): HydrationBackupData {
        synchronized(lock) {
            val loaded = readFromPrefsLocked(context)
            val pruned = normalizeAndPrune(loaded, nowMillis)
            if (pruned != loaded) {
                writeToPrefsLocked(context, pruned)
            }
            _state.value = pruned
            isInitialized = true
            return pruned
        }
    }

    fun getState(context: Context, nowMillis: Long = System.currentTimeMillis()): HydrationBackupData {
        synchronized(lock) {
            val current = if (!isInitialized) {
                readFromPrefsLocked(context)
            } else {
                // Releitura defensiva se outro processo/instancia atualizou prefs
                readFromPrefsLocked(context)
            }
            val pruned = normalizeAndPrune(current, nowMillis)
            if (pruned != current) {
                writeToPrefsLocked(context, pruned)
            }
            _state.value = pruned
            isInitialized = true
            return pruned
        }
    }

    fun saveConfig(
        context: Context,
        config: HydrationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<HydrationBackupData> {
        if (!config.isGoalValid) {
            return Result.failure(
                IllegalArgumentException("Meta diaria deve estar entre $MIN_DAILY_GOAL_ML ml e $MAX_DAILY_GOAL_ML ml.")
            )
        }
        if (!config.isPercentSumValid) {
            return Result.failure(
                IllegalArgumentException("A soma das porcentagens dos turnos deve ser exatamente 100%.")
            )
        }
        return synchronized(lock) {
            val current = getState(context, nowMillis)
            val todayKey = formatDateKey(nowMillis)
            val updatedHistory = current.dailyHistory.map { day ->
                if (day.dateKey == todayKey) day.copy(goalMl = config.dailyGoalMl) else day
            }
            val updated = normalizeAndPrune(
                current.copy(
                    config = config.copy(hasBeenConfigured = true),
                    dailyHistory = updatedHistory
                ),
                nowMillis
            )
            writeToPrefsLocked(context, updated)
            _state.value = updated
            isInitialized = true
            Result.success(updated)
        }
    }

    fun setEnabled(
        context: Context,
        enabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationBackupData {
        synchronized(lock) {
            val current = getState(context, nowMillis)
            val updated = normalizeAndPrune(
                current.copy(config = current.config.copy(enabled = enabled)),
                nowMillis
            )
            writeToPrefsLocked(context, updated)
            _state.value = updated
            isInitialized = true
            return updated
        }
    }

    fun addIntake(
        context: Context,
        amountMl: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationBackupData {
        if (amountMl <= 0) return getState(context, nowMillis)
        synchronized(lock) {
            val current = getState(context, nowMillis)
            val todayKey = formatDateKey(nowMillis)
            val shift = HydrationShift.fromIntakeHour(resolveHourOfDay(nowMillis))
            val newEntry = HydrationIntakeEntry(
                amountMl = amountMl,
                timestampMillis = nowMillis,
                shift = shift.name
            )
            val existingByDate = current.dailyHistory.associateBy { it.dateKey }.toMutableMap()
            val todayRecord = existingByDate[todayKey] ?: HydrationDayRecord(
                dateKey = todayKey,
                goalMl = current.config.dailyGoalMl
            )
            val updatedEntries = todayRecord.entries + newEntry
            existingByDate[todayKey] = rebuildDayRecord(
                dateKey = todayKey,
                goalMl = current.config.dailyGoalMl,
                entries = updatedEntries
            )
            val updated = normalizeAndPrune(
                current.copy(dailyHistory = existingByDate.values.toList()),
                nowMillis
            )
            writeToPrefsLocked(context, updated)
            _state.value = updated
            isInitialized = true
            return updated
        }
    }

    fun undoLastIntake(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationBackupData {
        synchronized(lock) {
            val current = getState(context, nowMillis)
            val todayKey = formatDateKey(nowMillis)
            val existingByDate = current.dailyHistory.associateBy { it.dateKey }.toMutableMap()
            val todayRecord = existingByDate[todayKey] ?: return current
            if (todayRecord.entries.isEmpty()) return current

            val trimmedEntries = todayRecord.entries.dropLast(1)
            existingByDate[todayKey] = rebuildDayRecord(
                dateKey = todayKey,
                goalMl = todayRecord.goalMl.takeIf { it > 0 } ?: current.config.dailyGoalMl,
                entries = trimmedEntries
            )
            val updated = normalizeAndPrune(
                current.copy(dailyHistory = existingByDate.values.toList()),
                nowMillis
            )
            writeToPrefsLocked(context, updated)
            _state.value = updated
            isInitialized = true
            return updated
        }
    }

    fun getTodayRecord(
        data: HydrationBackupData,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationDayRecord {
        val todayKey = formatDateKey(nowMillis)
        return data.dailyHistory.firstOrNull { it.dateKey == todayKey }
            ?: HydrationDayRecord(dateKey = todayKey, goalMl = data.config.dailyGoalMl)
    }

    fun buildLast7DaysSummary(
        data: HydrationBackupData,
        nowMillis: Long = System.currentTimeMillis()
    ): List<HydrationDaySummary> {
        val byDate = data.dailyHistory.associateBy { it.dateKey }
        val todayKey = formatDateKey(nowMillis)
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -(HISTORY_RETENTION_DAYS - 1))

        val dayFmt = SimpleDateFormat("dd", Locale.US)
        val result = ArrayList<HydrationDaySummary>(HISTORY_RETENTION_DAYS)
        repeat(HISTORY_RETENTION_DAYS) {
            val millis = cal.timeInMillis
            val dateKey = formatDateKey(millis)
            val record = byDate[dateKey]
            val weekday = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> "D"
                Calendar.MONDAY -> "S"
                Calendar.TUESDAY -> "T"
                Calendar.WEDNESDAY -> "Q"
                Calendar.THURSDAY -> "Q"
                Calendar.FRIDAY -> "S"
                Calendar.SATURDAY -> "S"
                else -> "-"
            }
            result.add(
                HydrationDaySummary(
                    dateKey = dateKey,
                    weekdayShort = weekday,
                    dayOfMonth = dayFmt.format(Date(millis)),
                    consumedMl = record?.totalMl ?: 0,
                    goalMl = record?.goalMl?.takeIf { it > 0 } ?: data.config.dailyGoalMl,
                    isToday = dateKey == todayKey
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    fun exportForBackup(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationBackupData {
        return getState(context, nowMillis)
    }

    fun restoreFromBackup(
        context: Context,
        backupData: HydrationBackupData,
        nowMillis: Long = System.currentTimeMillis()
    ): HydrationBackupData {
        synchronized(lock) {
            val sanitizedConfig = sanitizeConfig(backupData.config)
            val current = readFromPrefsLocked(context)
            val mergedByDate = LinkedHashMap<String, HydrationDayRecord>()
            current.dailyHistory.forEach { mergedByDate[it.dateKey] = it }
            backupData.dailyHistory.forEach { rec ->
                if (rec.dateKey.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                    mergedByDate[rec.dateKey] = if (rec.entries.isNotEmpty()) {
                        rebuildDayRecord(
                            dateKey = rec.dateKey,
                            goalMl = rec.goalMl.takeIf { it > 0 } ?: sanitizedConfig.dailyGoalMl,
                            entries = rec.entries
                        )
                    } else {
                        rec.copy(
                            goalMl = rec.goalMl.takeIf { it > 0 } ?: sanitizedConfig.dailyGoalMl,
                            totalMl = rec.totalMl.coerceAtLeast(0),
                            morningMl = rec.morningMl.coerceAtLeast(0),
                            afternoonMl = rec.afternoonMl.coerceAtLeast(0),
                            eveningMl = rec.eveningMl.coerceAtLeast(0)
                        )
                    }
                }
            }
            val normalized = normalizeAndPrune(
                HydrationBackupData(
                    config = sanitizedConfig,
                    dailyHistory = mergedByDate.values.toList()
                ),
                nowMillis
            )
            writeToPrefsLocked(context, normalized)
            _state.value = normalized
            isInitialized = true
            return normalized
        }
    }

    internal fun resetInMemoryCacheForTests() {
        synchronized(lock) {
            _state.value = HydrationBackupData()
            isInitialized = false
        }
    }

    private fun rebuildDayRecord(
        dateKey: String,
        goalMl: Int,
        entries: List<HydrationIntakeEntry>
    ): HydrationDayRecord {
        var morning = 0
        var afternoon = 0
        var evening = 0
        val cleanEntries = entries.filter { it.amountMl > 0 }
        cleanEntries.forEach { entry ->
            when (HydrationShift.fromStorageKey(entry.shift)) {
                HydrationShift.MORNING -> morning += entry.amountMl
                HydrationShift.AFTERNOON -> afternoon += entry.amountMl
                HydrationShift.EVENING -> evening += entry.amountMl
            }
        }
        return HydrationDayRecord(
            dateKey = dateKey,
            goalMl = goalMl,
            totalMl = morning + afternoon + evening,
            morningMl = morning,
            afternoonMl = afternoon,
            eveningMl = evening,
            entries = cleanEntries
        )
    }

    private fun sanitizeConfig(config: HydrationConfig): HydrationConfig {
        val safeGoal = config.dailyGoalMl.coerceIn(MIN_DAILY_GOAL_ML, MAX_DAILY_GOAL_ML)
        return if (config.isPercentSumValid) {
            config.copy(dailyGoalMl = safeGoal)
        } else {
            config.copy(
                dailyGoalMl = safeGoal,
                morningPercent = DEFAULT_MORNING_PERCENT,
                afternoonPercent = DEFAULT_AFTERNOON_PERCENT,
                eveningPercent = DEFAULT_EVENING_PERCENT
            )
        }
    }

    internal fun computeRetentionCutoffDateKey(nowMillis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -(HISTORY_RETENTION_DAYS - 1))
        return formatDateKey(cal.timeInMillis)
    }

    internal fun normalizeAndPrune(
        data: HydrationBackupData,
        nowMillis: Long
    ): HydrationBackupData {
        val cutoffKey = computeRetentionCutoffDateKey(nowMillis)
        val todayKey = formatDateKey(nowMillis)
        val filtered = data.dailyHistory
            .filter { it.dateKey.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            .filter { it.dateKey >= cutoffKey && it.dateKey <= todayKey }
            .sortedBy { it.dateKey }
            .takeLast(HISTORY_RETENTION_DAYS)
        return data.copy(
            config = sanitizeConfig(data.config),
            dailyHistory = filtered
        )
    }

    private fun readFromPrefsLocked(context: Context): HydrationBackupData {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_HYDRATION_STATE_JSON, null)
        }.getOrNull()
        if (raw.isNullOrBlank()) return HydrationBackupData()
        return runCatching {
            stateAdapter.fromJson(raw) ?: HydrationBackupData()
        }.getOrDefault(HydrationBackupData())
    }

    private fun writeToPrefsLocked(context: Context, data: HydrationBackupData) {
        runCatching {
            val json = stateAdapter.toJson(data)
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_HYDRATION_STATE_JSON, json)
                .commit()
        }
    }
}

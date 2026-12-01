package com.example.nutri.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriPlansCatalog
import com.example.nutri.data.NutriSubstitutionTable
import com.example.nutri.models.DailyBalanceSummary
import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FoodItem
import com.example.nutri.models.HistoryDaySummary
import com.example.nutri.models.NutriAppState
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.NutriTab
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.models.SubstitutionFood
import com.example.nutri.models.SupplementItem
import com.example.nutri.repository.NutriRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class NutriUiState(
    val activeTab: NutriTab = NutriTab.TODAY,
    val todayDateKey: String = "",
    val activeProfileId: NutriProfileId = NutriProfileId.ESNAIDER,
    val profileConfig: NutriProfileConfig = NutriProfileConfig(NutriProfileId.ESNAIDER),
    val effectiveRoutineMode: EffectiveRoutineMode = EffectiveRoutineMode.WORKDAY,
    val todayLog: DailyNutriLog = DailyNutriLog("", NutriProfileId.ESNAIDER),
    val resolvedMeals: List<ResolvedMeal> = emptyList(),
    val expandedMealIds: Set<String> = emptySet(),
    val balance: DailyBalanceSummary = NutriCalculator.calculateDailyBalance(
        NutriProfileId.ESNAIDER,
        emptyList(),
        0
    ),
    val supplements: List<SupplementItem> = emptyList(),
    val historyDays: List<HistoryDaySummary> = emptyList(),
    val statusMessage: String? = null
)

class NutriViewModel(
    private val repository: NutriRepository,
    private val calendarProvider: () -> Calendar = { Calendar.getInstance() }
) : ViewModel() {

    private var currentAppState: NutriAppState = repository.loadState()
    private val expandedMealIds = mutableSetOf<String>()
    private var activeTab: NutriTab = NutriTab.TODAY

    private val _uiState = MutableStateFlow(buildUiState())
    val uiState: StateFlow<NutriUiState> = _uiState.asStateFlow()

    init {
        // Expande automaticamente a primeira refeicao pendente ao abrir
        val firstPending = _uiState.value.resolvedMeals.firstOrNull { !it.isCompleted }
        if (firstPending != null) {
            expandedMealIds.add(firstPending.slot.id)
            emitState()
        }
    }

    fun selectTab(tab: NutriTab) {
        activeTab = tab
        emitState()
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun selectProfile(profileId: NutriProfileId) {
        if (currentAppState.activeProfileId == profileId) return
        currentAppState = currentAppState.copy(activeProfileId = profileId)
        expandedMealIds.clear()
        persistAndEmit(statusMessage = "Perfil alterado para ${profileId.displayName}")
        val firstPending = _uiState.value.resolvedMeals.firstOrNull { !it.isCompleted }
        if (firstPending != null) {
            expandedMealIds.add(firstPending.slot.id)
            emitState()
        }
    }

    fun setRoutineModeOverride(override: RoutineModeOverride) {
        val profile = currentAppState.activeProfileId
        val config = currentConfigFor(profile).copy(routineModeOverride = override)
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        updatedConfigs[profile.name] = config

        val cal = calendarProvider()
        val effective = NutriCalculator.resolveRoutineMode(override, cal.get(Calendar.DAY_OF_WEEK))
        val todayKey = currentDateKey(cal)
        val logKey = NutriRepository.logKey(profile, todayKey)
        val existingLog = currentAppState.logsByProfileAndDate[logKey]
            ?: NutriRepository.createEmptyLog(profile, todayKey, effective)
        val updatedLogs = currentAppState.logsByProfileAndDate.toMutableMap()
        updatedLogs[logKey] = existingLog.copy(routineSnapshot = effective)

        currentAppState = currentAppState.copy(
            profileConfigs = updatedConfigs,
            logsByProfileAndDate = updatedLogs
        )
        expandedMealIds.clear()
        persistAndEmit(statusMessage = "Rotina definida: ${effective.label}")
    }

    fun setWholeMilkPowderOpen(isOpen: Boolean) {
        val profile = NutriProfileId.ESNAIDER
        val config = currentConfigFor(profile).copy(wholeMilkPowderOpen = isOpen)
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        updatedConfigs[profile.name] = config
        currentAppState = currentAppState.copy(profileConfigs = updatedConfigs)
        persistAndEmit(
            statusMessage = if (isOpen) {
                "Leite em Po Integral aberto ativado (desconto aplicado)"
            } else {
                "Leite em Po Integral aberto desativado"
            }
        )
    }

    fun toggleAlyneSkimMilkCoffee(isBreakfast: Boolean, enabled: Boolean) {
        updateTodayLog { log ->
            if (isBreakfast) {
                log.copy(alyneBreakfastSkimMilkCoffee = enabled)
            } else {
                log.copy(alyneDinnerSkimMilkCoffee = enabled)
            }
        }
    }

    fun toggleSplitLunchRice() {
        updateTodayLog { log ->
            log.copy(splitLunchRice = !log.splitLunchRice)
        }
    }

    fun toggleMealExpanded(mealId: String) {
        if (mealId in expandedMealIds) {
            expandedMealIds.remove(mealId)
        } else {
            expandedMealIds.add(mealId)
        }
        emitState()
    }

    fun toggleMealCompleted(mealId: String) {
        val currentCompleted = mealId in currentTodayLog().completedMealIds
        updateTodayLog { log ->
            val updated = log.completedMealIds.toMutableList()
            if (currentCompleted) {
                updated.remove(mealId)
            } else {
                if (mealId !in updated) updated.add(mealId)
            }
            log.copy(completedMealIds = updated)
        }
        // Recolhe automaticamente ao marcar como consumida
        if (!currentCompleted) {
            expandedMealIds.remove(mealId)
            emitState()
        }
    }

    fun selectMealOption(mealId: String, optionIndex: Int) {
        updateTodayLog { log ->
            val updatedOptions = log.selectedOptionByMealId.toMutableMap()
            updatedOptions[mealId] = optionIndex
            // Limpa substituicoes antigas dessa refeicao ao trocar de opcao
            val cleanedSubs = log.substitutionsByMealAndItemKey.filterKeys { !it.startsWith("$mealId::") }
            log.copy(
                selectedOptionByMealId = updatedOptions,
                substitutionsByMealAndItemKey = cleanedSubs
            )
        }
    }

    fun applyOfflineSubstitution(mealId: String, originalItem: FoodItem, replacement: SubstitutionFood) {
        val sub = NutriSubstitutionTable.calculateEquivalent(originalItem, replacement)
        val key = NutriCalculator.substitutionKey(mealId, originalItem.id)
        updateTodayLog { log ->
            val updatedSubs = log.substitutionsByMealAndItemKey.toMutableMap()
            updatedSubs[key] = sub
            log.copy(substitutionsByMealAndItemKey = updatedSubs)
        }
        emitState(statusMessage = "Substituido por ${sub.replacementName} (${sub.grams}g)")
    }

    fun clearItemSubstitution(mealId: String, itemId: String) {
        val key = NutriCalculator.substitutionKey(mealId, itemId)
        updateTodayLog { log ->
            val updatedSubs = log.substitutionsByMealAndItemKey.toMutableMap()
            updatedSubs.remove(key)
            log.copy(substitutionsByMealAndItemKey = updatedSubs)
        }
        emitState(statusMessage = "Item restaurado ao plano original")
    }

    fun addWater(amountMl: Int) {
        if (amountMl <= 0) return
        updateTodayLog { log ->
            log.copy(
                waterMl = log.waterMl + amountMl,
                waterHistorySteps = log.waterHistorySteps + amountMl
            )
        }
    }

    fun undoLastWater() {
        updateTodayLog { log ->
            val lastStep = log.waterHistorySteps.lastOrNull() ?: return@updateTodayLog log
            val newWater = (log.waterMl - lastStep).coerceAtLeast(0)
            log.copy(
                waterMl = newWater,
                waterHistorySteps = log.waterHistorySteps.dropLast(1)
            )
        }
    }

    fun toggleSupplementCompleted(supplementId: String) {
        updateTodayLog { log ->
            val updated = log.completedSupplementIds.toMutableList()
            if (supplementId in updated) {
                updated.remove(supplementId)
            } else {
                updated.add(supplementId)
            }
            log.copy(completedSupplementIds = updated)
        }
    }

    fun addSupplement(name: String, dose: String, timeLabel: String, note: String = "") {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val profile = currentAppState.activeProfileId
        val list = currentSupplementsFor(profile).toMutableList()
        val newItem = SupplementItem(
            id = "sup_${UUID.randomUUID().toString().take(8)}",
            name = trimmedName,
            dose = dose.trim().ifEmpty { "1 dose" },
            timeLabel = timeLabel.trim().ifEmpty { "08:00" },
            isActive = true,
            note = note.trim()
        )
        list.add(newItem)
        saveSupplementsList(profile, list.sortedBy { it.timeLabel }, "Suplemento adicionado")
    }

    fun updateSupplement(id: String, name: String, dose: String, timeLabel: String, note: String = "") {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val profile = currentAppState.activeProfileId
        val list = currentSupplementsFor(profile).map { item ->
            if (item.id == id) {
                item.copy(
                    name = trimmedName,
                    dose = dose.trim().ifEmpty { item.dose },
                    timeLabel = timeLabel.trim().ifEmpty { item.timeLabel },
                    note = note.trim()
                )
            } else {
                item
            }
        }.sortedBy { it.timeLabel }
        saveSupplementsList(profile, list, "Suplemento atualizado")
    }

    fun toggleSupplementPaused(id: String) {
        val profile = currentAppState.activeProfileId
        var nowActive = true
        val list = currentSupplementsFor(profile).map { item ->
            if (item.id == id) {
                nowActive = !item.isActive
                item.copy(isActive = nowActive)
            } else {
                item
            }
        }
        saveSupplementsList(
            profile,
            list,
            if (nowActive) "Suplemento reativado" else "Suplemento pausado"
        )
    }

    fun deleteSupplement(id: String) {
        val profile = currentAppState.activeProfileId
        val list = currentSupplementsFor(profile).filterNot { it.id == id }
        saveSupplementsList(profile, list, "Suplemento removido")
    }

    fun resetToday() {
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val profile = currentAppState.activeProfileId
        val config = currentConfigFor(profile)
        val effectiveRoutine = NutriCalculator.resolveRoutineMode(
            config.routineModeOverride,
            cal.get(Calendar.DAY_OF_WEEK)
        )
        val logKey = NutriRepository.logKey(profile, todayKey)
        val updatedLogs = currentAppState.logsByProfileAndDate.toMutableMap()
        updatedLogs[logKey] = NutriRepository.createEmptyLog(profile, todayKey, effectiveRoutine)
        currentAppState = currentAppState.copy(logsByProfileAndDate = updatedLogs)
        expandedMealIds.clear()
        persistAndEmit(statusMessage = "Dia atual resetado com sucesso")
    }

    fun buildWhatsAppSummaryText(): String {
        val state = _uiState.value
        val activeSupps = state.supplements.filter { it.isActive }
        return NutriCalculator.buildWhatsAppSummary(
            dateKey = state.todayDateKey,
            profileId = state.activeProfileId,
            routineMode = state.effectiveRoutineMode,
            config = state.profileConfig,
            balance = state.balance,
            resolvedMeals = state.resolvedMeals,
            activeSupplements = activeSupps,
            completedSupplementIds = state.todayLog.completedSupplementIds
        )
    }

    fun exportBackupJson(): String = repository.exportToJson(currentAppState)

    fun importBackupJson(rawJson: String): Result<Unit> {
        val result = repository.importFromJson(rawJson)
        return result.fold(
            onSuccess = { loaded ->
                currentAppState = loaded
                expandedMealIds.clear()
                emitState(statusMessage = "Backup MAX NUTRI importado com sucesso")
                Result.success(Unit)
            },
            onFailure = { err ->
                emitState(statusMessage = "Erro ao importar backup: ${err.message ?: "JSON invalido"}")
                Result.failure(err)
            }
        )
    }

    private fun saveSupplementsList(
        profile: NutriProfileId,
        list: List<SupplementItem>,
        message: String
    ) {
        val updatedMap = currentAppState.supplementsByProfile.toMutableMap()
        updatedMap[profile.name] = list
        currentAppState = currentAppState.copy(supplementsByProfile = updatedMap)
        persistAndEmit(statusMessage = message)
    }

    private fun updateTodayLog(transform: (DailyNutriLog) -> DailyNutriLog) {
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val profile = currentAppState.activeProfileId
        val config = currentConfigFor(profile)
        val effectiveRoutine = NutriCalculator.resolveRoutineMode(
            config.routineModeOverride,
            cal.get(Calendar.DAY_OF_WEEK)
        )
        val logKey = NutriRepository.logKey(profile, todayKey)
        val existing = currentAppState.logsByProfileAndDate[logKey]
            ?: NutriRepository.createEmptyLog(profile, todayKey, effectiveRoutine)
        val updated = transform(existing.copy(routineSnapshot = effectiveRoutine))
        val updatedLogs = currentAppState.logsByProfileAndDate.toMutableMap()
        updatedLogs[logKey] = updated
        currentAppState = currentAppState.copy(logsByProfileAndDate = updatedLogs)
        persistAndEmit()
    }

    private fun persistAndEmit(statusMessage: String? = null) {
        repository.saveState(currentAppState)
        emitState(statusMessage)
    }

    private fun emitState(statusMessage: String? = null) {
        _uiState.value = buildUiState(statusMessage)
    }

    private fun currentConfigFor(profileId: NutriProfileId): NutriProfileConfig {
        return currentAppState.profileConfigs[profileId.name] ?: NutriProfileConfig(profileId)
    }

    private fun currentSupplementsFor(profileId: NutriProfileId): List<SupplementItem> {
        return currentAppState.supplementsByProfile[profileId.name]
            ?: NutriPlansCatalog.defaultSupplementsFor(profileId)
    }

    private fun currentTodayLog(): DailyNutriLog {
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val profile = currentAppState.activeProfileId
        val config = currentConfigFor(profile)
        val effectiveRoutine = NutriCalculator.resolveRoutineMode(
            config.routineModeOverride,
            cal.get(Calendar.DAY_OF_WEEK)
        )
        val logKey = NutriRepository.logKey(profile, todayKey)
        return currentAppState.logsByProfileAndDate[logKey]
            ?: NutriRepository.createEmptyLog(profile, todayKey, effectiveRoutine)
    }

    private fun buildUiState(statusMessage: String? = null): NutriUiState {
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val profile = currentAppState.activeProfileId
        val config = currentConfigFor(profile)
        val effectiveRoutine = NutriCalculator.resolveRoutineMode(
            config.routineModeOverride,
            cal.get(Calendar.DAY_OF_WEEK)
        )
        val logKey = NutriRepository.logKey(profile, todayKey)
        val todayLog = currentAppState.logsByProfileAndDate[logKey]
            ?: NutriRepository.createEmptyLog(profile, todayKey, effectiveRoutine)

        val resolvedMeals = NutriCalculator.resolveMeals(
            profileId = profile,
            routineMode = effectiveRoutine,
            config = config,
            log = todayLog
        )
        val balance = NutriCalculator.calculateDailyBalance(
            profileId = profile,
            resolvedMeals = resolvedMeals,
            waterMl = todayLog.waterMl
        )
        val supplements = currentSupplementsFor(profile)

        val profilePrefix = "${profile.name}_"
        val historyLogs = currentAppState.logsByProfileAndDate
            .filterKeys { it.startsWith(profilePrefix) }
            .values
            .sortedByDescending { it.dateKey }
            .take(NutriRepository.MAX_HISTORY_DAYS_PER_PROFILE)
            .map { log -> NutriCalculator.buildHistorySummary(log, config) }

        return NutriUiState(
            activeTab = activeTab,
            todayDateKey = todayKey,
            activeProfileId = profile,
            profileConfig = config,
            effectiveRoutineMode = effectiveRoutine,
            todayLog = todayLog,
            resolvedMeals = resolvedMeals,
            expandedMealIds = expandedMealIds.toSet(),
            balance = balance,
            supplements = supplements,
            historyDays = historyLogs,
            statusMessage = statusMessage
        )
    }

    private fun currentDateKey(cal: Calendar): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(cal.time)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NutriViewModel(NutriRepository(context.applicationContext)) as T
        }
    }
}

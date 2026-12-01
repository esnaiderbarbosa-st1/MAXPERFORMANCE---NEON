package com.example.nutri.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.nutri.data.NutriBioimpedanceAnalyzer
import com.example.nutri.data.NutriCalculator
import com.example.nutri.data.NutriEatOutEstimator
import com.example.nutri.data.NutriIngredientCatalog
import com.example.nutri.data.NutriPlansCatalog
import com.example.nutri.data.NutriShoppingListGenerator
import com.example.nutri.data.NutriSubstitutionTable
import com.example.nutri.models.BioRecalibrationProposal
import com.example.nutri.models.BioimpedanceDelta
import com.example.nutri.models.BioimpedanceEntry
import com.example.nutri.models.DailyBalanceSummary
import com.example.nutri.models.DailyNutriLog
import com.example.nutri.models.EatOutMealEntry
import com.example.nutri.models.EffectiveRoutineMode
import com.example.nutri.models.FoodItem
import com.example.nutri.models.HistoryDaySummary
import com.example.nutri.models.HistorySubTab
import com.example.nutri.models.NutriAppState
import com.example.nutri.models.NutriProfileConfig
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.NutriShoppingConfig
import com.example.nutri.models.NutriTab
import com.example.nutri.models.OptionMixMode
import com.example.nutri.models.RebalanceRecommendation
import com.example.nutri.models.ResolvedMeal
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.models.ShoppingListResult
import com.example.nutri.models.ShoppingScope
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
    val activeHistorySubTab: HistorySubTab = HistorySubTab.DAILY,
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
    val outOfStockIngredientIds: Set<String> = emptySet(),
    val shoppingList: ShoppingListResult = NutriShoppingListGenerator.generate(
        shoppingConfig = NutriShoppingConfig(),
        esnaiderConfig = NutriProfileConfig(NutriProfileId.ESNAIDER),
        alyneBreakfastCoffee = false,
        alyneDinnerCoffee = false,
        outOfStockIngredientIds = emptySet()
    ),
    val standaloneEatOutEntries: List<EatOutMealEntry> = emptyList(),
    val latestRebalanceRecommendation: RebalanceRecommendation? = null,
    val bioEntries: List<BioimpedanceEntry> = emptyList(),
    val bioBaseline: BioimpedanceEntry = NutriBioimpedanceAnalyzer.defaultBaselineFor(NutriProfileId.ESNAIDER),
    val bioLatest: BioimpedanceEntry = NutriBioimpedanceAnalyzer.defaultBaselineFor(NutriProfileId.ESNAIDER),
    val bioDeltaFromBaseline: BioimpedanceDelta? = null,
    val bioDeltaFromPrevious: BioimpedanceDelta? = null,
    val bioProposal: BioRecalibrationProposal = NutriBioimpedanceAnalyzer.analyze(
        profileId = NutriProfileId.ESNAIDER,
        entries = listOf(NutriBioimpedanceAnalyzer.defaultBaselineFor(NutriProfileId.ESNAIDER)),
        currentTargets = NutriPlansCatalog.targetsFor(NutriProfileId.ESNAIDER)
    ),
    val isBioProposalActionPending: Boolean = false,
    val statusMessage: String? = null
)

class NutriViewModel(
    private val repository: NutriRepository,
    private val calendarProvider: () -> Calendar = { Calendar.getInstance() }
) : ViewModel() {

    private var currentAppState: NutriAppState = repository.loadState()
    private val expandedMealIds = mutableSetOf<String>()
    private var activeTab: NutriTab = NutriTab.TODAY
    private var activeHistorySubTab: HistorySubTab = HistorySubTab.DAILY
    private var dismissedRebalanceEntryId: String? = null

    private val _uiState = MutableStateFlow(buildUiState())
    val uiState: StateFlow<NutriUiState> = _uiState.asStateFlow()

    init {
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

    fun selectHistorySubTab(subTab: HistorySubTab) {
        activeHistorySubTab = subTab
        emitState()
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun dismissRebalanceBanner() {
        val lastEntry = currentTodayLog().eatOutEntries.lastOrNull()
        dismissedRebalanceEntryId = lastEntry?.id
        emitState()
    }

    fun selectProfile(profileId: NutriProfileId) {
        if (currentAppState.activeProfileId == profileId) return
        currentAppState = currentAppState.copy(activeProfileId = profileId)
        expandedMealIds.clear()
        dismissedRebalanceEntryId = null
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
        if (!currentCompleted) {
            expandedMealIds.remove(mealId)
            emitState()
        }
    }

    fun selectMealOption(mealId: String, optionIndex: Int) {
        updateTodayLog { log ->
            val updatedOptions = log.selectedOptionByMealId.toMutableMap()
            updatedOptions[mealId] = optionIndex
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

    // --- FASE 2: COMI FORA / SELF-SERVICE ---

    fun confirmEatOutMeal(
        targetMealId: String?,
        description: String,
        scaleWeightGrams: Int?,
        estimation: NutriEatOutEstimator.EstimationResult
    ) {
        val cleanDesc = description.trim().ifEmpty { "Prato self-service" }
        val stateBefore = _uiState.value
        val replacedMeal = targetMealId?.let { id ->
            stateBefore.resolvedMeals.firstOrNull { it.slot.id == id }
        }
        val targetLabel = replacedMeal?.slot?.title ?: "Lancamento Avulso"
        val entryId = "eatout_${UUID.randomUUID().toString().take(8)}"

        // Calcula saldo projetado apos a confirmacao para gerar recomendacao exata de rebalanceamento
        val prelimEntry = EatOutMealEntry(
            id = entryId,
            targetMealId = targetMealId,
            targetMealLabel = targetLabel,
            description = cleanDesc,
            scaleWeightGrams = scaleWeightGrams?.takeIf { it > 0 },
            items = estimation.items,
            totals = estimation.totals,
            usedAiRefinement = estimation.usedAiRefinement,
            rebalanceRecommendation = null,
            timestampMs = System.currentTimeMillis()
        )

        val previewLog = currentTodayLog().let { log ->
            val filteredEntries = if (targetMealId != null) {
                log.eatOutEntries.filterNot { it.targetMealId == targetMealId }
            } else {
                log.eatOutEntries
            }
            val updatedCompleted = if (targetMealId != null && targetMealId !in log.completedMealIds) {
                log.completedMealIds + targetMealId
            } else {
                log.completedMealIds
            }
            log.copy(
                completedMealIds = updatedCompleted,
                eatOutEntries = filteredEntries + prelimEntry
            )
        }

        val previewMeals = NutriCalculator.resolveMeals(
            profileId = stateBefore.activeProfileId,
            routineMode = stateBefore.effectiveRoutineMode,
            config = stateBefore.profileConfig,
            log = previewLog,
            outOfStockIngredientIds = currentAppState.outOfStockIngredientIds.toSet()
        )
        val previewBalance = NutriCalculator.calculateDailyBalance(
            profileId = stateBefore.activeProfileId,
            resolvedMeals = previewMeals,
            waterMl = previewLog.waterMl,
            standaloneEatOutEntries = previewLog.eatOutEntries.filter { it.targetMealId.isNullOrBlank() }
        )

        val recommendation = NutriEatOutEstimator.buildRebalanceRecommendation(
            profileId = stateBefore.activeProfileId,
            eatOutTotals = estimation.totals,
            replacedMeal = replacedMeal,
            balanceAfter = previewBalance
        )

        val finalEntry = prelimEntry.copy(rebalanceRecommendation = recommendation)
        dismissedRebalanceEntryId = null

        updateTodayLog { log ->
            val filteredEntries = if (targetMealId != null) {
                log.eatOutEntries.filterNot { it.targetMealId == targetMealId }
            } else {
                log.eatOutEntries
            }
            val updatedCompleted = if (targetMealId != null && targetMealId !in log.completedMealIds) {
                log.completedMealIds + targetMealId
            } else {
                log.completedMealIds
            }
            log.copy(
                completedMealIds = updatedCompleted,
                eatOutEntries = filteredEntries + finalEntry
            )
        }

        if (targetMealId != null) {
            expandedMealIds.remove(targetMealId)
        }
        emitState(statusMessage = "Prato registrado (${estimation.totals.calories} kcal)")
    }

    fun removeEatOutEntry(entryId: String) {
        var removedTargetMealId: String? = null
        updateTodayLog { log ->
            val target = log.eatOutEntries.firstOrNull { it.id == entryId }
            removedTargetMealId = target?.targetMealId
            val updatedCompleted = if (removedTargetMealId != null) {
                log.completedMealIds - removedTargetMealId!!
            } else {
                log.completedMealIds
            }
            log.copy(
                completedMealIds = updatedCompleted,
                eatOutEntries = log.eatOutEntries.filterNot { it.id == entryId }
            )
        }
        emitState(statusMessage = "Lancamento self-service removido")
    }

    // --- FASE 2: CONTROLE "SEM ESTOQUE" & LISTA DE FEIRA ---

    fun toggleOutOfStock(ingredientId: String) {
        val current = currentAppState.outOfStockIngredientIds.toMutableList()
        val nowMissing = if (ingredientId in current) {
            current.remove(ingredientId)
            false
        } else {
            current.add(ingredientId)
            true
        }
        val updatedChecked = if (nowMissing) {
            // Se marcou como sem estoque, remove check de comprado na lista de feira
            currentAppState.shoppingConfig.checkedIngredientIds - ingredientId
        } else {
            currentAppState.shoppingConfig.checkedIngredientIds
        }
        currentAppState = currentAppState.copy(
            outOfStockIngredientIds = current.distinct(),
            shoppingConfig = currentAppState.shoppingConfig.copy(checkedIngredientIds = updatedChecked)
        )
        val name = NutriIngredientCatalog.displayNameFor(ingredientId)
        persistAndEmit(
            statusMessage = if (nowMissing) "$name marcado como Sem Estoque" else "$name restaurado no estoque"
        )
    }

    fun setShoppingScope(scope: ShoppingScope) {
        currentAppState = currentAppState.copy(
            shoppingConfig = currentAppState.shoppingConfig.copy(scope = scope)
        )
        persistAndEmit()
    }

    fun setShoppingPeriodDays(days: Int) {
        val validDays = if (days == 7) 7 else 15
        currentAppState = currentAppState.copy(
            shoppingConfig = currentAppState.shoppingConfig.copy(periodDays = validDays)
        )
        persistAndEmit()
    }

    fun setShoppingOptionMix(mix: OptionMixMode) {
        currentAppState = currentAppState.copy(
            shoppingConfig = currentAppState.shoppingConfig.copy(optionMix = mix)
        )
        persistAndEmit()
    }

    /**
     * Dar check em um item comprado na Lista de Feira:
     * - Marca o item como comprado na feira atual
     * - Remove automaticamente o status "Sem Estoque", restaurando as refeicoes na aba Hoje
     */
    fun toggleShoppingItemChecked(ingredientId: String) {
        val checked = currentAppState.shoppingConfig.checkedIngredientIds.toMutableList()
        val wasChecked = ingredientId in checked
        val updatedOutOfStock = currentAppState.outOfStockIngredientIds.toMutableList()
        var restoredFromOutOfStock = false

        if (wasChecked) {
            checked.remove(ingredientId)
        } else {
            checked.add(ingredientId)
            if (updatedOutOfStock.remove(ingredientId)) {
                restoredFromOutOfStock = true
            }
        }

        currentAppState = currentAppState.copy(
            outOfStockIngredientIds = updatedOutOfStock,
            shoppingConfig = currentAppState.shoppingConfig.copy(checkedIngredientIds = checked.distinct())
        )
        val name = NutriIngredientCatalog.displayNameFor(ingredientId)
        persistAndEmit(
            statusMessage = if (restoredFromOutOfStock) {
                "$name comprado: estoque e cardapio restaurados"
            } else {
                null
            }
        )
    }

    fun clearCheckedShoppingItems() {
        currentAppState = currentAppState.copy(
            shoppingConfig = currentAppState.shoppingConfig.copy(checkedIngredientIds = emptyList())
        )
        persistAndEmit(statusMessage = "Marcacoes de compra limpas")
    }

    fun buildWhatsAppShoppingText(): String {
        return NutriShoppingListGenerator.buildWhatsAppShoppingText(_uiState.value.shoppingList)
    }

    // --- FASE 3: BIOIMPEDANCIA FITDAYS & RECALIBRAGEM ASSISTIDA ---

    fun addOrUpdateBioEntry(
        entryId: String? = null,
        dateKey: String,
        weightKg: Double,
        bodyFatPercent: Double,
        muscleMassKg: Double,
        visceralFat: Double?,
        bodyWaterPercent: Double,
        segmentalNotes: String = "",
        sourceLabel: String = "Manual"
    ) {
        val profile = currentAppState.activeProfileId
        val existingList = currentBioEntriesFor(profile).toMutableList()
        val cleanDate = dateKey.trim().ifEmpty { currentDateKey(calendarProvider()) }
        val existing = entryId?.let { id -> existingList.firstOrNull { it.id == id } }

        val updatedList = if (existing != null) {
            existingList.map { item ->
                if (item.id == existing.id) {
                    item.copy(
                        dateKey = if (item.isBaseline) item.dateKey else cleanDate,
                        weightKg = weightKg,
                        bodyFatPercent = bodyFatPercent,
                        muscleMassKg = muscleMassKg,
                        visceralFat = visceralFat,
                        bodyWaterPercent = bodyWaterPercent,
                        segmentalNotes = segmentalNotes.trim()
                    )
                } else {
                    item
                }
            }
        } else {
            val newEntry = BioimpedanceEntry(
                id = "bio_${UUID.randomUUID().toString().take(8)}",
                dateKey = cleanDate,
                weightKg = weightKg,
                bodyFatPercent = bodyFatPercent,
                muscleMassKg = muscleMassKg,
                visceralFat = visceralFat,
                bodyWaterPercent = bodyWaterPercent,
                segmentalNotes = segmentalNotes.trim(),
                isBaseline = false,
                sourceLabel = sourceLabel.ifBlank { "Manual" },
                timestampMs = System.currentTimeMillis()
            )
            existingList + newEntry
        }

        val sorted = NutriBioimpedanceAnalyzer.sortChronological(updatedList)
        val updatedBioMap = currentAppState.bioimpedanceByProfile.toMutableMap()
        updatedBioMap[profile.name] = sorted

        // Nova medicao libera avaliacao de proposta (mas NUNCA altera a meta sozinha)
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        val cfg = currentConfigFor(profile)
        updatedConfigs[profile.name] = cfg.copy(dismissedProposalForEntryId = null)

        currentAppState = currentAppState.copy(
            bioimpedanceByProfile = updatedBioMap,
            profileConfigs = updatedConfigs
        )
        persistAndEmit(
            statusMessage = if (existing != null) {
                "Medicao de bioimpedancia atualizada"
            } else {
                "Nova bioimpedancia registrada (${NutriCalculator.formatDateBr(cleanDate)})"
            }
        )
    }

    fun deleteBioEntry(entryId: String) {
        val profile = currentAppState.activeProfileId
        val existingList = currentBioEntriesFor(profile)
        val target = existingList.firstOrNull { it.id == entryId } ?: return
        if (target.isBaseline) {
            emitState(statusMessage = "A Linha de Base de 30/11/2026 nao pode ser excluida")
            return
        }
        val filtered = existingList.filterNot { it.id == entryId }
        val updatedBioMap = currentAppState.bioimpedanceByProfile.toMutableMap()
        updatedBioMap[profile.name] = NutriBioimpedanceAnalyzer.sortChronological(filtered)
        currentAppState = currentAppState.copy(bioimpedanceByProfile = updatedBioMap)
        persistAndEmit(statusMessage = "Medicao de bioimpedancia removida")
    }

    /**
     * Confirmacao manual obrigatoria: so altera a meta ativa do perfil quando o usuario
     * toca explicitamente em "Aplicar Ajuste".
     */
    fun applyBioRecalibrationProposal() {
        val state = _uiState.value
        val proposal = state.bioProposal
        if (!proposal.hasTargetAdjustment) return

        val profile = state.activeProfileId
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        val currentCfg = currentConfigFor(profile)
        updatedConfigs[profile.name] = currentCfg.copy(
            customTargetsOverride = proposal.suggestedTargets,
            lastCalibrationDateKey = todayKey,
            lastCalibrationNote = proposal.title,
            dismissedProposalForEntryId = proposal.referenceMeasurementId
        )
        currentAppState = currentAppState.copy(profileConfigs = updatedConfigs)
        persistAndEmit(
            statusMessage = "Meta atualizada: ${NutriCalculator.formatInt(proposal.suggestedTargets.calories)} kcal"
        )
    }

    /**
     * Mantem a meta atual inalterada para a medicao mais recente.
     */
    fun dismissBioRecalibrationProposal() {
        val state = _uiState.value
        val profile = state.activeProfileId
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        val currentCfg = currentConfigFor(profile)
        updatedConfigs[profile.name] = currentCfg.copy(
            dismissedProposalForEntryId = state.bioProposal.referenceMeasurementId
        )
        currentAppState = currentAppState.copy(profileConfigs = updatedConfigs)
        persistAndEmit(statusMessage = "Meta atual mantida sem alteracoes")
    }

    fun resetCustomTargetsToPlanDefault() {
        val profile = currentAppState.activeProfileId
        val updatedConfigs = currentAppState.profileConfigs.toMutableMap()
        val currentCfg = currentConfigFor(profile)
        updatedConfigs[profile.name] = currentCfg.copy(
            customTargetsOverride = null,
            lastCalibrationDateKey = null,
            lastCalibrationNote = null
        )
        currentAppState = currentAppState.copy(profileConfigs = updatedConfigs)
        persistAndEmit(statusMessage = "Meta restaurada ao padrao original do plano")
    }

    // --- HIDRATACAO / SUPLEMENTOS / RESET / BACKUP ---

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
        dismissedRebalanceEntryId = null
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
            completedSupplementIds = state.todayLog.completedSupplementIds,
            standaloneEatOutEntries = state.standaloneEatOutEntries
        )
    }

    fun exportBackupJson(): String = repository.exportToJson(currentAppState)

    fun importBackupJson(rawJson: String): Result<Unit> {
        val result = repository.importFromJson(rawJson)
        return result.fold(
            onSuccess = { loaded ->
                currentAppState = loaded
                expandedMealIds.clear()
                dismissedRebalanceEntryId = null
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

    private fun currentBioEntriesFor(profileId: NutriProfileId): List<BioimpedanceEntry> {
        val raw = currentAppState.bioimpedanceByProfile[profileId.name].orEmpty()
        return if (raw.isEmpty()) {
            listOf(NutriBioimpedanceAnalyzer.defaultBaselineFor(profileId))
        } else {
            NutriBioimpedanceAnalyzer.sortChronological(raw)
        }
    }

    private fun currentTodayLog(profileId: NutriProfileId = currentAppState.activeProfileId): DailyNutriLog {
        val cal = calendarProvider()
        val todayKey = currentDateKey(cal)
        val config = currentConfigFor(profileId)
        val effectiveRoutine = NutriCalculator.resolveRoutineMode(
            config.routineModeOverride,
            cal.get(Calendar.DAY_OF_WEEK)
        )
        val logKey = NutriRepository.logKey(profileId, todayKey)
        return currentAppState.logsByProfileAndDate[logKey]
            ?: NutriRepository.createEmptyLog(profileId, todayKey, effectiveRoutine)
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
        val todayLog = currentTodayLog(profile)
        val outOfStockSet = currentAppState.outOfStockIngredientIds.toSet()

        val resolvedMeals = NutriCalculator.resolveMeals(
            profileId = profile,
            routineMode = effectiveRoutine,
            config = config,
            log = todayLog,
            outOfStockIngredientIds = outOfStockSet
        )
        val standaloneEntries = todayLog.eatOutEntries.filter { it.targetMealId.isNullOrBlank() }

        val activeTargets = NutriBioimpedanceAnalyzer.activeTargetsFor(profile, config)
        val balance = NutriCalculator.calculateDailyBalance(
            profileId = profile,
            resolvedMeals = resolvedMeals,
            waterMl = todayLog.waterMl,
            standaloneEatOutEntries = standaloneEntries,
            targetsOverride = config.customTargetsOverride
        )
        val supplements = currentSupplementsFor(profile)

        val profilePrefix = "${profile.name}_"
        val historyLogs = currentAppState.logsByProfileAndDate
            .filterKeys { it.startsWith(profilePrefix) }
            .values
            .sortedByDescending { it.dateKey }
            .take(NutriRepository.MAX_HISTORY_DAYS_PER_PROFILE)
            .map { log -> NutriCalculator.buildHistorySummary(log, config, outOfStockSet) }

        val esnaiderConfig = currentConfigFor(NutriProfileId.ESNAIDER)
        val alyneTodayLog = currentTodayLog(NutriProfileId.ALYNE)
        val shoppingList = NutriShoppingListGenerator.generate(
            shoppingConfig = currentAppState.shoppingConfig,
            esnaiderConfig = esnaiderConfig,
            alyneBreakfastCoffee = alyneTodayLog.alyneBreakfastSkimMilkCoffee,
            alyneDinnerCoffee = alyneTodayLog.alyneDinnerSkimMilkCoffee,
            outOfStockIngredientIds = outOfStockSet
        )

        val latestEntry = todayLog.eatOutEntries.lastOrNull()
        val latestRebalance = if (latestEntry != null && latestEntry.id != dismissedRebalanceEntryId) {
            latestEntry.rebalanceRecommendation
        } else {
            null
        }

        // Fase 3: Bioimpedancia + Recalibragem Assistida
        val bioEntries = currentBioEntriesFor(profile)
        val bioBaseline = bioEntries.firstOrNull { it.isBaseline }
            ?: NutriBioimpedanceAnalyzer.defaultBaselineFor(profile)
        val bioLatest = bioEntries.lastOrNull() ?: bioBaseline
        val bioPrevious = if (bioEntries.size >= 2) bioEntries[bioEntries.size - 2] else null
        val bioDeltaBaseline = if (bioLatest.id != bioBaseline.id) {
            NutriBioimpedanceAnalyzer.computeDelta(bioBaseline, bioLatest)
        } else {
            null
        }
        val bioDeltaPrevious = bioPrevious?.let { prev ->
            NutriBioimpedanceAnalyzer.computeDelta(prev, bioLatest)
        }
        val bioProposal = NutriBioimpedanceAnalyzer.analyze(
            profileId = profile,
            entries = bioEntries,
            currentTargets = activeTargets
        )
        val isProposalPending = bioProposal.hasTargetAdjustment &&
            config.dismissedProposalForEntryId != bioProposal.referenceMeasurementId

        return NutriUiState(
            activeTab = activeTab,
            activeHistorySubTab = activeHistorySubTab,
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
            outOfStockIngredientIds = outOfStockSet,
            shoppingList = shoppingList,
            standaloneEatOutEntries = standaloneEntries,
            latestRebalanceRecommendation = latestRebalance,
            bioEntries = bioEntries,
            bioBaseline = bioBaseline,
            bioLatest = bioLatest,
            bioDeltaFromBaseline = bioDeltaBaseline,
            bioDeltaFromPrevious = bioDeltaPrevious,
            bioProposal = bioProposal,
            isBioProposalActionPending = isProposalPending,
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

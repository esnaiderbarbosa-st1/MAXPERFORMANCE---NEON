package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.ActiveWorkoutSession
import com.example.data.model.AppMode
import com.example.data.model.BetaEvaluationEntity
import com.example.data.model.BioimpedanceRecord
import com.example.data.model.CalendarDaySchedule
import com.example.data.model.CardioSession
import com.example.data.model.Classroom
import com.example.data.model.Exercise
import com.example.data.model.GpsTrackPoint
import com.example.data.model.GymEquipmentConfig
import com.example.data.model.GymProfile
import com.example.data.model.GymWorkoutSession
import com.example.data.model.HeroCarouselItem
import com.example.data.model.OfficialRaceRecord
import com.example.data.model.PeriodizedWorkoutCardData
import com.example.data.model.PreRunCheckIn
import com.example.data.model.RunHudFaceStyle
import com.example.data.model.RunningSession
import com.example.data.model.RunningShoe
import com.example.data.model.SetType
import com.example.data.model.TrainingMethod
import com.example.data.model.UpcomingRaceEvent
import com.example.data.model.UserProfileData
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutHistoryEntry
import com.example.data.model.WorkoutProtocol
import com.example.data.model.WorkoutSessionEntity
import com.example.data.model.WorkoutSessionStatus
import com.example.data.repository.FitnessRepository
import com.example.data.repository.GymHistoryRepository
import com.example.data.repository.LoadProgressionSuggestion
import com.example.data.repository.WorkoutSessionRecoveryCoordinator
import com.example.engine.GymContextManager
import com.example.engine.PaceCalibrationMode
import com.example.engine.WorkoutEngine
import com.example.services.UserManager
import com.example.services.WorkoutServiceState
import com.example.services.ai.GymLoadAdjustment
import com.example.services.domain.HealthEngine
import com.example.services.domain.PerformanceEngine
import com.example.services.recommendation.DecisionResult
import com.example.services.recommendation.FatigueAdvisoryDecision
import com.example.services.recommendation.FatigueAdvisoryState
import com.example.services.recommendation.RecommendationEngine
import com.example.utils.AudioSynth
import com.example.utils.CrashLog
import com.example.utils.GymAudioEngine
import com.example.utils.LevelSuggestion
import com.example.utils.MuscleRecovery
import com.example.utils.RecoveryAndTrophies
import com.example.utils.Trophy
import com.example.utils.WeightCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicBoolean

class MainViewModel(application: Application) : AndroidViewModel(application) {

    internal val db = AppDatabase.getDatabase(application)
    internal val repository = FitnessRepository(db)
    internal val sharedPrefs = application.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE)

    // --- REPOSITORIES & CORE FLOWS ---
    val profileGate: StateFlow<ProfileGate> = repository.rawUserProfileFlow
        .map(::resolveProfileGate)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileGate.Loading)

    val userProfile = repository.userProfileFlow.stateIn(viewModelScope, SharingStarted.Eagerly, UserProfileData())
    val workouts = repository.workoutsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = repository.historyFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val customExercises = repository.customExercisesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cardioSessions = repository.cardioSessionsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val runningSessions = repository.runningSessionsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- RUNNING SHOES, RACES & PLANNING STATE ---
    internal val _runningShoes = MutableStateFlow<List<RunningShoe>>(loadPersistedRunningShoesImpl())
    val runningShoes: StateFlow<List<RunningShoe>> = _runningShoes.asStateFlow()

    internal val officialRacesVaultPrefs = application.getSharedPreferences("official_races_vault_prefs", Context.MODE_PRIVATE)
    internal val _officialRaces = MutableStateFlow<List<OfficialRaceRecord>>(loadPersistedOfficialRacesImpl())
    val officialRaces: StateFlow<List<OfficialRaceRecord>> = _officialRaces.asStateFlow()

    internal val _upcomingRaces = MutableStateFlow<List<UpcomingRaceEvent>>(loadPersistedUpcomingRacesImpl())
    val upcomingRaces: StateFlow<List<UpcomingRaceEvent>> = _upcomingRaces.asStateFlow()

    val selectedShareSession = MutableStateFlow<RunningSession?>(null)
    val selectedDetailSession = MutableStateFlow<RunningSession?>(null)
    val selectedRunningProgramId = MutableStateFlow(sharedPrefs.getString("selected_running_program_id", "run_30m") ?: "run_30m")
    val showRunningProgramsCatalog = MutableStateFlow(false)
    val runningPlanningSubTab = MutableStateFlow(0)
    val activePreRunCheckIn = MutableStateFlow<PreRunCheckIn?>(null)

    internal val _manualPlanDayOverride = MutableStateFlow<Pair<Int, Int>?>(loadPersistedPlanDayOverrideImpl())
    val manualPlanDayOverride: StateFlow<Pair<Int, Int>?> = _manualPlanDayOverride.asStateFlow()

    val coachVoiceEnabled = MutableStateFlow(sharedPrefs.getBoolean("coach_voice_enabled", true))
    val paceCalibrationMode = MutableStateFlow(
        if (sharedPrefs.getBoolean("pace_auto_calibration_14d_enabled", true)) {
            PaceCalibrationMode.AUTO_14_DAYS
        } else {
            PaceCalibrationMode.MANUAL
        }
    )
    val lastPaceCalibrationTimestamp = MutableStateFlow(
        sharedPrefs.getLong("last_pace_calibration_timestamp", 0L)
    )
    val runHudFaceStyle = MutableStateFlow(
        RunHudFaceStyle.fromName(
            sharedPrefs.getString("pref_run_hud_face_style", RunHudFaceStyle.CLEAN_PRO.name)
        )
    )

    val pendingSyncActions = repository.pendingSyncActionsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val betaEvaluations = repository.betaEvaluationsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- GYM PROFILE CONTEXT ---
    val gymProfiles = db.gymProfileDao().getAllGymProfiles().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val activeGymProfile = MutableStateFlow<GymProfile?>(null)

    // --- UI STATES & NAVIGATION ---
    val sessionPrepStatus = MutableStateFlow(com.example.services.telemetry.SessionPrepStepState())
    val activeScreen = MutableStateFlow(AppScreen.HOME)
    val previousScreenStack = MutableStateFlow<List<AppScreen>>(emptyList())
    val lastCompletedWorkoutSummary = MutableStateFlow<CompletedWorkoutSummary?>(null)
    val workoutFlowState = MutableStateFlow<WorkoutFlowState>(WorkoutFlowState.Idle)

    val gymWorkoutSessions: StateFlow<List<GymWorkoutSession>> = combine(
        GymHistoryRepository.sessions,
        history
    ) { repoSessions, roomHistory ->
        mergeGymWorkoutSessionsImpl(repoSessions, roomHistory)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GymHistoryRepository.sessions.value)

    val showGymSavePrompt = MutableStateFlow(false)
    val showGymRegistrationFromWorkout = MutableStateFlow(false)
    val exercisesToSaveInGym = MutableStateFlow<List<String>>(emptyList())
    val firstLaunch = MutableStateFlow(sharedPrefs.getBoolean("first_launch", false))
    val workoutsSubTab = MutableStateFlow(0)
    val historyTab = MutableStateFlow(0)

    val appMode = MutableStateFlow<AppMode>(
        try {
            AppMode.valueOf(
                sharedPrefs.getString("app_mode", AppMode.BODYBUILDING.name) ?: AppMode.BODYBUILDING.name
            )
        } catch (e: Exception) {
            CrashLog.record(e, "MainViewModel.init.appMode")
            AppMode.BODYBUILDING
        }
    )
    val isRunningHudActive = MutableStateFlow(false)

    // --- USER MANAGEMENT & ACCESS CONTROL ---
    val currentUser = UserManager.currentUser
    val allUsers = db.accessControlDao().getAllUsersFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allRequests = db.accessControlDao().getAllRequestsFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs = db.accessControlDao().getAllAuditLogsFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- DERIVED RECOVERY & TROPHIES ---
    val recoveryList: StateFlow<List<MuscleRecovery>> = history.map { hist ->
        RecoveryAndTrophies.calculateRecovery(hist)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trophiesList: StateFlow<List<Trophy>> = combine(history, cardioSessions, workouts) { hist, card, wrk ->
        val customCount = wrk.filter { it.templateId == null }.size
        RecoveryAndTrophies.evaluateTrophies(hist, card, emptyList(), customCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- ACTIVE WORKOUT PLAYER STATE & PREFERRED PROTOCOL PERSISTENCE ---
    val homeRecommendationVersion = MutableStateFlow(0)
    internal val _preferredWorkoutId = MutableStateFlow<String?>(sharedPrefs.getString("preferred_workout_id", null))
    val preferredWorkoutId = _preferredWorkoutId.asStateFlow()

    val preferredProtocolId = MutableStateFlow<String?>(sharedPrefs.getString("preferred_protocol_id", "FULL_BODY") ?: "FULL_BODY")
    val isHybridRunningEnabled = MutableStateFlow<Boolean>(sharedPrefs.getBoolean("preferred_hybrid_running", true))

    // --- CONCURRENT FATIGUE & SUPERCOMPENSATION ---
    val fatigueDecisionState = MutableStateFlow(FatigueAdvisoryDecision.PENDING)
    val isFatigueSimulationEnabled = MutableStateFlow(false)
    internal val hybridRecommendationEngine = RecommendationEngine()

    val fatigueAdvisoryState: StateFlow<FatigueAdvisoryState> = combine(
        history,
        runningSessions,
        cardioSessions,
        fatigueDecisionState,
        isFatigueSimulationEnabled
    ) { gymHist, runHist, cardioHist, decision, simEnabled ->
        val isHybridActive = isHybridRunningEnabled.value || preferredProtocolId.value == "FULL_BODY"
        hybridRecommendationEngine.evaluateConcurrentFatigue(
            gymHistory = gymHist,
            runningHistory = runHist,
            cardioHistory = cardioHist,
            decision = decision,
            simulateThreeConsecutiveDays = simEnabled,
            hybridScheduleHasThreeConsecutiveDays = isHybridActive && simEnabled
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        hybridRecommendationEngine.evaluateConcurrentFatigue(
            gymHistory = emptyList(),
            runningHistory = emptyList(),
            cardioHistory = emptyList(),
            decision = FatigueAdvisoryDecision.PENDING,
            simulateThreeConsecutiveDays = false,
            hybridScheduleHasThreeConsecutiveDays = false
        )
    )

    val activeWorkout = MutableStateFlow<Workout?>(null)
    val currentSessionId = MutableStateFlow<String?>(null)
    val activeSessionsList = MutableStateFlow<List<WorkoutSessionEntity>>(emptyList())
    val activeSessionState: StateFlow<WorkoutSessionEntity?> = repository.activeWorkoutSessionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val hasActiveSession: StateFlow<Boolean> = repository.activeWorkoutSessionFlow
        .map { it != null && it.status == WorkoutSessionStatus.ATIVO.rawValue }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val sessionArchivedNotification = MutableStateFlow<String?>(null)
    val showActiveSessionPrompt = MutableStateFlow(false)
    val isMultipleActiveSessionsConflict = MutableStateFlow(false)
    val sessionToDiscardConfirm = MutableStateFlow<WorkoutSessionEntity?>(null)
    val showNoSetsDialog = MutableStateFlow(false)
    internal val sessionUpdateMutex = Mutex()
    internal val isSessionRecoveryCompleted = AtomicBoolean(false)
    internal val autoSaveInitialized = AtomicBoolean(false)
    internal val isRecoveryInFlight = AtomicBoolean(false)
    internal val isConfirmingWorkoutStart = AtomicBoolean(false)
    val isInitialSessionRecoveryDone = MutableStateFlow(false)
    val isPreSessionActive = MutableStateFlow(false)
    val workoutWarningState = MutableStateFlow<WorkoutWarningData?>(null)
    val workoutErrorMessage = MutableStateFlow<String?>(null)
    val fastSetWarningMessage = MutableStateFlow<String?>(null)
    internal val lastSetCompletionTimes = mutableMapOf<String, Long>()
    val activeExercises = MutableStateFlow<List<WorkoutExercise>>(emptyList())
    val exerciseProgressionSuggestions = MutableStateFlow<Map<String, LoadProgressionSuggestion>>(emptyMap())
    val isRecalculatingSession = MutableStateFlow(false)
    val currentExerciseIndex = MutableStateFlow(0)
    val workoutDurationSeconds = WorkoutServiceState.workoutDurationSeconds

    // Rest Timer
    val isRestTimerActive = WorkoutServiceState.isRestTimerActive
    val restTimeTotal = WorkoutServiceState.restTimeTotal
    val restTimeRemaining = WorkoutServiceState.restTimeRemaining

    // TEMPO Timer
    val isTempoTimerActive = WorkoutServiceState.isTempoTimerActive
    val tempoTimeRemaining = WorkoutServiceState.tempoTimeRemaining
    val tempoTimeTotal = WorkoutServiceState.tempoTimeTotal
    val selectedTrainingMethod = MutableStateFlow<TrainingMethod>(TrainingMethod.LinearMethod)

    // Default Rest Seconds for active session
    val sessionDefaultRestSeconds: MutableStateFlow<Int> = MutableStateFlow(60)

    // Rest Sound Preferences
    val restSoundOption = MutableStateFlow(sharedPrefs.getString("rest_sound_option", "default") ?: "default")
    val restSoundEnabled = MutableStateFlow(sharedPrefs.getBoolean("rest_sound_enabled", true))
    val alertVolume = MutableStateFlow(sharedPrefs.getFloat("audio_alert_volume", 0.85f)).also {
        AudioSynth.setVolumeFactor(it.value)
    }

    val recommendationDecision: StateFlow<DecisionResult> = combine(
        userProfile,
        history,
        activeGymProfile
    ) { prof, hist, gym ->
        buildRecommendationDecisionImpl(prof, hist, gym)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        initialRecommendationDecisionPlaceholder()
    )

    // Admin Panel Selected Tab (Hoisted for Deep Links)
    val adminSelectedTab = MutableStateFlow(0)

    // Sync progress indicators
    val isSyncing = MutableStateFlow(false)
    val syncStatusMessage = MutableStateFlow<String?>(null)

    // AI Coach Interaction States
    val aiCoachResponse = MutableStateFlow<String?>(null)
    val isAiLoading = MutableStateFlow(false)
    val aiQueriesToday = MutableStateFlow(0)

    // Gym Profile (MVP) - Machine Default Weights
    internal val _gymConfigs = MutableStateFlow<Map<String, GymEquipmentConfig>>(emptyMap())
    val gymConfigs = _gymConfigs.asStateFlow()

    internal val _promptedExercises = MutableStateFlow<Set<String>>(emptySet())
    val activeGymPrompt = MutableStateFlow<Pair<String, Float>?>(null)

    // PR Celebration and RPE States
    val activePrCelebration = MutableStateFlow<PrCelebration?>(null)
    val activeRpePrompt = MutableStateFlow<RpePrompt?>(null)
    val prSetIds = MutableStateFlow<Set<String>>(emptySet())

    // Active Classroom Chat
    val activeClassroom = MutableStateFlow<Classroom?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val classroomChatMessages = activeClassroom.flatMapLatest { cls ->
        if (cls != null) repository.getChatMessagesFlow(cls.id) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Experience level & suggestions
    val showLevelUpSuggestion = MutableStateFlow<LevelSuggestion?>(null)
    val forceDiagnosticMessage = MutableStateFlow<String?>(null)

    internal var lastSetCompletionTimestamp: Long = 0L
    val lastSetCompletionTimeMs = MutableStateFlow(0L)
    val favoriteExercisesIds = MutableStateFlow<Set<String>>(emptySet())

    internal var tickerJob: Job? = null

    val gymFontScale = MutableStateFlow(
        sharedPrefs.getFloat("gym_font_scale", 1.0f).coerceIn(0.85f, 1.40f)
    )

    @VisibleForTesting
    internal var startupRecoveryResolverOverride: (suspend () -> WorkoutSessionRecoveryCoordinator.StartupRecoveryOutcome)? = null

    internal var isStartingWorkoutSession = false

    init {
        GymHistoryRepository.init(application)
        loadGymConfigs()
        viewModelScope.launch {
            initializeReactiveObservers()
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            try {
                UserManager.init(app)
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Erro ao inicializar UserManager na abertura do app", e)
            }
            try {
                repository.initDefaultTestUser()
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Erro ao inicializar usuário de teste padrão", e)
            }

            try {
                checkAiCreditsResetImpl()
            } catch (e: Exception) {
                android.util.Log.e("MAX_PERFORMANCE_DEBUG", "Erro ao checar créditos de IA", e)
            }

            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val purged = repository.purgeExpiredSessions(30)
                    if (purged > 0) {
                        android.util.Log.d("MAX_PERFORMANCE_DEBUG", "Manutenção: $purged sessões expiradas removidas do Room.")
                    }
                } catch (e: Exception) {
                    android.util.Log.w("MAX_PERFORMANCE_DEBUG", "Falha na rotina de manutenção de sessões", e)
                }
            }

            val recoveryResolved = checkActiveSessionsInternalImpl()
            if (!recoveryResolved) {
                android.util.Log.w(
                    "MAX_PERFORMANCE_DEBUG",
                    "Recuperação inicial inconclusiva por falha de infraestrutura; auto-save permanece bloqueado para proteger o fallback."
                )
            }
            isInitialSessionRecoveryDone.value = true
        }

        // Restore active gym context persistently across sessions and builds
        viewModelScope.launch {
            gymProfiles.collect { profiles ->
                val app = getApplication<Application>()
                val isNoneSelected = GymContextManager.isNoneSelectedExplicitly(app)
                if (!isNoneSelected) {
                    val savedGymId = sharedPrefs.getString("active_gym_profile_id", null)
                        ?: GymContextManager.getSavedActiveGymId(app)

                    if (savedGymId != null) {
                        val matched = profiles.firstOrNull { it.id == savedGymId }
                        if (matched != null) {
                            if (activeGymProfile.value?.id != matched.id) {
                                activeGymProfile.value = matched
                                GymContextManager.saveActiveGym(app, matched)
                            }
                        } else {
                            val savedContext = GymContextManager.loadSavedGymContext(app)
                            if (savedContext != null && activeGymProfile.value == null) {
                                activeGymProfile.value = savedContext.gymProfile
                            } else if (profiles.isNotEmpty() && activeGymProfile.value == null) {
                                selectGymProfile(profiles.first())
                            }
                        }
                    } else if (profiles.isNotEmpty() && activeGymProfile.value == null) {
                        selectGymProfile(profiles.first())
                    }
                }
            }
        }

        // Automatic synchronization when there are pending actions
        viewModelScope.launch {
            pendingSyncActions.collect { actions ->
                if (actions.isNotEmpty() && !isSyncing.value) {
                    isSyncing.value = true
                    val success = repository.syncPendingActions()
                    if (success) {
                        syncStatusMessage.value = "Sincronização automática concluída!"
                        delay(2000)
                        syncStatusMessage.value = null
                    }
                    isSyncing.value = false
                }
            }
        }

        // Automatic checking for level-up suggestions based on profile/history updates
        viewModelScope.launch {
            combine(repository.rawUserProfileFlow, repository.historyFlow) { p, h ->
                Pair(p, h)
            }.collect { (p, h) ->
                if (p != null && p.nome.isNotBlank() && h.isNotEmpty()) {
                    checkLevelSuggestion(p, h)
                }
            }
        }

        // Automatic complete of TEMPO exercise set when countdown finishes
        viewModelScope.launch {
            var lastRemaining = -1
            tempoTimeRemaining.collect { remaining ->
                if (remaining == 0 && lastRemaining > 0) {
                    val exIdx = currentExerciseIndex.value
                    val list = activeExercises.value
                    if (exIdx in list.indices) {
                        val ex = list[exIdx]
                        if (ex.executionType == "TEMPO") {
                            val uncompletedSetIndex = ex.sets.indexOfFirst { !it.completed }
                            if (uncompletedSetIndex != -1) {
                                toggleSetCompletion(exIdx, uncompletedSetIndex)
                            }
                        }
                    }
                }
                lastRemaining = remaining
            }
        }
    }

    private fun initializeReactiveObservers() {
        viewModelScope.launch {
            combine(history, activeGymProfile, repository.rawUserProfileFlow) { _, _, profile ->
                WeightCalculator.activeUserProfile = profile?.takeIf { it.nome.isNotBlank() }
            }.collect {
                WorkoutEngine.clearCache()
            }
        }
        viewModelScope.launch {
            runningSessions.collect { sessions ->
                recalculateAndPersistShoeMileage(sessions)
            }
        }
    }

    // --- NAVIGATION & MODE ---
    fun navigateToScreen(target: AppScreen) {
        val current = activeScreen.value
        if (current != target) {
            val updatedStack = previousScreenStack.value + current
            previousScreenStack.value = updatedStack.takeLast(10)
            activeScreen.value = target
        }
    }

    fun popBackScreen(fallback: AppScreen = AppScreen.HOME) {
        val stack = previousScreenStack.value
        if (stack.isNotEmpty()) {
            val last = stack.last()
            previousScreenStack.value = stack.dropLast(1)
            activeScreen.value = last
        } else {
            activeScreen.value = fallback
        }
    }

    fun setAppMode(mode: AppMode) {
        if (appMode.value == mode) {
            activeScreen.value = AppScreen.HOME
            return
        }
        appMode.value = mode
        sharedPrefs.edit().putString("app_mode", mode.name).apply()
        activeScreen.value = AppScreen.HOME
    }

    fun setAdminSelectedTab(index: Int) {
        adminSelectedTab.value = index
    }

    fun setFirstLaunch(value: Boolean) {
        sharedPrefs.edit().putBoolean("first_launch", value).apply()
        firstLaunch.value = value
    }

    fun clearWorkoutError() {
        workoutErrorMessage.value = null
    }

    fun clearSessionArchivedNotification() {
        sessionArchivedNotification.value = null
    }

    // --- RUNNING MODULE, SHOES, RACES & TELEMETRY ---
    fun reloadRunningShoesFromPrefs() {
        _runningShoes.value = loadPersistedRunningShoesImpl()
        recalculateAndPersistShoeMileage()
    }

    fun saveOfficialRaceRecord(record: OfficialRaceRecord) = saveOfficialRaceRecordImpl(record)

    fun deleteOfficialRaceRecord(raceId: String) = deleteOfficialRaceRecordImpl(raceId)

    fun reloadUpcomingRacesFromPrefs() {
        _upcomingRaces.value = loadPersistedUpcomingRacesImpl()
    }

    fun saveUpcomingRaceEvent(event: UpcomingRaceEvent) = saveUpcomingRaceEventImpl(event)

    fun deleteUpcomingRaceEvent(eventId: String) = deleteUpcomingRaceEventImpl(eventId)

    fun setManualPlanDayOverride(weekNumber: Int, dayNumber: Int) = setManualPlanDayOverrideImpl(weekNumber, dayNumber)

    fun clearManualPlanDayOverride() = clearManualPlanDayOverrideImpl()

    fun setActivePreRunCheckIn(checkIn: PreRunCheckIn?) {
        activePreRunCheckIn.value = checkIn
    }

    fun openRunningPlanningTab(subTab: Int = 0) {
        runningPlanningSubTab.value = subTab.coerceIn(0, 1)
        showRunningProgramsCatalog.value = false
        navigateToScreen(AppScreen.GYM)
    }

    fun setRunHudFaceStyle(style: RunHudFaceStyle) {
        runHudFaceStyle.value = style
        sharedPrefs.edit().putString("pref_run_hud_face_style", style.name).apply()
    }

    fun setPaceAutoCalibrationEnabled(enabled: Boolean) {
        val mode = if (enabled) PaceCalibrationMode.AUTO_14_DAYS else PaceCalibrationMode.MANUAL
        paceCalibrationMode.value = mode
        sharedPrefs.edit().putBoolean("pace_auto_calibration_14d_enabled", enabled).apply()
    }

    fun setCoachVoiceEnabled(enabled: Boolean) {
        coachVoiceEnabled.value = enabled
        sharedPrefs.edit().putBoolean("coach_voice_enabled", enabled).apply()
    }

    fun selectRunningProgram(programId: String) {
        selectedRunningProgramId.value = programId
        sharedPrefs.edit().putString("selected_running_program_id", programId).apply()
    }

    fun updateSessionShoe(sessionId: String, newShoeName: String?) = updateSessionShoeImpl(sessionId, newShoeName)

    fun updateRunningSessionClassification(sessionId: String, isRace: Boolean, raceName: String?) =
        updateRunningSessionClassificationImpl(sessionId, isRace, raceName)

    fun getSessionById(sessionId: String): RunningSession? = runningSessions.value.find { it.id == sessionId }

    fun selectRunningDetailSession(session: RunningSession) {
        selectedDetailSession.value = session
    }

    fun getGpsPointsForSession(sessionId: String): Flow<List<GpsTrackPoint>> = db.gpsTrackPointDao().getForSession(sessionId)

    suspend fun getGpsPointsForSessionOnce(sessionId: String): List<GpsTrackPoint> = db.gpsTrackPointDao().getForSessionOnce(sessionId)

    fun saveRunningSessionAiReport(sessionId: String, reportText: String) = saveRunningSessionAiReportImpl(sessionId, reportText)

    fun syncWatchMetricsForRunningSession(
        sessionId: String,
        officialDistanceKm: Float,
        avgHrBpm: Int?,
        maxHrBpm: Int?,
        totalSteps: Int?,
        avgCadenceSpm: Int?,
        avgStrideCm: Int?,
        activeCaloriesKcal: Int?,
        totalCaloriesKcal: Int?
    ) = syncWatchMetricsForRunningSessionImpl(
        sessionId = sessionId,
        officialDistanceKm = officialDistanceKm,
        avgHrBpm = avgHrBpm,
        maxHrBpm = maxHrBpm,
        totalSteps = totalSteps,
        avgCadenceSpm = avgCadenceSpm,
        avgStrideCm = avgStrideCm,
        activeCaloriesKcal = activeCaloriesKcal,
        totalCaloriesKcal = totalCaloriesKcal
    )

    fun saveRunnerBaselinePace(baselinePaceMinPerKm: Float, updateTimestamp: Boolean = true) =
        saveRunnerBaselinePaceImpl(baselinePaceMinPerKm, updateTimestamp)

    fun shoeMatches(shoe: RunningShoe, sessionShoeName: String?): Boolean = shoeMatchesImpl(shoe, sessionShoeName)

    fun recalculateAndPersistShoeMileage(sessionsList: List<RunningSession>? = null) =
        recalculateAndPersistShoeMileageImpl(sessionsList)

    fun addRunningShoe(shoe: RunningShoe) = addRunningShoeImpl(shoe)

    fun updateRunningShoe(updatedShoe: RunningShoe) = updateRunningShoeImpl(updatedShoe)

    fun setDefaultRunningShoe(shoeId: String) = setDefaultRunningShoeImpl(shoeId)

    fun retireRunningShoe(shoeId: String) = retireRunningShoeImpl(shoeId)

    fun deleteRunningShoe(shoeId: String) = deleteRunningShoeImpl(shoeId)

    fun adjustShoeDistance(shoeName: String, deltaKm: Float) = adjustShoeDistanceImpl(shoeName, deltaKm)

    fun addDistanceToShoe(shoeName: String, distanceKm: Float) = adjustShoeDistance(shoeName, distanceKm)

    fun saveRunningSession(session: RunningSession) = saveRunningSessionImpl(session)

    fun deleteRunningSession(sessionId: String) = deleteRunningSessionImpl(sessionId)

    // --- BETA EVALUATIONS & FATIGUE / PROTOCOL PREFERENCES ---
    fun saveBetaEvaluation(evaluation: BetaEvaluationEntity) {
        viewModelScope.launch { repository.saveBetaEvaluation(evaluation) }
    }

    fun deleteBetaEvaluation(id: String) {
        viewModelScope.launch { repository.deleteBetaEvaluation(id) }
    }

    fun acceptFatigueRestDay() {
        fatigueDecisionState.value = FatigueAdvisoryDecision.ACCEPTED_REST
        homeRecommendationVersion.value++
    }

    fun overrideFatigueAndTrain() {
        fatigueDecisionState.value = FatigueAdvisoryDecision.OVERRIDDEN_TRAIN
        homeRecommendationVersion.value++
    }

    fun resetOrSimulateFatigueAdvisory(enableSimulation: Boolean = false) {
        isFatigueSimulationEnabled.value = false
        fatigueDecisionState.value = FatigueAdvisoryDecision.PENDING
        homeRecommendationVersion.value++
    }

    fun getMobilityRecoveryWorkout(): Workout = hybridRecommendationEngine.createMobilityRecoveryWorkout()

    fun setPreferredProtocol(protocolId: String?, hybridWithRunning: Boolean = true) {
        _preferredWorkoutId.value = null
        preferredProtocolId.value = protocolId
        isHybridRunningEnabled.value = hybridWithRunning
        sharedPrefs.edit()
            .remove("preferred_workout_id")
            .putString("preferred_protocol_id", protocolId)
            .putBoolean("preferred_hybrid_running", hybridWithRunning)
            .apply()
        homeRecommendationVersion.value++
    }

    fun setPreferredWorkout(workoutId: String?) {
        preferredProtocolId.value = null
        _preferredWorkoutId.value = workoutId
        sharedPrefs.edit()
            .remove("preferred_protocol_id")
            .putString("preferred_workout_id", workoutId)
            .apply()
        homeRecommendationVersion.value++
    }

    fun clearPreferredWorkoutAndProtocol() {
        _preferredWorkoutId.value = null
        preferredProtocolId.value = null
        sharedPrefs.edit()
            .remove("preferred_workout_id")
            .remove("preferred_protocol_id")
            .apply()
        homeRecommendationVersion.value++
    }

    // --- SOUND, AUDIO & DISPLAY PREFERENCES ---
    fun setSessionDefaultRestSeconds(seconds: Int) {
        val sanitized = seconds.coerceIn(5, 600)
        sessionDefaultRestSeconds.value = sanitized
        activeExercises.value = activeExercises.value.map { ex ->
            ex.copy(restTimeSeconds = sanitized)
        }
        persistActiveSessionToRoom()
        saveActiveSession()
    }

    fun setRestSoundOption(option: String) {
        restSoundOption.value = option
        sharedPrefs.edit().putString("rest_sound_option", option).apply()
        syncSoundPrefsWithServiceImpl()
        if (restSoundEnabled.value) {
            GymAudioEngine.previewRestSound(getApplication(), option)
        }
    }

    fun setRestSoundEnabled(enabled: Boolean) {
        restSoundEnabled.value = enabled
        sharedPrefs.edit().putBoolean("rest_sound_enabled", enabled).apply()
        syncSoundPrefsWithServiceImpl()
        if (!enabled) {
            GymAudioEngine.stopAllAndRelease(getApplication())
        }
    }

    fun setAlertVolume(volume: Float) {
        val clamped = volume.coerceIn(0.0f, 1.0f)
        alertVolume.value = clamped
        AudioSynth.setVolumeFactor(clamped)
        sharedPrefs.edit().putFloat("audio_alert_volume", clamped).apply()
    }

    fun adjustGymFontScale(delta: Float) {
        val raw = (gymFontScale.value + delta).coerceIn(0.85f, 1.40f)
        val rounded = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.85f, 1.40f)
        gymFontScale.value = rounded
        sharedPrefs.edit().putFloat("gym_font_scale", rounded).apply()
    }

    fun resetGymFontScale() {
        gymFontScale.value = 1.0f
        sharedPrefs.edit().putFloat("gym_font_scale", 1.0f).apply()
    }

    // --- GYM PROFILES, LOCATION & EQUIPMENT CONFIGS ---
    fun saveGymSessionAiReport(session: GymWorkoutSession, reportText: String, adjustmentsJson: String) =
        saveGymSessionAiReportImpl(session, reportText, adjustmentsJson)

    fun applyAiLoadAdjustmentsToNextWorkout(workoutName: String, adjustments: List<GymLoadAdjustment>) =
        applyAiLoadAdjustmentsToNextWorkoutImpl(workoutName, adjustments)

    fun selectGymProfile(profile: GymProfile?) = selectGymProfileImpl(profile)

    fun saveGymProfileFromSession(name: String, lat: Double?, lng: Double?, usedExercisesIds: List<String>) =
        saveGymProfileFromSessionImpl(name, lat, lng, usedExercisesIds)

    fun deleteGymProfile(id: String) = deleteGymProfileImpl(id)

    fun updateGymProfile(profile: GymProfile) = updateGymProfileImpl(profile)

    @SuppressLint("MissingPermission")
    fun checkNearbyGymProfile(context: Context, onResult: (GymProfile?) -> Unit) =
        checkNearbyGymProfileImpl(context, onResult)

    @SuppressLint("MissingPermission")
    fun getCurrentLocation(context: Context, onResult: (Double?, Double?) -> Unit) =
        getCurrentLocationImpl(context, onResult)

    fun getNeighborhoodFromLocation(context: Context, latitude: Double, longitude: Double, onResult: (String?) -> Unit) =
        getNeighborhoodFromLocationImpl(context, latitude, longitude, onResult)

    fun loadGymConfigs() = loadGymConfigsImpl()

    fun saveGymConfig(exerciseName: String, load: Float) = saveGymConfigImpl(exerciseName, load)

    fun confirmGymConfig(exerciseName: String, load: Float) {
        saveGymConfig(exerciseName, load)
        dismissGymConfigPrompt(exerciseName)
    }

    fun dismissGymConfigPrompt(exerciseName: String) = dismissGymConfigPromptImpl(exerciseName)

    fun deleteGymWorkoutSession(sessionId: String) = deleteGymWorkoutSessionImpl(sessionId)

    fun resetAndClearAllHistory() = resetAndClearAllHistoryImpl()

    // --- SESSION RECOVERY & LIFECYCLE ---
    fun isSessionRecoveryCompleted(): Boolean = isSessionRecoveryCompleted.get()

    fun checkActiveSessions() = checkActiveSessionsImpl()

    @VisibleForTesting
    internal suspend fun runStartupRecovery(
        resolver: suspend () -> WorkoutSessionRecoveryCoordinator.StartupRecoveryOutcome
    ): Boolean = runStartupRecoveryImpl(resolver)

    @VisibleForTesting
    internal fun resetRecoveryGateForTesting() {
        isSessionRecoveryCompleted.set(false)
        autoSaveInitialized.set(false)
    }

    @VisibleForTesting
    internal fun isSessionRecoveryConfirmed(): Boolean = isSessionRecoveryCompleted.get()

    fun isGymWorkoutActivelyRunning(): Boolean {
        return activeScreen.value == AppScreen.PLAYER &&
            activeWorkout.value != null &&
            workoutFlowState.value == WorkoutFlowState.Running &&
            !isPreSessionActive.value
    }

    fun finalizeActiveWorkoutAndNavigateToCompleted() = finalizeActiveWorkoutAndNavigateToCompletedImpl()

    fun addExerciseToActiveWorkout(exercise: Exercise) = addExerciseToActiveWorkoutImpl(exercise)

    fun startWorkoutSession(workout: Workout, forceStart: Boolean = false) = startWorkoutSessionImpl(workout, forceStart)

    fun replaceExerciseInActiveWorkout(index: Int, newExercise: Exercise) = replaceExerciseInActiveWorkoutImpl(index, newExercise)

    fun swapExerciseOrderInActiveWorkout(fromIndex: Int, toIndex: Int) = swapExerciseOrderInActiveWorkoutImpl(fromIndex, toIndex)

    fun createAndReplaceCustomExerciseInActiveWorkout(
        index: Int,
        name: String,
        equipmentCategory: String,
        useLbs: Boolean
    ) = createAndReplaceCustomExerciseInActiveWorkoutImpl(index, name, equipmentCategory, useLbs)

    fun confirmAndStartWorkout() = confirmAndStartWorkoutImpl()

    fun isCurrentGymSessionStarted(): Boolean = isGymSessionStarted(
        flowState = workoutFlowState.value,
        workoutDurationSeconds = workoutDurationSeconds.value,
        isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
        isRestTimerActive = isRestTimerActive.value,
        restTimeRemaining = restTimeRemaining.value,
        exercises = activeExercises.value
    )

    fun resumeActiveWorkoutFromList(targetExerciseIndex: Int? = null): Boolean =
        resumeActiveWorkoutFromListState(
            flowState = workoutFlowState.value,
            workoutDurationSeconds = workoutDurationSeconds.value,
            isWorkoutClockRunning = WorkoutServiceState.isWorkoutClockRunning,
            isRestTimerActive = isRestTimerActive.value,
            restTimeRemaining = restTimeRemaining.value,
            exercises = activeExercises.value,
            isPreSessionActiveFlow = isPreSessionActive,
            currentExerciseIndexFlow = currentExerciseIndex,
            targetExerciseIndex = targetExerciseIndex
        )

    companion object {
        fun resumeActiveWorkoutFromListState(
            flowState: WorkoutFlowState,
            workoutDurationSeconds: Long,
            isWorkoutClockRunning: Boolean,
            isRestTimerActive: Boolean,
            restTimeRemaining: Int,
            exercises: List<WorkoutExercise>,
            isPreSessionActiveFlow: MutableStateFlow<Boolean>,
            currentExerciseIndexFlow: MutableStateFlow<Int>,
            targetExerciseIndex: Int? = null
        ): Boolean {
            if (!isGymSessionStarted(
                    flowState = flowState,
                    workoutDurationSeconds = workoutDurationSeconds,
                    isWorkoutClockRunning = isWorkoutClockRunning,
                    isRestTimerActive = isRestTimerActive,
                    restTimeRemaining = restTimeRemaining,
                    exercises = exercises
                )
            ) {
                return false
            }
            if (targetExerciseIndex != null && targetExerciseIndex in exercises.indices) {
                currentExerciseIndexFlow.value = targetExerciseIndex
            }
            isPreSessionActiveFlow.value = false
            return true
        }

        fun isGymSessionStarted(
            flowState: WorkoutFlowState,
            workoutDurationSeconds: Long,
            isWorkoutClockRunning: Boolean,
            isRestTimerActive: Boolean,
            restTimeRemaining: Int,
            exercises: List<WorkoutExercise>
        ): Boolean =
            flowState == WorkoutFlowState.Running ||
                workoutDurationSeconds > 0L ||
                isWorkoutClockRunning ||
                isRestTimerActive ||
                restTimeRemaining > 0 ||
                exercises.any { ex -> ex.sets.any { it.completed } }

        fun resolveActiveRestExercise(
            activeExercises: List<WorkoutExercise>,
            currentIndex: Int
        ): WorkoutExercise? = activeExercises.getOrNull(currentIndex)

        fun shouldShowRestTimer(
            isRestTimerActive: Boolean,
            restRemainingSeconds: Int
        ): Boolean = isRestTimerActive || restRemainingSeconds > 0
    }

    fun cancelPreSession() = cancelPreSessionImpl()

    fun pauseActiveSessionAndExit() = pauseActiveSessionAndExitImpl()

    fun generateAndStartExpressWorkout(
        durationMinutes: Int,
        objective: String,
        muscleGroup: String,
        technique: String,
        includeWarmup: Boolean = true
    ) = generateAndStartExpressWorkoutImpl(durationMinutes, objective, muscleGroup, technique, includeWarmup)

    fun generateExpressWorkout(
        durationMinutes: Int,
        objective: String,
        muscleGroup: String = "",
        technique: String = "Linear",
        includeWarmup: Boolean = true
    ): Workout = generateExpressWorkoutImpl(durationMinutes, objective, muscleGroup, technique, includeWarmup)

    fun syncTimersFromPhysicalClockOnResume() = syncTimersFromPhysicalClockOnResumeImpl()

    fun startTempoTimer(seconds: Int) {
        WorkoutServiceState.startTempoClock(seconds)
        AudioSynth.playTickSound()
    }

    fun pauseTempoTimer() {
        isTempoTimerActive.value = false
        AudioSynth.playTickSound()
    }

    fun resumeTempoTimer() {
        isTempoTimerActive.value = true
        AudioSynth.playTickSound()
    }

    fun resetTempoTimer() {
        isTempoTimerActive.value = false
        tempoTimeRemaining.value = tempoTimeTotal.value
        AudioSynth.playTickSound()
    }

    fun modifyRestTimer(secondsDelta: Int) = modifyRestTimerImpl(secondsDelta)

    fun skipRestTimer() = skipRestTimerImpl()

    // --- PERFORMANCE & ACTIVE SET MUTATIONS ---
    fun getHistoricalMaxForExercise(exerciseName: String): Pair<Float, Int> =
        PerformanceEngine.getHistoricalMaxForExercise(history.value, exerciseName)

    fun getHistoricalMaxRepsForWeight(exerciseName: String, weight: Float): Int =
        PerformanceEngine.getHistoricalMaxRepsForWeight(history.value, exerciseName, weight)

    data class ExerciseWeeklyProgress(
        val weekLabel: String,
        val totalVolume: Float,
        val maxWeight: Float,
        val totalSets: Int,
        val timestamp: Long
    )

    fun getWeeklyProgressForExercise(exerciseName: String): List<ExerciseWeeklyProgress> =
        PerformanceEngine.getWeeklyProgressForExercise(history.value, exerciseName)

    fun getWeeklyProgress(): Pair<Int, Int> = getWeeklyProgressImpl()

    fun dismissPrCelebration(celebration: PrCelebration) {
        activePrCelebration.value = null
    }

    fun recordRpeForSet(exerciseIndex: Int, setIndex: Int, rpeValue: String) =
        recordRpeForSetImpl(exerciseIndex, setIndex, rpeValue)

    fun persistActiveSessionToRoom() = persistActiveSessionToRoomImpl()

    fun updateExerciseNotes(exerciseIndex: Int, notes: String) = updateExerciseNotesImpl(exerciseIndex, notes)

    fun updateExerciseNotesByName(exerciseName: String, notes: String) = updateExerciseNotesByNameImpl(exerciseName, notes)

    fun updateExerciseEquipmentByName(
        exerciseName: String,
        equipmentCategory: String,
        applyWeightToUncompletedSets: Float? = null
    ) = updateExerciseEquipmentByNameImpl(exerciseName, equipmentCategory, applyWeightToUncompletedSets)

    fun toggleSetCompletion(exerciseIndex: Int, setIndex: Int) = toggleSetCompletionImpl(exerciseIndex, setIndex)

    fun updateSetMetrics(exerciseIndex: Int, setIndex: Int, repsDelta: Int, weightDelta: Float) =
        updateSetMetricsImpl(exerciseIndex, setIndex, repsDelta, weightDelta)

    fun setSetMetrics(exerciseIndex: Int, setIndex: Int, reps: Int, weight: Float) =
        setSetMetricsImpl(exerciseIndex, setIndex, reps, weight)

    fun updateExerciseSetType(exerciseIndex: Int, newType: SetType) = updateExerciseSetTypeImpl(exerciseIndex, newType)

    fun updateExerciseRestTime(exerciseIndex: Int, restSeconds: Int) = updateExerciseRestTimeImpl(exerciseIndex, restSeconds)

    fun updateExerciseProgression(exerciseId: String, newProgression: String) = updateExerciseProgressionImpl(exerciseId, newProgression)

    fun deleteSetFromExercise(exerciseIndex: Int, setIndex: Int) = deleteSetFromExerciseImpl(exerciseIndex, setIndex)

    fun addSetToExercise(exerciseIndex: Int) = addSetToExerciseImpl(exerciseIndex)

    fun reorderSessionExercises(fromIndex: Int, toIndex: Int) {
        reorderActiveWorkoutExercises(fromIndex, toIndex)
    }

    fun commitReorderedSessionExercises(newOrderedList: List<WorkoutExercise>) = commitReorderedSessionExercisesImpl(newOrderedList)

    fun reorderActiveWorkoutExercises(fromIndex: Int, toIndex: Int) = reorderActiveWorkoutExercisesImpl(fromIndex, toIndex)

    fun removeExerciseFromActiveWorkout(index: Int) = removeExerciseFromActiveWorkoutImpl(index)

    fun optimizeActiveWorkoutSequence() = optimizeActiveWorkoutSequenceImpl()

    // --- SESSION COMPLETION, DISCARD & PERSISTENCE ---
    fun finishActiveWorkout(isEarly: Boolean = false, autoCompleteIfEmpty: Boolean = false) =
        finishActiveWorkoutImpl(isEarly, autoCompleteIfEmpty)

    fun dismissNoSetsDialog() {
        showNoSetsDialog.value = false
    }

    fun endWorkoutAsNotPerformed() = endWorkoutAsNotPerformedImpl()

    fun requestDiscardSession(session: WorkoutSessionEntity) {
        sessionToDiscardConfirm.value = session
    }

    fun requestDiscardCurrentActiveSession() = requestDiscardCurrentActiveSessionImpl()

    fun cancelDiscardConfirmation() {
        sessionToDiscardConfirm.value = null
    }

    fun executeDiscardSession() = executeDiscardSessionImpl()

    fun cancelActiveWorkoutDirect() = cancelActiveWorkoutDirectImpl()

    fun cancelActiveWorkout() {
        requestDiscardCurrentActiveSession()
    }

    fun tryFinishActiveWorkout(onShowPartialConfirmation: () -> Unit) = tryFinishActiveWorkoutImpl(onShowPartialConfirmation)

    fun getFlowStateString(flowState: WorkoutFlowState): String = getFlowStateStringImpl(flowState)

    fun parseFlowState(flowStateStr: String?): WorkoutFlowState = parseFlowStateImpl(flowStateStr)

    fun getActiveWorkoutSession(): ActiveWorkoutSession? = getActiveWorkoutSessionImpl()

    fun saveActiveSession() = saveActiveSessionImpl()

    fun restoreActiveSession(targetSessionId: String? = null) = restoreActiveSessionImpl(targetSessionId)

    fun setupActiveSessionAutoSave() = setupActiveSessionAutoSaveImpl()

    // --- PROFILE, LEVEL SUGGESTIONS, BIOIMPEDANCE & CARDIO ---
    fun checkLevelSuggestion(profile: UserProfileData, hist: List<WorkoutHistoryEntry>) =
        checkLevelSuggestionImpl(profile, hist)

    fun acceptLevelUpSuggestion(newLevel: String) = acceptLevelUpSuggestionImpl(newLevel)

    fun declineLevelUpSuggestion() = declineLevelUpSuggestionImpl()

    fun saveOnboardingProfile(
        name: String,
        age: Int,
        weight: Float,
        height: Int,
        experience: String,
        goal: String
    ) = saveOnboardingProfileImpl(name, age, weight, height, experience, goal)

    fun saveDeveloperOnboardingProfile(name: String) = saveDeveloperOnboardingProfileImpl(name)

    fun runManualLevelSuggestion() = runManualLevelSuggestionImpl()

    fun loadPresetProfile(preset: UserProfileData) = loadPresetProfileImpl(preset)

    fun completeInitialProfileSetup(
        name: String,
        gender: String,
        age: Int,
        heightCm: Int,
        weightKg: Float,
        weeklyGoal: Int
    ) = completeInitialProfileSetupImpl(name, gender, age, heightCm, weightKg, weeklyGoal)

    fun updateProfileData(
        name: String,
        gender: String,
        age: Int,
        height: Int,
        weight: Float,
        experience: String,
        location: String,
        weeklyGoal: Int,
        iconStyle: String
    ) = updateProfileDataImpl(name, gender, age, height, weight, experience, location, weeklyGoal, iconStyle)

    fun saveBioimpedanceRecord(record: BioimpedanceRecord) = saveBioimpedanceRecordImpl(record)

    fun deleteBioimpedanceRecord(recordId: String) = deleteBioimpedanceRecordImpl(recordId)

    fun getBioimpedanceHistory(json: String): List<BioimpedanceRecord> = getBioimpedanceHistoryImpl(json)

    fun serializeBioimpedanceHistory(list: List<BioimpedanceRecord>): String = serializeBioimpedanceHistoryImpl(list)

    fun validateAndFixExtractedData(raw: BioimpedanceRecord, profile: UserProfileData): BioimpedanceRecord =
        validateAndFixExtractedDataImpl(raw, profile)

    fun checkBiologicalConsistency(record: BioimpedanceRecord): Boolean = HealthEngine.checkBiologicalConsistency(record)

    fun parseBioimpedanceRecordFromJson(json: String): BioimpedanceRecord = parseBioimpedanceRecordFromJsonImpl(json)

    fun scanCardio(base64Image: String, onResult: (CardioSession) -> Unit, onError: (String) -> Unit) =
        scanCardioImpl(base64Image, onResult, onError)

    fun saveCardioSession(session: CardioSession) = saveCardioSessionImpl(session)

    fun deleteCardioSession(sessionId: String) {
        viewModelScope.launch { repository.deleteCardio(sessionId) }
    }

    fun parseCardioSessionFromJson(json: String): CardioSession = parseCardioSessionFromJsonImpl(json)

    fun logCardioActivity(type: String, durationMin: Int, caloriesBurned: Int) =
        logCardioActivityImpl(type, durationMin, caloriesBurned)

    // --- SYNC, WORKOUT BUILDER, LIBRARY & AI COACH ---
    fun triggerManualSync() = triggerManualSyncImpl()

    fun createAndSaveCustomWorkout(name: String, description: String, selectedExercises: List<Exercise>) =
        createAndSaveCustomWorkoutImpl(name, description, selectedExercises)

    fun saveAndStartProtocol(protocol: WorkoutProtocol) = saveAndStartProtocolImpl(protocol)

    fun importAiWorkout(aiText: String) = importAiWorkoutImpl(aiText)

    fun deleteSavedWorkout(id: String) {
        viewModelScope.launch {
            repository.deleteWorkout(id)
            AudioSynth.playTickSound()
        }
    }

    fun toggleExerciseFavorite(id: String) = toggleExerciseFavoriteImpl(id)

    fun loadFavoritesFromPrefs() {
        val saved = sharedPrefs.getStringSet("favorites", emptySet()) ?: emptySet()
        favoriteExercisesIds.value = saved
    }

    fun addNewCustomExercise(name: String, category: String, description: String, difficulty: String) =
        addNewCustomExerciseImpl(name, category, description, difficulty)

    fun queryAiCoach(prompt: String) = queryAiCoachImpl(prompt)

    fun clearAiResponse() {
        aiCoachResponse.value = null
    }

    // --- DEVELOPER MODE OPERATIONS (DEBUG ONLY) ---
    fun devResetEnvironment() = devResetEnvironmentImpl()

    fun devSeedExercises() = devSeedExercisesImpl()

    fun devGenerateHistory(months: Int) = devGenerateHistoryImpl(months)

    fun devGenerateSessions(count: Int) = devGenerateSessionsImpl(count)

    fun devInsertFakeBioimpedance() = devInsertFakeBioimpedanceImpl()

    fun devInsertFakeCardio() = devInsertFakeCardioImpl()

    fun devSimulateLowRecovery() = devSimulateLowRecoveryImpl()

    fun devUnlockAllTrophies() = devUnlockAllTrophiesImpl()

    fun devCreateWorkoutRoutine(type: String) = devCreateWorkoutRoutineImpl(type)

    fun devClearWorkouts() = devClearWorkoutsImpl()

    fun devClearBioimpedance() = devClearBioimpedanceImpl()

    fun devClearRecovery() = devClearRecoveryImpl()

    fun devImportAuthorHistory(onResult: (Int) -> Unit) = devImportAuthorHistoryImpl(onResult)

    fun devAddDefaultTafUpcomingEvent(): Boolean = devAddDefaultTafUpcomingEventImpl()

    // --- HOME HERO CAROUSEL, SCHEDULE & FEEDBACK ---
    fun generateWorkoutFeedbackMessage(
        workout: Workout,
        exercises: List<WorkoutExercise>,
        durationSeconds: Int,
        isEarly: Boolean
    ): List<String> = generateWorkoutFeedbackMessageImpl(workout, exercises, durationSeconds, isEarly)

    fun getSuggestedPlanWorkout(): Workout = getSuggestedPlanWorkoutImpl()

    fun getPeriodizedWorkoutSequence(): List<PeriodizedWorkoutCardData> = getPeriodizedWorkoutSequenceImpl()

    fun getHeroCarouselData(): Pair<List<HeroCarouselItem>, Int> = getHeroCarouselDataImpl()

    fun getUpcoming7DaysSchedule(): List<CalendarDaySchedule> = getUpcoming7DaysScheduleImpl()

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        tickerJob = null
        runCatching { GymAudioEngine.stopAllAndRelease(getApplication()) }
        if (!com.example.MainActivity.isRunningSessionActive) {
            runCatching { AudioSynth.abandonAudioFocus(getApplication()) }
        }
    }
}

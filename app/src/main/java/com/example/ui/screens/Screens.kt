package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.services.HeartRateBleManager
import com.example.services.HrConnectionState
import com.example.ui.components.*
import com.example.ui.theme.Primary
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkoutFlowState
import com.example.utils.customViewForScrollCapture

fun uriToBase64(context: android.content.Context, uri: android.net.Uri): String? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri)
        val bytes = inputStream?.readBytes()
        inputStream?.close()
        if (bytes != null) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } else null
    } catch (e: Exception) {
        null
    }
}

// ==================== SCREEN 1: HOME ====================
@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val workoutsList by viewModel.workouts.collectAsState()
    val historyList by viewModel.history.collectAsState()
    val recoveryList by viewModel.recoveryList.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val activeGymProfile by viewModel.activeGymProfile.collectAsState()
    val activeWorkout by viewModel.activeWorkout.collectAsState()
    val workoutFlowState by viewModel.workoutFlowState.collectAsState()
    val homeRecommendationVersion by viewModel.homeRecommendationVersion.collectAsState()
    val hasActiveSession by viewModel.hasActiveSession.collectAsState()
    val runningSessions by viewModel.runningSessions.collectAsState()
    val preferredProtocolId by viewModel.preferredProtocolId.collectAsState()
    val preferredWorkoutId by viewModel.preferredWorkoutId.collectAsState()
    val gymWorkoutSessions by viewModel.gymWorkoutSessions.collectAsState()
    val fatigueAdvisoryState by viewModel.fatigueAdvisoryState.collectAsState()

    var showHomeGymSelectorBottomSheet by remember { mutableStateOf(false) }
    var showExpressBottomSheet by remember { mutableStateOf(false) }
    var showCreationHubBottomSheet by remember { mutableStateOf(false) }
    var selectedGymSessionForShareModal by remember { mutableStateOf<com.example.data.model.GymWorkoutSession?>(null) }
    var showWhyThisWorkoutBottomSheet by remember { mutableStateOf(false) }
    var showSwapWorkoutBottomSheet by remember { mutableStateOf(false) }
    var showDiscardAndStartDialog by remember { mutableStateOf(false) }
    var peekingCarouselItem by remember { mutableStateOf<com.example.data.model.HeroCarouselItem?>(null) }

    val context = LocalContext.current
    val bleManager = remember { HeartRateBleManager.getInstance(context) }
    val hrConnectionState by bleManager.connectionState.collectAsState()
    val currentBpm by bleManager.currentBpm.collectAsState()
    var showHrPairingSheet by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val allGranted = perms.values.all { it }
        if (allGranted) {
            showHrPairingSheet = true
            bleManager.startScan()
        } else {
            Toast.makeText(context, "Permissões de Bluetooth necessárias para parear a cinta", Toast.LENGTH_LONG).show()
        }
    }

    fun requestBlePermissionsAndOpenSheet() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val needsRequest = perms.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needsRequest) {
            blePermissionLauncher.launch(perms.toTypedArray())
        } else {
            showHrPairingSheet = true
            bleManager.startScan()
        }
    }

    val isSessionActive = hasActiveSession || (activeWorkout != null &&
        workoutFlowState != WorkoutFlowState.Finished &&
        workoutFlowState != WorkoutFlowState.Abandoned)

    // Time-based greeting (SPRINT UX-007: Concise "Bom dia, Esnaider")
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val firstName = remember(profile.nome) {
        profile.nome.split(" ").firstOrNull()?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() } ?: "Atleta"
    }
    val timeGreeting = remember(hour) {
        when (hour) {
            in 5..11 -> "Bom dia"
            in 12..17 -> "Boa tarde"
            else -> "Boa noite"
        }
    }
    val headerGreetingTitle = "$timeGreeting, $firstName"
    val headerGreetingSubtitle = "Pronto para evoluir hoje?"

    val suggestedPlan = remember(workoutsList, historyList, profile.nivelExperiencia, homeRecommendationVersion, preferredProtocolId, preferredWorkoutId, fatigueAdvisoryState) {
        viewModel.getSuggestedPlanWorkout()
    }

    val carouselData = remember(
        workoutsList,
        historyList,
        runningSessions,
        profile.nivelExperiencia,
        homeRecommendationVersion,
        preferredProtocolId,
        preferredWorkoutId,
        fatigueAdvisoryState
    ) {
        viewModel.getHeroCarouselData()
    }
    val carouselItems = carouselData.first
    val targetCarouselPage = carouselData.second

    val heroPagerState = rememberPagerState(
        initialPage = targetCarouselPage.coerceIn(0, (carouselItems.size - 1).coerceAtLeast(0)),
        pageCount = { carouselItems.size.coerceAtLeast(1) }
    )

    LaunchedEffect(targetCarouselPage, homeRecommendationVersion, preferredProtocolId, preferredWorkoutId, fatigueAdvisoryState.decision) {
        if (carouselItems.isNotEmpty() && targetCarouselPage in carouselItems.indices) {
            if (heroPagerState.currentPage != targetCarouselPage) {
                heroPagerState.animateScrollToPage(targetCarouselPage)
            }
        }
    }

    val currentWorkoutName = if (isSessionActive) {
        activeWorkout?.name ?: suggestedPlan.name
    } else {
        suggestedPlan.name
    }

    val isWorkoutCompletedToday = remember(historyList, runningSessions) {
        val todayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        historyList.any { it.date >= todayStart } || runningSessions.any { it.date >= todayStart }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .customViewForScrollCapture()
                .background(Color.Transparent)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
        ) {
            // ================= 1. CABEÇALHO (LOGO + AVATAR + SAUDAÇÃO) =================
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 0.dp, bottom = 0.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_header_card"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Toggle de Modo: MUSCULAÇÃO / CORRIDA
                        val currentAppMode by viewModel.appMode.collectAsState()
                        AppModeSegmentedToggle(
                            currentMode = currentAppMode,
                            onModeSelected = { viewModel.setAppMode(it) }
                        )

                        // Right Controls: Clean, unified 3 elements (BLE HR + Quick Actions Menu + Compact Avatar)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 1. Pílula/Botão do Monitor Cardíaco BLE
                            if (hrConnectionState == HrConnectionState.CONNECTED && currentBpm > 0) {
                                Surface(
                                    onClick = {
                                        requestBlePermissionsAndOpenSheet()
                                        com.example.utils.AudioSynth.playTickSound()
                                    },
                                    color = Color(0xFF1A1A22),
                                    shape = RoundedCornerShape(17.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("btn_header_hr_monitor")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = "Monitor cardíaco conectado",
                                            tint = Color(0xFFFF4D4D),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "$currentBpm",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1A1A22))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                        .clickable {
                                            requestBlePermissionsAndOpenSheet()
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                        .testTag("btn_header_hr_monitor"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FavoriteBorder,
                                        contentDescription = "Parear monitor cardíaco BLE",
                                        tint = if (hrConnectionState == HrConnectionState.CONNECTING) Color(0xFFFFB300) else Color(0xFF8E8E93),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }

                            // 2. Botão de Ação Rápida com Dropdown compacto (Central de Criação, Share Card, Treino Express)
                            var showQuickActionMenu by remember { mutableStateOf(false) }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1A1A22))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                        .clickable {
                                            showQuickActionMenu = true
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                        .testTag("btn_header_quick_actions"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Ações Rápidas",
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showQuickActionMenu,
                                    onDismissRequest = { showQuickActionMenu = false },
                                    modifier = Modifier.background(Color(0xFF1E1E26))
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Central de Criação", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Add, null, tint = Primary, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showQuickActionMenu = false
                                            showCreationHubBottomSheet = true
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share Card MAX GYM", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Share, null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showQuickActionMenu = false
                                            val latest = gymWorkoutSessions.firstOrNull()
                                            if (latest != null) {
                                                selectedGymSessionForShareModal = latest
                                            } else {
                                                Toast.makeText(context, "Conclua uma sessão de musculação para gerar o Share Card GYM!", Toast.LENGTH_SHORT).show()
                                            }
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Histórico Musculação", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.History, null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showQuickActionMenu = false
                                            viewModel.historyTab.value = 1
                                            viewModel.activeScreen.value = AppScreen.DIARIO
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Treino Express", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Bolt, null, tint = Color(0xFFFFB300), modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showQuickActionMenu = false
                                            showExpressBottomSheet = true
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                    )
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = com.example.utils.AppBuildInfo.compactSignature,
                                            color = Color(0xFF757580),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            // 3. Avatar do Usuário ("E"): compacto (34.dp), elegante com borda sutil
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1A1A22))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                    .clickable {
                                        viewModel.activeScreen.value = AppScreen.PROFILE
                                        com.example.utils.AudioSynth.playTickSound()
                                    }
                                    .testTag("btn_header_profile"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (profile.foto.isNotEmpty()) {
                                    AsyncImage(
                                        model = profile.foto,
                                        contentDescription = "Perfil",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else {
                                    Text(
                                        text = firstName.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = headerGreetingTitle,
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.5).sp
                            )
                            Text(
                                text = headerGreetingSubtitle,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // ================= 1.1 CARD: TREINO EM ANDAMENTO (TRAVA DE SESSÃO ÚNICA) =================
            if (isSessionActive && activeWorkout != null) {
                item {
                    val durationSec by viewModel.workoutDurationSeconds.collectAsState()
                    val dMins = durationSec / 60
                    val dSecs = durationSec % 60
                    val durationStr = String.format(java.util.Locale.US, "%02d:%02d", dMins, dSecs)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("active_gym_session_card"),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                        border = BorderStroke(1.5.dp, Color(0xFF0EA5E9)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                    Text(
                                        text = "TREINO EM ANDAMENTO",
                                        color = Color(0xFF0EA5E9),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                    )
                                }
                                Text(
                                    text = durationStr,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = activeWorkout?.name ?: "Sessão de Treino",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        com.example.utils.AudioSynth.playTickSound()
                                        viewModel.activeScreen.value = AppScreen.PLAYER
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "Retomar Treino",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        com.example.utils.AudioSynth.playTickSound()
                                        showDiscardAndStartDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "Descartar e Iniciar Novo",
                                        color = Color(0xFFEF4444),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ================= 2. BENTO SUPERIOR (RECUPERAÇÃO | ACADEMIA | FADIGA) =================
            item {
                val selectedRunProgramId by viewModel.selectedRunningProgramId.collectAsState()
                val hybridReadinessReport = remember(
                    historyList,
                    gymWorkoutSessions,
                    runningSessions,
                    profile.idade,
                    profile.fcMaxCalibradaBpm,
                    selectedRunProgramId,
                    fatigueAdvisoryState.consecutiveDays
                ) {
                    HybridReadinessEngine.evaluate(
                        gymHistory = historyList,
                        gymSessions = gymWorkoutSessions,
                        runningHistory = runningSessions,
                        athleteAge = profile.idade,
                        selectedRunningProgramId = selectedRunProgramId,
                        consecutiveDays = fatigueAdvisoryState.consecutiveDays,
                        calibratedMaxHrBpm = profile.fcMaxCalibradaBpm
                    )
                }

                FlowHomeBentoRow3Cards(
                    gymName = activeGymProfile?.name ?: "Smart Fit",
                    readinessLevel = hybridReadinessReport.homeBadgeLabel,
                    currentBpm = if (hrConnectionState == HrConnectionState.CONNECTED) currentBpm else 0,
                    fatigueAdvisory = fatigueAdvisoryState,
                    hybridReadinessReport = hybridReadinessReport,
                    onSwapToRegenerativeZ2 = {
                        viewModel.selectRunningProgram("free_regenerative")
                        Toast.makeText(
                            context,
                            "Sessão de hoje trocada por Rodagem Regenerativa Z2 (Proteção de Inferiores)!",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    onFatigueClick = {
                        viewModel.resetOrSimulateFatigueAdvisory(false)
                        com.example.utils.AudioSynth.playTickSound()
                    },
                    onGymClick = {
                        showHomeGymSelectorBottomSheet = true
                        com.example.utils.AudioSynth.playTickSound()
                    }
                )
            }

            // ================= 3. HERO CARD (CARROSSEL FLUIDO COM HORIZONTAL PAGER) =================
            item {
                val weeklyProgress = remember(historyList, runningSessions, profile.metaSemanal, fatigueAdvisoryState) {
                    viewModel.getWeeklyProgress()
                }

                val avgRecovery = remember(recoveryList) {
                    if (recoveryList.isEmpty()) 1.0f else recoveryList.map { it.recoveryPercent }.average().toFloat()
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (fatigueAdvisoryState.isTriggered) {
                        SmartFatigueModeSwitcher(
                            advisory = fatigueAdvisoryState,
                            onAcceptRest = {
                                com.example.utils.AudioSynth.playTickSound()
                                viewModel.acceptFatigueRestDay()
                            },
                            onOverrideTrain = {
                                com.example.utils.AudioSynth.playTickSound()
                                viewModel.overrideFatigueAndTrain()
                            }
                        )
                    }

                    HorizontalPager(
                        state = heroPagerState,
                        beyondViewportPageCount = 1,
                        contentPadding = PaddingValues(horizontal = 0.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hero_carousel_pager")
                    ) { page ->
                        val item = carouselItems.getOrNull(page) ?: return@HorizontalPager

                        val pageOffset = ((heroPagerState.currentPage - page) + heroPagerState.currentPageOffsetFraction)
                            .let { kotlin.math.abs(it) }
                            .coerceIn(0f, 1f)
                        val scale = androidx.compose.ui.util.lerp(1.0f, 0.95f, pageOffset)
                        val alpha = androidx.compose.ui.util.lerp(1.0f, 0.75f, pageOffset)

                        val itemExercisesList = remember(item.workout.exercisesJson) {
                            com.example.utils.JsonUtils.parseWorkoutExercises(item.workout.exercisesJson)
                        }

                        val primaryCategory = remember(itemExercisesList, item.workout.name) {
                            itemExercisesList.map { it.category }
                                .filter { it.isNotBlank() && !it.equals("Geral", ignoreCase = true) }
                                .firstOrNull() ?: if (item.workout.name.lowercase().contains("costas")) "Costas" else "Peito"
                        }

                        val daysSinceLastStimulus = remember(historyList, primaryCategory) {
                            val lastEntry = historyList.firstOrNull { hist ->
                                val exs = com.example.utils.JsonUtils.parseWorkoutExercises(hist.exercisesJson)
                                exs.any { it.category.equals(primaryCategory, ignoreCase = true) && it.sets.any { s -> s.completed } }
                            }
                            if (lastEntry != null) {
                                com.example.services.recommendation.engine001.TrainingEngine001
                                    .calculateCalendarDaysBetween(lastEntry.date)
                                    .coerceAtLeast(1)
                            } else {
                                null
                            }
                        }

                        val currentActiveW = activeWorkout
                        val isThisItemActiveSession = isSessionActive && currentActiveW?.id == item.workout.id

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    this.alpha = alpha
                                }
                        ) {
                            FlowHomeHeroCard(
                                workoutName = item.workout.name,
                                exercisesList = if (isThisItemActiveSession) {
                                    com.example.utils.JsonUtils.parseWorkoutExercises(currentActiveW.exercisesJson)
                                } else itemExercisesList,
                                isSessionActive = isThisItemActiveSession,
                                isWorkoutCompletedToday = isWorkoutCompletedToday,
                                isLoading = itemExercisesList.isEmpty() && !item.isRunning && !isWorkoutCompletedToday,
                                activeGymName = activeGymProfile?.name ?: "Smart Fit",
                                lastStimulusDays = daysSinceLastStimulus,
                                weeklyProgress = weeklyProgress,
                                recoveryPercent = avgRecovery,
                                badgeLabel = item.badgeLabel,
                                customTitle = item.title,
                                customSubtitle = item.subtitle,
                                customDurationText = item.durationText,
                                advanceGymLabel = item.advanceGymButtonLabel,
                                onAdvanceGymClick = item.nextGymWorkoutToAdvance?.let { advWorkout ->
                                    {
                                        com.example.utils.AudioSynth.playTickSound()
                                        viewModel.startWorkoutSession(advWorkout)
                                    }
                                },
                                fatigueAdvisory = fatigueAdvisoryState,
                                onAcceptRestClick = {
                                    com.example.utils.AudioSynth.playTickSound()
                                    viewModel.acceptFatigueRestDay()
                                },
                                onOverrideTrainClick = {
                                    com.example.utils.AudioSynth.playTickSound()
                                    viewModel.overrideFatigueAndTrain()
                                },
                                onResetFatigueClick = {
                                    com.example.utils.AudioSynth.playTickSound()
                                    viewModel.resetOrSimulateFatigueAdvisory(false)
                                },
                                onClick = {
                                    if (isThisItemActiveSession) {
                                        viewModel.activeScreen.value = AppScreen.PLAYER
                                    } else if (item.isRunning || item.workout.id.contains("RUNNING")) {
                                        viewModel.setAppMode(com.example.data.model.AppMode.RUNNING)
                                    } else {
                                        viewModel.startWorkoutSession(item.workout)
                                    }
                                    com.example.utils.AudioSynth.playTickSound()
                                },
                                onSwapClick = {
                                    showSwapWorkoutBottomSheet = true
                                    com.example.utils.AudioSynth.playTickSound()
                                },
                                onPeekClick = if (item.isRunning && item.nextGymWorkoutToAdvance != null) null else ({
                                    peekingCarouselItem = item
                                })
                            )
                        }
                    }

                    // Indicadores discretos de página (dots/pílulas)
                    if (carouselItems.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            carouselItems.indices.forEach { idx ->
                                val isSelected = heroPagerState.currentPage == idx
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isSelected) 22.dp else 7.dp,
                                    label = "carousel_dot_width"
                                )
                                val dotColor by animateColorAsState(
                                    targetValue = if (isSelected) Primary else Color.White.copy(alpha = 0.25f),
                                    label = "carousel_dot_color"
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(6.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                        }
                    }
                }
            }

            // ================= 4. CRONOGRAMA DE PERIODIZAÇÃO (CALENDÁRIO 7 DIAS) =================
            item {
                val calendarSchedule = remember(
                    workoutsList,
                    historyList,
                    runningSessions,
                    profile.nivelExperiencia,
                    profile.metaSemanal,
                    homeRecommendationVersion,
                    fatigueAdvisoryState
                ) {
                    viewModel.getUpcoming7DaysSchedule()
                }

                val activeHeroItem = carouselItems.getOrNull(heroPagerState.currentPage) ?: carouselItems.firstOrNull()

                WeeklyScheduleSection(
                    daysSchedule = calendarSchedule,
                    activeHeroItem = activeHeroItem,
                    fatigueAdvisory = fatigueAdvisoryState,
                    onAcceptRestDay = {
                        com.example.utils.AudioSynth.playTickSound()
                        viewModel.acceptFatigueRestDay()
                    },
                    onOverrideTrain = {
                        com.example.utils.AudioSynth.playTickSound()
                        viewModel.overrideFatigueAndTrain()
                    },
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showHrPairingSheet) {
        BleHeartRatePairingBottomSheet(
            bleManager = bleManager,
            onDismiss = { showHrPairingSheet = false }
        )
    }

    if (showCreationHubBottomSheet) {
        HomeCreationHubDialog(
            onDismiss = { showCreationHubBottomSheet = false },
            onNewWorkout = {
                showCreationHubBottomSheet = false
                viewModel.activeScreen.value = AppScreen.WORKOUTS
                viewModel.workoutsSubTab.value = 3
                com.example.utils.AudioSynth.playTickSound()
            },
            onExpressWorkout = {
                showCreationHubBottomSheet = false
                showExpressBottomSheet = true
                com.example.utils.AudioSynth.playTickSound()
            },
            onImportWorkout = {
                showCreationHubBottomSheet = false
                viewModel.activeScreen.value = AppScreen.WORKOUTS
                viewModel.workoutsSubTab.value = 2
                com.example.utils.AudioSynth.playTickSound()
            }
        )
    }

    if (showHomeGymSelectorBottomSheet) {
        HomeGymSelectorDialog(
            viewModel = viewModel,
            onDismiss = { showHomeGymSelectorBottomSheet = false }
        )
    }

    if (showExpressBottomSheet) {
        ExpressWorkoutDialog(
            viewModel = viewModel,
            onDismiss = { showExpressBottomSheet = false }
        )
    }

    if (showWhyThisWorkoutBottomSheet) {
        WhyThisWorkoutDialog(
            viewModel = viewModel,
            workoutsList = workoutsList,
            currentWorkoutName = currentWorkoutName,
            onDismiss = { showWhyThisWorkoutBottomSheet = false }
        )
    }

    if (showSwapWorkoutBottomSheet) {
        SwapWorkoutDialog(
            viewModel = viewModel,
            workoutsList = workoutsList,
            historyList = historyList,
            profile = profile,
            homeRecommendationVersion = homeRecommendationVersion,
            onDismiss = { showSwapWorkoutBottomSheet = false }
        )
    }

    if (peekingCarouselItem != null) {
        val currentPeek = peekingCarouselItem!!
        HeroWorkoutPreviewBottomSheet(
            item = currentPeek,
            onDismiss = { peekingCarouselItem = null },
            onStartWorkout = {
                peekingCarouselItem = null
                if (currentPeek.isRunning || currentPeek.workout.id.contains("RUNNING")) {
                    viewModel.setAppMode(com.example.data.model.AppMode.RUNNING)
                } else {
                    viewModel.startWorkoutSession(currentPeek.workout)
                }
            }
        )
    }

    if (showDiscardAndStartDialog) {
        DiscardActiveWorkoutDialog(
            onConfirmDiscard = {
                viewModel.cancelActiveWorkoutDirect()
                showDiscardAndStartDialog = false
                com.example.utils.AudioSynth.playTickSound()
            },
            onDismiss = { showDiscardAndStartDialog = false }
        )
    }

    selectedGymSessionForShareModal?.let { session ->
        GymSessionDetailDialog(
            session = session,
            athleteName = profile.nome.ifBlank { "Atleta" },
            athleteWeightKg = profile.peso,
            gymName = profile.localTreino,
            userProfile = profile,
            allGymSessions = gymWorkoutSessions,
            recentRunningSessions = runningSessions,
            onApplyLoadAdjustments = { adjustments ->
                viewModel.applyAiLoadAdjustmentsToNextWorkout(session.workoutName, adjustments)
            },
            onDismiss = { selectedGymSessionForShareModal = null }
        )
    }
}

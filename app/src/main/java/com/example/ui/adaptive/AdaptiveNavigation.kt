package com.example.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppMode
import com.example.ui.theme.Primary
import com.example.ui.theme.SurfaceDim
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.SecondaryElement
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel

@Composable
fun AdaptiveNavigation(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val windowSizeInfo = LocalWindowSizeInfo.current
    val activeScreen by viewModel.activeScreen.collectAsState()
    val appMode by viewModel.appMode.collectAsState()
    val isRunningHudActive by viewModel.isRunningHudActive.collectAsState()

    if (appMode == AppMode.NUTRITION) {
        Box(modifier = modifier.fillMaxSize()) {
            content(PaddingValues(0.dp))
        }
        return
    }

    val showRunningProgramsCatalog by viewModel.showRunningProgramsCatalog.collectAsState()

    val navItems = if (appMode == AppMode.BODYBUILDING) {
        listOf(
            Triple(AppScreen.HOME, Icons.Default.Home, "Início"),
            Triple(AppScreen.WORKOUTS, Icons.Default.FitnessCenter, "Treinos"),
            Triple(AppScreen.DIARIO, Icons.Default.History, "Histórico"),
            Triple(AppScreen.LIBRARY, Icons.Default.Book, "Biblioteca"),
            Triple(AppScreen.PROFILE, Icons.Default.Person, "Perfil")
        )
    } else {
        listOf(
            Triple(AppScreen.HOME, Icons.Default.DirectionsRun, "Início"),
            Triple(AppScreen.RUNNING_HISTORY, Icons.Default.History, "Histórico"),
            Triple(AppScreen.SHARE_CARD, Icons.Default.Share, "Social"),
            Triple(AppScreen.GYM, Icons.Default.List, "Planos"),
            Triple(AppScreen.PROFILE, Icons.Default.Person, "Perfil")
        )
    }

    val workoutFlowState by viewModel.workoutFlowState.collectAsState()
    val isPreSessionActive by viewModel.isPreSessionActive.collectAsState()
    val activeWorkout by viewModel.activeWorkout.collectAsState()
    val workoutDurationSec by viewModel.workoutDurationSeconds.collectAsState()
    val isRestTimerActive by viewModel.isRestTimerActive.collectAsState()
    val restTimeRemaining by viewModel.restTimeRemaining.collectAsState()
    val restTimeTotal by viewModel.restTimeTotal.collectAsState()
    val hasActiveGymSession = (workoutFlowState == com.example.ui.viewmodel.WorkoutFlowState.Running || isPreSessionActive) && activeWorkout != null

    val navHighlightColor = if (appMode == AppMode.RUNNING) com.example.ui.theme.RunColors.brand else Primary

    when (windowSizeInfo.widthSizeClass) {
        WindowSize.COMPACT -> {
            // COMPACT: Bottom navigation, single-column, standard header top
            Scaffold(
                modifier = modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                bottomBar = {
                    if (activeScreen != AppScreen.PLAYER && activeScreen != AppScreen.SHARE_CARD && !isRunningHudActive) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (hasActiveGymSession && activeWorkout != null) {
                                ActiveWorkoutFloatingBar(
                                    workoutName = activeWorkout?.name ?: "Treino em Andamento",
                                    durationSeconds = workoutDurationSec,
                                    isRestTimerActive = isRestTimerActive,
                                    restRemainingSeconds = restTimeRemaining,
                                    restTotalSeconds = restTimeTotal,
                                    onResumeClick = {
                                        com.example.utils.AudioSynth.playTickSound()
                                        if (viewModel.isCurrentGymSessionStarted()) {
                                            viewModel.resumeActiveWorkoutFromList()
                                        }
                                        viewModel.activeScreen.value = AppScreen.PLAYER
                                    }
                                )
                            }
                            NavigationBar(
                                containerColor = SurfaceDim,
                                tonalElevation = 8.dp,
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                navItems.forEach { (screen, icon, label) ->
                                    val isSelected = if (appMode == AppMode.RUNNING && screen == AppScreen.GYM) {
                                        activeScreen == AppScreen.GYM || showRunningProgramsCatalog
                                    } else if (appMode == AppMode.RUNNING && screen == AppScreen.HOME) {
                                        activeScreen == AppScreen.HOME && !showRunningProgramsCatalog
                                    } else {
                                        activeScreen == screen || (screen == AppScreen.WORKOUTS && (activeScreen == AppScreen.PLAYER || activeScreen == AppScreen.CONCLUIDO)) || (screen == AppScreen.PROFILE && activeScreen == AppScreen.APP_SETTINGS)
                                    }
                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = {
                                            viewModel.showRunningProgramsCatalog.value = false
                                            if (screen == AppScreen.DIARIO) {
                                                viewModel.historyTab.value = 1
                                            } else if (screen == AppScreen.RUNNING_HISTORY) {
                                                viewModel.historyTab.value = 0
                                            }
                                            viewModel.activeScreen.value = screen
                                            com.example.utils.AudioSynth.playTickSound()
                                        },
                                        icon = { Icon(imageVector = icon, contentDescription = label) },
                                        label = {
                                            Text(
                                                text = label,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.Black,
                                            selectedTextColor = navHighlightColor,
                                            indicatorColor = navHighlightColor,
                                            unselectedIconColor = OnSurfaceDim,
                                            unselectedTextColor = OnSurfaceDim
                                        )
                                    )
                                }
                            }
                        }
                    }
                },
                content = { innerPadding ->
                    content(innerPadding)
                }
            )
        }
        WindowSize.MEDIUM -> {
            // MEDIUM: Navigation Rail on left, content in column next to it
            Row(modifier = modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = SurfaceDim,
                    header = {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "MAX",
                            color = Primary,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    navItems.forEach { (screen, icon, label) ->
                        val isSelected = if (appMode == AppMode.RUNNING && screen == AppScreen.GYM) {
                            activeScreen == AppScreen.GYM || showRunningProgramsCatalog
                        } else if (appMode == AppMode.RUNNING && screen == AppScreen.HOME) {
                            activeScreen == AppScreen.HOME && !showRunningProgramsCatalog
                        } else {
                            activeScreen == screen || (screen == AppScreen.WORKOUTS && (activeScreen == AppScreen.PLAYER || activeScreen == AppScreen.CONCLUIDO)) || (screen == AppScreen.PROFILE && activeScreen == AppScreen.APP_SETTINGS)
                        }
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = {
                                viewModel.showRunningProgramsCatalog.value = false
                                if (screen == AppScreen.DIARIO) {
                                    viewModel.historyTab.value = 1
                                } else if (screen == AppScreen.RUNNING_HISTORY) {
                                    viewModel.historyTab.value = 0
                                }
                                viewModel.activeScreen.value = screen
                                com.example.utils.AudioSynth.playTickSound()
                            },
                            icon = { Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(26.dp)) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Black,
                                selectedTextColor = navHighlightColor,
                                indicatorColor = navHighlightColor,
                                unselectedIconColor = OnSurfaceDim,
                                unselectedTextColor = OnSurfaceDim
                            ),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f)) {
                        content(PaddingValues(0.dp))
                    }
                    if (hasActiveGymSession && activeWorkout != null && activeScreen != AppScreen.PLAYER) {
                        ActiveWorkoutFloatingBar(
                            workoutName = activeWorkout?.name ?: "Treino em Andamento",
                            durationSeconds = workoutDurationSec,
                            isRestTimerActive = isRestTimerActive,
                            restRemainingSeconds = restTimeRemaining,
                            restTotalSeconds = restTimeTotal,
                            onResumeClick = {
                                com.example.utils.AudioSynth.playTickSound()
                                if (viewModel.isCurrentGymSessionStarted()) {
                                    viewModel.resumeActiveWorkoutFromList()
                                }
                                viewModel.activeScreen.value = AppScreen.PLAYER
                            }
                        )
                    }
                }
            }
        }
        WindowSize.EXPANDED -> {
            // EXPANDED: Permanent Navigation Drawer on left
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        drawerContainerColor = SurfaceDim,
                        drawerTonalElevation = 4.dp,
                        modifier = Modifier.width(260.dp).fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MAX PERFORMANCE",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                            )
                        }
                        Spacer(modifier = Modifier.height(32.dp))

                        navItems.forEach { (screen, icon, label) ->
                            val isSelected = if (appMode == AppMode.RUNNING && screen == AppScreen.GYM) {
                                activeScreen == AppScreen.GYM || showRunningProgramsCatalog
                            } else if (appMode == AppMode.RUNNING && screen == AppScreen.HOME) {
                                activeScreen == AppScreen.HOME && !showRunningProgramsCatalog
                            } else {
                                activeScreen == screen || (screen == AppScreen.WORKOUTS && (activeScreen == AppScreen.PLAYER || activeScreen == AppScreen.CONCLUIDO)) || (screen == AppScreen.PROFILE && activeScreen == AppScreen.APP_SETTINGS)
                            }
                            NavigationDrawerItem(
                                icon = { Icon(imageVector = icon, contentDescription = label) },
                                label = { Text(text = label, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
                                selected = isSelected,
                                onClick = {
                                    viewModel.showRunningProgramsCatalog.value = false
                                    if (screen == AppScreen.DIARIO) {
                                        viewModel.historyTab.value = 1
                                    } else if (screen == AppScreen.RUNNING_HISTORY) {
                                        viewModel.historyTab.value = 0
                                    }
                                    viewModel.activeScreen.value = screen
                                    com.example.utils.AudioSynth.playTickSound()
                                },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = navHighlightColor,
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = Color.Black,
                                    unselectedIconColor = OnSurfaceDim,
                                    unselectedTextColor = OnSurfaceDim,
                                    unselectedContainerColor = Color.Transparent
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Custom Layout selector inside Expanded drawer for user preference selection
                        LayoutSelectorFooter()
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        content(PaddingValues(0.dp))
                    }
                    if (hasActiveGymSession && activeWorkout != null && activeScreen != AppScreen.PLAYER) {
                        ActiveWorkoutFloatingBar(
                            workoutName = activeWorkout?.name ?: "Treino em Andamento",
                            durationSeconds = workoutDurationSec,
                            isRestTimerActive = isRestTimerActive,
                            restRemainingSeconds = restTimeRemaining,
                            restTotalSeconds = restTimeTotal,
                            onResumeClick = {
                                com.example.utils.AudioSynth.playTickSound()
                                if (viewModel.isCurrentGymSessionStarted()) {
                                    viewModel.resumeActiveWorkoutFromList()
                                }
                                viewModel.activeScreen.value = AppScreen.PLAYER
                            }
                        )
                    }
                }
            }
        }
    }
}

data class FloatingBarRestUiState(
    val isVisible: Boolean,
    val formattedCountdown: String,
    val badgeLabel: String,
    val progress: Float
)

fun resolveFloatingBarRestUiState(
    isRestTimerActive: Boolean,
    restRemainingSeconds: Int,
    restTotalSeconds: Int
): FloatingBarRestUiState {
    val safeRemaining = restRemainingSeconds.coerceAtLeast(0)
    val isVisible = isRestTimerActive || safeRemaining > 0
    val safeTotal = restTotalSeconds.coerceAtLeast(safeRemaining).coerceAtLeast(1)
    val mins = safeRemaining / 60
    val secs = safeRemaining % 60
    val formatted = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    val progress = if (isVisible) {
        (safeRemaining.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    return FloatingBarRestUiState(
        isVisible = isVisible,
        formattedCountdown = formatted,
        badgeLabel = "Descanso $formatted",
        progress = progress
    )
}

@Composable
fun ActiveWorkoutFloatingBar(
    workoutName: String,
    durationSeconds: Long,
    onResumeClick: () -> Unit,
    isRestTimerActive: Boolean = false,
    restRemainingSeconds: Int = 0,
    restTotalSeconds: Int = 60
) {
    val mins = durationSeconds / 60
    val secs = durationSeconds % 60
    val timeFormatted = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)

    var liveRestRemaining by remember(restRemainingSeconds, isRestTimerActive) {
        val physical = com.example.services.WorkoutServiceState.computeRemainingRestSeconds()
        mutableIntStateOf(
            if (com.example.services.WorkoutServiceState.isRestTimerActive.value &&
                com.example.services.WorkoutServiceState.restEndElapsedRealtime > 0L
            ) physical else restRemainingSeconds
        )
    }

    LaunchedEffect(isRestTimerActive, restRemainingSeconds) {
        while (com.example.services.WorkoutServiceState.isRestTimerActive.value &&
            com.example.services.WorkoutServiceState.restEndElapsedRealtime > 0L
        ) {
            liveRestRemaining = com.example.services.WorkoutServiceState.computeRemainingRestSeconds()
            kotlinx.coroutines.delay(250L)
        }
    }

    val effectiveRestRemaining = if (com.example.services.WorkoutServiceState.isRestTimerActive.value &&
        com.example.services.WorkoutServiceState.restEndElapsedRealtime > 0L
    ) {
        liveRestRemaining
    } else {
        restRemainingSeconds
    }

    val restUiState = resolveFloatingBarRestUiState(
        isRestTimerActive = isRestTimerActive,
        restRemainingSeconds = effectiveRestRemaining,
        restTotalSeconds = restTotalSeconds
    )
    val isRestEndingSoon = restUiState.isVisible && effectiveRestRemaining in 1..5
    val restAccentColor = if (isRestEndingSoon) Color(0xFFFF1744) else Color(0xFF00E5FF)

    Surface(
        onClick = onResumeClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("active_workout_floating_bar"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF151922),
        border = androidx.compose.foundation.BorderStroke(
            1.2.dp,
            if (restUiState.isVisible) restAccentColor.copy(alpha = 0.85f) else Primary.copy(alpha = 0.65f)
        ),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (restUiState.isVisible) {
                LinearProgressIndicator(
                    progress = { restUiState.progress },
                    color = restAccentColor,
                    trackColor = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .testTag("floating_bar_rest_progress")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (restUiState.isVisible) restAccentColor else Color(0xFF00E676))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "TREINO EM ANDAMENTO",
                                color = Primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "• $timeFormatted",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = workoutName,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (restUiState.isVisible) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(restAccentColor.copy(alpha = 0.16f))
                                        .border(
                                            width = 1.dp,
                                            color = restAccentColor.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("floating_bar_rest_badge")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = "Cronômetro de descanso",
                                        tint = restAccentColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = restUiState.badgeLabel,
                                        color = restAccentColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onResumeClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("floating_bar_resume_button")
                ) {
                    Text(
                        text = "RETOMAR",
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
fun LayoutSelectorFooter() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val windowSizeInfo = LocalWindowSizeInfo.current
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SecondaryElement)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Preferência de Layout:",
            color = OnSurfaceDim,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { expanded = true },
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDim),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (windowSizeInfo.layoutMode) {
                            LayoutModeOverride.AUTOMATIC -> "Automático"
                            LayoutModeOverride.FORCE_COMPACT -> "Forçar Celular"
                            LayoutModeOverride.FORCE_MEDIUM -> "Forçar Tablet"
                            LayoutModeOverride.FORCE_EXPANDED -> "Forçar PC"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text("▼", color = Primary, fontSize = 10.sp)
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(SurfaceDim).border(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                LayoutModeOverride.values().forEach { mode ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = when (mode) {
                                    LayoutModeOverride.AUTOMATIC -> "Automático (Recomendado)"
                                    LayoutModeOverride.FORCE_COMPACT -> "Celular (Compacto)"
                                    LayoutModeOverride.FORCE_MEDIUM -> "Tablet (Médio)"
                                    LayoutModeOverride.FORCE_EXPANDED -> "Desktop (Expandido)"
                                },
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        onClick = {
                            WindowSizeManager.saveLayoutOverride(context, mode)
                            expanded = false
                            // Trigger restart or configuration change reaction by restarting activity
                            (context as? android.app.Activity)?.recreate()
                        }
                    )
                }
            }
        }
    }
}

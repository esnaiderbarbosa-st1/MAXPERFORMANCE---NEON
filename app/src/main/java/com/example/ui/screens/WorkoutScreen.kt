package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.constants.TemplatesAndExercises
import com.example.data.model.Exercise
import com.example.ui.theme.*
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel

@Composable
fun WorkoutScreen(viewModel: MainViewModel) {
    val gymFontScale by viewModel.gymFontScale.collectAsState()
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides androidx.compose.ui.unit.Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * gymFontScale).coerceIn(0.75f, 1.65f)
        )
    ) {
        WorkoutScreenContent(viewModel = viewModel)
    }
}

@Composable
private fun WorkoutScreenContent(viewModel: MainViewModel) {
    val workoutsList by viewModel.workouts.collectAsState()
    val subTabSelected by viewModel.workoutsSubTab.collectAsState()

    var showCreator by remember { mutableStateOf(false) }
    var showExerciseLib by remember { mutableStateOf(false) }

    if (showCreator) {
        WorkoutCreatorScreen(
            viewModel = viewModel,
            onDismiss = {
                showCreator = false
                viewModel.activeScreen.value = AppScreen.WORKOUTS
            }
        )
        return
    }

    if (showExerciseLib) {
        Scaffold(
            containerColor = Color.Transparent
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = { showExerciseLib = false },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                    }
                    Text(
                        text = "Biblioteca de Exercícios",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                Box(modifier = Modifier.weight(1f)) {
                    LibraryScreen(viewModel = viewModel)
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val context = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Área de Treino e Cardio",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            viewModel.historyTab.value = 1
                            viewModel.activeScreen.value = AppScreen.DIARIO
                            com.example.utils.AudioSynth.playTickSound()
                        },
                    color = Color(0xFF0EA5E9).copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, Color(0xFF0EA5E9)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = Color(0xFF0EA5E9),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Histórico",
                            color = Color(0xFF0EA5E9),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            val subTabTitles = listOf("Meus Treinos", "Programas", "Cardio")
            val activeSubTab = when (subTabSelected) {
                1 -> 2 // Cardio
                2 -> 1 // Programas
                4 -> 1 // Programas
                else -> 0 // Meus Treinos
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceDim)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                subTabTitles.forEachIndexed { idx, title ->
                    val isSelected = activeSubTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Primary else Color.Transparent)
                            .clickable {
                                viewModel.workoutsSubTab.value = when (idx) {
                                    1 -> 2 // Programas
                                    2 -> 1 // Cardio
                                    else -> 0 // Meus Treinos
                                }
                                com.example.utils.AudioSynth.playTickSound()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (activeSubTab) {
                0 -> {
                    val customWorkouts = workoutsList.filter { it.templateId == null }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        item {
                            Text("Seus Treinos Personalizados", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }

                        item {
                            val mobWorkout = remember { viewModel.getMobilityRecoveryWorkout() }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.startWorkoutSession(mobWorkout)
                                        com.example.utils.AudioSynth.playTickSound()
                                    },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF141F18)),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF10B981).copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccessibilityNew,
                                            contentDescription = null,
                                            tint = Color(0xFF34D399),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Mobilidade & Recuperação Ativa • 15 min",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "SNC, Tendões e Articulações • Livre a qualquer momento",
                                            color = OnSurfaceDim,
                                            fontSize = 11.5.sp,
                                            lineHeight = 15.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            viewModel.startWorkoutSession(mobWorkout)
                                            com.example.utils.AudioSynth.playTickSound()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.Black),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text(
                                            text = "Iniciar",
                                            color = Color.Black,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        if (customWorkouts.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .clickable {
                                            showCreator = true
                                            com.example.utils.AudioSynth.playTickSound()
                                        }
                                        .testTag("btn_create_custom_workout_card"),
                                    colors = CardDefaults.cardColors(containerColor = Surface),
                                    border = BorderStroke(1.dp, Primary.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp, horizontal = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddCircle,
                                            contentDescription = "Novo Treino Personalizado",
                                            tint = Primary,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = "NENHUM TREINO PERSONALIZADO",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Toque aqui para montar sua própria ficha, ou escolha um plano completo na aba PROGRAMAS.",
                                            color = OnSurfaceDim,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Surface(
                                            color = Primary.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, Primary.copy(alpha = 0.6f)),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = null,
                                                    tint = Primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Criar Novo Treino Personalizado",
                                                    color = Primary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(customWorkouts) { workout ->
                                val workoutExs = remember(workout.exercisesJson) {
                                    try {
                                        com.example.utils.JsonUtils.parseWorkoutExercises(workout.exercisesJson)
                                    } catch (e: Exception) {
                                        emptyList()
                                    }
                                }
                                val historyList by viewModel.history.collectAsState()
                                val lastEntry = remember(historyList, workout) {
                                    historyList.filter {
                                        it.workoutId == workout.id || it.workoutName.equals(workout.name, ignoreCase = true)
                                    }.maxByOrNull { it.date }
                                }
                                val lastExecText = remember(lastEntry) {
                                    if (lastEntry != null) {
                                        val diffDays = java.util.concurrent.TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - lastEntry.date)
                                        when {
                                            diffDays == 0L -> "Hoje"
                                            diffDays == 1L -> "Ontem"
                                            diffDays < 30L -> "Há $diffDays dias"
                                            else -> "Há ${diffDays / 30}m"
                                        }
                                    } else {
                                        "Nunca executado"
                                    }
                                }
                                val estimatedDuration = (workoutExs.size * 11).coerceAtLeast(25)
                                val totalSets = workoutExs.sumOf { it.sets.size }
                                val objectiveText = if (workout.description.isNotBlank()) workout.description else "Hipertrofia & Força"

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Surface),
                                    border = BorderStroke(1.dp, Primary.copy(alpha = 0.2f)),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .background(Primary.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                                        .border(0.5.dp, Primary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = getWorkoutCategory(workout.name),
                                                        color = Primary,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Black,
                                                        letterSpacing = 0.5.sp
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = "$totalSets SÉRIES TOTAL",
                                                        color = OnSurfaceDim,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { viewModel.deleteSavedWorkout(workout.id) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, "Excluir Treino", tint = Error.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Text(
                                            text = workout.name,
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Flag,
                                                contentDescription = null,
                                                tint = Primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Objetivo: $objectiveText",
                                                color = OnSurfaceDim,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Default.Schedule, null, tint = Primary, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "$estimatedDuration min",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Text("•", color = OnSurfaceDim)

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Default.FitnessCenter, null, tint = Primary, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "${workoutExs.size} exercícios",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Text("•", color = OnSurfaceDim)

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Default.History, null, tint = OnSurfaceDim, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = lastExecText,
                                                    color = if (lastEntry != null) Primary else OnSurfaceDim,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        Button(
                                            onClick = { viewModel.startWorkoutSession(workout) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().height(46.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("INICIAR ESTE TREINO", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }

                            item {
                                OutlinedButton(
                                    onClick = {
                                        showCreator = true
                                        com.example.utils.AudioSynth.playTickSound()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Primary.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Primary.copy(alpha = 0.1f),
                                        contentColor = Primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_create_custom_workout_card")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Criar Novo Treino Personalizado",
                                        color = Primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Box(modifier = Modifier.weight(1f)) {
                        WorkoutProtocolsListScreen(viewModel = viewModel)
                    }
                }
                2 -> {
                    Box(modifier = Modifier.weight(1f)) {
                        CardioScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutCreatorScreen(viewModel: MainViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    val allExercises = TemplatesAndExercises.ALL_EXERCISES

    val selectedExs = remember { mutableStateListOf<Exercise>() }
    var searchPrompt by remember { mutableStateOf("") }
    var warningMessage by remember { mutableStateOf<String?>(null) }
    var selectedCreatorMuscle by remember { mutableStateOf<String?>(null) }

    val muscleGroupImages = mapOf(
        "Peito" to "https://images.unsplash.com/photo-1571019614242-c5c5dee9f50b?q=80&w=200&auto=format&fit=crop",
        "Costas" to "https://images.unsplash.com/photo-1598971639058-fab3c3109a00?q=80&w=200&auto=format&fit=crop",
        "Pernas" to "https://images.unsplash.com/photo-1574680096145-d05b474e2155?q=80&w=200&auto=format&fit=crop",
        "Ombros" to "https://images.unsplash.com/photo-1541534741688-6078c6bfb5c5?q=80&w=200&auto=format&fit=crop",
        "Bíceps" to "https://images.unsplash.com/photo-1581009146145-b5ef050c2e1e?q=80&w=200&auto=format&fit=crop",
        "Tríceps" to "https://images.unsplash.com/photo-1534438327276-14e5300c3a48?q=80&w=200&auto=format&fit=crop",
        "Trapézio" to "https://images.unsplash.com/photo-1517838277536-f5f99be501cd?q=80&w=200&auto=format&fit=crop",
        "Abdominais" to "https://images.unsplash.com/photo-1571019613454-1cb2f99b2d8b?q=80&w=200&auto=format&fit=crop"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Criar Novo Treino", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nome do Treino (ex: Super Ombros)") },
                        modifier = Modifier.fillMaxWidth().testTag("creator_workout_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedLabelColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )

                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Descrição rápida (objetivo do treino)") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedLabelColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                }
            }
        }

        item {
            Text("Exercícios Escolhidos (${selectedExs.size})", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (selectedExs.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Warning,
                        modifier = Modifier.size(14.dp)
                    )
                    Text("Escolha pelo menos 3 exercícios abaixo para validar seu treino.", color = Warning, fontSize = 11.sp)
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedExs.forEach { ex ->
                        SuggestionChip(
                            onClick = { selectedExs.remove(ex) },
                            label = { Text(ex.name) },
                            icon = { Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp)) },
                            colors = SuggestionChipDefaults.suggestionChipColors(labelColor = Color.White)
                        )
                    }
                }
            }
        }

        item {
            Text("Adicionar Exercícios", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = searchPrompt,
                onValueChange = {
                    searchPrompt = it
                    if (it.isNotEmpty()) {
                        selectedCreatorMuscle = null
                    }
                },
                placeholder = {
                    if (selectedCreatorMuscle != null) {
                        Text("Buscar em $selectedCreatorMuscle...")
                    } else {
                        Text("Buscar no catálogo de 170+...")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, null, tint = OnSurfaceDim) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
            )
        }

        item {
            Text("Inclusão Rápida (Regra Engine 001):", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            val quickCategories = listOf("Abdômen", "Panturrilha", "Cardio", "Alongamento", "Mobilidade")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickCategories) { qCat ->
                    FilterChip(
                        selected = selectedCreatorMuscle == qCat,
                        onClick = { selectedCreatorMuscle = if (selectedCreatorMuscle == qCat) null else qCat },
                        label = { Text("+ $qCat", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary,
                            selectedLabelColor = Color.Black,
                            containerColor = Primary.copy(alpha = 0.1f),
                            labelColor = Primary
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (searchPrompt.isEmpty() && selectedCreatorMuscle == null) {
            item {
                Text("Navegar por Grupo Muscular:", color = OnSurfaceDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            val muscles = listOf("Peito", "Costas", "Pernas", "Ombros", "Bíceps", "Tríceps", "Trapézio", "Abdominais", "Panturrilha", "Cardio", "Alongamento", "Mobilidade")
            muscles.chunked(2).forEach { pair ->
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { muscle ->
                            val imgUrl = muscleGroupImages[muscle] ?: ""
                            val count = allExercises.filter { it.category.equals(muscle, ignoreCase = true) }.size
                            Card(
                                onClick = { selectedCreatorMuscle = muscle },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(110.dp),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                                )
                                            )
                                    )
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = muscle,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Text(
                                            text = "$count exercícios",
                                            color = Primary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size < 2) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            if (selectedCreatorMuscle != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { selectedCreatorMuscle = null; searchPrompt = "" },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Primary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$selectedCreatorMuscle",
                                color = Primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        TextButton(onClick = { selectedCreatorMuscle = null; searchPrompt = "" }) {
                            Text("Ver Todos Grupos", color = OnSurfaceDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            val filtered = allExercises.filter { ex ->
                if (selectedCreatorMuscle != null) {
                    ex.category.equals(selectedCreatorMuscle, ignoreCase = true) &&
                        (searchPrompt.isEmpty() || ex.name.contains(searchPrompt, ignoreCase = true))
                } else {
                    ex.name.contains(searchPrompt, ignoreCase = true) || ex.category.contains(searchPrompt, ignoreCase = true)
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Text("Nenhum exercício encontrado.", color = OnSurfaceDim, modifier = Modifier.padding(16.dp))
                }
            } else {
                items(filtered) { ex ->
                    val isAdded = selectedExs.any { it.id == ex.id }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (isAdded) SurfaceBright else Surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isAdded) {
                                    selectedExs.removeAll { it.id == ex.id }
                                } else {
                                    selectedExs.add(ex)
                                }
                                com.example.utils.AudioSynth.playTickSound()
                            },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.example.ui.components.ExerciseIllustrationThumbnail(
                                exerciseName = ex.name,
                                muscleGroup = ex.category,
                                cornerRadius = 12.dp,
                                equipment = ex.equipment ?: "",
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ex.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${ex.category} • ${ex.difficulty}", color = OnSurfaceDim, fontSize = 10.sp)
                            }
                            Icon(
                                imageVector = if (isAdded) Icons.Default.CheckCircle else Icons.Default.Add,
                                contentDescription = "Add toggle",
                                tint = if (isAdded) Primary else OnSurfaceDim
                            )
                        }
                    }
                }
            }
        }

        item {
            warningMessage?.let {
                Text(it, color = Error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    if (name.isEmpty()) {
                        warningMessage = "Por favor, digite um nome para o treino."
                    } else if (selectedExs.size < 3) {
                        warningMessage = "Validação falhou: Selecione no mínimo 3 exercícios!"
                    } else {
                        viewModel.createAndSaveCustomWorkout(name, desc, selectedExs.toList())
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_custom_workout_button")
            ) {
                Text("SALVAR E VALIDAR PLANILHA", color = Color.White, fontWeight = FontWeight.Black)
            }
        }
    }
}

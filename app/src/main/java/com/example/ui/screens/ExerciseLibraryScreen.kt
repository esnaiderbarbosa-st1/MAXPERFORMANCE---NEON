package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.constants.TemplatesAndExercises
import com.example.ui.adaptive.LocalWindowSizeInfo
import com.example.ui.adaptive.ResponsiveDialog
import com.example.ui.adaptive.ResponsiveGrid
import com.example.ui.adaptive.WindowSize
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel

@Composable
fun LibraryScreen(viewModel: MainViewModel) {
    val windowSizeInfo = LocalWindowSizeInfo.current
    val allExercises = TemplatesAndExercises.ALL_EXERCISES
    val favIds by viewModel.favoriteExercisesIds.collectAsState()

    val aiResponse by viewModel.aiCoachResponse.collectAsState()
    val isAiLoading by viewModel.isAiLoading.collectAsState()
    val queriesToday by viewModel.aiQueriesToday.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedMuscleGroup by remember { mutableStateOf<String?>(null) }
    var aiCoachPrompt by remember { mutableStateOf("") }
    var showAiCoachModal by remember { mutableStateOf(false) }
    var showCustomExerciseModal by remember { mutableStateOf(false) }
    var showProtocolsView by remember { mutableStateOf(false) }

    if (showProtocolsView) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { showProtocolsView = false },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                }
                Text("Voltar ao Catálogo de Exercícios", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Box(modifier = Modifier.weight(1f)) {
                WorkoutProtocolsListScreen(viewModel = viewModel)
            }
        }
        return
    }

    val libContext = LocalContext.current
    var customExName by remember { mutableStateOf("") }
    var customExCategory by remember { mutableStateOf("Peito") }
    var customExDesc by remember { mutableStateOf("") }
    var customExDiff by remember { mutableStateOf("Iniciante") }
    var customExEquipCat by remember { mutableStateOf(com.example.utils.WeightCalculator.ALL_EQUIPMENT_CATEGORIES.first()) }
    var customExStepKg by remember { mutableStateOf(2.0f) }

    ResponsiveDialog(
        visible = showAiCoachModal,
        onDismissRequest = { showAiCoachModal = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Coach IA - MAX PERFORMANCE", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { showAiCoachModal = false }) {
                    Icon(Icons.Default.Close, null, tint = Color.White)
                }
            }

            Text("Pergunte algo sobre treino ou peça sugestão de exercícios. Limite diário de 2 consultas.", color = OnSurfaceDim, fontSize = 11.sp)
            Text("Consultas feitas hoje: $queriesToday/2", color = if (queriesToday >= 2) Error else Success, fontSize = 11.sp, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = aiCoachPrompt,
                onValueChange = { aiCoachPrompt = it },
                placeholder = { Text("Ex: Monte um bi-set de braço com halteres...") },
                modifier = Modifier.fillMaxWidth().testTag("ai_coach_prompt_input"),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
            )

            Button(
                onClick = {
                    if (aiCoachPrompt.isNotBlank()) {
                        viewModel.queryAiCoach(aiCoachPrompt)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                enabled = !isAiLoading && aiCoachPrompt.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAiLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                } else {
                    Text("Consultar Coach IA", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            aiResponse?.let {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Primary.copy(alpha = 0.08f))
                            .border(1.dp, Primary.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(it, color = Color.White, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            viewModel.importAiWorkout(it)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EXPORTAR COMO MEU TREINO", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    ResponsiveDialog(
        visible = showCustomExerciseModal,
        onDismissRequest = { showCustomExerciseModal = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Adicionar Exercício", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { showCustomExerciseModal = false }) {
                    Icon(Icons.Default.Close, null, tint = Color.White)
                }
            }

            OutlinedTextField(
                value = customExName,
                onValueChange = { customExName = it },
                label = { Text("Nome do Exercício") },
                modifier = Modifier.fillMaxWidth().testTag("custom_exercise_name_input"),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
            )

            OutlinedTextField(
                value = customExDesc,
                onValueChange = { customExDesc = it },
                label = { Text("Descrição / Instruções") },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
            )

            Text("Grupo Muscular Principal", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val musclesList = listOf("Peito", "Costas", "Pernas", "Ombros", "Bíceps", "Tríceps", "Trapézio", "Abdominais")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(musclesList) { muscle ->
                    FilterChip(
                        selected = customExCategory == muscle,
                        onClick = { customExCategory = muscle },
                        label = { Text(muscle) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Primary, selectedLabelColor = Color.White)
                    )
                }
            }

            Text("Categoria do Equipamento (Estilo Gravl)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(com.example.utils.WeightCalculator.ALL_EQUIPMENT_CATEGORIES) { eqCat ->
                    FilterChip(
                        selected = customExEquipCat == eqCat,
                        onClick = {
                            customExEquipCat = eqCat
                            customExStepKg = com.example.utils.WeightCalculator.defaultStepForCategory(eqCat, 20f)
                        },
                        label = { Text(eqCat) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Primary, selectedLabelColor = Color.Black)
                    )
                }
            }

            Text("Incremento Mínimo da Máquina (Δ kg)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(com.example.utils.WeightCalculator.GRAVL_STEP_PRESETS) { stepPreset ->
                    FilterChip(
                        selected = kotlin.math.abs(customExStepKg - stepPreset) < 0.05f,
                        onClick = { customExStepKg = stepPreset },
                        label = { Text("+${com.example.utils.WeightCalculator.formatStepNumber(stepPreset)} kg") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Primary, selectedLabelColor = Color.Black)
                    )
                }
            }

            Text("Dificuldade", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val diffs = listOf("Iniciante", "Intermediário", "Avançado")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                diffs.forEach { d ->
                    FilterChip(
                        selected = customExDiff == d,
                        onClick = { customExDiff = d },
                        label = { Text(d) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Primary, selectedLabelColor = Color.White)
                    )
                }
            }

            Button(
                onClick = {
                    if (customExName.isNotBlank()) {
                        com.example.utils.WeightCalculator.saveExerciseEquipmentConfig(
                            context = libContext,
                            exerciseName = customExName,
                            category = customExEquipCat,
                            stepKg = customExStepKg,
                            isCustomStep = true
                        )
                        viewModel.addNewCustomExercise(customExName, customExCategory, customExDesc, customExDiff)
                        showCustomExerciseModal = false
                        customExName = ""
                        customExDesc = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cadastrar Exercício", color = Color.White, fontWeight = FontWeight.Black)
            }
        }
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Catálogo de Exercícios", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)

            Row {
                IconButton(onClick = { showCustomExerciseModal = true }) {
                    Icon(Icons.Default.Add, "Novo Exercício", tint = Color.White)
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    showProtocolsView = true
                    viewModel.workoutsSubTab.value = 2
                    com.example.utils.AudioSynth.playTickSound()
                },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Primary.copy(alpha = 0.15f)),
            border = BorderStroke(1.dp, Primary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FitnessCenter, null, tint = Primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Protocolos Estruturados (Full Body & PPL)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Acesse 5 fichas validadas de 3x a 5x por semana",
                        color = Color(0xFFB0B0B8),
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.ChevronRight, null, tint = Primary, modifier = Modifier.size(18.dp))
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                if (it.isNotEmpty()) {
                    selectedMuscleGroup = null
                }
            },
            placeholder = {
                if (selectedMuscleGroup != null) {
                    Text("Buscar em $selectedMuscleGroup...")
                } else {
                    Text("Buscar entre 170+ exercícios...")
                }
            },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = OnSurfaceDim) },
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
        )

        if (searchQuery.isEmpty() && selectedMuscleGroup == null) {
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Text(
                    text = "Navegar por Grupo Muscular:",
                    color = OnSurfaceDim,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                val muscles = listOf("Peito", "Costas", "Pernas", "Ombros", "Bíceps", "Tríceps", "Trapézio", "Abdominais")
                ResponsiveGrid(
                    compactCols = 2,
                    mediumCols = 3,
                    expandedCols = 4,
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(muscles.size) { index ->
                        val muscle = muscles[index]
                        val imgUrl = muscleGroupImages[muscle] ?: ""
                        val count = allExercises.filter { it.category.equals(muscle, ignoreCase = true) }.size
                        Card(
                            onClick = { selectedMuscleGroup = muscle },
                            modifier = Modifier
                                .fillMaxWidth()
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
                }
            }
        } else {
            val filteredList = allExercises.filter { ex ->
                val matchesSearch = searchQuery.isEmpty() ||
                    com.example.utils.FuzzySearchUtils.matches(searchQuery, ex.name) ||
                    com.example.utils.FuzzySearchUtils.matches(searchQuery, ex.category) ||
                    com.example.utils.FuzzySearchUtils.matches(searchQuery, ex.equipment ?: "")
                val matchesMuscle = selectedMuscleGroup == null || ex.category.equals(selectedMuscleGroup, ignoreCase = true)
                matchesSearch && matchesMuscle
            }

            if (windowSizeInfo.widthSizeClass == WindowSize.COMPACT) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    if (selectedMuscleGroup != null) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { selectedMuscleGroup = null; searchQuery = "" },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Primary)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$selectedMuscleGroup",
                                        color = Primary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                TextButton(onClick = { selectedMuscleGroup = null; searchQuery = "" }) {
                                    Text("Ver Todos Grupos", color = OnSurfaceDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (filteredList.isEmpty()) {
                        item {
                            Text("Nenhum exercício correspondente encontrado.", color = OnSurfaceDim, modifier = Modifier.padding(24.dp))
                        }
                    } else {
                        items(filteredList) { ex ->
                            val isFav = favIds.contains(ex.id)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Surface),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.components.ExerciseIllustrationThumbnail(
                                        exerciseName = ex.name,
                                        muscleGroup = ex.category,
                                        cornerRadius = 12.dp,
                                        equipment = ex.equipment ?: "",
                                        notes = ex.description,
                                        illustrationId = ex.illustrationId,
                                        showZoomBadge = true,
                                        enableDetailModalOnTap = true,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ex.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("${ex.category} • Dificuldade: ${ex.difficulty}", color = OnSurfaceDim, fontSize = 11.sp)
                                        if (ex.description.isNotEmpty()) {
                                            Text(ex.description, color = OnSurfaceVariant, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }

                                    IconButton(onClick = { viewModel.toggleExerciseFavorite(ex.id) }) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "Favorito toggle",
                                            tint = if (isFav) Primary else OnSurfaceDim
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (selectedMuscleGroup != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { selectedMuscleGroup = null; searchQuery = "" },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Primary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$selectedMuscleGroup",
                                    color = Primary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            TextButton(onClick = { selectedMuscleGroup = null; searchQuery = "" }) {
                                Text("Ver Todos Grupos", color = OnSurfaceDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (filteredList.isEmpty()) {
                        Text("Nenhum exercício correspondente encontrado.", color = OnSurfaceDim, modifier = Modifier.padding(24.dp))
                    } else {
                        ResponsiveGrid(
                            compactCols = 2,
                            mediumCols = 2,
                            expandedCols = 3,
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(filteredList.size) { idx ->
                                val ex = filteredList[idx]
                                val isFav = favIds.contains(ex.id)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Surface),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.example.ui.components.ExerciseIllustrationThumbnail(
                                            exerciseName = ex.name,
                                            muscleGroup = ex.category,
                                            cornerRadius = 12.dp,
                                            equipment = ex.equipment ?: "",
                                            notes = ex.description,
                                            illustrationId = ex.illustrationId,
                                            showZoomBadge = true,
                                            enableDetailModalOnTap = true,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ex.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text("${ex.category} • Dificuldade: ${ex.difficulty}", color = OnSurfaceDim, fontSize = 11.sp)
                                            if (ex.description.isNotEmpty()) {
                                                Text(ex.description, color = OnSurfaceVariant, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }

                                        IconButton(onClick = { viewModel.toggleExerciseFavorite(ex.id) }) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Favorito toggle",
                                                tint = if (isFav) Primary else OnSurfaceDim
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

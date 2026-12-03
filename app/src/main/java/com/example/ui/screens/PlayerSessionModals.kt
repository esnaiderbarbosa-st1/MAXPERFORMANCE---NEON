package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.data.model.Exercise
import com.example.data.model.GymProfile
import com.example.data.model.WorkoutExercise
import com.example.ui.components.ExerciseThumbnail
import com.example.ui.theme.Error
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Success
import com.example.ui.theme.Surface
import com.example.ui.theme.SurfaceDim
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.AudioSynth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerAddExerciseDialog(
    viewModel: MainViewModel,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showInlineCreateForm by remember { mutableStateOf(false) }
    var inlineName by remember { mutableStateOf("") }
    var inlineCategory by remember { mutableStateOf("Peito") }

    Dialog(
        onDismissRequest = {
            onDismiss()
            showInlineCreateForm = false
            inlineName = ""
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.75f))
                .clickable {
                    onDismiss()
                    showInlineCreateForm = false
                    inlineName = ""
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp)
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (showInlineCreateForm) "Cadastrar Novo Aparelho" else "Adicionar exercício",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (showInlineCreateForm) "Cadastre um aparelho personalizado para adicionar ao treino" else "Selecione um exercício da biblioteca para incluir no treino",
                                color = OnSurfaceDim,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                        IconButton(onClick = {
                            onDismiss()
                            showInlineCreateForm = false
                            inlineName = ""
                        }) {
                            Icon(Icons.Default.Close, "Fechar", tint = Color.White)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)

                    if (!showInlineCreateForm) {
                        Button(
                            onClick = {
                                showInlineCreateForm = true
                                AudioSynth.playTickSound()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary.copy(alpha = 0.15f)),
                            border = BorderStroke(1.dp, Primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().testTag("show_inline_create_form_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Cadastrar Novo Aparelho",
                                tint = Primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CADASTRAR NOVO APARELHO", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Buscar por nome ou grupo...", color = OnSurfaceDim, fontSize = 14.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("add_exercise_search_field")
                        )

                        val customExList = viewModel.customExercises.collectAsState().value
                        val allCombined = remember(customExList) {
                            val defaultList = com.example.constants.TemplatesAndExercises.ALL_EXERCISES
                            val customList = customExList.map { entity ->
                                Exercise(
                                    id = entity.id,
                                    name = entity.name,
                                    category = entity.category,
                                    description = entity.description,
                                    isCustom = true
                                )
                            }
                            defaultList + customList
                        }

                        val filteredList = remember(allCombined, searchQuery) {
                            if (searchQuery.isBlank()) {
                                allCombined
                            } else {
                                allCombined.filter {
                                    it.name.contains(searchQuery, ignoreCase = true) ||
                                        it.category.contains(searchQuery, ignoreCase = true)
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredList) { exercise ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = SurfaceDim),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.addExerciseToActiveWorkout(exercise)
                                            onDismiss()
                                            onSearchQueryChange("")
                                            AudioSynth.playTickSound()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = exercise.name,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = exercise.category,
                                                    color = Primary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (exercise.isCustom) {
                                                    Text("•", color = OnSurfaceDim)
                                                    Text(
                                                        text = "Personalizado",
                                                        color = Color(0xFF29B6F6),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Selecionar",
                                            tint = Primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text("FECHAR", color = Primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = inlineName,
                                onValueChange = { inlineName = it },
                                placeholder = { Text("Nome do Aparelho / Exercício (ex: Rosca Unilateral)", color = OnSurfaceDim, fontSize = 14.sp) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("inline_name_field")
                            )

                            Text("Categoria / Grupo Muscular", color = OnSurfaceDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val categories = listOf(
                                    listOf("Peito", "Costas", "Pernas", "Ombros"),
                                    listOf("Bíceps", "Tríceps", "Trapézio", "Abdominais")
                                )
                                categories.forEach { rowList ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowList.forEach { cat ->
                                            val isSelected = inlineCategory == cat
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .background(
                                                        color = if (isSelected) Primary else Color.White.copy(alpha = 0.05f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (isSelected) Primary else Color.White.copy(alpha = 0.12f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable {
                                                        inlineCategory = cat
                                                        AudioSynth.playTickSound()
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = cat,
                                                    color = if (isSelected) Color.Black else Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = {
                                    showInlineCreateForm = false
                                    inlineName = ""
                                }) {
                                    Text("VOLTAR", color = Color.White.copy(alpha = 0.6f))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (inlineName.isNotBlank()) {
                                            val newId = "custom_${java.util.UUID.randomUUID()}"
                                            viewModel.addNewCustomExercise(
                                                name = inlineName,
                                                category = inlineCategory,
                                                description = "Aparelho cadastrado de forma rápida durante o treino.",
                                                difficulty = "Médio"
                                            )
                                            val newEx = Exercise(
                                                id = newId,
                                                name = inlineName,
                                                category = inlineCategory,
                                                description = "Aparelho cadastrado de forma rápida durante o treino.",
                                                isCustom = true
                                            )
                                            viewModel.addExerciseToActiveWorkout(newEx)

                                            onDismiss()
                                            showInlineCreateForm = false
                                            inlineName = ""
                                            onSearchQueryChange("")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                    enabled = inlineName.isNotBlank()
                                ) {
                                    Text("SALVAR & ADICIONAR", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerAdjustmentsBottomSheetDialog(
    viewModel: MainViewModel,
    activeExs: List<WorkoutExercise>,
    currentIndex: Int,
    onOpenDefaultRestPicker: () -> Unit,
    onOpenAddExerciseDialog: () -> Unit,
    onOpenRestPickerForIndex: (Int) -> Unit,
    onOpenReplaceExerciseForIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.95f)
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    var draggingIndex by remember { mutableStateOf<Int?>(null) }
                    var dragOffsetY by remember { mutableStateOf(0f) }
                    val density = LocalDensity.current.density
                    val bottomSheetListState = rememberLazyListState()
                    val haptic = LocalHapticFeedback.current
                    val coroutineScope = rememberCoroutineScope()

                    val localSheetExercises = remember { mutableStateListOf<WorkoutExercise>() }
                    LaunchedEffect(activeExs, draggingIndex) {
                        if (draggingIndex == null) {
                            localSheetExercises.clear()
                            localSheetExercises.addAll(activeExs)
                        }
                    }
                    fun sheetExerciseStableKey(ex: WorkoutExercise): String =
                        "bs_ex_${ex.id.ifBlank { ex.sets.firstOrNull()?.id ?: ex.exerciseId }}_${ex.name}"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Ajustes da Sessão",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "Ajustes opcionais do treino preparado",
                                color = OnSurfaceDim,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = Color.White
                            )
                        }
                    }

                    LazyColumn(
                        state = bottomSheetListState,
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        val hitItem = bottomSheetListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                            offset.y.toInt() in item.offset..(item.offset + item.size)
                                        }
                                        val hitIdx = if (hitItem != null) {
                                            localSheetExercises.indexOfFirst { sheetExerciseStableKey(it) == hitItem.key }
                                        } else -1

                                        if (hitIdx != -1) {
                                            draggingIndex = hitIdx
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            try {
                                                AudioSynth.playTickSound()
                                            } catch (e: Exception) {}
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        val currentIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        dragOffsetY += dragAmount.y

                                        val currentEx = localSheetExercises.getOrNull(currentIdx) ?: return@detectDragGesturesAfterLongPress
                                        val currentKey = sheetExerciseStableKey(currentEx)
                                        val visibleItems = bottomSheetListState.layoutInfo.visibleItemsInfo
                                        val currentItemInfo = visibleItems.find { it.key == currentKey } ?: return@detectDragGesturesAfterLongPress
                                        val draggedCenterY = currentItemInfo.offset + (currentItemInfo.size / 2f) + dragOffsetY

                                        if (dragOffsetY > 0f && currentIdx < localSheetExercises.lastIndex) {
                                            val nextEx = localSheetExercises[currentIdx + 1]
                                            val nextItemInfo = visibleItems.find { it.key == sheetExerciseStableKey(nextEx) }
                                            if (nextItemInfo != null) {
                                                val nextCenterY = nextItemInfo.offset + (nextItemInfo.size / 2f)
                                                if (draggedCenterY > nextCenterY) {
                                                    val moved = localSheetExercises.removeAt(currentIdx)
                                                    localSheetExercises.add(currentIdx + 1, moved)
                                                    val stepDistance = (nextItemInfo.offset + nextItemInfo.size) - (currentItemInfo.offset + currentItemInfo.size)
                                                    dragOffsetY -= stepDistance
                                                    draggingIndex = currentIdx + 1
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        } else if (dragOffsetY < 0f && currentIdx > 0) {
                                            val prevEx = localSheetExercises[currentIdx - 1]
                                            val prevItemInfo = visibleItems.find { it.key == sheetExerciseStableKey(prevEx) }
                                            if (prevItemInfo != null) {
                                                val prevCenterY = prevItemInfo.offset + (prevItemInfo.size / 2f)
                                                if (draggedCenterY < prevCenterY) {
                                                    val moved = localSheetExercises.removeAt(currentIdx)
                                                    localSheetExercises.add(currentIdx - 1, moved)
                                                    val stepDistance = currentItemInfo.offset - prevItemInfo.offset
                                                    dragOffsetY += stepDistance
                                                    draggingIndex = currentIdx - 1
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }

                                        val layoutInfo = bottomSheetListState.layoutInfo
                                        val itemTop = currentItemInfo.offset + dragOffsetY
                                        val itemBottom = itemTop + currentItemInfo.size
                                        val edgeMargin = 48f * density
                                        if (itemTop < layoutInfo.viewportStartOffset + edgeMargin && bottomSheetListState.canScrollBackward) {
                                            coroutineScope.launch { bottomSheetListState.scrollBy(-12f * density) }
                                        } else if (itemBottom > layoutInfo.viewportEndOffset - edgeMargin && bottomSheetListState.canScrollForward) {
                                            coroutineScope.launch { bottomSheetListState.scrollBy(12f * density) }
                                        }
                                    },
                                    onDragEnd = {
                                        if (draggingIndex != null) {
                                            viewModel.commitReorderedSessionExercises(localSheetExercises.toList())
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        }
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    }
                                )
                            },
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. PROGRESSION METHOD
                        item {
                            Text(
                                text = "Método de Progressão",
                                color = Primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val trainingMethod by viewModel.selectedTrainingMethod.collectAsState()
                            var methodDropdownExpanded by remember { mutableStateOf(false) }

                            ExposedDropdownMenuBox(
                                expanded = methodDropdownExpanded,
                                onExpandedChange = { methodDropdownExpanded = !methodDropdownExpanded },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    readOnly = true,
                                    value = trainingMethod.displayName,
                                    onValueChange = {},
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodDropdownExpanded) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Primary,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                        focusedLabelColor = Primary,
                                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                        .testTag("method_dropdown_field")
                                )

                                ExposedDropdownMenu(
                                    expanded = methodDropdownExpanded,
                                    onDismissRequest = { methodDropdownExpanded = false },
                                    modifier = Modifier.background(Surface)
                                ) {
                                    com.example.data.model.TrainingMethod.ALL.forEach { method ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = method.displayName,
                                                    color = if (trainingMethod.id == method.id) Primary else Color.White,
                                                    fontWeight = if (trainingMethod.id == method.id) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                viewModel.selectedTrainingMethod.value = method
                                                methodDropdownExpanded = false
                                                AudioSynth.playTickSound()
                                            },
                                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                        )
                                    }
                                }
                            }
                        }

                        // 2. DEFAULT REST PICKER
                        item {
                            Text(
                                text = "Configuração de Descanso",
                                color = Primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val defaultRestSeconds by viewModel.sessionDefaultRestSeconds.collectAsState()
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("default_rest_card")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Descanso padrão", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text("Aplicado a novos exercícios", color = OnSurfaceDim, fontSize = 10.sp)
                                    }
                                    Text(
                                        text = "${defaultRestSeconds}s",
                                        color = Primary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = onOpenDefaultRestPicker,
                                        modifier = Modifier.testTag("default_rest_change_button")
                                    ) {
                                        Text("ALTERAR", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // 3. OPTIMIZE SEQUENCE
                        item {
                            Text(
                                text = "Inteligência de Fadiga",
                                color = Primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { viewModel.optimizeActiveWorkoutSequence() },
                                colors = ButtonDefaults.buttonColors(containerColor = Primary.copy(alpha = 0.1f)),
                                border = BorderStroke(1.dp, Primary.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("optimize_sequence_button")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = "Evitar Fadiga",
                                        tint = Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "OTIMIZAR SEQUÊNCIA (EVITAR FADIGA)",
                                        color = Primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }
                        }

                        // 4. ADD EXERCISE
                        item {
                            Text(
                                text = "Estrutura do Treino",
                                color = Primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = onOpenAddExerciseDialog,
                                colors = ButtonDefaults.buttonColors(containerColor = Primary.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, Primary.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("add_exercise_button")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Adicionar Exercício",
                                        tint = Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Adicionar exercício",
                                        color = Primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // 5. EXERCISE REORDER AND REPLACE LIST
                        item {
                            Text(
                                text = "Exercícios da Sessão (Pressione e arraste para reordenar)",
                                color = Primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        itemsIndexed(
                            items = localSheetExercises,
                            key = { _, ex -> sheetExerciseStableKey(ex) }
                        ) { idx, ex ->
                            val isCurrentDragging = draggingIndex == idx
                            val translationY = if (isCurrentDragging) dragOffsetY else 0f

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isCurrentDragging) Modifier.animateItem() else Modifier)
                                    .zIndex(if (isCurrentDragging) 100f else 1f)
                                    .graphicsLayer {
                                        this.translationY = translationY
                                        this.scaleX = if (isCurrentDragging) 1.03f else 1f
                                        this.scaleY = if (isCurrentDragging) 1.03f else 1f
                                        this.shadowElevation = if (isCurrentDragging) 16f else 0f
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isCurrentDragging) Primary.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.02f)
                                ),
                                border = BorderStroke(1.dp, if (isCurrentDragging) Primary else Color.White.copy(alpha = 0.04f)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DragHandle,
                                            contentDescription = "Arrastar para reordenar",
                                            tint = if (isCurrentDragging) Primary else Color.White.copy(alpha = 0.4f),
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(20.dp)
                                        )

                                        ExerciseThumbnail(
                                            category = ex.category,
                                            name = ex.name,
                                            size = 42.dp,
                                            modifier = Modifier.padding(end = 10.dp),
                                            illustrationId = ex.illustrationId,
                                            equipment = ex.equipment,
                                            notes = ex.notes
                                        )

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                val dynamicFontSize = if (ex.name.length > 28) 11.5.sp else if (ex.name.length > 20) 12.sp else 13.sp
                                                val dynamicLineHeight = if (ex.name.length > 20) 15.sp else 16.sp
                                                Text(
                                                    text = ex.name.uppercase(),
                                                    color = Color.White,
                                                    fontSize = dynamicFontSize,
                                                    lineHeight = dynamicLineHeight,
                                                    fontWeight = FontWeight.Black,
                                                    maxLines = 2,
                                                    softWrap = true,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )

                                                val isCurrent = idx == currentIndex
                                                val isCompleted = ex.sets.isNotEmpty() && ex.sets.all { it.completed }
                                                if (isCurrent) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(Primary)
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    ) {
                                                        Text("ATUAL", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                                    }
                                                } else if (isCompleted) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(Success.copy(alpha = 0.2f))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    ) {
                                                        Text("✓ FIM", color = Success, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            val firstSet = ex.sets.firstOrNull()
                                            val repsText = if (firstSet != null) "${firstSet.reps} reps" else "10 reps"
                                            val weightText = if (firstSet != null) (if (firstSet.weight % 1f == 0f) "${firstSet.weight.toInt()} kg" else "${firstSet.weight} kg") else "0 kg"
                                            val metaStr = "${ex.sets.size} séries • $repsText • $weightText"
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = metaStr,
                                                    color = OnSurfaceDim,
                                                    fontSize = 11.sp
                                                )
                                                Text("•", color = OnSurfaceDim.copy(alpha = 0.4f))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.clickable {
                                                        onOpenRestPickerForIndex(idx)
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Timer,
                                                        contentDescription = "Tempo de descanso",
                                                        tint = Primary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    Text("${ex.restTimeSeconds}s", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }

                                    TextButton(
                                        onClick = { onOpenReplaceExerciseForIndex(idx) },
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = "Substituir",
                                                tint = Primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text("SUBSTITUIR", color = Primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("CONCLUIR AJUSTES", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerExerciseOverflowMenuDialog(
    overflowEx: WorkoutExercise,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onMoveToEnd: () -> Unit,
    onShowVideo: () -> Unit,
    onShowHistory: () -> Unit,
    onShowNotes: () -> Unit,
    onRemove: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = overflowEx.name.uppercase(),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${overflowEx.category} • ${overflowEx.sets.size} séries",
                                color = OnSurfaceDim,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = Color.White
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onReplace() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, tint = Primary, modifier = Modifier.size(20.dp))
                        Text("Substituir exercício", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onMoveToEnd() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.VerticalAlignBottom, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Mover para o final", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onShowVideo() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Vídeo e instruções", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onShowHistory() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.History, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Histórico do exercício", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onShowNotes() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Notas", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onRemove() }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = Error, modifier = Modifier.size(20.dp))
                        Text("Remover do treino", color = Error, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerNearbyGymDialog(
    nearbyGym: GymProfile,
    onConfirm: () -> Unit,
    onSwitchGym: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Detectamos uma Academia!",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = "Parece que você está na ${nearbyGym.name}. Deseja ativar este perfil de treino?",
                color = Color.LightGray,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("SIM", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onSwitchGym) {
                Text("TROCAR", color = Primary)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerGymSelectorDialog(
    gymProfiles: List<GymProfile>,
    activeGymProfile: GymProfile?,
    onSelectGym: (GymProfile?) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 24.dp)
                    .imePadding()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Selecionar Perfil de Academia",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = OnSurfaceDim
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectGym(null) },
                                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FitnessCenter,
                                        contentDescription = "Padrão",
                                        tint = OnSurfaceDim,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Treino Padrão (Sem Perfil)",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Usar todos os aparelhos normalmente",
                                            color = OnSurfaceDim,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        items(gymProfiles) { profile ->
                            val isSelected = activeGymProfile?.id == profile.id
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectGym(profile) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) Primary.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.03f)
                                ),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) Primary else Color.White.copy(alpha = 0.05f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = "Academia",
                                            tint = if (isSelected) Primary else OnSurfaceDim,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column {
                                            Text(
                                                text = profile.name,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${profile.availableExercisesIds.size} aparelhos disponíveis",
                                                color = OnSurfaceDim,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selecionado",
                                            tint = Primary,
                                            modifier = Modifier.size(20.dp)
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

@Composable
internal fun PlayerGymSavePromptDialog(
    activeGym: GymProfile?,
    onConfirmSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Treino concluído!",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = if (activeGym != null) {
                    "Deseja salvar os aparelhos utilizados hoje no perfil da academia '${activeGym.name}'?"
                } else {
                    "Deseja salvar os aparelhos utilizados hoje em um perfil de academia?"
                },
                color = OnSurfaceDim,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmSave,
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                modifier = Modifier.testTag("save_gym_profile_yes")
            ) {
                Text(
                    text = if (activeGym != null) "Salvar Aparelhos" else "Sim, Salvar Perfil",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("save_gym_profile_no")
            ) {
                Text("Não", color = Color.White)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerLocationPermissionRationaleDialog(
    onGrant: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Permissão de Localização",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = "O MaxPerformance precisa da sua localização aproximada para sugerir o nome do bairro e detectar a academia automaticamente.",
                color = OnSurfaceDim,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("Conceder", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = Color.White)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerGymRegistrationDialog(
    viewModel: MainViewModel,
    combinedExercises: List<Exercise>,
    newGymName: String,
    onNewGymNameChange: (String) -> Unit,
    newGymLatStr: String,
    onNewGymLatStrChange: (String) -> Unit,
    newGymLngStr: String,
    onNewGymLngStrChange: (String) -> Unit,
    selectedWorkoutGymExercises: Set<String>,
    onSelectedWorkoutGymExercisesChange: (Set<String>) -> Unit,
    detectLocationAuto: Boolean,
    onDetectLocationAutoChange: (Boolean) -> Unit,
    onRequestLocationPermission: (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isSavingFromWorkout by remember { mutableStateOf(false) }
    var addGymWarning by remember { mutableStateOf<String?>(null) }

    val triggerLocationDetectionFromWorkout = {
        viewModel.getCurrentLocation(context) { lat, lng ->
            if (lat != null && lng != null) {
                onNewGymLatStrChange(lat.toString())
                onNewGymLngStrChange(lng.toString())
                viewModel.getNeighborhoodFromLocation(context, lat, lng) { neighborhood ->
                    if (!neighborhood.isNullOrBlank()) {
                        val currentName = newGymName.trim()
                        val baseName = if (currentName.isEmpty()) "Academia" else currentName
                        if (!baseName.contains(neighborhood)) {
                            onNewGymNameChange("$baseName - $neighborhood")
                        }
                    }
                }
            }
        }
    }

    val toggleDetectionFromWorkout = {
        val hasLocationPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!detectLocationAuto) {
            if (hasLocationPermission) {
                onDetectLocationAutoChange(true)
                triggerLocationDetectionFromWorkout()
            } else {
                onRequestLocationPermission(
                    {
                        onDetectLocationAutoChange(true)
                        triggerLocationDetectionFromWorkout()
                    },
                    {
                        onDetectLocationAutoChange(false)
                    }
                )
            }
        } else {
            onDetectLocationAutoChange(false)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Cadastrar Academia",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = newGymName,
                    onValueChange = onNewGymNameChange,
                    label = { Text("Nome da Academia (ex: SmartFit)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("gym_name_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toggleDetectionFromWorkout() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = detectLocationAuto,
                        onCheckedChange = { toggleDetectionFromWorkout() },
                        colors = CheckboxDefaults.colors(checkedColor = Primary, uncheckedColor = OnSurfaceDim)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "GPS",
                            tint = if (detectLocationAuto) Primary else OnSurfaceDim,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Detectar localização automaticamente",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }

                if (addGymWarning != null) {
                    Text(addGymWarning!!, color = Error, fontSize = 11.sp)
                }

                Text(
                    text = "Aparelhos / Exercícios Utilizados:",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Info",
                            tint = Primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Nenhum aparelho cadastrado. O app aprenderá com os treinos que você fizer aqui, ou você pode marcar manualmente abaixo.",
                            color = OnSurfaceDim,
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(combinedExercises) { exercise ->
                            val isChecked = selectedWorkoutGymExercises.contains(exercise.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectedWorkoutGymExercisesChange(
                                            if (isChecked) {
                                                selectedWorkoutGymExercises - exercise.id
                                            } else {
                                                selectedWorkoutGymExercises + exercise.id
                                            }
                                        )
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        onSelectedWorkoutGymExercisesChange(
                                            if (checked) {
                                                selectedWorkoutGymExercises + exercise.id
                                            } else {
                                                selectedWorkoutGymExercises - exercise.id
                                            }
                                        )
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Primary, uncheckedColor = OnSurfaceDim)
                                )
                                Column {
                                    Text(exercise.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(exercise.category, color = OnSurfaceDim, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newGymName.isBlank()) {
                        addGymWarning = "O nome da academia é obrigatório."
                        return@Button
                    }

                    val lat = if (detectLocationAuto) newGymLatStr.toDoubleOrNull() else null
                    val lng = if (detectLocationAuto) newGymLngStr.toDoubleOrNull() else null

                    viewModel.saveGymProfileFromSession(
                        name = newGymName,
                        lat = lat,
                        lng = lng,
                        usedExercisesIds = selectedWorkoutGymExercises.toList()
                    )
                    onDismiss()
                },
                enabled = !isSavingFromWorkout && newGymName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                modifier = Modifier.testTag("save_gym_profile_submit")
            ) {
                Text(
                    text = if (isSavingFromWorkout) "SALVANDO..." else "CADASTRAR",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCELAR", color = Color.White)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun BoxScope.PlayerRpePromptOverlay(
    activeRpePrompt: com.example.ui.viewmodel.RpePrompt?,
    onRecordRpe: (exerciseIndex: Int, setIndex: Int, rpeValue: String) -> Unit
) {
    AnimatedVisibility(
        visible = activeRpePrompt != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize().zIndex(99f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* Block touches to underlying UI */ }
        )
    }

    AnimatedVisibility(
        visible = activeRpePrompt != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).zIndex(100f)
    ) {
        activeRpePrompt?.let { rpePrompt ->
            val formattedWeight = if (rpePrompt.weight % 1 == 0f) "${rpePrompt.weight.toInt()}" else "${rpePrompt.weight}"
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F0F12)),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp, start = 20.dp, end = 20.dp, top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.2f), shape = RoundedCornerShape(2.dp))
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PERCEPÇÃO DE ESFORÇO (RPE)",
                            color = Color(0xFF00E5FF),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            softWrap = false
                        )

                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Info",
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = rpePrompt.exerciseName,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Como você sentiu a série ${rpePrompt.setIndex + 1} (${rpePrompt.reps} reps x ${formattedWeight}kg)? Isso calibra sua próxima progressão:",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    data class RpeOptionSpec(
                        val value: String,
                        val title: String,
                        val explanation: String,
                        val accentColor: Color
                    )

                    val rpeOptions = listOf(
                        RpeOptionSpec(
                            value = "Fácil",
                            title = "Fácil",
                            explanation = "Sobraram +4 reps • Aumenta carga e repetições",
                            accentColor = Color(0xFF00E676)
                        ),
                        RpeOptionSpec(
                            value = "Moderado",
                            title = "Moderado",
                            explanation = "Sobraram 2 a 3 reps • Aumenta +2 a 3 repetições ou +carga leve",
                            accentColor = Color(0xFF00E5FF)
                        ),
                        RpeOptionSpec(
                            value = "Difícil",
                            title = "Difícil (Ideal)",
                            explanation = "Sobrou 1 rep • Mantém carga calibrada",
                            accentColor = Color(0xFF00B0FF)
                        ),
                        RpeOptionSpec(
                            value = "Máximo",
                            title = "Máximo / Falha",
                            explanation = "0 reps na reserva • Mantém ou reduz carga por fadiga",
                            accentColor = Color(0xFFFF5252)
                        )
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rpeOptions.forEach { option ->
                            Surface(
                                color = Color(0xFF151922),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, option.accentColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onRecordRpe(
                                            rpePrompt.exerciseIndex,
                                            rpePrompt.setIndex,
                                            option.value
                                        )
                                        AudioSynth.playTickSound()
                                    }
                                    .testTag("rpe_option_${option.value.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = option.title,
                                            color = option.accentColor,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = option.explanation,
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = option.title,
                                        tint = option.accentColor,
                                        modifier = Modifier.size(16.dp)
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

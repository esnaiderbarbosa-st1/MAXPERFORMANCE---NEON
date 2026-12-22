package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutSet
import com.example.ui.theme.Error
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Surface
import com.example.utils.AudioSynth
import com.example.utils.WeightCalculator
import java.util.Locale

@Composable
internal fun PlayerRestPickerDialog(
    restPickerKey: Any,
    exerciseName: String,
    initialSeconds: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tempSeconds by remember(restPickerKey) { mutableStateOf(initialSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Definir Tempo de Descanso",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            AudioSynth.playTickSound()
                        },
                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Voltar", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            onDismiss()
                            AudioSynth.playTickSound()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Voltar ao Exercício",
                            tint = Color.LightGray,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
            ) {
                Text(
                    text = "Selecione ou insira o tempo de descanso para o exercício '$exerciseName':",
                    color = Color.LightGray,
                    fontSize = 14.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60, 90, 120, 150, 180).forEach { sec ->
                        Box(
                            modifier = Modifier
                                .background(
                                    if (tempSeconds == sec.toString()) Primary else Color.White.copy(alpha = 0.05f),
                                    RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (tempSeconds == sec.toString()) Primary else Color.White.copy(alpha = 0.1f),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    tempSeconds = sec.toString()
                                    AudioSynth.playTickSound()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${sec}s",
                                color = if (tempSeconds == sec.toString()) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = tempSeconds,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) {
                            tempSeconds = input
                        }
                    },
                    label = { Text("Segundos personalizados", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = tempSeconds.toIntOrNull() ?: 60
                    onSave(parsed.coerceIn(5, 600))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("Salvar", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E1E24)
    )
}

@Composable
internal fun PlayerDefaultRestPickerDialog(
    initialSeconds: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tempDefaultSeconds by remember { mutableStateOf(initialSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Descanso Padrão da Sessão",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = Color.LightGray,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
            ) {
                Text(
                    text = "Selecione ou insira o tempo de descanso padrão aplicado a novos exercícios:",
                    color = Color.LightGray,
                    fontSize = 14.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60, 90, 120).forEach { sec ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (tempDefaultSeconds == sec.toString()) Primary else Color.White.copy(alpha = 0.05f),
                                    RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (tempDefaultSeconds == sec.toString()) Primary else Color.White.copy(alpha = 0.1f),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    tempDefaultSeconds = sec.toString()
                                    AudioSynth.playTickSound()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${sec}s",
                                color = if (tempDefaultSeconds == sec.toString()) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = tempDefaultSeconds,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) {
                            tempDefaultSeconds = input
                        }
                    },
                    label = { Text("Segundos personalizados", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("default_rest_picker_field")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = tempDefaultSeconds.toIntOrNull() ?: 60
                    onSave(parsed.coerceIn(5, 600))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("Salvar", color = Color.Black, fontWeight = FontWeight.Bold)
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
internal fun PlayerGymConfigPromptDialog(
    exerciseName: String,
    load: Float,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Confirmar Carga da Máquina",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "A carga correta desta máquina para o exercício \"$exerciseName\" é ${load} kg?",
                color = Color.LightGray,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("gym_config_confirm_button")
            ) {
                Text("SIM", color = Color(0xFF00FFCC), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("gym_config_dismiss_button")
            ) {
                Text("NÃO", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E1E1E),
        textContentColor = Color.LightGray
    )
}

@Composable
internal fun PlayerInlineSetEditDialog(
    editingKey: Any,
    ex: WorkoutExercise,
    set: WorkoutSet,
    targetField: String,
    initialWeightStr: String,
    initialRepsStr: String,
    onSaveWeight: (Float) -> Unit,
    onSaveReps: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(editingKey) {
        focusRequester.requestFocus()
    }

    val context = LocalContext.current
    val isAbdominal = ex.category.lowercase() == "abdominais" || ex.category.lowercase() == "abdominal"
    val isPlateLoadedMachine = !isAbdominal && WeightCalculator.isPlateLoadedArticulatedMachine(ex.name, ex.equipment)
    val tareKg = remember(ex.name) {
        if (isPlateLoadedMachine) WeightCalculator.getSavedTareWeightKg(context, ex.name) else 0f
    }
    var isTotalPlateMode by remember(editingKey, ex.name) {
        mutableStateOf(
            if (isPlateLoadedMachine) WeightCalculator.isPlateLoadedTotalMode(context, ex.name) else true
        )
    }

    val initialStr = remember(editingKey, targetField, isPlateLoadedMachine) {
        if (targetField == "weight") {
            if (isPlateLoadedMachine && !isTotalPlateMode) {
                val perSide = ((set.weight - tareKg).coerceAtLeast(0f)) / 2f
                if (perSide % 1f == 0f) perSide.toInt().toString() else String.format(Locale.US, "%.1f", perSide)
            } else {
                initialWeightStr
            }
        } else {
            initialRepsStr
        }
    }
    var textFieldValue by remember(editingKey, targetField) {
        mutableStateOf(
            TextFieldValue(
                text = initialStr,
                selection = TextRange(0, initialStr.length)
            )
        )
    }

    val inferredEq = WeightCalculator.inferEquipment(ex.name, ex.equipment)
    val weightLabelText = when {
        isAbdominal -> "Tempo (Segundos)"
        isPlateLoadedMachine && !isTotalPlateMode -> "Anilhas por lado (kg)"
        isPlateLoadedMachine && isTotalPlateMode -> "Carga total na máquina (kg)"
        inferredEq.equals("Halteres", ignoreCase = true) -> "Peso por halter (kg)"
        inferredEq.equals("Barra", ignoreCase = true) -> "Peso total com barra (kg)"
        else -> "Peso (kg)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (targetField == "weight") (if (isAbdominal) "Editar Tempo (Segundos)" else "Editar Carga") else "Editar Repetições",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (targetField == "weight" && isPlateLoadedMachine) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(false to "Por lado (x2)", true to "Total").forEach { (modeTotal, label) ->
                            val selected = isTotalPlateMode == modeTotal
                            androidx.compose.material3.Surface(
                                onClick = {
                                    if (isTotalPlateMode != modeTotal) {
                                        val currentInput = textFieldValue.text.replace(',', '.').toFloatOrNull() ?: 0f
                                        val currentTotal = if (isTotalPlateMode) currentInput else (tareKg + currentInput * 2f)
                                        isTotalPlateMode = modeTotal
                                        WeightCalculator.setPlateLoadedTotalMode(context, ex.name, modeTotal)
                                        val converted = if (modeTotal) {
                                            currentTotal
                                        } else {
                                            ((currentTotal - tareKg).coerceAtLeast(0f)) / 2f
                                        }
                                        val formatted = if (converted % 1f == 0f) {
                                            converted.toInt().toString()
                                        } else {
                                            String.format(Locale.US, "%.1f", converted)
                                        }
                                        textFieldValue = TextFieldValue(
                                            text = formatted,
                                            selection = TextRange(0, formatted.length)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Primary else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (selected) Primary else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.Black else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { newValue -> textFieldValue = newValue },
                    label = { Text(if (targetField == "weight") weightLabelText else "Repetições") },
                    placeholder = {
                        Text(
                            text = if (targetField == "weight") (if (isAbdominal) "${set.weight.toInt()}" else "${set.weight}") else "${set.reps}",
                            color = Color.White.copy(alpha = 0.4f)
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedLabelColor = Primary,
                        unfocusedLabelColor = Color.White,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )
                if (targetField == "weight" && isPlateLoadedMachine) {
                    val parsedVal = textFieldValue.text.replace(',', '.').toFloatOrNull() ?: 0f
                    val previewTotal = if (isTotalPlateMode) parsedVal else (tareKg + parsedVal * 2f).coerceAtLeast(0f)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Total registrado: ${WeightCalculator.formatStepNumber(previewTotal)} kg (Base inicial: ${WeightCalculator.formatStepNumber(tareKg)} kg)",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (targetField == "weight") {
                        var w = textFieldValue.text.replace(',', '.').toFloatOrNull() ?: set.weight
                        if (isPlateLoadedMachine && !isTotalPlateMode) {
                            w = (tareKg + w * 2f).coerceAtLeast(0f)
                        } else if (inferredEq.equals("Halteres", ignoreCase = true) || ex.equipment.contains("halter", ignoreCase = true)) {
                            w = WeightCalculator.roundToAvailableWeight(w, "Halteres")
                        }
                        onSaveWeight(w)
                    } else {
                        val r = textFieldValue.text.toIntOrNull() ?: set.reps
                        onSaveReps(r)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Bold)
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
internal fun PlayerWeightsCalibrationDialog(
    currentEx: WorkoutExercise,
    onSaveCalibration: (selectedCategory: String, weightToApply: Float?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ptBr = remember { Locale.forLanguageTag("pt-BR") }
    val topW = currentEx.sets.maxOfOrNull { it.weight } ?: 20f
    var selectedCategory by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.getSavedEquipmentCategory(
                context,
                currentEx.name,
                currentEx.equipment
            )
        )
    }
    var useLbsMode by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.isLbsMode(context, currentEx.name)
        )
    }
    var selectedStepLbs by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.getSavedStepLbs(context, currentEx.name)
        )
    }
    var customStepLbsInput by remember(currentEx.name) {
        mutableStateOf(WeightCalculator.formatStepNumber(selectedStepLbs))
    }
    var startingPinLbsInput by remember(currentEx.name) {
        val initLbs = if (useLbsMode && topW > 0f) {
            kotlin.math.round(topW / WeightCalculator.LBS_TO_KG).toInt().toString()
        } else ""
        mutableStateOf(initLbs)
    }
    var selectedStepKg by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.getSavedWeightStep(
                context,
                currentEx.name,
                currentEx.equipment,
                topW
            )
        )
    }
    var customStepInput by remember(currentEx.name) {
        mutableStateOf(WeightCalculator.formatStepNumber(selectedStepKg))
    }
    var selectedTareKg by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.getSavedTareWeightKg(context, currentEx.name)
        )
    }
    var customTareInput by remember(currentEx.name) {
        mutableStateOf(
            if (selectedTareKg > 0f) WeightCalculator.formatStepNumber(selectedTareKg) else ""
        )
    }
    var tareOnlyMode by remember(currentEx.name) {
        mutableStateOf(
            WeightCalculator.isTareOnlyMode(context, currentEx.name)
        )
    }

    val supportsTare = selectedCategory.contains("Articulad", ignoreCase = true) ||
        selectedCategory.contains("Anilha", ignoreCase = true) ||
        selectedCategory.contains("Barra", ignoreCase = true) ||
        selectedCategory.contains("Smith", ignoreCase = true) ||
        selectedCategory.contains("Leg Press", ignoreCase = true)
    val isBodyweightCat = selectedCategory.contains("Peso Corporal", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentEx.name,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Calibração do aparelho: categoria, unidade nativa (KG ou Libras) e tara da máquina.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                IconButton(
                    onClick = {
                        onDismiss()
                        AudioSynth.playTickSound()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = Color.LightGray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
            ) {
                // 1. CATEGORIAS REAIS DE EQUIPAMENTO (6 OPÇÕES)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "1. CATEGORIA DO APARELHO",
                        color = Primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                    WeightCalculator.ALL_EQUIPMENT_CATEGORIES.forEach { catOption ->
                        val isSel = selectedCategory.equals(catOption, ignoreCase = true)
                        Surface(
                            onClick = {
                                selectedCategory = catOption
                                if (catOption.contains("Peso Corporal", ignoreCase = true)) {
                                    useLbsMode = false
                                    tareOnlyMode = false
                                }
                                val defStep = WeightCalculator.defaultStepForCategory(catOption, topW)
                                selectedStepKg = defStep
                                customStepInput = WeightCalculator.formatStepNumber(defStep)
                                AudioSynth.playTickSound()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) Primary.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(
                                1.dp,
                                if (isSel) Primary else Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = catOption,
                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Black else FontWeight.Medium
                                )
                                if (isSel) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selecionado",
                                        tint = Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isBodyweightCat) {
                    // 2. UNIDADE NATIVA DA MÁQUINA (KG vs LIBRAS - LBS)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "2. UNIDADE NATIVA DO APARELHO (KG vs LIBRAS)",
                            color = Primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    useLbsMode = false
                                    AudioSynth.playTickSound()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (!useLbsMode) Primary else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (!useLbsMode) Primary else Color.White.copy(alpha = 0.15f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Quilos (KG)",
                                    color = if (!useLbsMode) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                            Surface(
                                onClick = {
                                    useLbsMode = true
                                    AudioSynth.playTickSound()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (useLbsMode) Primary else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (useLbsMode) Primary else Color.White.copy(alpha = 0.15f)),
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Text(
                                    text = "Placas em Libras (LBS)",
                                    color = if (useLbsMode) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                        }

                        if (useLbsMode) {
                            Text(
                                text = "Salto das placas em Libras (1 lb = 0,4536 kg). Na execução você verá o valor convertido em KG ao lado da placa em LBS:",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WeightCalculator.LBS_STEP_PRESETS.forEach { lbsPreset ->
                                    val isPresetSelected = kotlin.math.abs(selectedStepLbs - lbsPreset) < 0.1f
                                    val kgEquiv = String.format(ptBr, "%.1f", lbsPreset * WeightCalculator.LBS_TO_KG)
                                    Surface(
                                        onClick = {
                                            selectedStepLbs = lbsPreset
                                            customStepLbsInput = WeightCalculator.formatStepNumber(lbsPreset)
                                            AudioSynth.playTickSound()
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isPresetSelected) Primary else Color.White.copy(alpha = 0.06f),
                                        border = BorderStroke(1.dp, if (isPresetSelected) Primary else Color.White.copy(alpha = 0.15f))
                                    ) {
                                        Text(
                                            text = "+${lbsPreset.toInt()} lbs ($kgEquiv kg)",
                                            color = if (isPresetSelected) Color.Black else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customStepLbsInput,
                                    onValueChange = { raw ->
                                        customStepLbsInput = raw
                                        val parsed = raw.replace(',', '.').trim().toFloatOrNull()
                                        if (parsed != null && parsed > 0f) {
                                            selectedStepLbs = parsed
                                        }
                                    },
                                    label = { Text("Salto (lbs)", fontSize = 11.sp) },
                                    placeholder = { Text("Ex: 15", color = Color.White.copy(alpha = 0.3f)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Primary,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                        focusedLabelColor = Primary,
                                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = startingPinLbsInput,
                                    onValueChange = { raw -> startingPinLbsInput = raw },
                                    label = { Text("Placa atual (lbs)", fontSize = 11.sp) },
                                    placeholder = { Text("Ex: 100", color = Color.White.copy(alpha = 0.3f)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Primary,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                        focusedLabelColor = Primary,
                                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Text(
                                text = "Toque em um atalho ou digite o salto exato desta máquina na sua academia (ex: 2,5 kg, 5 kg, 10 kg):",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WeightCalculator.GRAVL_STEP_PRESETS.forEach { preset ->
                                    val isPresetSelected = kotlin.math.abs(selectedStepKg - preset) < 0.05f
                                    val label = "+${WeightCalculator.formatStepNumber(preset)} kg"
                                    Surface(
                                        onClick = {
                                            selectedStepKg = preset
                                            customStepInput = WeightCalculator.formatStepNumber(preset)
                                            AudioSynth.playTickSound()
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isPresetSelected) Primary else Color.White.copy(alpha = 0.06f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPresetSelected) Primary else Color.White.copy(alpha = 0.15f)
                                        )
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isPresetSelected) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = customStepInput,
                                onValueChange = { raw ->
                                    customStepInput = raw
                                    val parsed = raw.replace(',', '.').trim().toFloatOrNull()
                                    if (parsed != null && parsed > 0f) {
                                        selectedStepKg = parsed
                                    }
                                },
                                label = { Text("Incremento Customizado (kg)") },
                                placeholder = { Text("Ex: 2,5 ou 5", color = Color.White.copy(alpha = 0.3f)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                    focusedLabelColor = Primary,
                                    unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("weight_input")
                            )
                        }
                    }

                    // 3. TARA / PESO BASE DO BRAÇO DA MÁQUINA
                    if (supportsTare) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "3. TARA / PESO BASE DO BRAÇO DA MÁQUINA",
                                color = Primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "Para máquinas articuladas, Hack ou Smith pesadas onde o próprio carro/braço já possui carga inicial (evitando lançar '1 kg' simbólico):",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WeightCalculator.TARE_WEIGHT_PRESETS.forEach { tarePreset ->
                                    val isTareSel = kotlin.math.abs(selectedTareKg - tarePreset) < 0.1f
                                    val label = if (tarePreset <= 0f) "Sem Tara" else "${tarePreset.toInt()} kg"
                                    Surface(
                                        onClick = {
                                            selectedTareKg = tarePreset
                                            customTareInput = if (tarePreset > 0f) WeightCalculator.formatStepNumber(tarePreset) else ""
                                            if (tarePreset <= 0f) tareOnlyMode = false
                                            AudioSynth.playTickSound()
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isTareSel) Primary else Color.White.copy(alpha = 0.06f),
                                        border = BorderStroke(1.dp, if (isTareSel) Primary else Color.White.copy(alpha = 0.15f))
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isTareSel) Color.Black else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = customTareInput,
                                onValueChange = { raw ->
                                    customTareInput = raw
                                    val parsed = raw.replace(',', '.').trim().toFloatOrNull()
                                    if (parsed != null && parsed >= 0f) {
                                        selectedTareKg = parsed
                                    } else if (raw.isBlank()) {
                                        selectedTareKg = 0f
                                        tareOnlyMode = false
                                    }
                                },
                                label = { Text("Peso Base / Tara do Braço (kg)", fontSize = 11.sp) },
                                placeholder = { Text("Ex: 15", color = Color.White.copy(alpha = 0.3f)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                    focusedLabelColor = Primary,
                                    unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Surface(
                                onClick = {
                                    tareOnlyMode = !tareOnlyMode
                                    if (tareOnlyMode && selectedTareKg <= 0f) {
                                        selectedTareKg = 15f
                                        customTareInput = "15"
                                    }
                                    AudioSynth.playTickSound()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (tareOnlyMode) Primary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f),
                                border = BorderStroke(1.dp, if (tareOnlyMode) Primary else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Treinando apenas com o peso base da máquina",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Preenche as séries com a tara (${WeightCalculator.formatStepNumber(if (selectedTareKg > 0f) selectedTareKg else 15f)} kg) sem anilhas extras",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 10.sp
                                        )
                                    }
                                    Checkbox(
                                        checked = tareOnlyMode,
                                        onCheckedChange = { checked ->
                                            tareOnlyMode = checked
                                            if (checked && selectedTareKg <= 0f) {
                                                selectedTareKg = 15f
                                                customTareInput = "15"
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Primary,
                                            checkmarkColor = Color.Black
                                        )
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Modo Peso Corporal ativo: as séries com 0 kg exibirão 'Peso Corporal' na tabela e serão contabilizadas pelas repetições totais no relatório fisiológico.",
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalStepKg = customStepInput.replace(',', '.').trim().toFloatOrNull()
                        ?.takeIf { it > 0f } ?: selectedStepKg
                    val finalStepLbs = customStepLbsInput.replace(',', '.').trim().toFloatOrNull()
                        ?.takeIf { it > 0f } ?: selectedStepLbs
                    val finalTareKg = customTareInput.replace(',', '.').trim().toFloatOrNull()
                        ?.takeIf { it >= 0f } ?: selectedTareKg

                    WeightCalculator.saveExerciseEquipmentConfig(
                        context = context,
                        exerciseName = currentEx.name,
                        category = selectedCategory,
                        stepKg = finalStepKg,
                        isCustomStep = true,
                        useLbs = useLbsMode && !isBodyweightCat,
                        stepLbs = finalStepLbs,
                        tareWeightKg = if (supportsTare && !isBodyweightCat) finalTareKg else 0f,
                        tareOnlyMode = supportsTare && !isBodyweightCat && tareOnlyMode
                    )

                    val pinLbsVal = startingPinLbsInput.replace(',', '.').trim().toFloatOrNull()
                    val weightToApply: Float? = when {
                        isBodyweightCat -> 0f
                        supportsTare && tareOnlyMode && finalTareKg > 0f -> finalTareKg
                        useLbsMode && pinLbsVal != null && pinLbsVal > 0f ->
                            (kotlin.math.round(pinLbsVal * WeightCalculator.LBS_TO_KG * 10f) / 10f)
                        else -> null
                    }

                    onSaveCalibration(selectedCategory, weightToApply)
                    AudioSynth.playTickSound()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                modifier = Modifier.testTag("save_weights_btn")
            ) {
                Text("Salvar Calibração", color = Color.Black, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    AudioSynth.playTickSound()
                }
            ) {
                Text("Cancelar", color = Color.White.copy(alpha = 0.7f))
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerPauseWorkoutDialog(
    onConfirmPause: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pausar treino?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = "Deseja pausar o treino atual para continuar mais tarde? Seu progresso será preservado.",
                color = Color.LightGray,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmPause()
                    AudioSynth.playTickSound()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("Sim", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    AudioSynth.playTickSound()
                }
            ) {
                Text("Não", color = Color.White)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerFinishConfirmationDialog(
    completedSetsCount: Int,
    completedExsCount: Int,
    totalExercisesCount: Int,
    onAbandon: () -> Unit,
    onConfirmFinish: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (completedSetsCount > 0) "Encerrar Treino?" else "Concluir ou Encerrar Treino?",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = if (completedSetsCount > 0) {
                    "Você concluiu $completedExsCount de $totalExercisesCount exercícios ($completedSetsCount séries). Se encerrar agora, o treino será encerrado antecipadamente e seu progresso será salvo no Diário."
                } else {
                    "Você ainda não marcou séries individuais. Deseja concluir e salvar o treino completo no Diário ou abandonar sem salvar?"
                },
                color = OnSurfaceDim,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (completedSetsCount == 0) {
                    TextButton(onClick = onAbandon) {
                        Text("Abandonar", color = Error, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onConfirmFinish,
                    colors = ButtonDefaults.buttonColors(containerColor = if (completedSetsCount > 0) Error else Primary)
                ) {
                    Text(
                        text = if (completedSetsCount > 0) "Encerrar e Salvar" else "Concluir e Salvar",
                        color = if (completedSetsCount > 0) Color.White else Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Continuar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerActiveExerciseNoteDialog(
    exercise: WorkoutExercise,
    onSaveNote: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteInput by remember(exercise.name) { mutableStateOf(exercise.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Anotação / Feedback do Aparelho",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${exercise.name} [${exercise.equipment}]",
                    color = Primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = { Text("Ex: Banco na altura 4, carga suave, ajustar pegada...", color = OnSurfaceDim, fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveNote(noteInput)
                    AudioSynth.playTickSound()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Bold)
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
internal fun PlayerExerciseActionVideoDialog(
    exerciseName: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vídeo e Instruções: $exerciseName", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = { Text("Mantenha a postura adequada durante a execução. Execute o movimento de forma controlada.", color = Color.LightGray, fontSize = 13.sp) },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Primary)) {
                Text("ENTENDIDO", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerExerciseActionHistoryDialog(
    exerciseName: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Histórico: $exerciseName", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = { Text("Nenhum registro anterior encontrado nas sessões recentes.", color = Color.LightGray, fontSize = 13.sp) },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Primary)) {
                Text("FECHAR", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Surface
    )
}

@Composable
internal fun PlayerExerciseActionNoteDialog(
    exerciseName: String,
    initialNote: String,
    onSaveNote: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(exerciseName) { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notas do Exercício: $exerciseName", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                placeholder = { Text("Adicionar observações...", color = OnSurfaceDim) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveNote(noteText)
                    AudioSynth.playTickSound()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary)
            ) {
                Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Bold)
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

package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.model.CardioSession
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CardioScreen(viewModel: MainViewModel) {
    val cardioLogs by viewModel.cardioSessions.collectAsState()

    var cardioSubTab by remember { mutableIntStateOf(0) }
    var selectedType by remember { mutableStateOf("Esteira") }
    var durationStr by remember { mutableStateOf("") }
    var caloriesStr by remember { mutableStateOf("") }
    var showArchivedCardio by remember { mutableStateOf(false) }

    val types = listOf("Esteira", "Bicicleta", "Elíptico", "Corda", "Outros")

    var showCardioScanner by remember { mutableStateOf(false) }
    var scannedCardioSession by remember { mutableStateOf<CardioSession?>(null) }
    var isCardioScanned by remember { mutableStateOf(false) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    val isCardioAiLoading by viewModel.isAiLoading.collectAsState()
    val context = LocalContext.current
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedImageUri = uri
        scanErrorMessage = null
    }

    var editCardioType by remember { mutableStateOf("Corrida") }
    var editCardioDuration by remember { mutableStateOf("") }
    var editCardioCalories by remember { mutableStateOf("") }
    var editCardioDistance by remember { mutableStateOf("") }
    var editCardioAvgHr by remember { mutableStateOf("") }
    var editCardioSteps by remember { mutableStateOf("") }
    var editCardioPace by remember { mutableStateOf("") }
    var editCardioFatBurn by remember { mutableStateOf("") }
    var editCardioAnaerobic by remember { mutableStateOf("") }
    var editCardioLimit by remember { mutableStateOf("") }
    var editCardioDate by remember { mutableStateOf("") }

    LaunchedEffect(scannedCardioSession) {
        scannedCardioSession?.let {
            editCardioType = it.type
            editCardioDuration = "${it.durationMinutes}"
            editCardioCalories = "${it.calories}"
            editCardioDistance = "${it.distance}"
            editCardioAvgHr = "${it.avgHr}"
            editCardioSteps = "${it.steps}"
            editCardioPace = it.pace
            editCardioFatBurn = "${it.fatBurnZone.toInt()}"
            editCardioAnaerobic = "${it.anaerobicZone.toInt()}"
            editCardioLimit = "${it.limitZone.toInt()}"
            editCardioDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(it.date))
        }
    }

    if (showCardioScanner) {
        Dialog(onDismissRequest = { showCardioScanner = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Primary.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!isCardioScanned) "Smartwatch Scan (Haylou)" else "Confirmar Sessão",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showCardioScanner = false; isCardioScanned = false; scannedCardioSession = null }) {
                            Icon(Icons.Default.Close, null, tint = Color.White)
                        }
                    }

                    if (!isCardioScanned) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Card(
                                onClick = { galleryLauncher.launch("image/*") },
                                modifier = Modifier
                                    .size(180.dp)
                                    .border(1.dp, if (selectedImageUri != null) Primary else Primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                                colors = CardDefaults.cardColors(containerColor = SurfaceDim)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    if (selectedImageUri != null) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            AsyncImage(
                                                model = selectedImageUri,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                            IconButton(
                                                onClick = { selectedImageUri = null; scanErrorMessage = null },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                                    .size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, "Remover", tint = Error, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddPhotoAlternate,
                                                contentDescription = "Selecionar Imagem",
                                                tint = Primary.copy(alpha = 0.6f),
                                                modifier = Modifier.size(48.dp)
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = "Toque para Escolher Print",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "(da galeria)",
                                                color = OnSurfaceDim,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Selecione o print da tela de resumo do treino do app Haylou Fun / Strava.",
                                color = OnSurfaceDim,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            if (selectedImageUri != null) {
                                TextButton(
                                    onClick = { selectedImageUri = null; scanErrorMessage = null },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Icon(Icons.Default.Delete, null, tint = Error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("LIMPAR PRINT SELECIONADO", color = Error, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (scanErrorMessage != null) {
                            Text(
                                text = scanErrorMessage ?: "",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Button(
                            onClick = {
                                val uri = selectedImageUri
                                if (uri == null) {
                                    scanErrorMessage = "Selecione um print da galeria primeiro!"
                                    return@Button
                                }
                                val base64 = uriToBase64(context, uri)
                                if (base64 == null) {
                                    scanErrorMessage = "Não foi possível converter o print para processamento."
                                    return@Button
                                }
                                scanErrorMessage = null
                                viewModel.scanCardio(base64, { sess ->
                                    scannedCardioSession = sess
                                    isCardioScanned = true
                                }, { err ->
                                    scanErrorMessage = err
                                })
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary),
                            enabled = !isCardioAiLoading,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            if (isCardioAiLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black)
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                    Text("ANALISAR COM IA", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                scannedCardioSession = CardioSession(
                                    id = "cardio_" + UUID.randomUUID().toString(),
                                    type = "Corrida",
                                    durationMinutes = 0,
                                    calories = 0,
                                    date = System.currentTimeMillis(),
                                    distance = 0f,
                                    durationSeconds = 0,
                                    avgHr = 0,
                                    steps = 0,
                                    pace = "",
                                    fatBurnZone = 0f,
                                    anaerobicZone = 0f,
                                    limitZone = 0f
                                )
                                isCardioScanned = true
                            },
                            border = BorderStroke(1.dp, Primary),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("DIGITAR MANUALMENTE", color = Primary, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Métricas extraídas da imagem do relógio. Ajuste se necessário antes de salvar:",
                                color = OnSurfaceDim,
                                fontSize = 11.sp
                            )

                            OutlinedTextField(
                                value = editCardioDate,
                                onValueChange = { editCardioDate = it },
                                label = { Text("Data e Hora da Atividade") },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editCardioType,
                                    onValueChange = { editCardioType = it },
                                    label = { Text("Atividade") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                                OutlinedTextField(
                                    value = editCardioDuration,
                                    onValueChange = { editCardioDuration = it },
                                    label = { Text("Duração (Min)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editCardioDistance,
                                    onValueChange = { editCardioDistance = it },
                                    label = { Text("Distância (km)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                                OutlinedTextField(
                                    value = editCardioCalories,
                                    onValueChange = { editCardioCalories = it },
                                    label = { Text("Calorias (kcal)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editCardioAvgHr,
                                    onValueChange = { editCardioAvgHr = it },
                                    label = { Text("FC Média (BPM)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                                OutlinedTextField(
                                    value = editCardioSteps,
                                    onValueChange = { editCardioSteps = it },
                                    label = { Text("Passos") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editCardioPace,
                                    onValueChange = { editCardioPace = it },
                                    label = { Text("Pace Médio (min/km)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            }

                            Text("Zonas de Frequência Cardíaca (%)", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editCardioFatBurn,
                                    onValueChange = { editCardioFatBurn = it },
                                    label = { Text("Gordura (%)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                                OutlinedTextField(
                                    value = editCardioAnaerobic,
                                    onValueChange = { editCardioAnaerobic = it },
                                    label = { Text("Anaeróbico (%)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                                OutlinedTextField(
                                    value = editCardioLimit,
                                    onValueChange = { editCardioLimit = it },
                                    label = { Text("Limite (%)") },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isCardioScanned = false
                                    scannedCardioSession = null
                                    selectedImageUri = null
                                },
                                border = BorderStroke(1.dp, Error),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("CANCELAR", color = Error, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    var actDate = System.currentTimeMillis()
                                    try {
                                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                        actDate = sdf.parse(editCardioDate)?.time ?: System.currentTimeMillis()
                                    } catch (e: Exception) {}

                                    val finalSession = CardioSession(
                                        id = scannedCardioSession?.id ?: ("cardio_" + UUID.randomUUID().toString()),
                                        type = editCardioType,
                                        durationMinutes = editCardioDuration.toIntOrNull() ?: 30,
                                        calories = editCardioCalories.toIntOrNull() ?: 250,
                                        date = actDate,
                                        distance = editCardioDistance.toFloatOrNull() ?: 0.0f,
                                        avgHr = editCardioAvgHr.toIntOrNull() ?: 0,
                                        steps = editCardioSteps.toIntOrNull() ?: 0,
                                        pace = editCardioPace,
                                        fatBurnZone = editCardioFatBurn.toFloatOrNull() ?: 0.0f,
                                        anaerobicZone = editCardioAnaerobic.toFloatOrNull() ?: 0.0f,
                                        limitZone = editCardioLimit.toFloatOrNull() ?: 0.0f
                                    )
                                    viewModel.saveCardioSession(finalSession)
                                    showCardioScanner = false
                                    isCardioScanned = false
                                    scannedCardioSession = null
                                    selectedImageUri = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("SALVAR", color = Color.Black, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = cardioSubTab,
            containerColor = Surface,
            contentColor = Primary
        ) {
            Tab(
                selected = cardioSubTab == 0,
                onClick = { cardioSubTab = 0 },
                text = { Text("CORRIDA PROGRESSIVA", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = cardioSubTab == 1,
                onClick = { cardioSubTab = 1 },
                text = { Text("REGISTRO MANUAL", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        if (cardioSubTab == 0) {
            RunningModuleScreen(viewModel = viewModel)
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Registrar Cardio", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Button(
                            onClick = { showCardioScanner = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary.copy(alpha = 0.1f)),
                            border = BorderStroke(1.dp, Primary),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Watch, null, tint = Primary, modifier = Modifier.size(16.dp))
                                Text("ESCANEAR SMARTWATCH", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Surface),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Selecione a Atividade", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(types) { type ->
                                    FilterChip(
                                        selected = selectedType == type,
                                        onClick = { selectedType = type },
                                        label = { Text(type) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Primary, selectedLabelColor = Color.White)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = durationStr,
                                onValueChange = { durationStr = it },
                                label = { Text("Duração (Minutos)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().testTag("cardio_duration_input"),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )

                            OutlinedTextField(
                                value = caloriesStr,
                                onValueChange = { caloriesStr = it },
                                label = { Text("Calorias Estimadas (kcal)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().testTag("cardio_calories_input"),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary, focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )

                            Button(
                                onClick = {
                                    val duration = durationStr.toIntOrNull() ?: 0
                                    val cals = caloriesStr.toIntOrNull() ?: 0
                                    if (duration > 0 && cals > 0) {
                                        viewModel.logCardioActivity(selectedType, duration, cals)
                                        durationStr = ""
                                        caloriesStr = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("log_cardio_button")
                            ) {
                                Text("LOG DE CARDIO", color = Color.White, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                val activeCardios = cardioLogs.filter { !it.archived }.sortedByDescending { it.date }
                val archivedCardios = cardioLogs.filter { it.archived }.sortedByDescending { it.date }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Histórico Recente de Cardio", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (archivedCardios.isNotEmpty()) {
                            Button(
                                onClick = { showArchivedCardio = !showArchivedCardio },
                                colors = ButtonDefaults.buttonColors(containerColor = if (showArchivedCardio) Primary else Surface),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = if (showArchivedCardio) "Ver Ativos" else "Cardio Arquivado (${archivedCardios.size})",
                                    color = if (showArchivedCardio) Color.Black else Primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                val displayedCardios = if (showArchivedCardio) archivedCardios else activeCardios

                if (displayedCardios.isEmpty()) {
                    item {
                        Text("Nenhuma atividade encontrada.", color = OnSurfaceDim, modifier = Modifier.padding(12.dp))
                    }
                } else {
                    items(displayedCardios) { log ->
                        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(log.date))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.03f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(log.type, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            if (log.distance > 0f || log.avgHr > 0) {
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Primary.copy(alpha = 0.15f)),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "SMARTWATCH",
                                                        color = Primary,
                                                        fontSize = 7.sp,
                                                        fontWeight = FontWeight.Black,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (log.archived) {
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Color.Gray.copy(alpha = 0.2f)),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "ARQUIVADO",
                                                        color = Color.LightGray,
                                                        fontSize = 7.sp,
                                                        fontWeight = FontWeight.Black,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(dateStr, color = OnSurfaceDim, fontSize = 10.sp)
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Tempo", color = OnSurfaceVariant, fontSize = 9.sp)
                                            Text("${log.durationMinutes} min", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Gasto", color = OnSurfaceVariant, fontSize = 9.sp)
                                            Text("${log.calories} kcal", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteCardioSession(log.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Excluir cardio", tint = Error, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (log.distance > 0f || log.avgHr > 0) {
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.03f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        if (log.distance > 0f) {
                                            Column {
                                                Text("Distância", color = OnSurfaceDim, fontSize = 8.sp)
                                                Text("${log.distance} km", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (log.avgHr > 0) {
                                            Column {
                                                Text("FC Média", color = OnSurfaceDim, fontSize = 8.sp)
                                                Text("${log.avgHr} BPM", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (log.steps > 0) {
                                            Column {
                                                Text("Passos", color = OnSurfaceDim, fontSize = 8.sp)
                                                Text("${log.steps}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (!log.pace.isNullOrBlank()) {
                                            Column {
                                                Text("Pace", color = OnSurfaceDim, fontSize = 8.sp)
                                                Text(log.pace, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    if (log.fatBurnZone > 0 || log.anaerobicZone > 0 || log.limitZone > 0) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Zonas HR:", color = OnSurfaceVariant, fontSize = 8.sp)
                                            if (log.fatBurnZone > 0) {
                                                Text("Queima: ${log.fatBurnZone.toInt()}%", color = Color.Cyan, fontSize = 8.sp)
                                            }
                                            if (log.anaerobicZone > 0) {
                                                Text("Anaeróbico: ${log.anaerobicZone.toInt()}%", color = Primary, fontSize = 8.sp)
                                            }
                                            if (log.limitZone > 0) {
                                                Text("Limite: ${log.limitZone.toInt()}%", color = Color.Red, fontSize = 8.sp)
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
}

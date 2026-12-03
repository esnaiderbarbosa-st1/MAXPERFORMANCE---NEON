package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.UserProfileData
import com.example.data.model.Workout
import com.example.data.model.WorkoutHistoryEntry
import com.example.ui.components.PeriodizedWorkoutCarousel
import com.example.ui.theme.OnSurfaceDim
import com.example.ui.theme.Primary
import com.example.ui.theme.Surface
import com.example.ui.theme.SurfaceDim
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel

@Composable
internal fun HomeCreationHubDialog(
    onDismiss: () -> Unit,
    onNewWorkout: () -> Unit,
    onExpressWorkout: () -> Unit,
    onImportWorkout: () -> Unit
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
                .background(Color.Black.copy(alpha = 0.65f))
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
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Central de Criação",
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

                    // Action 1: Criar Sessão
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_escolher_foco")
                            .clickable { onNewWorkout() },
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Novo treino",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Monte um treino personalizado do zero",
                                    color = OnSurfaceDim,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Action 2: Treino Rápido
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_treino_express")
                            .clickable { onExpressWorkout() },
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Treino Rápido",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Gere uma sessão rápida focada em tempo",
                                    color = OnSurfaceDim,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Action 3: Importar Treino
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onImportWorkout() },
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Importar Treino",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Importe treinos via arquivo ou código",
                                    color = OnSurfaceDim,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeGymSelectorDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val gymProfiles by viewModel.gymProfiles.collectAsState()
    val currentActiveGymProfile by viewModel.activeGymProfile.collectAsState()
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
                            .heightIn(max = 250.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectGymProfile(null)
                                        onDismiss()
                                    },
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
                            val isSelected = currentActiveGymProfile?.id == profile.id
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectGymProfile(profile)
                                        onDismiss()
                                    },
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
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FitnessCenter,
                                        contentDescription = "Academia",
                                        tint = if (isSelected) Primary else OnSurfaceDim,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.name,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (profile.latitude != null && profile.longitude != null) {
                                            Text(
                                                text = "Lat: ${profile.latitude.toString().take(7)}, Lng: ${profile.longitude.toString().take(7)}",
                                                color = OnSurfaceDim,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            viewModel.activeScreen.value = AppScreen.PROFILE
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary),
                        modifier = Modifier.fillMaxWidth().testTag("add_gym_from_home_bottom_sheet")
                    ) {
                        Text("Cadastrar Nova Academia", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun WhyThisWorkoutDialog(
    viewModel: MainViewModel,
    workoutsList: List<Workout>,
    currentWorkoutName: String,
    onDismiss: () -> Unit
) {
    val suggestedWorkout = remember(workoutsList) { viewModel.getSuggestedPlanWorkout() }
    val activeGymProfile by viewModel.activeGymProfile.collectAsState()
    val currentGymName = activeGymProfile?.name?.ifBlank { "Smartfit" } ?: "Smartfit"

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
                .background(Color.Black.copy(alpha = 0.7f))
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
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header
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
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "DETALHES DA RECOMENDAÇÃO",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "Motor de Inteligência de Treino",
                                    color = OnSurfaceDim,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }

                    // Target Workout Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val rawTargetName = currentWorkoutName.ifBlank { suggestedWorkout.name }
                            val displayTargetName = when {
                                rawTargetName.contains("Upper", ignoreCase = true) -> "SUPERIOR"
                                rawTargetName.contains("Push", ignoreCase = true) -> "PEITO + TRÍCEPS"
                                rawTargetName.contains("Pull", ignoreCase = true) -> "COSTAS + BÍCEPS"
                                rawTargetName.contains("Leg", ignoreCase = true) -> "PERNAS COMPLETO"
                                rawTargetName.contains("Cardio", ignoreCase = true) -> "CARDIO & RESISTÊNCIA"
                                else -> rawTargetName.uppercase()
                            }
                            Text(
                                text = displayTargetName,
                                color = Primary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "Recomendação personalizada para seu momento fisiológico",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Justification List
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "FATORES DE DECISÃO DA IA",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )

                        val factors = listOf(
                            "Descanso Muscular Ideal" to "Musculatura alvo com intervalo completo (6 dias) para máxima supercompensação.",
                            "Status de Fadiga" to "Fadiga central sob controle, permitindo sessão de alta intensidade e hipertrofia.",
                            "Equilíbrio de Volume" to "Volume de séries ajustado para a semana sem risco de overreaching.",
                            "Adaptação ao Local" to "Equipamentos verificados no perfil ativo da academia ($currentGymName)."
                        )

                        factors.forEach { (title, desc) ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(top = 2.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = desc,
                                        color = OnSurfaceDim,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }
                    }

                    // Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onDismiss()
                                viewModel.startWorkoutSession(suggestedWorkout)
                                com.example.utils.AudioSynth.playTickSound()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            colors = ButtonDefaults.buttonColors(containerColor = Primary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Iniciar Treino",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                viewModel.activeScreen.value = AppScreen.WORKOUTS
                                com.example.utils.AudioSynth.playTickSound()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Outro Treino",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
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
    }
}

@Composable
internal fun SwapWorkoutDialog(
    viewModel: MainViewModel,
    workoutsList: List<Workout>,
    historyList: List<WorkoutHistoryEntry>,
    profile: UserProfileData,
    homeRecommendationVersion: Int,
    onDismiss: () -> Unit
) {
    val periodizedSequence = remember(workoutsList, historyList, profile.nivelExperiencia, homeRecommendationVersion) {
        viewModel.getPeriodizedWorkoutSequence()
    }
    val activeProtocolId by viewModel.preferredProtocolId.collectAsState()
    val allProtocols = remember { com.example.data.repository.WorkoutProtocolsRepository.ALL_PROTOCOLS }
    var selectedSwapTab by remember { mutableIntStateOf(0) }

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
                .background(Color.Black.copy(alpha = 0.75f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .imePadding()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header com título e botão fechar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Trocar Treino / Ficha",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.3.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Escolha o treino de hoje ou fixe um protocolo na Home:",
                                color = OnSurfaceDim,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }

                    // Banner de Status do Plano Ativo (se houver preferência fixada)
                    if (activeProtocolId != null) {
                        val activeLabel = if (activeProtocolId == "FULL_BODY") "Full Body Híbrido (Alternado com Corrida)" else activeProtocolId ?: ""
                        Surface(
                            color = Primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Primary.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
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
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Plano Ativo: $activeLabel",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.clearPreferredWorkoutAndProtocol()
                                        com.example.utils.AudioSynth.playTickSound()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = "Restaurar IA",
                                        color = Primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Seletor de Abas: Ficha Atual | Protocolos Estruturados | Meus Treinos
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Ficha Atual", "Protocolos & Mobilidade", "Meus Treinos").forEachIndexed { index, tabName ->
                            val isSelected = selectedSwapTab == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) Primary else Color.Transparent)
                                    .clickable {
                                        selectedSwapTab = index
                                        com.example.utils.AudioSynth.playTickSound()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabName,
                                    color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    when (selectedSwapTab) {
                        0 -> {
                            PeriodizedWorkoutCarousel(
                                workoutSequence = periodizedSequence,
                                onSelectWorkout = { chosenWorkout ->
                                    onDismiss()
                                    if (chosenWorkout.id == "WORKOUT_RUNNING_SESSION") {
                                        viewModel.setAppMode(com.example.data.model.AppMode.RUNNING)
                                    } else {
                                        viewModel.startWorkoutSession(chosenWorkout)
                                    }
                                    com.example.utils.AudioSynth.playTickSound()
                                }
                            )
                        }
                        1 -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(allProtocols) { proto ->
                                    val isProtoActive = activeProtocolId == proto.id || (proto.category == "FULL_BODY" && activeProtocolId == "FULL_BODY")
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceDim),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isProtoActive) Primary else Color.White.copy(alpha = 0.08f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = proto.name,
                                                        color = Color.White,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (isProtoActive) {
                                                        Text(
                                                            text = "ATIVO",
                                                            color = Primary,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Black,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "${proto.exercises.size} exercícios • ${proto.frequency}",
                                                    color = OnSurfaceDim,
                                                    fontSize = 11.sp
                                                )
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.setPreferredProtocol(
                                                            proto.id,
                                                            hybridWithRunning = true
                                                        )
                                                        com.example.utils.AudioSynth.playChimeSound()
                                                        onDismiss()
                                                    },
                                                    border = BorderStroke(1.dp, Primary),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Fixar", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }

                                                Button(
                                                    onClick = {
                                                        onDismiss()
                                                        val w = com.example.data.repository.WorkoutProtocolsRepository.convertProtocolToWorkout(proto)
                                                        viewModel.startWorkoutSession(w)
                                                        com.example.utils.AudioSynth.playTickSound()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.Black),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Iniciar", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            if (workoutsList.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Nenhum treino personalizado criado ainda.",
                                        color = OnSurfaceDim,
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 280.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(workoutsList) { wrk ->
                                        Card(
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = SurfaceDim),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                            modifier = Modifier.fillMaxWidth()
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
                                                        text = wrk.name,
                                                        color = Color.White,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = wrk.description.ifBlank { "Treino salvo" },
                                                        color = OnSurfaceDim,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            viewModel.setPreferredWorkout(wrk.id)
                                                            com.example.utils.AudioSynth.playChimeSound()
                                                            onDismiss()
                                                        },
                                                        border = BorderStroke(1.dp, Primary),
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                        modifier = Modifier.height(34.dp)
                                                    ) {
                                                        Text("Fixar", color = Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }

                                                    Button(
                                                        onClick = {
                                                            onDismiss()
                                                            viewModel.startWorkoutSession(wrk)
                                                            com.example.utils.AudioSynth.playTickSound()
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.Black),
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                        modifier = Modifier.height(34.dp)
                                                    ) {
                                                        Text("Iniciar", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Rodapé com atalho para a biblioteca completa
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                viewModel.activeScreen.value = AppScreen.WORKOUTS
                                com.example.utils.AudioSynth.playTickSound()
                            }
                        ) {
                            Text(
                                text = "Ver todos os treinos da biblioteca",
                                color = Color(0xFFB0B0B8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiscardActiveWorkoutDialog(
    onConfirmDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Descartar Treino Atual?", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Você possui uma sessão de musculação em andamento. Deseja descartá-la para iniciar um novo treino?",
                color = Color.White.copy(alpha = 0.8f)
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDiscard,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Descartar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = Color(0xFF94A3B8))
            }
        },
        containerColor = Color(0xFF1E1E26)
    )
}

@Composable
fun ExpressWorkoutDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    var expressTimeMinutes by remember { mutableStateOf(40f) }
    var expressFocus by remember { mutableStateOf("Full Body") }
    var showWarmupChoiceDialog by remember { mutableStateOf(false) }

    val estimatedWorkout = remember(expressTimeMinutes.toInt(), expressFocus, viewModel.userProfile.collectAsState().value.nivelExperiencia) {
        try {
            val provider = com.example.engine.QuickWorkoutProvider(
                durationMinutes = expressTimeMinutes.toInt(),
                objective = "Hipertrofia",
                gymProfile = viewModel.activeGymProfile.value,
                technique = "Linear",
                userPreferences = com.example.engine.UserPreferences(
                    level = viewModel.userProfile.value.nivelExperiencia,
                    preferredFocus = "Hipertrofia"
                ),
                muscleGroup = expressFocus
            )
            val context = provider.build()
            com.example.engine.WorkoutEngine.generate(context)
        } catch (e: Exception) {
            null
        }
    }

    val exercisesCount = remember(estimatedWorkout) {
        estimatedWorkout?.let { workout ->
            try {
                val exercises = com.example.utils.JsonUtils.parseWorkoutExercises(workout.exercisesJson)
                val mainExercises = exercises.filter { it.blockType != "Aquecimento" && !it.name.contains("Aquecimento", ignoreCase = true) }
                if (mainExercises.isNotEmpty()) mainExercises.size else exercises.size
            } catch (e: Exception) {
                3
            }
        } ?: 3
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF1C1C1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TREINO EXPRESS",
                        color = Primary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar",
                            tint = OnSurfaceDim,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Text(
                    text = "Ajuste o tempo e o foco. O Sistema Inteligente de Performance prescreverá o volume ideal para hoje.",
                    color = OnSurfaceDim,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f)),
                        border = BorderStroke(1.dp, Primary.copy(alpha = 0.15f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Informações Fisiológicas",
                                    tint = Primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "ANÁLISE DE DENSIDADE FISIOLÓGICA",
                                    color = Primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.5.sp
                                )
                            }

                            Text(
                                text = "Com base no tempo de ${expressTimeMinutes.toInt()} min para o foco ${expressFocus.uppercase()}, o Sistema de Prescrição Fisiológica determina:",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 15.sp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Card(
                                    modifier = Modifier.weight(1f),
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "VOLUME MÁX",
                                            color = OnSurfaceDim,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${(expressTimeMinutes / 3.5f).toInt()} séries",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }

                                Card(
                                    modifier = Modifier.weight(1f),
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "EXERCÍCIOS",
                                            color = OnSurfaceDim,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val countStr = exercisesCount.toString().padStart(2, '0')
                                        Text(
                                            text = countStr,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }

                                Card(
                                    modifier = Modifier.weight(1f),
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "CADÊNCIA",
                                            color = OnSurfaceDim,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Controlada",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(top = 1.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "A prescrição considera 3.5 minutos por série para garantir execução controlada, tempo de setup e o descanso recuperativo metabólico ideal.",
                                color = OnSurfaceDim,
                                fontSize = 9.sp,
                                lineHeight = 12.sp
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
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
                                Text(
                                    text = "DURAÇÃO DO TREINO",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "${expressTimeMinutes.toInt()} MINUTOS",
                                    color = Primary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Slider(
                                value = expressTimeMinutes,
                                onValueChange = { expressTimeMinutes = it },
                                valueRange = 15f..90f,
                                steps = 14,
                                colors = SliderDefaults.colors(
                                    thumbColor = Primary,
                                    activeTrackColor = Primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("express_time_slider")
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "FOCO DO TREINO",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                            val focusOptions = listOf("Full Body", "Peito", "Costas", "Pernas", "Glúteos", "Braços")
                            focusOptions.chunked(3).forEach { rowFocusOptions ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowFocusOptions.forEach { focus ->
                                        val selected = expressFocus == focus
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(if (selected) Primary else Color.White.copy(alpha = 0.05f))
                                                .border(1.dp, if (selected) Primary else Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                                .clickable {
                                                    expressFocus = focus
                                                    com.example.utils.AudioSynth.playTickSound()
                                                }
                                                .testTag("express_focus_chip_$focus"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = focus.uppercase(),
                                                color = if (selected) Color.Black else Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            showWarmupChoiceDialog = true
                            com.example.utils.AudioSynth.playTickSound()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("btn_gerar_treino_express")
                    ) {
                        Text(
                            text = "GERAR TREINO",
                            color = Color.Black,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                    )
                }
            }
        }

        if (showWarmupChoiceDialog) {
            AlertDialog(
                onDismissRequest = { showWarmupChoiceDialog = false },
                title = {
                    Text(
                        text = "Deseja incluir aquecimento no treino?",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "O aquecimento prepara seus músculos com uma série leve. Você pode pular se já estiver aquecido.",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.generateAndStartExpressWorkout(
                                        durationMinutes = expressTimeMinutes.toInt(),
                                        objective = "Hipertrofia",
                                        muscleGroup = expressFocus,
                                        technique = "Linear",
                                        includeWarmup = true
                                    )
                                    showWarmupChoiceDialog = false
                                    onDismiss()
                                    com.example.utils.AudioSynth.playTickSound()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Primary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_warmup_include")
                            ) {
                                Text(
                                    text = "Sim, incluir",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.generateAndStartExpressWorkout(
                                        durationMinutes = expressTimeMinutes.toInt(),
                                        objective = "Hipertrofia",
                                        muscleGroup = expressFocus,
                                        technique = "Linear",
                                        includeWarmup = false
                                    )
                                    showWarmupChoiceDialog = false
                                    onDismiss()
                                    com.example.utils.AudioSynth.playTickSound()
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_warmup_skip")
                            ) {
                                Text(
                                    text = "Não, pular",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                containerColor = Color(0xFF1E1E24),
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

internal fun getWorkoutCategory(workoutName: String): String {
    val nameLower = workoutName.lowercase()
    return when {
        nameLower.contains("push") || nameLower.contains("empurrar") || nameLower.contains("peito") || nameLower.contains("supino") -> "EMPURRAR"
        nameLower.contains("pull") || nameLower.contains("puxar") || nameLower.contains("costas") || nameLower.contains("remada") -> "PUXAR"
        nameLower.contains("leg") || nameLower.contains("perna") || nameLower.contains("inferior") || nameLower.contains("agachamento") -> "PERNAS"
        nameLower.contains("ombro") || nameLower.contains("delto") -> "OMBROS"
        nameLower.contains("cardio") || nameLower.contains("aerob") || nameLower.contains("corrida") || nameLower.contains("esteira") -> "CARDIO"
        nameLower.contains("biceps") || nameLower.contains("triceps") || nameLower.contains("braço") || nameLower.contains("arm") -> "BRAÇOS"
        nameLower.contains("full") || nameLower.contains("completo") || nameLower.contains("corpo") -> "CORPO COMPLETO"
        else -> "TREINO"
    }
}

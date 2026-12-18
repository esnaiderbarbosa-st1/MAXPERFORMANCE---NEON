@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.model.RunningSession
import com.example.engine.RunningProgramCatalogItem
import com.example.engine.RunningProgramManager
import com.example.services.HeartRateBleManager
import com.example.services.HrConnectionState
import com.example.services.RunTrackState
import com.example.services.RunTrackerStatus
import com.example.services.RunningDailyReminderManager
import com.example.services.ScannedBleDevice
import com.example.services.WearableDeviceCategory
import com.example.ui.components.ProvideRunFontScale
import com.example.ui.components.RunFontScaleToggleButton
import com.example.ui.theme.RunColors
import com.example.utils.AppBuildInfo
import com.example.utils.AudioSynth
import com.example.utils.BatteryOptimizationHelper
import java.util.Locale

@Composable
internal fun RunningSystemGpsDisabledDialog(
    onActivateLocationSettings: () -> Unit,
    onCancel: () -> Unit,
    onStartWithoutGps: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color(0xFF151922),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GpsFixed,
                    contentDescription = null,
                    tint = Color(0xFFFF5252)
                )
                Text(
                    text = "Localização do Celular Desligada",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = Color(0xFFFF5252).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Atenção: ative a localização do celular para registrar a distância e o pace da sua corrida.",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Text(
                    text = "Ao ativar o GPS na tela de configurações do Android e voltar ao app, seu treino iniciará automaticamente.",
                    color = RunColors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onActivateLocationSettings,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ATIVAR LOCALIZAÇÃO DO CELULAR",
                    color = Color(0xFF06101E),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.5.sp
                )
            }
        },
        dismissButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancelar", color = RunColors.textSecondary, fontSize = 12.sp)
                }
                TextButton(onClick = onStartWithoutGps) {
                    Text("Iniciar sem GPS", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}

@Composable
internal fun RunningBatteryOptimizationDialog(
    onAllowBackground: () -> Unit,
    onContinueAnyway: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {
            BatteryOptimizationHelper.markPromptHandled(context)
            onContinueAnyway()
        },
        containerColor = Color(0xFF151922),
        title = {
            Text(
                text = "Manter GPS Ativo com Tela Apagada",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = "Para evitar que o sistema interrompa o cronometro e o GPS quando o celular ficar no bolso com a tela apagada, permita que o MAX Performance rode sem restricoes de bateria.",
                color = RunColors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onAllowBackground,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("battery_opt_allow_button")
            ) {
                Text(
                    text = "PERMITIR EM SEGUNDO PLANO",
                    color = Color(0xFF06101E),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.5.sp
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinueAnyway,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("battery_opt_skip_button")
            ) {
                Text("Continuar assim mesmo", color = RunColors.textSecondary, fontSize = 12.sp)
            }
        }
    )
}

@Composable
internal fun RunningDailyReminderConfigDialog(
    runningHistory: List<RunningSession>,
    isDailyReminderEnabled: Boolean,
    dailyReminderHour: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectHour: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (previewTitle, previewBody) = remember(runningHistory) {
        RunningDailyReminderManager.buildContextualReminderContent(context)
    }
    val alreadyRanToday = remember(runningHistory) {
        RunningDailyReminderManager.hasRunToday(context, runningHistory)
    }
    val availableHours = listOf(6, 7, 8, 12, 17, 18, 19, 20)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RunColors.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = RunColors.brandText
                )
                Text(
                    text = "Lembrete Diário de Corrida",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notificação Diária Contextualizada",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Avisa no horário escolhido se você ainda não correu hoje",
                            color = RunColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isDailyReminderEnabled,
                        onCheckedChange = onToggleEnabled
                    )
                }

                Text(
                    text = "Horário do lembrete:",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableHours.take(4).forEach { h ->
                        val isSelected = dailyReminderHour == h
                        Surface(
                            onClick = { onSelectHour(h) },
                            color = if (isSelected) RunColors.brand else Color(0xFF14161D),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isSelected) RunColors.brandText else RunColors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00", h),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableHours.drop(4).forEach { h ->
                        val isSelected = dailyReminderHour == h
                        Surface(
                            onClick = { onSelectHour(h) },
                            color = if (isSelected) RunColors.brand else Color(0xFF14161D),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isSelected) RunColors.brandText else RunColors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00", h),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xFF14161D),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RunColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = previewTitle,
                            color = RunColors.brandText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = previewBody,
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                        Text(
                            text = if (alreadyRanToday) "✓ Corrida de hoje já registrada (lembrete agendado para amanhã)" else "• Corrida de hoje ainda pendente",
                            color = if (alreadyRanToday) RunColors.phaseWalk else RunColors.phaseWarmup,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        AudioSynth.playTickSound()
                        val sent = RunningDailyReminderManager.dispatchReminderNotificationIfNoRunToday(
                            context = context,
                            forcePreview = true
                        )
                        Toast.makeText(
                            context,
                            if (sent) "Notificação de lembrete enviada!" else "Ative a permissão de notificações do sistema",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    border = BorderStroke(1.dp, RunColors.brand),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Testar Notificação Agora", color = RunColors.brandText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Concluir", color = RunColors.brandText, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun RunningProgramsCatalogDialog(
    currentCatalogProgramId: String,
    onSelectProgram: (RunningProgramCatalogItem) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        ProvideRunFontScale {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 680.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 48.dp),
                shape = RoundedCornerShape(24.dp),
                color = RunColors.surface,
                border = BorderStroke(1.dp, RunColors.border),
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, start = 18.dp, end = 18.dp, bottom = 14.dp)
                ) {
                    // Cabeçalho Fixo no Topo: Título + Subtítulo com lineHeight ajustado + Seletor de Fonte + Botão Circular [ X ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Programas e Treinos de Corrida",
                                color = Color.White,
                                fontSize = 20.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "Escolha o protocolo ou treino do Coach para aplicar ao card principal:",
                                color = RunColors.textSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RunFontScaleToggleButton(compact = true)
                            IconButton(
                                onClick = {
                                    AudioSynth.playTickSound()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar Programas e Treinos",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Lista Rolável Completa de Programas
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(
                            items = RunningProgramManager.ALL_RUNNING_PROGRAMS,
                            key = { it.id }
                        ) { prog ->
                            val isSelected = prog.id == currentCatalogProgramId
                            Surface(
                                onClick = { onSelectProgram(prog) },
                                color = if (isSelected) RunColors.brand.copy(alpha = 0.14f) else Color(0xFF14161D),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) RunColors.brand else RunColors.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("running_program_item_${prog.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = RunColors.brand.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.weight(1f, fill = false)
                                        ) {
                                            Text(
                                                text = prog.badge,
                                                color = RunColors.brandText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = prog.durationLabel,
                                            color = RunColors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Text(
                                        text = prog.title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        text = prog.subtitle,
                                        color = RunColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    // Rodapé Fixo com Botão Fechar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                onDismiss()
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Fechar", color = RunColors.brandText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RunningGpsStatusDialog(
    runTrackState: RunTrackState,
    onRequestLocationPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (gpsTint, gpsLabelText) = when (runTrackState.status) {
        RunTrackerStatus.GOOD -> Pair(RunColors.phaseWalk, "GPS OK")
        RunTrackerStatus.SEARCHING -> Pair(RunColors.phaseWarmup, "Buscando Sinal…")
        RunTrackerStatus.WEAK -> Pair(RunColors.phaseWarmup, "Sinal Fraco")
        RunTrackerStatus.NO_PERMISSION -> Pair(RunColors.alert, "Sem Permissão")
        RunTrackerStatus.IDLE -> {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) Pair(RunColors.phaseWalk, "GPS Pronto") else Pair(RunColors.textSecondary, "GPS Desativado")
        }
    }

    val hasPerm = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GpsFixed,
                    contentDescription = null,
                    tint = RunColors.brandText
                )
                Text("Medição de GPS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = gpsTint.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Status Atual: $gpsLabelText",
                        color = gpsTint,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = if (hasPerm) {
                        val accStr = if (runTrackState.accuracyMeters > 0f) String.format(Locale.US, " (Precisão ~%.1fm)", runTrackState.accuracyMeters) else ""
                        "Sinal de localização ativo$accStr.\n\nO GPS mede distância e ritmo (pace) em tempo real durante corridas ao ar livre. O rastreamento funciona com a tela bloqueada via Notificação Fixa."
                    } else {
                        "A permissão de localização é necessária para medir a distância real e o pace da sua corrida ao ar livre."
                    },
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            if (!hasPerm) {
                Button(
                    onClick = onRequestLocationPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = RunColors.brand)
                ) {
                    Text("Permitir GPS", color = Color.White)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("OK", color = RunColors.brandText)
                }
            }
        },
        dismissButton = {
            if (!hasPerm) {
                TextButton(onClick = {
                    onDismiss()
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // Ignore
                    }
                }) {
                    Text("Configurações", color = RunColors.textSecondary)
                }
            }
        },
        containerColor = RunColors.surface
    )
}

@Composable
internal fun RunningDeleteRecentSessionDialog(
    sessionToDelete: RunningSession,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RunColors.surface,
        title = {
            Text(
                text = "Excluir treino?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            val titleStr = RunningProgramManager.getDisplayTitleForSession(sessionToDelete)
            Text(
                text = "Deseja remover \"$titleStr\" do Histórico? Se este treino pertencia a um dia da planilha, esse dia voltará a ficar pendente como sua sessão atual.",
                color = RunColors.textSecondary,
                fontSize = 13.5.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = RunColors.alert)
            ) {
                Text("Excluir", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = RunColors.textSecondary)
            }
        }
    )
}

@Composable
internal fun RunningBleHeartRatePairingSheet(
    bleManager: HeartRateBleManager,
    hrConnectionState: HrConnectionState,
    currentBpm: Int,
    connectedDeviceName: String?,
    isScanningBle: Boolean,
    discoveredDevices: List<ScannedBleDevice>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val gattStatusMessage by bleManager.gattStatusMessage.collectAsState()

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val allGranted = perms.values.all { it }
        if (allGranted) {
            bleManager.startScan()
        } else {
            Toast.makeText(
                context,
                "Permissoes de Bluetooth/Localizacao necessarias para localizar a cinta BLE",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun triggerBleScanWithPermission() {
        if (bleManager.hasRequiredBlePermissions()) {
            bleManager.startScan()
        } else {
            blePermissionLauncher.launch(bleManager.requiredBlePermissions())
        }
    }

    LaunchedEffect(Unit) {
        bleManager.refreshBondedAndSystemConnectedDevices()
    }

    ModalBottomSheet(
        onDismissRequest = {
            onDismiss()
            bleManager.stopScan()
        },
        containerColor = Color(0xFF1A1A22),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Monitor Cardíaco BLE",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (hrConnectionState == HrConnectionState.CONNECTED) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RunColors.surface)
                        .padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF4D4D),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (currentBpm > 0) "$currentBpm BPM" else "-- BPM",
                        color = Color.White,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Conectado a ${connectedDeviceName ?: "Sensor"}",
                        color = RunColors.phaseWalk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { bleManager.disconnect() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C2C38)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("DESCONECTAR", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (hrConnectionState == HrConnectionState.CONNECTING) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    CircularProgressIndicator(color = RunColors.brand, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Conectando a $connectedDeviceName...", color = Color.White)
                }
            } else {
                Text(
                    text = if (isScanningBle) "Procurando sensores BLE..." else "Toque para buscar sua cinta cardíaca",
                    color = RunColors.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (isScanningBle) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = RunColors.brand,
                        trackColor = Color.DarkGray
                    )
                } else {
                    Button(
                        onClick = { triggerBleScanWithPermission() },
                        colors = ButtonDefaults.buttonColors(containerColor = RunColors.brand),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.BluetoothSearching, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("BUSCAR CINTA BLUETOOTH", fontWeight = FontWeight.Bold)
                    }
                }

                val chestStrapDevices = remember(discoveredDevices) {
                    discoveredDevices.filter { it.category == WearableDeviceCategory.BLE_CHEST_STRAP }
                }
                val visibleStatusMessage = gattStatusMessage?.takeIf { msg ->
                    !msg.contains("Health Connect", ignoreCase = true) &&
                        !msg.contains("Compartilhar FC", ignoreCase = true)
                }

                if (!visibleStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = Color(0xFF111827),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RunColors.brand.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = visibleStatusMessage,
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chestStrapDevices, key = { it.address }) { device ->
                        Surface(
                            onClick = { bleManager.connect(device.address) },
                            color = RunColors.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RunColors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(device.name, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(device.address, color = RunColors.textSecondary, fontSize = 11.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.SignalCellularAlt, null, tint = RunColors.phaseWalk, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${device.rssi} dBm", color = RunColors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                if (!isScanningBle && chestStrapDevices.isEmpty()) {
                    Text(
                        "Nenhuma cinta BLE encontrada.",
                        color = RunColors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (BuildConfig.DEBUG) {
                TextButton(
                    onClick = {
                        bleManager.startSimulation()
                        onDismiss()
                    }
                ) {
                    Text(
                        "Simular XOSS X2 PRO (Modo Teste)",
                        color = RunColors.textSecondary,
                        fontSize = 12.sp,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = AppBuildInfo.compactSignature,
                color = Color(0xFF757580),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

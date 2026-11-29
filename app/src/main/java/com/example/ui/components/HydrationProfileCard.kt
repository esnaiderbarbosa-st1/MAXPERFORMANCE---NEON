package com.example.ui.components

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.repository.HydrationConfig
import com.example.data.repository.HydrationDaySummary
import com.example.data.repository.HydrationRepository
import com.example.data.repository.HydrationShift
import com.example.services.HydrationReminderManager
import com.example.utils.AudioSynth
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Card discreto de Hidratacao / Lembrete de Agua exibido exclusivamente na tela de Perfil.
 */
@Composable
fun HydrationProfileCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hydrationState by HydrationRepository.state.collectAsState()

    var showConfigModal by remember { mutableStateOf(false) }
    var isPendingActivationFromOff by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                "Permissão de notificação negada. Você ainda pode registrar água pelo Perfil.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(context) {
        HydrationRepository.init(context)
    }

    val config = hydrationState.config
    val isEnabled = config.enabled
    val nowMillis = System.currentTimeMillis()
    val todayRecord = remember(hydrationState) {
        HydrationRepository.getTodayRecord(hydrationState, nowMillis)
    }
    val last7Days = remember(hydrationState) {
        HydrationRepository.buildLast7DaysSummary(hydrationState, nowMillis)
    }

    val cardBg = Color(0xFF161922)
    val subTileBg = Color(0xFF181C26)
    val cardBorder = Color(0xFF262B38)
    val primaryText = Color(0xFFF8FAFC)
    val secondaryText = Color(0xFF94A3B8)
    val brandAccent = Color(0xFF0EA5E9)
    val successAccent = Color(0xFF10B981)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_hydration_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Linha principal compacta: Titulo + Switch ON/OFF
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(16.dp)
                            .background(brandAccent, RoundedCornerShape(2.dp))
                    )
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = if (isEnabled) brandAccent else secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "HIDRATAÇÃO",
                            color = primaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = if (isEnabled) {
                                "Lembrete ativo • 06:00 às 22:00"
                            } else {
                                "Lembrete de água desativado"
                            },
                            color = secondaryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isEnabled) {
                        TextButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                isPendingActivationFromOff = false
                                showConfigModal = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_hydration_configure")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Configurar hidratação",
                                tint = brandAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "CONFIGURAR",
                                color = brandAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Switch(
                        checked = isEnabled || isPendingActivationFromOff,
                        onCheckedChange = { checked ->
                            AudioSynth.playTickSound()
                            if (checked) {
                                // OFF -> ON abre imediatamente o modal de configuracao.
                                // Se o usuario cancelar sem salvar, o switch retorna para OFF.
                                isPendingActivationFromOff = true
                                showConfigModal = true
                            } else {
                                isPendingActivationFromOff = false
                                HydrationRepository.setEnabled(context, enabled = false)
                                HydrationReminderManager.cancelReminders(context)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = brandAccent,
                            uncheckedThumbColor = secondaryText,
                            uncheckedTrackColor = Color(0xFF1E2330),
                            uncheckedBorderColor = cardBorder
                        ),
                        modifier = Modifier.testTag("hydration_master_switch")
                    )
                }
            }

            // Conteudo expandido visivel somente quando ON
            AnimatedVisibility(visible = isEnabled) {
                val dailyGoal = config.dailyGoalMl.coerceAtLeast(1)
                val progressFraction = (todayRecord.totalMl.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)
                val progressPercent = ((todayRecord.totalMl.toFloat() / dailyGoal.toFloat()) * 100f)
                    .roundToInt()
                    .coerceIn(0, 999)
                val (morningTarget, afternoonTarget, eveningTarget) = config.shiftTargetsMl()

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = cardBorder, thickness = 1.dp)

                    // Progresso total do dia
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "CONSUMO DE HOJE",
                                    color = secondaryText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "${todayRecord.totalMl} / $dailyGoal ml",
                                    color = primaryText,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic
                                )
                            }
                            Text(
                                text = "$progressPercent%",
                                color = if (todayRecord.totalMl >= dailyGoal) successAccent else brandAccent,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (todayRecord.totalMl >= dailyGoal) successAccent else brandAccent,
                            trackColor = Color(0xFF1E2330)
                        )
                    }

                    // Status resumido por turno (Manha / Tarde / Noite)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShiftStatusTile(
                            label = "Manhã",
                            hours = "06h-12h",
                            consumedMl = todayRecord.morningMl,
                            targetMl = morningTarget,
                            percent = config.morningPercent,
                            subTileBg = subTileBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            accentColor = brandAccent,
                            successColor = successAccent,
                            modifier = Modifier.weight(1f)
                        )
                        ShiftStatusTile(
                            label = "Tarde",
                            hours = "12h-18h",
                            consumedMl = todayRecord.afternoonMl,
                            targetMl = afternoonTarget,
                            percent = config.afternoonPercent,
                            subTileBg = subTileBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            accentColor = brandAccent,
                            successColor = successAccent,
                            modifier = Modifier.weight(1f)
                        )
                        ShiftStatusTile(
                            label = "Noite",
                            hours = "18h-22h",
                            consumedMl = todayRecord.eveningMl,
                            targetMl = eveningTarget,
                            percent = config.eveningPercent,
                            subTileBg = subTileBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            accentColor = brandAccent,
                            successColor = successAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Botoes rapidos de registro (+250 ml, +500 ml, Desfazer)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                AudioSynth.playTickSound()
                                HydrationRepository.addIntake(context, 250)
                                HydrationReminderManager.cancelActiveNotification(context)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = brandAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_hydration_add_250")
                        ) {
                            Text(
                                text = "+250 ml",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                AudioSynth.playTickSound()
                                HydrationRepository.addIntake(context, 500)
                                HydrationReminderManager.cancelActiveNotification(context)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = brandAccent.copy(alpha = 0.20f),
                                contentColor = brandAccent
                            ),
                            border = BorderStroke(1.dp, brandAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_hydration_add_500")
                        ) {
                            Text(
                                text = "+500 ml",
                                color = primaryText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                AudioSynth.playTickSound()
                                HydrationRepository.undoLastIntake(context)
                            },
                            enabled = todayRecord.entries.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (todayRecord.entries.isNotEmpty()) cardBorder else cardBorder.copy(alpha = 0.5f)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_hydration_undo")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Desfazer último registro de água",
                                tint = if (todayRecord.entries.isNotEmpty()) secondaryText else secondaryText.copy(alpha = 0.35f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Desfazer",
                                color = if (todayRecord.entries.isNotEmpty()) secondaryText else secondaryText.copy(alpha = 0.35f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Mini-resumo visual compacto dos ultimos 7 dias
                    Surface(
                        color = subTileBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hydration_7day_history")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ÚLTIMOS 7 DIAS",
                                    color = secondaryText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                val daysMet = last7Days.count { it.isGoalMet }
                                Text(
                                    text = "$daysMet/7 metas batidas",
                                    color = if (daysMet > 0) successAccent else secondaryText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                last7Days.forEach { day ->
                                    HydrationHistoryDayBar(
                                        summary = day,
                                        accentColor = brandAccent,
                                        successColor = successAccent,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfigModal) {
        HydrationConfigModal(
            initialConfig = config,
            onDismiss = {
                showConfigModal = false
                if (isPendingActivationFromOff) {
                    isPendingActivationFromOff = false
                }
            },
            onSave = { updatedConfig ->
                val result = HydrationRepository.saveConfig(
                    context = context,
                    config = updatedConfig.copy(enabled = true, hasBeenConfigured = true)
                )
                if (result.isSuccess) {
                    isPendingActivationFromOff = false
                    showConfigModal = false
                    HydrationReminderManager.ensureChannel(context)
                    HydrationReminderManager.schedulePeriodicReminders(context)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !HydrationReminderManager.hasNotificationPermission(context)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        )
    }
}

@Composable
private fun ShiftStatusTile(
    label: String,
    hours: String,
    consumedMl: Int,
    targetMl: Int,
    percent: Int,
    subTileBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    successColor: Color,
    modifier: Modifier = Modifier
) {
    val isMet = targetMl > 0 && consumedMl >= targetMl
    Surface(
        color = subTileBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isMet) successColor.copy(alpha = 0.6f) else cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = primaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (isMet) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Meta do turno atingida",
                        tint = successColor,
                        modifier = Modifier.size(13.dp)
                    )
                } else {
                    Text(
                        text = "$percent%",
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                text = hours,
                color = secondaryText,
                fontSize = 9.sp
            )
            Text(
                text = "$consumedMl/$targetMl ml",
                color = if (isMet) successColor else primaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HydrationHistoryDayBar(
    summary: HydrationDaySummary,
    accentColor: Color,
    successColor: Color,
    primaryText: Color,
    secondaryText: Color,
    modifier: Modifier = Modifier
) {
    val barColor = when {
        summary.isGoalMet -> successColor
        summary.consumedMl > 0 -> accentColor
        else -> Color(0xFF262B38)
    }
    val volumeLabel = when {
        summary.consumedMl <= 0 -> "-"
        summary.consumedMl >= 1000 -> String.format(Locale.US, "%.1fL", summary.consumedMl / 1000f)
        else -> "${summary.consumedMl}"
    }

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = volumeLabel,
            color = if (summary.consumedMl > 0) primaryText else secondaryText.copy(alpha = 0.6f),
            fontSize = 9.sp,
            fontWeight = if (summary.isToday) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF222836)),
            contentAlignment = Alignment.BottomCenter
        ) {
            val fillFraction = if (summary.consumedMl > 0) {
                summary.progressRatio.coerceAtLeast(0.12f)
            } else {
                0f
            }
            if (fillFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(fillFraction)
                        .clip(RoundedCornerShape(6.dp))
                        .background(barColor)
                )
            }
        }
        Text(
            text = if (summary.isToday) "Hoje" else "${summary.weekdayShort} ${summary.dayOfMonth}",
            color = if (summary.isToday) accentColor else secondaryText,
            fontSize = 9.sp,
            fontWeight = if (summary.isToday) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun HydrationConfigModal(
    initialConfig: HydrationConfig,
    onDismiss: () -> Unit,
    onSave: (HydrationConfig) -> Unit
) {
    var goalText by remember { mutableStateOf(initialConfig.dailyGoalMl.toString()) }
    var morningPct by remember { mutableIntStateOf(initialConfig.morningPercent) }
    var afternoonPct by remember { mutableIntStateOf(initialConfig.afternoonPercent) }
    var eveningPct by remember { mutableIntStateOf(initialConfig.eveningPercent) }

    val parsedGoalMl = goalText.trim().toIntOrNull()
    val isGoalValid = parsedGoalMl != null &&
        parsedGoalMl in HydrationRepository.MIN_DAILY_GOAL_ML..HydrationRepository.MAX_DAILY_GOAL_ML
    val percentSum = morningPct + afternoonPct + eveningPct
    val isSumValid = percentSum == 100 &&
        morningPct in 0..100 &&
        afternoonPct in 0..100 &&
        eveningPct in 0..100
    val canSave = isGoalValid && isSumValid

    val previewGoal = parsedGoalMl?.coerceIn(
        HydrationRepository.MIN_DAILY_GOAL_ML,
        HydrationRepository.MAX_DAILY_GOAL_ML
    ) ?: 0
    val (morningMl, afternoonMl, eveningMl) = HydrationRepository.computeShiftTargetsMl(
        dailyGoalMl = previewGoal,
        morningPercent = morningPct,
        afternoonPercent = afternoonPct,
        eveningPercent = eveningPct
    )

    val modalBg = Color(0xFF121620)
    val surfaceBg = Color(0xFF181C26)
    val borderCol = Color(0xFF262B38)
    val primaryText = Color(0xFFF8FAFC)
    val secondaryText = Color(0xFF94A3B8)
    val brandAccent = Color(0xFF0EA5E9)
    val successAccent = Color(0xFF10B981)
    val errorAccent = Color(0xFFEF4444)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = modalBg,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, borderCol),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("dialog_hydration_config")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = brandAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Configurar Hidratação",
                            color = primaryText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Lembretes ativos somente entre 06:00 e 22:00",
                            color = secondaryText,
                            fontSize = 11.sp
                        )
                    }
                }

                HorizontalDivider(color = borderCol, thickness = 1.dp)

                // Meta diaria total (ml)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "META DIÁRIA TOTAL (ML)",
                        color = secondaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HydrationRepository.QUICK_GOAL_OPTIONS_ML.forEach { preset ->
                            val isSelected = parsedGoalMl == preset
                            Surface(
                                color = if (isSelected) brandAccent else surfaceBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (isSelected) brandAccent else borderCol),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        AudioSynth.playTickSound()
                                        goalText = preset.toString()
                                    }
                                    .testTag("chip_hydration_goal_$preset")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$preset",
                                        color = if (isSelected) Color.White else primaryText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(5)
                            goalText = digits
                        },
                        label = { Text("Meta manual (500 a 10000 ml)") },
                        suffix = { Text("ml", color = secondaryText) },
                        singleLine = true,
                        isError = !isGoalValid,
                        supportingText = {
                            if (!isGoalValid) {
                                Text(
                                    text = "Informe um valor entre ${HydrationRepository.MIN_DAILY_GOAL_ML} ml e ${HydrationRepository.MAX_DAILY_GOAL_ML} ml",
                                    color = errorAccent,
                                    fontSize = 11.sp
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = brandAccent,
                            unfocusedBorderColor = borderCol,
                            focusedTextColor = primaryText,
                            unfocusedTextColor = primaryText,
                            focusedLabelColor = brandAccent,
                            unfocusedLabelColor = secondaryText,
                            errorBorderColor = errorAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_hydration_goal_ml")
                    )
                }

                // Distribuicao por turno (%)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DISTRIBUIÇÃO POR TURNO",
                            color = secondaryText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "Soma: $percentSum%",
                            color = if (isSumValid) successAccent else errorAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("hydration_percent_sum_label")
                        )
                    }

                    ShiftPercentRow(
                        shift = HydrationShift.MORNING,
                        percent = morningPct,
                        calculatedMl = morningMl,
                        onPercentChange = { morningPct = it },
                        surfaceBg = surfaceBg,
                        borderCol = borderCol,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        brandAccent = brandAccent,
                        testTagPrefix = "morning"
                    )

                    ShiftPercentRow(
                        shift = HydrationShift.AFTERNOON,
                        percent = afternoonPct,
                        calculatedMl = afternoonMl,
                        onPercentChange = { afternoonPct = it },
                        surfaceBg = surfaceBg,
                        borderCol = borderCol,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        brandAccent = brandAccent,
                        testTagPrefix = "afternoon"
                    )

                    ShiftPercentRow(
                        shift = HydrationShift.EVENING,
                        percent = eveningPct,
                        calculatedMl = eveningMl,
                        onPercentChange = { eveningPct = it },
                        surfaceBg = surfaceBg,
                        borderCol = borderCol,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        brandAccent = brandAccent,
                        testTagPrefix = "evening"
                    )

                    if (!isSumValid) {
                        Text(
                            text = "A soma dos três turnos deve ser exatamente 100% para salvar.",
                            color = errorAccent,
                            fontSize = 11.sp
                        )
                    }
                }

                // Acoes do modal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            AudioSynth.playTickSound()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, borderCol),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_hydration_cancel_config")
                    ) {
                        Text("Cancelar", color = secondaryText, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (canSave && parsedGoalMl != null) {
                                AudioSynth.playTickSound()
                                onSave(
                                    HydrationConfig(
                                        enabled = true,
                                        hasBeenConfigured = true,
                                        dailyGoalMl = parsedGoalMl,
                                        morningPercent = morningPct,
                                        afternoonPercent = afternoonPct,
                                        eveningPercent = eveningPct
                                    )
                                )
                            }
                        },
                        enabled = canSave,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = brandAccent,
                            disabledContainerColor = Color(0xFF1E2330)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_hydration_save_config")
                    ) {
                        Text(
                            text = "Salvar",
                            color = if (canSave) Color.White else secondaryText,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftPercentRow(
    shift: HydrationShift,
    percent: Int,
    calculatedMl: Int,
    onPercentChange: (Int) -> Unit,
    surfaceBg: Color,
    borderCol: Color,
    primaryText: Color,
    secondaryText: Color,
    brandAccent: Color,
    testTagPrefix: String
) {
    Surface(
        color = surfaceBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shift.displayLabel,
                    color = primaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = shift.timeRangeLabel,
                    color = secondaryText,
                    fontSize = 10.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        AudioSynth.playTickSound()
                        onPercentChange((percent - 5).coerceIn(0, 100))
                    },
                    enabled = percent > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_hydration_${testTagPrefix}_minus")
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Reduzir porcentagem de ${shift.displayLabel}",
                        tint = if (percent > 0) primaryText else secondaryText.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(68.dp)
                ) {
                    Text(
                        text = "$percent%",
                        color = primaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$calculatedMl ml",
                        color = brandAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = {
                        AudioSynth.playTickSound()
                        onPercentChange((percent + 5).coerceIn(0, 100))
                    },
                    enabled = percent < 100,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_hydration_${testTagPrefix}_plus")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Aumentar porcentagem de ${shift.displayLabel}",
                        tint = if (percent < 100) primaryText else secondaryText.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

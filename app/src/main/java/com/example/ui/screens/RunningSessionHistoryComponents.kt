package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OfficialRaceRecord
import com.example.data.model.RunningSession
import com.example.data.model.RunningShoe
import com.example.engine.RunningProgramManager
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RunningGlobalMetricsAndRecentSection(
    runningHistory: List<RunningSession>,
    officialRaces: List<OfficialRaceRecord>,
    totalKmDisplay: String,
    totalTimeDisplay: String,
    condensedFontFamily: FontFamily,
    onOpenRecoverCompletedWorkout: () -> Unit,
    onSelectSessionDetail: (RunningSession) -> Unit,
    onRequestDeleteSession: (RunningSession) -> Unit
) {
    // D. Métricas Globais (2 colunas: Total km | Tempo total — sem cortar o último dígito de HH:MM:SS)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Total km
        Column(
            modifier = Modifier.weight(0.85f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "TOTAL KM",
                color = RunColors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = totalKmDisplay,
                color = Color.White,
                fontSize = 30.sp,
                lineHeight = 32.sp,
                fontFamily = condensedFontFamily,
                fontWeight = FontWeight.Bold,
                style = TextStyle(
                    fontFeatureSettings = "tnum"
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }

        // Tempo total (8 caracteres HH:MM:SS completos sem corte)
        Column(
            modifier = Modifier.weight(1.15f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "TEMPO TOTAL",
                color = RunColors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = totalTimeDisplay,
                color = Color.White,
                fontSize = 30.sp,
                lineHeight = 32.sp,
                fontFamily = condensedFontFamily,
                fontWeight = FontWeight.Bold,
                style = TextStyle(
                    fontFeatureSettings = "tnum"
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    Spacer(modifier = Modifier.height(18.dp))

    // E. Atividades recentes (Tela de Início limpa, sem Provas & Evolução)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Atividades recentes",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Surface(
                onClick = {
                    AudioSynth.playTickSound()
                    onOpenRecoverCompletedWorkout()
                },
                color = Color(0xFF151922),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, RunColors.brandText.copy(alpha = 0.40f)),
                modifier = Modifier.testTag("btn_open_recover_workout_dialog")
            ) {
                Text(
                    text = "+ Registrar treino",
                    color = RunColors.brandText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        if (runningHistory.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                runningHistory.take(5).forEach { session ->
                    val linkedOfficialRace = remember(officialRaces, session.id) {
                        officialRaces.firstOrNull { it.linkedRunSessionId == session.id }
                    }
                    val isLinkedOfficial = linkedOfficialRace != null
                    val dateFormatted = remember(session.date) {
                        SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(Date(session.date))
                    }
                    val titleLine = remember(session, isLinkedOfficial, linkedOfficialRace?.raceName) {
                        RunningProgramManager.getDisplayTitleForSession(
                            session = session,
                            isLinkedOfficialRace = isLinkedOfficial,
                            linkedOfficialRaceName = linkedOfficialRace?.raceName
                        )
                    }
                    val badgeLabel = remember(session, isLinkedOfficial) {
                        RunningProgramManager.getBadgeLabelForSession(
                            session = session,
                            isLinkedOfficialRace = isLinkedOfficial
                        )
                    }
                    val isRaceCard = badgeLabel == "PROVA"
                    val badgeAccentColor = when (badgeLabel) {
                        "PROVA" -> Color(0xFFF59E0B)
                        "LIVRE" -> Color(0xFF00E5FF)
                        "PISTA" -> Color(0xFF00E676)
                        "LEVE" -> RunColors.phaseWalk
                        else -> RunColors.brandText
                    }

                    val distKm = session.distanceMeters / 1000f
                    val kmText = String.format(Locale.US, "%.2f km", distKm).replace('.', ',')
                    val hours = session.durationSec / 3600
                    val minutes = (session.durationSec % 3600) / 60
                    val seconds = session.durationSec % 60
                    val durText = if (hours > 0) {
                        String.format("%02d:%02d:%02d", hours, minutes, seconds)
                    } else {
                        String.format("%02d:%02d", minutes, seconds)
                    }
                    val paceText = if (session.avgPaceSecPerKm > 0) {
                        val pMin = session.avgPaceSecPerKm / 60
                        val pSec = session.avgPaceSecPerKm % 60
                        String.format("%d:%02d/km", pMin, pSec)
                    } else {
                        "--:--"
                    }

                    Surface(
                        color = RunColors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (isRaceCard) 1.2.dp else 1.dp,
                            color = if (isRaceCard) Color(0xFFF59E0B).copy(alpha = 0.50f) else RunColors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSessionDetail(session)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Badge esquerdo com largura fixa padronizada (PROVA / LIVRE / PISTA / 5K / 10K)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(66.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        badgeAccentColor.copy(alpha = if (isRaceCard) 0.20f else 0.15f)
                                    )
                                    .border(
                                        width = if (isRaceCard) 1.2.dp else 1.dp,
                                        color = if (isRaceCard) Color(0xFFF59E0B) else badgeAccentColor.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .padding(horizontal = 4.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    color = if (isRaceCard) Color(0xFFFBBF24) else badgeAccentColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isRaceCard) FontWeight.Black else FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = titleLine,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp)
                                    )
                                    Text(
                                        text = dateFormatted,
                                        color = RunColors.textSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "$kmText · $durText · $paceText",
                                    color = RunColors.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        AudioSynth.playTickSound()
                                        onRequestDeleteSession(session)
                                    },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("btn_delete_recent_run_${session.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Excluir treino",
                                        tint = RunColors.textSecondary.copy(alpha = 0.75f),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Ver detalhe",
                                    tint = RunColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Nenhuma atividade ainda",
                    color = RunColors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun RunningSessionHistoryItem(
    session: RunningSession,
    runningShoes: List<RunningShoe> = emptyList(),
    isSavedAsOfficialRace: Boolean = false,
    linkedOfficialRaceName: String? = null,
    onSaveAsOfficialRaceClick: (() -> Unit)? = null,
    onClassifySessionClick: (() -> Unit)? = null,
    onSessionClick: (() -> Unit)? = null,
    onShareClick: (() -> Unit)? = null,
    onEditShoeClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val ptBr = Locale.forLanguageTag("pt-BR")

    val dateStr = remember(session.date) {
        SimpleDateFormat("dd.MM.yy HH:mm", ptBr).format(Date(session.date))
    }

    // Separação entre Treino Principal (destaque) e Sessão Total (com Aquecimento/Desaquecimento)
    val mainDistMeters = (session.mainRunDistanceMeters?.takeIf { it > 0 } ?: session.distanceMeters).coerceAtLeast(0)
    val mainDurSec = (session.mainRunDurationSec?.takeIf { it > 0 } ?: session.durationSec).coerceAtLeast(0)
    val mainPaceSec = session.mainRunAvgPaceSecPerKm?.takeIf { it > 0 }
        ?: if (mainDistMeters > 0 && mainDurSec > 0) ((mainDurSec.toDouble() / mainDistMeters.toDouble()) * 1000.0).toInt()
        else session.avgPaceSecPerKm

    val mainDistKm = mainDistMeters / 1000f
    val mainMinutes = mainDurSec / 60
    val mainSeconds = mainDurSec % 60
    val mainDurationText = String.format(Locale.US, "%02d:%02d min", mainMinutes, mainSeconds)
    val mainPaceText = if (mainPaceSec > 0) {
        String.format(Locale.US, "%d'%02d\"/km", mainPaceSec / 60, mainPaceSec % 60)
    } else {
        "--:--"
    }

    val totalDistKm = session.distanceMeters / 1000f
    val totalMinutes = session.durationSec / 60
    val totalSeconds = session.durationSec % 60
    val totalDurationText = String.format(Locale.US, "%02d:%02d min", totalMinutes, totalSeconds)
    val totalPaceSec = if (session.distanceMeters > 0 && session.durationSec > 0) {
        ((session.durationSec.toDouble() / session.distanceMeters.toDouble()) * 1000.0).toInt()
    } else session.avgPaceSecPerKm
    val totalPaceText = if (totalPaceSec > 0) {
        String.format(Locale.US, "%d'%02d\"/km", totalPaceSec / 60, totalPaceSec % 60)
    } else {
        "--:--"
    }

    val matchedShoe = remember(session.shoeName, runningShoes) {
        val raw = session.shoeName?.trim()
        if (raw.isNullOrBlank()) null
        else runningShoes.firstOrNull { shoe ->
            shoe.id.equals(raw, ignoreCase = true) ||
                shoe.name.equals(raw, ignoreCase = true) ||
                shoe.fullDisplayName().equals(raw, ignoreCase = true) ||
                (shoe.name.length >= 3 && (raw.contains(shoe.name, ignoreCase = true) || shoe.name.contains(raw, ignoreCase = true)))
        }
    }

    val shoeDisplayText = remember(session.shoeName, matchedShoe) {
        if (matchedShoe != null) {
            String.format(Locale.US, "%s (%.1f km)", matchedShoe.fullDisplayName(), matchedShoe.totalDistanceKm)
        } else if (!session.shoeName.isNullOrBlank()) {
            session.shoeName
        } else {
            "Definir tênis"
        }
    }

    val dayTitle = RunningProgramManager.getDisplayTitleForSession(
        session = session,
        isLinkedOfficialRace = isSavedAsOfficialRace,
        linkedOfficialRaceName = linkedOfficialRaceName
    )
    val badgeLabel = RunningProgramManager.getBadgeLabelForSession(
        session = session,
        isLinkedOfficialRace = isSavedAsOfficialRace
    )
    val isRaceSession = badgeLabel == "PROVA"

    val envLabel = when {
        isRaceSession && session.environment == "TREADMILL" -> "PROVA • ESTEIRA"
        isRaceSession -> "PROVA • AR LIVRE"
        session.isGentleMode -> "MODO LEVE"
        session.environment == "TREADMILL" -> "$badgeLabel • ESTEIRA"
        else -> "$badgeLabel • AR LIVRE"
    }

    val envBg = when (badgeLabel) {
        "PROVA" -> Color(0xFFF59E0B).copy(alpha = 0.20f)
        "LIVRE" -> Color(0xFF00E5FF).copy(alpha = 0.15f)
        "PISTA" -> Color(0xFF00E676).copy(alpha = 0.15f)
        "LEVE" -> RunColors.phaseWalk.copy(alpha = 0.15f)
        else -> RunColors.brand.copy(alpha = 0.15f)
    }

    val envTextColor = when (badgeLabel) {
        "PROVA" -> Color(0xFFFBBF24)
        "LIVRE" -> Color(0xFF00E5FF)
        "PISTA" -> Color(0xFF00E676)
        "LEVE" -> RunColors.phaseWalk
        else -> RunColors.brandText
    }

    val envBorderColor = when {
        isRaceSession -> Color(0xFFF59E0B)
        onClassifySessionClick != null -> envTextColor.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onSessionClick != null) Modifier.clickable { onSessionClick() } else Modifier
            ),
        colors = CardDefaults.cardColors(containerColor = RunColors.surface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isRaceSession) 1.2.dp else 1.dp,
            color = if (isRaceSession) Color(0xFFF59E0B).copy(alpha = 0.55f) else RunColors.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Linha 1: Título da sessão + Badge clicável de classificação (PROVA / LIVRE / ...) + Data
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = dayTitle,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = envBg,
                        shape = RoundedCornerShape(6.dp),
                        border = if (envBorderColor != Color.Transparent) {
                            BorderStroke(if (isRaceSession) 1.dp else 0.75.dp, envBorderColor)
                        } else null,
                        modifier = Modifier
                            .testTag("badge_classify_session_${session.id}")
                            .then(
                                if (onClassifySessionClick != null) {
                                    Modifier.clickable(
                                        onClickLabel = "Classificar sessão como Treino ou Prova",
                                        onClick = onClassifySessionClick
                                    )
                                } else Modifier
                            )
                    ) {
                        Text(
                            text = envLabel,
                            color = envTextColor,
                            fontSize = 10.sp,
                            fontWeight = if (isRaceSession) FontWeight.Black else FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = dateStr,
                    color = RunColors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Linha 2 (EM DESTAQUE): Dados do Treino Principal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = RunColors.brand.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "PRINCIPAL",
                        color = RunColors.brandText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = String.format(ptBr, "%.2f km", mainDistKm),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
                Text("•", color = RunColors.textSecondary, fontSize = 11.sp)
                Text(
                    text = mainDurationText,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                Text("•", color = RunColors.textSecondary, fontSize = 11.sp)
                Text(
                    text = mainPaceText,
                    color = RunColors.brandText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Linha 2.5 (SUBTÍTULO MENOR): Dados Totais com Aquecimento/Desaquecimento
            Text(
                text = String.format(
                    ptBr,
                    "Sessão Total (c/ Aq. + Desaq.): %.2f km • %s • Pace %s",
                    totalDistKm,
                    totalDurationText,
                    totalPaceText
                ),
                color = RunColors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )

            // Linha 3 (Rodapé do Card): Tênis (com KM atualizado) + Ações
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFF14161D),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.5.dp, RunColors.border),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                        .then(
                            if (onEditShoeClick != null) Modifier.clickable { onEditShoeClick() } else Modifier
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
                            contentDescription = null,
                            tint = RunColors.brandText,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = shoeDisplayText,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val bitmap = generateCardBitmap(
                                context = context,
                                session = session,
                                photoUri = null,
                                templateResId = com.example.R.drawable.template_1
                            )
                            saveCardToGallery(context, bitmap)
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(RunColors.surface)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Salvar PNG",
                            tint = RunColors.brandText,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (onShareClick != null) {
                        IconButton(
                            onClick = onShareClick,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(RunColors.brand.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Compartilhar Card",
                                tint = RunColors.brand,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (onDeleteClick != null) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF14161D))
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Excluir registro de treino",
                                tint = RunColors.textSecondary.copy(alpha = 0.75f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

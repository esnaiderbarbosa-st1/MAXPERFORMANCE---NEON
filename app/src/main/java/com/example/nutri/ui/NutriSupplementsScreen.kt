package com.example.nutri.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.models.SupplementItem
import com.example.nutri.viewmodel.NutriUiState

@Composable
fun NutriSupplementsScreen(
    uiState: NutriUiState,
    onToggleCompleted: (String) -> Unit,
    onAddSupplement: (name: String, dose: String, timeLabel: String, note: String) -> Unit,
    onUpdateSupplement: (id: String, name: String, dose: String, timeLabel: String, note: String) -> Unit,
    onTogglePaused: (String) -> Unit,
    onDeleteSupplement: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<SupplementItem?>(null) }

    val activeSupps = remember(uiState.supplements) { uiState.supplements.filter { it.isActive } }
    val pausedSupps = remember(uiState.supplements) { uiState.supplements.filter { !it.isActive } }
    val completedCount = activeSupps.count { it.id in uiState.todayLog.completedSupplementIds }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nutri_supplements_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "supp_header") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NutriColors.Surface,
                border = BorderStroke(1.dp, NutriColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PROTOCOLO DE SUPLEMENTOS",
                                color = NutriColors.AccentBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "${uiState.activeProfileId.displayName} | $completedCount/${activeSupps.size} tomados hoje",
                                color = NutriColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_add_supplement")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Adicionar suplemento",
                                tint = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("NOVO", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NutriColors.SurfaceMuted)
                            .border(1.dp, NutriColors.Border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = NutriColors.MaxCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Suplementos opcionais nao alteram calorias ou macros do dia se pulados. Apenas o Whey nas refeicoes entra na conta nutricional.",
                            color = NutriColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        if (activeSupps.isEmpty()) {
            item(key = "supp_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NutriColors.Surface,
                    border = BorderStroke(1.dp, NutriColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Medication,
                            contentDescription = null,
                            tint = NutriColors.TextMuted,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Nenhum suplemento ativo para ${uiState.activeProfileId.displayName}",
                            color = NutriColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Toque em NOVO para cadastrar seus horarios e doses.",
                            color = NutriColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(activeSupps, key = { it.id }) { supp ->
                val isDone = supp.id in uiState.todayLog.completedSupplementIds
                SupplementItemCard(
                    item = supp,
                    isCompletedToday = isDone,
                    onToggleCompleted = { onToggleCompleted(supp.id) },
                    onEdit = { editingItem = supp },
                    onTogglePause = { onTogglePaused(supp.id) },
                    onDelete = { onDeleteSupplement(supp.id) }
                )
            }
        }

        if (pausedSupps.isNotEmpty()) {
            item(key = "supp_paused_header") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "PAUSADOS (${pausedSupps.size})",
                    color = NutriColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }
            items(pausedSupps, key = { "paused_${it.id}" }) { supp ->
                SupplementItemCard(
                    item = supp,
                    isCompletedToday = false,
                    onToggleCompleted = {},
                    onEdit = { editingItem = supp },
                    onTogglePause = { onTogglePaused(supp.id) },
                    onDelete = { onDeleteSupplement(supp.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        SupplementEditorDialog(
            initial = null,
            onSave = { name, dose, time, note ->
                onAddSupplement(name, dose, time, note)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    editingItem?.let { item ->
        SupplementEditorDialog(
            initial = item,
            onSave = { name, dose, time, note ->
                onUpdateSupplement(item.id, name, dose, time, note)
                editingItem = null
            },
            onDismiss = { editingItem = null }
        )
    }
}

@Composable
private fun SupplementItemCard(
    item: SupplementItem,
    isCompletedToday: Boolean,
    onToggleCompleted: () -> Unit,
    onEdit: () -> Unit,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (!item.isActive) NutriColors.SurfaceMuted else NutriColors.Surface,
        border = BorderStroke(
            1.dp,
            when {
                !item.isActive -> NutriColors.Border
                isCompletedToday -> NutriColors.Success.copy(alpha = 0.55f)
                else -> NutriColors.Border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("supplement_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.isActive) {
                    IconButton(
                        onClick = onToggleCompleted,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_check_supp_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (isCompletedToday) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (isCompletedToday) "Desmarcar suplemento" else "Marcar suplemento tomado",
                            tint = if (isCompletedToday) NutriColors.Success else NutriColors.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NutriColors.SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PauseCircleOutline,
                            contentDescription = "Suplemento pausado",
                            tint = NutriColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(NutriColors.MaxBlue.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.timeLabel,
                                color = NutriColors.MaxCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = item.name,
                            color = if (item.isActive) NutriColors.TextPrimary else NutriColors.TextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = buildString {
                            append("Dose: ${item.dose}")
                            if (item.note.isNotBlank()) {
                                append(" | ${item.note}")
                            }
                        },
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("btn_edit_supp_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Editar suplemento",
                        tint = NutriColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier.testTag("btn_pause_supp_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isActive) Icons.Default.PauseCircleOutline else Icons.Default.PlayCircleOutline,
                        contentDescription = if (item.isActive) "Pausar suplemento" else "Reativar suplemento",
                        tint = if (item.isActive) NutriColors.FatAmber else NutriColors.AccentBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("btn_delete_supp_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Excluir suplemento",
                        tint = NutriColors.Danger,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

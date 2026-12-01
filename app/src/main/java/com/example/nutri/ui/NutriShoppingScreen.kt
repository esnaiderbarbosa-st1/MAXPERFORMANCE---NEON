package com.example.nutri.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.models.OptionMixMode
import com.example.nutri.models.ShoppingAisle
import com.example.nutri.models.ShoppingListItem
import com.example.nutri.models.ShoppingScope
import com.example.nutri.viewmodel.NutriUiState

@Composable
fun NutriShoppingScreen(
    uiState: NutriUiState,
    onSelectScope: (ShoppingScope) -> Unit,
    onSelectPeriodDays: (Int) -> Unit,
    onSelectOptionMix: (OptionMixMode) -> Unit,
    onToggleItemChecked: (String) -> Unit,
    onToggleOutOfStock: (String) -> Unit,
    onClearChecked: () -> Unit,
    onCopyWhatsAppList: () -> Unit
) {
    val result = uiState.shoppingList
    var showQuickStockModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nutri_shopping_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Painel de configuracao da Lista de Feira
        item(key = "shopping_controls_card") {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = "Lista de Feira",
                                tint = NutriColors.AccentBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "LISTA DE FEIRA OFFLINE",
                                    color = NutriColors.AccentBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = "${result.checkedItemsCount}/${result.totalItemsCount} comprados | ${result.workDaysIncluded} uteis + ${result.weekendDaysIncluded} FDS",
                                    color = NutriColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showQuickStockModal = true },
                            border = BorderStroke(
                                1.dp,
                                if (result.outOfStockCount > 0) NutriColors.FatAmber else NutriColors.Border
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("btn_open_stock_manager")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = "Gerenciar sem estoque",
                                tint = if (result.outOfStockCount > 0) NutriColors.FatAmber else NutriColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Faltas (${result.outOfStockCount})",
                                color = if (result.outOfStockCount > 0) NutriColors.FatAmber else NutriColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Modo: Casa (Esnaider + Alyne) / Esnaider / Alyne
                    Text(
                        text = "Modo de calculo",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShoppingChip(
                            label = "Casa (2)",
                            selected = result.config.scope == ShoppingScope.HOUSEHOLD,
                            onClick = { onSelectScope(ShoppingScope.HOUSEHOLD) },
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("btn_shop_scope_household")
                        )
                        ShoppingChip(
                            label = "Esnaider",
                            selected = result.config.scope == ShoppingScope.ESNAIDER_ONLY,
                            onClick = { onSelectScope(ShoppingScope.ESNAIDER_ONLY) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_shop_scope_esnaider")
                        )
                        ShoppingChip(
                            label = "Alyne",
                            selected = result.config.scope == ShoppingScope.ALYNE_ONLY,
                            onClick = { onSelectScope(ShoppingScope.ALYNE_ONLY) },
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("btn_shop_scope_alyne")
                        )
                    }

                    // Periodo: 15 dias (Quinzenal) ou 7 dias
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShoppingChip(
                            label = "15 dias (Quinzenal)",
                            selected = result.config.periodDays == 15,
                            onClick = { onSelectPeriodDays(15) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_shop_period_15")
                        )
                        ShoppingChip(
                            label = "7 dias (Semanal)",
                            selected = result.config.periodDays == 7,
                            onClick = { onSelectPeriodDays(7) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_shop_period_7")
                        )
                    }

                    // Proporcao Opcao 1 / Opcao 2
                    Text(
                        text = "Proporcao Opcao 1 / Opcao 2",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OptionMixMode.values().forEach { mix ->
                            ShoppingChip(
                                label = mix.shortLabel,
                                selected = result.config.optionMix == mix,
                                onClick = { onSelectOptionMix(mix) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_shop_mix_${mix.name.lowercase()}")
                            )
                        }
                    }

                    if (result.checkedItemsCount > 0) {
                        OutlinedButton(
                            onClick = onClearChecked,
                            border = BorderStroke(1.dp, NutriColors.Border),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("btn_clear_shopping_checks")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = NutriColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Limpar checks de compra (${result.checkedItemsCount})",
                                color = NutriColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 2. Secoes agrupadas por corredor (com EM FALTA no topo)
        result.sections.forEach { section ->
            val isPrioritySection = section.aisle == ShoppingAisle.OUT_OF_STOCK_PRIORITY
            item(key = "header_${section.aisle.name}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPrioritySection) {
                        Icon(
                            imageVector = Icons.Default.PriorityHigh,
                            contentDescription = "Prioridade em falta",
                            tint = NutriColors.FatAmber,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = section.aisle.title.uppercase(),
                        color = if (isPrioritySection) NutriColors.FatAmber else NutriColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.9.sp
                    )
                }
            }

            items(section.items, key = { "${section.aisle.name}_${it.ingredientId}" }) { item ->
                ShoppingItemCard(
                    item = item,
                    onToggleChecked = { onToggleItemChecked(item.ingredientId) },
                    onToggleOutOfStock = { onToggleOutOfStock(item.ingredientId) }
                )
            }
        }

        // 3. Botao Copiar Lista para WhatsApp (1 toque, sem emojis)
        item(key = "whatsapp_shopping_btn") {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onCopyWhatsAppList,
                colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Accent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_copy_whatsapp_shopping")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar lista de feira para WhatsApp",
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "COPIAR LISTA PARA WHATSAPP",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showQuickStockModal) {
        QuickOutOfStockModal(
            outOfStockIngredientIds = uiState.outOfStockIngredientIds,
            onToggleOutOfStock = onToggleOutOfStock,
            onDismiss = { showQuickStockModal = false }
        )
    }
}

@Composable
private fun ShoppingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NutriColors.Accent.copy(alpha = 0.18f) else NutriColors.SurfaceMuted)
            .border(
                1.dp,
                if (selected) NutriColors.Accent else NutriColors.Border,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) NutriColors.AccentBright else NutriColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShoppingItemCard(
    item: ShoppingListItem,
    onToggleChecked: () -> Unit,
    onToggleOutOfStock: () -> Unit
) {
    val borderColor = when {
        item.isOutOfStockPriority -> NutriColors.FatAmber.copy(alpha = 0.8f)
        item.isChecked -> NutriColors.Success.copy(alpha = 0.5f)
        else -> NutriColors.Border
    }
    val containerColor = when {
        item.isOutOfStockPriority -> NutriColors.FatAmberBg
        item.isChecked -> NutriColors.SurfaceMuted
        else -> NutriColors.Surface
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shopping_item_${item.ingredientId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onToggleChecked,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_check_shop_${item.ingredientId}")
            ) {
                Icon(
                    imageVector = if (item.isChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = if (item.isChecked) "Desmarcar item comprado" else "Marcar item como comprado",
                    tint = if (item.isChecked) NutriColors.Success else NutriColors.TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.displayName,
                        color = if (item.isChecked) NutriColors.TextMuted else NutriColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isOutOfStockPriority) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(NutriColors.FatAmber)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "EM FALTA",
                                color = Color.Black,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.formattedPurchaseQuantity,
                        color = NutriColors.AccentBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                    if (!item.commercialUnitSummary.isNullOrBlank()) {
                        Text(
                            text = "(${item.commercialUnitSummary})",
                            color = NutriColors.MaxCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (item.conversionNote.isNotBlank()) {
                    Text(
                        text = item.conversionNote,
                        color = NutriColors.TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }

            // Atalho direto para marcar/desmarcar Sem Estoque
            IconButton(
                onClick = onToggleOutOfStock,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_toggle_oos_${item.ingredientId}")
            ) {
                Icon(
                    imageVector = Icons.Default.RemoveShoppingCart,
                    contentDescription = if (item.isOutOfStockPriority) "Remover status Sem Estoque" else "Marcar como Sem Estoque",
                    tint = if (item.isOutOfStockPriority) NutriColors.FatAmber else NutriColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

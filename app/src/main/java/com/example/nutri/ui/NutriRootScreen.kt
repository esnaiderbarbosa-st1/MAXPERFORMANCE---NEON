package com.example.nutri.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppMode
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.NutriTab
import com.example.nutri.viewmodel.NutriViewModel
import com.example.ui.theme.Primary
import com.example.ui.theme.RunColors
import com.example.utils.AudioSynth

/**
 * Raiz isolada do modulo MAX NUTRI (Fase 1 + Fase 2 - 100% Offline).
 * Possui seletor superior integrado (MAX RUN | MAX GYM | MAX NUTRI) e barra inferior propria
 * com 5 abas: Hoje | Feira | Suplementos | Historico | Config.
 */
@Composable
fun NutriRootScreen(
    currentAppMode: AppMode,
    onAppModeSelected: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nutriViewModel: NutriViewModel = viewModel(
        factory = NutriViewModel.Factory(context.applicationContext)
    )
    val uiState by nutriViewModel.uiState.collectAsState()

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            nutriViewModel.clearStatusMessage()
        }
    }

    BackHandler(enabled = uiState.activeTab != NutriTab.TODAY) {
        nutriViewModel.selectTab(NutriTab.TODAY)
    }

    val navItems = listOf(
        Triple(NutriTab.TODAY, Icons.Default.RestaurantMenu, "Hoje"),
        Triple(NutriTab.SHOPPING, Icons.Default.ShoppingCart, "Feira"),
        Triple(NutriTab.SUPPLEMENTS, Icons.Default.Medication, "Suplem."),
        Triple(NutriTab.HISTORY, Icons.Default.History, "Historico"),
        Triple(NutriTab.CONFIG, Icons.Default.Settings, "Config")
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(NutriColors.Background)
            .testTag("nutri_root_screen"),
        containerColor = NutriColors.Background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NutriColors.Background)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    NutriHeaderModeToggle(
                        currentMode = currentAppMode,
                        onModeSelected = onAppModeSelected
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(NutriColors.SurfaceElevated)
                            .border(1.dp, NutriColors.Border, RoundedCornerShape(50.dp))
                            .clickable {
                                val next = if (uiState.activeProfileId == NutriProfileId.ESNAIDER) {
                                    NutriProfileId.ALYNE
                                } else {
                                    NutriProfileId.ESNAIDER
                                }
                                nutriViewModel.selectProfile(next)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("nutri_header_profile_pill"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Alternar perfil ativo",
                            tint = NutriColors.AccentBright,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = uiState.activeProfileId.displayName,
                            color = NutriColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = NutriColors.Border, thickness = 1.dp)
            }
        },
        bottomBar = {
            val oosCount = uiState.outOfStockIngredientIds.size
            NavigationBar(
                containerColor = NutriColors.BackgroundDeep,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("nutri_bottom_bar")
            ) {
                navItems.forEach { (tab, icon, label) ->
                    val selected = uiState.activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nutriViewModel.selectTab(tab) },
                        icon = {
                            if (tab == NutriTab.SHOPPING && oosCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = NutriColors.FatAmber,
                                            contentColor = Color.Black
                                        ) {
                                            Text(
                                                text = oosCount.toString(),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                ) {
                                    Icon(imageVector = icon, contentDescription = label)
                                }
                            } else {
                                Icon(imageVector = icon, contentDescription = label)
                            }
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black,
                            selectedTextColor = NutriColors.AccentBright,
                            indicatorColor = NutriColors.Accent,
                            unselectedIconColor = NutriColors.TextSecondary,
                            unselectedTextColor = NutriColors.TextSecondary
                        ),
                        modifier = Modifier.testTag("nutri_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.activeTab) {
                NutriTab.TODAY -> NutriTodayScreen(
                    uiState = uiState,
                    onToggleMealExpanded = nutriViewModel::toggleMealExpanded,
                    onToggleMealCompleted = nutriViewModel::toggleMealCompleted,
                    onSelectMealOption = nutriViewModel::selectMealOption,
                    onApplySubstitution = nutriViewModel::applyOfflineSubstitution,
                    onClearSubstitution = nutriViewModel::clearItemSubstitution,
                    onToggleSplitLunchRice = nutriViewModel::toggleSplitLunchRice,
                    onToggleAlyneCoffee = nutriViewModel::toggleAlyneSkimMilkCoffee,
                    onToggleWholeMilkOpen = nutriViewModel::setWholeMilkPowderOpen,
                    onSetRoutineOverride = nutriViewModel::setRoutineModeOverride,
                    onAddWater = nutriViewModel::addWater,
                    onUndoWater = nutriViewModel::undoLastWater,
                    onConfirmEatOut = nutriViewModel::confirmEatOutMeal,
                    onRemoveEatOutEntry = nutriViewModel::removeEatOutEntry,
                    onDismissRebalance = nutriViewModel::dismissRebalanceBanner,
                    onToggleOutOfStock = nutriViewModel::toggleOutOfStock,
                    onCopyWhatsAppSummary = {
                        val summary = nutriViewModel.buildWhatsAppSummaryText()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Resumo MAX NUTRI", summary))
                        Toast.makeText(context, "Resumo WhatsApp copiado!", Toast.LENGTH_SHORT).show()
                    }
                )
                NutriTab.SHOPPING -> NutriShoppingScreen(
                    uiState = uiState,
                    onSelectScope = nutriViewModel::setShoppingScope,
                    onSelectPeriodDays = nutriViewModel::setShoppingPeriodDays,
                    onSelectOptionMix = nutriViewModel::setShoppingOptionMix,
                    onToggleItemChecked = nutriViewModel::toggleShoppingItemChecked,
                    onToggleOutOfStock = nutriViewModel::toggleOutOfStock,
                    onClearChecked = nutriViewModel::clearCheckedShoppingItems,
                    onCopyWhatsAppList = {
                        val listText = nutriViewModel.buildWhatsAppShoppingText()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Lista de Feira MAX NUTRI", listText))
                        Toast.makeText(context, "Lista de Feira copiada para WhatsApp!", Toast.LENGTH_SHORT).show()
                    }
                )
                NutriTab.SUPPLEMENTS -> NutriSupplementsScreen(
                    uiState = uiState,
                    onToggleCompleted = nutriViewModel::toggleSupplementCompleted,
                    onAddSupplement = nutriViewModel::addSupplement,
                    onUpdateSupplement = nutriViewModel::updateSupplement,
                    onTogglePaused = nutriViewModel::toggleSupplementPaused,
                    onDeleteSupplement = nutriViewModel::deleteSupplement
                )
                NutriTab.HISTORY -> NutriHistoryScreen(
                    uiState = uiState,
                    onSelectSubTab = nutriViewModel::selectHistorySubTab,
                    onAddOrUpdateBioEntry = nutriViewModel::addOrUpdateBioEntry,
                    onDeleteBioEntry = nutriViewModel::deleteBioEntry,
                    onApplyRecalibration = nutriViewModel::applyBioRecalibrationProposal,
                    onDismissRecalibration = nutriViewModel::dismissBioRecalibrationProposal,
                    onResetCustomTargets = nutriViewModel::resetCustomTargetsToPlanDefault
                )
                NutriTab.CONFIG -> NutriConfigScreen(
                    uiState = uiState,
                    onSelectProfile = nutriViewModel::selectProfile,
                    onSetRoutineOverride = nutriViewModel::setRoutineModeOverride,
                    onSetWholeMilkOpen = nutriViewModel::setWholeMilkPowderOpen,
                    onToggleAlyneCoffee = nutriViewModel::toggleAlyneSkimMilkCoffee,
                    onToggleOutOfStock = nutriViewModel::toggleOutOfStock,
                    onExportJson = nutriViewModel::exportBackupJson,
                    onImportJson = nutriViewModel::importBackupJson,
                    onResetToday = nutriViewModel::resetToday
                )
            }
        }
    }
}

@Composable
private fun NutriHeaderModeToggle(
    currentMode: AppMode,
    onModeSelected: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRunning = currentMode == AppMode.RUNNING
    val isBodybuilding = currentMode == AppMode.BODYBUILDING
    val isNutrition = currentMode == AppMode.NUTRITION
    val nutriAccent = NutriColors.Accent

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50.dp))
            .background(RunColors.surface)
            .border(1.dp, RunColors.border, RoundedCornerShape(50.dp))
            .padding(2.dp)
            .testTag("app_mode_toggle")
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isRunning) RunColors.border else Color.Transparent)
                    .clickable {
                        if (!isRunning) {
                            AudioSynth.playTickSound()
                            onModeSelected(AppMode.RUNNING)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_running"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MAX RUN",
                    fontSize = 10.sp,
                    fontWeight = if (isRunning) FontWeight.Bold else FontWeight.Medium,
                    color = if (isRunning) RunColors.brandText else RunColors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isBodybuilding) RunColors.border else Color.Transparent)
                    .clickable {
                        if (!isBodybuilding) {
                            AudioSynth.playTickSound()
                            onModeSelected(AppMode.BODYBUILDING)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_bodybuilding"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MAX GYM",
                    fontSize = 10.sp,
                    fontWeight = if (isBodybuilding) FontWeight.Bold else FontWeight.Medium,
                    color = if (isBodybuilding) Primary else RunColors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (isNutrition) nutriAccent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable {
                        if (!isNutrition) {
                            AudioSynth.playTickSound()
                            onModeSelected(AppMode.NUTRITION)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
                    .testTag("toggle_mode_nutrition"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MAX NUTRI",
                    fontSize = 10.sp,
                    fontWeight = if (isNutrition) FontWeight.Bold else FontWeight.Medium,
                    color = if (isNutrition) nutriAccent else RunColors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}


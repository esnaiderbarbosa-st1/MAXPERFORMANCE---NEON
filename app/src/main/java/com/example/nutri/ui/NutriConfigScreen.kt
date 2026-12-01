package com.example.nutri.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nutri.data.NutriPlansCatalog
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.RoutineModeOverride
import com.example.nutri.viewmodel.NutriUiState

@Composable
fun NutriConfigScreen(
    uiState: NutriUiState,
    onSelectProfile: (NutriProfileId) -> Unit,
    onSetRoutineOverride: (RoutineModeOverride) -> Unit,
    onSetWholeMilkOpen: (Boolean) -> Unit,
    onToggleAlyneCoffee: (isBreakfast: Boolean, enabled: Boolean) -> Unit,
    onToggleOutOfStock: (String) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Result<Unit>,
    onResetToday: () -> Unit
) {
    val context = LocalContext.current
    var showResetConfirm by remember { mutableStateOf(false) }
    var showQuickStockModal by remember { mutableStateOf(false) }
    var backupDialogMode by remember { mutableStateOf<String?>(null) }
    var exportedJsonCache by remember { mutableStateOf("") }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val payload = onExportJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            }
        }.onSuccess {
            Toast.makeText(context, "Backup MAX NUTRI salvo com sucesso", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, "Erro ao salvar arquivo: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: ""
            onImportJson(raw).getOrThrow()
        }.onFailure { err ->
            Toast.makeText(context, "Falha ao importar: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nutri_config_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Seletor de Perfil Ativo
        item(key = "cfg_profile") {
            ConfigSectionCard(title = "PERFIL ATIVO") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NutriProfileId.values().forEach { profile ->
                        val selected = uiState.activeProfileId == profile
                        val targets = NutriPlansCatalog.targetsFor(profile)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) NutriColors.Accent.copy(alpha = 0.16f) else NutriColors.SurfaceMuted
                                )
                                .border(
                                    1.dp,
                                    if (selected) NutriColors.Accent else NutriColors.Border,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectProfile(profile) }
                                .padding(12.dp)
                                .testTag("btn_select_profile_${profile.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (selected) NutriColors.AccentBright else NutriColors.TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    color = NutriColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${targets.calories} kcal | ${targets.proteinG.toInt()}g P | ${targets.carbsG.toInt()}g C | ${targets.fatG.toInt()}g G | ${targets.waterMl} ml",
                                    color = NutriColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (selected) {
                                Text(
                                    text = "ATIVO",
                                    color = NutriColors.AccentBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Chaves da Dieta (especificas do perfil ativo)
        item(key = "cfg_diet_switches") {
            ConfigSectionCard(title = "CHAVES DA DIETA (${uiState.activeProfileId.displayName.uppercase()})") {
                if (uiState.activeProfileId == NutriProfileId.ESNAIDER) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Rotina de refeicoes (Trabalho vs. Fim de Semana)",
                            color = NutriColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RoutineModeOverride.values().forEach { mode ->
                                val selected = uiState.profileConfig.routineModeOverride == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) NutriColors.MaxBlue.copy(alpha = 0.16f) else NutriColors.SurfaceMuted
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) NutriColors.MaxBlue else NutriColors.Border,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSetRoutineOverride(mode) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("cfg_routine_${mode.name.lowercase()}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) NutriColors.MaxCyan else NutriColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (selected) {
                                        Text(
                                            text = "SELECIONADO",
                                            color = NutriColors.MaxCyan,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NutriColors.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (uiState.profileConfig.wholeMilkPowderOpen) NutriColors.FatAmber else NutriColors.Border,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Leite em Po Integral aberto",
                                    color = NutriColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Desconta automaticamente gordura/calorias em mucarela e pasta de amendoim.",
                                    color = NutriColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = uiState.profileConfig.wholeMilkPowderOpen,
                                onCheckedChange = onSetWholeMilkOpen,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = NutriColors.FatAmber
                                ),
                                modifier = Modifier.testTag("switch_whole_milk_config")
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AlyneCoffeeConfigRow(
                            title = "Cafe da Manha c/ 20g Leite em Po Desnatado",
                            subtitle = "Aplica reducao proporcional de cuscuz, aveia ou pao",
                            checked = uiState.todayLog.alyneBreakfastSkimMilkCoffee,
                            onCheckedChange = { onToggleAlyneCoffee(true, it) },
                            testTag = "cfg_switch_alyne_breakfast_coffee"
                        )
                        AlyneCoffeeConfigRow(
                            title = "Jantar c/ 20g Leite em Po Desnatado",
                            subtitle = "Aplica reducao proporcional de pao ou cuscuz no jantar",
                            checked = uiState.todayLog.alyneDinnerSkimMilkCoffee,
                            onCheckedChange = { onToggleAlyneCoffee(false, it) },
                            testTag = "cfg_switch_alyne_dinner_coffee"
                        )
                    }
                }
            }
        }

        // 3. Controle Sem Estoque (Atalho Config)
        item(key = "cfg_out_of_stock") {
            val oosCount = uiState.outOfStockIngredientIds.size
            ConfigSectionCard(title = "CONTROLE DE ESTOQUE DA CASA") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (oosCount > 0) {
                            "$oosCount ingrediente(s) marcado(s) como Sem Estoque. Eles ficam sinalizados no cardapio e no topo da Lista de Feira."
                        } else {
                            "Nenhum ingrediente em falta no momento. Marque itens em falta para priorizar alternativas na aba Hoje."
                        },
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = { showQuickStockModal = true },
                        border = BorderStroke(
                            1.dp,
                            if (oosCount > 0) NutriColors.FatAmber else NutriColors.Border
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_config_manage_stock")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = "Gerenciar Sem Estoque",
                            tint = if (oosCount > 0) NutriColors.FatAmber else NutriColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "GERENCIAR SEM ESTOQUE ($oosCount)",
                            color = if (oosCount > 0) NutriColors.FatAmber else NutriColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        // 4. Backup Local JSON (Exportar / Importar)
        item(key = "cfg_backup") {
            ConfigSectionCard(title = "BACKUP LOCAL OFFLINE (JSON)") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Os dados do MAX NUTRI ficam gravados em max_nutri_state.json (100% offline, isolado do Room).",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                exportFileLauncher.launch("max_nutri_backup_${uiState.todayDateKey}.json")
                            },
                            border = BorderStroke(1.dp, NutriColors.Accent.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_export_backup_file")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = NutriColors.AccentBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salvar Arquivo", color = NutriColors.AccentBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            border = BorderStroke(1.dp, NutriColors.MaxBlue.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_import_backup_file")
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = NutriColors.MaxCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir Arquivo", color = NutriColors.MaxCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                exportedJsonCache = onExportJson()
                                backupDialogMode = "EXPORT"
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_export_backup_text")
                        ) {
                            Text("Copiar JSON", color = NutriColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                exportedJsonCache = ""
                                backupDialogMode = "IMPORT"
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_import_backup_text")
                        ) {
                            Text("Colar JSON", color = NutriColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. Resetar Dia Atual
        item(key = "cfg_reset_today") {
            ConfigSectionCard(title = "REINICIAR DIA ATUAL") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Limpa checks de refeicoes, agua, substituicoes, self-service e suplementos marcados hoje para ${uiState.activeProfileId.displayName}. O historico de dias anteriores permanece preservado.",
                        color = NutriColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        border = BorderStroke(1.dp, NutriColors.Danger.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_reset_today")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Resetar dia atual",
                            tint = NutriColors.Danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "RESETAR DIA ATUAL",
                            color = NutriColors.Danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }

    if (showQuickStockModal) {
        QuickOutOfStockModal(
            outOfStockIngredientIds = uiState.outOfStockIngredientIds,
            onToggleOutOfStock = onToggleOutOfStock,
            onDismiss = { showQuickStockModal = false }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = NutriColors.Surface,
            title = {
                Text(
                    text = "Resetar o dia de hoje?",
                    color = NutriColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "Todas as refeicoes marcadas, agua e substituicoes de hoje para ${uiState.activeProfileId.displayName} serao zeradas.",
                    color = NutriColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetToday()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NutriColors.Danger),
                    modifier = Modifier.testTag("btn_confirm_reset_today")
                ) {
                    Text("RESETAR", color = Color.White, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("CANCELAR", color = NutriColors.TextSecondary)
                }
            }
        )
    }

    backupDialogMode?.let { mode ->
        BackupJsonPasteDialog(
            isExportMode = mode == "EXPORT",
            initialJson = exportedJsonCache,
            onCopyExport = { json ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("MAX NUTRI Backup JSON", json))
                Toast.makeText(context, "JSON copiado para a area de transferencia", Toast.LENGTH_SHORT).show()
                backupDialogMode = null
            },
            onImportJson = { raw ->
                val res = onImportJson(raw)
                if (res.isSuccess) {
                    backupDialogMode = null
                }
            },
            onDismiss = { backupDialogMode = null }
        )
    }
}

@Composable
private fun AlyneCoffeeConfigRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NutriColors.SurfaceMuted)
            .border(1.dp, if (checked) NutriColors.Accent else NutriColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = NutriColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = NutriColors.TextSecondary,
                fontSize = 11.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = NutriColors.Accent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ConfigSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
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
            Text(
                text = title,
                color = NutriColors.AccentBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
            content()
        }
    }
}

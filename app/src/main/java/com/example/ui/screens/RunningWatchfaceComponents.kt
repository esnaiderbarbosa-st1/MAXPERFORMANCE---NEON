package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RunHudFaceStyle
import com.example.utils.AudioSynth
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

/**
 * Componente de Dígitos Rolantes estilo Hodômetro Clássico Anos 90 (`ODOMETER_90S`).
 * - Quebra a string caractere por caractere (`text.forEachIndexed`).
 * - Separadores fixos (`:`, `'`, `"`, `.`, `,`, `k`, `m`) são renderizados estaticamente sem animar.
 * - Cada dígito numérico (`0..9`) é envolvido em um cilindro individual sutil (`#11151E`, `RoundedCornerShape(4.dp)`)
 *   com borda e sombra interna vertical simulando o tambor mecânico, girando verticalmente via `AnimatedContent`
 *   apenas quando aquele dígito específico muda.
 */
@Composable
fun OdometerRollingText(
    text: String,
    fontSize: TextUnit,
    digitColor: Color = Color.White,
    separatorColor: Color = digitColor.copy(alpha = 0.78f),
    drumBgColor: Color = Color(0xFF11151E),
    drumBorderColor: Color = Color(0xFF262F42),
    isCompactDrum: Boolean = false,
    modifier: Modifier = Modifier
) {
    val hPad = if (isCompactDrum) 3.dp else 5.dp
    val vPad = if (isCompactDrum) 1.dp else 2.dp

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompactDrum) 1.5.dp else 2.5.dp)
    ) {
        text.forEachIndexed { charIndex, ch ->
            key(charIndex) {
                if (ch.isDigit()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(drumBgColor)
                            .border(0.75.dp, drumBorderColor, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = ch,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                                ) { height -> height } + fadeIn(animationSpec = tween(220))) togetherWith
                                    (slideOutVertically(
                                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                                    ) { height -> -height } + fadeOut(animationSpec = tween(220)))
                            },
                            label = "odometer_digit_$charIndex"
                        ) { targetDigit ->
                            Text(
                                text = targetDigit.toString(),
                                color = digitColor,
                                fontSize = fontSize,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = hPad, vertical = vPad)
                            )
                        }

                        // Sombra interna superior e inferior simulando a curvatura do tambor mecânico
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.52f),
                                        0.22f to Color.Transparent,
                                        0.78f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.56f)
                                    )
                                )
                        )
                    }
                } else {
                    val isUnitLetter = ch.isLetter()
                    Text(
                        text = ch.toString(),
                        color = if (isUnitLetter) separatorColor.copy(alpha = 0.85f) else separatorColor,
                        fontSize = if (isUnitLetter) (fontSize.value * 0.56f).sp else (fontSize.value * 0.82f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = if (ch == ' ') 1.dp else 0.5.dp)
                    )
                }
            }
        }
    }
}

/**
 * Renderizador unificado das métricas principais do HUD de Corrida conforme o `RunHudFaceStyle` selecionado:
 * - `CLEAN_PRO`: Tipografia monoespaçada moderna de alta precisão e troca instantânea.
 * - `ODOMETER_90S`: Tambores mecânicos individuais com giro vertical (`OdometerRollingText`).
 * - `RETRO_CHRONO`: Estética de cronógrafo digital LCD esportivo dos anos 90 em verde-fósforo (#00E676) / âmbar (#FFD600) sobre matriz escura emoldurada.
 */
@Composable
fun RunHudStyledMetricValue(
    text: String,
    faceStyle: RunHudFaceStyle,
    fontSize: TextUnit,
    defaultColor: Color,
    retroColor: Color = Color(0xFF00E676),
    isPrimaryChrono: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Proteção do Cronômetro Gigante do HUD: evita que o aumento de escala de fonte ("A+") estoure os dígitos na tela
    val currentFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val effectiveFontSize = if (isPrimaryChrono && currentFontScale > 1.02f) {
        val maxVisualSp = if (text.length >= 7) 56f else 66f
        val clampedSp = (maxVisualSp / currentFontScale).coerceAtMost(fontSize.value)
        clampedSp.sp
    } else {
        fontSize
    }

    when (faceStyle) {
        RunHudFaceStyle.CLEAN_PRO -> {
            Text(
                text = text,
                color = defaultColor,
                fontSize = effectiveFontSize,
                fontWeight = FontWeight.Black,
                fontFamily = if (isPrimaryChrono) FontFamily.Monospace else FontFamily.Default,
                maxLines = 1,
                softWrap = false,
                modifier = modifier
            )
        }
        RunHudFaceStyle.ODOMETER_90S -> {
            OdometerRollingText(
                text = text,
                fontSize = if (isPrimaryChrono) (effectiveFontSize.value * 0.86f).sp else (effectiveFontSize.value * 0.84f).sp,
                digitColor = defaultColor,
                isCompactDrum = !isPrimaryChrono,
                modifier = modifier
            )
        }
        RunHudFaceStyle.RETRO_CHRONO -> {
            Surface(
                color = Color(0xFF08100C),
                shape = RoundedCornerShape(if (isPrimaryChrono) 12.dp else 8.dp),
                border = BorderStroke(
                    width = if (isPrimaryChrono) 1.5.dp else 1.dp,
                    color = retroColor.copy(alpha = 0.48f)
                ),
                modifier = modifier
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF0D1913),
                                    Color(0xFF070E0A),
                                    Color(0xFF0D1913)
                                )
                            )
                        )
                        .padding(
                            horizontal = if (isPrimaryChrono) 14.dp else 10.dp,
                            vertical = if (isPrimaryChrono) 6.dp else 4.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Camada fantasma sutil de matriz LCD 88:88 ao fundo
                    val ghostLcd = remember(text) {
                        text.map { if (it.isDigit()) '8' else it }.joinToString("")
                    }
                    Text(
                        text = ghostLcd,
                        color = retroColor.copy(alpha = 0.08f),
                        fontSize = if (isPrimaryChrono) (effectiveFontSize.value * 0.88f).sp else (effectiveFontSize.value * 0.84f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = text,
                        color = retroColor,
                        fontSize = if (isPrimaryChrono) (effectiveFontSize.value * 0.88f).sp else (effectiveFontSize.value * 0.84f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Card Seletor "Estilo do Mostrador de Corrida (HUD Face)" para a aba Perfil / Configurações.
 * Mantém a Home e o HUD de corrida 100% limpos (zero botões extras no HUD) e exibe mini-previews
 * interativos das 3 opções (`CLEAN_PRO`, `ODOMETER_90S`, `RETRO_CHRONO`).
 */
@Composable
fun RunHudWatchfaceSelectorCard(
    selectedStyle: RunHudFaceStyle,
    onSelectStyle: (RunHudFaceStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    // Ticker suave para demonstrar os tambores do hodômetro girando ao vivo no mini-preview
    var demoSeconds by remember { mutableIntStateOf(436) } // 07:16
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1200L)
            demoSeconds = (demoSeconds + 1) % 3600
        }
    }
    val demoTimerText = remember(demoSeconds) {
        val m = demoSeconds / 60
        val s = demoSeconds % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_run_hud_watchface_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
        border = BorderStroke(1.dp, Color(0xFF262B38))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(16.dp)
                            .background(Color(0xFF00E5FF), RoundedCornerShape(2.dp))
                    )
                    Text(
                        text = "ESTILO DO MOSTRADOR DE CORRIDA (HUD FACE)",
                        color = Color(0xFFF8FAFC),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = (-0.3).sp
                    )
                }
                Text(
                    text = "MAX RUN",
                    color = Color(0xFF00E5FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Personalize o visual do cronômetro, distância e pace durante a corrida:",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RunHudFaceStyle.entries.forEach { styleOption ->
                    val isSelected = styleOption == selectedStyle
                    val borderColor = when {
                        !isSelected -> Color(0xFF262B38)
                        styleOption == RunHudFaceStyle.RETRO_CHRONO -> Color(0xFF00E676)
                        else -> Color(0xFF00E5FF)
                    }
                    val bgColor = when {
                        !isSelected -> Color(0xFF10131A)
                        styleOption == RunHudFaceStyle.RETRO_CHRONO -> Color(0xFF00E676).copy(alpha = 0.08f)
                        else -> Color(0xFF00B0FF).copy(alpha = 0.10f)
                    }

                    Surface(
                        onClick = {
                            AudioSynth.playTickSound()
                            onSelectStyle(styleOption)
                        },
                        color = bgColor,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hud_face_option_${styleOption.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = borderColor,
                                            unselectedColor = Color(0xFF64748B)
                                        ),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = styleOption.displayTitle,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = styleOption.subtitle,
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }

                            // Mini-Preview Visual Ao Vivo de cada Estilo
                            Box(
                                contentAlignment = Alignment.Center
                            ) {
                                when (styleOption) {
                                    RunHudFaceStyle.CLEAN_PRO -> {
                                        Surface(
                                            color = Color(0xFF0D0F14),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFF232A38))
                                        ) {
                                            Text(
                                                text = demoTimerText,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Black,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    RunHudFaceStyle.ODOMETER_90S -> {
                                        OdometerRollingText(
                                            text = demoTimerText,
                                            fontSize = 14.sp,
                                            digitColor = Color(0xFF00E5FF),
                                            isCompactDrum = true
                                        )
                                    }
                                    RunHudFaceStyle.RETRO_CHRONO -> {
                                        RunHudStyledMetricValue(
                                            text = demoTimerText,
                                            faceStyle = RunHudFaceStyle.RETRO_CHRONO,
                                            fontSize = 15.sp,
                                            defaultColor = Color(0xFF00E676),
                                            retroColor = Color(0xFF00E676),
                                            isPrimaryChrono = false
                                        )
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

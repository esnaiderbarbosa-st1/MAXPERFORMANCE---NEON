package com.example.nutri.ui

import androidx.compose.ui.graphics.Color

/**
 * Paleta dark-mode isolada do MAX NUTRI, alinhada ao sistema visual MAX Performance
 * (#0D0F14 fundo neutro profundo, #161922 superficies, #262B38 bordas) com acento
 * Esmeralda (#10B981) para identidade nutricional e Ambar (#F59E0B) para alerta de gordura >= 80%.
 */
object NutriColors {
    val Background = Color(0xFF0D0F14)
    val BackgroundDeep = Color(0xFF0A0C10)
    val Surface = Color(0xFF161922)
    val SurfaceElevated = Color(0xFF1D2230)
    val SurfaceMuted = Color(0xFF12151E)
    val Border = Color(0xFF262B38)
    val BorderActive = Color(0xFF10B981)

    val Accent = Color(0xFF10B981)          // Emerald principal MAX NUTRI
    val AccentBright = Color(0xFF34D399)    // Emerald iluminado
    val MaxBlue = Color(0xFF00B0FF)         // Azul MAX Performance
    val MaxCyan = Color(0xFF00E5FF)         // Ciano MAX Performance

    val Protein = Color(0xFF00B0FF)         // Azul proteina
    val Carbs = Color(0xFF38BDF8)           // Azul claro carboidrato
    val FatNormal = Color(0xFF94A3B8)       // Slate gordura normal
    val FatAmber = Color(0xFFF59E0B)        // Ambar alerta >= 80% gordura
    val FatAmberBg = Color(0x26F59E0B)      // Fundo translúcido ambar
    val Water = Color(0xFF00E5FF)           // Ciano hidratacao
    val Success = Color(0xFF10B981)         // Check verde
    val Danger = Color(0xFFEF4444)          // Vermelho acoes destrutivas

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

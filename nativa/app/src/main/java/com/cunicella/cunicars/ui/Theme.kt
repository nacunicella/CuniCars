package com.cunicella.cunicars.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** Colores de estado que Material no trae: en turno, en pausa. Los mismos del prototipo. */
data class StateColors(val on: Color, val onBg: Color, val warn: Color, val warnBg: Color, val muted: Color)

private val DarkStates = StateColors(Color(0xFF4FCB98), Color(0xFF123327), Color(0xFFF2A54E), Color(0xFF382813), Color(0xFF94A1B3))

val LocalStateColors = staticCompositionLocalOf { DarkStates }

val Mono = FontFamily.Monospace

private val Dark = darkColorScheme(
    primary = Color(0xFF86A0FF), onPrimary = Color(0xFF0A1024), primaryContainer = Color(0xFF1F2A4D),
    onPrimaryContainer = Color(0xFFDCE3FB),
    background = Color(0xFF0D1219), onBackground = Color(0xFFE6EBF2),
    surface = Color(0xFF151C26), onSurface = Color(0xFFE6EBF2),
    surfaceVariant = Color(0xFF1E2733), onSurfaceVariant = Color(0xFF94A1B3),
    outline = Color(0xFF29333F), outlineVariant = Color(0xFF29333F), error = Color(0xFFFF8075),
)

/** La app es siempre oscura, también si el teléfono está en modo claro. */
@Composable
fun CuniTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStateColors provides DarkStates) {
        MaterialTheme(colorScheme = Dark) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                content = content,
            )
        }
    }
}

/** Color de texto y de fondo para cada tono de estado del núcleo. */
@Composable
fun com.cunicella.cunicars.core.Tone.fg(): Color {
    val sc = LocalStateColors.current
    return when (this) {
        com.cunicella.cunicars.core.Tone.ON -> sc.on
        com.cunicella.cunicars.core.Tone.PRI -> MaterialTheme.colorScheme.primary
        com.cunicella.cunicars.core.Tone.WARN -> sc.warn
        com.cunicella.cunicars.core.Tone.ERR -> MaterialTheme.colorScheme.error
        com.cunicella.cunicars.core.Tone.MUTED -> sc.muted
    }
}

@Composable
fun com.cunicella.cunicars.core.Tone.bg(): Color {
    val sc = LocalStateColors.current
    return when (this) {
        com.cunicella.cunicars.core.Tone.ON -> sc.onBg
        com.cunicella.cunicars.core.Tone.PRI -> MaterialTheme.colorScheme.primaryContainer
        com.cunicella.cunicars.core.Tone.WARN -> sc.warnBg
        com.cunicella.cunicars.core.Tone.ERR -> Color(0xFF3A1A18)
        com.cunicella.cunicars.core.Tone.MUTED -> MaterialTheme.colorScheme.surfaceVariant
    }
}

/** Los mismos colores en ARGB para dibujar en el mapa (fuera de Compose). */
fun com.cunicella.cunicars.core.Tone.argb(): Int = when (this) {
    com.cunicella.cunicars.core.Tone.ON -> 0xFF4FCB98.toInt()
    com.cunicella.cunicars.core.Tone.PRI -> 0xFF86A0FF.toInt()
    com.cunicella.cunicars.core.Tone.WARN -> 0xFFF2A54E.toInt()
    com.cunicella.cunicars.core.Tone.ERR -> 0xFFFF8075.toInt()
    com.cunicella.cunicars.core.Tone.MUTED -> 0xFF94A1B3.toInt()
}

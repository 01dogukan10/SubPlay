package subplay.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import subplay.Ayarlar

data class Vurgu(val ad: String, val renk: Color)

val VURGULAR = listOf(
    Vurgu("Mor", Color(0xFF8B5CF6)),
    Vurgu("Yeşil", Color(0xFF1DB954)),
    Vurgu("Turuncu", Color(0xFFFF7A1A)),
    Vurgu("Mavi", Color(0xFF3B82F6)),
    Vurgu("Pembe", Color(0xFFEC4899)),
    Vurgu("Kırmızı", Color(0xFFEF4444)),
    Vurgu("Turkuaz", Color(0xFF14B8A6)),
    Vurgu("Sarı", Color(0xFFFACC15)),
)

@Composable
fun SubPlayTema(icerik: @Composable () -> Unit) {
    val v by Ayarlar.vurgu.collectAsState()
    val accent = VURGULAR.getOrElse(v) { VURGULAR[0] }.renk
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val bg = Color(0xFF0D0D10); val sf = Color(0xFF151518); val sv = Color(0xFF222228)
    val renkler = darkColorScheme(
        primary = accent, onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.28f).compositeOver(sf), onPrimaryContainer = Color.White,
        secondary = accent, onSecondary = onAccent,
        secondaryContainer = accent.copy(alpha = 0.20f).compositeOver(sf), onSecondaryContainer = Color.White,
        tertiary = accent,
        background = bg, onBackground = Color(0xFFEDEDF2),
        surface = sf, onSurface = Color(0xFFEDEDF2),
        surfaceVariant = sv, onSurfaceVariant = Color(0xFFA9A9B4),
        surfaceContainer = Color(0xFF1A1A1F), surfaceContainerHigh = Color(0xFF202026), surfaceContainerHighest = Color(0xFF2A2A31),
        surfaceContainerLow = Color(0xFF131316), surfaceContainerLowest = Color(0xFF0A0A0C),
        outline = Color(0xFF3A3A44), outlineVariant = Color(0xFF2A2A32),
    )
    MaterialTheme(colorScheme = renkler, typography = Typography()) {
        // Sağ tık menüleri de koyu temada olsun
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.LocalContextMenuRepresentation provides androidx.compose.foundation.DarkDefaultContextMenuRepresentation,
        ) { icerik() }
    }
}

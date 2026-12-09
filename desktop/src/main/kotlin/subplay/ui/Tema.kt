package subplay.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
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

val LocalNeon = staticCompositionLocalOf { false }

/** Vurgu renginin tonunu kaydırarak neon geçişler için ikinci renk. */
private fun esRenk(c: Color): Color {
    val a = c.toArgb()
    val hsb = java.awt.Color.RGBtoHSB((a shr 16) and 255, (a shr 8) and 255, a and 255, null)
    val h = (hsb[0] + 70f / 360f) % 1f
    return Color(java.awt.Color.HSBtoRGB(h, hsb[1].coerceAtLeast(0.6f), hsb[2].coerceAtLeast(0.85f)) or (0xFF shl 24))
}

@Composable
fun SubPlayTema(icerik: @Composable () -> Unit) {
    val v by Ayarlar.vurgu.collectAsState()
    val neon by Ayarlar.neon.collectAsState()
    val siyah by Ayarlar.siyah.collectAsState()
    val accent = VURGULAR.getOrElse(v) { VURGULAR[0] }.renk
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    // Tam siyah: arka plan saf siyah (AMOLED). Neon: morumsu koyu yüzeyler ve renkli geçişler.
    val bg = when { siyah -> Color.Black; neon -> Color(0xFF0A0718); else -> Color(0xFF0D0D10) }
    val sf = when { siyah && neon -> Color(0xFF07040F); siyah -> Color(0xFF080808); neon -> Color(0xFF120D26); else -> Color(0xFF151518) }
    val sv = when { siyah && neon -> Color(0xFF17112E); siyah -> Color(0xFF161616); neon -> Color(0xFF231B44); else -> Color(0xFF222228) }
    val kap = when { siyah && neon -> Color(0xFF0B0717); siyah -> Color(0xFF0C0C0C); neon -> Color(0xFF16102E); else -> Color(0xFF1A1A1F) }
    val renkler = darkColorScheme(
        primary = accent, onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.28f).compositeOver(sf), onPrimaryContainer = Color.White,
        secondary = accent, onSecondary = onAccent,
        secondaryContainer = accent.copy(alpha = 0.20f).compositeOver(sf), onSecondaryContainer = Color.White,
        tertiary = esRenk(accent), onTertiary = Color.Black,
        background = bg, onBackground = Color(0xFFEDEDF2),
        surface = sf, onSurface = Color(0xFFEDEDF2),
        surfaceVariant = sv, onSurfaceVariant = Color(0xFFA9A9B4),
        surfaceContainer = kap, surfaceContainerHigh = sv.copy(alpha = 0.7f).compositeOver(kap), surfaceContainerHighest = sv,
        surfaceContainerLow = if (siyah) Color(0xFF050505) else sf.copy(alpha = 0.6f).compositeOver(bg),
        surfaceContainerLowest = if (siyah) Color.Black else Color(0xFF0A0A0C),
        outline = if (neon) Color(0xFF4A3D80) else Color(0xFF3A3A44), outlineVariant = if (neon) Color(0xFF2C2350) else Color(0xFF2A2A32),
    )
    MaterialTheme(colorScheme = renkler, typography = Typography()) {
        CompositionLocalProvider(
            androidx.compose.foundation.LocalContextMenuRepresentation provides androidx.compose.foundation.DarkDefaultContextMenuRepresentation,
            LocalNeon provides neon,
        ) { icerik() }
    }
}

/** Sayfa arka planı: neon açıksa renkli geçiş. */
@Composable
fun sayfaArkaPlani(): Brush {
    val c = MaterialTheme.colorScheme
    return if (LocalNeon.current) Brush.verticalGradient(listOf(
        c.primary.copy(alpha = 0.20f).compositeOver(c.surfaceContainerLow), c.surfaceContainerLow, c.surfaceContainerLow,
        c.tertiary.copy(alpha = 0.12f).compositeOver(c.surfaceContainerLow),
    )) else SolidColor(c.surfaceContainerLow)
}

@Composable
fun neonKenar(): Brush = Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))

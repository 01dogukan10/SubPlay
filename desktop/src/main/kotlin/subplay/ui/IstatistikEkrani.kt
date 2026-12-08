package subplay.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import subplay.Istatistik
import subplay.Kutuphane
import subplay.Oynatici
import java.text.SimpleDateFormat
import java.util.Date

private fun saatYaz(ms: Long): String {
    val dk = ms / 60_000
    return if (dk >= 60) "${dk / 60} sa ${dk % 60} dk" else "$dk dk"
}

@Composable
fun IstatistikEkrani() {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val surum by Istatistik.surum.collectAsState()
    var gun by remember { mutableStateOf(30) }
    val oz = remember(sarkilar, surum, gun) { Istatistik.ozet(sarkilar, gun) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BaslikSatiri("İstatistikler", "Bu bilgisayarda ve eşitlenen telefonda dinlediklerin")
        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "7 gün", 30 to "30 gün", 365 to "1 yıl", 0 to "Tüm zamanlar").forEach { (g, ad) -> FilterChip(gun == g, { gun = g }, label = { Text(ad) }) }
        }
        Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kutucuk("Dinleme süresi", saatYaz(oz.toplamMs), Modifier.weight(1f))
            Kutucuk("Dinleme", "${oz.dinlemeSayisi}", Modifier.weight(1f))
            Kutucuk("Farklı şarkı", "${oz.farkliSarki}", Modifier.weight(1f))
        }
        if (oz.gunlukDk.isNotEmpty()) {
            Text("Günlük dakika", Modifier.padding(horizontal = 24.dp), fontWeight = FontWeight.SemiBold)
            val renk = MaterialTheme.colorScheme.primary
            val en = (oz.gunlukDk.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 24.dp, vertical = 8.dp)) {
                val n = oz.gunlukDk.size
                val w = size.width / n
                oz.gunlukDk.forEachIndexed { i, (_, dk) ->
                    val h = size.height * dk / en
                    drawRoundRect(renk.copy(alpha = if (dk > 0) 0.9f else 0.2f), Offset(i * w + w * 0.15f, size.height - h.coerceAtLeast(2f)),
                        Size(w * 0.7f, h.coerceAtLeast(2f)), CornerRadius(4f, 4f))
                }
            }
            val b = SimpleDateFormat("d MMM", subplay.TR)
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text(b.format(Date(oz.gunlukDk.first().first)), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text("Bugün", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) {
                Text("En çok dinlenen şarkılar", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                if (oz.enCokSarkilar.isEmpty()) Text("Henüz yok", color = MaterialTheme.colorScheme.onSurfaceVariant)
                oz.enCokSarkilar.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        KapakResmi(Kutuphane.kapak(s.track), 40.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(s.track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.track.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${s.kez} kez", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (oz.enCokSarkilar.isNotEmpty()) androidx.compose.material3.TextButton({ Oynatici.sarkilariCal(oz.enCokSarkilar.map { it.track }) }) { Text("Hepsini çal") }
            }
            Column(Modifier.weight(1f)) {
                Text("En çok dinlenen sanatçılar", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                if (oz.enCokSanatcilar.isEmpty()) Text("Henüz yok", color = MaterialTheme.colorScheme.onSurfaceVariant)
                oz.enCokSanatcilar.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(s.ad, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(saatYaz(s.ms), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Kutucuk(baslik: String, deger: String, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(18.dp)) {
        Column {
            Text(baslik, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(deger, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
}

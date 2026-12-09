package subplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import subplay.AramaSonucu
import subplay.Ayarlar
import subplay.Kutuphane
import subplay.Oynatici
import subplay.Tur
import subplay.Ytdlp
import subplay.sureYaz

object EkleDurumu {
    var metin by mutableStateOf("")
    var sonuclar by mutableStateOf<List<AramaSonucu>>(emptyList())
    var araniyor by mutableStateOf(false)
    var hata by mutableStateOf<String?>(null)
    var odak by mutableStateOf(0)
    /** Başka bir ekrandan "YouTube'da ara" denince artar. */
    var otomatikAra by mutableStateOf(0)
}

private fun linkMi(s: String) = s.trim().let { it.startsWith("http") || it.contains("youtu") || it.contains("spotify") }

@Composable
fun EkleEkrani() {
    val kapsam = rememberCoroutineScope()
    val gorevler by Kutuphane.gorevler.collectAsState()
    val ytDurum by Ytdlp.durum.collectAsState()
    val indir by Ayarlar.indirerekEkle.collectAsState()
    val simdi by Oynatici.simdi.collectAsState()
    val sarkilar by Kutuphane.tracks.collectAsState()
    var is_ by remember { mutableStateOf<Job?>(null) }
    val fr = remember { FocusRequester() }
    val d = EkleDurumu
    LaunchedEffect(d.odak) { runCatching { fr.requestFocus() } }

    fun git() {
        val m = d.metin.trim()
        if (m.isBlank()) return
        if (linkMi(m)) {
            Kutuphane.ekle(m, indir)
            Mesajlar.goster(if (indir) "İndiriliyor…" else "Ekleniyor…")
            d.metin = ""
            return
        }
        is_?.cancel()
        d.araniyor = true; d.hata = null
        is_ = kapsam.launch {
            try { d.sonuclar = Kutuphane.ara(m) } catch (e: Exception) { d.hata = e.message ?: "Arama başarısız" } finally { d.araniyor = false }
        }
    }

    LaunchedEffect(d.otomatikAra) { if (d.otomatikAra > 0 && d.metin.isNotBlank()) git() }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BaslikSatiri("Ekle", "YouTube'da ara ya da YouTube / Spotify linki yapıştır (şarkı, albüm, liste)")
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(d.metin, { d.metin = it }, Modifier.weight(1f).focusRequester(fr).onPreviewKeyEvent {
                    if (it.key == Key.Enter && it.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) { git(); true } else false
                }, singleLine = true, placeholder = { Text("Şarkı adı, sanatçı ya da link…") },
                    shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(10.dp))
                Button(::git, Modifier.height(52.dp), enabled = d.metin.isNotBlank()) { Text(if (linkMi(d.metin)) "Ekle" else "Ara") }
            }
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(indir, { Ayarlar.indirerekEkle.value = it })
                Text("Eklerken bilgisayara da indir", style = MaterialTheme.typography.bodyMedium)
                Text("  (kapalıysa çalınca internetten gelir)", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.padding(horizontal = 16.dp)) {
                TextButton({ Diyalog.goster { TopluEkleDiyalogu() } }) { Text("Elimde liste var: toplu ekle") }
                TextButton({ val f = dosyalarSec("Ses dosyası ya da klasör seç"); if (f.isNotEmpty()) Kutuphane.dosyalariEkle(f) }) { Text("Bilgisayardan dosya ekle") }
            }
            if (ytDurum.isNotBlank()) Text(ytDurum, Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.primary)
        }
        if (gorevler.isNotEmpty()) {
            item { Text("Süren işler", Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold) }
            items(gorevler, key = { "g" + it.id }) { g ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(g.ad, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        if (g.hata != null) Text(g.hata, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        else if (g.ilerleme != null) LinearProgressIndicator({ g.ilerleme ?: 0f }, Modifier.fillMaxWidth().padding(top = 4.dp))
                        else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                    if (g.hata != null) IconButton({ Kutuphane.gorevTekrar(g.id) }) { Icon(Icons.Default.Refresh, "Tekrar dene") }
                    IconButton({ Kutuphane.gorevKaldir(g.id) }) { Icon(Icons.Default.Close, "Kapat") }
                }
            }
        }
        if (d.araniyor) item { Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() } }
        d.hata?.let { h -> item { Text(h, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error) } }
        if (d.sonuclar.isNotEmpty() && !d.araniyor) {
            item { Text("Sonuçlar", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold) }
            items(d.sonuclar, key = { "s" + it.id }) { r ->
                val varOlan = sarkilar.find { it.videoId == r.id }
                val caliyor = simdi?.videoId == r.id
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 3.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (caliyor) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    KapakResmi("https://i.ytimg.com/vi/${r.id}/mqdefault.jpg", 56.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text(listOfNotNull(r.channel.ifBlank { null }, r.duration.takeIf { it > 0 }?.let { sureYaz(it * 1000) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    IconButton({
                        if (varOlan != null) Oynatici.sarkilariCal(listOf(varOlan))
                        else {
                            // Arama sonuçlarını önizleme sırası olarak çal (indirmeden)
                            val ogeler = d.sonuclar.map { Oynatici.onizlemeOgesi(it) }
                            Oynatici.cal(ogeler, d.sonuclar.indexOf(r), karisik = false)
                        }
                    }) { Icon(Icons.Default.PlayArrow, "Dinle") }
                    if (varOlan != null) {
                        Icon(Icons.Default.Check, "Kütüphanede", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp))
                        if (!varOlan.indirildi) IconButton({ Kutuphane.sarkiyiIndir(varOlan) }) { Icon(Icons.Default.Download, "İndir") }
                    } else {
                        IconButton({ Kutuphane.aramaSonucuEkle(r, false); Mesajlar.goster("Kütüphaneye eklendi") }) { Icon(Icons.Default.Add, "Kütüphaneye ekle") }
                        IconButton({ Kutuphane.aramaSonucuEkle(r, true); Mesajlar.goster("İndiriliyor…") }) { Icon(Icons.Default.Download, "İndir") }
                    }
                    IconButton({
                        val id = varOlan?.id ?: Kutuphane.aramaSonucuEkle(r, false)
                        if (id != null) Diyalog.goster { ListeSecDiyalogu(listOf(id)) }
                    }) { Icon(Icons.Default.PlaylistAdd, "Listeye ekle") }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}


/** Toplu ekle: her satırda bir şarkı, ya da CSV / metin dosyası. */
@Composable
fun TopluEkleDiyalogu() {
    var metin by remember { mutableStateOf("") }
    var listeAdi by remember { mutableStateOf("") }
    var indir by remember { mutableStateOf(Ayarlar.indirerekEkle.value) }
    val ogeler = remember(metin) { Kutuphane.topluCoz(metin) }
    val linkler = remember(metin) { metin.lines().map { it.trim() }.filter { it.startsWith("http") } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("Toplu ekle") },
        text = {
            Column(Modifier.width(560.dp)) {
                Text("Her satıra bir şarkı yaz (\"Sanatçı - Şarkı\" en iyisi). Satır başındaki 1., - gibi işaretler sorun değil. Link de yapıştırabilirsin. Exportify'dan indirdiğin CSV dosyası da olur.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(metin, { metin = it }, Modifier.fillMaxWidth().height(220.dp).padding(top = 8.dp),
                    placeholder = { Text("Tarkan - Kuzu Kuzu\nSezen Aksu - Gülümse\n…") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        dosyaSec("Metin ya da CSV dosyası", listOf("txt", "csv"))?.let { f -> metin = runCatching { f.readText() }.getOrDefault("") }
                    }) { Text("Dosyadan aç…") }
                    Spacer(Modifier.weight(1f))
                    Text("${ogeler.size + linkler.size} öğe", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedTextField(listeAdi, { listeAdi = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Yeni liste adı (isteğe bağlı)") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(indir, { indir = it }); Text("Bilgisayara da indir")
                }
            }
        },
        confirmButton = {
            TextButton({
                Diyalog.kapat()
                val n = Kutuphane.topluEkle(ogeler, listeAdi, indir, linkler)
                Mesajlar.goster("$n şarkı eklendi" + if (linkler.isNotEmpty()) ", ${linkler.size} link işleniyor" else "")
            }, enabled = ogeler.isNotEmpty() || linkler.isNotEmpty()) { Text("Ekle") }
        },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

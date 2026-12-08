package subplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import subplay.Ayarlar
import subplay.Bolum
import subplay.KATEGORILER
import subplay.Oynatici
import subplay.PodcastArama
import subplay.PodcastRepo
import subplay.sureYaz
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun PodcastlarEkrani() {
    val pods by PodcastRepo.podcastlar.collectAsState()
    val bolumler by PodcastRepo.bolumler.collectAsState()
    val yenileniyor by PodcastRepo.yenileniyor.collectAsState()
    val ilgiS by Ayarlar.podcastIlgi.collectAsState()
    val kapsam = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var sonuc by remember { mutableStateOf<List<PodcastArama>?>(null) }
    var araniyor by remember { mutableStateOf(false) }
    val devam = remember(bolumler) { bolumler.filter { it.konumMs > 0 && !it.dinlendi }.sortedByDescending { it.tarih }.take(10) }
    val yeni = remember(bolumler) { bolumler.filter { it.yeni }.sortedByDescending { it.tarih }.take(20) }

    fun ara() {
        if (q.isBlank()) return
        araniyor = true
        kapsam.launch {
            sonuc = runCatching { if (q.trim().startsWith("http")) { PodcastRepo.aboneOl(q.trim()); emptyList() } else PodcastRepo.ara(q) }
                .getOrElse { Mesajlar.goster(it.message ?: "Bulunamadı"); null }
            araniyor = false
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BaslikSatiri("Podcastler", "${pods.size} abonelik") {
                if (yenileniyor) CircularProgressIndicator(Modifier.size(24.dp))
                else IconButton({ kapsam.launch { val y = PodcastRepo.yenile(); Mesajlar.goster(if (y.isEmpty()) "Yeni bölüm yok" else "${y.size} yeni bölüm") } }) {
                    Icon(Icons.Default.Refresh, "Yenile")
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(q, { q = it }, Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter) { ara(); true } else false },
                    singleLine = true, placeholder = { Text("Podcast ara ya da RSS adresi yapıştır") }, shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(8.dp))
                Button(::ara, Modifier.height(52.dp)) { Text("Ara") }
            }
        }
        if (araniyor) item { Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() } }
        sonuc?.let { l ->
            item { Row(Modifier.padding(start = 24.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sonuçlar", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); TextButton({ sonuc = null }) { Text("Kapat") }
            } }
            items(l, key = { "a" + it.feed }) { p -> AramaSatiri(p) }
        }
        if (devam.isNotEmpty()) {
            item { Text("Devam et", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(devam, key = { "d" + it.id }) { b -> BolumSatiri(b, true) }
        }
        if (yeni.isNotEmpty()) {
            item { Text("Yeni bölümler", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(yeni, key = { "y" + it.id }) { b -> BolumSatiri(b, true) }
        }
        item { Text("Aboneliklerin", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        if (pods.isEmpty()) item { BosDurum("Henüz abonelik yok", "Yukarıdan arayabilir ya da aşağıdaki önerilere bakabilirsin") }
        else item {
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(pods, key = { it.id }) { p ->
                    val yeniSayi = bolumler.count { it.podcastId == p.id && it.yeni }
                    ListeKarti(p.ad, if (yeniSayi > 0) "$yeniSayi yeni bölüm" else p.yazar, p.kapak, Icons.Default.Mic,
                        listOf(MenuOge("Abonelikten çık") { Diyalog.goster { OnayDiyalogu("Abonelikten çık", "${p.ad} aboneliğin ve indirilen bölümleri silinsin mi?") { PodcastRepo.aboneliktenCik(p.id) } } })) {
                        Gezinti.git(Sayfa.PodcastSayfasi(p.id))
                    }
                }
            }
        }
        // Öneriler
        item {
            val ilgi = remember(ilgiS) { PodcastRepo.ilgi }
            Text("Sana önerilenler", Modifier.padding(start = 24.dp, top = 20.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("İlgi alanlarını seç; abone olduğun ve dinlediğin podcastlere göre de öneriler değişir", Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(KATEGORILER) { k -> FilterChip(k.id in ilgi, { PodcastRepo.ilgiDegistir(k.id) }, label = { Text(k.ad) }) }
            }
        }
        val kats = PodcastRepo.onerilenKategoriler()
        items(kats, key = { "k" + it.id + ilgiS }) { k -> KategoriOnerileri(k.id, k.ad) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun KategoriOnerileri(id: Int, ad: String) {
    var l by remember(id) { mutableStateOf<List<PodcastArama>?>(null) }
    LaunchedEffect(id) { l = runCatching { PodcastRepo.kategoriOnerileri(id) }.getOrDefault(emptyList()) }
    Column {
        Text(ad, Modifier.padding(start = 24.dp, top = 10.dp, bottom = 6.dp), fontWeight = FontWeight.Medium)
        val x = l
        if (x == null) LinearProgressIndicator(Modifier.padding(horizontal = 24.dp).fillMaxWidth())
        else LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(x.take(15), key = { it.feed }) { p -> AbonelikKarti(p) }
        }
    }
}

@Composable
private fun AbonelikKarti(p: PodcastArama) {
    val kapsam = rememberCoroutineScope()
    var oluyor by remember { mutableStateOf(false) }
    ListeKarti(p.ad, p.yazar, p.kapak, Icons.Default.Mic) {
        if (oluyor) return@ListeKarti
        oluyor = true
        kapsam.launch {
            runCatching { val id = PodcastRepo.aboneOl(p.feed); Gezinti.git(Sayfa.PodcastSayfasi(id)) }.onFailure { Mesajlar.goster(it.message ?: "Abone olunamadı") }
            oluyor = false
        }
    }
}

@Composable
private fun AramaSatiri(p: PodcastArama) {
    val kapsam = rememberCoroutineScope()
    val pods by PodcastRepo.podcastlar.collectAsState()
    val abone = pods.any { it.feed == p.feed }
    var oluyor by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        KapakResmi(p.kapak, 52.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.ad, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.yazar, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (oluyor) CircularProgressIndicator(Modifier.size(20.dp))
        else if (abone) OutlinedButton({ pods.find { it.feed == p.feed }?.let { Gezinti.git(Sayfa.PodcastSayfasi(it.id)) } }) { Text("Aç") }
        else Button({ oluyor = true; kapsam.launch { runCatching { PodcastRepo.aboneOl(p.feed) }.onFailure { Mesajlar.goster(it.message ?: "Hata") }; oluyor = false } }) { Text("Abone ol") }
    }
}

private val tarihBicimi = SimpleDateFormat("d MMM yyyy", subplay.TR)

@Composable
fun BolumSatiri(b: Bolum, podcastAdi: Boolean = false) {
    val ilerleme by PodcastRepo.ilerleme.collectAsState()
    val simdi by Oynatici.simdi.collectAsState()
    val aktif = simdi?.bolumId == b.id
    var acik by remember { mutableStateOf(false) }
    val p = PodcastRepo.podcast(b.podcastId)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).clip(RoundedCornerShape(8.dp))
        .background(if (aktif) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
        .clickable { acik = !acik }.padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KapakResmi(b.kapak ?: p?.kapak, 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(b.baslik, fontWeight = if (b.yeni) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (b.dinlendi) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                val bilgi = buildList {
                    if (podcastAdi && p != null) add(p.ad)
                    if (b.tarih > 0) add(tarihBicimi.format(Date(b.tarih)))
                    if (b.sureSn > 0) add(if (b.konumMs > 0 && !b.dinlendi) "${sureYaz(b.sureSn * 1000L - b.konumMs)} kaldı" else sureYaz(b.sureSn * 1000L))
                    if (b.dinlendi) add("dinlendi")
                }
                Text(bilgi.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (b.konumMs > 0 && b.sureSn > 0 && !b.dinlendi) LinearProgressIndicator({ (b.konumMs / (b.sureSn * 1000f)).coerceIn(0f, 1f) }, Modifier.width(140.dp).padding(top = 4.dp))
            }
            IconButton({
                val liste = PodcastRepo.bolumleri(b.podcastId).filter { !it.dinlendi || it.id == b.id }.sortedBy { it.tarih }
                val i = liste.indexOfFirst { it.id == b.id }
                Oynatici.cal(liste.map { Oynatici.bolumOgesi(it) }, i.coerceAtLeast(0), karisik = false)
            }) { Icon(Icons.Default.PlayArrow, "Dinle") }
            when {
                ilerleme.containsKey(b.id) || b.indiriliyor -> CircularProgressIndicator({ ilerleme[b.id] ?: 0f }, Modifier.size(22.dp).padding(2.dp))
                PodcastRepo.dosyasi(b) != null -> IconButton({ PodcastRepo.sil(b) }) { Icon(Icons.Default.DownloadDone, "İndirildi (silmek için tıkla)", tint = MaterialTheme.colorScheme.primary) }
                else -> IconButton({ PodcastRepo.indir(b) }) { Icon(Icons.Default.Download, "İndir") }
            }
            IconButton({ PodcastRepo.dinlendiYap(b.id, !b.dinlendi) }) {
                Icon(if (b.dinlendi) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, if (b.dinlendi) "Dinlenmedi say" else "Dinlendi say",
                    tint = if (b.dinlendi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (acik && b.aciklama.isNotBlank()) Text(b.aciklama, Modifier.padding(start = 60.dp, top = 6.dp, end = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun PodcastSayfasi(id: String) {
    val pods by PodcastRepo.podcastlar.collectAsState()
    val bolumler by PodcastRepo.bolumler.collectAsState()
    val p = pods.find { it.id == id } ?: run { BosDurum("Podcast bulunamadı"); return }
    val l = remember(bolumler, id) { bolumler.filter { it.podcastId == id }.sortedByDescending { it.tarih } }
    var sadeceYeni by remember { mutableStateOf(false) }
    LaunchedEffect(id) { kotlinx.coroutines.delay(3000); PodcastRepo.yeniGoruldu(id) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.Bottom) {
                KapakResmi(p.kapak, 150.dp, kose = 10.dp, yedekIkon = Icons.Default.Mic, pikselBoyut = 300)
                Column(Modifier.padding(start = 20.dp).weight(1f)) {
                    Text("PODCAST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(p.ad, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Text(p.yazar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        l.firstOrNull { !it.dinlendi }?.let { ilk -> Button({ Oynatici.cal(listOf(Oynatici.bolumOgesi(ilk))) }) { Text("En yeniyi dinle") } }
                        FilterChip(sadeceYeni, { sadeceYeni = !sadeceYeni }, label = { Text("Dinlenmeyenler") })
                        OutlinedButton({ Diyalog.goster { OnayDiyalogu("Abonelikten çık", "${p.ad} aboneliğin ve indirilen bölümleri silinsin mi?") { PodcastRepo.aboneliktenCik(p.id); Gezinti.geri() } } }) { Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Text(" Abonelikten çık") }
                    }
                }
            }
        }
        items(if (sadeceYeni) l.filter { !it.dinlendi } else l, key = { it.id }) { b -> BolumSatiri(b) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

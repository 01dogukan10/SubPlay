package subplay.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import subplay.Kutuphane
import subplay.Oynatici
import subplay.Playlist
import subplay.YeniCikan
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListeKarti(ad: String, alt: String, kapak: Any?, ikon: ImageVector = Icons.Default.QueueMusic, menu: List<MenuOge> = emptyList(),
               onCal: (() -> Unit)? = null, onAc: () -> Unit) {
    ContextMenuArea(items = { menu.map { ContextMenuItem(it.ad, it.eylem) } }) {
        Column(
            Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .focusProperties { canFocus = false }
                .combinedClickable(onClick = onAc, onDoubleClick = { onCal?.invoke() ?: onAc() }).padding(12.dp)
        ) {
            Box {
                KapakResmi(kapak, 150.dp, kose = 8.dp, yedekIkon = ikon, pikselBoyut = 300)
                if (onCal != null) FilledTonalButton(onCal, Modifier.align(Alignment.BottomEnd).padding(6.dp).size(44.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Icon(Icons.Default.PlayArrow, "Çal") }
            }
            Spacer(Modifier.size(8.dp))
            Text(ad, Modifier.width(150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(alt, Modifier.width(150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun listeMenusu(p: Playlist): List<MenuOge> = buildList {
    val sarkilar = { Kutuphane.tracks.value.associateBy { it.id }.let { m -> p.trackIds.mapNotNull { m[it] } } }
    add(MenuOge("Çal") { Oynatici.sarkilariCal(sarkilar(), karisik = false) })
    add(MenuOge("Karışık çal") { Oynatici.sarkilariCal(sarkilar(), karisik = true) })
    add(MenuOge("Sıraya ekle") { Oynatici.siraya(sarkilar().map { Oynatici.sarkiOgesi(it) }, false) })
    val sabit = p.id in Kutuphane.sabitler()
    add(MenuOge(if (sabit) "Sabitlemeyi kaldır" else "En üste sabitle") { Kutuphane.sabitle(p.id, !sabit) })
    add(MenuOge("Paylaşım bağlantısını kopyala") { panoya(Kutuphane.paylasimBaglantisi(p)); Mesajlar.goster("Bağlantı kopyalandı. Alan kişi dokununca liste SubPlay'ine eklenir.") })
    add(MenuOge("Adlarını kopyala (Toplu ekle için)") { panoya(Kutuphane.metinOlarak(sarkilar())); Mesajlar.goster("Panoya kopyalandı") })
    if (p.id != Kutuphane.BEGENI_ID) {
        add(MenuOge("Adını değiştir") { Diyalog.goster { MetinDiyalogu("Listeyi adlandır", p.name) { Kutuphane.listeAdlandir(p.id, it) } } })
        add(MenuOge("Sil") {
            val sira = Kutuphane.playlists.value.indexOf(p)
            Kutuphane.listeSil(p.id)
            Mesajlar.goster("\"${p.name}\" silindi", "Geri al") { Kutuphane.listeyiGeriKoy(p, sira) }
        })
    }
}

@Composable
fun ListelerEkrani() {
    val listeler by Kutuphane.playlists.collectAsState()
    val sarkilar by Kutuphane.tracks.collectAsState()
    val yeniler by Kutuphane.yeniCikanlar.collectAsState()
    val m = remember(sarkilar) { sarkilar.associateBy { it.id } }
    fun kapakOf(p: Playlist): Any? = Kutuphane.listeKapak(p) ?: p.trackIds.asSequence().mapNotNull { m[it] }.firstNotNullOfOrNull { Kutuphane.kapak(it) }
    fun calOf(p: Playlist) = { Oynatici.sarkilariCal(p.trackIds.mapNotNull { m[it] }, karisik = null) }
    LazyVerticalGrid(GridCells.Adaptive(176.dp), Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Listeler", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton({ Diyalog.goster { KarisimDiyalogu(null) } }, enabled = listeler.count { it.karisim == null } >= 2) {
                    Icon(Icons.Default.MergeType, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Karışım oluştur")
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton({ Diyalog.goster { MetinDiyalogu("Yeni liste", etiket = "Liste adı", tamam = "Oluştur") { Gezinti.git(Sayfa.Liste(Kutuphane.listeOlustur(it))) } } }) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Yeni liste")
                }
            }
        }
        val son = Kutuphane.sonListeler().mapNotNull { id -> listeler.find { it.id == id } }.take(6)
        if (son.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Son açılanlar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(son, key = { "son" + it.id }) { p ->
                ListeKarti(p.name, "${p.trackIds.size} şarkı", kapakOf(p), Icons.Default.History, listeMenusu(p), onCal = calOf(p)) { Gezinti.git(Sayfa.Liste(p.id)) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Text("Akıllı listeler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        item { ListeKarti("Son eklenenler", "Otomatik", null, Icons.Default.Schedule) { Gezinti.git(Sayfa.Ozel("son")) } }
        item { ListeKarti("En çok dinlenenler", "Otomatik", null, Icons.Default.TrendingUp) { Gezinti.git(Sayfa.Ozel("cok")) } }
        item { ListeKarti("Son çalınanlar", "Otomatik", null, Icons.Default.History) { Gezinti.git(Sayfa.Ozel("sonCalinan")) } }
        item { ListeKarti("Unutulanlar", "Uzun süredir dinlenmeyen", null, Icons.Default.Visibility) { Gezinti.git(Sayfa.Ozel("unutulan")) } }
        item { ListeKarti("Yeni çıkanlar", if (yeniler.isEmpty()) "Sanatçılarından" else "${yeniler.size} yeni şarkı", yeniler.firstOrNull()?.kapak, Icons.Default.NewReleases) { Gezinti.git(Sayfa.YeniCikanlar) } }
        item(span = { GridItemSpan(maxLineSpan) }) { Text("Listelerin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
        if (listeler.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { BosDurum("Henüz liste yok", "Spotify ya da YouTube liste linkini Ekle sayfasına yapıştırabilirsin") }
        val sabitler = Kutuphane.sabitler()
        items(sabitler.mapNotNull { id -> listeler.find { it.id == id } } + listeler.filter { it.id !in sabitler }, key = { it.id }) { p ->
            ListeKarti((if (p.id in sabitler) "📌 " else "") + p.name, "${if (p.karisim != null) "Karışım · " else ""}${p.trackIds.size} şarkı", kapakOf(p),
                if (p.id == Kutuphane.BEGENI_ID) Icons.Default.Favorite else if (p.karisim != null) Icons.Default.MergeType else Icons.Default.QueueMusic,
                listeMenusu(p), onCal = calOf(p)) { Gezinti.git(Sayfa.Liste(p.id)) }
        }
    }
}

@Composable
fun KarisimDiyalogu(var_: Playlist?) {
    val listeler = Kutuphane.playlists.value.filter { it.karisim == null }
    var ad by remember { mutableStateOf(var_?.name ?: "") }
    val secili = remember { mutableStateListOf<String>().apply { addAll(var_?.karisim.orEmpty()) } }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text(if (var_ == null) "Karışım oluştur" else "Karışımı düzenle") },
        text = {
            Column {
                Text("Seçtiğin listelerden sırayla birer şarkı alınır; ortak şarkılar başa gelir. Listeler değişince karışım da kendiliğinden güncellenir.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(ad, { ad = it }, label = { Text("Karışımın adı") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(listeler) { p ->
                        Row(Modifier.fillMaxWidth().clickable { if (p.id in secili) secili.remove(p.id) else secili.add(p.id) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(p.id in secili, { if (it) secili.add(p.id) else secili.remove(p.id) })
                            Text(p.name, Modifier.weight(1f)); Text("${p.trackIds.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                Diyalog.kapat()
                val isim = ad.ifBlank { secili.mapNotNull { id -> listeler.find { it.id == id }?.name }.joinToString(" + ") }
                if (var_ == null) Gezinti.git(Sayfa.Liste(Kutuphane.karisimOlustur(isim, secili.toList())))
                else { Kutuphane.karisimiDuzenle(var_.id, secili.toList()); if (isim != var_.name) Kutuphane.listeAdlandir(var_.id, isim) }
            }, enabled = secili.size >= 2) { Text(if (var_ == null) "Oluştur" else "Kaydet") }
        },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

@Composable
fun YeniCikanlarEkrani() {
    val yeniler by Kutuphane.yeniCikanlar.collectAsState()
    var bakiliyor by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()
    val bicim = remember { SimpleDateFormat("d MMM", subplay.TR) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BaslikSatiri("Yeni çıkanlar", "Kütüphanendeki sanatçıların son 30 günde çıkardığı şarkılar") {
                if (bakiliyor) CircularProgressIndicator(Modifier.size(24.dp))
                else OutlinedButton({ bakiliyor = true; kapsam.launch { runCatching { Kutuphane.yeniCikanlariBul() }; bakiliyor = false } }) { Text("Şimdi bak") }
            }
        }
        if (yeniler.isEmpty()) item { BosDurum(if (bakiliyor) "Bakılıyor…" else "Yeni şarkı bulunamadı", "Kütüphanende ne kadar çok sanatçı olursa o kadar iyi çalışır") }
        items(yeniler, key = { it.anahtar }) { y -> YeniCikanSatiri(y, bicim) }
    }
}

@Composable
private fun YeniCikanSatiri(y: YeniCikan, bicim: SimpleDateFormat) {
    val kapsam = rememberCoroutineScope()
    var yukleniyor by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        KapakResmi(y.kapak, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(y.ad, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${y.sanatci}${y.album?.let { " · $it" } ?: ""} · ${bicim.format(Date(y.tarih))}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (yukleniyor) CircularProgressIndicator(Modifier.size(20.dp))
        IconButton({
            yukleniyor = true
            kapsam.launch {
                val v = Kutuphane.yeniCikanVideo(y)
                yukleniyor = false
                if (v == null) Mesajlar.goster("YouTube'da bulunamadı")
                else Oynatici.cal(listOf(Oynatici.onizlemeOgesi(subplay.AramaSonucu(v, "${y.sanatci} - ${y.ad}", y.sanatci, 0))))
            }
        }) { Icon(Icons.Default.PlayArrow, "Dinle") }
        TextButton({ Kutuphane.ekle("${y.sanatci} - ${y.ad}", subplay.Ayarlar.indirerekEkle.value); Mesajlar.goster("Ekleniyor: ${y.ad}") }) { Text("Ekle") }
    }
}

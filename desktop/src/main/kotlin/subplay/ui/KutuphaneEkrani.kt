@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package subplay.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import subplay.Ayarlar
import subplay.Istatistik
import subplay.Kutuphane
import subplay.Oynatici
import subplay.Playlist
import subplay.Track
import subplay.anaSanatci
import subplay.ara

val SIRALAMALAR = listOf("Liste sırası", "Eklenme: en yeni", "Eklenme: en eski", "İsim: A → Z", "İsim: Z → A", "Sanatçı: A → Z")

fun sirala(l: List<Track>, s: Int): List<Track> = when (s) {
    1 -> l.sortedByDescending { it.addedAt }
    2 -> l.sortedBy { it.addedAt }
    3 -> l.sortedBy { ara(it.title) }
    4 -> l.sortedByDescending { ara(it.title) }
    5 -> l.sortedWith(compareBy<Track> { ara(it.artist) }.thenBy { ara(it.title) })
    else -> l
}

fun filtrele(l: List<Track>, q: String): List<Track> {
    if (q.isBlank()) return l
    val k = q.trim().split(Regex("\\s+")).map(::ara)
    return l.filter { t -> val h = ara(t.title + " " + t.artist + " " + t.album.orEmpty()); k.all { it in h } }
}

@Composable
fun AramaKutusu(q: String, onQ: (String) -> Unit, ipucu: String, modifier: Modifier = Modifier) {
    TextField(
        q, onQ, modifier.height(48.dp), singleLine = true,
        placeholder = { Text(ipucu, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
        trailingIcon = { if (q.isNotEmpty()) IconButton({ onQ("") }) { Icon(Icons.Default.Close, "Temizle", Modifier.size(16.dp)) } },
        shape = RoundedCornerShape(24.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
fun SiralamaDugmesi(s: Int, listeVar: Boolean, onS: (Int) -> Unit) {
    var acik by remember { mutableStateOf(false) }
    Box {
        IconButton({ acik = true }) { Icon(Icons.Default.Sort, "Sırala") }
        DropdownMenu(acik, { acik = false }) {
            SIRALAMALAR.forEachIndexed { i, ad ->
                if (i == 0 && !listeVar) return@forEachIndexed
                DropdownMenuItem(text = { Text(ad, fontWeight = if (i == s) FontWeight.Bold else FontWeight.Normal) }, onClick = { acik = false; onS(i) })
            }
        }
    }
}

/** Açık şarkı listesinin seçim kısayolları (Ctrl+A, Esc). */
object Secim {
    var tumunuSec: (() -> Unit)? = null
    var birak: (() -> Unit)? = null
}

/** Panoya metin kopyalar. */
fun panoya(metin: String) {
    runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(metin), null) }
}

/** Seçili şarkılar için üst çubuk. */
@Composable
fun SecimCubugu(secim: List<Track>, liste: Playlist?, tumunuSec: () -> Unit, birak: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${secim.size} şarkı seçili", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton({ Oynatici.sarkilariCal(secim, karisik = false) }) { Text("Çal") }
        TextButton({ Oynatici.siraya(secim.map { Oynatici.sarkiOgesi(it) }, false) }) { Text("Sıraya ekle") }
        TextButton({ Diyalog.goster { ListeSecDiyalogu(secim.map { it.id }) } }) { Text("Listeye ekle") }
        Box {
            TextButton({ menu = true }) { Text("Diğer ▾") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Beğen") }, onClick = { menu = false; secim.forEach { if (!Kutuphane.begenildi(it.id)) Kutuphane.begen(it.id) } })
                DropdownMenuItem(text = { Text("Bilgisayara indir") }, onClick = {
                    menu = false; val e = secim.filter { !it.indirildi }; e.forEach(Kutuphane::sarkiyiIndir)
                    Mesajlar.goster(if (e.isEmpty()) "Hepsi zaten bilgisayarda" else "${e.size} şarkı indiriliyor")
                })
                DropdownMenuItem(text = { Text("İndirilen dosyaları sil (listede kalsın)") }, onClick = { menu = false; secim.filter { it.indirildi }.forEach(Kutuphane::dosyayiSil) })
                DropdownMenuItem(text = { Text("Adlarını kopyala (Toplu ekle için)") }, onClick = { menu = false; panoya(Kutuphane.metinOlarak(secim)); Mesajlar.goster("Panoya kopyalandı") })
                DropdownMenuItem(text = { Text("Dosyaları bir klasöre kopyala…") }, onClick = {
                    menu = false; dosyaSec("Hedef klasör", klasor = true)?.let { Mesajlar.goster("${Kutuphane.dosyalariKopyala(secim, it)} dosya kopyalandı") }
                })
                if (liste != null && liste.karisim == null) DropdownMenuItem(text = { Text("Bu listeden çıkar") }, onClick = {
                    menu = false; Kutuphane.listedenCikar(liste.id, secim.map { it.id }); birak()
                    Mesajlar.goster("${secim.size} şarkı listeden çıkarıldı", "Geri al") { Kutuphane.listeSirasiniAyarla(liste.id, liste.trackIds) }
                })
                DropdownMenuItem(text = { Text("Kütüphaneden kaldır") }, onClick = {
                    menu = false; val geri = Kutuphane.kaldir(secim); birak()
                    Mesajlar.goster("${secim.size} şarkı kaldırıldı", "Geri al") { geri() }
                })
            }
        }
        TextButton(tumunuSec) { Text("Tümü") }
        TextButton(birak) { Text("Bırak") }
    }
}

/** Şarkı listesi (kütüphane, liste, akıllı listeler ortak). Tık seçer, çift tık çalar; Ctrl/Shift ile çoklu seçim. */
@Composable
fun SarkiListesi(
    baslik: String,
    alt: String,
    sarkilar: List<Track>,
    liste: Playlist? = null,
    ust: (@Composable () -> Unit)? = null,
    ekDugmeler: @Composable () -> Unit = {},
    siralanabilir: Boolean = true,
    duzenlenebilir: Boolean = false,
    sekmeler: (@Composable () -> Unit)? = null,
) {
    var q by rememberSaveable(baslik) { mutableStateOf("") }
    var s by remember(liste?.id) { mutableStateOf(if (liste != null) 0 else Ayarlar.siralama.value.coerceIn(1, 5)) }
    val gorunen = remember(sarkilar, q, s) { filtrele(if (siralanabilir) sirala(sarkilar, s) else sarkilar, q) }
    val secim = remember(baslik, liste?.id) { mutableStateListOf<String>() }
    var sonTik by remember(baslik, liste?.id) { mutableStateOf(-1) }
    val durum = rememberLazyListState()
    val guncelGorunen = androidx.compose.runtime.rememberUpdatedState(gorunen)
    androidx.compose.runtime.DisposableEffect(baslik, liste?.id) {
        val tum: () -> Unit = { secim.clear(); secim.addAll(guncelGorunen.value.map { it.id }) }
        val bir: () -> Unit = { secim.clear() }
        Secim.tumunuSec = tum; Secim.birak = bir
        onDispose { if (Secim.tumunuSec === tum) { Secim.tumunuSec = null; Secim.birak = null } }
    }
    fun tik(i: Int, t: Track, mod: Int) {
        when (mod) {
            1 -> if (t.id in secim) secim.remove(t.id) else secim.add(t.id)
            2 -> if (sonTik in gorunen.indices) {
                val ar = if (sonTik <= i) sonTik..i else i..sonTik
                ar.map { gorunen[it].id }.forEach { if (it !in secim) secim.add(it) }
            } else secim.add(t.id)
            else -> { secim.clear(); secim.add(t.id) }
        }
        if (mod != 2) sonTik = i
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = durum) {
            item {
                ust?.invoke()
                val arama = @Composable {
                    AramaKutusu(q, { q = it }, "Bu listede ara", Modifier.widthIn(min = 140.dp, max = 260.dp))
                    if (siralanabilir) SiralamaDugmesi(s, liste != null) { s = it; if (liste == null) Ayarlar.siralama.value = it }
                }
                if (ust == null) BaslikSatiri(baslik, alt) { arama() }
                else Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(alt, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    arama()
                }
                sekmeler?.invoke()
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ Oynatici.sarkilariCal(gorunen, karisik = false) }, enabled = gorunen.isNotEmpty()) {
                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Çal")
                    }
                    FilledTonalButton({ Oynatici.sarkilariCal(gorunen, karisik = true) }, enabled = gorunen.size > 1) {
                        Icon(Icons.Default.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Karışık çal")
                    }
                    ekDugmeler()
                }
            }
            if (secim.isNotEmpty()) stickyHeader {
                val m = sarkilar.associateBy { it.id }
                SecimCubugu(secim.mapNotNull { m[it] }, liste, { secim.clear(); secim.addAll(gorunen.map { it.id }) }, { secim.clear() })
            }
            if (gorunen.isEmpty()) item { BosDurum(if (q.isNotBlank()) "Sonuç yok" else "Burada henüz şarkı yok", if (q.isBlank() && liste == null) "Ekle sayfasından şarkı arayıp ekleyebilirsin" else null) }
            itemsIndexed(gorunen, key = { _, t -> t.id }) { i, t ->
                SarkiSatiri(t, i + 1, menu = { sarkiMenusu(t, liste, gorunen) }, onCal = { Oynatici.sarkilariCal(gorunen, t.id) },
                    modifier = Modifier.padding(horizontal = 14.dp),
                    secili = t.id in secim,
                    onTik = { mod -> tik(i, t, mod) },
                    sagEk = if (duzenlenebilir && liste != null && q.isBlank() && s == 0) ({
                        IconButton({ Kutuphane.listedeTasi(liste.id, liste.trackIds.indexOf(t.id), liste.trackIds.indexOf(t.id) - 1) }, Modifier.size(30.dp), enabled = i > 0) {
                            Icon(Icons.Default.ArrowUpward, "Yukarı", Modifier.size(16.dp))
                        }
                        IconButton({ Kutuphane.listedeTasi(liste.id, liste.trackIds.indexOf(t.id), liste.trackIds.indexOf(t.id) + 1) }, Modifier.size(30.dp), enabled = i < gorunen.lastIndex) {
                            Icon(Icons.Default.ArrowDownward, "Aşağı", Modifier.size(16.dp))
                        }
                    }) else null)
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(durum), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
    }
}

/** Kütüphane üstündeki Şarkılar / Sanatçılar / Albümler sekmeleri. */
@Composable
fun KutuphaneSekmeleri(secili: Int, onSec: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Şarkılar", "Sanatçılar", "Albümler").forEachIndexed { i, ad -> FilterChip(secili == i, { onSec(i) }, label = { Text(ad) }) }
    }
}

object KutuphaneDurumu { var sekme by mutableStateOf(0) }

@Composable
fun KutuphaneEkrani() {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val indirilen = sarkilar.count { it.indirildi }
    val sekme = KutuphaneDurumu.sekme
    if (sekme != 0) { GrupEkrani(sekme == 2, sarkilar); return }
    SarkiListesi("Kütüphane", "${sarkilar.size} şarkı · $indirilen tanesi bilgisayarda", sarkilar,
        sekmeler = { KutuphaneSekmeleri(sekme) { KutuphaneDurumu.sekme = it } },
        ekDugmeler = {
            OutlinedButton({
                val f = dosyalarSec("Ses dosyası ya da klasör seç")
                if (f.isNotEmpty()) Kutuphane.dosyalariEkle(f)
            }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Dosya ekle") }
            OutlinedButton({ Diyalog.goster { TopluEkleDiyalogu() } }) { Text("Toplu ekle") }
        })
}

/** Sanatçılar ya da albümler ızgarası. */
@Composable
fun GrupEkrani(album: Boolean, sarkilar: List<Track>) {
    var q by remember { mutableStateOf("") }
    val gruplar = remember(sarkilar, album) {
        if (album) sarkilar.filter { !it.album.isNullOrBlank() }.groupBy { it.album!!.trim() + "|" + anaSanatci(it.artist) }
            .map { (k, l) -> Triple(k.substringBefore('|'), k.substringAfter('|'), l) }.sortedBy { ara(it.first) }
        else sarkilar.filter { it.artist.isNotBlank() }.groupBy { anaSanatci(it.artist).lowercase(subplay.TR) }
            .map { (_, l) -> Triple(anaSanatci(l.first().artist), "${l.size} şarkı", l) }.sortedByDescending { it.third.size }
    }
    val gorunen = remember(gruplar, q) { if (q.isBlank()) gruplar else gruplar.filter { ara(it.first + " " + it.second).contains(ara(q.trim())) } }
    LazyVerticalGrid(GridCells.Adaptive(176.dp), Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                BaslikSatiri("Kütüphane", "${gruplar.size} ${if (album) "albüm" else "sanatçı"}") { AramaKutusu(q, { q = it }, if (album) "Albüm ara" else "Sanatçı ara", Modifier.widthIn(min = 140.dp, max = 260.dp)) }
                KutuphaneSekmeleri(if (album) 2 else 1) { KutuphaneDurumu.sekme = it }
            }
        }
        if (gorunen.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            BosDurum(if (album) "Albüm bilgisi olan şarkı yok" else "Sanatçı yok", if (album) "YouTube'dan eklenen şarkıların çoğunda albüm bilgisi olmaz" else null)
        }
        items(gorunen, key = { it.first + it.second }) { (ad, alt, l) ->
            ListeKarti(ad, alt, l.firstNotNullOfOrNull { Kutuphane.kapak(it) }, if (album) Icons.Default.Album else Icons.Default.Person,
                listOf(MenuOge("Çal") { Oynatici.sarkilariCal(l) }, MenuOge("Karışık çal") { Oynatici.sarkilariCal(l, karisik = true) },
                    MenuOge("Sıraya ekle") { Oynatici.siraya(l.map { Oynatici.sarkiOgesi(it) }, false) }),
                onCal = { Oynatici.sarkilariCal(l, karisik = !album) }) {
                Gezinti.git(if (album) Sayfa.Album(ad, alt) else Sayfa.Sanatci(ad))
            }
        }
    }
}

@Composable
fun AlbumEkrani(ad: String, sanatci: String) {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val l = remember(sarkilar, ad, sanatci) { sarkilar.filter { it.album?.trim() == ad && anaSanatci(it.artist) == sanatci } }
    SarkiListesi(ad, "$sanatci · ${l.size} şarkı", l)
}

@Composable
fun OzelListeEkrani(tur: String) {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val ist by Istatistik.surum.collectAsState()
    val (ad, alt, l) = remember(sarkilar, ist, tur) {
        when (tur) {
            "cok" -> Triple("En çok dinlenenler", "En çok çaldığın 50 şarkı", Istatistik.enCokDinlenen(sarkilar))
            "unutulan" -> Triple("Unutulanlar", "Uzun süredir dinlemediklerin", Istatistik.unutulan(sarkilar))
            "sonCalinan" -> Triple("Son çalınanlar", "En son dinlediklerin", Istatistik.sonCalinanlar(50).mapNotNull { id -> sarkilar.find { it.id == id } })
            else -> Triple("Son eklenenler", "Kütüphaneye son eklenen 50 şarkı", Istatistik.sonEklenen(sarkilar))
        }
    }
    SarkiListesi(ad, alt, l, siralanabilir = false)
}

@Composable
fun SanatciEkrani(ad: String) {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val l = remember(sarkilar, ad) { sarkilar.filter { anaSanatci(it.artist).equals(ad, true) || it.artist.contains(ad, true) } }
    SarkiListesi(ad, "${l.size} şarkı", l, ekDugmeler = {
        OutlinedButton({ l.randomOrNull()?.let { Oynatici.radyoBaslat(Oynatici.sarkiOgesi(it)) } }, enabled = l.isNotEmpty()) { Text("Sanatçı radyosu") }
    })
}

/** Liste başlığında kullanılan büyük kapak + renk. */
@Composable
fun ListeBasligi(p: Playlist, sarkilar: List<Track>) {
    val ilk = sarkilar.firstNotNullOfOrNull { Kutuphane.kapak(it) }
    var renk by remember(p.id) { mutableStateOf(Color(0xFF2A2A33)) }
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(renk.copy(alpha = 0.55f), Color.Transparent))).padding(24.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        KapakResmi(Kutuphane.listeKapak(p) ?: ilk, 150.dp, kose = 10.dp, pikselBoyut = 300, renkAl = { renk = it })
        Spacer(Modifier.width(20.dp))
        Column {
            Text(when { p.karisim != null -> "KARIŞIM"; p.kaynak != null -> "BAĞLI LİSTE"; else -> "LİSTE" },
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(p.name, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            if (p.karisim != null) {
                val adlar = p.karisim.mapNotNull { Kutuphane.liste(it)?.name }
                Text(adlar.joinToString(" + "), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (p.kaynak != null) Text(if (Kutuphane.spotifyMu(p.kaynak)) "Spotify ile eşitleniyor" else "YouTube ile eşitleniyor",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { webAc(p.kaynak) })
        }
    }
}

@Composable
fun ListeEkrani(id: String) {
    val listeler by Kutuphane.playlists.collectAsState()
    val sarkilar by Kutuphane.tracks.collectAsState()
    val p = listeler.find { it.id == id } ?: run { BosDurum("Liste bulunamadı"); return }
    androidx.compose.runtime.LaunchedEffect(id) { Kutuphane.listeAcildi(id) }
    val l = remember(p, sarkilar) { val m = sarkilar.associateBy { it.id }; p.trackIds.mapNotNull { m[it] } }
    var menu by remember { mutableStateOf(false) }
    SarkiListesi(p.name, "${l.size} şarkı", l, liste = p, duzenlenebilir = p.karisim == null, ust = { ListeBasligi(p, l) }, ekDugmeler = {
        Box {
            OutlinedButton({ menu = true }) { Text("Liste ⋯") }
            DropdownMenu(menu, { menu = false }) {
                if (p.id != Kutuphane.BEGENI_ID) DropdownMenuItem(text = { Text("Adını değiştir") }, onClick = {
                    menu = false; Diyalog.goster { MetinDiyalogu("Listeyi adlandır", p.name) { Kutuphane.listeAdlandir(p.id, it) } }
                })
                DropdownMenuItem(text = { Text("Kapak resmi seç…") }, onClick = {
                    menu = false; dosyaSec("Kapak resmi", listOf("jpg", "jpeg", "png", "webp"))?.let { Kutuphane.listeKapagiAyarla(p.id, it) }
                })
                if (p.cover != null) DropdownMenuItem(text = { Text("Kapağı kaldır") }, onClick = { menu = false; Kutuphane.listeKapagiAyarla(p.id, null) })
                val sabit = p.id in Kutuphane.sabitler()
                DropdownMenuItem(text = { Text(if (sabit) "Sabitlemeyi kaldır" else "En üste sabitle") }, onClick = { menu = false; Kutuphane.sabitle(p.id, !sabit) })
                DropdownMenuItem(text = { Text("Paylaşım bağlantısını kopyala") }, onClick = {
                    menu = false; panoya(Kutuphane.paylasimBaglantisi(p)); Mesajlar.goster("Bağlantı kopyalandı. Alan kişi dokununca liste SubPlay'ine eklenir.")
                })
                DropdownMenuItem(text = { Text("Adlarını kopyala") }, onClick = { menu = false; panoya(Kutuphane.metinOlarak(l)); Mesajlar.goster("${l.size} şarkı panoya kopyalandı") })
                DropdownMenuItem(text = { Text("Dosyaları bir klasöre kopyala…") }, onClick = {
                    menu = false; dosyaSec("Hedef klasör", klasor = true)?.let { Mesajlar.goster("${Kutuphane.dosyalariKopyala(l, it)} dosya kopyalandı") }
                })
                DropdownMenuItem(text = { Text("Tümünü sıraya ekle") }, onClick = { menu = false; Oynatici.siraya(l.map { Oynatici.sarkiOgesi(it) }, false) })
                DropdownMenuItem(text = { Text("İndirilmemişleri indir") }, onClick = {
                    menu = false; val e = l.filter { !it.indirildi }; e.forEach(Kutuphane::sarkiyiIndir)
                    Mesajlar.goster(if (e.isEmpty()) "Hepsi zaten bilgisayarda" else "${e.size} şarkı indiriliyor")
                })
                if (p.kaynak != null) {
                    DropdownMenuItem(text = { Text("Şimdi eşitle") }, onClick = { menu = false; Kutuphane.listeyiEsitle(p) })
                    DropdownMenuItem(text = { Text("Eşitlemeyi kapat") }, onClick = { menu = false; Kutuphane.kaynagiKaldir(p.id) })
                }
                if (p.karisim != null) {
                    DropdownMenuItem(text = { Text("Karışımı düzenle") }, onClick = { menu = false; Diyalog.goster { KarisimDiyalogu(p) } })
                    DropdownMenuItem(text = { Text("Sabitle (normal listeye çevir)") }, onClick = { menu = false; Kutuphane.karisimiSabitle(p.id) })
                }
                if (p.id != Kutuphane.BEGENI_ID) DropdownMenuItem(text = { Text("Listeyi sil") }, onClick = {
                    menu = false
                    val sira = listeler.indexOf(p)
                    Kutuphane.listeSil(p.id); Gezinti.geri()
                    Mesajlar.goster("\"${p.name}\" silindi", "Geri al") { Kutuphane.listeyiGeriKoy(p, sira) }
                })
            }
        }
    })
}

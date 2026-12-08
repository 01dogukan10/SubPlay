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

/** Şarkı listesi (kütüphane, liste, akıllı listeler ortak). */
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
) {
    var q by rememberSaveable(baslik) { mutableStateOf("") }
    var s by remember(liste?.id) { mutableStateOf(if (liste != null) 0 else Ayarlar.siralama.value.coerceIn(1, 5)) }
    val gorunen = remember(sarkilar, q, s) { filtrele(if (siralanabilir) sirala(sarkilar, s) else sarkilar, q) }
    val durum = rememberLazyListState()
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
            if (gorunen.isEmpty()) item { BosDurum(if (q.isNotBlank()) "Sonuç yok" else "Burada henüz şarkı yok", if (q.isBlank() && liste == null) "Ekle sayfasından şarkı arayıp ekleyebilirsin" else null) }
            itemsIndexed(gorunen, key = { _, t -> t.id }) { i, t ->
                SarkiSatiri(t, i + 1, menu = { sarkiMenusu(t, liste, gorunen) }, onCal = { Oynatici.sarkilariCal(gorunen, t.id) },
                    modifier = Modifier.padding(horizontal = 14.dp),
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

@Composable
fun KutuphaneEkrani() {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val indirilen = sarkilar.count { it.indirildi }
    SarkiListesi("Kütüphane", "${sarkilar.size} şarkı · $indirilen tanesi bilgisayarda", sarkilar, ekDugmeler = {
        OutlinedButton({
            val f = dosyalarSec("Ses dosyası ya da klasör seç")
            if (f.isNotEmpty()) Kutuphane.dosyalariEkle(f)
        }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Dosya ekle") }
    })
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

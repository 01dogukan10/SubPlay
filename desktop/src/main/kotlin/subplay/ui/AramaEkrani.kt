package subplay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import subplay.Kutuphane
import subplay.Oynatici
import subplay.PodcastRepo
import subplay.anaSanatci
import subplay.ara

/** Genel arama: şarkılar, sanatçılar, listeler, podcastler ve bölümler. Türkçe karakter farkı gözetmez. */
@Composable
fun AramaEkrani(q: String) {
    val sarkilar by Kutuphane.tracks.collectAsState()
    val listeler by Kutuphane.playlists.collectAsState()
    val pods by PodcastRepo.podcastlar.collectAsState()
    val bolumler by PodcastRepo.bolumler.collectAsState()
    val k = remember(q) { q.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.map(::ara) }
    fun uyar(s: String) = k.isNotEmpty() && ara(s).let { h -> k.all { it in h } }
    val sk = remember(sarkilar, k) { sarkilar.filter { uyar(it.title + " " + it.artist + " " + it.album.orEmpty()) } }
    val sanatcilar = remember(sarkilar, k) { sarkilar.map { anaSanatci(it.artist) }.filter { it.isNotBlank() && uyar(it) }.distinctBy { it.lowercase(subplay.TR) }.take(12) }
    val lk = remember(listeler, k) { listeler.filter { uyar(it.name) } }
    val pk = remember(pods, k) { pods.filter { uyar(it.ad + " " + it.yazar) } }
    val bk = remember(bolumler, k) { bolumler.filter { uyar(it.baslik) }.sortedByDescending { it.tarih }.take(20) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BaslikSatiri("\"$q\"", "Kütüphanende bulunanlar") {
                FilledTonalButton({ EkleDurumu.metin = q; EkleDurumu.otomatikAra++; Gezinti.git(Sayfa.Ekle) }) {
                    Icon(Icons.Default.Search, null); Text("  YouTube'da ara")
                }
            }
        }
        if (sk.isEmpty() && lk.isEmpty() && pk.isEmpty() && bk.isEmpty() && sanatcilar.isEmpty()) item { BosDurum("Kütüphanende bulunamadı", "Sağ üstten YouTube'da arayabilirsin") }
        if (sanatcilar.isNotEmpty() || lk.isNotEmpty() || pk.isNotEmpty()) item {
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(sanatcilar) { a ->
                    val l = sarkilar.filter { anaSanatci(it.artist).equals(a, true) }
                    ListeKarti(a, "Sanatçı · ${l.size} şarkı", l.firstNotNullOfOrNull { Kutuphane.kapak(it) }, Icons.Default.Person,
                        onCal = { Oynatici.sarkilariCal(l, karisik = true) }) { Gezinti.git(Sayfa.Sanatci(a)) }
                }
                items(lk) { p ->
                    ListeKarti(p.name, "Liste · ${p.trackIds.size} şarkı", Kutuphane.listeKapak(p) ?: p.trackIds.firstNotNullOfOrNull { id -> Kutuphane.sarki(id)?.let { Kutuphane.kapak(it) } },
                        Icons.Default.QueueMusic, listeMenusu(p)) { Gezinti.git(Sayfa.Liste(p.id)) }
                }
                items(pk) { p -> ListeKarti(p.ad, "Podcast", p.kapak, Icons.Default.Mic) { Gezinti.git(Sayfa.PodcastSayfasi(p.id)) } }
            }
        }
        if (sk.isNotEmpty()) {
            item { Text("Şarkılar (${sk.size})", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold) }
            items(sk.take(100), key = { "s" + it.id }) { t ->
                // Aramadan çalınca sıra tüm kütüphaneden devam eder
                SarkiSatiri(t, null, menu = { sarkiMenusu(t, null, sarkilar) }, onCal = { Oynatici.sarkilariCal(sarkilar, t.id) },
                    modifier = Modifier.padding(horizontal = 14.dp))
            }
        }
        if (bk.isNotEmpty()) {
            item { Text("Podcast bölümleri", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold) }
            items(bk, key = { "b" + it.id }) { b -> BolumSatiri(b, podcastAdi = true) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

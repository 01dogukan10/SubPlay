package subplay.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import subplay.Ayarlar
import subplay.Kutuphane
import subplay.Oge
import subplay.Oynatici
import subplay.PodcastRepo
import subplay.SozBilgi
import subplay.Sozler
import subplay.Tur
import subplay.sureYaz

/** Öğenin kapak kaynağı. */
fun kapakKaynagi(o: Oge?): Any? = when (o?.tur) {
    null -> null
    Tur.SARKI -> Kutuphane.sarki(o.trackId!!)?.let { Kutuphane.kapak(it) } ?: o.videoId?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    Tur.ONERI, Tur.ONIZLEME -> "https://i.ytimg.com/vi/${o.videoId}/mqdefault.jpg"
    Tur.BOLUM -> PodcastRepo.bolum(o.bolumId!!)?.let { b -> b.kapak ?: PodcastRepo.podcast(b.podcastId)?.kapak }
}

@Composable
fun CalarCubugu(onRenk: (Color) -> Unit) {
    val o by Oynatici.simdi.collectAsState()
    val caliyor by Oynatici.caliyor.collectAsState()
    val konum by Oynatici.konum.collectAsState()
    val sure by Oynatici.sure.collectAsState()
    val yukleniyor by Oynatici.yukleniyor.collectAsState()
    val karisik by Ayarlar.karisik.collectAsState()
    val tekrar by Ayarlar.tekrar.collectAsState()
    val akilli by Ayarlar.akilli.collectAsState()
    val radyo by Oynatici.radyo.collectAsState()
    val ses by Ayarlar.ses.collectAsState()
    val panel by Ayarlar.panel.collectAsState()
    val listeler by Kutuphane.playlists.collectAsState()
    val uyku by Oynatici.uykuBitis.collectAsState()
    val uykuSon by Oynatici.uykuSarkiSonu.collectAsState()
    val hiz by Ayarlar.podcastHiz.collectAsState()
    val oneriAliniyor by Oynatici.oneriAliniyor.collectAsState()
    var surukle by remember { mutableStateOf<Float?>(null) }
    val podcast = o?.tur == Tur.BOLUM
    val begendi = o?.let { cur -> when (cur.tur) {
        Tur.SARKI -> listeler.find { it.id == Kutuphane.BEGENI_ID }?.trackIds?.contains(cur.trackId) == true
        else -> false
    } } ?: false

    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            // Sol: şarkı bilgisi
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                KapakResmi(kapakKaynagi(o), 58.dp, pikselBoyut = 200, renkAl = onRenk)
                Column(Modifier.weight(1f, fill = false).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (o?.tur == Tur.ONERI) Text("✦ ", color = MaterialTheme.colorScheme.primary)
                        Text(o?.baslik ?: "Bir şey çalmıyor", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(o?.sanatci.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = o?.tur == Tur.SARKI && o?.sanatci?.isNotBlank() == true) {
                            o?.let { Gezinti.git(Sayfa.Sanatci(subplay.anaSanatci(it.sanatci))) }
                        })
                    when (o?.tur) {
                        Tur.ONERI -> Text("Akıllı karıştırma önerisi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Tur.ONIZLEME -> Text("Önizleme (kütüphanede değil)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        else -> {}
                    }
                }
                if (o != null && !podcast) {
                    if (o?.tur == Tur.ONERI || o?.tur == Tur.ONIZLEME) {
                        IconButton({ o?.let { Oynatici.kutuphaneyeEkle(it, Ayarlar.indirerekEkle.value) }; Mesajlar.goster("Kütüphaneye eklendi") }) {
                            Icon(Icons.Default.Add, "Kütüphaneye ekle")
                        }
                    }
                    IconButton({ Oynatici.begen() }) {
                        Icon(if (begendi) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Beğen",
                            tint = if (begendi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // Orta: kontroller
            Column(Modifier.weight(1.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (podcast) {
                        TextButton({
                            val h = listOf(0.8f, 1f, 1.2f, 1.5f, 1.75f, 2f); Oynatici.podcastHiz(h[(h.indexOfFirst { it >= hiz - 0.01f } + 1) % h.size])
                        }) { Text("${"%.2f".format(hiz).trimEnd('0').trimEnd('.', ',')}×") }
                        IconButton({ Oynatici.ileriGeri(-15_000) }) { Icon(Icons.Default.Replay10, "15 sn geri") }
                    } else {
                        IconButton({ Oynatici.karisikAyarla(!karisik) }) {
                            Icon(Icons.Default.Shuffle, "Karışık", tint = if (karisik) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(Oynatici::onceki) { Icon(Icons.Default.SkipPrevious, "Önceki", Modifier.size(28.dp)) }
                    FilledIconButton(Oynatici::oynatDuraklat, Modifier.size(46.dp), shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface)) {
                        if (yukleniyor) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.surface)
                        else Icon(if (caliyor) Icons.Default.Pause else Icons.Default.PlayArrow, if (caliyor) "Duraklat" else "Çal", Modifier.size(28.dp))
                    }
                    IconButton(Oynatici::sonraki) { Icon(Icons.Default.SkipNext, "Sonraki", Modifier.size(28.dp)) }
                    if (podcast) {
                        IconButton({ Oynatici.ileriGeri(30_000) }) { Icon(Icons.Default.Forward30, "30 sn ileri") }
                    } else {
                        IconButton(Oynatici::tekrarDegistir) {
                            Icon(if (tekrar == 2) Icons.Default.RepeatOne else Icons.Default.Repeat, "Tekrar",
                                tint = if (tekrar > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val gk = surukle?.let { (it * sure).toLong() } ?: konum
                    Text(sureYaz(gk), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    Slider(
                        value = surukle ?: if (sure > 0) (konum.toFloat() / sure).coerceIn(0f, 1f) else 0f,
                        onValueChange = { surukle = it },
                        onValueChangeFinished = { surukle?.let { Oynatici.git((it * sure).toLong()) }; surukle = null },
                        enabled = sure > 0,
                        modifier = Modifier.weight(1f).height(20.dp).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = MaterialTheme.colorScheme.primary),
                    )
                    Text(sureYaz(sure), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
                }
            }
            // Sağ: ekstralar
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (!podcast) IconButton({ Oynatici.akilliAyarla(!akilli) }) {
                    if (oneriAliniyor) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.AutoAwesome, "Akıllı karıştırma", tint = if (akilli) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (radyo) IconButton(Oynatici::radyoKapat) { Icon(Icons.Default.Radio, "Radyo açık (kapat)", tint = MaterialTheme.colorScheme.primary) }
                UykuDugmesi(uyku, uykuSon)
                IconButton({ Ayarlar.panel.value = if (panel == "soz") "" else "soz" }) {
                    Icon(Icons.Default.Lyrics, "Sözler", tint = if (panel == "soz") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ Ayarlar.panel.value = if (panel == "sira") "" else "sira" }) {
                    Icon(Icons.Default.QueueMusic, "Sıra", tint = if (panel == "sira") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(::miniDegistir) { Icon(Icons.Default.PictureInPictureAlt, "Mini oynatıcı (Ctrl+M)", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                var onceki by remember { mutableStateOf(80) }
                IconButton({ if (ses > 0) { onceki = ses; Oynatici.sesAyarla(0) } else Oynatici.sesAyarla(onceki.coerceAtLeast(10)) }) {
                    Icon(when { ses == 0 -> Icons.Default.VolumeOff; ses < 50 -> Icons.Default.VolumeDown; else -> Icons.Default.VolumeUp }, "Ses")
                }
                Slider(ses / 100f, { Oynatici.sesAyarla((it * 100).toInt()) }, Modifier.width(110.dp),
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
private fun UykuDugmesi(uyku: Long?, uykuSon: Boolean) {
    var acik by remember { mutableStateOf(false) }
    val kalan by produceState(0L, uyku) { while (uyku != null) { value = uyku - System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    Box {
        IconButton({ acik = true }) {
            if (uyku != null) Text("${(kalan / 60_000) + 1}dk", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            else Icon(Icons.Default.Bedtime, "Uyku zamanlayıcısı", tint = if (uykuSon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(acik, { acik = false }) {
            Text("Uyku zamanlayıcısı", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontWeight = FontWeight.SemiBold)
            listOf(10, 15, 30, 45, 60, 90).forEach { dk -> DropdownMenuItem(text = { Text("$dk dakika") }, onClick = { acik = false; Oynatici.uykuAyarla(dk); Mesajlar.goster("$dk dakika sonra duracak") }) }
            DropdownMenuItem(text = { Text("Şarkı bitince") }, onClick = { acik = false; Oynatici.uykuSarkiSonundaAyarla(); Mesajlar.goster("Bu şarkı bitince duracak") })
            if (uyku != null || uykuSon) DropdownMenuItem(text = { Text("Kapat") }, onClick = { acik = false; Oynatici.uykuAyarla(null) })
        }
    }
}

// ================= Sağ panel: sözler ve sıra =================

@Composable
fun SagPanel(tur: String, renk: Color, genislik: androidx.compose.ui.unit.Dp = 360.dp) {
    val arka by animateColorAsState(renk, tween(600))
    Column(
        Modifier.width(genislik).fillMaxHeight().padding(8.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(arka.copy(alpha = 0.45f), MaterialTheme.colorScheme.surfaceContainer)))
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (tur == "soz") "Sözler" else "Sıradaki", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (tur == "sira") TextButton(Oynatici::temizle) { Text("Temizle") }
            IconButton({ Ayarlar.panel.value = "" }) { Icon(Icons.Default.Close, "Kapat") }
        }
        if (tur == "soz") SozPaneli() else SiraPaneli()
    }
}

@Composable
private fun SozPaneli() {
    val o by Oynatici.simdi.collectAsState()
    val cur = o
    if (cur == null) { BosDurum("Bir şey çalmıyor"); return }
    if (cur.tur == Tur.BOLUM) {
        val b = PodcastRepo.bolum(cur.bolumId!!)
        Text(b?.aciklama?.ifBlank { null } ?: "Açıklama yok", Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            style = MaterialTheme.typography.bodyMedium)
        return
    }
    val anahtar = cur.trackId ?: "yt_${cur.videoId}"
    val sozler by produceState<SozBilgi?>(null, anahtar) {
        value = null
        // Süre biliniyorsa doğru kaydın sözleri seçilir; birkaç saniye bekle, gelmezse süresiz ara
        var ms = 0L
        for (k in 0 until 25) { ms = Oynatici.sure.value; if (ms > 0 && Oynatici.simdi.value?.no == cur.no) break; kotlinx.coroutines.delay(200) }
        value = withContext(Dispatchers.IO) { runCatching { Sozler.getir(anahtar, cur.baslik, cur.sanatci, (ms / 1000).toInt()) }.getOrDefault(SozBilgi(emptyList(), null)) }
    }
    val s = sozler
    when {
        s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        s.enstrumantal -> BosDurum("♪ Enstrümantal ♪")
        s.bos -> BosDurum("Sözler bulunamadı", "${cur.sanatci} - ${cur.baslik}")
        s.zamanli -> ZamanliSozler(anahtar, s)
        else -> Text(s.duz.orEmpty(), Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp)
    }
}

@Composable
private fun ZamanliSozler(anahtar: String, s: SozBilgi) {
    val konum by Oynatici.konum.collectAsState()
    val otomatik by Ayarlar.sozKaydirma.collectAsState()
    var kaydirma by remember(anahtar) { mutableStateOf(Sozler.kaydirma(anahtar)) }
    val aktif = s.satirlar.indexOfLast { it.first <= konum - kaydirma }.coerceAtLeast(0)
    val durum = rememberLazyListState()
    LaunchedEffect(aktif, otomatik) { if (otomatik) runCatching { durum.animateScrollToItem((aktif - 3).coerceAtLeast(0)) } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = durum) {
                item { Spacer(Modifier.height(12.dp)) }
                itemsIndexed(s.satirlar) { i, (ms, metin) ->
                    val renk by animateColorAsState(when {
                        i == aktif -> MaterialTheme.colorScheme.onSurface
                        i < aktif -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    })
                    Text(metin.ifBlank { "♪" }, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { Oynatici.git(ms + kaydirma) }.padding(vertical = 6.dp),
                        color = renk, fontSize = if (i == aktif) 21.sp else 19.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                }
                item { Spacer(Modifier.height(120.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton({ kaydirma -= 500; Sozler.kaydirmaAyarla(anahtar, kaydirma) }) { Text("−0,5 sn") }
            Text("${if (kaydirma > 0) "+" else ""}${"%.1f".format(kaydirma / 1000.0)}", style = MaterialTheme.typography.labelSmall)
            TextButton({ kaydirma += 500; Sozler.kaydirmaAyarla(anahtar, kaydirma) }) { Text("+0,5 sn") }
            TextButton({ Ayarlar.sozKaydirma.value = !otomatik }) { Text(if (otomatik) "Kaydır: açık" else "Kaydır: kapalı", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun SiraPaneli() {
    val sira by Oynatici.sira.collectAsState()
    val indeks by Oynatici.indeks.collectAsState()
    val radyo by Oynatici.radyo.collectAsState()
    val durum = rememberLazyListState()
    LaunchedEffect(Unit) { if (indeks > 0) durum.scrollToItem(indeks) }
    if (sira.isEmpty()) { BosDurum("Sıra boş"); return }
    if (radyo) Text("📻 Radyo açık: benzer şarkılar kendiliğinden eklenir", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = 8.dp), state = durum) {
            itemsIndexed(sira, key = { _, o -> o.no }) { i, o ->
                val aktif = i == indeks
                ContextMenuArea(items = {
                    buildList {
                        add(ContextMenuItem("Çal") { Oynatici.atla(i) })
                        if (i > 0) add(ContextMenuItem("Yukarı taşı") { Oynatici.tasi(i, i - 1) })
                        if (i < sira.lastIndex) add(ContextMenuItem("Aşağı taşı") { Oynatici.tasi(i, i + 1) })
                        if (i != indeks) add(ContextMenuItem("Sonra çal") { Oynatici.tasi(i, if (i > indeks) indeks + 1 else indeks) })
                        add(ContextMenuItem("Sıradan çıkar") { Oynatici.siradanCikar(o.no) })
                        if (o.tur == Tur.ONERI || o.tur == Tur.ONIZLEME) add(ContextMenuItem("Kütüphaneye ekle") { Oynatici.kutuphaneyeEkle(o, false) })
                    }
                }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (aktif) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                        .focusProperties { canFocus = false }
                        .clickable { Oynatici.atla(i) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        KapakResmi(kapakKaynagi(o), 38.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text((if (o.tur == Tur.ONERI) "✦ " else "") + o.baslik, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (aktif) MaterialTheme.colorScheme.primary else if (i < indeks) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (aktif) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium)
                            Text(o.sanatci + if (o.kuyrukta && i > indeks) " · sıraya eklendi" else "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!aktif) IconButton({ Oynatici.siradanCikar(o.no) }, Modifier.size(28.dp)) { Icon(Icons.Default.Close, "Çıkar", Modifier.size(14.dp)) }
                    }
                }
                if (aktif && i < sira.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(durum), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

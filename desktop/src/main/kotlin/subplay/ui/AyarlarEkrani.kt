package subplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import subplay.Ayarlar
import subplay.Esitleme
import subplay.Guncelleme
import subplay.Mpv
import subplay.Oynatici
import subplay.Sistem
import subplay.Yollar
import subplay.Ytdlp
import java.text.SimpleDateFormat
import java.util.Date

@Composable
private fun AyarBolumu(baslik: String, icerik: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(horizontal = 24.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
        Text(baslik, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        icerik()
    }
}

@Composable
fun AyarlarEkrani() {
    val kapsam = rememberCoroutineScope()
    val vurgu by Ayarlar.vurgu.collectAsState()
    val tepsi by Ayarlar.trayKapat.collectAsState()
    val gizli by Ayarlar.gizli.collectAsState()
    val bicim by Ayarlar.indirBicim.collectAsState()
    val klasor by Ayarlar.muzikKlasoru.collectAsState()
    val esAcik by Ayarlar.esitlemeAcik.collectAsState()
    val dosyaEs by Ayarlar.dosyaEsitle.collectAsState()
    val eslesmeler by Esitleme.eslesmeler.collectAsState()
    val sonEs by Esitleme.sonEsitleme.collectAsState()
    val otoIndir by Ayarlar.podcastOtoIndir.collectAsState()
    val otoSil by Ayarlar.podcastOtoSil.collectAsState()
    val pDil by Ayarlar.podcastDil.collectAsState()
    var ytSurum by remember { mutableStateOf("…") }
    var ytGuncelleniyor by remember { mutableStateOf(false) }
    val guncelleme by Guncelleme.durum.collectAsState()
    LaunchedEffect(Unit) { ytSurum = Ytdlp.surum() }
    val tarih = remember { SimpleDateFormat("d MMM HH:mm", subplay.TR) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BaslikSatiri("Ayarlar", "SubPlay ${Sistem.surum}")

        AyarBolumu("Telefonla eşitleme (aynı Wi-Fi)") {
            Text("Telefon ve bilgisayar aynı Wi-Fi'deyken kütüphane, listeler, beğeniler, podcast abonelikleri ve istatistikler kendiliğinden eşitlenir.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AyarSatiri("Eşitleme açık", null, esAcik) { Ayarlar.esitlemeAcik.value = it; if (it) Esitleme.baslat() else Esitleme.durdur() }
            AyarSatiri("Şarkı dosyalarını da aktar", "Telefonda indirilmiş şarkılar bilgisayara da iner (Wi-Fi üzerinden, internet harcamaz)", dosyaEs) { Ayarlar.dosyaEsitle.value = it }
            Spacer(Modifier.height(8.dp))
            if (eslesmeler.isEmpty()) Text("Henüz eşleşen telefon yok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            eslesmeler.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("📱 ${e.ad}", fontWeight = FontWeight.Medium)
                        Text(if (e.sonEsitleme > 0) "Son eşitleme: ${tarih.format(Date(e.sonEsitleme))}" else "Henüz eşitlenmedi",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton({ Diyalog.goster { OnayDiyalogu("Eşleşmeyi kaldır", "${e.ad} artık bu bilgisayarla eşitlenmeyecek.") { Esitleme.eslesmeyiKaldir(e.cihazId) } } }) { Text("Kaldır") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button({ Esitleme.kodUret(); Diyalog.goster { EslestirmeDiyalogu() } }, enabled = esAcik) { Text("Telefon eşleştir") }
            if (sonEs > 0) Text("Bu oturumda son eşitleme: ${tarih.format(Date(sonEs))}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }

        AyarBolumu("GitHub ile eşitle (her yerden)") { GitHubEsitlemeAyari() }

        AyarBolumu("Görünüm") {
            Text("Vurgu rengi")
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VURGULAR.forEachIndexed { i, v ->
                    Box(Modifier.size(32.dp).clip(CircleShape).background(v.renk).clickable { Ayarlar.vurgu.value = i }
                        .then(if (i == vurgu) Modifier.border(3.dp, Color.White, CircleShape) else Modifier))
                }
            }
            AyarSatiri("Kapatınca sistem tepsisinde çalmaya devam et", "Pencereyi kapatınca müzik durmaz; tepsideki simgeden geri açarsın", tepsi) { Ayarlar.trayKapat.value = it }
        }

        AyarBolumu("Ekolayzır") { Ekolayzir() }

        AyarBolumu("Dinleme") {
            AyarSatiri("Gizli dinleme", "Açıkken dinlediklerin istatistiklere ve önerilere sayılmaz", gizli) { Ayarlar.gizli.value = it }
        }

        AyarBolumu("İndirme") {
            Text("Müzik klasörü", fontWeight = FontWeight.Medium)
            Text(Yollar.muzik.absolutePath, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                OutlinedButton({ dosyaSec("Müzik klasörü seç", klasor = true)?.let { Ayarlar.muzikKlasoru.value = it.absolutePath; Mesajlar.goster("Yeni indirmeler bu klasöre gidecek. Var olan dosyalar taşınmadı.") } }) { Text("Değiştir…") }
                OutlinedButton({ runCatching { java.awt.Desktop.getDesktop().open(Yollar.muzik) } }) { Text("Klasörü aç") }
                if (klasor.isNotBlank()) TextButton({ Ayarlar.muzikKlasoru.value = "" }) { Text("Varsayılana dön") }
            }
            Text("İndirme biçimi", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                FilterChip(bicim == "m4a", { Ayarlar.indirBicim.value = "m4a" }, label = { Text("M4A (her yerde çalar)") })
                FilterChip(bicim == "opus", { Ayarlar.indirBicim.value = "opus" }, label = { Text("Opus (biraz daha kaliteli)") })
            }
            Text("YouTube aracı: yt-dlp $ytSurum", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({
                    ytGuncelleniyor = true
                    kapsam.launch { val s = Ytdlp.gerekirseGuncelle(zorla = true); ytSurum = Ytdlp.surum(); ytGuncelleniyor = false; Mesajlar.goster(s ?: "Güncel") }
                }, enabled = !ytGuncelleniyor) { Text("YouTube aracını güncelle") }
                if (ytGuncelleniyor) CircularProgressIndicator(Modifier.size(18.dp))
            }
        }

        AyarBolumu("Podcast") {
            AyarSatiri("Yeni bölümleri kendiliğinden indir", null, otoIndir) { Ayarlar.podcastOtoIndir.value = it }
            AyarSatiri("Dinlenen bölümün dosyasını sil", null, otoSil) { Ayarlar.podcastOtoSil.value = it }
            Text("Öneri dili", modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                FilterChip(pDil.isBlank(), { Ayarlar.podcastDil.value = "" }, label = { Text("Otomatik") })
                FilterChip(pDil == "tr", { Ayarlar.podcastDil.value = "tr" }, label = { Text("Türkçe") })
                FilterChip(pDil == "en", { Ayarlar.podcastDil.value = "en" }, label = { Text("İngilizce") })
            }
        }

        AyarBolumu("Güncelleme") {
            Text(guncelleme.ifBlank { "SubPlay ${Sistem.surum}" })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton({ kapsam.launch { Guncelleme.denetle(sessiz = false) } }) { Text("Güncellemeleri denetle") }
                if (Guncelleme.yeni.value != null) Button({ kapsam.launch { Guncelleme.kur() } }) { Text("Şimdi güncelle") }
            }
        }

        AyarBolumu("Hakkında") {
            Text("Veriler: ${Yollar.veri.absolutePath}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Ses oynatıcı: ${Mpv.bul()?.path ?: "bulunamadı"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Klavye: Boşluk çal/duraklat · Ctrl+→/← sonraki/önceki · Ctrl+F ara · Ctrl+L sözler · Ctrl+Q sıra",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            TextButton({ webAc("https://github.com/01dogukan10/SubPlay") }) { Text("GitHub sayfası") }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun EslestirmeDiyalogu() {
    val kod by Esitleme.kod.collectAsState()
    val eslesmeler by Esitleme.eslesmeler.collectAsState()
    val ilkSayi = remember { eslesmeler.size }
    LaunchedEffect(eslesmeler.size) { if (eslesmeler.size > ilkSayi) Diyalog.kapat() }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("Telefon eşleştir") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("Telefonda SubPlay → Ayarlar → Bilgisayarla eşitle → bu bilgisayarı seç ve kodu gir:", style = MaterialTheme.typography.bodyMedium)
                Text(kod?.chunked(3)?.joinToString(" ") ?: "—", fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 16.dp))
                Text("Bilgisayar: ${Esitleme.cihazAdi()} (${Esitleme.yerelAdresler().joinToString()} : ${Esitleme.port})",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Kod 10 dakika geçerli. Telefon ve bilgisayar aynı Wi-Fi'de olmalı.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (Sistem.windows) Text("Windows güvenlik duvarı sorarsa \"Özel ağlar\" için izin ver.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton({ Esitleme.kodUret() }) { Text("Yeni kod") } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Kapat") } },
    )
}

@Composable
fun Ekolayzir() {
    val acik by Ayarlar.eqAcik.collectAsState()
    val profil by Ayarlar.eqProfil.collectAsState()
    val bantlar = remember { mutableStateListOf<Int>().apply { addAll(Oynatici.eqBantlari()) } }
    AyarSatiri("Ekolayzır açık", null, acik) { Oynatici.eqAyarla(it, bantlar.toList(), profil) }
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Oynatici.EQ_PROFILLER.keys.forEach { ad ->
            FilterChip(profil == ad, {
                val d = Oynatici.EQ_PROFILLER.getValue(ad)
                bantlar.clear(); bantlar.addAll(d)
                Oynatici.eqAyarla(true, d, ad)
            }, label = { Text(ad, style = MaterialTheme.typography.labelSmall) })
        }
    }
    Row(Modifier.fillMaxWidth().height(200.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        bantlar.forEachIndexed { i, g ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp)) {
                Text("${if (g > 0) "+" else ""}$g", style = MaterialTheme.typography.labelSmall)
                Box(Modifier.height(150.dp).width(56.dp), contentAlignment = Alignment.Center) {
                    Slider(
                        value = g.toFloat(), onValueChange = { bantlar[i] = it.toInt() },
                        onValueChangeFinished = { Oynatici.eqAyarla(true, bantlar.toList(), "Özel") },
                        valueRange = -12f..12f, steps = 23,
                        modifier = Modifier.requiredWidth(150.dp).graphicsLayerRotate(),
                    )
                }
                val f = Oynatici.EQ_FREKANS[i]
                Text(if (f >= 1000) "${f / 1000}k" else "$f", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Kaydırıcıyı dikey göstermek için -90° döndür. */
fun Modifier.graphicsLayerRotate(): Modifier = this.then(Modifier.graphicsLayer(rotationZ = -90f))


@Composable
fun GitHubEsitlemeAyari() {
    val kapsam = rememberCoroutineScope()
    val bagli by subplay.GistEsitleme.bagli.collectAsState()
    val hesap by subplay.GistEsitleme.hesap.collectAsState()
    val son by subplay.GistEsitleme.sonEsitleme.collectAsState()
    val durum by subplay.GistEsitleme.durum.collectAsState()
    val tarih = remember { SimpleDateFormat("d MMM HH:mm", subplay.TR) }
    Text("Telefon ve bilgisayar farklı ağlarda (mobil veride, başka Wi-Fi'de) olsa da eşitlenir. Veriler kendi GitHub hesabında, sadece senin görebildiğin gizli bir notta durur. Şarkı dosyaları aktarılmaz; karşı taraf şarkıyı YouTube'dan çalar.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    if (bagli) {
        Text("✓ Bağlı: $hesap", fontWeight = FontWeight.Medium)
        Text(durum.ifBlank { if (son > 0) "Son eşitleme: ${tarih.format(Date(son))}" else "Henüz eşitlenmedi" },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button({ kapsam.launch { subplay.GistEsitleme.esitle(sessiz = false) } }) { Text("Şimdi eşitle") }
            OutlinedButton({ subplay.GistEsitleme.cikisYap() }) { Text("Bağlantıyı kaldır") }
        }
    } else {
        Button({ Diyalog.goster { GitHubBaglanDiyalogu() } }) { Text("GitHub ile bağlan") }
    }
}

@Composable
fun GitHubBaglanDiyalogu() {
    val kapsam = rememberCoroutineScope()
    var kod by remember { mutableStateOf<subplay.GitHubGiris.Kod?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf("") }
    var elle by remember { mutableStateOf(!subplay.GitHubGiris.hazir) }
    LaunchedEffect(elle) {
        if (elle) return@LaunchedEffect
        runCatching {
            val k = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { subplay.GitHubGiris.kodAl() }
            kod = k
            webAc(k.adres)
            val t = subplay.GitHubGiris.bekle(k)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { subplay.GistEsitleme.tokenIleBaglan(t) }
            Diyalog.kapat()
            Mesajlar.goster("GitHub'a bağlandı, eşitleniyor…")
        }.onFailure { hata = it.message }
    }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("GitHub ile bağlan") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (!elle) {
                    Text("Tarayıcıda açılan GitHub sayfasına bu kodu yaz ve onayla:")
                    Text(kod?.kullaniciKodu ?: "…", fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 16.dp))
                    kod?.let { k -> TextButton({ webAc(k.adres) }) { Text(k.adres) } }
                    Text("Onaylayınca bu pencere kendiliğinden kapanır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton({ elle = true }) { Text("Kod yerine anahtar (token) gir") }
                } else {
                    Text("GitHub → Settings → Developer settings → Personal access tokens (classic) → yalnızca \"gist\" izniyle bir anahtar oluştur ve buraya yapıştır.",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton({ webAc("https://github.com/settings/tokens/new?scopes=gist&description=SubPlay") }) { Text("Anahtar sayfasını aç") }
                    androidx.compose.material3.OutlinedTextField(token, { token = it }, singleLine = true, label = { Text("Anahtar") }, modifier = Modifier.fillMaxWidth())
                }
                hata?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            if (elle) TextButton({
                hata = null
                kapsam.launch {
                    runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { subplay.GistEsitleme.tokenIleBaglan(token) } }
                        .onSuccess { Diyalog.kapat(); Mesajlar.goster("GitHub'a bağlandı, eşitleniyor…") }
                        .onFailure { hata = it.message }
                }
            }, enabled = token.isNotBlank()) { Text("Bağlan") }
        },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

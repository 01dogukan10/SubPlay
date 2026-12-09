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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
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
import subplay.Discord
import subplay.Lastfm
import subplay.Esitleme
import subplay.Guncelleme
import subplay.Kutuphane
import subplay.Spotify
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
            val neon by Ayarlar.neon.collectAsState()
            val siyah by Ayarlar.siyah.collectAsState()
            AyarSatiri("Neon efekti", "Renkli geçişler ve parlayan kenarlar", neon) { Ayarlar.neon.value = it }
            AyarSatiri("Tam siyah", "Arka plan tamamen siyah (OLED ekranlar için). Neon ile birlikte de olur.", siyah) { Ayarlar.siyah.value = it }
            AyarSatiri("Kapatınca sistem tepsisinde çalmaya devam et", "Pencereyi kapatınca müzik durmaz; tepsideki simgeden geri açarsın", tepsi) { Ayarlar.trayKapat.value = it }
        }

        AyarBolumu("Ekolayzır") { Ekolayzir() }

        AyarBolumu("Dinleme") {
            val dengeleme by Ayarlar.dengeleme.collectAsState()
            val gecis by Ayarlar.gecisSn.collectAsState()
            AyarSatiri("Gizli dinleme", "Açıkken dinlediklerin istatistiklere ve önerilere sayılmaz", gizli) { Ayarlar.gizli.value = it }
            AyarSatiri("Ses dengeleme", "Yüksek ve kısık şarkılar aynı seviyede çalar", dengeleme) { Ayarlar.dengeleme.value = it }
            Text("Yumuşak geçiş", modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            Text("Şarkı biterken ses yavaşça kısılır, sonraki yavaşça açılır", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
                listOf(0 to "Kapalı", 3 to "3 sn", 5 to "5 sn", 8 to "8 sn", 12 to "12 sn").forEach { (sn, ad) ->
                    FilterChip(gecis == sn, { Ayarlar.gecisSn.value = sn }, label = { Text(ad) })
                }
            }
        }

        AyarBolumu("Spotify") { SpotifyAyari() }

        if (Discord.UYGULAMA_ID.isNotBlank() || Lastfm.hazir) AyarBolumu("Discord ve Last.fm") { PaylasimAyari() }

        AyarBolumu("İndirme") {
            Text("Müzik klasörü", fontWeight = FontWeight.Medium)
            Text(Yollar.muzik.absolutePath, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                OutlinedButton({ dosyaSec("Müzik klasörü seç", klasor = true)?.let { Ayarlar.muzikKlasoru.value = it.absolutePath; Mesajlar.goster("Yeni indirmeler bu klasöre gidecek. Var olan dosyalar taşınmadı.") } }) { Text("Değiştir…") }
                OutlinedButton({ runCatching { java.awt.Desktop.getDesktop().open(Yollar.muzik) } }) { Text("Klasörü aç") }
                if (klasor.isNotBlank()) TextButton({ Ayarlar.muzikKlasoru.value = "" }) { Text("Varsayılana dön") }
            }
            val kalite by Ayarlar.kalite.collectAsState()
            Text("Kalite", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                FilterChip(kalite == "dusuk", { Ayarlar.kalite.value = "dusuk" }, label = { Text("Düşük (küçük dosya)") })
                FilterChip(kalite == "normal", { Ayarlar.kalite.value = "normal" }, label = { Text("Normal (M4A)") })
                FilterChip(kalite == "yuksek", { Ayarlar.kalite.value = "yuksek" }, label = { Text("Yüksek (Opus)") })
            }
            Text("İndirmelere ve internetten çalmaya uygulanır. Düşük, yavaş internette takılmayı azaltır.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("YouTube aracı: yt-dlp $ytSurum", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({
                    ytGuncelleniyor = true
                    kapsam.launch { val s = Ytdlp.gerekirseGuncelle(zorla = true); ytSurum = Ytdlp.surum(); ytGuncelleniyor = false; Mesajlar.goster(s ?: "Güncel") }
                }, enabled = !ytGuncelleniyor) { Text("YouTube aracını güncelle") }
                if (ytGuncelleniyor) CircularProgressIndicator(Modifier.size(18.dp))
            }
        }

        AyarBolumu("Kütüphane bakımı") { BakimAyari() }

        AyarBolumu("Yedek") {
            Text("Şarkılar, kapaklar, listeler ve podcast abonelikleri seçtiğin klasöre \"SubPlay yedek\" adıyla kopyalanır. Telefondaki yedekle aynı biçimde: telefonun yedeğini buradan, bunu telefondan geri yükleyebilirsin.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button({ dosyaSec("Yedeğin konacağı klasör", klasor = true)?.let { Kutuphane.yedekle(it, true); Mesajlar.goster("Yedekleniyor… (Ekle sayfasında ilerlemesi görünür)") } }) { Text("Yedekle") }
                OutlinedButton({ dosyaSec("Yedeğin konacağı klasör", klasor = true)?.let { Kutuphane.yedekle(it, false); Mesajlar.goster("Yedekleniyor…") } }) { Text("Şarkı dosyaları olmadan yedekle") }
                OutlinedButton({ dosyaSec("\"SubPlay yedek\" klasörünü seç", klasor = true)?.let { Kutuphane.yedektenYukle(it); Mesajlar.goster("Geri yükleniyor…") } }) { Text("Yedekten geri yükle") }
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
            Text("Klavye: Boşluk çal/duraklat · Ctrl+→/← sonraki/önceki · Ctrl+F ara · Ctrl+L sözler · Ctrl+Q sıra · Ctrl+M mini oynatıcı",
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
                var duvar by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) { duvar = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { linuxGuvenlikDuvari() } }
                duvar?.let { duvar ->
                    Text("Bu bilgisayarda güvenlik duvarı ($duvar) açık. Telefon bulamazsa terminalde şunu bir kez çalıştır:",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    val komut = if (duvar == "ufw") "sudo ufw allow 47390:47399/tcp && sudo ufw allow 47391/udp"
                        else "sudo firewall-cmd --permanent --add-port=47390-47399/tcp --add-port=47391/udp && sudo firewall-cmd --reload"
                    Text(komut, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    TextButton({ panoya(komut); Mesajlar.goster("Komut kopyalandı") }) { Text("Komutu kopyala") }
                }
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
    Row(Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        valueRange = -12f..12f,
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


@Composable
fun SpotifyAyari() {
    val kapsam = rememberCoroutineScope()
    val bagli by Spotify.bagli.collectAsState()
    val id by Ayarlar.spotifyClientId.collectAsState()
    var hata by remember { mutableStateOf<String?>(null) }
    var bekliyor by remember { mutableStateOf(false) }
    Text("Giriş yapmadan Spotify listelerinin ilk 100 şarkısı gelir. Giriş yaparsan listenin tamamı ve beğendiğin şarkılar gelir. Telefondaki Spotify uygulama kimliğinin (Client ID) aynısını kullanabilirsin.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (bagli) {
        Text("✓ Spotify'a giriş yapıldı", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button({ Kutuphane.spotifyBegenilenleriAktar(Ayarlar.indirerekEkle.value); Mesajlar.goster("Beğenilenler okunuyor…") }) { Text("Beğendiğim şarkıları aktar") }
            OutlinedButton({ Spotify.cikis() }) { Text("Çıkış yap") }
        }
    } else {
        androidx.compose.material3.OutlinedTextField(id, { Ayarlar.spotifyClientId.value = it.trim() }, Modifier.fillMaxWidth().padding(top = 8.dp),
            singleLine = true, label = { Text("Spotify Client ID") })
        Text("developer.spotify.com/dashboard → uygulaman → Redirect URI olarak ${Spotify.REDIRECT} kayıtlı olmalı (telefonda da aynısı).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Button({
                hata = null; bekliyor = true
                kapsam.launch { runCatching { Spotify.giris() }.onFailure { hata = it.message }; bekliyor = false }
            }, enabled = id.isNotBlank() && !bekliyor) { Text("Spotify ile giriş yap") }
            TextButton({ webAc("https://developer.spotify.com/dashboard") }) { Text("Spotify paneli") }
            if (bekliyor) Text("Tarayıcıda onayla…", style = MaterialTheme.typography.bodySmall)
        }
    }
    hata?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun PaylasimAyari() {
    val discord by Ayarlar.discord.collectAsState()
    val oturum by Ayarlar.lastfmOturum.collectAsState()
    val kullanici by Ayarlar.lastfmKullanici.collectAsState()
    val lastfmAcik by Ayarlar.lastfmAcik.collectAsState()
    val durum by Lastfm.girisDurumu.collectAsState()
    if (Discord.UYGULAMA_ID.isNotBlank())
        AyarSatiri("Discord'da göster", "Discord açıkken arkadaşların ne dinlediğini görür", discord) { Ayarlar.discord.value = it; Ayarlar.kaydet() }
    if (!Lastfm.hazir) return
    Text("Last.fm", fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp, top = 10.dp))
    if (oturum.isNotBlank()) {
        AyarSatiri("Dinlediklerimi Last.fm'e kaydet", "Hesap: $kullanici", lastfmAcik) { Ayarlar.lastfmAcik.value = it; Ayarlar.kaydet() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 8.dp)) {
            TextButton({ webAc("https://www.last.fm/user/$kullanici") }) { Text("Profilimi aç") }
            TextButton({ Lastfm.cikisYap() }) { Text("Çıkış yap") }
        }
    } else {
        Text("Giriş yaparsan dinlediğin şarkılar Last.fm hesabına da kaydedilir. İnternet yokken dinlediklerin sonra gönderilir.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, top = 6.dp)) {
            Button({ Lastfm.girisYap(::webAc) }) { Text("Last.fm ile giriş yap") }
            durum?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp)) }
        }
    }
}

private fun boyut(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(b / (1L shl 20).toDouble())
    else -> "${b / 1024} KB"
}

@Composable
fun BakimAyari() {
    var d by remember { mutableStateOf<Kutuphane.Depolama?>(null) }
    var yenile by remember { mutableStateOf(0) }
    LaunchedEffect(yenile) { d = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Kutuphane.depolama() } }
    val x = d
    if (x == null) Text("Hesaplanıyor…") else {
        Text("İndirilen şarkılar: ${x.sarkiSayisi} şarkı · ${boyut(x.muzikBayt)}")
        Text("Podcast bölümleri: ${boyut(x.podcastBayt)} · Geçici dosyalar: ${boyut(x.onbellekBayt)}")
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton({ Diyalog.goster { DinlenmeyenlerDiyalogu { yenile++ } } }) { Text("Uzun süredir dinlemediğin indirmeleri temizle…") }
        OutlinedButton({ Diyalog.goster { CiftlerDiyalogu() } }) { Text("İki kez eklenmiş şarkıları birleştir…") }
        OutlinedButton({ Diyalog.goster { AdDuzeltmeDiyalogu() } }) { Text("Şarkı adlarını düzelt (Official Video, VEVO…)…") }
        OutlinedButton({ Kutuphane.onbellegiTemizle(); yenile++; Mesajlar.goster("Geçici dosyalar silindi") }) { Text("Geçici dosyaları temizle") }
    }
}

@Composable
private fun DinlenmeyenlerDiyalogu(bitti: () -> Unit) {
    val l = remember { Kutuphane.dinlenmeyenIndirmeler(90) }
    val bayt = remember(l) { l.sumOf { Kutuphane.dosya(it)?.length() ?: 0L } }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("90 gündür dinlemediğin indirmeler") },
        text = {
            Column {
                Text(if (l.isEmpty()) "Hepsini yakın zamanda dinlemişsin, silinecek bir şey yok." else
                    "${l.size} şarkının dosyası silinsin mi? (${boyut(bayt)}) Şarkılar kütüphanede kalır, çalınca internetten gelir.")
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
                    items(l.size) { i -> Text("${l[i].artist} - ${l[i].title}", style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton({ Diyalog.kapat(); l.forEach(Kutuphane::dosyayiSil); bitti(); Mesajlar.goster("${l.size} dosya silindi") }, enabled = l.isNotEmpty()) { Text("Dosyaları sil") } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

@Composable
private fun CiftlerDiyalogu() {
    val g = remember { Kutuphane.ciftler() }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("İki kez eklenmiş şarkılar") },
        text = {
            Column {
                Text(if (g.isEmpty()) "Çift şarkı yok." else "${g.size} şarkı birden çok kez eklenmiş. Birleştirince indirilmiş olan kalır, listeler ona bağlanır.")
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
                    items(g.size) { i -> Text("${g[i].first().artist} - ${g[i].first().title} (${g[i].size} kez)", style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton({ Diyalog.kapat(); Mesajlar.goster("${Kutuphane.ciftleriBirlestir()} kopya kaldırıldı") }, enabled = g.isNotEmpty()) { Text("Birleştir") } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

@Composable
private fun AdDuzeltmeDiyalogu() {
    val l = remember { Kutuphane.adDuzeltmeleri() }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("Şarkı adlarını düzelt") },
        text = {
            Column {
                Text(if (l.isEmpty()) "Düzeltilecek ad yok." else "${l.size} şarkının adı düzeltilecek:")
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 300.dp).padding(top = 8.dp)) {
                    items(l.size) { i ->
                        val a = l[i]
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text("${a.track.artist} - ${a.track.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("→ ${a.yeniSanatci} - ${a.yeniAd}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ Diyalog.kapat(); Kutuphane.adlariDuzelt(l); Mesajlar.goster("${l.size} ad düzeltildi") }, enabled = l.isNotEmpty()) { Text("Hepsini düzelt") } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}


/** Linux'ta açık güvenlik duvarı (ufw / firewalld), yoksa null. */
fun linuxGuvenlikDuvari(): String? {
    if (!Sistem.linux) return null
    fun acik(ad: String) = runCatching {
        val p = ProcessBuilder("systemctl", "is-active", ad).redirectErrorStream(true).start()
        p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
        p.inputStream.bufferedReader().readText().trim() == "active"
    }.getOrDefault(false)
    return when { acik("ufw") -> "ufw"; acik("firewalld") -> "firewalld"; else -> null }
}

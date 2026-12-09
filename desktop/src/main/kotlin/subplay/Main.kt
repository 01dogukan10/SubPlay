package subplay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import subplay.ui.AyarlarEkrani
import subplay.ui.CalarCubugu
import subplay.ui.Diyalog
import subplay.ui.EkleDurumu
import subplay.ui.EkleEkrani
import subplay.ui.Gezinti
import subplay.ui.IstatistikEkrani
import subplay.ui.KutuphaneEkrani
import subplay.ui.ListeEkrani
import subplay.ui.ListelerEkrani
import subplay.ui.Mesajlar
import subplay.ui.OzelListeEkrani
import subplay.ui.PodcastSayfasi
import subplay.ui.PodcastlarEkrani
import subplay.ui.SagPanel
import subplay.ui.SanatciEkrani
import subplay.ui.Sayfa
import subplay.ui.SubPlayTema
import subplay.ui.YeniCikanlarEkrani
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import kotlin.system.exitProcess

private var kilit: FileLock? = null
private const val TEK_PORT = 47389

/** Pencereyi öne getirme isteği (ikinci kez açılınca, tepsiden, KDE medya denetiminden). */
val gosterIstegi = kotlinx.coroutines.flow.MutableStateFlow(0)
/** Pencere açık mı (tepsiden gizlenip açılabilir). */
val pencereGorunur = kotlinx.coroutines.flow.MutableStateFlow(true)
/** Uygulamadan çıkma isteği (tepsi menüsü, Çıkış düğmesi). */
val cikisIstegi = kotlinx.coroutines.flow.MutableStateFlow(false)

/** Aynı anda iki SubPlay açılmasın. */
private fun tekOrnek(): Boolean = runCatching {
    val f = RandomAccessFile(File(Yollar.veri, ".kilit"), "rw")
    kilit = f.channel.tryLock()
    kilit != null
}.getOrDefault(true)

/** Zaten açık olana "pencereni göster" der. Ulaşabildiyse true. */
private fun acikOlanaHaberVer(mesaj: String = "GOSTER"): Boolean = runCatching {
    java.net.Socket().use { s ->
        s.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), TEK_PORT), 1500)
        s.getOutputStream().write((mesaj.replace("\n", " ") + "\n").toByteArray()); s.getOutputStream().flush()
    }
    true
}.getOrDefault(false)

/** İkinci açılışların haberini dinle. */
private fun haberDinle() {
    Thread({
        runCatching {
            val ss = java.net.ServerSocket(TEK_PORT, 10, java.net.InetAddress.getLoopbackAddress())
            while (true) {
                ss.accept().use { k ->
                    val satir = k.getInputStream().bufferedReader().readLine().orEmpty()
                    when {
                        satir.startsWith("GOSTER") -> gosterIstegi.value++
                        // Başka açılışta tıklanan liste bağlantısı
                        satir.startsWith("LISTE ") -> ListePaylasimi.coz(satir.removePrefix("LISTE "))?.let { ListePaylasimi.gelen.value = it; gosterIstegi.value++ }
                    }
                }
            }
        }
    }, "tek-ornek").apply { isDaemon = true; start() }
}

fun main(args: Array<String>) {
    System.setProperty("skiko.renderApi", System.getProperty("skiko.renderApi") ?: if (Sistem.windows) "DIRECT3D" else "OPENGL")
    // subplay://liste/… bağlantısıyla açıldıysa
    val listeArg = args.firstOrNull { ListePaylasimi.coz(it) != null }
    if (!tekOrnek()) {
        // Zaten açık: onun penceresini öne getir (tepsiye gizlenmiş olsa bile)
        if (!acikOlanaHaberVer(if (listeArg != null) "LISTE $listeArg" else "GOSTER"))
            javax.swing.JOptionPane.showMessageDialog(null, "SubPlay zaten açık.", "SubPlay", javax.swing.JOptionPane.INFORMATION_MESSAGE)
        exitProcess(0)
    }
    haberDinle()
    listeArg?.let { ListePaylasimi.gelen.value = ListePaylasimi.coz(it) }
    LinuxKisayol.olustur()
    BaglantiKaydi.kaydet()
    Oynatici.baslat()
    Esitleme.baslat()
    GistEsitleme.baslat()
    PodcastRepo.zamanla()
    Kutuphane.acilistaYenile()
    Guncelleme.zamanla()
    Mpris.baslat()
    Discord.baslat()
    Lastfm.baslat()
    Tepsi.baslat()
    MedyaTuslari.baslat()
    arkaPlan.launch { runCatching { Ytdlp.hazirla(); Ytdlp.gerekirseGuncelle() } }
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { Oynatici.kapat(); PodcastRepo.kaydetSimdi(); Ayarlar.kaydet(); MedyaTuslari.durdur() } })

    application {
        val ikon = remember { runCatching { BitmapPainter(Thread.currentThread().contextClassLoader.getResourceAsStream("ikon.png")!!.use(::loadImageBitmap)) }.getOrNull() }
        val gorunur by pencereGorunur.collectAsState()
        val kdeTepsi by Tepsi.aktif.collectAsState()
        val pencereBilgi = remember { runCatching { JSONObject(Ayarlar.sonPencere.value) }.getOrNull() }
        // Pencere ekrandan büyük olmasın (küçük ekranlı dizüstüler)
        val ekran = remember { runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull() }
        val enW = ekran?.width ?: 1280; val enH = ekran?.height ?: 820
        val durum = rememberWindowState(
            placement = if (pencereBilgi?.optBoolean("buyuk") == true || (pencereBilgi == null && enW < 1300)) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize((pencereBilgi?.optInt("w", 1280) ?: 1280).coerceAtMost(enW).dp, (pencereBilgi?.optInt("h", 820) ?: 820).coerceAtMost(enH).dp),
            position = if (pencereBilgi?.has("x") == true) WindowPosition(pencereBilgi.optInt("x").coerceIn(0, (enW - 200).coerceAtLeast(0)).dp,
                pencereBilgi.optInt("y").coerceIn(0, (enH - 200).coerceAtLeast(0)).dp) else WindowPosition(Alignment.Center),
        )
        val caliyor by Oynatici.caliyor.collectAsState()
        val simdi by Oynatici.simdi.collectAsState()
        val tepsiKapat by Ayarlar.trayKapat.collectAsState()
        val mini by subplay.ui.miniAcik.collectAsState()
        LaunchedEffect(Unit) { Mpris.pencereyiGoster = { gosterIstegi.value++ } }
        LaunchedEffect(Unit) { gosterIstegi.collect { if (it > 0) { subplay.ui.miniAcik.value = false; pencereGorunur.value = true; durum.isMinimized = false } } }

        fun cikis() {
            runCatching {
                Ayarlar.sonPencere.value = JSONObject().put("w", durum.size.width.value.toInt()).put("h", durum.size.height.value.toInt())
                    .put("x", durum.position.x.value.toInt()).put("y", durum.position.y.value.toInt())
                    .put("buyuk", durum.placement == WindowPlacement.Maximized).toString()
            }
            Oynatici.kapat(); PodcastRepo.kaydetSimdi(); Ayarlar.kaydet(); Esitleme.durdur(); MedyaTuslari.durdur(); Mpris.durdur(); Discord.durdur(); Tepsi.durdur()
            exitApplication()
        }
        LaunchedEffect(Unit) { cikisIstegi.collect { if (it) cikis() } }

        if (isTraySupported && ikon != null && !kdeTepsi) {
            Tray(
                icon = ikon,
                tooltip = simdi?.let { "${it.baslik} — ${it.sanatci}" } ?: "SubPlay",
                onAction = { gosterIstegi.value++ },
                menu = {
                    Item("SubPlay'i göster", onClick = { if (subplay.ui.miniAcik.value) subplay.ui.miniDegistir() else gosterIstegi.value++ })
                    Item(if (mini) "Mini oynatıcıyı kapat" else "Mini oynatıcı", onClick = { subplay.ui.miniDegistir() })
                    Separator()
                    Item(if (caliyor) "Duraklat" else "Çal", onClick = { Oynatici.oynatDuraklat() })
                    Item("Sonraki", onClick = { Oynatici.sonraki() })
                    Item("Önceki", onClick = { Oynatici.onceki() })
                    Separator()
                    Item("Çıkış", onClick = { cikis() })
                },
            )
        }

        Window(
            onCloseRequest = { if (tepsiKapat && (isTraySupported || kdeTepsi)) pencereGorunur.value = false else cikis() },
            state = durum,
            visible = gorunur,
            title = simdi?.let { "${it.baslik} · ${it.sanatci} — SubPlay" } ?: "SubPlay",
            icon = ikon,
            onPreviewKeyEvent = ::kisayol,
            onKeyEvent = ::bosluk,
        ) {
            window.minimumSize = java.awt.Dimension(minOf(900, enW), minOf(600, enH))
            val istek by gosterIstegi.collectAsState()
            LaunchedEffect(istek) { if (istek > 0) { kotlinx.coroutines.delay(150); window.toFront(); window.requestFocus() } }
            SubPlayTema { AnaEkran() }
        }
        if (mini) subplay.ui.MiniOynaticiPenceresi(ikon)
    }
}

/** Klavye kısayolları (yazı yazarken boşluk tuşu metne gider). */
private fun kisayol(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when {
        e.isCtrlPressed && e.key == Key.DirectionRight -> { Oynatici.sonraki(); true }
        e.isCtrlPressed && e.key == Key.DirectionLeft -> { Oynatici.onceki(); true }
        e.isCtrlPressed && e.key == Key.F -> { genelAramaOdak.value++; true }
        e.isCtrlPressed && e.key == Key.L -> { Ayarlar.panel.value = if (Ayarlar.panel.value == "soz") "" else "soz"; true }
        e.isCtrlPressed && e.key == Key.M -> { subplay.ui.miniDegistir(); true }
        e.isCtrlPressed && e.key == Key.Q -> { Ayarlar.panel.value = if (Ayarlar.panel.value == "sira") "" else "sira"; true }
        e.isCtrlPressed && e.key == Key.DirectionUp -> { Oynatici.sesAyarla(Ayarlar.ses.value + 5); true }
        e.isCtrlPressed && e.key == Key.DirectionDown -> { Oynatici.sesAyarla(Ayarlar.ses.value - 5); true }
        e.key == Key.MediaPlayPause -> { Oynatici.oynatDuraklat(); true }
        e.key == Key.MediaNext -> { Oynatici.sonraki(); true }
        e.key == Key.MediaPrevious -> { Oynatici.onceki(); true }
        else -> false
    }
}

/** Ctrl+F: kenar çubuğundaki genel aramaya odaklan. */
val genelAramaOdak = kotlinx.coroutines.flow.MutableStateFlow(0)

/** Boşluk: çal/duraklat. Metin alanı tuşu kullanırsa buraya gelmez. */
private fun bosluk(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when {
        e.key == Key.Spacebar -> { Oynatici.oynatDuraklat(); true }
        e.isCtrlPressed && e.key == Key.A -> subplay.ui.Secim.tumunuSec?.let { it(); true } ?: false
        e.key == Key.Escape -> subplay.ui.Secim.birak?.let { it(); true } ?: false
        else -> false
    }
}

@Composable
private fun AnaEkran() {
    val panel by Ayarlar.panel.collectAsState()
    val mpvYok by Oynatici.mpvYok.collectAsState()
    val esDurum by Esitleme.durum.collectAsState()
    var renk by remember { mutableStateOf(Color(0xFF2A2A33)) }
    var dar by remember { mutableStateOf(false) }
    val yogunluk = androidx.compose.ui.platform.LocalDensity.current.density
    LaunchedEffect(Unit) { Bildirim.akis.collect { Mesajlar.goster(it) } }
    subplay.ui.GelenListeDiyalogu()
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            if (mpvYok) Text(
                if (Sistem.windows) "Ses oynatıcı (mpv) bulunamadı. SubPlay'i yeniden kurmayı dene."
                else "Ses çalmak için mpv gerekli. Kurmak için: sudo pacman -S mpv  (Ubuntu/Mint: sudo apt install mpv). Kurunca kendiliğinden bağlanır.",
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(10.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            Row(Modifier.weight(1f).onSizeChanged { dar = it.width < 1200 * yogunluk }) {
                YanMenu(if (dar) 200.dp else 240.dp)
                val neon = subplay.ui.LocalNeon.current
                Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(subplay.ui.sayfaArkaPlani())
                    .then(if (neon) Modifier.border(1.dp, subplay.ui.neonKenar(), RoundedCornerShape(12.dp)) else Modifier)) {
                    Column {
                        if (Gezinti.geriVar) IconButton(Gezinti::geri, Modifier.padding(start = 8.dp, top = 4.dp).size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                        }
                        Box(Modifier.weight(1f)) {
                            when (val s = Gezinti.sayfa) {
                                Sayfa.Kutuphane -> KutuphaneEkrani()
                                Sayfa.Listeler -> ListelerEkrani()
                                is Sayfa.Liste -> ListeEkrani(s.id)
                                is Sayfa.Ozel -> OzelListeEkrani(s.tur)
                                Sayfa.Ekle -> EkleEkrani()
                                Sayfa.Podcastlar -> PodcastlarEkrani()
                                is Sayfa.PodcastSayfasi -> PodcastSayfasi(s.id)
                                Sayfa.Istatistik -> IstatistikEkrani()
                                Sayfa.Ayarlar -> AyarlarEkrani()
                                Sayfa.YeniCikanlar -> YeniCikanlarEkrani()
                                is Sayfa.Sanatci -> SanatciEkrani(s.ad)
                                is Sayfa.Album -> subplay.ui.AlbumEkrani(s.ad, s.sanatci)
                                is Sayfa.Arama -> subplay.ui.AramaEkrani(s.q)
                            }
                        }
                    }
                    MesajKutusu(Modifier.align(Alignment.BottomCenter))
                }
                if (panel.isNotBlank()) SagPanel(panel, renk, if (dar) 290.dp else 360.dp)
                else Spacer(Modifier.width(8.dp))
            }
            if (esDurum.isNotBlank()) Text(esDurum, Modifier.fillMaxWidth().padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
            CalarCubugu(onRenk = { renk = it })
        }
    }
    Diyalog.icerik?.invoke()
}

@Composable
private fun MesajKutusu(modifier: Modifier) {
    val m = Mesajlar.simdi
    LaunchedEffect(m?.no) { if (m != null) { delay(if (m.eylem != null) 7000 else 3500); if (Mesajlar.simdi?.no == m.no) Mesajlar.simdi = null } }
    if (m != null) Snackbar(
        modifier.padding(16.dp).width(520.dp),
        action = m.eylem?.let { e -> { TextButton({ Mesajlar.simdi = null; e() }) { Text(m.eylemAdi ?: "Tamam", color = MaterialTheme.colorScheme.inversePrimary) } } },
    ) { Text(m.metin, maxLines = 3, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun YanMenu(genislik: androidx.compose.ui.unit.Dp) {
    val listeler by Kutuphane.playlists.collectAsState()
    val gorevler by Kutuphane.gorevler.collectAsState()
    val bolumler by PodcastRepo.bolumler.collectAsState()
    val yeniBolum = bolumler.count { it.yeni }
    Column(Modifier.width(genislik).fillMaxHeight().padding(8.dp)) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("SubPlay", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        }
        GenelArama()
        MenuOgesi(Icons.Default.LibraryMusic, "Kütüphane", Gezinti.sayfa == Sayfa.Kutuphane) { Gezinti.git(Sayfa.Kutuphane) }
        MenuOgesi(Icons.Default.Add, "Ekle", Gezinti.sayfa == Sayfa.Ekle, rozet = gorevler.size.takeIf { it > 0 }?.toString()) { Gezinti.git(Sayfa.Ekle); EkleDurumu.odak++ }
        MenuOgesi(Icons.Default.QueueMusic, "Listeler", Gezinti.sayfa == Sayfa.Listeler) { Gezinti.git(Sayfa.Listeler) }
        MenuOgesi(Icons.Default.Mic, "Podcastler", Gezinti.sayfa == Sayfa.Podcastlar || Gezinti.sayfa is Sayfa.PodcastSayfasi,
            rozet = yeniBolum.takeIf { it > 0 }?.toString()) { Gezinti.git(Sayfa.Podcastlar) }
        MenuOgesi(Icons.Default.BarChart, "İstatistikler", Gezinti.sayfa == Sayfa.Istatistik) { Gezinti.git(Sayfa.Istatistik) }
        MenuOgesi(Icons.Default.Settings, "Ayarlar", Gezinti.sayfa == Sayfa.Ayarlar) { Gezinti.git(Sayfa.Ayarlar) }
        HorizontalDivider(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Listelerin", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            IconButton({ Diyalog.goster { subplay.ui.MetinDiyalogu("Yeni liste", etiket = "Liste adı", tamam = "Oluştur") { Gezinti.git(Sayfa.Liste(Kutuphane.listeOlustur(it))) } } },
                Modifier.size(30.dp)) { Icon(Icons.Default.Add, "Yeni liste", Modifier.size(18.dp)) }
        }
        val sabit by Ayarlar.sabitListeler.collectAsState()
        val sirali = remember(listeler, sabit) {
            val sb = sabit.split(',').filter { it.isNotBlank() }
            sb.mapNotNull { id -> listeler.find { it.id == id } } + listeler.filter { it.id !in sb }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(sirali, key = { it.id }) { p ->
                MenuOgesi(
                    when { p.id == Kutuphane.BEGENI_ID -> Icons.Default.Favorite; p.karisim != null -> Icons.Default.MergeType; else -> Icons.Default.QueueMusic },
                    (if (p.id in sabit.split(',')) "📌 " else "") + p.name, (Gezinti.sayfa as? Sayfa.Liste)?.id == p.id, kucuk = true,
                ) { Gezinti.git(Sayfa.Liste(p.id)) }
            }
        }
        MenuOgesi(Icons.Default.PowerSettingsNew, "SubPlay'den çık", false, kucuk = true) { cikisIstegi.value = true }
    }
}

/** Kenar çubuğundaki genel arama kutusu (Ctrl+F). */
@Composable
private fun GenelArama() {
    var q by remember { mutableStateOf("") }
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    val odak by genelAramaOdak.collectAsState()
    LaunchedEffect(odak) { if (odak > 0) runCatching { fr.requestFocus() } }
    val s = Gezinti.sayfa
    LaunchedEffect(s) { if (s !is Sayfa.Arama) q = "" }
    androidx.compose.material3.TextField(
        q, { yeni ->
            q = yeni
            if (yeni.isNotBlank()) { if (Gezinti.sayfa is Sayfa.Arama) Gezinti.degistir(Sayfa.Arama(yeni)) else Gezinti.git(Sayfa.Arama(yeni)) }
            else if (Gezinti.sayfa is Sayfa.Arama) Gezinti.geri()
        },
        Modifier.fillMaxWidth().padding(bottom = 8.dp).height(54.dp).focusRequester(fr), singleLine = true,
        placeholder = { Text("Ara  (Ctrl+F)", style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(23.dp), textStyle = MaterialTheme.typography.bodyMedium,
        colors = androidx.compose.material3.TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
private fun MenuOgesi(ikon: ImageVector, ad: String, secili: Boolean, kucuk: Boolean = false, rozet: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(if (kucuk) 36.dp else 44.dp).clip(RoundedCornerShape(8.dp))
            .background(if (secili) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ikon, null, Modifier.size(if (kucuk) 18.dp else 22.dp), tint = if (secili) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(ad, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (secili) FontWeight.SemiBold else FontWeight.Normal,
            style = if (kucuk) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
        if (rozet != null) Text(rozet, Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 7.dp, vertical = 1.dp),
            color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
    }
}

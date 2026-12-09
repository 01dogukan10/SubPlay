package com.dogukan.muzik.ui

import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PhonelinkErase
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Share
import com.dogukan.muzik.data.siraAnahtari
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Image
import androidx.activity.result.PickVisualMediaRequest
import com.dogukan.muzik.data.Siralama
import com.dogukan.muzik.data.sirala
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dogukan.muzik.MainViewModel
import com.dogukan.muzik.data.DownloadTask
import com.dogukan.muzik.data.Playlist
import com.dogukan.muzik.data.SearchResult
import com.dogukan.muzik.data.Track
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val TR = Locale("tr")

/** Arama anahtarı: büyük/küçük harf ve Türkçe karakter farkı gözetmez (ğ=g, ş=s, ı=i, ö=o, ü=u, ç=c). */
fun ara(s: String): String = s.lowercase(Locale("tr")).map {
    when (it) { 'ğ' -> 'g'; 'ş' -> 's'; 'ı' -> 'i'; 'ö' -> 'o'; 'ü' -> 'u'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
}.joinToString("")


@Composable
fun App(
    vm: MainViewModel,
    sekmeIstegi: String? = null,
    onSekmeAcildi: () -> Unit = {},
    sharedUrl: String?,
    onSharedConsumed: () -> Unit,
    sharedList: String?,
    onSharedListConsumed: () -> Unit,
    tema: TemaAyar,
    onTema: (TemaAyar) -> Unit,
) {
    val tracks by vm.repo.tracks.collectAsStateWithLifecycle()
    val playlists by vm.repo.playlists.collectAsStateWithLifecycle()
    val downloads by vm.repo.downloads.collectAsStateWithLifecycle()
    val player by vm.ui.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val spotifyBagli by com.dogukan.muzik.data.SpotifyApi.bagli.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val neon = LocalNeon.current

    // Son açık ekranı hatırla: uygulama tekrar açılınca kaldığın sekme / çalma listesi açılır
    val ekranPref = remember { ctx.getSharedPreferences("ekran", android.content.Context.MODE_PRIVATE) }
    // Ayarlar açık kaldıysa kütüphaneden başla
    var tab by rememberSaveable { mutableIntStateOf(ekranPref.getInt("tab", 0).let { if (it in 1..2) it else 0 }) }
    var openPlaylistId by rememberSaveable { mutableStateOf(ekranPref.getString("liste", null)) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var openSmart by rememberSaveable { mutableStateOf(ekranPref.getString("akilli", null)) }
    var openGrup by rememberSaveable { mutableStateOf(ekranPref.getString("grup", null)) } // "sanatci|Ad" ya da "album|Ad"
    // Açık kalan liste / sanatçı / albüm artık yoksa ana sayfaya dön
    LaunchedEffect(openPlaylistId, playlists) {
        if (openPlaylistId != null && playlists.none { it.id == openPlaylistId }) openPlaylistId = null
    }
    LaunchedEffect(openGrup, tracks) {
        val g = openGrup ?: return@LaunchedEffect
        val (tur, ad) = g.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val var_ = if (tur == "album") tracks.any { it.album == ad }
            else tracks.any { com.dogukan.muzik.data.anaSanatci(it.artist).equals(ad, ignoreCase = true) }
        if (!var_) openGrup = null
    }
    LaunchedEffect(tab, openPlaylistId, openSmart, openGrup) {
        ekranPref.edit().putInt("tab", tab).putString("liste", openPlaylistId)
            .putString("akilli", openSmart).putString("grup", openGrup).apply()
    }
    var showEq by rememberSaveable { mutableStateOf(false) }
    var adDuzeltmeler by remember { mutableStateOf<List<com.dogukan.muzik.data.AdDuzeltme>?>(null) }
    val uyku by vm.uyku.collectAsStateWithLifecycle()
    val istatistikSurum by com.dogukan.muzik.data.Istatistik.get(ctx).surum.collectAsStateWithLifecycle()
    val begeniler = remember(playlists) {
        playlists.find { it.id == com.dogukan.muzik.data.MusicRepository.BEGENI_ID }?.trackIds?.toSet() ?: emptySet()
    }
    val begen: (Track) -> Unit = { t ->
        Toast.makeText(ctx, if (vm.repo.toggleLike(t.id)) "Beğendiklerim'e eklendi" else "Beğendiklerim'den çıkarıldı", Toast.LENGTH_SHORT).show()
    }
    val sira by vm.sira.collectAsStateWithLifecycle()
    var libSort by remember { mutableStateOf(vm.repo.siralama("kutuphane", Siralama.YENI)) }

    var showAdd by remember { mutableStateOf(false) }
    var addInitial by remember { mutableStateOf("") }
    var showBulk by remember { mutableStateOf(false) }
    var notices by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(Unit) { vm.repo.notices.collect { notices = notices + it } }
    var bulkInitial by remember { mutableStateOf("") }
    var pickPlaylistFor by remember { mutableStateOf<List<Track>?>(null) }
    var confirmDelete by remember { mutableStateOf<List<Track>?>(null) }      // kütüphaneden kaldır
    var confirmFileDelete by remember { mutableStateOf<List<Track>?>(null) }  // sadece telefondan sil
    var indirAyari by remember { mutableStateOf(vm.repo.indirVarsayilan) }
    val setIndir: (Boolean) -> Unit = { indirAyari = it; vm.repo.indirVarsayilan = it }
    var editTrack by remember { mutableStateOf<Track?>(null) }

    // Kapak: diske bakmadan (kaydırmayı hızlandırır); eksikse yer tutucu görünür
    val coverOf: (Track) -> File? = remember(vm) { { t: Track -> vm.repo.kapakDosyasi(t) } }
    val toast: (String) -> Unit = { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    // "Geri al" çubuğu: silme / çıkarma işlemleri birkaç saniye geri alınabilir
    val snack = remember { SnackbarHostState() }
    val snackScope = rememberCoroutineScope()
    val geriAlinabilir: (String, () -> Unit) -> Unit = { mesaj, geriAl ->
        snackScope.launch {
            snack.currentSnackbarData?.dismiss()
            if (snack.showSnackbar(mesaj, actionLabel = "Geri al", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) geriAl()
        }
    }
    val kutuphanedenKaldir: (List<Track>) -> Unit = { list ->
        val geri = vm.kaldir(list)
        geriAlinabilir(if (list.size == 1) "\"${list[0].title}\" kaldırıldı" else "${list.size} şarkı kaldırıldı", geri)
    }
    var showDepolama by rememberSaveable { mutableStateOf(false) }
    var showCiftler by remember { mutableStateOf(false) }
    var karisimDuzenle by remember { mutableStateOf<Playlist?>(null) }
    var zilIcin by remember { mutableStateOf<Track?>(null) }
    var yillikOzet by remember { mutableStateOf(false) }
    val gizli by vm.gizli.collectAsStateWithLifecycle()
    // Telefondaki müzik klasörünü seç
    val klasorSec = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.repo.telefondanEkle(uri) }
    val sabitler by vm.repo.sabitler.collectAsStateWithLifecycle()
    val podcastlar by vm.pod.podcastlar.collectAsStateWithLifecycle()
    val bolumler by vm.pod.bolumler.collectAsStateWithLifecycle()
    val sonListeler by vm.repo.sonListeler.collectAsStateWithLifecycle()
    LaunchedEffect(openPlaylistId) { openPlaylistId?.let { vm.repo.listeAcildi(it) } }

    // Bildirimden "yeni podcast bölümü" ile açıldıysa Podcast sekmesine geç
    LaunchedEffect(sekmeIstegi) {
        if (sekmeIstegi == "podcast") { tab = 2; showPlayer = false; onSekmeAcildi() }
        if (sekmeIstegi == "listeler") { tab = 1; openPlaylistId = null; openSmart = null; showPlayer = false; onSekmeAcildi() }
    }
    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            addInitial = sharedUrl
            showAdd = true
            tab = 0
            onSharedConsumed()
        }
    }

    LaunchedEffect(sharedList) {
        if (sharedList != null) {
            bulkInitial = sharedList
            showBulk = true
            tab = 0
            onSharedListConsumed()
        }
    }

    BackHandler(enabled = showPlayer && !showQueue) { showPlayer = false }
    BackHandler(enabled = showQueue) { showQueue = false }
    BackHandler(enabled = !showPlayer && tab == 1 && openPlaylistId != null) { openPlaylistId = null }
    BackHandler(enabled = !showPlayer && tab == 1 && openSmart != null) { openSmart = null }
    BackHandler(enabled = showLyrics) { showLyrics = false }
    BackHandler(enabled = !showPlayer && tab == 0 && openGrup != null) { openGrup = null }
    BackHandler(enabled = showEq) { showEq = false }

    val trackMenu: @Composable (Track, () -> Unit) -> Unit = { t, close ->
        DropdownMenuItem(text = { Text("Sıradaki olarak çal") }, onClick = {
            close(); vm.queueTracks(listOf(t), basa = true); toast("Sıradaki olarak çalacak")
        })
        DropdownMenuItem(text = { Text("Sıraya ekle") }, onClick = {
            close(); vm.queueTracks(listOf(t), basa = false); toast("Sıraya eklendi")
        })
        DropdownMenuItem(text = { Text(if (t.id in begeniler) "Beğenmekten vazgeç" else "Beğen") }, onClick = { close(); begen(t) })
        DropdownMenuItem(text = { Text("Listeye ekle") }, onClick = { close(); pickPlaylistFor = listOf(t) })
        if (t.artist.isNotBlank()) {
            DropdownMenuItem(text = { Text("Sanatçıya git") }, onClick = {
                close(); openGrup = "sanatci|" + com.dogukan.muzik.data.anaSanatci(t.artist); tab = 0; openPlaylistId = null
            })
        }
        t.album?.let { al ->
            DropdownMenuItem(text = { Text("Albüme git") }, onClick = { close(); openGrup = "album|$al"; tab = 0; openPlaylistId = null })
        }
        DropdownMenuItem(text = { Text("Adını düzenle") }, onClick = { close(); editTrack = t })
        DropdownMenuItem(text = { Text("Paylaş") }, onClick = { close(); Paylas.dosyalar(ctx, t.title, listOf(vm.repo.fileOf(t))) })
        if (!t.indirildi) {
            DropdownMenuItem(text = { Text("İndir") }, onClick = { close(); vm.repo.downloadTracks(listOf(t)); toast("İndiriliyor") })
        } else {
            DropdownMenuItem(text = { Text("Telefondan sil") }, onClick = { close(); confirmFileDelete = listOf(t) })
        }
        DropdownMenuItem(text = { Text("Bu şarkıdan radyo başlat") }, onClick = { close(); vm.radyoBaslat(t) })
        if (t.indirildi) DropdownMenuItem(text = { Text("Zil sesi yap") }, onClick = { close(); zilIcin = t })
        DropdownMenuItem(text = { Text("Kütüphaneden kaldır") }, onClick = { close(); kutuphanedenKaldir(listOf(t)) })
    }

    Box(Modifier.fillMaxSize().background(arkaPlan())) {
      // Şeffaf zeminde yazı/simge rengi temaya göre olsun (koyu modda siyah kalmasın)
      CompositionLocalProvider(LocalContentColor provides c.onBackground, LocalAkilli provides player.akilli) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            containerColor = Color.Transparent,
            contentColor = c.onBackground,
            floatingActionButton = {
                if (tab == 0) {
                    FloatingActionButton(
                        onClick = { addInitial = ""; showAdd = true },
                        shape = CircleShape,
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                        modifier = Modifier.neonCerceve(CircleShape),
                    ) { Icon(Icons.Default.Add, contentDescription = "Şarkı ekle") }
                }
            },
            bottomBar = {
                Column {
                    if (player.title != null) MiniPlayer(player, vm, onOpen = { showPlayer = true })
                    NavigationBar(
                        containerColor = if (neon) c.surface.copy(alpha = 0.85f) else c.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.onPrimary, indicatorColor = c.primary,
                            selectedTextColor = c.primary,
                        )
                        NavigationBarItem(
                            selected = tab == 0, onClick = { tab = 0 }, colors = itemColors,
                            icon = { Icon(Icons.Default.LibraryMusic, null) }, label = { Text("Kütüphane") },
                        )
                        NavigationBarItem(
                            selected = tab == 1, onClick = { tab = 1 }, colors = itemColors,
                            icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) }, label = { Text("Listeler") },
                        )
                        NavigationBarItem(
                            selected = tab == 2, onClick = { tab = 2 }, colors = itemColors,
                            icon = { Icon(Icons.Default.Podcasts, null) }, label = { Text("Podcast") },
                        )
                        NavigationBarItem(
                            selected = tab == 3, onClick = { tab = 3 }, colors = itemColors,
                            icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Ayarlar") },
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val openPl = playlists.find { it.id == openPlaylistId }
                when {
                    tab == 0 && openGrup != null -> {
                        val (tur, ad) = openGrup!!.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        val liste = remember(openGrup, tracks) {
                            if (tur == "album") tracks.filter { it.album == ad }
                            else tracks.filter { com.dogukan.muzik.data.anaSanatci(it.artist).equals(ad, ignoreCase = true) }
                                .sirala(Siralama.AD_AZ)
                        }
                        val albumler = remember(liste) { liste.mapNotNull { it.album }.distinct() }
                        SmartListScreen(
                            ad,
                            if (tur == "album") "Albüm" + (liste.firstOrNull()?.artist?.let { " · $it" } ?: "")
                            else "Sanatçı" + if (albumler.isNotEmpty()) " · ${albumler.size} albüm" else "",
                            liste, coverOf, player.currentId, player.shuffle, vm::toggleShuffle,
                            onPlay = { l, i, sh -> vm.playTracks(l, i, sh) }, onBack = { openGrup = null }, menu = trackMenu,
                        )
                    }
                    tab == 0 -> LibraryScreen(
                        tracks, downloads, player.currentId, coverOf,
                        // Genel arama: listeler ve podcast'ler de aranır
                        playlists = playlists,
                        onOpenPlaylist = { openPlaylistId = it.id; openSmart = null; tab = 1 },
                        podcastlar = podcastlar,
                        bolumler = bolumler,
                        onOpenPodcast = { vm.pod.acilacak.value = it.id; tab = 2 },
                        onBolum = { vm.bolumCal(it) },
                        onPlay = { list, i, shuffle -> vm.playTracks(list, i, shuffle) },
                        onDismissDownload = vm.repo::dismissDownload,
                        onRetryDownload = vm.repo::retryDownload,
                        onRetryAll = vm.repo::retryAllFailed,
                        onOpenGrup = { openGrup = it },
                        onDismissAll = vm.repo::dismissAllFailed,
                        onSelQueue = { vm.queueTracks(it, basa = false); toast("${it.size} şarkı sıraya eklendi") },
                        shuffle = player.shuffle,
                        onToggleShuffle = vm::toggleShuffle,
                        onSelAddToPlaylist = { pickPlaylistFor = it },
                        onSelDelete = kutuphanedenKaldir,
                        onSelDeleteFile = { confirmFileDelete = it },
                        onSelDownload = { vm.repo.downloadTracks(it); toast("İndirme başladı") },
                        fileOf = vm.repo::fileOf,
                        sira = libSort,
                        onSira = { libSort = it; vm.repo.setSiralama("kutuphane", it) },
                        menu = trackMenu,
                    )
                    tab == 1 && openPl != null -> PlaylistDetail(
                        openPl, tracks, player.currentId, coverOf,
                        onBack = { openPlaylistId = null },
                        onPlay = { list, i, shuffle -> vm.playTracks(list, i, shuffle) },
                        onRemove = { t -> geriAlinabilir("Listeden çıkarıldı", vm.repo.listedenCikarGeriAlinabilir(openPl.id, listOf(t.id))) },
                        onRename = { vm.repo.renamePlaylist(openPl.id, it) },
                        onMove = { t, d -> vm.repo.moveInPlaylist(openPl.id, t.id, d) },
                        onAddTracks = { vm.repo.addTracksToPlaylist(openPl.id, it) },
                        onRemoveMany = { list -> geriAlinabilir("${list.size} şarkı listeden çıkarıldı", vm.repo.listedenCikarGeriAlinabilir(openPl.id, list.map { it.id })) },
                        onSelQueue = { vm.queueTracks(it, basa = false); toast(if (it.size == 1) "Sıraya eklendi" else "${it.size} şarkı sıraya eklendi") },
                        onSelQueueNext = { vm.queueTracks(listOf(it), basa = true); toast("Sıradaki olarak çalacak") },
                        shuffle = player.shuffle,
                        onToggleShuffle = vm::toggleShuffle,
                        onSelAddToPlaylist = { pickPlaylistFor = it },
                        onSelDelete = kutuphanedenKaldir,
                        onSelDeleteFile = { confirmFileDelete = it },
                        onSelDownload = { vm.repo.downloadTracks(it); toast("İndirme başladı") },
                        fileOf = vm.repo::fileOf,
                        customCover = vm.repo.playlistCover(openPl),
                        onEsitle = { vm.repo.listeyiEsitle(openPl, sessiz = false); toast("Liste eşitleniyor") },
                        onEsitlemeKapat = { vm.repo.eslitlemeyiKapat(openPl.id); toast("Eşitleme kapatıldı") },
                        onCover = { vm.repo.setPlaylistCover(openPl.id, it) },
                        sira = vm.repo.siralama("liste_${openPl.id}", Siralama.LISTE),
                        onSira = { vm.repo.setSiralama("liste_${openPl.id}", it) },
                        karisimKaynaklari = openPl.karisim?.mapNotNull { k -> playlists.find { it.id == k }?.name },
                        onKarisimDuzenle = { karisimDuzenle = openPl },
                        onKarisimiSabitle = { vm.repo.karisimiNormaleCevir(openPl.id); toast("Artık normal liste; elle düzenleyebilirsin") },
                    )
                    tab == 1 && openSmart == "istatistik" -> StatsScreen(tracks, coverOf, istatistikSurum, onYillik = { yillikOzet = true }) { openSmart = null }
                    tab == 1 && openSmart != null -> {
                        val ist = com.dogukan.muzik.data.Istatistik.get(ctx)
                        val (baslik, aciklama, liste) = remember(openSmart, tracks, istatistikSurum) {
                            when (openSmart) {
                                "encok" -> Triple("En çok dinlediklerim", "En sık dinlediğin 50 şarkı", ist.enCokDinlenen(tracks))
                                "son" -> Triple("Son eklenenler", "Kütüphanene en son eklenen 50 şarkı", ist.sonEklenen(tracks))
                                else -> Triple("Uzun süredir dinlemediklerin", "Uzun zamandır (ya da hiç) çalmadığın şarkılar", ist.unutulan(tracks))
                            }
                        }
                        SmartListScreen(baslik, aciklama, liste, coverOf, player.currentId, player.shuffle, vm::toggleShuffle,
                            onPlay = { l, i, s -> vm.playTracks(l, i, s) }, onBack = { openSmart = null }, menu = trackMenu)
                    }
                    tab == 1 -> PlaylistsScreen(
                        playlists, tracks, coverOf, vm.repo::playlistCover,
                        onOpenSmart = { openSmart = it },
                        onOpen = { openPlaylistId = it.id },
                        onCreate = { vm.repo.createPlaylist(it) },
                        onDelete = { p -> geriAlinabilir("\"${p.name}\" silindi", vm.repo.listeSilGeriAlinabilir(p.id)) },
                        sonCalinanlar = remember(tracks, istatistikSurum) {
                            val byId = tracks.associateBy { it.id }
                            com.dogukan.muzik.data.Istatistik.get(ctx).sonCalinanlar(15).mapNotNull { byId[it] }
                        }.let { l -> tracks.find { it.id == player.currentId }?.let { cur -> listOf(cur) + (l - cur) } ?: l },
                        currentId = player.currentId,
                        onPlayRecent = { l, i -> vm.playTracks(l, i, null) },
                        sonListeler = sonListeler,
                        sabitler = sabitler,
                        onSabitle = { p, on -> vm.repo.sabitle(p.id, on) },
                        yeniCikanlar = { YeniCikanlarSirasi(vm.repo) { vm.yeniCikanDinle(it) } },
                        onKarisim = { ad, ids ->
                            val id = vm.repo.karisimOlustur(ad, ids)
                            openPlaylistId = id
                            toast("Karışım oluşturuldu")
                        },
                    )
                    tab == 2 -> PodcastEkrani(vm, player, toast)
                    else -> SettingsScreen(
                        tema = tema,
                        onTema = onTema,
                        version = vm.currentVersion,
                        onCheckUpdate = { vm.checkUpdate(manual = true, onMessage = toast) },
                        onExportBackup = { vm.repo.exportBackup(it); tab = 0 },
                        onImportBackup = { vm.repo.importBackup(it); tab = 0 },
                        onUpdateDownloader = vm.repo::updateYtDlp,
                        spotifyBagli = spotifyBagli,
                        spotifyClientId = com.dogukan.muzik.data.SpotifyApi.clientId(ctx),
                        onSpotifyClientId = { com.dogukan.muzik.data.SpotifyApi.setClientId(ctx, it) },
                        onSpotifyLogin = {
                            vm.repo.startSpotifyLogin()?.let { runCatching { ctx.startActivity(it) } }
                        },
                        onSpotifyLogout = { com.dogukan.muzik.data.SpotifyApi.logout(ctx) },
                        onImportLiked = { vm.repo.importLikedSongs(vm.repo.indirVarsayilan); tab = 0 },
                        gecisSn = vm.gecisSn,
                        onGecis = { vm.gecisSn = it },
                        sadeceWifi = vm.repo.sadeceWifi,
                        onSadeceWifi = { vm.repo.sadeceWifi = it },
                        normalize = vm.normalize,
                        onNormalize = { vm.normalize = it; if (it) vm.repo.sesOlcumuBaslat() },
                        onEkolayzir = { showEq = true },
                        onDepolama = { showDepolama = true },
                        onCiftler = { showCiftler = true },
                        listeler = playlists,
                        gizli = gizli,
                        onGizli = vm::gizliAyarla,
                        onAdDuzelt = {
                            val l = vm.repo.adDuzeltmeleri()
                            if (l.isEmpty()) toast("Düzeltilecek şarkı adı yok") else adDuzeltmeler = l
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showPlayer && player.title != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            FullPlayer(
                player, vm, onClose = { showPlayer = false }, onOpenQueue = { showQueue = true },
                ekstra = OynaticiEkstra(
                    liked = player.currentId in begeniler || player.currentId?.takeIf { it.startsWith("oneri:") }?.let { o ->
                        val vid = o.removePrefix("oneri:")
                        tracks.any { it.videoId == vid && it.id in begeniler }
                    } == true,
                    onLike = {
                        vm.begenCalani()?.let { liked ->
                            toast(if (liked) "Beğendiklerim'e eklendi" else "Beğendiklerim'den çıkarıldı")
                        }
                    },
                    onArtist = {
                        player.artist.takeIf { it.isNotBlank() && !player.podcast }?.let {
                            openGrup = "sanatci|" + com.dogukan.muzik.data.anaSanatci(it); tab = 0; showPlayer = false
                        }
                    },
                    onLyrics = { showLyrics = true },
                    uyku = uyku,
                    onSleep = { dk ->
                        vm.setSleep(dk)
                        toast(when { dk > 0 -> "$dk dakika sonra duracak"; dk == -1 -> "Bu şarkı bitince duracak"; else -> "Uyku zamanlayıcısı kapatıldı" })
                    },
                ),
            )
        }

        AnimatedVisibility(
            visible = showQueue && player.title != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            QueueScreen(sira, player, vm, onClose = { showQueue = false })
        }

        AnimatedVisibility(
            visible = showLyrics && player.title != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            LyricsScreen(player, vm, onClose = { showLyrics = false })
        }

        AnimatedVisibility(visible = showEq, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            EqualizerScreen(onClose = { showEq = false })
        }
        AnimatedVisibility(visible = showDepolama, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            BackHandler { showDepolama = false }
            DepolamaEkrani(vm.repo, coverOf, onSilDosyalar = { vm.deleteFiles(it); toast("${it.size} indirme silindi") },
                onClose = { showDepolama = false }, toast = toast)
        }
        if (showCiftler) CiftlerDiyalogu(vm.repo, onClose = { showCiftler = false }, toast = toast)
        zilIcin?.let { ZilSesiDiyalogu(it, vm.repo) { zilIcin = null } }
        if (yillikOzet) YillikOzetDiyalogu(tracks) { yillikOzet = false }
        karisimDuzenle?.let { p ->
            KarisimDiyalogu(playlists.filter { it.karisim == null }, p.karisim.orEmpty().toSet(), ilkAd = p.name,
                baslik = "Karışımı düzenle", onayYazi = "Kaydet",
                onDismiss = { karisimDuzenle = null }) { ad, ids ->
                vm.repo.karisimiDuzenle(p.id, ids)
                if (ad != p.name) vm.repo.renamePlaylist(p.id, ad)
                karisimDuzenle = null
            }
        }
      }
    }

    // ---------------- Diyaloglar ----------------

    if (showAdd) {
        AddDialog(
            initial = addInitial,
            onDismiss = { showAdd = false },
            onAdd = { url, title -> vm.repo.startDownload(url, title, indirAyari); showAdd = false },
            onSearch = vm.repo::search,
            // Arama sonucu: dokununca indirmeden çalar; ➕ kütüphaneye ekler, ⬇ indirir
            onPick = { r, indir ->
                vm.repo.downloadSearchResult(r, indir)
                toast(if (indir) "İndirme başladı" else "Kütüphaneye eklendi")
            },
            onPreview = { vm.onizle(it) },
            onTelefondan = { showAdd = false; toast("Müziklerinin olduğu klasörü seç"); klasorSec.launch(null) },
            calanId = player.currentId,
            calarken = player.isPlaying,
            indir = indirAyari,
            onIndir = setIndir,
            onBulk = { showAdd = false; bulkInitial = ""; showBulk = true },
        )
    }

    if (showBulk) {
        BulkDialog(
            indir = indirAyari,
            onIndir = setIndir,
            initial = bulkInitial,
            onDismiss = { showBulk = false },
            onImport = { text, name ->
                val r = vm.repo.bulkImport(text, name, indirAyari)
                showBulk = false
                if (com.dogukan.muzik.data.ListePaylasimi.gelen.value == null) toast(
                    when {
                        r.found == 0 -> "Listede şarkı bulunamadı"
                        r.added == 0 -> "Yeni şarkı yok: ${r.found} şarkının hepsi zaten kütüphanede ya da iniyor"
                        r.added < r.found -> "${r.added} şarkı işleniyor (${r.found - r.added} tanesi zaten vardı, atlandı)"
                        else -> "${r.added} şarkı işleniyor"
                    }
                )
            },
        )
    }

    update.surum?.let { s ->
        AlertDialog(
            onDismissRequest = { if (!update.downloading) vm.dismissUpdate() },
            title = { Text("Yeni sürüm var") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${vm.currentVersion}  →  ${s.ad}", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    if (s.not.isNotBlank()) {
                        Text("Yenilikler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            s.not, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.heightIn(max = 260.dp)
                                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                        )
                    }
                    if (update.downloading) {
                        val p = update.progress
                        if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    update.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !update.downloading, onClick = vm::installUpdate) {
                    Text(if (update.downloading) "İndiriliyor…" else "Güncelle")
                }
            },
            dismissButton = {
                TextButton(enabled = !update.downloading, onClick = vm::dismissUpdate) { Text("Sonra") }
            },
        )
    }

    adDuzeltmeler?.let { list ->
        AlertDialog(
            onDismissRequest = { adDuzeltmeler = null },
            title = { Text("${list.size} şarkının adı düzeltilecek") },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list, key = { it.track.id }) { d ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(d.track.title + if (d.track.artist.isNotBlank()) " · ${d.track.artist}" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("→ " + d.yeniAd + if (d.yeniSanatci.isNotBlank()) " · ${d.yeniSanatci}" else "",
                                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.repo.adlariDuzelt(list); toast("${list.size} şarkının adı düzeltildi"); adDuzeltmeler = null }) {
                    Text("Düzelt")
                }
            },
            dismissButton = { TextButton(onClick = { adDuzeltmeler = null }) { Text("Vazgeç") } },
        )
    }

    notices.firstOrNull()?.let { msg ->
        AlertDialog(
            onDismissRequest = { notices = notices.drop(1) },
            title = { Text("Bilgi") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { notices = notices.drop(1) }) { Text("Tamam") } },
        )
    }

    pickPlaylistFor?.let { list ->
        val ids = list.map { it.id }
        AddToPlaylistDialog(
            playlists.filter { it.karisim == null }, // karışımlar kendiliğinden oluşur, elle şarkı eklenmez
            onDismiss = { pickPlaylistFor = null },
            onPick = { vm.repo.addTracksToPlaylist(it, ids); pickPlaylistFor = null; if (ids.size > 1) toast("${ids.size} şarkı listeye eklendi") },
            onCreate = { name -> vm.repo.addTracksToPlaylist(vm.repo.createPlaylist(name), ids); pickPlaylistFor = null },
        )
    }

    confirmDelete?.let { list ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (list.size == 1) "Kütüphaneden kaldırılsın mı?" else "${list.size} şarkı kütüphaneden kaldırılsın mı?") },
            text = {
                Text(
                    (if (list.size == 1) "\"${list[0].title}\"" else "Seçilen ${list.size} şarkı") +
                        " kütüphaneden ve tüm listelerden çıkarılacak. İndirilmişse telefondaki dosyası da silinir."
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteTracks(list); confirmDelete = null }) { Text("Kaldır") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Vazgeç") } },
        )
    }

    confirmFileDelete?.let { list ->
        val n = list.count { it.indirildi }
        AlertDialog(
            onDismissRequest = { confirmFileDelete = null },
            title = { Text(if (n <= 1) "Telefondan silinsin mi?" else "$n şarkı telefondan silinsin mi?") },
            text = {
                Text("Dosya telefondan silinir ama şarkı kütüphanede ve listelerinde kalır. " +
                    "İnternet varken çalmaya devam eder, istediğinde tekrar indirebilirsin.")
            },
            confirmButton = { TextButton(onClick = { vm.deleteFiles(list); confirmFileDelete = null }) { Text("Telefondan sil") } },
            dismissButton = { TextButton(onClick = { confirmFileDelete = null }) { Text("Vazgeç") } },
        )
    }

    editTrack?.let { t ->
        var title by remember(t.id) { mutableStateOf(t.title) }
        var artist by remember(t.id) { mutableStateOf(t.artist) }
        AlertDialog(
            onDismissRequest = { editTrack = null },
            title = { Text("Şarkı bilgisi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Ad") }, singleLine = true)
                    OutlinedTextField(artist, { artist = it }, label = { Text("Sanatçı") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank(),
                    onClick = { vm.renameTrack(t.id, title.trim(), artist.trim()); editTrack = null },
                ) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { editTrack = null }) { Text("Vazgeç") } },
        )
    }
}

// ---------------- Kütüphane ----------------

@Composable
private fun LibraryScreen(
    tracks: List<Track>,
    downloads: List<DownloadTask>,
    currentId: String?,
    coverOf: (Track) -> File?,
    onPlay: (List<Track>, Int, Boolean?) -> Unit,
    onDismissDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onRetryAll: () -> Unit,
    onDismissAll: () -> Unit,
    onOpenGrup: (String) -> Unit,
    onSelQueue: (List<Track>) -> Unit,
    shuffle: Boolean,
    onToggleShuffle: () -> Unit,
    onSelAddToPlaylist: (List<Track>) -> Unit,
    onSelDelete: (List<Track>) -> Unit,
    onSelDeleteFile: (List<Track>) -> Unit,
    onSelDownload: (List<Track>) -> Unit,
    fileOf: (Track) -> File,
    sira: Siralama,
    onSira: (Siralama) -> Unit,
    menu: @Composable (Track, () -> Unit) -> Unit,
    playlists: List<Playlist> = emptyList(),
    onOpenPlaylist: (Playlist) -> Unit = {},
    podcastlar: List<com.dogukan.muzik.data.Podcast> = emptyList(),
    bolumler: List<com.dogukan.muzik.data.Bolum> = emptyList(),
    onOpenPodcast: (com.dogukan.muzik.data.Podcast) -> Unit = {},
    onBolum: (com.dogukan.muzik.data.Bolum) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val c = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    // Çok indirme varsa tek satırda özetle
    val collapse = downloads.size > 3
    var showAllDownloads by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
    var sadeceIndirilen by rememberSaveable { mutableStateOf(false) }
    // Aramadan bağımsız tüm liste: aranan şarkıya dokununca sıra bütün kütüphaneden gelsin
    val tumListe = remember(tracks, sira, sadeceIndirilen) {
        tracks.sirala(sira).let { l -> if (sadeceIndirilen) l.filter { it.indirildi } else l }
    }
    val filtered = remember(tumListe, query) {
        val q = ara(query.trim())
        if (q.isEmpty()) tumListe
        else tumListe.filter { ara(it.title).contains(q) || ara(it.artist).contains(q) || (it.album?.let { a -> ara(a).contains(q) } == true) }
    }

    // Aşağı kaydırınca üstteki başlık, arama ve çal düğmeleri gizlenir; yukarı kaydırınca geri gelir
    var ustAcik by rememberSaveable { mutableStateOf(true) }
    val esik = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx() }
    val kaydirma = remember(esik) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var birikim = 0f
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val dy = available.y
                if (dy == 0f) return androidx.compose.ui.geometry.Offset.Zero
                if ((dy < 0) != (birikim < 0)) birikim = 0f // yön değişti
                birikim += dy
                if (birikim < -esik) { ustAcik = false; birikim = 0f }
                else if (birikim > esik) { ustAcik = true; birikim = 0f }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    // Arama yazılırken ya da liste kısayken hep açık
    LaunchedEffect(query) { ustAcik = true }
    // Kaydırma çubuğuyla en üste gelinince de aç
    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .collect { if (it) ustAcik = true }
    }
    var gorunum by rememberSaveable { mutableStateOf("sarki") }

    Column(Modifier.fillMaxSize().nestedScroll(kaydirma)) {
        if (selecting) {
            SelectionBar(
                count = selected.size,
                onClose = { selected = emptySet() },
                onSelectAll = {
                    val ids = filtered.map { it.id }.toSet()
                    selected = if (selected.containsAll(ids)) emptySet() else ids
                },
            ) {
                IconButton(onClick = { onSelQueue(filtered.filter { it.id in selected }); selected = emptySet() }) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Sıraya ekle")
                }
                ShareMenu("Seçilen şarkılar", { tracks.filter { it.id in selected } }, fileOf)
                IconButton(onClick = { onSelAddToPlaylist(tracks.filter { it.id in selected }); selected = emptySet() }) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Listeye ekle")
                }
                SelectionMore(
                    onDownload = { onSelDownload(tracks.filter { it.id in selected }); selected = emptySet() },
                    onDeleteFile = { onSelDeleteFile(tracks.filter { it.id in selected }); selected = emptySet() },
                    onRemove = { onSelDelete(tracks.filter { it.id in selected }); selected = emptySet() },
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = ustAcik,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) {
        Column {
        if (!selecting) {
            ScreenTitle("Kütüphane") {
                if (tracks.isNotEmpty()) ShareMenu("Kütüphanem", { filtered }, fileOf)
            }
        }
        // Şarkı sayısı (aramada kaç sonuç olduğu da görünür)
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            StatChip(
                if (query.isBlank()) "${tracks.size} şarkı" else "${filtered.size} / ${tracks.size} şarkı",
                highlight = true,
            )
            val active = downloads.count { it.error == null }
            val failed = downloads.size - active
            val indirilen = tracks.count { it.indirildi }
            if (indirilen != tracks.size || sadeceIndirilen) {
                Box(Modifier.clickable { sadeceIndirilen = !sadeceIndirilen }) {
                    StatChip(if (sadeceIndirilen) "✓ $indirilen indirildi" else "$indirilen indirildi", highlight = sadeceIndirilen)
                }
            }
            if (active > 0) StatChip("$active indiriliyor")
            if (failed > 0) StatChip("$failed hata")
            Spacer(Modifier.weight(1f))
            SortMenu(sira, Siralama.entries.filter { it != Siralama.LISTE }, onSira)
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Kütüphanede ara") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Temizle") }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = c.surfaceVariant.copy(alpha = 0.55f),
                focusedContainerColor = c.surfaceVariant.copy(alpha = 0.55f),
                unfocusedBorderColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        // Görünüm: şarkılar / sanatçılar / albümler
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("sarki" to "Şarkılar", "sanatci" to "Sanatçılar", "album" to "Albümler").forEach { (k, ad) ->
                androidx.compose.material3.FilterChip(selected = gorunum == k, onClick = { gorunum = k }, label = { Text(ad) })
            }
        }
        if (gorunum == "sarki" && filtered.isNotEmpty()) {
            PlayControls(
                shuffle = shuffle,
                onToggleShuffle = onToggleShuffle,
                onPlay = { onPlay(filtered, if (shuffle) filtered.indices.random() else 0, null) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        }
        }
        if (gorunum != "sarki") {
            GrupListesi(tracks, query, gorunum, coverOf, onOpenGrup)
            return@Column
        }
        Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            if (collapse) {
                item(key = "indirme-ozet") {
                    DownloadSummary(downloads, showAllDownloads, { showAllDownloads = !showAllDownloads }, onRetryAll, onDismissAll)
                }
            }
            if (!collapse || showAllDownloads) {
                items(downloads, key = { it.id }) { DownloadRow(it, onDismissDownload, onRetryDownload) }
            }
            // Genel arama: eşleşen listeler, podcast'ler ve bölümler (şarkılardan önce)
            val qq = ara(query.trim())
            val eslesenListeler = if (qq.length >= 2) playlists.filter { ara(it.name).contains(qq) }.take(5) else emptyList()
            val eslesenPodcast = if (qq.length >= 2) podcastlar.filter { ara(it.ad).contains(qq) || ara(it.yazar).contains(qq) }.take(3) else emptyList()
            val eslesenBolum = if (qq.length >= 3) bolumler.asSequence().filter { ara(it.baslik).contains(qq) }.take(5).toList() else emptyList()
            val digerVar = eslesenListeler.isNotEmpty() || eslesenPodcast.isNotEmpty() || eslesenBolum.isNotEmpty()
            if (digerVar) item(key = "genel-arama") {
                Column(Modifier.fillMaxWidth()) {
                    eslesenListeler.forEach { p ->
                        ListItem(colors = transparentRow(), modifier = Modifier.clickable { onOpenPlaylist(p) },
                            leadingContent = { Box(Modifier.size(52.dp).background(c.primaryContainer, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = c.onPrimaryContainer) } },
                            headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("Çalma listesi · ${p.trackIds.size} şarkı", color = c.onSurfaceVariant) })
                    }
                    eslesenPodcast.forEach { p ->
                        ListItem(colors = transparentRow(), modifier = Modifier.clickable { onOpenPodcast(p) },
                            leadingContent = { Kapak(p.kapak, Modifier.size(52.dp), corner = 10.dp) },
                            headlineContent = { Text(p.ad, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("Podcast", color = c.onSurfaceVariant) })
                    }
                    eslesenBolum.forEach { b ->
                        ListItem(colors = transparentRow(), modifier = Modifier.clickable { onBolum(b) },
                            leadingContent = { Kapak(b.kapak ?: podcastlar.find { it.id == b.podcastId }?.kapak, Modifier.size(52.dp), corner = 10.dp) },
                            headlineContent = { Text(b.baslik, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("Podcast bölümü · " + (podcastlar.find { it.id == b.podcastId }?.ad ?: ""), maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = c.onSurfaceVariant) })
                    }
                    if (filtered.isNotEmpty()) Text("Şarkılar", style = MaterialTheme.typography.titleSmall, color = c.primary,
                        modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp))
                }
            }
            if (filtered.isEmpty() && downloads.isEmpty() && !digerVar) {
                item {
                    EmptyState(
                        if (tracks.isEmpty()) "Henüz şarkı yok.\n+ tuşuna basıp şarkı adı ara ya da YouTube / Spotify linki yapıştır."
                        else "Sonuç bulunamadı."
                    )
                }
            }
            itemsIndexed(filtered, key = { _, t -> t.id }) { i, t ->
                TrackRow(t, coverOf(t), playing = t.id == currentId,
                    onClick = {
                        when {
                            selecting -> toggle(t.id)
                            // Arama yapılmışsa: şarkı çalar, sonrası arama sonuçlarından değil tüm kütüphaneden gelir
                            query.isNotBlank() -> onPlay(tumListe, tumListe.indexOfFirst { it.id == t.id }.coerceAtLeast(0), null)
                            else -> onPlay(filtered, i, null)
                        }
                    },
                    selected = if (selecting) t.id in selected else null,
                    onLongClick = { toggle(t.id) },
                    menu = { close -> menu(t, close) })
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
        val qq2 = ara(query.trim())
        val genelArama = qq2.length >= 2 && (playlists.any { ara(it.name).contains(qq2) } ||
            podcastlar.any { ara(it.ad).contains(qq2) || ara(it.yazar).contains(qq2) } ||
            (qq2.length >= 3 && bolumler.any { ara(it.baslik).contains(qq2) }))
        val offset = (if (collapse) 1 else 0) + (if (!collapse || showAllDownloads) downloads.size else 0) +
            (if (genelArama) 1 else 0) + (if (filtered.isEmpty() && downloads.isEmpty() && !genelArama) 1 else 0)
        FastScroller(listState, Modifier.align(Alignment.TopEnd)) { idx ->
            filtered.getOrNull(idx - offset)?.let { scrollLabel(it, sira, idx - offset) }
        }
        }
    }
}

/** Kaydırma baloncuğunda gösterilecek: harf, sanatçı harfi, tarih ya da sıra no. */
private fun scrollLabel(t: Track, sira: Siralama, index: Int): String = when (sira) {
    Siralama.AD_AZ, Siralama.AD_ZA -> siraAnahtari(t.title).take(1).uppercase(TR).ifBlank { "#" }
    Siralama.SANATCI -> siraAnahtari(t.artist).take(1).uppercase(TR).ifBlank { "?" }
    Siralama.YENI, Siralama.ESKI -> java.text.SimpleDateFormat("d MMM\nyyyy", TR).format(java.util.Date(t.addedAt))
    Siralama.LISTE -> "${index + 1}"
}

@Composable
private fun EmptyState(text: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Kapak(null, Modifier.size(96.dp), corner = 48.dp)
        Spacer(Modifier.height(16.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun DownloadSummary(
    downloads: List<DownloadTask>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRetryAll: () -> Unit,
    onDismissAll: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val failed = downloads.count { it.error != null }
    val running = downloads.count { it.error == null && (it.progress ?: 0f) > 0f }
    val waiting = downloads.size - failed - running
    val active = downloads.filter { it.error == null && it.progress != null }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .background(c.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Download, null, tint = c.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    buildString {
                        if (running > 0) append("$running iniyor")
                        if (waiting > 0) { if (isNotEmpty()) append(" · "); append("$waiting sırada") }
                        if (failed > 0) { if (isNotEmpty()) append(" · "); append("$failed hata") }
                    },
                    fontWeight = FontWeight.SemiBold,
                )
                Text(if (expanded) "Gizlemek için dokun" else "Ayrıntılar için dokun",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
        }
        if (active.isNotEmpty()) {
            val avg = active.mapNotNull { it.progress }.average().toFloat()
            LinearProgressIndicator(progress = { avg }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        if (failed > 0) {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRetryAll) {
                    Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(4.dp)); Text("Hatalıları tekrar dene")
                }
                TextButton(onClick = onDismissAll) { Text("Hatalıları temizle") }
            }
        }
    }
}

@Composable
private fun DownloadRow(d: DownloadTask, onDismiss: (String) -> Unit, onRetry: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    ListItem(
        colors = transparentRow(),
        leadingContent = {
            Box(Modifier.size(52.dp).background(c.surfaceVariant, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Download, null, tint = if (d.error != null) c.error else c.primary)
            }
        },
        headlineContent = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            if (d.error != null) {
                Text(d.error, color = c.error, maxLines = 3, overflow = TextOverflow.Ellipsis)
            } else if (d.progress != null) {
                LinearProgressIndicator(progress = { d.progress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        trailingContent = {
            if (d.error != null) {
                Row {
                    IconButton(onClick = { onRetry(d.id) }) { Icon(Icons.Default.Refresh, "Tekrar dene") }
                    IconButton(onClick = { onDismiss(d.id) }) { Icon(Icons.Default.Close, "Kapat") }
                }
            }
        },
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun TrackRow(
    t: Track,
    cover: File?,
    playing: Boolean,
    onClick: () -> Unit,
    selected: Boolean? = null, // null = seçim modu kapalı
    onLongClick: (() -> Unit)? = null,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        colors = if (selected == true) ListItemDefaults.colors(containerColor = c.primary.copy(alpha = 0.14f)) else transparentRow(),
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        leadingContent = {
            Box(contentAlignment = Alignment.Center) {
                Kapak(cover, Modifier.size(52.dp), corner = 10.dp)
                if (selected == true) {
                    Box(Modifier.size(52.dp).background(c.primary.copy(alpha = 0.55f), RoundedCornerShape(10.dp)))
                    Icon(Icons.Default.CheckCircle, null, tint = c.onPrimary)
                } else if (playing) {
                    Box(Modifier.size(52.dp).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp)))
                    Icon(Icons.Default.GraphicEq, null, tint = c.primary)
                }
            }
        },
        headlineContent = {
            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (playing) c.primary else c.onSurface,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium)
        },
        supportingContent = if (t.artist.isNotBlank() || t.indirildi) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Spotify gibi: indirilmiş şarkının yanında renkli ok
                    if (t.indirildi) {
                        Icon(Icons.Default.DownloadDone, "İndirildi", tint = c.primary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.onSurfaceVariant)
                }
            }
        } else null,
        trailingContent = {
            if (selected != null) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                Box {
                    IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, "Seçenekler") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        menu { expanded = false }
                    }
                }
            }
        },
    )
}

/** Seçim çubuğundaki ⋮: indir, telefondan sil, kütüphaneden kaldır. */
@Composable
private fun SelectionMore(onDownload: () -> Unit, onDeleteFile: () -> Unit, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("İndir") }, leadingIcon = { Icon(Icons.Default.Download, null) },
                onClick = { open = false; onDownload() })
            DropdownMenuItem(text = { Text("Telefondan sil") }, leadingIcon = { Icon(Icons.Default.PhonelinkErase, null) },
                onClick = { open = false; onDeleteFile() })
            DropdownMenuItem(text = { Text("Kütüphaneden kaldır") },
                leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { open = false; onRemove() })
        }
    }
}

/** Çoklu seçim modunda başlık yerine gösterilen çubuk. */
@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Seçimi kapat") }
        Text("$count seçili", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(start = 4.dp))
        IconButton(onClick = onSelectAll) { Icon(Icons.Default.SelectAll, "Tümünü seç") }
        actions()
    }
}

// ---------------- Çalma listeleri ----------------

@Composable
private fun PlaylistsScreen(
    playlists: List<Playlist>,
    library: List<Track>,
    coverOf: (Track) -> File?,
    playlistCoverOf: (Playlist) -> File?,
    onOpenSmart: (String) -> Unit,
    onOpen: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (Playlist) -> Unit,
    sonCalinanlar: List<Track> = emptyList(),
    currentId: String? = null,
    onPlayRecent: (List<Track>, Int) -> Unit = { _, _ -> },
    sonListeler: List<String> = emptyList(),
    sabitler: Set<String> = emptySet(),
    onSabitle: (Playlist, Boolean) -> Unit = { _, _ -> },
    onKarisim: (String, List<String>) -> Unit = { _, _ -> },
    yeniCikanlar: @Composable () -> Unit = {},
) {
    var showNew by remember { mutableStateOf(false) }
    var karisimIcin by remember { mutableStateOf<Set<String>?>(null) } // açıksa önceden seçili listeler
    val byId = remember(library) { library.associateBy { it.id } }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Listeler") {
            if (playlists.count { it.karisim == null } >= 2) {
                IconButton(onClick = { karisimIcin = emptySet() }) { Icon(Icons.AutoMirrored.Filled.CallMerge, "Listeleri karıştır") }
            }
            NTonalButton(onClick = { showNew = true }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Yeni")
            }
        }
        LazyColumn {
            // Son çalınan şarkılar ve son açılan listeler: yatay kaydırılır
            if (sonCalinanlar.isNotEmpty()) item {
                Text("Son çalınanlar", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 8.dp))
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(sonCalinanlar, key = { _, t -> "s" + t.id }) { i, t ->
                        Column(Modifier.width(112.dp).clickable { onPlayRecent(sonCalinanlar, i) }) {
                            Box(contentAlignment = Alignment.Center) {
                                Kapak(coverOf(t), Modifier.size(112.dp), corner = 12.dp)
                                if (t.id == currentId) {
                                    Box(Modifier.size(112.dp).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp)))
                                    Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 6.dp))
                            Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item(key = "yeni-cikanlar") { yeniCikanlar() }
            val sonAcilan = sonListeler.mapNotNull { id -> playlists.find { it.id == id } }
            if (sonAcilan.isNotEmpty()) item {
                Text("Son açtığın listeler", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp))
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(sonAcilan, key = { "l" + it.id }) { p ->
                        val kapak = playlistCoverOf(p) ?: p.trackIds.firstNotNullOfOrNull { byId[it]?.let(coverOf) }
                        Column(Modifier.width(96.dp).clickable { onOpen(p) }) {
                            Kapak(kapak, Modifier.size(96.dp), corner = 12.dp)
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            item {
                // Kendiliğinden güncellenen listeler
                Text("Senin için", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp))
                listOf(
                    Triple("encok", "En çok dinlediklerim", Icons.Default.TrendingUp),
                    Triple("son", "Son eklenenler", Icons.Default.NewReleases),
                    Triple("unutulan", "Uzun süredir dinlemediklerin", Icons.Default.History),
                    Triple("istatistik", "İstatistikler", Icons.Default.BarChart),
                ).forEach { (key, ad, ikon) ->
                    ListItem(
                        colors = transparentRow(),
                        modifier = Modifier.clickable { onOpenSmart(key) },
                        leadingContent = {
                            Box(
                                Modifier.size(60.dp).background(
                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                                    ), RoundedCornerShape(12.dp)
                                ),
                                contentAlignment = Alignment.Center,
                            ) { Icon(ikon, null, tint = MaterialTheme.colorScheme.onPrimary) }
                        },
                        headlineContent = { Text(ad, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(if (key == "istatistik") "Ne kadar ve neler dinledin" else "Otomatik güncellenir") },
                    )
                }
                Text("Listelerin", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
                if (playlists.isEmpty()) EmptyState("Henüz çalma listesi yok. Bir şarkıyı ♥ ile beğenince \"Beğendiklerim\" listesi oluşur.")
            }
            // Önce Beğendiklerim, sonra sabitlenenler, sonra diğerleri
            items(playlists.sortedWith(compareByDescending<Playlist> { it.id == com.dogukan.muzik.data.MusicRepository.BEGENI_ID }
                .thenByDescending { it.id in sabitler }), key = { it.id }) { p ->
                val sabit = p.id in sabitler
                var expanded by remember { mutableStateOf(false) }
                val first = playlistCoverOf(p) ?: p.trackIds.firstNotNullOfOrNull { byId[it]?.let(coverOf) }
                ListItem(
                    colors = transparentRow(),
                    modifier = Modifier.clickable { onOpen(p) },
                    leadingContent = { Kapak(first, Modifier.size(60.dp), corner = 12.dp) },
                    headlineContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (sabit) {
                                Icon(Icons.Default.PushPin, "Sabitlendi", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(p.name, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    supportingContent = {
                        val kaynak = p.karisim?.mapNotNull { k -> playlists.find { it.id == k }?.name }
                        Text(if (kaynak != null) "Karışım · ${kaynak.joinToString(" + ")} · ${p.trackIds.size} şarkı" else "${p.trackIds.size} şarkı",
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, "Seçenekler") }
                            DropdownMenu(expanded, { expanded = false }) {
                                if (p.karisim == null) DropdownMenuItem(text = { Text("Başka listeyle karıştır") },
                                    onClick = { expanded = false; karisimIcin = setOf(p.id) })
                                DropdownMenuItem(text = { Text(if (sabit) "Sabitlemeyi kaldır" else "En üste sabitle") },
                                    onClick = { expanded = false; onSabitle(p, !sabit) })
                                DropdownMenuItem(text = { Text("Listeyi sil") }, onClick = { expanded = false; onDelete(p) })
                            }
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showNew) NameDialog("Yeni çalma listesi", onDismiss = { showNew = false }) { onCreate(it); showNew = false }
    karisimIcin?.let { secili ->
        KarisimDiyalogu(playlists.filter { it.karisim == null }, secili, ilkAd = null,
            onDismiss = { karisimIcin = null }) { ad, ids -> onKarisim(ad, ids); karisimIcin = null }
    }
}

/** Karışım: hangi listeler birleşsin? (en az 2) ve adı. */
@Composable
fun KarisimDiyalogu(
    listeler: List<Playlist>, secili: Set<String>, ilkAd: String?,
    baslik: String = "Listeleri karıştır", onayYazi: String = "Oluştur",
    onDismiss: () -> Unit, onOnay: (String, List<String>) -> Unit,
) {
    var sec by remember { mutableStateOf(secili) }
    var ad by remember { mutableStateOf(ilkAd ?: "") }
    var adElle by remember { mutableStateOf(ilkAd != null) }
    val otoAd = listeler.filter { it.id in sec }.joinToString(" + ") { it.name }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(baslik) },
        text = {
            Column {
                Text("Seçtiğin listelerden sırayla şarkı alınır, hepsinde olan şarkılar öne gelir. Listeler değişince karışım da güncellenir.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = if (adElle) ad else otoAd, onValueChange = { ad = it; adElle = true },
                    label = { Text("Karışımın adı") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(listeler, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().clickable { sec = if (p.id in sec) sec - p.id else sec + p.id }
                            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = p.id in sec, onCheckedChange = { sec = if (it) sec + p.id else sec - p.id })
                            Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.trackIds.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = sec.size >= 2, onClick = {
                val sira = listeler.filter { it.id in sec }.map { it.id }
                onOnay((if (adElle) ad else otoAd).ifBlank { otoAd }, sira)
            }) { Text(if (sec.size < 2) "En az 2 liste seç" else onayYazi) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/**
 * Spotify'daki gibi: karıştırma düğmesi bir aç/kapa anahtarıdır (açıkken renkli ve altında nokta),
 * büyük oynat düğmesi bu ayara göre sırayla ya da karışık başlatır.
 */
@Composable
private fun PlayControls(
    shuffle: Boolean,
    onToggleShuffle: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onToggleShuffle) { KarisikIkon(shuffle, 28.dp) }
            Box(Modifier.size(5.dp).background(if (shuffle) c.primary else Color.Transparent, CircleShape))
        }
        androidx.compose.material3.FilledIconButton(
            onClick = onPlay,
            modifier = Modifier.size(56.dp).neonCerceve(CircleShape),
            shape = CircleShape,
            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                containerColor = c.primary, contentColor = c.onPrimary,
            ),
        ) { Icon(Icons.Default.PlayArrow, "Çal", modifier = Modifier.size(32.dp)) }
    }
}

/** Sanatçı ya da albüm listesi. */
@Composable
private fun GrupListesi(tracks: List<Track>, query: String, tur: String, coverOf: (Track) -> File?, onOpen: (String) -> Unit) {
    val gruplar = remember(tracks, query, tur) {
        val q = query.trim().lowercase(TR)
        val g = if (tur == "album") tracks.filter { !it.album.isNullOrBlank() }.groupBy { it.album!! }
        else tracks.filter { it.artist.isNotBlank() }.groupBy { com.dogukan.muzik.data.anaSanatci(it.artist) }
        val col = java.text.Collator.getInstance(TR).apply { strength = java.text.Collator.PRIMARY }
        g.entries.filter { q.isEmpty() || it.key.lowercase(TR).contains(q) }
            .sortedWith { a, b -> col.compare(siraAnahtari(a.key), siraAnahtari(b.key)) }
            .map { Triple(it.key, it.value.size, it.value.firstNotNullOfOrNull(coverOf)) }
    }
    if (gruplar.isEmpty()) {
        EmptyState(
            if (tur == "album") "Albüm bilgisi olan şarkı yok. YouTube Music'ten inen şarkılarda albüm bilgisi kendiliğinden gelir."
            else "Sanatçı bulunamadı."
        )
        return
    }
    val st = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = st) {
            items(gruplar, key = { it.first }) { (ad, n, kapak) ->
                ListItem(
                    colors = transparentRow(),
                    modifier = Modifier.clickable { onOpen("$tur|$ad") },
                    leadingContent = { Kapak(kapak, Modifier.size(56.dp), corner = if (tur == "sanatci") 28.dp else 10.dp) },
                    headlineContent = { Text(ad, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("$n şarkı") },
                )
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
        FastScroller(st, Modifier.align(Alignment.TopEnd)) { i ->
            gruplar.getOrNull(i)?.first?.let { siraAnahtari(it).take(1).uppercase(TR).ifBlank { "#" } }
        }
    }
}

@Composable
private fun SortMenu(current: Siralama, options: List<Siralama>, onPick: (Siralama) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(current.ad, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.ad, fontWeight = if (o == current) FontWeight.Bold else null) },
                    leadingIcon = { if (o == current) Icon(Icons.Default.Check, null) },
                    onClick = { open = false; onPick(o) },
                )
            }
        }
    }
}

@Composable
private fun StatChip(text: String, highlight: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .background(if (highlight) c.primary.copy(alpha = 0.18f) else c.surfaceVariant.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (highlight) c.primary else c.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PlaylistDetail(
    playlist: Playlist,
    library: List<Track>,
    currentId: String?,
    coverOf: (Track) -> File?,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int, Boolean?) -> Unit,
    onRemove: (Track) -> Unit,
    onRename: (String) -> Unit,
    onMove: (Track, Int) -> Unit,
    onAddTracks: (List<String>) -> Unit,
    onRemoveMany: (List<Track>) -> Unit,
    onSelQueue: (List<Track>) -> Unit,
    onSelQueueNext: (Track) -> Unit,
    shuffle: Boolean,
    onToggleShuffle: () -> Unit,
    onSelAddToPlaylist: (List<Track>) -> Unit,
    onSelDelete: (List<Track>) -> Unit,
    onSelDeleteFile: (List<Track>) -> Unit,
    onSelDownload: (List<Track>) -> Unit,
    fileOf: (Track) -> File,
    customCover: File?,
    onEsitle: () -> Unit,
    onEsitlemeKapat: () -> Unit,
    onCover: (android.net.Uri?) -> Unit,
    sira: Siralama,
    onSira: (Siralama) -> Unit,
    karisimKaynaklari: List<String>? = null,
    onKarisimDuzenle: () -> Unit = {},
    onKarisimiSabitle: () -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    val karisim = karisimKaynaklari != null
    var editing by rememberSaveable { mutableStateOf(false) }
    var order by remember(playlist.id) { mutableStateOf(sira) }
    var selected by remember(playlist.id) { mutableStateOf(setOf<String>()) }
    val listState = rememberLazyListState()
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
    val byId = remember(library) { library.associateBy { it.id } }
    val manual = remember(playlist, byId) { playlist.trackIds.mapNotNull { byId[it] } }
    // Düzenlerken her zaman listenin kendi sırası gösterilir
    val songs = remember(manual, order, editing) { if (editing) manual else manual.sirala(order) }
    val headerCover = customCover ?: manual.firstNotNullOfOrNull(coverOf)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onCover(uri)
    }
    fun pickCover() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    var showRename by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            if (selecting) {
                SelectionBar(
                    count = selected.size,
                    onClose = { selected = emptySet() },
                    onSelectAll = {
                        val ids = songs.map { it.id }.toSet()
                        selected = if (selected.containsAll(ids)) emptySet() else ids
                    },
                ) {
                    IconButton(onClick = { onRemoveMany(songs.filter { it.id in selected }); selected = emptySet() }) {
                        Icon(Icons.Default.RemoveCircleOutline, "Listeden çıkar")
                    }
                    IconButton(onClick = { onSelQueue(songs.filter { it.id in selected }); selected = emptySet() }) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Sıraya ekle")
                    }
                    ShareMenu(playlist.name, { songs.filter { it.id in selected } }, fileOf)
                    IconButton(onClick = { onSelAddToPlaylist(songs.filter { it.id in selected }); selected = emptySet() }) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Başka listeye ekle")
                    }
                    SelectionMore(
                        onDownload = { onSelDownload(songs.filter { it.id in selected }); selected = emptySet() },
                        onDeleteFile = { onSelDeleteFile(songs.filter { it.id in selected }); selected = emptySet() },
                        onRemove = { onSelDelete(songs.filter { it.id in selected }); selected = emptySet() },
                    )
                }
            } else
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Spacer(Modifier.weight(1f))
                if (editing) {
                    NTonalButton(onClick = { editing = false }) {
                        Icon(Icons.Default.Check, null); Spacer(Modifier.width(4.dp)); Text("Bitti")
                    }
                } else {
                    if (songs.isNotEmpty()) {
                        val eksik = songs.count { !it.indirildi }
                        if (eksik > 0) {
                            IconButton(onClick = { onSelDownload(songs) }) { Icon(Icons.Default.Download, "$eksik şarkıyı indir") }
                        } else {
                            Icon(Icons.Default.DownloadDone, "Hepsi indirildi", tint = c.primary, modifier = Modifier.padding(12.dp))
                        }
                        ShareMenu(playlist.name, { songs }, fileOf)
                    }
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Düzenle") }
                }
            }
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Kapak(
                        headerCover,
                        Modifier.size(128.dp).shadow(16.dp, RoundedCornerShape(18.dp),
                            ambientColor = c.primary, spotColor = c.primary)
                            .neonCerceve(RoundedCornerShape(18.dp), glow = false)
                            .then(if (editing) Modifier.clickable { pickCover() } else Modifier),
                        corner = 18.dp,
                    )
                    if (editing) {
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(6.dp)
                        ) { Icon(Icons.Default.Image, "Kapağı değiştir", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(playlist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (editing) {
                            IconButton(onClick = { showRename = true }) { Icon(Icons.Default.Edit, "Adını değiştir") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    StatChip("${songs.size} şarkı", highlight = true)
                    karisimKaynaklari?.let { kk ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.CallMerge, null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Karışım: " + kk.joinToString(" + "), style = MaterialTheme.typography.labelMedium,
                                color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            IconButton(onClick = onKarisimDuzenle) { Icon(Icons.Default.Edit, "Karışımı düzenle", tint = c.primary) }
                        }
                    }
                    playlist.kaynak?.let { k ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (k.contains("spotify")) "Spotify ile eşitleniyor" else "YouTube ile eşitleniyor",
                                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                            IconButton(onClick = onEsitle) { Icon(Icons.Default.Sync, "Şimdi eşitle", tint = c.primary) }
                        }
                    }
                    if (!editing && songs.size > 1) {
                        SortMenu(order, Siralama.entries) { order = it; onSira(it) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (editing) {
                    if (karisim) {
                        // Karışımın şarkıları kendiliğinden oluşur; elle düzenlemek için sabitlenmeli
                        NButton(onClick = { onKarisimiSabitle() }) { Text("Normal listeye çevir") }
                    } else NButton(onClick = { showPicker = true }) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Şarkı ekle")
                    }
                    if (playlist.kaynak != null) {
                        NOutlinedButton(onClick = onEsitlemeKapat) { Text("Eşitlemeyi kapat") }
                    }
                    NOutlinedButton(onClick = { pickCover() }) {
                        Icon(Icons.Default.Image, null); Spacer(Modifier.width(4.dp)); Text("Kapak")
                    }
                } else {
                    if (!karisim) NOutlinedButton(onClick = { showPicker = true }) { Icon(Icons.Default.Add, "Şarkı ekle") }
                    Spacer(Modifier.weight(1f))
                    if (songs.isNotEmpty()) {
                        PlayControls(
                            shuffle = shuffle,
                            onToggleShuffle = onToggleShuffle,
                            onPlay = { onPlay(songs, if (shuffle) songs.indices.random() else 0, null) },
                        )
                    }
                }
            }
            if (editing) {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NOutlinedButton(onClick = { showRename = true }) { Text("Adını değiştir") }
                    if (customCover != null) NOutlinedButton(onClick = { onCover(null) }) { Text("Kapağı kaldır") }
                }
                if (order != Siralama.LISTE) {
                    Text("Düzenlerken listenin kendi sırası gösteriliyor.",
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                }
            }
            if (songs.isEmpty()) {
                EmptyState(if (karisim) "Karıştırılan listeler henüz boş. Onlara şarkı ekledikçe karışım kendiliğinden dolar."
                    else "Liste boş. \"Şarkı ekle\" ile kütüphaneden şarkı seç.")
            }
        }
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            if (editing) {
                ListItem(
                    colors = transparentRow(),
                    leadingContent = { Kapak(coverOf(t), Modifier.size(44.dp), corner = 8.dp) },
                    headlineContent = { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = if (t.artist.isNotBlank()) {
                        { Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.onSurfaceVariant) }
                    } else null,
                    trailingContent = {
                        Row {
                            IconButton(enabled = i > 0, onClick = { onMove(t, -1) }) {
                                Icon(Icons.Default.KeyboardArrowUp, "Yukarı")
                            }
                            IconButton(enabled = i < songs.lastIndex, onClick = { onMove(t, 1) }) {
                                Icon(Icons.Default.KeyboardArrowDown, "Aşağı")
                            }
                            IconButton(onClick = { onRemove(t) }) {
                                Icon(Icons.Default.RemoveCircleOutline, "Listeden çıkar", tint = c.error)
                            }
                        }
                    },
                )
            } else {
                TrackRow(
                    t, coverOf(t), t.id == currentId,
                    onClick = { if (selecting) toggle(t.id) else onPlay(songs, i, null) },
                    selected = if (selecting) t.id in selected else null,
                    onLongClick = { toggle(t.id) },
                ) { close ->
                    DropdownMenuItem(text = { Text("Sıradaki olarak çal") }, onClick = { close(); onSelQueueNext(t) })
                    DropdownMenuItem(text = { Text("Sıraya ekle") }, onClick = { close(); onSelQueue(listOf(t)) })
                    if (order == Siralama.LISTE) {
                        DropdownMenuItem(text = { Text("Yukarı taşı") }, onClick = { close(); onMove(t, -1) })
                        DropdownMenuItem(text = { Text("Aşağı taşı") }, onClick = { close(); onMove(t, 1) })
                    }
                    DropdownMenuItem(text = { Text("Listeden çıkar") }, onClick = { close(); onRemove(t) })
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (!editing) {
        FastScroller(listState, Modifier.align(Alignment.TopEnd)) { idx ->
            songs.getOrNull(idx - 1)?.let { scrollLabel(it, order, idx - 1) }
        }
    }
    }

    if (showRename) {
        var name by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Listenin adı") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { onRename(name); showRename = false }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Vazgeç") } },
        )
    }

    if (showPicker) {
        TrackPickerDialog(
            library = library.filterNot { it.id in playlist.trackIds },
            coverOf = coverOf,
            onDismiss = { showPicker = false },
            onConfirm = { onAddTracks(it); showPicker = false },
        )
    }
}

/** Kütüphaneden birden çok şarkı seçip listeye ekleme. */
@Composable
private fun TrackPickerDialog(
    library: List<Track>,
    coverOf: (Track) -> File?,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val shown = remember(library, query) {
        val q = query.trim().lowercase(TR)
        if (q.isEmpty()) library
        else library.filter { it.title.lowercase(TR).contains(q) || it.artist.lowercase(TR).contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Şarkı ekle") },
        text = {
            Column {
                OutlinedTextField(
                    query, { query = it }, placeholder = { Text("Ara") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text("${selected.size} seçili", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val ids = shown.map { it.id }
                        selected = if (ids.all { it in selected }) selected - ids.toSet() else selected + ids
                    }) { Text("Görünenlerin hepsi") }
                }
                if (library.isEmpty()) {
                    Text("Kütüphanedeki tüm şarkılar zaten bu listede.", modifier = Modifier.padding(8.dp))
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(shown, key = { it.id }) { t ->
                        val on = t.id in selected
                        ListItem(
                            colors = transparentRow(),
                            modifier = Modifier.clickable { selected = if (on) selected - t.id else selected + t.id },
                            leadingContent = { Kapak(coverOf(t), Modifier.size(40.dp), corner = 8.dp) },
                            headlineContent = { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = if (t.artist.isNotBlank()) {
                                { Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            } else null,
                            trailingContent = {
                                Checkbox(checked = on, onCheckedChange = { selected = if (on) selected - t.id else selected + t.id })
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = {
                // kütüphane sırasını koru
                onConfirm(library.map { it.id }.filter { it in selected })
            }) { Text("Ekle (${selected.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

// ---------------- Diyaloglar ----------------

@Composable
private fun AddDialog(
    initial: String,
    onDismiss: () -> Unit,
    onAdd: (String, String?) -> Unit,
    onSearch: suspend (String) -> List<SearchResult>,
    onPick: (SearchResult, Boolean) -> Unit,
    onBulk: () -> Unit,
    indir: Boolean,
    onIndir: (Boolean) -> Unit,
    onPreview: (SearchResult) -> Unit = {},
    onTelefondan: () -> Unit = {},
    calanId: String? = null,
    calarken: Boolean = false,
) {
    var eklenen by remember { mutableStateOf(mapOf<String, Boolean>()) } // id -> indirildi mi
    var text by remember { mutableStateOf(initial) }
    var title by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val input = text.trim()
    val isLink = input.startsWith("http://") || input.startsWith("https://")

    fun doSearch() {
        searching = true; error = null
        scope.launch {
            try {
                results = onSearch(input)
                if (results.isEmpty()) error = "Sonuç bulunamadı"
            } catch (e: Exception) {
                error = "Arama başarısız: ${e.message?.lines()?.lastOrNull { it.isNotBlank() } ?: ""}"
            }
            searching = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Şarkı ekle") },
        text = {
            // Arama başlayınca klavyeyi kapat ki sonuçlar görünsün (pencerenin kendi klavye denetimi)
            val odak = androidx.compose.ui.platform.LocalFocusManager.current
            val klavye = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            val pencere = androidx.compose.ui.platform.LocalView.current
            LaunchedEffect(searching) {
                if (searching) {
                    klavye?.hide(); odak.clearFocus()
                    pencere.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        ?.hideSoftInputFromWindow(pencere.windowToken, 0)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text, { text = it; results = emptyList(); error = null },
                    label = { Text("Şarkı adı ya da YouTube / Spotify linki") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
                        if (isLink) onAdd(input, title.ifBlank { null }) else if (input.isNotEmpty()) doSearch()
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isLink && !input.contains("spotify")) {
                    OutlinedTextField(title, { title = it }, label = { Text("Ad (isteğe bağlı)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                }
                if (results.isEmpty()) IndirAnahtari(indir, onIndir)
                if (results.isEmpty() && !searching) {
                    TextButton(onClick = onBulk) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null); Spacer(Modifier.width(6.dp))
                        Text("Elimde liste var, toplu ekle")
                    }
                    TextButton(onClick = onTelefondan) {
                        Icon(Icons.Default.PhoneAndroid, null); Spacer(Modifier.width(6.dp))
                        Text("Telefondaki müziklerden ekle")
                    }
                }
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (results.isNotEmpty()) {
                    Text("Dinlemek için dokun · ➕ kütüphaneye ekler · ⬇ indirir",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(results, key = { it.id }) { r ->
                            val calan = calanId == "yt:${r.id}"
                            val durum = eklenen[r.id]
                            ListItem(
                                colors = transparentRow(),
                                modifier = Modifier.clickable { onPreview(r) },
                                leadingContent = {
                                    Box(contentAlignment = Alignment.Center) {
                                        Kapak("https://i.ytimg.com/vi/${r.id}/mqdefault.jpg", Modifier.size(48.dp), corner = 8.dp)
                                        if (calan) {
                                            Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp)))
                                            Icon(if (calarken) Icons.Default.GraphicEq else Icons.Default.Pause, null,
                                                tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                },
                                headlineContent = {
                                    Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        color = if (calan) MaterialTheme.colorScheme.primary else Color.Unspecified)
                                },
                                supportingContent = {
                                    Text(listOf(r.channel, if (r.duration > 0) fmt(r.duration * 1000) else "")
                                        .filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1)
                                },
                                trailingContent = {
                                    Row {
                                        if (durum == null) {
                                            IconButton(onClick = { onPick(r, false); eklenen = eklenen + (r.id to false) }, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Default.LibraryAdd, "Kütüphaneye ekle")
                                            }
                                            IconButton(onClick = { onPick(r, true); eklenen = eklenen + (r.id to true) }, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Default.Download, "İndir")
                                            }
                                        } else {
                                            if (!durum) IconButton(onClick = { onPick(r, true); eklenen = eklenen + (r.id to true) }, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Default.Download, "İndir")
                                            }
                                            Icon(if (durum) Icons.Default.DownloadDone else Icons.Default.LibraryAddCheck,
                                                if (durum) "İndiriliyor" else "Kütüphanede",
                                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(6.dp))
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isLink) {
                TextButton(onClick = { onAdd(input, title.ifBlank { null }) }) { Text(if (indir) "İndir" else "Ekle") }
            } else {
                TextButton(enabled = input.isNotEmpty() && !searching, onClick = { doSearch() }) { Text("Ara") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun BulkDialog(
    indir: Boolean,
    onIndir: (Boolean) -> Unit,
    initial: String,
    onDismiss: () -> Unit,
    onImport: (String, String?) -> Unit,
) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    var listName by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text = it }
            if (listName.isBlank()) {
                uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.let { listName = it }
            }
        }
    }
    val count = remember(text) { text.lines().count { it.isNotBlank() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Toplu ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Her satıra bir şarkı yaz (\"Sanatçı - Şarkı\" en iyisi) ya da Spotify / YouTube şarkı linklerini yapıştır.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    text, { text = it },
                    placeholder = { Text("Tarkan - Şımarık\nSezen Aksu - Firuze\n…") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { picker.launch(arrayOf("text/*", "application/csv", "text/csv")) }) {
                        Text("Dosyadan aç (.txt / .csv)")
                    }
                    Spacer(Modifier.weight(1f))
                    Text("$count satır", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(listName, { listName = it }, label = { Text("Çalma listesi adı (isteğe bağlı)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                IndirAnahtari(indir, onIndir)
            }
        },
        confirmButton = {
            TextButton(enabled = count > 0, onClick = { onImport(text, listName.ifBlank { null }) }) {
                Text(if (indir) "Hepsini indir" else "Hepsini ekle")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** "Telefona indir" aç/kapa: kapalıysa şarkı sadece kütüphaneye eklenir, internetten çalınır. */
@Composable
private fun IndirAnahtari(indir: Boolean, onIndir: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onIndir(!indir) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Telefona indir", fontWeight = FontWeight.SemiBold)
            Text(
                if (indir) "İnternetsiz de dinlenebilir" else "Sadece kütüphaneye eklenir, internetten çalınır",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Switch(checked = indir, onCheckedChange = onIndir)
    }
}

@Composable
private fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Listeye ekle") },
        text = {
            Column {
                playlists.forEach { p ->
                    ListItem(
                        colors = transparentRow(),
                        modifier = Modifier.clickable { onPick(p.id) },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                        headlineContent = { Text(p.name) },
                    )
                }
                OutlinedTextField(newName, { newName = it }, label = { Text("Yeni liste adı") }, singleLine = true,
                    modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(enabled = newName.isNotBlank(), onClick = { onCreate(newName.trim()) }) { Text("Oluştur ve ekle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Ad") }, singleLine = true) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onOk(name.trim()) }) { Text("Oluştur") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

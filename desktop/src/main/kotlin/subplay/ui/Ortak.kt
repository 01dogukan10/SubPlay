package subplay.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import subplay.Kutuphane
import subplay.Oynatici
import subplay.Playlist
import subplay.Track
import subplay.Tur
import java.awt.Desktop
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/** Ekranlar arası gezinti. */
sealed class Sayfa {
    data object Kutuphane : Sayfa()
    data object Listeler : Sayfa()
    data class Liste(val id: String) : Sayfa()
    data class Ozel(val tur: String) : Sayfa() // son, cok, unutulan, sonCalinan
    data object Ekle : Sayfa()
    data object Podcastlar : Sayfa()
    data class PodcastSayfasi(val id: String) : Sayfa()
    data object Istatistik : Sayfa()
    data object Ayarlar : Sayfa()
    data object YeniCikanlar : Sayfa()
    data class Sanatci(val ad: String) : Sayfa()
    data class Album(val ad: String, val sanatci: String) : Sayfa()
    data class Arama(val q: String) : Sayfa()
}

object Gezinti {
    var sayfa by mutableStateOf<Sayfa>(Sayfa.Kutuphane)
        private set
    private val gecmis = ArrayList<Sayfa>()
    fun git(s: Sayfa) { if (s != sayfa) { gecmis += sayfa; if (gecmis.size > 30) gecmis.removeAt(0); sayfa = s } }
    fun geri() { gecmis.removeLastOrNull()?.let { sayfa = it } }
    /** Geçmişe eklemeden sayfayı değiştir (yazarken arama sonuçları). */
    fun degistir(s: Sayfa) { sayfa = s }
    val geriVar get() = gecmis.isNotEmpty()
}

/** Ekranın altında kısa mesaj (isteğe bağlı "Geri al" gibi bir düğmeyle). */
data class Mesaj(val metin: String, val eylemAdi: String? = null, val eylem: (() -> Unit)? = null, val no: Long = System.nanoTime())

object Mesajlar {
    var simdi by mutableStateOf<Mesaj?>(null)
    fun goster(metin: String, eylemAdi: String? = null, eylem: (() -> Unit)? = null) { simdi = Mesaj(metin, eylemAdi, eylem) }
}

/** Açık pencere (diyalog). */
object Diyalog {
    var icerik by mutableStateOf<(@Composable () -> Unit)?>(null)
    fun goster(i: @Composable () -> Unit) { icerik = i }
    fun kapat() { icerik = null }
}

@Composable
fun MetinDiyalogu(baslik: String, ilk: String = "", etiket: String = "", tamam: String = "Tamam", onTamam: (String) -> Unit) {
    var m by remember { mutableStateOf(ilk) }
    val fr = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text(baslik) },
        text = {
            OutlinedTextField(m, { m = it }, label = if (etiket.isNotEmpty()) ({ Text(etiket) }) else null, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(fr).onKeyEvent {
                    if (it.key == Key.Enter && m.isNotBlank()) { Diyalog.kapat(); onTamam(m.trim()); true } else false
                })
            LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
        },
        confirmButton = { TextButton({ Diyalog.kapat(); onTamam(m.trim()) }, enabled = m.isNotBlank()) { Text(tamam) } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

@Composable
fun OnayDiyalogu(baslik: String, metin: String, tamam: String = "Evet", onTamam: () -> Unit) {
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text(baslik) },
        text = { Text(metin) },
        confirmButton = { TextButton({ Diyalog.kapat(); onTamam() }) { Text(tamam) } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

/** Şarkıları bir listeye eklemek için liste seçimi. */
@Composable
fun ListeSecDiyalogu(idler: List<String>) {
    val listeler by Kutuphane.playlists.collectAsState()
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text(if (idler.size == 1) "Listeye ekle" else "${idler.size} şarkıyı listeye ekle") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clickable {
                        Diyalog.goster { MetinDiyalogu("Yeni liste", etiket = "Liste adı", tamam = "Oluştur") { ad ->
                            val id = Kutuphane.listeOlustur(ad); Kutuphane.listeyeEkle(id, *idler.toTypedArray())
                            Mesajlar.goster("\"$ad\" listesine eklendi")
                        } }
                    }.padding(12.dp)) { Text("+ Yeni liste", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
                }
                items(listeler.filter { it.karisim == null }) { p ->
                    val hepsiVar = idler.all { it in p.trackIds }
                    Row(Modifier.fillMaxWidth().clickable {
                        Diyalog.kapat()
                        Kutuphane.listeyeEkle(p.id, *idler.toTypedArray())
                        Mesajlar.goster("\"${p.name}\" listesine eklendi")
                    }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, Modifier.weight(1f))
                        if (hepsiVar) Text("zaten var", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(Diyalog::kapat) { Text("Kapat") } },
    )
}

@Composable
fun SarkiDuzenleDiyalogu(t: Track) {
    var ad by remember { mutableStateOf(t.title) }
    var s by remember { mutableStateOf(t.artist) }
    var al by remember { mutableStateOf(t.album.orEmpty()) }
    AlertDialog(
        onDismissRequest = Diyalog::kapat,
        title = { Text("Şarkıyı düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ad, { ad = it }, label = { Text("Ad") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(s, { s = it }, label = { Text("Sanatçı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(al, { al = it }, label = { Text("Albüm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton({
                    dosyaSec("Kapak resmi seç", listOf("jpg", "jpeg", "png", "webp"))?.let { f -> Kutuphane.kapakDegistir(t.id, f) }
                }) { Text("Kapak resmini değiştir…") }
            }
        },
        confirmButton = { TextButton({ Diyalog.kapat(); Kutuphane.duzenle(t.id, ad, s, al) }) { Text("Kaydet") } },
        dismissButton = { TextButton(Diyalog::kapat) { Text("Vazgeç") } },
    )
}

fun dosyaSec(baslik: String, uzantilar: List<String>? = null, coklu: Boolean = false, klasor: Boolean = false): File? =
    dosyalarSec(baslik, uzantilar, coklu, klasor).firstOrNull()

fun dosyalarSec(baslik: String, uzantilar: List<String>? = null, coklu: Boolean = true, klasor: Boolean = false): List<File> {
    val c = JFileChooser().apply {
        dialogTitle = baslik
        isMultiSelectionEnabled = coklu
        fileSelectionMode = if (klasor) JFileChooser.DIRECTORIES_ONLY else JFileChooser.FILES_AND_DIRECTORIES
        if (uzantilar != null) fileFilter = FileNameExtensionFilter(uzantilar.joinToString(", "), *uzantilar.toTypedArray())
    }
    return if (c.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        if (coklu) c.selectedFiles.toList() else listOfNotNull(c.selectedFile)
    } else emptyList()
}

fun klasordeGoster(f: File) {
    runCatching {
        if (subplay.Sistem.windows) ProcessBuilder("explorer.exe", "/select,", f.absolutePath).start()
        else Desktop.getDesktop().open(f.parentFile)
    }.onFailure { runCatching { ProcessBuilder("xdg-open", f.parentFile.absolutePath).start() } }
}

fun webAc(url: String) {
    runCatching { Desktop.getDesktop().browse(java.net.URI(url)) }
        .onFailure { runCatching { ProcessBuilder(if (subplay.Sistem.windows) listOf("cmd", "/c", "start", url) else listOf("xdg-open", url)).start() } }
}

data class MenuOge(val ad: String, val eylem: () -> Unit)

/** Bir şarkı için menü seçenekleri (sağ tık ve ⋮ düğmesi aynı listeyi kullanır). */
fun sarkiMenusu(t: Track, liste: Playlist? = null, sira: List<Track>? = null): List<MenuOge> = buildList {
    add(MenuOge("Çal") { Oynatici.sarkilariCal(sira ?: listOf(t), t.id) })
    add(MenuOge("Sonra çal") { Oynatici.siraya(listOf(Oynatici.sarkiOgesi(t)), hemenSonra = true) })
    add(MenuOge("Sıraya ekle") { Oynatici.siraya(listOf(Oynatici.sarkiOgesi(t)), hemenSonra = false) })
    add(MenuOge("Radyo başlat") { Oynatici.radyoBaslat(Oynatici.sarkiOgesi(t)) })
    add(MenuOge(if (Kutuphane.begenildi(t.id)) "Beğenmekten vazgeç" else "Beğen") { Kutuphane.begen(t.id) })
    add(MenuOge("Listeye ekle…") { Diyalog.goster { ListeSecDiyalogu(listOf(t.id)) } })
    if (liste != null && liste.karisim == null) add(MenuOge("Bu listeden çıkar") {
        Kutuphane.listedenCikar(liste.id, listOf(t.id))
        Mesajlar.goster("Listeden çıkarıldı", "Geri al") { Kutuphane.listeSirasiniAyarla(liste.id, liste.trackIds) }
    })
    if (t.artist.isNotBlank()) add(MenuOge("Sanatçıya git: ${subplay.anaSanatci(t.artist)}") { Gezinti.git(Sayfa.Sanatci(subplay.anaSanatci(t.artist))) })
    if (t.indirildi) {
        add(MenuOge("Klasörde göster") { Kutuphane.dosya(t)?.let(::klasordeGoster) })
        add(MenuOge("İndirilen dosyayı sil (listede kalsın)") { Kutuphane.dosyayiSil(t) })
    } else add(MenuOge("Bilgisayara indir") { Kutuphane.sarkiyiIndir(t) })
    add(MenuOge("Düzenle…") { Diyalog.goster { SarkiDuzenleDiyalogu(t) } })
    t.videoId?.let { v -> add(MenuOge("YouTube'da aç") { webAc("https://www.youtube.com/watch?v=$v") }) }
    add(MenuOge("Kütüphaneden kaldır") {
        val geri = Kutuphane.kaldir(listOf(t))
        Mesajlar.goster("Kaldırıldı: ${t.title}", "Geri al") { geri() }
    })
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SarkiSatiri(
    t: Track,
    no: Int?,
    menu: () -> List<MenuOge>,
    onCal: () -> Unit,
    modifier: Modifier = Modifier,
    secili: Boolean = false,
    /** Tek tık: 0 normal, 1 Ctrl ile, 2 Shift ile (çoklu seçim). Verilmezse tek tık çalar. */
    onTik: ((Int) -> Unit)? = null,
    sagEk: (@Composable () -> Unit)? = null,
) {
    var tus by remember { mutableStateOf(0) }
    val odak = androidx.compose.ui.platform.LocalFocusManager.current
    val simdi by Oynatici.simdi.collectAsState()
    val caliyor by Oynatici.caliyor.collectAsState()
    val listeler by Kutuphane.playlists.collectAsState()
    val gorevler by Kutuphane.gorevler.collectAsState()
    val begendi = listeler.find { it.id == Kutuphane.BEGENI_ID }?.trackIds?.contains(t.id) == true
    val aktif = simdi?.tur == Tur.SARKI && simdi?.trackId == t.id
    val indiriliyor = gorevler.find { it.id == "indir:${t.id}" }
    val etkilesim = remember { MutableInteractionSource() }
    val ustunde by etkilesim.collectIsHoveredAsState()
    var menuAcik by remember { mutableStateOf(false) }
    ContextMenuArea(items = { menu().map { ContextMenuItem(it.ad, it.eylem) } }) {
        Row(
            modifier.fillMaxWidth()
                .clip8()
                .background(
                    when {
                        secili -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        ustunde -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        else -> Color.Transparent
                    }
                )
                .hoverable(etkilesim)
                .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.input.pointer.PointerEventPass.Initial) { e ->
                    val k = e.keyboardModifiers
                    tus = when { k.isCtrlPressed || k.isMetaPressed -> 1; k.isShiftPressed -> 2; else -> 0 }
                }
                // Satır klavye odağı almasın: boşluk tuşu çal/duraklat olarak kalsın
                .focusProperties { canFocus = false }
                .combinedClickable(onClick = { odak.clearFocus(); if (onTik != null) onTik(tus) else onCal() }, onDoubleClick = { odak.clearFocus(); onCal() })
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                when {
                    aktif -> Icon(if (caliyor) Icons.Default.GraphicEq else Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    ustunde -> IconButton(onCal, Modifier.size(30.dp)) { Icon(Icons.Default.PlayArrow, "Çal", Modifier.size(20.dp)) }
                    no != null -> Text("$no", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            KapakResmi(Kutuphane.kapak(t), 42.dp, Modifier.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                    color = if (aktif) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Text(t.artist.ifBlank { "Bilinmeyen sanatçı" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(t.album.orEmpty(), Modifier.weight(0.6f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            sagEk?.invoke()
            if (indiriliyor != null) {
                Text(indiriliyor.hata?.let { "hata" } ?: indiriliyor.ilerleme?.let { "%${(it * 100).toInt()}" } ?: "…",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp))
            } else {
                Icon(if (t.indirildi) Icons.Default.DownloadDone else Icons.Default.CloudQueue, if (t.indirildi) "İndirildi" else "İnternetten çalar",
                    Modifier.padding(horizontal = 6.dp).size(16.dp),
                    tint = if (t.indirildi) MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
            IconButton({ Kutuphane.begen(t.id) }, Modifier.size(34.dp)) {
                Icon(if (begendi) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Beğen", Modifier.size(18.dp),
                    tint = if (begendi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (ustunde) 1f else 0.4f))
            }
            Box {
                IconButton({ menuAcik = true }, Modifier.size(34.dp)) { Icon(Icons.Default.MoreVert, "Seçenekler", Modifier.size(18.dp)) }
                DropdownMenu(menuAcik, { menuAcik = false }) {
                    menu().forEach { m -> DropdownMenuItem(text = { Text(m.ad) }, onClick = { menuAcik = false; m.eylem() }) }
                }
            }
        }
    }
}

fun Modifier.clip8() = this.then(Modifier.clip(RoundedCornerShape(8.dp)))

@Composable
fun BaslikSatiri(baslik: String, alt: String? = null, sag: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).widthIn(min = 160.dp)) {
            Text(baslik, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (alt != null) Text(alt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        sag()
    }
}

@Composable
fun BosDurum(metin: String, alt: String? = null) {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(metin, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (alt != null) { Spacer(Modifier.size(6.dp)); Text(alt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun AyarSatiri(baslik: String, alt: String? = null, deger: Boolean, onDegis: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip8().clickable { onDegis(!deger) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(baslik)
            if (alt != null) Text(alt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(deger, onDegis)
    }
}

@Composable
fun Ayirac() = HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

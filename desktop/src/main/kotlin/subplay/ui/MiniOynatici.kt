package subplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.foundation.window.WindowDraggableArea
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import subplay.Ayarlar
import subplay.Kutuphane
import subplay.Oynatici
import subplay.Tur

/** Mini oynatıcı açık mı. Açılınca ana pencere gizlenir, kapanınca geri gelir. */
val miniAcik = MutableStateFlow(false)

fun miniDegistir() {
    val ac = !miniAcik.value
    miniAcik.value = ac
    subplay.pencereGorunur.value = !ac
    if (!ac) subplay.gosterIstegi.value++
}

@Composable
fun MiniOynaticiPenceresi(ikon: androidx.compose.ui.graphics.painter.Painter?) {
    val ustte by Ayarlar.miniUstte.collectAsState()
    val ekran = remember { runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull() }
    val kayitli = remember { runCatching { JSONObject(Ayarlar.miniKonum.value) }.getOrNull() }
    val genislik = 380; val yukseklik = 116
    val durum = rememberWindowState(
        size = DpSize(genislik.dp, yukseklik.dp),
        position = if (kayitli != null) WindowPosition(kayitli.optInt("x").dp, kayitli.optInt("y").dp)
        else WindowPosition((((ekran?.let { it.x + it.width } ?: 1280) - genislik - 24)).dp, (((ekran?.let { it.y + it.height } ?: 800) - yukseklik - 24)).dp),
    )
    LaunchedEffect(durum) {
        androidx.compose.runtime.snapshotFlow { durum.position }.collect { p ->
            if (p is WindowPosition.Absolute) Ayarlar.miniKonum.value = JSONObject().put("x", p.x.value.toInt()).put("y", p.y.value.toInt()).toString()
        }
    }
    Window(
        onCloseRequest = ::miniDegistir,
        state = durum,
        title = "SubPlay mini",
        icon = ikon,
        undecorated = true,
        resizable = false,
        alwaysOnTop = ustte,
    ) {
        SubPlayTema {
            WindowDraggableArea { MiniIcerik() }
        }
    }
}

@Composable
private fun MiniIcerik() {
    val o by Oynatici.simdi.collectAsState()
    val caliyor by Oynatici.caliyor.collectAsState()
    val konum by Oynatici.konum.collectAsState()
    val sure by Oynatici.sure.collectAsState()
    val ustte by Ayarlar.miniUstte.collectAsState()
    val listeler by Kutuphane.playlists.collectAsState()
    var renk by remember { mutableStateOf(Color(0xFF2A2A33)) }
    val begendi = o?.tur == Tur.SARKI && listeler.find { it.id == Kutuphane.BEGENI_ID }?.trackIds?.contains(o?.trackId) == true
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(renk.copy(alpha = 0.35f), Color.Transparent)))) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    KapakResmi(kapakKaynagi(o), 72.dp, pikselBoyut = 200, renkAl = { renk = it })
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(o?.baslik ?: "Bir şey çalmıyor", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(o?.sanatci.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(Oynatici::onceki, Modifier.size(34.dp)) { Icon(Icons.Default.SkipPrevious, "Önceki") }
                            IconButton(Oynatici::oynatDuraklat, Modifier.size(38.dp)) {
                                Icon(if (caliyor) Icons.Default.Pause else Icons.Default.PlayArrow, if (caliyor) "Duraklat" else "Çal", Modifier.size(30.dp))
                            }
                            IconButton(Oynatici::sonraki, Modifier.size(34.dp)) { Icon(Icons.Default.SkipNext, "Sonraki") }
                            if (o?.tur == Tur.SARKI) IconButton({ Oynatici.begen() }, Modifier.size(34.dp)) {
                                Icon(if (begendi) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Beğen", Modifier.size(18.dp),
                                    tint = if (begendi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Column {
                        IconButton({ Ayarlar.miniUstte.value = !ustte; Ayarlar.kaydet() }, Modifier.size(30.dp)) {
                            Icon(if (ustte) Icons.Default.PushPin else Icons.Outlined.PushPin, "Her zaman üstte", Modifier.size(16.dp),
                                tint = if (ustte) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ miniDegistir() }, Modifier.size(30.dp)) { Icon(Icons.Default.OpenInFull, "Büyük pencere", Modifier.size(16.dp)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { if (sure > 0) (konum.toFloat() / sure).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    trackColor = Color.Transparent,
                )
            }
        }
    }
}

package subplay.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkImage
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import subplay.Ag
import java.io.File
import java.security.MessageDigest

/** Kapak resimleri: diskten / internetten okunur, küçültülüp bellekte tutulur. */
object Resimler {
    private val bellek = object : LinkedHashMap<String, ImageBitmap>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 400
    }
    private val bos = HashSet<String>()
    private val ortalamaRenk = HashMap<String, Color>()
    private val agKlasoru = File(subplay.Yollar.veri, "resim_onbellek").apply { mkdirs() }

    fun bellekte(anahtar: String): ImageBitmap? = synchronized(bellek) { bellek[anahtar] }

    private fun kucult(b: ByteArray, boyut: Int): ImageBitmap? = runCatching {
        val img = SkImage.makeFromEncoded(b)
        val o = minOf(1f, boyut.toFloat() / maxOf(img.width, img.height))
        val w = (img.width * o).toInt().coerceAtLeast(1); val h = (img.height * o).toInt().coerceAtLeast(1)
        if (o >= 1f) return@runCatching img.toComposeImageBitmap()
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.drawImageRect(img, Rect.makeWH(w.toFloat(), h.toFloat()))
        s.makeImageSnapshot().toComposeImageBitmap()
    }.getOrNull()

    private fun agDosyasi(url: String): File {
        val h = MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(agKlasoru, h)
    }

    suspend fun yukle(kaynak: Any?, boyut: Int): ImageBitmap? {
        kaynak ?: return null
        val anahtar = "$kaynak@$boyut"
        bellekte(anahtar)?.let { return it }
        if (synchronized(bos) { anahtar in bos }) return null
        val bmp = withContext(Dispatchers.IO) {
            val bayt = runCatching {
                when (kaynak) {
                    is File -> if (kaynak.exists()) kaynak.readBytes() else null
                    is String -> if (kaynak.startsWith("http")) {
                        val f = agDosyasi(kaynak)
                        if (!f.exists()) Ag.indir(kaynak, f)
                        f.readBytes()
                    } else File(kaynak).takeIf { it.exists() }?.readBytes()
                    else -> null
                }
            }.getOrNull()
            bayt?.let { kucult(it, boyut) }
        }
        if (bmp == null) synchronized(bos) { bos += anahtar } else synchronized(bellek) { bellek[anahtar] = bmp }
        return bmp
    }

    /** Kapağın baskın rengi (oynatıcı arka planı için). */
    fun renk(anahtar: String, bmp: ImageBitmap): Color = synchronized(ortalamaRenk) {
        ortalamaRenk.getOrPut(anahtar) {
            runCatching {
                val pm = bmp.toPixelMap()
                var r = 0f; var g = 0f; var b = 0f; var n = 0
                val adim = maxOf(1, pm.width / 16)
                for (x in 0 until pm.width step adim) for (y in 0 until pm.height step adim) {
                    val c = pm[x, y]
                    // çok koyu ve çok açık pikselleri az say
                    val l = (c.red + c.green + c.blue) / 3
                    if (l < 0.08f || l > 0.95f) continue
                    r += c.red; g += c.green; b += c.blue; n++
                }
                if (n == 0) Color(0xFF333340) else Color(r / n, g / n, b / n)
            }.getOrDefault(Color(0xFF333340))
        }
    }

    fun unut(f: File) = synchronized(bellek) { bellek.keys.filter { it.startsWith(f.toString() + "@") }.forEach { bellek.remove(it) } }
}

@Composable
fun KapakResmi(
    kaynak: Any?,
    boyut: Dp,
    modifier: Modifier = Modifier,
    kose: Dp = 6.dp,
    yedekIkon: ImageVector = Icons.Default.MusicNote,
    pikselBoyut: Int = 160,
    renkAl: ((Color) -> Unit)? = null,
) {
    val anahtar = "$kaynak@$pikselBoyut"
    var bmp by remember(anahtar) { mutableStateOf(Resimler.bellekte(anahtar)) }
    LaunchedEffect(anahtar) {
        if (bmp == null) bmp = Resimler.yukle(kaynak, pikselBoyut)
        val b = bmp
        if (renkAl != null) renkAl(if (b != null) Resimler.renk(anahtar, b) else Color(0xFF2A2A33))
    }
    Box(
        modifier.size(boyut).clip(RoundedCornerShape(kose)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(yedekIkon, null, Modifier.size(boyut * 0.45f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

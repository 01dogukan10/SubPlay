package subplay

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel

/**
 * Ses çalma: arka planda görünmez bir mpv çalışır, JSON komutlarıyla yönetilir.
 * Tüm çağrılar sırayla (tek kanaldan istek -> yanıt) yapılır, aynı anda okuma/yazma olmaz.
 */
class Mpv {
    private var surec: Process? = null
    private var giris: InputStream? = null
    private var cikis: OutputStream? = null
    private var kapat: (() -> Unit)? = null
    private var istekNo = 0
    private val kilit = Any()

    companion object {
        /** mpv programı: Windows'ta paketle gelir, Linux'ta sistemde kurulu olmalı. */
        fun bul(): File? {
            if (Sistem.windows) {
                Yollar.paket?.let { p -> listOf(File(p, "mpv/mpv.exe"), File(p, "mpv.exe")).firstOrNull { it.exists() }?.let { return it } }
                File(Yollar.bin, "mpv/mpv.exe").takeIf { it.exists() }?.let { return it }
            }
            val yol = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            val ad = if (Sistem.windows) "mpv.exe" else "mpv"
            yol.map { File(it, ad) }.firstOrNull { it.canExecute() }?.let { return it }
            return listOf("/usr/bin/mpv", "/usr/local/bin/mpv", "/app/bin/mpv").map(::File).firstOrNull { it.canExecute() }
        }
    }

    val calisiyor: Boolean get() = surec?.isAlive == true && cikis != null

    fun baslat(ses: Int) {
        durdur()
        val mpv = bul() ?: throw IOException("mpv bulunamadı")
        val ad = "subplay-mpv-${ProcessHandle.current().pid()}"
        val soket = if (Sistem.windows) "\\\\.\\pipe\\$ad"
        else File(System.getenv("XDG_RUNTIME_DIR")?.ifBlank { null } ?: System.getProperty("java.io.tmpdir"), "$ad.sock").path
        if (!Sistem.windows) File(soket).delete()
        val komut = listOf(
            mpv.path, "--idle=yes", "--no-video", "--no-terminal", "--force-window=no", "--audio-display=no",
            "--keep-open=yes", "--ytdl=no", "--input-ipc-server=$soket", "--volume=$ses", "--volume-max=100",
            "--cache=yes", "--demuxer-max-bytes=60MiB", "--demuxer-readahead-secs=60", "--gapless-audio=weak",
            "--network-timeout=20", "--user-agent=${Ag.TARAYICI}", "--msg-level=all=no", "--input-default-bindings=no",
            "--title=SubPlay", "--audio-client-name=SubPlay",
        ) + ((System.getProperty("subplay.mpv.ek") ?: System.getenv("SUBPLAY_MPV_EK"))?.split(' ')?.filter { it.isNotBlank() } ?: emptyList())
        val p = ProcessBuilder(komut).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        surec = p
        // Soket hazır olana kadar bekle
        val son = System.currentTimeMillis() + 8000
        var hata: Exception? = null
        while (System.currentTimeMillis() < son) {
            if (!p.isAlive) throw IOException("mpv açılamadı")
            try { baglan(soket); hata = null; break } catch (e: Exception) { hata = e; Thread.sleep(100) }
        }
        if (hata != null || cikis == null) throw IOException("mpv'ye bağlanılamadı: ${hata?.message}")
        runCatching { komut("disable_event", "all") }
    }

    private fun baglan(soket: String) {
        if (Sistem.windows) {
            val f = RandomAccessFile(soket, "rw")
            giris = object : InputStream() {
                override fun read(): Int = f.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int = f.read(b, off, len)
            }
            cikis = object : OutputStream() {
                override fun write(b: Int) = f.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) = f.write(b, off, len)
            }
            kapat = { runCatching { f.close() } }
        } else {
            if (!File(soket).exists()) throw IOException("soket yok")
            val ch = SocketChannel.open(StandardProtocolFamily.UNIX)
            ch.connect(UnixDomainSocketAddress.of(soket))
            giris = Channels.newInputStream(ch)
            cikis = Channels.newOutputStream(ch)
            kapat = { runCatching { ch.close() }; File(soket).delete() }
        }
    }

    fun durdur() {
        runCatching { synchronized(kilit) { cikis?.let { yaz(it, JSONObject().put("command", JSONArray().put("quit"))) } } }
        kapat?.invoke(); kapat = null; giris = null; cikis = null
        surec?.let { p -> if (!p.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly() }
        surec = null
    }

    private fun yaz(o: OutputStream, j: JSONObject) {
        o.write((j.toString() + "\n").toByteArray(Charsets.UTF_8)); o.flush()
    }

    private fun satirOku(g: InputStream): String {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = g.read()
            if (c < 0) throw IOException("mpv bağlantısı kapandı")
            if (c == '\n'.code) break
            b.write(c)
        }
        return b.toString(Charsets.UTF_8)
    }

    /** Komut gönderir, yanıtı bekler. Hata varsa IOException. */
    fun istek(vararg args: Any?): Any? = synchronized(kilit) {
        val o = cikis ?: throw IOException("mpv çalışmıyor")
        val g = giris ?: throw IOException("mpv çalışmıyor")
        val no = ++istekNo
        val cmd = JSONArray(); args.forEach { cmd.put(it ?: JSONObject.NULL) }
        yaz(o, JSONObject().put("command", cmd).put("request_id", no))
        while (true) {
            val s = satirOku(g)
            val j = runCatching { JSONObject(s) }.getOrNull() ?: continue
            if (j.has("event")) continue
            if (j.optInt("request_id", -1) != no) continue
            val e = j.optString("error", "success")
            if (e != "success") throw IOException(e)
            return@synchronized if (j.isNull("data")) null else j.opt("data")
        }
        @Suppress("UNREACHABLE_CODE") null
    }

    fun komut(vararg args: Any?) { istek(*args) }

    fun al(ad: String): Any? = runCatching { istek("get_property", ad) }.getOrNull()
    fun alSayi(ad: String): Double? = (al(ad) as? Number)?.toDouble()
    fun alMantik(ad: String): Boolean? = al(ad) as? Boolean
    fun ayarla(ad: String, deger: Any) = runCatching { istek("set_property", ad, deger) }.isSuccess
}

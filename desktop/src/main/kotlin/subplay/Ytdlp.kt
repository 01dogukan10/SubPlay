package subplay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * yt-dlp: YouTube arama, akış adresi ve indirme. Program ilk açılışta GitHub'dan indirilir,
 * haftada bir kendini günceller.
 */
object Ytdlp {
    private val dosya = File(Yollar.bin, if (Sistem.windows) "yt-dlp.exe" else "yt-dlp")
    private val kilit = Mutex()
    val durum = MutableStateFlow("")

    private val adres = if (Sistem.windows) "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe"
    else "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_linux"

    /** Program hazır değilse indirir. */
    suspend fun hazirla(): File = kilit.withLock {
        withContext(Dispatchers.IO) {
            if (!dosya.exists() || dosya.length() < 100_000) {
                durum.value = "YouTube aracı indiriliyor (ilk açılış)…"
                try {
                    Ag.indir(adres, dosya) { p -> durum.value = "YouTube aracı indiriliyor… ${p?.let { "%${(it * 100).toInt()}" } ?: ""}" }
                    dosya.setExecutable(true)
                    Ayarlar.ytGuncelleme.value = System.currentTimeMillis()
                } finally { durum.value = "" }
            }
            dosya
        }
    }

    /** Haftada bir güncelle (arka planda). */
    suspend fun gerekirseGuncelle(zorla: Boolean = false): String? {
        if (!zorla && System.currentTimeMillis() - Ayarlar.ytGuncelleme.value < 7 * 86_400_000L) return null
        return runCatching {
            val f = hazirla()
            val c = calistir(listOf(f.path, "-U"), 180)
            Ayarlar.ytGuncelleme.value = System.currentTimeMillis()
            c.second.lines().lastOrNull { it.isNotBlank() }
        }.getOrElse { it.message }
    }

    suspend fun surum(): String = runCatching { calistir(listOf(hazirla().path, "--version"), 30).second.trim() }.getOrDefault("?")

    private val temelSecenekler = listOf("--no-warnings", "--no-playlist", "--ignore-config", "--no-check-certificates")

    /** Komutu çalıştırır: (çıkış kodu, çıktı). */
    fun calistir(komut: List<String>, saniye: Long = 120, satir: ((String) -> Unit)? = null): Pair<Int, String> {
        val pb = ProcessBuilder(komut).redirectErrorStream(false)
        pb.environment()["PYTHONIOENCODING"] = "utf-8"
        pb.environment()["PYTHONUTF8"] = "1"
        val p = pb.start()
        val hata = StringBuilder()
        val ht = Thread { runCatching { p.errorStream.bufferedReader(Charsets.UTF_8).forEachLine { synchronized(hata) { hata.appendLine(it) }; satir?.invoke(it) } } }
            .apply { isDaemon = true; start() }
        val cikti = StringBuilder()
        p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { cikti.appendLine(it); satir?.invoke(it) }
        if (!p.waitFor(saniye, TimeUnit.SECONDS)) { p.destroyForcibly(); throw IOException("YouTube aracı yanıt vermedi") }
        ht.join(2000)
        val kod = p.exitValue()
        if (kod != 0 && cikti.isBlank()) {
            val h = synchronized(hata) { hata.toString() }
            throw IOException(hataMetni(h))
        }
        return kod to cikti.toString()
    }

    private fun hataMetni(h: String): String {
        val son = h.lines().lastOrNull { it.contains("ERROR") } ?: h.lines().lastOrNull { it.isNotBlank() } ?: "Bilinmeyen hata"
        return when {
            son.contains("Sign in to confirm", true) -> "YouTube giriş istiyor (bot şüphesi). Biraz sonra tekrar dene."
            son.contains("Video unavailable", true) -> "Video kullanılamıyor"
            son.contains("Private video", true) -> "Video gizli"
            son.contains("getaddrinfo", true) || son.contains("Unable to download", true) -> "İnternet bağlantısı yok gibi"
            else -> son.removePrefix("ERROR:").trim().take(200)
        }
    }

    suspend fun json(hedef: String, vararg ek: String, liste: Boolean = false, saniye: Long = 120): JSONObject = withContext(Dispatchers.IO) {
        val f = hazirla()
        val sec = if (liste) temelSecenekler.filter { it != "--no-playlist" } + "--yes-playlist" else temelSecenekler
        val (_, out) = calistir(listOf(f.path) + sec + ek.toList() + listOf("-J", hedef), saniye)
        val i = out.indexOf('{')
        if (i < 0) throw IOException("YouTube yanıtı okunamadı")
        JSONObject(out.substring(i))
    }

    suspend fun yazdir(hedef: String, sablon: String, vararg ek: String): List<String> = withContext(Dispatchers.IO) {
        val f = hazirla()
        calistir(listOf(f.path) + temelSecenekler + ek.toList() + listOf("--print", sablon, hedef)).second.lines().filter { it.isNotBlank() }
    }

    /** Ses akış adresi (yaklaşık 5 saat geçerli). */
    private val akisOnbellek = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    suspend fun akisAdresi(videoId: String): String {
        akisOnbellek[videoId]?.let { if (it.second > System.currentTimeMillis()) return it.first }
        val bicim = if (Ayarlar.kalite.value == "dusuk") "bestaudio[abr<=80]/worstaudio/bestaudio" else "bestaudio[ext=m4a]/bestaudio/best"
        val u = yazdir("https://www.youtube.com/watch?v=$videoId", "%(url)s", "-f", bicim)
            .lastOrNull { it.startsWith("http") } ?: throw IOException("Akış adresi alınamadı")
        akisOnbellek[videoId] = u to (System.currentTimeMillis() + 4 * 3600_000L)
        return u
    }

    /** İndirir, oluşan dosyayı döndürür. */
    suspend fun indir(kaynak: String, klasor: File, ad: String, bicim: String, ilerleme: (Float?) -> Unit): File = withContext(Dispatchers.IO) {
        val f = hazirla()
        val sablon = File(klasor, "${dosyaAdi(ad)}.%(ext)s").path
        // Kalite: düşük (küçük dosya), normal (M4A ~128k, her yerde çalar), yüksek (Opus ~160k)
        val secim = when (Ayarlar.kalite.value) {
            "dusuk" -> "bestaudio[ext=m4a][abr<=80]/worstaudio[ext=m4a]/worstaudio"
            "yuksek" -> "bestaudio[ext=webm]/bestaudio"
            else -> "bestaudio[ext=m4a]/bestaudio[ext=mp4]/bestaudio"
        }
        var son: String? = null
        val komut = listOf(f.path) + temelSecenekler + listOf(
            "-f", secim, "-o", sablon, "--newline", "--no-part", "--no-mtime",
            "--progress-template", "download:IL %(progress.downloaded_bytes)s %(progress.total_bytes)s %(progress.total_bytes_estimate)s",
            "--print", "after_move:DOSYA %(filepath)s", kaynak,
        )
        val (kod, _) = calistir(komut, 1800) { l ->
            when {
                l.startsWith("IL ") -> {
                    val p = l.split(' ')
                    val al = p.getOrNull(1)?.toDoubleOrNull()
                    val top = p.getOrNull(2)?.toDoubleOrNull() ?: p.getOrNull(3)?.toDoubleOrNull()
                    ilerleme(if (al != null && top != null && top > 0) (al / top).toFloat().coerceIn(0f, 1f) else null)
                }
                l.startsWith("DOSYA ") -> son = l.removePrefix("DOSYA ").trim()
            }
        }
        val sonuc = son?.let(::File)?.takeIf { it.exists() }
            ?: klasor.listFiles()?.filter { it.name.startsWith(dosyaAdi(ad) + ".") && !it.name.endsWith(".part") }?.maxByOrNull { it.lastModified() }
            ?: throw IOException(if (kod != 0) "İndirilemedi" else "İndirilen dosya bulunamadı")
        sonuc
    }

    fun ytId(u: String): String? =
        Regex("(?:v=|youtu\\.be/|shorts/|/embed/)([A-Za-z0-9_-]{11})").find(u)?.groupValues?.get(1)

    fun youtubeMu(u: String) = u.contains("youtube.com") || u.contains("youtu.be")
}

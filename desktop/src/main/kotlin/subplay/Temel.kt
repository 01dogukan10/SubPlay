package subplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

val TR: Locale = Locale("tr")

/** Uygulamanın her yerinden kullanılan arka plan iş alanı. */
val arkaPlan = CoroutineScope(SupervisorJob() + Dispatchers.IO)

object Sistem {
    val os: String = System.getProperty("os.name").lowercase()
    val windows = os.contains("win")
    val linux = !windows && !os.contains("mac")
    val surum: String = runCatching {
        Sistem::class.java.getResourceAsStream("/surum.txt")!!.bufferedReader().readText().trim()
    }.getOrDefault("geliştirme")
}

/** Veri ve müzik klasörleri. */
object Yollar {
    val veri: File = run {
        val ev = System.getProperty("user.home")
        val d = if (Sistem.windows) File(System.getenv("APPDATA") ?: "$ev\\AppData\\Roaming", "SubPlay")
        else File(System.getenv("XDG_DATA_HOME")?.ifBlank { null } ?: "$ev/.local/share", "SubPlay")
        d.apply { mkdirs() }
    }
    val kapaklar = File(veri, "kapaklar").apply { mkdirs() }
    val sozler = File(veri, "sozler").apply { mkdirs() }
    val bin = File(veri, "bin").apply { mkdirs() }
    val gecici = File(veri, "gecici").apply { mkdirs() }

    fun varsayilanMuzik(): File {
        val ev = System.getProperty("user.home")
        val adaylar = listOf(File(ev, "Music"), File(ev, "Müzik"))
        val kok = adaylar.firstOrNull { it.isDirectory } ?: adaylar.first()
        return File(kok, "SubPlay")
    }

    val muzik: File get() = (Ayarlar.muzikKlasoru.value.ifBlank { null }?.let(::File) ?: varsayilanMuzik()).apply { mkdirs() }
    val podcast: File get() = File(muzik, "Podcastler").apply { mkdirs() }

    /** Paketle gelen dosyalar (Windows'ta mpv). */
    val paket: File? get() = System.getProperty("compose.application.resources.dir")?.let(::File)
}

/** Basit kalıcı ayarlar (ayarlar.json). Değişince ekranlar güncellensin diye StateFlow. */
object Ayarlar {
    private val dosya = File(Yollar.veri, "ayarlar.json")
    private val js: JSONObject = runCatching { JSONObject(dosya.readText()) }.getOrDefault(JSONObject())
    private val tumu = ArrayList<Pair<String, MutableStateFlow<*>>>()

    private fun <T> ayar(ad: String, v: T, oku: (JSONObject, String) -> T): MutableStateFlow<T> {
        val f = MutableStateFlow(if (js.has(ad)) runCatching { oku(js, ad) }.getOrDefault(v) else v)
        tumu += ad to f
        return f
    }
    private fun s(ad: String, v: String) = ayar(ad, v) { o, k -> o.getString(k) }
    private fun b(ad: String, v: Boolean) = ayar(ad, v) { o, k -> o.getBoolean(k) }
    private fun i(ad: String, v: Int) = ayar(ad, v) { o, k -> o.getInt(k) }
    private fun f(ad: String, v: Float) = ayar(ad, v) { o, k -> o.getDouble(k).toFloat() }

    val muzikKlasoru = s("muzik_klasoru", "")
    val vurgu = i("vurgu", 0)
    val trayKapat = b("tepsiye_kapat", true)
    val ses = i("ses", 80)
    val karisik = b("karisik", false)
    val tekrar = i("tekrar", 0) // 0 kapalı, 1 hepsi, 2 tek
    val akilli = b("akilli", false)
    val gizli = b("gizli", false)
    val indirBicim = s("indir_bicim", "m4a") // eski ayar (artık kalite kullanılıyor)
    val indirerekEkle = b("indirerek_ekle", false)
    val eqAcik = b("eq_acik", false)
    val eqBantlar = s("eq_bantlar", "0,0,0,0,0,0,0,0,0,0")
    val eqProfil = s("eq_profil", "Düz")
    val sozKaydirma = b("soz_otomatik", true)
    val podcastHiz = f("podcast_hiz", 1f)
    val podcastOtoIndir = b("podcast_oto_indir", false)
    val podcastOtoSil = b("podcast_oto_sil", false)
    val podcastIlgi = s("podcast_ilgi", "")
    val podcastDil = s("podcast_dil", "")
    val esitlemeAcik = b("esitleme_acik", true)
    val dosyaEsitle = b("dosya_esitle", true)
    val cihazKimligi = s("cihaz_kimligi", "")
    val sonPencere = s("son_pencere", "")
    val ytGuncelleme = ayar("yt_guncelleme", 0L) { o, k -> o.getLong(k) }
    val oneriGecmisi = s("oneri_gecmisi", "{}")
    val siralama = i("siralama", 1)
    val panel = s("panel", "soz") // soz | sira | ""
    val sabitListeler = s("sabit_listeler", "")
    val sonListeler = s("son_listeler", "")
    val neon = b("neon", false)
    val siyah = b("siyah", false)
    val kalite = s("kalite", "normal") // dusuk | normal | yuksek
    val gecisSn = i("gecis_sn", 0)
    val dengeleme = b("dengeleme", false)
    val discord = b("discord", true)
    val miniUstte = b("mini_ustte", true)
    val miniKonum = s("mini_konum", "")
    val lastfmOturum = s("lastfm_oturum", "")
    val lastfmKullanici = s("lastfm_kullanici", "")
    val lastfmAcik = b("lastfm_acik", true)
    val spotifyClientId = s("spotify_client_id", "")
    val spotifyErisim = s("spotify_erisim", "")
    val spotifyYenileme = s("spotify_yenileme", "")
    val spotifyBitis = ayar("spotify_bitis", 0L) { o, k -> o.getLong(k) }

    fun kaydet() {
        val o = JSONObject()
        tumu.forEach { (k, f) -> o.put(k, f.value) }
        runCatching { guvenliYaz(dosya, o.toString(1)) }
    }

    init {
        if (cihazKimligi.value.isBlank()) cihazKimligi.value = java.util.UUID.randomUUID().toString()
        // Değişiklikleri biriktirip saniyede en çok bir kez yaz
        arkaPlan.launch {
            val ilk = tumu.map { it.second.value }
            var onceki = ilk
            while (true) {
                kotlinx.coroutines.delay(1000)
                val simdi = tumu.map { it.second.value }
                if (simdi != onceki) { kaydet(); onceki = simdi }
            }
        }
    }
}

/** Ekranda gösterilecek kısa bildirimler. */
object Bildirim {
    private val _akis = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val akis = _akis.asSharedFlow()
    fun goster(s: String) { _akis.tryEmit(s) }
}

/** Türkçe karakterleri sadeleştirip küçük harfe çevirir (arama için). */
fun ara(s: String): String = s.lowercase(TR).map {
    when (it) { 'ğ' -> 'g'; 'ş' -> 's'; 'ı' -> 'i'; 'ö' -> 'o'; 'ü' -> 'u'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
}.joinToString("")

object Ag {
    const val TARAYICI = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36"

    fun ac(url: String, ua: String = TARAYICI): HttpURLConnection {
        var u = url
        repeat(6) {
            val c = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = false
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept-Language", "tr,en;q=0.8")
            }
            val kod = c.responseCode
            if (kod in 300..399) {
                val yeni = c.getHeaderField("Location") ?: throw IOException("Yönlendirme hatası")
                u = URL(URL(u), yeni).toString(); c.disconnect(); return@repeat
            }
            if (kod !in 200..299) { c.disconnect(); throw IOException("Sunucu yanıt vermedi (HTTP $kod)") }
            return c
        }
        throw IOException("Çok fazla yönlendirme")
    }

    /** (son adres, gövde) */
    fun getir(url: String, ua: String = TARAYICI): Pair<String, String> {
        val c = ac(url, ua)
        try { return c.url.toString() to c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    fun metin(url: String, ua: String = TARAYICI) = getir(url, ua).second

    fun indir(url: String, hedef: File, ilerleme: ((Float?) -> Unit)? = null) {
        val c = ac(url)
        try {
            val boy = c.contentLengthLong
            val tmp = File(hedef.parentFile, hedef.name + ".part")
            c.inputStream.use { g ->
                tmp.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024); var top = 0L; var son = 0L
                    while (true) {
                        val n = g.read(buf); if (n < 0) break
                        o.write(buf, 0, n); top += n
                        if (ilerleme != null && System.currentTimeMillis() - son > 200) {
                            son = System.currentTimeMillis(); ilerleme(if (boy > 0) top.toFloat() / boy else null)
                        }
                    }
                }
            }
            hedef.delete(); if (!tmp.renameTo(hedef)) { tmp.copyTo(hedef, true); tmp.delete() }
        } finally { c.disconnect() }
    }

    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}

fun sureYaz(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Dosya adında kullanılamayan karakterleri atar. */
fun dosyaAdi(s: String): String = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(120).ifBlank { "sarki" }

/** Dosyayı önce geçici adla yazıp sonra yerine koyar (yarım kalırsa eski dosya bozulmaz). */
fun guvenliYaz(f: File, metin: String) {
    val tmp = File(f.parentFile, f.name + ".tmp")
    tmp.writeText(metin)
    if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) { f.writeText(metin); tmp.delete() } }
}

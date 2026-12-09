package subplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** Last.fm: dinlediklerini hesabına kaydeder (scrobble). İnternet yoksa sıraya alır, sonra gönderir. */
object Lastfm {
    const val API_KEY = ""
    private const val SECRET = ""
    private const val ADRES = "https://ws.audioscrobbler.com/2.0/"

    val hazir get() = API_KEY.isNotBlank() && SECRET.isNotBlank()
    val girisDurumu = MutableStateFlow<String?>(null)

    private val alan = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kilit = Mutex()
    private val kuyrukDosyasi get() = File(Yollar.veri, "lastfm_kuyruk.json")

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun kodla(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun istek(p: Map<String, String>, post: Boolean = true): JSONObject {
        val tum = p + ("api_key" to API_KEY)
        val imza = md5(tum.toSortedMap().entries.joinToString("") { it.key + it.value } + SECRET)
        val govde = (tum + ("api_sig" to imza) + ("format" to "json")).entries.joinToString("&") { kodla(it.key) + "=" + kodla(it.value) }
        val c = (URL(if (post) ADRES else "$ADRES?$govde").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "SubPlay")
            if (post) { requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "application/x-www-form-urlencoded") }
        }
        try {
            if (post) c.outputStream.use { it.write(govde.toByteArray()) }
            val metin = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            val j = runCatching { JSONObject(metin) }.getOrDefault(JSONObject())
            if (j.has("error")) {
                // 9: oturum geçersiz (Last.fm'de izin kaldırılmış) → çıkış yap
                if (j.optInt("error") == 9) { Ayarlar.lastfmOturum.value = ""; Ayarlar.lastfmKullanici.value = ""; Ayarlar.kaydet() }
                throw LastfmHatasi(j.optInt("error"), j.optString("message"))
            }
            return j
        } finally { c.disconnect() }
    }

    class LastfmHatasi(val kod: Int, mesaj: String) : IOException(mesaj)

    /** Tarayıcıda izin sayfasını açar, onaylanınca oturumu kaydeder. */
    fun girisYap(tarayiciAc: (String) -> Unit) {
        if (!hazir) return
        alan.launch {
            runCatching {
                girisDurumu.value = "Tarayıcıda Last.fm'e izin ver…"
                val token = istek(mapOf("method" to "auth.getToken"), post = false).getString("token")
                tarayiciAc("https://www.last.fm/api/auth/?api_key=$API_KEY&token=$token")
                val bitis = System.currentTimeMillis() + 5 * 60_000
                while (System.currentTimeMillis() < bitis) {
                    delay(3000)
                    val s = runCatching { istek(mapOf("method" to "auth.getSession", "token" to token), post = false) }.getOrNull() ?: continue
                    val o = s.getJSONObject("session")
                    Ayarlar.lastfmOturum.value = o.getString("key")
                    Ayarlar.lastfmKullanici.value = o.optString("name")
                    Ayarlar.kaydet()
                    girisDurumu.value = null
                    gonderBekleyenleri()
                    return@launch
                }
                girisDurumu.value = "İzin verilmedi, tekrar dene."
            }.onFailure { girisDurumu.value = "Giriş olmadı: ${it.message}" }
        }
    }

    fun cikisYap() {
        Ayarlar.lastfmOturum.value = ""; Ayarlar.lastfmKullanici.value = ""; Ayarlar.kaydet()
    }

    private fun etkin() = hazir && Ayarlar.lastfmAcik.value && Ayarlar.lastfmOturum.value.isNotBlank() && !Ayarlar.gizli.value

    private fun sarkiBilgisi(o: Oge): Triple<String, String, String?>? {
        if (o.tur == Tur.BOLUM) return null
        val album = o.trackId?.let { Kutuphane.sarki(it)?.album }
        val sanatci = o.sanatci.trim(); val ad = o.baslik.trim()
        if (sanatci.isBlank() || ad.isBlank()) return null
        return Triple(sanatci, ad, album)
    }

    /** Bir şarkı bitince/değişince çağrılır. Last.fm kuralı: 30 sn'den uzun ve yarısı ya da 4 dk dinlendiyse. */
    fun dinlendi(o: Oge, baslangicMs: Long, dinlenenMs: Long, sureMs: Long) {
        if (!etkin()) return
        val (sanatci, ad, album) = sarkiBilgisi(o) ?: return
        if (sureMs in 1..30_000) return
        val esik = if (sureMs > 0) minOf(sureMs / 2, 240_000) else 240_000
        if (dinlenenMs < esik) return
        val kayit = JSONObject().put("artist", sanatci).put("track", ad).put("timestamp", baslangicMs / 1000)
        if (album != null) kayit.put("album", album)
        if (sureMs > 0) kayit.put("duration", sureMs / 1000)
        alan.launch {
            kilit.withLock {
                val k = kuyrukOku()
                k.put(kayit)
                // En fazla 2000 bekleyen kayıt tut
                while (k.length() > 2000) k.remove(0)
                guvenliYaz(kuyrukDosyasi, k.toString())
            }
            gonderBekleyenleri()
        }
    }

    private fun kuyrukOku(): JSONArray = runCatching { JSONArray(kuyrukDosyasi.readText()) }.getOrDefault(JSONArray())

    /** Bekleyen kayıtları 50'şer gönderir. */
    fun gonderBekleyenleri() {
        if (!etkin()) return
        alan.launch {
            kilit.withLock {
                var k = kuyrukOku()
                while (k.length() > 0) {
                    val n = minOf(50, k.length())
                    val p = linkedMapOf("method" to "track.scrobble", "sk" to Ayarlar.lastfmOturum.value)
                    for (i in 0 until n) {
                        val o = k.getJSONObject(i)
                        p["artist[$i]"] = o.getString("artist"); p["track[$i]"] = o.getString("track")
                        p["timestamp[$i]"] = o.getLong("timestamp").toString()
                        o.optString("album").takeIf { it.isNotBlank() }?.let { p["album[$i]"] = it }
                        if (o.has("duration")) p["duration[$i]"] = o.getLong("duration").toString()
                    }
                    val sonuc = runCatching { istek(p) }
                    val h = sonuc.exceptionOrNull()
                    // Ağ hatası ya da Last.fm sorunu: sonra tekrar dene. Yalnızca "geçersiz bilgi" (6) olursa o kayıtları at.
                    if (h != null && !(h is LastfmHatasi && h.kod == 6)) break
                    val kalan = JSONArray(); for (i in n until k.length()) kalan.put(k.get(i))
                    k = kalan
                    guvenliYaz(kuyrukDosyasi, k.toString())
                }
            }
        }
    }

    private fun simdiCaliyor(o: Oge, sureMs: Long) {
        if (!etkin()) return
        val (sanatci, ad, album) = sarkiBilgisi(o) ?: return
        alan.launch {
            val p = linkedMapOf("method" to "track.updateNowPlaying", "sk" to Ayarlar.lastfmOturum.value, "artist" to sanatci, "track" to ad)
            if (album != null) p["album"] = album
            if (sureMs > 0) p["duration"] = (sureMs / 1000).toString()
            runCatching { istek(p) }
        }
    }

    fun baslat() {
        if (!hazir) return
        alan.launch {
            combine(Oynatici.simdi, Oynatici.caliyor, Oynatici.sure) { o, c, s -> Triple(o, c, s) }
                .distinctUntilChanged { a, b -> a.first?.no == b.first?.no && a.second == b.second && (a.third > 0) == (b.third > 0) }
                .collect { (o, c, s) -> if (o != null && c) simdiCaliyor(o, s) }
        }
        // Açılışta ve arada bir bekleyenleri gönder
        alan.launch { while (true) { gonderBekleyenleri(); delay(15 * 60_000) } }
    }
}

package subplay

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Spotify resmi Web API (telefondakiyle aynı): kullanıcının kendi Client ID'siyle PKCE girişi.
 * 100 şarkı sınırı olmadan listeler ve beğenilen şarkılar.
 */
object Spotify {
    const val PORT = 43117
    const val REDIRECT = "http://127.0.0.1:$PORT/callback"
    private const val SCOPES = "playlist-read-private playlist-read-collaborative user-library-read"
    private const val API = "https://api.spotify.com/v1"

    class Yasak(msg: String) : IOException(msg)

    val bagli = MutableStateFlow(Ayarlar.spotifyYenileme.value.isNotBlank())
    @Volatile private var bekleyenSunucu: HttpServer? = null

    fun cikis() {
        Ayarlar.spotifyErisim.value = ""; Ayarlar.spotifyYenileme.value = ""; Ayarlar.spotifyBitis.value = 0L
        bagli.value = false
    }

    /** Tarayıcıda Spotify girişini açar, dönüşü yerel sunucuda yakalar. */
    suspend fun giris() = withContext(Dispatchers.IO) {
        val id = Ayarlar.spotifyClientId.value.trim().ifBlank { throw IOException("Önce Spotify Client ID'sini yaz") }
        val harf = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val rnd = SecureRandom()
        val dogrulayici = (1..64).map { harf[rnd.nextInt(harf.length)] }.joinToString("")
        val durum = (1..16).map { harf[rnd.nextInt(62)] }.joinToString("")
        val meydan = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(dogrulayici.toByteArray()))
        val sonuc = CompletableDeferred<Map<String, String>>()
        // Önceki yarım kalan giriş denemesini kapat (port boşalsın)
        bekleyenSunucu?.let { runCatching { it.stop(0) } }
        val sunucu = try { HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 4) }
        catch (e: java.net.BindException) { throw IOException("Spotify girişi için gereken bağlantı noktası ($PORT) başka bir programda açık. Biraz sonra tekrar dene.") }
        bekleyenSunucu = sunucu
        sunucu.createContext("/callback") { ex ->
            val q = ex.requestURI.rawQuery.orEmpty().split('&').filter { it.contains('=') }
                .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            val b = "<html><meta charset=utf-8><body style='font-family:sans-serif;background:#111;color:#eee;text-align:center;padding-top:80px'><h2>${
                if (q.containsKey("code")) "SubPlay Spotify'a bağlandı ✓" else "Giriş yapılamadı"}</h2><p>Bu sekmeyi kapatabilirsin.</p></body></html>".toByteArray()
            ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
            sonuc.complete(q)
        }
        sunucu.start()
        try {
            val url = "https://accounts.spotify.com/authorize?client_id=${Ag.enc(id)}&response_type=code&redirect_uri=${Ag.enc(REDIRECT)}" +
                "&code_challenge_method=S256&code_challenge=$meydan&scope=${Ag.enc(SCOPES)}&state=$durum"
            subplay.ui.webAc(url)
            val q = withTimeout(5 * 60_000L) { sonuc.await() }
            q["error"]?.let { throw IOException("Spotify girişi iptal edildi ($it)") }
            if (q["state"] != durum) throw IOException("Giriş doğrulanamadı, tekrar dene")
            val kod = q["code"] ?: throw IOException("Spotify giriş kodu gelmedi")
            kaydet(post(mapOf("grant_type" to "authorization_code", "code" to kod, "redirect_uri" to REDIRECT,
                "client_id" to id, "code_verifier" to dogrulayici)))
            bagli.value = true
        } finally { sunucu.stop(0); if (bekleyenSunucu === sunucu) bekleyenSunucu = null }
    }

    private fun kaydet(j: JSONObject) {
        Ayarlar.spotifyErisim.value = j.getString("access_token")
        Ayarlar.spotifyBitis.value = System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000
        j.optString("refresh_token").takeIf { it.isNotBlank() }?.let { Ayarlar.spotifyYenileme.value = it }
        Ayarlar.kaydet()
    }

    private fun post(form: Map<String, String>): JSONObject {
        val govde = form.entries.joinToString("&") { (k, v) -> "$k=" + Ag.enc(v) }
        val c = (URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            c.outputStream.use { it.write(govde.toByteArray()) }
            val kod = c.responseCode
            val t = (if (kod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (kod !in 200..299) throw IOException("Spotify giriş hatası (HTTP $kod) ${runCatching { JSONObject(t).optString("error_description") }.getOrDefault("")}".trim())
            return JSONObject(t)
        } finally { c.disconnect() }
    }

    private fun erisim(zorla: Boolean = false): String {
        val e = Ayarlar.spotifyErisim.value
        if (!zorla && e.isNotBlank() && System.currentTimeMillis() < Ayarlar.spotifyBitis.value - 60_000) return e
        val y = Ayarlar.spotifyYenileme.value.ifBlank { throw IOException("Spotify'a giriş yapılmamış") }
        val j = try { post(mapOf("grant_type" to "refresh_token", "refresh_token" to y, "client_id" to Ayarlar.spotifyClientId.value)) }
        catch (e: IOException) { cikis(); throw IOException("Spotify oturumu sona erdi, Ayarlar'dan tekrar giriş yap") }
        kaydet(j)
        return j.getString("access_token")
    }

    private fun getir(url: String, deneme: Int = 0): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer ${erisim(deneme == 1)}")
        }
        try {
            val kod = c.responseCode
            val t = (if (kod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            return when {
                kod in 200..299 -> JSONObject(t)
                kod == 401 && deneme == 0 -> getir(url, 1)
                kod == 429 && deneme < 3 -> { Thread.sleep((c.getHeaderField("Retry-After")?.toLongOrNull() ?: 2L).coerceAtMost(30) * 1000); getir(url, deneme + 1) }
                kod == 403 -> throw Yasak("Spotify bu listenin şarkılarını vermiyor (liste senin değil). Spotify'da listeyi kendine kopyalayıp onun linkini yapıştır.")
                kod == 404 -> throw IOException("Spotify'da bulunamadı")
                else -> throw IOException("Spotify hatası (HTTP $kod)")
            }
        } finally { c.disconnect() }
    }

    private fun hepsiniOku(ilk: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        var url: String? = ilk
        while (url != null) {
            val j = getir(url)
            val a = j.optJSONArray("items") ?: break
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = o.optJSONObject("item") ?: o.optJSONObject("track") ?: continue
                if (t.optString("type", "track") != "track") continue
                val ad = t.optString("name"); if (ad.isBlank()) continue
                out += ad to t.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty()
            }
            url = if (j.isNull("next")) null else j.optString("next").takeIf { it.startsWith("http") }
        }
        return out.distinct()
    }

    fun liste(id: String): Pair<String, List<Pair<String, String>>> {
        val ad = runCatching { getir("$API/playlists/$id?fields=name").optString("name") }.getOrDefault("")
        return ad to hepsiniOku("$API/playlists/$id/items?limit=50")
    }

    fun begenilenler(): List<Pair<String, String>> = hepsiniOku("$API/me/tracks?limit=50")
}

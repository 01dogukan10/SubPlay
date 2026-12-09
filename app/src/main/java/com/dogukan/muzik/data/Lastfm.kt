package com.dogukan.muzik.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** Arayüz için: (kullanıcı adı, kayıt açık mı). Kullanıcı boşsa giriş yapılmamış. */
    val durum = MutableStateFlow("" to true)

    private val alan = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kilit = Mutex()
    private lateinit var app: Context

    private fun prefs() = app.getSharedPreferences("lastfm", Context.MODE_PRIVATE)
    private val oturum get() = prefs().getString("oturum", "").orEmpty()
    private val kuyrukDosyasi get() = File(app.filesDir, "lastfm_kuyruk.json")

    fun baslat(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        durum.value = prefs().getString("kullanici", "").orEmpty() to prefs().getBoolean("acik", true)
        gonderBekleyenleri()
    }

    fun acikAyarla(acik: Boolean) {
        prefs().edit().putBoolean("acik", acik).apply()
        durum.value = durum.value.first to acik
    }

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun kodla(s: String) = URLEncoder.encode(s, "UTF-8")

    class LastfmHatasi(val kod: Int, mesaj: String) : IOException(mesaj)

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
                if (j.optInt("error") == 9) cikisYap() // oturum geçersiz (Last.fm'den izin kaldırılmış)
                throw LastfmHatasi(j.optInt("error"), j.optString("message"))
            }
            return j
        } finally { c.disconnect() }
    }

    /** Tarayıcıda izin sayfasını açar; onay verilince oturumu kaydeder. */
    fun girisYap(c: Context) {
        if (!hazir) return
        baslat(c)
        alan.launch {
            runCatching {
                girisDurumu.value = "Tarayıcıda Last.fm'e izin ver, sonra buraya dön…"
                val token = istek(mapOf("method" to "auth.getToken"), post = false).getString("token")
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.last.fm/api/auth/?api_key=$API_KEY&token=$token"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(i)
                val bitis = System.currentTimeMillis() + 5 * 60_000
                while (System.currentTimeMillis() < bitis) {
                    delay(3000)
                    val s = runCatching { istek(mapOf("method" to "auth.getSession", "token" to token), post = false) }.getOrNull() ?: continue
                    val o = s.getJSONObject("session")
                    prefs().edit().putString("oturum", o.getString("key")).putString("kullanici", o.optString("name")).apply()
                    durum.value = o.optString("name") to prefs().getBoolean("acik", true)
                    girisDurumu.value = null
                    gonderBekleyenleri()
                    return@launch
                }
                girisDurumu.value = "İzin verilmedi, tekrar dene."
            }.onFailure { girisDurumu.value = "Giriş olmadı: ${it.message}" }
        }
    }

    fun cikisYap() {
        prefs().edit().remove("oturum").remove("kullanici").apply()
        durum.value = "" to durum.value.second
    }

    private fun etkin(): Boolean {
        if (!hazir || !::app.isInitialized || oturum.isBlank() || !durum.value.second) return false
        return !app.getSharedPreferences("ayarlar", Context.MODE_PRIVATE).getBoolean("gizli", false)
    }

    /** Şarkı bitince/değişince. Last.fm kuralı: 30 sn'den uzun ve yarısı ya da 4 dk dinlendiyse kaydedilir. */
    fun dinlendi(sanatci: String?, ad: String?, album: String?, baslangicMs: Long, dinlenenMs: Long, sureMs: Long) {
        if (!etkin()) return
        val sa = sanatci?.trim().orEmpty(); val a = ad?.trim().orEmpty()
        if (sa.isBlank() || a.isBlank()) return
        if (sureMs in 1..30_000) return
        val esik = if (sureMs > 0) minOf(sureMs / 2, 240_000) else 240_000
        if (dinlenenMs < esik) return
        val kayit = JSONObject().put("artist", sa).put("track", a).put("timestamp", baslangicMs / 1000)
        if (!album.isNullOrBlank()) kayit.put("album", album)
        if (sureMs > 0) kayit.put("duration", sureMs / 1000)
        alan.launch {
            kilit.withLock {
                val k = kuyrukOku()
                k.put(kayit)
                while (k.length() > 2000) k.remove(0)
                kuyrukDosyasi.writeText(k.toString())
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
                    val p = linkedMapOf("method" to "track.scrobble", "sk" to oturum)
                    for (i in 0 until n) {
                        val o = k.getJSONObject(i)
                        p["artist[$i]"] = o.getString("artist"); p["track[$i]"] = o.getString("track")
                        p["timestamp[$i]"] = o.getLong("timestamp").toString()
                        o.optString("album").takeIf { it.isNotBlank() }?.let { p["album[$i]"] = it }
                        if (o.has("duration")) p["duration[$i]"] = o.getLong("duration").toString()
                    }
                    val h = runCatching { istek(p) }.exceptionOrNull()
                    // Ağ ya da Last.fm sorunu: sonra tekrar dene. Yalnızca "geçersiz bilgi" (6) olursa o kayıtları at.
                    if (h != null && !(h is LastfmHatasi && h.kod == 6)) break
                    val kalan = JSONArray(); for (i in n until k.length()) kalan.put(k.get(i))
                    k = kalan
                    kuyrukDosyasi.writeText(k.toString())
                }
            }
        }
    }

    /** Şu an çalan (profilde "dinliyor" olarak görünür). */
    fun simdiCaliyor(sanatci: String?, ad: String?, album: String?, sureMs: Long) {
        if (!etkin()) return
        val sa = sanatci?.trim().orEmpty(); val a = ad?.trim().orEmpty()
        if (sa.isBlank() || a.isBlank()) return
        alan.launch {
            val p = linkedMapOf("method" to "track.updateNowPlaying", "sk" to oturum, "artist" to sa, "track" to a)
            if (!album.isNullOrBlank()) p["album"] = album
            if (sureMs > 0) p["duration"] = (sureMs / 1000).toString()
            runCatching { istek(p) }
        }
    }
}

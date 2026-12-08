package com.dogukan.muzik.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Her yerden eşitleme (bilgisayar sürümüyle): veriler kullanıcının GitHub hesabındaki gizli bir notta (Gist) durur.
 * Farklı ağlarda ve mobil veride de çalışır. Şarkı dosyaları aktarılmaz, karşı taraf YouTube'dan çalar.
 */
object GistEsitleme {
    const val CLIENT_ID = "Ov23lixL9AvdiicBzJRQ"
    private const val ACIKLAMA = "SubPlay eşitleme (silme: telefon ve bilgisayar eşitlemesi buradan çalışır)"
    private const val DOSYA = "subplay.json"
    private const val DINLEME = "dinleme.json"

    data class Kod(val cihazKodu: String, val kullaniciKodu: String, val adres: String, val aralik: Int, val bitis: Long)

    private lateinit var ctx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kilit = Mutex()
    private val prefs by lazy { ctx.getSharedPreferences("gist", Context.MODE_PRIVATE) }
    private val tabanDosyasi by lazy { File(ctx.filesDir, "gist_taban.json") }

    private val _bagli = MutableStateFlow(false)
    val bagli = _bagli.asStateFlow()
    private val _hesap = MutableStateFlow("")
    val hesap = _hesap.asStateFlow()
    private val _durum = MutableStateFlow("")
    val durum = _durum.asStateFlow()
    private val _son = MutableStateFlow(0L)
    val sonEsitleme = _son.asStateFlow()
    private var basladi = false

    private val token: String get() = prefs.getString("token", "") ?: ""
    private var gistId: String
        get() = prefs.getString("gist", "") ?: ""
        set(v) { prefs.edit().putString("gist", v).apply() }

    @OptIn(FlowPreview::class)
    fun baslat(c: Context) {
        if (basladi) return
        basladi = true
        ctx = c.applicationContext
        _bagli.value = token.isNotBlank()
        _hesap.value = prefs.getString("hesap", "") ?: ""
        _son.value = prefs.getLong("son", 0L)
        GistIsci.zamanla(ctx)
        val repo = MusicRepository.get(ctx)
        scope.launch {
            combine(repo.tracks, repo.playlists, PodcastRepo.get(ctx).podcastlar) { a, b, p -> Triple(a, b, p) }
                .drop(1).debounce(30_000).collect { if (_bagli.value && !kilit.isLocked) tetikle() }
        }
    }

    // ---------------- GitHub girişi (cihaz kodu) ----------------

    private fun form(url: String, govde: JSONObject): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Accept", "application/json"); setRequestProperty("Content-Type", "application/json")
        }
        try {
            c.outputStream.use { it.write(govde.toString().toByteArray()) }
            val s = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return runCatching { JSONObject(s) }.getOrDefault(JSONObject())
        } finally { c.disconnect() }
    }

    suspend fun kodAl(): Kod = withContext(Dispatchers.IO) {
        val j = form("https://github.com/login/device/code", JSONObject().put("client_id", CLIENT_ID).put("scope", "gist"))
        if (!j.has("device_code")) throw IOException(j.optString("error_description", "GitHub kod vermedi"))
        Kod(j.getString("device_code"), j.getString("user_code"), j.optString("verification_uri", "https://github.com/login/device"),
            j.optInt("interval", 5), System.currentTimeMillis() + j.optLong("expires_in", 900) * 1000)
    }

    /** Kullanıcı GitHub'da onaylayana kadar bekler, sonra bağlanır. */
    suspend fun onayBekle(k: Kod) = withContext(Dispatchers.IO) {
        var aralik = k.aralik
        while (System.currentTimeMillis() < k.bitis) {
            delay(aralik * 1000L)
            val j = runCatching {
                form("https://github.com/login/oauth/access_token", JSONObject().put("client_id", CLIENT_ID)
                    .put("device_code", k.cihazKodu).put("grant_type", "urn:ietf:params:oauth:grant-type:device_code"))
            }.getOrNull() ?: continue
            val t = j.optString("access_token")
            if (t.isNotBlank()) { tokenIleBaglan(t); return@withContext }
            when (j.optString("error")) {
                "authorization_pending", "" -> {}
                "slow_down" -> aralik += 5
                "access_denied" -> throw IOException("GitHub'da onay verilmedi")
                "expired_token" -> throw IOException("Kodun süresi doldu, tekrar dene")
                else -> throw IOException(j.optString("error_description", j.optString("error")))
            }
        }
        throw IOException("Kodun süresi doldu, tekrar dene")
    }

    private fun tokenIleBaglan(t: String) {
        prefs.edit().putString("token", t.trim()).apply()
        val (k, b) = api("GET", "/user")
        if (k != 200) { prefs.edit().remove("token").apply(); throw IOException("GitHub girişi başarısız (HTTP $k)") }
        val h = JSONObject(b).optString("login")
        prefs.edit().putString("hesap", h).apply()
        _hesap.value = h; _bagli.value = true
        tetikle(500)
    }

    fun cikisYap() {
        prefs.edit().clear().apply(); tabanDosyasi.delete()
        _bagli.value = false; _hesap.value = ""; _son.value = 0L
    }

    // ---------------- GitHub API ----------------

    private fun api(yontem: String, yol: String, govde: JSONObject? = null): Pair<Int, String> {
        val c = (URL(if (yol.startsWith("http")) yol else "https://api.github.com$yol").openConnection() as HttpURLConnection).apply {
            // PATCH bazı eski sürümlerde reddedilirse alanı doğrudan ayarla
            runCatching { requestMethod = yontem }.onFailure {
                runCatching { HttpURLConnection::class.java.getDeclaredField("method").apply { isAccessible = true }.set(this, yontem) }
            }
            connectTimeout = 15_000; readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            if (govde != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(govde.toString().toByteArray(Charsets.UTF_8)) }
            }
            val kod = c.responseCode
            if (kod == 401) { cikisYap(); throw IOException("GitHub oturumu kapanmış, yeniden bağlan") }
            val s = (if (kod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return kod to s
        } finally { c.disconnect() }
    }

    private fun notuBul(): String {
        if (gistId.isNotBlank() && api("GET", "/gists/$gistId").first == 200) return gistId
        for (sayfa in 1..20) {
            val (k, b) = api("GET", "/gists?per_page=100&page=$sayfa")
            if (k != 200) throw IOException("GitHub yanıt vermedi (HTTP $k)")
            val a = JSONArray(b)
            if (a.length() == 0) break
            for (i in 0 until a.length()) {
                val g = a.getJSONObject(i)
                if (g.optString("description").startsWith("SubPlay eşitleme") && g.optJSONObject("files")?.has(DOSYA) == true) {
                    gistId = g.getString("id"); return gistId
                }
            }
        }
        val yeni = JSONObject().put("description", ACIKLAMA).put("public", false)
            .put("files", JSONObject().put(DOSYA, JSONObject().put("content", "{}")).put(DINLEME, JSONObject().put("content", "[]")))
        val (k, b) = api("POST", "/gists", yeni)
        if (k !in 200..299) throw IOException("Eşitleme notu oluşturulamadı (HTTP $k)")
        gistId = JSONObject(b).getString("id")
        return gistId
    }

    private fun icerik(g: JSONObject, ad: String): String? {
        val f = g.optJSONObject("files")?.optJSONObject(ad) ?: return null
        return if (f.optBoolean("truncated")) api("GET", f.getString("raw_url")).second else f.optString("content")
    }

    // ---------------- Biçim (bilgisayar sürümüyle aynı) ----------------

    private fun durumJson(d: Durum, pod: PodcastRepo): JSONObject {
        val b = BilgisayarEsitleme
        return JSONObject()
            .put("sarkilar", JSONArray().apply { d.sarkilar.forEach { put(b.sarkiJson(it)) } })
            .put("listeler", JSONArray().apply { d.listeler.forEach { put(b.listeJson(it)) } })
            .put("podcastlar", JSONArray().apply { d.podcastlar.forEach { put(pod.podcastJson(it)) } })
            .put("bolumDurum", JSONObject().apply { d.bolumDurum.forEach { (k, v) -> put(k, JSONObject().put("k", v.first).put("d", v.second)) } })
            .put("v", 1)
    }

    private fun durumOku(j: JSONObject, pod: PodcastRepo): Durum {
        val b = BilgisayarEsitleme
        val bd = j.optJSONObject("bolumDurum") ?: JSONObject()
        val durum = HashMap<String, Pair<Long, Boolean>>()
        bd.keys().forEach { k -> bd.optJSONObject(k)?.let { durum[k] = it.optLong("k") to it.optBoolean("d") } }
        return Durum(b.dizi(j.optJSONArray("sarkilar"), b::sarkiOku), b.dizi(j.optJSONArray("listeler"), b::listeOku),
            b.dizi(j.optJSONArray("podcastlar"), pod::podcastOku), durum)
    }

    private fun dinlemeOku(s: String?): List<Dinleme> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { Dinleme(it.getString(0), it.getLong(1), it.getLong(2)) } }
    }.getOrDefault(emptyList())

    // ---------------- Eşitleme ----------------

    suspend fun esitle(sessiz: Boolean = true) = kilit.withLock {
        if (!_bagli.value) return@withLock
        withContext(Dispatchers.IO) {
            val repo = MusicRepository.get(ctx)
            val pod = PodcastRepo.get(ctx)
            val ist = Istatistik.get(ctx)
            try {
                _durum.value = "GitHub ile eşitleniyor…"
                val id = notuBul()
                val (k, b) = api("GET", "/gists/$id")
                if (k != 200) throw IOException("Eşitleme notu okunamadı (HTTP $k)")
                val g = JSONObject(b)
                val uzakJson = runCatching { JSONObject(icerik(g, DOSYA) ?: "{}") }.getOrDefault(JSONObject())
                val uzak = if (uzakJson.has("sarkilar")) durumOku(uzakJson, pod) else null
                val yerel = Durum(
                    repo.tracks.value.map { it.copy(fileName = "", cover = null) },
                    repo.playlists.value.map { it.copy(cover = null) },
                    pod.podcastlar.value, pod.bolumDurumlari(),
                )
                val taban = runCatching { durumOku(JSONObject(tabanDosyasi.readText()), pod) }.getOrNull()
                var sonuc = if (uzak == null) BirlesimSonucu(yerel, emptyMap()) else Birlestirme.birlestir(taban, yerel, uzak)
                if (taban != null && uzak != null) {
                    val kalan = sonuc.durum.sarkilar.mapTo(HashSet()) { it.id }
                    val yerelSilinen = yerel.sarkilar.count { (sonuc.idEsle[it.id] ?: it.id) !in kalan }
                    val uzakSilinen = uzak.sarkilar.count { it.id !in kalan }
                    fun cok(n: Int, t: Int) = n > 10 && n > t / 4
                    if (cok(yerelSilinen, yerel.sarkilar.size) || cok(uzakSilinen, uzak.sarkilar.size)) {
                        sonuc = Birlestirme.birlestir(null, yerel, uzak)
                        repo.notice("GitHub eşitlemesi: çok sayıda şarkı silinecekti, güvenlik için silme yapılmadı.")
                    }
                }
                val m = sonuc.durum
                val idEsle = sonuc.idEsle

                // Telefonda uygula
                val yeniler = repo.esitlemeUygula(m.sarkilar, m.listeler, idEsle)
                repo.eksikKapaklariIndir(yeniler)
                if (idEsle.isNotEmpty()) {
                    com.dogukan.muzik.player.KayitliKuyruk.kimlikDegistir(ctx, idEsle)
                    com.dogukan.muzik.player.PlaybackService.ornek?.kimlikleriDegistir(idEsle)
                }
                pod.esitlemeUygula(m.podcastlar, m.bolumDurum)
                val uzakDinleme = dinlemeOku(icerik(g, DINLEME))
                ist.birlestir(uzakDinleme, idEsle)

                // Değiştiyse nota yaz
                val yeniMetin = durumJson(m, pod).toString()
                val dinlemeler = ist.hepsi()
                val dosyalar = JSONObject()
                if (uzak == null || uzak != m) dosyalar.put(DOSYA, JSONObject().put("content", yeniMetin))
                if (dinlemeler.size != uzakDinleme.size) dosyalar.put(DINLEME, JSONObject().put("content",
                    JSONArray().apply { dinlemeler.forEach { put(JSONArray().put(it.trackId).put(it.zaman).put(it.ms)) } }.toString()))
                if (dosyalar.length() > 0) {
                    val (pk, _) = api("PATCH", "/gists/$id", JSONObject().put("files", dosyalar))
                    if (pk !in 200..299) throw IOException("Eşitleme notu yazılamadı (HTTP $pk)")
                }
                tabanDosyasi.writeText(yeniMetin)
                val zaman = System.currentTimeMillis()
                prefs.edit().putLong("son", zaman).apply(); _son.value = zaman
                _durum.value = ""
                if (!sessiz) repo.notice(if (yeniler.isEmpty()) "GitHub ile eşitlendi" else "GitHub ile eşitlendi: ${yeniler.size} yeni şarkı geldi")
            } catch (e: Exception) {
                _durum.value = if (sessiz) "" else "Eşitlenemedi: ${e.message}"
                if (!sessiz) throw e
            }
        }
    }

    private var bekleyen: Job? = null
    fun tetikle(gecikme: Long = 0) {
        if (!basladi || !_bagli.value || bekleyen?.isActive == true) return
        bekleyen = scope.launch { delay(gecikme); runCatching { esitle(sessiz = true) } }
    }

    private var dongu: Job? = null
    /** Uygulama açıkken 3 dakikada bir (bilgisayardaki değişiklikler gelsin). */
    fun onPlandaBaslat() {
        if (!basladi) return
        tetikle(1000)
        if (dongu?.isActive == true) return
        dongu = scope.launch { while (true) { delay(3 * 60_000L); tetikle() } }
    }

    fun onPlandaDurdur() { dongu?.cancel(); dongu = null }
}

/** Arka planda saatte bir eşitle (internet varken). */
class GistIsci(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        GistEsitleme.baslat(applicationContext)
        if (GistEsitleme.bagli.value) runCatching { GistEsitleme.esitle(sessiz = true) }
        return Result.success()
    }

    companion object {
        fun zamanla(c: Context) {
            val req = PeriodicWorkRequestBuilder<GistIsci>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("gist_esitleme", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

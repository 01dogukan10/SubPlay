package subplay

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** GitHub'a giriş (cihaz kodu yöntemi: ekranda kod çıkar, GitHub'da onaylanır). */
object GitHubGiris {
    /** GitHub OAuth uygulamasının kimliği (gizli değil). */
    const val CLIENT_ID = "Ov23lixL9AvdiicBzJRQ"
    val hazir: Boolean get() = CLIENT_ID.isNotBlank()

    data class Kod(val cihazKodu: String, val kullaniciKodu: String, val adres: String, val aralik: Int, val bitis: Long)

    private val istemci = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()

    private fun form(url: String, govde: String): JSONObject {
        val r = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(30))
            .header("Accept", "application/json").header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(govde)).build()
        return JSONObject(istemci.send(r, HttpResponse.BodyHandlers.ofString()).body())
    }

    fun kodAl(): Kod {
        val j = form("https://github.com/login/device/code", "client_id=$CLIENT_ID&scope=gist")
        if (!j.has("device_code")) throw IOException(j.optString("error_description", "GitHub kod vermedi"))
        return Kod(j.getString("device_code"), j.getString("user_code"), j.optString("verification_uri", "https://github.com/login/device"),
            j.optInt("interval", 5), System.currentTimeMillis() + j.optLong("expires_in", 900) * 1000)
    }

    /** Kullanıcı onaylayana kadar bekler; anahtarı (token) döndürür. */
    suspend fun bekle(k: Kod): String {
        var aralik = k.aralik
        while (System.currentTimeMillis() < k.bitis) {
            delay(aralik * 1000L)
            val j = runCatching {
                form("https://github.com/login/oauth/access_token",
                    "client_id=$CLIENT_ID&device_code=${k.cihazKodu}&grant_type=urn:ietf:params:oauth:grant-type:device_code")
            }.getOrNull() ?: continue
            j.optString("access_token").takeIf { it.isNotBlank() }?.let { return it }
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
}

/**
 * Her yerden eşitleme: veriler kullanıcının kendi GitHub hesabında gizli bir notta (Gist) durur.
 * Her cihaz son eşitlemedeki hali (taban) saklar; üç yollu birleştirme LAN eşitlemesiyle aynıdır.
 */
object GistEsitleme {
    private const val ACIKLAMA = "SubPlay eşitleme (silme: telefon ve bilgisayar eşitlemesi buradan çalışır)"
    private const val DOSYA = "subplay.json"
    private const val DINLEME = "dinleme.json"

    private val ayarDosyasi = File(Yollar.veri, "gist.json")
    private val tabanDosyasi = File(Yollar.veri, "gist_taban.json")
    private val kilit = Mutex()
    private val istemci = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()

    val bagli = MutableStateFlow(false)
    val hesap = MutableStateFlow("")
    val durum = MutableStateFlow("")
    val sonEsitleme = MutableStateFlow(0L)

    private var token = ""
    private var gistId = ""

    init {
        runCatching {
            val j = JSONObject(ayarDosyasi.readText())
            token = j.optString("token"); gistId = j.optString("gist"); hesap.value = j.optString("hesap")
            sonEsitleme.value = j.optLong("son")
        }
        bagli.value = token.isNotBlank()
    }

    private fun kaydet() = runCatching {
        guvenliYaz(ayarDosyasi, JSONObject().put("token", token).put("gist", gistId).put("hesap", hesap.value).put("son", sonEsitleme.value).toString())
    }

    private fun api(yontem: String, yol: String, govde: JSONObject? = null): Pair<Int, String> {
        val b = HttpRequest.newBuilder(URI(if (yol.startsWith("http")) yol else "https://api.github.com$yol")).timeout(Duration.ofSeconds(60))
            .header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        val r = if (govde != null) b.method(yontem, HttpRequest.BodyPublishers.ofString(govde.toString())).header("Content-Type", "application/json").build()
        else b.method(yontem, HttpRequest.BodyPublishers.noBody()).build()
        val c = istemci.send(r, HttpResponse.BodyHandlers.ofString())
        if (c.statusCode() == 401) { cikisYap(); throw IOException("GitHub oturumu kapanmış, yeniden bağlan") }
        return c.statusCode() to c.body()
    }

    fun tokenIleBaglan(t: String) {
        token = t.trim()
        val (k, b) = api("GET", "/user")
        if (k != 200) { token = ""; throw IOException("Anahtar geçersiz (HTTP $k)") }
        hesap.value = JSONObject(b).optString("login")
        bagli.value = true
        kaydet()
        tetikle(0)
    }

    fun cikisYap() {
        token = ""; gistId = ""; hesap.value = ""; bagli.value = false
        ayarDosyasi.delete(); tabanDosyasi.delete()
    }

    /** Eşitleme notunu bulur ya da oluşturur. */
    private fun notuBul(): String {
        if (gistId.isNotBlank()) {
            val (k, _) = api("GET", "/gists/$gistId")
            if (k == 200) return gistId
        }
        var sayfa = 1
        while (sayfa < 20) {
            val (k, b) = api("GET", "/gists?per_page=100&page=$sayfa")
            if (k != 200) throw IOException("GitHub yanıt vermedi (HTTP $k)")
            val a = JSONArray(b)
            if (a.length() == 0) break
            for (i in 0 until a.length()) {
                val g = a.getJSONObject(i)
                if (g.optString("description").startsWith("SubPlay eşitleme") && g.optJSONObject("files")?.has(DOSYA) == true) {
                    gistId = g.getString("id"); kaydet(); return gistId
                }
            }
            sayfa++
        }
        val yeni = JSONObject().put("description", ACIKLAMA).put("public", false)
            .put("files", JSONObject().put(DOSYA, JSONObject().put("content", "{}")).put(DINLEME, JSONObject().put("content", "[]")))
        val (k, b) = api("POST", "/gists", yeni)
        if (k !in 200..299) throw IOException("Eşitleme notu oluşturulamadı (HTTP $k)")
        gistId = JSONObject(b).getString("id"); kaydet()
        return gistId
    }

    private fun dosyaIcerigi(g: JSONObject, ad: String): String? {
        val f = g.optJSONObject("files")?.optJSONObject(ad) ?: return null
        if (f.optBoolean("truncated")) return api("GET", f.getString("raw_url")).second
        return f.optString("content")
    }

    private fun dinlemeJson(l: List<Dinleme>) = JSONArray().apply { l.forEach { put(JSONArray().put(it.trackId).put(it.zaman).put(it.ms)) } }
    private fun dinlemeOku(s: String?): List<Dinleme> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { Dinleme(it.getString(0), it.getLong(1), it.getLong(2)) } }
    }.getOrDefault(emptyList())

    private fun yerelDurum() = Durum(
        Kutuphane.tracks.value.map { it.copy(fileName = "", cover = null) },
        Kutuphane.playlists.value.map { it.copy(cover = null) },
        PodcastRepo.podcastlar.value,
        PodcastRepo.bolumler.value.filter { it.konumMs > 0 || it.dinlendi }.associate { it.id to (it.konumMs to it.dinlendi) },
    )

    suspend fun esitle(sessiz: Boolean = true) = kilit.withLock {
        if (!bagli.value) return@withLock
        try {
            durum.value = "GitHub ile eşitleniyor…"
            val id = notuBul()
            val (k, b) = api("GET", "/gists/$id")
            if (k != 200) throw IOException("Eşitleme notu okunamadı (HTTP $k)")
            val g = JSONObject(b)
            val uzakMetin = dosyaIcerigi(g, DOSYA) ?: "{}"
            val uzakJson = runCatching { JSONObject(uzakMetin) }.getOrDefault(JSONObject())
            val uzak = if (uzakJson.has("sarkilar")) Esitleme.durumOku(uzakJson) else null
            val yerel = yerelDurum()
            val taban = runCatching { Esitleme.durumOku(JSONObject(tabanDosyasi.readText())) }.getOrNull()

            // Not boşsa (ilk cihaz) yerel durumu yaz
            var sonuc = if (uzak == null) BirlesimSonucu(yerel, emptyMap()) else Birlestirme.birlestir(taban, yerel, uzak)
            if (taban != null && uzak != null) {
                val kalan = sonuc.durum.sarkilar.mapTo(HashSet()) { it.id }
                val yerelSilinen = yerel.sarkilar.count { (sonuc.idEsle[it.id] ?: it.id) !in kalan }
                val uzakSilinen = uzak.sarkilar.count { it.id !in kalan }
                fun cok(n: Int, t: Int) = n > 10 && n > t / 4
                if (cok(yerelSilinen, yerel.sarkilar.size) || cok(uzakSilinen, uzak.sarkilar.size)) {
                    sonuc = Birlestirme.birlestir(null, yerel, uzak)
                    Bildirim.goster("GitHub eşitlemesi: çok sayıda şarkı silinecekti, güvenlik için silme yapılmadı.")
                }
            }
            val m = sonuc.durum

            // Yerelde uygula
            val once = Kutuphane.tracks.value.size
            Kutuphane.esitlemeUygula(m.sarkilar, m.listeler, sonuc.idEsle)
            PodcastRepo.disaridanAyarla(m.podcastlar, m.bolumDurum)
            val uzakDinleme = dinlemeOku(dosyaIcerigi(g, DINLEME))
            Istatistik.birlestir(uzakDinleme, sonuc.idEsle)
            Oynatici.kimlikleriDegistir(sonuc.idEsle)

            // Değiştiyse nota yaz
            val yeniMetin = Esitleme.durumJson(m).put("v", 1).toString()
            val dinlemeler = Istatistik.hepsi()
            val dosyalar = JSONObject()
            if (uzak == null || Esitleme.durumJson(m).put("v", 1).similar(uzakJson).not()) dosyalar.put(DOSYA, JSONObject().put("content", yeniMetin))
            if (dinlemeler.size != uzakDinleme.size) dosyalar.put(DINLEME, JSONObject().put("content", dinlemeJson(dinlemeler).toString()))
            if (dosyalar.length() > 0) {
                val (pk, _) = api("PATCH", "/gists/$id", JSONObject().put("files", dosyalar))
                if (pk !in 200..299) throw IOException("Eşitleme notu yazılamadı (HTTP $pk)")
            }
            guvenliYaz(tabanDosyasi, yeniMetin)
            sonEsitleme.value = System.currentTimeMillis(); kaydet()
            durum.value = ""
            val gelen = Kutuphane.tracks.value.size - once
            if (gelen > 0) Bildirim.goster("GitHub eşitlemesi: $gelen yeni şarkı geldi")
            else if (!sessiz) Bildirim.goster("GitHub ile eşitlendi")
        } catch (e: Exception) {
            durum.value = if (sessiz) "" else "Eşitlenemedi: ${e.message}"
            if (!sessiz) Bildirim.goster("GitHub eşitlemesi: ${e.message}")
        }
    }

    private var bekleyen: Job? = null
    fun tetikle(gecikme: Long = 0) {
        if (!bagli.value || bekleyen?.isActive == true) return
        bekleyen = arkaPlan.launch { delay(gecikme); esitle() }
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun baslat() {
        // Açılışta, değişiklikten 30 sn sonra ve 5 dakikada bir
        arkaPlan.launch { delay(8000); tetikle() }
        arkaPlan.launch {
            combine(Kutuphane.surum, PodcastRepo.surum) { a, b -> a + b }.drop(1).debounce(30_000).collect { if (!kilit.isLocked) tetikle() }
        }
        arkaPlan.launch { while (true) { delay(5 * 60_000L); tetikle() } }
    }
}

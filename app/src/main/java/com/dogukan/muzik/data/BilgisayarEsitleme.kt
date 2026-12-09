package com.dogukan.muzik.data

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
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
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Aynı Wi-Fi'de bulunan bilgisayar. */
data class Bilgisayar(val id: String, val ad: String, val adres: String, val port: Int)

/**
 * Masaüstü SubPlay ile aynı Wi-Fi'de otomatik eşitleme.
 * Telefon bilgisayarı UDP yayınıyla bulur, bir kez kodla eşleşir, sonra uygulama açılınca,
 * kütüphane değişince ve arada bir (Wi-Fi'deyken) kendiliğinden eşitler.
 */
object BilgisayarEsitleme {
    private const val BUL_PORT = 47391
    private const val HABER_PORT = 47392

    private lateinit var ctx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kilit = Mutex()
    private val prefs by lazy { ctx.getSharedPreferences("esitleme", Context.MODE_PRIVATE) }

    private val _eslesme = MutableStateFlow<Bilgisayar?>(null)
    val eslesme = _eslesme.asStateFlow()
    private val _durum = MutableStateFlow("")
    val durum = _durum.asStateFlow()
    private val _son = MutableStateFlow(0L)
    val sonEsitleme = _son.asStateFlow()

    /** Bilgisayardaki (telefonda inmemiş) şarkıları da telefona indir. */
    var dosyalariIndir: Boolean
        get() = prefs.getBoolean("dosyalari_indir", false)
        set(v) { prefs.edit().putBoolean("dosyalari_indir", v).apply() }

    private val cihazId: String get() = prefs.getString("cihaz_id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("cihaz_id", it).apply() }
    private val anahtar: String? get() = prefs.getString("anahtar", null)

    private var basladi = false

    @OptIn(FlowPreview::class)
    fun baslat(c: Context) {
        if (basladi) return
        basladi = true
        ctx = c.applicationContext
        _son.value = prefs.getLong("son", 0L)
        _eslesme.value = prefs.getString("pc", null)?.let { s ->
            runCatching { JSONObject(s).let { Bilgisayar(it.getString("id"), it.optString("ad"), it.getString("adres"), it.getInt("port")) } }.getOrNull()
        }
        EsitlemeIsci.zamanla(ctx)
        // Kütüphane değişince (eşitlemenin kendisi hariç) biraz bekleyip eşitle
        val repo = MusicRepository.get(ctx)
        scope.launch {
            combine(repo.tracks, repo.playlists, PodcastRepo.get(ctx).podcastlar) { a, b, p -> Triple(a, b, p) }
                .drop(1).debounce(20_000).collect { if (!uyguluyor && _eslesme.value != null && imza() != sonImza) tetikle() }
        }
    }

    @Volatile private var uyguluyor = false
    @Volatile private var sonImza = 0

    /** Eşitlenen verinin özeti: eşitlemeden sonra değişmediyse tekrar eşitlemeye gerek yok. */
    private fun imza(): Int {
        val r = MusicRepository.get(ctx)
        return r.tracks.value.map { listOf(it.id, it.title, it.artist, it.album, it.indirildi, it.cover != null) }.hashCode() * 31 +
            r.playlists.value.map { listOf(it.id, it.name, it.trackIds, it.kaynak, it.karisim) }.hashCode() * 17 +
            PodcastRepo.get(ctx).podcastlar.value.map { it.feed }.hashCode()
    }
    private var bekleyen: Job? = null

    /** Eşleşme varsa eşitle (birden çok istek tek eşitlemeye düşer). */
    fun tetikle(gecikme: Long = 0) {
        if (!basladi || _eslesme.value == null) return
        if (bekleyen?.isActive == true) return
        bekleyen = scope.launch { delay(gecikme); runCatching { esitle(sessiz = true) } }
    }

    // ---------------- Bulma ----------------

    private fun yayinAdresleri(): List<InetAddress> = buildList {
        runCatching { add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses.mapNotNull { a -> a.broadcast } }.forEach { add(it) }
        }
    }.distinct()

    /** Aynı Wi-Fi'deki bilgisayarları bulur (yaklaşık 2 sn). */
    suspend fun bul(sureMs: Long = 2000): List<Bilgisayar> = withContext(Dispatchers.IO) {
        val wifi = ctx.getSystemService(WifiManager::class.java)
        val ml = runCatching { wifi?.createMulticastLock("subplay-bul")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val bulunan = LinkedHashMap<String, Bilgisayar>()
        try {
            DatagramSocket().use { s ->
                s.broadcast = true
                s.soTimeout = 400
                val m = "SUBPLAY_BUL".toByteArray()
                val adresler = yayinAdresleri()
                val son = System.currentTimeMillis() + sureMs
                var gonderim = 0L
                while (System.currentTimeMillis() < son) {
                    if (System.currentTimeMillis() - gonderim > 700) {
                        gonderim = System.currentTimeMillis()
                        adresler.forEach { a -> runCatching { s.send(DatagramPacket(m, m.size, a, BUL_PORT)) } }
                    }
                    val buf = ByteArray(1024)
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
                    runCatching {
                        val j = JSONObject(String(p.data, 0, p.length, Charsets.UTF_8))
                        if (j.optInt("subplay") == 1) {
                            val b = Bilgisayar(j.getString("id"), j.optString("ad", "Bilgisayar"), p.address.hostAddress ?: return@runCatching, j.getInt("port"))
                            bulunan[b.id] = b
                        }
                    }
                }
            }
        } finally { runCatching { ml?.release() } }
        // Yayın bazı modemlerde/telefonlarda iletilmiyor: bulunamadıysa ağdaki adresleri tek tek yokla
        if (bulunan.isEmpty()) agiTara().forEach { bulunan[it.id] = it }
        bulunan.values.toList()
    }

    /** Bu adreste SubPlay var mı (/merhaba)? */
    private fun yokla(adres: String, port: Int, zamanAsimi: Int): Bilgisayar? = runCatching {
        java.net.Socket().use { it.connect(InetSocketAddress(adres, port), zamanAsimi) }
        val c = (URL("http://$adres:$port/merhaba").openConnection() as HttpURLConnection).apply { connectTimeout = 1500; readTimeout = 2000 }
        try {
            if (c.responseCode != 200) return@runCatching null
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            Bilgisayar(j.getString("id"), j.optString("ad", "Bilgisayar"), adres, port)
        } finally { c.disconnect() }
    }.getOrNull()

    /** Telefonun bulunduğu ağdaki (ör. 192.168.1.1–254) adresleri hızlıca yoklar. */
    private fun agiTara(): List<Bilgisayar> {
        val benim = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.interfaceAddresses }.mapNotNull { it.address as? java.net.Inet4Address }
                .filter { it.isSiteLocalAddress }.map { it.hostAddress!! }
        }.getOrDefault(emptyList())
        val hedefler = benim.flatMap { ip -> val k = ip.substringBeforeLast('.'); (1..254).map { "$k.$it" }.filter { it != ip } }.distinct()
        if (hedefler.isEmpty()) return emptyList()
        val havuz = java.util.concurrent.Executors.newFixedThreadPool(48)
        try {
            val isler = hedefler.map { a -> havuz.submit<Bilgisayar?> { yokla(a, 47390, 350) } }
            return isler.mapNotNull { runCatching { it.get(6, TimeUnit.SECONDS) }.getOrNull() }.distinctBy { it.id }
        } finally { havuz.shutdownNow() }
    }

    /** Elle yazılan adresteki bilgisayar (ör. 192.168.1.35 ya da 192.168.1.35:47390). */
    suspend fun adrestenBul(girdi: String): Bilgisayar = withContext(Dispatchers.IO) {
        val g = girdi.trim().removePrefix("http://").substringBefore('/')
        val adres = g.substringBefore(':')
        val portlar = g.substringAfter(':', "").toIntOrNull()?.let { listOf(it) } ?: (47390..47395).toList()
        portlar.firstNotNullOfOrNull { yokla(adres, it, 2500) }
            ?: throw IOException("$adres adresinde SubPlay bulunamadı. Bilgisayarda SubPlay açık mı, adres doğru mu?")
    }

    // ---------------- HTTP ----------------

    private fun baglan(b: Bilgisayar, yol: String, yontem: String = "GET", okumaSn: Int = 60): HttpURLConnection =
        (URL("http://${b.adres}:${b.port}$yol").openConnection() as HttpURLConnection).apply {
            requestMethod = yontem
            connectTimeout = 4000; readTimeout = okumaSn * 1000
            anahtar?.let { setRequestProperty("X-Anahtar", it) }
            // Bağlantı yeniden kullanılmasın: kapanmış bağlantıda istek iki kez gidebiliyor
            setRequestProperty("Connection", "close")
        }

    private fun jsonGonder(b: Bilgisayar, yol: String, govde: JSONObject, okumaSn: Int = 120): JSONObject {
        val c = baglan(b, yol, "POST", okumaSn)
        try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val bayt = govde.toString().toByteArray(Charsets.UTF_8)
            c.setFixedLengthStreamingMode(bayt.size)
            c.outputStream.use { it.write(bayt) }
            val kod = c.responseCode
            val metin = (if (kod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val j = runCatching { JSONObject(metin) }.getOrDefault(JSONObject())
            if (kod == 401) throw YetkiYok()
            if (kod !in 200..299) throw IOException(j.optString("hata").ifBlank { "Bilgisayar yanıt vermedi (HTTP $kod)" })
            return j
        } finally { c.disconnect() }
    }

    class YetkiYok : IOException("Bilgisayar bu telefonu tanımıyor; yeniden eşleştir")

    private fun ulasilabilir(b: Bilgisayar): Boolean = runCatching {
        val c = baglan(b, "/merhaba", okumaSn = 4)
        try { c.responseCode == 200 && JSONObject(c.inputStream.bufferedReader().readText()).optString("id") == b.id } finally { c.disconnect() }
    }.getOrDefault(false)

    suspend fun eslestir(b: Bilgisayar, kod: String) = withContext(Dispatchers.IO) {
        val j = jsonGonder(b, "/eslestir", JSONObject().put("kod", kod.filter { it.isDigit() }).put("cihazId", cihazId)
            .put("cihaz", "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim()), 15)
        val a = j.optString("anahtar").ifBlank { throw IOException("Eşleşme başarısız") }
        prefs.edit().putString("anahtar", a).apply()
        kaydet(b.copy(ad = j.optString("ad", b.ad)))
        prefs.edit().putLong("son", 0L).apply()
        esitle(sessiz = false)
        // Bilgisayardaki değişiklikleri hemen almaya başla (uygulamayı yeniden açmaya gerek kalmasın)
        withContext(Dispatchers.Main) { dinlemeyiBaslat() }
    }

    private fun kaydet(b: Bilgisayar) {
        prefs.edit().putString("pc", JSONObject().put("id", b.id).put("ad", b.ad).put("adres", b.adres).put("port", b.port).toString()).apply()
        _eslesme.value = b
    }

    fun eslesmeyiKaldir() {
        dinlemeyiDurdur()
        prefs.edit().remove("pc").remove("anahtar").remove("son").apply()
        _eslesme.value = null; _son.value = 0L
    }

    // ---------------- Eşitleme ----------------

    internal fun sarkiJson(t: Track) = JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist)
        .put("fileName", t.fileName).put("sourceUrl", t.sourceUrl).put("addedAt", t.addedAt)
        .put("cover", t.cover ?: "").put("videoId", t.videoId ?: "").put("album", t.album ?: "")
        .apply { t.kazancDb?.let { put("kazanc", it.toDouble()) } }

    internal fun sarkiOku(o: JSONObject) = Track(o.getString("id"), o.optString("title"), o.optString("artist"), "", o.optString("sourceUrl"),
        o.optLong("addedAt"), null, o.optString("videoId").ifBlank { null }, o.optString("album").ifBlank { null },
        if (o.has("kazanc")) o.optDouble("kazanc").toFloat() else null)

    internal fun listeJson(p: Playlist) = JSONObject().put("id", p.id).put("name", p.name).put("trackIds", JSONArray(p.trackIds))
        .put("cover", "").put("kaynak", p.kaynak ?: "").apply { p.karisim?.let { put("karisim", JSONArray(it)) } }

    internal fun listeOku(o: JSONObject): Playlist {
        val ids = o.optJSONArray("trackIds") ?: JSONArray()
        return Playlist(o.getString("id"), o.optString("name"), (0 until ids.length()).map { ids.getString(it) }, null,
            o.optString("kaynak").ifBlank { null }, o.optJSONArray("karisim")?.let { k -> (0 until k.length()).map { k.getString(it) } })
    }

    internal fun <T> dizi(a: JSONArray?, f: (JSONObject) -> T): List<T> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { runCatching { f(it) }.getOrNull() } }

    private fun metinler(a: JSONArray?): Set<String> = if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet()

    /** Bilgisayarı bulur (önce bilinen adres, olmazsa Wi-Fi'de arar). */
    private suspend fun hedef(): Bilgisayar? {
        val b = _eslesme.value ?: return null
        if (withContext(Dispatchers.IO) { ulasilabilir(b) }) return b
        val bulunan = bul(2500).firstOrNull { it.id == b.id } ?: return null
        val y = b.copy(adres = bulunan.adres, port = bulunan.port, ad = bulunan.ad)
        kaydet(y)
        return y
    }

    suspend fun esitle(sessiz: Boolean) = kilit.withLock {
        withContext(Dispatchers.IO) {
            val repo = MusicRepository.get(ctx)
            val pod = PodcastRepo.get(ctx)
            val ist = Istatistik.get(ctx)
            try {
                _durum.value = "Bilgisayar aranıyor…"
                val b = hedef() ?: run {
                    _durum.value = if (sessiz) "" else "Bilgisayar bulunamadı. Aynı Wi-Fi'de ve SubPlay açık mı?"
                    if (!sessiz) throw IOException(_durum.value)
                    return@withContext
                }
                _durum.value = "${b.ad} ile eşitleniyor…"
                val sarkilar = repo.tracks.value
                val govde = JSONObject()
                    .put("cihazId", cihazId)
                    .put("sarkilar", JSONArray().apply { sarkilar.forEach { put(sarkiJson(it)) } })
                    .put("listeler", JSONArray().apply { repo.playlists.value.forEach { put(listeJson(it)) } })
                    .put("podcastlar", JSONArray().apply { pod.podcastlar.value.forEach { put(pod.podcastJson(it)) } })
                    .put("bolumDurum", JSONObject().apply { pod.bolumDurumlari().forEach { (k, v) -> put(k, JSONObject().put("k", v.first).put("d", v.second)) } })
                    .put("dinlemeler", JSONArray().apply { ist.hepsi().forEach { put(JSONObject().put("id", it.trackId).put("t", it.zaman).put("ms", it.ms)) } })
                    .put("dosyalar", JSONArray(sarkilar.filter { it.indirildi && repo.fileOf(it).exists() }.map { it.id }))
                    .put("kapaklar", JSONArray(sarkilar.filter { repo.coverOf(it) != null }.map { it.id }))
                val c = jsonGonder(b, "/esitle", govde)

                val idEsle = HashMap<String, String>()
                c.optJSONObject("idEsle")?.let { o -> o.keys().forEach { k -> idEsle[k] = o.getString(k) } }
                val gelenSarkilar = dizi(c.optJSONArray("sarkilar"), ::sarkiOku)
                val gelenListeler = dizi(c.optJSONArray("listeler"), ::listeOku)
                uyguluyor = true
                val yeniler: List<Track>
                try {
                    yeniler = repo.esitlemeUygula(gelenSarkilar, gelenListeler, idEsle)
                    if (idEsle.isNotEmpty()) {
                        com.dogukan.muzik.player.KayitliKuyruk.kimlikDegistir(ctx, idEsle)
                        com.dogukan.muzik.player.PlaybackService.ornek?.kimlikleriDegistir(idEsle)
                    }
                    val dl = dizi(c.optJSONArray("dinlemeler")) { o -> Dinleme(o.getString("id"), o.getLong("t"), o.getLong("ms")) }
                    ist.birlestir(dl, idEsle)
                    val pods = dizi(c.optJSONArray("podcastlar"), pod::podcastOku)
                    val bd = c.optJSONObject("bolumDurum") ?: JSONObject()
                    val durumlar = HashMap<String, Pair<Long, Boolean>>()
                    bd.keys().forEach { k -> bd.optJSONObject(k)?.let { durumlar[k] = it.optLong("k") to it.optBoolean("d") } }
                    pod.esitlemeUygula(pods, durumlar)
                } finally { uyguluyor = false }

                // Kapaklar ve dosyalar
                val pcKapak = metinler(c.optJSONArray("kapaklar"))
                val pcDosya = metinler(c.optJSONArray("dosyalar"))
                val simdi = repo.tracks.value
                simdi.filter { repo.coverOf(it) == null && it.id in pcKapak }.forEach { t ->
                    runCatching {
                        val k = baglan(b, "/kapak?id=" + URLEncoder.encode(t.id, "UTF-8"), okumaSn = 20)
                        try { if (k.responseCode == 200) repo.esitlemeKapak(t.id, k.inputStream.readBytes()) } finally { k.disconnect() }
                    }
                }
                val istenenDosya = metinler(c.optJSONArray("istenenDosyalar"))
                val istenenKapak = metinler(c.optJSONArray("istenenKapaklar"))
                var gonderilen = 0
                for (id in istenenKapak) {
                    val t = repo.tracks.value.find { it.id == id } ?: continue
                    val f = repo.coverOf(t) ?: continue
                    runCatching { yukle(b, "/kapak?id=" + URLEncoder.encode(id, "UTF-8"), f) }
                }
                for ((i, id) in istenenDosya.withIndex()) {
                    val t = repo.tracks.value.find { it.id == id } ?: continue
                    val f = repo.fileOf(t).takeIf { t.indirildi && it.exists() } ?: continue
                    _durum.value = "Bilgisayara aktarılıyor ${i + 1}/${istenenDosya.size}: ${t.title}"
                    if (runCatching { yukle(b, "/dosya?id=" + URLEncoder.encode(id, "UTF-8") + "&ad=" + URLEncoder.encode(f.name, "UTF-8"), f) }.isSuccess) gonderilen++
                }
                var alinan = 0
                if (dosyalariIndir) {
                    val inecek = repo.tracks.value.filter { !it.indirildi && it.id in pcDosya }
                    for ((i, t) in inecek.withIndex()) {
                        _durum.value = "Telefona indiriliyor ${i + 1}/${inecek.size}: ${t.title}"
                        runCatching {
                            val k = baglan(b, "/dosya?id=" + URLEncoder.encode(t.id, "UTF-8"), okumaSn = 120)
                            try {
                                if (k.responseCode == 200) {
                                    val ad = k.getHeaderField("X-Ad")?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: "sarki.m4a"
                                    if (k.inputStream.use { repo.esitlemeDosya(t.id, ad, it) }) alinan++
                                }
                            } finally { k.disconnect() }
                        }
                    }
                }
                sonImza = imza()
                val zaman = System.currentTimeMillis()
                prefs.edit().putLong("son", zaman).apply()
                _son.value = zaman
                _durum.value = ""
                if (!sessiz || yeniler.isNotEmpty()) {
                    val parcalar = buildList {
                        if (yeniler.isNotEmpty()) add("${yeniler.size} yeni şarkı geldi")
                        if (gonderilen > 0) add("$gonderilen şarkı bilgisayara aktarıldı")
                        if (alinan > 0) add("$alinan şarkı telefona indi")
                    }
                    val mesaj = "${b.ad} ile eşitlendi" + if (parcalar.isEmpty()) "" else ": " + parcalar.joinToString(", ")
                    // Elle eşitlemede ekranda, kendiliğinden eşitlemede sessiz bir bildirim olarak
                    if (sessiz) bildir(mesaj) else repo.notice(mesaj)
                }
            } catch (e: YetkiYok) {
                _durum.value = e.message ?: ""
                if (!sessiz) throw e
            } catch (e: Exception) {
                _durum.value = if (sessiz) "" else (e.message ?: "Eşitlenemedi")
                if (!sessiz) throw e
            }
        }
    }

    private fun bildir(mesaj: String) = runCatching {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
            android.app.NotificationChannel("esitleme", "Bilgisayarla eşitleme", android.app.NotificationManager.IMPORTANCE_LOW))
        val pi = android.app.PendingIntent.getActivity(ctx, 7, android.content.Intent(ctx, com.dogukan.muzik.MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(7101, androidx.core.app.NotificationCompat.Builder(ctx, "esitleme")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("SubPlay").setContentText(mesaj)
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(mesaj))
            .setContentIntent(pi).setAutoCancel(true).setSilent(true).build())
    }

    private fun yukle(b: Bilgisayar, yol: String, f: java.io.File) {
        val c = baglan(b, yol, "PUT", 300)
        try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setFixedLengthStreamingMode(f.length())
            c.outputStream.use { o -> f.inputStream().use { it.copyTo(o, 64 * 1024) } }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
        } finally { c.disconnect() }
    }

    // ---------------- Bilgisayardan "değişti" haberi ----------------

    private var dinleyici: Thread? = null
    private var dinleSoket: DatagramSocket? = null
    private var multicast: WifiManager.MulticastLock? = null

    /** Uygulama açıkken bilgisayardaki değişiklikleri hemen al. */
    fun dinlemeyiBaslat() {
        if (!basladi || _eslesme.value == null || dinleyici != null) return
        multicast = runCatching { ctx.getSystemService(WifiManager::class.java)?.createMulticastLock("subplay-haber")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        dinleyici = Thread({
            runCatching {
                val s = DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(HABER_PORT)) }
                dinleSoket = s
                val buf = ByteArray(256)
                while (!s.isClosed) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val m = String(p.data, 0, p.length, Charsets.UTF_8)
                    if (m.startsWith("SUBPLAY_DEGISTI") && m.substringAfter(' ').trim() == _eslesme.value?.id) tetikle(1500)
                }
            }
        }, "subplay-esitleme-haber").apply { isDaemon = true; start() }
        tetikle(500)
    }

    fun dinlemeyiDurdur() {
        runCatching { dinleSoket?.close() }; dinleSoket = null; dinleyici = null
        runCatching { multicast?.release() }; multicast = null
    }
}

/** Arada bir (Wi-Fi'deyken) arka planda eşitle. */
class EsitlemeIsci(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        BilgisayarEsitleme.baslat(applicationContext)
        if (BilgisayarEsitleme.eslesme.value == null) return Result.success()
        runCatching { BilgisayarEsitleme.esitle(sessiz = true) }
        return Result.success()
    }

    companion object {
        fun zamanla(c: Context) {
            val req = PeriodicWorkRequestBuilder<EsitlemeIsci>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("bilgisayar_esitleme", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

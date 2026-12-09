package subplay

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors

data class Eslesme(val cihazId: String, val ad: String, val anahtar: String, val sonEsitleme: Long)

/**
 * Aynı Wi-Fi'deki telefonla eşitleme. Bilgisayar küçük bir sunucu açar; telefon onu bulur
 * (UDP yayını), ilk seferde ekranda gösterilen kodla eşleşir, sonra kendiliğinden eşitler.
 */
object Esitleme {
    const val BUL_PORT = 47391
    const val HABER_PORT = 47392
    private const val ILK_PORT = 47390

    private val dosya = File(Yollar.veri, "esitleme.json")
    private val rnd = SecureRandom()
    private var sunucu: HttpServer? = null
    private var udp: DatagramSocket? = null
    @Volatile var port = 0; private set

    private val _eslesmeler = MutableStateFlow(oku())
    val eslesmeler = _eslesmeler.asStateFlow()
    val kod = MutableStateFlow<String?>(null)
    private var kodBitis = 0L
    private data class SonEslesme(val kod: String, val cihazId: String, val cevap: String, val zaman: Long)
    @Volatile private var sonEslesme: SonEslesme? = null
    val durum = MutableStateFlow("")
    val sonEsitleme = MutableStateFlow(0L)
    private val esitlemeKilidi = Any()

    private fun oku(): List<Eslesme> = runCatching {
        val a = JSONObject(dosya.readText()).getJSONArray("eslesmeler")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Eslesme(it.getString("id"), it.optString("ad"), it.getString("anahtar"), it.optLong("son")) } }
    }.getOrDefault(emptyList())

    private fun kaydet() {
        val a = JSONArray()
        _eslesmeler.value.forEach { a.put(JSONObject().put("id", it.cihazId).put("ad", it.ad).put("anahtar", it.anahtar).put("son", it.sonEsitleme)) }
        runCatching { guvenliYaz(dosya, JSONObject().put("eslesmeler", a).toString()) }
    }

    fun kodUret(): String {
        val k = "%06d".format(rnd.nextInt(1_000_000))
        kod.value = k; kodBitis = System.currentTimeMillis() + 10 * 60_000L
        return k
    }

    fun eslesmeyiKaldir(id: String) {
        _eslesmeler.value = _eslesmeler.value.filterNot { it.cihazId == id }
        kaydet(); tabanDosya(id).delete()
    }

    fun cihazAdi(): String = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.ifBlank { null }
        ?: System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "Bilgisayar"

    fun yerelAdresler(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }.filterIsInstance<java.net.Inet4Address>().map { it.hostAddress }
    }.getOrDefault(emptyList())

    fun baslat() {
        // Otomatik testler için sabit eşleşme kodu
        System.getenv("SUBPLAY_TEST_KOD")?.let { kod.value = it; kodBitis = Long.MAX_VALUE }
        if (!Ayarlar.esitlemeAcik.value) return
        if (sunucu != null) return
        for (p in ILK_PORT until ILK_PORT + 10) {
            try {
                val s = HttpServer.create(InetSocketAddress(p), 16)
                s.executor = Executors.newFixedThreadPool(4) { r -> Thread(r, "esitleme").apply { isDaemon = true } }
                s.createContext("/") { ex -> runCatching { isle(ex) }.onFailure { runCatching { yanit(ex, 500, JSONObject().put("hata", it.message ?: "hata")) } } }
                s.start(); sunucu = s; port = p
                break
            } catch (_: Exception) { }
        }
        if (sunucu == null) { durum.value = "Eşitleme sunucusu açılamadı (port dolu)"; return }
        // Bulma: telefon "SUBPLAY_BUL" yayınlar, biz adresimizi söyleriz
        Thread({
            runCatching {
                val u = DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(BUL_PORT)) }
                udp = u
                val buf = ByteArray(512)
                while (!u.isClosed) {
                    val pk = DatagramPacket(buf, buf.size)
                    u.receive(pk)
                    val m = String(pk.data, 0, pk.length, Charsets.UTF_8)
                    if (!m.startsWith("SUBPLAY_BUL")) continue
                    val c = JSONObject().put("subplay", 1).put("ad", cihazAdi()).put("id", Ayarlar.cihazKimligi.value)
                        .put("port", port).put("surum", Sistem.surum).toString().toByteArray(Charsets.UTF_8)
                    runCatching { u.send(DatagramPacket(c, c.size, pk.address, pk.port)) }
                }
            }
        }, "esitleme-bul").apply { isDaemon = true; start() }
        // Değişince telefona haber ver (açıksa hemen eşitlesin)
        arkaPlan.launch {
            var onceki = Kutuphane.surum.value + PodcastRepo.surum.value
            while (true) {
                delay(4000)
                val s = Kutuphane.surum.value + PodcastRepo.surum.value
                // Eşitlemenin kendi yaptığı değişiklik için telefona tekrar haber verme (döngü olmasın)
                if (s != onceki && !disaridanUygulaniyor && s != esitlemeSonrasi) haberVer()
                onceki = s
            }
        }
    }

    fun durdur() { runCatching { sunucu?.stop(0) }; sunucu = null; runCatching { udp?.close() }; udp = null }

    private fun haberVer() {
        if (_eslesmeler.value.isEmpty()) return
        runCatching {
            DatagramSocket().use { s ->
                s.broadcast = true
                val m = "SUBPLAY_DEGISTI ${Ayarlar.cihazKimligi.value}".toByteArray()
                yayinAdresleri().forEach { a -> runCatching { s.send(DatagramPacket(m, m.size, a, HABER_PORT)) } }
            }
        }
    }

    private fun yayinAdresleri(): List<InetAddress> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses.mapNotNull { a -> a.broadcast } }.ifEmpty { listOf(InetAddress.getByName("255.255.255.255")) }
    }.getOrDefault(listOf(InetAddress.getByName("255.255.255.255")))

    // ---------------- HTTP ----------------

    private fun parametreler(ex: HttpExchange): Map<String, String> =
        ex.requestURI.rawQuery.orEmpty().split('&').filter { it.contains('=') }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }

    private fun yanit(ex: HttpExchange, kod: Int, j: JSONObject) {
        val b = j.toString().toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(kod, b.size.toLong())
        ex.responseBody.use { it.write(b) }
    }

    private fun dosyaYanit(ex: HttpExchange, f: File) {
        ex.responseHeaders.add("Content-Type", "application/octet-stream")
        ex.responseHeaders.add("X-Ad", java.net.URLEncoder.encode(f.name, "UTF-8"))
        ex.sendResponseHeaders(200, f.length())
        ex.responseBody.use { o -> f.inputStream().use { it.copyTo(o, 64 * 1024) } }
    }

    private fun kimlik(ex: HttpExchange): Eslesme? {
        val a = ex.requestHeaders.getFirst("X-Anahtar") ?: return null
        return _eslesmeler.value.firstOrNull { it.anahtar == a }
    }

    private fun isle(ex: HttpExchange) {
        val yol = ex.requestURI.path
        val q = parametreler(ex)
        if (yol == "/merhaba") { yanit(ex, 200, JSONObject().put("ad", cihazAdi()).put("id", Ayarlar.cihazKimligi.value).put("surum", Sistem.surum)); return }
        if (yol == "/eslestir" && ex.requestMethod == "POST") {
            val j = JSONObject(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            val k = kod.value
            System.err.println("eşleştirme isteği: ${ex.remoteAddress} kod=${j.optString("kod")} beklenen=${k ?: "yok"}")
            // Aynı istek tekrar gelirse (bağlantı yeniden denendiyse) aynı anahtarı ver
            sonEslesme?.let { (kd, cid, cevap, zaman) ->
                if (kd == j.optString("kod") && cid == j.optString("cihazId") && System.currentTimeMillis() - zaman < 120_000) { yanit(ex, 200, JSONObject(cevap)); return }
            }
            if (k == null || System.currentTimeMillis() > kodBitis || j.optString("kod") != k) { yanit(ex, 403, JSONObject().put("hata", "Kod yanlış ya da süresi doldu")); return }
            val anahtar = ByteArray(24).also(rnd::nextBytes).joinToString("") { "%02x".format(it) }
            val id = j.optString("cihazId").ifBlank { anahtar.take(8) }
            _eslesmeler.value = _eslesmeler.value.filterNot { it.cihazId == id } + Eslesme(id, j.optString("cihaz", "Telefon"), anahtar, 0)
            kaydet(); kod.value = null
            Bildirim.goster("${j.optString("cihaz", "Telefon")} eşleşti")
            val cevap = JSONObject().put("anahtar", anahtar).put("ad", cihazAdi()).put("id", Ayarlar.cihazKimligi.value)
            sonEslesme = SonEslesme(j.optString("kod"), id, cevap.toString(), System.currentTimeMillis())
            yanit(ex, 200, cevap)
            return
        }
        val es = kimlik(ex) ?: run { yanit(ex, 401, JSONObject().put("hata", "Eşleşme yok")); return }
        when {
            yol == "/esitle" && ex.requestMethod == "POST" -> {
                val j = JSONObject(ex.requestBody.readBytes().toString(Charsets.UTF_8))
                val c = synchronized(esitlemeKilidi) { esitle(es, j) }
                yanit(ex, 200, c)
            }
            yol == "/dosya" && ex.requestMethod == "GET" -> {
                val t = q["id"]?.let(Kutuphane::sarki); val f = t?.let(Kutuphane::dosya)
                if (f == null) yanit(ex, 404, JSONObject()) else dosyaYanit(ex, f)
            }
            yol == "/kapak" && ex.requestMethod == "GET" -> {
                val t = q["id"]?.let(Kutuphane::sarki); val f = t?.let(Kutuphane::kapak)
                if (f == null) yanit(ex, 404, JSONObject()) else dosyaYanit(ex, f)
            }
            yol == "/dosya" && ex.requestMethod == "PUT" -> {
                val t = q["id"]?.let(Kutuphane::sarki) ?: run { yanit(ex, 404, JSONObject()); return }
                if (Kutuphane.dosya(t) != null) { ex.requestBody.close(); yanit(ex, 200, JSONObject()); return }
                val uz = q["ad"].orEmpty().substringAfterLast('.', "m4a").filter { it.isLetterOrDigit() }.take(5).ifBlank { "m4a" }
                val ad = listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { t.id }
                var f = File(Yollar.muzik, dosyaAdi(ad) + "." + uz); var n = 2
                while (f.exists()) f = File(Yollar.muzik, dosyaAdi(ad) + " ($n)." + uz).also { n++ }
                val tmp = File(f.parentFile, f.name + ".part")
                ex.requestBody.use { i -> tmp.outputStream().use { i.copyTo(it, 64 * 1024) } }
                if (tmp.length() == 0L) { tmp.delete(); yanit(ex, 400, JSONObject()); return }
                tmp.renameTo(f)
                Kutuphane.sarkiGuncelle(t.id) { it.copy(fileName = f.name) }
                yanit(ex, 200, JSONObject())
            }
            yol == "/kapak" && ex.requestMethod == "PUT" -> {
                val t = q["id"]?.let(Kutuphane::sarki) ?: run { yanit(ex, 404, JSONObject()); return }
                val ad = "${t.id}_s${System.currentTimeMillis()}.img"
                val f = File(Yollar.kapaklar, ad)
                ex.requestBody.use { i -> f.outputStream().use { i.copyTo(it) } }
                if (f.length() > 0) { val eski = t.cover; Kutuphane.sarkiGuncelle(t.id) { it.copy(cover = ad) }; eski?.let { File(Yollar.kapaklar, it).delete() } }
                yanit(ex, 200, JSONObject())
            }
            else -> yanit(ex, 404, JSONObject().put("hata", "Bilinmeyen istek"))
        }
    }

    // ---------------- Birleştirme ----------------

    private fun tabanDosya(id: String) = File(Yollar.veri, "esitleme_taban_${id.filter { it.isLetterOrDigit() || it == '-' }}.json")

    fun durumJson(d: Durum): JSONObject {
        val s = JSONArray(); d.sarkilar.forEach { s.put(Kutuphane.sarkiJson(it)) }
        val l = JSONArray(); d.listeler.forEach { l.put(Kutuphane.listeJson(it)) }
        val p = JSONArray(); d.podcastlar.forEach { p.put(PodcastRepo.podcastJson(it)) }
        val b = JSONObject(); d.bolumDurum.forEach { (k, v) -> b.put(k, JSONObject().put("k", v.first).put("d", v.second)) }
        return JSONObject().put("sarkilar", s).put("listeler", l).put("podcastlar", p).put("bolumDurum", b)
    }

    fun durumOku(j: JSONObject): Durum {
        val s = j.optJSONArray("sarkilar") ?: JSONArray()
        val sarkilar = (0 until s.length()).mapNotNull { i ->
            val o = s.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                Track(o.getString("id"), o.optString("title"), o.optString("artist"), o.optString("fileName"), o.optString("sourceUrl"),
                    o.optLong("addedAt"), o.optString("cover").ifBlank { null }, o.optString("videoId").ifBlank { null },
                    o.optString("album").ifBlank { null }, if (o.has("kazanc")) o.optDouble("kazanc").toFloat() else null)
            }.getOrNull()
        }
        val l = j.optJSONArray("listeler") ?: JSONArray()
        val listeler = (0 until l.length()).mapNotNull { i -> runCatching { Kutuphane.listeOku(l.getJSONObject(i)) }.getOrNull() }
        val p = j.optJSONArray("podcastlar") ?: JSONArray()
        val pods = (0 until p.length()).mapNotNull { i -> runCatching { PodcastRepo.podcastOku(p.getJSONObject(i)) }.getOrNull() }
        val b = j.optJSONObject("bolumDurum") ?: JSONObject()
        val durum = b.keySet().associateWith { k -> b.optJSONObject(k).let { (it?.optLong("k") ?: 0L) to (it?.optBoolean("d") ?: false) } }
        return Durum(sarkilar, listeler, pods, durum)
    }

    private fun yerelDurum(): Durum = Durum(
        Kutuphane.tracks.value, Kutuphane.playlists.value, PodcastRepo.podcastlar.value,
        PodcastRepo.bolumler.value.filter { it.konumMs > 0 || it.dinlendi }.associate { it.id to (it.konumMs to it.dinlendi) },
    )

    @Volatile private var disaridanUygulaniyor = false
    @Volatile private var esitlemeSonrasi = -1L

    private fun esitle(es: Eslesme, j: JSONObject): JSONObject {
        durum.value = "${es.ad} ile eşitleniyor…"
        val tel = durumOku(j)
        val taban = runCatching { durumOku(JSONObject(tabanDosya(es.cihazId).readText())) }.getOrNull()
        val pc = yerelDurum()
        var sonuc = Birlestirme.birlestir(taban, tel, pc)
        // Güvenlik: bir anda çok şarkı silinecekse (ör. bir taraftaki kayıt bozulduysa) silme yapma, sadece birleştir
        if (taban != null) {
            val kalan = sonuc.durum.sarkilar.mapTo(HashSet()) { it.id }
            val pcSilinen = pc.sarkilar.count { it.id !in kalan }
            val telSilinen = tel.sarkilar.count { (sonuc.idEsle[it.id] ?: it.id) !in kalan }
            fun cok(n: Int, toplam: Int) = n > 10 && n > toplam / 4
            if (cok(pcSilinen, pc.sarkilar.size) || cok(telSilinen, tel.sarkilar.size)) {
                sonuc = Birlestirme.birlestir(null, tel, pc)
                Bildirim.goster("${es.ad}: çok sayıda şarkı silinecekti, güvenlik için silme yapılmadı. Silmek istediklerini tekrar sil.")
            }
        }
        val m = sonuc.durum

        // Bilgisayara uygula: var olanların dosya/kapak bilgisi yerel kalır
        disaridanUygulaniyor = true
        try {
            val yerel = pc.sarkilar.associateBy { it.id }
            val yeniSarkilar = m.sarkilar.map { t -> yerel[t.id]?.let { y -> t.copy(fileName = y.fileName, cover = y.cover) } ?: t.copy(fileName = "", cover = null) }
            val kalan = yeniSarkilar.map { it.id }.toSet()
            val silinen = pc.sarkilar.filter { it.id !in kalan }
            val yerelListe = pc.listeler.associateBy { it.id }
            val yeniListeler = m.listeler.map { l -> l.copy(cover = yerelListe[l.id]?.cover) }
            Kutuphane.disaridanAyarla(yeniSarkilar, yeniListeler)
            silinen.forEach { t -> Kutuphane.dosya(t)?.delete(); t.cover?.let { File(Yollar.kapaklar, it).delete() } }
            PodcastRepo.disaridanAyarla(m.podcastlar, m.bolumDurum)

            // Dinleme geçmişi
            val dj = j.optJSONArray("dinlemeler")
            if (dj != null) {
                val gelen = (0 until dj.length()).mapNotNull { i -> dj.optJSONObject(i)?.let { o -> runCatching { Dinleme(o.getString("id"), o.getLong("t"), o.getLong("ms")) }.getOrNull() } }
                Istatistik.birlestir(gelen, sonuc.idEsle)
            }
        } finally { disaridanUygulaniyor = false }

        // Yeni taban
        val tabanJson = durumJson(m.copy(sarkilar = m.sarkilar.map { it.copy(fileName = "", cover = null) }, listeler = m.listeler.map { it.copy(cover = null) }))
        runCatching { guvenliYaz(tabanDosya(es.cihazId), tabanJson.toString()) }

        // Telefonun dosyası/kapağı olan, bizde olmayanlar istenir
        val telDosya = j.optJSONArray("dosyalar")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
        val telKapak = j.optJSONArray("kapaklar")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
        val ters = sonuc.idEsle.entries.associate { it.value to it.key }
        val simdi = Kutuphane.tracks.value
        val istenenDosya = if (Ayarlar.dosyaEsitle.value) simdi.filter { Kutuphane.dosya(it) == null && (ters[it.id] ?: it.id) in telDosya }.map { it.id } else emptyList()
        val istenenKapak = simdi.filter { Kutuphane.kapak(it) == null && (ters[it.id] ?: it.id) in telKapak }.map { it.id }

        // Telefondan kapağı gelmeyecek YouTube şarkılarının kapağını kendimiz indir
        simdi.filter { Kutuphane.kapak(it) == null && it.id !in istenenKapak && it.videoId != null }.take(200).let { l ->
            if (l.isNotEmpty()) arkaPlan.launch { l.forEach { t -> Kutuphane.ytKapagiIndir(t.id, t.videoId!!) } }
        }

        val cevap = durumJson(m)
        cevap.put("idEsle", JSONObject(sonuc.idEsle as Map<*, *>))
        cevap.put("dosyalar", JSONArray(simdi.filter { Kutuphane.dosya(it) != null }.map { it.id }))
        cevap.put("kapaklar", JSONArray(simdi.filter { Kutuphane.kapak(it) != null }.map { it.id }))
        cevap.put("istenenDosyalar", JSONArray(istenenDosya))
        cevap.put("istenenKapaklar", JSONArray(istenenKapak))
        val dl = JSONArray(); Istatistik.hepsi().forEach { d -> dl.put(JSONObject().put("id", d.trackId).put("t", d.zaman).put("ms", d.ms)) }
        cevap.put("dinlemeler", dl)
        cevap.put("ad", cihazAdi())

        esitlemeSonrasi = Kutuphane.surum.value + PodcastRepo.surum.value
        _eslesmeler.value = _eslesmeler.value.map { if (it.cihazId == es.cihazId) it.copy(sonEsitleme = System.currentTimeMillis()) else it }
        kaydet()
        sonEsitleme.value = System.currentTimeMillis()
        durum.value = ""
        val sayi = m.sarkilar.size - pc.sarkilar.size
        if (sayi > 0) Bildirim.goster("${es.ad}: $sayi yeni şarkı geldi")
        return cevap
    }
}

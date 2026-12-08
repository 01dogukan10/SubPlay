package subplay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

data class Podcast(
    val id: String, val ad: String, val yazar: String, val kapak: String?, val feed: String, val eklenme: Long,
    val sonKontrol: Long = 0, val kategori: Int? = null, val dil: String? = null,
)

data class Bolum(
    val id: String, val podcastId: String, val baslik: String, val aciklama: String, val tarih: Long, val sureSn: Int,
    val ses: String, val kapak: String? = null, val konumMs: Long = 0, val dinlendi: Boolean = false,
    val dosya: String? = null, val indiriliyor: Boolean = false, val yeni: Boolean = false,
)

data class PodcastArama(val ad: String, val yazar: String, val kapak: String?, val feed: String)
data class Kategori(val id: Int, val ad: String, val en: List<String>)

val KATEGORILER = listOf(
    Kategori(1324, "Toplum ve Kültür", listOf("Society & Culture", "Documentary", "Personal Journals", "Philosophy", "Places & Travel", "Relationships")),
    Kategori(1303, "Komedi", listOf("Comedy", "Comedy Interviews", "Improv", "Stand-Up")),
    Kategori(1318, "Teknoloji", listOf("Technology")),
    Kategori(1533, "Bilim", listOf("Science", "Astronomy", "Chemistry", "Earth Sciences", "Life Sciences", "Mathematics", "Natural Sciences", "Nature", "Physics", "Social Sciences")),
    Kategori(1487, "Tarih", listOf("History")),
    Kategori(1512, "Sağlık ve Spor", listOf("Health & Fitness", "Alternative Health", "Fitness", "Medicine", "Mental Health", "Nutrition", "Sexuality")),
    Kategori(1304, "Eğitim", listOf("Education", "Courses", "How To", "Language Learning", "Self-Improvement")),
    Kategori(1321, "İş Dünyası", listOf("Business", "Careers", "Entrepreneurship", "Investing", "Management", "Marketing", "Non-Profit")),
    Kategori(1488, "Gerçek Suç", listOf("True Crime")),
    Kategori(1489, "Haber", listOf("News", "Business News", "Daily News", "Entertainment News", "News Commentary", "Politics", "Sports News", "Tech News")),
    Kategori(1545, "Spor", listOf("Sports", "Baseball", "Basketball", "Football", "Soccer", "Fantasy Sports", "Wrestling", "Running")),
    Kategori(1310, "Müzik", listOf("Music", "Music Commentary", "Music History", "Music Interviews")),
    Kategori(1309, "Dizi ve Film", listOf("TV & Film", "After Shows", "Film History", "Film Interviews", "Film Reviews", "TV Reviews")),
    Kategori(1301, "Sanat", listOf("Arts", "Books", "Design", "Fashion & Beauty", "Food", "Performing Arts", "Visual Arts")),
    Kategori(1502, "Hobi ve Oyun", listOf("Leisure", "Video Games", "Games", "Hobbies", "Animation & Manga", "Automotive", "Aviation", "Crafts", "Home & Garden")),
    Kategori(1483, "Kurgu", listOf("Fiction", "Drama", "Science Fiction", "Comedy Fiction")),
    Kategori(1314, "Din ve Maneviyat", listOf("Religion & Spirituality", "Spirituality", "Islam", "Christianity", "Buddhism", "Hinduism", "Judaism", "Religion")),
    Kategori(1305, "Çocuk ve Aile", listOf("Kids & Family", "Parenting", "Stories for Kids", "Education for Kids", "Pets & Animals")),
)

fun kategoriBul(ingilizce: String?): Int? = ingilizce?.trim()?.let { ad ->
    KATEGORILER.firstOrNull { k -> k.en.any { it.equals(ad, ignoreCase = true) } }?.id
}

object PodcastRepo {
    const val ON_EK = "pod:"
    private val kilit = Any()
    private val dosyaP = File(Yollar.veri, "podcastlar.json")
    private val dosyaB = File(Yollar.veri, "bolumler.json")

    private val _podcastlar = MutableStateFlow(okuP())
    val podcastlar = _podcastlar.asStateFlow()
    private val _bolumler = MutableStateFlow(okuB())
    val bolumler = _bolumler.asStateFlow()
    private val _yenileniyor = MutableStateFlow(false)
    val yenileniyor = _yenileniyor.asStateFlow()
    private val _ilerleme = MutableStateFlow<Map<String, Float>>(emptyMap())
    val ilerleme = _ilerleme.asStateFlow()
    val surum = MutableStateFlow(0L)

    private fun okuP(): List<Podcast> = runCatching {
        val a = JSONArray(dosyaP.readText())
        (0 until a.length()).map { podcastOku(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun podcastOku(o: JSONObject) = Podcast(o.getString("id"), o.optString("ad"), o.optString("yazar"), o.optString("kapak").ifBlank { null },
        o.getString("feed"), o.optLong("eklenme"), o.optLong("sonKontrol"),
        if (o.has("kategori")) o.optInt("kategori") else null, o.optString("dil").ifBlank { null })

    fun podcastJson(p: Podcast): JSONObject = JSONObject().put("id", p.id).put("ad", p.ad).put("yazar", p.yazar).put("kapak", p.kapak ?: "")
        .put("feed", p.feed).put("eklenme", p.eklenme).put("sonKontrol", p.sonKontrol).put("dil", p.dil ?: "")
        .apply { p.kategori?.let { put("kategori", it) } }

    private fun okuB(): List<Bolum> = runCatching {
        val a = JSONArray(dosyaB.readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val d = o.optString("dosya").ifBlank { null }?.takeIf { File(Yollar.podcast, it).exists() }
            Bolum(o.getString("id"), o.getString("podcastId"), o.optString("baslik"), o.optString("aciklama"),
                o.optLong("tarih"), o.optInt("sureSn"), o.getString("ses"), o.optString("kapak").ifBlank { null },
                o.optLong("konumMs"), o.optBoolean("dinlendi"), d, false, o.optBoolean("yeni"))
        }
    }.getOrDefault(emptyList())

    private fun kaydetP() {
        val a = JSONArray(); _podcastlar.value.forEach { a.put(podcastJson(it)) }
        runCatching { guvenliYaz(dosyaP, a.toString()) }
        surum.value++
    }

    private fun kaydetB() {
        val a = JSONArray()
        _bolumler.value.forEach { b ->
            a.put(JSONObject().put("id", b.id).put("podcastId", b.podcastId).put("baslik", b.baslik)
                .put("aciklama", b.aciklama.take(4000)).put("tarih", b.tarih).put("sureSn", b.sureSn).put("ses", b.ses)
                .put("kapak", b.kapak ?: "").put("konumMs", b.konumMs).put("dinlendi", b.dinlendi)
                .put("dosya", if (b.indiriliyor) "" else b.dosya ?: "").put("yeni", b.yeni))
        }
        runCatching { guvenliYaz(dosyaB, a.toString()) }
        surum.value++
    }

    private var bekleyen: Job? = null
    private fun kaydetSonra() {
        if (bekleyen?.isActive == true) return
        bekleyen = arkaPlan.launch { delay(20_000); synchronized(kilit) { kaydetB() } }
    }
    fun kaydetSimdi() { bekleyen?.cancel(); bekleyen = null; synchronized(kilit) { kaydetB() } }

    private fun guncelle(id: String, kaydet: Boolean = true, f: (Bolum) -> Bolum) = synchronized(kilit) {
        _bolumler.value = _bolumler.value.map { if (it.id == id) f(it) else it }
        if (kaydet) kaydetB()
    }

    fun bolum(id: String) = _bolumler.value.find { it.id == id }
    fun podcast(id: String) = _podcastlar.value.find { it.id == id }
    fun bolumleri(pid: String) = _bolumler.value.filter { it.podcastId == pid }.sortedByDescending { it.tarih }
    fun dosyasi(b: Bolum): File? = b.dosya?.takeIf { !b.indiriliyor }?.let { File(Yollar.podcast, it) }?.takeIf { it.exists() }

    /** Eşitlemeden gelen abonelikler ve kaldığı yerler. */
    fun disaridanAyarla(pods: List<Podcast>, durumlar: Map<String, Pair<Long, Boolean>>) {
        synchronized(kilit) {
            val eskiFeed = _podcastlar.value.map { it.feed }.toSet()
            val kalan = pods.map { it.id }.toSet()
            _podcastlar.value = pods
            _bolumler.value = _bolumler.value.filter { it.podcastId in kalan }.map { b ->
                durumlar[b.id]?.let { (k, d) -> b.copy(konumMs = k, dinlendi = d) } ?: b
            }
            kaydetP(); kaydetB()
            if (pods.any { it.feed !in eskiFeed }) arkaPlan.launch { runCatching { yenile() } }
        }
    }

    // ---------------- Ağ ----------------

    private fun getir(url: String) = Ag.metin(url, "SubPlay/1 (Desktop; podcast)")

    suspend fun ara(q: String): List<PodcastArama> = withContext(Dispatchers.IO) {
        val a = JSONObject(getir("https://itunes.apple.com/search?media=podcast&limit=25&term=" + Ag.enc(q))).optJSONArray("results") ?: JSONArray()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val feed = o.optString("feedUrl").ifBlank { return@mapNotNull null }
            PodcastArama(o.optString("collectionName"), o.optString("artistName"),
                o.optString("artworkUrl600").ifBlank { o.optString("artworkUrl100") }.ifBlank { null }, feed)
        }
    }

    private class Akis(val ad: String, val yazar: String, val kapak: String?, val bolumler: List<Bolum>, val kategori: Int?, val dil: String?)

    fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    private val tarihBicimleri = listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssXXX")

    private fun tarihCoz(s: String): Long {
        val t = s.trim()
        for (f in tarihBicimleri) runCatching { return SimpleDateFormat(f, Locale.US).parse(t)!!.time }
        return 0L
    }

    private fun sureCoz(s: String): Int {
        val p = s.trim().split(':').mapNotNull { it.trim().toDoubleOrNull()?.toInt() }
        return when (p.size) { 1 -> p[0]; 2 -> p[0] * 60 + p[1]; 3 -> p[0] * 3600 + p[1] * 60 + p[2]; else -> 0 }
    }

    /** HTML açıklamayı düz metne çevirir. */
    fun temizle(html: String): String = html
        .replace(Regex("(?i)<br\\s*/?>|</p>|</li>|</div>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: "" }
        .replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n\\s*\\n+"), "\n\n").trim()

    private fun akisOku(feed: String, pid: String): Akis {
        val xml = getir(feed)
        val p = KXmlParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        runCatching { p.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        p.setInput(xml.reader())
        var ad = ""; var yazar = ""; var kapak: String? = null; var kategori: Int? = null; var dil: String? = null
        val list = ArrayList<Bolum>()
        var item = false
        var bBaslik = ""; var bAcik = ""; var bTarih = 0L; var bSure = 0; var bSes = ""; var bGuid = ""; var bKapak: String? = null
        fun metin() = runCatching { p.nextText() }.getOrDefault("")
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.name) {
                    "item", "entry" -> { item = true; bBaslik = ""; bAcik = ""; bTarih = 0; bSure = 0; bSes = ""; bGuid = ""; bKapak = null }
                    "title" -> { val t = metin(); if (item) bBaslik = t else if (ad.isBlank()) ad = t }
                    "itunes:author" -> { val t = metin(); if (!item && yazar.isBlank()) yazar = t }
                    "itunes:category" -> if (!item && kategori == null) kategori = kategoriBul(p.getAttributeValue(null, "text"))
                    "language" -> if (!item && dil == null) dil = metin().trim().lowercase().take(2).ifBlank { null }
                    "itunes:image" -> { val h = p.getAttributeValue(null, "href"); if (item) bKapak = h else if (kapak == null) kapak = h }
                    "url" -> if (!item && kapak == null) kapak = metin().trim().ifBlank { null }
                    "description", "itunes:summary", "content:encoded" -> if (item) { val t = metin(); if (t.length > bAcik.length) bAcik = t }
                    "pubDate", "published" -> if (item) bTarih = tarihCoz(metin())
                    "itunes:duration" -> if (item) bSure = sureCoz(metin())
                    "guid", "id" -> if (item) bGuid = metin().trim()
                    "enclosure" -> if (item) {
                        val tur = p.getAttributeValue(null, "type").orEmpty()
                        val u = p.getAttributeValue(null, "url").orEmpty()
                        if (u.isNotBlank() && (tur.startsWith("audio") || tur.isBlank() || tur.startsWith("video"))) bSes = u
                    }
                }
            } else if (ev == XmlPullParser.END_TAG && (p.name == "item" || p.name == "entry")) {
                item = false
                if (bSes.isNotBlank()) list += Bolum(hash(pid + (bGuid.ifBlank { bSes })), pid, bBaslik.trim().ifBlank { "Bölüm" },
                    temizle(bAcik), bTarih, bSure, bSes.replace("&amp;", "&"), bKapak)
            }
            ev = runCatching { p.next() }.getOrElse { XmlPullParser.END_DOCUMENT }
        }
        if (ad.isBlank() && list.isEmpty()) throw IOException("Bu adreste podcast bulunamadı")
        return Akis(ad.trim(), yazar.trim(), kapak, list, kategori, dil)
    }

    suspend fun aboneOl(feed: String): String = withContext(Dispatchers.IO) {
        _podcastlar.value.find { it.feed == feed }?.let { return@withContext it.id }
        val id = hash(feed)
        val a = akisOku(feed, id)
        synchronized(kilit) {
            _podcastlar.value = _podcastlar.value + Podcast(id, a.ad.ifBlank { "Podcast" }, a.yazar, a.kapak, feed,
                System.currentTimeMillis(), System.currentTimeMillis(), a.kategori, a.dil)
            val var_ = _bolumler.value.map { it.id }.toSet()
            _bolumler.value = _bolumler.value + a.bolumler.filter { it.id !in var_ }
            kaydetP(); kaydetB()
        }
        id
    }

    fun aboneliktenCik(id: String) = synchronized(kilit) {
        _bolumler.value.filter { it.podcastId == id }.forEach { b -> dosyasi(b)?.delete() }
        _podcastlar.value = _podcastlar.value.filterNot { it.id == id }
        _bolumler.value = _bolumler.value.filterNot { it.podcastId == id }
        kaydetP(); kaydetB()
    }

    suspend fun yenile(): List<Bolum> = withContext(Dispatchers.IO) {
        if (_yenileniyor.value) return@withContext emptyList()
        _yenileniyor.value = true
        try {
            val sonuclar = coroutineScope {
                _podcastlar.value.map { p -> async { p to runCatching { akisOku(p.feed, p.id) }.getOrNull() } }.awaitAll()
            }
            val yeniler = ArrayList<Bolum>()
            synchronized(kilit) {
                val var_ = _bolumler.value.associateBy { it.id }
                val ek = ArrayList<Bolum>()
                var pods = _podcastlar.value
                for ((p, a) in sonuclar) {
                    if (a == null) continue
                    pods = pods.map { if (it.id == p.id) it.copy(sonKontrol = System.currentTimeMillis(), kapak = it.kapak ?: a.kapak,
                        yazar = it.yazar.ifBlank { a.yazar }, kategori = it.kategori ?: a.kategori, dil = it.dil ?: a.dil) else it }
                    val ilk = var_.values.none { it.podcastId == p.id }
                    a.bolumler.filter { it.id !in var_ }.forEach { b -> val y = b.copy(yeni = !ilk); ek += y; if (!ilk) yeniler += y }
                }
                _podcastlar.value = pods
                _bolumler.value = _bolumler.value + ek
                kaydetP(); kaydetB()
            }
            if (Ayarlar.podcastOtoIndir.value) yeniler.forEach { indir(it) }
            yeniler
        } finally { _yenileniyor.value = false }
    }

    fun yeniGoruldu(pid: String) = synchronized(kilit) {
        if (_bolumler.value.none { it.podcastId == pid && it.yeni }) return@synchronized
        _bolumler.value = _bolumler.value.map { if (it.podcastId == pid && it.yeni) it.copy(yeni = false) else it }
        kaydetB()
    }

    fun konumKaydet(id: String, konum: Long, sure: Long, hemen: Boolean = false) {
        val bitti = sure > 0 && konum >= sure - 30_000
        guncelle(id, kaydet = false) { it.copy(konumMs = if (bitti) 0 else konum, dinlendi = it.dinlendi || bitti, yeni = false) }
        if (bitti || hemen) kaydetSimdi() else kaydetSonra()
        if (bitti && Ayarlar.podcastOtoSil.value) bolum(id)?.let { b -> dosyasi(b)?.let { sil(b) } }
    }

    fun dinlendiYap(id: String, d: Boolean) = guncelle(id) { it.copy(dinlendi = d, konumMs = 0, yeni = false) }

    fun indir(b: Bolum) {
        if (dosyasi(b) != null || b.indiriliyor) return
        val uzanti = b.ses.substringBefore('?').substringAfterLast('.', "mp3").take(4).filter { it.isLetterOrDigit() }.ifBlank { "mp3" }
        val ad = "${b.id}.$uzanti"
        guncelle(b.id) { it.copy(dosya = ad, indiriliyor = true) }
        arkaPlan.launch {
            try {
                Ag.indir(b.ses, File(Yollar.podcast, ad)) { p -> _ilerleme.value = _ilerleme.value + (b.id to (p ?: 0f)) }
                guncelle(b.id) { it.copy(indiriliyor = false) }
            } catch (e: Exception) {
                guncelle(b.id) { it.copy(dosya = null, indiriliyor = false) }
                Bildirim.goster("Bölüm indirilemedi: ${e.message}")
            } finally { _ilerleme.value = _ilerleme.value - b.id }
        }
    }

    fun sil(b: Bolum) {
        b.dosya?.let { File(Yollar.podcast, it).delete() }
        guncelle(b.id) { it.copy(dosya = null, indiriliyor = false) }
    }

    // ---------------- Öneriler ----------------

    val ilgi: Set<Int> get() = Ayarlar.podcastIlgi.value.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
    fun ilgiDegistir(id: Int) {
        val s = ilgi.let { if (id in it) it - id else it + id }
        Ayarlar.podcastIlgi.value = s.joinToString(",")
    }

    val oneriDili: String get() = Ayarlar.podcastDil.value.ifBlank { null } ?: run {
        val d = _podcastlar.value.mapNotNull { it.dil }
        if (d.isNotEmpty() && d.count { it != "tr" } > d.count { it == "tr" }) "en" else "tr"
    }

    fun ilgiPuanlari(): Map<Int, Double> {
        val puan = HashMap<Int, Double>()
        ilgi.forEach { puan[it] = (puan[it] ?: 0.0) + 5 }
        val pods = _podcastlar.value.associateBy { it.id }
        pods.values.forEach { p -> p.kategori?.let { puan[it] = (puan[it] ?: 0.0) + 3 } }
        _bolumler.value.filter { it.dinlendi || it.konumMs > 0 }.groupBy { pods[it.podcastId]?.kategori }
            .forEach { (k, l) -> if (k != null) puan[k] = (puan[k] ?: 0.0) + (l.size * 0.3).coerceAtMost(4.0) }
        return puan
    }

    fun onerilenKategoriler(adet: Int = 3): List<Kategori> {
        val p = ilgiPuanlari()
        return KATEGORILER.filter { (p[it.id] ?: 0.0) > 0 }.sortedByDescending { p[it.id] }.take(adet)
    }

    private val oneriOnbellek = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<PodcastArama>>>()

    suspend fun kategoriOnerileri(kategori: Int, dil: String = oneriDili, adet: Int = 30): List<PodcastArama> = withContext(Dispatchers.IO) {
        val ulke = if (dil == "tr") "tr" else "us"
        val anahtar = "$ulke-$kategori"
        val liste = oneriOnbellek[anahtar]?.takeIf { System.currentTimeMillis() - it.first < 6 * 3600_000L }?.second ?: run {
            val js = JSONObject(getir("https://itunes.apple.com/$ulke/rss/toppodcasts/limit=$adet/genre=$kategori/json"))
            val giris = js.optJSONObject("feed")?.optJSONArray("entry") ?: JSONArray()
            val idler = (0 until giris.length()).mapNotNull { i ->
                giris.optJSONObject(i)?.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")?.ifBlank { null }
            }
            if (idler.isEmpty()) return@run emptyList()
            val lk = JSONObject(getir("https://itunes.apple.com/lookup?country=$ulke&entity=podcast&id=" + idler.joinToString(",")))
                .optJSONArray("results") ?: JSONArray()
            val byId = (0 until lk.length()).mapNotNull { lk.optJSONObject(it) }.associateBy { it.optLong("collectionId").toString() }
            idler.mapNotNull { id ->
                val o = byId[id] ?: return@mapNotNull null
                val feed = o.optString("feedUrl").ifBlank { return@mapNotNull null }
                PodcastArama(o.optString("collectionName"), o.optString("artistName"),
                    o.optString("artworkUrl600").ifBlank { o.optString("artworkUrl100") }.ifBlank { null }, feed)
            }.also { oneriOnbellek[anahtar] = System.currentTimeMillis() to it }
        }
        val abone = _podcastlar.value.map { it.feed }.toSet()
        liste.filter { it.feed !in abone }
    }

    /** Açılışta ve 3 saatte bir yeni bölümlere bak. */
    fun zamanla() {
        arkaPlan.launch {
            delay(20_000)
            while (true) {
                if (_podcastlar.value.isNotEmpty()) {
                    val y = runCatching { yenile() }.getOrDefault(emptyList())
                    if (y.isNotEmpty()) Bildirim.goster(if (y.size == 1) "Yeni bölüm: ${y[0].baslik}" else "${y.size} yeni podcast bölümü")
                }
                delay(3 * 3600_000L)
            }
        }
    }
}

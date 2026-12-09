package subplay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val fileName: String,
    val sourceUrl: String,
    val addedAt: Long,
    val cover: String? = null,
    val videoId: String? = null,
    val album: String? = null,
    val kazancDb: Float? = null,
) {
    val indirildi: Boolean get() = fileName.isNotBlank()
}

data class Playlist(
    val id: String, val name: String, val trackIds: List<String>, val cover: String? = null, val kaynak: String? = null,
    val karisim: List<String>? = null,
)

data class Oneri(val videoId: String, val title: String, val artist: String)
data class AramaSonucu(val id: String, val title: String, val channel: String, val duration: Long)
data class Gorev(val id: String, val ad: String, val ilerleme: Float? = null, val hata: String? = null)
data class YeniCikan(val anahtar: String, val ad: String, val sanatci: String, val kapak: String?, val tarih: Long, val album: String?)

/** "A, B feat. C" -> "A" */
fun anaSanatci(a: String): String =
    a.split(Regex("\\s*(,|&|;| feat\\.? | ft\\.? | x | vs\\.? )\\s*", RegexOption.IGNORE_CASE)).first().trim()

object Kutuphane {
    const val BEGENI_ID = "begendiklerim"

    private val libDosya = File(Yollar.veri, "library.json")
    private val plDosya = File(Yollar.veri, "playlists.json")
    private val yeniDosya = File(Yollar.veri, "yeni_cikanlar.json")
    private val kilit = Any()

    private val _tracks = MutableStateFlow(sarkilariOku())
    val tracks = _tracks.asStateFlow()
    private val _playlists = MutableStateFlow(listeleriOku())
    val playlists = _playlists.asStateFlow()
    private val _gorevler = MutableStateFlow<List<Gorev>>(emptyList())
    val gorevler = _gorevler.asStateFlow()
    private val _yeniCikanlar = MutableStateFlow(yenileriOku())
    val yeniCikanlar = _yeniCikanlar.asStateFlow()

    /** Her kayıtta artar (eşitleme değişikliği buradan anlar). */
    val surum = MutableStateFlow(0L)

    private val indirmeYeri = Semaphore(3)
    private val bilgiYeri = Semaphore(4)
    private val yeniden = ConcurrentHashMap<String, () -> Unit>()

    fun sarki(id: String) = _tracks.value.find { it.id == id }
    fun liste(id: String) = _playlists.value.find { it.id == id }
    fun dosya(t: Track): File? = t.fileName.ifBlank { null }?.let { File(Yollar.muzik, it) }?.takeIf { it.exists() }
    fun kapak(t: Track): File? = t.cover?.let { File(Yollar.kapaklar, it) }?.takeIf { it.exists() }
    fun listeKapak(p: Playlist): File? = p.cover?.let { File(Yollar.kapaklar, it) }?.takeIf { it.exists() }

    // ---------------- Kayıt ----------------

    private fun sarkilariOku(): List<Track> = runCatching {
        val arr = JSONArray(libDosya.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val f = o.optString("fileName")
            Track(o.getString("id"), o.getString("title"), o.optString("artist"),
                if (f.isNotBlank() && File(Yollar.muzik, f).exists()) f else "",
                o.optString("sourceUrl"), o.optLong("addedAt"),
                o.optString("cover").ifBlank { null }, o.optString("videoId").ifBlank { null },
                o.optString("album").ifBlank { null },
                if (o.has("kazanc")) o.optDouble("kazanc").toFloat() else null)
        }
    }.getOrDefault(emptyList())

    fun sarkiJson(t: Track): JSONObject = JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist)
        .put("fileName", t.fileName).put("sourceUrl", t.sourceUrl).put("addedAt", t.addedAt)
        .put("cover", t.cover ?: "").put("videoId", t.videoId ?: "").put("album", t.album ?: "")
        .apply { t.kazancDb?.let { put("kazanc", it.toDouble()) } }

    fun listeJson(p: Playlist): JSONObject = JSONObject().put("id", p.id).put("name", p.name).put("trackIds", JSONArray(p.trackIds))
        .put("cover", p.cover ?: "").put("kaynak", p.kaynak ?: "")
        .apply { p.karisim?.let { put("karisim", JSONArray(it)) } }

    fun listeOku(o: JSONObject): Playlist {
        val ids = o.optJSONArray("trackIds") ?: JSONArray()
        return Playlist(o.getString("id"), o.optString("name"), (0 until ids.length()).map { ids.getString(it) },
            o.optString("cover").ifBlank { null }, o.optString("kaynak").ifBlank { null },
            o.optJSONArray("karisim")?.let { k -> (0 until k.length()).map { k.getString(it) } })
    }

    private fun sarkilariKaydet() {
        val arr = JSONArray(); _tracks.value.forEach { arr.put(sarkiJson(it)) }
        runCatching { guvenliYaz(libDosya, arr.toString()) }
        surum.value++
    }

    private fun listeleriOku(): List<Playlist> = runCatching {
        val arr = JSONArray(plDosya.readText())
        (0 until arr.length()).map { listeOku(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun listeleriKaydet() {
        karisimlariHesapla()
        val arr = JSONArray(); _playlists.value.forEach { arr.put(listeJson(it)) }
        runCatching { guvenliYaz(plDosya, arr.toString()) }
        surum.value++
    }

    /**
     * GitHub eşitlemesinden gelen durumu uygular: kimliği değişenler yeniden adlandırılır, var olanların
     * dosya ve kapağı yerinde kalır, olmayanlar internetten çalınacak şekilde eklenir, listede olmayanlar silinir.
     */
    fun esitlemeUygula(gelen: List<Track>, listeler: List<Playlist>, idEsle: Map<String, String>) {
        val yeniler: List<Track>
        synchronized(kilit) {
            val yerel = _tracks.value.map { t -> idEsle[t.id]?.let { t.copy(id = it) } ?: t }
                .groupBy { it.id }.mapValues { (_, l) -> l.maxByOrNull { if (it.indirildi) 1 else 0 }!! }
            val sonuc = gelen.map { g -> yerel[g.id]?.let { y -> g.copy(fileName = y.fileName, cover = y.cover, kazancDb = g.kazancDb ?: y.kazancDb) } ?: g.copy(fileName = "", cover = null) }
            val kalan = sonuc.mapTo(HashSet()) { it.id }
            val silinen = yerel.values.filter { it.id !in kalan }
            val eskiKapak = _playlists.value.associate { it.id to it.cover }
            if (sonuc == _tracks.value && listeler.map { it.copy(cover = eskiKapak[it.id]) } == _playlists.value) return
            _tracks.value = sonuc
            _playlists.value = listeler.map { it.copy(cover = eskiKapak[it.id]) }
            sarkilariKaydet(); listeleriKaydet()
            silinen.forEach { t -> dosya(t)?.delete(); t.cover?.let { File(Yollar.kapaklar, it).delete() } }
            yeniler = sonuc.filter { it.id !in yerel }
        }
        yeniler.filter { it.videoId != null }.let { l -> if (l.isNotEmpty()) arkaPlan.launch { l.forEach { ytKapagiIndir(it.id, it.videoId!!) } } }
    }

    /** Eşitlemeden gelen durumu uygular. */
    fun disaridanAyarla(sarkilar: List<Track>, listeler: List<Playlist>) = synchronized(kilit) {
        _tracks.value = sarkilar
        _playlists.value = listeler
        sarkilariKaydet(); listeleriKaydet()
    }

    fun sarkiGuncelle(id: String, f: (Track) -> Track): Track? = synchronized(kilit) {
        _tracks.value = _tracks.value.map { if (it.id == id) f(it) else it }
        sarkilariKaydet()
        _tracks.value.find { it.id == id }
    }

    private fun sarkiEkle(t: Track) = synchronized(kilit) {
        _tracks.value = _tracks.value + t
        sarkilariKaydet()
    }

    // ---------------- Görevler (indirme listesi) ----------------

    private fun gorevAc(ad: String): String {
        val id = UUID.randomUUID().toString()
        synchronized(kilit) { _gorevler.value = _gorevler.value + Gorev(id, ad) }
        return id
    }
    private fun gorevGuncelle(id: String, f: (Gorev) -> Gorev) = synchronized(kilit) {
        _gorevler.value = _gorevler.value.map { if (it.id == id) f(it) else it }
    }
    private fun gorevKapat(id: String) = synchronized(kilit) {
        yeniden.remove(id); _gorevler.value = _gorevler.value.filterNot { it.id == id }
    }
    private fun gorevHata(id: String, e: Throwable, tekrar: () -> Unit) {
        yeniden[id] = tekrar
        gorevGuncelle(id) { it.copy(hata = e.message ?: "Hata", ilerleme = null) }
    }
    fun gorevTekrar(id: String) { val f = yeniden.remove(id) ?: return; gorevKapat(id); f() }
    fun gorevKaldir(id: String) = gorevKapat(id)

    // ---------------- Ad temizleme ----------------

    fun temizBaslik(s: String): String {
        val tag = "official|video|audio|lyrics?|lyric|visuali[sz]er|music|hd|hq|4k|klip|resmi|sözleri|şarkı sözleri|mv|m/v|clip|oficial|videoclip"
        return s
            .replace(Regex("\\s*[(\\[]([^)\\]]*\\b($tag)\\b[^)\\]]*)[)\\]]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*[|｜].*\\b($tag)\\b.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim().trimEnd('-', '–', '—', '|').trim()
    }

    fun temizKanal(s: String): String =
        s.removeSuffix(" - Topic").replace(Regex("(?i)\\s*vevo$"), "").replace(Regex("(?i)\\s*official$"), "").trim()

    /** YouTube başlığı + kanal -> (ad, sanatçı) */
    fun ytAdSanatci(ytTitle: String, channel: String): Pair<String, String> {
        val ct = temizBaslik(ytTitle)
        val sep = listOf(" - ", " – ", " — ").firstOrNull { ct.contains(it) }
        if (sep != null) {
            val l = ct.substringBefore(sep).trim(); val r = ct.substringAfter(sep).trim()
            if (l.isNotEmpty() && r.isNotEmpty()) return r to l
        }
        return ct.ifBlank { ytTitle } to temizKanal(channel)
    }

    private fun norm(s: String): String = s.lowercase(TR)
        .replace(Regex("[(\\[].*?[)\\]]"), " ")
        .replace(Regex("\\b(official|video|audio|lyrics?|lyric video|music video|hd|4k|remastered|klip|sözleri)\\b"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    /** Bu kaynak / şarkı kütüphanede var mı? */
    fun varOlan(kaynak: String, title: String?, artist: String?): Track? {
        val l = _tracks.value
        l.find { it.sourceUrl == kaynak }?.let { return it }
        Ytdlp.ytId(kaynak)?.let { id -> l.find { it.videoId == id || Ytdlp.ytId(it.sourceUrl) == id }?.let { return it } }
        val t = title?.let(::norm)?.takeIf { it.isNotEmpty() } ?: return null
        val a = artist?.let(::norm)?.takeIf { it.isNotEmpty() } ?: return null
        return l.find { tr ->
            norm(tr.title) == t && norm(tr.artist).let { ta ->
                ta == a || (ta.length >= 3 && a.length >= 3 && (ta.contains(a) || a.contains(ta)))
            }
        }
    }

    // ---------------- Kapaklar ----------------

    private fun kapakKaydet(ad: String, url: String?): String? {
        if (url.isNullOrBlank() || !url.startsWith("http")) return null
        return runCatching {
            val f = File(Yollar.kapaklar, "$ad.jpg")
            Ag.indir(url, f)
            f.name
        }.getOrNull()
    }

    private fun ytKapak(vid: String) = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"

    fun ytKapagiIndir(id: String, vid: String) {
        if (sarki(id)?.cover != null) return
        kapakKaydet(id, ytKapak(vid))?.let { c -> sarkiGuncelle(id) { it.copy(cover = c) } }
    }

    // ---------------- Ekleme ----------------

    fun spotifyMu(u: String) = u.contains("open.spotify.com") || u.contains("spotify.link")
    private fun ytListeMi(u: String) = Ytdlp.youtubeMu(u) && u.contains("list=") && (Ytdlp.ytId(u) == null || u.contains("/playlist"))

    /**
     * Link ya da arama metni ekler. indir=false ise şarkı kütüphaneye eklenir, çalınca internetten akar.
     */
    fun ekle(girdi: String, indir: Boolean, hedefListe: String? = null) {
        val g = girdi.trim()
        if (g.isBlank()) return
        // SubPlay liste bağlantısı: önce ne ekleneceğini göster
        ListePaylasimi.coz(g)?.let { ListePaylasimi.gelen.value = it; return }
        when {
            spotifyMu(g) -> spotifyEkle(g, indir, hedefListe)
            ytListeMi(g) -> ytListeEkle(g, indir, hedefListe)
            Ytdlp.youtubeMu(g) -> {
                val vid = Ytdlp.ytId(g)
                tekEkle(if (vid != null) "https://www.youtube.com/watch?v=$vid" else g, null, null, hedefListe, null, indir, null)
            }
            g.startsWith("http") -> dogrudanIndir(g, hedefListe)
            else -> tekEkle("ytsearch1:$g audio", null, null, hedefListe, null, indir, null, g)
        }
    }

    /** Arama sonucunu ekler. */
    fun aramaSonucuEkle(r: AramaSonucu, indir: Boolean, hedefListe: String? = null): String? {
        val url = "https://www.youtube.com/watch?v=${r.id}"
        varOlan(url, null, null)?.let { t ->
            hedefListe?.let { listeyeEkle(it, t.id) }
            if (indir && !t.indirildi) sarkiyiIndir(t)
            return t.id
        }
        val (ad, sanatci) = ytAdSanatci(r.title, r.channel)
        val id = UUID.randomUUID().toString()
        sarkiEkle(Track(id, ad, sanatci, "", url, System.currentTimeMillis(), null, r.id))
        hedefListe?.let { listeyeEkle(it, id) }
        arkaPlan.launch { kapakKaydet(id, ytKapak(r.id))?.let { c -> sarkiGuncelle(id) { it.copy(cover = c) } } }
        if (indir) sarki(id)?.let(::sarkiyiIndir)
        return id
    }

    /** Akıllı karıştırma önerisini kütüphaneye ekler. */
    fun oneriyiEkle(o: Oneri): String = aramaSonucuEkle(AramaSonucu(o.videoId, "${o.artist} - ${o.title}", o.artist, 0), false)!!.also { id ->
        // ad zaten ayrılmış olarak geldi; olduğu gibi kullan
        sarkiGuncelle(id) { if (it.videoId == o.videoId) it.copy(title = o.title, artist = o.artist) else it }
    }

    /** Tek şarkı: kaynak YouTube linki ya da "ytsearch1:..." aramasıdır. */
    private fun tekEkle(kaynak: String, title: String?, artist: String?, liste: String?, sira: Int?, indir: Boolean,
                        kapakUrl: String?, etiket: String? = null) {
        varOlan(kaynak, title, artist)?.let { t ->
            if (liste != null) listeyeYerlestir(liste, t.id, sira)
            if (indir && !t.indirildi) sarkiyiIndir(t)
            return
        }
        val bilinen = title?.takeIf { it.isNotBlank() }
        if (bilinen != null) {
            // Ad biliniyor (Spotify): hemen ekle, video çalınca/indirince bulunur
            val id = UUID.randomUUID().toString()
            sarkiEkle(Track(id, bilinen, artist.orEmpty(), "", kaynak, System.currentTimeMillis(), null, Ytdlp.ytId(kaynak)))
            if (liste != null) listeyeYerlestir(liste, id, sira)
            arkaPlan.launch {
                val c = kapakKaydet(id, kapakUrl ?: Ytdlp.ytId(kaynak)?.let(::ytKapak))
                if (c != null) sarkiGuncelle(id) { it.copy(cover = c) }
                if (indir) sarki(id)?.let(::sarkiyiIndir)
            }
            return
        }
        // Adı bilinmiyor: YouTube'dan öğren
        val gid = gorevAc(etiket ?: kaynak)
        gorevGuncelle(gid) { it.copy(ad = "Bilgi alınıyor: ${etiket ?: kaynak}") }
        arkaPlan.launch {
            try {
                val satir = bilgiYeri.withPermit {
                    Ytdlp.yazdir(kaynak, "%(id)s\t%(title)s\t%(channel)s\t%(uploader)s", "--flat-playlist").lastOrNull { it.contains('\t') }
                } ?: throw IOException("Şarkı bulunamadı")
                val p = satir.split('\t')
                val vid = p[0].trim()
                val (ad, sanatci) = ytAdSanatci(p.getOrElse(1) { "" }, p.getOrNull(2)?.takeIf { it != "NA" } ?: p.getOrElse(3) { "" })
                val url = "https://www.youtube.com/watch?v=$vid"
                gorevKapat(gid)
                val var_ = varOlan(url, ad, sanatci)
                val id = var_?.id ?: UUID.randomUUID().toString().also { id ->
                    sarkiEkle(Track(id, ad.ifBlank { etiket ?: "Şarkı" }, sanatci, "", url, System.currentTimeMillis(), null, vid.takeIf { it.length == 11 }))
                    kapakKaydet(id, kapakUrl ?: ytKapak(vid))?.let { c -> sarkiGuncelle(id) { it.copy(cover = c) } }
                }
                if (liste != null) listeyeYerlestir(liste, id, sira)
                if (indir) sarki(id)?.takeIf { !it.indirildi }?.let(::sarkiyiIndir)
                else if (var_ == null) Bildirim.goster("Eklendi: ${ad.ifBlank { etiket ?: "" }}")
            } catch (e: Exception) {
                gorevHata(gid, e) { tekEkle(kaynak, title, artist, liste, sira, indir, kapakUrl, etiket) }
            }
        }
    }

    /** Şarkıyı bilgisayara indirir (kütüphanede indirilmemiş olarak duruyorsa). */
    fun sarkiyiIndir(t: Track) {
        if (_gorevler.value.any { it.id == "indir:${t.id}" && it.hata == null }) return
        val gid = "indir:${t.id}"
        synchronized(kilit) { _gorevler.value = _gorevler.value.filterNot { it.id == gid } + Gorev(gid, "${t.artist} - ${t.title}".trim(' ', '-')) }
        arkaPlan.launch {
            try {
                indirmeYeri.withPermit {
                    val kaynak = t.videoId?.let { "https://www.youtube.com/watch?v=$it" } ?: t.sourceUrl
                    if (kaynak.isBlank()) throw IOException("Şarkının kaynağı bilinmiyor")
                    val ad = listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { t.id }
                    val hedefAd = benzersizAd(ad)
                    val f = Ytdlp.indir(kaynak, Yollar.muzik, hedefAd, Ayarlar.indirBicim.value) { p -> gorevGuncelle(gid) { it.copy(ilerleme = p) } }
                    val vid = Ytdlp.ytId(kaynak) ?: t.videoId
                    sarkiGuncelle(t.id) { it.copy(fileName = f.name, videoId = it.videoId ?: vid) }
                    if (t.cover == null && vid != null) kapakKaydet(t.id, ytKapak(vid))?.let { c -> sarkiGuncelle(t.id) { it.copy(cover = c) } }
                }
                gorevKapat(gid)
            } catch (e: Exception) {
                gorevHata(gid, e) { sarki(t.id)?.let(::sarkiyiIndir) }
            }
        }
    }

    private fun benzersizAd(ad: String): String {
        val temel = dosyaAdi(ad)
        var aday = temel; var n = 2
        while (Yollar.muzik.listFiles()?.any { it.nameWithoutExtension.equals(aday, true) } == true) aday = "$temel ($n)".also { n++ }
        return aday
    }

    /** İndirilen dosyayı siler, şarkı kütüphanede (internetten çalınır) kalır. */
    fun dosyayiSil(t: Track) {
        dosya(t)?.delete()
        sarkiGuncelle(t.id) { it.copy(fileName = "") }
    }

    private fun dogrudanIndir(url: String, liste: String?) {
        val ad = url.substringAfterLast('/').substringBefore('?').ifBlank { "dosya" }
        val gid = gorevAc(ad)
        arkaPlan.launch {
            try {
                val f = File(Yollar.muzik, benzersizAd(ad.substringBeforeLast('.')) + "." + ad.substringAfterLast('.', "mp3"))
                Ag.indir(url, f) { p -> gorevGuncelle(gid) { it.copy(ilerleme = p) } }
                val t = yerelOku(f, url)
                sarkiEkle(t); liste?.let { listeyeEkle(it, t.id) }
                gorevKapat(gid)
            } catch (e: Exception) { gorevHata(gid, e) { dogrudanIndir(url, liste) } }
        }
    }

    /** Bilgisayardaki ses dosyalarını kütüphaneye kopyalar. */
    fun dosyalariEkle(dosyalar: List<File>, liste: String? = null) {
        val sesler = dosyalar.flatMap { if (it.isDirectory) it.walkTopDown().filter { f -> f.isFile }.toList() else listOf(it) }
            .filter { it.extension.lowercase() in setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "webm", "wma", "mp4") }
        if (sesler.isEmpty()) { Bildirim.goster("Ses dosyası bulunamadı"); return }
        val gid = gorevAc("${sesler.size} dosya ekleniyor")
        arkaPlan.launch {
            var eklenen = 0
            sesler.forEachIndexed { i, f ->
                gorevGuncelle(gid) { it.copy(ilerleme = i.toFloat() / sesler.size) }
                runCatching {
                    if (_tracks.value.any { it.sourceUrl == "dosya:" + f.absolutePath }) return@runCatching
                    val hedef = if (f.parentFile?.canonicalPath == Yollar.muzik.canonicalPath) f
                    else File(Yollar.muzik, benzersizAd(f.nameWithoutExtension) + "." + f.extension).also { f.copyTo(it) }
                    val t = yerelOku(hedef, "dosya:" + f.absolutePath)
                    sarkiEkle(t); liste?.let { listeyeEkle(it, t.id) }
                    eklenen++
                }
            }
            gorevKapat(gid)
            Bildirim.goster("$eklenen şarkı eklendi")
        }
    }

    private fun yerelOku(f: File, kaynak: String): Track {
        val id = UUID.randomUUID().toString()
        val e = Etiket.oku(f)
        val ad = f.nameWithoutExtension
        val (baslik, sanatci) = e?.baslik?.takeIf { it.isNotBlank() }?.let { it to e.sanatci.orEmpty() }
            ?: ad.split(" - ", limit = 2).let { p -> if (p.size == 2) p[1].trim() to p[0].trim() else ad to "" }
        val kapak = e?.kapak?.let { b -> runCatching { File(Yollar.kapaklar, "$id.jpg").writeBytes(b); "$id.jpg" }.getOrNull() }
        return Track(id, baslik, sanatci, f.name, kaynak, System.currentTimeMillis(), kapak, null, e?.album)
    }

    // ---------------- Spotify / YouTube listeleri ----------------

    /** Spotify gömme sayfasından (ad, [(şarkı, sanatçı)], kapak) okur. Hesap gerekmez. */
    fun spotifyOku(girdi: String): Triple<String, List<Pair<String, String>>, String?> {
        val desen = Regex("open\\.spotify\\.com/(?:intl-[a-zA-Z-]+/)?(track|album|playlist)/([A-Za-z0-9]+)")
        var m = desen.find(girdi)
        if (m == null) {
            val (son, govde) = Ag.getir(girdi)
            m = desen.find(son) ?: desen.find(govde)
        }
        m ?: throw IOException("Spotify linki anlaşılamadı (şarkı, albüm ya da liste linki olmalı)")
        val (tur, sid) = m.destructured
        // Spotify'a giriş yapıldıysa listenin tamamı resmi API'den (100 şarkı sınırı yok)
        if (tur == "playlist" && Spotify.bagli.value) {
            try {
                val (ad, ogeler) = Spotify.liste(sid)
                if (ogeler.isNotEmpty()) return Triple(ad.ifBlank { "Spotify listesi" }, ogeler, null)
            } catch (e: Spotify.Yasak) { throw IOException(e.message) } catch (_: Exception) { }
        }
        val html = Ag.metin("https://open.spotify.com/embed/$tur/$sid")
        val json = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: throw IOException("Spotify bilgisi okunamadı")
        val v = JSONObject(json).optJSONObject("props")?.optJSONObject("pageProps")
            ?.optJSONObject("state")?.optJSONObject("data")?.optJSONObject("entity")
            ?: throw IOException("Spotify bilgisi okunamadı")
        val ad = v.optString("name").ifBlank { v.optString("title") }
        val kapak = spotifyKapak(v)
        val liste = v.optJSONArray("trackList")
        if (tur != "track" && liste != null) {
            val ogeler = (0 until liste.length()).mapNotNull { i ->
                val t = liste.optJSONObject(i) ?: return@mapNotNull null
                val b = t.optString("title").ifBlank { return@mapNotNull null }
                b to t.optString("subtitle").replace(' ', ' ')
            }
            return Triple(ad, ogeler, if (tur == "album") kapak else null)
        }
        val sanatcilar = v.optJSONArray("artists")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name") }.joinToString(", ")
        }.orEmpty().ifBlank { v.optString("subtitle") }
        return Triple(ad, listOf(ad to sanatcilar), kapak)
    }

    private fun spotifyKapak(v: JSONObject): String? {
        fun enIyi(arr: JSONArray?, w: String): String? {
            arr ?: return null
            var u: String? = null; var bw = -1
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val x = o.optString("url"); if (x.isBlank()) continue
                val g = o.optInt(w, 0); if (g > bw) { bw = g; u = x }
            }
            return u
        }
        return enIyi(v.optJSONObject("visualIdentity")?.optJSONArray("image"), "maxWidth")
            ?: enIyi(v.optJSONObject("coverArt")?.optJSONArray("sources"), "width")
            ?: enIyi(v.optJSONArray("images"), "width")
    }

    private fun listeAdiyla(ad: String): String =
        _playlists.value.find { it.name.equals(ad, true) && it.karisim == null }?.id ?: listeOlustur(ad)

    private fun spotifyEkle(url: String, indir: Boolean, hedef: String?, sessiz: Boolean = false) {
        val gid = gorevAc(if (sessiz) "Liste eşitleniyor…" else "Spotify okunuyor…")
        arkaPlan.launch {
            try {
                val (ad, ogeler, kapak) = spotifyOku(url)
                if (ogeler.isEmpty()) throw IOException("Şarkı bulunamadı")
                val tek = ogeler.size == 1 && !url.contains("/playlist/") && !url.contains("/album/")
                val pl = if (tek) hedef else (hedef?.takeIf { liste(it) != null } ?: listeAdiyla(ad.ifBlank { "Spotify listesi" }).also { kaynakAyarla(it, url) })
                var eklenen = 0
                ogeler.forEachIndexed { i, (b, s) ->
                    val etiket = if (s.isBlank()) b else "$s - $b"
                    val once = _tracks.value.size
                    tekEkle("ytsearch1:$etiket audio", b, s, pl, i, indir, if (tek || kapak != null) kapak else null)
                    if (_tracks.value.size > once) eklenen++
                }
                gorevKapat(gid)
                if (!sessiz || eklenen > 0) Bildirim.goster(if (tek) "Eklendi: ${ogeler[0].first}" else "${ad}: $eklenen yeni şarkı (${ogeler.size} şarkı)")
            } catch (e: Exception) {
                gorevHata(gid, e) { spotifyEkle(url, indir, hedef, sessiz) }
            }
        }
    }

    private fun ytListeEkle(url: String, indir: Boolean, hedef: String?, sessiz: Boolean = false) {
        val gid = gorevAc(if (sessiz) "Liste eşitleniyor…" else "YouTube listesi okunuyor…")
        arkaPlan.launch {
            try {
                val kok = Ytdlp.json(url, "--flat-playlist", liste = true, saniye = 300)
                val e = kok.optJSONArray("entries") ?: JSONArray()
                if (e.length() == 0) throw IOException("Listede şarkı bulunamadı")
                val pl = hedef?.takeIf { liste(it) != null } ?: listeAdiyla(kok.optString("title").ifBlank { "YouTube listesi" })
                kaynakAyarla(pl, url)
                var eklenen = 0
                for (i in 0 until e.length()) {
                    val o = e.optJSONObject(i) ?: continue
                    val vid = o.optString("id"); if (vid.length != 11) continue
                    val u = "https://www.youtube.com/watch?v=$vid"
                    val var_ = varOlan(u, null, null)
                    if (var_ != null) { listeyeYerlestir(pl, var_.id, i); if (indir && !var_.indirildi) sarkiyiIndir(var_); continue }
                    val (ad, sanatci) = ytAdSanatci(o.optString("title"), o.optString("channel").ifBlank { o.optString("uploader") })
                    val id = UUID.randomUUID().toString()
                    sarkiEkle(Track(id, ad.ifBlank { vid }, sanatci, "", u, System.currentTimeMillis(), null, vid))
                    listeyeYerlestir(pl, id, i); eklenen++
                    arkaPlan.launch { kapakKaydet(id, ytKapak(vid))?.let { c -> sarkiGuncelle(id) { it.copy(cover = c) } } }
                    if (indir) sarki(id)?.let(::sarkiyiIndir)
                }
                gorevKapat(gid)
                if (!sessiz || eklenen > 0) Bildirim.goster("${liste(pl)?.name}: $eklenen yeni şarkı")
            } catch (e: Exception) {
                gorevHata(gid, e) { ytListeEkle(url, indir, hedef, sessiz) }
            }
        }
    }

    private fun kaynakAyarla(pl: String, url: String) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == pl && it.kaynak == null) it.copy(kaynak = url) else it }
        listeleriKaydet()
    }

    fun kaynagiKaldir(pl: String) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == pl) it.copy(kaynak = null) else it }
        listeleriKaydet()
    }

    /** Kaynağı olan listeyi (Spotify/YouTube) yeniden okur, yeni şarkıları ekler. */
    fun listeyiEsitle(p: Playlist, sessiz: Boolean = false) {
        val u = p.kaynak ?: return
        if (spotifyMu(u)) spotifyEkle(u, Ayarlar.indirerekEkle.value, p.id, sessiz) else ytListeEkle(u, Ayarlar.indirerekEkle.value, p.id, sessiz)
    }

    // ---------------- Arama ----------------

    suspend fun ara(q: String): List<AramaSonucu> = withContext(Dispatchers.IO) {
        val kok = Ytdlp.json("ytsearch15:$q", "--flat-playlist", liste = true)
        val e = kok.optJSONArray("entries") ?: JSONArray()
        (0 until e.length()).mapNotNull { i ->
            val o = e.optJSONObject(i) ?: return@mapNotNull null
            val vid = o.optString("id").takeIf { it.length == 11 } ?: return@mapNotNull null
            AramaSonucu(vid, o.optString("title"), o.optString("channel").ifBlank { o.optString("uploader") }, o.optDouble("duration", 0.0).toLong())
        }
    }

    // ---------------- Listeler ----------------

    fun listeOlustur(ad: String): String = synchronized(kilit) {
        val p = Playlist(UUID.randomUUID().toString(), ad.trim().ifBlank { "Yeni liste" }, emptyList())
        _playlists.value = _playlists.value + p
        listeleriKaydet(); p.id
    }

    fun listeSil(id: String) = synchronized(kilit) {
        _playlists.value = _playlists.value.filterNot { it.id == id }
        listeleriKaydet()
    }

    fun listeyiGeriKoy(p: Playlist, sira: Int) = synchronized(kilit) {
        if (_playlists.value.any { it.id == p.id }) return@synchronized
        _playlists.value = _playlists.value.toMutableList().apply { add(sira.coerceIn(0, size), p) }
        listeleriKaydet()
    }

    fun listeAdlandir(id: String, ad: String) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == id) it.copy(name = ad.trim()) else it }
        listeleriKaydet()
    }

    fun listeKapagiAyarla(id: String, f: File?) {
        val ad = f?.let { runCatching { "pl_${id}_${System.currentTimeMillis()}.img".also { n -> it.copyTo(File(Yollar.kapaklar, n)) } }.getOrNull() }
        synchronized(kilit) {
            _playlists.value = _playlists.value.map { if (it.id == id) it.copy(cover = ad) else it }
            listeleriKaydet()
        }
    }

    fun listeyeEkle(liste: String, vararg ids: String) = synchronized(kilit) {
        if (liste == BEGENI_ID && _playlists.value.none { it.id == BEGENI_ID }) begeniListesiAc()
        _playlists.value = _playlists.value.map { p ->
            if (p.id == liste) p.copy(trackIds = p.trackIds + ids.filterNot { it in p.trackIds }) else p
        }
        listeleriKaydet()
    }

    private val planliSira = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()

    /** İçe aktarılan listede şarkıyı orijinal sırasına koyar. */
    private fun listeyeYerlestir(liste: String, id: String, sira: Int?) {
        if (sira == null) { listeyeEkle(liste, id); return }
        synchronized(kilit) {
            val plan = planliSira.getOrPut(liste) { ConcurrentHashMap() }
            plan[id] = sira
            _playlists.value = _playlists.value.map { p ->
                if (p.id != liste) return@map p
                val l = p.trackIds.toMutableList().apply { remove(id) }
                val pos = l.indexOfLast { x -> plan[x]?.let { it < sira } == true } + 1
                val at = if (pos > 0) pos else (l.indexOfFirst { plan.containsKey(it) }.takeIf { it >= 0 } ?: l.size)
                l.add(at, id); p.copy(trackIds = l)
            }
            listeleriKaydet()
        }
    }

    fun listedenCikar(liste: String, ids: Collection<String>) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == liste) it.copy(trackIds = it.trackIds - ids.toSet()) else it }
        listeleriKaydet()
    }

    fun listedeTasi(liste: String, from: Int, to: Int) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id != liste || from !in p.trackIds.indices) return@map p
            val l = p.trackIds.toMutableList()
            l.add(to.coerceIn(0, l.lastIndex), l.removeAt(from)); p.copy(trackIds = l)
        }
        listeleriKaydet()
    }

    fun listeSirasiniAyarla(liste: String, ids: List<String>) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == liste) it.copy(trackIds = ids) else it }
        listeleriKaydet()
    }

    private fun begeniListesiAc() {
        _playlists.value = listOf(Playlist(BEGENI_ID, "Beğendiklerim", emptyList())) + _playlists.value
    }

    fun begenildi(id: String?): Boolean = id != null && liste(BEGENI_ID)?.trackIds?.contains(id) == true

    /** Beğen / vazgeç; yeni durumu döndürür. */
    fun begen(id: String): Boolean = synchronized(kilit) {
        if (_playlists.value.none { it.id == BEGENI_ID }) begeniListesiAc()
        var sonuc = false
        _playlists.value = _playlists.value.map { p ->
            if (p.id != BEGENI_ID) p
            else if (id in p.trackIds) p.copy(trackIds = p.trackIds - id)
            else { sonuc = true; p.copy(trackIds = listOf(id) + p.trackIds) }
        }
        listeleriKaydet(); sonuc
    }

    // ---- Karışım (Blend) ----
    private fun karisimSarkilari(p: Playlist, hepsi: List<Playlist>, var_: Set<String>): List<String> {
        val kaynaklar = p.karisim.orEmpty().mapNotNull { id -> hepsi.find { it.id == id && it.karisim == null } }
            .map { k -> k.trackIds.filter { it in var_ } }
        if (kaynaklar.isEmpty()) return emptyList()
        val ortak = if (kaynaklar.size > 1) kaynaklar.drop(1).fold(kaynaklar.first().toSet()) { a, l -> a intersect l.toSet() } else emptySet()
        val sonuc = LinkedHashSet<String>()
        kaynaklar.first().filter { it in ortak }.forEach { sonuc += it }
        val enUzun = kaynaklar.maxOf { it.size }
        for (i in 0 until enUzun) for (l in kaynaklar) l.getOrNull(i)?.let { sonuc += it }
        return sonuc.toList()
    }

    private fun karisimlariHesapla() {
        val hepsi = _playlists.value
        if (hepsi.none { it.karisim != null }) return
        val var_ = _tracks.value.mapTo(HashSet()) { it.id }
        _playlists.value = hepsi.map { p ->
            if (p.karisim == null) p else karisimSarkilari(p, hepsi, var_).let { y -> if (y == p.trackIds) p else p.copy(trackIds = y) }
        }
    }

    fun karisimOlustur(ad: String, kaynaklar: List<String>): String = synchronized(kilit) {
        val p = Playlist(UUID.randomUUID().toString(), ad.trim(), emptyList(), karisim = kaynaklar.distinct())
        _playlists.value = _playlists.value + p
        listeleriKaydet(); p.id
    }

    fun karisimiDuzenle(id: String, kaynaklar: List<String>) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == id) it.copy(karisim = kaynaklar.distinct()) else it }
        listeleriKaydet()
    }

    fun karisimiSabitle(id: String) = synchronized(kilit) {
        _playlists.value = _playlists.value.map { if (it.id == id) it.copy(karisim = null) else it }
        listeleriKaydet()
    }

    // ---------------- Düzenleme / kaldırma ----------------

    fun duzenle(id: String, ad: String, sanatci: String, album: String?) {
        sarkiGuncelle(id) { it.copy(title = ad.trim().ifBlank { it.title }, artist = sanatci.trim(), album = album?.trim()?.ifBlank { null }) }
        Sozler.sil(id)
    }

    fun kapakDegistir(id: String, f: File) {
        runCatching {
            val ad = "${id}_${System.currentTimeMillis()}.img"
            f.copyTo(File(Yollar.kapaklar, ad))
            val eski = sarki(id)?.cover
            sarkiGuncelle(id) { it.copy(cover = ad) }
            eski?.let { File(Yollar.kapaklar, it).delete() }
        }
    }

    private val bekleyenSilmeler = ConcurrentHashMap<Long, Job>()
    private var silmeNo = 0L

    /** Kaldırır; geri alma işlevini döndürür (dosyalar 8 sn sonra silinir). */
    fun kaldir(liste: List<Track>): () -> Unit = synchronized(kilit) {
        val ids = liste.map { it.id }.toSet()
        val uyelik = _playlists.value.associate { pl ->
            pl.id to pl.trackIds.withIndex().filter { it.value in ids }.map { it.index to it.value }
        }.filterValues { it.isNotEmpty() }
        _tracks.value = _tracks.value.filterNot { it.id in ids }
        _playlists.value = _playlists.value.map { pl -> pl.copy(trackIds = pl.trackIds.filterNot { it in ids }) }
        sarkilariKaydet(); listeleriKaydet()
        val no = ++silmeNo
        bekleyenSilmeler[no] = arkaPlan.launch {
            delay(8000)
            liste.forEach { t -> dosya(t)?.delete(); t.cover?.let { File(Yollar.kapaklar, it).delete() }; Sozler.sil(t.id) }
            bekleyenSilmeler.remove(no)
        }
        return@synchronized {
            bekleyenSilmeler.remove(no)?.cancel()
            synchronized(kilit) {
                val simdi = _tracks.value.map { it.id }.toSet()
                val geri = liste.filter { it.id !in simdi }
                _tracks.value = _tracks.value + geri
                _playlists.value = _playlists.value.map { pl ->
                    val ekle = uyelik[pl.id] ?: return@map pl
                    val l = pl.trackIds.toMutableList()
                    ekle.sortedBy { it.first }.forEach { (i, id) -> if (id !in l) l.add(i.coerceAtMost(l.size), id) }
                    pl.copy(trackIds = l)
                }
                sarkilariKaydet(); listeleriKaydet()
            }
        }
    }

    // ---------------- Öneriler (akıllı karıştırma / radyo) ----------------

    private val oneriGecmisi: MutableMap<String, Long> by lazy {
        val m = LinkedHashMap<String, Long>()
        runCatching { val o = JSONObject(Ayarlar.oneriGecmisi.value); o.keys().forEach { k -> m[k] = o.optLong(k) } }
        m
    }

    private fun sonOnerilenler(): Set<String> = synchronized(oneriGecmisi) {
        val sinir = System.currentTimeMillis() - 5 * 86_400_000L
        oneriGecmisi.filterValues { it > sinir }.keys.toSet()
    }

    private fun gecmiseEkle(ids: List<String>) = synchronized(oneriGecmisi) {
        val simdi = System.currentTimeMillis()
        ids.forEach { oneriGecmisi[it] = simdi }
        val fazla = oneriGecmisi.size - 600
        if (fazla > 0) oneriGecmisi.entries.sortedBy { it.value }.take(fazla).map { it.key }.forEach { oneriGecmisi.remove(it) }
        Ayarlar.oneriGecmisi.value = JSONObject(oneriGecmisi as Map<*, *>).toString()
    }

    private suspend fun aramaIdBul(q: String): String? =
        Ytdlp.yazdir("ytsearch1:$q", "%(id)s", "--flat-playlist").map { it.trim() }.firstOrNull { it.length == 11 }

    /** Çalan şarkıya benzeyen, kütüphanede olmayan şarkılar (YouTube Mix'ten rastgele). */
    suspend fun oneriler(vid: String?, t: Track?, adet: Int, haric: Set<String>): List<Oneri> = withContext(Dispatchers.IO) {
        val var_ = _tracks.value.flatMap { listOfNotNull(it.videoId, Ytdlp.ytId(it.sourceUrl)) }.toMutableSet()
        val v = vid ?: t?.let { it.videoId ?: Ytdlp.ytId(it.sourceUrl) }
            ?: t?.let { runCatching { aramaIdBul("${it.artist} ${it.title}".trim()) }.getOrNull() }
            ?: return@withContext emptyList()
        val kok = runCatching {
            Ytdlp.json("https://www.youtube.com/watch?v=$v&list=RD$v", "--flat-playlist", "--playlist-end", "50", liste = true)
        }.getOrNull() ?: return@withContext emptyList()
        val e = kok.optJSONArray("entries") ?: return@withContext emptyList()
        val son = sonOnerilenler()
        val out = ArrayList<Oneri>()
        for (i in 0 until e.length()) {
            val o = e.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.length != 11 || id == v || id in var_ || id in haric || id in son || out.any { it.videoId == id }) continue
            val (ad, sanatci) = ytAdSanatci(o.optString("title"), o.optString("channel").ifBlank { o.optString("uploader") })
            if (ad.isBlank()) continue
            out += Oneri(id, ad, sanatci)
        }
        // Mix'in tamamından rastgele: aynı şarkıdan başlasan da her seferinde farklı öneriler
        val secilen = if (out.size >= adet) out.shuffled().take(adet) else out.shuffled()
        gecmiseEkle(secilen.map { it.videoId })
        secilen
    }

    /** İndirilmemiş şarkının çalınacak adresi. */
    suspend fun akisAdresi(t: Track): String {
        t.videoId?.let { return Ytdlp.akisAdresi(it) }
        val src = t.sourceUrl.ifBlank { "dosya:" }
        if (src.startsWith("http") && !Ytdlp.youtubeMu(src)) return src
        // "ytsearch1:..." -> videoyu bul, kaydet. Başka cihazdan gelen yerel dosya ise YouTube'da adıyla ara.
        val vid = when {
            src.startsWith("ytsearch") -> aramaIdBul(src.removePrefix("ytsearch1:"))
            Ytdlp.youtubeMu(src) -> Ytdlp.ytId(src)
            else -> aramaIdBul(listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ") + " audio")
        }
        vid ?: throw IOException("Şarkı YouTube'da bulunamadı")
        sarkiGuncelle(t.id) { it.copy(videoId = vid) }
        if (t.cover == null) arkaPlan.launch { kapakKaydet(t.id, ytKapak(vid))?.let { c -> sarkiGuncelle(t.id) { it.copy(cover = c) } } }
        return Ytdlp.akisAdresi(vid)
    }

    // ================= Toplu ekleme =================

    /** "1. Sanatçı - Şarkı", "- Şarkı", CSV (Exportify) satırlarını (ad, sanatçı) çiftlerine çevirir. */
    fun topluCoz(metin: String): List<Pair<String, String>> {
        val satirlar = metin.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (satirlar.isEmpty()) return emptyList()
        // CSV: başlıkta "Track Name" / "Artist Name(s)" varsa sütunlardan oku
        val bas = csvBol(satirlar[0]).map { it.lowercase() }
        val ad = bas.indexOfFirst { it == "track name" || it == "name" || it == "title" || it == "şarkı" }
        val sa = bas.indexOfFirst { it.startsWith("artist") || it == "sanatçı" }
        if (ad >= 0) return satirlar.drop(1).mapNotNull { l ->
            val c = csvBol(l)
            val t = c.getOrNull(ad)?.trim().orEmpty()
            if (t.isBlank()) null else t to c.getOrNull(sa)?.substringBefore(',')?.substringBefore(';')?.trim().orEmpty()
        }
        return satirlar.mapNotNull { l0 ->
            val l = l0.replace(Regex("^\\s*(\\d+[.)]|[-*•–])\\s*"), "").trim()
            if (l.isBlank() || l.startsWith("http")) return@mapNotNull null
            val sep = listOf(" - ", " – ", " — ").firstOrNull { l.contains(it) }
            if (sep != null) l.substringAfter(sep).trim() to l.substringBefore(sep).trim() else l to ""
        }
    }

    private fun csvBol(l: String): List<String> {
        val out = ArrayList<String>(); val b = StringBuilder(); var tirnak = false
        var i = 0
        while (i < l.length) {
            val c = l[i]
            when {
                c == '"' && tirnak && i + 1 < l.length && l[i + 1] == '"' -> { b.append('"'); i++ }
                c == '"' -> tirnak = !tirnak
                c == ',' && !tirnak -> { out += b.toString(); b.clear() }
                else -> b.append(c)
            }
            i++
        }
        out += b.toString()
        return out
    }

    /** Toplu ekleme: her satır YouTube'da aranır. listeAdi verilirse o adla liste açılır. Eklenen sayısını döndürür. */
    fun topluEkle(ogeler: List<Pair<String, String>>, listeAdi: String?, indir: Boolean, linkler: List<String> = emptyList()): Int {
        val pl = listeAdi?.trim()?.ifBlank { null }?.let { listeAdiyla(it) }
        var yeni = 0
        ogeler.forEachIndexed { i, (ad, sanatci) ->
            val etiket = if (sanatci.isBlank()) ad else "$sanatci - $ad"
            val once = _tracks.value.size
            tekEkle("ytsearch1:$etiket audio", ad, sanatci, pl, i, indir, null)
            if (_tracks.value.size > once) yeni++
        }
        linkler.forEach { ekle(it, indir, pl) }
        return yeni
    }

    /** Bağlantıyla paylaşılan listeyi aynı adla kütüphaneye ekler. Video kimliği varsa tam o şarkı, yoksa aranarak bulunur. */
    fun paylasilaniEkle(p: ListePaylasimi.Paylasilan, indir: Boolean) {
        val pl = listeAdiyla(p.ad)
        p.sarkilar.forEachIndexed { i, s ->
            val etiket = if (s.sanatci.isBlank()) s.ad else "${s.sanatci} - ${s.ad}"
            val kaynak = s.videoId?.let { "https://www.youtube.com/watch?v=$it" } ?: "ytsearch1:$etiket audio"
            tekEkle(kaynak, s.ad, s.sanatci.ifBlank { null }, pl, i, indir, null, etiket)
        }
    }

    /** Listenin paylaşım bağlantısı. */
    fun paylasimBaglantisi(p: Playlist): String = ListePaylasimi.baglanti(p.name,
        p.trackIds.mapNotNull { sarki(it) }.map { ListePaylasimi.Sarki(it.artist, it.title, it.videoId) })

    /** Spotify'da beğendiğin şarkıları "Spotify Beğenilenler" listesine aktarır. */
    fun spotifyBegenilenleriAktar(indir: Boolean) {
        val gid = gorevAc("Spotify beğenilenler okunuyor…")
        arkaPlan.launch {
            try {
                val l = Spotify.begenilenler()
                gorevKapat(gid)
                val n = topluEkle(l, "Spotify Beğenilenler", indir)
                Bildirim.goster("${l.size} beğenilen şarkı bulundu, $n tanesi eklendi.")
            } catch (e: Exception) { gorevHata(gid, e) { spotifyBegenilenleriAktar(indir) } }
        }
    }

    // ================= Çift şarkılar, ad düzeltme, depolama =================

    /** Aynı şarkının birden çok kaydı (aynı video ya da aynı ad + sanatçı). */
    fun ciftler(): List<List<Track>> {
        val gruplar = LinkedHashMap<String, MutableList<Track>>()
        for (t in _tracks.value) {
            // Sanatçısı bilinmeyen şarkıları sadece adından "aynı" sayma
            val k = t.videoId?.let { "v:$it" } ?: if (t.artist.isBlank()) "id:${t.id}" else "a:${norm(t.title)}|${norm(anaSanatci(t.artist))}"
            gruplar.getOrPut(k) { ArrayList() } += t
        }
        return gruplar.values.filter { it.size > 1 }
    }

    /** Çiftleri birleştirir: indirilmiş olan (yoksa en eski) kalır, listeler ona bağlanır. */
    fun ciftleriBirlestir(): Int {
        val gruplar = ciftler()
        if (gruplar.isEmpty()) return 0
        val esle = HashMap<String, String>()
        val sil = ArrayList<Track>()
        for (g in gruplar) {
            val tut = g.maxWithOrNull(compareBy<Track> { if (it.indirildi) 1 else 0 }.thenBy { -it.addedAt })!!
            g.filter { it.id != tut.id }.forEach { esle[it.id] = tut.id; sil += it }
        }
        synchronized(kilit) {
            _tracks.value = _tracks.value.filterNot { it.id in esle }
            _playlists.value = _playlists.value.map { p -> p.copy(trackIds = p.trackIds.map { esle[it] ?: it }.distinct()) }
            sarkilariKaydet(); listeleriKaydet()
        }
        sil.forEach { t -> dosya(t)?.delete(); t.cover?.let { File(Yollar.kapaklar, it).delete() } }
        Istatistik.birlestir(emptyList(), esle)
        Oynatici.kimlikleriDegistir(esle)
        return sil.size
    }

    data class AdDuzeltme(val track: Track, val yeniAd: String, val yeniSanatci: String)

    /** Eski şarkılardaki "(Official Video)", "VEVO", "- Topic" gibi ekler. */
    fun adDuzeltmeleri(): List<AdDuzeltme> = _tracks.value.mapNotNull { t ->
        var ad = temizBaslik(t.title).ifBlank { t.title }
        var sa = temizKanal(t.artist).ifBlank { t.artist }
        // "Sanatçı - Şarkı" adında ve sanatçı kanalsa ayır
        val sep = listOf(" - ", " – ", " — ").firstOrNull { ad.contains(it) }
        if (sep != null && (sa.isBlank() || ad.substringBefore(sep).trim().equals(sa, true))) {
            sa = ad.substringBefore(sep).trim(); ad = ad.substringAfter(sep).trim()
        }
        if (ad != t.title || sa != t.artist) AdDuzeltme(t, ad, sa) else null
    }

    fun adlariDuzelt(l: List<AdDuzeltme>) = synchronized(kilit) {
        val m = l.associateBy { it.track.id }
        _tracks.value = _tracks.value.map { t -> m[t.id]?.let { t.copy(title = it.yeniAd, artist = it.yeniSanatci) } ?: t }
        sarkilariKaydet()
        l.forEach { Sozler.sil(it.track.id) }
    }

    data class Depolama(val muzikBayt: Long, val sarkiSayisi: Int, val podcastBayt: Long, val onbellekBayt: Long)

    fun depolama(): Depolama {
        val indirilen = _tracks.value.mapNotNull { dosya(it) }
        val onb = listOf(File(Yollar.veri, "resim_onbellek"), Yollar.gecici, Yollar.sozler).sumOf { d -> d.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        return Depolama(indirilen.sumOf { it.length() }, indirilen.size, Yollar.podcast.walkTopDown().filter { it.isFile }.sumOf { it.length() }, onb)
    }

    /** Uzun süredir (gün) dinlenmeyen indirilmiş şarkılar. */
    fun dinlenmeyenIndirmeler(gun: Int = 90): List<Track> {
        val son = Istatistik.sonDinleme()
        val sinir = System.currentTimeMillis() - gun * 86_400_000L
        return _tracks.value.filter { it.indirildi && it.addedAt < sinir && (son[it.id] ?: 0L) < sinir && dosya(it) != null }
    }

    fun onbellegiTemizle() {
        listOf(File(Yollar.veri, "resim_onbellek"), Yollar.gecici).forEach { d -> d.listFiles()?.forEach { it.deleteRecursively() } }
    }

    // ================= Paylaşma =================

    /** Şarkıları "Sanatçı - Şarkı" satırları olarak (başka SubPlay'de Toplu ekle'ye yapıştırılabilir). */
    fun metinOlarak(l: List<Track>): String = l.joinToString("\n") { t -> if (t.artist.isBlank()) t.title else "${t.artist} - ${t.title}" }

    /** İndirilmiş dosyaları klasöre kopyalar; kopyalanan sayısı. */
    fun dosyalariKopyala(l: List<Track>, hedef: File): Int {
        var n = 0
        l.forEach { t -> dosya(t)?.let { f -> runCatching { f.copyTo(File(hedef, f.name), overwrite = false) }.onSuccess { n++ } } }
        return n
    }

    // ================= Yedek (telefondakiyle aynı biçim: "SubPlay yedek" klasörü) =================

    fun yedekle(kok: File, dosyalarla: Boolean) {
        val gid = gorevAc("Yedekleniyor…")
        arkaPlan.launch {
            try {
                val dir = File(kok, "SubPlay yedek").apply { mkdirs() }
                val sarkiDir = File(dir, "sarkilar").apply { mkdirs() }
                val kapakDir = File(dir, "kapaklar").apply { mkdirs() }
                val l = _tracks.value
                l.forEachIndexed { i, t ->
                    gorevGuncelle(gid) { it.copy(ad = "Yedekleniyor (${i + 1}/${l.size})", ilerleme = (i + 1f) / l.size) }
                    if (dosyalarla) dosya(t)?.let { f -> File(sarkiDir, f.name).takeIf { !it.exists() || it.length() != f.length() }?.let { f.copyTo(it, true) } }
                    kapak(t)?.let { f -> File(kapakDir, f.name).takeIf { !it.exists() }?.let { f.copyTo(it) } }
                }
                _playlists.value.forEach { p -> listeKapak(p)?.let { f -> File(kapakDir, f.name).takeIf { !it.exists() }?.let { f.copyTo(it) } } }
                val j = JSONObject().put("surum", 1).put("tarih", System.currentTimeMillis())
                    .put("kutuphane", JSONArray().apply { l.forEach { put(sarkiJson(it)) } })
                    .put("listeler", JSONArray().apply { _playlists.value.forEach { put(listeJson(it)) } })
                    .put("podcastlar", JSONArray().apply { PodcastRepo.podcastlar.value.forEach { put(it.feed) } })
                    .put("sabit_listeler", JSONArray(sabitler()))
                File(dir, "yedek.json").writeText(j.toString())
                gorevKapat(gid)
                Bildirim.goster("Yedek hazır: ${dir.absolutePath}")
            } catch (e: Exception) { gorevHata(gid, e) { yedekle(kok, dosyalarla) } }
        }
    }

    fun yedektenYukle(secilen: File) {
        val gid = gorevAc("Yedek okunuyor…")
        arkaPlan.launch {
            try {
                val dir = listOf(secilen, File(secilen, "SubPlay yedek"), File(secilen, "SubMüzik yedek")).firstOrNull { File(it, "yedek.json").exists() }
                    ?: throw IOException("Seçilen klasörde SubPlay yedeği yok (\"SubPlay yedek\" klasörünü seç)")
                val j = JSONObject(File(dir, "yedek.json").readText())
                val sarkiDir = File(dir, "sarkilar"); val kapakDir = File(dir, "kapaklar")
                val var_ = _tracks.value.map { it.id }.toSet()
                val a = j.optJSONArray("kutuphane") ?: JSONArray()
                val eklenen = ArrayList<Track>()
                for (i in 0 until a.length()) {
                    gorevGuncelle(gid) { it.copy(ad = "Geri yükleniyor (${i + 1}/${a.length()})", ilerleme = (i + 1f) / a.length()) }
                    val o = a.optJSONObject(i) ?: continue
                    val id = o.optString("id"); if (id.isBlank() || id in var_) continue
                    val fn = o.optString("fileName")
                    var hedef: File? = null
                    val kaynak = File(sarkiDir, fn)
                    if (fn.isNotBlank() && kaynak.exists()) {
                        hedef = File(Yollar.muzik, fn).let { if (it.exists() && it.length() != kaynak.length()) File(Yollar.muzik, benzersizAd(kaynak.nameWithoutExtension) + "." + kaynak.extension) else it }
                        if (!hedef.exists()) kaynak.copyTo(hedef)
                    }
                    val cn = o.optString("cover").ifBlank { null }
                    cn?.let { c -> File(kapakDir, c).takeIf { it.exists() }?.let { f -> File(Yollar.kapaklar, c).takeIf { !it.exists() }?.let { f.copyTo(it) } } }
                    eklenen += Track(id, o.optString("title"), o.optString("artist"), hedef?.name ?: "", o.optString("sourceUrl"), o.optLong("addedAt"),
                        cn, o.optString("videoId").ifBlank { null }, o.optString("album").ifBlank { null }, if (o.has("kazanc")) o.optDouble("kazanc").toFloat() else null)
                }
                val pls = j.optJSONArray("listeler") ?: JSONArray()
                synchronized(kilit) {
                    _tracks.value = _tracks.value + eklenen
                    val cur = _playlists.value.toMutableList()
                    for (i in 0 until pls.length()) {
                        val p = runCatching { listeOku(pls.getJSONObject(i)) }.getOrNull() ?: continue
                        p.cover?.let { c -> File(kapakDir, c).takeIf { it.exists() }?.let { f -> File(Yollar.kapaklar, c).takeIf { !it.exists() }?.let { f.copyTo(it) } } }
                        val k = cur.indexOfFirst { it.id == p.id }
                        if (k >= 0) cur[k] = cur[k].let { e -> e.copy(trackIds = e.trackIds + p.trackIds.filterNot { it in e.trackIds }, cover = e.cover ?: p.cover, kaynak = e.kaynak ?: p.kaynak) }
                        else cur += p
                    }
                    _playlists.value = cur
                    sarkilariKaydet(); listeleriKaydet()
                }
                j.optJSONArray("sabit_listeler")?.let { s -> (0 until s.length()).forEach { sabitle(s.getString(it), true) } }
                j.optJSONArray("podcastlar")?.let { f -> arkaPlan.launch { (0 until f.length()).forEach { runCatching { PodcastRepo.aboneOl(f.getString(it)) } } } }
                gorevKapat(gid)
                Bildirim.goster("Geri yükleme tamam: ${eklenen.size} şarkı ve ${pls.length()} liste. Zaten olanlar atlandı.")
            } catch (e: Exception) { gorevHata(gid, e) { yedektenYukle(secilen) } }
        }
    }

    // ================= Sabitlenen ve son açılan listeler =================

    fun sabitler(): List<String> = Ayarlar.sabitListeler.value.split(',').filter { it.isNotBlank() }
    fun sabitle(id: String, acik: Boolean) {
        val l = sabitler().let { if (acik) (it - id) + id else it - id }
        Ayarlar.sabitListeler.value = l.joinToString(",")
    }
    fun sonListeler(): List<String> = Ayarlar.sonListeler.value.split(',').filter { it.isNotBlank() }
    fun listeAcildi(id: String) {
        val l = (listOf(id) + (sonListeler() - id)).take(8)
        Ayarlar.sonListeler.value = l.joinToString(",")
    }

    // ---------------- Yeni çıkanlar ----------------

    private fun yenileriOku(): List<YeniCikan> = runCatching {
        val a = JSONArray(yeniDosya.readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let {
            YeniCikan(it.getString("k"), it.getString("ad"), it.getString("s"), it.optString("kapak").ifBlank { null },
                it.getLong("t"), it.optString("al").ifBlank { null })
        } }
    }.getOrDefault(emptyList())

    private fun takipSanatcilari(): List<String> = _tracks.value.map { anaSanatci(it.artist).trim() }
        .filter { it.isNotBlank() && !it.equals("Unknown", true) && !it.endsWith(" - Topic") }
        .groupingBy { it.lowercase(TR) }.eachCount().entries.sortedByDescending { it.value }.take(40)
        .mapNotNull { e -> _tracks.value.firstOrNull { anaSanatci(it.artist).trim().lowercase(TR) == e.key }?.let { anaSanatci(it.artist).trim() } }

    suspend fun yeniCikanlariBul() = withContext(Dispatchers.IO) {
        val sinir = System.currentTimeMillis() - 30 * 86_400_000L
        val bicim = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        fun nrm(x: String) = x.lowercase(TR).replace(Regex("\\(.*?\\)|\\[.*?]"), "").filter { it.isLetterOrDigit() }
        val kutuphane = _tracks.value.map { nrm(it.title) + "|" + nrm(anaSanatci(it.artist)) }.toHashSet()
        val bulunan = ArrayList<YeniCikan>()
        for (s in takipSanatcilari()) {
            runCatching {
                val js = JSONObject(Ag.metin("https://itunes.apple.com/search?entity=song&limit=15&country=TR&term=" + Ag.enc(s)))
                val a = js.optJSONArray("results") ?: return@runCatching
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    if (!o.optString("artistName").contains(s, ignoreCase = true)) continue
                    val tarih = runCatching { bicim.parse(o.optString("releaseDate"))!!.time }.getOrDefault(0L)
                    if (tarih < sinir || tarih > System.currentTimeMillis() + 86_400_000L) continue
                    val ad = o.optString("trackName"); if (ad.isBlank()) continue
                    val k = nrm(ad) + "|" + nrm(s)
                    if (k in kutuphane || bulunan.any { it.anahtar == k }) continue
                    bulunan += YeniCikan(k, ad, o.optString("artistName"), o.optString("artworkUrl100").replace("100x100", "300x300").ifBlank { null },
                        tarih, o.optString("collectionName").ifBlank { null })
                }
            }
            delay(300)
        }
        val l = bulunan.sortedByDescending { it.tarih }.take(50)
        _yeniCikanlar.value = l
        runCatching {
            guvenliYaz(yeniDosya, JSONArray().apply {
                l.forEach { put(JSONObject().put("k", it.anahtar).put("ad", it.ad).put("s", it.sanatci).put("kapak", it.kapak ?: "").put("t", it.tarih).put("al", it.album ?: "")) }
            }.toString())
        }
    }

    suspend fun yeniCikanVideo(y: YeniCikan): String? = withContext(Dispatchers.IO) { runCatching { aramaIdBul("${y.sanatci} ${y.ad}") }.getOrNull() }

    /** Uygulama açılınca: bağlı listeleri ve yeni çıkanları arada bir yenile. */
    fun acilistaYenile() {
        arkaPlan.launch {
            delay(15_000)
            val son = runCatching { File(Yollar.veri, "son_esitleme").readText().toLong() }.getOrDefault(0L)
            if (System.currentTimeMillis() - son > 3 * 3600_000L) {
                File(Yollar.veri, "son_esitleme").writeText(System.currentTimeMillis().toString())
                _playlists.value.filter { it.kaynak != null }.forEach { listeyiEsitle(it, sessiz = true) }
            }
            if (yeniDosya.lastModified() < System.currentTimeMillis() - 20 * 3600_000L) runCatching { yeniCikanlariBul() }
        }
    }
}

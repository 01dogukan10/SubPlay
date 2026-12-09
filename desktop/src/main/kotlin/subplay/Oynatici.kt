package subplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

enum class Tur { SARKI, ONERI, ONIZLEME, BOLUM }

/** Çalma sırasındaki bir öğe. no: sırada benzersiz (aynı şarkı iki kez olabilir). */
data class Oge(
    val no: Long,
    val tur: Tur,
    val baslik: String,
    val sanatci: String,
    val trackId: String? = null,
    val videoId: String? = null,
    val bolumId: String? = null,
    val kuyrukta: Boolean = false,
) {
    /** İstatistik ve beğeni için kimlik (telefonla aynı). */
    val medyaId: String get() = when (tur) {
        Tur.SARKI -> trackId!!
        Tur.ONERI -> "oneri:$videoId"
        Tur.ONIZLEME -> "yt:$videoId"
        Tur.BOLUM -> PodcastRepo.ON_EK + bolumId
    }
}

object KarisikSira {
    fun dengeli(indices: List<Int>, artistOf: (Int) -> String, rnd: Random = Random, yeniCalindi: (Int) -> Boolean = { false }): IntArray {
        if (indices.size < 2) return indices.toIntArray()
        val groups = indices.groupBy { i -> artistOf(i).trim().lowercase().ifBlank { "#$i" } }
        val placed = ArrayList<Pair<Double, Int>>(indices.size)
        for ((_, group) in groups) {
            val songs = group.shuffled(rnd)
            val step = 1.0 / songs.size
            val offset = rnd.nextDouble() * step
            songs.forEachIndexed { k, idx ->
                val jitter = (rnd.nextDouble() - 0.5) * step * 0.2
                val geri = if (yeniCalindi(idx)) 0.5 + rnd.nextDouble() * 0.5 else 0.0
                placed += (offset + k * step + jitter + geri) to idx
            }
        }
        return placed.sortedBy { it.first }.map { it.second }.toIntArray()
    }
}

object Oynatici {
    private val mpv = Mpv()
    private val mpvKanal = Executors.newSingleThreadExecutor { r -> Thread(r, "mpv").apply { isDaemon = true } }.asCoroutineDispatcher()
    private val alan = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sayac = AtomicLong(1)
    private fun yeniNo() = sayac.getAndIncrement()

    private val _sira = MutableStateFlow<List<Oge>>(emptyList())
    val sira = _sira.asStateFlow()
    private val _indeks = MutableStateFlow(-1)
    val indeks = _indeks.asStateFlow()
    private val _simdi = MutableStateFlow<Oge?>(null)
    val simdi: StateFlow<Oge?> = _simdi.asStateFlow()
    private val _caliyor = MutableStateFlow(false)
    val caliyor = _caliyor.asStateFlow()
    private val _konum = MutableStateFlow(0L)
    val konum = _konum.asStateFlow()
    private val _sure = MutableStateFlow(0L)
    val sure = _sure.asStateFlow()
    private val _yukleniyor = MutableStateFlow(false)
    val yukleniyor = _yukleniyor.asStateFlow()
    val mpvYok = MutableStateFlow(false)
    val radyo = MutableStateFlow(false)
    val uykuBitis = MutableStateFlow<Long?>(null)
    val uykuSarkiSonu = MutableStateFlow(false)
    val oneriAliniyor = MutableStateFlow(false)

    /** Karışık açılmadan önceki sıra (kapatınca geri dönülür). */
    private var duzSira: List<Long>? = null

    // Çalma durumu
    @Volatile private var yuklemeNo = 0L
    @Volatile private var basladi = false
    @Volatile private var yuklemeZamani = 0L
    @Volatile private var gonderildi = 0L
    @Volatile private var bekleyenKonum: Long? = null
    @Volatile private var dinlenenMs = 0L
    @Volatile private var dinlemeBasi = 0L
    @Volatile private var hataSayisi = 0
    private var sonPodcastKayit = 0L
    /** Şarkı kendiliğinden geçtiyse (yumuşak geçişte ses yavaşça açılsın). */
    @Volatile private var otomatikGecti = false
    private var sonSes = -1
    private var sonKuyrukKayit = 0L

    private val kuyrukDosya = File(Yollar.veri, "kuyruk.json")

    // ================= Başlatma / döngü =================

    fun baslat() {
        kuyruguYukle()
        alan.launch(mpvKanal) {
            var sonDeneme = 0L
            while (true) {
                if (!mpv.calisiyor) {
                    if (System.currentTimeMillis() - sonDeneme > 5000) {
                        sonDeneme = System.currentTimeMillis()
                        try {
                            mpv.baslat(Ayarlar.ses.value)
                            mpvYok.value = false
                            efektleriUygula()
                        } catch (e: Exception) {
                            mpvYok.value = Mpv.bul() == null
                            _caliyor.value = false
                        }
                    }
                    delay(300); continue
                }
                runCatching { yokla() }
                delay(250)
            }
        }
        // Kütüphaneden kaldırılan şarkıları sıradan da çıkar (çalan hariç)
        alan.launch {
            Kutuphane.tracks.collect { l ->
                val var_ = l.mapTo(HashSet()) { it.id }
                val sira = _sira.value
                val cur = _simdi.value
                val yeni = sira.filter { it.tur != Tur.SARKI || it.trackId in var_ || it.no == cur?.no }
                if (yeni.size != sira.size) {
                    _sira.value = yeni
                    _indeks.value = cur?.let { c -> yeni.indexOfFirst { it.no == c.no } } ?: -1
                }
            }
        }
        // Ses düzeyi
        alan.launch { Ayarlar.ses.collect { v -> sonSes = v; mpvde { mpv.ayarla("volume", v) } } }
        alan.launch { Ayarlar.dengeleme.collect { mpvde { efektleriUygula() } } }
        // Uyku zamanlayıcısı
        alan.launch {
            while (true) {
                delay(1000)
                val b = uykuBitis.value
                if (b != null && System.currentTimeMillis() >= b) { uykuBitis.value = null; sesiKisarakDuraklat() }
            }
        }
    }

    private suspend fun mpvde(blok: () -> Unit) = withContext(mpvKanal) { if (mpv.calisiyor) runCatching { blok() } }

    fun kapat() {
        kuyruguKaydet()
        simdikiniBitir()
        runCatching { mpv.durdur() }
    }

    private suspend fun yokla() {
        val idle = mpv.alMantik("idle-active") ?: true
        val pos = mpv.alSayi("time-pos")
        val dur = mpv.alSayi("duration")
        val pause = mpv.alMantik("pause") ?: true
        val eof = mpv.alMantik("eof-reached") ?: false
        val oge = _simdi.value

        if (!basladi && oge != null && gonderildi > 0 && !idle && dur != null && !eof) {
            basladi = true; hataSayisi = 0
            _yukleniyor.value = false
            bekleyenKonum?.let { k -> bekleyenKonum = null; if (k > 1000) runCatching { mpv.komut("seek", k / 1000.0, "absolute") } }
        }
        if (basladi) {
            val yeniKonum = ((pos ?: 0.0) * 1000).toLong()
            val fark = yeniKonum - _konum.value
            if (!pause && fark in 1..1500) dinlenenMs += fark
            _konum.value = yeniKonum
            _sure.value = ((dur ?: 0.0) * 1000).toLong()
            _caliyor.value = !pause && !eof
        } else if (oge != null && _yukleniyor.value && idle &&
            ((gonderildi > 0 && System.currentTimeMillis() - gonderildi > 5000) || System.currentTimeMillis() - yuklemeZamani > 60_000)) {
            // Açılamadı
            _yukleniyor.value = false
            hata("Çalınamadı: ${oge.baslik}")
            return
        }

        // Yumuşak geçiş: şarkı sonunda ses yavaşça kısılır, sonrakinin başında yavaşça açılır
        val gecis = Ayarlar.gecisSn.value * 1000L
        if (basladi && oge?.tur == Tur.BOLUM && sonSes != Ayarlar.ses.value) {
            // Podcastte yumuşak geçiş yok: ses hep tam
            sonSes = Ayarlar.ses.value; runCatching { mpv.ayarla("volume", sonSes) }
        } else if (basladi && oge?.tur != Tur.BOLUM) {
            val k = _konum.value; val d = _sure.value
            var f = 1f
            if (gecis > 0 && d > gecis * 3) {
                if (k > d - gecis && Ayarlar.tekrar.value != 2) f = ((d - k).toFloat() / gecis).coerceIn(0.05f, 1f)
                else if (otomatikGecti && k < gecis) f = (k.toFloat() / gecis).coerceIn(0.05f, 1f)
            }
            val hedef = (Ayarlar.ses.value * f).toInt()
            if (hedef != sonSes) { sonSes = hedef; runCatching { mpv.ayarla("volume", hedef) } }
        }

        // Podcast kaldığı yer
        if (oge?.tur == Tur.BOLUM && basladi && System.currentTimeMillis() - sonPodcastKayit > 5000 && !pause) {
            sonPodcastKayit = System.currentTimeMillis()
            PodcastRepo.konumKaydet(oge.bolumId!!, _konum.value, _sure.value)
        }
        if (System.currentTimeMillis() - sonKuyrukKayit > 15_000 && basladi && !pause) { sonKuyrukKayit = System.currentTimeMillis(); kuyruguKaydet() }

        if (basladi && eof) {
            basladi = false
            sonaGeldi()
        }
    }

    private suspend fun hata(mesaj: String) {
        Bildirim.goster(mesaj)
        hataSayisi++
        if (hataSayisi >= 3) { hataSayisi = 0; _caliyor.value = false; return }
        val i = _indeks.value
        if (i < _sira.value.lastIndex) yukle(i + 1, true)
        else _caliyor.value = false
    }

    // ================= Yükleme =================

    /** Öğenin çalınacak adresi (dosya ya da internet). */
    private suspend fun adres(o: Oge): String = withContext(Dispatchers.IO) {
        when (o.tur) {
            Tur.SARKI -> {
                val t = Kutuphane.sarki(o.trackId!!) ?: throw java.io.IOException("Şarkı kütüphanede yok")
                Kutuphane.dosya(t)?.absolutePath ?: Kutuphane.akisAdresi(t)
            }
            Tur.ONERI, Tur.ONIZLEME -> Ytdlp.akisAdresi(o.videoId!!)
            Tur.BOLUM -> {
                val b = PodcastRepo.bolum(o.bolumId!!) ?: throw java.io.IOException("Bölüm bulunamadı")
                PodcastRepo.dosyasi(b)?.absolutePath ?: b.ses
            }
        }
    }

    /** Şu an çalanın dinleme süresini kaydeder. */
    private fun simdikiniBitir() {
        val o = _simdi.value ?: return
        if (!Ayarlar.gizli.value && dinlenenMs > 0) Istatistik.kaydet(o.medyaId, dinlemeBasi, dinlenenMs)
        runCatching { Lastfm.dinlendi(o, dinlemeBasi, dinlenenMs, _sure.value) }
        if (o.tur == Tur.BOLUM && basladi) PodcastRepo.konumKaydet(o.bolumId!!, _konum.value, _sure.value, hemen = true)
        dinlenenMs = 0
    }

    private suspend fun yukle(i: Int, oynat: Boolean, baslangicMs: Long? = null, otomatik: Boolean = false) {
        val l = _sira.value
        if (i !in l.indices) return
        otomatikGecti = otomatik && Ayarlar.gecisSn.value > 0 && l[i].tur != Tur.BOLUM
        if (otomatikGecti) withContext(mpvKanal) { if (mpv.calisiyor) runCatching { mpv.ayarla("volume", (Ayarlar.ses.value * 0.05f).toInt()) } }
        simdikiniBitir()
        val o = l[i]
        val no = ++yuklemeNo
        _indeks.value = i; _simdi.value = o
        _konum.value = 0; _sure.value = 0
        _yukleniyor.value = true; basladi = false; gonderildi = 0L
        dinlemeBasi = System.currentTimeMillis(); dinlenenMs = 0
        yuklemeZamani = System.currentTimeMillis()
        bekleyenKonum = baslangicMs ?: if (o.tur == Tur.BOLUM) PodcastRepo.bolum(o.bolumId!!)?.konumMs?.takeIf { it > 0 } else null
        if (o.tur == Tur.BOLUM) PodcastRepo.yeniGoruldu(PodcastRepo.bolum(o.bolumId!!)?.podcastId ?: "")
        kuyruguKaydet()
        // Önceki şarkı adres aranırken çalmaya devam etmesin
        withContext(mpvKanal) { if (mpv.calisiyor) runCatching { mpv.komut("stop") } }
        val url = try { adres(o) } catch (e: Exception) {
            if (no == yuklemeNo) { _yukleniyor.value = false; hata("${o.baslik}: ${e.message}") }
            return
        }
        if (no != yuklemeNo) return
        withContext(mpvKanal) {
            if (!mpv.calisiyor) return@withContext
            runCatching {
                mpv.ayarla("pause", !oynat)
                mpv.komut("loadfile", url, "replace")
                gonderildi = System.currentTimeMillis()
                mpv.ayarla("speed", if (o.tur == Tur.BOLUM) Ayarlar.podcastHiz.value.toDouble() else 1.0)
                efektleriUygula()
            }
        }
        _caliyor.value = oynat
        siradakiniHazirla()
        akilliDoldurGerekirse()
    }

    /** Sıradaki internetten çalınacaksa adresini şimdiden bul (geçişte bekleme olmasın). */
    private fun siradakiniHazirla() {
        val n = _sira.value.getOrNull(_indeks.value + 1) ?: return
        alan.launch(Dispatchers.IO) {
            runCatching {
                when (n.tur) {
                    Tur.SARKI -> Kutuphane.sarki(n.trackId!!)?.takeIf { Kutuphane.dosya(it) == null }?.let { Kutuphane.akisAdresi(it) }
                    Tur.ONERI, Tur.ONIZLEME -> Ytdlp.akisAdresi(n.videoId!!)
                    else -> null
                }
            }
        }
    }

    private suspend fun sonaGeldi() {
        val i = _indeks.value
        val l = _sira.value
        if (uykuSarkiSonu.value) { uykuSarkiSonu.value = false; simdikiniBitir(); _caliyor.value = false; return }
        when {
            Ayarlar.tekrar.value == 2 -> { simdikiniBitir(); dinlemeBasi = System.currentTimeMillis(); withContext(mpvKanal) { runCatching { mpv.komut("seek", 0, "absolute"); mpv.ayarla("pause", false) } }; basladi = true }
            i < l.lastIndex -> yukle(i + 1, true, otomatik = true)
            Ayarlar.tekrar.value == 1 && l.isNotEmpty() -> yukle(0, true, otomatik = true)
            radyo.value || Ayarlar.akilli.value -> {
                akilliDoldur(true)
                if (_indeks.value < _sira.value.lastIndex) yukle(_indeks.value + 1, true) else { simdikiniBitir(); _caliyor.value = false }
            }
            else -> { simdikiniBitir(); _caliyor.value = false }
        }
    }

    // ================= Kontroller =================

    fun oynatDuraklat() {
        alan.launch {
            if (_simdi.value == null) { if (_sira.value.isNotEmpty()) yukle(0, true); return@launch }
            if (!basladi && !_yukleniyor.value) { yukle(_indeks.value.coerceAtLeast(0), true, _konum.value.takeIf { it > 0 }); return@launch }
            val yeni = !_caliyor.value
            withContext(mpvKanal) {
                if (yeni && mpv.alMantik("eof-reached") == true) runCatching { mpv.komut("seek", 0, "absolute") }
                mpv.ayarla("pause", !yeni)
            }
            _caliyor.value = yeni
            if (!yeni) { kuyruguKaydet(); _simdi.value?.takeIf { it.tur == Tur.BOLUM }?.let { PodcastRepo.konumKaydet(it.bolumId!!, _konum.value, _sure.value, true) } }
        }
    }

    fun duraklat() { if (_caliyor.value) oynatDuraklat() }

    fun sonraki() {
        alan.launch {
            val i = _indeks.value
            if (i < _sira.value.lastIndex) yukle(i + 1, true)
            else if (radyo.value || Ayarlar.akilli.value) { akilliDoldur(true); if (_indeks.value < _sira.value.lastIndex) yukle(_indeks.value + 1, true) }
            else if (_sira.value.isNotEmpty()) yukle(0, true)
        }
    }

    fun onceki() {
        alan.launch {
            val i = _indeks.value
            if (_konum.value > 5000 || i <= 0) git(0)
            else yukle(i - 1, true)
        }
    }

    fun git(ms: Long) {
        _konum.value = ms
        alan.launch { withContext(mpvKanal) { runCatching { mpv.komut("seek", ms / 1000.0, "absolute") } } }
    }

    fun ileriGeri(ms: Long) = git((_konum.value + ms).coerceIn(0, (_sure.value - 1000).coerceAtLeast(0)))

    fun atla(i: Int) { alan.launch { yukle(i, true) } }

    fun sesAyarla(v: Int) { Ayarlar.ses.value = v.coerceIn(0, 100) }

    fun podcastHiz(h: Float) {
        Ayarlar.podcastHiz.value = h
        alan.launch { if (_simdi.value?.tur == Tur.BOLUM) mpvde { mpv.ayarla("speed", h.toDouble()) } }
    }

    private suspend fun sesiKisarakDuraklat() {
        val bas = Ayarlar.ses.value
        for (k in 1..20) { mpvde { mpv.ayarla("volume", bas * (20 - k) / 20) }; delay(150) }
        withContext(mpvKanal) { runCatching { mpv.ayarla("pause", true) } }
        _caliyor.value = false
        mpvde { mpv.ayarla("volume", bas) }
        kuyruguKaydet()
    }

    fun uykuAyarla(dk: Int?) {
        uykuSarkiSonu.value = false
        uykuBitis.value = dk?.let { System.currentTimeMillis() + it * 60_000L }
    }

    fun uykuSarkiSonundaAyarla() { uykuBitis.value = null; uykuSarkiSonu.value = true }

    // ================= Efektler (ekolayzır + ses dengeleme) =================

    val EQ_FREKANS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val EQ_PROFILLER: Map<String, List<Int>> = linkedMapOf(
        "Düz" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        "Bas güçlendirme" to listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
        "Tiz güçlendirme" to listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6),
        "Vokal" to listOf(-2, -2, -1, 1, 3, 4, 3, 1, 0, -1),
        "Pop" to listOf(-1, 1, 3, 4, 3, 0, -1, -1, 1, 2),
        "Rock" to listOf(4, 3, 2, 0, -1, -1, 1, 3, 4, 4),
        "Elektronik" to listOf(5, 4, 1, 0, -2, 1, 0, 1, 4, 5),
        "Klasik" to listOf(4, 3, 2, 1, 0, 0, 0, 2, 3, 4),
        "Akustik" to listOf(3, 3, 2, 1, 1, 1, 2, 2, 3, 2),
        "Hip-hop" to listOf(5, 4, 1, 3, -1, -1, 1, -1, 2, 3),
    )

    fun eqBantlari(): List<Int> = Ayarlar.eqBantlar.value.split(',').map { it.trim().toIntOrNull() ?: 0 }.let { l -> List(10) { l.getOrElse(it) { 0 } } }

    fun eqAyarla(acik: Boolean, bantlar: List<Int>, profil: String) {
        Ayarlar.eqAcik.value = acik
        Ayarlar.eqBantlar.value = bantlar.joinToString(",")
        Ayarlar.eqProfil.value = profil
        alan.launch { withContext(mpvKanal) { if (mpv.calisiyor) runCatching { efektleriUygula() } } }
    }

    /** mpv kanalında çağrılmalı. */
    private fun efektleriUygula() {
        val parcalar = ArrayList<String>()
        if (Ayarlar.eqAcik.value) eqBantlari().forEachIndexed { i, g ->
            if (g != 0) parcalar += "equalizer=f=${EQ_FREKANS[i]}:t=o:w=1:g=$g"
        }
        val o = _simdi.value
        // Ses dengeleme: yüksek ve kısık şarkılar aynı seviyede (çalarken ölçülür)
        if (Ayarlar.dengeleme.value) parcalar += "dynaudnorm=f=300:g=15:p=0.9:m=8"
        else {
            val kazanc = if (o?.tur == Tur.SARKI) Kutuphane.sarki(o.trackId!!)?.kazancDb else null
            if (kazanc != null && kazanc != 0f) parcalar += "volume=${"%.1f".format(java.util.Locale.US, kazanc)}dB"
        }
        val af = if (parcalar.isEmpty()) "" else "lavfi=[${parcalar.joinToString(",")}]"
        runCatching { mpv.ayarla("af", af) }
    }

    // ================= Sıra =================

    fun sarkiOgesi(t: Track, kuyrukta: Boolean = false) = Oge(yeniNo(), Tur.SARKI, t.title, t.artist, trackId = t.id, videoId = t.videoId, kuyrukta = kuyrukta)
    fun oneriOgesi(o: Oneri) = Oge(yeniNo(), Tur.ONERI, o.title, o.artist, videoId = o.videoId)
    fun onizlemeOgesi(r: AramaSonucu): Oge {
        val (ad, s) = Kutuphane.ytAdSanatci(r.title, r.channel)
        return Oge(yeniNo(), Tur.ONIZLEME, ad, s, videoId = r.id)
    }
    fun bolumOgesi(b: Bolum) = Oge(yeniNo(), Tur.BOLUM, b.baslik, PodcastRepo.podcast(b.podcastId)?.ad ?: "Podcast", bolumId = b.id)

    /** Yakında çalınan (son 50) şarkılar karışık sırada geriye itilir. */
    private fun karistir(l: List<Oge>): List<Oge> {
        if (l.size < 2) return l
        val son = Istatistik.sonCalinanlar(50).toSet()
        val idx = KarisikSira.dengeli(l.indices.toList(), { l[it].sanatci }, yeniCalindi = { l[it].trackId in son })
        return idx.map { l[it] }
    }

    /** Yeni sıra başlatır. baslangic = -1: karışıksa rastgele, değilse ilk. */
    fun cal(ogeler: List<Oge>, baslangic: Int = 0, karisik: Boolean? = null) {
        if (ogeler.isEmpty()) return
        radyo.value = false
        karisik?.let { Ayarlar.karisik.value = it }
        alan.launch {
            var l = ogeler
            var bas = baslangic
            duzSira = null
            if (Ayarlar.karisik.value && l.size > 1) {
                duzSira = l.map { it.no }
                val ilk = if (bas in l.indices) l[bas] else null
                val geri = karistir(if (ilk != null) l - ilk else l)
                l = if (ilk != null) listOf(ilk) + geri else geri
                bas = 0
            }
            _sira.value = l
            yukle(bas.coerceIn(0, l.lastIndex), true)
            if (Ayarlar.akilli.value) akilliDoldur(false)
        }
    }

    fun sarkilariCal(liste: List<Track>, baslangicId: String? = null, karisik: Boolean? = null) {
        val ogeler = liste.map { sarkiOgesi(it) }
        val i = baslangicId?.let { id -> liste.indexOfFirst { it.id == id } } ?: if (karisik == true) -1 else 0
        cal(ogeler, if (i == -1 && karisik == true) Random.nextInt(ogeler.size) else i.coerceAtLeast(0), karisik)
    }

    /** Sıraya ekle (hemenSonra: şu andan hemen sonra; değilse daha önce eklenenlerin arkasına). */
    fun siraya(ogeler: List<Oge>, hemenSonra: Boolean) {
        if (ogeler.isEmpty()) return
        val l = _sira.value.toMutableList()
        if (l.isEmpty() || _indeks.value < 0) { cal(ogeler.map { it.copy(kuyrukta = false) }); return }
        var at = _indeks.value + 1
        if (!hemenSonra) while (at < l.size && l[at].kuyrukta) at++
        l.addAll(at, ogeler.map { it.copy(kuyrukta = true) })
        _sira.value = l
        duzSira = duzSira?.let { d -> d + ogeler.map { it.no } }
        kuyruguKaydet()
        Bildirim.goster(if (ogeler.size == 1) "Sıraya eklendi: ${ogeler[0].baslik}" else "${ogeler.size} şarkı sıraya eklendi")
    }

    fun siradanCikar(no: Long) {
        val l = _sira.value
        val i = l.indexOfFirst { it.no == no }
        if (i < 0) return
        if (i == _indeks.value) {
            // Çalanı çıkarıyorsan sıradakine geç
            val yeni = l - l[i]
            _sira.value = yeni
            if (yeni.isEmpty()) { temizle(); return }
            alan.launch { yukle(i.coerceAtMost(yeni.lastIndex), _caliyor.value) }
        } else {
            _sira.value = l - l[i]
            if (i < _indeks.value) _indeks.value = _indeks.value - 1
        }
        kuyruguKaydet()
    }

    fun tasi(from: Int, to: Int) {
        val l = _sira.value.toMutableList()
        if (from !in l.indices || to !in l.indices || from == to) return
        val cur = l.getOrNull(_indeks.value)
        l.add(to, l.removeAt(from))
        _sira.value = l
        _indeks.value = l.indexOf(cur)
        kuyruguKaydet()
    }

    fun temizle() {
        val cur = _simdi.value
        if (cur == null || _sira.value.isEmpty()) {
            _sira.value = emptyList(); _indeks.value = -1; _simdi.value = null
        } else {
            _sira.value = listOf(cur); _indeks.value = 0
        }
        duzSira = null
        kuyruguKaydet()
    }

    fun karisikAyarla(acik: Boolean) {
        Ayarlar.karisik.value = acik
        val l = _sira.value
        val i = _indeks.value
        if (l.size < 2 || i < 0) return
        val cur = l[i]
        if (acik) {
            duzSira = l.map { it.no }
            val once = l.subList(0, i + 1)
            val sonra = karistir(l.subList(i + 1, l.size).toList())
            _sira.value = once + sonra
        } else {
            val d = duzSira ?: return
            val sirala = d.withIndex().associate { it.value to it.index }
            val bilinen = l.filter { it.no in sirala }.sortedBy { sirala[it.no] }
            val yeni = bilinen + l.filter { it.no !in sirala }
            _sira.value = yeni
            _indeks.value = yeni.indexOf(cur)
            duzSira = null
        }
        kuyruguKaydet()
    }

    /** Eşitlemede kimliği değişen şarkıları sırada da güncelle. */
    fun kimlikleriDegistir(esle: Map<String, String>) {
        if (esle.isEmpty()) return
        _sira.value = _sira.value.map { o -> o.trackId?.let { esle[it] }?.let { o.copy(trackId = it) } ?: o }
        _simdi.value = _simdi.value?.let { o -> o.trackId?.let { esle[it] }?.let { o.copy(trackId = it) } ?: o }
        kuyruguKaydet()
    }

    fun tekrarDegistir() { Ayarlar.tekrar.value = (Ayarlar.tekrar.value + 1) % 3 }

    // ================= Akıllı karıştırma ve radyo =================

    private var doldurIsi: Job? = null

    fun akilliAyarla(acik: Boolean) {
        Ayarlar.akilli.value = acik
        if (acik) {
            if (!Ayarlar.karisik.value) karisikAyarla(true)
            alan.launch { akilliDoldur(false) }
        } else {
            // Henüz çalınmamış önerileri çıkar
            val i = _indeks.value
            _sira.value = _sira.value.filterIndexed { k, o -> o.tur != Tur.ONERI || k <= i }
            kuyruguKaydet()
        }
    }

    private fun akilliDoldurGerekirse() {
        if (!(radyo.value || Ayarlar.akilli.value)) return
        val i = _indeks.value
        val ileride = _sira.value.drop(i + 1)
        val az = if (radyo.value) ileride.size < 5 else ileride.count { it.tur == Tur.ONERI } < 2
        if (az && doldurIsi?.isActive != true) doldurIsi = alan.launch { akilliDoldur(false) }
    }

    /** Akıllı karıştırma: yaklaşan şarkıların arasına öneriler serpiştirir. Radyo: sona öneri ekler. */
    private suspend fun akilliDoldur(sonaEkle: Boolean) {
        val cur = _simdi.value ?: _sira.value.lastOrNull() ?: return
        oneriAliniyor.value = true
        try {
            val haric = _sira.value.mapNotNull { it.videoId }.toSet()
            val t = cur.trackId?.let { Kutuphane.sarki(it) }
            val oneriler = Kutuphane.oneriler(cur.videoId, t, if (radyo.value) 15 else 6, haric)
            if (oneriler.isEmpty()) return
            val ogeler = oneriler.map { oneriOgesi(it) }
            val l = _sira.value.toMutableList()
            val i = _indeks.value
            if (radyo.value || sonaEkle) {
                l.addAll(ogeler)
            } else {
                // Her 2 şarkıdan sonra bir öneri
                var at = i + 2
                for (o in ogeler) {
                    if (at > l.size) { l.add(o) } else l.add(at, o)
                    at += 3
                }
            }
            _sira.value = l
            kuyruguKaydet()
        } catch (_: Exception) {
        } finally { oneriAliniyor.value = false }
    }

    /** Bir şarkıdan radyo başlatır (benzer şarkılardan sonsuz sıra). */
    fun radyoBaslat(o: Oge) {
        alan.launch {
            radyo.value = false
            _sira.value = listOf(o.copy(no = yeniNo(), kuyrukta = false))
            duzSira = null
            yukle(0, true)
            radyo.value = true
            akilliDoldur(true)
            Bildirim.goster("Radyo: ${o.baslik}")
        }
    }

    fun radyoKapat() { radyo.value = false }

    /** Çalan öneriyi / önizlemeyi kütüphaneye ekler (oge güncellenir). */
    fun kutuphaneyeEkle(o: Oge, indir: Boolean): String? {
        val vid = o.videoId ?: return o.trackId
        val id = Kutuphane.oneriyiEkle(Oneri(vid, o.baslik, o.sanatci))
        if (indir) Kutuphane.sarki(id)?.let(Kutuphane::sarkiyiIndir)
        // Sıradaki öğeyi kütüphane şarkısına çevir
        _sira.value = _sira.value.map { if (it.no == o.no) it.copy(tur = Tur.SARKI, trackId = id) else it }
        if (_simdi.value?.no == o.no) _simdi.value = _sira.value.getOrNull(_indeks.value)
        return id
    }

    /** Çalanı beğen / vazgeç. */
    fun begen(o: Oge? = _simdi.value): Boolean? {
        o ?: return null
        if (o.tur == Tur.BOLUM) return null
        val id = if (o.tur == Tur.SARKI) o.trackId!! else kutuphaneyeEkle(o, false) ?: return null
        return Kutuphane.begen(id)
    }

    // ================= Sırayı kaydet / yükle =================

    fun kuyruguKaydet() {
        val l = _sira.value
        val a = JSONArray()
        l.forEach { o ->
            a.put(JSONObject().put("tur", o.tur.name).put("b", o.baslik).put("s", o.sanatci)
                .put("t", o.trackId ?: "").put("v", o.videoId ?: "").put("p", o.bolumId ?: "").put("k", o.kuyrukta))
        }
        val j = JSONObject().put("sira", a).put("i", _indeks.value).put("konum", _konum.value)
            .put("duz", duzSira?.let { d -> JSONArray(d.mapNotNull { n -> l.indexOfFirst { it.no == n }.takeIf { it >= 0 } }) })
            .put("radyo", radyo.value)
        runCatching { guvenliYaz(kuyrukDosya, j.toString()) }
    }

    private fun kuyruguYukle() {
        runCatching {
            val j = JSONObject(kuyrukDosya.readText())
            val a = j.getJSONArray("sira")
            val l = (0 until a.length()).mapNotNull { k ->
                val o = a.getJSONObject(k)
                val tur = runCatching { Tur.valueOf(o.getString("tur")) }.getOrNull() ?: return@mapNotNull null
                val t = o.optString("t").ifBlank { null }; val v = o.optString("v").ifBlank { null }; val p = o.optString("p").ifBlank { null }
                when (tur) {
                    Tur.SARKI -> Kutuphane.sarki(t ?: return@mapNotNull null)?.let { sarkiOgesi(it, o.optBoolean("k")) }
                    Tur.BOLUM -> PodcastRepo.bolum(p ?: return@mapNotNull null)?.let { bolumOgesi(it) }
                    else -> if (v == null) null else Oge(yeniNo(), tur, o.optString("b"), o.optString("s"), videoId = v, kuyrukta = o.optBoolean("k"))
                }
            }
            if (l.isEmpty()) return
            _sira.value = l
            val i = j.optInt("i", 0).coerceIn(0, l.lastIndex)
            _indeks.value = i
            _simdi.value = l[i]
            _konum.value = j.optLong("konum")
            duzSira = j.optJSONArray("duz")?.let { d -> (0 until d.length()).mapNotNull { l.getOrNull(d.optInt(it))?.no } }
            radyo.value = j.optBoolean("radyo")
        }
    }
}

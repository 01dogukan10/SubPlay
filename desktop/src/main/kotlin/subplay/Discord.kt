package subplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.util.UUID
import java.util.concurrent.Executors

/** Discord'da "SubPlay dinliyor" durumu (Discord masaüstü uygulamasının yerel IPC'si üzerinden). */
object Discord {
    /** Discord Developer Portal'daki "SubPlay" uygulamasının Application ID'si. */
    const val UYGULAMA_ID = ""
    /** Testlerde ortam değişkeniyle de verilebilir. */
    val kimlik: String get() = UYGULAMA_ID.ifBlank { System.getenv("SUBPLAY_DISCORD_ID").orEmpty() }
    private const val IKON = "https://raw.githubusercontent.com/01dogukan10/SubPlay/main/desktop/src/main/resources/ikon.png"

    private interface Kanal { fun yaz(b: ByteArray); fun oku(n: Int): ByteArray; fun kapat() }

    private class UnixKanal(yol: String) : Kanal {
        private val c = SocketChannel.open(StandardProtocolFamily.UNIX).apply { connect(UnixDomainSocketAddress.of(yol)) }
        override fun yaz(b: ByteArray) { val bb = ByteBuffer.wrap(b); while (bb.hasRemaining()) c.write(bb) }
        override fun oku(n: Int): ByteArray {
            val bb = ByteBuffer.allocate(n)
            while (bb.hasRemaining()) if (c.read(bb) < 0) throw java.io.EOFException()
            return bb.array()
        }
        override fun kapat() { runCatching { c.close() } }
    }

    /** Windows'ta isimli boru. Okuma ve yazma aynı iş parçacığında sırayla yapılır (boru eşzamanlı). */
    private class BoruKanal(yol: String) : Kanal {
        private val f = RandomAccessFile(yol, "rw")
        override fun yaz(b: ByteArray) = f.write(b)
        override fun oku(n: Int): ByteArray = ByteArray(n).also { f.readFully(it) }
        override fun kapat() { runCatching { f.close() } }
    }

    private val is_ = Executors.newSingleThreadExecutor { r -> Thread(r, "discord").apply { isDaemon = true } }.asCoroutineDispatcher()
    private val alan = CoroutineScope(SupervisorJob() + is_)
    private var kanal: Kanal? = null
    private var sonDeneme = 0L
    private var gonderilen: String? = null
    private var gonderilenBaslangic = 0L

    private fun adaylar(): List<String> {
        if (Sistem.windows) return (0..9).map { "\\\\.\\pipe\\discord-ipc-$it" }
        val kokler = listOfNotNull(System.getenv("XDG_RUNTIME_DIR"), System.getenv("TMPDIR"), "/tmp").distinct()
        val alt = listOf("", "app/com.discordapp.Discord/", "app/com.discordapp.DiscordCanary/", "snap.discord/",
            "app/dev.vencord.Vesktop/", ".flatpak/dev.vencord.Vesktop/xdg-run/")
        return kokler.flatMap { k -> alt.flatMap { a -> (0..9).map { "$k/$a" + "discord-ipc-$it" } } }
    }

    private fun cerceve(op: Int, j: JSONObject): ByteArray {
        val veri = j.toString().toByteArray()
        return ByteBuffer.allocate(8 + veri.size).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(veri.size).put(veri).array()
    }

    private fun cevapOku(k: Kanal): JSONObject {
        val bas = ByteBuffer.wrap(k.oku(8)).order(ByteOrder.LITTLE_ENDIAN)
        bas.int
        val n = bas.int
        require(n in 0..1_000_000)
        return JSONObject(String(k.oku(n)))
    }

    private fun baglan(): Kanal? {
        kanal?.let { return it }
        if (kimlik.isBlank()) return null
        val simdi = System.currentTimeMillis()
        if (simdi - sonDeneme < 15_000) return null
        sonDeneme = simdi
        for (yol in adaylar()) {
            if (!Sistem.windows && !File(yol).exists()) continue
            val k = runCatching { if (Sistem.windows) BoruKanal(yol) else UnixKanal(yol) }.getOrNull() ?: continue
            val tamam = runCatching {
                k.yaz(cerceve(0, JSONObject().put("v", 1).put("client_id", kimlik)))
                cevapOku(k).optString("evt") == "READY"
            }.getOrDefault(false)
            if (tamam) { kanal = k; gonderilen = null; return k }
            k.kapat()
        }
        return null
    }

    private fun gonder(etkinlik: JSONObject?) {
        val k = baglan() ?: return
        val args = JSONObject().put("pid", ProcessHandle.current().pid())
        if (etkinlik != null) args.put("activity", etkinlik)
        val ok = runCatching {
            k.yaz(cerceve(1, JSONObject().put("cmd", "SET_ACTIVITY").put("args", args).put("nonce", UUID.randomUUID().toString())))
            cevapOku(k)
        }.isSuccess
        if (!ok) { k.kapat(); kanal = null; gonderilen = null }
    }

    private fun kapakAdresi(o: Oge): String = when (o.tur) {
        Tur.SARKI -> (o.videoId ?: Kutuphane.sarki(o.trackId!!)?.videoId)?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
        Tur.ONERI, Tur.ONIZLEME -> "https://i.ytimg.com/vi/${o.videoId}/hqdefault.jpg"
        Tur.BOLUM -> PodcastRepo.bolum(o.bolumId!!)?.let { b -> b.kapak ?: PodcastRepo.podcast(b.podcastId)?.kapak }
    }?.takeIf { it.startsWith("https://") } ?: IKON

    private fun metin(s: String, yedek: String) = s.trim().ifBlank { yedek }.let { if (it.length < 2) "$it " else it }.take(128)

    private fun etkinlik(o: Oge, baslangic: Long, sureMs: Long): JSONObject {
        val e = JSONObject().put("type", 2)
            .put("details", metin(o.baslik, "SubPlay"))
            .put("state", metin(o.sanatci, if (o.tur == Tur.BOLUM) "Podcast" else "SubPlay"))
        val zaman = JSONObject().put("start", baslangic)
        if (sureMs > 0) zaman.put("end", baslangic + sureMs)
        e.put("timestamps", zaman)
        val album = o.trackId?.let { Kutuphane.sarki(it)?.album }
        e.put("assets", JSONObject().put("large_image", kapakAdresi(o)).put("large_text", metin(album ?: o.baslik, "SubPlay"))
            .put("small_image", IKON).put("small_text", "SubPlay"))
        val vid = o.videoId ?: o.trackId?.let { Kutuphane.sarki(it)?.videoId }
        if (vid != null && o.tur != Tur.BOLUM)
            e.put("buttons", JSONArray().put(JSONObject().put("label", "YouTube'da dinle").put("url", "https://www.youtube.com/watch?v=$vid")))
        return e
    }

    private suspend fun guncelle() {
        if (!Ayarlar.discord.value) {
            if (gonderilen != null && gonderilen != "") { gonder(null); gonderilen = "" }
            return
        }
        val o = Oynatici.simdi.value
        if (o == null || !Oynatici.caliyor.value) {
            if (gonderilen != "") { gonder(null); if (kanal != null) gonderilen = "" }
            return
        }
        val baslangic = System.currentTimeMillis() - Oynatici.konum.value
        val anahtar = "${o.no}|${Oynatici.sure.value}"
        if (anahtar == gonderilen && kotlin.math.abs(baslangic - gonderilenBaslangic) < 4000) return
        gonder(etkinlik(o, baslangic, Oynatici.sure.value))
        if (kanal != null) { gonderilen = anahtar; gonderilenBaslangic = baslangic }
    }

    fun baslat() {
        if (kimlik.isBlank()) return
        // Discord dakikada sınırlı sayıda güncelleme kabul ediyor: değişiklikleri biriktirip 2 sn'de bir gönder
        alan.launch {
            while (true) {
                runCatching { guncelle() }
                delay(2000)
            }
        }
    }

    fun durdur() { runCatching { kanal?.kapat() }; kanal = null }
}

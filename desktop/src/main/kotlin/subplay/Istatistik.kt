package subplay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class Dinleme(val trackId: String, val zaman: Long, val ms: Long)
data class SarkiSayisi(val track: Track, val kez: Int, val ms: Long)
data class SanatciSayisi(val ad: String, val kez: Int, val ms: Long)
data class Ozet(
    val toplamMs: Long, val dinlemeSayisi: Int, val farkliSarki: Int,
    val enCokSarkilar: List<SarkiSayisi>, val enCokSanatcilar: List<SanatciSayisi>,
    val gunlukDk: List<Pair<Long, Int>>,
)

/** Dinleme geçmişi (dinleme.jsonl). En az 30 sn dinlenenler sayılır. Telefonla aynı biçim. */
object Istatistik {
    const val SAYILMA_MS = 30_000L
    private val dosya = File(Yollar.veri, "dinleme.jsonl")
    private val kilit = Any()
    private val olaylar: MutableList<Dinleme> = runCatching {
        dosya.readLines().mapNotNull { l ->
            runCatching { JSONObject(l).let { Dinleme(it.getString("id"), it.getLong("t"), it.getLong("ms")) } }.getOrNull()
        }.toMutableList()
    }.getOrDefault(mutableListOf())

    private val _surum = MutableStateFlow(0)
    val surum = _surum.asStateFlow()

    private fun satir(d: Dinleme) = JSONObject().put("id", d.trackId).put("t", d.zaman).put("ms", d.ms).toString()

    fun kaydet(trackId: String, zaman: Long, ms: Long) {
        if (ms < SAYILMA_MS) return
        synchronized(kilit) {
            val d = Dinleme(trackId, zaman, ms)
            olaylar += d
            runCatching { dosya.appendText(satir(d) + "\n") }
        }
        _surum.value++
    }

    fun hepsi(): List<Dinleme> = synchronized(kilit) { olaylar.toList() }

    /** Eşitlemeden gelenleri ekler (aynı şarkı + aynı zaman bir kez). Kimlik değişikliklerini uygular. */
    fun birlestir(gelen: List<Dinleme>, kimlikEsle: Map<String, String> = emptyMap()) {
        synchronized(kilit) {
            val l = (olaylar + gelen).map { d -> kimlikEsle[d.trackId]?.let { d.copy(trackId = it) } ?: d }
                .distinctBy { it.trackId + "|" + it.zaman }.sortedBy { it.zaman }
            if (l.size == olaylar.size && kimlikEsle.isEmpty()) return
            olaylar.clear(); olaylar.addAll(l)
            runCatching { guvenliYaz(dosya, l.joinToString("") { satir(it) + "\n" }) }
        }
        _surum.value++
    }

    fun dinlemeSayilari(): Map<String, Int> = hepsi().groupingBy { it.trackId }.eachCount()

    fun sonCalinanlar(limit: Int = 30): List<String> =
        hepsi().asReversed().asSequence().map { it.trackId }.filter { !it.startsWith("oneri:") && !it.startsWith("pod:") }
            .distinct().take(limit).toList()

    fun sonDinleme(): Map<String, Long> = hepsi().groupBy { it.trackId }.mapValues { (_, l) -> l.maxOf { it.zaman } }

    fun enCokDinlenen(lib: List<Track>, limit: Int = 50): List<Track> {
        val say = dinlemeSayilari()
        return lib.filter { (say[it.id] ?: 0) > 0 }.sortedByDescending { say[it.id] ?: 0 }.take(limit)
    }

    fun sonEklenen(lib: List<Track>, limit: Int = 50) = lib.sortedByDescending { it.addedAt }.take(limit)

    fun unutulan(lib: List<Track>, limit: Int = 50): List<Track> {
        val son = sonDinleme()
        val hafta = System.currentTimeMillis() - 7 * 86_400_000L
        return lib.filter { it.addedAt < hafta }.sortedBy { son[it.id] ?: 0L }.take(limit)
    }

    /** gun = 0 -> tüm zamanlar */
    fun ozet(lib: List<Track>, gun: Int): Ozet {
        val simdi = System.currentTimeMillis()
        val bas = if (gun > 0) simdi - gun * 86_400_000L else 0L
        val l = hepsi().filter { it.zaman >= bas }
        val byId = lib.associateBy { it.id }
        val sarkilar = l.groupBy { it.trackId }.mapNotNull { (id, ev) ->
            byId[id]?.let { SarkiSayisi(it, ev.size, ev.sumOf { e -> e.ms }) }
        }.sortedWith(compareByDescending<SarkiSayisi> { it.kez }.thenByDescending { it.ms })
        val sanatcilar = l.mapNotNull { e -> byId[e.trackId]?.let { it.artist.ifBlank { null }?.let { a -> a to e } } }
            .groupBy({ it.first }, { it.second })
            .map { (a, ev) -> SanatciSayisi(a, ev.size, ev.sumOf { it.ms }) }
            .sortedWith(compareByDescending<SanatciSayisi> { it.ms }.thenByDescending { it.kez })
        val gunSayisi = if (gun in 1..31) gun else 0
        val gunluk = if (gunSayisi > 0) {
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }
            val bugun = cal.timeInMillis
            (gunSayisi - 1 downTo 0).map { k ->
                val g = bugun - k * 86_400_000L
                g to (l.filter { it.zaman in g until g + 86_400_000L }.sumOf { it.ms } / 60_000L).toInt()
            }
        } else emptyList()
        return Ozet(l.sumOf { it.ms }, l.size, l.map { it.trackId }.distinct().size, sarkilar.take(10), sanatcilar.take(10), gunluk)
    }

    data class YillikOzet(val yil: Int, val dakika: Long, val dinleme: Int, val sarkilar: List<SarkiSayisi>, val sanatcilar: List<SanatciSayisi>, val enAy: String?)

    fun yillikOzet(lib: List<Track>, yil: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)): YillikOzet {
        val c = java.util.Calendar.getInstance()
        c.set(yil, 0, 1, 0, 0, 0); val bas = c.timeInMillis
        c.set(yil + 1, 0, 1, 0, 0, 0); val son = c.timeInMillis
        val l = hepsi().filter { it.zaman in bas until son }
        val byId = lib.associateBy { it.id }
        val sarkilar = l.groupBy { it.trackId }.mapNotNull { (id, ev) -> byId[id]?.let { SarkiSayisi(it, ev.size, ev.sumOf { e -> e.ms }) } }
            .sortedWith(compareByDescending<SarkiSayisi> { it.kez }.thenByDescending { it.ms }).take(5)
        val sanatcilar = l.mapNotNull { e -> byId[e.trackId]?.let { anaSanatci(it.artist).ifBlank { null }?.let { a -> a to e } } }
            .groupBy({ it.first }, { it.second }).map { (a, ev) -> SanatciSayisi(a, ev.size, ev.sumOf { it.ms }) }
            .sortedByDescending { it.ms }.take(5)
        val aylar = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
        val enAy = l.groupBy { java.util.Calendar.getInstance().apply { timeInMillis = it.zaman }.get(java.util.Calendar.MONTH) }
            .maxByOrNull { (_, ev) -> ev.sumOf { it.ms } }?.key?.let { aylar[it] }
        return YillikOzet(yil, l.sumOf { it.ms } / 60_000, l.size, sarkilar, sanatcilar, enAy)
    }
}

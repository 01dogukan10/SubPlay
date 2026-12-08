package subplay

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Şarkı sözleri. satirlar boş değilse zamanlı sözlerdir. */
data class SozBilgi(
    val satirlar: List<Pair<Long, String>>,
    val duz: String?,
    val enstrumantal: Boolean = false,
    val sureSn: Double = 0.0,
) {
    val zamanli get() = satirlar.isNotEmpty()
    val bos get() = satirlar.isEmpty() && duz.isNullOrBlank() && !enstrumantal
}

/** LRCLIB (ücretsiz, anahtarsız); sonuçlar diskte saklanır. */
object Sozler {
    private val kaydirmaDosya = File(Yollar.sozler, "kaydirma.json")
    private val kaydirmalar: JSONObject = runCatching { JSONObject(kaydirmaDosya.readText()) }.getOrDefault(JSONObject())

    fun sil(id: String) { File(Yollar.sozler, "$id.json").delete() }

    /** Şarkıya özel söz kaydırması (ms; + sözleri geç gösterir). */
    fun kaydirma(id: String): Long = synchronized(kaydirmalar) { kaydirmalar.optLong(id, 0L) }
    fun kaydirmaAyarla(id: String, ms: Long) = synchronized(kaydirmalar) {
        if (ms == 0L) kaydirmalar.remove(id) else kaydirmalar.put(id, ms)
        runCatching { guvenliYaz(kaydirmaDosya, kaydirmalar.toString()) }
    }

    fun getir(anahtar: String, baslik: String, sanatci: String, sureSn: Int): SozBilgi {
        val cache = File(Yollar.sozler, "${dosyaAdi(anahtar)}.json")
        if (cache.exists()) runCatching { return coz(JSONObject(cache.readText())) }
        val sonuc = ara(baslik, sanatci, sureSn)
        runCatching { cache.writeText((sonuc ?: JSONObject().put("yok", true)).toString()) }
        return sonuc?.let(::coz) ?: SozBilgi(emptyList(), null)
    }

    private fun ara(baslik0: String, sanatci0: String, sureSn: Int): JSONObject? {
        val baslik = baslik0.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").trim().ifBlank { baslik0 }
        val sanatci = sanatci0.substringBefore(',').substringBefore('&').trim()
        val denemeler = buildList {
            if (sanatci.isNotBlank()) add("https://lrclib.net/api/search?track_name=${Ag.enc(baslik)}&artist_name=${Ag.enc(sanatci)}")
            add("https://lrclib.net/api/search?q=${Ag.enc("$sanatci $baslik".trim())}")
        }
        for (url in denemeler) {
            val arr = runCatching { JSONArray(Ag.metin(url, "SubPlay (https://github.com/01dogukan10/SubPlay)")) }.getOrNull() ?: continue
            val adaylar = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            if (adaylar.isEmpty()) continue
            fun fark(o: JSONObject) = if (sureSn > 0) kotlin.math.abs(o.optDouble("duration", 0.0) - sureSn) else 0.0
            fun zamanli(o: JSONObject) = !o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotBlank()
            val secilen = adaylar.sortedWith(
                compareBy<JSONObject> { if (zamanli(it) && fark(it) <= 3.0) 0 else if (zamanli(it)) 1 else 2 }.thenBy { fark(it) }
            ).first()
            if (sureSn > 0 && kotlin.math.abs(secilen.optDouble("duration", sureSn.toDouble()) - sureSn) > 20) continue
            return secilen
        }
        return null
    }

    private fun coz(o: JSONObject): SozBilgi {
        if (o.optBoolean("yok")) return SozBilgi(emptyList(), null)
        val synced = if (o.isNull("syncedLyrics")) "" else o.optString("syncedLyrics")
        val plain = if (o.isNull("plainLyrics")) null else o.optString("plainLyrics").ifBlank { null }
        return SozBilgi(lrc(synced), plain, o.optBoolean("instrumental"), o.optDouble("duration", 0.0))
    }

    fun lrc(s: String): List<Pair<Long, String>> {
        val re = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]")
        val out = ArrayList<Pair<Long, String>>()
        s.lines().forEach { line ->
            val stamps = re.findAll(line).toList()
            if (stamps.isEmpty()) return@forEach
            val text = line.substring(stamps.last().range.last + 1).trim()
            stamps.forEach { m ->
                val mm = m.groupValues[1].toLong(); val ss = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                out += (mm * 60_000 + ss * 1000 + ms) to text
            }
        }
        return out.sortedBy { it.first }
    }
}

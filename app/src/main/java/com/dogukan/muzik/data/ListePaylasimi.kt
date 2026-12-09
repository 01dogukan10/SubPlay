package com.dogukan.muzik.data

/** Listeyi bağlantıyla paylaşma (bilgisayarla aynı biçim). */
object ListePaylasimi {
    /** Açılmayı bekleyen paylaşılmış liste (onay penceresi gösterilir). */
    val gelen = kotlinx.coroutines.flow.MutableStateFlow<Paylasilan?>(null)

    /** Paylaşılan listedeki bir şarkı. */
    data class Sarki(val sanatci: String, val ad: String, val videoId: String?)
    data class Paylasilan(val ad: String, val sarkilar: List<Sarki>)

    const val SAYFA = "https://01dogukan10.github.io/SubPlay/liste"
    private const val EN_FAZLA = 1000

    private fun b64(b: ByteArray) = android.util.Base64.encodeToString(b, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)

    /** Listeyi tek bir bağlantıya sığdırır (veri bağlantının # kısmında, sunucuya gitmez). */
    fun baglanti(ad: String, sarkilar: List<Sarki>): String {
        val j = org.json.JSONObject().put("v", 1).put("a", ad)
        val a = org.json.JSONArray()
        sarkilar.take(EN_FAZLA).forEach { s ->
            val e = org.json.JSONArray().put(s.sanatci).put(s.ad)
            if (s.videoId != null) e.put(s.videoId)
            a.put(e)
        }
        j.put("s", a)
        val d = java.util.zip.Deflater(9, true)
        d.setInput(j.toString().toByteArray(Charsets.UTF_8)); d.finish()
        val cikti = java.io.ByteArrayOutputStream(); val tampon = ByteArray(4096)
        while (!d.finished()) cikti.write(tampon, 0, d.deflate(tampon))
        d.end()
        return "$SAYFA#" + b64(cikti.toByteArray())
    }

    private val desen = Regex("""(?:github\.io/SubPlay/liste[^#\s]*#|subplay://liste/)([A-Za-z0-9_-]{8,})""")

    /** Metnin içinde SubPlay liste bağlantısı varsa çözer. */
    fun coz(metin: String?): Paylasilan? = runCatching {
        val veri = desen.find(metin ?: return null)?.groupValues?.get(1) ?: return null
        val ham = android.util.Base64.decode(veri, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
        val inf = java.util.zip.Inflater(true); inf.setInput(ham + 0.toByte()) // ham deflate için sona boş bayt (Java Inflater gereği)
        val cikti = java.io.ByteArrayOutputStream(); val tampon = ByteArray(4096)
        while (!inf.finished()) {
            val n = inf.inflate(tampon)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            cikti.write(tampon, 0, n)
            if (cikti.size() > 2_000_000) break
        }
        inf.end()
        val j = org.json.JSONObject(cikti.toString("UTF-8"))
        val a = j.getJSONArray("s")
        val l = (0 until minOf(a.length(), EN_FAZLA)).mapNotNull { i ->
            val e = a.optJSONArray(i) ?: return@mapNotNull null
            val ad = e.optString(1).trim()
            if (ad.isBlank()) null else Sarki(e.optString(0).trim(), ad,
                e.optString(2).trim().takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) })
        }
        if (l.isEmpty()) null else Paylasilan(j.optString("a").trim().ifBlank { "Paylaşılan liste" }.take(100), l)
    }.getOrNull()
}

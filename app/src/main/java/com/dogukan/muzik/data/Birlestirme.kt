// Bilgisayar sürümündeki birleştirmenin aynısı (desktop/.../Birlestirme.kt)
package com.dogukan.muzik.data

/** Türkçe karakterleri sadeleştir (karşılaştırma için). */
private fun birlesimAra(s: String): String = s.lowercase(java.util.Locale("tr")).map {
    when (it) { 'ğ' -> 'g'; 'ş' -> 's'; 'ı' -> 'i'; 'ö' -> 'o'; 'ü' -> 'u'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
}.joinToString("")

/** Eşitlenen veri (dosya adı ve kapak her cihazda yereldir, karşılaştırılmaz). */
data class Durum(
    val sarkilar: List<Track>,
    val listeler: List<Playlist>,
    val podcastlar: List<Podcast>,
    /** bölüm id -> (kaldığı yer ms, dinlendi) */
    val bolumDurum: Map<String, Pair<Long, Boolean>>,
)

data class BirlesimSonucu(
    val durum: Durum,
    /** telefondaki şarkı kimliği -> bilgisayardaki kimlik (aynı şarkı iki yerde ayrı eklenmişse) */
    val idEsle: Map<String, String>,
)

/**
 * Üç yollu birleştirme: taban = son eşitlemedeki ortak durum. Bir tarafta silinen silinir,
 * bir tarafta eklenen eklenir, bir tarafta değişen alan o taraftan alınır. İkisi de değiştirdiyse bilgisayar kazanır.
 */
object Birlestirme {

    private fun nrm(s: String) = birlesimAra(s).replace(Regex("[(\\[].*?[)\\]]"), " ").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun ayniSarki(a: Track, b: Track): Boolean {
        if (a.videoId != null && a.videoId == b.videoId) return true
        if (a.sourceUrl.isNotBlank() && a.sourceUrl == b.sourceUrl && !a.sourceUrl.startsWith("dosya:")) return true
        val ta = nrm(a.title); val tb = nrm(b.title)
        val sa = nrm(a.artist); val sb = nrm(b.artist)
        return ta.isNotEmpty() && ta == tb && sa.isNotEmpty() && sa == sb
    }

    private fun <T> alan(b: T?, p: T, d: T, tabanVar: Boolean): T = if (tabanVar && p != b) p else d

    fun birlestir(taban: Durum?, tel0: Durum, pc: Durum): BirlesimSonucu {
        val B = taban?.sarkilar?.associateBy { it.id } ?: emptyMap()
        val D = pc.sarkilar.associateBy { it.id }

        // 1) Aynı şarkı iki tarafta farklı kimlikle eklenmişse eşle
        val esle = HashMap<String, String>()
        val kullanilan = HashSet<String>()
        val telIdler = tel0.sarkilar.map { it.id }.toSet()
        for (p in tel0.sarkilar) {
            if (p.id in D || p.id in B) continue
            val d = pc.sarkilar.firstOrNull { it.id !in telIdler && it.id !in B && it.id !in kullanilan && ayniSarki(p, it) } ?: continue
            esle[p.id] = d.id; kullanilan += d.id
        }
        fun e(id: String) = esle[id] ?: id
        val telSarkilar = tel0.sarkilar.filter { it.id !in esle } // eşlenenler bilgisayardakiyle aynı kabul edilir
        val P = telSarkilar.associateBy { it.id }

        // 2) Şarkılar
        val sonuc = ArrayList<Track>()
        val tabanVar = taban != null
        for (d in pc.sarkilar) {
            val p = P[d.id]
            val b = B[d.id]
            if (p == null) {
                if (b != null && d.id !in kullanilan) continue // telefonda silinmiş
                sonuc += d; continue
            }
            sonuc += d.copy(
                title = alan(b?.title, p.title, d.title, b != null),
                artist = alan(b?.artist, p.artist, d.artist, b != null),
                album = alan(b?.album, p.album, d.album, b != null),
                videoId = d.videoId ?: p.videoId,
                sourceUrl = alan(b?.sourceUrl, p.sourceUrl, d.sourceUrl, b != null).ifBlank { d.sourceUrl.ifBlank { p.sourceUrl } },
                kazancDb = d.kazancDb ?: p.kazancDb,
                addedAt = minOf(d.addedAt.takeIf { it > 0 } ?: p.addedAt, p.addedAt.takeIf { it > 0 } ?: d.addedAt),
            )
        }
        for (p in telSarkilar) {
            if (p.id in D) continue
            if (p.id in B) continue // bilgisayarda silinmiş
            sonuc += p.copy(fileName = "", cover = null)
        }
        val var_ = sonuc.map { it.id }.toHashSet()

        // 3) Listeler
        val LB = taban?.listeler?.associateBy { it.id } ?: emptyMap()
        val telListeler = tel0.listeler.map { l -> l.copy(trackIds = l.trackIds.map(::e).distinct()) }
        val LP = telListeler.associateBy { it.id }
        val LD = pc.listeler.associateBy { it.id }
        val listeler = ArrayList<Playlist>()
        for (d in pc.listeler) {
            val p = LP[d.id]; val b = LB[d.id]
            if (p == null) { if (b == null) listeler += d.copy(trackIds = d.trackIds.filter { it in var_ }); continue }
            val bv = b != null
            listeler += d.copy(
                name = alan(b?.name, p.name, d.name, bv),
                kaynak = alan(b?.kaynak, p.kaynak, d.kaynak, bv),
                karisim = alan(b?.karisim, p.karisim, d.karisim, bv),
                trackIds = listeBirlestir(b?.trackIds, p.trackIds, d.trackIds).filter { it in var_ },
            )
        }
        for (p in telListeler) {
            if (p.id in LD || p.id in LB) continue
            listeler += p.copy(trackIds = p.trackIds.filter { it in var_ }, cover = null)
        }

        // 4) Podcast abonelikleri (kimlik = akış adresinin özeti, iki tarafta aynı)
        val PB = taban?.podcastlar?.map { it.id }?.toSet() ?: emptySet()
        val PP = tel0.podcastlar.associateBy { it.id }
        val PD = pc.podcastlar.associateBy { it.id }
        val pods = ArrayList<Podcast>()
        for (d in pc.podcastlar) if (d.id in PP || d.id !in PB) pods += d
        for (p in tel0.podcastlar) if (p.id !in PD && p.id !in PB) pods += p
        val podIdler = pods.map { it.id }.toSet()

        // 5) Bölümlerde kaldığın yer: dinlendi ise dinlendi; değilse ileride olan
        val durum = HashMap<String, Pair<Long, Boolean>>()
        (tel0.bolumDurum.keys + pc.bolumDurum.keys).forEach { id ->
            val a = tel0.bolumDurum[id]; val b = pc.bolumDurum[id]
            val dinlendi = (a?.second == true) || (b?.second == true)
            durum[id] = (if (dinlendi) 0L else maxOf(a?.first ?: 0L, b?.first ?: 0L)) to dinlendi
        }

        return BirlesimSonucu(Durum(sonuc, listeler, pods.filter { it.id in podIdler }, durum), esle)
    }

    /** Liste sırası: bilgisayardaki sıra esas; telefonda eklenenler telefondaki komşusunun arkasına girer. */
    fun listeBirlestir(b: List<String>?, p: List<String>, d: List<String>): List<String> {
        val bs = b?.toSet() ?: emptySet()
        val ps = p.toSet(); val ds = d.toSet()
        val silinen = if (b == null) emptySet() else (bs - ps) + (bs - ds)
        val sonuc = d.filter { it !in silinen }.toMutableList()
        val mevcut = sonuc.toHashSet()
        p.forEachIndexed { i, id ->
            if (id in mevcut || id in silinen) return@forEachIndexed
            // telefonda önceki komşu sonuçta varsa arkasına
            var at = sonuc.size
            for (k in i - 1 downTo 0) { val o = sonuc.indexOf(p[k]); if (o >= 0) { at = o + 1; break } }
            if (i == 0) at = 0
            sonuc.add(at.coerceIn(0, sonuc.size), id); mevcut += id
        }
        return sonuc
    }
}

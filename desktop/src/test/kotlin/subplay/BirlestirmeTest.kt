package subplay

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BirlestirmeTest {
    private fun t(id: String, ad: String = id, s: String = "S", vid: String? = null) = Track(id, ad, s, "", "", 1L, null, vid)
    private fun d(s: List<Track>, l: List<Playlist> = emptyList()) = Durum(s, l, emptyList(), emptyMap())

    @Test fun ilkEsitlemeBirlesim() {
        val r = Birlestirme.birlestir(null, d(listOf(t("a"), t("b"))), d(listOf(t("b"), t("c"))))
        assertEquals(setOf("a", "b", "c"), r.durum.sarkilar.map { it.id }.toSet())
    }

    @Test fun telefondaSilinenSilinir() {
        val taban = d(listOf(t("a"), t("b")))
        val r = Birlestirme.birlestir(taban, d(listOf(t("a"))), d(listOf(t("a"), t("b"))))
        assertEquals(listOf("a"), r.durum.sarkilar.map { it.id })
    }

    @Test fun bilgisayardaSilinenSilinir() {
        val taban = d(listOf(t("a"), t("b")))
        val r = Birlestirme.birlestir(taban, d(listOf(t("a"), t("b"))), d(listOf(t("b"))))
        assertEquals(listOf("b"), r.durum.sarkilar.map { it.id })
    }

    @Test fun telefondaDegisenAdAlinir() {
        val taban = d(listOf(t("a", "Eski")))
        val r = Birlestirme.birlestir(taban, d(listOf(t("a", "Yeni"))), d(listOf(t("a", "Eski"))))
        assertEquals("Yeni", r.durum.sarkilar.single().title)
    }

    @Test fun ayniVideoEslenir() {
        val r = Birlestirme.birlestir(null, d(listOf(t("p1", vid = "VVVVVVVVVVV")), listOf(Playlist("L", "L", listOf("p1")))),
            d(listOf(t("d1", vid = "VVVVVVVVVVV"))))
        assertEquals(mapOf("p1" to "d1"), r.idEsle)
        assertEquals(listOf("d1"), r.durum.sarkilar.map { it.id })
        assertEquals(listOf("d1"), r.durum.listeler.single().trackIds)
    }

    @Test fun listeSirasi() {
        // taban: a b c ; telefon: a x b (c silindi, x eklendi) ; pc: a b c y
        val l = Birlestirme.listeBirlestir(listOf("a", "b", "c"), listOf("a", "x", "b"), listOf("a", "b", "c", "y"))
        assertEquals(listOf("a", "x", "b", "y"), l)
    }

    @Test fun listeSilinir() {
        val taban = d(listOf(t("a")), listOf(Playlist("L", "L", listOf("a"))))
        val r = Birlestirme.birlestir(taban, d(listOf(t("a"))), d(listOf(t("a")), listOf(Playlist("L", "L", listOf("a")))))
        assertTrue(r.durum.listeler.isEmpty())
    }
}

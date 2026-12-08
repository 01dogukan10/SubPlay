package subplay

import kotlin.test.Test
import kotlin.test.assertTrue

/** GitHub uygulaması cihaz koduyla girişe açık mı (Client ID doğru mu). */
class GitHubTest {
    @Test fun cihazKodu() {
        val k = GitHubGiris.kodAl()
        println("GitHub kodu: ${k.kullaniciKodu} -> ${k.adres}")
        assertTrue(k.kullaniciKodu.length >= 8)
    }
}

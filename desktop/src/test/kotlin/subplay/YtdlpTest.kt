package subplay

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** yt-dlp iniyor ve çalışıyor mu (her iki işletim sisteminde). */
class YtdlpTest {
    @Test fun surum() = runBlocking {
        val f = Ytdlp.hazirla()
        val s = Ytdlp.surum()
        println("yt-dlp $f -> $s")
        assertTrue(s.matches(Regex("\\d{4}\\.\\d{2}\\.\\d{2}.*")), "sürüm okunamadı: $s")
    }
}

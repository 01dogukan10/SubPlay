package subplay

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** mpv ile gerçekten ses çalınabiliyor mu (Windows'ta paketteki mpv, Linux'ta kuruluysa). */
class MpvTest {
    private fun wav(f: File, sn: Int) {
        val hz = 22050; val n = hz * sn
        val veri = java.io.ByteArrayOutputStream()
        fun i32(v: Int) { veri.write(v and 255); veri.write(v shr 8 and 255); veri.write(v shr 16 and 255); veri.write(v shr 24 and 255) }
        fun i16(v: Int) { veri.write(v and 255); veri.write(v shr 8 and 255) }
        veri.write("RIFF".toByteArray()); i32(36 + n * 2); veri.write("WAVEfmt ".toByteArray()); i32(16); i16(1); i16(1); i32(hz); i32(hz * 2); i16(2); i16(16)
        veri.write("data".toByteArray()); i32(n * 2)
        for (k in 0 until n) i16((8000 * Math.sin(2 * Math.PI * 440 * k / hz)).toInt())
        f.writeBytes(veri.toByteArray())
    }

    @Test fun calar() {
        System.setProperty("subplay.mpv.ek", "--ao=null")
        if (System.getProperty("compose.application.resources.dir") == null && File("paket/windows/mpv/mpv.exe").exists())
            System.setProperty("compose.application.resources.dir", File("paket/windows").absolutePath)
        val yol = Mpv.bul()
        if (yol == null) { println("mpv yok, test atlandı"); return }
        println("mpv: $yol")
        val f = File.createTempFile("deneme çğü", ".wav"); wav(f, 6)
        val m = Mpv()
        try {
            m.baslat(40)
            m.komut("loadfile", f.absolutePath, "replace")
            var sure: Double? = null
            for (k in 0 until 50) { sure = m.alSayi("duration"); if (sure != null) break; Thread.sleep(100) }
            assertTrue(sure != null && sure > 5, "süre okunamadı: $sure")
            val p1 = m.alSayi("time-pos") ?: 0.0
            Thread.sleep(1500)
            val p2 = m.alSayi("time-pos") ?: 0.0
            println("konum $p1 -> $p2, süre $sure")
            assertTrue(p2 > p1 + 0.5, "çalmıyor: $p1 -> $p2")
            m.ayarla("pause", true)
            assertTrue(m.alMantik("pause") == true)
            m.komut("seek", 5.5, "absolute"); m.ayarla("pause", false)
            Thread.sleep(1500)
            assertTrue(m.alMantik("eof-reached") == true, "sona gelince eof-reached olmalı")
            m.ayarla("af", "lavfi=[equalizer=f=1000:t=o:w=1:g=3]")
        } finally { m.durdur(); f.delete() }
    }
}

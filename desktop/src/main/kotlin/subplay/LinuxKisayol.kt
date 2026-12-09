package subplay

import java.io.File

/**
 * Linux'ta .tar.gz ile açılan SubPlay için uygulama menüsü kısayolu (ve KDE medya denetiminde simge).
 * .deb ile kurulduysa sistemin kendi kısayolu kullanılır.
 */
object LinuxKisayol {
    /** MPRIS'e bildirilecek masaüstü dosyası adı (.desktop olmadan). */
    @Volatile var ad: String = "subplay"; private set

    fun olustur() {
        if (!Sistem.linux) return
        runCatching {
            File("/usr/share/applications").listFiles()?.firstOrNull { it.name.startsWith("subplay") && it.name.endsWith(".desktop") }?.let {
                ad = it.name.removeSuffix(".desktop"); return
            }
            val komut = ProcessHandle.current().info().command().orElse("")
            if (!komut.endsWith("/bin/SubPlay")) return
            val ikon = File(Yollar.veri, "subplay.png")
            if (!ikon.exists()) LinuxKisayol::class.java.getResourceAsStream("/ikon.png")?.use { i -> ikon.outputStream().use { i.copyTo(it) } }
            val ev = System.getProperty("user.home")
            val klasor = File(System.getenv("XDG_DATA_HOME")?.ifBlank { null } ?: "$ev/.local/share", "applications").apply { mkdirs() }
            val metin = """
                [Desktop Entry]
                Type=Application
                Name=SubPlay
                Comment=Müzik çalar
                Exec="$komut"
                Icon=${ikon.absolutePath}
                Terminal=false
                Categories=AudioVideo;Audio;Player;
                StartupWMClass=subplay-MainKt
            """.trimIndent() + "\n"
            val f = File(klasor, "subplay.desktop")
            if (!f.exists() || f.readText() != metin) f.writeText(metin)
            ad = "subplay"
        }
    }
}

/** subplay://liste/… bağlantıları tıklanınca SubPlay açılsın (Linux: xdg-mime, Windows: kayıt defteri). */
object BaglantiKaydi {
    fun kaydet() {
        Thread({
            runCatching {
                val komut = ProcessHandle.current().info().command().orElse("")
                if (Sistem.linux && komut.endsWith("/bin/SubPlay")) linux(komut)
                if (Sistem.windows && komut.endsWith("SubPlay.exe", ignoreCase = true)) windows(komut)
            }
        }, "baglanti-kaydi").apply { isDaemon = true; start() }
    }

    private fun calistir(vararg k: String) = runCatching {
        ProcessBuilder(*k).redirectErrorStream(true).start().also { it.inputStream.readAllBytes(); it.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) }
    }

    private fun linux(komut: String) {
        val ev = System.getProperty("user.home")
        val klasor = File(System.getenv("XDG_DATA_HOME")?.ifBlank { null } ?: "$ev/.local/share", "applications").apply { mkdirs() }
        val metin = """
            [Desktop Entry]
            Type=Application
            Name=SubPlay
            Exec="$komut" %u
            Terminal=false
            NoDisplay=true
            MimeType=x-scheme-handler/subplay;
        """.trimIndent() + "\n"
        val f = File(klasor, "subplay-baglanti.desktop")
        if (f.exists() && f.readText() == metin) return
        f.writeText(metin)
        calistir("xdg-mime", "default", "subplay-baglanti.desktop", "x-scheme-handler/subplay")
        calistir("update-desktop-database", klasor.absolutePath)
    }

    private fun windows(komut: String) {
        // Tırnaklı komutlar reg.exe'ye argüman olarak bozulabiliyor: .reg dosyasıyla içe aktar
        fun kacir(m: String) = m.replace("\\", "\\\\").replace("\"", "\\\"")
        val acma = "\"$komut\" \"%1\""
        val metin = "Windows Registry Editor Version 5.00\r\n\r\n" +
            "[HKEY_CURRENT_USER\\Software\\Classes\\subplay]\r\n@=\"URL:SubPlay\"\r\n\"URL Protocol\"=\"\"\r\n\r\n" +
            "[HKEY_CURRENT_USER\\Software\\Classes\\subplay\\shell\\open\\command]\r\n@=\"${kacir(acma)}\"\r\n"
        val isaret = File(Yollar.veri, "baglanti_kaydi.txt")
        if (isaret.exists() && isaret.readText() == komut) return
        val f = File.createTempFile("subplay", ".reg")
        f.writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + metin.toByteArray(Charsets.UTF_16LE))
        calistir("reg", "import", f.absolutePath).onSuccess { p -> if (runCatching { p.exitValue() }.getOrNull() == 0) isaret.writeText(komut) }
        f.delete()
    }
}

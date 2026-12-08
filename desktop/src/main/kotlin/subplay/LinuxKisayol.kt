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

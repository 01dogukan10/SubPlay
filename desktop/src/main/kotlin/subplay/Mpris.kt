@file:Suppress("FunctionName", "UNCHECKED_CAST")

package subplay

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.Variant

@DBusInterfaceName("org.mpris.MediaPlayer2")
interface MprisKok : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisOynatici : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(offset: Long)
    fun SetPosition(trackId: DBusPath, position: Long)
    fun OpenUri(uri: String)
}

/**
 * Linux masaüstü entegrasyonu (MPRIS): KDE/GNOME medya denetimleri, kilit ekranı,
 * klavyedeki medya tuşları (Wayland dahil) SubPlay'i yönetebilsin.
 */
object Mpris {
    private const val YOL = "/org/mpris/MediaPlayer2"
    private const val KOK = "org.mpris.MediaPlayer2"
    private const val OYN = "org.mpris.MediaPlayer2.Player"
    private var baglanti: DBusConnection? = null
    val bagli: Boolean get() = baglanti != null
    var pencereyiGoster: () -> Unit = {}

    private val nesne = object : MprisKok, MprisOynatici, Properties {
        override fun getObjectPath() = YOL
        override fun isRemote() = false

        override fun Raise() = pencereyiGoster()
        override fun Quit() {}
        override fun Next() = Oynatici.sonraki()
        override fun Previous() = Oynatici.onceki()
        override fun Pause() = Oynatici.duraklat()
        override fun PlayPause() = Oynatici.oynatDuraklat()
        override fun Stop() = Oynatici.duraklat()
        override fun Play() { if (!Oynatici.caliyor.value) Oynatici.oynatDuraklat() }
        override fun Seek(offset: Long) = Oynatici.ileriGeri(offset / 1000)
        override fun SetPosition(trackId: DBusPath, position: Long) = Oynatici.git(position / 1000)
        override fun OpenUri(uri: String) {}

        override fun <A : Any?> Get(iface: String, prop: String): A = (ozellikler(iface)[prop] ?: Variant("")) as A
        override fun <A : Any?> Set(iface: String, prop: String, value: A) {
            val v = (value as? Variant<*>)?.value ?: value
            when (prop) {
                "Volume" -> (v as? Number)?.let { Oynatici.sesAyarla((it.toDouble() * 100).toInt()) }
                "Shuffle" -> (v as? Boolean)?.let { Oynatici.karisikAyarla(it) }
                "LoopStatus" -> Ayarlar.tekrar.value = when (v) { "Track" -> 2; "Playlist" -> 1; else -> 0 }
            }
        }
        override fun GetAll(iface: String): MutableMap<String, Variant<*>> = ozellikler(iface).toMutableMap()
    }

    private fun meta(): Variant<*> {
        val m = LinkedHashMap<String, Variant<*>>()
        val o = Oynatici.simdi.value
        m["mpris:trackid"] = Variant(DBusPath(if (o != null) "/org/subplay/oge/${o.no}" else "/org/mpris/MediaPlayer2/TrackList/NoTrack"))
        if (o != null) {
            m["xesam:title"] = Variant(o.baslik)
            m["xesam:artist"] = Variant(arrayOf(o.sanatci.ifBlank { "SubPlay" }))
            if (Oynatici.sure.value > 0) m["mpris:length"] = Variant(Oynatici.sure.value * 1000)
            val kapak: String? = when (o.tur) {
                Tur.SARKI -> Kutuphane.sarki(o.trackId!!)?.let { Kutuphane.kapak(it) }?.toURI()?.toString()
                    ?: o.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                Tur.ONERI, Tur.ONIZLEME -> "https://i.ytimg.com/vi/${o.videoId}/hqdefault.jpg"
                Tur.BOLUM -> PodcastRepo.bolum(o.bolumId!!)?.let { b -> b.kapak ?: PodcastRepo.podcast(b.podcastId)?.kapak }
            }
            if (kapak != null) m["mpris:artUrl"] = Variant(kapak)
            o.trackId?.let { Kutuphane.sarki(it)?.album }?.let { m["xesam:album"] = Variant(it) }
        }
        return Variant(m, "a{sv}")
    }

    private fun ozellikler(iface: String): Map<String, Variant<*>> = when (iface) {
        KOK -> mapOf(
            "CanQuit" to Variant(false), "CanRaise" to Variant(true), "HasTrackList" to Variant(false),
            "Identity" to Variant("SubPlay"), "DesktopEntry" to Variant(LinuxKisayol.ad),
            "SupportedUriSchemes" to Variant(arrayOf<String>(), "as"), "SupportedMimeTypes" to Variant(arrayOf<String>(), "as"),
        )
        OYN -> mapOf(
            "PlaybackStatus" to Variant(if (Oynatici.caliyor.value) "Playing" else if (Oynatici.simdi.value != null) "Paused" else "Stopped"),
            "LoopStatus" to Variant(when (Ayarlar.tekrar.value) { 2 -> "Track"; 1 -> "Playlist"; else -> "None" }),
            "Rate" to Variant(1.0), "MinimumRate" to Variant(1.0), "MaximumRate" to Variant(1.0),
            "Shuffle" to Variant(Ayarlar.karisik.value),
            "Metadata" to meta(),
            "Volume" to Variant(Ayarlar.ses.value / 100.0),
            "Position" to Variant(Oynatici.konum.value * 1000),
            "CanGoNext" to Variant(true), "CanGoPrevious" to Variant(true), "CanPlay" to Variant(true),
            "CanPause" to Variant(true), "CanSeek" to Variant(true), "CanControl" to Variant(true),
        )
        else -> emptyMap()
    }

    private fun degisti(vararg adlar: String) {
        val c = baglanti ?: return
        runCatching {
            val hepsi = ozellikler(OYN)
            val m = adlar.mapNotNull { a -> hepsi[a]?.let { a to it } }.toMap()
            c.sendMessage(Properties.PropertiesChanged(YOL, OYN, m, emptyList()))
        }
    }

    fun baslat() {
        if (!Sistem.linux || System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return
        runCatching {
            val c = DBusConnectionBuilder.forSessionBus().build()
            c.requestBusName("org.mpris.MediaPlayer2.subplay")
            c.exportObject(YOL, nesne)
            baglanti = c
            arkaPlan.launch { combine(Oynatici.simdi, Oynatici.sure) { a, b -> a to b }.collect { degisti("Metadata", "PlaybackStatus") } }
            arkaPlan.launch { Oynatici.caliyor.collect { degisti("PlaybackStatus") } }
            arkaPlan.launch { Ayarlar.karisik.collect { degisti("Shuffle") } }
            arkaPlan.launch { Ayarlar.tekrar.collect { degisti("LoopStatus") } }
            arkaPlan.launch { Ayarlar.ses.collect { degisti("Volume") } }
        }.onFailure { System.err.println("MPRIS başlatılamadı: ${it.message}") }
    }

    fun durdur() { runCatching { baglanti?.close() }; baglanti = null }
}

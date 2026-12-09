@file:Suppress("FunctionName", "UNCHECKED_CAST", "unused")

package subplay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import javax.imageio.ImageIO

// ---------------- D-Bus tipleri ----------------

class MenuOgesi(
    @field:Position(0) val id: Int,
    @field:Position(1) val ozellik: MutableMap<String, Variant<*>>,
    @field:Position(2) val alt: MutableList<Variant<*>>,
) : Struct()

/** D-Bus'ta birden çok dönüş değeri (kütüphane genel tip istiyor). */
class Ikili<A, B>(@field:Position(0) val a: A, @field:Position(1) val b: B) : Tuple()

class GrupOzellik(@field:Position(0) val id: Int, @field:Position(1) val ozellik: MutableMap<String, Variant<*>>) : Struct()

class MenuOlayi(
    @field:Position(0) val id: Int,
    @field:Position(1) val olay: String,
    @field:Position(2) val veri: Variant<*>,
    @field:Position(3) val zaman: UInt32,
) : Struct()


class IkonResmi(@field:Position(0) val en: Int, @field:Position(1) val boy: Int, @field:Position(2) val veri: ByteArray) : Struct()

@DBusInterfaceName("com.canonical.dbusmenu")
interface DbusMenu : DBusInterface {
    fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: Array<String>): Ikili<UInt32, MenuOgesi>
    fun GetGroupProperties(ids: IntArray, propertyNames: Array<String>): MutableList<GrupOzellik>
    fun GetProperty(id: Int, name: String): Variant<*>
    fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32)
    fun EventGroup(events: MutableList<MenuOlayi>): IntArray
    fun AboutToShow(id: Int): Boolean
    fun AboutToShowGroup(ids: IntArray): Ikili<IntArray, IntArray>

    class LayoutUpdated(path: String, val revision: UInt32, val parent: Int) : DBusSignal(path, revision, parent)
}

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItem : DBusInterface {
    fun ContextMenu(x: Int, y: Int)
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)

    class NewTitle(path: String) : DBusSignal(path)
    class NewIcon(path: String) : DBusSignal(path)
    class NewStatus(path: String, val status: String) : DBusSignal(path, status)
    class NewToolTip(path: String) : DBusSignal(path)
}

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcher : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

/**
 * Linux sistem tepsisi (KDE / StatusNotifier). Java'nın kendi tepsisi KDE'de sağ tık menüsünü açamıyor;
 * bu, KDE'nin yerel yöntemi: sol tık pencereyi açar/gizler, sağ tık menü, tekerlek ses.
 */
object Tepsi {
    private const val SNI_YOL = "/StatusNotifierItem"
    private const val MENU_YOL = "/MenuBar"
    private const val SNI = "org.kde.StatusNotifierItem"
    private const val MENU = "com.canonical.dbusmenu"

    private var baglanti: DBusConnection? = null
    /** KDE tepsisine kaydolabildiyse true (o zaman Java'nın tepsisi kullanılmaz). */
    val aktif = MutableStateFlow(false)
    private var surum = 1

    // Menü: kimlik -> (yazı, iş)
    private fun ogeler(): List<Triple<Int, String, (() -> Unit)?>> = listOf(
        Triple(1, if (pencereGorunur.value) "Pencereyi gizle" else "SubPlay'i göster", {
            if (subplay.ui.miniAcik.value) subplay.ui.miniDegistir()
            else { pencereGorunur.value = !pencereGorunur.value; if (pencereGorunur.value) gosterIstegi.value++ }
        }),
        Triple(8, if (subplay.ui.miniAcik.value) "Mini oynatıcıyı kapat" else "Mini oynatıcı", { subplay.ui.miniDegistir() }),
        Triple(2, "", null),
        Triple(3, if (Oynatici.caliyor.value) "Duraklat" else "Çal", { Oynatici.oynatDuraklat() }),
        Triple(4, "Sonraki", { Oynatici.sonraki() }),
        Triple(5, "Önceki", { Oynatici.onceki() }),
        Triple(6, "", null),
        Triple(7, "Çıkış", { cikisIstegi.value = true }),
    )

    private fun ozellik(id: Int): MutableMap<String, Variant<*>> {
        if (id == 0) return mutableMapOf("children-display" to Variant("submenu"))
        val o = ogeler().find { it.first == id } ?: return mutableMapOf()
        return if (o.third == null) mutableMapOf("type" to Variant("separator"))
        else mutableMapOf("label" to Variant(o.second), "enabled" to Variant(true), "visible" to Variant(true))
    }

    private fun kok(): MenuOgesi {
        val alt: MutableList<Variant<*>> = ogeler().map { o -> Variant(MenuOgesi(o.first, ozellik(o.first), mutableListOf())) as Variant<*> }.toMutableList()
        return MenuOgesi(0, ozellik(0), alt)
    }

    private val menu = object : DbusMenu, Properties {
        override fun getObjectPath() = MENU_YOL
        override fun isRemote() = false
        override fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: Array<String>): Ikili<UInt32, MenuOgesi> =
            Ikili(UInt32(surum.toLong()), if (parentId == 0) kok() else MenuOgesi(parentId, ozellik(parentId), mutableListOf()))
        override fun GetGroupProperties(ids: IntArray, propertyNames: Array<String>): MutableList<GrupOzellik> =
            (if (ids.isEmpty()) ogeler().map { it.first } else ids.toList()).map { GrupOzellik(it, ozellik(it)) }.toMutableList()
        override fun GetProperty(id: Int, name: String): Variant<*> = ozellik(id)[name] ?: Variant("")
        override fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32) {
            if (eventId == "clicked") ogeler().find { it.first == id }?.third?.let { is_ -> arkaPlan.launch { is_() } }
        }
        override fun EventGroup(events: MutableList<MenuOlayi>): IntArray {
            events.forEach { Event(it.id, it.olay, it.veri, it.zaman) }
            return IntArray(0)
        }
        override fun AboutToShow(id: Int) = false
        override fun AboutToShowGroup(ids: IntArray): Ikili<IntArray, IntArray> = Ikili(IntArray(0), IntArray(0))

        override fun <A : Any?> Get(iface: String, prop: String): A = (menuOzellikleri()[prop] ?: Variant("")) as A
        override fun <A : Any?> Set(iface: String, prop: String, value: A) {}
        override fun GetAll(iface: String): MutableMap<String, Variant<*>> = menuOzellikleri().toMutableMap()
    }

    private fun menuOzellikleri(): Map<String, Variant<*>> = mapOf(
        "Version" to Variant(UInt32(3)), "TextDirection" to Variant("ltr"), "Status" to Variant("normal"),
        "IconThemePath" to Variant(arrayOf<String>(), "as"),
    )

    private val ikonlar: MutableList<IkonResmi> by lazy {
        runCatching {
            val img = Tepsi::class.java.getResourceAsStream("/ikon.png")!!.use { ImageIO.read(it) }
            listOf(22, 32, 48, 64).map { b ->
                val k = java.awt.image.BufferedImage(b, b, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                val g = k.createGraphics()
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                g.drawImage(img, 0, 0, b, b, null); g.dispose()
                val veri = ByteArray(b * b * 4)
                var i = 0
                for (y in 0 until b) for (x in 0 until b) {
                    val p = k.getRGB(x, y)
                    veri[i++] = (p ushr 24).toByte(); veri[i++] = (p ushr 16).toByte(); veri[i++] = (p ushr 8).toByte(); veri[i++] = p.toByte()
                }
                IkonResmi(b, b, veri)
            }.toMutableList()
        }.getOrDefault(mutableListOf())
    }

    private fun baslik(): String = Oynatici.simdi.value?.let { "${it.baslik} — ${it.sanatci}" } ?: "SubPlay"

    private val oge = object : StatusNotifierItem, Properties {
        override fun getObjectPath() = SNI_YOL
        override fun isRemote() = false
        override fun ContextMenu(x: Int, y: Int) {}
        override fun Activate(x: Int, y: Int) {
            val yeni = !pencereGorunur.value
            pencereGorunur.value = yeni
            if (yeni) gosterIstegi.value++
        }
        override fun SecondaryActivate(x: Int, y: Int) = Oynatici.oynatDuraklat()
        override fun Scroll(delta: Int, orientation: String) {
            if (orientation.equals("vertical", true)) Oynatici.sesAyarla(Ayarlar.ses.value + if (delta > 0) 5 else -5)
        }

        override fun <A : Any?> Get(iface: String, prop: String): A = (sniOzellikleri()[prop] ?: Variant("")) as A
        override fun <A : Any?> Set(iface: String, prop: String, value: A) {}
        override fun GetAll(iface: String): MutableMap<String, Variant<*>> = sniOzellikleri().toMutableMap()
    }

    private fun sniOzellikleri(): Map<String, Variant<*>> = mapOf(
        "Category" to Variant("ApplicationStatus"),
        "Id" to Variant("subplay"),
        "Title" to Variant(baslik()),
        "Status" to Variant("Active"),
        "WindowId" to Variant(0),
        "IconName" to Variant(""),
        "IconPixmap" to Variant(ikonlar, "a(iiay)"),
        "ItemIsMenu" to Variant(false),
        "Menu" to Variant(DBusPath(MENU_YOL)),
    )

    private fun menuyuYenile() {
        val c = baglanti ?: return
        surum++
        runCatching { c.sendMessage(DbusMenu.LayoutUpdated(MENU_YOL, UInt32(surum.toLong()), 0)) }
    }

    fun baslat() {
        if (!Sistem.linux || System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return
        runCatching {
            val c = DBusConnectionBuilder.forSessionBus().build()
            val ad = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"
            c.requestBusName(ad)
            c.exportObject(SNI_YOL, oge)
            c.exportObject(MENU_YOL, menu)
            baglanti = c
            arkaPlan.launch {
                combine(Oynatici.caliyor, pencereGorunur, Oynatici.simdi) { a, b, s -> Triple(a, b, s?.no) }.collect {
                    menuyuYenile()
                    runCatching { c.sendMessage(StatusNotifierItem.NewTitle(SNI_YOL)) }
                }
            }
            // KDE'nin tepsisine kaydol (yoksa Java tepsisi kullanılır)
            runCatching {
                c.getRemoteObject("org.kde.StatusNotifierWatcher", "/StatusNotifierWatcher", StatusNotifierWatcher::class.java)
                    .RegisterStatusNotifierItem(ad)
                aktif.value = true
            }.onFailure { System.err.println("Tepsi kaydı yapılamadı: ${it.message}") }
        }.onFailure { System.err.println("Tepsi başlatılamadı: ${it.message}") }
    }

    fun durdur() { runCatching { baglanti?.close() }; baglanti = null }
}

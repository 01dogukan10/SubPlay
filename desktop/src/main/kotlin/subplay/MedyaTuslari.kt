package subplay

import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Klavyedeki medya tuşları (⏯ ⏭ ⏮) uygulama arka plandayken de çalışsın.
 * Windows ve Linux (X11) için. Wayland'da sistem buna izin vermez.
 */
object MedyaTuslari {
    fun baslat() {
        val wayland = Sistem.linux && (System.getenv("XDG_SESSION_TYPE") == "wayland" || System.getenv("WAYLAND_DISPLAY") != null)
        // Linux'ta masaüstü (MPRIS) bağlandıysa medya tuşlarını o yönetir; ikisi birden olursa tuş iki kez işlenir
        if (wayland || (Sistem.linux && Mpris.bagli)) return
        runCatching {
            Logger.getLogger(GlobalScreen::class.java.getPackage().name).apply { level = Level.OFF; useParentHandlers = false }
            GlobalScreen.registerNativeHook()
            GlobalScreen.addNativeKeyListener(object : NativeKeyListener {
                override fun nativeKeyPressed(e: NativeKeyEvent) {
                    when (e.keyCode) {
                        NativeKeyEvent.VC_MEDIA_PLAY -> Oynatici.oynatDuraklat()
                        NativeKeyEvent.VC_MEDIA_NEXT -> Oynatici.sonraki()
                        NativeKeyEvent.VC_MEDIA_PREVIOUS -> Oynatici.onceki()
                        NativeKeyEvent.VC_MEDIA_STOP -> Oynatici.duraklat()
                    }
                }
            })
        }
    }

    fun durdur() { runCatching { GlobalScreen.unregisterNativeHook() } }
}

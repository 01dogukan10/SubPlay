package subplay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.system.exitProcess

/** GitHub'daki son sürümü denetler; Windows'ta .msi, Linux'ta .tar.gz kurar. */
object Guncelleme {
    private const val REPO = "01dogukan10/SubPlay"
    data class Yeni(val surum: String, val not: String, val url: String, val ad: String)

    val durum = MutableStateFlow("")
    val yeni = MutableStateFlow<Yeni?>(null)

    private fun parca(s: String) = s.removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    fun dahaYeni(a: String, b: String): Boolean {
        val x = parca(a); val y = parca(b)
        for (i in 0 until maxOf(x.size, y.size)) { val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }; if (p != q) return p > q }
        return false
    }

    suspend fun denetle(sessiz: Boolean) = withContext(Dispatchers.IO) {
        if (!sessiz) durum.value = "Denetleniyor…"
        try {
            val j = JSONObject(Ag.metin("https://api.github.com/repos/$REPO/releases/latest"))
            val etiket = j.getString("tag_name").removePrefix("v")
            val a = j.getJSONArray("assets")
            val uzanti = if (Sistem.windows) ".msi" else "-linux.tar.gz"
            val varlik = (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(uzanti) }
            if (!dahaYeni(etiket, Sistem.surum) || varlik == null) {
                yeni.value = null
                if (!sessiz) durum.value = "Güncelsin (${Sistem.surum})"
                return@withContext
            }
            val not = j.optString("body").lines().filterNot { it.startsWith("Co-Authored-By") || it.startsWith("Claude-Session") }.joinToString("\n").trim()
            yeni.value = Yeni(etiket, not, varlik.getString("browser_download_url"), varlik.getString("name"))
            durum.value = "Yeni sürüm var: $etiket"
            if (sessiz) Bildirim.goster("SubPlay $etiket çıktı. Ayarlar → Güncelleme'den kurabilirsin.")
        } catch (e: Exception) {
            if (!sessiz) durum.value = "Denetlenemedi: ${e.message}"
        }
    }

    /** Uygulamanın kurulu olduğu klasör (bin/, lib/ içeren). */
    private fun kok(): File? = Yollar.paket?.parentFile?.parentFile?.parentFile?.takeIf { File(it, "bin").isDirectory }

    suspend fun kur() = withContext(Dispatchers.IO) {
        val y = yeni.value ?: return@withContext
        val hedef = File(Yollar.gecici, y.ad)
        try {
            durum.value = "İndiriliyor…"
            Ag.indir(y.url, hedef) { p -> durum.value = "İndiriliyor… ${p?.let { "%${(it * 100).toInt()}" } ?: ""}" }
            durum.value = "Kuruluyor… SubPlay kapanıp yeniden açılacak"
            Oynatici.kapat(); Ayarlar.kaydet()
            val pid = ProcessHandle.current().pid()
            if (Sistem.windows) {
                val exe = ProcessHandle.current().info().command().orElse("")
                val ps = "Wait-Process -Id $pid -ErrorAction SilentlyContinue; " +
                    "Start-Process msiexec -ArgumentList '/i \"${hedef.absolutePath}\" /passive /norestart' -Wait; " +
                    (if (exe.endsWith("SubPlay.exe", true)) "Start-Process '${exe.replace("'", "''")}'" else "")
                ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps).start()
            } else {
                val k = kok()
                if (k == null || !k.canWrite()) {
                    durum.value = "Paket indirildi: ${hedef.absolutePath} (kurulu klasöre yazılamıyor, elle açman gerek)"
                    return@withContext
                }
                val betik = "while kill -0 $pid 2>/dev/null; do sleep 0.3; done; " +
                    "tar xzf '${hedef.absolutePath}' -C '${k.absolutePath}' --strip-components=1 && rm -f '${hedef.absolutePath}'; " +
                    "nohup '${File(k, "bin/SubPlay").absolutePath}' >/dev/null 2>&1 &"
                ProcessBuilder("sh", "-c", betik).start()
            }
            delay(300)
            exitProcess(0)
        } catch (e: Exception) {
            durum.value = "Güncellenemedi: ${e.message}"
        }
    }

    fun zamanla() {
        arkaPlan.launch { delay(30_000); while (true) { denetle(sessiz = true); delay(6 * 3600_000L) } }
    }
}

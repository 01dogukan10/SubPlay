package com.dogukan.muzik.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dogukan.muzik.data.Bilgisayar
import com.dogukan.muzik.data.BilgisayarEsitleme
import kotlinx.coroutines.launch

/** Ayarlar → Bilgisayarla eşitle (masaüstü SubPlay ile aynı Wi-Fi'de). */
@Composable
fun BilgisayarEsitlemeAyari() {
    val scope = rememberCoroutineScope()
    val es by BilgisayarEsitleme.eslesme.collectAsState()
    val durum by BilgisayarEsitleme.durum.collectAsState()
    val son by BilgisayarEsitleme.sonEsitleme.collectAsState()
    var araniyor by remember { mutableStateOf(false) }
    var bulunan by remember { mutableStateOf<List<Bilgisayar>?>(null) }
    var secilen by remember { mutableStateOf<Bilgisayar?>(null) }
    var calisiyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    var indir by remember { mutableStateOf(BilgisayarEsitleme.dosyalariIndir) }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Bilgisayardaki SubPlay ile aynı Wi-Fi'deyken kütüphane, listeler, beğeniler, podcast'ler ve istatistikler kendiliğinden eşitlenir.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val b = es
        if (b == null) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({
                    araniyor = true; hata = null
                    scope.launch {
                        bulunan = runCatching { BilgisayarEsitleme.bul() }.getOrElse { hata = it.message; emptyList() }
                        araniyor = false
                    }
                }, enabled = !araniyor) { Text("Bilgisayar bul") }
                if (araniyor) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(22.dp), strokeWidth = 2.dp)
            }
            bulunan?.let { l ->
                if (l.isEmpty()) {
                    Text("Bulunamadı. Bilgisayarda SubPlay açık ve aynı Wi-Fi'de mi? Bilgisayardaki Ayarlar → Telefon eşleştir penceresinde yazan adresi aşağıya elle yazabilirsin.",
                        Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                var adres by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedTextField(adres, { adres = it.trim() }, Modifier.weight(1f), singleLine = true,
                        label = { Text("Bilgisayarın adresi (elle)") }, placeholder = { Text("192.168.1.35") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    TextButton({
                        hata = null
                        scope.launch { runCatching { BilgisayarEsitleme.adrestenBul(adres) }.onSuccess { secilen = it }.onFailure { hata = it.message } }
                    }, enabled = adres.isNotBlank()) { Text("Bağlan") }
                }
                l.forEach { pc ->
                    ListItem(
                        colors = transparentRow(),
                        modifier = Modifier.clickable { secilen = pc },
                        headlineContent = { Text("💻 ${pc.ad}") },
                        supportingContent = { Text("Eşleşmek için dokun") },
                    )
                }
            }
        } else {
            ListItem(
                colors = transparentRow(),
                headlineContent = { Text("💻 ${b.ad}") },
                supportingContent = {
                    Text(durum.ifBlank {
                        if (son > 0) "Son eşitleme: " + DateUtils.getRelativeTimeSpanString(son).toString() else "Henüz eşitlenmedi"
                    })
                },
            )
            ListItem(
                colors = transparentRow(),
                modifier = Modifier.clickable { indir = !indir; BilgisayarEsitleme.dosyalariIndir = indir },
                headlineContent = { Text("Bilgisayardaki şarkıları da indir") },
                supportingContent = { Text("Kapalıysa bilgisayardan gelen şarkılar internetten çalınır (telefonda yer kaplamaz)") },
                trailingContent = { Switch(indir, { indir = it; BilgisayarEsitleme.dosyalariIndir = it }) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({
                    calisiyor = true; hata = null
                    scope.launch { runCatching { BilgisayarEsitleme.esitle(sessiz = false) }.onFailure { hata = it.message }; calisiyor = false }
                }, enabled = !calisiyor) { Text("Şimdi eşitle") }
                OutlinedButton({ BilgisayarEsitleme.eslesmeyiKaldir() }) { Text("Eşleşmeyi kaldır") }
                if (calisiyor) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
        hata?.let { Text(it, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }

    secilen?.let { pc ->
        var kod by remember { mutableStateOf("") }
        var oluyor by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!oluyor) secilen = null },
            title = { Text("${pc.ad} ile eşleş") },
            text = {
                Column {
                    Text("Bilgisayarda SubPlay → Ayarlar → Telefon eşleştir'e bas, ekranda çıkan 6 haneli kodu yaz.")
                    OutlinedTextField(kod, { kod = it.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth().padding(top = 12.dp),
                        label = { Text("Kod") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    if (oluyor) Text("Eşleşiyor ve ilk eşitleme yapılıyor…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton({
                    oluyor = true; hata = null
                    scope.launch {
                        runCatching { BilgisayarEsitleme.eslestir(pc, kod) }
                            .onSuccess { secilen = null; bulunan = null }
                            .onFailure { hata = it.message; secilen = null }
                        oluyor = false
                    }
                }, enabled = kod.length == 6 && !oluyor) { Text("Eşleş") }
            },
            dismissButton = { TextButton({ secilen = null }, enabled = !oluyor) { Text("Vazgeç") } },
        )
    }
}


/** Ayarlar → Bilgisayarla eşitle (her yerden): GitHub'daki gizli not üzerinden. */
@Composable
fun GitHubEsitlemeAyari() {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val g = com.dogukan.muzik.data.GistEsitleme
    val bagli by g.bagli.collectAsState()
    val hesap by g.hesap.collectAsState()
    val durum by g.durum.collectAsState()
    val son by g.sonEsitleme.collectAsState()
    var kod by remember { mutableStateOf<com.dogukan.muzik.data.GistEsitleme.Kod?>(null) }
    var bekliyor by remember { mutableStateOf(false) }
    var calisiyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    var is_ by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun ac(url: String) = runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Telefon ve bilgisayar farklı ağlarda (mobil veride, başka Wi-Fi'de) olsa da eşitlenir. Veriler kendi GitHub hesabında, sadece senin görebildiğin gizli bir notta durur. İki cihazda da bir kez bağlanman yeterli.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (bagli) {
            ListItem(
                colors = transparentRow(),
                headlineContent = { Text("✓ GitHub: $hesap") },
                supportingContent = { Text(durum.ifBlank { if (son > 0) "Son eşitleme: " + DateUtils.getRelativeTimeSpanString(son).toString() else "Henüz eşitlenmedi" }) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({
                    calisiyor = true; hata = null
                    scope.launch { runCatching { g.esitle(sessiz = false) }.onFailure { hata = it.message }; calisiyor = false }
                }, enabled = !calisiyor) { Text("Şimdi eşitle") }
                OutlinedButton({ g.cikisYap() }) { Text("Bağlantıyı kaldır") }
                if (calisiyor) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        } else {
            Button({
                hata = null; bekliyor = true
                is_ = scope.launch {
                    runCatching {
                        val k = g.kodAl()
                        kod = k
                        g.onayBekle(k)
                    }.onFailure { if (it !is kotlinx.coroutines.CancellationException) hata = it.message }
                    kod = null; bekliyor = false
                }
            }, enabled = !bekliyor, modifier = Modifier.padding(top = 10.dp)) { Text("GitHub ile bağlan") }
        }
        hata?.let { Text(it, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }

    kod?.let { k ->
        val pano = androidx.compose.ui.platform.LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = {},
            title = { Text("GitHub ile bağlan") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("GitHub'ı açıp bu kodu yaz ve onayla. Kod panoya kopyalandı.")
                    Text(k.kullaniciKodu, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 16.dp))
                    Text("Onaylayınca bu pencere kendiliğinden kapanır.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton({ pano.setText(androidx.compose.ui.text.AnnotatedString(k.kullaniciKodu)); ac(k.adres) }) { Text("GitHub'ı aç") }
            },
            dismissButton = { TextButton({ is_?.cancel(); kod = null; bekliyor = false }) { Text("Vazgeç") } },
        )
        androidx.compose.runtime.LaunchedEffect(k) { pano.setText(androidx.compose.ui.text.AnnotatedString(k.kullaniciKodu)) }
    }
}

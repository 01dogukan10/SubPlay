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
                if (l.isEmpty()) Text("Bulunamadı. Bilgisayarda SubPlay açık ve aynı Wi-Fi'de mi? Windows güvenlik duvarı sorduysa izin ver.",
                    Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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

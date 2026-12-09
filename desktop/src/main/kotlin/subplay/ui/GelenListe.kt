package subplay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import subplay.Ayarlar
import subplay.Kutuphane
import subplay.ListePaylasimi

/** Bağlantıyla gelen listeyi gösterir, onaylanınca kütüphaneye ekler. */
@Composable
fun GelenListeDiyalogu() {
    val p by ListePaylasimi.gelen.collectAsState()
    val liste = p ?: return
    var indir by remember(liste) { mutableStateOf(Ayarlar.indirerekEkle.value) }
    AlertDialog(
        onDismissRequest = { ListePaylasimi.gelen.value = null },
        title = { Text(liste.ad, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.width(460.dp)) {
                Text("${liste.sarkilar.size} şarkılık liste paylaşıldı. Aynı adla listelerine eklensin mi?")
                LazyColumn(Modifier.heightIn(max = 300.dp).padding(top = 10.dp)) {
                    itemsIndexed(liste.sarkilar) { i, s ->
                        Text("${i + 1}. " + (if (s.sanatci.isBlank()) s.ad else "${s.sanatci} - ${s.ad}"),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Checkbox(indir, { indir = it })
                    Text("Şarkıları bilgisayara indir")
                }
            }
        },
        confirmButton = {
            Button({
                ListePaylasimi.gelen.value = null
                Kutuphane.paylasilaniEkle(liste, indir)
                Mesajlar.goster("\"${liste.ad}\" ekleniyor (${liste.sarkilar.size} şarkı)")
            }) { Text("Ekle") }
        },
        dismissButton = { TextButton({ ListePaylasimi.gelen.value = null }) { Text("Vazgeç") } },
    )
}

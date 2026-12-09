package com.dogukan.muzik.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dogukan.muzik.data.ListePaylasimi
import com.dogukan.muzik.data.MusicRepository

/** Bağlantıyla gelen listeyi gösterir, onaylanınca kütüphaneye ekler. */
@Composable
fun GelenListeDiyalogu() {
    val p by ListePaylasimi.gelen.collectAsState()
    val liste = p ?: return
    val ctx = LocalContext.current
    val repo = remember { MusicRepository.get(ctx) }
    var indir by remember(liste) { mutableStateOf(repo.indirVarsayilan) }
    AlertDialog(
        onDismissRequest = { ListePaylasimi.gelen.value = null },
        title = { Text(liste.ad, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Text("${liste.sarkilar.size} şarkılık liste paylaşıldı. Aynı adla listelerine eklensin mi?",
                    style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 10.dp)) {
                    itemsIndexed(liste.sarkilar) { i, s ->
                        Text("${i + 1}. " + (if (s.sanatci.isBlank()) s.ad else "${s.sanatci} - ${s.ad}"),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Checkbox(indir, { indir = it })
                    Text("Şarkıları telefona indir", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button({
                ListePaylasimi.gelen.value = null
                val n = repo.paylasilaniEkle(liste, indir)
                Toast.makeText(ctx, if (n == 0) "\"${liste.ad}\" eklendi (şarkıların hepsi zaten vardı)" else "\"${liste.ad}\": $n şarkı ekleniyor",
                    Toast.LENGTH_SHORT).show()
            }) { Text("Ekle") }
        },
        dismissButton = { TextButton({ ListePaylasimi.gelen.value = null }) { Text("Vazgeç") } },
    )
}

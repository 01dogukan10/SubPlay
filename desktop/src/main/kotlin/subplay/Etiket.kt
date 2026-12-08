package subplay

import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/** Ses dosyasının içindeki ad / sanatçı / albüm / kapak bilgisi. */
data class EtiketBilgi(val baslik: String?, val sanatci: String?, val album: String?, val kapak: ByteArray?)

object Etiket {
    init { runCatching { Logger.getLogger("org.jaudiotagger").level = Level.OFF } }

    fun oku(f: File): EtiketBilgi? = runCatching {
        val af = org.jaudiotagger.audio.AudioFileIO.read(f)
        val t = af.tag ?: return null
        fun al(k: org.jaudiotagger.tag.FieldKey) = runCatching { t.getFirst(k) }.getOrNull()?.trim()?.ifBlank { null }
        EtiketBilgi(
            al(org.jaudiotagger.tag.FieldKey.TITLE),
            al(org.jaudiotagger.tag.FieldKey.ARTIST),
            al(org.jaudiotagger.tag.FieldKey.ALBUM),
            runCatching { t.firstArtwork?.binaryData }.getOrNull(),
        )
    }.getOrNull()
}

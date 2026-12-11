package com.dskmusic.ritmia.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/** Metadatos de una canción: título (ID3 o nombre limpio), artista y duración. */
object SongMetadata {
    data class Meta(val title: String, val artist: String, val durationSec: Float)

    const val MAX_SECONDS = 600f

    fun readUri(ctx: Context, uri: Uri, fallbackTitle: String, fallbackArtist: String): Meta {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            return fromRetriever(r, displayName(ctx, uri), fallbackTitle, fallbackArtist)
        } catch (_: Exception) {
            return Meta(cleanFileTitle(displayName(ctx, uri), fallbackTitle), fallbackArtist, 0f)
        } finally {
            runCatching { r.release() }
        }
    }

    fun readFile(file: File, fallbackTitle: String, fallbackArtist: String): Meta {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            return fromRetriever(r, file.name, fallbackTitle, fallbackArtist)
        } catch (_: Exception) {
            return Meta(cleanFileTitle(file.name, fallbackTitle), fallbackArtist, 0f)
        } finally {
            runCatching { r.release() }
        }
    }

    private fun fromRetriever(r: MediaMetadataRetriever, fileName: String?, fallbackTitle: String, fallbackArtist: String): Meta {
        val rawTitle = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
        val title = if (!rawTitle.isNullOrBlank()) cleanText(rawTitle).ifBlank { cleanFileTitle(fileName, fallbackTitle) }
        else cleanFileTitle(fileName, fallbackTitle)
        val artistClean = cleanText(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "")
        // Artistas "basura" (solo números largos, típico ID de generador): como si no hubiera artista
        val artist = if (artistClean.none { it.isLetter() } && artistClean.length >= 6) fallbackArtist
            else artistClean.ifBlank { fallbackArtist }
        val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toFloatOrNull() ?: 0f
        return Meta(title, artist, durMs / 1000f)
    }

    fun displayName(ctx: Context, uri: Uri): String? {
        return try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    /**
     * Limpieza de un título ya leído: quita símbolos raros y espacios dobles,
     * y normaliza el caso solo si viene todo en mayúsculas o todo en minúsculas.
     */
    fun cleanText(raw: String): String {
        var t = raw.replace('_', ' ')
        t = t.filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '\'' || it == '&' || it == '.' }
        t = Regex("\\s+").replace(t, " ").trim()
        t = Regex("\\s*-\\s*").replace(t, " - ")
        t = t.trim(' ', '-', '.')
        if (t.isEmpty()) return t
        val allUpper = t == t.uppercase() && t.any { it.isLetter() }
        val allLower = t == t.lowercase() && t.any { it.isLetter() }
        if (allUpper || allLower) {
            t = t.lowercase().split(' ').joinToString(" ") { w ->
                if (w.length > 1 && w != "a" && w != "de" && w != "la" && w != "el" && w != "en" && w != "y" && w != "the" && w != "of")
                    w.replaceFirstChar { it.uppercase() }
                else w.replaceFirstChar { it.uppercase() }
            }
        }
        return t
    }

    /**
     * Título desde el nombre de archivo: sin extensión, sin número de pista inicial
     * tipo `01 -`, sin guion bajo ni símbolos raros y con espacios normales.
     */
    fun cleanFileTitle(fileName: String?, fallback: String): String {
        if (fileName.isNullOrBlank()) return fallback
        fun process(name: String, stripTrack: Boolean): String {
            var s = name.substringBeforeLast('.', name).trim()
            if (stripTrack) s = s.replace(Regex("^\\d{1,3}\\s*[-._–—]\\s*"), "")
            s = s.replace('_', ' ')
            s = s.replace(Regex("[\\[\\](){}*#+@~<>|\\\\/\"“”‘’«»]+"), " ")
            return cleanText(s)
        }
        return process(fileName, stripTrack = true)
            .ifBlank { process(fileName, stripTrack = false) }
            .ifBlank { fallback }
    }

    /**
     * Título de una canción INCLUIDA: el nombre de archivo tal cual, sin extensión
     * y con guiones/guiones bajos como espacios. Si el nombre termina en "Mp3"
     * suelto (sufijo típico de exportador), también se quita.
     */
    fun bundledTitle(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        var s = fileName.substringBeforeLast('.', fileName).trim()
        s = s.replace(Regex("[-_]+"), " ")
        s = s.replace(Regex("[\\[\\](){}*#+@~<>|\\\\/\"“”‘’«»]+"), " ")
        s = Regex("\\s+").replace(s, " ").trim()
        s = s.replace(Regex("(?i)\\s+mp3$"), "").trim()
        return cleanText(s)
    }
}

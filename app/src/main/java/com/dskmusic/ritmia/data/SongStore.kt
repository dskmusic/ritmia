package com.dskmusic.ritmia.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import com.dskmusic.ritmia.audio.AudioDecoder
import com.dskmusic.ritmia.audio.AnalysisOut
import com.dskmusic.ritmia.audio.BeatGrid
import com.dskmusic.ritmia.audio.Pcm
import com.dskmusic.ritmia.audio.AudioTooLongException
import com.dskmusic.ritmia.audio.BeatAnalyzer
import com.dskmusic.ritmia.audio.Resample
import com.dskmusic.ritmia.audio.SongMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/** Biblioteca de canciones: `library.json` + copias en `files/songs/` + PCM en `files/pcm/`. */
class SongStore(private val ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(ctx.filesDir, "library.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val songs = mutableStateListOf<SongItem>()
    val hiddenBundled = mutableStateListOf<String>()
    val folders = mutableStateListOf<String>()

    private val isEs: Boolean
        get() = ctx.resources.configuration.locales[0].language.startsWith("es", ignoreCase = true)
    private val noTitle: String get() = if (isEs) "Canción sin título" else "Untitled song"
    private val noArtist: String get() = if (isEs) "Artista desconocido" else "Unknown artist"

    init {
        load()
        scope.launch { runCatching { indexBundled() } }
    }

    fun songsDir(): File = File(ctx.filesDir, "songs").apply { mkdirs() }
    fun pcmDir(): File = File(ctx.filesDir, "pcm").apply { mkdirs() }
    fun coversDir(): File = File(ctx.filesDir, "covers").apply { mkdirs() }

    /** Pasada fantasma (carril de la mejor partida) por canción + modo + dificultad. */
    fun ghostsDir(): File = File(ctx.filesDir, "ghosts").apply { mkdirs() }
    fun ghostFile(songId: String, mode: Int, difficulty: Int): File =
        File(ghostsDir(), "${songId.replace(Regex("[^A-Za-z0-9_]"), "_")}_${mode}_$difficulty.ghost")
    fun saveGhost(songId: String, mode: Int, difficulty: Int, text: String) {
        runCatching { ghostFile(songId, mode, difficulty).writeText(text) }
    }
    fun loadGhost(songId: String, mode: Int, difficulty: Int): String? =
        ghostFile(songId, mode, difficulty).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
    fun coverFile(song: SongItem): File? =
        if (song.coverPath.isBlank()) null else File(coversDir(), song.coverPath).takeIf { it.exists() }

    /** Extrae la carátula embebida del ID3 (si hay) y la guarda reducida en covers/. Devuelve el nombre o "". */
    private fun extractCover(id: String, audio: File): String {
        if (!audio.exists()) return ""
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(audio.absolutePath)
            val pic = r.embeddedPicture ?: return ""
            return saveCoverBytes(id, pic)
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { r.release() }
        }
    }

    /** Guarda una imagen de carátula reducida (máx. 512 px) en covers/. Devuelve el nombre o "". */
    private fun saveCoverBytes(id: String, pic: ByteArray): String {
        return try {
            val bmp = android.graphics.BitmapFactory.decodeByteArray(pic, 0, pic.size) ?: return ""
            val scaled = if (bmp.width > 512 || bmp.height > 512) {
                val h = (512f * bmp.height / bmp.width).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(bmp, 512, h, true)
            } else bmp
            val out = File(coversDir(), "$id.jpg")
            out.outputStream().use { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            if (scaled !== bmp) bmp.recycle()
            if (out.length() > 0) out.name else ""
        } catch (_: Exception) {
            ""
        }
    }

    /** Carátula por defecto de las incluidas sin cover en el ID3: assets/default_songs/cover.jpg si está. */
    private fun defaultBundledCover(id: String): String {
        val pic = runCatching {
            ctx.assets.open("default_songs/cover.jpg").use { it.readBytes() }
        }.getOrNull() ?: return ""
        return saveCoverBytes(id, pic)
    }

    /** Si la canción incluida trae rejilla precalculada en assets/grids, la deja aplicada como analizada (sin decodificar nada). */
    private fun withBundledGrid(item: SongItem): SongItem {
        if (item.source != "bundled" || item.analyzed) return item
        val g = loadBundledGrid(item.assetName) ?: return item
        return item.copy(
            analyzed = true,
            bpm = g.bpm,
            beats = g.beats,
            strengths = g.strengths,
            durationSec = if (item.durationSec > 0f) item.durationSec else (g.beats.lastOrNull() ?: 0f),
        )
    }
    fun audioFile(song: SongItem): File = File(songsDir(), song.fileName)
    fun pcmFile(song: SongItem): File = File(pcmDir(), song.id + ".pcm")
    fun visible(): List<SongItem> = songs.filter { !it.hidden }
    fun get(id: String?): SongItem? = songs.firstOrNull { it.id == id }

    /** Crea una carpeta (sin duplicados, sin espacios extremos). Devuelve el nombre creado o null. */
    fun createFolder(nameRaw: String): String? {
        val name = nameRaw.trim()
        if (name.isBlank()) return null
        if (folders.any { it.equals(name, ignoreCase = true) }) return null
        folders.add(name)
        save()
        return name
    }

    fun renameFolder(old: String, newRaw: String): Boolean {
        val name = newRaw.trim()
        if (name.isBlank() || name == old) return false
        if (folders.any { it != old && it.equals(name, ignoreCase = true) }) return false
        val i = folders.indexOf(old)
        if (i >= 0) folders[i] = name else folders.add(name)
        songs.indices.forEach { j -> if (songs[j].folder == old) songs[j] = songs[j].copy(folder = name) }
        save()
        return true
    }

    /** Borra la carpeta; sus canciones quedan sin carpeta (no se borran). */
    fun deleteFolder(name: String) {
        folders.remove(name)
        songs.indices.forEach { j -> if (songs[j].folder == name) songs[j] = songs[j].copy(folder = "") }
        save()
    }

    fun moveSongs(ids: Collection<String>, folder: String) {
        songs.indices.forEach { j ->
            if (songs[j].id in ids && songs[j].folder != folder) songs[j] = songs[j].copy(folder = folder)
        }
        save()
    }

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val data = json.decodeFromString<LibraryFile>(file.readText())
            songs.addAll(data.songs)
            hiddenBundled.addAll(data.hiddenBundled)
            folders.addAll(data.folders)
            songs.map { it.folder }.filter { it.isNotBlank() }.distinct().forEach {
                if (it !in folders) folders.add(it)
            }
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val tmp = File(ctx.filesDir, "library.json.tmp")
            tmp.writeText(json.encodeToString(LibraryFile(1, songs.toList(), hiddenBundled.toList(), folders.toList())))
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        }
    }

    fun replace(updated: SongItem) {
        val i = songs.indexOfFirst { it.id == updated.id }
        if (i >= 0) songs[i] = updated else songs.add(0, updated)
        save()
    }

    /** Guarda la marca si supera la anterior. Devuelve true si es récord nuevo. */
    fun recordBest(song: SongItem, mode: Int, difficulty: Int, entry: BestEntry): Boolean {
        val key = song.bestKey(mode, difficulty)
        val prev = song.bests[key]
        if (prev != null && entry.score <= prev.score) return false
        replace(song.copy(bests = song.bests + (key to entry)))
        return true
    }

    fun delete(ids: Collection<String>) {
        val targets = songs.filter { it.id in ids }
        for (s in targets) {
            if (s.source == "bundled" && s.assetName != null) {
                if (s.assetName !in hiddenBundled) hiddenBundled.add(s.assetName!!)
            }
            runCatching { audioFile(s).delete() }
            runCatching { pcmFile(s).delete() }
            if (s.coverPath.isNotBlank()) runCatching { File(coversDir(), s.coverPath).delete() }
        }
        songs.removeAll { it.id in ids }
        save()
    }

    /** Importación desde la copia de seguridad: suma sin tocar lo que ya existe. */
    fun merge(imported: List<SongItem>): Pair<Int, Int> {
        var added = 0
        var skipped = 0
        for (s in imported) {
            if (songs.any { it.id == s.id }) { skipped++; continue }
            songs.add(s)
            added++
        }
        if (added > 0) save()
        return added to skipped
    }

    companion object {
        val AUDIO_EXTS = setOf("mp3", "ogg", "oga", "m4a", "aac", "wav", "flac", "opus", "wma", "aiff", "aif")
    }

    private fun newId(): String =
        "s" + System.currentTimeMillis().toString(36) + (0..0xFFFFFF).random().toString(36)

    /** Copia una canción elegida con el selector del sistema a `files/songs/` y la añade a la biblioteca. */
    suspend fun importUri(uri: Uri): SongItem = withContext(Dispatchers.IO) {
        val name = SongMetadata.displayName(ctx, uri) ?: "cancion"
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.take(6)
            .ifBlank { "audio" }
        val id = newId()
        val dest = File(songsDir(), "$id.$ext")
        val input = ctx.contentResolver.openInputStream(uri) ?: error("noinput")
        input.use { inp -> dest.outputStream().buffered().use { inp.copyTo(it) } }
        if (dest.length() <= 0L) { runCatching { dest.delete() }; error("empty") }
        val meta = SongMetadata.readFile(dest, noTitle, noArtist)
        if (meta.durationSec > SongMetadata.MAX_SECONDS) { runCatching { dest.delete() }; error("toolong") }
        val song = SongItem(
            id = id, title = meta.title, artist = meta.artist,
            durationSec = meta.durationSec, fileName = dest.name,
            source = "imported", addedAt = System.currentTimeMillis(),
            coverPath = extractCover(id, dest),
        )
        songs.add(0, song)
        save()
        song
    }

    /** Copia las canciones de `assets/default_songs/` que falten y retira las que ya no estén en el APK. */
    suspend fun indexBundled() = withContext(Dispatchers.IO) {
        val names = (ctx.assets.list("default_songs")?.toList() ?: emptyList())
            .filter { it.lowercase(Locale.ROOT) != "menu.mp3" }
            .filter { it.substringAfterLast('.', "").lowercase(Locale.ROOT) in AUDIO_EXTS }
            .sorted()
        var changed = false
        val now = System.currentTimeMillis()
        names.forEachIndexed { idx, asset ->
            val existing = songs.firstOrNull { it.source == "bundled" && it.assetName == asset }
            val hidden = asset in hiddenBundled
            if (existing != null) {
                val assetLen = runCatching { ctx.assets.openFd("default_songs/$asset").use { it.length } }.getOrDefault(-1L)
                val f = audioFile(existing)
                if (!hidden && assetLen > 0 && f.length() != assetLen) {
                    copyAsset(asset, f)
                    val meta = SongMetadata.readFile(f, noTitle, noArtist)
                    val i = songs.indexOfFirst { it.id == existing.id }
                    if (i >= 0) songs[i] = withBundledGrid(existing.copy(
                        title = SongMetadata.bundledTitle(asset).ifBlank { meta.title },
                        artist = meta.artist, durationSec = meta.durationSec,
                        analyzed = false, beats = emptyList(), strengths = emptyList(), waveform = emptyList(),
                        pcmRate = 0, pcmFrames = 0, bests = emptyMap(),
                        coverPath = extractCover(existing.id, f).ifBlank { defaultBundledCover(existing.id) },
                    ))
                    runCatching { pcmFile(existing).delete() }
                    changed = true
                    return@forEachIndexed
                }
                // Archivo igual: aplica la rejilla precalculada y la carátula si aún faltan.
                // Si el detector cambió de versión, reaplica las rejillas nuevas una sola vez
                // (sin tocar ajustes manuales posteriores del usuario).
                var upd = existing
                if (com.dskmusic.ritmia.RitmiaApp.prefs.gridVersion < 2) {
                    val g = loadBundledGrid(upd.assetName)
                    if (g != null) upd = upd.copy(analyzed = true, bpm = g.bpm, beats = g.beats, strengths = g.strengths)
                } else {
                    upd = withBundledGrid(upd)
                }
                // En las incluidas el título es el nombre de archivo limpio (no el ID3, que a veces trae guiones y sufijos raros)
                val bt = SongMetadata.bundledTitle(asset)
                if (bt.isNotBlank() && upd.title != bt) upd = upd.copy(title = bt)
                if (upd.coverPath.isBlank()) {
                    var cov = extractCover(upd.id, f)
                    if (cov.isBlank()) cov = defaultBundledCover(upd.id)
                    if (cov.isNotBlank()) upd = upd.copy(coverPath = cov)
                }
                if (upd != existing) {
                    val i = songs.indexOfFirst { it.id == existing.id }
                    if (i >= 0) { songs[i] = upd; changed = true }
                }
                return@forEachIndexed
            }
            if (hidden) return@forEachIndexed
            val slug = asset.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(48)
            val id = "b-$slug"
            val ext = asset.substringAfterLast('.', "audio").lowercase(Locale.ROOT)
            val dest = File(songsDir(), "$id.$ext")
            copyAsset(asset, dest)
            val meta = SongMetadata.readFile(dest, noTitle, noArtist)
            songs.add(
                withBundledGrid(SongItem(
                    id = id,
                    title = SongMetadata.bundledTitle(asset).ifBlank { meta.title },
                    artist = meta.artist, durationSec = meta.durationSec,
                    fileName = dest.name, source = "bundled", assetName = asset,
                    addedAt = now - idx * 1000L,
                    coverPath = extractCover(id, dest).ifBlank { defaultBundledCover(id) },
                ))
            )
            changed = true
        }
        val orphaned = songs.filter { it.source == "bundled" && it.assetName !in names }
        for (s in orphaned) {
            runCatching { audioFile(s).delete() }
            runCatching { pcmFile(s).delete() }
        }
        if (orphaned.isNotEmpty()) { songs.removeAll(orphaned.toSet()); changed = true }
        if (com.dskmusic.ritmia.RitmiaApp.prefs.gridVersion < 2) com.dskmusic.ritmia.RitmiaApp.prefs.gridVersion = 2
        // Carátula retroactiva para canciones ya guardadas sin ella
        songs.indices.forEach { i ->
            val s = songs[i]
            if (s.coverPath.isBlank()) {
                val cov = extractCover(s.id, audioFile(s))
                if (cov.isNotBlank()) { songs[i] = s.copy(coverPath = cov); changed = true }
            }
        }
        if (changed) save()
    }

    private fun copyAsset(asset: String, dest: File) {
        ctx.assets.open("default_songs/$asset").use { inp -> dest.outputStream().buffered().use { inp.copyTo(it) } }
    }

    /** Rejilla precalculada en assets/grids/<nombre>.json (ver tools/precompute_grids.py), o null si no está. */
    private fun loadBundledGrid(assetName: String?): BeatGrid? {
        if (assetName.isNullOrBlank()) return null
        val base = assetName.substringBeforeLast('.', assetName)
        val file = "grids/" + sanitizeGridName(base) + ".json"
        return runCatching {
            val text = ctx.assets.open(file).bufferedReader().use { it.readText() }
            val obj = org.json.JSONObject(text)
            val beatsArr = obj.getJSONArray("beats")
            val strArr = obj.getJSONArray("strengths")
            val beats = List(beatsArr.length()) { beatsArr.getDouble(it).toFloat() }
            val strengths = List(strArr.length()) { strArr.getDouble(it).toFloat() }
            if (beats.isEmpty()) return@runCatching null
            BeatGrid(
                obj.getDouble("bpm"),
                obj.getDouble("firstBeat").toFloat(),
                obj.getDouble("period").toFloat(),
                beats,
                strengths,
            )
        }.getOrNull()
    }

    private fun sanitizeGridName(name: String): String {
        val nfd = java.text.Normalizer.normalize(name.lowercase(), java.text.Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{Mn}+"), "")
            .filter { it in 'a'..'z' || it in '0'..'9' || it == ' ' || it == '-' || it == '_' }
            .trim().ifBlank { "song" }
    }

    /** Recorta el silencio del principio y el final (con un pelín de margen). Null si apenas hay silencio. */
    private fun trimSilence(pcm: Pcm): ShortArray? {
        val ch = pcm.channels.coerceAtLeast(1)
        val win = (pcm.rate / 100).coerceAtLeast(1) // ventanas de 10 ms
        var globalMax = 0
        for (v in pcm.data) {
            val a0 = v.toInt()
            val a = if (a0 < 0) -a0 else a0
            if (a > globalMax) globalMax = a
        }
        if (globalMax < 400) return null
        val thr = maxOf(250, (globalMax * 0.02f).toInt())
        var first = -1
        var last = -1
        var i = 0
        while (i < pcm.frames) {
            var peak = 0
            val end = minOf(i + win, pcm.frames)
            for (f in i until end) {
                for (c in 0 until ch) {
                    val a0 = pcm.data[f * ch + c].toInt()
                    val a = if (a0 < 0) -a0 else a0
                    if (a > peak) peak = a
                }
            }
            if (peak > thr) {
                if (first < 0) first = i
                last = end
            }
            i = end
        }
        if (first < 0) return null
        val start = maxOf(0, first - pcm.rate * 3 / 100)
        val end = minOf(pcm.frames, last + pcm.rate * 5 / 100)
        val kept = end - start
        if (kept < pcm.frames / 2 || kept <= 0) return null
        return pcm.data.copyOfRange(start * ch, end * ch)
    }

    /**
     * Decodifica la canción (MediaCodec, como Audia), escribe el PCM en disco para
     * reproducir sin cargarlo entero en RAM y detecta los beats. Guarda la rejilla.
     * Lanza IllegalStateException("toolong") si supera los 10 minutos.
     */
    suspend fun ensureAnalyzed(songIn: SongItem, force: Boolean = false, onProgress: (Float) -> Unit = {}): SongItem = withContext(Dispatchers.Default) {
        val song = get(songIn.id) ?: songIn
        val pcmPath = pcmFile(song)
        val hasPcm = song.analyzed && song.pcmRate > 0 && pcmPath.exists() && pcmPath.length() > 0
        if (hasPcm && song.beats.isNotEmpty()) return@withContext song
        val src = audioFile(song)
        if (!src.exists()) error("missing")
        val pcm = try {
            AudioDecoder.decode(ctx, Uri.fromFile(src)) { onProgress(it * 0.35f) }
        } catch (e: AudioTooLongException) {
            throw IllegalStateException("toolong")
        }
        // Sin silencios al inicio ni al final: se guarda y se analiza el audio limpio.
        val trimmedData = trimSilence(pcm)
        // La canción se procesa siempre completa: la duración corta se elige por partida al preparar.
        val pcmClean = if (trimmedData != null) Pcm(pcm.rate, pcm.channels, trimmedData) else pcm
        // PCM a disco por trozos (16 bits little endian), para FilePcmSource.
        pcmPath.outputStream().buffered().use { out ->
            val chunkFrames = 65536
            val buf = ByteBuffer.allocate(chunkFrames * pcmClean.channels * 2).order(ByteOrder.LITTLE_ENDIAN)
            var i = 0
            while (i < pcmClean.frames) {
                buf.clear()
                val n = minOf(chunkFrames, pcmClean.frames - i)
                buf.asShortBuffer().put(pcmClean.data, i * pcmClean.channels, n * pcmClean.channels)
                out.write(buf.array(), 0, n * pcmClean.channels * 2)
                i += n
            }
        }
        onProgress(0.4f)
        val meta = SongMetadata.readFile(src, noTitle, noArtist)
        val duration = if (trimmedData != null) pcmClean.seconds.toFloat()
            else if (meta.durationSec > 0f) meta.durationSec else pcmClean.seconds.toFloat()
        // Canciones nuestras (assets): si traen rejilla precalculada en assets/grids,
        // se usa al instante y solo se decodifica el audio para sonar. Reanalizar fuerza el cálculo.
        // Con rejilla no hace falta remuestrear a mono: la forma de onda sale del PCM tal cual.
        val preGrid = if (!force && song.source == "bundled") loadBundledGrid(song.assetName) else null
        val out = if (preGrid != null) {
            AnalysisOut(preGrid, FloatArray(0), BeatAnalyzer.peaksOfPcm(pcmClean, 180))
        } else {
            // Mono rápido (pares promediados) solo para analizar: el sinc de
            // Resample.convert dominaba el tiempo de detección sin mejorar los beats.
            val mono = Resample.fastMono(pcmClean, BeatAnalyzer.TARGET_SR)
            BeatAnalyzer.analyze(mono, BeatAnalyzer.TARGET_SR, duration) { onProgress(0.45f + 0.5f * it) }
        }
        onProgress(0.95f)
        // La rejilla queda acotada a la duración de la canción completa
        val gridBeats = out.grid.beats.filter { it < duration }
        val updated = song.copy(
            title = if (song.title.isBlank()) meta.title else song.title,
            artist = if (song.artist.isBlank()) meta.artist else song.artist,
            durationSec = duration,
            bpm = out.grid.bpm,
            offsetMs = 0,
            analyzed = true,
            beats = gridBeats,
            strengths = out.grid.strengths.take(gridBeats.size),
            waveform = out.peaks,
            pcmRate = pcmClean.rate,
            pcmChannels = pcmClean.channels,
            pcmFrames = pcmClean.frames,
        )
        replace(updated)
        onProgress(1f)
        updated
    }
}

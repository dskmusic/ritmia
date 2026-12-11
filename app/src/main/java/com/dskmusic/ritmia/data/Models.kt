package com.dskmusic.ritmia.data

import com.dskmusic.ritmia.audio.BeatGrid
import kotlinx.serialization.Serializable

/** Mejor marca guardada para una combinación canción + modo + dificultad. */
@Serializable
data class BestEntry(
    val score: Int = 0,
    val grade: String = "",
    val combo: Int = 0,
    val playedAt: Long = 0L,
)

/**
 * Una canción de la biblioteca. Los campos de rejilla (beats/fuerzas) se guardan
 * tras el análisis para no repetirlo; el PCM decodificado vive en disco (`files/pcm/`).
 */
@Serializable
data class SongItem(
    val id: String,
    val title: String,
    val artist: String = "",
    val durationSec: Float = 0f,
    val fileName: String,
    val source: String = "imported",          // imported | bundled
    val assetName: String? = null,            // nombre en assets/default_songs si es bundled
    val hidden: Boolean = false,
    val favorite: Boolean = false,
    val addedAt: Long = 0L,
    val bpm: Double = 0.0,
    val offsetMs: Int = 0,
    val sens: Float = 1f,
    val analyzed: Boolean = false,
    val beats: List<Float> = emptyList(),
    val strengths: List<Float> = emptyList(),
    val waveform: List<Float> = emptyList(),
    val pcmRate: Int = 0,
    val pcmChannels: Int = 1,
    val pcmFrames: Int = 0,
    val lastScene: Int = -1,                  // -1 = de los ajustes/sorpréndeme, 0..5 = escenario
    val lastDifficulty: Int = 1,
    val lastMode: Int = 0,
    val coverPath: String = "",               // nombre del archivo en files/covers si hay carátula del ID3
    val folder: String = "",                  // carpeta de organización ("" = sin carpeta)
    val bests: Map<String, BestEntry> = emptyMap(),
) {
    fun bestKey(mode: Int, difficulty: Int) = "$mode:$difficulty"
    fun bestFor(mode: Int, difficulty: Int): BestEntry? = bests[bestKey(mode, difficulty)]
    fun grid(): BeatGrid? {
        if (!analyzed || beats.isEmpty() || bpm <= 0.0) return null
        val period = (60.0 / bpm).toFloat()
        val str = if (strengths.size >= beats.size) strengths.take(beats.size)
        else strengths + List(beats.size - strengths.size) { 0.4f }
        return BeatGrid(bpm, beats.first(), period, beats, str)
    }
}

@Serializable
data class LibraryFile(
    val version: Int = 1,
    val songs: List<SongItem> = emptyList(),
    val hiddenBundled: List<String> = emptyList(),
    val folders: List<String> = emptyList(),
)

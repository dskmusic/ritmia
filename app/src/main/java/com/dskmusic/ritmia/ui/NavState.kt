package com.dskmusic.ritmia.ui

import com.dskmusic.ritmia.data.SongItem
import com.dskmusic.ritmia.game.Difficulty
import com.dskmusic.ritmia.game.GameMode
import com.dskmusic.ritmia.settings.Prefs

/**
 * Petición de partida completa (canción + preparación + playlist).
 * `playlistIds` es ya el orden de reproducción (mezclado si toca).
 */
data class PlayRequest(
    val songId: String,
    val mode: GameMode,
    val difficulty: Difficulty,
    val sceneChoice: Int,
    /** Duración elegida para la partida en segundos (0 = canción completa). */
    val maxDurationSec: Float = 0f,
    val playlistIds: List<String> = listOf(songId),
    val playlistIndex: Int = 0,
    val shuffle: Boolean = false,
    val autoplay: Boolean = true,
) {
    fun next(): PlayRequest? {
        val n = playlistIndex + 1
        if (n !in playlistIds.indices) return null
        return copy(songId = playlistIds[n], playlistIndex = n, autoplay = true)
    }

    fun previous(): PlayRequest? {
        val p = playlistIndex - 1
        if (p !in playlistIds.indices) return null
        return copy(songId = playlistIds[p], playlistIndex = p, autoplay = true)
    }

    val playlistLabel: String? get() = if (playlistIds.size > 1) "${playlistIndex + 1}/${playlistIds.size}" else null
}

/** Duraciones de partida elegibles (0 = canción completa, la opción por defecto). */
val DURATION_CHOICES = listOf(
    Triple(0f, "Completa", "Full song"),
    Triple(30f, "0:30", "0:30"),
    Triple(60f, "1:00", "1:00"),
    Triple(90f, "1:30", "1:30"),
)

/** Preparación por defecto para una canción: lo último usado en ella o los ajustes por defecto. */
fun defaultRequest(song: SongItem, prefs: Prefs, autoplay: Boolean = true): PlayRequest {
    val used = song.analyzed || song.bests.isNotEmpty()
    val mode = GameMode.TRAVEL // solo Viaje zen: el modo Corte ya no existe
    val diff = Difficulty.entries.getOrElse(if (used) song.lastDifficulty else prefs.defaultDifficulty) { Difficulty.NORMAL }
    val scene = SceneKind.fromIndex(if (song.lastScene >= 0) song.lastScene else prefs.defaultScene).index
    return PlayRequest(song.id, mode, diff, scene, maxDurationSec = prefs.defaultDurationSec, autoplay = autoplay)
}

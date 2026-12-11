package com.dskmusic.ritmia.game

import com.dskmusic.ritmia.data.SongItem
import kotlin.math.abs
import kotlin.random.Random

enum class GameMode { TRAVEL, CUT }

enum class Difficulty { SUAVE, NORMAL, INTENSA }

enum class NoteKind {
    ORB, SHIELD, WALL_LOW, WALL_HIGH, WALL_LANE, BLOCK, BLOCK_SPECIAL,
    POWER_MAGNET, POWER_BOOST, POWER_GHOST, POWER_SLOW,
}

/**
 * Un elemento del nivel, siempre anclado a un beat detectado.
 * Viaje: lane 0..2 (carril), lane2 = segundo carril bloqueado en muros dobles.
 * Corte: lane = columna 0..2 de la cuadrícula, gridY = fila 0..1, dir = dirección del swipe.
 */
data class GameNote(
    val id: Int,
    val time: Float,
    val kind: NoteKind,
    val lane: Int = 1,
    val lane2: Int = -1,
    val dir: Int = 0,
    val gridY: Int = 0,
    val strength: Float = 0.5f,
)

data class Level(
    val mode: GameMode,
    val difficulty: Difficulty,
    val duration: Float,
    val notes: List<GameNote>,
    val bpm: Double,
    val period: Float,
    val firstBeat: Float,
    /** Energía y momentos destacados derivados de las fuerzas de beat. */
    val energyTrack: EnergyTrack = EnergyTrack.EMPTY,
) {
    /** Segundos de anticipación con los que aparece un elemento antes de su beat. */
    fun approachSec(speedFactor: Float): Float {
        val base = when (difficulty) {
            Difficulty.SUAVE -> 1.9f
            Difficulty.NORMAL -> 1.55f
            Difficulty.INTENSA -> 1.25f
        }
        return (base / speedFactor.coerceIn(0.7f, 1.4f)).coerceIn(0.7f, 2.6f)
    }

    /** Índice de beat y fase 0..1 dentro de él para un instante dado (pulso visual). */
    fun beatPhaseAt(time: Float): Pair<Int, Float> {
        if (period <= 0f) return 0 to 0f
        val rel = (time - firstBeat) / period
        val idx = kotlin.math.floor(rel).toInt()
        return idx to (rel - idx).coerceIn(0f, 1f)
    }
}

/** Resultado de una partida, para Resultados y para guardar la mejor marca. */
data class GameResult(
    val songId: String,
    val mode: GameMode,
    val difficulty: Difficulty,
    val scene: Int,
    val score: Int,
    val comboMax: Int,
    val perfect: Int,
    val good: Int,
    val miss: Int,
    val completed: Boolean,
    val isRecord: Boolean = false,
    /** Vista previa de celebración (truco de pausa): no se guarda en la mejor marca. */
    val preview: Boolean = false,
) {
    /** Nota numérica de 0 a 10, estilo España (9-10 sobresaliente, 7-8 notable, 6 bien, 5 suficiente). */
    fun grade(): Int {
        val total = perfect + good + miss
        if (total <= 0) return 0
        // El bueno pesa 0,7: un golpe casi a tiempo no debe hundir la nota.
        val acc = (perfect + good * 0.7f) / total
        var g = when {
            acc >= 0.93f -> 10
            acc >= 0.85f -> 9
            acc >= 0.77f -> 8
            acc >= 0.68f -> 7
            acc >= 0.59f -> 6
            acc >= 0.49f -> 5
            acc >= 0.39f -> 4
            acc >= 0.28f -> 3
            acc >= 0.17f -> 2
            acc > 0f -> 1
            else -> 0
        }
        // Si la partida no se completó, la nota queda limitada a un aprobado muy bajo.
        if (!completed) g = minOf(g, 2)
        return g
    }
}

/**
 * Genera el nivel solo desde los beats guardados. Determinista (semilla por canción/modo/dificultad):
 * la misma canción siempre produce el mismo nivel. En Viaje se planifica primero la ruta segura,
 * para que nunca exista un muro imposible.
 */
object LevelGenerator {
    fun generate(song: SongItem, mode: GameMode, difficulty: Difficulty, maxDurationSec: Float = 0f): Level {
        val grid = song.grid()
        val fullDuration = song.durationSec.coerceAtLeast(1f)
        // Partida corta elegida al preparar: el nivel (y el portal final) terminan a esa duración.
        val duration = if (maxDurationSec > 0f) minOf(fullDuration, maxDurationSec) else fullDuration
        val beats: List<Float> = grid?.beats ?: generateSequence(0.5f) { it + 0.5f }.takeWhile { it < duration }.toList()
        val strengths: List<Float> = grid?.strengths ?: beats.map { 0.5f }
        val period = grid?.period ?: 0.5f
        val energyTrack = EnergyAnalyzer.build(beats, strengths, duration)
        val firstBeat = beats.firstOrNull() ?: 0f
        val bpm = grid?.bpm ?: 120.0
        val rnd = Random(song.id.hashCode() * 31 + mode.ordinal * 7919 + difficulty.ordinal * 104729)
        val sorted = strengths.sorted()
        val baseThresh = if (sorted.isNotEmpty()) sorted[(sorted.size * 0.7).toInt().coerceIn(0, sorted.lastIndex)] else 0.55f
        val sens = song.sens.coerceIn(0.6f, 1.6f)
        val thresh = (baseThresh * (1.25f / sens)).coerceIn(0.15f, 0.92f)

        val notes = ArrayList<GameNote>()
        var nextId = 0
        fun add(note: GameNote) { notes.add(note.copy(id = nextId++)) }

        if (mode == GameMode.TRAVEL) {
            var safeLane = 1
            var fullFlip = false
            var orbCount = 0
            var powerIdx = 0
            val powerCycle = listOf(NoteKind.POWER_MAGNET, NoteKind.POWER_BOOST, NoteKind.POWER_GHOST, NoteKind.POWER_SLOW)
            for (idx in beats.indices) {
                if (idx < 8) continue
                val t = beats[idx]
                if (t > duration - 0.8f) break
                val strength = strengths.getOrElse(idx) { 0.5f }
                val strong = strength >= thresh
                val down = idx % 4 == 0
                // La ruta segura se mueve a veces (máx. un carril por evento).
                if (rnd.nextFloat() < 0.42f) {
                    val step = when (rnd.nextInt(3)) { 0 -> -1; 1 -> 0; else -> 1 }
                    safeLane = (safeLane + step).coerceIn(0, 2)
                }
                if (idx % 32 == 24) {
                    add(GameNote(0, t, NoteKind.SHIELD, lane = safeLane, strength = strength))
                }
                val obstacleBeat = when (difficulty) {
                    Difficulty.SUAVE -> idx % 4 == 2 || (down && strong)
                    Difficulty.NORMAL -> idx % 2 == 0 || (down && strong)
                    Difficulty.INTENSA -> true
                }
                if (obstacleBeat) {
                    if (down && strong) {
                        fullFlip = !fullFlip
                        add(GameNote(0, t, if (fullFlip) NoteKind.WALL_LOW else NoteKind.WALL_HIGH, lane = safeLane, strength = strength))
                    } else {
                        val others = (0..2).filter { it != safeLane }
                        val first = others[rnd.nextInt(others.size)]
                        val both = difficulty == Difficulty.INTENSA && strong
                        add(
                            GameNote(
                                0, t, NoteKind.WALL_LANE,
                                lane = first,
                                lane2 = if (both) others.first { it != first } else -1,
                                strength = strength,
                            )
                        )
                    }
                } else if (difficulty != Difficulty.INTENSA || !strong) {
                    orbCount++
                    // De vez en cuando un orbe se convierte en power-up (ciclo fijo).
                    val kind = if (orbCount % 16 == 8) powerCycle[(powerIdx++) % powerCycle.size] else NoteKind.ORB
                    add(GameNote(0, t, kind, lane = safeLane, strength = strength))
                }
            }
        } else {
            var lastDir = -1
            var repeat = 0
            for (idx in beats.indices) {
                if (idx < 8) continue
                val t = beats[idx]
                if (t > duration - 0.8f) break
                if (difficulty == Difficulty.SUAVE && idx % 2 == 1) continue
                val strength = strengths.getOrElse(idx) { 0.5f }
                val special = idx % 4 == 0 && strength >= thresh * 0.85f
                var dir = rnd.nextInt(4)
                var guard = 0
                while (dir == lastDir && repeat >= 2 && guard < 6) { dir = rnd.nextInt(4); guard++ }
                if (dir == lastDir) repeat++ else { lastDir = dir; repeat = 1 }
                val gridX = when (dir) {
                    3 -> 0          // izquierda
                    1 -> 2          // derecha
                    else -> rnd.nextInt(3)
                }
                val gridY = when (dir) {
                    0 -> 0          // arriba: fila superior más a menudo
                    2 -> 1
                    else -> rnd.nextInt(2)
                }
                add(
                    GameNote(
                        0, t, if (special) NoteKind.BLOCK_SPECIAL else NoteKind.BLOCK,
                        lane = gridX, dir = dir, gridY = if (dir == 0 && rnd.nextFloat() < 0.7f) 0 else gridY,
                        strength = strength,
                    )
                )
            }
        }
        notes.sortBy { it.time }
        // Reasigna ids en orden de tiempo tras ordenar.
        val ordered = notes.mapIndexed { i, n -> n.copy(id = i) }
        return Level(mode, difficulty, duration, ordered, bpm, period, firstBeat, energyTrack)
    }

    /** Ventana temporal de acierto según dificultad (segundos a cada lado del beat). */
    fun hitWindow(difficulty: Difficulty): Float = when (difficulty) {
        Difficulty.SUAVE -> 0.24f
        Difficulty.NORMAL -> 0.20f
        Difficulty.INTENSA -> 0.16f
    }

    fun multiplierFor(combo: Int): Int = when {
        combo >= 32 -> 8
        combo >= 16 -> 4
        combo >= 8 -> 2
        else -> 1
    }

    /** Diferencia mínima de tiempo a un beat de la rejilla (para pulir la UI de análisis). */
    fun nearestBeatDelta(beats: List<Float>, t: Float): Float =
        beats.minByOrNull { abs(it - t) }?.let { t - it } ?: 0f
}

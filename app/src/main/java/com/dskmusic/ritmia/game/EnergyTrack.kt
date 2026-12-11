package com.dskmusic.ritmia.game

/**
 * Energía musical de la canción, derivada de las fuerzas de beat ya guardadas
 * en la rejilla. Se calcula al generar el nivel: no hace falta reanalizar nada.
 * Los momentos destacados (drops) son los tramos donde la energía sostenida
 * supera el percentil 75 de la canción.
 */
/** Un momento destacado (drop): tramo de segundos con energía alta sostenida. */
data class Moment(val start: Float, val end: Float)

class EnergyTrack(
    val beats: List<Float>,
    val energy: FloatArray,
    val highlights: List<Moment>,
) {
    /** Energía normalizada 0..1 en un instante (interpolada entre beats). */
    fun at(time: Float): Float {
        if (beats.isEmpty() || energy.isEmpty()) return 0.45f
        if (time <= beats.first()) return energy.first()
        if (time >= beats.last()) return energy.last()
        var lo = 0
        var hi = beats.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (beats[mid] <= time) lo = mid + 1 else hi = mid
        }
        val i = lo.coerceIn(1, beats.lastIndex)
        val t0 = beats[i - 1]
        val t1 = beats[i]
        val f = if (t1 > t0) ((time - t0) / (t1 - t0)).coerceIn(0f, 1f) else 0f
        return energy[i - 1] + (energy[i] - energy[i - 1]) * f
    }

    /** Energía de un beat concreto por índice (0,45 si no existe). */
    fun beatEnergy(index: Int): Float = if (index in energy.indices) energy[index] else 0.45f

    /** 1 dentro de un momento destacado, con rampa de 0,4 s en los bordes; 0 fuera. */
    fun surgeAt(time: Float): Float {
        for (r in highlights) {
            if (time >= r.start && time <= r.end) {
                val edge = minOf(time - r.start, r.end - time)
                return (edge / 0.4f).coerceIn(0f, 1f)
            }
        }
        return 0f
    }

    companion object {
        val EMPTY = EnergyTrack(emptyList(), FloatArray(0), emptyList())
    }
}

object EnergyAnalyzer {
    fun build(beats: List<Float>, strengths: List<Float>, duration: Float): EnergyTrack {
        if (beats.isEmpty()) return EnergyTrack.EMPTY
        val n = beats.size
        val raw = FloatArray(n) { strengths.getOrElse(it) { 0.5f } }
        // Suavizado con ventana de ±1,2 s: energía del momento, no de un beat suelto.
        val sm = FloatArray(n)
        var lo = 0
        var hi = 0
        for (i in 0 until n) {
            val t = beats[i]
            while (lo < n && beats[lo] < t - 1.2f) lo++
            if (hi < i) hi = i
            while (hi + 1 < n && beats[hi + 1] <= t + 1.2f) hi++
            var sum = 0f
            for (j in lo..hi) sum += raw[j]
            sm[i] = sum / (hi - lo + 1)
        }
        val sorted = sm.copyOf().sorted()
        fun pct(p: Float): Float = sorted[((sorted.size - 1) * p).toInt().coerceIn(0, sorted.lastIndex)]
        val p10 = pct(0.10f)
        val p75 = pct(0.75f)
        val p95 = pct(0.95f)
        if (p95 - p10 < 0.02f) {
            // Canción plana: energía media constante y sin momentos destacados.
            return EnergyTrack(beats, FloatArray(n) { 0.45f }, emptyList())
        }
        val span = p95 - p10
        val norm = FloatArray(n) { ((sm[it] - p10) / span).coerceIn(0f, 1f) }

        fun segment(a: Int, b: Int): Moment? {
            val s = (beats[a] - 0.4f).coerceAtLeast(0f)
            val e = (beats[b] + 0.4f).coerceAtMost(duration)
            return if (e - s >= 1.5f) Moment(s, e) else null
        }

        // Momentos destacados: tramos sobre el percentil 75, tolerando huecos de hasta 1 s.
        val segs = mutableListOf<Moment>()
        var runStart = -1
        var lastAbove = -1
        for (i in 0 until n) {
            if (sm[i] >= p75) {
                if (runStart < 0) runStart = i
                lastAbove = i
            } else if (runStart >= 0) {
                var resumed = false
                var j = i
                while (j < n && beats[j] <= beats[i] + 1.0f) {
                    if (sm[j] >= p75) {
                        resumed = true
                        break
                    }
                    j++
                }
                if (!resumed) {
                    segment(runStart, lastAbove)?.let { segs.add(it) }
                    runStart = -1
                    lastAbove = -1
                }
            }
        }
        if (runStart >= 0) segment(runStart, lastAbove)?.let { segs.add(it) }
        return EnergyTrack(beats, norm, segs)
    }
}

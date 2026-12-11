package com.dskmusic.ritmia.audio

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** FFT radix-2 en el sitio (re/im de tamaño n, potencia de 2). Copiada de Audia. */
class Fft(private val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { (-sin(2.0 * PI * it / n)).toFloat() }
    private val rev = IntArray(n).also { r ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun transform(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosT[k]; val wi = sinT[k]
                    val xr = re[j + half] * wr - im[j + half] * wi
                    val xi = re[j + half] * wi + im[j + half] * wr
                    re[j + half] = re[j] - xr; im[j + half] = im[j] - xi
                    re[j] += xr; im[j] += xi
                    k += step
                }
                start += size
            }
            size *= 2
        }
    }
}

/** Rejilla de beats detectada: bpm, primer beat (tiempo fuerte), periodo, tiempos y fuerza 0..1 por beat. */
data class BeatGrid(
    val bpm: Double,
    val firstBeat: Float,
    val period: Float,
    val beats: List<Float>,
    val strengths: List<Float>,
)

/** Salida del análisis: rejilla + envolvente de onsets (para reajustar en pantalla) + picos de la forma de onda. */
class AnalysisOut(val grid: BeatGrid, val envelope: FloatArray, val peaks: List<Float>)

/**
 * Detección de beats sin modelos, sobre el mismo flujo espectral de `Analyzer` de Audia.
 * Audia solo devolvía el BPM; aquí se conserva la envolvente y se busca la fase
 * (primer beat y tiempo fuerte) que mejor encaja con los onsets.
 */
object BeatAnalyzer {
    const val TARGET_SR = 22050
    private const val FFT_N = 1024
    // Salto de 1024 a 22050 Hz (~46 ms): la mitad de frames que con 512 y la
    // resolución sobra para colocar beats (la calibración cubre el resto).
    private const val HOP = 1024

    suspend fun analyze(x: FloatArray, sr: Int, durationSec: Float, onProgress: (Float) -> Unit = {}): AnalysisOut {
        val env = onsetEnvelope(x, sr, onProgress)
        val bpm = estimateTempo(env, sr).let { if (it <= 0.0) 120.0 else it }
        val grid = gridFromEnvelope(env, sr, bpm, durationSec)
        return AnalysisOut(grid, env, peaksOf(x, 180))
    }

    /** Envolvente de onsets por flujo espectral (el mismo cálculo que el tempo de Audia). */
    suspend fun onsetEnvelope(x: FloatArray, sr: Int, onProgress: (Float) -> Unit = {}): FloatArray {
        val n = FFT_N
        val hop = HOP
        val frames = if (x.size > n) (x.size - n) / hop else 0
        if (frames < 8) return FloatArray(0)
        val fft = Fft(n)
        val win = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / n)).toFloat() }
        val re = FloatArray(n)
        val im = FloatArray(n)
        val prev = FloatArray(n / 4 + 1)
        val cur = FloatArray(n / 4 + 1)
        val env = FloatArray(frames)
        for (f in 0 until frames) {
            if (f and 255 == 0) {
                coroutineContext.ensureActive()
                onProgress(f.toFloat() / frames.coerceAtLeast(1))
            }
            for (i in 0 until n) { re[i] = x[f * hop + i] * win[i]; im[i] = 0f }
            fft.transform(re, im)
            var flux = 0f
            for (b in 1..n / 4) {
                cur[b] = ln(1f + 100f * sqrt(re[b] * re[b] + im[b] * im[b]) / n)
                val d = cur[b] - prev[b]
                if (d > 0) flux += d
            }
            env[f] = flux
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        // Quita la media local para resaltar los golpes (igual que en Audia;
        // con salto 1024, 22 frames ≈ el mismo segundo que los 43 de Audia).
        val w = 22
        val e2 = FloatArray(frames)
        var acc = 0f
        for (i in 0 until frames) {
            acc += env[i]
            if (i >= w) acc -= env[i - w]
            val m = acc / minOf(i + 1, w)
            e2[i] = max(0f, env[i] - m)
        }
        return e2
    }

    /** Tempo por autocorrelación de la envolvente, 55..210 BPM con preferencia suave por ~120 (como en Audia). */
    fun estimateTempo(env: FloatArray, sr: Int): Double {
        val frames = env.size
        if (frames < 64) return 0.0
        val fps = sr.toDouble() / HOP
        var best = 0.0
        var bestScore = -1.0
        var bpm = 55.0
        while (bpm <= 210.0) {
            val lag = 60.0 * fps / bpm
            val li = lag.toInt()
            val fr = (lag - li).toFloat()
            var s = 0.0
            var i = 0
            while (i + li + 1 < frames) { s += env[i] * (env[i + li] * (1 - fr) + env[i + li + 1] * fr); i++ }
            s /= (frames - li).coerceAtLeast(1)
            val prior = exp(-0.5 * (log2(bpm / 120.0) / 1.5).let { it * it })
            val score = s * prior
            if (score > bestScore) { bestScore = score; best = bpm }
            bpm += 0.25
        }
        return Math.round(octaveFix(env, sr, best) * 10.0) / 10.0
    }

    /** Fuerzas brutas con la mejor fase para un tempo dado (para decidir octavas). */
    private fun strengthsAt(env: FloatArray, sr: Int, bpm: Double): List<Float> {
        if (env.isEmpty()) return emptyList()
        val fps = sr.toDouble() / HOP
        val periodFrames = (fps * 60.0 / bpm).coerceAtLeast(1.0)
        var bestOff = 0.0
        var bestScore = -1.0
        var off = 0.0
        while (off < periodFrames) {
            var s = 0.0
            var count = 0
            var t = off
            while (t < env.size) {
                s += env[t.toInt().coerceIn(0, env.lastIndex)]; count++
                t += periodFrames
            }
            val sc = if (count > 0) s / count else 0.0
            if (sc > bestScore) { bestScore = sc; bestOff = off }
            off += 0.5
        }
        val out = ArrayList<Float>()
        var t = bestOff
        while (t < env.size) {
            val i = t.toInt()
            var m = 0f
            for (k in maxOf(0, i - 1)..minOf(env.lastIndex, i + 1)) m = maxOf(m, env[k])
            out.add(m)
            t += periodFrames
        }
        return out
    }

    /** min/max entre beats pares e impares: cerca de 1 si no sobra ni falta ninguno. */
    private fun parityRatio(s: List<Float>): Double {
        if (s.size < 16) return 0.0
        var eSum = 0.0; var eCount = 0
        var oSum = 0.0; var oCount = 0
        s.forEachIndexed { i, v -> if (i % 2 == 0) { eSum += v; eCount++ } else { oSum += v; oCount++ } }
        val me = eSum / eCount.coerceAtLeast(1)
        val mo = oSum / oCount.coerceAtLeast(1)
        val hi = maxOf(me, mo)
        return if (hi > 0) minOf(me, mo) / hi else 0.0
    }

    /** Error clásico de octava (house a 120 detectado a 60): si al doblar el tempo los beats
     *  intermedios tienen fuerza comparable, el bueno es el doble. Y al revés si es muy rápido. */
    private fun octaveFix(env: FloatArray, sr: Int, bpmIn: Double): Double {
        var bpm = bpmIn
        while (bpm > 0.0 && bpm < 100.0 && bpm * 2 <= 210.0) {
            if (parityRatio(strengthsAt(env, sr, bpm * 2)) < 0.62) break
            bpm *= 2
        }
        while (bpm > 175.0) {
            if (parityRatio(strengthsAt(env, sr, bpm)) >= 0.55) break
            bpm /= 2
        }
        return bpm
    }

    /** Rejilla para un BPM dado: busca la fase que maximiza la energía en los beats y el tiempo fuerte. */
    fun gridFromEnvelope(env: FloatArray, sr: Int, bpmIn: Double, durationSec: Float): BeatGrid {
        val bpm = bpmIn.coerceIn(40.0, 240.0)
        val period = (60.0 / bpm).toFloat()
        val fps = sr.toFloat() / HOP
        val dur = if (durationSec > 0f) durationSec else env.size / fps
        if (env.isEmpty()) {
            val beats = generateSequence(0f) { it + period }.takeWhile { it < dur }.toList()
            return BeatGrid(bpm, 0f, period, beats, beats.map { 0.5f })
        }
        val periodFrames = (fps * period).coerceAtLeast(1f)
        var bestOff = 0f
        var bestScore = -1.0
        var off = 0f
        while (off < periodFrames) {
            var s = 0.0
            var count = 0
            var t = off
            while (t < env.size) {
                val i = t.toInt().coerceIn(0, env.lastIndex)
                s += env[i]; count++
                t += periodFrames
            }
            val sc = if (count > 0) s / count else 0.0
            if (sc > bestScore) { bestScore = sc; bestOff = off }
            off += 0.5f
        }
        fun rawStrengths(firstFrame: Float): List<Float> {
            val out = ArrayList<Float>()
            var t = firstFrame
            while (t / fps < dur && t < env.size + periodFrames) {
                val i = t.toInt()
                var m = 0f
                for (k in max(0, i - 1)..minOf(env.lastIndex, i + 1)) m = max(m, env[k])
                out.add(m)
                t += periodFrames
            }
            return out
        }
        var firstFrame = bestOff
        val raw0 = rawStrengths(firstFrame)
        // Tiempo fuerte: entre las 4 fases, la de mayor suma cada 4 beats.
        var shift = 0
        var shiftScore = -1f
        for (s in 0..3) {
            var sum = 0f
            var i = s
            while (i < raw0.size) { sum += raw0[i]; i += 4 }
            if (sum > shiftScore) { shiftScore = sum; shift = s }
        }
        firstFrame += shift * periodFrames
        var beats = ArrayList<Float>()
        var strengths = rawStrengths(firstFrame)
        var tSec = firstFrame / fps
        while (tSec < dur) { beats.add(tSec); tSec += period }
        if (beats.size > strengths.size) strengths = strengths + List(beats.size - strengths.size) { 0f }
        if (strengths.size > beats.size) strengths = strengths.take(beats.size)
        val maxS = strengths.maxOrNull() ?: 1f
        val norm = if (maxS > 0f) strengths.map { (it / maxS).coerceIn(0f, 1f) } else strengths.map { 0.5f }
        return BeatGrid(bpm, beats.firstOrNull() ?: 0f, period, beats, norm)
    }

    /** Desplaza una rejilla ya guardada en milisegundos (el ajuste fino de la pantalla de análisis). */
    fun shiftedGrid(old: BeatGrid, deltaSec: Float, durationSec: Float): BeatGrid {
        val pairs = old.beats.zip(old.strengths).map { (it.first + deltaSec) to it.second }
            .filter { it.first >= 0f && it.first < durationSec }
        val beats = pairs.map { it.first }
        return BeatGrid(old.bpm, beats.firstOrNull() ?: 0f, old.period, beats, pairs.map { it.second })
    }

    /** Rejilla con otro BPM (botones ×2, ÷2 y slider) anclada en el primer beat guardado. */
    fun retimedGrid(old: BeatGrid, newBpmIn: Double, durationSec: Float): BeatGrid {
        val bpm = newBpmIn.coerceIn(40.0, 240.0)
        val period = (60.0 / bpm).toFloat()
        val anchor = old.beats.firstOrNull() ?: 0f
        val beats = ArrayList<Float>()
        val strengths = ArrayList<Float>()
        var t = anchor
        while (t < durationSec) {
            beats.add(t)
            val near = old.beats.zip(old.strengths).minByOrNull { kotlin.math.abs(it.first - t) }
            strengths.add(if (near != null && kotlin.math.abs(near.first - t) < 0.15f) near.second else 0.4f)
            t += period
        }
        return BeatGrid(bpm, anchor, period, beats, strengths)
    }

    /** Picos 0..1 directamente del PCM (sin remuestrear: para canciones con rejilla ya calculada). */
    fun peaksOfPcm(pcm: Pcm, buckets: Int): List<Float> {
        val frames = pcm.frames
        if (frames <= 0) return List(buckets) { 0f }
        val ch = pcm.channels.coerceAtLeast(1)
        val per = max(1, frames / buckets)
        return (0 until buckets).map { b ->
            var m = 0
            val from = b * per
            val to = minOf(frames, from + per)
            for (f in from until to) {
                val base = f * ch
                for (c in 0 until ch) {
                    val v = pcm.data[base + c].toInt()
                    val a = if (v < 0) -v else v
                    if (a > m) m = a
                }
            }
            (m / 32768f).coerceIn(0f, 1f)
        }
    }

    /** Picos 0..1 para dibujar la forma de onda. */
    fun peaksOf(x: FloatArray, buckets: Int): List<Float> {
        if (x.isEmpty()) return List(buckets) { 0f }
        val per = max(1, x.size / buckets)
        return (0 until buckets).map { b ->
            var m = 0f
            val from = b * per
            val to = minOf(x.size, from + per)
            for (i in from until to) { val a = kotlin.math.abs(x[i]); if (a > m) m = a }
            m.coerceIn(0f, 1f)
        }
    }
}

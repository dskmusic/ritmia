package com.dskmusic.ritmia.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import java.io.File
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.sin

/**
 * Kits de efectos de sonido de la partida (se eligen al preparar la partida y
 * se guardan como preferencia). Los kits 1-7 se sintetizan (la subcarpeta con
 * nombre de kit en minúsculas sobrescribe ese kit si trae el .mp3). El kit MP3
 * usa los .mp3 de la raíz y rellena los huecos con el kit 1. El sonido finish
 * no se sintetiza nunca: solo suena si existe su .mp3. MUTE no suena nunca.
 * Nombres: collect, perfect, powerup, shield_up, absorb, hit, escape, portal, finish.
 */
enum class SfxSet {
    // Kits 1-7 sintetizados en orden; MUTE es el silencio final y MP3 el kit de archivos (sustituye al 7 si hay .mp3 en la raíz).
    CLASICO, NEON, CRISTAL, PROFUNDO, PLUCK, PAD, BOOM, MUTE, MP3;

    companion object {
        fun fromInt(i: Int): SfxSet = entries.getOrNull(i) ?: CLASICO
    }
}

object Sfx {
    private val players = mutableMapOf<String, MediaPlayer>()
    @Volatile private var prepared = false

    @Synchronized
    fun prepare(ctx: Context) {
        if (prepared) return
        prepared = true
        val app = ctx.applicationContext
        runCatching {
            // La raíz de assets/sfx alimenta el kit MP3; cada subcarpeta con
            // nombre de kit en minúsculas sobrescribe ese kit sintetizado.
            loadFolder(app, "sfx", "root")
            SfxSet.entries.forEach { set ->
                if (set != SfxSet.CLASICO && set != SfxSet.MUTE && set != SfxSet.MP3) {
                    loadFolder(app, "sfx/${set.name.lowercase()}", set.name.lowercase())
                }
            }
        }
    }

    /** Hay al menos un .mp3 en la raíz de assets/sfx (el kit MP3 está disponible). */
    fun hasRootSounds(): Boolean = players.keys.any { it.startsWith("root/") }

    private fun loadFolder(app: Context, path: String, keyPrefix: String) {
        val names = app.assets.list(path)?.toList() ?: return
        for (name in names) {
            if (!name.endsWith(".mp3", ignoreCase = true)) continue
            val key = name.substringBeforeLast('.').lowercase()
            val file = runCatching {
                val f = File(app.cacheDir, "sfx_${keyPrefix}_$name")
                app.assets.open("$path/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
                if (f.length() > 2048L) f else null
            }.getOrNull() ?: continue
            val player = runCatching {
                MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setVolume(0.8f, 0.8f)
                    prepare()
                }
            }.getOrNull() ?: continue
            players["$keyPrefix/$key"] = player
        }
    }

    fun play(ctx: Context, name: String, set: SfxSet = SfxSet.CLASICO) {
        if (set == SfxSet.MUTE) return // Altavoz final: silencio total, ni archivos ni síntesis
        if (set == SfxSet.MP3) {
            // Kit MP3: archivo de la raíz si existe; si falta ese sonido, rellena el kit 1.
            val p = players["root/$name"]
            if (p != null) {
                playPlayer(p)
                return
            }
            synth(name, SfxSet.CLASICO)
            return
        }
        // Kits sintetizados: archivo de su subcarpeta si existe; si no, síntesis del kit.
        val p = players["${set.name.lowercase()}/$name"]
        if (p != null) {
            playPlayer(p)
            return
        }
        synth(name, set)
    }

    private fun playPlayer(p: MediaPlayer) {
        runCatching {
            if (p.isPlaying) p.seekTo(0)
            p.start()
        }
    }

    private fun synth(name: String, set: SfxSet) {
        val spec = specFor(set, name) ?: return
        Thread {
            for (note in spec.notes) playTone(note, spec)
        }.start()
    }

    private enum class Wave { SINE, SQUARE, TRIANGLE, SAW, NOISE }

    private data class Note(val f1: Float, val f2: Float, val ms: Int)

    private data class Spec(
        val notes: List<Note>,
        val wave: Wave = Wave.SINE,
        val volume: Float = 0.45f,
        val harmonic: Float = 0f,
        /** Milisegundos iniciales de ruido (ataque de choque) antes del cuerpo tonal. */
        val noiseBurstMs: Int = 0,
    )

    private fun n(f1: Float, f2: Float, ms: Int) = Note(f1, f2, ms)

    /** Tabla de síntesis por kit. El Clásico reproduce los sonidos de siempre. */
    private fun specFor(set: SfxSet, name: String): Spec? = when (set) {
        SfxSet.MUTE, SfxSet.MP3 -> null
        SfxSet.CLASICO -> when (name) {
            "collect" -> Spec(listOf(n(880f, 990f, 80)))
            "escape" -> Spec(listOf(n(620f, 380f, 120)), volume = 0.35f)
            "perfect" -> Spec(listOf(n(1320f, 1760f, 110)))
            "powerup" -> Spec(listOf(n(660f, 660f, 70), n(880f, 880f, 70), n(1320f, 1320f, 150)))
            "shield_up" -> Spec(listOf(n(520f, 780f, 150)))
            "absorb" -> Spec(listOf(n(1400f, 350f, 170)), wave = Wave.SQUARE)
            // Choque: ataque de ruido + cuerpo cuadrado grave con caída, casi al máximo
            "hit" -> Spec(listOf(n(190f, 38f, 240)), wave = Wave.SQUARE, volume = 0.95f, noiseBurstMs = 50)
            "portal" -> Spec(listOf(n(220f, 1500f, 1000)), volume = 0.32f)
            else -> null
        }
        SfxSet.NEON -> when (name) {
            "collect" -> Spec(listOf(n(990f, 1568f, 65)), wave = Wave.SQUARE, volume = 0.5f)
            "escape" -> Spec(listOf(n(740f, 420f, 95)), wave = Wave.SQUARE, volume = 0.28f)
            "perfect" -> Spec(listOf(n(1480f, 2093f, 100)), wave = Wave.SAW, volume = 0.5f)
            "powerup" -> Spec(listOf(n(587f, 587f, 45), n(880f, 880f, 45), n(1318f, 1318f, 110)), wave = Wave.SQUARE, volume = 0.5f)
            "shield_up" -> Spec(listOf(n(392f, 587f, 150)), wave = Wave.SAW, volume = 0.45f)
            "absorb" -> Spec(listOf(n(1700f, 300f, 150)), wave = Wave.SQUARE, volume = 0.5f)
            "hit" -> Spec(listOf(n(250f, 35f, 240)), wave = Wave.SAW, volume = 0.9f, noiseBurstMs = 45)
            "portal" -> Spec(listOf(n(196f, 1568f, 1000)), wave = Wave.SAW, volume = 0.3f)
            else -> null
        }
        SfxSet.CRISTAL -> when (name) {
            "collect" -> Spec(listOf(n(1174f, 1318f, 90)), volume = 0.5f, harmonic = 0.45f)
            "escape" -> Spec(listOf(n(880f, 520f, 115)), volume = 0.32f, harmonic = 0.35f)
            "perfect" -> Spec(listOf(n(1760f, 2349f, 120)), volume = 0.55f, harmonic = 0.45f)
            "powerup" -> Spec(listOf(n(784f, 784f, 70), n(1046f, 1046f, 70), n(1568f, 1568f, 140)), volume = 0.5f, harmonic = 0.4f)
            "shield_up" -> Spec(listOf(n(659f, 987f, 150)), volume = 0.5f, harmonic = 0.4f)
            "absorb" -> Spec(listOf(n(2093f, 523f, 150)), volume = 0.5f, harmonic = 0.3f)
            "hit" -> Spec(listOf(n(210f, 55f, 240)), wave = Wave.TRIANGLE, volume = 0.9f, harmonic = 0.25f, noiseBurstMs = 40)
            "portal" -> Spec(listOf(n(262f, 1318f, 1200)), volume = 0.3f, harmonic = 0.35f)
            else -> null
        }
        SfxSet.PROFUNDO -> when (name) {
            "collect" -> Spec(listOf(n(440f, 523f, 100)), wave = Wave.TRIANGLE, volume = 0.6f)
            "escape" -> Spec(listOf(n(330f, 200f, 135)), wave = Wave.TRIANGLE, volume = 0.38f)
            "perfect" -> Spec(listOf(n(659f, 880f, 130)), wave = Wave.TRIANGLE, volume = 0.6f)
            "powerup" -> Spec(listOf(n(392f, 392f, 70), n(523f, 523f, 70), n(659f, 659f, 140)), wave = Wave.TRIANGLE, volume = 0.55f)
            "shield_up" -> Spec(listOf(n(262f, 392f, 160)), wave = Wave.TRIANGLE, volume = 0.55f)
            "absorb" -> Spec(listOf(n(880f, 175f, 160)), volume = 0.6f)
            "hit" -> Spec(listOf(n(130f, 32f, 260)), wave = Wave.SQUARE, volume = 0.95f, noiseBurstMs = 60)
            "portal" -> Spec(listOf(n(110f, 740f, 1100)), wave = Wave.TRIANGLE, volume = 0.35f)
            else -> null
        }
        // Pluck: punteos triangulares cortos con caída de tono.
        SfxSet.PLUCK -> when (name) {
            "collect" -> Spec(listOf(n(880f, 587f, 70)), wave = Wave.TRIANGLE, volume = 0.5f)
            "escape" -> Spec(listOf(n(587f, 349f, 110)), wave = Wave.TRIANGLE, volume = 0.32f)
            "perfect" -> Spec(listOf(n(1174f, 784f, 90)), wave = Wave.TRIANGLE, volume = 0.55f, harmonic = 0.25f)
            "powerup" -> Spec(listOf(n(587f, 392f, 60), n(784f, 523f, 60), n(1046f, 698f, 110)), wave = Wave.TRIANGLE, volume = 0.5f, harmonic = 0.2f)
            "shield_up" -> Spec(listOf(n(440f, 587f, 120)), wave = Wave.TRIANGLE, volume = 0.5f)
            "absorb" -> Spec(listOf(n(1318f, 440f, 130)), wave = Wave.TRIANGLE, volume = 0.5f)
            "hit" -> Spec(listOf(n(340f, 85f, 210)), wave = Wave.TRIANGLE, volume = 0.9f, noiseBurstMs = 45)
            "portal" -> Spec(listOf(n(220f, 1174f, 1000)), wave = Wave.TRIANGLE, volume = 0.3f)
            else -> null
        }
        // Calma: tonos senoidales suaves y largos.
        SfxSet.PAD -> when (name) {
            "collect" -> Spec(listOf(n(660f, 880f, 110)), volume = 0.42f, harmonic = 0.2f)
            "escape" -> Spec(listOf(n(523f, 392f, 150)), volume = 0.30f, harmonic = 0.15f)
            "perfect" -> Spec(listOf(n(990f, 1320f, 140)), volume = 0.45f, harmonic = 0.2f)
            "powerup" -> Spec(listOf(n(523f, 523f, 80), n(659f, 659f, 80), n(784f, 784f, 150)), volume = 0.42f, harmonic = 0.2f)
            "shield_up" -> Spec(listOf(n(440f, 660f, 180)), volume = 0.42f, harmonic = 0.2f)
            "absorb" -> Spec(listOf(n(990f, 330f, 170)), volume = 0.45f)
            "hit" -> Spec(listOf(n(165f, 50f, 260)), volume = 0.9f, harmonic = 0.2f, noiseBurstMs = 35)
            "portal" -> Spec(listOf(n(220f, 880f, 1400)), volume = 0.3f, harmonic = 0.25f)
            else -> null
        }
        // Impacto: bombos senoidales profundos con caída rápida.
        SfxSet.BOOM -> when (name) {
            "collect" -> Spec(listOf(n(196f, 98f, 90)), volume = 0.6f)
            "escape" -> Spec(listOf(n(147f, 73f, 140)), volume = 0.4f)
            "perfect" -> Spec(listOf(n(262f, 131f, 110)), volume = 0.65f)
            "powerup" -> Spec(listOf(n(147f, 73f, 130), n(196f, 98f, 150)), volume = 0.6f)
            "shield_up" -> Spec(listOf(n(174f, 87f, 160)), volume = 0.6f)
            "absorb" -> Spec(listOf(n(220f, 110f, 150)), volume = 0.65f)
            "hit" -> Spec(listOf(n(140f, 30f, 320)), volume = 0.95f, harmonic = 0.15f, noiseBurstMs = 55)
            "portal" -> Spec(listOf(n(98f, 392f, 1100)), volume = 0.35f)
            else -> null
        }
    }

    private fun playTone(note: Note, spec: Spec) {
        val sr = 22050
        val count = (sr * note.ms / 1000).coerceAtLeast(1)
        val buf = ShortArray(count)
        var phase = 0.0
        val burstCount = (sr * spec.noiseBurstMs / 1000).coerceIn(0, count)
        val noiseGen = kotlin.random.Random(note.f1.toInt() * 31 + note.ms * 7)
        var freq = note.f1.toDouble()
        val step = (note.f2 - note.f1).toDouble() / count
        for (i in 0 until count) {
            val t01 = i.toDouble() / count
            val env = (1.0 - t01) * (1.0 - t01 * 0.6)
            val s = sin(phase)
            var v = when (spec.wave) {
                Wave.SINE -> s
                Wave.SQUARE -> if (s >= 0.0) 0.6 else -0.6
                Wave.TRIANGLE -> (2.0 / PI) * asin(s.coerceIn(-1.0, 1.0)) * 0.85
                Wave.SAW -> (((phase / (2.0 * PI)) % 1.0) * 2.0 - 1.0) * 0.55
                Wave.NOISE -> noiseGen.nextDouble() * 2.0 - 1.0
            }
            if (i < burstCount) v = noiseGen.nextDouble() * 2.0 - 1.0
            if (spec.harmonic > 0f) v += spec.harmonic * sin(phase * 2.0)
            buf[i] = (v * env * spec.volume * 32767 / (1.0 + spec.harmonic))
                .toInt().coerceIn(-32768, 32767).toShort()
            phase += 2.0 * PI * freq / sr
            freq += step
        }
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setBufferSizeInBytes(count * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return
        runCatching {
            track.write(buf, 0, count)
            track.play()
            Thread.sleep(note.ms.toLong() + 60)
            track.stop()
        }
        runCatching { track.release() }
    }
}

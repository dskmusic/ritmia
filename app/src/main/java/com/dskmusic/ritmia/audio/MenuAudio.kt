package com.dskmusic.ritmia.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/** Reproductor de la música del menú (MediaPlayer o el bucle PCM sin cortes). */
interface MenuPlayer {
    fun start()
    fun pause()
    val isPlaying: Boolean
    fun setVolume(left: Float, right: Float)
    fun release()
}

/**
 * Bucle perfecto del menú: el mp3 se decodifica una vez a PCM, se le aplica un
 * fundido circular de 80 ms en la costura (el final se mezcla con el principio)
 * y un hilo alimenta el AudioTrack sin parar. Sin huecos ni chasquidos al repetir,
 * que son los que tenía MediaPlayer al volver a decodificar en cada vuelta.
 */
class LoopTrackPlayer private constructor(
    private val track: AudioTrack,
    private val loop: ShortArray,
    private val channels: Int,
) : MenuPlayer {
    @Volatile
    private var running = true
    private var writer: Thread? = null

    override val isPlaying: Boolean
        get() = track.playState == AudioTrack.PLAYSTATE_PLAYING

    override fun start() {
        runCatching { track.play() }
        if (writer == null) {
            writer = Thread { pump() }.apply {
                isDaemon = true
                start()
            }
        }
    }

    override fun pause() {
        runCatching { track.pause() }
    }

    override fun setVolume(left: Float, right: Float) {
        runCatching { track.setVolume(left) }
    }

    override fun release() {
        running = false
        runCatching { track.stop() }
        runCatching { track.release() }
        writer = null
    }

    private fun pump() {
        val ch = channels
        var pos = 0
        val chunk = 4096 * ch
        while (running) {
            val n = minOf(chunk, loop.size - pos)
            val wr = track.write(loop, pos, n, AudioTrack.WRITE_BLOCKING)
            if (wr < 0) {
                if (!running) break else continue
            }
            pos += wr
            if (pos >= loop.size) pos = 0
        }
    }

    companion object {
        fun create(pcm: Pcm): LoopTrackPlayer {
            val ch = pcm.channels.coerceAtLeast(1)
            val loop = pcm.data.copyOf()
            val frames = pcm.frames
            val fadeFrames = (pcm.rate * 0.08f).toInt().coerceIn(0, frames / 2)
            if (fadeFrames > 0) {
                val n = fadeFrames * ch
                val total = loop.size
                for (i in 0 until n) {
                    val wFade = i.toFloat() / n
                    val head = loop[i].toFloat()
                    val tail = loop[total - n + i].toFloat()
                    loop[i] = (tail * (1f - wFade) + head * wFade)
                        .toInt().coerceIn(-32768, 32767).toShort()
                }
            }
            val mask = if (ch >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(pcm.rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(mask)
                        .build(),
                )
                .setBufferSizeInBytes(pcm.rate * ch * 2 * 3)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.setVolume(0.7f)
            return LoopTrackPlayer(track, loop, ch)
        }
    }
}

/**
 * Música del menú accesible desde otras pantallas (p. ej. la vista previa de la
 * biblioteca): bajar el volumen con fundido y pausar; al volver, seguir con fundido
 * de subida. Solo actúa si la música estaba sonando. El volumen base del menú es 0,7.
 */
object MenuAudio {
    @Volatile
    var player: MenuPlayer? = null

    private val handler = Handler(Looper.getMainLooper())
    private var vol = 0.7f
    private var wasPlaying = false
    private var ducked = false
    private var token = 0

    @Synchronized
    fun attach(p: MenuPlayer?) {
        player = p
        vol = 0.7f
        wasPlaying = false
        ducked = false
        token++
    }

    @Synchronized
    fun detach(p: MenuPlayer?) {
        if (player === p) {
            player = null
            token++
        }
    }

    /** Baja el volumen con fundido y pausa (solo si estaba sonando).
     *  Si ya está bajada (p. ej. al cambiar de una previa a otra), no toca el recuerdo. */
    fun duck() {
        val p = player ?: return
        if (runCatching { p.isPlaying }.getOrDefault(false)) wasPlaying = true
        if (!wasPlaying || ducked) return
        ducked = true
        fadeTo(0f, 550L) { runCatching { p.pause() } }
    }

    /** Vuelve a sonar con fundido de subida (solo si sonaba antes de bajar). */
    fun restore() {
        val p = player ?: return
        if (!ducked) return
        ducked = false
        wasPlaying = false
        runCatching { p.start() }
        fadeTo(0.7f, 650L)
    }

    private fun fadeTo(target: Float, durMs: Long, after: (() -> Unit)? = null) {
        val my = synchronized(this) { ++token }
        val from = vol
        val start = System.currentTimeMillis()
        val step = object : Runnable {
            override fun run() {
                synchronized(this@MenuAudio) {
                    if (my != token) return
                    val p = player ?: return
                    val t = ((System.currentTimeMillis() - start).toFloat() / durMs).coerceIn(0f, 1f)
                    vol = from + (target - from) * t
                    runCatching { p.setVolume(vol, vol) }
                    if (t < 1f) {
                        handler.postDelayed(this, 40)
                    } else {
                        after?.invoke()
                    }
                }
            }
        }
        handler.post(step)
    }
}

/**
 * La música de la partida sigue sonando en bucle en la pantalla de puntuación
 * (Resultados): GameScreen entrega aquí su reproductor al terminar la partida
 * y MainActivity lo para al salir de Resultados, donde vuelve la música de menú.
 */
object MatchAudio {
    @Volatile private var player: PcmPlayer? = null
    @Volatile private var source: FilePcmSource? = null
    @Volatile private var resumePos = 0
    @Volatile private var backgroundPaused = false

    @Synchronized fun owns(p: PcmPlayer): Boolean = player === p

    @Synchronized fun take(p: PcmPlayer, s: FilePcmSource) {
        stopLocked()
        player = p
        source = s
        backgroundPaused = false
    }

    /** Para el bucle y cierra el origen. Idempotente. */
    @Synchronized fun stop() = stopLocked()

    private fun stopLocked() {
        val p = player
        val s = source
        player = null
        source = null
        backgroundPaused = false
        runCatching { p?.pause() }
        runCatching { s?.close() }
    }

    @Synchronized fun pauseForBackground() {
        val p = player ?: return
        if (p.isPlaying) {
            resumePos = p.position()
            runCatching { p.pause() }
            backgroundPaused = true
        }
    }

    @Synchronized fun resumeFromBackground() {
        val p = player ?: return
        if (backgroundPaused) {
            backgroundPaused = false
            runCatching { p.play(resumePos) }
        }
    }
}

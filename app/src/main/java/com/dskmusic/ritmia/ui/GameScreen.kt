package com.dskmusic.ritmia.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dskmusic.ritmia.RitmiaApp
import androidx.compose.ui.draw.alpha
import com.dskmusic.ritmia.audio.FilePcmSource
import com.dskmusic.ritmia.audio.Sfx
import com.dskmusic.ritmia.audio.SfxSet
import com.dskmusic.ritmia.audio.PcmPlayer
import com.dskmusic.ritmia.audio.MatchAudio
import com.dskmusic.ritmia.data.BestEntry
import com.dskmusic.ritmia.game.Difficulty
import com.dskmusic.ritmia.game.GameMode
import com.dskmusic.ritmia.game.GameNote
import com.dskmusic.ritmia.game.GameResult
import com.dskmusic.ritmia.game.LevelGenerator
import com.dskmusic.ritmia.game.NoteKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private data class Particle(val start: Float, val lane: Int, val gridY: Int, val gold: Boolean, val bad: Boolean)

/** Muestra del carril fantasma: instante, posición de carril (0..2), salto (0..1) y agachada. */
private data class GhostSample(val t: Float, val lane: Float, val jump: Float, val duck: Boolean)

/** Semillas de las partículas de aspiración previa a un drop (ángulo, radio, fase). */
private val SuckSeeds = Random(99).let { r -> List(48) { Triple(r.nextFloat() * 6.283f, r.nextFloat(), r.nextFloat()) } }

/** Semillas del clima ambiental sutil (x, y, velocidad) según el escenario. */
private val WeatherSeeds = Random(7).let { r -> List(36) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }

/** Punto de un carril fraccionario (0..2) a profundidad p, incluso más allá de la nave (p > 1). */
private fun laneFloatPoint(geom: TrackGeom, laneF: Float, p: Float): Offset {
    val e = p.coerceIn(0f, 1.4f).pow(1.7f)
    fun pt(lane: Int): Offset {
        val a = geom.laneHorizon[lane]
        val b = geom.laneBottom[lane]
        return Offset(a.x + (b.x - a.x) * e, a.y + (b.y - a.y) * e)
    }
    val left = pt(0)
    val right = pt(2)
    val f = laneF.coerceIn(0f, 2f) / 2f
    return Offset(left.x + (right.x - left.x) * f, left.y + (right.y - left.y) * f)
}

private fun buzz(ctx: Context, ms: Long) {
    runCatching {
        val v = ctx.getSystemService(Vibrator::class.java) ?: return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

private fun cutFinalPos(size: Size, note: GameNote): Offset {
    val xs = listOf(0.22f, 0.50f, 0.78f)
    val ys = listOf(0.34f, 0.60f)
    return Offset(size.width * xs[note.lane.coerceIn(0, 2)], size.height * ys[note.gridY.coerceIn(0, 1)])
}

@Composable
fun GameScreen(
    request: PlayRequest,
    nonce: Int,
    onFinish: (GameResult) -> Unit,
    onExitPrepare: () -> Unit,
    onExitLibrary: () -> Unit,
    onSkipTo: (PlayRequest) -> Unit,
) {
    val ctx = LocalContext.current
    val store = RitmiaApp.store
    val prefs = RitmiaApp.prefs
    val sfxSet = SfxSet.fromInt(prefs.sfxKit)
    val accent = Color(prefs.accent)
    val song = remember(request.songId, nonce) { store.get(request.songId) }
    // Carátula del ID3 para el vinilo del portal final (si la canción la trae)
    val coverBmp = remember(request.songId, nonce) {
        runCatching {
            val f = song?.let { store.coverFile(it) } ?: return@runCatching null
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }
    // Desenfoque del fondo durante la pausa (API 31+; en versiones viejas, solo oscurece)
    val pauseBlur = remember {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            android.graphics.RenderEffect.createBlurEffect(18f, 18f, android.graphics.Shader.TileMode.CLAMP)
        } else {
            null
        }
    }
    if (song == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar(txt("Juego", "Game"), onBack = onExitPrepare)
            EmptyState(
                Icons.Default.PlayArrow,
                txt("Canción no encontrada", "Song not found"),
                txt("Vuelve a la biblioteca y prueba con otra canción.", "Go back to your library and try another song."),
            )
        }
        return
    }
    val level = remember(request.songId, nonce, request.mode, request.difficulty) {
        LevelGenerator.generate(song, request.mode, request.difficulty, request.maxDurationSec)
    }
    var sceneKind by remember(request.songId, nonce) {
        mutableStateOf(SceneKind.fromChoice(request.sceneChoice))
    }
    val reduce = prefs.reduceEffects
    val zen = prefs.zenMode
    val win = LevelGenerator.hitWindow(request.difficulty)
    val jumpDur = (level.period * 1.4f).coerceIn(0.38f, 0.70f)
    val duckDur = (level.period * 1.2f).coerceIn(0.34f, 0.62f)
    // Empezar en el drop (opción de Preparar): arranca 2 s antes del primer momento destacado.
    val startSec = if (prefs.startAtDrop) {
        val drop = level.energyTrack.highlights.firstOrNull()?.start ?: 0f
        val s = (drop - 2f).coerceAtLeast(0f)
        if (s > 0f && s < level.duration - 6f) s else 0f
    } else 0f

    // Estado de partida (snapshot para el HUD; conjuntos y partículas se leen en cada frame)
    var nowSec by remember(request.songId, nonce) { mutableFloatStateOf(0f) }
    var paused by remember(request.songId, nonce) { mutableStateOf(false) }
    var pausedFrame by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var finished by remember(request.songId, nonce) { mutableStateOf(false) }
    var score by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var combo by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var comboMax by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var perfect by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var good by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var miss by remember(request.songId, nonce) { mutableIntStateOf(0) }
    var energy by remember(request.songId, nonce) { mutableIntStateOf(100) }
    var shieldOn by remember(request.songId, nonce) { mutableStateOf(false) }
    var shieldExpiresAt by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    var magnetUntil by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    var boostUntil by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    var ghostUntil by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    var slowUntil by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    var bannerKind by remember(request.songId, nonce) { mutableStateOf<NoteKind?>(null) }
    var bannerAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    // Texto elegante discreto (perfectos y saltos de combo), separado del cartel de bonus
    var feedbackText by remember(request.songId, nonce) { mutableStateOf("") }
    var feedbackAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    var feedbackGold by remember(request.songId, nonce) { mutableStateOf(true) }
    var countdown by remember(request.songId, nonce) { mutableIntStateOf(3) }
    var countElapsed by remember(request.songId, nonce) { mutableFloatStateOf(0f) }
    var fading by remember(request.songId, nonce) { mutableStateOf(false) }
    var fadeElapsed by remember(request.songId, nonce) { mutableFloatStateOf(0f) }
    var lastMissAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    // Golpe visual al chocar contra un muro: la pantalla vibra unos 0,6 s decayendo.
    var crashAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    var crashAmp by remember(request.songId, nonce) { mutableFloatStateOf(1f) }
    var ending by remember(request.songId, nonce) { mutableStateOf(false) }
    var endElapsed by remember(request.songId, nonce) { mutableFloatStateOf(0f) }
    var lane by remember(request.songId, nonce) { mutableIntStateOf(1) }
    var jumpStart by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    var duckStart by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    var laneChangeAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    var wrongNoteId by remember(request.songId, nonce) { mutableIntStateOf(-1) }
    var wrongAt by remember(request.songId, nonce) { mutableFloatStateOf(-10f) }
    val judged = remember(request.songId, nonce) { mutableSetOf<Int>() }
    val hitIds = remember(request.songId, nonce) { mutableSetOf<Int>() }
    if (startSec > 0f) {
        // Lo anterior al arranque en el drop no cuenta ni se dibuja.
        remember(request.songId, nonce, startSec) {
            level.notes.filter { it.time < startSec }.forEach { judged.add(it.id); hitIds.add(it.id) }
            true
        }
    }
    // Carril fantasma: la pasada actual se graba siempre y se guarda si es récord;
    // la guardada de la mejor pasada se carga para mostrarla como sombra.
    val recordedRun = remember(request.songId, nonce) { mutableListOf<GhostSample>() }
    var lastGhostSampleAt by remember(request.songId, nonce) { mutableFloatStateOf(-1f) }
    val ghostRun = remember(request.songId, nonce, request.mode, request.difficulty) {
        store.loadGhost(song.id, request.mode.ordinal, request.difficulty.ordinal)
            ?.lines()?.mapNotNull { line ->
                val p = line.split(",")
                if (p.size != 4) return@mapNotNull null
                val tOk = p[0].toFloatOrNull()
                val laneOk = p[1].toFloatOrNull()
                val jumpOk = p[2].toFloatOrNull()
                if (tOk == null || laneOk == null || jumpOk == null) return@mapNotNull null
                GhostSample(tOk, laneOk, jumpOk, p[3] == "1")
            } ?: emptyList()
    }

    fun ghostSampleAt(time: Float): GhostSample? {
        if (ghostRun.isEmpty() || time < ghostRun.first().t || time > ghostRun.last().t) return null
        val next = ghostRun.firstOrNull { it.t >= time } ?: return null
        val idx = ghostRun.indexOf(next)
        if (idx <= 0) return next
        val prev = ghostRun[idx - 1]
        val span = next.t - prev.t
        if (span <= 0f) return next
        val f = ((time - prev.t) / span).coerceIn(0f, 1f)
        return GhostSample(
            time,
            prev.lane + (next.lane - prev.lane) * f,
            prev.jump + (next.jump - prev.jump) * f,
            if (f < 0.5f) prev.duck else next.duck,
        )
    }
    val particles = remember(request.songId, nonce) { mutableListOf<Particle>() }
    // Destellos de energía: instantes de beat en que nació cada anillo
    val bursts = remember(request.songId, nonce) { mutableListOf<Float>() }
    val lastBeatIdx = remember(request.songId, nonce) { intArrayOf(-1) }
    val explosions = remember(request.songId, nonce) { mutableListOf<Float>() }
    val ghosts = remember(request.songId, nonce) { mutableListOf<Triple<GameNote, Int, Float>>() }
    val sparks = remember(request.songId, nonce) { mutableListOf<Triple<Float, Float, Float>>() }

    val source = remember(request.songId, nonce) {
        FilePcmSource.open(store.pcmFile(song), song.pcmRate.coerceAtLeast(22050), song.pcmChannels.coerceAtLeast(1))
    }
    val player = remember(request.songId, nonce) { PcmPlayer(source) }

    fun addParticle(lane: Int, gridY: Int, gold: Boolean, bad: Boolean) {
        particles.add(Particle(nowSec, lane, gridY, gold, bad))
        if (particles.size > 40) particles.removeAt(0)
    }

    fun addCombo() {
        val before = LevelGenerator.multiplierFor(combo)
        combo++
        if (combo > comboMax) comboMax = combo
        val after = LevelGenerator.multiplierFor(combo)
        if (after > before) {
            feedbackText = "COMBO ×$after"
            feedbackGold = false
            feedbackAt = nowSec
        }
    }

    /** La música de la partida sigue en la pantalla de puntuación desde donde
     *  quedó sonando: si la partida fue un recorte (p. ej. 0:30) sigue por el
     *  resto de la canción, y solo reinicia al llegar al final real del fichero. */
    fun keepMusicForResults() {
        runCatching {
            // Sin reiniciar la pista de audio: eso se notaba como un corte al cambiar de ventana.
            if (player.isPlaying && player.setLoopLive(0, player.frames)) {
                // bucle activado en vivo, sin corte
            } else {
                player.configureLoop(true, 0, player.frames)
                player.play(0)
            }
            MatchAudio.take(player, source)
        }
    }

    fun finish(completed: Boolean) {
        if (finished) return
        finished = true
        prefs.recordGame(completed, perfect, good, miss, score, comboMax, request.difficulty.ordinal, sceneKind.index, request.maxDurationSec)
        keepMusicForResults()
        if (completed) Sfx.play(ctx, "finish", sfxSet)
        var record = false
        if (completed) {
            val cur = store.get(song.id) ?: song
            record = store.recordBest(
                cur, request.mode.ordinal, request.difficulty.ordinal,
                BestEntry(score, GameResult(
                    song.id, request.mode, request.difficulty, sceneKind.index,
                    score, comboMax, perfect, good, miss, true,
                ).grade().toString(), comboMax, System.currentTimeMillis()),
            )
            // Esta pasada pasa a ser el carril fantasma si es récord o si aún no había ninguno
            // guardado para esta combinación (así se ve desde la primera partida completada).
            if (recordedRun.isNotEmpty() &&
                (record || store.loadGhost(song.id, request.mode.ordinal, request.difficulty.ordinal) == null)
            ) {
                store.saveGhost(
                    song.id, request.mode.ordinal, request.difficulty.ordinal,
                    recordedRun.joinToString("\n") { s ->
                        String.format(java.util.Locale.US, "%.2f,%.3f,%.3f,%d", s.t, s.lane, s.jump, if (s.duck) 1 else 0)
                    },
                )
            }
        }
        val result = GameResult(
            songId = song.id, mode = request.mode, difficulty = request.difficulty,
            scene = sceneKind.index, score = score, comboMax = comboMax,
            perfect = perfect, good = good, miss = miss, completed = completed,
            isRecord = record,
        )
        onFinish(result)
    }

    /** Vista previa de la celebración: mantiene pulsada la pausa 2 s. Muestra un récord falso sin guardar nada. */
    fun cheatPreview() {
        if (finished) return
        finished = true
        keepMusicForResults()
        Sfx.play(ctx, "finish", sfxSet)
        if (prefs.vibration) buzz(ctx, 200)
        val totalFake = maxOf(perfect + good + miss, 120)
        onFinish(
            GameResult(
                songId = song.id, mode = request.mode, difficulty = request.difficulty,
                scene = sceneKind.index,
                score = maxOf(score, 99999), comboMax = maxOf(comboMax, totalFake),
                perfect = totalFake, good = 0, miss = 0,
                completed = true, isRecord = true, preview = true,
            ),
        )
    }

    val perfectLabel = txt("PERFECTO", "PERFECT")

    fun processTravel() {
        val t = nowSec
        if (shieldOn && shieldExpiresAt > 0f && t > shieldExpiresAt) shieldOn = false
        for (note in level.notes) {
            if (note.id in judged) continue
            val dt = t - note.time
            when (note.kind) {
                NoteKind.ORB, NoteKind.SHIELD, NoteKind.POWER_MAGNET, NoteKind.POWER_BOOST, NoteKind.POWER_GHOST, NoteKind.POWER_SLOW -> {
                    val magnetActive = t <= magnetUntil
                    if (abs(dt) <= win && (lane == note.lane || magnetActive)) {
                        judged.add(note.id); hitIds.add(note.id)
                        // Perfecto si llegaste al carril cerca del golpe: en los dos beats previos
                        // o justo a tiempo al cruzar. Llevar mucho rato parado ahí cuenta como bueno,
                        // y el imán a distancia nunca da perfecto.
                        val entry = laneChangeAt
                        val wasPerfect = lane == note.lane &&
                            entry >= note.time - level.period * 2f &&
                            entry <= note.time + win * 0.65f
                        if (wasPerfect) perfect++ else good++
                        addCombo()
                        if (wasPerfect) {
                            feedbackText = perfectLabel
                            feedbackGold = true
                            feedbackAt = t
                        }
                        val boostMul = if (t <= boostUntil) 2 else 1
                        val base = when (note.kind) {
                            NoteKind.SHIELD -> 25
                            NoteKind.ORB -> 50
                            else -> 75
                        }
                        score += base * LevelGenerator.multiplierFor(combo) * boostMul
                        when (note.kind) {
                            NoteKind.SHIELD -> { shieldOn = true; shieldExpiresAt = t + 12f }
                            NoteKind.POWER_MAGNET -> magnetUntil = t + 8f
                            NoteKind.POWER_BOOST -> boostUntil = t + 10f
                            NoteKind.POWER_GHOST -> ghostUntil = t + 5f
                            NoteKind.POWER_SLOW -> slowUntil = t + 6f
                            else -> Unit
                        }
                        if (note.kind != NoteKind.ORB) {
                            bannerKind = note.kind; bannerAt = t
                        }
                        Sfx.play(ctx, when (note.kind) {
                            NoteKind.SHIELD -> "shield_up"
                            NoteKind.ORB -> if (wasPerfect) "perfect" else "collect"
                            else -> "powerup"
                        }, sfxSet)
                        addParticle(note.lane, 0, note.kind == NoteKind.SHIELD || note.kind == NoteKind.POWER_BOOST, false)
                        if (prefs.vibration) buzz(ctx, 15)
                    } else if (dt > win) {
                        judged.add(note.id)
                        miss++; combo = 0; lastMissAt = t
                        if (note.kind == NoteKind.ORB) Sfx.play(ctx, "escape", sfxSet)
                        if (!zen) energy = (energy - 3).coerceAtLeast(0)
                    }
                }
                NoteKind.WALL_LOW, NoteKind.WALL_HIGH, NoteKind.WALL_LANE -> {
                    if (dt < 0f) continue
                    judged.add(note.id)
                    val jumping = t >= jumpStart && t <= jumpStart + jumpDur
                    val ducking = t >= duckStart && t <= duckStart + duckDur
                    val dodged = when (note.kind) {
                        NoteKind.WALL_LOW -> jumping
                        NoteKind.WALL_HIGH -> ducking
                        else -> lane != note.lane && (note.lane2 < 0 || lane != note.lane2)
                    }
                    if (dodged) {
                        hitIds.add(note.id)
                        val startedAt = if (note.kind == NoteKind.WALL_LOW) jumpStart else if (note.kind == NoteKind.WALL_HIGH) duckStart else laneChangeAt
                        val lead = note.time - startedAt
                        // Perfecto solo por los pelos: margen menor de 0,20 s.
                        val isPerfect = lead > 0f && lead < 0.20f
                        if (isPerfect) perfect++ else good++
                        addCombo()
                        if (isPerfect) {
                            feedbackText = perfectLabel
                            feedbackGold = true
                            feedbackAt = t
                        }
                        // Esquivar un muro sin perfecto no suena a orbe recogido.
                        if (isPerfect) Sfx.play(ctx, "perfect", sfxSet)
                        var gained = 100 * LevelGenerator.multiplierFor(combo)
                        if (isPerfect) {
                            gained += 50 // por los pelos
                            // Estela fantasma del muro rozado
                            when (note.kind) {
                                NoteKind.WALL_LANE -> {
                                    ghosts.add(Triple(note, note.lane, t))
                                    if (note.lane2 >= 0) ghosts.add(Triple(note, note.lane2, t))
                                }
                                else -> ghosts.add(Triple(note, 1, t))
                            }
                        }
                        score += gained * (if (t <= boostUntil) 2 else 1)
                        addParticle(lane, 0, false, false)
                        if (prefs.vibration) buzz(ctx, 12)
                    } else if (t <= ghostUntil) {
                        // Fantasma: atraviesa el muro sin puntos ni romper la cadena
                        hitIds.add(note.id)
                        addParticle(lane, 0, true, false)
                        if (prefs.vibration) buzz(ctx, 10)
                    } else if (shieldOn) {
                        shieldOn = false; shieldExpiresAt = -1f
                        crashAt = t; crashAmp = 0.55f
                        Sfx.play(ctx, "absorb", sfxSet)
                        hitIds.add(note.id)
                        good++
                        addParticle(lane, 0, true, false)
                    } else {
                        miss++; combo = 0; lastMissAt = t
                        crashAt = t; crashAmp = 1f
                        Sfx.play(ctx, "hit", sfxSet)
                        if (!zen) energy = (energy - 18).coerceAtLeast(0)
                        addParticle(lane, 0, false, true)
                        if (prefs.vibration) buzz(ctx, 70)
                    }
                }
                else -> Unit
            }
        }
    }

    fun processCutExpiry() {
        val t = nowSec
        for (note in level.notes) {
            if (note.id in judged) continue
            if (t - note.time > win) {
                judged.add(note.id)
                miss++; combo = 0; lastMissAt = t
                if (!zen) energy = (energy - 12).coerceAtLeast(0)
            }
        }
    }

    fun processJudgement() {
        // Con el portal activo el jugador está bloqueado: no se recoge nada
        // ni ninguna nota le afecta (ni aciertos, ni fallos, ni energía).
        if (finished || paused || ending) return
        if (request.mode == GameMode.TRAVEL) processTravel() else processCutExpiry()
        if (!zen && energy <= 0) finish(false)
    }

    fun pauseGame() {
        if (finished || paused) return
        pausedFrame = player.position()
        runCatching { player.pause() }
        paused = true
    }

    fun resumeGame() {
        if (finished || !paused) return
        paused = false
        player.play(pausedFrame)
    }

    fun restartGame() {
        judged.clear(); hitIds.clear(); particles.clear()
        recordedRun.clear(); lastGhostSampleAt = -1f
        if (startSec > 0f) level.notes.filter { it.time < startSec }.forEach { judged.add(it.id); hitIds.add(it.id) }
        score = 0; combo = 0; comboMax = 0; perfect = 0; good = 0; miss = 0
        energy = 100; shieldOn = false; shieldExpiresAt = -1f; lastMissAt = -10f; crashAt = -10f; crashAmp = 1f
        ending = false; endElapsed = 0f
        fading = false; fadeElapsed = 0f
        magnetUntil = -1f; boostUntil = -1f; ghostUntil = -1f; slowUntil = -1f
        bannerKind = null; bannerAt = -10f; feedbackAt = -10f
        lane = 1; jumpStart = -10f; duckStart = -10f; laneChangeAt = -10f
        wrongNoteId = -1; wrongAt = -10f
        finished = false
        nowSec = 0f
        paused = false
        countdown = 3
        countElapsed = 0f
        runCatching { player.pause() }
    }

    fun skipTo(req: PlayRequest?) {
        if (req == null || finished) return
        runCatching { player.pause() }
        onSkipTo(req)
    }

    DisposableEffect(player, source) {
        onDispose {
            // Si el reproductor pasó a MatchAudio (puntuación), no pararlo ni cerrarlo aquí:
            // lo para MainActivity al salir de Resultados.
            if (!MatchAudio.owns(player)) {
                runCatching { player.pause() }
                runCatching { source.close() }
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val obs = LifecycleEventObserver { _, event ->
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && player.isPlaying) pauseGame()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val laneAnim by animateFloatAsState(
        targetValue = lane.toFloat(),
        animationSpec = tween(170, easing = FastOutSlowInEasing),
        label = "lane",
    )

    LaunchedEffect(player) {
        Sfx.prepare(ctx)
        var lastMs = -1L
        while (true) {
            val ms = withFrameMillis { it }
            if (lastMs < 0) lastMs = ms
            val dt = ((ms - lastMs) / 1000f).coerceIn(0f, 0.1f)
            lastMs = ms
            if (paused || finished) continue
            // Cuenta atrás al empezar: la canción no suena hasta llegar a cero
            if (countdown > 0) {
                countElapsed += dt
                if (countElapsed >= 0.75f) {
                    countElapsed = 0f
                    countdown--
                    if (countdown == 0) player.play((startSec * player.rate).toInt())
                }
                continue
            }
            val raw = player.position().toFloat() / player.rate.coerceAtLeast(1)
            val prevSec = nowSec
            nowSec = (raw + prefs.latencyMs / 1000f).coerceIn(0f, level.duration)
            processJudgement()
            // Grabación del carril fantasma (muestras cada ~0,1 s; en el portal ya no, va sola).
            if (!ending && nowSec - lastGhostSampleAt >= 0.1f) {
                lastGhostSampleAt = nowSec
                val jumpingNow = nowSec >= jumpStart && nowSec <= jumpStart + jumpDur
                val jumpAmt = if (jumpingNow) {
                    val q = ((nowSec - jumpStart) / jumpDur).coerceIn(0f, 1f)
                    sin(q * Math.PI.toFloat())
                } else 0f
                val duckingNow = nowSec >= duckStart && nowSec <= duckStart + duckDur
                recordedRun.add(GhostSample(nowSec, laneAnim, jumpAmt, duckingNow))
            }
            // Destello al entrar en un beat fuerte (más fácil durante un momento destacado)
            val (beatIdxNow, _) = level.beatPhaseAt(nowSec)
            if (beatIdxNow != lastBeatIdx[0]) {
                lastBeatIdx[0] = beatIdxNow
                if (!reduce) {
                    val thr = if (level.energyTrack.surgeAt(nowSec) > 0f) 0.55f else 0.72f
                    if (level.energyTrack.beatEnergy(beatIdxNow) > thr) {
                        bursts.add(nowSec)
                        // Chispas que salen disparadas desde la fuga en cada beat fuerte
                        for (i in 0 until 10) {
                            val ang = i * 2.39996f + nowSec * 13.7f
                            sparks.add(Triple(nowSec, ang, 0.7f + ((i * 37) % 10) / 22f))
                        }
                    }
                }
            }
            while (bursts.isNotEmpty() && nowSec - bursts.first() > 0.55f) bursts.removeAt(0)
            // Explosión grande al cruzar el inicio de un momento destacado
            if (!reduce) {
                for (m in level.energyTrack.highlights) {
                    if (prevSec < m.start && nowSec >= m.start && nowSec - m.start < 0.1f) explosions.add(nowSec)
                }
            }
            while (explosions.isNotEmpty() && nowSec - explosions.first() > 0.8f) explosions.removeAt(0)
            while (ghosts.isNotEmpty() && nowSec - ghosts.first().third > 0.45f) ghosts.removeAt(0)
            while (sparks.isNotEmpty() && nowSec - sparks.first().first > 0.7f) sparks.removeAt(0)
            // Final con portal: en los últimos 6 segundos se abre y el personaje lo cruza.
            if (!finished) {
                if (ending) {
                    endElapsed += dt
                    if (!fading && endElapsed >= 5.5f) {
                        // Fundido a negro continuo y corte rápido a Resultados (sin parón):
                        // llega a negro entero (5,5+0,5=6,0) antes de que acabe el crecimiento del portal (6,3)
                        fading = true
                        fadeElapsed = 0f
                    } else if (fading) {
                        fadeElapsed += dt
                        if (fadeElapsed >= 0.5f) finish(true)
                    }
                } else if (raw >= level.duration - 6.0f) {
                    ending = true
                    endElapsed = 0f
                    Sfx.play(ctx, "portal", sfxSet)
                }
            }
        }
    }

    fun onTravelSwipe(horizontal: Int, vertical: Int) {
        if (finished || paused || ending) return
        if (horizontal != 0) {
            val nl = (lane + horizontal).coerceIn(0, 2)
            if (nl != lane) {
                lane = nl
                laneChangeAt = nowSec
            }
        } else if (vertical < 0) {
            jumpStart = nowSec
        } else if (vertical > 0) {
            duckStart = nowSec
        }
    }

    fun onCutSwipe(dir: Int) {
        if (finished || paused || ending) return
        val t = nowSec
        val note = level.notes
            .filter { (it.kind == NoteKind.BLOCK || it.kind == NoteKind.BLOCK_SPECIAL) && it.id !in judged }
            .minByOrNull { abs(it.time - t) } ?: return
        if (abs(note.time - t) > win) return
        if (note.dir != dir) {
            wrongNoteId = note.id
            wrongAt = t
            addParticle(note.lane, note.gridY, false, true)
            if (prefs.vibration) buzz(ctx, 30)
            return
        }
        judged.add(note.id); hitIds.add(note.id)
        val dt = abs(note.time - t)
        if (dt <= win * 0.45f) perfect++ else good++
        addCombo()
        val base = if (note.kind == NoteKind.BLOCK_SPECIAL) 150 else 100
        score += base * LevelGenerator.multiplierFor(combo)
        addParticle(note.lane, note.gridY, note.kind == NoteKind.BLOCK_SPECIAL, false)
        if (prefs.vibration) buzz(ctx, 18)
    }

    BackHandler(true) {
        if (paused) resumeGame() else pauseGame()
    }

    val nextReq = request.next()
    val prevReq = request.previous()
    val approachBase = level.approachSec(prefs.gameSpeed)
    // Cámara lenta: los elementos llegan más despacio durante unos segundos
    val approachScale by animateFloatAsState(
        targetValue = if (nowSec <= slowUntil) 1.7f else 1f,
        animationSpec = tween(900),
        label = "slowmo",
    )
    // Ventana de aproximación fijada por nota al entrar en pantalla: al entrar/salir la
    // cámara lenta, las notas ya visibles siguen su curso (nunca retroceden) y la
    // velocidad se recupera en curva progresiva según van entrando notas nuevas.
    val approachByNote = remember(request.songId, nonce) { mutableStateMapOf<Int, Float>() }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        // El juego (fondo + pista + HUD) se desenfoca detrás de la pausa; la ventana va aparte, nítida
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                renderEffect = if (paused) pauseBlur?.asComposeRenderEffect() else null
                // Golpe al chocar: todo el juego vibra ~0,6 s decayendo (suave si el escudo absorbe).
                val crashE = nowSec - crashAt
                if (!reduce && !paused && crashE in 0f..0.6f) {
                    val decay = (1f - crashE / 0.6f).let { it * it }
                    val amp = crashAmp * decay
                    translationX = amp * 18f * kotlin.math.cos(crashE * 78f)
                    translationY = amp * 14f * kotlin.math.cos(crashE * 66f + 2.0f)
                    rotationZ = amp * 1.1f * kotlin.math.sin(crashE * 70f + 0.8f)
                }
            },
        ) {
        // Fondo a toda pantalla (también bajo la barra del sistema); el juego va en
        // un lienzo aparte con el padding de la barra para no montarse sobre ella.
        val energyNow = level.energyTrack.at(nowSec)
        val surgeNow = level.energyTrack.surgeAt(nowSec)
        val bgAccent = sceneEnergyAccent(sceneBaseColor(sceneKind), energyNow)
        val camX = if (reduce) 0f else (laneAnim - 1f).coerceIn(-1f, 1f)
        val jumpNowC = nowSec >= jumpStart && nowSec <= jumpStart + jumpDur
        val duckNowC = nowSec >= duckStart && nowSec <= duckStart + duckDur
        val jumpQ = if (jumpNowC) kotlin.math.sin(((nowSec - jumpStart) / jumpDur).coerceIn(0f, 1f) * Math.PI.toFloat()) else 0f
        val camDip = if (reduce) 0f else jumpQ * 0.010f - if (duckNowC) 0.006f else 0f
        val zoomNow = 1.05f + if (reduce) 0f else surgeNow * 0.035f
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoomNow
                scaleY = zoomNow
                transformOrigin = TransformOrigin(0.5f, 0.48f)
            }
        ) {
            val (_, bgPhase) = level.beatPhaseAt(nowSec)
            drawScene(sceneKind, bgAccent, nowSec, bgPhase, reduce, energyNow, surgeNow, camX, camDip)
            if (!reduce) {
                val vx = size.width * 0.5f
                val horizonY = size.height * if (size.width > size.height) 0.50f else 0.46f
                val accentC = bgAccent
                // Clima ambiental sutil: su densidad sigue a la energía del momento.
                val wAlpha = 0.05f + energyNow * 0.16f
                val wCount = 14 + (energyNow * 22f).toInt()
                for (i in 0 until wCount) {
                    val seed = WeatherSeeds[i % WeatherSeeds.size]
                    val falling = sceneKind == SceneKind.SKYLINE
                    val rising = sceneKind == SceneKind.SUN
                    val yy = when {
                        falling -> ((seed.second + nowSec * (0.55f + seed.third * 0.5f)) % 1.2f - 0.1f) * size.height
                        rising -> (1.05f - ((seed.second + nowSec * (0.05f + seed.third * 0.06f)) % 1.15f)) * size.height
                        else -> (seed.second + kotlin.math.sin(nowSec * (0.3f + seed.third * 0.4f) + i * 1.7f) * 0.02f) * size.height
                    }
                    val xx = if (falling) seed.first * size.width + yy * 0.05f else seed.first * size.width
                    if (falling) {
                        drawLine(Color.White.copy(alpha = wAlpha * 1.7f), Offset(xx, yy), Offset(xx - 2.5f, yy + 9f + energyNow * 12f), 1.2f)
                    } else {
                        val tw2 = 0.6f + 0.4f * kotlin.math.sin(nowSec * 2.4f + i * 2.3f)
                        val colW = if (rising) Color(0xFFFFB37C) else accentC
                        drawCircle(colW.copy(alpha = wAlpha * tw2 * 1.8f), 1.3f + seed.third * 1.4f, Offset(xx, yy))
                    }
                }
                // Anillos de energía que nacen en la fuga en los beats fuertes y se expanden.
                for (start in bursts) {
                    val f = ((nowSec - start) / 0.55f).coerceIn(0f, 1f)
                    val r = minOf(size.width, size.height) * (0.06f + f * 0.38f)
                    drawCircle(accentC.copy(alpha = (1f - f) * 0.45f), r, Offset(vx, horizonY), style = Stroke(2f + f * 3f))
                    drawCircle(Color.White.copy(alpha = (1f - f) * 0.30f), r * 0.65f, Offset(vx, horizonY), style = Stroke(1.5f))
                }
                // Chispas que salen disparadas desde la fuga en cada beat fuerte.
                for ((sStart, sAng, sSpd) in sparks) {
                    val age = nowSec - sStart
                    if (age < 0f || age > 0.7f) continue
                    val f2 = age / 0.7f
                    val dist = minOf(size.width, size.height) * 0.42f * sSpd * (1f - (1f - f2) * (1f - f2))
                    val sx2 = vx + kotlin.math.cos(sAng) * dist
                    val sy2 = horizonY + kotlin.math.sin(sAng) * dist * 0.62f
                    drawCircle(Color.White.copy(alpha = (1f - f2) * 0.85f), 2.2f * (1f - f2 * 0.6f), Offset(sx2, sy2))
                }
                // Explosiones grandes al llegar cada momento destacado.
                for (start in explosions) {
                    val f = ((nowSec - start) / 0.8f).coerceIn(0f, 1f)
                    val r = minOf(size.width, size.height) * (0.05f + f * 0.62f)
                    drawCircle(Color.White.copy(alpha = (1f - f) * 0.55f), r, Offset(vx, horizonY), style = Stroke(4f + f * 6f))
                    drawCircle(accentC.copy(alpha = (1f - f) * 0.5f), r * 0.72f, Offset(vx, horizonY), style = Stroke(3f))
                }
                // Aspiración previa: en los 2 s antes de un drop, las partículas caen hacia la fuga.
                val nextMoment = level.energyTrack.highlights.firstOrNull { it.start > nowSec && it.start - nowSec <= 2f }
                if (nextMoment != null) {
                    val u = 1f - (nextMoment.start - nowSec) / 2f
                    val minDim = minOf(size.width, size.height)
                    for (seed in SuckSeeds) {
                        val phase = ((nowSec * 0.9f + seed.third) % 1f + 1f) % 1f
                        val dist = minDim * (0.16f + seed.second * 0.38f) * (1f - phase * phase) * (1f - u * 0.35f)
                        val px = vx + kotlin.math.cos(seed.first) * dist
                        val py = horizonY + kotlin.math.sin(seed.first) * dist * 0.62f
                        val al = (1f - phase) * (0.20f + u * 0.55f)
                        drawCircle(accentC.copy(alpha = al), 1.6f + u * 1.8f, Offset(px, py))
                    }
                }
                // Resplandor por los bordes durante los momentos destacados (drops).
                if (surgeNow > 0f) {
                    val edgeBrush = Brush.radialGradient(
                        listOf(Color.Transparent, accentC.copy(alpha = 0.20f * surgeNow)),
                        Offset(vx, horizonY), minOf(size.width, size.height) * 0.72f,
                    )
                    drawRect(edgeBrush)
                }
            }
        }
        Canvas(
            Modifier.fillMaxSize().navigationBarsPadding().pointerInput(request.mode) {
                // Gestos propios, sin esperar al slop de detectDragGestures:
                // disparan a ~36dp de recorrido, o al soltar si fue un flick rápido.
                // En Viaje, seguir arrastrando en la misma dirección NO repite la orden:
                // hay que invertir el sentido o levantar el dedo (nada de doble salto fantasma).
                val thresh = 36.dp.toPx()
                fun cutDir(ax: Float, ay: Float): Int =
                    if (abs(ax) >= abs(ay)) (if (ax >= 0f) 1 else 3) else (if (ay >= 0f) 2 else 0)
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent(PointerEventPass.Initial)
                            .changes.firstOrNull { it.changedToDown() } ?: continue
                        down.consume()
                        var accX = 0f
                        var accY = 0f
                        var lastPos = down.position
                        var hDir = 0
                        var vDir = 0
                        var cutDone = false
                        var finished = false
                        while (!finished) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val delta = ch.position - lastPos
                            lastPos = ch.position
                            accX += delta.x
                            accY += delta.y
                            if (request.mode == GameMode.TRAVEL) {
                                if (abs(accX) >= thresh && abs(accX) >= abs(accY)) {
                                    val s = if (accX >= 0f) 1 else -1
                                    if (hDir == 0 || s != hDir) {
                                        onTravelSwipe(s, 0)
                                        hDir = s
                                    }
                                    accX = 0f
                                } else if (abs(accY) >= thresh && abs(accY) > abs(accX)) {
                                    val s = if (accY >= 0f) 1 else -1
                                    if (vDir == 0 || s != vDir) {
                                        onTravelSwipe(0, s)
                                        vDir = s
                                    }
                                    accY = 0f
                                }
                            } else if (!cutDone && maxOf(abs(accX), abs(accY)) >= thresh) {
                                cutDone = true
                                onCutSwipe(cutDir(accX, accY))
                            }
                            if (!ch.pressed) {
                                if (request.mode == GameMode.TRAVEL && hDir == 0 && vDir == 0 &&
                                    maxOf(abs(accX), abs(accY)) >= thresh * 0.7f
                                ) {
                                    if (abs(accX) >= abs(accY)) onTravelSwipe(if (accX >= 0f) 1 else -1, 0)
                                    else onTravelSwipe(0, if (accY >= 0f) 1 else -1)
                                } else if (request.mode == GameMode.CUT && !cutDone &&
                                    maxOf(abs(accX), abs(accY)) >= thresh * 0.7f
                                ) {
                                    onCutSwipe(cutDir(accX, accY))
                                }
                                finished = true
                            }
                            ch.consume()
                        }
                    }
                }
            }
        ) {
            val t = nowSec
            val (_, phase) = level.beatPhaseAt(t)
            // Los colores de juego giran con el avance de la canción; el fondo conserva el acento
            val songFrac = if (level.duration > 0f) (t / level.duration).coerceIn(0f, 1f) else 0f
            val dynAccent = sceneGameAccent(sceneKind, songFrac, t)
            val approach = approachBase * approachScale
            val endQ = if (ending) (endElapsed / 6.3f).coerceIn(0f, 1f) else 0f
            // El tiempo del portal sigue avanzando tras el fin de la canción (si no, se congela)
            val portalTime = if (ending) t + endElapsed else t
            if (request.mode == GameMode.TRAVEL) {
                val geom = trackGeom(size)
                drawTrack(t, dynAccent, reduce, prefs.showRings, phase, geom, currentLane = lane)

                val pullTargetX = geom.laneBottom[0].x + (geom.laneBottom[2].x - geom.laneBottom[0].x) * (laneAnim / 2f)
                // Con el portal abierto la salida se despeja: lo que ya viene se desvanece
                // en una capa con alfa y las notas del tramo final no aparecen.
                val portalFadeOut = if (ending) {
                    val fq = (endQ / 0.6f).coerceIn(0f, 1f)
                    1f - fq * fq * (3f - 2f * fq)
                } else 1f
                if (portalFadeOut < 1f) {
                    val layerPaint = android.graphics.Paint().apply {
                        alpha = (portalFadeOut * 255f).toInt().coerceIn(0, 255)
                    }
                    drawContext.canvas.nativeCanvas.saveLayer(
                        android.graphics.RectF(0f, 0f, size.width, size.height), layerPaint,
                    )
                }
                for (note in level.notes) {
                    if (t > note.time + 0.35f) {
                        approachByNote.remove(note.id)
                        continue
                    }
                    val startNow = note.time - approach
                    if (t < startNow - 0.05f) continue
                    if (note.id in hitIds) continue
                    if (ending && note.time > level.duration - 6.0f) continue
                    val app = approachByNote.getOrPut(note.id) { approach }
                    val start = note.time - app
                    val p = ((t - start) / app).coerceIn(0f, 1.05f)
                    val e = p.pow(1.7f)
                    val s = (20f + 52f * e).dp.toPx()
                    val grey = note.id in judged
                    // Los elementos laten con la fuerza de su beat (solo visual; el choque va por tiempo y carril)
                    val strengthPulse = 0.90f + note.strength.coerceIn(0f, 1f) * 0.22f
                    when (note.kind) {
                        NoteKind.ORB, NoteKind.SHIELD -> {
                            var c = lanePoint(geom, note.lane, p)
                            if (t <= magnetUntil) {
                                val pull = (((p - 0.55f) / 0.45f).coerceIn(0f, 1f)).pow(2f) * 0.85f
                                c = Offset(c.x + (pullTargetX - c.x) * pull, c.y)
                            }
                            val r = (6f + 8f * e).dp.toPx() * strengthPulse
                            drawOrb(sceneKind, c, r, if (grey) Color.Gray else dynAccent, t, note.kind == NoteKind.SHIELD)
                        }
                        NoteKind.POWER_MAGNET, NoteKind.POWER_BOOST, NoteKind.POWER_GHOST, NoteKind.POWER_SLOW -> {
                            var c = lanePoint(geom, note.lane, p)
                            if (t <= magnetUntil) {
                                val pull = (((p - 0.55f) / 0.45f).coerceIn(0f, 1f)).pow(2f) * 0.85f
                                c = Offset(c.x + (pullTargetX - c.x) * pull, c.y)
                            }
                            val r = (7f + 9f * e).dp.toPx() * strengthPulse
                            drawPowerUp(c, r, note.kind, t, grey)
                        }
                        NoteKind.WALL_LANE -> {
                            drawTravelObstacle(sceneKind, note, lanePoint(geom, note.lane, p), s * 1.15f * strengthPulse, if (grey) Color.Gray else dynAccent)
                            if (note.lane2 >= 0) {
                                drawTravelObstacle(sceneKind, note, lanePoint(geom, note.lane2, p), s * 1.15f * strengthPulse, if (grey) Color.Gray else dynAccent)
                            }
                        }
                        NoteKind.WALL_LOW, NoteKind.WALL_HIGH -> {
                            drawTravelObstacle(sceneKind, note, lanePoint(geom, 1, p), s * 1.75f * strengthPulse, if (grey) Color.Gray else dynAccent)
                        }
                        else -> Unit
                    }
                }
                if (portalFadeOut < 1f) drawContext.canvas.nativeCanvas.restore()
                // Estelas fantasma de los muros esquivados por los pelos.
                if (!reduce) {
                    for ((gNote, gLane, gStart) in ghosts) {
                        val age = t - gStart
                        if (age < 0f || age > 0.45f) continue
                        val gp = 1f + age / approach
                        val gc = laneFloatPoint(geom, gLane.toFloat(), gp)
                        if (gc.y > size.height + 30f) continue
                        val ge = gp.pow(1.7f)
                        val gs = (20f + 52f * ge).dp.toPx()
                        val gAlpha = (1f - age / 0.45f) * 0.5f
                        val gSize = if (gNote.kind == NoteKind.WALL_LANE) gs * 1.15f else gs * 1.75f
                        drawTravelObstacle(sceneKind, gNote, gc, gSize, dynAccent.copy(alpha = gAlpha))
                    }
                }
                // Destellos ambientales que aumentan al avanzar la canción
                if (!reduce && songFrac > 0.3f) {
                    val sparkN = (5f + songFrac * 13f).toInt()
                    val bucket = floor(t * 1.5f).toInt()
                    for (i in 0 until sparkN) {
                        val seed = (i * 31 + bucket * 17).toFloat()
                        val hx = sin(seed * 12.9898f) * 43758.5453f
                        val hy = sin(seed * 78.233f + 4.7f) * 12543.123f
                        val fx = hx - floor(hx)
                        val fy = hy - floor(hy)
                        val sx = fx * size.width + sin(t * 2f + i * 1.9f) * 6f
                        val sy = fy * size.height * 0.75f + size.height * 0.08f
                        val tw = 0.25f + 0.55f * abs(sin(t * 3.2f + i * 2.3f))
                        val colS = if (i % 3 == 0) Color.White else dynAccent
                        drawCircle(colS.copy(alpha = tw * songFrac), (1.2f + (i % 3)).dp.toPx(), Offset(sx, sy))
                    }
                }
                // Partículas de acierto/fallo: anillo que se expande y chispas que vuelan
                for (pt in particles.toList()) {
                    val age = t - pt.start
                    if (age < 0f || age > 0.45f) continue
                    val c = lanePoint(geom, pt.lane, 1f)
                    val rr = (10f + age * 80f).dp.toPx()
                    val col = when { pt.bad -> Color(0xFFFF6B81); pt.gold -> Color(0xFFFFC857); else -> dynAccent }
                    val fade = 1f - age / 0.45f
                    drawCircle(col.copy(alpha = fade * 0.85f), rr, c, style = Stroke(3f))
                    if (!reduce) {
                        for (k in 0..5) {
                            val a = k * (Math.PI.toFloat() / 3f) + pt.start
                            val dist = (16f + age * 150f).dp.toPx()
                            val dot = Offset(c.x + kotlin.math.cos(a) * dist, c.y + kotlin.math.sin(a) * dist * 0.7f)
                            drawCircle(col.copy(alpha = fade * 0.9f), (3.5f * fade + 1f).dp.toPx(), dot)
                        }
                    }
                }
                // Avatar
                val avatarR = 30.dp.toPx()
                val lx = geom.laneBottom[0].x + (geom.laneBottom[2].x - geom.laneBottom[0].x) * (laneAnim / 2f)
                val jumping = t >= jumpStart && t <= jumpStart + jumpDur
                val ducking = t >= duckStart && t <= duckStart + duckDur
                val jumpOff = if (jumping) {
                    val q = ((t - jumpStart) / jumpDur).coerceIn(0f, 1f)
                    -sin(q * Math.PI.toFloat()) * 56.dp.toPx()
                } else 0f
                val duckScale = if (ducking) 0.72f else 1f
                val tilt = ((lane.toFloat() - laneAnim) * 16f).coerceIn(-16f, 16f)
                var avatarC = Offset(lx, geom.laneBottom[1].y - avatarR * 0.55f + jumpOff)
                // Al final, la nave va al portal en un solo movimiento continuo: mientras se
                // centra (yendo hacia el centro) también avanza hacia arriba, sin pararse en
                // el centro; al final queda la diagonal suave y se encoge hasta perderse dentro
                // (el portal se dibuja por encima, así entra en el disco).
                var portalScale = 1f
                if (ending) {
                    val shipQ = (endQ / 0.85f).coerceIn(0f, 1f)
                    val a = (shipQ / 0.65f).coerceIn(0f, 1f)
                    val ae = a * a * (3f - 2f * a)
                    val centerLow = Offset(avatarC.x + (geom.vanish.x - avatarC.x) * 0.88f, avatarC.y)
                    val b = ((shipQ - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    val be = b * b * (3f - 2f * b)
                    avatarC = lerpOffset(lerpOffset(avatarC, centerLow, ae), geom.vanish, be)
                    portalScale = 1f - be
                }
                // Sombra/marcador en el suelo: sigue a la nave y se desvanece al irse al portal.
                if (portalScale > 0.01f) {
                    drawOval(
                        Color.Black.copy(alpha = 0.35f * portalScale),
                        Offset(avatarC.x - avatarR * 1.15f * portalScale, geom.laneBottom[1].y - avatarR * 0.30f),
                        Size(avatarR * 2.3f * portalScale, avatarR * 0.60f),
                    )
                }
                val sinceMiss = t - lastMissAt
                val hitSlow = if (sinceMiss in 0f..0.6f) 1f - sinceMiss / 0.6f else 0f
                val speedBoost = songFrac * (1f - hitSlow * 0.8f)
                val shipStyle = ShipStyle(prefs.shipModel, prefs.shipWings, prefs.shipTrail, prefs.shipCanopy)
                val shipColor = if (!prefs.shipColorAuto) Color(prefs.shipColor) else dynAccent
                if (prefs.ghostLane && !ending) {
                    ghostSampleAt(t)?.let { gs ->
                        val gx = geom.laneBottom[0].x + (geom.laneBottom[2].x - geom.laneBottom[0].x) * (gs.lane / 2f)
                        val gy = geom.laneBottom[1].y - avatarR * 0.55f - gs.jump * 56.dp.toPx()
                        val r = avatarR
                        val squash = if (gs.duck) 0.72f else 1f
                        val ship = Path().apply {
                            moveTo(gx, gy - r * 1.35f * squash)
                            lineTo(gx + r * 0.42f, gy - r * 0.10f * squash)
                            lineTo(gx + r * 1.05f, gy + r * 0.55f * squash)
                            lineTo(gx + r * 0.20f, gy + r * 0.62f * squash)
                            lineTo(gx - r * 0.20f, gy + r * 0.62f * squash)
                            lineTo(gx - r * 1.05f, gy + r * 0.55f * squash)
                            lineTo(gx - r * 0.42f, gy - r * 0.10f * squash)
                            close()
                        }
                        // Silueta fina y sutil: casi solo el contorno, sin círculo alrededor.
                        drawPath(ship, Color.White.copy(alpha = 0.10f))
                        drawPath(ship, Color.White.copy(alpha = 0.55f), style = Stroke(2f))
                        drawLine(Color.White.copy(alpha = 0.45f), Offset(gx, gy - r * 1.35f * squash), Offset(gx, gy + r * 0.62f * squash), 1.5f, StrokeCap.Round)
                        drawCircle(Color.White.copy(alpha = 0.6f), r * 0.16f, Offset(gx, gy - r * 0.35f * squash), style = Stroke(1.8f))
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(gx, gy + r * 0.62f * squash), Offset(gx, gy + r * 1.35f * squash), r * 0.10f, StrokeCap.Round)
                    }
                }
                if (portalScale > 0.001f) {
                    drawAvatar(sceneKind, avatarC, avatarR, shipColor, t, tilt, duckScale, reduce, speedBoost, hitSlow, portalScale, shipStyle)
                }
                if (ending) {
                    val portalR = minOf(size.width, size.height) * (0.05f + endQ * 0.34f)
                    drawPortal(geom.vanish, portalR, endQ, dynAccent, portalTime, coverBmp)
                }
                // Estela lateral leve: tres rayitas tras la nave al cambiar de carril rápido
                val laneVel = lane.toFloat() - laneAnim
                if (abs(laneVel) > 0.06f && !reduce) {
                    val dirS = if (laneVel > 0f) -1f else 1f
                    val streakLen = avatarR * (1f + abs(laneVel) * 4f)
                    for (k in -1..1) {
                        val sy = avatarC.y + k * avatarR * 0.45f
                        drawLine(
                            dynAccent.copy(alpha = 0.35f * abs(laneVel).coerceIn(0f, 1f)),
                            Offset(avatarC.x + dirS * avatarR * 0.9f, sy),
                            Offset(avatarC.x + dirS * (avatarR * 0.9f + streakLen), sy),
                            2.5f, StrokeCap.Round,
                        )
                    }
                }
                // Chispas de combo alrededor de la nave (con tope: se saturan en combo 24)
                if (!reduce && combo >= 4) {
                    val lvl = combo.coerceAtMost(24).toFloat() / 24f
                    val nSparks = (3f + lvl * 9f).toInt()
                    for (i in 0 until nSparks) {
                        val ang = t * (2.2f + lvl * 2.4f) + i * 2.39996f
                        val rad = avatarR * (1.55f + 0.35f * kotlin.math.sin(t * 5f + i * 1.7f))
                        val sx3 = avatarC.x + kotlin.math.cos(ang) * rad
                        val sy3 = avatarC.y + kotlin.math.sin(ang) * rad * 0.62f
                        val tw3 = 0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(t * 6f + i * 2.1f))
                        drawCircle((if (i % 3 == 0) Color.White else dynAccent).copy(alpha = tw3 * lvl * 0.85f), 1.6f + lvl * 2.2f, Offset(sx3, sy3))
                    }
                }
            } else {
                val center = Offset(size.width * 0.5f, size.height * 0.47f)
                drawCircle(Color.White.copy(alpha = 0.16f), minOf(size.width, size.height) * 0.14f, center, style = Stroke(2f))
                drawCircle(Color.White.copy(alpha = 0.07f), minOf(size.width, size.height) * 0.22f, center, style = Stroke(1.5f))
                if (ending) {
                    val portalR = minOf(size.width, size.height) * (0.06f + endQ * 0.40f)
                    drawPortal(center, portalR, endQ, dynAccent, portalTime, coverBmp)
                }
                for (note in level.notes) {
                    val start = note.time - approach
                    if (t < start - 0.05f || t > note.time + 0.35f) continue
                    if (note.id in hitIds) continue
                    val p = ((t - start) / approach).coerceIn(0f, 1.05f)
                    val e = p.pow(1.6f)
                    val pos = lerpOffset(center, cutFinalPos(size, note), e)
                    val s = (15f + 39f * e).dp.toPx()
                    val wrong = note.id == wrongNoteId && (t - wrongAt) in 0f..0.25f
                    val col = if (note.id in judged || wrong) Color.Gray else dynAccent
                    drawBlock(pos, s, note.dir, col, note.kind == NoteKind.BLOCK_SPECIAL, if (wrong) 0.55f else 1f)
                }
                // Destellos ambientales que aumentan al avanzar la canción
                if (!reduce && songFrac > 0.3f) {
                    val sparkN = (5f + songFrac * 13f).toInt()
                    val bucket = floor(t * 1.5f).toInt()
                    for (i in 0 until sparkN) {
                        val seed = (i * 31 + bucket * 17).toFloat()
                        val hx = sin(seed * 12.9898f) * 43758.5453f
                        val hy = sin(seed * 78.233f + 4.7f) * 12543.123f
                        val fx = hx - floor(hx)
                        val fy = hy - floor(hy)
                        val sx = fx * size.width + sin(t * 2f + i * 1.9f) * 6f
                        val sy = fy * size.height * 0.75f + size.height * 0.08f
                        val tw = 0.25f + 0.55f * abs(sin(t * 3.2f + i * 2.3f))
                        val colS = if (i % 3 == 0) Color.White else dynAccent
                        drawCircle(colS.copy(alpha = tw * songFrac), (1.2f + (i % 3)).dp.toPx(), Offset(sx, sy))
                    }
                }
                for (pt in particles.toList()) {
                    val age = t - pt.start
                    if (age < 0f || age > 0.45f) continue
                    val fake = GameNote(0, 0f, NoteKind.BLOCK, lane = pt.lane, gridY = pt.gridY)
                    val c = cutFinalPos(size, fake)
                    val rr = (10f + age * 80f).dp.toPx()
                    val col = when { pt.bad -> Color(0xFFFF6B81); pt.gold -> Color(0xFFFFC857); else -> dynAccent }
                    drawCircle(col.copy(alpha = (1f - age / 0.45f) * 0.85f), rr, c, style = Stroke(3f))
                }
            }
            // Fundido final a negro al cruzar el portal: oscurece al cruzar y
            // llega a negro entero justo antes del corte a Resultados (sin parón)
            val fadeA = when {
                fading -> 0.275f + (fadeElapsed / 0.5f).coerceIn(0f, 1f) * 0.725f
                ending && endQ > 0.75f -> (endQ - 0.75f) * 1.1f
                else -> 0f
            }
            if (fadeA > 0f) {
                drawRect(Color.Black.copy(alpha = fadeA), Offset(0f, 0f), size)
            }
        }

        // Progreso de la canción (fina línea superior)
        val frac = if (level.duration > 0f) (nowSec / level.duration).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter).background(Color.White.copy(alpha = 0.18f))) {
            if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(3.dp).background(accent))
        }

        // HUD superior minimalista
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Misma altura que la pastilla (42 dp) y centrado vertical con ella;
            // el título se recorta con puntos si es largo y nunca se monta encima
            Column(
                Modifier.weight(1f).height(42.dp).padding(end = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                request.playlistLabel?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassCard(Modifier.widthIn(min = 96.dp).height(42.dp)) {
                        Row(
                            Modifier.padding(horizontal = 14.dp).fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (shieldOn) Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(Color(0xFFFFC857)))
                            if (nowSec <= magnetUntil) Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(Color(0xFFB388FF)))
                            if (nowSec <= boostUntil) Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(Color(0xFFFF9E57)))
                            if (nowSec <= ghostUntil) Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(Color(0xFFE0F7FA)))
                            if (nowSec <= slowUntil) Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(Color(0xFF40A9FF)))
                            Text(score.toString(), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Light)
                            if (combo >= 2) {
                                Text(
                                    "  ×${LevelGenerator.multiplierFor(combo)} · $combo",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                )
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.38f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier.padding(start = 10.dp).size(42.dp),
                    ) {
                        Box(
                            Modifier.fillMaxSize().clickable { pauseGame() }
                                .pointerInput(request.songId, nonce) {
                                    // Mantener pulsada la pausa 2 s: vista previa de la celebración, sin guardar
                                    awaitPointerEventScope {
                                        while (true) {
                                            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                                            if (downEvent.changes.none { it.pressed }) continue
                                            var released = false
                                            withTimeoutOrNull(2000L) {
                                                while (true) {
                                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                                    if (e.changes.none { it.pressed }) {
                                                        released = true
                                                        break
                                                    }
                                                }
                                            }
                                            if (!released) cheatPreview()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Pause, txt("Pausa", "Pause"), Modifier.size(20.dp), tint = Color.White)
                        }
                    }
                }
                val remaining = (level.duration - nowSec).coerceAtLeast(0f)
                val remSec = remaining.toInt()
                Text(
                    "-%d:%02d".format(remSec / 60, remSec % 60),
                    Modifier.padding(top = 4.dp, end = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
        if (!zen) {
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 58.dp)) {
                Box(Modifier.size(width = 180.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxWidth((energy / 100f).coerceIn(0f, 1f)).height(5.dp).background(accent))
                }
            }
        }


        // Consola de efectos activos arriba a la derecha: nombre y cuenta regresiva.
        // Al caducar, la línea se desvanece subiendo hacia la primera.
        val fxNow = nowSec
        val activeFx = buildList {
            if (shieldOn && shieldExpiresAt > fxNow) add(Triple(NoteKind.SHIELD, shieldExpiresAt - fxNow, 12f))
            if (magnetUntil > fxNow) add(Triple(NoteKind.POWER_MAGNET, magnetUntil - fxNow, 8f))
            if (boostUntil > fxNow) add(Triple(NoteKind.POWER_BOOST, boostUntil - fxNow, 10f))
            if (ghostUntil > fxNow) add(Triple(NoteKind.POWER_GHOST, ghostUntil - fxNow, 5f))
            if (slowUntil > fxNow) add(Triple(NoteKind.POWER_SLOW, slowUntil - fxNow, 6f))
        }
        if (activeFx.isNotEmpty()) {
            Column(
                Modifier.align(Alignment.TopStart).padding(top = 104.dp, start = 16.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                activeFx.forEach { (kind, remaining, total) ->
                    val age = total - remaining
                    val enter = (age / 0.3f).coerceIn(0f, 1f)
                    val exit = if (remaining < 0.6f) 1f - (remaining / 0.6f).coerceIn(0f, 1f) else 0f
                    val rowAlpha = minOf(enter, 1f - exit)
                    val fxName = when (kind) {
                        NoteKind.SHIELD -> txt("ESCUDO", "SHIELD")
                        NoteKind.POWER_MAGNET -> txt("IMÁN", "MAGNET")
                        NoteKind.POWER_BOOST -> txt("ESTRELLA x2", "STAR x2")
                        NoteKind.POWER_GHOST -> txt("FANTASMA", "GHOST")
                        else -> txt("CÁMARA LENTA", "SLOW-MO")
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.5f * rowAlpha),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.graphicsLayer { translationY = -16.dp.toPx() * exit },
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(powerColor(kind).copy(alpha = rowAlpha)))
                            Text(
                                " " + fxName + "  " + "%.1f".format(remaining) + "s",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = powerColor(kind).copy(alpha = rowAlpha),
                            )
                        }
                    }
                }
            }
        }

        // Cuenta atrás al empezar (3, 2, 1): la canción arranca al llegar a cero
        if (countdown > 0 && !paused) {
            val cf = (countElapsed / 0.75f).coerceIn(0f, 1f)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    countdown.toString(),
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White.copy(alpha = 1f - cf * 0.35f),
                    modifier = Modifier.graphicsLayer {
                        val s = 0.75f + cf * 0.45f
                        scaleX = s
                        scaleY = s
                    },
                )
            }
        }

        // Cartel del power-up en el tercio superior: entra y sale con fundido
        val bannerAge = nowSec - bannerAt
        val bk = bannerKind
        if (bk != null && bannerAge in 0f..1.7f) {
            val fadeIn = (bannerAge / 0.25f).coerceIn(0f, 1f)
            val fadeOut = ((1.7f - bannerAge) / 0.5f).coerceIn(0f, 1f)
            val bannerAlpha = minOf(fadeIn, fadeOut)
            val bannerText = when (bk) {
                NoteKind.POWER_MAGNET -> txt("IMÁN", "MAGNET")
                NoteKind.POWER_BOOST -> txt("ESTRELLA x2", "STAR x2")
                NoteKind.POWER_GHOST -> txt("FANTASMA", "GHOST")
                NoteKind.POWER_SLOW -> txt("CÁMARA LENTA", "SLOW-MO")
                NoteKind.SHIELD -> txt("ESCUDO", "SHIELD")
                else -> ""
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                // Baja según cuántas líneas tenga la consola de efectos a la izquierda (sin montarse)
                GlassCard(Modifier.padding(top = (116 + activeFx.size * 38).dp).alpha(bannerAlpha)) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(powerColor(bk)))
                        Text(
                            "  " + bannerText,
                            style = MaterialTheme.typography.titleMedium,
                            color = powerColor(bk),
                            fontWeight = FontWeight.Light,
                            letterSpacing = 2.sp,
                        )
                    }
                }
            }
        }

        // Texto discreto de aciertos (perfecto/combo): pequeño, abajo sobre la nave, fundido corto
        val fbAge = nowSec - feedbackAt
        if (feedbackText.isNotEmpty() && fbAge in 0f..0.85f) {
            val fbAlpha = (1f - (fbAge / 0.85f).coerceIn(0f, 1f)) * 0.9f
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Text(
                    feedbackText,
                    Modifier.padding(bottom = 150.dp).alpha(fbAlpha)
                        .graphicsLayer { translationY = -fbAge * 22f },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (feedbackGold) Color(0xFFFFC857) else Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Light,
                    letterSpacing = 3.sp,
                )
            }
        }

        // Fundido a negro tras cruzar el portal, justo antes de Resultados
        if (fading) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (fadeElapsed / 0.5f).coerceIn(0f, 1f))))
        }

        }

        if (paused) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable { },
                contentAlignment = Alignment.Center,
            ) {
                // Ventana tipo glass: semitransparente, con borde claro; detrás, el juego desenfocado
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.padding(horizontal = 28.dp),
                ) {
                    Column(
                        Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            txt("Pausa", "Paused"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Light,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Text(
                            song.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (!zen) Text(
                            txt("Energía", "Energy") + ": $energy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Button(onClick = { resumeGame() }, Modifier.fillMaxWidth().height(50.dp)) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.padding(end = 8.dp))
                            Text(txt("Continuar", "Resume"))
                        }
                        TextButton(onClick = { restartGame() }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Refresh, null, Modifier.padding(end = 8.dp)); Text(txt("Reiniciar", "Restart"))
                        }
                        if (nextReq != null) {
                            TextButton(onClick = { skipTo(nextReq) }, Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.SkipNext, null, Modifier.padding(end = 8.dp)); Text(txt("Siguiente canción", "Next song"))
                            }
                        }
                        if (prevReq != null) {
                            TextButton(onClick = { skipTo(prevReq) }, Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.SkipPrevious, null, Modifier.padding(end = 8.dp)); Text(txt("Anterior", "Previous"))
                            }
                        }
                        TextButton(onClick = { runCatching { player.pause() }; onExitPrepare() }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Settings, null, Modifier.padding(end = 8.dp)); Text(txt("Cambiar preparación", "Change setup"))
                        }
                        TextButton(onClick = { runCatching { player.pause() }; onExitLibrary() }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Home, null, Modifier.padding(end = 8.dp)); Text(txt("Salir a canciones", "Exit to songs"))
                        }
                    }
                }
            }
        }
    }
}

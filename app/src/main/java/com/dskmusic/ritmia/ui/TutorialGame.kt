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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.game.GameNote
import com.dskmusic.ritmia.game.NoteKind
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

private enum class TutStep(val titleEs: String, val titleEn: String, val hintEs: String, val hintEn: String) {
    MOVE("Muévete", "Move", "Desliza a izquierda o derecha para cambiar de carril.", "Swipe left or right to change lane."),
    ORB("Coge el orbe", "Collect the orb", "El orbe está en el carril izquierdo. Ponte ahí para cogerlo.", "The orb is in the left lane. Get there to collect it."),
    WALL("Esquiva la X", "Dodge the X", "La X bloquea el carril central. Apártate antes de que llegue.", "The X blocks the center lane. Move away before it arrives."),
    JUMP("Salta", "Jump", "Desliza hacia arriba para saltar la barrera baja.", "Swipe up to jump the low barrier."),
    DUCK("Agáchate", "Duck", "Desliza hacia abajo para pasar bajo el panel.", "Swipe down to duck under the panel."),
    SHIELD("Escudo dorado", "Golden shield", "El orbe dorado te protege de un golpe. Está a la derecha.", "The golden orb shields you from one hit. It's on the right."),
    POWER("Estrella x2", "Star x2", "La estrella dorada duplica tus puntos unos segundos. Está a la derecha.", "The golden star doubles your points for a few seconds. It's on the right."),
    MAGNET("Imán", "Magnet", "Coge el imán y los orbes vendrán a ti desde cualquier carril.", "Grab the magnet and orbs will come to you from any lane."),
    GHOST("Fantasma", "Ghost", "Coge el fantasma y atraviesa la X sin perder la cadena.", "Grab the ghost and pass through the X without breaking your streak."),
}

private enum class TutPhase { RUNNING, CELEBRATE, RETRY }

private data class TutBurst(val start: Float, val lane: Int, val bad: Boolean)

/**
 * Tutorial interactivo (solo vertical): el jugador practica de verdad los seis gestos
 * con elementos del juego que se acercan despacio, con flechas de ayuda junto al avatar.
 */
@Composable
fun InteractiveTutorial(onExit: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = RitmiaApp.prefs
    val sceneKind = remember { SceneKind.fromChoice(prefs.defaultScene) }
    // El tutorial usa la paleta del escenario, no el color de la interfaz
    val accent = sceneGameAccent(sceneKind, 0f)
    val reduce = prefs.reduceEffects
    val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }

    fun buzz(ms: Long) {
        if (!prefs.vibration) return
        runCatching {
            val v = ctx.getSystemService(Vibrator::class.java) ?: return
            v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    val steps = TutStep.entries
    var stepIndex by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(TutPhase.RUNNING) }
    var phaseEndsAt by remember { mutableFloatStateOf(0f) }
    var spawnAt by remember { mutableFloatStateOf(0.4f) }
    var nowSec by remember { mutableFloatStateOf(0f) }
    var lane by remember { mutableIntStateOf(1) }
    var jumpStart by remember { mutableFloatStateOf(-10f) }
    var duckStart by remember { mutableFloatStateOf(-10f) }
    var laneChangeAt by remember { mutableFloatStateOf(-10f) }
    var subTaken by remember { mutableStateOf(false) }
    val bursts = remember { mutableListOf<TutBurst>() }
    val travelDur = 2.7f
    val jumpDur = 0.70f
    val duckDur = 0.65f

    fun resetStep() {
        subTaken = false
        lane = 1
        jumpStart = -10f
        duckStart = -10f
        phase = TutPhase.RUNNING
        spawnAt = nowSec + 0.45f
    }

    fun celebrate() {
        phase = TutPhase.CELEBRATE
        phaseEndsAt = nowSec + 1.15f
        bursts.add(TutBurst(nowSec, lane, false))
        buzz(18)
    }

    fun onSwipe(horizontal: Int, vertical: Int) {
        if (finished || phase != TutPhase.RUNNING) return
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

    BackHandler { onExit() }

    // Reloj del tutorial y máquina de pasos (un solo escritor: este bucle).
    LaunchedEffect(Unit) {
        var lastMs = -1L
        while (true) {
            val ms = withFrameMillis { it }
            if (lastMs < 0) lastMs = ms
            val dt = ((ms - lastMs) / 1000f).coerceIn(0f, 0.1f)
            lastMs = ms
            if (landscape || finished) continue
            nowSec += dt
            val t = nowSec
            val step = steps[stepIndex]
            val jumping = t >= jumpStart && t <= jumpStart + jumpDur
            val ducking = t >= duckStart && t <= duckStart + duckDur
            when (phase) {
                TutPhase.RUNNING -> {
                    if (step == TutStep.MOVE) {
                        if (lane != 1) celebrate()
                    } else {
                        val p = (t - spawnAt) / travelDur
                        if (p >= 1f) {
                            val ok = when (step) {
                                TutStep.ORB -> lane == 0
                                TutStep.SHIELD -> lane == 2
                                TutStep.WALL -> lane != 1
                                TutStep.JUMP -> jumping
                                TutStep.DUCK -> ducking
                                TutStep.POWER -> lane == 2
                                TutStep.MAGNET -> if (!subTaken) lane == 2 else true
                                TutStep.GHOST -> if (!subTaken) lane == 0 else lane == 1
                                else -> false
                            }
                            if (ok && (step == TutStep.MAGNET || step == TutStep.GHOST) && !subTaken) {
                                // Primera mitad del paso: power-up cogido, ahora viene su prueba
                                subTaken = true
                                spawnAt = t + 0.5f
                                bursts.add(TutBurst(t, lane, false))
                                buzz(18)
                            } else if (ok) celebrate() else {
                                phase = TutPhase.RETRY
                                phaseEndsAt = t + 1.05f
                                bursts.add(TutBurst(t, lane, true))
                                buzz(50)
                            }
                        }
                    }
                }
                TutPhase.CELEBRATE -> if (t >= phaseEndsAt) {
                    if (stepIndex >= steps.lastIndex) {
                        finished = true
                    } else {
                        stepIndex++
                        resetStep()
                    }
                }
                TutPhase.RETRY -> if (t >= phaseEndsAt) {
                    phase = TutPhase.RUNNING
                    spawnAt = t + 0.55f
                }
            }
        }
    }

    val laneAnim by animateFloatAsState(targetValue = lane.toFloat(), animationSpec = tween(160, easing = FastOutSlowInEasing), label = "tutLane")
    val step = steps[stepIndex]
    val elemKind: NoteKind = when (step) {
        TutStep.ORB -> NoteKind.ORB
        TutStep.SHIELD -> NoteKind.SHIELD
        TutStep.WALL -> NoteKind.WALL_LANE
        TutStep.JUMP -> NoteKind.WALL_LOW
        TutStep.DUCK -> NoteKind.WALL_HIGH
        TutStep.POWER -> NoteKind.POWER_BOOST
        TutStep.MAGNET -> if (subTaken) NoteKind.ORB else NoteKind.POWER_MAGNET
        TutStep.GHOST -> if (subTaken) NoteKind.WALL_LANE else NoteKind.POWER_GHOST
        else -> NoteKind.ORB
    }
    val elemLane: Int = when (step) {
        TutStep.ORB -> 0
        TutStep.SHIELD -> 2
        TutStep.POWER -> 2
        TutStep.MAGNET -> if (subTaken) 0 else 2
        TutStep.GHOST -> if (subTaken) 1 else 0
        else -> 1
    }
    val elemP = if (step == TutStep.MOVE || finished) 0f else ((nowSec - spawnAt) / travelDur).coerceIn(0f, 1.05f)
    val elemVisible = step != TutStep.MOVE && !finished && phase != TutPhase.RETRY && nowSec >= spawnAt && elemP <= 1.02f &&
        !(phase == TutPhase.CELEBRATE)

    Box(Modifier.fillMaxSize().clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) {
            drawScene(sceneKind, sceneBaseColor(sceneKind), nowSec, (nowSec * 1.2f) % 1f, reduce)
        }
        Canvas(
            Modifier.fillMaxSize().navigationBarsPadding().pointerInput(Unit) {
                val thresh = 36.dp.toPx()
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
                        var done = false
                        while (!done) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val delta = ch.position - lastPos
                            lastPos = ch.position
                            accX += delta.x
                            accY += delta.y
                            if (abs(accX) >= thresh && abs(accX) >= abs(accY)) {
                                val s = if (accX >= 0f) 1 else -1
                                if (hDir == 0 || s != hDir) {
                                    onSwipe(s, 0)
                                    hDir = s
                                }
                                accX = 0f
                            } else if (abs(accY) >= thresh && abs(accY) > abs(accX)) {
                                val s = if (accY >= 0f) 1 else -1
                                if (vDir == 0 || s != vDir) {
                                    onSwipe(0, s)
                                    vDir = s
                                }
                                accY = 0f
                            }
                            if (!ch.pressed) {
                                if (hDir == 0 && vDir == 0 && maxOf(abs(accX), abs(accY)) >= thresh * 0.7f) {
                                    if (abs(accX) >= abs(accY)) onSwipe(if (accX >= 0f) 1 else -1, 0)
                                    else onSwipe(0, if (accY >= 0f) 1 else -1)
                                }
                                done = true
                            }
                            ch.consume()
                        }
                    }
                }
            }
        ) {
            val t = nowSec
            val geom = trackGeom(size)
            drawTrack(t, accent, reduce, false, (t * 1.2f) % 1f, geom, currentLane = lane)
            val e = elemP.pow(1.7f)
            val s = (20f + 52f * e).dp.toPx()
            if (elemVisible) {
                when (elemKind) {
                    NoteKind.ORB -> {
                        val c = lanePoint(geom, elemLane, elemP)
                        drawOrb(sceneKind, c, (6f + 9f * e).dp.toPx(), accent, t, false)
                    }
                    NoteKind.SHIELD -> {
                        val c = lanePoint(geom, elemLane, elemP)
                        drawOrb(sceneKind, c, (6f + 9f * e).dp.toPx(), accent, t, true)
                    }
                    NoteKind.POWER_MAGNET, NoteKind.POWER_BOOST, NoteKind.POWER_GHOST, NoteKind.POWER_SLOW -> {
                        val c = lanePoint(geom, elemLane, elemP)
                        drawPowerUp(c, (7f + 9f * e).dp.toPx(), elemKind, t, false)
                    }
                    NoteKind.WALL_LANE -> drawTravelObstacle(
                        sceneKind, GameNote(0, 0f, NoteKind.WALL_LANE, lane = elemLane),
                        lanePoint(geom, elemLane, elemP), s * 1.15f, accent,
                    )
                    NoteKind.WALL_LOW, NoteKind.WALL_HIGH -> drawTravelObstacle(
                        sceneKind, GameNote(0, 0f, elemKind, lane = 1),
                        lanePoint(geom, 1, elemP), s * 1.75f, accent,
                    )
                    else -> Unit
                }
            }
            // Anillo sobre el carril destino (orbe, escudo o hueco libre de la X)
            val targetLane = when (step) {
                TutStep.ORB -> 0
                TutStep.SHIELD -> 2
                TutStep.POWER -> 2
                TutStep.MAGNET -> if (subTaken) -1 else 2
                TutStep.GHOST -> if (subTaken) 1 else 0
                TutStep.WALL -> if (lane == 1) -1 else lane
                else -> -1
            }
            if (targetLane >= 0 && phase == TutPhase.RUNNING && !finished) {
                val tp = geom.laneBottom[targetLane]
                val pulseA = 0.45f + 0.3f * sin(t * 6f)
                drawOval(
                    accent.copy(alpha = pulseA),
                    Offset(tp.x - 34.dp.toPx(), tp.y - 10.dp.toPx()),
                    Size(68.dp.toPx(), 20.dp.toPx()),
                    style = Stroke(3f),
                )
            }
            // Avatar (misma geometría que en el juego)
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
            val avatarC = Offset(lx, geom.laneBottom[1].y - avatarR * 0.55f + jumpOff)
            drawOval(
                Color.Black.copy(alpha = 0.35f),
                Offset(lx - avatarR * 1.15f, geom.laneBottom[1].y - avatarR * 0.30f),
                Size(avatarR * 2.3f, avatarR * 0.60f),
            )
            val tutShipColor = if (!prefs.shipColorAuto) Color(prefs.shipColor) else sceneGameAccent(sceneKind, 0f)
            drawAvatar(
                sceneKind, avatarC, avatarR, tutShipColor, t, tilt, duckScale, reduce,
                style = ShipStyle(prefs.shipModel, prefs.shipWings, prefs.shipTrail, prefs.shipCanopy),
            )
            // Flechas de ayuda junto al personaje, según el paso
            if (phase == TutPhase.RUNNING && !finished && !reduce) {
                val pulse = 0.55f + 0.45f * sin(t * 5f)
                val arrowS = avatarR * 0.95f
                val white = Color.White.copy(alpha = pulse)
                fun hintArrow(at: Offset, angle: Float) = drawBoldArrow(at, arrowS, angle, white)
                when (step) {
                    TutStep.MOVE -> {
                        hintArrow(Offset(avatarC.x - avatarR * 2.1f, avatarC.y), 270f)
                        hintArrow(Offset(avatarC.x + avatarR * 2.1f, avatarC.y), 90f)
                    }
                    TutStep.ORB -> if (lane != 0) hintArrow(Offset(avatarC.x - avatarR * 2.0f, avatarC.y), 270f)
                    TutStep.SHIELD -> if (lane != 2) hintArrow(Offset(avatarC.x + avatarR * 2.0f, avatarC.y), 90f)
                    TutStep.WALL -> when (lane) {
                        0 -> hintArrow(Offset(avatarC.x - avatarR * 1.6f, avatarC.y), 270f)
                        2 -> hintArrow(Offset(avatarC.x + avatarR * 1.6f, avatarC.y), 90f)
                        else -> {
                            hintArrow(Offset(avatarC.x - avatarR * 2.0f, avatarC.y), 270f)
                            hintArrow(Offset(avatarC.x + avatarR * 2.0f, avatarC.y), 90f)
                        }
                    }
                    TutStep.JUMP -> hintArrow(Offset(avatarC.x, avatarC.y - avatarR * 2.1f), 0f)
                    TutStep.DUCK -> hintArrow(Offset(avatarC.x, avatarC.y + avatarR * 2.0f), 180f)
                    TutStep.POWER -> if (lane != 2) hintArrow(Offset(avatarC.x + avatarR * 2.0f, avatarC.y), 90f)
                    TutStep.MAGNET -> if (!subTaken && lane != 2) hintArrow(Offset(avatarC.x + avatarR * 2.0f, avatarC.y), 90f)
                    TutStep.GHOST -> when {
                        !subTaken && lane != 0 -> hintArrow(Offset(avatarC.x - avatarR * 2.0f, avatarC.y), 270f)
                        subTaken && lane != 1 -> hintArrow(Offset(avatarC.x + avatarR * 2.0f, avatarC.y), 90f)
                        else -> Unit
                    }
                }
            }
            // Estallidos de acierto/fallo
            for (b in bursts.toList()) {
                val age = t - b.start
                if (age < 0f || age > 0.5f) continue
                val c = lanePoint(geom, b.lane, 1f)
                val rr = (10f + age * 90f).dp.toPx()
                val col = if (b.bad) Color(0xFFFF6B81) else accent
                drawCircle(col.copy(alpha = (1f - age / 0.5f) * 0.85f), rr, c, style = Stroke(3f))
            }
            // Marca de acierto sobre el avatar al completar el paso
            if (phase == TutPhase.CELEBRATE) {
                val cc = Offset(avatarC.x, avatarC.y - avatarR * 1.9f)
                drawCircle(Color(0xFF2EE6A8).copy(alpha = 0.95f), avatarR * 0.55f, cc)
                val check = Path().apply {
                    moveTo(cc.x - avatarR * 0.30f, cc.y)
                    lineTo(cc.x - avatarR * 0.08f, cc.y + avatarR * 0.24f)
                    lineTo(cc.x + avatarR * 0.34f, cc.y - avatarR * 0.26f)
                }
                drawPath(check, Color.White, style = Stroke(avatarR * 0.14f, cap = StrokeCap.Round))
            }
        }

        // Instrucción del paso actual, arriba y pegada al progreso
        if (!finished) {
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        txt("Paso ${stepIndex + 1} de ${steps.size}", "Step ${stepIndex + 1} of ${steps.size}"),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                    TextButton(onClick = onExit) {
                        Text(txt("Saltar", "Skip"), color = Color.White)
                    }
                }
                GlassCard(Modifier.widthIn(max = 340.dp)) {
                    Column(
                        Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            txt(step.titleEs, step.titleEn),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Light,
                            color = Color.White,
                        )
                        Text(
                            when (phase) {
                                TutPhase.CELEBRATE -> txt("¡Perfecto! Así se hace.", "Perfect! That's it.")
                                TutPhase.RETRY -> txt("¡Casi! Mira la flecha e inténtalo otra vez.", "Almost! Watch the arrow and try again.")
                                TutPhase.RUNNING -> when {
                                    step == TutStep.MAGNET && subTaken -> txt("¡Imán activo! El orbe vendrá a ti solo.", "Magnet on! The orb will come to you on its own.")
                                    step == TutStep.GHOST && subTaken -> txt("¡Fantasma activo! Ponte en el carril de la X y atraviésala.", "Ghost on! Get into the X lane and pass through it.")
                                    else -> txt(step.hintEs, step.hintEn)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        // Tarjeta final al terminar los seis pasos
        if (finished) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                GlassCard(Modifier.padding(horizontal = 28.dp).widthIn(max = 360.dp)) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            txt("¡Ya sabes jugar!", "You know how to play!"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Light,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            txt(
                                "Muévete entre carriles, coge orbes y power-ups (imán, estrella x2, fantasma y cámara lenta), salta, agáchate y apártate de las X. Al avanzar la canción cambian los colores y al final cruzas el portal. Personaliza tu nave en Inicio.",
                                "Move between lanes, collect orbs and power-ups (magnet, star x2, ghost and slow-mo), jump, duck and dodge the Xs. Colors shift as the song plays and you cross the portal at the end. Customize your ship from Home.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onExit, Modifier.fillMaxWidth()) {
                            Text(txt("A jugar", "Play"))
                        }
                        TextButton(onClick = {
                            stepIndex = 0
                            finished = false
                            bursts.clear()
                            resetStep()
                        }) {
                            Text(txt("Repetir el tutorial", "Replay the tutorial"), color = Color.White)
                        }
                    }
                }
            }
        }

        // Solo vertical: en horizontal el tutorial se pausa con este aviso
        if (landscape) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                GlassCard(Modifier.padding(horizontal = 28.dp).widthIn(max = 340.dp)) {
                    Column(
                        Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            txt("Solo en vertical", "Portrait only"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Light,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            txt(
                                "El tutorial se practica con el móvil en vertical. Gíralo y seguimos donde ibas.",
                                "This tutorial is practiced with the phone in portrait. Rotate it and we'll carry on.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onExit, Modifier.fillMaxWidth()) {
                            Text(txt("Salir del tutorial", "Exit the tutorial"))
                        }
                    }
                }
            }
        }
    }
}

package com.dskmusic.ritmia.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.audio.BeatAnalyzer
import com.dskmusic.ritmia.audio.Sfx
import com.dskmusic.ritmia.audio.SfxSet
import com.dskmusic.ritmia.data.SongItem
import com.dskmusic.ritmia.game.Difficulty
import com.dskmusic.ritmia.game.GameMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrepareScreen(
    songId: String,
    pending: PlayRequest?,
    onBack: () -> Unit,
    onPlay: (PlayRequest) -> Unit,
) {
    val store = RitmiaApp.store
    val prefs = RitmiaApp.prefs
    val ctx = LocalContext.current
    val hasMp3 = remember {
        Sfx.prepare(ctx)
        Sfx.hasRootSounds()
    }
    LaunchedEffect(hasMp3) {
        if (!hasMp3 && SfxSet.fromInt(prefs.sfxKit) == SfxSet.MP3) prefs.sfxKit = SfxSet.CLASICO.ordinal
    }
    val accent = Color(prefs.accent)
    val esNow = isEs()
    val scope = rememberCoroutineScope()
    var song by remember(songId) { mutableStateOf(store.get(songId)) }
    val s = song
    if (s == null) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { BackButton(onBack) }
            EmptyState(
                Icons.Default.PlayArrow,
                txt("Canción no encontrada", "Song not found"),
                txt("Puede que la hayas borrado. Vuelve a la biblioteca.", "It may have been deleted. Go back to your library."),
            )
        }
        return
    }

    val initial = pending ?: defaultRequest(s, prefs, autoplay = false)
    var sceneChoice by remember(songId) { mutableIntStateOf(SceneKind.fromChoice(initial.sceneChoice).index) }
    var difficulty by remember(songId) { mutableStateOf(initial.difficulty) }
    var mode by remember(songId) { mutableStateOf(GameMode.TRAVEL) }
    var previewScene by remember(songId) { mutableStateOf(SceneKind.fromChoice(initial.sceneChoice)) }
    var bpmState by remember(songId) { mutableFloatStateOf(s.bpm.toFloat().coerceIn(55f, 220f)) }
    var offsetState by remember(songId) { mutableIntStateOf(s.offsetMs) }
    var appliedOffset by remember(songId) { mutableIntStateOf(s.offsetMs) }
    var sensState by remember(songId) {
        mutableFloatStateOf(if (s.analyzed) s.sens else prefs.sensitivity)
    }
    var analyzing by remember(songId) { mutableStateOf(false) }
    var progress by remember(songId) { mutableFloatStateOf(0f) }
    var job by remember(songId) { mutableStateOf<Job?>(null) }
    var sfxPreview by remember(songId) { mutableStateOf<SfxSet?>(null) }
    // Duración elegida para esta partida: la de la petición o la duración por defecto de Ajustes (0 = completa)
    var durationChoice by remember(songId) { mutableStateOf(pending?.maxDurationSec ?: prefs.defaultDurationSec) }

    fun currentRequest(): PlayRequest = PlayRequest(
        songId = songId,
        mode = mode,
        difficulty = difficulty,
        sceneChoice = sceneChoice,
        maxDurationSec = durationChoice,
        playlistIds = pending?.playlistIds ?: listOf(songId),
        playlistIndex = pending?.playlistIndex ?: 0,
        shuffle = pending?.shuffle ?: false,
        autoplay = true,
    )

    fun saveChoices() {
        val cur = store.get(songId) ?: return
        val updated = cur.copy(
            lastScene = sceneChoice,
            lastDifficulty = difficulty.ordinal,
            lastMode = mode.ordinal,
            sens = sensState,
        )
        store.replace(updated)
        song = updated
    }

    fun startAnalysis(req: PlayRequest?, force: Boolean = false) {
        job?.cancel()
        job = scope.launch {
            analyzing = true
            progress = 0f
            try {
                val cur = store.get(songId) ?: error("missing")
                val updated = store.ensureAnalyzed(cur, force) { progress = it }
                song = updated
                bpmState = updated.bpm.toFloat().coerceIn(55f, 220f)
                offsetState = updated.offsetMs
                appliedOffset = updated.offsetMs
                analyzing = false
                if (req != null) onPlay(req)
            } catch (e: CancellationException) {
                analyzing = false
            } catch (e: Exception) {
                analyzing = false
                val msg = when (e.message) {
                    "toolong" -> if (esNow) "La canción supera los 10 minutos" else "The song is longer than 10 minutes"
                    "missing" -> if (esNow) "No se encuentra el archivo de la canción" else "The song file was not found"
                    else -> if (esNow) "No se pudo analizar la canción" else "The song could not be analyzed"
                }
                NoticeBus.show(msg, msg, ok = false, toast = true)
            }
        }
    }

    // Lista para jugar sin pasar por análisis: rejilla aplicada Y PCM ya decodificado en disco.
    // Las incluidas con rejilla precalculada nacen "analizadas" en la biblioteca, pero el PCM
    // y la forma de onda se generan al abrirlas aquí (decodificar, sin recalcular beats).
    fun readyToPlay(cur: SongItem): Boolean =
        cur.analyzed && cur.pcmRate > 0 && cur.pcmFrames > 0 && store.pcmFile(cur).exists()

    LaunchedEffect(songId) {
        val p = pending
        if (readyToPlay(s)) {
            if (p != null && p.autoplay) onPlay(p)
        } else if (p != null && p.autoplay) {
            startAnalysis(p)
        } else if (s.analyzed) {
            startAnalysis(null)
        }
    }

    fun applyBpm(newBpm: Double) {
        val cur = store.get(songId) ?: return
        val grid = cur.grid() ?: return
        val ng = BeatAnalyzer.retimedGrid(grid, newBpm, cur.durationSec)
        val updated = cur.copy(bpm = ng.bpm, beats = ng.beats, strengths = ng.strengths)
        store.replace(updated)
        song = updated
        bpmState = ng.bpm.toFloat()
    }

    fun applyOffset(newMs: Int) {
        val cur = store.get(songId) ?: return
        val grid = cur.grid() ?: return
        val delta = (newMs - appliedOffset) / 1000f
        val ng = BeatAnalyzer.shiftedGrid(grid, delta, cur.durationSec)
        val updated = cur.copy(beats = ng.beats, strengths = ng.strengths, offsetMs = newMs)
        store.replace(updated)
        song = updated
        appliedOffset = newMs
    }

    fun applySens(v: Float) {
        val cur = store.get(songId) ?: return
        val updated = cur.copy(sens = v)
        store.replace(updated)
        song = updated
    }

    fun playClicked() {
        saveChoices()
        val req = currentRequest()
        val cur = store.get(songId)
        if (cur != null && readyToPlay(cur)) onPlay(req) else startAnalysis(req)
    }

    Column(Modifier.fillMaxSize()) {
        // Sin título arriba (petición del autor): solo la flecha, estilo juego.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton {
                if (analyzing) job?.cancel()
                onBack()
            }
        }
        if (analyzing) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    if (s.analyzed) txt("Preparando el audio de", "Preparing the audio for")
                    else txt("Detectando los beats de", "Detecting the beats of"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    s.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                )
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().height(6.dp))
                Text(
                    "${(progress * 100).toInt()}%",
                    Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { job?.cancel() }, modifier = Modifier.padding(top = 18.dp)) {
                    Text(txt("Cancelar", "Cancel"))
                }
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Previsualización del escenario
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp))) {
                    SceneCanvas(previewScene, sceneBaseColor(previewScene), Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        GlassCard {
                            Text(
                                sceneName(previewScene),
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(s.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light)
                Text(
                    listOfNotNull(
                        s.artist.ifBlank { null },
                        if (s.durationSec > 0f) fmtDuration(s.durationSec) else null,
                        if (s.analyzed) fmtBpm(bpmState.toDouble()) + " BPM" else null,
                        pending?.playlistLabel,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Section(txt("Escenario", "Scenery"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SceneKind.entries.forEach { kind ->
                        FilterChip(
                            selected = sceneChoice == kind.index,
                            onClick = {
                                sceneChoice = kind.index
                                previewScene = kind
                                saveChoices()
                            },
                            label = { Text(sceneName(kind), maxLines = 1) },
                        )
                    }
                }

                Section(txt("Dificultad", "Difficulty"))
                SegmentedChoices(
                    options = listOf(txt("Suave", "Gentle"), txt("Normal", "Normal"), txt("Intensa", "Intense")),
                    selected = difficulty.ordinal,
                    onSelect = { difficulty = Difficulty.entries[it]; saveChoices() },
                    showCheck = false,
                )

                Section(txt("Duración de la partida", "Match length"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DURATION_CHOICES.forEach { (secs, esLabel, enLabel) ->
                        FilterChip(
                            selected = durationChoice == secs,
                            onClick = { durationChoice = secs },
                            label = { Text(if (esNow) esLabel else enLabel, maxLines = 1) },
                        )
                    }
                }

                Section(txt("Opciones de partida", "Match options"))
                SwitchRow(
                    txt("Empezar en el drop", "Start at the drop"),
                    txt("La partida empieza en el primer momento destacado de la canción.", "The match starts at the song's first highlight."),
                    prefs.startAtDrop,
                ) { prefs.startAtDrop = it }
                SwitchRow(
                    txt("Carril fantasma", "Ghost lane"),
                    txt("Muestra tu mejor pasada en esta canción como una sombra.", "Shows your best run on this song as a shadow."),
                    prefs.ghostLane,
                ) { prefs.ghostLane = it }

                bestCard(s, mode, difficulty)
                analysisSection(
                    song = s,
                    bpmFloat = bpmState,
                    offsetMs = offsetState,
                    sens = sensState,
                    onBpm = { bpmState = it },
                    onOffset = { offsetState = it.roundToInt() },
                    onSens = { sensState = it },
                    onApplyBpm = { applyBpm(it) },
                    onApplyOffset = { applyOffset(it) },
                    onApplySens = { applySens(it) },
                    onAnalyzeNow = { startAnalysis(null) },
                    onReanalyze = {
                        val cur = store.get(songId)
                        if (cur != null) {
                            val cleared = cur.copy(analyzed = false, beats = emptyList(), strengths = emptyList(), bpm = 0.0)
                            store.replace(cleared)
                            song = cleared
                            startAnalysis(null, force = true)
                        }
                    },
                )

                // Kits numerados en una fila; el último (altavoz) es el silencio y no abre vista previa.
                Section(txt("Sonido", "Sound"))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // La casilla del 7 se sustituye por el kit MP3 (icono de onda) solo si hay .mp3 en la raíz.
                    val kitSlots = listOf(
                        SfxSet.CLASICO, SfxSet.NEON, SfxSet.CRISTAL, SfxSet.PROFUNDO, SfxSet.PLUCK, SfxSet.PAD,
                        if (hasMp3) SfxSet.MP3 else SfxSet.BOOM,
                        SfxSet.MUTE,
                    )
                    kitSlots.forEachIndexed { index, set ->
                        val kitSelected = SfxSet.fromInt(prefs.sfxKit) == set
                        Box(
                            Modifier.weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (kitSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                                .pointerInput(set) {
                                    // Toque corto: selecciona el kit y suena una demo. Pulsación de 1 s: abre la vista previa completa.
                                    awaitPointerEventScope {
                                        while (true) {
                                            val downChange = awaitPointerEvent().changes.firstOrNull { it.changedToDown() } ?: continue
                                            val startMs = downChange.uptimeMillis
                                            var longFired = false
                                            var released = false
                                            while (!released) {
                                                val change = awaitPointerEvent().changes.firstOrNull() ?: continue
                                                if (!longFired && change.uptimeMillis - startMs >= 1000L) {
                                                    longFired = true
                                                    prefs.sfxKit = set.ordinal
                                                    if (set != SfxSet.MUTE) sfxPreview = set
                                                }
                                                if (change.changedToUp()) released = true
                                            }
                                            if (!longFired) {
                                                prefs.sfxKit = set.ordinal
                                                Sfx.prepare(ctx)
                                                Sfx.play(ctx, "collect", set)
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (set == SfxSet.MUTE) {
                                Icon(
                                    Icons.Default.VolumeOff, null,
                                    Modifier.size(20.dp),
                                    tint = if (kitSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            } else if (set == SfxSet.MP3) {
                                Icon(
                                    Icons.Default.GraphicEq, null,
                                    Modifier.size(20.dp),
                                    tint = if (kitSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            } else {
                                Text(
                                    "${index + 1}",
                                    color = if (kitSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
                Text(
                    txt("Toca un kit para probarlo. Mantén apretado 1 segundo para ver todos sus sonidos.", "Tap a kit to try it. Hold for 1 second to see all its sounds."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!analyzing) {
            Box(Modifier.navigationBarsPadding().padding(20.dp)) {
                Button(onClick = { playClicked() }, Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.padding(end = 8.dp))
                    Text(txt("Jugar", "Play"), style = MaterialTheme.typography.titleMedium)
                    pending?.playlistLabel?.let { Text(" · $it", style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }

    // Vista previa del set tocado: suena el de recoger al abrir y cada fila toca su sonido.
    sfxPreview?.let { set ->
        LaunchedEffect(set) {
            Sfx.prepare(ctx)
            Sfx.play(ctx, "collect", set)
        }
        AlertDialog(
            onDismissRequest = { sfxPreview = null },
            title = { Text(if (set == SfxSet.MP3) "Kit MP3" else "Kit ${set.ordinal + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        txt("Todos los sonidos de este kit. Tócalos para oírlos:", "All sounds from this kit. Tap to hear them:"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    SFX_PREVIEW.forEach { (name, esLabel, enLabel) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    Sfx.prepare(ctx)
                                    Sfx.play(ctx, name, set)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.PlayArrow, null,
                                Modifier.padding(end = 10.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(if (esNow) esLabel else enLabel, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sfxPreview = null }) { Text(txt("Cerrar", "Close")) }
            },
        )
    }
}

@Composable
private fun bestCard(song: SongItem, mode: GameMode, difficulty: Difficulty) {
    val best = song.bestFor(mode.ordinal, difficulty.ordinal) ?: return
    if (best.score <= 0) return
    Section(txt("Tu marca en este modo", "Your best in this mode"))
    val gradeNum = gradeDisplay(best.grade).toIntOrNull() ?: 0
    val scoreText = java.text.NumberFormat.getIntegerInstance(java.util.Locale("es")).format(best.score)
    SurfaceCardRow {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(scoreText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light, color = Color.White)
                Text(txt("Puntos", "Score"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${gradeDisplay(best.grade)}/10", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Light, color = gradeColor(gradeNum))
                Text(txt("Nota", "Grade"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(best.combo.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light, color = Color.White)
                Text(txt("Combo máximo", "Max combo"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SurfaceCardRow(content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

@Composable
private fun analysisSection(
    song: SongItem,
    bpmFloat: Float,
    offsetMs: Int,
    sens: Float,
    onBpm: (Float) -> Unit,
    onOffset: (Float) -> Unit,
    onSens: (Float) -> Unit,
    onApplyBpm: (Double) -> Unit,
    onApplyOffset: (Int) -> Unit,
    onApplySens: (Float) -> Unit,
    onAnalyzeNow: () -> Unit,
    onReanalyze: () -> Unit,
) {
    Section(txt("Análisis de beats", "Beat analysis"))
    if (!song.analyzed) {
        Text(
            txt(
                "Aún no se ha analizado. Al jugar (o ahora) detectaré el tempo y la posición de cada beat de «${song.title}».",
                "Not analyzed yet. When you play (or now) I will detect the tempo and every beat position in “${song.title}”.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onAnalyzeNow, modifier = Modifier.padding(top = 10.dp)) {
            Icon(Icons.Default.Refresh, null, Modifier.padding(end = 8.dp))
            Text(txt("Analizar ahora", "Analyze now"))
        }
        return
    }
    WaveformWithBeats(song)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${fmtBpm(bpmFloat.toDouble())} BPM",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Light,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = {
            val nb = (bpmFloat.toDouble() / 2).coerceAtLeast(40.0)
            onBpm(nb.toFloat()); onApplyBpm(nb)
        }) { Text("÷2", maxLines = 1) }
        OutlinedButton(onClick = {
            val nb = (bpmFloat.toDouble() * 2).coerceAtMost(240.0)
            onBpm(nb.toFloat()); onApplyBpm(nb)
        }) { Text("×2", maxLines = 1) }
    }
    LabeledSlider(txt("Tempo (BPM)", "Tempo (BPM)"), bpmFloat, 55f..220f, fmtBpm(bpmFloat.toDouble()), onDone = { onApplyBpm(bpmFloat.toDouble()) }, onChange = onBpm)
    LabeledSlider(
        txt("Desplazamiento de beats", "Beat shift"), offsetMs.toFloat(), -500f..500f, "$offsetMs ms",
        onDone = { onApplyOffset(offsetMs) }, onChange = onOffset,
    )
    LabeledSlider(
        txt("Sensibilidad del nivel", "Level sensitivity"), sens, 0.6f..1.6f, "${(sens * 100).toInt()}%",
        onDone = { onApplySens(sens) }, onChange = onSens,
    )
    Text(
        txt(
            "Si suena a la mitad o al doble de rápido, usa ÷2 o ×2. El desplazamiento mueve toda la rejilla.",
            "If it sounds half or double as fast, use ÷2 or ×2. The shift moves the whole grid.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onReanalyze, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)) {
        Icon(Icons.Default.Refresh, null, Modifier.padding(end = 8.dp))
        Text(txt("Reanalizar canción", "Re-analyze song"))
    }
}

/** Forma de onda con la rejilla de beats encima (tiempos fuertes en dorado). */
@Composable
private fun WaveformWithBeats(song: SongItem) {
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val tick = MaterialTheme.colorScheme.primary
    val strongTick = Color(0xFFFFC857)
    val peaks = song.waveform
    val beats = song.beats
    val dur = song.durationSec.coerceAtLeast(0.1f)
    Canvas(
        Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        val w = size.width; val h = size.height
        if (peaks.isNotEmpty()) {
            val n = peaks.size
            val step = w / n
            val stroke = (step * 0.7f).coerceAtLeast(1.5f)
            for (i in 0 until n) {
                val x = i * step + step / 2
                val amp = (peaks[i] * h * 0.42f).coerceAtLeast(1.5f)
                drawLine(if (i % 2 == 0) bar.copy(alpha = 0.85f) else dim, Offset(x, h / 2 - amp), Offset(x, h / 2 + amp), stroke, StrokeCap.Round)
            }
        }
        beats.forEachIndexed { i, t ->
            val x = (t / dur) * w
            val strong = i % 4 == 0
            drawLine(
                if (strong) strongTick else tick.copy(alpha = 0.75f),
                Offset(x, 0f), Offset(x, if (strong) 20f else 12f),
                if (strong) 3f else 2f, StrokeCap.Round,
            )
        }
    }
}

/** Todos los sonidos de cada kit, para la vista previa de pulsación larga. */
private val SFX_PREVIEW = listOf(
    Triple("collect", "Recoger orbe", "Collect orb"),
    Triple("escape", "Orbe perdido", "Lost orb"),
    Triple("perfect", "Perfecto", "Perfect"),
    Triple("powerup", "Potenciador", "Power-up"),
    Triple("shield_up", "Escudo", "Shield"),
    Triple("absorb", "Absorber", "Absorb"),
    Triple("hit", "Fallo", "Miss"),
    Triple("portal", "Portal", "Portal"),
    Triple("finish", "Final", "Finish"),
)


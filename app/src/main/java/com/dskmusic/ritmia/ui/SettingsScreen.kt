package com.dskmusic.ritmia.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.data.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onTutorial: () -> Unit,
    incomingBackupUri: Uri?,
    onConsumedBackup: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = RitmiaApp.prefs
    val esNow = isEs()
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var restoreSettings by remember { mutableStateOf(false) }
    var licensesOpen by remember { mutableStateOf(false) }
    var accentOpen by remember { mutableStateOf(false) }
    // Procesado por lotes de toda la biblioteca (progreso y cola visibles)
    var batchOpen by remember { mutableStateOf(false) }
    var batchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var batchDone by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var batchFrac by remember { mutableFloatStateOf(0f) }
    var batchCurrent by remember { mutableStateOf("") }
    var batchQueue by remember { mutableStateOf<List<String>>(emptyList()) }
    var batchFinished by remember { mutableStateOf(false) }

    fun exportBackup() {
        scope.launch {
            working = true
            try {
                val uri = withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
                    val f = File(dir, "ritmia-backup-${System.currentTimeMillis()}.ritmia")
                    f.outputStream().use { out -> Backup.export(ctx, out) }
                    FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, if (esNow) "Guardar copia de Ritmia" else "Save Ritmia backup"))
            } catch (_: Exception) {
                NoticeBus.show("No se pudo crear la copia", "The backup could not be created", ok = false, toast = true)
            } finally {
                working = false
            }
        }
    }

    fun doImport(uri: Uri, withSettings: Boolean) {
        scope.launch {
            working = true
            try {
                val result = withContext(Dispatchers.IO) {
                    val input = ctx.contentResolver.openInputStream(uri) ?: error("noinput")
                    input.use { Backup.import(ctx, it, withSettings) }
                }
                val msg = if (esNow)
                    "Copia importada: ${result.added} canciones nuevas, ${result.skipped} omitidas" + if (result.settings) ". Reinicia la app para aplicar los ajustes." else "."
                else
                    "Backup imported: ${result.added} new songs, ${result.skipped} skipped" + if (result.settings) ". Restart the app to apply settings." else "."
                NoticeBus.show(msg, msg, toast = result.settings)
            } catch (_: Exception) {
                NoticeBus.show(
                    if (esNow) "Ese archivo no es una copia válida de Ritmia" else "That file is not a valid Ritmia backup",
                    if (esNow) "Ese archivo no es una copia válida de Ritmia" else "That file is not a valid Ritmia backup",
                    ok = false, toast = true,
                )
            } finally {
                working = false
            }
        }
    }

    /** Procesa en lote las canciones sin análisis o sin audio decodificado, una a una. */
    fun startBatch() {
        val store = RitmiaApp.store
        val pending = store.visible().filter { !it.analyzed || !store.pcmFile(it).exists() }
        if (pending.isEmpty()) return
        batchTotal = pending.size
        batchDone = 0
        batchFrac = 0f
        batchFinished = false
        batchCurrent = pending.first().title
        batchQueue = pending.drop(1).map { it.title }
        batchOpen = true
        batchJob = scope.launch {
            pending.forEachIndexed { idx, song ->
                batchCurrent = song.title
                store.ensureAnalyzed(song, false) { p -> batchFrac = p }
                batchDone = idx + 1
                batchFrac = 0f
                batchQueue = pending.drop(idx + 1).map { it.title }
            }
            batchFinished = true
            batchCurrent = ""
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }
    LaunchedEffect(incomingBackupUri) {
        if (incomingBackupUri != null) {
            pendingImport = incomingBackupUri
            onConsumedBackup()
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopBar(txt("Ajustes", "Settings"), onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Section(txt("Idioma", "Language"))
            SegmentedChoices(
                options = listOf(txt("Automático", "Automatic"), "Español", "English"),
                selected = prefs.lang,
                onSelect = { prefs.lang = it },
                showCheck = false,
            )

            Section(txt("Tema", "Theme"))
            SegmentedChoices(
                options = listOf(
                    txt("Automático", "Automatic"), txt("Claro", "Light"),
                    txt("Oscuro", "Dark"), "OLED",
                ),
                selected = prefs.theme,
                onSelect = { prefs.theme = it },
                showCheck = false,
            )

            Section(txt("Color de la interfaz", "Interface color"))
            PaletteRow(prefs.accent) { prefs.accent = it }
            Row(
                Modifier.fillMaxWidth().clickable { accentOpen = true }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(
                        Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta))
                    )
                )
                Text(
                    txt("Color personalizado", "Custom color"),
                    Modifier.weight(1f).padding(start = 14.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
                Icon(
                    Icons.Default.Edit,
                    txt("Elegir color", "Pick a color"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (accentOpen) {
                ColorPickerDialog(prefs.accent, { accentOpen = false }) { prefs.accent = it; accentOpen = false }
            }
            SwitchRow(
                txt("Rebote de aviso al desplazar", "Scroll hint bounce"),
                txt("Un pequeño desplazamiento al abrir las listas con más contenido.", "A small scroll when opening lists with more content."),
                prefs.hintScroll,
            ) { prefs.hintScroll = it }

            Section(txt("Juego por defecto", "Default game"))
            Text(txt("Escenario", "Scenery"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SceneKind.entries.forEach { kind ->
                    FilterChip(
                        selected = prefs.defaultScene == kind.index,
                        onClick = { prefs.defaultScene = kind.index },
                        label = { Text(sceneName(kind), maxLines = 1) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(txt("Dificultad", "Difficulty"), style = MaterialTheme.typography.labelLarge)
            SegmentedChoices(
                options = listOf(txt("Suave", "Gentle"), txt("Normal", "Normal"), txt("Intensa", "Intense")),
                selected = prefs.defaultDifficulty,
                onSelect = { prefs.defaultDifficulty = it },
                showCheck = false,
            )
            Spacer(Modifier.height(10.dp))
            Text(txt("Duración de la partida", "Match length"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DURATION_CHOICES.forEach { (secs, esLabel, enLabel) ->
                    FilterChip(
                        selected = prefs.defaultDurationSec == secs,
                        onClick = { prefs.defaultDurationSec = secs },
                        label = { Text(if (esNow) esLabel else enLabel, maxLines = 1) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(txt("Procesar canciones", "Process songs"), style = MaterialTheme.typography.labelLarge)
            val batchStore = RitmiaApp.store
            val pendingSongs = batchStore.visible().filter { !it.analyzed || !batchStore.pcmFile(it).exists() }
            Text(
                if (pendingSongs.isEmpty()) txt("Todas las canciones están procesadas.", "All songs are processed.")
                else txt("Quedan ${pendingSongs.size} por procesar.", "${pendingSongs.size} still to process."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { startBatch() },
                Modifier.fillMaxWidth().padding(top = 6.dp),
                enabled = pendingSongs.isNotEmpty() && !batchOpen,
            ) {
                Icon(Icons.Default.Replay, null, Modifier.padding(end = 8.dp))
                Text(txt("Procesar todas las pendientes", "Process all pending songs"))
            }
            Section(txt("Fondo de inicio", "Home background"))
            SegmentedChoices(
                options = listOf(txt("Retro fijo", "Fixed retro"), txt("Aleatorio", "Random"), txt("Elegido", "Chosen")),
                selected = prefs.homeBgMode,
                onSelect = { prefs.homeBgMode = it },
                showCheck = false,
            )
            if (prefs.homeBgMode == 2) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SceneKind.entries.forEach { kind ->
                        FilterChip(
                            selected = prefs.homeBgScene == kind.index,
                            onClick = { prefs.homeBgScene = kind.index },
                            label = { Text(sceneName(kind), maxLines = 1) },
                        )
                    }
                }
            }

            Section(txt("Ritmo y sensación", "Feel"))
            SwitchRow(
                txt("Modo zen (sin fallo)", "Zen mode (no fail)"),
                txt("Si está activo, fallar solo rompe la cadena. Si no, una barra de energía puede terminar la partida.", "When on, missing only breaks your streak. When off, an energy bar can end the run."),
                prefs.zenMode,
            ) { prefs.zenMode = it }
            SwitchRow(txt("Vibración al acertar y fallar", "Vibrate on hit and miss"), null, prefs.vibration) { prefs.vibration = it }
            SwitchRow(
                txt("Música en el menú", "Menu music"),
                txt("Si existe assets/menu.mp3 (o default_songs/menu.mp3) sonará en bucle en los menús y se pausará durante el juego.", "If assets/menu.mp3 (or default_songs/menu.mp3) exists it loops in the menus and pauses during gameplay."),
                prefs.menuMusic,
            ) { prefs.menuMusic = it }
            SwitchRow(txt("Anillos de anticipación", "Anticipation rings"), null, prefs.showRings) { prefs.showRings = it }
            SwitchRow(
                txt("Reducir efectos", "Reduce effects"),
                txt("Desactiva partículas y pulsos del fondo.", "Disables particles and background pulses."),
                prefs.reduceEffects,
            ) { prefs.reduceEffects = it }
            LabeledSlider(
                txt("Velocidad de llegada", "Approach speed"), prefs.gameSpeed, 0.7f..1.4f,
                "${(prefs.gameSpeed * 100).toInt()}%",
            ) { prefs.gameSpeed = it }
            LabeledSlider(
                txt("Calibración de latencia", "Latency calibration"), prefs.latencyMs.toFloat(), -200f..200f,
                "${prefs.latencyMs} ms",
            ) { prefs.latencyMs = it.roundToInt() }
            LabeledSlider(
                txt("Sensibilidad por defecto", "Default sensitivity"), prefs.sensitivity, 0.6f..1.6f,
                "${(prefs.sensitivity * 100).toInt()}%",
            ) { prefs.sensitivity = it }
            Text(
                txt("Repetir tutorial", "Replay tutorial"),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            OutlinedButton(onClick = onTutorial, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Replay, null, Modifier.padding(end = 8.dp))
                Text(txt("Ver el tutorial", "Watch the tutorial"))
            }

            Section(txt("Copia de seguridad", "Backup"))
            Text(
                txt(
                    "Un solo archivo .ritmia con ajustes, biblioteca, favoritos, marcas y canciones importadas. No va cifrado. Las canciones incluidas en la app no se copian porque ya van en el APK. Al importar se suma a lo que tengas.",
                    "A single .ritmia file with settings, library, favorites, best scores and imported songs. It is not encrypted. Songs bundled with the app are not copied because they ship inside the APK. Importing adds to what you have.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { exportBackup() }, Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Default.Download, null, Modifier.padding(end = 8.dp))
                    Text(txt("Exportar", "Export"), maxLines = 1)
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Default.Upload, null, Modifier.padding(end = 8.dp))
                    Text(txt("Importar", "Import"), maxLines = 1)
                }
            }

            Section(txt("Acerca de", "About"))
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AppLogo(56.dp)
                    AppTitle()
                    val version = remember(ctx) {
                        (runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "")
                            .removeSuffix("-debug")
                    }
                    Text(
                        txt("Versión", "Version") + " $version",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        txt(
                            "Privacidad: todo se procesa en el dispositivo. Sin red, sin cuentas, sin analítica ni telemetría.",
                            "Privacy: everything is processed on-device. No network, no accounts, no analytics or telemetry.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AttributionFooter()
                    TextButton(onClick = { licensesOpen = true }) {
                        Icon(Icons.Default.Info, null, Modifier.padding(end = 8.dp))
                        Text(txt("Licencias de terceros", "Third-party licenses"))
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(txt("Importar copia de seguridad", "Import backup")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(txt(
                        "Se sumará a tu biblioteca actual sin borrar lo que ya tienes. El archivo no va cifrado.",
                        "It will be added to your current library without deleting what you already have. The file is not encrypted.",
                    ))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(restoreSettings, { restoreSettings = it })
                        Text(
                            txt("Restaurar también los ajustes (pide reiniciar)", "Also restore settings (restart required)"),
                            Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val u = uri
                    pendingImport = null
                    doImport(u, restoreSettings)
                    restoreSettings = false
                }) { Text(txt("Importar", "Import")) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(txt("Cancelar", "Cancel")) } },
        )
    }
    if (licensesOpen) {
        AlertDialog(
            onDismissRequest = { licensesOpen = false },
            title = { Text(txt("Licencias de terceros", "Third-party licenses")) },
            text = {
                Text(
                    txt(
                        "AndroidX, Jetpack Compose, Material 3 y Kotlin (Apache License 2.0).\n" +
                            "kotlinx.serialization y kotlinx.coroutines (Apache License 2.0).\n\n" +
                            "El código de audio reutilizado procede de las apps propias de DSK (Audia/Eliminai/Storia), también bajo Apache 2.0. Sin modelos de IA ni contenido de terceros: las escenas se dibujan por código.",
                        "AndroidX, Jetpack Compose, Material 3 and Kotlin (Apache License 2.0).\n" +
                            "kotlinx.serialization and kotlinx.coroutines (Apache License 2.0).\n\n" +
                            "Reused audio code comes from DSK's own apps (Audia/Eliminai/Storia), also under Apache 2.0. No AI models or third-party content: the scenes are drawn in code.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { licensesOpen = false }) { Text(txt("Cerrar", "Close")) } },
        )
    }
    if (batchOpen) {
        AlertDialog(
            onDismissRequest = { if (batchFinished) batchOpen = false },
            title = { Text(txt("Procesando canciones", "Processing songs")) },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (batchFinished) {
                        Text(
                            txt("Completado: todas las canciones están procesadas.", "Done: all songs are processed."),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            txt("Ahora: ", "Now: ") + batchCurrent,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            txt("$batchDone de $batchTotal canciones", "$batchDone of $batchTotal songs"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LinearProgressIndicator(
                            progress = { (batchDone + batchFrac) / batchTotal.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (batchQueue.isNotEmpty()) {
                            Text(
                                txt("Pendientes (${batchQueue.size}):", "Pending (${batchQueue.size}):"),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            batchQueue.take(6).forEach { name ->
                                Text(
                                    "• $name",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                            if (batchQueue.size > 6) {
                                Text(
                                    txt("…y ${batchQueue.size - 6} más", "…and ${batchQueue.size - 6} more"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (batchFinished) {
                    TextButton(onClick = { batchOpen = false }) { Text(txt("Cerrar", "Close")) }
                } else {
                    TextButton(onClick = {
                        batchJob?.cancel()
                        batchOpen = false
                    }) { Text(txt("Cancelar", "Cancel")) }
                }
            },
        )
    }
    if (working) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(txt("Copia de seguridad", "Backup")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(txt("Procesando…", "Working…"))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = { },
        )
    }
}

package com.dskmusic.ritmia.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.audio.MenuAudio
import com.dskmusic.ritmia.data.SongItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class SortKind { TITLE, ARTIST, DURATION, ADDED, BEST }

private val discColors = listOf(
    Color(0xFF35D6C5), Color(0xFF7C4DFF), Color(0xFFFF4081), Color(0xFFFFAB40), Color(0xFF00B0FF), Color(0xFF69F0AE),
)

/** Importa varias canciones seguidas; devuelve cuántas fallaron (para el aviso). Ya usado por el intent entrante. */
suspend fun importSongs(uris: List<Uri>, onStep: (done: Int, total: Int) -> Unit = { _, _ -> }): Int {
    val store = RitmiaApp.store
    var errors = 0
    uris.forEachIndexed { i, uri ->
        try {
            store.importUri(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            errors++
        }
        onStep(i + 1, uris.size)
    }
    return errors
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onOpenPrepare: (String) -> Unit,
    onQuickPlay: (PlayRequest) -> Unit,
    onPlayQueue: (List<String>, Boolean) -> Unit,
) {
    val store = RitmiaApp.store
    val prefs = RitmiaApp.prefs
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortKind.ADDED) }
    var sortOpen by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(0) } // 0 todas, 1 favoritas, 2 incluidas
    var folderFilter by remember { mutableStateOf<String?>(null) } // null = todas las carpetas
    var manageOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var deleteOne by remember { mutableStateOf<SongItem?>(null) }
    var deleteSelected by remember { mutableStateOf(false) }
    var unfavTarget by remember { mutableStateOf<SongItem?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importStep by remember { mutableStateOf("") }
    var importJob by remember { mutableStateOf<Job?>(null) }

    // Vista previa de 20 s con fundido de entrada/salida; un solo reproductor para toda la lista
    var previewId by remember { mutableStateOf<String?>(null) }
    var previewPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    val previewHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    fun stopPreview(restoreMenu: Boolean = true) {
        previewHandler.removeCallbacksAndMessages(null)
        previewPlayer?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        previewPlayer = null
        previewId = null
        // La música del menú vuelve con fundido (salvo cambio directo a otra previa)
        if (restoreMenu) MenuAudio.restore()
    }

    fun togglePreview(song: SongItem) {
        if (previewId == song.id) {
            stopPreview()
            return
        }
        stopPreview(restoreMenu = false)
        val file = store.audioFile(song)
        if (!file.exists()) return
        // La música del menú baja con fundido y se pausa mientras suena la previa
        MenuAudio.duck()
        val mp = android.media.MediaPlayer()
        previewPlayer = mp
        previewId = song.id
        mp.setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        mp.setOnPreparedListener {
            if (previewPlayer !== mp) {
                runCatching { mp.release() }
                return@setOnPreparedListener
            }
            mp.setVolume(0f, 0f)
            // La previa empieza por el 20 % de la canción, no por el principio
            val dur = mp.duration
            if (dur > 0) mp.seekTo((dur * 0.2f).toInt())
            mp.start()
            val started = System.currentTimeMillis()
            val tick = object : Runnable {
                override fun run() {
                    if (previewPlayer !== mp) return
                    val el = System.currentTimeMillis() - started
                    val vol = when {
                        el < 1000 -> el / 1000f
                        el > 18000 -> ((20000 - el) / 2000f).coerceIn(0f, 1f)
                        else -> 1f
                    }
                    runCatching { mp.setVolume(vol, vol) }
                    if (el < 20000) previewHandler.postDelayed(this, 150)
                }
            }
            previewHandler.post(tick)
            previewHandler.postDelayed({ if (previewPlayer === mp) stopPreview() }, 20000)
        }
        mp.setOnCompletionListener { if (previewPlayer === mp) stopPreview() }
        mp.setOnErrorListener { _, _, _ ->
            if (previewPlayer === mp) stopPreview()
            true
        }
        runCatching {
            mp.setDataSource(file.absolutePath)
            mp.prepareAsync()
        }.onFailure { stopPreview() }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    val esNow = isEs()
    fun launchImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importJob = scope.launch {
            importing = true
            try {
                val errors = importSongs(uris) { done, total ->
                    importStep = if (esNow) "Importando $done de $total…" else "Importing $done of $total…"
                }
                importing = false
                if (errors == 0) {
                    NoticeBus.show(
                        if (uris.size == 1) "Canción importada" else "${uris.size} canciones importadas",
                        if (uris.size == 1) "Song imported" else "${uris.size} songs imported",
                    )
                } else {
                    NoticeBus.show(
                        "Algunas canciones no se pudieron importar", "Some songs could not be imported",
                        ok = false, toast = true,
                    )
                }
            } catch (e: CancellationException) {
                importing = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        launchImport(uris)
    }

    val all = store.visible()
    val filtered = all.filter { s ->
        val q = query.trim()
        (q.isEmpty() || s.title.contains(q, ignoreCase = true) || s.artist.contains(q, ignoreCase = true)) &&
            when (filter) { 1 -> s.favorite; 2 -> s.source == "bundled"; else -> true } &&
            (folderFilter == null || s.folder == folderFilter)
    }.let { list ->
        when (sort) {
            SortKind.TITLE -> list.sortedBy { it.title.lowercase() }
            SortKind.ARTIST -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortKind.DURATION -> list.sortedByDescending { it.durationSec }
            SortKind.BEST -> list.sortedByDescending { s -> s.bests.values.maxOfOrNull { it.score } ?: 0 }
            SortKind.ADDED -> list.sortedByDescending { it.addedAt }
        }
    }
    val selectionMode = selected.isNotEmpty()
    val sortLabels = listOf(
        SortKind.ADDED to txt("Recientes", "Recent"),
        SortKind.TITLE to txt("Título", "Title"),
        SortKind.ARTIST to txt("Artista", "Artist"),
        SortKind.DURATION to txt("Duración", "Duration"),
        SortKind.BEST to txt("Mejor marca", "Best score"),
    )

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            TopBar(
                title = if (selectionMode) {
                    if (selected.size == 1) txt("1 seleccionada", "1 selected") else "${selected.size} " + txt("seleccionadas", "selected")
                } else txt("Mis canciones", "My songs"),
                onBack = { if (selectionMode) selected.clear() else onBack() },
            ) {
                if (selectionMode) {
                    IconButton(onClick = { moveOpen = true }) {
                        Icon(Icons.Default.Folder, txt("Mover a carpeta", "Move to folder"))
                    }
                    IconButton(onClick = { deleteSelected = true }) {
                        Icon(Icons.Default.Delete, txt("Borrar seleccionadas", "Delete selected"))
                    }
                } else {
                    Box {
                        IconButton(onClick = { sortOpen = true }) {
                            Icon(Icons.Default.Sort, txt("Ordenar", "Sort"))
                        }
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            sortLabels.forEach { (kind, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = { sort = kind; sortOpen = false },
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { picker.launch(arrayOf("audio/*")) },
                    ) { Icon(Icons.Default.Add, txt("Importar", "Import")) }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text(txt("Buscar por título o artista", "Search by title or artist")) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, txt("Limpiar", "Clear")) }
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(filter == 0, { filter = 0 }, label = { Text(txt("Todas", "All"), maxLines = 1) }, leadingIcon = { Icon(Icons.Default.List, null, Modifier.size(16.dp)) })
                        FilterChip(filter == 1, { filter = 1 }, label = { Text(txt("Favoritas", "Favorites"), maxLines = 1) }, leadingIcon = { Icon(Icons.Default.Favorite, null, Modifier.size(16.dp)) })
                        FilterChip(filter == 2, { filter = 2 }, label = { Text(txt("Incluidas", "Included"), maxLines = 1) }, leadingIcon = { Icon(Icons.Default.MusicNote, null, Modifier.size(16.dp)) })
                        store.folders.forEach { name ->
                            FilterChip(
                                selected = folderFilter == name,
                                onClick = { folderFilter = if (folderFilter == name) null else name },
                                label = { Text(name, maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) },
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { manageOpen = true },
                            label = { Text(txt("Carpetas", "Folders"), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                Column(Modifier.weight(1f)) {
                    EmptyState(
                        Icons.Default.LibraryMusic,
                        if (all.isEmpty()) txt("Aún no hay canciones", "No songs yet") else txt("Nada por aquí", "Nothing here"),
                        if (all.isEmpty()) txt("Importa tu primera canción y se convertirá en un nivel nuevo.", "Import your first song and it will become a brand-new level.")
                        else txt("Prueba con otra búsqueda o cambia el filtro.", "Try another search or change the filter."),
                    )
                    if (all.isEmpty()) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                                Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp))
                                Text(txt("Importar canción", "Import song"))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 150.dp),
                ) {
                    items(filtered, key = { it.id }) { song ->
                        val isSel = song.id in selected
                        val disc = discColors[(song.id.hashCode().mod(discColors.size))]
                        val best = song.bests.values.maxByOrNull { it.score }
                        // Artista solo si es real: nada si está en blanco, es el texto "desconocido" o un ID numérico
                        val artistShown = song.artist.takeIf {
                            it.isNotBlank() &&
                                it != txt("Artista desconocido", "Unknown artist") &&
                                !(!it.any { c -> c.isLetter() } && it.length >= 6)
                        }
                        // Carátula del ID3 si existe (reducida al importarla); si no, disco de color
                        val coverFile = store.coverFile(song)
                        val coverBmp = remember(coverFile?.absolutePath, coverFile?.lastModified()) {
                            coverFile?.let { f ->
                                runCatching {
                                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                                }.getOrNull()
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = androidx.compose.foundation.BorderStroke(
                                if (isSel) 2.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        if (isSel) selected.remove(song.id) else selected.add(song.id)
                                    } else onOpenPrepare(song.id)
                                },
                                onLongClick = { if (!isSel) selected.add(song.id) },
                            ),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(54.dp), contentAlignment = Alignment.TopStart) {
                                        if (coverBmp != null) {
                                            Image(
                                                coverBmp.asImageBitmap(), null,
                                                Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)),
                                                contentScale = ContentScale.Crop,
                                            )
                                        } else {
                                            Box(
                                                Modifier.size(54.dp).clip(CircleShape)
                                                    .background(Brush.linearGradient(listOf(disc, Color(0xFF160A33)))),
                                                contentAlignment = Alignment.Center,
                                            ) { Icon(Icons.Default.MusicNote, null, tint = Color.White) }
                                        }
                                        if (isSel) Icon(
                                            Icons.Default.CheckCircle, null, Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(
                                            song.title, style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                        val metaLine = listOfNotNull(
                                            artistShown,
                                            if (song.durationSec > 0f) fmtDuration(song.durationSec) else null,
                                            if (song.analyzed && song.bpm > 0) fmtBpm(song.bpm) + " BPM" else txt("Sin analizar", "Not analyzed"),
                                        ).joinToString(" · ")
                                        if (metaLine.isNotBlank()) {
                                            Text(
                                                metaLine,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (song.folder.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Default.Folder, null, Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    " " + song.folder,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    if (song.source == "bundled") {
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text(
                                                txt("Incluida", "Included"),
                                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    if (best != null && best.score > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Star, null, Modifier.size(13.dp), tint = Color(0xFFFFC857))
                                            Text(
                                                " ${best.score} · ${gradeDisplay(best.grade)}/10",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1, softWrap = false,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (!selectionMode) {
                                        IconButton(
                                            onClick = { togglePreview(song) },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            if (previewId == song.id) {
                                                Icon(
                                                    Icons.Default.Stop, txt("Detener vista previa", "Stop preview"),
                                                    Modifier.size(20.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.PlayArrow, txt("Vista previa", "Preview"),
                                                    Modifier.size(20.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                if (song.favorite) unfavTarget = song
                                                else store.replace(song.copy(favorite = true))
                                            },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                if (song.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                txt("Favorita", "Favorite"),
                                                Modifier.size(20.dp),
                                                tint = if (song.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(
                                            onClick = { deleteOne = song },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Delete, txt("Borrar", "Delete"),
                                                Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!selectionMode) {
            ExtendedFloatingActionButton(
                onClick = { picker.launch(arrayOf("audio/*")) },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(txt("Importar", "Import")) },
            )
        }
    }

    deleteOne?.let { song ->
        ConfirmDialog(
            title = txt("Borrar canción", "Delete song"),
            body = if (song.source == "bundled")
                txt("«${song.title}» se ocultará de tu biblioteca. El archivo seguirá en la app porque viene incluida.", "“${song.title}” will be hidden from your library. The file stays in the app because it is included.")
            else txt("«${song.title}» y su análisis se borrarán del móvil.", "“${song.title}” and its analysis will be deleted from the phone."),
            confirmText = txt("Borrar", "Delete"),
            onConfirm = {
                if (previewId == song.id) stopPreview()
                store.delete(listOf(song.id))
                deleteOne = null
            },
            onDismiss = { deleteOne = null },
        )
    }
    if (deleteSelected) {
        ConfirmDialog(
            title = txt("Borrar canciones", "Delete songs"),
            body = txt("Se borrarán ${selected.size} canciones y sus análisis.", "${selected.size} songs and their analyses will be deleted."),
            confirmText = txt("Borrar", "Delete"),
            onConfirm = {
                store.delete(selected.toList())
                selected.clear()
                deleteSelected = false
            },
            onDismiss = { deleteSelected = false },
        )
    }
    unfavTarget?.let { song ->
        ConfirmDialog(
            title = txt("Quitar de favoritos", "Remove from favorites"),
            body = txt("«${song.title}» dejará de ser favorita. Su fecha no cambiará.", "“${song.title}” will no longer be a favorite. Its date will not change."),
            confirmText = txt("Quitar", "Remove"),
            onConfirm = { store.replace(song.copy(favorite = false)); unfavTarget = null },
            onDismiss = { unfavTarget = null },
        )
    }
    if (manageOpen) {
        var newName by remember { mutableStateOf("") }
        var renameTarget by remember { mutableStateOf<String?>(null) }
        var renameName by remember { mutableStateOf("") }
        var folderToDelete by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { manageOpen = false },
            title = { Text(txt("Carpetas", "Folders")) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    if (store.folders.isEmpty()) {
                        Text(
                            txt("Todavía no hay carpetas. Crea la primera abajo.", "No folders yet. Create your first one below."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    store.folders.forEach { name ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            if (renameTarget == name) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = renameName, onValueChange = { renameName = it },
                                    Modifier.weight(1f).padding(horizontal = 8.dp),
                                    singleLine = true, label = { Text(txt("Nombre", "Name")) },
                                )
                                TextButton(onClick = {
                                    if (store.renameFolder(name, renameName)) {
                                        if (folderFilter == name) folderFilter = renameName.trim()
                                        renameTarget = null
                                    }
                                }) { Text(txt("Guardar", "Save")) }
                                TextButton(onClick = { renameTarget = null }) { Text(txt("Cancelar", "Cancel")) }
                            } else {
                                Text(
                                    name,
                                    Modifier.weight(1f).padding(horizontal = 8.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { renameTarget = name; renameName = name },
                                    modifier = Modifier.size(36.dp),
                                ) { Icon(Icons.Default.Edit, txt("Renombrar", "Rename"), Modifier.size(18.dp)) }
                                IconButton(
                                    onClick = { folderToDelete = name },
                                    modifier = Modifier.size(36.dp),
                                ) { Icon(Icons.Default.Delete, txt("Borrar carpeta", "Delete folder"), Modifier.size(18.dp)) }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = newName, onValueChange = { newName = it },
                            Modifier.weight(1f), singleLine = true,
                            label = { Text(txt("Nueva carpeta", "New folder")) },
                        )
                        Button(onClick = { store.createFolder(newName); newName = "" }) {
                            Text(txt("Crear", "Create"))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manageOpen = false }) { Text(txt("Cerrar", "Close")) } },
        )
        folderToDelete?.let { name ->
            ConfirmDialog(
                title = txt("Borrar carpeta", "Delete folder"),
                body = txt("«$name» se borrará. Sus canciones no se borran: quedarán sin carpeta.", "“$name” will be deleted. Its songs are not deleted: they will have no folder."),
                confirmText = txt("Borrar", "Delete"),
                onConfirm = {
                    store.deleteFolder(name)
                    if (folderFilter == name) folderFilter = null
                    folderToDelete = null
                },
                onDismiss = { folderToDelete = null },
            )
        }
    }
    if (moveOpen) {
        var creating by remember { mutableStateOf(false) }
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { moveOpen = false },
            title = { Text(txt("Mover a carpeta", "Move to folder")) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    if (creating) {
                        androidx.compose.material3.OutlinedTextField(
                            value = newName, onValueChange = { newName = it },
                            Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(txt("Nombre de la carpeta", "Folder name")) },
                        )
                    } else {
                        MoveRow(txt("Sin carpeta", "No folder")) {
                            store.moveSongs(selected.toList(), "")
                            selected.clear()
                            moveOpen = false
                        }
                        store.folders.forEach { name ->
                            MoveRow(name) {
                                store.moveSongs(selected.toList(), name)
                                selected.clear()
                                moveOpen = false
                            }
                        }
                        TextButton(onClick = { creating = true }) { Text(txt("Nueva carpeta…", "New folder…")) }
                    }
                }
            },
            confirmButton = {
                if (creating) {
                    TextButton(onClick = {
                        val created = store.createFolder(newName)
                        if (created != null) {
                            store.moveSongs(selected.toList(), created)
                            selected.clear()
                            moveOpen = false
                        }
                    }) { Text(txt("Crear y mover", "Create and move")) }
                } else {
                    TextButton(onClick = { moveOpen = false }) { Text(txt("Cancelar", "Cancel")) }
                }
            },
        )
    }
    if (importing) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(txt("Importando canciones", "Importing songs")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(importStep.ifBlank { txt("Copiando…", "Copying…") })
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { importJob?.cancel() }) { Text(txt("Cancelar", "Cancel")) }
            },
        )
    }
}

@Composable
private fun MoveRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Folder, null, Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

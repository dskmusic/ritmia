package com.dskmusic.ritmia

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dskmusic.ritmia.audio.AudioDecoder
import com.dskmusic.ritmia.audio.LoopTrackPlayer
import com.dskmusic.ritmia.audio.MatchAudio
import com.dskmusic.ritmia.audio.MenuAudio
import com.dskmusic.ritmia.audio.MenuPlayer
import com.dskmusic.ritmia.audio.Pcm
import com.dskmusic.ritmia.data.SongItem
import com.dskmusic.ritmia.game.Difficulty
import com.dskmusic.ritmia.game.GameMode
import com.dskmusic.ritmia.game.GameResult
import com.dskmusic.ritmia.ui.AchievementsScreen
import com.dskmusic.ritmia.ui.EmptyState
import com.dskmusic.ritmia.ui.GameScreen
import com.dskmusic.ritmia.ui.HelpScreen
import com.dskmusic.ritmia.ui.HomeScreen
import com.dskmusic.ritmia.ui.LibraryScreen
import com.dskmusic.ritmia.ui.NoticeBus
import com.dskmusic.ritmia.ui.NoticeHost
import com.dskmusic.ritmia.ui.PlayRequest
import com.dskmusic.ritmia.ui.PrepareScreen
import com.dskmusic.ritmia.ui.ResultsScreen
import com.dskmusic.ritmia.ui.RitmiaTheme
import com.dskmusic.ritmia.ui.SettingsScreen
import com.dskmusic.ritmia.ui.CustomizeScreen
import com.dskmusic.ritmia.ui.InteractiveTutorial
import com.dskmusic.ritmia.ui.TutorialScreen
import com.dskmusic.ritmia.ui.defaultRequest
import com.dskmusic.ritmia.ui.txt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data object Library : Screen
    data object Prepare : Screen
    data object Game : Screen
    data object Results : Screen
    data object Settings : Screen
    data object Help : Screen
    data object Tutorial : Screen
    data object PlayTutorial : Screen
    data object Customize : Screen
    data object Achievements : Screen
}

class MainActivity : ComponentActivity() {
    private val incomingAudio = mutableStateOf<List<Uri>>(emptyList())
    private val incomingBackup = mutableStateOf<Uri?>(null)

    /** Aplica el idioma elegido en Ajustes (automático = el del sistema). */
    override fun attachBaseContext(base: android.content.Context) {
        val lang = base.getSharedPreferences("ritmia", MODE_PRIVATE).getInt("lang", 0)
        if (lang == 0) {
            java.util.Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
            super.attachBaseContext(base)
            return
        }
        val loc = java.util.Locale(if (lang == 1) "es" else "en")
        java.util.Locale.setDefault(loc)
        val cfg = android.content.res.Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            incomingAudio.value = audioFrom(intent)
            incomingBackup.value = backupFrom(intent)
        }
        setContent {
            RitmiaTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Root(incomingAudio, incomingBackup)
                }
            }
        }
    }

    override fun onStart() { super.onStart(); RitmiaApp.visible = true }
    override fun onStop() { super.onStop(); RitmiaApp.visible = false }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        audioFrom(intent).takeIf { it.isNotEmpty() }?.let { incomingAudio.value = it }
        backupFrom(intent)?.let { incomingBackup.value = it }
    }

    /** Canciones recibidas por "Compartir → Ritmia" (SEND o SEND_MULTIPLE) o "Abrir con" (VIEW). */
    @Suppress("DEPRECATION")
    private fun audioFrom(intent: Intent?): List<Uri> {
        val i = intent ?: return emptyList()
        val uris: List<Uri?> = when (i.action) {
            Intent.ACTION_SEND ->
                listOf(
                    if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    else i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM),
                )
            Intent.ACTION_SEND_MULTIPLE ->
                if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> listOf(i.data)
            else -> null
        } ?: return emptyList()
        return uris.filterNotNull().filter { it.path?.endsWith(".ritmia", ignoreCase = true) != true }
    }

    private fun backupFrom(intent: Intent?): Uri? {
        val i = intent ?: return null
        if (i.action != Intent.ACTION_VIEW) return null
        val uri = i.data ?: return null
        return if (uri.path?.endsWith(".ritmia", ignoreCase = true) == true) uri else null
    }
}

@Composable
private fun Root(
    incomingAudio: androidx.compose.runtime.MutableState<List<Uri>>,
    incomingBackup: androidx.compose.runtime.MutableState<Uri?>,
) {
    val prefs = RitmiaApp.prefs
    val store = RitmiaApp.store
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? android.app.Activity
    val appCtx = LocalContext.current.applicationContext
    // Primera entrada: tutorial interactivo directo (con botón de saltar dentro).
    var screen by remember { mutableStateOf<Screen>(if (prefs.tutorialDone) Screen.Home else Screen.PlayTutorial) }
    var tutorialReturn by remember { mutableStateOf<Screen>(Screen.Home) }
    var selectedSongId by remember { mutableStateOf<String?>(null) }
    var pendingPlay by remember { mutableStateOf<PlayRequest?>(null) }
    var currentPlay by remember { mutableStateOf<PlayRequest?>(null) }
    var lastResult by remember { mutableStateOf<GameResult?>(null) }
    var gameNonce by remember { mutableIntStateOf(0) }
    var backupUri by remember { mutableStateOf<Uri?>(null) }
    var exitDlg by remember { mutableStateOf(false) }

    fun startGame(req: PlayRequest) {
        currentPlay = req
        selectedSongId = req.songId
        pendingPlay = null
        gameNonce++
        screen = Screen.Game
    }

    fun playOrPrepare(req: PlayRequest) {
        val song: SongItem? = store.get(req.songId)
        if (song != null && song.analyzed && song.pcmRate > 0 && store.pcmFile(song).exists()) {
            startGame(req)
        } else {
            selectedSongId = req.songId
            pendingPlay = req
            screen = Screen.Prepare
        }
    }

    fun playQueue(ids: List<String>, shuffle: Boolean) {
        if (ids.isEmpty()) {
            NoticeBus.show(
                "Importa una canción primero", "Import a song first", ok = false, toast = true,
            )
            return
        }
        val order = if (shuffle) ids.shuffled() else ids
        val first = store.get(order.first()) ?: return
        val req = defaultRequest(first, prefs).copy(
            playlistIds = order, playlistIndex = 0, shuffle = shuffle, autoplay = true,
        )
        playOrPrepare(req)
    }

    fun surprise() {
        val vis = store.visible()
        if (vis.isEmpty()) {
            NoticeBus.show(
                "Importa una canción primero", "Import a song first", ok = false, toast = true,
            )
            return
        }
        val song = vis.random()
        val req = PlayRequest(
            songId = song.id,
            mode = GameMode.TRAVEL,
            difficulty = Difficulty.entries.getOrElse(prefs.defaultDifficulty) { Difficulty.NORMAL },
            sceneChoice = -1,
            maxDurationSec = prefs.defaultDurationSec,
        )
        playOrPrepare(req)
    }

    // Canciones entrantes (compartir/abrir con): se importan y se abre la preparación de la última.
    LaunchedEffect(incomingAudio.value) {
        val uris = incomingAudio.value
        if (uris.isEmpty()) return@LaunchedEffect
        incomingAudio.value = emptyList()
        scope.launch {
            var imported: SongItem? = null
            var okCount = 0
            var failMsg: String? = null
            for (uri in uris) {
                try {
                    imported = store.importUri(uri)
                    okCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failMsg = if (e.message == "toolong")
                        if (prefs.lang == 2) "The song is longer than 10 minutes" else "La canción supera los 10 minutos"
                    else if (prefs.lang == 2) "The song could not be imported" else "No se pudo importar la canción"
                }
            }
            if (imported != null) {
                if (okCount > 1) {
                    NoticeBus.show("$okCount canciones importadas", "$okCount songs imported")
                } else {
                    NoticeBus.show("Canción importada", "Song imported")
                }
                selectedSongId = imported.id
                pendingPlay = null
                screen = Screen.Prepare
            }
            failMsg?.let { NoticeBus.show(it, it, ok = false, toast = true) }
        }
    }
    // Copia entrante: se abre Ajustes, que muestra su diálogo de importación.
    LaunchedEffect(incomingBackup.value) {
        val uri = incomingBackup.value ?: return@LaunchedEffect
        incomingBackup.value = null
        backupUri = uri
        screen = Screen.Settings
    }

    // Música de menú: assets/menu.mp3 suena en bucle en Inicio y demás pantallas
    // (no en el juego). Se busca primero en la raíz de assets y luego en
    // default_songs/. Si el archivo no está, silencio sin más.
    var menuPlayer by remember { mutableStateOf<MenuPlayer?>(null) }
    // Foco de audio de la música del menú: si otra app lo pide, se pausa; al recuperarlo, sigue.
    val audioManager = remember { appCtx.getSystemService(AudioManager::class.java) }
    val menuFocusListener = remember {
        AudioManager.OnAudioFocusChangeListener { change ->
            val p = menuPlayer
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> runCatching { p?.pause() }
                AudioManager.AUDIOFOCUS_GAIN ->
                    if (screen != Screen.Game && prefs.menuMusic) runCatching { p?.start() }
            }
        }
    }
    val menuFocusRequest = remember(menuFocusListener) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setOnAudioFocusChangeListener(menuFocusListener)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(true)
            .build()
    }
    LaunchedEffect(Unit) {
        // Copia el archivo de assets a caché y lo prepara en segundo plano.
        val created = withContext(Dispatchers.IO) {
            val f = File(appCtx.cacheDir, "menu.mp3")
            var ok = false
            for (path in listOf("menu.mp3", "default_songs/menu.mp3")) {
                val copied = runCatching {
                    appCtx.assets.open(path).use { input ->
                        f.outputStream().use { input.copyTo(it) }
                    }
                    f.length() > 8192L
                }.getOrDefault(false)
                if (copied) { ok = true; break }
            }
            if (!ok) {
                runCatching { f.delete() }
                null
            } else {
                // Bucle sin cortes: PCM continuo con fundido circular en la costura
                // (MediaPlayer al repetir el mp3 metía un pequeño hueco/chasquido).
                // El PCM se guarda en caché: decodificar el mp3 entero en cada arranque
                // dejaba varios segundos de silencio; ahora solo se decodifica la primera vez.
                runCatching {
                    val srcSize = f.length()
                    val pcmCache = File(appCtx.cacheDir, "menu_loop_$srcSize.pcm")
                    val metaCache = File(appCtx.cacheDir, "menu_loop_$srcSize.meta")
                    val cached = runCatching {
                        if (pcmCache.exists() && metaCache.exists()) {
                            val parts = metaCache.readText().trim().split(",").map { it.toInt() }
                            val rate = parts[0]
                            val ch = parts[1]
                            val frames = parts[2]
                            val bytes = pcmCache.readBytes()
                            val shorts = ShortArray(bytes.size / 2)
                            java.nio.ByteBuffer.wrap(bytes)
                                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer().get(shorts)
                            if (frames > 0 && rate in 8000..192000 && ch in 1..2 && shorts.size == frames * ch) {
                                Pcm(rate, ch, shorts)
                            } else {
                                null
                            }
                        } else {
                            null
                        }
                    }.getOrNull()
                    val pcm = cached ?: run {
                        val decoded = AudioDecoder.decode(appCtx, Uri.fromFile(f))
                        runCatching {
                            metaCache.writeText("${decoded.rate},${decoded.channels},${decoded.frames}")
                            val bb = java.nio.ByteBuffer.allocate(decoded.data.size * 2)
                                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            bb.asShortBuffer().put(decoded.data)
                            pcmCache.writeBytes(bb.array())
                            // Borra cachés de un menú anterior (otro tamaño de archivo)
                            appCtx.cacheDir.listFiles()?.forEach { old ->
                                if (old.name.startsWith("menu_loop_") && old.name != pcmCache.name && old.name != metaCache.name) {
                                    runCatching { old.delete() }
                                }
                            }
                        }
                        decoded
                    }
                    LoopTrackPlayer.create(pcm)
                }.getOrNull()
            }
        }
        if (created != null) {
            menuPlayer = created
            MenuAudio.attach(created)
            if (screen != Screen.Game && screen != Screen.Results && prefs.menuMusic) {
                runCatching { audioManager?.requestAudioFocus(menuFocusRequest) }
                runCatching { created.start() }
            }
        }
    }
    LaunchedEffect(screen, prefs.menuMusic, menuPlayer) {
        // En Resultados sigue la música de la partida (bucle); al salir de ahí, pararla y vuelve el menú.
        if (screen != Screen.Results) MatchAudio.stop()
        val p = menuPlayer ?: return@LaunchedEffect
        if (screen == Screen.Game || screen == Screen.Results || !prefs.menuMusic) {
            runCatching { if (p.isPlaying) p.pause() }
        } else {
            runCatching { audioManager?.requestAudioFocus(menuFocusRequest) }
            runCatching { p.start() }
        }
    }
    // Foto fija del reproductor: sin esto, al pasar de null a creado, la limpieza
    // leía el valor nuevo y liberaba el reproductor recién creado (por eso no sonaba).
    val menuPlayerSnapshot = menuPlayer
    androidx.compose.runtime.DisposableEffect(menuPlayerSnapshot) {
        onDispose {
            MenuAudio.detach(menuPlayerSnapshot)
            runCatching { menuPlayerSnapshot?.release() }
        }
    }
    // Al minimizar la app o bloquear la pantalla se pausa la música del menú
    // y el bucle de la partida en Resultados; al volver, sigue lo que tocaba.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            val p = menuPlayer
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    runCatching { p?.pause() }
                    MatchAudio.pauseForBackground()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (screen == Screen.Results) {
                        MatchAudio.resumeFromBackground()
                    } else if (screen != Screen.Game && prefs.menuMusic) {
                        runCatching { audioManager?.requestAudioFocus(menuFocusRequest) }
                        runCatching { p?.start() }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    if (exitDlg) {
        AlertDialog(
            onDismissRequest = { exitDlg = false },
            title = { Text(txt("Salir de Ritmia", "Exit Ritmia")) },
            text = { Text(txt("¿Seguro que quieres salir?", "Are you sure you want to exit?")) },
            confirmButton = { Button({ exitDlg = false; activity?.finish() }) { Text(txt("Salir", "Exit")) } },
            dismissButton = { TextButton({ exitDlg = false }) { Text(txt("Cancelar", "Cancel")) } },
        )
    }
    // Atrás deshace la navegación paso a paso; en el inicio pide confirmación antes de salir.
    // En el juego manda el BackHandler de GameScreen (registrado después).
    BackHandler(true) {
        when (screen) {
            Screen.Home -> exitDlg = true
            Screen.Tutorial, Screen.PlayTutorial -> { prefs.tutorialDone = true; screen = tutorialReturn }
            Screen.Library, Screen.Settings, Screen.Help, Screen.Customize, Screen.Achievements -> screen = Screen.Home
            Screen.Prepare -> { pendingPlay = null; screen = Screen.Library }
            Screen.Results -> screen = Screen.Library
            Screen.Game -> { selectedSongId = currentPlay?.songId; pendingPlay = null; screen = Screen.Prepare }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (screen) {
            Screen.Home -> HomeScreen(
                onLibrary = { screen = Screen.Library },
                onSurprise = { surprise() },
                onPlaylist = { playQueue(store.visible().map { it.id }, false) },
                onSettings = { screen = Screen.Settings },
                onHelp = { screen = Screen.Help },
                onTutorial = { tutorialReturn = Screen.Home; screen = Screen.PlayTutorial },
                onCustomize = { screen = Screen.Customize },
                onAchievements = { screen = Screen.Achievements },
            )
            Screen.Library -> LibraryScreen(
                onBack = { screen = Screen.Home },
                onOpenPrepare = { id -> selectedSongId = id; pendingPlay = null; screen = Screen.Prepare },
                onQuickPlay = { req -> playOrPrepare(req) },
                onPlayQueue = { ids, shuffle -> playQueue(ids, shuffle) },
            )
            Screen.Prepare -> {
                val id = selectedSongId
                if (id != null) {
                    PrepareScreen(
                        songId = id,
                        pending = pendingPlay,
                        onBack = { pendingPlay = null; screen = Screen.Library },
                        onPlay = { req -> playOrPrepare(req) },
                    )
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) { com.dskmusic.ritmia.ui.BackButton { screen = Screen.Library } }
                        EmptyState(
                            Icons.Default.PlayArrow,
                            txt("Canción no encontrada", "Song not found"),
                            txt("Vuelve a la biblioteca.", "Go back to your library."),
                        )
                    }
                }
            }
            Screen.Game -> {
                val req = currentPlay
                if (req != null) {
                    GameScreen(
                        request = req,
                        nonce = gameNonce,
                        onFinish = { result -> lastResult = result; screen = Screen.Results },
                        onExitPrepare = { selectedSongId = req.songId; pendingPlay = null; screen = Screen.Prepare },
                        onExitLibrary = { screen = Screen.Library },
                        onSkipTo = { next -> playOrPrepare(next) },
                    )
                } else {
                    LaunchedEffect(Unit) { screen = Screen.Home }
                }
            }
            Screen.Results -> {
                val res = lastResult
                val req = currentPlay
                if (res != null && req != null) {
                    ResultsScreen(
                        result = res,
                        currentRequest = req,
                        onRepeat = { r -> startGame(r.copy(autoplay = true)) },
                        onNext = { r -> playOrPrepare(r) },
                        onPrepare = { selectedSongId = res.songId; pendingPlay = null; screen = Screen.Prepare },
                        onLibrary = { screen = Screen.Library },
                    )
                } else {
                    LaunchedEffect(Unit) { screen = Screen.Home }
                }
            }
            Screen.Settings -> SettingsScreen(
                onBack = { screen = Screen.Home },
                onTutorial = { tutorialReturn = Screen.Settings; screen = Screen.PlayTutorial },
                incomingBackupUri = backupUri,
                onConsumedBackup = { backupUri = null },
            )
            Screen.Help -> HelpScreen(
                onBack = { screen = Screen.Home },
                onTutorial = { tutorialReturn = Screen.Help; screen = Screen.PlayTutorial },
            )
            Screen.Tutorial -> TutorialScreen(
                onDone = {
                    prefs.tutorialDone = true
                    screen = tutorialReturn
                },
                onPractice = { screen = Screen.PlayTutorial },
            )
            Screen.PlayTutorial -> InteractiveTutorial(onExit = {
                prefs.tutorialDone = true
                screen = tutorialReturn
            })
            Screen.Customize -> CustomizeScreen(onBack = { screen = Screen.Home })
            Screen.Achievements -> AchievementsScreen(onBack = { screen = Screen.Home })
        }
        NoticeHost()
    }
}

package com.dskmusic.ritmia.settings

import android.content.Context
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/** Valor centinela: la nave sigue la paleta del escenario en vez de un color fijo. */
const val SHIP_COLOR_AUTO = Int.MIN_VALUE

/** Ajustes de la app (SharedPreferences) con estado de Compose, como en Eliminai. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ritmia", Context.MODE_PRIVATE)

    private val _lang = mutableIntStateOf(sp.getInt("lang", 0))             // 0 automático, 1 español, 2 inglés
    private val _theme = mutableIntStateOf(sp.getInt("theme", 0))           // 0 auto, 1 claro, 2 oscuro, 3 OLED
    private val _accent = mutableIntStateOf(sp.getInt("accent", 0xFF35D6C5.toInt()))
    private val _tutorial = mutableStateOf(sp.getBoolean("tutorialDone", false))
    private val _hintScroll = mutableStateOf(sp.getBoolean("hintScroll", true))
    // Juego (Ritmia)
    private val _zenMode = mutableStateOf(sp.getBoolean("zenMode", true))   // sin expulsión por fallos
    private val _vibration = mutableStateOf(sp.getBoolean("vibration", false))
    private val _sfxKit = mutableIntStateOf(sp.getInt("sfxKit2", 0)) // kit: 0 clásico, 1 neón, 2 cristal, 3 profundo, 4 pluck, 5 calma, 6 impacto, 7 silencio, 8 mp3
    private val _menuMusic = mutableStateOf(sp.getBoolean("menuMusic", true)) // assets/menu.mp3 en los menús
    private val _showRings = mutableStateOf(sp.getBoolean("showRings", true))
    private val _reduceEffects = mutableStateOf(sp.getBoolean("reduceEffects", false))
    private val _latencyMs = mutableIntStateOf(sp.getInt("latencyMs", 0))
    private val _gameSpeed = mutableFloatStateOf(sp.getFloat("gameSpeed", 1f))
    private val _sensitivity = mutableFloatStateOf(sp.getFloat("sensitivity", 1f))
    private val _defScene = mutableIntStateOf(sp.getInt("defScene", 0))        // 0 retro, 3 espacio, 6 neón
    private val _defDifficulty = mutableIntStateOf(sp.getInt("defDifficulty", 1)) // 0 suave, 1 normal, 2 intensa
    private val _defMode = mutableIntStateOf(sp.getInt("defMode", 0))           // 0 viaje, 1 corte
    private val _defDurationSec = mutableFloatStateOf(sp.getFloat("defDurationSec", 0f)) // 0 completa, 30, 60, 90
    // Nave personalizada (Personalizar en Inicio)
    private val _shipModel = mutableIntStateOf(sp.getInt("shipModel", 0))       // 0 Tron, 1 Dardo, 2 Disco
    private val _shipWings = mutableIntStateOf(sp.getInt("shipWings", 1))       // 0 ninguna, 1 cortas, 2 largas
    private val _shipTrail = mutableIntStateOf(sp.getInt("shipTrail", 0))       // 0 llama, 1 haz, 2 doble chorro
    private val _shipCanopy = mutableStateOf(sp.getBoolean("shipCanopy", true))
    private val _shipColor = mutableIntStateOf(
        sp.getInt("shipColor", SHIP_COLOR_AUTO).let { if (it == -1) SHIP_COLOR_AUTO else it },
    ) // SHIP_COLOR_AUTO = sigue la paleta de la escena; si no, ARGB elegido (ojo: los ARGB son negativos)

    var lang: Int get() = _lang.intValue; set(v) { _lang.intValue = v; sp.edit().putInt("lang", v).apply() }
    var theme: Int get() = _theme.intValue; set(v) { _theme.intValue = v; sp.edit().putInt("theme", v).apply() }
    var accent: Int get() = _accent.intValue; set(v) { _accent.intValue = v; sp.edit().putInt("accent", v).apply() }
    var tutorialDone: Boolean get() = _tutorial.value; set(v) { _tutorial.value = v; sp.edit().putBoolean("tutorialDone", v).apply() }
    /** Rebote de aviso al desplazar (un único interruptor para todos los scrolls). */
    var hintScroll: Boolean get() = _hintScroll.value; set(v) { _hintScroll.value = v; sp.edit().putBoolean("hintScroll", v).apply() }

    var zenMode: Boolean get() = _zenMode.value; set(v) { _zenMode.value = v; sp.edit().putBoolean("zenMode", v).apply() }
    var vibration: Boolean get() = _vibration.value; set(v) { _vibration.value = v; sp.edit().putBoolean("vibration", v).apply() }
    /** Kit de efectos elegido al preparar la partida (el último es silencio); se recuerda para la próxima vez. */
    var sfxKit: Int get() = _sfxKit.intValue; set(v) { _sfxKit.intValue = v; sp.edit().putInt("sfxKit2", v).apply() }
    var menuMusic: Boolean get() = _menuMusic.value; set(v) { _menuMusic.value = v; sp.edit().putBoolean("menuMusic", v).apply() }
    var showRings: Boolean get() = _showRings.value; set(v) { _showRings.value = v; sp.edit().putBoolean("showRings", v).apply() }
    var reduceEffects: Boolean get() = _reduceEffects.value; set(v) { _reduceEffects.value = v; sp.edit().putBoolean("reduceEffects", v).apply() }
    var latencyMs: Int get() = _latencyMs.intValue; set(v) { _latencyMs.intValue = v; sp.edit().putInt("latencyMs", v).apply() }
    /** Versión del detector de beats: si sube, las rejillas incluidas se reaplican una vez. */
    var gridVersion: Int
        get() = sp.getInt("gridVersion", 0)
        set(v) { sp.edit().putInt("gridVersion", v).apply() }
    var gameSpeed: Float get() = _gameSpeed.floatValue; set(v) { _gameSpeed.floatValue = v; sp.edit().putFloat("gameSpeed", v).apply() }
    var sensitivity: Float get() = _sensitivity.floatValue; set(v) { _sensitivity.floatValue = v; sp.edit().putFloat("sensitivity", v).apply() }
    var defaultScene: Int get() = _defScene.intValue; set(v) { _defScene.intValue = v; sp.edit().putInt("defScene", v).apply() }
    var defaultDifficulty: Int get() = _defDifficulty.intValue; set(v) { _defDifficulty.intValue = v; sp.edit().putInt("defDifficulty", v).apply() }
    var defaultMode: Int get() = _defMode.intValue; set(v) { _defMode.intValue = v; sp.edit().putInt("defMode", v).apply() }
    /** Duración por defecto de la partida (0 = canción completa); en Preparar se puede cambiar por partida. */
    var defaultDurationSec: Float get() = _defDurationSec.floatValue; set(v) { _defDurationSec.floatValue = v; sp.edit().putFloat("defDurationSec", v).apply() }

    // Opciones de partida persistentes (se eligen en Preparar; valen también al repetir).
    private val _startAtDrop = mutableStateOf(sp.getBoolean("startAtDrop", false))
    private val _ghostLane = mutableStateOf(sp.getBoolean("ghostLane", false))
    var startAtDrop: Boolean get() = _startAtDrop.value; set(v) { _startAtDrop.value = v; sp.edit().putBoolean("startAtDrop", v).apply() }
    var ghostLane: Boolean get() = _ghostLane.value; set(v) { _ghostLane.value = v; sp.edit().putBoolean("ghostLane", v).apply() }

    // Estadísticas acumuladas para los logros (se suman al terminar cada partida).
    private val _statGames = mutableIntStateOf(sp.getInt("statGames", 0))
    private val _statCompleted = mutableIntStateOf(sp.getInt("statCompleted", 0))
    private val _statPerfect = mutableIntStateOf(sp.getInt("statPerfect", 0))
    private val _statHits = mutableIntStateOf(sp.getInt("statHits", 0))       // perfectas + buenas
    private val _statScore = mutableIntStateOf(sp.getInt("statScore", 0))
    private val _statBestCombo = mutableIntStateOf(sp.getInt("statBestCombo", 0))
    private val _statNoMissRuns = mutableIntStateOf(sp.getInt("statNoMissRuns", 0))
    private val _statHardDone = mutableIntStateOf(sp.getInt("statHardDone", 0))
    private val _statShortDone = mutableIntStateOf(sp.getInt("statShortDone", 0))
    private val _statFullDone = mutableIntStateOf(sp.getInt("statFullDone", 0))
    private val _statScenesMask = mutableIntStateOf(sp.getInt("statScenesMask", 0))
    val statGames: Int get() = _statGames.intValue
    val statCompleted: Int get() = _statCompleted.intValue
    val statPerfect: Int get() = _statPerfect.intValue
    val statHits: Int get() = _statHits.intValue
    val statScore: Int get() = _statScore.intValue
    val statBestCombo: Int get() = _statBestCombo.intValue
    val statNoMissRuns: Int get() = _statNoMissRuns.intValue
    val statHardDone: Int get() = _statHardDone.intValue
    val statShortDone: Int get() = _statShortDone.intValue
    val statFullDone: Int get() = _statFullDone.intValue
    val statScenesMask: Int get() = _statScenesMask.intValue

    /** Suma una partida terminada a las estadísticas de los logros. */
    fun recordGame(completed: Boolean, perfect: Int, good: Int, miss: Int, score: Int, comboMax: Int, difficultyOrdinal: Int, sceneIndex: Int, maxDurationSec: Float) {
        _statGames.intValue += 1
        if (completed) {
            _statCompleted.intValue += 1
            if (miss == 0) _statNoMissRuns.intValue += 1
            if (difficultyOrdinal == 2) _statHardDone.intValue += 1
            if (maxDurationSec > 0f) _statShortDone.intValue += 1 else _statFullDone.intValue += 1
        }
        _statPerfect.intValue += perfect
        _statHits.intValue += perfect + good
        _statScore.intValue += score
        if (comboMax > _statBestCombo.intValue) _statBestCombo.intValue = comboMax
        if (sceneIndex in 0..30) _statScenesMask.intValue = _statScenesMask.intValue or (1 shl sceneIndex)
        sp.edit()
            .putInt("statGames", _statGames.intValue)
            .putInt("statCompleted", _statCompleted.intValue)
            .putInt("statPerfect", _statPerfect.intValue)
            .putInt("statHits", _statHits.intValue)
            .putInt("statScore", _statScore.intValue)
            .putInt("statBestCombo", _statBestCombo.intValue)
            .putInt("statNoMissRuns", _statNoMissRuns.intValue)
            .putInt("statHardDone", _statHardDone.intValue)
            .putInt("statShortDone", _statShortDone.intValue)
            .putInt("statFullDone", _statFullDone.intValue)
            .putInt("statScenesMask", _statScenesMask.intValue)
            .apply()
    }
    var shipModel: Int get() = _shipModel.intValue; set(v) { _shipModel.intValue = v; sp.edit().putInt("shipModel", v).apply() }
    var shipWings: Int get() = _shipWings.intValue; set(v) { _shipWings.intValue = v; sp.edit().putInt("shipWings", v).apply() }
    var shipTrail: Int get() = _shipTrail.intValue; set(v) { _shipTrail.intValue = v; sp.edit().putInt("shipTrail", v).apply() }
    var shipCanopy: Boolean get() = _shipCanopy.value; set(v) { _shipCanopy.value = v; sp.edit().putBoolean("shipCanopy", v).apply() }
    private val _homeBgMode = mutableIntStateOf(sp.getInt("homeBgMode", 0))      // 0 retro fijo, 1 aleatorio, 2 elegido
    private val _homeBgScene = mutableIntStateOf(sp.getInt("homeBgScene", 0))    // índice de SceneKind si es elegido
    /** Color de la nave: SHIP_COLOR_AUTO = automático (sigue la paleta); si no, ARGB fijo. */
    var shipColor: Int get() = _shipColor.intValue; set(v) { _shipColor.intValue = v; sp.edit().putInt("shipColor", v).apply() }
    val shipColorAuto: Boolean get() = _shipColor.intValue == SHIP_COLOR_AUTO
    /** Fondo de Inicio: 0 = retro fijo (por defecto), 1 = aleatorio, 2 = escenario elegido. */
    var homeBgMode: Int get() = _homeBgMode.intValue; set(v) { _homeBgMode.intValue = v; sp.edit().putInt("homeBgMode", v).apply() }
    var homeBgScene: Int get() = _homeBgScene.intValue; set(v) { _homeBgScene.intValue = v; sp.edit().putInt("homeBgScene", v).apply() }
}

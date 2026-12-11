package com.dskmusic.ritmia.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private data class HelpSection(
    val icon: ImageVector,
    val esTitle: String, val enTitle: String,
    val esBody: String, val enBody: String,
)

@Composable
fun HelpScreen(onBack: () -> Unit, onTutorial: () -> Unit = {}) {
    val es = isEs()
    val sections = remember {
        listOf(
            HelpSection(
                Icons.Default.PlayArrow,
                "Viaje zen: moverte sin parar", "Zen trip: keep moving",
                "Desliza a izquierda o derecha para cambiar de carril (hay tres), hacia arriba para saltar una barrera baja y hacia abajo para pasar bajo una alta. Recoge los orbes de tu carril y esquiva los muros en su beat. Esquivar justo a tiempo suma un bonus «por los pelos». Encontrarás escudos dorados que absorben un golpe si llevas la energía activada.",
                "Swipe left or right to change lane (there are three), up to jump a low barrier and down to duck under a high one. Collect the orbs in your lane and dodge walls on their beat. Dodging at the last moment earns a close-call bonus. Golden shields absorb one hit when energy mode is on.",
            ),
            HelpSection(
                Icons.Default.Star,
                "Puntos, precisión y tu nota", "Score, accuracy and your grade",
                "Todo se juzga al ritmo de la música. Si recoges un orbe, saltas, te agachas o esquivas justo en el golpe, cuenta como perfecto. Si vas un pelín antes o después, cuenta como bueno: también suma, pero tu precisión lo pesa un poco menos, y de esa mezcla sale tu nota final (de 0 a 10: 9 y 10 sobresaliente, 7 y 8 notable, 6 bien y 5 suficiente). Encadenar aciertos seguidos multiplica tus puntos, y la estrella los dobla. Fallar rompe tu cadena. El escudo te salva de un golpe, el fantasma te deja atravesar muros sin perder la cadena, y el imán, la estrella y la cámara lenta son ayudas temporales: arriba a la derecha ves cuáles llevas y cuánto les queda. Truco para curiosos: mantén pulsado el botón de pausa dos segundos durante una partida y verás la celebración de un récord en la pantalla de resultados, sin que se guarde nada.",
                "Everything is judged to the rhythm of the music. If you collect an orb, jump, duck or dodge exactly on the beat, it counts as perfect. A little early or late counts as good: it still scores, but your accuracy weighs it a bit less, and that mix decides your final grade (from 0 to 10: 9 and 10 outstanding, 7 and 8 good, 6 fair and 5 pass). Chaining hits in a row multiplies your points, and the star doubles them. Missing breaks your chain. The shield saves you from one hit, the ghost lets you pass through walls without breaking your chain, and the magnet, star and slow-mo are temporary helpers: top right you can see which ones you have and how much time is left. A tip for the curious: hold the pause button for two seconds during a run and you will see the record celebration on the results screen, without saving anything.",
            ),
            HelpSection(
                Icons.Default.Layers,
                "Escenarios", "Scenery",
                "Hay seis escenarios: Retro, Espacio, Neón, Hyper, Nebulosa y Skyline. Puedes fijar uno por canción en la pantalla de preparación o dejar uno por defecto en Ajustes.",
                "There are six scenes: Retro, Space, Neon, Hyper, Nebula and Skyline. You can pin one per song on the prepare screen or set a default one in Settings.",
            ),
            HelpSection(
                Icons.Default.MusicNote,
                "Tus canciones y sus títulos", "Your songs and their titles",
                "Importa canciones con el botón +. El título se lee de la etiqueta ID3 si la canción lo trae; si no, sale del nombre del archivo sin la extensión y sin caracteres raros (también quita el «01 -» inicial). Las canciones que vienen en la app viven en assets/default_songs: el README de esa carpeta explica cómo añadir las tuyas.",
                "Import songs with the + button. The title is read from the ID3 tag when present; otherwise it comes from the file name without the extension and odd characters (the leading “01 -” is removed too). Songs bundled with the app live in assets/default_songs: the README there explains how to add your own.",
            ),
            HelpSection(
                Icons.Default.Refresh,
                "Analizar y corregir los beats", "Analyze and fix the beats",
                "Al preparar una canción por primera vez se detectan tempo y beats (los primeros dos compases quedan libres de notas). Si el BPM sale a la mitad o al doble, usa ÷2 o ×2. El desplazamiento mueve toda la rejilla en milisegundos y la sensibilidad ajusta cuántos golpes generan elementos. Puedes reanalizar cuando quieras.",
                "The first time you prepare a song, tempo and beats are detected (the first two bars stay note-free). If the BPM comes out at half or double speed, use ÷2 or ×2. The shift moves the whole grid in milliseconds and sensitivity tunes how many hits spawn elements. You can re-analyze anytime.",
            ),
            HelpSection(
                Icons.Default.List,
                "Playlist: una canción tras otra", "Playlist: one song after another",
                "Reproduce toda la biblioteca, solo tus favoritas o una selección (pulsación larga). Al terminar una canción empieza la siguiente tras una transición breve; en Resultados verás la cuenta atrás y puedes cortarla. En pausa tienes siguiente y anterior. Cada canción guarda su marca por separado.",
                "Play the whole library, only your favorites or a selection (long press). When a song ends, the next one starts after a short transition; on the results screen you will see the countdown and can skip it. Pause offers next and previous. Each song keeps its own best score.",
            ),
            HelpSection(
                Icons.Default.Settings,
                "Ritmo, latencia y modo zen", "Feel, latency and zen mode",
                "El modo zen está activado por defecto: fallar solo rompe tu cadena y la música sigue. Si lo desactivas, una barra de energía puede terminar la partida. La calibración de latencia compensa el retraso entre pantalla y sonido de tu móvil; ajústala si notas los golpes tarde o pronto. La velocidad de llegada cambia cuánto antes aparecen los elementos.",
                "Zen mode is on by default: missing only breaks your streak while the music plays on. Turn it off and an energy bar can end the run. Latency calibration offsets the delay between your screen and sound; adjust it if hits feel late or early. Approach speed changes how soon elements appear.",
            ),
            HelpSection(
                Icons.Default.Lock,
                "Privacidad y copia de seguridad", "Privacy and backup",
                "Ritmia no usa red ni cuentas: todo ocurre en el dispositivo y las canciones no salen de él. La copia .ritmia reúne ajustes, biblioteca, favoritos, marcas y canciones importadas en un solo archivo, sin cifrar; guárdala en un sitio seguro. Las canciones incluidas no se copian porque ya van dentro de la app.",
                "Ritmia uses no network and no accounts: everything happens on-device and your songs never leave it. The .ritmia backup gathers settings, library, favorites, best scores and imported songs in one unencrypted file; keep it somewhere safe. Bundled songs are not copied because they already ship inside the app.",
            ),
        )
    }
    var open by remember { mutableStateOf(setOf(0)) }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopBar(txt("Ayuda", "Help"), onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(onClick = onTutorial, Modifier.fillMaxWidth()) {
                Text(txt("Practicar con el tutorial interactivo", "Practice with the interactive tutorial"))
            }
            sections.forEachIndexed { i, s ->
                val expanded = i in open
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable {
                        open = if (expanded) open - i else open + i
                    },
                ) {
                    Column(Modifier.animateContentSize().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(s.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 12.dp))
                            Text(
                                if (es) s.esTitle else s.enTitle,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Icon(
                                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (expanded) {
                            Text(
                                if (es) s.esBody else s.enBody,
                                Modifier.padding(top = 10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.dskmusic.ritmia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private data class TutPage(
    val icon: ImageVector,
    val esTitle: String, val enTitle: String,
    val esBody: String, val enBody: String,
)

@Composable
fun TutorialScreen(onDone: () -> Unit, onPractice: (() -> Unit)? = null) {
    val practice = onPractice ?: onDone
    val es = isEs()
    val pages = remember {
        listOf(
            TutPage(
                Icons.Default.MusicNote,
                "Tus canciones, tus niveles", "Your songs, your levels",
                "Importa cualquier canción y Ritmia generará su nivel solo desde los beats. Cada canción es un juego nuevo. El título sale de su etiqueta ID3 o de su nombre de archivo, limpio.",
                "Import any song and Ritmia will build its level from the beats alone. Every song is a new game. Titles come from the ID3 tag or the cleaned file name.",
            ),
            TutPage(
                Icons.Default.TouchApp,
                "Viaje zen: desliza y esquiva", "Zen trip: swipe and dodge",
                "Tres carriles. Desliza a los lados para moverte, arriba para saltar y abajo para agacharte. Recoge orbes y escudos dorados. Sin expulsión por fallos: solo se rompe tu cadena.",
                "Three lanes. Swipe sideways to move, up to jump and down to duck. Collect orbs and golden shields. No failing out: only your streak breaks.",
            ),
            TutPage(
                Icons.Default.Layers,
                "Corte: sigue la flecha", "Cut: follow the arrow",
                "En el modo Corte, cada bloque trae una dirección. Corta con un swipe en esa dirección justo cuando llegue a ti. Los bloques dorados de los tiempos fuertes valen más.",
                "In Cut mode, every block carries a direction. Swipe that way as it reaches you. Golden blocks on strong beats are worth more.",
            ),
            TutPage(
                Icons.Default.List,
                "Elige y encadena", "Choose and chain",
                "Para cada canción eliges escenario y dificultad. Con la playlist las canciones se suceden solas.",
                "For each song you pick scenery and difficulty. With a playlist, songs chain automatically.",
            ),
            TutPage(
                Icons.Default.Lock,
                "Todo en tu móvil", "Everything on your phone",
                "Sin red, sin cuentas y sin envíos: el análisis y el juego ocurren en el dispositivo. Si algo suena desplazado, ajusta la calibración de latencia en Ajustes.",
                "No network, no accounts, nothing uploaded: analysis and gameplay happen on-device. If anything feels off-beat, tune the latency calibration in Settings.",
            ),
        )
    }
    val state = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onDone) { Text(txt("Saltar", "Skip")) }
        }
        HorizontalPager(state, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(p.icon, null, Modifier.size(60.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    if (es) p.esTitle else p.enTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Light,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 28.dp),
                )
                Text(
                    if (es) p.esBody else p.enBody,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(
                    Modifier.padding(4.dp).size(if (i == state.currentPage) 12.dp else 8.dp).clip(CircleShape)
                        .background(if (i == state.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                )
            }
        }
        Button(
            onClick = {
                if (state.currentPage == pages.lastIndex) practice()
                else scope.launch { state.animateScrollToPage(state.currentPage + 1) }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Text(if (state.currentPage == pages.lastIndex) txt("Practicar ahora", "Practice now") else txt("Siguiente", "Next"))
        }
    }
}

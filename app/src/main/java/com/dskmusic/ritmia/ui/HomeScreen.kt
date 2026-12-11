package com.dskmusic.ritmia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.ritmia.RitmiaApp
import kotlin.random.Random

private var lastHomeScene = -1

@OptIn(ExperimentalComposeUiApi::class)
private fun blurModifier(): Modifier = Modifier.blur(16.dp)

/**
 * Inicio minimalista de juego: fondo a pantalla completa (escenario al azar en cada
 * visita, difuminado), nombre centrado arriba, menú de 3 puntos a la izquierda,
 * ayuda a la derecha y atribución abajo.
 */
@Composable
fun HomeScreen(
    onLibrary: () -> Unit,
    onSurprise: () -> Unit,
    onPlaylist: () -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
    onTutorial: () -> Unit,
    onCustomize: () -> Unit,
    onAchievements: () -> Unit,
) {
    val ctx = LocalContext.current
    val accent = Color(RitmiaApp.prefs.accent)
    // Fondo de Inicio según Ajustes: retro fijo (por defecto), aleatorio o elegido.
    val scene = remember {
        when (RitmiaApp.prefs.homeBgMode) {
            1 -> {
                val options = SceneKind.entries.filter { it.index != lastHomeScene }
                val picked = options[Random.nextInt(options.size)]
                lastHomeScene = picked.index
                picked
            }
            2 -> SceneKind.fromIndex(RitmiaApp.prefs.homeBgScene)
            else -> SceneKind.SUN
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        SceneCanvas(scene, sceneBaseColor(scene), Modifier.fillMaxSize().then(blurModifier()))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))
            )
        )
        Column(Modifier.fillMaxSize()) {
            // Barra superior transparente: menú · nombre centrado · ayuda
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, txt("Menú", "Menu"), tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(txt("Ajustes", "Settings")) },
                            onClick = { menuOpen = false; onSettings() },
                        )
                        DropdownMenuItem(
                            text = { Text(txt("Ayuda", "Help")) },
                            onClick = { menuOpen = false; onHelp() },
                        )
                        DropdownMenuItem(
                            text = { Text(txt("Tutorial", "Tutorial")) },
                            onClick = { menuOpen = false; onTutorial() },
                        )
                        DropdownMenuItem(
                            text = { Text(txt("Acerca de", "About")) },
                            onClick = { menuOpen = false; aboutOpen = true },
                        )
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AppTitle(26.sp)
                }
                IconButton(onClick = onHelp) {
                    Icon(Icons.Default.HelpOutline, txt("Ayuda", "Help"), tint = Color.White)
                }
            }
            Spacer(Modifier.weight(1f))
            // Acciones principales, adaptadas a vertical y a horizontal
            BoxWithConstraints(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                val landscape = maxWidth > maxHeight
                @Composable
                fun action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                    val cardMod = if (landscape) Modifier.width((maxWidth - 28.dp) / 3) else Modifier.widthIn(max = 430.dp).fillMaxWidth()
                    GlassCard(cardMod, onClick = onClick) {
                        Row(
                            Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(icon, null, tint = accent, modifier = Modifier.padding(end = 12.dp))
                            Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Light, letterSpacing = 1.sp)
                        }
                    }
                }
                if (landscape) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        action(Icons.Default.LibraryMusic, txt("Jugar", "Play"), onLibrary)
                        action(Icons.Default.EmojiEvents, txt("Logros", "Achievements"), onAchievements)
                        action(Icons.Default.Palette, txt("Personalizar", "Customize"), onCustomize)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        action(Icons.Default.LibraryMusic, txt("Jugar", "Play"), onLibrary)
                        action(Icons.Default.EmojiEvents, txt("Logros", "Achievements"), onAchievements)
                        action(Icons.Default.Palette, txt("Personalizar", "Customize"), onCustomize)
                    }
                }
            }
            Spacer(Modifier.height(44.dp))
            AttributionFooter(Modifier.navigationBarsPadding().padding(bottom = 8.dp), light = true)
        }
    }

    if (aboutOpen) {
        val version = remember(ctx) {
            (runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "")
                .removeSuffix("-debug")
        }
        AlertDialog(
            onDismissRequest = { aboutOpen = false },
            title = { AppTitle(24.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(txt("Versión", "Version") + " $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(txt("Cada canción que importas se convierte en un nivel generado solo con sus beats. Todo se procesa en tu móvil: sin red, sin cuentas y sin analítica.", "Every song you import becomes a level generated only from its beats. Everything runs on your phone: no network, no accounts, no analytics."))
                    AttributionFooter()
                }
            },
            confirmButton = { TextButton({ aboutOpen = false }) { Text(txt("Cerrar", "Close")) } },
        )
    }
}

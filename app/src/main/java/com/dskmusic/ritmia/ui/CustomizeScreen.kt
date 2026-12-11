package com.dskmusic.ritmia.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.settings.SHIP_COLOR_AUTO
import kotlin.math.sin

/** Colores de neón listos para la nave (además del automático y el personalizado). */
private val ShipNeonColors = listOf(
    0xFF35D6C5.toInt(), 0xFF40A9FF.toInt(), 0xFF7C4DFF.toInt(),
    0xFFFF4E8A.toInt(), 0xFFFF5252.toInt(), 0xFFFF9E57.toInt(),
    0xFFFFC857.toInt(), 0xFF2EE6A8.toInt(), 0xFFFFFFFF.toInt(),
)

/**
 * Personalizar (desde Inicio): color de la interfaz de la app y la nave del juego
 * (modelo Tron, alas, estela, cabina y color), con vista previa en directo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeScreen(onBack: () -> Unit) {
    val prefs = RitmiaApp.prefs
    var uiColorOpen by remember { mutableStateOf(false) }
    var shipColorOpen by remember { mutableStateOf(false) }
    val previewScene = remember { SceneKind.fromChoice(prefs.defaultScene) }

    val inf = rememberInfiniteTransition(label = "shipPreview")
    val tt by inf.animateFloat(0f, 3600f, infiniteRepeatable(tween(3600000, easing = LinearEasing)), label = "t")

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopBar("", onBack = onBack)
        // Vista previa: la nave sobre el escenario, con su color y piezas actuales
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            SceneCanvas(previewScene, sceneBaseColor(previewScene), Modifier.fillMaxSize())
            Canvas(Modifier.align(Alignment.Center).size(190.dp).clipToBounds()) {
                val style = ShipStyle(prefs.shipModel, prefs.shipWings, prefs.shipTrail, prefs.shipCanopy)
                val shipColor = if (!prefs.shipColorAuto) Color(prefs.shipColor)
                    else sceneGameAccent(previewScene, (tt * 0.03f) % 1f, tt)
                drawAvatar(
                    previewScene, Offset(size.width / 2f, size.height / 2f), 42.dp.toPx(),
                    shipColor, tt, sin(tt * 0.7f) * 10f, 1f, false,
                    speedBoost = 0.35f, style = style,
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Section(txt("Color de la interfaz", "Interface color"))
            Text(
                txt("Solo afecta a menús y botones. El juego usa la paleta de cada escenario.", "Only affects menus and buttons. The game uses each scene's own palette."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PaletteRow(prefs.accent) { prefs.accent = it }
            CustomColorRow { uiColorOpen = true }
            if (uiColorOpen) {
                ColorPickerDialog(prefs.accent, { uiColorOpen = false }) { prefs.accent = it; uiColorOpen = false }
            }

            Section(txt("Color de la nave", "Ship color"))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = prefs.shipColorAuto,
                    onClick = { prefs.shipColor = SHIP_COLOR_AUTO },
                    label = { Text(txt("Automático (escena)", "Auto (scene)")) },
                )
                ShipNeonColors.forEach { c ->
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                            .border(
                                if (prefs.shipColor == c) 3.dp else 1.dp,
                                if (prefs.shipColor == c) Color.White else Color.White.copy(alpha = 0.25f),
                                CircleShape,
                            )
                            .clickable { prefs.shipColor = c },
                    )
                }
            }
            Text(
                txt("Automático: la nave cambia de color con la paleta del escenario al avanzar la canción.", "Auto: the ship changes color with the scene palette as the song plays."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CustomColorRow { shipColorOpen = true }
            if (shipColorOpen) {
                val initial = if (!prefs.shipColorAuto) prefs.shipColor else 0xFF35D6C5.toInt()
                ColorPickerDialog(initial, { shipColorOpen = false }) { prefs.shipColor = it; shipColorOpen = false }
            }

            Section(txt("Modelo de nave", "Ship model"))
            SegmentedChoices(
                options = listOf("Tron", txt("Interceptor", "Interceptor"), txt("Disco", "Disc")),
                selected = prefs.shipModel,
                onSelect = { prefs.shipModel = it },
            )
            Section(txt("Alas", "Wings"))
            SegmentedChoices(
                options = listOf(txt("Ninguna", "None"), txt("Cortas", "Short"), txt("Largas", "Long")),
                selected = prefs.shipWings,
                onSelect = { prefs.shipWings = it },
            )
            Section(txt("Estela del motor", "Engine trail"))
            SegmentedChoices(
                options = listOf(txt("Llama", "Flame"), txt("Haz", "Beam"), txt("Doble", "Twin")),
                selected = prefs.shipTrail,
                onSelect = { prefs.shipTrail = it },
            )
            Section(txt("Cabina", "Canopy"))
            SwitchRow(
                txt("Cabina visible", "Visible canopy"),
                txt("El rombo oscuro de la cabina sobre el casco.", "The dark canopy diamond on the hull."),
                prefs.shipCanopy,
            ) { prefs.shipCanopy = it }
        }
    }
}

/** Fila «Color personalizado» con el círculo arcoíris, igual que en Ajustes. */
@Composable
private fun CustomColorRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(
                Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta)),
            ),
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
}

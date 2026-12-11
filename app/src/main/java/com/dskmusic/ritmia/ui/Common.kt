package com.dskmusic.ritmia.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.ritmia.R
import com.dskmusic.ritmia.RitmiaApp
import kotlinx.coroutines.delay
import java.util.Locale

const val DSK_URL = "https://www.dskmusic.com/dsk_dev_redirect.php"
const val DSK_MAIL = "dskmusicapps@gmail.com"

/** ¿Español ahora mismo? (ajuste manual o idioma del sistema). */
@Composable
fun isEs(): Boolean {
    val lang = RitmiaApp.prefs.lang
    return when (lang) {
        1 -> true
        2 -> false
        else -> LocalConfiguration.current.locales[0].language.startsWith("es", ignoreCase = true)
    }
}

/** Texto bilingüe de la casa: `txt("español", "english")`. */
@Composable
fun txt(es: String, en: String): String = if (isEs()) es else en

/** Aviso global (tarjeta centrada, como en Audia/Eliminai; nada de Snackbar abajo). */
data class Notice(val id: Long, val es: String, val en: String, val ok: Boolean = true, val toast: Boolean = false)

object NoticeBus {
    var current by mutableStateOf<Notice?>(null)
        private set
    private var seq = 0L
    fun show(es: String, en: String, ok: Boolean = true, toast: Boolean = false) {
        current = Notice(++seq, es, en, ok, toast)
    }
}

@Composable
fun NoticeHost() {
    val ctx = LocalContext.current
    val esNow = isEs()
    val cur = NoticeBus.current
    var shown by remember { mutableStateOf<Notice?>(null) }
    var last by remember { mutableStateOf<Notice?>(null) }
    LaunchedEffect(cur?.id) {
        val n = cur ?: return@LaunchedEffect
        shown = n; last = n
        if (n.toast) Toast.makeText(ctx, if (esNow) n.es else n.en, Toast.LENGTH_LONG).show()
        delay(2400)
        if (shown?.id == n.id) shown = null
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible = shown != null, enter = fadeIn(), exit = fadeOut()) {
            val n = last
            if (n != null) {
                Surface(
                    shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (n.ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null,
                            tint = if (n.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Text(
                            if (esNow) n.es else n.en,
                            Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, txt("Atrás", "Back")) }
}

/** Barra superior de juego: atrás a la izquierda, título ligero centrado y acciones a la derecha. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) BackButton(onBack) else Spacer(Modifier.size(48.dp))
        Text(
            title.uppercase(),
            Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        actions()
        if (onBack != null) Spacer(Modifier.size(0.dp))
    }
}

@Composable
fun Section(title: String) = Row(Modifier.padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(width = 4.dp, height = 18.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 8.dp),
    )
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onDone: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, onValueChangeFinished = onDone)
    }
}

@Composable
fun SwitchRow(label: String, hint: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Switch(checked, onChange)
        }
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Elección corta en una sola fila (etiquetas cortas, `maxLines = 1`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentedChoices(options: List<String>, selected: Int, onSelect: (Int) -> Unit, showCheck: Boolean = true) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            if (showCheck) {
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                )
            } else {
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    icon = {},
                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }
    }
}

val AccentPresets = listOf(
    0xFF35D6C5.toInt(), 0xFF00B0FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF4081.toInt(),
    0xFFFFAB40.toInt(), 0xFFFFEB3B.toInt(), 0xFF69F0AE.toInt(), 0xFFFFFFFF.toInt(),
)

@Composable
fun ColorSwatch(color: Int, size: Int = 36, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color(color))
            .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {}
}

@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv0 = remember { val a = FloatArray(3); android.graphics.Color.colorToHSV(initial, a); a }
    var h by remember { mutableFloatStateOf(hsv0[0]) }
    var s by remember { mutableFloatStateOf(hsv0[1]) }
    var v by remember { mutableFloatStateOf(hsv0[2]) }
    var hex by remember { mutableStateOf(String.format(Locale.US, "#%06X", initial and 0xFFFFFF)) }
    fun setHsv(nh: Float, ns: Float, nv: Float) {
        h = nh
        s = ns.coerceIn(0f, 1f)
        v = nv.coerceIn(0f, 1f)
        hex = String.format(Locale.US, "#%06X", Color.hsv(h, s, v).toArgb() and 0xFFFFFF)
    }
    val cur = Color.hsv(h, s, v)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(txt("Color personalizado", "Custom color")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(cur).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    Column(Modifier.weight(1f)) {
                        Text(hex, style = MaterialTheme.typography.titleMedium)
                        Text(
                            txt("Toca el cuadrado y arrastra para elegir saturación y brillo.", "Tap the square and drag to pick saturation and brightness."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Cuadrado HSV tocable: X = saturación, Y = brillo (al estilo de Eliminai).
                Box(
                    Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))
                        .pointerInput(h) {
                            detectTapGestures { off ->
                                setHsv(h, off.x / size.width.coerceAtLeast(1), 1f - off.y / size.height.coerceAtLeast(1))
                            }
                        }
                        .pointerInput(h) {
                            detectDragGestures(
                                onDragStart = { off ->
                                    setHsv(h, off.x / size.width.coerceAtLeast(1), 1f - off.y / size.height.coerceAtLeast(1))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = change.position
                                    setHsv(h, p.x / size.width.coerceAtLeast(1), 1f - p.y / size.height.coerceAtLeast(1))
                                },
                            )
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val mx = s * size.width
                        val my = (1f - v) * size.height
                        drawCircle(Color.White, 13.dp.toPx(), Offset(mx, my), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                        drawCircle(cur, 9.dp.toPx(), Offset(mx, my))
                    }
                }
                LabeledSlider(txt("Tono", "Hue"), h, 0f..359f, "${h.toInt()}°") { setHsv(it, s, v) }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { raw ->
                        hex = raw.uppercase(Locale.US)
                        val digits = raw.trim().removePrefix("#")
                        if (digits.length == 6) {
                            digits.toIntOrNull(16)?.let { c ->
                                val a = FloatArray(3)
                                android.graphics.Color.colorToHSV(c or 0xFF000000.toInt(), a)
                                h = a[0]; s = a[1]; v = a[2]
                            }
                        }
                    },
                    label = { Text("HEX") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(txt("O colores rápidos", "Or quick colors"), style = MaterialTheme.typography.labelMedium)
                PaletteRow(cur.toArgb()) { c ->
                    val a = FloatArray(3); android.graphics.Color.colorToHSV(c, a); setHsv(a[0], a[1], a[2])
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(cur.toArgb()) }) { Text(txt("Aceptar", "OK")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(txt("Cancelar", "Cancel")) } },
    )
}

@Composable
fun PaletteRow(selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentPresets.forEach { c -> ColorSwatch(c, 32, selected = c == selected) { onPick(c) } }
    }
}

/** Muestra de color con su diálogo incorporado. */
@Composable
fun ColorField(label: String, color: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        ColorSwatch(color) { open = true }
    }
    if (open) ColorPickerDialog(color, { open = false }) { onChange(it); open = false }
}

/** Logo de la app (el icono) con esquinas redondeadas. */
@Composable
fun AppLogo(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(Color(0xFF160A33))) {
        Image(painterResource(R.drawable.app_logo), null, Modifier.size(size), contentScale = ContentScale.Crop)
    }
}

/**
 * «Ritmia by DSK» ligero con degradado fijo. Sin animación infinita: en pantallas
 * con scroll la animación constante daba tirones (nota DuoPix de la plantilla).
 */
@Composable
fun AppTitle(fontSize: TextUnit = 28.sp, modifier: Modifier = Modifier, showBy: Boolean = true) {
    val colors = listOf(Color(0xFF35D6C5), Color(0xFF7C4DFF), Color(0xFFFF4081), Color(0xFFFFAB40), Color(0xFF35D6C5))
    val brush = Brush.linearGradient(colors)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            "Ritmia",
            style = TextStyle(brush = brush, fontSize = fontSize, fontWeight = FontWeight.Light, letterSpacing = 2.sp),
        )
        if (showBy) Text(
            "by DSK",
            Modifier.padding(start = 6.dp, bottom = (fontSize.value * 0.14f).dp),
            style = TextStyle(color = MaterialTheme.colorScheme.primary, fontSize = fontSize * 0.45f, fontWeight = FontWeight.Light, letterSpacing = 1.sp),
        )
    }
}

fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

fun openMail(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$DSK_MAIL")))
    }
}

/** «Hecho con ❤️ por DSK» con enlace a la web y correo (Acerca de y pie del inicio). */
@Composable
fun AttributionFooter(modifier: Modifier = Modifier, light: Boolean = false) {
    val ctx = LocalContext.current
    val link = if (light) Color.White else MaterialTheme.colorScheme.primary
    val base = if (light) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append(txt("Hecho con ❤️ por", "Made with ❤️ by")); append(" ")
                withLink(LinkAnnotation.Url(DSK_URL, TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)))) { append("DSK") }
            },
            style = MaterialTheme.typography.bodySmall, color = base,
        )
        IconButton(onClick = { openMail(ctx) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Email, txt("Escribir a DSK", "Email DSK"), Modifier.size(16.dp), tint = base)
        }
    }
}

/** Tarjeta translúcida oscura para el estilo juego (inicio, biblioteca, HUD). */
@Composable
fun GlassCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(22.dp),
        color = Color.Black.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) { content() }
}

/** Diálogo de confirmación para acciones que quitan algo (borrar, quitar favorito…). */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(txt("Cancelar", "Cancel")) } },
    )
}

/** Estado vacío amable: icono grande y texto, nunca una pantalla triste. */
@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

fun fmtDuration(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

fun fmtBpm(bpm: Double): String = String.format(Locale.US, "%.0f", bpm)

/** Scroll vertical con un pequeño "rebote" al entrar para que nadie se pierda contenido (platilla 6.8). */
fun Modifier.hintedScroll(): Modifier = this.composed {
    val st = rememberScrollState()
    LaunchedEffect(Unit) {
        if (!RitmiaApp.prefs.hintScroll) return@LaunchedEffect
        delay(700)
        if (st.maxValue > 40) {
            val d = (st.maxValue / 2).coerceIn(40, 120)
            st.animateScrollTo(d, tween(320))
            st.animateScrollTo(0, tween(380))
        }
    }
    this.verticalScroll(st)
}

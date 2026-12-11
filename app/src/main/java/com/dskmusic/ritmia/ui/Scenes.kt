package com.dskmusic.ritmia.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.dskmusic.ritmia.game.GameNote
import com.dskmusic.ritmia.game.NoteKind
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Los dos escenarios del juego. El Ã­ndice es el que se guarda en la biblioteca. */
enum class SceneKind(val index: Int) {
    SUN(0), SPACE(3), NEON(6), HYPER(7), NEBULA(10), SKYLINE(11);

    companion object {
        fun fromIndex(i: Int): SceneKind = entries.firstOrNull { it.index == i } ?: SUN
        fun fromChoice(choice: Int): SceneKind = fromIndex(choice)
    }
}

@Composable
fun sceneName(kind: SceneKind): String = when (kind) {
    SceneKind.SUN -> txt("Retro", "Retro")
    SceneKind.SPACE -> txt("Espacio", "Space")
    SceneKind.NEON -> txt("Neón", "Neon")
    SceneKind.HYPER -> txt("Hyper", "Hyper")
    SceneKind.NEBULA -> txt("Nebulosa", "Nebula")
    SceneKind.SKYLINE -> txt("Skyline", "Skyline")
}

/**
 * Color propio de cada escenario para sus fondos. El color de acento del usuario
 * es solo para la interfaz (menÃºs, botones), nunca para el juego.
 */
fun sceneBaseColor(kind: SceneKind): Color = when (kind) {
    SceneKind.SUN -> Color(0xFFFF4E8A)
    SceneKind.SPACE -> Color(0xFF7C4DFF)
    SceneKind.NEON -> Color(0xFF00D5FF)
    SceneKind.HYPER -> Color(0xFF4D7CFF)
    SceneKind.NEBULA -> Color(0xFF9D5CFF)
    SceneKind.SKYLINE -> Color(0xFFFF9E57)
}

/**
 * Paleta de juego del escenario: tono inicial que va girando al avanzar la canciÃ³n
 * (frac 0..1), sin tocar el color de la interfaz.
 */
fun sceneGameAccent(kind: SceneKind, frac: Float, timeSec: Float = 0f): Color {
    val f = frac.coerceIn(0f, 1f)
    // Giro rÃ¡pido: avanza con la canciÃ³n y ademÃ¡s gira con el tiempo (14Â°/s)
    val spin = timeSec * 14f
    val (hueRaw, sat, value) = when (kind) {
        SceneKind.SUN -> Triple(335f + f * 160f + spin, 0.85f, 0.96f)        // rosa â†’ naranja â†’ amarillo
        SceneKind.SPACE -> Triple(185f + f * 240f + spin, 0.75f, 0.95f)      // cian → azul → violeta → magenta
        SceneKind.NEON -> Triple(165f + f * 320f + spin, 0.95f, 1f)          // turquesa → verde → amarillo → magenta
        SceneKind.HYPER -> Triple(200f + f * 220f + spin, 0.7f, 1f)          // azul → violeta → magenta → cian
        SceneKind.NEBULA -> Triple(260f + f * 260f + spin, 0.75f, 0.95f)     // violeta → rosa → turquesa
        SceneKind.SKYLINE -> Triple(20f + f * 180f + spin, 0.85f, 0.9f)      // naranja → amarillo → verde → cian
    }
    val hue = ((hueRaw % 360f) + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(255 shl 24 or 0xFFFFFF, floatArrayOf(hue, sat, value)))
}

/** Estilo de la nave elegido en Personalizar. */
data class ShipStyle(
    val model: Int = 0,      // 0 Tron, 1 Dardo, 2 Disco
    val wings: Int = 1,      // 0 ninguna, 1 cortas, 2 largas
    val trail: Int = 0,      // 0 llama, 1 haz, 2 doble chorro
    val canopy: Boolean = true,
)

// Decoraciones deterministas en coordenadas normalizadas 0..1 (semilla fija: el fondo no salta entre frames).
private val Stars = Random(42).let { r -> List(90) { r.nextFloat() to r.nextFloat() } }
private val Bubbles = Random(77).let { r -> List(26) { r.nextFloat() to r.nextFloat() } }
private val CityFar = Random(7).let { r -> List(14) { 0.09f + r.nextFloat() * 0.11f } }
private val CityNear = Random(8).let { r -> List(10) { 0.11f + r.nextFloat() * 0.13f } }
private val Plankton = Random(23).let { r -> List(36) { r.nextFloat() to r.nextFloat() } }
private val DistantStars = Random(31).let { r -> List(60) { r.nextFloat() to r.nextFloat() } }

/** Fondo animado a pantalla completa. Con `timeSec < 0` se anima solo (inicio y previsualizaciones). */
@Composable
fun SceneCanvas(
    kind: SceneKind,
    accent: Color,
    modifier: Modifier = Modifier,
    timeSec: Float = -1f,
    beatPhase: Float = 0f,
    reduceEffects: Boolean = false,
    energy: Float = 0.78f,
    surge: Float = 0f,
    camX: Float = 0f,
    camDip: Float = 0f,
) {
    val auto = if (timeSec < 0f) {
        val inf = rememberInfiniteTransition(label = "scene")
        inf.animateFloat(0f, 3600f, infiniteRepeatable(tween(3600000, easing = LinearEasing)), label = "t").value
    } else timeSec
    Canvas(modifier) {
        drawScene(kind, accent, auto, beatPhase, reduceEffects, energy, surge, camX, camDip)
    }
}

fun DrawScope.sky(colors: List<Color>) {
    drawRect(Brush.verticalGradient(colors, 0f, size.height))
}

fun DrawScope.jagged(points: List<Float>, width: Float, baseY: Float, color: Color, alpha: Float = 1f) {
    if (points.isEmpty()) return
    val p = Path()
    val step = width / (points.size - 1).coerceAtLeast(1)
    p.moveTo(0f, baseY)
    points.forEachIndexed { i, f -> p.lineTo(i * step, baseY - f * size.height) }
    p.lineTo(width, baseY)
    p.close()
    drawPath(p, color.copy(alpha = alpha))
}

fun DrawScope.drawScene(kind: SceneKind, accent: Color, time: Float, beatPhase: Float, reduce: Boolean, energy: Float = 0.5f, surge: Float = 0f, camX: Float = 0f, camDip: Float = 0f) {
    val basePulse = if (reduce) 0f else exp(-beatPhase.coerceIn(0f, 1f) * 4f)
    // La energía de la canción amplifica el pulso de cada beat; en los momentos destacados, aún más.
    val e = energy.coerceIn(0f, 1f)
    val pulse = (basePulse * (0.18f + e * 1.05f) + surge.coerceIn(0f, 1f) * basePulse * 0.45f).coerceAtMost(1.6f)
    // La cámara sigue a la nave: el fondo se desplaza en contra y se inclina al saltar/agacharse.
    withTransform({
        translate(-camX * size.width * 0.022f, camDip * size.height)
    }) {
        when (kind) {
            SceneKind.SUN -> drawSun(accent, time, pulse, camX)
            SceneKind.SPACE -> drawSpace(accent, time, pulse, camX)
            SceneKind.NEON -> drawNeon(accent, time, pulse, camX)
            SceneKind.HYPER -> drawHyperspace(accent, time, pulse, camX)
            SceneKind.NEBULA -> drawNebula(accent, time, pulse, camX)
            SceneKind.SKYLINE -> drawSkyline(accent, time, pulse, camX)
        }
    }
}

/** Tiñe el fondo según la energía: frío en las partes flojas, cálido en las intensas. */
fun sceneEnergyAccent(base: Color, energy: Float): Color {
    val e = energy.coerceIn(0f, 1f)
    val cold = lerp(base, Color(0xFF4FC3F7), 0.45f)
    val warm = lerp(base, Color(0xFFFF8A57), 0.45f)
    return if (e < 0.5f) lerp(cold, base, e * 2f) else lerp(base, warm, (e - 0.5f) * 2f)
}

/** Túnel de neón: rejilla infinita hasta el punto de fuga, raíles con resplandor
 *  y anillos que vienen hacia el jugador. Fondo oscuro para que el juego destaque. */
private fun DrawScope.drawNeon(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF02040F), Color(0xFF04122E), Color(0xFF020610)))
    // Mismo punto de fuga que la pista del juego: los elementos nacen justo en el
    // centro del resplandor que pulsa con los beats (trackGeom usa 0,46 / 0,50)
    val horizonY = h * if (w > h) 0.50f else 0.46f
    val vx = w * 0.5f
    // Estrellas tenues arriba
    for ((i, s) in Stars.take(36).withIndex()) {
        val a = 0.10f + 0.25f * abs(sin(time * 1.3f + i * 2.1f))
        drawCircle(
            Color.White.copy(alpha = a * (1f - s.second * 1.2f).coerceAtLeast(0f)),
            1.4f, Offset(s.first * w, s.second * horizonY * 0.85f),
        )
    }
    // Resplandor en el punto de fuga
    val glowR = minOf(w, h) * (0.34f + pulse * 0.05f)
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.38f + pulse * 0.25f), Color.Transparent), Offset(vx - camX * 3f, horizonY), glowR),
        glowR, Offset(vx - camX * 3f, horizonY),
    )
    val glow = 0.55f + pulse * 0.45f
    // Líneas radiales del suelo desde el punto de fuga
    for (i in -8..8) {
        if (i == 0) continue
        val bx = vx + i * w * 0.16f
        drawLine(accent.copy(alpha = 0.34f * glow), Offset(vx, horizonY), Offset(bx, h), 2f)
    }
    // Techo del túnel: radiales hacia arriba convergiendo al mismo punto
    for (i in -8..8) {
        if (i == 0) continue
        val tx = vx + i * w * 0.16f
        drawLine(accent.copy(alpha = 0.20f * glow), Offset(vx, horizonY), Offset(tx, 0f), 1.5f)
    }
    // Líneas horizontales que se acercan acelerando (suelo)
    for (k in 0..6) {
        val ph = (time * 0.42f + k / 7f) % 1f
        val y = horizonY + (h - horizonY) * ph.pow(1.8f)
        drawLine(accent.copy(alpha = (0.08f + ph * 0.55f) * glow), Offset(0f, y), Offset(w, y), 1.5f + ph * 3f)
    }
    // Y su espejo en el techo: el túnel se cierra por arriba también
    for (k in 0..5) {
        val ph = (time * 0.42f + k / 6f + 0.08f) % 1f
        val y = horizonY - horizonY * ph.pow(1.8f)
        drawLine(accent.copy(alpha = (0.06f + ph * 0.42f) * glow), Offset(0f, y), Offset(w, y), 1f + ph * 2.5f)
    }
    // Raíles laterales con resplandor (trazo ancho tenue + fino brillante)
    val railL = Offset(w * 0.04f, h)
    val railR = Offset(w * 0.96f, h)
    drawLine(accent.copy(alpha = 0.16f * glow), Offset(vx, horizonY), railL, 14f)
    drawLine(accent.copy(alpha = 0.16f * glow), Offset(vx, horizonY), railR, 14f)
    drawLine(accent.copy(alpha = 0.90f * glow), Offset(vx, horizonY), railL, 3f)
    drawLine(accent.copy(alpha = 0.90f * glow), Offset(vx, horizonY), railR, 3f)
    val ringCx = vx - camX * 10f
    // Marcos en perspectiva centrados en la fuga: puertas del túnel que vienen hacia ti
    for (k in 0..2) {
        val ph = (time * 0.30f + k / 3f) % 1f
        val rw = w * (0.05f + ph.pow(1.7f) * 1.55f)
        val rh = rw * 0.62f
        drawRoundRect(
            accent.copy(alpha = (1f - ph) * 0.55f * (0.8f + pulse * 0.5f)),
            Offset(ringCx - rw / 2f, horizonY - rh / 2f),
            Size(rw, rh),
            CornerRadius(rw * 0.07f),
            style = Stroke(2f + ph * 4f),
        )
    }
}

/** Hiperespacio: estrellas estiradas en rayos desde la fuga (velocidad warp), con el centro pulsando al beat. */
private fun DrawScope.drawHyperspace(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF01020A), Color(0xFF020610), Color(0xFF010308)))
    val horizonY = h * if (w > h) 0.50f else 0.46f
    val vx = w * 0.5f
    val maxR = maxOf(w, h) * 0.78f
    val vx2 = vx - camX * 8f
    for ((i, s) in Stars.withIndex()) {
        val speed = 0.10f + 0.22f * s.second
        val ph = (time * speed + s.first * 7.31f + i * 0.137f) % 1f
        val ang = s.first * 6.28318f + i * 0.7f
        val ux = cos(ang); val uy = sin(ang) * 0.82f
        val r0 = ph.pow(1.6f) * maxR
        val r1 = r0 + maxR * (0.04f + ph * 0.30f)
        val col = if (i % 7 == 0) accent else Color.White
        drawLine(
            col.copy(alpha = (0.15f + ph * 0.75f) * (0.7f + pulse * 0.5f)),
            Offset(vx2 + ux * r0, horizonY + uy * r0),
            Offset(vx2 + ux * r1, horizonY + uy * r1),
            1f + ph * 2.2f, StrokeCap.Round,
        )
    }
    // Campo de estrellas acercándose al jugador (profundidad sobre los rayos warp)
    for ((i, s) in Stars.take(44).withIndex()) {
        val sp = 0.05f + 0.07f * s.second
        val ph = (time * sp + s.first * 5.37f + i * 0.29f) % 1f
        val ang = s.first * 6.28318f + i * 2.39f
        val r = ph.pow(1.7f) * maxR * 0.85f
        val p = Offset(vx2 + cos(ang) * r, horizonY + sin(ang) * r * 0.82f)
        drawCircle(
            (if (i % 6 == 0) accent else Color.White).copy(alpha = ph * 0.75f * (0.7f + pulse * 0.5f)),
            0.8f + ph * 2.6f, p,
        )
    }
    // Rayos cercanos que pasan rozando la cámara a gran velocidad
    for (k in 0..2) {
        val ph = ((time * 0.8f + k * 0.34f) % 1f)
        val ang = k * 2.1f + 0.5f
        val ux2 = cos(ang); val uy2 = sin(ang) * 0.82f
        val r0 = maxR * 0.12f + ph.pow(1.6f) * maxR * 0.75f
        val r1 = r0 + maxR * (0.03f + ph * 0.22f)
        drawLine(
            accent.copy(alpha = (1f - ph) * 0.55f * (0.7f + pulse * 0.5f)),
            Offset(vx2 + ux2 * r0, horizonY + uy2 * r0),
            Offset(vx2 + ux2 * r1, horizonY + uy2 * r1),
            2f + ph * 5f, StrokeCap.Round,
        )
    }
    val glowR = minOf(w, h) * 0.20f
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.30f + pulse * 0.30f), Color.Transparent), Offset(vx - camX * 3f, horizonY), glowR),
        glowR, Offset(vx - camX * 3f, horizonY),
    )
}

/** Vórtice: espiral luminosa girando hacia la fuga, con partículas cayendo en ella. */
/** Nebulosa: nubes de gas de colores a la deriva, campo de estrellas y polvo que pasa cerca. */
private fun DrawScope.drawNebula(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF05040F), Color(0xFF0A0618), Color(0xFF04030C)))
    val horizonY = h * if (w > h) 0.50f else 0.46f
    val vx = w * 0.5f
    val vanish = Offset(vx, horizonY)
    // Nubes de gas a la deriva lenta
    val cloudCols = listOf(accent, Color(0xFFFF4081), Color(0xFF00E5C7), Color(0xFF7C4DFF), Color(0xFFFFAB40), accent)
    for (i in 0..5) {
        val cx = w * (0.16f + 0.135f * i) + sin(time * 0.05f + i * 1.7f) * w * 0.04f - camX * (3f + i * 1.5f)
        val cy = h * (0.18f + 0.09f * i) + cos(time * 0.04f + i * 2.3f) * h * 0.03f
        val r = minOf(w, h) * (0.30f + (i % 3) * 0.09f)
        drawCircle(
            Brush.radialGradient(listOf(cloudCols[i].copy(alpha = 0.15f + pulse * 0.05f), Color.Transparent), Offset(cx, cy), r),
            r, Offset(cx, cy),
        )
    }
    // Estrellas con destello
    for ((i, s) in Stars.withIndex()) {
        val tw = 0.25f + 0.55f * abs(sin(time * 1.8f + i * 1.6f))
        drawCircle(Color.White.copy(alpha = tw * (1f - s.second * 0.5f)), 1.4f, Offset(s.first * w - camX * 5f, s.second * h))
        if (i % 13 == 0) {
            val p = Offset(s.first * w - camX * 5f, s.second * h)
            val sp = 5f + pulse * 4f
            drawLine(Color.White.copy(alpha = tw * 0.5f), Offset(p.x - sp, p.y), Offset(p.x + sp, p.y), 1.2f)
            drawLine(Color.White.copy(alpha = tw * 0.5f), Offset(p.x, p.y - sp), Offset(p.x, p.y + sp), 1.2f)
        }
    }
    // Polvo estelar alejándose de la fuga (profundidad)
    val maxR = maxOf(w, h) * 0.7f
    for ((i, s) in Stars.take(42).withIndex()) {
        val ph = (time * (0.04f + 0.05f * s.second) + s.first * 3.7f + i * 0.21f) % 1f
        val ang = s.first * 6.28318f + i * 1.3f
        val r = ph.pow(1.5f) * maxR
        val p = Offset(vx - camX * 8f + cos(ang) * r, horizonY + sin(ang) * r * 0.82f)
        drawCircle(accent.copy(alpha = ph * 0.45f), 1f + ph * 2.4f, p)
    }
    // Vapores cercanos que cruzan los bordes de la pantalla
    for (k in 0..2) {
        val ph = ((time * 0.16f + k * 0.34f) % 1f)
        val side = if (k % 2 == 0) -1f else 1f
        val wx3 = w * 0.5f + side * w * (0.08f + ph * 0.58f) - camX * 10f
        val wy3 = horizonY + sin(ph * 9f + k * 2.1f) * h * 0.10f
        val wr = minOf(w, h) * (0.16f + ph * 0.34f)
        drawCircle(
            Brush.radialGradient(listOf(cloudCols[k % cloudCols.size].copy(alpha = (1f - ph) * (0.14f + pulse * 0.05f)), Color.Transparent), Offset(wx3, wy3), wr),
            wr, Offset(wx3, wy3),
        )
    }
    // Resplandor central suave
    val glowR = minOf(w, h) * 0.22f
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.16f + pulse * 0.10f), Color.Transparent), vanish, glowR),
        glowR, vanish,
    )
}

// Siluetas de edificios del Skyline (fracciones: x, anchura, altura), fijas por semilla
private val SkylineFar = Random(1234).let { r -> List(54) { Triple(r.nextFloat(), 0.014f + r.nextFloat() * 0.03f, 0.05f + r.nextFloat() * 0.15f) } }
private val SkylineMid = Random(4242).let { r -> List(34) { Triple(r.nextFloat(), 0.018f + r.nextFloat() * 0.04f, 0.08f + r.nextFloat() * 0.20f) } }
private val SkylineNear = Random(777).let { r -> List(24) { Triple(r.nextFloat(), 0.022f + r.nextFloat() * 0.05f, 0.10f + r.nextFloat() * 0.26f) } }

/** Skyline: perfil urbano lejano de noche (tipo Blade Runner), ventanitas al ritmo y suelo reflectante. */
/** Skyline: perfil urbano nocturno lejano (tipo Blade Runner): tres capas de edificios
 *  con antenas y balizas, ventanitas que se encienden al ritmo, neones, haces de búsqueda,
 *  vapor, vehículos con estela y reflejos en el suelo mojado. */
/** Skyline: perfil urbano nocturno lejano (tipo Blade Runner): tres capas de edificios
 *  con antenas, neones y ventanas vivas; niebla a la deriva, luna entre la bruma,
 *  haces de búsqueda, polvo flotante y suelo mojado que refleja la ciudad. */
private fun DrawScope.drawSkyline(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF050510), Color(0xFF14102E), Color(0xFF2E1430)))
    val horizonY = h * if (w > h) 0.50f else 0.46f
    val vx = w * 0.5f
    // Nada de luna: en Blade Runner el cielo es smog y neón
    // Resplandor de la ciudad sobre el horizonte
    val glowR = minOf(w, h) * 0.55f
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.24f + pulse * 0.09f), Color.Transparent), Offset(vx - camX * 2f, horizonY), glowR),
        glowR, Offset(vx - camX * 2f, horizonY),
    )
    // Estrellas tenues arriba
    for ((i, s) in Stars.take(36).withIndex()) {
        val a = 0.10f + 0.20f * abs(sin(time * 1.1f + i * 2.3f))
        drawCircle(Color.White.copy(alpha = a * (1f - s.second * 1.4f).coerceAtLeast(0f)), 1.3f, Offset(s.first * w, s.second * horizonY * 0.8f))
    }
    // Smog en dos bandas suaves sobre el horizonte
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.10f + pulse * 0.03f), Color.Transparent), horizonY - h * 0.10f, horizonY + h * 0.04f),
        Offset(0f, horizonY - h * 0.10f), Size(w, h * 0.14f),
    )
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFFF9E57).copy(alpha = 0.07f), Color.Transparent), horizonY - h * 0.05f, horizonY + h * 0.03f),
        Offset(0f, horizonY - h * 0.05f), Size(w, h * 0.08f),
    )
    // Capa lejana
    for ((xf, wf, hf) in SkylineFar) {
        val bh = hf * h * 0.34f
        drawRect(Color(0xFF1D1640).copy(alpha = 0.8f), Offset(xf * w - camX * 3f, horizonY - bh), Size(wf * w, bh))
    }
    // Capa media con alguna ventana fría
    val coolWhite = Color(0xFFDFF4FF)
    SkylineMid.forEachIndexed { bi, (xf, wf, hf) ->
        val bw = wf * w
        val bh = hf * h * 0.35f
        val bx = xf * w - camX * 6f
        drawRect(Color(0xFF100B28), Offset(bx, horizonY - bh), Size(bw, bh))
        val cols = (bw / 12f).toInt().coerceIn(1, 5)
        val rows = (bh / 14f).toInt().coerceIn(1, 6)
        for (ci in 0 until cols) {
            for (ri in 0 until rows) {
                val seed = sin(bi * 9.1f + ci * 57.3f + ri * 23.9f) * 24634.63f
                val frac = seed - floor(seed)
                if (frac < 0.58f) continue
                drawRect(
                    coolWhite.copy(alpha = 0.22f + 0.40f * pulse),
                    Offset(bx + 3f + ci * (bw - 6f) / cols.coerceAtLeast(1), horizonY - bh + 4f + ri * (bh - 8f) / rows.coerceAtLeast(1)),
                    Size(2.2f, 3f),
                )
            }
        }
    }
    // Capa cercana: edificios con remates, antenas, neones y ventanas vivas
    val warm = Color(0xFFFFC37A)
    val beaconRed = Color(0xFFFF3B30)
    SkylineNear.forEachIndexed { bi, (xf, wf, hf) ->
        val bw = wf * w
        val stretch = if (bi % 7 == 0) 1.5f else 1f
        val bh = hf * h * 0.36f * stretch
        val bx = xf * w - camX * 10f
        val topY = horizonY - bh
        drawRect(Color(0xFF050410), Offset(bx, topY), Size(bw, bh))
        // Remate escalonado en algunos tejados
        if (bi % 3 == 1) {
            drawRect(Color(0xFF050410), Offset(bx + bw * 0.25f, topY - bh * 0.16f), Size(bw * 0.5f, bh * 0.16f))
        }
        // Antena con baliza parpadeante en los altos
        if (hf > 0.22f || bi % 7 == 0) {
            val ax = bx + bw * (0.35f + 0.1f * (bi % 3))
            val ah = bh * 0.20f
            drawLine(Color(0xFF050410), Offset(ax, topY), Offset(ax, topY - ah), 2f)
            val blink = if (sin(time * 3f + bi * 1.9f) > 0.2f) 0.95f else 0.15f
            drawCircle(beaconRed.copy(alpha = blink * (0.6f + pulse * 0.4f)), 2.2f, Offset(ax, topY - ah))
            drawCircle(beaconRed.copy(alpha = blink * 0.22f), 5.5f, Offset(ax, topY - ah))
        }
        // Neón en el borde del tejado
        if (bi % 3 == 0) {
            drawLine(accent.copy(alpha = 0.60f + pulse * 0.35f), Offset(bx, topY), Offset(bx + bw, topY), 2f)
        }
        // Cartel luminoso horizontal
        if (bi % 5 == 2) {
            drawRect(accent.copy(alpha = 0.80f + pulse * 0.20f), Offset(bx + bw * 0.16f, topY + bh * 0.12f), Size(bw * 0.68f, bh * 0.09f))
            drawRect(accent.copy(alpha = 0.18f), Offset(bx + bw * 0.08f, topY + bh * 0.06f), Size(bw * 0.84f, bh * 0.22f))
        }
        // Tira de neón vertical en el lateral
        if (bi % 4 == 1) {
            val nx = bx + bw - 3.5f
            drawRect(accent.copy(alpha = 0.65f + pulse * 0.3f), Offset(nx, topY + bh * 0.06f), Size(2.4f, bh * 0.78f))
            drawRect(accent.copy(alpha = 0.14f), Offset(nx - 3f, topY + bh * 0.02f), Size(8.4f, bh * 0.86f))
        }
        // Ventanas: se encienden/apagan despacio y brillan más al ritmo (sin apagarse del todo a saltos)
        val cols = (bw / 10f).toInt().coerceIn(1, 7)
        val rows = (bh / 12f).toInt().coerceIn(1, 10)
        for (ci in 0 until cols) {
            for (ri in 0 until rows) {
                val seed = sin(bi * 12.3f + ci * 78.2f + ri * 37.7f) * 43758.5453f
                val frac = seed - floor(seed)
                if (frac < 0.42f) continue
                val slowWave = 0.55f + 0.45f * sin(time * 0.4f + frac * 40f)
                val flick = 0.8f + 0.2f * sin(time * 2f + bi * 1.7f + ci)
                val col = when {
                    frac > 0.90f -> accent
                    frac > 0.74f -> coolWhite
                    else -> warm
                }
                drawRect(
                    col.copy(alpha = (0.28f + 0.62f * pulse) * slowWave * flick),
                    Offset(bx + 3f + ci * (bw - 6f) / cols.coerceAtLeast(1), topY + 5f + ri * (bh - 10f) / rows.coerceAtLeast(1)),
                    Size(2.3f, 3.1f),
                )
            }
        }
    }
    // Suelo mojado: oscurece hacia abajo y funde la costura con el horizonte
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF07040F).copy(alpha = 0.55f), Color(0xFF05030C).copy(alpha = 0.85f)), horizonY, h),
        Offset(0f, horizonY), Size(w, h - horizonY),
    )
    // Líneas del suelo que se acercan + radiales tenues desde la fuga (sensación de avance)
    for (i in -6..6) {
        if (i == 0) continue
        val bx = vx + i * w * 0.17f
        drawLine(accent.copy(alpha = 0.10f), Offset(vx, horizonY), Offset(bx, h), 1.5f)
    }
    for (k in 0..5) {
        val ph = (time * 0.42f + k / 6f) % 1f
        val y = horizonY + (h - horizonY) * ph.pow(1.7f)
        drawLine(accent.copy(alpha = (0.06f + ph * 0.28f) * (0.8f + pulse * 0.4f)), Offset(0f, y), Offset(w, y), 1f + ph * 2.2f)
    }
    // Reflejos de verdad: estelas verticales cortas con degradado bajo las ventanas cercanas
    SkylineNear.forEachIndexed { bi, (xf, wf, hf) ->
        if (bi % 2 != 0) return@forEachIndexed
        val bw = wf * w
        val bh = hf * h * 0.36f * (if (bi % 7 == 0) 1.5f else 1f)
        val bx = xf * w
        for (si in 0..1) {
            val seed = sin(bi * 31.7f + si * 91.3f) * 12345.67f
            val frac = seed - floor(seed)
            val rx = bx + bw * (0.2f + 0.6f * frac)
            val len = bh * (0.30f + 0.35f * frac)
            val col = if (frac > 0.75f) accent else warm
            drawRect(
                Brush.verticalGradient(listOf(col.copy(alpha = 0.20f + pulse * 0.08f), Color.Transparent), horizonY + 2f, horizonY + 2f + len),
                Offset(rx - 1.6f, horizonY + 2f), Size(3.2f, len),
            )
        }
    }
    // Charcos de luz bajo los edificios cercanos
    SkylineNear.forEachIndexed { bi, (xf, wf, hf) ->
        if (bi % 3 != 0) return@forEachIndexed
        val bw = wf * w
        val cx = xf * w + bw / 2f
        val gh = (h - horizonY) * 0.16f
        drawOval(
            Brush.radialGradient(listOf(accent.copy(alpha = 0.10f + pulse * 0.04f), Color.Transparent), Offset(cx, horizonY + gh), bw),
            Offset(cx - bw, horizonY), Size(bw * 2f, gh * 2f),
        )
    }
    // Haces de búsqueda suaves desde dos tejados, con brillo en el origen
    val beamOrigin1 = Offset(w * 0.27f, horizonY - h * 0.20f)
    val beamOrigin2 = Offset(w * 0.74f, horizonY - h * 0.24f)
    for ((origin, phase) in listOf(beamOrigin1 to 0f, beamOrigin2 to 2.4f)) {
        val ang = -Math.PI.toFloat() / 2f + sin(time * 0.16f + phase) * 0.65f
        val len = h * 0.55f
        val spread = 0.09f
        val p1 = Offset(origin.x + cos(ang - spread) * len, origin.y + sin(ang - spread) * len)
        val p2 = Offset(origin.x + cos(ang + spread) * len, origin.y + sin(ang + spread) * len)
        val beamPath = Path().apply {
            moveTo(origin.x, origin.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(beamPath, accent.copy(alpha = 0.035f + pulse * 0.02f))
        drawCircle(accent.copy(alpha = 0.5f + pulse * 0.3f), 3f, origin)
    }
    // Niebla a la deriva: tres bancos anchos muy tenues cruzando el horizonte
    for (fi in 0..2) {
        val fx = w * (0.5f + 0.38f * sin(time * 0.07f + fi * 2.2f))
        val fy = horizonY - h * (0.02f + 0.03f * fi) + sin(time * 0.11f + fi * 1.4f) * h * 0.008f
        val fw = w * (0.55f + 0.1f * fi)
        val fh = h * 0.07f
        drawOval(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f + pulse * 0.015f), Color.Transparent), Offset(fx, fy), fw / 2f),
            Offset(fx - fw / 2f, fy - fh / 2f), Size(fw, fh),
        )
    }
    // Partículas: polvo flotante alejándose de la fuga (atmósfera en la zona de juego)
    val maxR = maxOf(w, h) * 0.7f
    for ((i, s) in Stars.take(36).withIndex()) {
        val ph = (time * (0.035f + 0.045f * s.second) + s.first * 4.1f + i * 0.33f) % 1f
        val ang = s.first * 6.28318f + i * 1.9f
        val r = ph.pow(1.6f) * maxR
        val p = Offset(vx + cos(ang) * r, horizonY + sin(ang) * r * 0.82f)
        drawCircle(warm.copy(alpha = ph * 0.30f), 0.9f + ph * 1.8f, p)
    }
    // Brasas subiendo desde los tejados
    for (i in 0..13) {
        val ph = (time * 0.09f + i * 0.29f) % 1f
        val ex = w * (0.12f + ((i * 0.618f) % 1f) * 0.76f) + sin(time * 0.9f + i * 2.4f) * 5f
        val ey = horizonY - h * 0.14f - ph * h * 0.16f
        drawCircle(Color(0xFFFF9E57).copy(alpha = (1f - ph) * (0.35f + 0.3f * abs(sin(time * 3f + i * 2.7f)))), 1.1f + ph * 1.4f, Offset(ex, ey))
    }
    // Vehículos lejanos con estela, más uno grande y lento que cruza el cielo
    for (v in 0..2) {
        val fwd = v != 1
        val ph = (time * (0.05f + 0.03f * v) + v * 0.37f) % 1f
        val x = if (fwd) ph * w else (1f - ph) * w
        val y = h * (0.13f + v * 0.065f)
        val blink = 0.55f + 0.45f * abs(sin(time * 8f + v * 3f))
        val col = if (v == 1) Color.White else accent
        drawCircle(col.copy(alpha = 0.85f * blink), 2.2f, Offset(x, y))
        val dir = if (fwd) -1f else 1f
        drawLine(col.copy(alpha = 0.35f * blink), Offset(x, y), Offset(x + dir * w * (0.04f + 0.02f * v), y), 1.6f)
    }
    val bigPh = (time / 45f) % 1f
    val bigX = (bigPh * 1.35f - 0.17f) * w
    val bigY = h * 0.10f
    val bigW = w * 0.075f
    val bigH = h * 0.014f
    drawRoundRect(Color(0xFF0A0818).copy(alpha = 0.9f), Offset(bigX - bigW / 2f, bigY - bigH / 2f), Size(bigW, bigH), CornerRadius(bigH * 0.4f))
    for (wi in 0..5) {
        drawRect(warm.copy(alpha = 0.8f), Offset(bigX - bigW / 2f + bigW * (0.12f + 0.15f * wi), bigY - 1.6f), Size(3f, 3.2f))
    }
    drawLine(accent.copy(alpha = 0.5f), Offset(bigX - bigW / 2f, bigY), Offset(bigX - bigW / 2f - w * 0.06f, bigY), 2f)
    drawCircle(beaconRed.copy(alpha = 0.7f * abs(sin(time * 5f))), 1.8f, Offset(bigX, bigY - bigH))
}

private fun DrawScope.drawSun(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    val minDim = minOf(w, h)
    sky(listOf(Color(0xFF12082E), Color(0xFF3D145F), Color(0xFF8A2A6E), Color(0xFFFF8A57)))
    val horizonY = h * 0.68f
    // Estrellas en la parte alta del cielo
    for ((i, s) in Stars.take(40).withIndex()) {
        val a = (0.25f + 0.5f * abs(sin(time * 1.6f + i * 1.9f))) * (1f - s.second * 1.4f).coerceAtLeast(0f)
        if (a > 0.05f) drawCircle(Color.White.copy(alpha = a), 1.5f, Offset(s.first * w, s.second * h * 0.30f))
    }
    val sunC = Offset(w * 0.5f - camX * 3f, h * 0.42f)
    val sunR = minDim * 0.29f * (1f + pulse * 0.10f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFF9E57).copy(alpha = 0.38f), Color(0xFFFF4E8A).copy(alpha = 0.10f), Color.Transparent), sunC, sunR * 2.0f),
        sunR * 2.0f, sunC,
    )
    val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(sunC.x - sunR, sunC.y - sunR, sunC.x + sunR, sunC.y + sunR)) }
    clipPath(circle) {
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC46B), Color(0xFFFF7E5F), Color(0xFFFF4E8A)), sunC.y - sunR, sunC.y + sunR),
            size = Size(w, sunR * 2), topLeft = Offset(sunC.x - sunR, sunC.y - sunR),
        )
        // Franjas crecientes que cortan la mitad baja del sol (clÃ¡sico retrowave).
        for (i in 0..4) {
            val y = sunC.y + sunR * (0.08f + i * 0.20f)
            drawRect(Color(0xFF7A2565).copy(alpha = 0.95f), Offset(sunC.x - sunR, y), Size(sunR * 2, sunR * (0.04f + i * 0.030f)))
        }
    }
    // Dos cordilleras: la lejana mÃ¡s clara y la cercana oscura
    withTransform({ translate(-camX * 4f - w * 0.175f, 0f) }) {
        jagged(listOf(0.02f, 0.055f, 0.03f, 0.075f, 0.04f, 0.065f, 0.025f, 0.06f, 0.035f, 0.05f, 0.045f), w * 1.35f, horizonY + h * 0.01f, Color(0xFF4A1D63).copy(alpha = 0.85f))
    }
    // Suelo con rejilla en perspectiva
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF2A1450), Color(0xFF0D0620)), horizonY, h),
        Offset(0f, horizonY), Size(w, h - horizonY),
    )
    val vanish = Offset(w * 0.5f, horizonY)
    for (i in 0..11) {
        val bx = -w * 0.35f + (w * 1.7f) * (i / 11f)
        drawLine(accent.copy(alpha = 0.15f), vanish, Offset(bx, h), 1.5f)
    }
    val rows = 12
    for (i in 0 until rows) {
        val p = ((i.toFloat() / rows) + ((time * 0.13f) % (1f / rows)) + 1f) % 1f
        val y = horizonY + p.pow(2.4f) * (h - horizonY)
        drawLine(Color(0xFFFF4E8A).copy(alpha = 0.18f + p * 0.5f), Offset(0f, y), Offset(w, y), 1.2f + p * 2.6f)
    }
    // Reflejo del sol en el suelo: columna de destellos que tiemblan
    val reflR = java.util.Random(9)
    for (i in 0..26) {
        val p = i / 26f
        val y = horizonY + 4f + p * (h - horizonY - 10f)
        val spread = w * 0.03f + p * w * 0.10f
        val x = vanish.x + (reflR.nextFloat() - 0.5f) * spread * 2f + sin(time * 3f + i * 2.3f) * spread * 0.3f
        val len = w * (0.015f + p * 0.05f) * (0.5f + 0.5f * abs(sin(time * 2.2f + i * 1.7f)))
        drawLine(
            Color(0xFFFFC46B).copy(alpha = 0.55f * (1f - p * 0.5f)),
            Offset(x - len / 2, y), Offset(x + len / 2, y), 2f + p * 2f, StrokeCap.Round,
        )
    }
    // LÃ­nea de horizonte brillante y cordillera cercana
    drawLine(accent.copy(alpha = 0.65f), Offset(0f, horizonY + 1f), Offset(w, horizonY + 1f), 2f)
    withTransform({ translate(-camX * 11f - w * 0.175f, 0f) }) {
        jagged(listOf(0.03f, 0.07f, 0.04f, 0.085f, 0.045f, 0.075f, 0.03f, 0.06f, 0.04f, 0.055f, 0.035f), w * 1.35f, horizonY + h * 0.025f, Color(0xFF160A33))
    }
    // Palmeras que se acercan desde el horizonte hacia los bordes y salen por abajo:
    // misma aceleraciÃ³n que las rayas horizontales del suelo (sensaciÃ³n de velocidad).
    for (side in listOf(-1f, 1f)) {
        for (k in 0..1) {
            val offset = k * 0.5f + if (side < 0f) 0.25f else 0f
            val p = ((time * 0.30f + offset) % 1f + 1f) % 1f
            if (p < 0.02f) continue
            val e = p.pow(2.2f)
            val px = vanish.x + side * (w * 0.03f + e * w * 0.62f)
            val py = horizonY - h * 0.01f + e * (h - horizonY + h * 0.12f)
            val ps = minDim * (0.015f + e * 0.27f)
            val fade = minOf(p / 0.08f, (1f - p) / 0.10f).coerceIn(0f, 1f)
            if (fade > 0.02f) drawPalm(Offset(px, py), ps, fade)
        }
    }
}

private fun DrawScope.drawPalm(base: Offset, s: Float, alpha: Float = 1f) {
    val col = Color(0xFF0B0520).copy(alpha = alpha)
    val top = Offset(base.x + s * 0.22f, base.y - s * 1.5f)
    val trunk = Path().apply {
        moveTo(base.x - s * 0.10f, base.y)
        quadraticBezierTo(base.x + s * 0.05f, base.y - s * 0.8f, top.x - s * 0.07f, top.y + s * 0.08f)
        lineTo(top.x + s * 0.07f, top.y + s * 0.08f)
        quadraticBezierTo(base.x + s * 0.20f, base.y - s * 0.8f, base.x + s * 0.10f, base.y)
        close()
    }
    drawPath(trunk, col)
    for (i in 0..5) {
        val a = (-205f + i * 38f) * (Math.PI.toFloat() / 180f)
        val ex = top.x + cos(a) * s * 0.85f
        val ey = top.y + sin(a) * s * 0.45f + s * 0.30f
        val frond = Path().apply {
            moveTo(top.x, top.y)
            quadraticBezierTo(top.x + cos(a) * s * 0.45f, top.y + sin(a) * s * 0.30f - s * 0.10f, ex, ey)
        }
        drawPath(frond, col, style = Stroke(s * 0.09f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawSea(accent: Color, time: Float, pulse: Float) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF0E6E8C), Color(0xFF0A4A73), Color(0xFF062B4D), Color(0xFF03182E)))
    // Resplandor de la superficie (capas suaves, sin borde duro)
    for (i in 0..2) {
        drawOval(
            Color.White.copy(alpha = 0.05f),
            Offset(w * (0.18f + i * 0.08f), -h * 0.10f),
            Size(w * (0.64f - i * 0.16f), h * 0.22f),
        )
    }
    // Rayos de luz finos que se balancean
    for (i in 0..5) {
        val sway = sin(time * 0.4f + i * 1.7f) * w * 0.015f
        val x = w * (0.10f + i * 0.16f) + sway
        val ray = Path().apply {
            moveTo(x, 0f); lineTo(x + w * 0.028f, 0f); lineTo(x + w * 0.11f, h * 0.70f); lineTo(x + w * 0.045f, h * 0.70f); close()
        }
        drawPath(ray, Color.White.copy(alpha = 0.035f + pulse * 0.015f))
    }
    // Burbujas que suben (su velocidad sale de su semilla: no saltan entre frames)
    for ((i, b) in Bubbles.withIndex()) {
        val speed = 0.025f + b.second * 0.05f
        val y = h * 1.05f - ((b.first + time * speed) % 1.15f) * h
        val x = b.first * w + sin(time * 1.3f + i) * 6f
        val r = (2f + b.second * 5f) * (1f + pulse * 0.15f)
        drawCircle(Color.White.copy(alpha = 0.16f), r, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.55f), r, Offset(x, y), style = Stroke(1.2f))
        drawCircle(Color.White.copy(alpha = 0.8f), r * 0.28f, Offset(x - r * 0.3f, y - r * 0.3f))
    }
    // Rocas del fondo
    val rockBase = h * 0.96f
    jagged(listOf(0.03f, 0.07f, 0.04f, 0.09f, 0.05f, 0.08f, 0.04f, 0.06f, 0.03f), w, rockBase, Color(0xFF06202E))
    // Algas que se mecen
    val weedRnd = Random(5)
    // Solo en los bordes: las algas por el centro se confundÃ­an con los carriles.
    val weedX = listOf(0.03f, 0.07f, 0.11f, 0.88f, 0.93f, 0.97f)
    weedX.forEachIndexed { i, fx ->
        val x = w * fx + weedRnd.nextFloat() * w * 0.015f
        val sway = sin(time * 1.1f + i * 1.3f) * w * 0.025f
        val topX = x + sway
        val topY = rockBase - h * (0.10f + (i % 3) * 0.045f)
        val midX = x + sway * 0.4f
        val midY = (rockBase + topY) / 2f
        val path = Path().apply {
            moveTo(x, rockBase)
            quadraticBezierTo(midX, midY, topX, topY)
        }
        drawPath(path, Color(0xFF1FA98A).copy(alpha = 0.85f), style = Stroke(5f, cap = StrokeCap.Round))
    }
    // Coralitos de acento cerca del fondo
    val coralRnd = Random(11)
    val coralX = listOf(0.05f, 0.10f, 0.90f, 0.95f)
    coralX.forEachIndexed { _, fx ->
        val x = w * fx + coralRnd.nextFloat() * w * 0.02f
        val y = rockBase - h * 0.02f
        for (b in -1..1) {
            drawLine(accent.copy(alpha = 0.8f), Offset(x, y), Offset(x + b * w * 0.018f, y - h * (0.035f + abs(b) * -0.008f)), 3.5f, StrokeCap.Round)
        }
    }
    // Peces lejanos en silueta que cruzan despacio, arriba (fuera de los carriles)
    for (i in 0..4) {
        val dir = if (i % 2 == 0) 1f else -1f
        val speed = 0.012f + i * 0.003f
        val fx = ((i * 0.23f + time * speed * dir) % 1.3f + 1.3f) % 1.3f - 0.15f
        val fy = h * (0.10f + (i % 3) * 0.07f) + sin(time * 1.2f + i * 2f) * h * 0.008f
        val s = minOf(w, h) * (0.020f + (i % 3) * 0.006f)
        val c = Offset(fx * w, fy)
        val body = Path().apply {
            moveTo(c.x - s * dir, c.y)
            quadraticBezierTo(c.x, c.y - s * 0.55f, c.x + s * dir, c.y)
            quadraticBezierTo(c.x, c.y + s * 0.55f, c.x - s * dir, c.y)
            close()
        }
        drawPath(body, Color(0xFF03182E).copy(alpha = 0.55f))
        val tail = Path().apply {
            moveTo(c.x - s * dir, c.y)
            lineTo(c.x - s * 1.7f * dir, c.y - s * 0.5f)
            lineTo(c.x - s * 1.7f * dir, c.y + s * 0.5f)
            close()
        }
        drawPath(tail, Color(0xFF03182E).copy(alpha = 0.55f))
    }
    // Plancton brillante: puntitos que derivan en la columna de agua
    for ((i, p) in Plankton.withIndex()) {
        val x = p.first * w + sin(time * 0.7f + i * 1.4f) * w * 0.006f
        val y = (p.second * h * 1.05f - ((time * 0.006f * (1f + p.first)) % (h * 0.05f)) + h * 1.05f) % (h * 1.05f)
        val a = 0.25f + 0.45f * abs(sin(time * 1.8f + i * 2.6f))
        drawCircle(accent.copy(alpha = a * 0.7f), 1.6f, Offset(x, y))
    }
    // Segunda cresta de rocas mÃ¡s clara, detrÃ¡s de la principal
    jagged(listOf(0.02f, 0.05f, 0.03f, 0.06f, 0.04f, 0.055f, 0.025f, 0.05f), w, rockBase - h * 0.035f, Color(0xFF08344A).copy(alpha = 0.8f))
}

private fun DrawScope.drawCity(accent: Color, time: Float, pulse: Float) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF070B24), Color(0xFF1B1040), Color(0xFF3A1758)))
    for ((i, s) in Stars.take(45).withIndex()) {
        val a = 0.35f + 0.4f * abs(sin(time * 1.5f + i * 2.1f))
        drawCircle(Color.White.copy(alpha = a), 1.6f, Offset(s.first * w, s.second * h * 0.4f))
    }
    // Luna (bajada para que no quede tras la pastilla de ayuda)
    val moon = Offset(w * 0.10f, h * 0.25f)
    val mr = minOf(w, h) * 0.055f * (1f + pulse * 0.04f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFF5F3CE).copy(alpha = 0.28f), Color.Transparent), moon, mr * 2.2f),
        mr * 2.2f, moon,
    )
    drawCircle(Color(0xFFF5F3CE), mr, moon)
    drawCircle(Color(0xFFE3DFB8), mr * 0.22f, Offset(moon.x - mr * 0.3f, moon.y - mr * 0.2f))
    drawCircle(Color(0xFFE3DFB8), mr * 0.16f, Offset(moon.x + mr * 0.35f, moon.y + mr * 0.3f))
    val horizonY = h * 0.78f
    // Tercera capa lejana, mÃ¡s alta y difuminada por la niebla
    drawBuildings(CityFar, Color(0xFF241547).copy(alpha = 0.75f), horizonY, time, signs = false)
    drawBuildings(CityFar, Color(0xFF171134), horizonY - h * 0.02f, time, signs = false)
    drawBuildings(CityNear, Color(0xFF0A0820), horizonY, time, signs = true)
    // Banda de niebla sobre el horizonte
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF8A7BD8).copy(alpha = 0.16f), Color.Transparent), horizonY - h * 0.05f, horizonY + h * 0.03f),
        Offset(0f, horizonY - h * 0.05f), Size(w, h * 0.10f),
    )
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF0B0820), Color(0xFF05040F)), horizonY, h),
        Offset(0f, horizonY), Size(w, h - horizonY),
    )
    // Brillos cortos en la calle mojada, solo pegados al horizonte (sin columnas)
    for (i in 0..10) {
        val x = w * (0.05f + i * 0.09f) + sin(time * 0.9f + i * 1.9f) * 4f
        val yy = horizonY + 3f + ((i * 37) % 5) * (h - horizonY) * 0.05f + sin(time * 2.2f + i * 2.7f) * 1.5f
        val col = if (i % 3 == 0) Color(0xFFFF4E8A) else accent
        val len = w * (0.012f + ((i * 13) % 4) * 0.004f)
        drawLine(col.copy(alpha = 0.4f), Offset(x - len, yy), Offset(x + len, yy), 2f, StrokeCap.Round)
    }
    // LÃ­nea de acera tenue
    drawLine(accent.copy(alpha = 0.3f), Offset(0f, horizonY + 1f), Offset(w, horizonY + 1f), 1.5f)
}

private fun DrawScope.drawBuildings(heights: List<Float>, color: Color, horizonY: Float, time: Float, signs: Boolean = false, xShift: Float = 0f) {
    val w = size.width; val h = size.height
    val bw = w / heights.size
    val beatIdx = floor(time * 2f).toInt()
    heights.forEachIndexed { i, f ->
        val bh = f * h
        val x = i * bw + xShift
        val top = horizonY - bh
        drawRect(color, Offset(x + 1f, top), Size(bw - 2f, bh + h * 0.05f))
        // Antenas y depÃ³sitos de agua en algunos tejados
        if (signs && i % 3 == 0) {
            val ax = x + bw * 0.62f
            drawLine(color, Offset(ax, top), Offset(ax, top - bh * 0.14f), 3f)
            drawCircle(Color(0xFFFF4E8A).copy(alpha = 0.6f + 0.4f * abs(sin(time * 2f + i))), 2.5f, Offset(ax, top - bh * 0.14f))
        }
        if (signs && i % 4 == 2) {
            drawRoundRect(color, Offset(x + bw * 0.22f, top - bh * 0.10f), Size(bw * 0.34f, bh * 0.10f), CornerRadius(4f))
        }
        // Cartel de neÃ³n discreto en algunos edificios cercanos: franja fina junto al borde
        if (signs && (i == 1 || i == 6)) {
            val sx = x + bw * 0.14f
            val sy = top + bh * 0.14f
            val glow = 0.6f + 0.4f * abs(sin(time * 1.3f + i * 2.2f))
            val ncol = if (i == 6) Color(0xFFFF4E8A) else Color(0xFF35D6D6)
            drawRoundRect(ncol.copy(alpha = 0.8f * glow), Offset(sx, sy), Size(bw * 0.16f, bh * 0.34f), CornerRadius(3f))
        }
        val cols = 3; val rows = 7
        for (c in 0 until cols) for (r in 0 until rows) {
            val on = (i * 31 + c * 17 + r * 13 + beatIdx * ((i % 3) + 1)) % 3 == 0
            if (!on) continue
            val wx = x + bw * (0.18f + c * 0.26f)
            val wy = top + bh * (0.10f + r * 0.13f)
            val col = if ((i + r) % 4 == 0) Color(0xFFFFD166) else Color(0xFF35D6C5)
            drawRect(col.copy(alpha = 0.55f), Offset(wx, wy), Size(bw * 0.13f, minOf(bh * 0.045f, w * 0.014f)))
        }
    }
}

private fun DrawScope.drawSpace(accent: Color, time: Float, pulse: Float, camX: Float = 0f) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF02020A), Color(0xFF0B0620), Color(0xFF150A33)))
    // Nebulosas con degradado radial (sin discos concÃ©ntricos duros)
    val neb1 = Offset(w * 0.28f - camX * 3f, h * 0.28f)
    val neb2 = Offset(w * 0.74f - camX * 3f, h * 0.56f)
    val nebR = minOf(w, h) * 0.34f * (1f + pulse * 0.10f)
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.20f), Color.Transparent), neb1, nebR),
        nebR, neb1,
    )
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF7C4DFF).copy(alpha = 0.16f), Color.Transparent), neb2, nebR * 0.85f),
        nebR * 0.85f, neb2,
    )
    val neb3 = Offset(w * 0.62f - camX * 3f, h * 0.20f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFF4081).copy(alpha = 0.11f), Color.Transparent), neb3, nebR * 0.6f),
        nebR * 0.6f, neb3,
    )
    // Estrellas con destello y alguna con cruz de brillo
    for ((i, s) in Stars.withIndex()) {
        val tw = 0.35f + 0.55f * abs(sin(time * 2f + i * 1.37f))
        val r = if (i % 7 == 0) 2.6f else 1.5f
        val c = Offset(s.first * w - camX * 5f, s.second * h)
        drawCircle(Color.White.copy(alpha = tw), r, c)
        if (i % 11 == 0) {
            val sl = r * 3.2f * tw
            drawLine(Color.White.copy(alpha = tw * 0.7f), Offset(c.x - sl, c.y), Offset(c.x + sl, c.y), 1.4f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = tw * 0.7f), Offset(c.x, c.y - sl), Offset(c.x, c.y + sl), 1.4f, StrokeCap.Round)
        }
    }
    // Estrella fugaz: cruza el cielo alto cada pocos segundos
    val shootCycle = time % 9f
    if (shootCycle < 1.1f) {
        val q = shootCycle / 1.1f
        val sx = w * (0.15f + q * 0.55f)
        val sy = h * (0.08f + q * 0.22f)
        val tailLen = minOf(w, h) * 0.14f * sin(q * Math.PI.toFloat())
        val head = Offset(sx, sy)
        val tail = Offset(sx - tailLen * 0.93f, sy - tailLen * 0.37f)
        drawLine(Color.White.copy(alpha = 0.85f * (1f - q)), tail, head, 2.5f, StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = 0.9f * (1f - q)), 2.2f, head)
    }
    // Campo de estrellas que viene hacia el jugador y acelera (radio con curva cuadrÃ¡tica)
    val center = Offset(w * 0.5f - camX * 9f, h * 0.48f)
    val maxR = kotlin.math.sqrt(w * w + h * h) * 0.62f
    drawCircle(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.10f), Color.Transparent), center, minOf(w, h) * 0.30f),
        minOf(w, h) * 0.30f, center,
    )
    for ((i, s) in Stars.withIndex()) {
        val ang = s.first * (2f * Math.PI.toFloat())
        val phase = ((s.second + time * 0.16f) % 1f)
        val rad = phase.pow(2.4f) * maxR
        val px = center.x + cos(ang) * rad
        val py = center.y + sin(ang) * rad
        if (px < -8f || px > w + 8f || py < -8f || py > h + 8f) continue
        val tw = 0.6f + 0.4f * abs(sin(time * 2.5f + i * 1.3f))
        val a = (0.15f + phase * 0.85f) * tw
        val sizePx = 0.8f + phase * 3.0f
        val col = when {
            i % 9 == 0 -> Color(0xFFFFC857)
            i % 5 == 0 -> accent
            else -> Color.White
        }
        // Estela corta hacia el centro cuando la estrella ya viene rÃ¡pido
        if (phase > 0.35f) {
            val tailLen = sizePx * 4f * phase
            drawLine(
                col.copy(alpha = a * 0.55f),
                Offset(px - cos(ang) * tailLen, py - sin(ang) * tailLen),
                Offset(px, py),
                sizePx * 0.7f, StrokeCap.Round,
            )
        }
        drawCircle(col.copy(alpha = a), sizePx, Offset(px, py))
    }
    // Asteroides cercanos que pasan rozando la cámara
    for (k in 0..1) {
        val ph = ((time * 0.28f + k * 0.5f) % 1f)
        val ang = k * 2.4f + 0.7f
        val dist = minOf(w, h) * (0.05f + ph.pow(2f) * 0.95f)
        val cx = center.x + cos(ang) * dist
        val cy = center.y + sin(ang) * dist * 0.82f
        val rr = (3f + ph.pow(2f) * 34f) * (1f + pulse * 0.10f)
        val fadeA = minOf(ph / 0.1f, (1f - ph) / 0.15f).coerceIn(0f, 1f)
        if (fadeA > 0.02f) {
            drawCircle(Color(0xFF5A5E73).copy(alpha = 0.9f * fadeA), rr, Offset(cx, cy))
        }
    }
}

private fun DrawScope.drawDesert(accent: Color, time: Float, pulse: Float) {
    val w = size.width; val h = size.height
    sky(listOf(Color(0xFF2C1A4D), Color(0xFFA83A6B), Color(0xFFFF9E57)))
    val horizonY = h * 0.62f
    val sunC = Offset(w * 0.5f, h * 0.44f)
    val sunR = minOf(w, h) * 0.20f * (1f + pulse * 0.03f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFD29A).copy(alpha = 0.32f), Color.Transparent), sunC, sunR * 1.7f),
        sunR * 1.7f, sunC,
    )
    drawCircle(
        Brush.verticalGradient(listOf(Color(0xFFFFF0B3), Color(0xFFFFB56B)), sunC.y - sunR, sunC.y + sunR),
        sunR, sunC,
    )
    // Mesas lejanas (formas planas de roca) recortadas contra el cielo
    val mesaCol = Color(0xFF8A3A68).copy(alpha = 0.8f)
    drawRoundRect(mesaCol, Offset(w * 0.06f, horizonY - h * 0.075f), Size(w * 0.20f, h * 0.075f), CornerRadius(6f))
    drawRoundRect(mesaCol, Offset(w * 0.76f, horizonY - h * 0.06f), Size(w * 0.16f, h * 0.06f), CornerRadius(6f))
    // PÃ¡jaros lejanos: chevrones finos que aletean despacio
    for (i in 0..2) {
        val bx = w * (0.22f + i * 0.09f) + sin(time * 0.5f + i * 1.8f) * w * 0.01f
        val by = h * (0.14f + i * 0.03f)
        val flap = sin(time * 2.2f + i * 2.1f) * minOf(w, h) * 0.006f
        val bs = minOf(w, h) * 0.012f
        drawLine(Color(0xFF2C1A4D).copy(alpha = 0.7f), Offset(bx - bs, by - flap), Offset(bx, by), 2f, StrokeCap.Round)
        drawLine(Color(0xFF2C1A4D).copy(alpha = 0.7f), Offset(bx, by), Offset(bx + bs, by - flap), 2f, StrokeCap.Round)
    }
    // Suelo de arena hasta el fondo (sin carretera propia: la pista del juego va encima)
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFFE8A468).copy(alpha = 0.95f), Color(0xFF9A4A63), Color(0xFF4E2350)), horizonY, h),
        Offset(0f, horizonY), Size(w, h - horizonY),
    )
    // Dunas suaves en dos capas (curvas BÃ©zier, sin picos dentados)
    smoothRidge(horizonY, listOf(0.05f, 0.10f, 0.06f, 0.11f, 0.07f, 0.10f, 0.05f), Color(0xFF6E2A5E).copy(alpha = 0.92f))
    smoothRidge(horizonY + h * 0.05f, listOf(0.04f, 0.08f, 0.05f, 0.09f, 0.06f, 0.08f, 0.04f, 0.06f), Color(0xFF3E1A4D))
    // Sin cactus ni carretera: solo arena, dunas y la pista del juego encima.
}

/** Cordillera suave: une los puntos con curvas cuadrÃ¡ticas (dunas en vez de dientes). */
private fun DrawScope.smoothRidge(baseY: Float, heights: List<Float>, color: Color) {
    val w = size.width; val h = size.height
    if (heights.size < 2) return
    val step = w / (heights.size - 1)
    val pts = heights.mapIndexed { i, f -> Offset(i * step, baseY - f * h) }
    val p = Path()
    p.moveTo(-step * 0.5f, baseY + 2f)
    p.lineTo(pts.first().x - step * 0.5f, pts.first().y)
    for (i in 0 until pts.size - 1) {
        val midX = (pts[i].x + pts[i + 1].x) / 2f
        val midY = (pts[i].y + pts[i + 1].y) / 2f
        p.quadraticBezierTo(pts[i].x, pts[i].y, midX, midY)
    }
    p.lineTo(pts.last().x + step * 0.5f, pts.last().y)
    p.lineTo(w + step * 0.5f, baseY + 2f)
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawCactus(center: Offset, s: Float) {
    val col = Color(0xFF120A26)
    drawRoundRect(col, Offset(center.x - s * 0.16f, center.y - s), Size(s * 0.32f, s * 1.5f), CornerRadius(s * 0.16f))
    drawRoundRect(col, Offset(center.x - s * 0.55f, center.y - s * 0.45f), Size(s * 0.22f, s * 0.55f), CornerRadius(s * 0.11f))
    drawRoundRect(col, Offset(center.x + s * 0.33f, center.y - s * 0.65f), Size(s * 0.22f, s * 0.65f), CornerRadius(s * 0.11f))
    drawLine(col, Offset(center.x - s * 0.44f, center.y - s * 0.18f), Offset(center.x - s * 0.05f, center.y - s * 0.18f), s * 0.20f, StrokeCap.Round)
    drawLine(col, Offset(center.x + s * 0.44f, center.y - s * 0.38f), Offset(center.x + s * 0.05f, center.y - s * 0.38f), s * 0.20f, StrokeCap.Round)
}


// ---------------------------------------------------------------------------
// Dibujo del juego (Viaje en perspectiva y Corte)
// ---------------------------------------------------------------------------

data class TrackGeom(
    val vanish: Offset,
    val horizonY: Float,
    val laneBottom: List<Offset>,
    val laneHorizon: List<Offset>,
)

fun trackGeom(size: Size): TrackGeom {
    val w = size.width; val h = size.height
    val landscape = w > h
    val horizonY = h * if (landscape) 0.50f else 0.46f
    val vanish = Offset(w * 0.5f, horizonY)
    val bottomFrac = if (landscape) listOf(0.20f, 0.50f, 0.80f) else listOf(0.16f, 0.50f, 0.84f)
    val spread = w * if (landscape) 0.08f else 0.12f
    return TrackGeom(
        vanish = vanish,
        horizonY = horizonY,
        laneBottom = bottomFrac.map { Offset(w * it, h * 0.94f) },
        laneHorizon = listOf(
            Offset(vanish.x - spread, horizonY),
            vanish,
            Offset(vanish.x + spread, horizonY),
        ),
    )
}

fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** Punto de un carril en el avance p (0 en el horizonte, 1 en el jugador), con aceleraciÃ³n perspectiva. */
fun lanePoint(geom: TrackGeom, lane: Int, p: Float): Offset {
    val e = p.coerceIn(0f, 1f).pow(1.7f)
    return lerpOffset(geom.laneHorizon[lane.coerceIn(0, 2)], geom.laneBottom[lane.coerceIn(0, 2)], e)
}

fun DrawScope.drawTrack(
    time: Float,
    accent: Color,
    reduce: Boolean,
    showRings: Boolean,
    beatPhase: Float,
    geom: TrackGeom,
    currentLane: Int = 1,
) {
    val w = size.width
    // Superficie de la pista con degradado vertical: transparente en el horizonte
    // (no tapa el sol ni las montaÃ±as) y oscura cerca del jugador.
    // La superficie se prolonga mÃ¡s allÃ¡ del borde inferior: sin corte visible antes de salir por abajo
    fun extendedBottom(lane: Int): Offset {
        val a = geom.laneHorizon[lane]
        val b = geom.laneBottom[lane]
        return Offset(b.x + (b.x - a.x) * 0.30f, b.y + (b.y - a.y) * 0.30f)
    }
    val ext0 = extendedBottom(0)
    val ext2 = extendedBottom(2)
    val surface = Path().apply {
        moveTo(geom.laneHorizon[0].x, geom.horizonY)
        lineTo(geom.laneHorizon[2].x, geom.horizonY)
        lineTo(ext2.x, ext2.y)
        lineTo(ext0.x, ext0.y)
        close()
    }
    drawPath(
        surface,
        Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
            geom.horizonY, ext2.y,
        ),
    )
    // Sin raÃ­les: no hay lÃ­neas continuas de carril. Solo guiones cortos y tenues
    // que avanzan; el carril actual se intuye por el marcador bajo el personaje.
    if (!reduce) {
        for (lane in 0..2) {
            for (k in 0..2) {
                val p = ((k / 3f) + ((time * 0.16f) % (1f / 3f)) + lane * 0.05f) % 1f
                if (p < 0.05f) continue
                val a = lanePoint(geom, lane, p)
                val b = lanePoint(geom, lane, minOf(p + 0.022f, 1f))
                val isCurrent = lane == currentLane
                val col = accent.copy(alpha = if (isCurrent) 0.12f + p * 0.25f else 0.04f + p * 0.12f)
                drawLine(col, a, b, 1.5f + p * 2f, StrokeCap.Round)
            }
        }
    }
    // Anillo de anticipaciÃ³n pequeÃ±o desde el punto de fuga, en cada beat
    if (showRings && !reduce) {
        val r = (0.03f + beatPhase * 0.16f) * minOf(w, size.height)
        drawCircle(accent.copy(alpha = (1f - beatPhase) * 0.50f), r, geom.vanish, style = Stroke(2f))
    }
}

fun DrawScope.drawAvatar(
    kind: SceneKind, center: Offset, r: Float, accent: Color, time: Float, tilt: Float, duckScale: Float, reduce: Boolean,
    speedBoost: Float = 0f, hitSlow: Float = 0f, portalScale: Float = 1f,
    style: ShipStyle = ShipStyle(),
) {
    withTransform({
        rotate(tilt, center)
        scale(portalScale * (1f - hitSlow * 0.06f), portalScale * duckScale * (1f + hitSlow * 0.04f), center)
    }) {
        // Nave personalizable (Personalizar en Inicio): modelo, alas, estela y cabina.
        // El color lo pone quien llama: paleta de la escena o el color elegido para la nave.
        val lookX = (tilt / 16f).coerceIn(-1f, 1f) * r * 0.14f
        val flick = if (reduce) 0.6f else 0.55f + 0.25f * sin(time * 26f)
        // La estela crece con el avance de la canciÃ³n y se frena al chocar
        val flameBoost = (1f + speedBoost * 0.55f) * (1f - hitSlow * 0.55f)
        val deep = Color(accent.red * 0.30f, accent.green * 0.30f, accent.blue * 0.42f, 1f)
        val darkBody = Color(0xFF070B14)
        val tailY = when (style.model) { 1 -> 0.62f; 2 -> 0.95f; else -> 0.72f }
        // Estela del motor segÃºn la opciÃ³n elegida
        when (style.trail) {
            1 -> { // Haz de neÃ³n largo y fino
                val len = r * (1.15f + flick * 0.5f * flameBoost)
                drawLine(accent.copy(alpha = 0.55f), Offset(center.x, center.y + r * tailY), Offset(center.x, center.y + r * tailY + len), r * 0.20f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f), Offset(center.x, center.y + r * tailY), Offset(center.x, center.y + r * tailY + len * 0.85f), r * 0.07f, StrokeCap.Round)
            }
            2 -> { // Doble chorro lateral
                for (side in listOf(-1f, 1f)) {
                    val tx = center.x + side * r * 0.24f
                    val len = r * (0.35f + flick * 0.4f * flameBoost)
                    val ex = Path().apply {
                        moveTo(tx - r * 0.11f, center.y + r * tailY)
                        lineTo(tx + r * 0.11f, center.y + r * tailY)
                        lineTo(tx, center.y + r * tailY + len)
                        close()
                    }
                    drawPath(ex, accent.copy(alpha = 0.7f))
                }
            }
            else -> { // Llama clÃ¡sica tras la popa
                val thrust = r * (0.45f + flick * 0.55f * flameBoost)
                val exhaust = Path().apply {
                    moveTo(center.x - r * 0.30f, center.y + r * tailY)
                    lineTo(center.x + r * 0.30f, center.y + r * tailY)
                    lineTo(center.x, center.y + r * tailY + thrust)
                    close()
                }
                drawPath(exhaust, accent.copy(alpha = 0.55f))
                val exhaustCore = Path().apply {
                    moveTo(center.x - r * 0.14f, center.y + r * tailY)
                    lineTo(center.x + r * 0.14f, center.y + r * tailY)
                    lineTo(center.x, center.y + r * tailY + thrust * 0.62f)
                    close()
                }
                drawPath(exhaustCore, Color.White.copy(alpha = 0.9f))
            }
        }
        // Alas laterales detrÃ¡s del casco, segÃºn la opciÃ³n elegida
        if (style.wings > 0) {
            val wl = if (style.wings == 2) 0.62f else 0.38f
            for (side in listOf(-1f, 1f)) {
                val wing = Path().apply {
                    moveTo(center.x + side * r * 0.55f, center.y - r * 0.05f)
                    lineTo(center.x + side * r * (0.55f + wl), center.y + r * tailY)
                    lineTo(center.x + side * r * 0.42f, center.y + r * tailY)
                    close()
                }
                drawPath(wing, deep)
                drawLine(
                    accent,
                    Offset(center.x + side * r * 0.55f, center.y - r * 0.05f),
                    Offset(center.x + side * r * (0.55f + wl), center.y + r * tailY),
                    r * 0.08f, StrokeCap.Round,
                )
            }
        }
        when (style.model) {
            1 -> { // Dardo: flecha larga con alas barridas
                val body = Path().apply {
                    moveTo(center.x, center.y - r * 1.38f)
                    lineTo(center.x + r * 0.42f, center.y - r * 0.10f)
                    lineTo(center.x + r * 1.02f, center.y + r * 0.55f)
                    lineTo(center.x + r * 0.34f, center.y + r * 0.30f)
                    lineTo(center.x + r * 0.20f, center.y + r * 0.62f)
                    lineTo(center.x - r * 0.20f, center.y + r * 0.62f)
                    lineTo(center.x - r * 0.34f, center.y + r * 0.30f)
                    lineTo(center.x - r * 1.02f, center.y + r * 0.55f)
                    lineTo(center.x - r * 0.42f, center.y - r * 0.10f)
                    close()
                }
                drawPath(body, Brush.verticalGradient(listOf(deep, darkBody), center.y - r * 1.38f, center.y + r * 0.62f))
                drawPath(body, accent.copy(alpha = 0.45f), style = Stroke(r * 0.20f))
                drawPath(body, accent, style = Stroke(r * 0.09f))
                drawPath(body, Color.White.copy(alpha = 0.85f), style = Stroke(maxOf(1.5f, r * 0.032f)))
                drawLine(accent, Offset(center.x, center.y - r * 1.18f), Offset(center.x, center.y + r * 0.42f), r * 0.11f, StrokeCap.Round)
                for (side in listOf(-1f, 1f)) {
                    drawCircle(Color.White, r * 0.08f, Offset(center.x + side * r * 1.02f, center.y + r * 0.55f))
                }
                if (style.canopy) {
                    val cc = Offset(center.x + lookX * 0.6f, center.y - r * 0.55f)
                    val canopy = Path().apply {
                        moveTo(cc.x, cc.y - r * 0.28f)
                        lineTo(cc.x + r * 0.20f, cc.y)
                        lineTo(cc.x + r * 0.08f, cc.y + r * 0.28f)
                        lineTo(cc.x - r * 0.08f, cc.y + r * 0.28f)
                        lineTo(cc.x - r * 0.20f, cc.y)
                        close()
                    }
                    drawPath(canopy, Color(0xFF0B1B2E))
                    drawPath(canopy, accent, style = Stroke(r * 0.07f))
                }
                drawLine(Color.White, Offset(center.x - r * 0.20f, center.y + r * 0.58f), Offset(center.x + r * 0.20f, center.y + r * 0.58f), r * 0.09f, StrokeCap.Round)
            }
            2 -> { // Disco: identidad circular con nÃºcleo luminoso
                drawCircle(Brush.radialGradient(listOf(deep, darkBody), center, r * 0.98f), r * 0.98f, center)
                drawCircle(accent.copy(alpha = 0.45f), r * 0.98f, center, style = Stroke(r * 0.20f))
                drawCircle(accent, r * 0.98f, center, style = Stroke(r * 0.10f))
                drawCircle(Color.White.copy(alpha = 0.85f), r * 0.98f, center, style = Stroke(maxOf(1.5f, r * 0.035f)))
                drawCircle(accent.copy(alpha = 0.8f), r * 0.62f, center, style = Stroke(r * 0.07f))
                for (k in 0..2) {
                    val a = time * 0.9f + k * (2f * Math.PI.toFloat() / 3f)
                    drawCircle(Color.White, r * 0.08f, Offset(center.x + cos(a) * r * 0.98f, center.y + sin(a) * r * 0.98f))
                }
                if (style.canopy) {
                    drawCircle(Color(0xFF0B1B2E), r * 0.30f, center)
                    drawCircle(accent, r * 0.30f, center, style = Stroke(r * 0.07f))
                }
                drawCircle(Color.White, r * 0.13f, Offset(center.x + lookX, center.y))
            }
            else -> { // Tron: casco angular con la popa mellada en el centro
                val body = Path().apply {
                    moveTo(center.x, center.y - r * 1.18f)
                    lineTo(center.x + r * 0.86f, center.y + r * 0.30f)
                    lineTo(center.x + r * 0.52f, center.y + r * 0.72f)
                    lineTo(center.x, center.y + r * 0.48f)
                    lineTo(center.x - r * 0.52f, center.y + r * 0.72f)
                    lineTo(center.x - r * 0.86f, center.y + r * 0.30f)
                    close()
                }
                drawPath(body, Brush.verticalGradient(listOf(deep, darkBody), center.y - r * 1.18f, center.y + r * 0.72f))
                // Borde de neÃ³n triple: resplandor ancho, lÃ­nea de color y nÃºcleo blanco fino
                drawPath(body, accent.copy(alpha = 0.45f), style = Stroke(r * 0.22f))
                drawPath(body, accent, style = Stroke(r * 0.10f))
                drawPath(body, Color.White.copy(alpha = 0.85f), style = Stroke(maxOf(1.5f, r * 0.035f)))
                // Espina luminosa central y circuitos laterales
                drawLine(accent, Offset(center.x, center.y - r * 0.98f), Offset(center.x, center.y + r * 0.55f), r * 0.13f, StrokeCap.Round)
                for (side in listOf(-1f, 1f)) {
                    drawLine(
                        accent.copy(alpha = 0.85f),
                        Offset(center.x + side * r * 0.34f, center.y - r * 0.55f),
                        Offset(center.x + side * r * 0.70f, center.y + r * 0.42f),
                        r * 0.09f, StrokeCap.Round,
                    )
                    drawCircle(Color.White, r * 0.09f, Offset(center.x + side * r * 0.86f, center.y + r * 0.30f))
                }
                if (style.canopy) {
                    // Cabina oscura en rombo con borde de neÃ³n, adelantada hacia el movimiento
                    val canopyC = Offset(center.x + lookX * 0.6f, center.y - r * 0.42f)
                    val canopy = Path().apply {
                        moveTo(canopyC.x, canopyC.y - r * 0.34f)
                        lineTo(canopyC.x + r * 0.26f, canopyC.y)
                        lineTo(canopyC.x + r * 0.10f, canopyC.y + r * 0.34f)
                        lineTo(canopyC.x - r * 0.10f, canopyC.y + r * 0.34f)
                        lineTo(canopyC.x - r * 0.26f, canopyC.y)
                        close()
                    }
                    drawPath(canopy, Color(0xFF0B1B2E))
                    drawPath(canopy, accent, style = Stroke(r * 0.07f))
                    drawCircle(Color.White.copy(alpha = 0.95f), r * 0.08f, Offset(canopyC.x - r * 0.08f, canopyC.y - r * 0.14f))
                }
                // Barra brillante del motor en la popa
                drawLine(
                    Color.White,
                    Offset(center.x - r * 0.30f, center.y + r * 0.68f),
                    Offset(center.x + r * 0.30f, center.y + r * 0.68f),
                    r * 0.10f, StrokeCap.Round,
                )
            }
        }
    }
}

fun sceneFill(kind: SceneKind): Color = when (kind) {
    SceneKind.SUN -> Color(0xFF2A1450)
    SceneKind.SPACE -> Color(0xFF1B1440)
    SceneKind.NEON -> Color(0xFF050B1E)
    SceneKind.HYPER -> Color(0xFF030712)
    SceneKind.NEBULA -> Color(0xFF0A0618)
    SceneKind.SKYLINE -> Color(0xFF0B0A14)
}

fun DrawScope.roundRectPath(center: Offset, w: Float, h: Float, radius: Float): Path {
    val r = radius.coerceAtMost(w / 2).coerceAtMost(h / 2)
    val left = center.x - w / 2
    val top = center.y - h / 2
    val right = center.x + w / 2
    val bottom = center.y + h / 2
    return Path().apply {
        moveTo(left + r, top)
        lineTo(right - r, top)
        arcTo(androidx.compose.ui.geometry.Rect(right - 2 * r, top, right, top + 2 * r), -90f, 90f, false)
        lineTo(right, bottom - r)
        arcTo(androidx.compose.ui.geometry.Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false)
        lineTo(left + r, bottom)
        arcTo(androidx.compose.ui.geometry.Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false)
        lineTo(left, top + r)
        arcTo(androidx.compose.ui.geometry.Rect(left, top, left + 2 * r, top + 2 * r), 180f, 90f, false)
        close()
    }
}

/** Flecha gruesa rellena (angle 0 = arriba, 180 = abajo) para los pictogramas de obstÃ¡culo. */
fun DrawScope.drawBoldArrow(center: Offset, s: Float, angleDeg: Float, color: Color) {
    withTransform({ rotate(angleDeg, center) }) {
        val p = Path().apply {
            moveTo(center.x, center.y - s * 0.52f)
            lineTo(center.x + s * 0.36f, center.y - s * 0.06f)
            lineTo(center.x + s * 0.14f, center.y - s * 0.06f)
            lineTo(center.x + s * 0.14f, center.y + s * 0.52f)
            lineTo(center.x - s * 0.14f, center.y + s * 0.52f)
            lineTo(center.x - s * 0.14f, center.y - s * 0.06f)
            lineTo(center.x - s * 0.36f, center.y - s * 0.06f)
            close()
        }
        drawPath(p, color)
    }
}

/** ObstÃ¡culos suaves de Viaje: muros de carril, barrera baja (saltar) y barrera alta (agacharse). */
fun DrawScope.drawTravelObstacle(kind: SceneKind, note: GameNote, center: Offset, s: Float, accent: Color) {
    val fill = sceneFill(kind).copy(alpha = 0.94f)
    val strokeW = (s * 0.05f).coerceAtLeast(2f)
    when (note.kind) {
        NoteKind.WALL_LANE -> {
            val w = s * 0.90f; val h = s * 1.42f
            // Sombra en el suelo: ancla el bloque al carril y ayuda a juzgar la distancia.
            drawOval(
                Color.Black.copy(alpha = 0.30f),
                Offset(center.x - w * 0.58f, center.y + h / 2 - s * 0.07f),
                Size(w * 1.16f, s * 0.16f),
            )
            drawRoundRect(fill, Offset(center.x - w / 2, center.y - h / 2), Size(w, h), CornerRadius(s * 0.16f))
            // Bandas de peligro arriba y abajo (rayas diagonales recortadas al bloque)
            val slab = roundRectPath(center, w, h, s * 0.16f)
            clipPath(slab) {
                for (band in 0..1) {
                    val by = if (band == 0) center.y - h / 2 else center.y + h / 2 - s * 0.20f
                    for (i in -2..10) {
                        val x = center.x - w / 2 + i * s * 0.16f
                        drawLine(accent.copy(alpha = 0.85f), Offset(x, by + s * 0.20f), Offset(x + s * 0.16f, by), strokeW * 1.7f, StrokeCap.Round)
                    }
                }
            }
            drawRoundRect(accent, Offset(center.x - w / 2, center.y - h / 2), Size(w, h), CornerRadius(s * 0.16f), style = Stroke(strokeW))
            // X enorme con contorno oscuro: Â«no entres en este carrilÂ», se lee de lejos
            val ix = w * 0.26f
            val iy = h * 0.32f
            val xw = strokeW * 2.4f
            val dark = Color.Black.copy(alpha = 0.45f)
            drawLine(dark, Offset(center.x - ix, center.y - iy), Offset(center.x + ix, center.y + iy), xw * 1.45f, StrokeCap.Round)
            drawLine(dark, Offset(center.x + ix, center.y - iy), Offset(center.x - ix, center.y + iy), xw * 1.45f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.97f), Offset(center.x - ix, center.y - iy), Offset(center.x + ix, center.y + iy), xw, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.97f), Offset(center.x + ix, center.y - iy), Offset(center.x - ix, center.y + iy), xw, StrokeCap.Round)
            // Remaches en las esquinas
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                drawCircle(Color.White.copy(alpha = 0.75f), strokeW * 0.9f, Offset(center.x + sx * (w / 2 - s * 0.12f), center.y + sy * (h / 2 - s * 0.12f)))
            }
        }
        NoteKind.WALL_LOW -> {
            val w = s * 1.85f; val h = s * 0.50f
            val c = Offset(center.x, center.y + s * 0.30f)
            val path = roundRectPath(c, w, h, s * 0.14f)
            drawOval(
                Color.Black.copy(alpha = 0.30f),
                Offset(c.x - w * 0.54f, c.y + h / 2 - s * 0.05f),
                Size(w * 1.08f, s * 0.15f),
            )
            drawPath(path, fill)
            clipPath(path) {
                for (i in -2..8) {
                    val x = c.x - w / 2 + i * s * 0.28f
                    drawLine(accent.copy(alpha = 0.65f), Offset(x, c.y + h / 2), Offset(x + s * 0.35f, c.y - h / 2), strokeW * 1.6f, StrokeCap.Round)
                }
            }
            drawPath(path, accent, style = Stroke(strokeW))
            // Dos flechas hacia arriba en cÃ­rculos: Â«salta aquÃ­Â»
            for (i in -1..1 step 2) {
                val ac = Offset(c.x + i * w * 0.24f, c.y - h / 2 - s * 0.34f)
                drawCircle(accent.copy(alpha = 0.92f), s * 0.21f, ac)
                drawCircle(Color.White.copy(alpha = 0.9f), s * 0.21f, ac, style = Stroke(2f))
                drawBoldArrow(ac, s * 0.26f, 0f, Color.White)
            }

        }
        NoteKind.WALL_HIGH -> {
            val w = s * 2.05f; val h = s * 0.52f
            val c = Offset(center.x, center.y - s * 0.62f)
            val path = roundRectPath(c, w, h, s * 0.14f)
            drawPath(path, fill)
            drawPath(path, accent, style = Stroke(strokeW))
            // Banda de peligro en el borde inferior del panel
            clipPath(path) {
                for (i in -2..12) {
                    val x = c.x - w / 2 + i * s * 0.16f
                    drawLine(accent.copy(alpha = 0.85f), Offset(x, c.y + h / 2), Offset(x + s * 0.16f, c.y + h / 2 - s * 0.18f), strokeW * 1.7f, StrokeCap.Round)
                }
            }
            drawPath(path, accent, style = Stroke(strokeW))
            // Dos flechas hacia abajo en cÃ­rculos: Â«agÃ¡chate aquÃ­Â»
            for (i in listOf(-0.22f, 0.22f)) {
                val ac = Offset(c.x + i * w, c.y + h / 2 + s * 0.36f)
                drawCircle(accent.copy(alpha = 0.92f), s * 0.21f, ac)
                drawCircle(Color.White.copy(alpha = 0.9f), s * 0.21f, ac, style = Stroke(2f))
                drawBoldArrow(ac, s * 0.26f, 180f, Color.White)
            }
        }
        else -> Unit
    }
}

/** Orbe recogible (y escudo especial con hexÃ¡gono dorado girando). */
fun DrawScope.drawOrb(kind: SceneKind, center: Offset, r: Float, accent: Color, time: Float, shield: Boolean) {
    drawCircle(accent.copy(alpha = 0.18f), r * 1.5f, center)
    // Anillo pulsante que late con el tiempo: Â«cÃ³gemeÂ»
    val pulseR = r * (1.45f + 0.22f * sin(time * 6f))
    drawCircle(accent.copy(alpha = 0.45f), pulseR, center, style = Stroke(2.5f))
    drawCircle(accent.copy(alpha = 0.20f), pulseR * 1.25f, center, style = Stroke(4f))
    if (shield) {
        withTransform({ rotate((time * 36f) % 360f, center) }) {
            val hex = Path()
            for (i in 0..5) {
                val a = i * (Math.PI / 3f).toFloat() - Math.PI.toFloat() / 2f
                val x = center.x + cos(a) * r * 1.55f
                val y = center.y + sin(a) * r * 1.55f
                if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
            }
            hex.close()
            drawPath(hex, Color(0xFFFFC857), style = Stroke(3f))
        }
    }
    // Recogible Ãºnico en todas las escenas: anillo grueso con nÃºcleo blanco y
    // un destello en cruz. AsÃ­ se distingue del avatar (nave/burbuja) a primera vista.
    val ringCol = accent
    drawCircle(ringCol.copy(alpha = 0.16f), r, center)
    drawCircle(ringCol, r, center, style = Stroke(r * 0.40f))
    drawCircle(Color.White, r * 0.40f, center)
    drawCircle(Color.White.copy(alpha = 0.95f), r * 0.15f, Offset(center.x - r * 0.34f, center.y - r * 0.38f))
    val sparkC = Offset(center.x + r * 0.85f, center.y - r * 0.85f)
    val sr = r * 0.38f
    val spark = Path().apply {
        moveTo(sparkC.x, sparkC.y - sr)
        lineTo(sparkC.x + sr * 0.22f, sparkC.y - sr * 0.22f)
        lineTo(sparkC.x + sr, sparkC.y)
        lineTo(sparkC.x + sr * 0.22f, sparkC.y + sr * 0.22f)
        lineTo(sparkC.x, sparkC.y + sr)
        lineTo(sparkC.x - sr * 0.22f, sparkC.y + sr * 0.22f)
        lineTo(sparkC.x - sr, sparkC.y)
        lineTo(sparkC.x - sr * 0.22f, sparkC.y - sr * 0.22f)
        close()
    }
    drawPath(spark, Color.White.copy(alpha = 0.92f))
}

/** Color de cada power-up (paleta propia, sin tocar el color de la interfaz). */
fun powerColor(kind: NoteKind): Color = when (kind) {
    NoteKind.POWER_MAGNET -> Color(0xFFB388FF)
    NoteKind.POWER_BOOST -> Color(0xFFFFC857)
    NoteKind.POWER_GHOST -> Color(0xFFE0F7FA)
    NoteKind.POWER_SLOW -> Color(0xFF40A9FF)
    else -> Color.White
}

/**
 * Power-up recogible: insignia oscura con anillo de neÃ³n y glifo blanco â€”
 * imÃ¡n (atrae orbes), estrella (puntos x2), fantasma (atraviesa muros) y reloj (cÃ¡mara lenta).
 */
fun DrawScope.drawPowerUp(center: Offset, r: Float, kind: NoteKind, time: Float, grey: Boolean = false) {
    val col = if (grey) Color.Gray else powerColor(kind)
    drawCircle(col.copy(alpha = 0.18f), r * 1.55f, center)
    val pulseR = r * (1.30f + 0.16f * sin(time * 6f))
    drawCircle(col.copy(alpha = 0.4f), pulseR, center, style = Stroke(2.5f))
    drawCircle(Color(0xFF0B0F1E).copy(alpha = 0.92f), r, center)
    drawCircle(col, r, center, style = Stroke(r * 0.16f))
    drawCircle(Color.White.copy(alpha = 0.85f), r, center, style = Stroke(maxOf(1.2f, r * 0.035f)))
    val glyph = if (grey) Color.Gray else Color.White
    when (kind) {
        NoteKind.POWER_MAGNET -> {
            // Herradura: arco superior grueso con dos patas
            drawArc(
                glyph, 180f, 180f, false,
                Offset(center.x - r * 0.48f, center.y - r * 0.48f), Size(r * 0.96f, r * 0.96f),
                style = Stroke(r * 0.30f, cap = StrokeCap.Round),
            )
            for (side in listOf(-1f, 1f)) {
                drawRoundRect(glyph, Offset(center.x + side * r * 0.48f - r * 0.15f, center.y + r * 0.05f), Size(r * 0.30f, r * 0.38f), CornerRadius(r * 0.06f))
            }
        }
        NoteKind.POWER_BOOST -> {
            // Estrella de cuatro puntas
            val sr = r * 0.58f
            val star = Path().apply {
                moveTo(center.x, center.y - sr)
                quadraticBezierTo(center.x + sr * 0.16f, center.y - sr * 0.16f, center.x + sr, center.y)
                quadraticBezierTo(center.x + sr * 0.16f, center.y + sr * 0.16f, center.x, center.y + sr)
                quadraticBezierTo(center.x - sr * 0.16f, center.y + sr * 0.16f, center.x - sr, center.y)
                quadraticBezierTo(center.x - sr * 0.16f, center.y - sr * 0.16f, center.x, center.y - sr)
                close()
            }
            drawPath(star, glyph)
        }
        NoteKind.POWER_GHOST -> {
            // Fantasma: cÃºpula con la base ondulada y dos ojos
            val gr = r * 0.52f
            val ghost = Path().apply {
                moveTo(center.x - gr, center.y + gr * 0.75f)
                lineTo(center.x - gr, center.y)
                quadraticBezierTo(center.x - gr, center.y - gr * 1.05f, center.x, center.y - gr * 1.05f)
                quadraticBezierTo(center.x + gr, center.y - gr * 1.05f, center.x + gr, center.y)
                lineTo(center.x + gr, center.y + gr * 0.75f)
                lineTo(center.x + gr * 0.55f, center.y + gr * 0.40f)
                lineTo(center.x + gr * 0.20f, center.y + gr * 0.75f)
                lineTo(center.x - gr * 0.20f, center.y + gr * 0.40f)
                lineTo(center.x - gr * 0.55f, center.y + gr * 0.75f)
                close()
            }
            drawPath(ghost, glyph)
            drawCircle(Color(0xFF0B0F1E), r * 0.09f, Offset(center.x - r * 0.18f, center.y - r * 0.05f))
            drawCircle(Color(0xFF0B0F1E), r * 0.09f, Offset(center.x + r * 0.18f, center.y - r * 0.05f))
        }
        NoteKind.POWER_SLOW -> {
            // Reloj: manos a las 12 y a las 4
            drawLine(glyph, center, Offset(center.x, center.y - r * 0.52f), r * 0.13f, StrokeCap.Round)
            drawLine(glyph, center, Offset(center.x + r * 0.36f, center.y + r * 0.26f), r * 0.13f, StrokeCap.Round)
            drawCircle(glyph, r * 0.10f, center)
        }
        else -> drawCircle(glyph, r * 0.4f, center)
    }
}

/**
 * Portal final espectacular: halo, ondas expansivas, 26 estelas que entran
 * acelerando, tres anillos contrarrotantes con borde cromÃ¡tico, brazos en
 * espiral, nÃºcleo pulsante y destello al completarse el cruce (q = 0..1).
 */
fun DrawScope.drawPortal(center: Offset, radius: Float, q: Float, color: Color, time: Float, cover: androidx.compose.ui.graphics.ImageBitmap? = null) {
    val qq = q.coerceIn(0f, 1f)
    if (radius <= 0f || qq <= 0f) return
    // Segundo color girando el tono +60Â° (borde cromÃ¡tico de la grieta)
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (color.red * 255f).toInt().coerceIn(0, 255),
        (color.green * 255f).toInt().coerceIn(0, 255),
        (color.blue * 255f).toInt().coerceIn(0, 255),
        hsv,
    )
    hsv[0] = (hsv[0] + 60f) % 360f
    val color2 = Color(android.graphics.Color.HSVToColor(hsv))
    // Halo exterior ancho
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.28f * qq), Color.Transparent), center, radius * 2.6f),
        radius * 2.6f, center,
    )
    // Ondas que se expanden y se desvanecen
    for (w in 0..1) {
        val wf = (time * 0.55f + w * 0.5f) % 1f
        val wr = radius * (0.35f + wf * 1.5f)
        drawCircle(color.copy(alpha = (1f - wf) * 0.45f * qq), wr, center, style = Stroke(radius * 0.025f))
    }
    // Estelas que entran hacia el centro cada vez mÃ¡s rÃ¡pido
    for (k in 0..25) {
        val a = time * 1.7f + k * (2f * Math.PI.toFloat() / 26f)
        val cyc = (time * 0.85f + k * 0.137f) % 1f
        val rNow = radius * (1.95f - cyc * cyc * 1.6f)
        val tail = radius * (0.10f + cyc * 0.35f)
        val px = center.x + cos(a) * rNow
        val py = center.y + sin(a) * rNow
        drawLine(
            (if (k % 3 == 0) color2 else color).copy(alpha = (0.25f + cyc * 0.6f) * qq),
            Offset(px + cos(a) * tail, py + sin(a) * tail),
            Offset(px, py),
            radius * 0.028f, StrokeCap.Round,
        )
    }
    // Tres anillos contrarrotantes (grueso â†’ fino, color â†’ complementario â†’ color)
    val rot = (time * 150f) % 360f
    val rings = listOf(
        Triple(1.0f, rot, 3),
        Triple(0.78f, -rot * 1.4f, 4),
        Triple(0.55f, rot * 2.1f, 5),
    )
    rings.forEachIndexed { idx, (rf, r0, segs) ->
        val colR = if (idx == 1) color2 else color
        for (seg in 0 until segs) {
            drawArc(
                colR.copy(alpha = (0.85f - idx * 0.18f) * qq), r0 + seg * (360f / segs), 55f, false,
                Offset(center.x - radius * rf, center.y - radius * rf), Size(radius * rf * 2f, radius * rf * 2f),
                style = Stroke(radius * (0.07f - idx * 0.012f), cap = StrokeCap.Round),
            )
        }
    }
    // Brazos en espiral
    for (arm in 0..2) {
        val a0 = rot * 0.6f + arm * 120f
        drawArc(
            Color.White.copy(alpha = 0.5f * qq), a0, 150f, false,
            Offset(center.x - radius * 0.86f, center.y - radius * 0.86f), Size(radius * 1.72f, radius * 1.72f),
            style = Stroke(radius * 0.05f, cap = StrokeCap.Round),
        )
    }
    // NÃºcleo luminoso pulsante (mÃ¡s suave si hay vinilo encima)
    val coreK = if (cover != null) 0.35f else 1f
    val pulseC = 1f + sin(time * 9f) * 0.06f
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.95f * qq * coreK * (1f - qq * 0.85f)), color.copy(alpha = 0.55f * qq * coreK), Color.Transparent),
            center, radius * 0.72f * pulseC,
        ),
        radius * 0.72f * pulseC, center,
    )
    // Vinilo: la carÃ¡tula gira recortada en cÃ­rculo en el centro, como un disco
    if (cover != null) {
        val vr = radius * 0.52f
        val bmp = cover.asAndroidBitmap()
        if (bmp.width > 0 && bmp.height > 0) {
            val canvas = drawContext.canvas.nativeCanvas
            val paint = android.graphics.Paint().apply { alpha = (qq * 255f).toInt().coerceIn(0, 255) }
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addCircle(center.x, center.y, vr, android.graphics.Path.Direction.CW) })
            canvas.translate(center.x, center.y)
            canvas.rotate(time * 140f)
            val side = vr * 2f
            val sc = maxOf(side / bmp.width, side / bmp.height)
            val dw = bmp.width * sc
            val dh = bmp.height * sc
            canvas.drawBitmap(bmp, null, android.graphics.RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), paint)
            canvas.restore()
            drawCircle(Color.White.copy(alpha = 0.55f * qq), vr, center, style = Stroke(radius * 0.018f))
            drawCircle(Color.Black.copy(alpha = 0.55f * qq), radius * 0.035f, center)
        }
    }
    // Fundido a negro al completar el cruce
    if (qq > 0.8f) {
        drawCircle(Color.Black.copy(alpha = (qq - 0.8f) * 2.4f), radius * 1.2f, center)
    }
}

/** Bloque de Corte con su flecha de direcciÃ³n. dir: 0 arriba, 1 derecha, 2 abajo, 3 izquierda. */
fun DrawScope.drawBlock(center: Offset, s: Float, dir: Int, accent: Color, special: Boolean, alpha: Float = 1f) {
    val fill = if (special) Color(0xFFFFC857) else accent
    drawCircle(fill.copy(alpha = (if (special) 0.35f else 0.22f) * alpha), s * 0.78f, center)
    val half = s / 2f
    val rectPath = roundRectPath(center, s, s, s * 0.20f)
    drawPath(rectPath, fill.copy(alpha = alpha))
    drawPath(rectPath, Color.White.copy(alpha = 0.85f * alpha), style = Stroke(3f))
    drawRoundRect(
        Color.White.copy(alpha = 0.30f * alpha),
        Offset(center.x - half * 0.68f, center.y - half * 0.68f),
        Size(s * 0.68f, s * 0.68f),
        CornerRadius(s * 0.14f),
        style = Stroke(2f),
    )
    val angle = when (dir) { 1 -> 90f; 2 -> 180f; 3 -> 270f; else -> 0f }
    withTransform({ rotate(angle, center) }) {
        val arrow = Path().apply {
            moveTo(center.x, center.y - s * 0.34f)
            lineTo(center.x + s * 0.20f, center.y - s * 0.06f)
            lineTo(center.x + s * 0.08f, center.y - s * 0.06f)
            lineTo(center.x + s * 0.08f, center.y + s * 0.32f)
            lineTo(center.x - s * 0.08f, center.y + s * 0.32f)
            lineTo(center.x - s * 0.08f, center.y - s * 0.06f)
            lineTo(center.x - s * 0.20f, center.y - s * 0.06f)
            close()
        }
        drawPath(arrow, Color.White.copy(alpha = alpha))
    }
    if (special) {
        val ringR = s * 0.72f
        drawCircle(Color(0xFFFFC857).copy(alpha = 0.85f * alpha), ringR, center, style = Stroke(2.5f))
        for (k in 0..3) {
            val a = k * Math.PI.toFloat() / 2f + 0.4f
            drawCircle(Color.White.copy(alpha = alpha), s * 0.045f, Offset(center.x + cos(a) * ringR, center.y + sin(a) * ringR))
        }
    }
}

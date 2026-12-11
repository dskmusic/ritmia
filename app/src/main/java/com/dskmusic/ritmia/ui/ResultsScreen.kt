package com.dskmusic.ritmia.ui

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.blur
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.game.GameMode
import com.dskmusic.ritmia.game.GameResult
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
private fun resultsBlur(): Modifier = Modifier.blur(14.dp)

/**
 * Una pieza de la celebración. Las velocidades van en fracción del alto o ancho
 * de la pantalla por segundo, para que la caída sea igual en cualquier móvil.
 */
private data class Confetto(
    val delay: Float,
    val dxF: Float,
    val vxF: Float,
    val vyF: Float,
    val life: Float,
    val rot: Float,
    val sizeF: Float,
    val color: Color,
)

fun gradeColor(grade: Int): Color = when (grade) {
    10 -> Color(0xFFFFC857)
    9 -> Color(0xFF2EE6A8)
    8 -> Color(0xFF40A9FF)
    7 -> Color(0xFFB388FF)
    6 -> Color(0xFFFF9E57)
    else -> Color(0xFFFF5252)
}

/** Las marcas antiguas se guardaron con letras; al mostrarlas se convierten a número de 0 a 10. */
fun gradeDisplay(stored: String): String = when (stored) {
    "S" -> "10"
    "A" -> "8"
    "B" -> "6"
    "C" -> "4"
    "D" -> "2"
    else -> stored
}

/**
 * Tarjeta de resultado para compartir o guardar: nombre de la app arriba,
 * disco con la carátula y la nota en el centro, datos debajo y la atribución al pie.
 */
private fun buildResultCard(
    es: Boolean,
    title: String,
    subtitle: String,
    grade: Int,
    gradeArgb: Int,
    score: Int,
    accuracyPct: Float,
    comboMax: Int,
    isRecord: Boolean,
    cover: androidx.compose.ui.graphics.ImageBitmap?,
): Bitmap {
    val w = 1080
    val h = 1600
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = AndroidCanvas(bmp)
    val cx = w / 2f
    val discCy = 640f
    val discR = 295f

    fun paint(size: Float, color: Int, bold: Boolean = false, spacing: Float = 0f): Paint = Paint().apply {
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        this.color = color
        textSize = size
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif-light", Typeface.NORMAL)
        letterSpacing = spacing
    }

    // Fondo oscuro con resplandor del color de la nota tras el disco.
    val bg = Paint().apply {
        shader = android.graphics.LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xFF0D1424.toInt(), 0xFF05070D.toInt()), null, android.graphics.Shader.TileMode.CLAMP,
        )
    }
    cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
    val glow = Paint().apply {
        shader = android.graphics.RadialGradient(
            cx, discCy, discR * 1.9f,
            intArrayOf((gradeArgb and 0x00FFFFFF) or (110 shl 24), 0x00000000), null, android.graphics.Shader.TileMode.CLAMP,
        )
    }
    cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glow)

    // Nombre de la app arriba.
    cv.drawText("RITMIA BY DSK", cx, 118f, paint(46f, 0xE6FFFFFF.toInt(), spacing = 0.35f))
    val linePaint = Paint().apply { color = (gradeArgb and 0x00FFFFFF) or (140 shl 24) }
    cv.drawRect(cx - 90f, 142f, cx + 90f, 148f, linePaint)

    // Disco: carátula recortada en círculo (o fondo del color de la nota si no hay).
    cv.save()
    val clip = android.graphics.Path().apply { addCircle(cx, discCy, discR, android.graphics.Path.Direction.CW) }
    cv.clipPath(clip)
    if (cover != null) {
        cv.drawBitmap(cover.asAndroidBitmap(), null, RectF(cx - discR, discCy - discR, cx + discR, discCy + discR), Paint().apply { isAntiAlias = true })
        cv.drawCircle(cx, discCy, discR, Paint().apply { color = 0x59000000 })
    } else {
        cv.drawCircle(cx, discCy, discR, Paint().apply { color = (gradeArgb and 0x00FFFFFF) or (90 shl 24) })
    }
    cv.restore()
    // Centro tipo vinilo.
    cv.drawCircle(cx, discCy, discR - 90f, Paint().apply { color = 0x26000000 })
    cv.drawCircle(cx, discCy, 16f, Paint().apply { color = 0xCC05070D.toInt() })
    // Aros del color de la nota.
    cv.drawCircle(cx, discCy, discR, Paint().apply {
        isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = 14f; color = gradeArgb
    })
    cv.drawCircle(cx, discCy, discR + 22f, Paint().apply {
        isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x66FFFFFF
    })

    // Nota sobre el disco.
    cv.drawText(grade.toString(), cx, discCy + 28f, paint(200f, gradeArgb, bold = true))
    cv.drawText("/10", cx, discCy + 104f, paint(58f, (gradeArgb and 0x00FFFFFF) or (220 shl 24), bold = true))

    // Canción y datos.
    val titlePaint = paint(56f, 0xFFFFFFFF.toInt())
    var titleSize = 56f
    while (titlePaint.measureText(title.ifBlank { " " }) > 920f && titleSize > 26f) {
        titleSize -= 4f
        titlePaint.textSize = titleSize
    }
    cv.drawText(title, cx, 1064f, titlePaint)
    cv.drawText(subtitle, cx, 1126f, paint(37f, 0xB3FFFFFF.toInt()))
    val stats1 = "${if (es) "Puntos" else "Score"} $score   ·   ${if (es) "Precisión" else "Accuracy"} %.0f%%".format(accuracyPct)
    cv.drawText(stats1, cx, 1232f, paint(45f, 0xE6FFFFFF.toInt()))
    val stats2 = (if (isRecord) "${if (es) "Nuevo récord" else "New record"}   ·   " else "") +
        "${if (es) "Combo máximo" else "Max combo"} $comboMax"
    cv.drawText(stats2, cx, 1300f, paint(40f, 0xD9FFFFFF.toInt()))

    // Atribución al pie.
    cv.drawText("Hecho con ❤️ por DSK", cx, 1524f, paint(35f, 0x99FFFFFF.toInt(), spacing = 0.08f))
    return bmp
}

/** Resultados épicos: escenario difuminado de fondo, nota gigante que entra con muelle y puntos contando. */
@Composable
fun ResultsScreen(
    result: GameResult,
    currentRequest: PlayRequest,
    onRepeat: (PlayRequest) -> Unit,
    onNext: (PlayRequest) -> Unit,
    onPrepare: () -> Unit,
    onLibrary: () -> Unit,
) {
    val song = RitmiaApp.store.get(result.songId)
    val sceneKind = SceneKind.fromIndex(result.scene)
    val gColor = gradeColor(result.grade())
    val nextReq = currentRequest.next()
    var countdown by remember(result.songId, result.score) {
        mutableIntStateOf(if (nextReq != null && result.completed && !result.preview) 5 else 0)
    }
    LaunchedEffect(countdown, nextReq) {
        if (nextReq == null || !result.completed || result.preview) return@LaunchedEffect
        if (countdown <= 0) {
            onNext(nextReq)
        } else {
            delay(1000)
            countdown--
        }
    }
    val gradeAnim = remember(result.songId, result.score) { Animatable(0.3f) }
    val scoreAnim = remember(result.songId, result.score) { Animatable(0f) }
    // Entrada desde negro: nada de fogonazo al cortar desde el juego
    val fadeIn = remember(result.songId, result.score) { Animatable(0f) }
    LaunchedEffect(result.songId, result.score) {
        fadeIn.animateTo(1f, tween(450))
    }
    LaunchedEffect(result.songId, result.score) {
        gradeAnim.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 180f))
    }
    LaunchedEffect(result.songId, result.score) {
        scoreAnim.animateTo(result.score.toFloat(), tween(1300, easing = FastOutSlowInEasing))
    }
    // Celebración para notas de 8 o más y récords: confeti y anillos desde el círculo de la nota
    val celebrate = (result.grade() >= 8 || result.isRecord) && !RitmiaApp.prefs.reduceEffects
    var gradeCenter by remember(result.songId, result.score) { mutableStateOf(Offset.Zero) }
    val celebAnim = remember(result.songId, result.score) { Animatable(0f) }
    LaunchedEffect(result.songId, result.score) {
        if (celebrate) celebAnim.animateTo(1f, tween(4000, easing = LinearEasing))
    }
    val confetti = remember(celebrate, result.isRecord) {
        if (!celebrate) {
            emptyList()
        } else {
            val r = kotlin.random.Random(2024)
            val cols = listOf(
                Color(0xFFFFD166), Color(0xFFEF476F), Color(0xFF06D6A0),
                Color(0xFF4FC3F7), Color(0xFFB388FF), Color.White,
            )
            List(if (result.isRecord) 130 else 85) {
                Confetto(
                    delay = r.nextFloat() * 0.8f,
                    dxF = r.nextFloat() * 2f - 1f,
                    vxF = (r.nextFloat() * 2f - 1f) * 0.16f,
                    vyF = -(0.10f + r.nextFloat() * 0.16f),
                    life = 2.4f + r.nextFloat() * 0.7f,
                    rot = (r.nextFloat() * 2f - 1f) * 420f,
                    sizeF = 0.012f + r.nextFloat() * 0.010f,
                    color = cols[r.nextInt(cols.size)],
                )
            }
        }
    }
    val total = result.perfect + result.good + result.miss
    val accuracy = if (total > 0) (result.perfect + result.good * 0.7f) / total * 100f else 0f
    // La carátula gira como un disco de fondo en el círculo de la nota, igual que el vinilo del portal.
    val coverBmp = remember(result.songId) {
        runCatching {
            val f = song?.let { RitmiaApp.store.coverFile(it) } ?: return@runCatching null
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }
    val discAngle = remember(result.songId, result.score) { Animatable(0f) }
    LaunchedEffect(result.songId, result.score, coverBmp, RitmiaApp.prefs.reduceEffects) {
        if (coverBmp == null || RitmiaApp.prefs.reduceEffects) return@LaunchedEffect
        while (true) {
            discAngle.animateTo(360f, tween(2600, easing = LinearEasing))
            discAngle.snapTo(0f)
        }
    }

    val ctx = LocalContext.current
    val esNow = isEs()
    val cardSubtitle = listOf(
        when (result.difficulty) {
            com.dskmusic.ritmia.game.Difficulty.SUAVE -> txt("Suave", "Gentle")
            com.dskmusic.ritmia.game.Difficulty.NORMAL -> txt("Normal", "Normal")
            com.dskmusic.ritmia.game.Difficulty.INTENSA -> txt("Intensa", "Intense")
        },
        sceneName(sceneKind),
    ).joinToString(" · ")
    val shareTitle = txt("Compartir resultado", "Share result")
    fun resultCardBitmap() = buildResultCard(
        es = esNow,
        title = song?.title ?: "",
        subtitle = cardSubtitle,
        grade = result.grade(),
        gradeArgb = gColor.toArgb(),
        score = result.score,
        accuracyPct = accuracy,
        comboMax = result.comboMax,
        isRecord = result.isRecord && !result.preview,
        cover = coverBmp,
    )

    fun shareResultCard() {
        runCatching {
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            val f = File(dir, "ritmia-resultado-${System.currentTimeMillis()}.png")
            val bmp = resultCardBitmap()
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(intent, shareTitle))
        }.onFailure { NoticeBus.show("No se pudo compartir", "Could not share", ok = false, toast = true) }
    }

    fun saveResultCard() {
        runCatching {
            val bmp = resultCardBitmap()
            val name = "ritmia-${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ritmia")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("nouri")
                ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("noout")
            } else {
                val dir = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "Ritmia").apply { mkdirs() }
                File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            bmp.recycle()
            NoticeBus.show("Guardado en Pictures/Ritmia", "Saved to Pictures/Ritmia", toast = true)
        }.onFailure { NoticeBus.show("No se pudo guardar", "Could not save", ok = false, toast = true) }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .graphicsLayer { alpha = fadeIn.value },
    ) {
        SceneCanvas(sceneKind, sceneBaseColor(sceneKind), Modifier.fillMaxSize().then(resultsBlur()))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.75f)),
                ),
            ),
        )
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            TopBar("", onBack = onLibrary)
            Column(
                Modifier.weight(1f).fillMaxWidth().hintedScroll().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Nota gigante con resplandor, entra con muelle
                Box(
                    Modifier.size(140.dp).onGloballyPositioned { coords ->
                        gradeCenter = Offset(
                            coords.positionInRoot().x + coords.size.width / 2f,
                            coords.positionInRoot().y + coords.size.height / 2f,
                        )
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(132.dp).clip(CircleShape)
                            .border(1.5.dp, gColor.copy(alpha = 0.35f), CircleShape),
                    )
                    Box(
                        Modifier.size(118.dp).clip(CircleShape)
                            .background(gColor.copy(alpha = 0.14f))
                            .border(3.dp, gColor, CircleShape)
                            .graphicsLayer {
                                scaleX = gradeAnim.value
                                scaleY = gradeAnim.value
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverBmp != null) {
                            Canvas(Modifier.fillMaxSize()) {
                                val d = size.minDimension
                                val c = Offset(size.width / 2f, size.height / 2f)
                                withTransform({ rotate(discAngle.value, c) }) {
                                    drawImage(
                                        coverBmp,
                                        dstOffset = IntOffset((c.x - d / 2f).toInt(), (c.y - d / 2f).toInt()),
                                        dstSize = IntSize(d.toInt(), d.toInt()),
                                        alpha = 0.6f,
                                    )
                                }
                                drawCircle(Color.Black.copy(alpha = 0.32f), radius = d / 2f, center = c)
                                drawCircle(gColor, radius = d / 2f - 1.5.dp.toPx(), center = c, style = Stroke(3.dp.toPx()))
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.graphicsLayer {
                                scaleX = gradeAnim.value
                                scaleY = gradeAnim.value
                            },
                        ) {
                            Text(
                                result.grade().toString(),
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Light,
                                color = gColor,
                            )
                            Text(
                                "/10",
                                style = MaterialTheme.typography.labelMedium,
                                color = gColor.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
                if (result.isRecord) {
                    Spacer(Modifier.height(10.dp))
                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFC857).copy(alpha = 0.25f)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, null, Modifier.size(17.dp), tint = Color(0xFFFFC857))
                            Text(
                                " " + if (result.preview) {
                                    txt("Vista previa · no guardado", "Preview · not saved")
                                } else {
                                    txt("Nuevo récord", "New record")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFFFC857),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    song?.title ?: "",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Light,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    listOf(
                        when (result.difficulty) {
                            com.dskmusic.ritmia.game.Difficulty.SUAVE -> txt("Suave", "Gentle")
                            com.dskmusic.ritmia.game.Difficulty.NORMAL -> txt("Normal", "Normal")
                            com.dskmusic.ritmia.game.Difficulty.INTENSA -> txt("Intensa", "Intense")
                        },
                        sceneName(sceneKind),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                )
                if (!result.completed) {
                    Text(
                        txt("La energía llegó a cero y la partida terminó antes.", "Energy reached zero and the run ended early."),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFF8A80),
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(14.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatRow(txt("Puntos", "Score"), scoreAnim.value.toInt().toString(), big = true)
                        StatRow(txt("Precisión", "Accuracy"), "%.0f%%".format(accuracy))
                        StatRow(txt("Combo máximo", "Max combo"), result.comboMax.toString())
                        StatRow(txt("Perfectas", "Perfect"), result.perfect.toString())
                        StatRow(txt("Buenas", "Good"), result.good.toString())
                        StatRow(txt("Fallos", "Misses"), result.miss.toString())
                    }
                }
            }
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { onRepeat(currentRequest) }, Modifier.fillMaxWidth().height(54.dp)) {
                    Icon(Icons.Default.Refresh, null, Modifier.padding(end = 8.dp))
                    Text(txt("Repetir", "Play again"))
                }
                if (nextReq != null) {
                    Button(onClick = { onNext(nextReq) }, Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Default.SkipNext, null, Modifier.padding(end = 8.dp))
                        Text(txt("Siguiente canción", "Next song") + if (countdown > 0) " ($countdown)" else "")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { shareResultCard() }, Modifier.weight(1f).height(50.dp)) {
                        Icon(Icons.Default.Share, null, Modifier.padding(end = 8.dp))
                        Text(txt("Compartir", "Share"))
                    }
                    OutlinedButton(onClick = { saveResultCard() }, Modifier.weight(1f).height(50.dp)) {
                        Icon(Icons.Default.Download, null, Modifier.padding(end = 8.dp))
                        Text(txt("Guardar", "Save"))
                    }
                }
                OutlinedButton(onClick = onPrepare, Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(Icons.Default.Settings, null, Modifier.padding(end = 8.dp))
                    Text(txt("Cambiar preparación", "Change setup"))
                }
                TextButton(onClick = onLibrary, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.LibraryMusic, null, Modifier.padding(end = 8.dp))
                    Text(txt("Mis canciones", "My songs"))
                }
            }
        }
        // Celebración: anillos y confeti que nacen en el círculo de la nota (más si hay récord)
        if (celebrate) {
            Canvas(Modifier.fillMaxSize()) {
                val t = celebAnim.value * 4.0f
                val cx = size.width / 2f
                val cy = if (gradeCenter.y > 0f) gradeCenter.y else size.height * 0.3f
                val ringAlpha = if (result.isRecord) 0.65f else 0.45f
                for (ring in 0..2) {
                    val rt = t - ring * 0.28f
                    if (rt in 0f..1.1f) {
                        val f = rt / 1.1f
                        drawCircle(gColor.copy(alpha = (1f - f) * ringAlpha), 24f + f * 180f, Offset(cx, cy), style = Stroke(2.5f))
                    }
                }
                for (p in confetti) {
                    val lt = t - p.delay
                    if (lt < 0f || lt > p.life) continue
                    val x = cx + p.dxF * size.width * 0.22f + p.vxF * size.width * lt
                    // Gravedad en fracción del alto: cada pieza termina de caer fuera de pantalla
                    val y = cy + p.vyF * size.height * lt + 0.21f * size.height * lt * lt
                    if (y > size.height + 30f) continue
                    val fadeStart = p.life - 0.45f
                    val alpha = (if (lt > fadeStart) 1f - (lt - fadeStart) / 0.45f else 1f) * 0.95f
                    val w = p.sizeF * size.width
                    withTransform({ rotate(p.rot * lt, Offset(x, y)) }) {
                        drawRect(p.color.copy(alpha = alpha), Offset(x - w / 2f, y - w * 0.3f), Size(w, w * 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, big: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.65f))
        Text(
            value,
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Light,
            color = Color.White,
        )
    }
}

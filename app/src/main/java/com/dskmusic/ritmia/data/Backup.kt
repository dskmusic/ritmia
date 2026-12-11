package com.dskmusic.ritmia.data

import android.content.Context
import com.dskmusic.ritmia.BuildConfig
import com.dskmusic.ritmia.RitmiaApp
import com.dskmusic.ritmia.settings.Prefs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Copia de seguridad `.ritmia`: un ZIP con `manifest.json`, `settings.json`,
 * `library.json` y `songs/<archivo>` de las canciones importadas.
 * Las canciones incluidas de `assets/` no se copian (ya van en el APK).
 * No va cifrada: así se dice en la pantalla de Ajustes.
 */
object Backup {
    const val EXT = "ritmia"
    private const val FORMAT = 1
    private val json = Json { ignoreUnknownKeys = true }
    private val idRe = Regex("[A-Za-z0-9_-]{1,100}")
    private val fileRe = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}")
    private val skipKeys = setOf("tutorialDone")

    class Result(val added: Int, val skipped: Int, val settings: Boolean)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ritmia", Context.MODE_PRIVATE)

    fun export(ctx: Context, out: java.io.OutputStream, onProgress: (Float) -> Unit = {}) {
        val store = RitmiaApp.store
        val songs = store.songs.filter { it.source == "imported" }
            .map { "songs/" + it.fileName to store.audioFile(it) }
            .filter { it.second.exists() }
        val total = (songs.size + 1).coerceAtLeast(1)
        ZipOutputStream(out.buffered()).use { z ->
            fun text(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray()); z.closeEntry() }
            text(
                "manifest.json",
                buildJsonObject {
                    put("app", "ritmia"); put("format", FORMAT)
                    put("version", BuildConfig.VERSION_NAME); put("created", System.currentTimeMillis())
                    put("bundledExcluded", true)
                }.toString()
            )
            text("settings.json", settingsJson(ctx).toString())
            text(
                "library.json",
                json.encodeToString(
                    LibraryFile(1, store.songs.toList(), store.hiddenBundled.toList())
                )
            )
            songs.forEachIndexed { i, (name, f) ->
                z.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
                onProgress((i + 1f) / total)
            }
        }
    }

    private fun settingsJson(ctx: Context): JsonObject = buildJsonObject {
        for ((k, v) in prefs(ctx).all) {
            if (k in skipKeys) continue
            when (v) {
                is Boolean -> put(k, buildJsonObject { put("t", "b"); put("v", v) })
                is Int -> put(k, buildJsonObject { put("t", "i"); put("v", v) })
                is Long -> put(k, buildJsonObject { put("t", "l"); put("v", v) })
                is Float -> put(k, buildJsonObject { put("t", "f"); put("v", v) })
                is String -> put(k, buildJsonObject { put("t", "s"); put("v", v) })
                is Set<*> -> put(k, buildJsonObject { put("t", "ss"); put("v", JsonArray(v.filterIsInstance<String>().map { JsonPrimitive(it) })) })
            }
        }
    }

    /**
     * Importa sumando: las canciones cuyo id ya existe se conservan tal cual.
     * Los archivos de canción llegan a una carpeta temporal y solo se mueven
     * para las canciones realmente nuevas. Con [withSettings] restaura ajustes (pide reiniciar).
     */
    fun import(ctx: Context, input: java.io.InputStream, withSettings: Boolean): Result {
        val store = RitmiaApp.store
        val existingIds = store.songs.map { it.id }.toSet()
        val tmpDir = File(ctx.cacheDir, "backup-import").apply { deleteRecursively(); mkdirs() }
        var library: LibraryFile? = null
        var settings = false
        var checked = false
        try {
            ZipInputStream(input.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name
                    if (e.isDirectory || name.contains("..") || name.startsWith("/") || name.contains("\\")) continue
                    if (name == "manifest.json") {
                        val m = runCatching { json.parseToJsonElement(z.readBytes().decodeToString()).jsonObject }.getOrNull()
                        if (m?.get("app")?.jsonPrimitive?.contentOrNull != "ritmia") error("not a Ritmia backup")
                        checked = true
                        continue
                    }
                    if (!checked) error("not a Ritmia backup")
                    val p = name.split('/')
                    when {
                        name == "settings.json" -> {
                            val text = z.readBytes().decodeToString()
                            if (withSettings) { applySettings(ctx, text); settings = true }
                        }
                        name == "library.json" -> {
                            library = runCatching { json.decodeFromString<LibraryFile>(z.readBytes().decodeToString()) }.getOrNull()
                        }
                        p.size == 2 && p[0] == "songs" && fileRe.matches(p[1]) -> {
                            File(tmpDir, p[1]).outputStream().use { z.copyTo(it) }
                        }
                    }
                }
            }
            if (!checked) error("not a Ritmia backup")
            val lib = library ?: return Result(0, 0, settings)
            val candidates = lib.songs.filter {
                it.source == "imported" && idRe.matches(it.id) && fileRe.matches(it.fileName) && '/' !in it.fileName
            }
            val skippedBundled = lib.songs.size - candidates.size
            var skippedExisting = 0
            val fresh = ArrayList<SongItem>()
            for (s in candidates) {
                if (s.id in existingIds) { skippedExisting++; continue }
                val tmp = File(tmpDir, s.fileName)
                if (!tmp.exists()) { skippedExisting++; continue }
                tmp.copyTo(File(store.songsDir(), s.fileName), overwrite = true)
                fresh.add(s)
            }
            val (added, skippedDup) = store.merge(fresh)
            return Result(added, skippedExisting + skippedDup + skippedBundled, settings)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun applySettings(ctx: Context, text: String) {
        val o = json.parseToJsonElement(text).jsonObject
        val ed = prefs(ctx).edit()
        for ((k, el) in o) {
            if (k in skipKeys) continue
            val t = el.jsonObject["t"]?.jsonPrimitive?.contentOrNull
            val v = el.jsonObject["v"] ?: continue
            when (t) {
                "b" -> ed.putBoolean(k, v.jsonPrimitive.boolean)
                "i" -> ed.putInt(k, v.jsonPrimitive.content.toInt())
                "l" -> ed.putLong(k, v.jsonPrimitive.content.toLong())
                "f" -> ed.putFloat(k, v.jsonPrimitive.content.toFloat())
                "s" -> ed.putString(k, v.jsonPrimitive.content)
                "ss" -> ed.putStringSet(k, v.jsonArray.map { it.jsonPrimitive.content }.toSet())
            }
        }
        ed.commit()
        // Nueva instancia para que la UI relea los valores restaurados.
        RitmiaApp.prefs = Prefs(ctx)
    }
}

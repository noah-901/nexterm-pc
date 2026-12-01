package com.nexterm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.concurrent.Executors

/*
 * Platform layer: tiny stand-ins for the handful of Android classes the app used, so the rest of the code
 * (Term, Stats, UiSync, UI) stays almost exactly as it was.
 */

/** Replaces android.content.Context: just the folders and the settings store. Data lives in %APPDATA%\NexTerm. */
class Context(val filesDir: File, val cacheDir: File) {
    private val prefs = HashMap<String, SharedPreferences>()
    val applicationContext: Context get() = this
    @Synchronized fun getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int = 0): SharedPreferences =
        prefs.getOrPut(name) { SharedPreferences(File(filesDir.parentFile, "prefs_$name.properties")) }

    companion object {
        const val MODE_PRIVATE = 0
        fun create(): Context {
            val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { File(it, "NexTerm") }
                ?: File(System.getProperty("user.home"), ".nexterm")
            val files = File(base, "files"); val cache = File(base, "cache")
            files.mkdirs(); cache.mkdirs()
            return Context(files, cache)
        }
    }
}

/** The ambient Context for composables (replaces androidx.compose.ui.platform.LocalContext). */
val LocalContext = staticCompositionLocalOf<Context> { error("Context not provided") }

/** Replaces android SharedPreferences: a .properties file, written in the background. */
class SharedPreferences(private val file: File) {
    private val props = Properties()
    private var dirty = false

    init { runCatching { if (file.exists()) file.inputStream().use { props.load(it) } } }

    fun getString(k: String, d: String?): String? = synchronized(props) { props.getProperty(k) } ?: d
    fun getInt(k: String, d: Int): Int = synchronized(props) { props.getProperty(k) }?.toIntOrNull() ?: d
    fun getFloat(k: String, d: Float): Float = synchronized(props) { props.getProperty(k) }?.toFloatOrNull() ?: d
    fun getBoolean(k: String, d: Boolean): Boolean = synchronized(props) { props.getProperty(k) }?.let { it == "true" } ?: d
    fun edit() = Editor()

    inner class Editor {
        private val ops = ArrayList<(Properties) -> Unit>()
        fun putString(k: String, v: String?): Editor { ops.add { if (v == null) it.remove(k) else it.setProperty(k, v) }; return this }
        fun putInt(k: String, v: Int): Editor { ops.add { it.setProperty(k, v.toString()) }; return this }
        fun putFloat(k: String, v: Float): Editor { ops.add { it.setProperty(k, v.toString()) }; return this }
        fun putBoolean(k: String, v: Boolean): Editor { ops.add { it.setProperty(k, v.toString()) }; return this }
        fun remove(k: String): Editor { ops.add { it.remove(k) }; return this }
        fun clear(): Editor { ops.add { it.clear() }; return this }
        fun apply() {
            synchronized(props) { ops.forEach { it(props) }; dirty = true }
            PrefsIO.pool.execute { flush() }
        }
    }

    fun flush() {
        val bytes: ByteArray = synchronized(props) {
            if (!dirty) return
            dirty = false
            java.io.ByteArrayOutputStream().also { props.store(it, "NexTerm settings") }.toByteArray()
        }
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

object PrefsIO {
    val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "nex-prefs").also { it.isDaemon = true } }
    /** call before exiting so the last save reaches the disk */
    fun drain() { runCatching { pool.submit { }.get(3, java.util.concurrent.TimeUnit.SECONDS) } }
}

/** Replaces AColor.parseColor / colorToHSV. */
object AColor {
    private val NAMES = mapOf("black" to 0xFF000000, "darkgray" to 0xFF444444, "gray" to 0xFF888888, "lightgray" to 0xFFCCCCCC,
        "white" to 0xFFFFFFFF, "red" to 0xFFFF0000, "green" to 0xFF00FF00, "blue" to 0xFF0000FF, "yellow" to 0xFFFFFF00,
        "cyan" to 0xFF00FFFF, "magenta" to 0xFFFF00FF, "aqua" to 0xFF00FFFF, "fuchsia" to 0xFFFF00FF, "lime" to 0xFF00FF00,
        "maroon" to 0xFF800000, "navy" to 0xFF000080, "olive" to 0xFF808000, "purple" to 0xFF800080, "silver" to 0xFFC0C0C0,
        "teal" to 0xFF008080, "orange" to 0xFFFFA500)

    fun parseColor(s: String): Int {
        val t = s.trim()
        if (t.startsWith("#")) {
            val h = t.substring(1)
            return when (h.length) {
                6 -> (0xFF000000L or h.toLong(16)).toInt()
                8 -> h.toLong(16).toInt()
                else -> throw IllegalArgumentException("Unknown color")
            }
        }
        return NAMES[t.lowercase()]?.toInt() ?: throw IllegalArgumentException("Unknown color")
    }

    fun colorToHSV(argb: Int, out: FloatArray) {
        val hsb = java.awt.Color.RGBtoHSB((argb shr 16) and 255, (argb shr 8) and 255, argb and 255, null)
        out[0] = (hsb[0] * 360f).coerceIn(0f, 359.99f); out[1] = hsb[1]; out[2] = hsb[2]
    }
}

// ---- the Escape key plays the role of the Android back button ----

object BackStack {
    private val handlers = ArrayList<() -> Unit>()
    @Synchronized fun add(h: () -> Unit) { handlers.add(h) }
    @Synchronized fun remove(h: () -> Unit) { handlers.remove(h) }
    /** runs the newest handler; true when something handled the key */
    fun fire(): Boolean {
        val h = synchronized(this) { handlers.lastOrNull() } ?: return false
        h(); return true
    }
}

@Composable fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val cur by rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val h: () -> Unit = { cur() }
        BackStack.add(h)
        onDispose { BackStack.remove(h) }
    }
}

/** there are no system bars on a desktop window */
fun Modifier.safeDrawingPadding(): Modifier = this

// ---- clipboard and file picker ----

fun copyText(@Suppress("UNUSED_PARAMETER") c: Context, s: String) {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(s), null) }
}
fun pasteText(@Suppress("UNUSED_PARAMETER") c: Context): String =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull() ?: ""

/** Native Windows "open file" dialog. Blocks until closed, so call it from a background thread. exts: e.g. listOf("png", "jpg"), null = any file. */
fun pickFile(title: String, exts: List<String>? = null): File? {
    return try {
        val fd = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD)
        if (exts != null) {
            fd.file = exts.joinToString(";") { "*.$it" }   // the Windows dialog treats this as a filter
            fd.setFilenameFilter { _, n -> exts.any { n.endsWith(".$it", true) } }
        }
        fd.isVisible = true
        val f = fd.file ?: return null
        File(fd.directory, f)
    } catch (e: Throwable) { Dbg.log("file dialog failed: " + (e.message ?: e.javaClass.simpleName)); null }
}

val AUDIO_EXTS = listOf("mp3", "wav", "ogg", "flac", "aiff", "au")
val IMAGE_EXTS = listOf("png", "jpg", "jpeg", "gif", "webp", "bmp")
val FONT_EXTS = listOf("ttf", "otf")

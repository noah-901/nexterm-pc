package com.nexterm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Animated (GIF / animated WebP) backgrounds and intro logos, decoded with Skia.
 *
 * Term still receives every picked image (setBgImage / setLogo), so a first-frame still always exists as the fallback.
 * This object keeps the animated copy next to it: filesDir/anim_bg and filesDir/anim_logo.
 */
class AnimFrames(val frames: List<ImageBitmap>, val delays: List<Int>, val w: Int, val h: Int)

object Anim {
    var bgVer by mutableStateOf(0)
    var logoVer by mutableStateOf(0)
    @Volatile var lastImport = 0L

    private const val MAX_BYTES = 400L * 1024 * 1024   // decoded frames must fit in this much memory
    private fun file(c: Context, kind: String) = File(c.filesDir, "anim_$kind")
    fun has(c: Context, kind: String) = file(c, kind).exists()
    private fun bump(kind: String) { if (kind == "bg") bgVer++ else logoVer++ }

    private fun frameCount(f: File): Int {
        var codec: org.jetbrains.skia.Codec? = null
        return try {
            codec = org.jetbrains.skia.Codec.makeFromData(org.jetbrains.skia.Data.makeFromBytes(f.readBytes()))
            codec.frameCount
        } catch (_: Throwable) { 0 } finally { runCatching { codec?.close() } }
    }

    /** Copies the picked file and keeps it only if it really is animated. A still image removes any old animation. */
    fun import(c: Context, src: File, kind: String) {
        lastImport = System.currentTimeMillis()
        Thread {
            val tmp = File(c.filesDir, "anim_$kind.tmp")
            var animated = false
            try {
                src.copyTo(tmp, overwrite = true)
                animated = frameCount(tmp) > 1
            } catch (_: Throwable) { animated = false }
            val f = file(c, kind)
            if (animated) { f.delete(); tmp.renameTo(f) } else { tmp.delete(); f.delete() }
            lastImport = System.currentTimeMillis()
            bump(kind)
        }.start()
    }

    fun clear(c: Context, kind: String) { file(c, kind).delete(); bump(kind) }

    fun load(c: Context, kind: String): AnimFrames? {
        val f = file(c, kind)
        if (!f.exists()) return null
        var codec: org.jetbrains.skia.Codec? = null
        return try {
            codec = org.jetbrains.skia.Codec.makeFromData(org.jetbrains.skia.Data.makeFromBytes(f.readBytes()))
            val n = codec.frameCount
            val w = codec.width; val h = codec.height
            if (n < 2 || w <= 0 || h <= 0 || w.toLong() * h * 4 * n > MAX_BYTES) return null   // too big: the still image is shown instead
            val frames = ArrayList<ImageBitmap>(n); val delays = ArrayList<Int>(n)
            for (i in 0 until n) {
                val bmp = org.jetbrains.skia.Bitmap()
                bmp.allocPixels(codec.imageInfo)
                codec.readPixels(bmp, i)
                frames.add(bmp.asComposeImageBitmap())
                delays.add(codec.getFrameInfo(i).duration.coerceAtLeast(20))
            }
            AnimFrames(frames, delays, w, h)
        } catch (_: Throwable) { null } finally { runCatching { codec?.close() } }
    }
}

/** Shows the animated file for [kind] ("bg" or "logo"); shows [fallback] while it loads or if it cannot be decoded. */
@Composable fun AnimatedMedia(kind: String, modifier: Modifier, alpha: Float, fit: Boolean, fallback: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val ver = if (kind == "bg") Anim.bgVer else Anim.logoVer
    val anim by produceState<AnimFrames?>(null, ver) { value = withContext(Dispatchers.IO) { Anim.load(ctx, kind) } }
    val a = anim
    if (a == null) { fallback(); return }
    var idx by remember(a) { mutableStateOf(0) }
    LaunchedEffect(a) {
        while (true) {
            delay(a.delays[idx % a.delays.size].toLong())
            idx = (idx + 1) % a.frames.size
        }
    }
    val ratio = if (fit) Modifier.aspectRatio(a.w.toFloat() / a.h) else Modifier
    Image(a.frames[idx % a.frames.size], null, modifier.then(ratio), contentScale = if (fit) ContentScale.Fit else ContentScale.Crop, alpha = alpha)
}

/** True when the still image was cleared through some other path (e.g. the terminal), so the animated copy must go too. */
@Composable fun AnimGuard(kind: String, stillPresent: Boolean) {
    val ctx = LocalContext.current
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(stillPresent) {
        if (stillPresent) seen = true
        else if (seen) {
            // a fresh pick can pass through "no image" for a moment: wait, and only clear if nothing was imported meanwhile
            kotlinx.coroutines.delay(2500)
            if (System.currentTimeMillis() - Anim.lastImport > 4000L) { Anim.clear(ctx, kind); seen = false }
        }
    }
}

// ---------------- accent color picker ----------------

private const val V_MIN = 0.2f   // same floor the old brightness slider had, so the UI can never go unreadable

/** Drag the square for saturation and brightness, the bar for hue. COPY / PASTE move a #RRGGBB code through the clipboard. */
@Composable fun AccentPicker(t: Term, a: Color) = ColorPicker(t.accent, a, { t.accent = it }, { t.save() })

/** the same picker for any color: cur = the value to show, onSet = live change, onSave = called when a drag / tap / paste ends */
@Composable fun ColorPicker(cur: Color, a: Color, onSet: (Color) -> Unit, onSave: () -> Unit) {
    val ctx = LocalContext.current
    val start = remember { FloatArray(3).also { AColor.colorToHSV(cur.toArgb(), it) } }
    var h by remember { mutableStateOf(start[0]) }
    var s by remember { mutableStateOf(start[1]) }
    var v by remember { mutableStateOf(start[2].coerceIn(V_MIN, 1f)) }
    fun apply() { onSet(Color.hsv(h.coerceIn(0f, 359.99f), s.coerceIn(0f, 1f), v.coerceIn(V_MIN, 1f))) }
    // follow outside changes (theme swatches, `color #RRGGBB`) but keep our own hue while grey: HSV of a grey has no hue
    LaunchedEffect(cur) {
        if (cur.toArgb() != Color.hsv(h.coerceIn(0f, 359.99f), s, v).toArgb()) {
            val o = FloatArray(3); AColor.colorToHSV(cur.toArgb(), o)
            h = o[0]; s = o[1]; v = o[2].coerceIn(V_MIN, 1f)
        }
    }
    val hex = "#%06X".format(cur.toArgb() and 0xFFFFFF)
    var note by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // saturation (left to right) and brightness (top to bottom)
        Canvas(Modifier.fillMaxWidth().height(120.dp).border(1.dp, a.copy(alpha = .5f))
            .pointerInput(Unit) {
                fun pick(p: Offset) {
                    s = (p.x / size.width).coerceIn(0f, 1f)
                    v = (1f - 0.8f * (p.y / size.height).coerceIn(0f, 1f)).coerceIn(V_MIN, 1f); apply()
                }
                detectTapGestures(onTap = { pick(it); onSave() })
            }
            .pointerInput(Unit) {
                fun pick(p: Offset) {
                    s = (p.x / size.width).coerceIn(0f, 1f)
                    v = (1f - 0.8f * (p.y / size.height).coerceIn(0f, 1f)).coerceIn(V_MIN, 1f); apply()
                }
                detectDragGestures(onDragStart = { pick(it) }, onDragEnd = { onSave() }, onDragCancel = { onSave() }) { c, _ -> c.consume(); pick(c.position) }
            }) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h.coerceIn(0f, 359.99f), 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 1f - V_MIN))))
            val x = s * size.width; val y = (1f - v) / 0.8f * size.height
            drawCircle(Color.Black, 9f, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
            drawCircle(Color.White, 9f, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        }
        // hue
        Canvas(Modifier.fillMaxWidth().height(20.dp).border(1.dp, a.copy(alpha = .5f))
            .pointerInput(Unit) { detectTapGestures(onTap = { h = (it.x / size.width).coerceIn(0f, 1f) * 359.99f; apply(); onSave() }) }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { h = (it.x / size.width).coerceIn(0f, 1f) * 359.99f; apply() }, onDragEnd = { onSave() }, onDragCancel = { onSave() }) { c, _ ->
                    c.consume(); h = (c.position.x / size.width).coerceIn(0f, 1f) * 359.99f; apply() }
            }) {
            drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
            val x = h / 359.99f * size.width
            drawRect(Color.Black, Offset(x - 3f, 0f), Size(6f, size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawRect(Color.White, Offset(x - 2f, 0f), Size(4f, size.height))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(26.dp).background(cur).border(1.dp, Color.White.copy(alpha = .8f)))
            Label(hex, a, 12, true)
            Btn("COPY", a) { copyText(ctx, hex); note = "copied"; Sfx.play("ok") }
            Btn("PASTE", a) {
                val m = Regex("#?([0-9a-fA-F]{6})").find(pasteText(ctx).trim())
                if (m == null) { note = "no #RRGGBB on clipboard"; Sfx.play("err") }
                else {
                    val o = FloatArray(3); AColor.colorToHSV(AColor.parseColor("#" + m.groupValues[1]), o)
                    h = o[0]; s = o[1]; v = o[2].coerceIn(V_MIN, 1f); apply(); onSave(); note = "applied"; Sfx.play("ok")
                }
            }
        }
        if (note.isNotEmpty()) Label(note, a.copy(alpha = .7f), 8)
    }
}

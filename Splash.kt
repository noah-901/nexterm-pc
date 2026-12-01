package com.nexterm
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val SPL_END = 3500f
private const val SCR = "01#/\\<>_+=*%"

private fun easeOut(x: Float): Float { val k = x.coerceIn(0f, 1f); return 1f - (1f - k) * (1f - k) * (1f - k) }
/** the opposite hue of the intro 2nd color, used for the other half of the RGB split */
private fun biAlt(c: Color): Color { val h = FloatArray(3); AColor.colorToHSV(c.toArgb(), h); return Color.hsv((h[0] + 180f) % 360f, h[1].coerceIn(0.6f, 1f), 1f) }
private fun seg(x: Float, a: Float, b: Float): Float = ((x - a) / (b - a)).coerceIn(0f, 1f)

/** "MADE BY XUSHII": the mark scans in stroke by stroke, slams, shockwaves, then the text decodes. Tap-skippable through the boot screen. */
@Composable fun XorpenSplash(a: Color, onDone: () -> Unit) {
    var ms by remember { mutableStateOf(0f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        val k = if (ANIM <= 0f) 6f else ANIM.coerceIn(0.4f, 3f)
        var last = 0L
        var s1 = false; var s2 = false; var s3 = false; var s4 = false; var ci = -1
        Sfx.play("zap", 0.9f, 0.7f)
        while (ms < SPL_END) {
            withFrameNanos { ns -> if (last != 0L) ms += (ns - last) / 1_000_000f * k; last = ns }
            if (!s1 && ms >= 800f) { s1 = true; Sfx.play("thud", 1f, 1f) }
            if (!s2 && ms >= 1050f) { s2 = true; Sfx.play("tab", 1.4f, 0.8f) }
            if (!s3 && ms >= 1350f) { s3 = true; Sfx.play("ok", 1f, 0.5f) }
            if (!s4 && ms >= 2950f) { s4 = true; Sfx.play("zap", 1.6f, 0.6f) }
            val c = ((ms - 1350f) / 60f).toInt().coerceIn(-1, 14)
            if (c > ci) { ci = c; Sfx.play("key", 1.3f, 0.5f) }
        }
        done()
    }
    val t = ms
    val gk = BIGL   // intro glitch slider
    val text = "MADE BY XUSHII"
    val shown = buildString {
        text.forEachIndexed { i, ch ->
            val tr = 1350f + i * 60f
            if (ch == ' ') append(' ') else if (t >= tr + 150f) append(ch)
            else if (t >= tr) append(SCR[(((t / 40f).toInt()) + i * 7) % SCR.length]) else append(' ')
        }
    }
    val txtK = seg(t, 1350f, 2300f)
    val out = seg(t, 2950f, SPL_END)
    val collapse = if (out > 0.55f) 1f - easeOut(seg(out, 0.55f, 1f)) * 0.985f else 1f
    val flashA = if (t in 800f..1100f) 0.22f * (1f - seg(t, 800f, 1100f)) else 0f
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashA)))
        // CRT turn-on line
        if (t < 330f) Box(Modifier.width((280f * easeOut(seg(t, 0f, 300f))).dp).height(2.dp).background(Color.White))
        Column(Modifier.graphicsLayer {
            scaleY = collapse; scaleX = if (out > 0.55f) 1f + 0.4f * seg(out, 0.55f, 1f) else 1f
            alpha = if (out > 0.8f) 1f - seg(out, 0.8f, 1f) * 0.6f else 1f
            val sh = if (t in 800f..1000f) (1f - seg(t, 800f, 1000f)) * 9f * gk else 0f
            translationX = (if (sh > 0f) (Math.random().toFloat() - 0.5f) * sh else 0f) + (if (out > 0f && out < 0.55f) (Math.random().toFloat() - 0.5f) * 40f * out * gk else 0f)
            translationY = if (sh > 0f) (Math.random().toFloat() - 0.5f) * sh else 0f
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(150.dp, 168.dp)) {
                val s = size.width / 168f
                val rnd = java.util.Random((t / 55f).toLong())
                val long0 = Offset(11f * s, 168f * s); val long1 = Offset(156f * s, 12f * s)
                val sh0 = Offset(27f * s, 22f * s); val sh1 = Offset(82f * s, 64f * s)
                val u0 = Offset(113f * s, 168f * s); val u1 = Offset(161f * s, 168f * s)
                val fLong = easeOut(seg(t, 250f, 850f)); val fShort = easeOut(seg(t, 780f, 900f)); val fUnd = seg(t, 1050f, 1250f)
                val settle = seg(t, 1250f, 1600f)
                val col = lerp(Color.White, a, settle)
                val pulseA = if (t in 1600f..2900f) 0.5f + 0.5f * sin((t - 1600f) / 160f) else 0f
                // chromatic split: huge on slam, decays, flickers during intro/outro
                var chroma = 0f
                if (t < 1500f) chroma = 12f * (1f - seg(t, 800f, 1500f)) * (if (t < 800f) 0.5f else 1f)
                if (out > 0f) chroma = 14f * out
                if (chroma < 1f && rnd.nextFloat() < 0.04f * gk) chroma = 6f
                chroma *= gk
                fun strokes(dx: Float, c: Color, blend: BlendMode) {
                    val o = Offset(dx, 0f)
                    if (fLong > 0f) drawLine(c, long0 + o, long0 + (long1 - long0) * fLong + o, 17f * s, StrokeCap.Butt, blendMode = blend)
                    if (fShort > 0f) drawLine(c, sh0 + o, sh0 + (sh1 - sh0) * fShort + o, 23f * s, StrokeCap.Round, blendMode = blend)
                    if (fUnd > 0f) drawLine(c, u0 + o, u0 + (u1 - u0) * fUnd + o, 5f * s, StrokeCap.Butt, blendMode = blend)
                }
                if (chroma > 0.5f) {
                    strokes(-chroma * s, BIRED.copy(alpha = 0.75f), BlendMode.Plus)
                    strokes(chroma * s, biAlt(BIRED).copy(alpha = 0.75f), BlendMode.Plus)
                }
                strokes(0f, col, BlendMode.SrcOver)
                // white-hot head of the long stroke while drawing
                if (t in 250f..880f) { val hd = long0 + (long1 - long0) * fLong; drawCircle(Color.White, 9f * s, hd); drawCircle(a.copy(alpha = 0.35f), 22f * s, hd) }
                // glow pulse
                if (pulseA > 0f) strokes(0f, a.copy(alpha = 0.22f * pulseA), BlendMode.Plus)
                // shockwaves + sparks from the junction
                val jc = Offset(84f * s, 84f * s)
                if (t in 820f..1700f) {
                    val e = seg(t, 820f, 1700f)
                    drawCircle(a.copy(alpha = (1f - e) * 0.8f), 260f * s * easeOut(e), jc, style = Stroke(4f * (1f - e) + 1f))
                    val e2 = seg(t, 960f, 1800f)
                    if (e2 > 0f) drawCircle(Color.White.copy(alpha = (1f - e2) * 0.5f), 200f * s * easeOut(e2), jc, style = Stroke(2f))
                    for (i in 0 until 20) {
                        val an = (i * 18f + (i * 37 % 11)) * (PI.toFloat() / 180f)
                        val sp = 60f + (i * 53 % 90)
                        val dist = sp * s * easeOut(e) * 2.2f
                        drawRect(Color.White.copy(alpha = 1f - e), Offset(jc.x + cos(an) * dist, jc.y + sin(an) * dist), Size(4f * s, 4f * s))
                    }
                }
                // glitch cuts and bright scan slices
                val gl = gk > 0f && ((t in 780f..1100f) || (out > 0f) || (t < 800f && rnd.nextFloat() < 0.08f * gk))
                if (gl) {
                    val n = ((if (out > 0f) 6 else 4) * gk).toInt().coerceAtLeast(1)
                    for (i in 0 until n) {
                        val y = rnd.nextFloat() * size.height; val h = (2f + rnd.nextFloat() * 9f) * s
                        drawRect(Color.Black, Offset(-10f, y), Size(size.width + 20f, h))
                        if (rnd.nextBoolean()) drawRect(a.copy(alpha = 0.6f), Offset(rnd.nextFloat() * size.width * 0.4f, y + h), Size(size.width * 0.5f, 1.5f))
                    }
                }
                // slow scanner line sweeping over the finished mark
                if (t in 1600f..2900f) { val y = size.height * seg(t, 1600f, 2900f); drawRect(a.copy(alpha = 0.35f), Offset(0f, y), Size(size.width, 2f)) }
            }
            Spacer(Modifier.height(10.dp))
            Text(shown, color = lerp(Color.White, a, txtK), fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                letterSpacing = (3f + 11f * (1f - txtK)).sp)
            Canvas(Modifier.width(220.dp).height(8.dp)) {
                val p = easeOut(seg(t, 1500f, 2300f)); val cx = size.width / 2; val w = size.width / 2 * p
                if (p > 0f) {
                    drawLine(a.copy(alpha = 0.8f), Offset(cx - w, size.height / 2), Offset(cx + w, size.height / 2), 1.5f)
                    drawRect(a, Offset(cx - w, 0f), Size(2f, size.height)); drawRect(a, Offset(cx + w - 2f, 0f), Size(2f, size.height))
                }
            }
        }
    }
}

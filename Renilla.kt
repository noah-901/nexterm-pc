package com.nexterm
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.withTimeoutOrNull

/** Renilla: the cat assistant. Nothing-style white dot-matrix cat (silhouette, only the eyes emote), Undertale-style voice blips, typewriter dialogue. */
enum class Ex { NEUTRAL, HAPPY, EXCITED, SMUG, SURPRISED, WORRIED, ANNOYED, WINK, THINK, LOVE, SLEEPY, DIZZY, SAD, STAR }
enum class Fx { NONE, ZZZ, HEARTS, STARS, DROP, SPARKLE, NOTES }
class RLine(val ex: Ex, val text: String, val fx: Fx? = null)
fun fxFor(e: Ex): Fx = when (e) {
    Ex.SLEEPY -> Fx.ZZZ; Ex.LOVE -> Fx.HEARTS; Ex.DIZZY -> Fx.STARS; Ex.SAD, Ex.WORRIED -> Fx.DROP
    Ex.STAR, Ex.EXCITED -> Fx.SPARKLE; else -> Fx.NONE
}

object Ren {
    const val W = 32
    const val H = 45

    // Silhouette traced from the reference cat (sitting, tail curled to the right). '#' = lit dot, '.' = unlit.
    private val BODY = listOf(
        ".##............#................",
        ".###..........###...............",
        ".####........####...............",
        "######.....######...............",
        "################................",
        "#################...............",
        "#################...............",
        "#################...............",
        "#################...............",
        "#################...............",
        "################................",
        "################................",
        ".###############................",
        ".##############.................",
        "..#############.................",
        "...###########..................",
        "...############.................",
        "...#############................",
        "...##############...............",
        "...###############..............",
        "...################.............",
        "...################.............",
        "...#################............",
        "...##################...........",
        "...##################...........",
        "...###################..........",
        "...###################..........",
        "...####################.........",
        "...####################.........",
        "...####################.........",
        "...####################.........",
        "...####################.........",
        "....###################.........",
        "....###################.........",
        "....###################.........",
        "....###################.........",
        "....#######################.....",
        "....##########################..",
        "....###########################.",
        ".....###.###########.....######.",
        "............................####",
        "............................####",
        "...........................#####",
        "..........................#####.",
        "..........................####.."
    )

    // Eyes are the ONLY thing that reacts (no mouth). 5x5 per eye. 'E' = lit white, 'K' = pupil (unlit hole), ' ' = leave body as is.
    private const val EYE_ROW = 8
    private const val EYE_L = 2
    private const val EYE_R = 10
    private const val NOSE_ROW = 13
    private const val NOSE_COL = 8

    private class Eyes(val l: List<String>, val r: List<String>)
    private fun both(e: List<String>) = Eyes(e, e)
    private val EYES_NEUTRAL = both(listOf(".EEE.", "EEEEE", "EEKKE", "EEKKE", ".EEE."))
    private val EYES_HAPPY = both(listOf("     ", ".EEE.", "E   E", "     ", "     "))
    private val EYES_EXCITED = both(listOf(".EEE.", "EKKEE", "EKKKE", "EKKKE", ".EEE."))
    private val EYES_SMUG = both(listOf("     ", "EEEEE", "EEKKE", "EEKKE", ".EEE."))
    private val EYES_SURPRISED = both(listOf(".EEE.", "EEEEE", "EEKEE", "EEEEE", ".EEE."))
    private val EYES_WORRIED = Eyes(listOf("  EEE", " EEEE", "EEKKE", "EEKKE", ".EEE."), listOf("EEE  ", "EEEE ", "EKKEE", "EKKEE", ".EEE."))
    private val EYES_ANNOYED = Eyes(listOf("     ", "EEEE ", "EEKKE", "EEKKE", ".EEE."), listOf("     ", " EEEE", "EKKEE", "EKKEE", ".EEE."))
    private val EYES_THINK = both(listOf(".EEE.", "EEEKK", "EEEKK", "EEEEE", ".EEE."))
    private val EYES_BLINK = both(listOf("     ", "     ", "EEEEE", "     ", "     "))
    private val EYES_WINK = Eyes(listOf("     ", ".EEE.", "E   E", "     ", "     "), listOf(".EEE.", "EEEEE", "EEKKE", "EEKKE", ".EEE."))
    private val EYES_LOVE = both(listOf(".E.E.", "EEEEE", "EEEEE", ".EEE.", "..E.."))
    private val EYES_SLEEPY = both(listOf("     ", "     ", "E   E", ".EEE.", "     "))
    private val EYES_DIZZY = both(listOf("E   E", " E E ", "  E  ", " E E ", "E   E"))
    private val EYES_STAR = both(listOf("..E..", ".EEE.", "EEEEE", ".EEE.", "..E.."))
    private val EYES_SAD = Eyes(listOf("  EEE", " EEKE", "EEKKE", "EEKKE", ".EEE."), listOf("EEE  ", "EKEE ", "EKKEE", "EKKEE", ".EEE."))

    private fun eyes(e: Ex): Eyes = when (e) {
        Ex.NEUTRAL -> EYES_NEUTRAL; Ex.HAPPY -> EYES_HAPPY; Ex.EXCITED -> EYES_EXCITED; Ex.SMUG -> EYES_SMUG
        Ex.SURPRISED -> EYES_SURPRISED; Ex.WORRIED -> EYES_WORRIED; Ex.ANNOYED -> EYES_ANNOYED; Ex.WINK -> EYES_WINK; Ex.THINK -> EYES_THINK
        Ex.LOVE -> EYES_LOVE; Ex.SLEEPY -> EYES_SLEEPY; Ex.DIZZY -> EYES_DIZZY; Ex.SAD -> EYES_SAD; Ex.STAR -> EYES_STAR
    }
    // arcs, hearts and wide-open eyes do not blink
    private fun canBlink(e: Ex) = e != Ex.HAPPY && e != Ex.WINK && e != Ex.EXCITED && e != Ex.LOVE && e != Ex.SLEEPY && e != Ex.DIZZY && e != Ex.STAR

    private val cache = HashMap<Int, Array<CharArray>>()
    /** tail = tail flick, ear = left ear twitch. No mouth, so talking never changes the sprite. */
    @Suppress("UNUSED_PARAMETER")
    fun frame(e: Ex, talking: Boolean, blink: Boolean, tail: Boolean = false, ear: Boolean = false): Array<CharArray> {
        val b = blink && canBlink(e)
        val key = ((e.ordinal * 2 + (if (b) 1 else 0)) * 2 + (if (tail) 1 else 0)) * 2 + (if (ear) 1 else 0)
        return cache.getOrPut(key) {
            val g = Array(H) { r -> BODY[r].replace('#', 'F').toCharArray() }
            if (ear) { g[0][1] = '.'; g[0][2] = '.'; g[1][1] = '.' }
            if (tail) { for (r in 39..44) for (c in 24..31) if (g[r][c] == 'F') { g[r][c] = '.'; g[r - 2][c] = 'F' } }
            val ey = if (b) EYES_BLINK else eyes(e)
            for ((shape, c0) in listOf(ey.l to EYE_L, ey.r to EYE_R))
                for (i in shape.indices) for (j in 0 until 5) { val ch = shape[i][j]; if (ch != ' ') g[EYE_ROW + i][c0 + j] = ch }
            g[NOSE_ROW][NOSE_COL] = 'N'
            g
        }
    }
    /** monochrome: white dots in two brightness levels. K and '.' are unlit. */
    fun colorOf(ch: Char): Color = when (ch) {
        'F' -> Color.White.copy(alpha = 0.50f)   // body
        'N' -> Color.White.copy(alpha = 0.90f)   // nose
        'E' -> Color.White                       // eyes
        else -> Color.Transparent
    }
    fun isOff(ch: Char) = ch == '.' || ch == 'K'
    fun pitch(e: Ex): Float = when (e) {
        Ex.EXCITED -> 1.3f; Ex.HAPPY -> 1.12f; Ex.SMUG -> 0.88f; Ex.SURPRISED -> 1.4f; Ex.WORRIED -> 1.0f
        Ex.ANNOYED -> 0.8f; Ex.WINK -> 1.15f; Ex.THINK -> 0.95f; Ex.NEUTRAL -> 1.0f
        Ex.LOVE -> 1.2f; Ex.SLEEPY -> 0.7f; Ex.DIZZY -> 0.85f; Ex.SAD -> 0.78f; Ex.STAR -> 1.35f
    }
}

/** typewriter + mouth + voice state for one speech bubble */
class RenillaTalk {
    var text by mutableStateOf("")
    var full by mutableStateOf("")
    var ex by mutableStateOf(Ex.NEUTRAL)
    var talking by mutableStateOf(false)
    var done by mutableStateOf(true)
    var fx by mutableStateOf<Fx?>(null)
    @Volatile var skip = false
    suspend fun say(line: RLine, voice: Boolean) {
        ex = line.ex; fx = line.fx; full = line.text; text = ""; done = false; skip = false
        val pitch = Ren.pitch(line.ex)
        var n = 0
        try {
            for (i in line.text.indices) {
                if (skip) { text = line.text; break }
                val ch = line.text[i]
                text = line.text.substring(0, i + 1)
                if (ch in ".,!?;:") {
                    talking = false
                    delay(if (ch == '.' || ch == '!' || ch == '?') 240L else 130L)
                } else {
                    talking = true
                    if (voice && ch.isLetterOrDigit()) { if (n % 2 == 0) Sfx.blip(pitch * (0.9f + Math.random().toFloat() * 0.25f), 1.6f); n++ }
                    delay(34L)
                }
            }
            done = true
        } finally { talking = false }
    }
}

private val G_Z = listOf("#####", "...#.", "..#..", ".#...", "#####")
private val G_HEART = listOf(".#.#.", "#####", "#####", ".###.", "..#..")
private val G_STAR = listOf("..#..", "..#..", "#####", "..#..", "..#..")
private val G_PLUS = listOf(".#.", "###", ".#.")
private val G_DROP = listOf(".#.", "###", "###", ".#.")
private val G_NOTE = listOf("..##.", "..#.#", "..#..", ".##..", ".##..")
private fun DrawScope.glyph(rows: List<String>, x: Float, y: Float, u: Float, col: Color) {
    for (r in rows.indices) for (c in rows[r].indices) if (rows[r][c] == '#') drawRect(col, Offset(x + c * u, y + r * u), Size(u * 0.92f, u * 0.92f))
}

@Composable fun RenillaSprite(ex: Ex, talking: Boolean, modifier: Modifier = Modifier, reveal: Float = 1f, fx: Fx? = null, shake: Float = 0f, glow: Float = 0f) {
    var blink by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay((2200..5200).random().toLong()); blink = true; delay(130); blink = false } }
    val bob by rememberInfiniteTransition(label = "rb").animateFloat(initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(inf<Float>(1400), RepeatMode.Reverse), label = "rb2")
    val ph by rememberInfiniteTransition(label = "fx").animateFloat(initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(inf<Float>(2400, LinearEasing)), label = "fx2")
    var tail by remember { mutableStateOf(false) }
    var ear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay((3500..8000).random().toLong()); tail = true; delay(420); tail = false } }
    LaunchedEffect(Unit) { while (true) { delay((5000..11000).random().toLong()); ear = true; delay(260); ear = false } }
    val g = Ren.frame(ex, talking, blink, tail, ear)
    val f = fx ?: fxFor(ex)
    Canvas(modifier.aspectRatio(Ren.W.toFloat() / Ren.H)) {
        val cell = size.width / Ren.W
        val shown = (reveal.coerceIn(0f, 1f) * Ren.H).toInt()
        val dy = if (bob > 0.5f) cell * 0.5f else 0f   // stepped, like a matrix display
        val sx = if (shake > 0f) sin(ph * 6.2832f * 40f) * shake * cell * 0.45f else 0f
        if (glow > 0f) {
            val pulse = 0.75f + 0.25f * sin(ph * 6.2832f)
            drawCircle(Color.White.copy(alpha = 0.08f * glow * pulse), size.width * 0.75f, Offset(size.width * 0.4f, size.height * 0.4f))
            drawCircle(Color.White.copy(alpha = 0.06f * glow * pulse), size.width * 0.5f, Offset(size.width * 0.4f, size.height * 0.4f))
        }
        for (r in 0 until Ren.H) {
            if (r > shown) continue
            for (c in 0 until Ren.W) {
                val ch = g[r][c]
                val cx = (c + 0.5f) * cell + sx; val cy = (r + 0.5f) * cell + dy
                if (Ren.isOff(ch)) drawCircle(Color.White.copy(alpha = 0.08f), cell * 0.11f, Offset(cx, cy))
                else if (r == shown && reveal < 1f) drawCircle(Color.White, cell * 0.36f, Offset(cx, cy))
                else drawCircle(Ren.colorOf(ch), cell * 0.36f, Offset(cx, cy))
            }
        }
        if (reveal >= 1f) when (f) {
            Fx.NONE -> {}
            Fx.ZZZ -> for (k in 0..2) {
                val p = (ph * 1f + k / 3f) % 1f; val u = cell * (0.4f + 0.3f * p)
                glyph(G_Z, size.width * 0.58f + p * cell * 4f, cell * 4f - p * cell * 6f, u, Color.White.copy(alpha = sin(Math.PI.toFloat() * p)))
            }
            Fx.HEARTS -> for (k in 0..2) {
                val p = (ph + k / 3f) % 1f; val u = cell * 0.45f
                glyph(G_HEART, size.width * (0.08f + 0.14f * k) + sin((p + k) * 6.2832f) * cell, cell * 3f - p * cell * 7f, u, Color.White.copy(alpha = sin(Math.PI.toFloat() * p)))
            }
            Fx.STARS -> for (k in 0..2) {
                val an = ph * 6.2832f * 2f + k * 2.0944f
                glyph(G_PLUS, size.width * 0.27f + cos(an) * cell * 7f - cell * 0.5f, -cell * 0.8f + sin(an) * cell * 1.4f, cell * 0.75f, Color.White)
            }
            Fx.DROP -> { val p = ph; glyph(G_DROP, size.width * 0.47f, cell * (13f + 6f * p), cell * 0.65f, Color.White.copy(alpha = 1f - p * p)) }
            Fx.SPARKLE -> for (k in 0..3) {
                val pos = when (k) { 0 -> Offset(-cell * 2f, cell * 2f); 1 -> Offset(size.width + cell, cell); 2 -> Offset(size.width + cell * 2f, cell * 12f); else -> Offset(-cell * 2f, cell * 13f) }
                val u = cell * 0.4f * (0.3f + 0.7f * abs(sin((ph + k * 0.25f) * 6.2832f)))
                glyph(G_STAR, pos.x - 2.5f * u, pos.y - 2.5f * u, u, Color.White)
            }
            Fx.NOTES -> for (k in 0..2) {
                val p = (ph + k / 3f) % 1f
                glyph(G_NOTE, size.width * (0.6f + 0.1f * k) + sin((p + k) * 6.2832f) * cell, cell * 12f - p * cell * 8f, cell * 0.45f, Color.White.copy(alpha = sin(Math.PI.toFloat() * p)))
            }
        }
    }
}

/** hold ring: fills while the finger stays down */
@Composable fun HoldRing(p: Float, a: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val st = size.minDimension * 0.045f
        val r = size.minDimension / 2 - st
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(a.copy(alpha = 0.18f * p), r * p, c)
        drawCircle(a.copy(alpha = 0.2f), r, c, style = Stroke(st))
        for (i in 0 until 12) {
            val an = i * 0.5236f - 1.5708f
            if (i / 12f < p) drawCircle(Color.White, st * 0.55f, Offset(c.x + cos(an) * (r - st * 2.2f), c.y + sin(an) * (r - st * 2.2f)))
        }
        drawArc(a, -90f, 360f * p, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(st * 1.4f, cap = StrokeCap.Round))
    }
}

/** sprite with touch: tap = poke, drag = pet, hold = ring fills then onHold */
@Composable fun RenillaPet(ex: Ex, talking: Boolean, fx: Fx?, width: Dp, rev: Float, a: Color, modifier: Modifier = Modifier,
    onTap: () -> Unit = {}, onPet: (Int) -> Unit = {}, onHold: () -> Unit = {}) {
    var hold by remember { mutableStateOf(0f) }
    var petting by remember { mutableStateOf(false) }
    var petStamp by remember { mutableStateOf(0) }
    val sq = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val sc = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap); val pet by rememberUpdatedState(onPet); val hl by rememberUpdatedState(onHold)
    LaunchedEffect(petStamp) { if (petStamp > 0) { delay(900); petting = false } }
    val showEx = if (petting) Ex.LOVE else if (hold > 0.55f) Ex.EXCITED else ex
    val showFx = if (petting) Fx.HEARTS else if (hold > 0.55f) Fx.SPARKLE else fx
    Box(modifier.width(width).pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val t0 = System.currentTimeMillis()
            var last = down.position; var stroke = 0f; var strokes = 0
            var fired = false; var away = false; var ticks = 0
            while (true) {
                val ev = withTimeoutOrNull(16L) { awaitPointerEvent() }
                val now = System.currentTimeMillis()
                if (ev != null) {
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) {
                        if (!fired && !away && now - t0 < 450L) {
                            Sfx.play("pop", 0.9f + Math.random().toFloat() * 0.4f)
                            sc.launch { sq.snapTo(1f); sq.animateTo(0f, spring<Float>(dampingRatio = 0.3f, stiffness = 380f)) }
                            tap()
                        }
                        break
                    }
                    val d = c.position - last; last = c.position
                    if ((c.position - down.position).getDistance() > slop * 2.5f) away = true
                    if (away && !fired) {
                        hold = 0f
                        stroke += abs(d.x) + abs(d.y) * 0.5f
                        if (stroke > 110f) { stroke = 0f; strokes++; petting = true; petStamp++; Sfx.blip(0.7f + Math.random().toFloat() * 0.2f, 1f); pet(strokes) }
                    }
                }
                if (!fired && !away) {
                    val p = ((now - t0) / 1100f).coerceIn(0f, 1f)
                    hold = if (now - t0 < 220L) 0f else p
                    val tk = (p * 4f).toInt()
                    if (tk > ticks && tk < 4) { ticks = tk; Sfx.play("charge", 0.8f + 0.25f * tk, 0.7f) }
                    if (p >= 1f) {
                        fired = true; hold = 0f
                        Sfx.play("zap", 1.2f, 0.8f)
                        sc.launch { burst.snapTo(1f); burst.animateTo(0f, tween(550)) }
                        hl()
                    }
                }
            }
            hold = 0f
        }
    }, contentAlignment = Alignment.Center) {
        RenillaSprite(showEx, if (petting) false else talking,
            Modifier.fillMaxWidth().graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = 1f - 0.16f * sq.value; scaleX = 1f + 0.1f * sq.value },
            rev, showFx, hold, hold)
        if (hold > 0f) {
            HoldRing(hold, a, Modifier.requiredSize(width + 26.dp))
            Text(if (hold > 0.9f) "LINKING" else "HOLD", color = a, fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 2.sp,
                modifier = Modifier.align(Alignment.BottomCenter))
        }
        if (burst.value > 0f) Canvas(Modifier.requiredSize(width + 26.dp)) {
            val e = 1f - burst.value
            drawCircle(Color.White.copy(alpha = burst.value * 0.8f), size.minDimension / 2 * (0.7f + 1.6f * e), style = Stroke(5f * burst.value + 1f))
            drawCircle(a.copy(alpha = burst.value * 0.5f), size.minDimension / 2 * (0.5f + 1.1f * e), style = Stroke(3f))
        }
    }
}

fun pokeFor(n: Int): RLine = when {
    n >= 12 -> RLine(Ex.STAR, "That's 12 boops. New record. I'm framing it.")
    n >= 9 -> RLine(Ex.DIZZY, "Mmmh... room... spinning... one more boop and I vanish.")
    n >= 7 -> RLine(Ex.ANNOYED, "Seven! SEVEN boops! Do I look like a doorbell?!")
    n == 5 -> RLine(Ex.SURPRISED, "Hey hey hey! Five in a row?! Slow down, choom!")
    n == 3 -> RLine(Ex.ANNOYED, "Okay okay, that's three. I felt every one.")
    else -> REN_POKE.random()
}
val REN_WAKE = listOf(RLine(Ex.SURPRISED, "Huh?! I wasn't sleeping! I was... buffering."), RLine(Ex.WORRIED, "Zzz- wha? Is something on fire?"),
    RLine(Ex.HAPPY, "Mmh... oh! You're back. I had the weirdest dream about scanlines."))
val REN_IDLE = listOf(RLine(Ex.THINK, "Psst. The sliders are fun. Just saying."), RLine(Ex.HAPPY, "Tap a pixel question mark. I get lonely."),
    RLine(Ex.SMUG, "Tap me. Pet me. Hold me. I have range."), RLine(Ex.WINK, "Hold me down for a bit. Something happens. Maybe."),
    RLine(Ex.THINK, "Do you ever wonder why cats get a whole menu? Me neither. I'm just glad."))
val REN_COLOR = listOf(RLine(Ex.EXCITED, "Ooh, new accent! Fancy."), RLine(Ex.SMUG, "That color suits you, choom."),
    RLine(Ex.STAR, "Hue shift detected. I approve."), RLine(Ex.SURPRISED, "Whoa, my eyes! ...Good whoa."))
val REN_MUSIC = listOf(RLine(Ex.EXCITED, "Music! Now we're talking.", Fx.NOTES), RLine(Ex.HAPPY, "Ohhh, a bop. Turn it up a notch.", Fx.NOTES))
val REN_SCAN = listOf(RLine(Ex.SMUG, "Scanlines flipped. CRT nostalgia: adjusted."), RLine(Ex.THINK, "Retro or clean? Both look good on me."))

@Composable fun RenillaBubble(talk: RenillaTalk, edge: Color, nameCol: Color, size: Int, modifier: Modifier = Modifier) {
    val blink by rememberInfiniteTransition(label = "bb").animateFloat(initialValue = 1f, targetValue = 0f,
        animationSpec = infiniteRepeatable(inf<Float>(500), RepeatMode.Reverse), label = "bb2")
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.border(1.dp, Color.White.copy(alpha = 0.85f), shape).background(Color(0xF2000000), shape).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text("RENILLA", color = Color.White.copy(alpha = 0.55f), fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(4.dp))
        Box {
            // the full line is laid out invisibly so the bubble does not resize while typing
            Text(talk.full, color = Color.Transparent, fontFamily = FontFamily.Monospace, fontSize = size.sp, lineHeight = (size + 4).sp)
            Text(talk.text, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = size.sp, lineHeight = (size + 4).sp)
        }
        Spacer(Modifier.height(3.dp))
        // blinking white LED = "tap for next"
        Box(Modifier.align(Alignment.End).size(6.dp)
            .graphicsLayer { alpha = if (talk.done && talk.full.isNotEmpty()) blink else 0f }
            .background(Color.White, CircleShape))
    }
}

// ---------------- dialogue ----------------
val REN_INTRO = listOf(
    RLine(Ex.EXCITED, "Oooh! A first time boot!"),
    RLine(Ex.HAPPY, "Name's Renilla, your assistant for.."),
    RLine(Ex.SMUG, "who knows how long, really!"),
    RLine(Ex.WINK, "If you need anything, I'll be in the settings menu!"),
    RLine(Ex.HAPPY, "I'm always open for visits!"))

val REN_GREET = listOf(
    RLine(Ex.HAPPY, "Heeey, choom! Look who finally dropped by!"),
    RLine(Ex.EXCITED, "You came back! I totally wasn't bored. ...Okay I was SO bored."),
    RLine(Ex.SMUG, "Settings, huh? Gonna rice this terminal to death? Preem."),
    RLine(Ex.WINK, "Knew you'd miss me. Everybody does."),
    RLine(Ex.HAPPY, "Welcome to my place! Don't touch anything. Kidding! Touch everything."),
    RLine(Ex.THINK, "Hmm, what are we breaking today? I'm listening."),
    RLine(Ex.SURPRISED, "Whoa, you startled me! I was napping on the scanlines."),
    RLine(Ex.EXCITED, "Tweak time! Tap any little question mark and I'll explain it!"),
    RLine(Ex.SMUG, "Poking around in the guts of the system. Bold. I like it."),
    RLine(Ex.HAPPY, "Hi hi hi! Need something? Tap a question mark and I'm all ears. Ears are kinda my whole thing."),
    RLine(Ex.ANNOYED, "You know knocking is a thing, right? ...Nah, I'm messing with you. Come in!"),
    RLine(Ex.WORRIED, "Nothing's on fire, is it? Please say nothing's on fire."),
    RLine(Ex.WINK, "Settings menu, my favorite hangout. Zero lag, maximum snacks."),
    RLine(Ex.HAPPY, "Another day, another vibe check. Yours is pretty nova, actually."))

val REN_POKE = listOf(
    RLine(Ex.SURPRISED, "Eep! Paws off the pixels!"),
    RLine(Ex.ANNOYED, "Hey! That's my face, choom."),
    RLine(Ex.HAPPY, "Hehe, that tickles!"),
    RLine(Ex.SMUG, "Boop me again and I start charging."),
    RLine(Ex.WINK, "Careful. I bite. Digitally."),
    RLine(Ex.THINK, "Did you need something, or just vibes?"))

val REN_CHAT = listOf(
    RLine(Ex.HAPPY, "Pro tip: TAB completes a command. SHIFT+TAB goes backwards through the matches. You're welcome."),
    RLine(Ex.SMUG, "Type 'hack' in the terminal. It does nothing useful. It's gorgeous."),
    RLine(Ex.THINK, "Fun fact: the cats in this terminal are all my cousins. Try cat1 to cat20."),
    RLine(Ex.EXCITED, "You can save your whole look with 'theme save <name>'. Future you says thanks!"),
    RLine(Ex.WINK, "Set a login PIN below if you've got secrets. I won't peek. Much."),
    RLine(Ex.HAPPY, "Type 'help all' if you ever feel lost. I get lost all the time. Nobody tells me."),
    RLine(Ex.WORRIED, "Please back up your stuff. I worry. It's a whole thing."))

val REN_HELP: Map<String, RLine> = mapOf(
    "bgm_sec" to RLine(Ex.THINK, "Background music! Pick any song from your PC and YOU hear it. I just vibe."),
    "bgm_btns" to RLine(Ex.HAPPY, "CHOOSE FILE picks the track. PLAY/PAUSE and STOP do what they say. Wow, so complicated."),
    "bgm_vol" to RLine(Ex.HAPPY, "Music volume. Crank it. Your neighbors love you."),
    "uisync_btn" to RLine(Ex.EXCITED, "UI SYNC makes the whole screen bop to the beat of your music! Pick a track with CHOOSE FILE first so I can map its beats.", Fx.NOTES),
    "uisync_level" to RLine(Ex.SMUG, "How hard the bop hits. 10% is a gentle nod, 100% is a full headbang. Your eyes, your call."),
    "uisync_lag" to RLine(Ex.THINK, "If the bop lands a hair before or after you hear the beat, nudge this. Bluetooth headphones usually need more, like 200 MS."),
    "sfx_sec" to RLine(Ex.EXCITED, "Interface sounds! Beeps, boops, clicks. Every good terminal needs a soundtrack to its own panic."),
    "sfx_toggle" to RLine(Ex.SMUG, "Flip the beeps on or off. No judgment. Okay, a little judgment."),
    "sfx_vol" to RLine(Ex.HAPPY, "How loud the clicks are. My voice follows it too, so don't mute me, choom."),
    "theme_sec" to RLine(Ex.EXCITED, "Pick your accent color! Everything glows in whatever you tap. Pretty? Pretty."),
    "display_sec" to RLine(Ex.THINK, "Display stuff. Scanlines give it that old CRT look, the globe is the spinning planet."),
    "display_btns" to RLine(Ex.SMUG, "SCANLINES = retro glow. GLOBE = spinning planet. Both optional. Both cool."),
    "fontsize" to RLine(Ex.HAPPY, "Terminal text size. Squinting is not a personality. Make it bigger."),
    "ui_sec" to RLine(Ex.THINK, "Interface scale and animation speed. Big knobs for the whole look."),
    "uiscale" to RLine(Ex.HAPPY, "Scales the ENTIRE interface. It applies when you let go, so no panicking mid-slide."),
    "animspeed" to RLine(Ex.THINK, "How fast animations run. Zero turns them off. Zero also turns me off a little. Rude."),
    "panelfill" to RLine(Ex.HAPPY, "How solid the panel backgrounds are. More fill is easier to read over a wild wallpaper."),
    "colors_sec" to RLine(Ex.EXCITED, "Custom colors! Mix your own accent, then save it with 'theme save <name>'."),
    "colorpick" to RLine(Ex.EXCITED, "The big square is saturation and brightness, the rainbow bar is hue. COPY and PASTE move a #RRGGBB code. Then 'theme save <name>'."),
    "hue" to RLine(Ex.HAPPY, "Hue slides the accent around the rainbow. Pick a lane."),
    "sat" to RLine(Ex.SMUG, "Saturation. Low is moody and washed out, high is full neon. Go loud."),
    "bright" to RLine(Ex.WORRIED, "Brightness of the accent. Too low and you lose your text. Ask me how I know."),
    "bglevel" to RLine(Ex.THINK, "Background level. Darker is moodier. Lighter is... a choice."),
    "images_sec" to RLine(Ex.EXCITED, "Wallpaper, intro logo and custom fonts. Make this terminal yours, choom."),
    "bgimg_btns" to RLine(Ex.HAPPY, "BACKGROUND IMAGE / GIF sets a wallpaper behind the UI. GIFs actually move! CLEAR removes it. Dramatic breakup energy."),
    "imgopacity" to RLine(Ex.THINK, "How visible the wallpaper is. Turn it down so you can still read stuff."),
    "logo_btns" to RLine(Ex.HAPPY, "Swap the intro logo for your own picture or GIF. CLEAR brings the text one back."),
    "font_btns" to RLine(Ex.SMUG, "Pick a .ttf or .otf file, then USE CUSTOM FONT to wear it. Fashion for terminals."),
    "profile_sec" to RLine(Ex.EXCITED, "Sound profile! edex is clean, retro is chunky, soft is gentle, mech is clacky."),
    "profile_btns" to RLine(Ex.HAPPY, "Brackets show the profile you're on. Try them all. I'll wait. I won't, but try them."),
    "typing_btns" to RLine(Ex.THINK, "TYPING toggles key clicks. TEST plays every sound. RESTART AUDIO fixes it when sound randomly dies."),
    "bgpre_sec" to RLine(Ex.HAPPY, "Preset background shades. Tap a swatch, instant mood."),
    "scan_strength" to RLine(Ex.SMUG, "Scanline strength. Zero is clean, high is full retro CRT."),
    "layout_sec" to RLine(Ex.THINK, "Show or hide the side panels, the status bar and the intro."),
    "layout_panels" to RLine(Ex.HAPPY, "LEFT is system stats, RIGHT is network and files. Hide them for a cleaner screen."),
    "intro_sec" to RLine(Ex.EXCITED, "Everything about the boot animation lives here: glitch amount, the old-school boot, and the intro colors."),
    "intro_glitch" to RLine(Ex.SMUG, "How glitchy the new intro gets. Zero is clean and calm, one is normal, two is basically a haunted CRT."),
    "intro_toggles" to RLine(Ex.THINK, "INTRO turns the whole boot animation on or off. LEGACY BOOT swaps in the original text-only boot instead."),
    "intro_colors" to RLine(Ex.HAPPY, "MAIN is the big color, it follows your accent until you pick one. 2ND is the stripes and RGB ghosts. RESET puts both back."),
    "intro_preview" to RLine(Ex.WINK, "Plays the boot right now so you can see your changes."),
    "layout_status" to RLine(Ex.WINK, "STATUS is the little bar at the bottom. INTRO is the boot animation. I love the intro, just saying."),
    "fontcur_sec" to RLine(Ex.HAPPY, "Font family and cursor shape. Tiny details, big vibes."),
    "font_family" to RLine(Ex.THINK, "Mono, sans or serif. Mono keeps everything lined up. Terminals like order."),
    "cursor_style" to RLine(Ex.SMUG, "BLOCK, LINE or BAR. What the blinking thing looks like. Block is classic."),
    "shizuku_sec" to RLine(Ex.WORRIED, "ADMIN mode runs every command as Administrator. Windows asks permission (UAC) first. Feel dangerous responsibly."),
    "shizuku_btns" to RLine(Ex.THINK, "STATUS shows your rights. RESTART AS ADMIN relaunches me elevated. The shell buttons pick PowerShell, cmd or WSL."),
    "tools_sec" to RLine(Ex.HAPPY, "Handy stuff: help, changelog, updates."),
    "tools_help" to RLine(Ex.WINK, "HELP and CHANGELOG print into the terminal. Go read what I'm secretly proud of."),
    "tools_update" to RLine(Ex.THINK, "UPDATE loads a .nex pack. REPLAY BOOT shows the boot animation again."),
    "id_sec" to RLine(Ex.SMUG, "Your operator ID. Permanent name plus a key fingerprint. Can't be faked, can't be changed."),
    "id_btns" to RLine(Ex.HAPPY, "FRIENDS opens the friends page. COPY ID copies yours. DEBUG prints the report, send it when stuff breaks."),
    "pin_sec" to RLine(Ex.SMUG, "Login PIN: an extra lock for when the app opens. Totally optional. Totally smart."),
    "pin_toggle" to RLine(Ex.WINK, "Turns the PIN on or off. Turning it off asks for your current PIN. Nice try, sneaky."),
    "pin_set" to RLine(Ex.WORRIED, "SET or CHANGE your PIN. REMOVE deletes it for good. Don't forget it, I can't peek. Honest."),
    "pin_len" to RLine(Ex.THINK, "How many digits your NEXT new PIN has. It won't change a PIN you've already set."),
    "pin_resume" to RLine(Ex.HAPPY, "LOCK ON RETURN asks for the PIN again when you come back after leaving the app for a bit."),
    "ren_sec" to RLine(Ex.EXCITED, "That's me! Voice, replaying my intro, and chatting. Stuff you didn't know you needed."),
    "ren_voice" to RLine(Ex.SMUG, "Toggles my voice blips. Silence is golden, but I'm platinum."),
    "ren_replay" to RLine(Ex.WINK, "Replays my first-boot intro. Fan service, honestly."),
    "ren_talk" to RLine(Ex.STAR, "The Direct Link! Questions, games, jokes and bond levels. You can also hold me down for a sec to get in."),
    "ren_chat" to RLine(Ex.HAPPY, "Press it and I say something. Could be wise. Could be nonsense. Gamble."))

val LocalAsk = compositionLocalOf<(String) -> Unit> { { _ -> } }

/** pixelated 5x7 question mark: tap it and Renilla explains the setting next to it */
@Composable fun HelpQ(key: String, a: Color) {
    val ask = LocalAsk.current
    Box(Modifier.size(20.dp).border(1.dp, a.copy(alpha = 0.5f)).clickable { Sfx.play("tab"); ask(key) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(11.dp, 15.4.dp)) {
            val u = size.width / 5f
            val rows = listOf(".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#..")
            for (r in rows.indices) for (c in 0 until 5) if (rows[r][c] == '#') drawRect(a, Offset(c * u, r * u), Size(u, u))
        }
    }
}

@Composable fun QRow(key: String, a: Color, content: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        HelpQ(key, a)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/** first-boot scene: Renilla appears, scans in dot by dot, and introduces herself */
@Composable fun RenillaIntro(t: Term, edge: Color, nameCol: Color, onDone: () -> Unit) {
    val talk = remember { RenillaTalk() }
    var idx by remember { mutableStateOf(0) }
    var go by remember { mutableStateOf(false) }
    val rev by animateFloatAsState(if (go) 1f else 0f, tw(900, LinearEasing), label = "irev")
    LaunchedEffect(Unit) { delay(500); go = true; Sfx.play("open") }
    LaunchedEffect(idx, go) { if (go) talk.say(REN_INTRO[idx], t.renillaVoice) }
    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
        if (go) { if (!talk.done) talk.skip = true else if (idx < REN_INTRO.lastIndex) idx++ else onDone() }
    }, contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RenillaSprite(talk.ex, talk.talking, Modifier.width(170.dp), rev)
            if (go) RenillaBubble(talk, edge, nameCol, 13, Modifier.width(300.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).border(1.dp, edge).clickable { onDone() }.padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text("SKIP >>", color = edge, fontFamily = FontFamily.Monospace, fontSize = 10.sp) }
    }
}

// ---------------- PIN ----------------
@Composable private fun PinKey(label: String, c: Color, onClick: () -> Unit) {
    Box(Modifier.width(60.dp).height(34.dp).border(1.dp, c.copy(alpha = 0.6f)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Text(label, color = c, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

/** numeric PIN entry: on-screen pad plus hardware digits. Calls onDone with the full PIN, then clears itself. */
@Composable fun PinPad(c: Color, title: String, sub: String, len: Int, msg: String, onDone: (String) -> Unit, onCancel: (() -> Unit)? = null) {
    var entry by remember { mutableStateOf("") }
    val done by rememberUpdatedState(onDone)
    val sc = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    fun press(d: String) {
        if (entry.length >= len) return
        entry += d; Sfx.play("key")
        if (entry.length == len) { val e = entry; sc.launch { delay(140); done(e); entry = "" } }
    }
    fun back() { if (entry.isNotEmpty() && entry.length < len) entry = entry.dropLast(1) }
    Row(Modifier.fillMaxSize().focusRequester(fr).onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false
        else if (e.key == Key.Backspace) { back(); true }
        else if (e.utf16CodePoint in 48..57) { press(e.utf16CodePoint.toChar().toString()); true }
        else false
    }.focusable(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SText(title, c, 14, true)
            SText(sub, c.copy(alpha = 0.7f), 10)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until len) Box(Modifier.size(14.dp).border(2.dp, c).background(if (i < entry.length) c else Color.Transparent)) }
            if (msg.isNotEmpty()) SText(msg, YEL, 11, true)
            onCancel?.let { cb -> Box(Modifier.border(2.dp, c).clickable { Sfx.play("tab"); cb() }.padding(horizontal = 12.dp, vertical = 5.dp)) { SText("CANCEL", c, 11, true) } }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { d -> PinKey(d, c) { press(d) } } } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PinKey("CLR", c) { if (entry.length < len) entry = "" }
                PinKey("0", c) { press("0") }
                PinKey("⌫", c) { back() }
            }
        }
    }
}

/** settings flow: mode 1 = set/change, 2 = verify then turn off, 3 = verify then remove */
@Composable fun PinSetFlow(t: Term, a: Color) {
    val mode = t.pinMode
    var step by remember(mode) { mutableStateOf(if (mode == 1 && !t.pinHas) 1 else 0) }
    var first by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var tries by remember { mutableStateOf(0) }
    BackHandler(enabled = true) { t.pinMode = 0 }
    Box(Modifier.fillMaxSize().background(Color(0xF2000000))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        .safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.Center) {
        key(step) {
            val len = if (step == 0) Pin.len else t.pinNewLen
            val title = when (step) { 0 -> "ENTER CURRENT PIN"; 1 -> "CHOOSE A NEW PIN"; else -> "CONFIRM NEW PIN" }
            val sub = when (step) {
                0 -> if (mode == 2) "TO TURN THE LOGIN PIN OFF" else if (mode == 3) "TO REMOVE THE PIN" else "BEFORE CHANGING IT"
                1 -> "" + t.pinNewLen + " DIGITS"
                else -> "TYPE IT AGAIN"
            }
            PinPad(a, title, sub, len, msg, { e ->
                when (step) {
                    0 -> if (Pin.check(e)) {
                        Sfx.play("ok"); msg = ""
                        if (mode == 2) { t.pinDisabled(); t.pinMode = 0 } else if (mode == 3) { t.pinRemoved(); t.pinMode = 0 } else step = 1
                    } else { tries++; Sfx.play("err"); msg = "WRONG PIN"; if (tries >= 5) t.pinMode = 0 }
                    1 -> { first = e; msg = ""; step = 2 }
                    else -> if (e == first) { t.pinCreated(e); Sfx.play("ok"); t.pinMode = 0 } else { Sfx.play("err"); msg = "PINS DO NOT MATCH"; step = 1 }
                }
            }, { t.pinMode = 0 })
        }
    }
}

/** shown over everything when the app is opened again and "lock on return" is on */
@Composable fun PinLockOverlay(t: Term, a: Color) {
    var msg by remember { mutableStateOf("") }
    var tries by remember { mutableStateOf(0) }
    var lockUntil by remember { mutableStateOf(0L) }
    BackHandler(enabled = true) { }
    Box(Modifier.fillMaxSize().background(Color.Black)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        .safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.Center) {
        PinPad(a, "LOCKED // " + Identity.name.uppercase(), "ENTER YOUR " + Pin.len + "-DIGIT PIN", Pin.len, msg, { e ->
            if (System.currentTimeMillis() < lockUntil) msg = "LOCKED - WAIT"
            else if (Pin.check(e)) { Sfx.play("ok"); t.pinLockOverlay = false }
            else { tries++; Sfx.play("err"); msg = "ACCESS DENIED (" + tries + "/5)"
                if (tries >= 5) { lockUntil = System.currentTimeMillis() + 30000; tries = 0; msg = "TOO MANY ATTEMPTS - LOCKED 30s" } }
        })
    }
}

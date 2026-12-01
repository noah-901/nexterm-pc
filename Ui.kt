package com.nexterm
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

var BG by mutableStateOf(Color(0xFF080808))
var MONO by mutableStateOf<FontFamily>(FontFamily.Monospace)
val BOOT = listOf("NexTerm kernel v2.4 loading...", "vm_page_bootstrap: 987323 free pages and 53061 wired pages",
    "kext submap [0xffffff7f8072e000 - 0xffffff8000000000], 0x00000000", "zone leak detection enabled",
    "standard timeslicing quantum is 10000 us", "mig_table_max_displ = 74", "TSC Deadline Timer supported and enabled",
    "AppleACPICPU: ProcessorId=1 LocalApicId=0 Enabled", "calling mpo_policy_init for TMSafetyNet", "Security policy loaded",
    "Copyright (c) 2026 NexTerm. All rights reserved.", "mounting C:\\ ... OK", "mounting %APPDATA% ... OK",
    "probing UAC elevation ... done", "loading theme engine ... OK", "restoring session ... OK", "starting display server",
    "initializing globe renderer", "loading 60 command modules ... OK", "mounting virtual cats ... 20/20", "calibrating flux capacitor ... OK", "handshake complete", "BOOT SEQUENCE COMPLETE")

@Composable fun App(t: Term) {
    val actx = LocalContext.current
    val scope = rememberCoroutineScope()
    // file pickers: the native Windows dialog runs on a worker thread, the result is handled back on the UI thread
    fun pick(title: String, exts: List<String>?, onFile: (File) -> Unit) {
        t.pickerBusy = true
        scope.launch(Dispatchers.IO) {
            val f = pickFile(title, exts)
            if (f != null) withContext(Dispatchers.Main) { onFile(f) }
        }
    }
    LaunchedEffect(Unit) {
        t.onPickUpdate = { pick("Choose a .nex update pack", null) { t.onFilePicked(actx, it) } }
        // UiSync maps the beats of every newly picked track in the background (needed for UI SYNC)
        t.onPickMusic = { pick("Choose a music file (wav, mp3, ogg, flac)", AUDIO_EXTS) { t.setMusic(actx, it); UiSync.analyze(actx, it) } }
        t.onPickFont = { pick("Choose a font file", FONT_EXTS) { t.setFont(actx, it) } }
        // Term always gets the file (first frame = still fallback); Anim keeps the animated copy when the file is a GIF / animated WebP
        t.onPickBgImage = { pick("Choose a background image or GIF", IMAGE_EXTS) { Anim.import(actx, it, "bg"); t.setBgImage(actx, it) } }
        t.onPickLogo = { pick("Choose an intro logo image or GIF", IMAGE_EXTS) { Anim.import(actx, it, "logo"); t.setLogo(actx, it) } }
    }
    val a by animateColorAsState(t.accent, tw(500), label = "acc")
    LaunchedEffect(Unit) { UiSync.init(actx) }
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density * t.uiScale, base.fontScale)) {
        UiSyncDriver(t)
        // UI SYNC: the whole screen scales a little on every beat (scale is always >= 1, so no gaps show at the edges)
        Box(Modifier.fillMaxSize().graphicsLayer { val s = UiSync.scale; scaleX = s; scaleY = s }.background(BG).drawWithCache {
            // scanlines are built once as a single path (much cheaper than hundreds of rect draws per frame)
            val path = Path(); var y = 0f
            while (y < size.height) { path.addRect(Rect(0f, y, size.width, y + 1.5f)); y += 4f }
            onDrawWithContent { drawContent(); if (t.scanlines && t.scanAlpha > 0f) drawPath(path, Color.Black.copy(alpha = t.scanAlpha)) }
        }) {
            AnimGuard("bg", t.bgImage != null); AnimGuard("logo", t.logoImage != null)
            val gifBg = remember(Anim.bgVer) { Anim.has(actx, "bg") }
            val still: @Composable () -> Unit = { t.bgImage?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = t.bgImageAlpha) } }
            if (gifBg) AnimatedMedia("bg", Modifier.fillMaxSize(), t.bgImageAlpha, false, still) else still()
            if (t.setupStage != 99) Setup(t) else if (!t.booted) { val ia = if (t.introMain != 0) Color(t.introMain) else a; if (t.legacyBoot) LegacyBoot(t, ia) else Boot(t, ia) } else { Main(t, a); MenuOverlay(t, a); FriendsOverlay(t, a); ChangelogOverlay(t, a); RenillaHub(t, a) }
            if (t.setupStage == 99 && t.pinMode != 0) PinSetFlow(t, a)
            if (t.setupStage == 99 && t.pinLockOverlay) PinLockOverlay(t, a)
        }
    }
}

// =====================================================================================
//  BOOT INTRO  (cyberpunk / ULTRAKILL-ish: hazard stripes, CRT, glitch slices, pixel-built logo, slam)
//  Phase 0 = boot log, phase 2 = XORPEN splash (untouched), phase 1 = NexTerm logo
// =====================================================================================
private const val BI_W = 35
private const val BI_H = 24
private val BI_MARK = listOf(
    "..........##.......................",
    "..........##.......................",
    "........######.....................",
    "........######.....................",
    "..##....######.....................",
    "..##....######.....................",
    "######....####.....................",
    "######....####.....................",
    "######....####.....................",
    "######....####.....................",
    "########..####.....................",
    "########..####.....................",
    "####..##..####.....................",
    "####..##..####.....................",
    "####..######.......................",
    "####..######.......................",
    "####..######.......................",
    "####..######.......................",
    "####....####.......................",
    "####....####.......................",
    "####....####.......##############..",
    "####....####.......##############..",
    "..##.............####........######",
    "..##.............####........######"
)
private const val BI_GLYPHS = "#%&@01<>/|=+*░▒▓"

private class BiCell(val r: Int, val c: Int, val d: Float, val sx: Float, val sy: Float)
private val BI_CELLS: List<BiCell> = run {
    val out = ArrayList<BiCell>()
    for (r in BI_MARK.indices) for (c in 0 until BI_W) if (BI_MARK[r][c] == '#') {
        val rnd = kotlin.random.Random(r * 100 + c)
        out.add(BiCell(r, c, rnd.nextFloat() * 0.5f, (rnd.nextFloat() - 0.5f) * 1.8f, (rnd.nextFloat() - 0.5f) * 3.2f))
    }
    out
}

private fun biScr(s: String, p: Float, r: kotlin.random.Random): String {
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(if (ch == ' ' || r.nextFloat() > p) ch else BI_GLYPHS[r.nextInt(BI_GLYPHS.length)])
    return sb.toString()
}

/** slanted hazard stripes, marching with off */
private fun DrawScope.biHazard(col: Color, y: Float, h: Float, off: Float) {
    val w = h * 1.4f
    val period = w * 2f
    var x = -period * 2f + ((off % period) + period) % period
    while (x < size.width + period) {
        val p = Path()
        p.moveTo(x, y + h); p.lineTo(x + w, y + h); p.lineTo(x + w + h, y); p.lineTo(x + h, y); p.close()
        drawPath(p, col)
        x += period
    }
}

@Composable private fun BiBackdrop(a: Color, march: Float, logo: Boolean, seed: Int, gl: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val gc = a.copy(alpha = 0.06f)
        val step = 36.dp.toPx()
        var x = 0f; while (x < size.width) { drawLine(gc, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
        var y = 0f; while (y < size.height) { drawLine(gc, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        val h = 8.dp.toPx()
        biHazard(BIRED.copy(alpha = 0.85f), 0f, h, march * h * 2.8f)
        biHazard(BIRED.copy(alpha = 0.85f), size.height - h, h, -march * h * 2.8f)
        if (logo) {   // big translucent slash behind the logo
            val p = Path()
            val cx = size.width * 0.5f
            p.moveTo(cx - size.width * 0.10f, size.height); p.lineTo(cx + size.width * 0.02f, size.height)
            p.lineTo(cx + size.width * 0.18f, 0f); p.lineTo(cx + size.width * 0.06f, 0f); p.close()
            drawPath(p, BIRED.copy(alpha = 0.07f + 0.05f * gl))
        }
    }
}

@Composable private fun BiCrt(seed: Int, gl: Float, sweep: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val lh = 1.dp.toPx(); val step = 3.dp.toPx()
        var y = 0f
        while (y < size.height) { drawRect(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, lh)); y += step }
        val by = size.height * sweep
        drawRect(Color.White.copy(alpha = 0.04f), Offset(0f, by), Size(size.width, size.height * 0.10f))
        drawRect(Color.White.copy(alpha = 0.10f), Offset(0f, by + size.height * 0.10f), Size(size.width, 2.dp.toPx()))
        val v = size.height * 0.05f
        for (i in 0 until 6) {   // vignette
            val al = 0.07f * (6 - i)
            drawRect(Color.Black.copy(alpha = al), Offset(0f, i * v / 6f), Size(size.width, v / 6f))
            drawRect(Color.Black.copy(alpha = al), Offset(0f, size.height - (i + 1) * v / 6f), Size(size.width, v / 6f))
        }
        if (gl > 0f) {   // tear bands
            val r = kotlin.random.Random(seed)
            repeat((2 + gl * 5f).toInt()) {
                val yy = r.nextFloat() * size.height; val hh = r.nextFloat() * size.height * 0.05f + 2f
                drawRect((if (r.nextBoolean()) BIRED else Color.White).copy(alpha = 0.10f + 0.12f * gl), Offset(0f, yy), Size(size.width, hh))
                drawRect(Color.White.copy(alpha = 0.18f * gl), Offset(r.nextFloat() * size.width * 0.6f, yy), Size(size.width * (0.1f + r.nextFloat() * 0.4f), hh * 0.5f))
            }
        }
    }
}

@Composable private fun BiHud(a: Color, p: Float, slam: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val m = 12.dp.toPx() + 6.dp.toPx(); val l = 34.dp.toPx() * p; val sw = 2.dp.toPx()
        val c = a.copy(alpha = 0.85f)
        val w = size.width; val h = size.height
        drawLine(c, Offset(m, m), Offset(m + l, m), sw); drawLine(c, Offset(m, m), Offset(m, m + l), sw)
        drawLine(c, Offset(w - m, m), Offset(w - m - l, m), sw); drawLine(c, Offset(w - m, m), Offset(w - m, m + l), sw)
        drawLine(c, Offset(m, h - m), Offset(m + l, h - m), sw); drawLine(c, Offset(m, h - m), Offset(m, h - m - l), sw)
        drawLine(c, Offset(w - m, h - m), Offset(w - m - l, h - m), sw); drawLine(c, Offset(w - m, h - m), Offset(w - m, h - m - l), sw)
        if (slam > 0.001f && slam < 0.999f) {   // slam shockwave + laser lines
            val k = 0.1f + 1.3f * slam
            drawRect(Color.White.copy(alpha = (1f - slam) * 0.55f), Offset(w * (0.5f - k / 2f), h * (0.5f - k / 2f)), Size(w * k, h * k), style = Stroke(width = 3.dp.toPx()))
            val d = slam * h * 0.5f
            drawRect(BIRED.copy(alpha = (1f - slam) * 0.8f), Offset(0f, h * 0.5f - d), Size(w, 2.dp.toPx()))
            drawRect(BIRED.copy(alpha = (1f - slam) * 0.8f), Offset(0f, h * 0.5f + d), Size(w, 2.dp.toPx()))
        }
    }
}

/** the pixel N_ mark: pixels fly in from everywhere and lock together, then it glitches (RGB split + sliced rows) */
@Composable private fun BiMark(asm: Float, seed: Int, gl: Float, a: Color, cursorOn: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(BI_W.toFloat() / BI_H)) {
        val cell = size.width / BI_W
        val dxRow = FloatArray(BI_H)
        if (gl > 0f) {
            val rr = kotlin.random.Random(seed)
            repeat(3) {
                val r0 = rr.nextInt(BI_H); val hh = 1 + rr.nextInt(4); val sh = (rr.nextFloat() - 0.5f) * cell * 12f * gl
                for (q in r0 until min(BI_H, r0 + hh)) dxRow[q] = sh
            }
        }
        val split = gl * cell * 2f
        val passes = if (gl > 0.05f) 3 else 1
        for (pass in 0 until passes) {
            val col = if (passes == 1) a else when (pass) { 0 -> BIRED.copy(alpha = 0.8f); 1 -> Color.White.copy(alpha = 0.55f); else -> a }
            val ox = if (passes == 3) (if (pass == 0) -split else if (pass == 1) split else 0f) else 0f
            for (m in BI_CELLS) {
                if (m.c >= 16 && asm >= 1f && !cursorOn) continue     // the underscore blinks like a cursor
                val local = ((asm - m.d) / 0.5f).coerceIn(0f, 1f)
                if (local <= 0f) continue
                val e = 1f - (1f - local) * (1f - local) * (1f - local)
                val x = m.c * cell + m.sx * size.width * (1f - e) + dxRow[m.r] + ox
                val y = m.r * cell + m.sy * size.height * (1f - e)
                drawRect(col.copy(alpha = col.alpha * local), Offset(x, y), Size(cell + 0.7f, cell + 0.7f))
            }
        }
    }
}

/** NEXTERM: each letter smashes in big and snaps down, with RGB ghosts and random glyph flicker */
@Composable private fun BiWordmark(letters: Int, seed: Int, gl: Float, a: Color) {
    Row(horizontalArrangement = Arrangement.Center) {
        "NEXTERM".forEachIndexed { i, ch ->
            val s by animateFloatAsState(if (i < letters) 1f else 0f, tw(200, LinearOutSlowInEasing), label = "bw$i")
            val flick = gl > 0.4f && i < letters && kotlin.random.Random(seed + i * 31).nextInt(3) == 0
            val shown = if (flick) BI_GLYPHS[kotlin.random.Random(seed * 3 + i).nextInt(BI_GLYPHS.length)].toString() else ch.toString()
            val g = (1f - s) * 12f + gl * 7f
            Box(Modifier.padding(horizontal = 2.dp).graphicsLayer { val k = 1f + 1.5f * (1f - s); scaleX = k; scaleY = k; alpha = s }) {
                if (g > 0.5f) {
                    Text(shown, color = BIRED.copy(alpha = 0.75f), fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 50.sp, modifier = Modifier.offset(x = (-g).dp))
                    Text(shown, color = Color.White.copy(alpha = 0.5f), fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 50.sp, modifier = Modifier.offset(x = g.dp))
                }
                Text(shown, color = a, fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 50.sp)
            }
        }
    }
}

@Composable fun Boot(t: Term, a: Color) {
    val shown = remember { mutableStateListOf<String>() }
    var cur by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(0) }
    var letters by remember { mutableStateOf(0) }
    var tag by remember { mutableStateOf("") }
    var tailG by remember { mutableStateOf("") }
    var prog by remember { mutableStateOf(0f) }
    var splashDone by remember { mutableStateOf(false) }
    var seed by remember { mutableStateOf(1) }
    var gl by remember { mutableStateOf(0f) }
    var shk by remember { mutableStateOf(Offset.Zero) }
    var flash by remember { mutableStateOf(0f) }
    var cursorOn by remember { mutableStateOf(true) }
    val asm = remember { Animatable(0f) }
    val slam = remember { Animatable(0f) }
    val hud = remember { Animatable(0f) }
    val pa by animateFloatAsState(prog, tw(150), label = "p")
    val fx = ANIM > 0f
    val gk = t.introGlitch   // glitch slider: scales every burst, tear, RGB split and shake
    val fxT = rememberInfiniteTransition(label = "bootfx")
    val sweep by fxT.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "sw")
    val march by fxT.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "mr")

    LaunchedEffect(Unit) {   // random glitch bursts, the whole time
        while (true) {
            delay((300..900).random().toLong())
            if (fx && gk > 0f) {
                repeat((2..6).random()) { seed = (0..1_000_000).random(); gl = (0.5f + kotlin.random.Random.nextFloat() * 0.5f) * gk; delay(45) }
                gl = 0f
            }
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(420); cursorOn = !cursorOn } }
    LaunchedEffect(Unit) { hud.animateTo(1f, tw(900)) }
    LaunchedEffect(Unit) {
        var tries = 0; while (!Sfx.isReady("boot") && tries++ < 15) delay(100); Sfx.play("boot")
        for ((i, l) in BOOT.withIndex()) {
            if (fx && gk > 0f) { cur = biScr(l, 0.6f * gk.coerceAtMost(1f), kotlin.random.Random(i)); delay(25) }
            cur = ""; shown.add(l); Sfx.play("line", 1f, 0.5f); prog = (i + 1f) / BOOT.size; delay((10..60).random().toLong())
        }
        delay(250); phase = 2
        while (!splashDone) delay(30)
        phase = 1; Sfx.play("logo")
        launch { hud.snapTo(0f); hud.animateTo(1f, tw(700)) }
        asm.animateTo(1f, tw(800))                       // pixels fly in and lock together
        Sfx.play("enter"); flash = 1f                    // SLAM
        launch { slam.snapTo(0f); slam.animateTo(1f, tw(650, LinearOutSlowInEasing)) }
        launch { var f = 1f; while (f > 0f) { f -= 0.12f; flash = f.coerceAtLeast(0f); delay(16) } }
        for (i in 0 until 10) {
            val k = (10 - i) * 1.6f
            shk = Offset((kotlin.random.Random.nextFloat() - 0.5f) * k * 2f * gk, (kotlin.random.Random.nextFloat() - 0.5f) * k * 2f * gk)
            seed = (0..1_000_000).random(); gl = (1f - i * 0.08f) * gk; delay(32)
        }
        shk = Offset.Zero; gl = 0f
        for (n in 1..7) {
            letters = n; Sfx.play("letter", 0.8f + 0.12f * n)
            shk = Offset((kotlin.random.Random.nextFloat() - 0.5f) * 8f * gk, (kotlin.random.Random.nextFloat() - 0.5f) * 8f * gk)
            seed = (0..1_000_000).random(); gl = 0.7f * gk; delay(60); gl = 0f; shk = Offset.Zero; delay(40)
        }
        val full = "ALL SYSTEMS NOMINAL // WELCOME BACK, " + t.callsign.uppercase()
        for (i in 1..full.length) { tag = full.take(i); tailG = if (i < full.length) "" + BI_GLYPHS.random() + BI_GLYPHS.random() else ""; delay(18) }
        tailG = ""
        delay(900); t.booted = true
    }
    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { t.booted = true }) {
        if (phase != 2) BiBackdrop(a, march, phase == 1, seed, gl)
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp).graphicsLayer { translationX = shk.x; translationY = shk.y }) {
            if (phase == 0) {
                val last = shown.takeLast(12)
                val base = shown.size - last.size
                Text((pa * 100f).toInt().toString().padStart(2, '0'), color = a.copy(alpha = 0.07f), fontFamily = MONO, fontWeight = FontWeight.Bold,
                    fontSize = 120.sp, modifier = Modifier.align(Alignment.CenterEnd))
                Column(Modifier.align(Alignment.TopStart).padding(top = 14.dp)) {
                    Text("NEXTERM", color = a, fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 6.sp)
                    Text("BOOT SEQUENCE // v" + APP_VERSION, color = BIRED, fontFamily = MONO, fontSize = 9.sp, letterSpacing = 3.sp)
                }
                Column(Modifier.align(Alignment.TopEnd).padding(top = 14.dp), horizontalAlignment = Alignment.End) {
                    Text((pa * 100f).toInt().toString() + "%", color = a, fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Canvas(Modifier.width(170.dp).height(10.dp)) {
                        val n = 24; val sw = size.width / n
                        for (i in 0 until n) drawRect(if (i < pa * n) a else a.copy(alpha = 0.15f), Offset(i * sw, 0f), Size(sw - 2.dp.toPx(), size.height))
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).graphicsLayer { translationX = if (gl > 0.6f) ((seed % 9) - 4) * 2f else 0f }) {
                    last.forEachIndexed { k, l ->
                        val newest = k == last.lastIndex && cur.isEmpty()
                        val ok = l.contains("OK") || l.contains("done") || l.contains("COMPLETE") || l.contains("20/20")
                        Row {
                            Text("%04X ".format((base + k) * 37 + 0x1000), color = a.copy(alpha = 0.3f), fontFamily = MONO, fontSize = 10.sp)
                            Text(l, color = if (newest) Color.White else if (ok) a else a.copy(alpha = 0.55f), fontFamily = MONO, fontSize = 11.sp)
                        }
                    }
                    if (cur.isNotEmpty()) Row {
                        Text("      ", fontFamily = MONO, fontSize = 10.sp)
                        Text(cur, color = BIRED, fontFamily = MONO, fontSize = 11.sp)
                    }
                }
            } else if (phase == 2) {
                XorpenSplash(a) { splashDone = true }
            } else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                val bctx = LocalContext.current
                val gifLogo = remember(Anim.logoVer) { Anim.has(bctx, "logo") }
                val gx = if (gl > 0.3f) ((seed % 13) - 6) * gl * 2f else 0f
                val la = asm.value.coerceAtLeast(letters / 7f)
                val stillLogo: @Composable () -> Unit = { t.logoImage?.let { Image(it, null, Modifier.height(110.dp).graphicsLayer { alpha = la; translationX = gx }) } }
                if (gifLogo) AnimatedMedia("logo", Modifier.height(110.dp).graphicsLayer { alpha = la; translationX = gx }, 1f, true, stillLogo)
                else if (t.logoImage != null) stillLogo() else {
                    BiMark(asm.value, seed, gl, a, cursorOn, Modifier.width(190.dp))
                    Spacer(Modifier.height(10.dp))
                    BiWordmark(letters, seed, gl, a)
                }
                Spacer(Modifier.height(10.dp))
                Box {
                    Text("ALL SYSTEMS NOMINAL // WELCOME BACK, " + t.callsign.uppercase(), color = Color.Transparent, fontFamily = MONO, fontSize = 12.sp, letterSpacing = 2.sp, softWrap = false)
                    Row {
                        Text(tag, color = a.copy(alpha = .9f), fontFamily = MONO, fontSize = 12.sp, letterSpacing = 2.sp, softWrap = false)
                        Text(tailG, color = BIRED, fontFamily = MONO, fontSize = 12.sp, letterSpacing = 2.sp, softWrap = false)
                    }
                }
                Text("v" + APP_VERSION + "  //  SIGNED BUILD", color = a.copy(alpha = .5f), fontFamily = MONO, fontSize = 10.sp, letterSpacing = 3.sp)
                Box(Modifier.padding(top = 10.dp).fillMaxWidth((letters / 7f) * 0.6f).height(2.dp).background(BIRED))
            }
        }
        if (phase != 2) {
            BiHud(a, hud.value, slam.value)
            BiCrt(seed, gl, sweep)
        }
        if (flash > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash * 0.55f)))
    }
}

// ---- legacy boot (the original text-only intro: scrolling log, then the NEXTERM wordmark). Toggle: MENU > INTRO > LEGACY BOOT ----
private val LEGACY_BOOT = listOf("NexTerm kernel v1.2 loading...", "vm_page_bootstrap: 987323 free pages and 53061 wired pages",
    "kext submap [0xffffff7f8072e000 - 0xffffff8000000000], 0x00000000", "zone leak detection enabled",
    "standard timeslicing quantum is 10000 us", "mig_table_max_displ = 74", "TSC Deadline Timer supported and enabled",
    "AppleACPICPU: ProcessorId=1 LocalApicId=0 Enabled", "calling mpo_policy_init for TMSafetyNet", "Security policy loaded",
    "Copyright (c) 2026 NexTerm. All rights reserved.", "mounting C:\\ ... OK", "mounting %APPDATA% ... OK",
    "probing UAC elevation ... done", "loading theme engine ... OK", "restoring session ... OK", "starting display server",
    "initializing globe renderer", "handshake complete", "BOOT SEQUENCE COMPLETE")

@Composable fun LegacyBoot(t: Term, a: Color) {
    val shown = remember { mutableStateListOf<String>() }
    var logo by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        for (l in LEGACY_BOOT) { shown.add(l); delay((15..110).random().toLong()) }
        delay(350); logo = true; delay(2000); t.booted = true
    }
    val p by animateFloatAsState(if (logo) 1f else 0f, tween(1200), label = "logo")
    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { t.booted = true }
        .safeDrawingPadding().padding(14.dp)) {
        if (!logo) Column(Modifier.align(Alignment.BottomStart)) {
            shown.takeLast(14).forEach { Text(it, color = a, fontFamily = MONO, fontSize = 11.sp) } }
        else Column(Modifier.align(Alignment.Center).alpha(p), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NEXTERM", color = a, fontFamily = MONO, fontWeight = FontWeight.Bold, fontSize = 54.sp, letterSpacing = (28 - 24 * p).sp)
            Text("v1.2  //  ALL SYSTEMS NOMINAL", color = a.copy(alpha = .7f), fontFamily = MONO, fontSize = 12.sp, letterSpacing = 3.sp)
            Box(Modifier.padding(top = 10.dp).fillMaxWidth(0.6f * p).height(2.dp).background(a))
        }
    }
}

class Live {
    var time by mutableStateOf(""); var date by mutableStateOf("")
    var cpu by mutableStateOf(0f); var ram by mutableStateOf(0f); var ramTxt by mutableStateOf("")
    var bat by mutableStateOf(0f); var batOk by mutableStateOf(true); var disk by mutableStateOf(0f); var diskTxt by mutableStateOf("")
    var rx by mutableStateOf(0L); var tx by mutableStateOf(0L); var up by mutableStateOf(0L)
    val cpuH = mutableStateListOf<Float>()
    val stream = mutableStateListOf<String>()
}

@Composable fun Main(t: Term, a: Color) {
    val live = remember { Live() }
    var fps by remember { mutableStateOf(0) }
    LaunchedEffect(t.debugFps) {
        if (t.debugFps) {
            var last = 0L; var n = 0; var acc = 0L
            while (true) { withFrameNanos { ns -> if (last != 0L) { acc += ns - last; n++; if (acc > 1_000_000_000L) { fps = (n * 1_000_000_000.0 / acc).roundToInt(); acc = 0L; n = 0 } }; last = ns } }
        }
    }
    val ctx = LocalContext.current
    var vis by remember { mutableStateOf(false) }
    var kb by remember { mutableStateOf(t.kbShown) }
    var input by remember { mutableStateOf("") }
    var hi by remember { mutableStateOf(-1) }
    val fade by animateFloatAsState(if (vis) 1f else 0f, tw(800), label = "fade")
    LaunchedEffect(Unit) {
        vis = true
        var lr = Stats.rx(); var lt = Stats.tx()
        val f1 = SimpleDateFormat("HH:mm:ss", java.util.Locale.US); val f2 = SimpleDateFormat("EEE dd MMM yyyy", java.util.Locale.US)
        while (true) {
            val d = java.util.Date(); live.time = f1.format(d); live.date = f2.format(d)
            live.cpu = Stats.cpu(); if (live.cpuH.size > 39) live.cpuH.removeAt(0); live.cpuH.add(live.cpu)
            val r = Stats.ram(ctx); live.ram = r.first.toFloat() / r.second; live.ramTxt = "${r.first}M"
            val bt = Stats.battery(ctx); live.batOk = bt >= 0; live.bat = if (bt < 0) 1f else bt / 100f
            val k = Stats.disk(); live.disk = k.first.toFloat() / k.second; live.diskTxt = "${k.first}/${k.second}G"
            val rx = Stats.rx(); val tx = Stats.tx()
            live.rx = (rx - lr).coerceAtLeast(0) / 1024; live.tx = (tx - lt).coerceAtLeast(0) / 1024; lr = rx; lt = tx
            live.up = Stats.uptime()
            if (live.stream.size > 6) live.stream.removeAt(0)
            live.stream.add((1..7).joinToString(" ") { "%02X".format((0..255).random()) })
            delay(1000)
        }
    }
    val eL = enterAnim(0); val eC = enterAnim(150); val eR = enterAnim(300)
    var cyc by remember { mutableStateOf(emptyList<String>()) }
    var cycI by remember { mutableStateOf(-1) }
    fun submit() { t.run(input); input = ""; hi = -1; cyc = emptyList() }
    // TAB cycles forward through the matching commands, SHIFT+TAB cycles backward
    fun tabComplete(back: Boolean) {
        if (input.isBlank() || ' ' in input) return
        if (cyc.isEmpty() || cycI !in cyc.indices || cyc[cycI] != input) {
            cyc = Cmds.matches(input)
            val p = cyc.indexOf(input)
            cycI = if (p >= 0) p else (if (back) 0 else -1)
        }
        if (cyc.isEmpty()) return
        cycI = ((cycI + (if (back) -1 else 1)) % cyc.size + cyc.size) % cyc.size
        input = cyc[cycI]
    }
    fun onKey(k: String) {
        when (k) {
            "ENTER" -> submit()
            "BS" -> input = input.dropLast(1)
            "TAB" -> tabComplete(false)
            "BTAB" -> tabComplete(true)
            "UP" -> if (t.history.isNotEmpty()) { hi = ((if (hi < 0) t.history.size else hi) - 1).coerceAtLeast(0); input = t.history[hi] }
            "DOWN" -> if (hi >= 0) { hi++; if (hi >= t.history.size) { hi = -1; input = "" } else input = t.history[hi] }
            else -> input += k
        }
    }
    Row(Modifier.fillMaxSize().alpha(fade).safeDrawingPadding().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (t.showLeft) Panel("SYSTEM", a, Modifier.width(138.dp).fillMaxHeight().graphicsLayer { translationX = -80f * (1f - eL); alpha = eL }) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Label(live.time, a, 22, true); Label(live.date, a, 9)
                Label("UPTIME ${live.up / 60}h ${live.up % 60}m", a, 9)
                Bar("CPU", live.cpu / 100f, "%.0f%%".format(live.cpu), a); Spark(live.cpuH, a)
                Bar("RAM", live.ram, live.ramTxt, a)
                Bar("BATT", live.bat, if (live.batOk) "${(live.bat * 100).toInt()}%" else "AC", a)
                Bar("DISK", live.disk, live.diskTxt, a)
                Label("NET ↓ ${live.rx} KB/s", a, 10); Label("NET ↑ ${live.tx} KB/s", a, 10)
                Label(if (t.isAdmin) "ADMIN: ACTIVE" else "ADMIN: OFF", a, 9)
                Label("— DATA STREAM —", a, 8); live.stream.forEach { Label(it, a, 8) }
                Label("— TOP CMDS —", a, 8); t.topCmds().forEach { Label(it, a, 8) }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer { translationY = 60f * (1f - eC); alpha = eC }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0..4) {
                    val on = t.tab == i
                    val bg = animateColorAsState(if (on) a else a.copy(alpha = .08f), tw(200), label = "tab").value
                    Box(Modifier.weight(1f).height(20.dp).border(1.dp, a.copy(alpha = .4f)).background(bg)
                        .clickable { Sfx.play("tab"); t.tab = i; t.refreshFiles(); t.save() }, contentAlignment = Alignment.Center) {
                        Text(if (i == 0) "MAIN SHELL" else "SHELL ${i + 1}", color = if (on) BG else a, fontFamily = MONO, fontSize = 9.sp) }
                }
                Box(Modifier.width(34.dp).height(20.dp).border(1.dp, a.copy(alpha = .4f)).clickable { kb = !kb; t.kbShown = kb; t.save() }, contentAlignment = Alignment.Center) {
                    Text("KB", color = a, fontFamily = MONO, fontSize = 9.sp) }
                Box(Modifier.width(34.dp).height(20.dp).border(1.dp, a.copy(alpha = .4f)).clickable { t.run("update") }, contentAlignment = Alignment.Center) {
                    Text("UP", color = a, fontFamily = MONO, fontSize = 9.sp) }
                Box(Modifier.width(44.dp).height(20.dp).border(1.dp, a.copy(alpha = .4f)).clickable { Sfx.play("open"); t.menuOpen = true }, contentAlignment = Alignment.Center) {
                    Text("MENU", color = a, fontFamily = MONO, fontSize = 9.sp) }
            }
            Panel("TERMINAL", a, Modifier.weight(1f).fillMaxWidth()) {
                val list = rememberLazyListState(); val lines = t.lines
                LaunchedEffect(lines.size, t.tab) { if (lines.isNotEmpty()) list.scrollToItem(lines.lastIndex) }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                    items(lines.size) { i ->
                        val al = remember { Animatable(if (i >= lines.size - 2) 0f else 1f) }
                        LaunchedEffect(Unit) { if (al.value < 1f) al.animateTo(1f, tw(220)) }
                        Text(lines.getOrElse(i) { "" }, color = a, fontFamily = MONO, fontSize = t.fontSize.sp, modifier = Modifier.graphicsLayer { alpha = al.value }) } }
                val fr = remember { FocusRequester() }
                LaunchedEffect(t.menuOpen, t.friendsOpen, t.renHubOpen, t.pinMode, t.pinLockOverlay) { delay(350); runCatching { fr.requestFocus() } }
                val blink by rememberInfiniteTransition(label = "b").animateFloat(initialValue = 1f, targetValue = 0f,
                    animationSpec = infiniteRepeatable(inf<Float>(550), RepeatMode.Reverse), label = "bl")
                Row(Modifier.fillMaxWidth().focusRequester(fr).onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else if (e.isCtrlPressed && !e.isAltPressed && e.key == Key.V) { input += pasteText(ctx).lineSequence().firstOrNull().orEmpty().filter { it.code >= 32 }; true }
                    else when (e.key) {
                        Key.Enter, Key.NumPadEnter -> { Sfx.play("enter"); submit(); true }
                        Key.Backspace -> { input = input.dropLast(1); true }
                        Key.Tab -> { Sfx.play("tab"); tabComplete(e.isShiftPressed); true }
                        Key.DirectionUp -> { onKey("UP"); true }
                        Key.DirectionDown -> { onKey("DOWN"); true }
                        else -> { val cp = e.utf16CodePoint; if (cp >= 32) { input += cpStr(cp); Sfx.play("key"); true } else false }
                    } }.focusable()) {
                    val m = TextStyleMono(a, t.fontSize)
                    Text("${t.promptText}› ", color = a, fontFamily = MONO, fontSize = m.sp, fontWeight = FontWeight.Bold)
                    Text(input, color = a, fontFamily = MONO, fontSize = m.sp)
                    Text(t.cursorCh, color = a, fontFamily = MONO, fontSize = m.sp, modifier = Modifier.graphicsLayer { alpha = blink })
                }
            }
            if (kb) Keyboard(a) { onKey(it) }
            if (t.showStatus) Label("NEXTERM v${APP_VERSION} BETA │ TAB ${t.tab + 1}/5 │ ${if (t.rawMode) "RAW" else if (t.isAdmin) "ADMIN" else "USER"} │ ${t.shellKind.uppercase()}${if (t.chatOn) " │ CHAT" else ""}${if (t.debugFps) " │ FPS $fps" else ""} │ ${live.time}", a, 8)
        }
        if (t.showRight) Panel("NETWORK / FILES", a, Modifier.width(150.dp).fillMaxHeight().graphicsLayer { translationX = 80f * (1f - eR); alpha = eR }) {
            if (t.showGlobe) Globe(a, Modifier.fillMaxWidth().height(96.dp))
            Label(t.cwds[t.tab].takeLast(24), a, 8)
            Label(if (t.bgmOn || t.player != null) "AUDIO: " + t.bgmName.take(16) else "AUDIO: IDLE", a, 8)
            LazyColumn(Modifier.weight(1f)) {
                items(t.files.size) { i ->
                    val f = t.files.getOrElse(i) { "" }
                    Text(if (f.endsWith("/")) "▸ $f" else "· $f", color = a, fontFamily = MONO, fontSize = 10.sp, maxLines = 1,
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (f.endsWith("/")) t.run("cd ${f.dropLast(1)}")
                            else t.openFile(f) }.padding(vertical = 1.dp))
                } }
        }
    }
}
fun TextStyleMono(a: Color, fs: Int) = fs

fun Modifier.corners(c: Color): Modifier = drawBehind {
    val l = 14f; val w = 3f; val x = size.width; val y = size.height
    drawLine(c, Offset(0f, 0f), Offset(l, 0f), w); drawLine(c, Offset(0f, 0f), Offset(0f, l), w)
    drawLine(c, Offset(x, 0f), Offset(x - l, 0f), w); drawLine(c, Offset(x, 0f), Offset(x, l), w)
    drawLine(c, Offset(0f, y), Offset(l, y), w); drawLine(c, Offset(0f, y), Offset(0f, y - l), w)
    drawLine(c, Offset(x, y), Offset(x - l, y), w); drawLine(c, Offset(x, y), Offset(x, y - l), w)
}

@Composable fun Panel(title: String, a: Color, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val pulse by rememberInfiniteTransition(label = "pp").animateFloat(initialValue = 0.2f, targetValue = 0.5f,
        animationSpec = infiniteRepeatable(inf<Float>(2600), RepeatMode.Reverse), label = "pp2")
    Column(modifier.background(BG.copy(alpha = PFILL)).drawBehind { drawRect(a.copy(alpha = pulse), style = Stroke(2f)) }.corners(a).padding(6.dp)) {
        Text(title, color = a.copy(alpha = .7f), fontFamily = MONO, fontSize = 8.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(3.dp)); content()
    }
}
@Composable fun Label(s: String, a: Color, size: Int = 10, bold: Boolean = false) =
    Text(s, color = a, fontFamily = MONO, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable fun Bar(l: String, f: Float, txt: String, a: Color) {
    val p by animateFloatAsState(f.coerceIn(0f, 1f), tw(700), label = "bar")
    Column {
        Row { Label(l, a, 9); Spacer(Modifier.weight(1f)); Label(txt, a, 9) }
        Box(Modifier.fillMaxWidth().height(4.dp).background(a.copy(alpha = .15f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(a)) }
    }
}
@Composable fun Spark(v: List<Float>, a: Color) {
    Canvas(Modifier.fillMaxWidth().height(24.dp).border(1.dp, a.copy(alpha = .2f))) {
        if (v.size > 1) { val dx = size.width / 39f
            for (i in 1 until v.size) drawLine(a, Offset((i - 1) * dx, size.height * (1 - v[i - 1] / 100f)), Offset(i * dx, size.height * (1 - v[i] / 100f)), 2f) }
    }
}

@Composable fun Globe(color: Color, modifier: Modifier) {
    val rot by rememberInfiniteTransition(label = "g").animateFloat(initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(inf<Float>(16000, LinearEasing)), label = "r")
    val pts = remember { buildList { for (la in -75..75 step 15) for (lo in 0 until 360 step 10) add(la.toFloat() to lo.toFloat()) } }
    Canvas(modifier) {
        val r = min(size.width, size.height) / 2 * 0.92f; val cx = size.width / 2; val cy = size.height / 2
        drawCircle(color.copy(alpha = .25f), r, Offset(cx, cy), style = Stroke(1.5f))
        for ((la, lo) in pts) {
            val phi = Math.toRadians(la.toDouble()); val th = Math.toRadians((lo + rot).toDouble())
            val x = cos(phi) * sin(th); val y = sin(phi); val z = cos(phi) * cos(th)
            if (z > 0) drawCircle(color.copy(alpha = (0.25 + 0.75 * z).toFloat()), 1.6f + z.toFloat() * 0.8f, Offset((cx + x * r).toFloat(), (cy - y * r).toFloat()))
        }
    }
}

private val SH = "1234567890-=[];',./".zip("!@#$%^&*()_+{}:\"<>?").toMap()
@Composable fun KeyCap(label: String, a: Color, modifier: Modifier, onClick: () -> Unit) {
    var down by remember { mutableStateOf(false) }
    // pointerInput(Unit) never restarts, so it must read the LATEST onClick/label, not the ones from the first composition
    val click by rememberUpdatedState(onClick)
    val lab by rememberUpdatedState(label)
    val bg by animateColorAsState(if (down) a else a.copy(alpha = .06f), tw(80), label = "k")
    Box(modifier.height(24.dp).border(1.dp, a.copy(alpha = .5f)).background(bg)
        .pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }, onTap = { Sfx.play(if (lab == "ENTER") "enter" else "key"); click() }) },
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 10.sp, fontFamily = MONO, color = if (down) BG else a, maxLines = 1) }
}
@Composable fun Keyboard(a: Color, onKey: (String) -> Unit) {
    var shift by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf("1234567890-=", "qwertyuiop[]", "asdfghjkl;'", "zxcvbnm,./").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { ch ->
                    val s = (if (shift) (SH[ch] ?: ch.uppercaseChar()) else ch).toString()
                    KeyCap(s, a, Modifier.weight(1f)) { onKey(s); shift = false } } } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            KeyCap(if (shift) "SHIFT•" else "SHIFT", a, Modifier.weight(1.6f)) { shift = !shift }
            KeyCap(if (shift) "⇤TAB" else "TAB", a, Modifier.weight(1.2f)) { onKey(if (shift) "BTAB" else "TAB"); shift = false }
            KeyCap("SPACE", a, Modifier.weight(3.8f)) { onKey(" ") }
            KeyCap("↑", a, Modifier.weight(1f)) { onKey("UP") }
            KeyCap("⌫", a, Modifier.weight(1.2f)) { onKey("BS") }
            KeyCap("ENTER", a, Modifier.weight(1.6f)) { onKey("ENTER") }
        }
    }
}

@Composable fun enterAnim(delayMs: Int): Float {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); go = true }
    return animateFloatAsState(if (go) 1f else 0f, tw(650, easing = FastOutSlowInEasing), label = "enter").value
}

@Composable fun Btn(label: String, a: Color, onClick: () -> Unit) {
    Box(Modifier.border(1.dp, a.copy(alpha = .6f)).clickable { Sfx.play("tab"); onClick() }.padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center) { Text(label, color = a, fontFamily = MONO, fontSize = 10.sp) }
}
@Composable fun Section(s: String, a: Color, help: String? = null) {
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s, color = a.copy(alpha = .6f), fontFamily = MONO, fontSize = 9.sp, letterSpacing = 2.sp)
        Spacer(Modifier.weight(1f))
        if (help != null) HelpQ(help, a)
    }
}
@Composable fun Stepper(title: String, pct: Int, a: Color, minus: () -> Unit, plus: () -> Unit, help: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (help != null) HelpQ(help, a)
        Label(title, a, 10); Spacer(Modifier.weight(1f)); Btn("-", a, minus); Label("$pct%", a, 10); Btn("+", a, plus)
    }
}

@Composable fun MenuOverlay(t: Term, a: Color) {
    BackHandler(enabled = t.menuOpen) { t.menuOpen = false }
    AnimatedVisibility(visible = t.menuOpen,
        enter = fadeIn(tw(200)) + slideInHorizontally(tw(300)) { it / 2 },
        exit = fadeOut(tw(150)) + slideOutHorizontally(tw(200)) { it / 2 }) {
        // Renilla lives only here: she pops in a moment after the menu opens, with a random greeting
        val talk = remember { RenillaTalk() }
        var here by remember { mutableStateOf(false) }
        var req by remember { mutableStateOf(0) }
        var line by remember { mutableStateOf<RLine?>(null) }
        LaunchedEffect(Unit) { delay(420); here = true; Sfx.play("ok"); delay(520); line = REN_GREET.random(); req++ }
        LaunchedEffect(req) { if (req > 0) line?.let { talk.say(it, t.renillaVoice) } }
        var sleeping by remember { mutableStateOf(false) }
        var lastAct by remember { mutableStateOf(System.currentTimeMillis()) }
        var taps by remember { mutableStateOf(0) }
        var lastTap by remember { mutableStateOf(0L) }
        var armed by remember { mutableStateOf(false) }
        fun say(l: RLine) { line = l; req++ }
        // returns true when the touch only woke her up
        fun touch(): Boolean { lastAct = System.currentTimeMillis(); if (sleeping) { sleeping = false; say(REN_WAKE.random()); return true }; return false }
        val ask: (String) -> Unit = { k -> if (here) { lastAct = System.currentTimeMillis(); sleeping = false; REN_HELP[k]?.let { say(it) } } }
        LaunchedEffect(here) { if (here) { delay(2500); armed = true } }
        // idle life: random remarks, then she dozes off
        LaunchedEffect(here) {
            var lastIdle = System.currentTimeMillis()
            while (here) {
                delay(1000)
                val now = System.currentTimeMillis()
                if (!sleeping && talk.done && now - lastAct > 24000L) sleeping = true
                else if (!sleeping && talk.done && now - lastAct > 9000L && now - lastIdle > 13000L) { lastIdle = now; say(REN_IDLE.random()) }
            }
        }
        // she reacts when you change things
        LaunchedEffect(t.accent) { if (armed) { delay(900); lastAct = System.currentTimeMillis(); sleeping = false; say(REN_COLOR.random()) } }
        LaunchedEffect(t.bgmOn) { if (armed && t.bgmOn) { delay(500); lastAct = System.currentTimeMillis(); sleeping = false; say(REN_MUSIC.random()) } }
        LaunchedEffect(t.scanlines) { if (armed) { delay(500); lastAct = System.currentTimeMillis(); sleeping = false; say(REN_SCAN.random()) } }
        val pop by animateFloatAsState(if (here) 1f else 0f, spring<Float>(dampingRatio = 0.42f, stiffness = 170f), label = "pop")
        val rev by animateFloatAsState(if (here) 1f else 0f, tw(800, LinearEasing), label = "rev")
        CompositionLocalProvider(LocalAsk provides ask) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { t.menuOpen = false }
            .safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.CenterEnd) {
            if (here) Row(Modifier.align(Alignment.BottomStart).padding(end = 312.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RenillaPet(if (sleeping) Ex.SLEEPY else talk.ex, talk.talking, if (sleeping) Fx.ZZZ else talk.fx, 104.dp, rev, a,
                        Modifier.graphicsLayer { translationY = (1f - pop) * 320f },
                        onTap = {
                            val now = System.currentTimeMillis()
                            taps = if (now - lastTap < 1800L) taps + 1 else 1; lastTap = now
                            if (!touch()) say(pokeFor(taps))
                        },
                        onPet = { n ->
                            lastAct = System.currentTimeMillis(); sleeping = false
                            if (n == 2) say(RLine(Ex.LOVE, "Mmmh... *purrs* ...Don't stop.", Fx.HEARTS))
                            else if (n == 6) say(RLine(Ex.LOVE, "Okay okay, I'm melting. Best. Day. Ever.", Fx.HEARTS))
                            else if (n == 12) say(RLine(Ex.STAR, "You're a certified cat whisperer. Take a bow.", Fx.SPARKLE))
                        },
                        onHold = { touch(); t.renHubOpen = true })
                    if (t.renVisits < 2) Text("TAP · PET · HOLD", color = a.copy(alpha = 0.5f), fontFamily = MONO, fontSize = 7.sp, letterSpacing = 1.sp)
                }
                if (talk.full.isNotEmpty()) RenillaBubble(talk, a, a, 11, Modifier.weight(1f, fill = false).widthIn(max = 250.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { talk.skip = true })
            }
            Panel("SETTINGS", a, Modifier.width(300.dp).fillMaxHeight().background(BG)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Section("BACKGROUND MUSIC", a, "bgm_sec")
                    Label("FILE: " + t.bgmName.take(30), a, 10)
                    QRow("bgm_btns", a) {
                        Btn("CHOOSE FILE", a) { t.onPickMusic?.invoke() }
                        Btn(if (t.bgmOn) "PAUSE" else "PLAY", a) { t.toggleMusic() }
                        Btn("STOP", a) { t.stopMusic() }
                    }
                    Stepper("VOLUME", (t.bgmVol * 100).roundToInt(), a, { t.changeBgmVol(t.bgmVol - 0.1f) }, { t.changeBgmVol(t.bgmVol + 0.1f) }, "bgm_vol")
                    val sctx = LocalContext.current
                    QRow("uisync_btn", a) { Btn(if (UiSync.on) "UI SYNC: ON" else "UI SYNC: OFF", a) { UiSync.toggle(sctx) } }
                    Stepper("SYNC INTENSITY", UiSync.level * 10, a, { UiSync.setLevel(sctx, UiSync.level - 1) }, { UiSync.setLevel(sctx, UiSync.level + 1) }, "uisync_level")
                    QRow("uisync_lag", a) {
                        Btn("-", a) { UiSync.setLag(sctx, UiSync.lag - 25) }
                        Label("SYNC DELAY " + UiSync.lag + " MS", a, 10)
                        Btn("+", a) { UiSync.setLag(sctx, UiSync.lag + 25) }
                    }
                    Label(UiSync.status, a, 8)
                    Section("INTERFACE SOUNDS", a, "sfx_sec")
                    QRow("sfx_toggle", a) { Btn(if (t.sfxOn) "ENABLED" else "DISABLED", a) { t.sfxSet(on = !t.sfxOn) } }
                    Stepper("VOLUME", (t.sfxVol * 100).roundToInt(), a, { t.sfxSet(v = t.sfxVol - 0.1f) }, { t.sfxSet(v = t.sfxVol + 0.1f) }, "sfx_vol")
                    Section("THEME", a, "theme_sec")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (THEMES.map { it.key to Color(it.value) } + t.customThemes.map { it.key to Color(it.value) }).forEach { (nm, c) ->
                            Box(Modifier.size(26.dp).background(c).border(1.dp, if (c == t.accent) Color.White else Color.Transparent)
                                .clickable { Sfx.play("tab"); t.applyTheme(nm) })
                        }
                    }
                    Section("DISPLAY", a, "display_sec")
                    QRow("display_btns", a) {
                        Btn("SCANLINES", a) { t.scanlines = !t.scanlines; t.save() }
                        Btn("GLOBE", a) { t.showGlobe = !t.showGlobe; t.save() }
                    }
                    Stepper("FONT SIZE", t.fontSize, a, { t.fontSize = (t.fontSize - 1).coerceIn(8, 24); t.save() }, { t.fontSize = (t.fontSize + 1).coerceIn(8, 24); t.save() }, "fontsize")
                    Section("INTERFACE", a, "ui_sec")
                    var tmpScale by remember(t.uiScale) { mutableStateOf(t.uiScale) }
                    SliderRow("UI SCALE (applies on release)", tmpScale, 0.6f..1.6f, a, { tmpScale = it }, { t.uiScale = tmpScale; t.save() }, "uiscale")
                    var tmpAnim by remember(t.animScale) { mutableStateOf(t.animScale) }
                    SliderRow("ANIMATION SPEED (0 = off)", tmpAnim, 0f..2f, a, { tmpAnim = it }, { t.animScale = tmpAnim; ANIM = tmpAnim; t.save() }, "animspeed")
                    SliderRow("PANEL FILL", PFILL, 0f..0.9f, a, { PFILL = it }, { t.save() }, "panelfill")
                    Section("CUSTOM COLORS", a, "colors_sec")
                    QRow("colorpick", a) { Label("ACCENT PICKER", a, 9) }
                    AccentPicker(t, a)
                    SliderRow("BACKGROUND LEVEL", BG.red, 0f..0.25f, a, { BG = Color(it, it, it * 1.08f) }, { t.save() }, "bglevel")
                    Label("save this look:  theme save <name>", a, 8)
                    Section("IMAGES", a, "images_sec")
                    val mctx0 = LocalContext.current
                    QRow("bgimg_btns", a) {
                        Btn("BACKGROUND IMAGE / GIF", a) { t.onPickBgImage?.invoke() }
                        Btn("CLEAR", a) { t.clearBg(); Anim.clear(mctx0, "bg") }
                    }
                    SliderRow("IMAGE OPACITY", t.bgImageAlpha, 0f..1f, a, { t.bgImageAlpha = it }, { t.save() }, "imgopacity")
                    QRow("logo_btns", a) {
                        Btn("INTRO LOGO / GIF", a) { t.onPickLogo?.invoke() }
                        Btn("CLEAR", a) { t.clearLogo(); Anim.clear(mctx0, "logo") }
                    }
                    QRow("font_btns", a) {
                        Btn("PICK FONT FILE", a) { t.onPickFont?.invoke() }
                        Btn("USE CUSTOM FONT", a) { t.run("font custom") }
                    }
                    Section("SOUND PROFILE", a, "profile_sec")
                    QRow("profile_btns", a) {
                        Sfx.profiles.forEach { pr -> Btn(if (t.sfxProfile == pr) "[" + pr + "]" else pr, a) { t.setProfile(pr) } } }
                    QRow("typing_btns", a) {
                        Btn(if (t.sfxKeys) "TYPING: ON" else "TYPING: OFF", a) { t.sfxKeys = !t.sfxKeys; Sfx.keys = t.sfxKeys; t.save() }
                        Btn("TEST", a) { t.testSound() }
                        Btn("RESTART AUDIO", a) { Sfx.reset(true) }
                    }
                    Section("BACKGROUND", a, "bgpre_sec")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0xFF05080C, 0xFF000000, 0xFF0B1220, 0xFF0A0F0A, 0xFF120A12, 0xFF1A1A1A).forEach { c ->
                            Box(Modifier.size(26.dp).background(Color(c)).border(1.dp, a.copy(alpha = .6f)).clickable { Sfx.play("tab"); BG = Color(c); t.save() }) }
                    }
                    Stepper("SCANLINES", (t.scanAlpha / 0.4f * 100).roundToInt(), a,
                        { t.scanAlpha = (t.scanAlpha - 0.04f).coerceIn(0f, 0.4f); t.scanlines = t.scanAlpha > 0f; t.save() },
                        { t.scanAlpha = (t.scanAlpha + 0.04f).coerceIn(0f, 0.4f); t.scanlines = true; t.save() }, "scan_strength")
                    Section("INTRO", a, "intro_sec")
                    QRow("intro_toggles", a) {
                        Btn(if (t.introOn) "INTRO: ON" else "INTRO: OFF", a) { t.introOn = !t.introOn; t.save() }
                        Btn(if (t.legacyBoot) "LEGACY BOOT: ON" else "LEGACY BOOT: OFF", a) { t.legacyBoot = !t.legacyBoot; t.save() }
                    }
                    var tmpGl by remember(t.introGlitch) { mutableStateOf(t.introGlitch) }
                    SliderRow("INTRO GLITCH (0 = none, 2 = extreme)", tmpGl, 0f..2f, a, { tmpGl = it }, { t.introGlitch = tmpGl; t.save() }, "intro_glitch")
                    var introPick by remember { mutableStateOf(0) }
                    QRow("intro_colors", a) {
                        Btn(if (introPick == 1) "MAIN COLOR [-]" else "MAIN COLOR", a) { introPick = if (introPick == 1) 0 else 1 }
                        Btn(if (introPick == 2) "2ND COLOR [-]" else "2ND COLOR", a) { introPick = if (introPick == 2) 0 else 2 }
                        Btn("RESET", a) { t.introMain = 0; t.introSec = RED.toArgb(); t.save() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(18.dp).background(if (t.introMain != 0) Color(t.introMain) else t.accent).border(1.dp, Color.White.copy(alpha = .8f)))
                        Label(if (t.introMain != 0) "MAIN: CUSTOM" else "MAIN: FOLLOWS ACCENT", a, 8)
                        Box(Modifier.size(18.dp).background(Color(t.introSec)).border(1.dp, Color.White.copy(alpha = .8f)))
                        Label("2ND", a, 8)
                    }
                    if (introPick == 1) ColorPicker(if (t.introMain != 0) Color(t.introMain) else t.accent, a, { t.introMain = it.toArgb() or (0xFF shl 24) }, { t.save() })
                    if (introPick == 2) ColorPicker(Color(t.introSec), a, { t.introSec = it.toArgb() or (0xFF shl 24) }, { t.save() })
                    QRow("intro_preview", a) { Btn("PREVIEW INTRO", a) { t.menuOpen = false; t.booted = false } }
                    Section("LAYOUT", a, "layout_sec")
                    QRow("layout_panels", a) {
                        Btn(if (t.showLeft) "LEFT: ON" else "LEFT: OFF", a) { t.showLeft = !t.showLeft; t.save() }
                        Btn(if (t.showRight) "RIGHT: ON" else "RIGHT: OFF", a) { t.showRight = !t.showRight; t.save() }
                    }
                    QRow("layout_full", a) { Btn(if (t.fullscreen) "FULLSCREEN: ON (F11)" else "FULLSCREEN: OFF (F11)", a) { t.fullscreen = !t.fullscreen } }
                    QRow("layout_status", a) {
                        Btn(if (t.showStatus) "STATUS: ON" else "STATUS: OFF", a) { t.showStatus = !t.showStatus; t.save() }
                        Btn(if (t.introOn) "INTRO: ON" else "INTRO: OFF", a) { t.introOn = !t.introOn; t.save() }
                    }
                    Section("FONT / CURSOR", a, "fontcur_sec")
                    QRow("font_family", a) {
                        listOf("mono", "sans", "serif").forEach { f -> Btn(f.uppercase(), a) { t.fontName = f; MONO = fontFor(f); t.save() } } }
                    QRow("cursor_style", a) {
                        Btn("BLOCK", a) { t.cursorCh = "█"; t.save() }
                        Btn("LINE", a) { t.cursorCh = "▁"; t.save() }
                        Btn("BAR", a) { t.cursorCh = "▏"; t.save() }
                    }
                    Section("ADMIN", a, "shizuku_sec")
                    QRow("shizuku_btns", a) {
                        Btn("STATUS", a) { t.menuOpen = false; t.run("admin status") }
                        Btn(if (t.isAdmin) "RESTART NORMAL" else "RESTART AS ADMIN", a) { t.menuOpen = false; t.run(if (t.isAdmin) "admin off" else "admin on") }
                        Btn("TEST", a) { t.menuOpen = false; t.run("admin test") }
                    }
                    QRow("shell_btns", a) {
                        Sys.SHELLS.forEach { k -> Btn(if (t.shellKind == k) "[" + k + "]" else k, a) { t.run("shell " + k) } }
                    }
                    Section("TOOLS", a, "tools_sec")
                    QRow("tools_help", a) {
                        Btn("HELP", a) { t.menuOpen = false; t.run("help") }
                        Btn("CHANGELOG", a) { t.menuOpen = false; t.openChangelog("") }
                    }
                    QRow("tools_update", a) {
                        Btn("UPDATE", a) { t.menuOpen = false; t.run("update") }
                        Btn("REPLAY BOOT", a) { t.menuOpen = false; t.booted = false }
                    }
                    Btn("CLOSE", a) { t.menuOpen = false }
                    Section("RENILLA", a, "ren_sec")
                    QRow("ren_voice", a) { Btn(if (t.renillaVoice) "VOICE: ON" else "VOICE: OFF", a) { t.renillaVoice = !t.renillaVoice; Sfx.voiceOn = t.renillaVoice; t.save() } }
                    QRow("ren_replay", a) { Btn("REPLAY INTRO", a) { t.menuOpen = false; t.renReplay = true; t.setupStage = 7 } }
                    QRow("ren_talk", a) { Btn("TALK TO RENILLA", a) { t.renHubOpen = true } }
                    QRow("ren_chat", a) { Btn("SAY SOMETHING", a) { if (here) { line = REN_CHAT.random(); req++ } } }
                    Section("OPERATOR ID", a, "id_sec")
                    Label(if (Identity.ready) Identity.id else "not set", a, 12, true)
                    val mctx = LocalContext.current
                    QRow("id_btns", a) {
                        Btn("FRIENDS", a) { t.menuOpen = false; t.friendsOpen = true }
                        Btn("COPY ID", a) { copyText(mctx, Identity.id); Sfx.play("ok") }
                        Btn("DEBUG", a) { t.menuOpen = false; t.run("debug") }
                    }
                    Section("LOGIN PIN", a, "pin_sec")
                    Label("PIN: " + (if (t.pinOn) "ON" else "OFF") + (if (t.pinHas) "  (" + Pin.len + " digits)" else "  (not set)"), a, 10)
                    QRow("pin_toggle", a) { Btn(if (t.pinOn) "TURN OFF" else "TURN ON", a) { t.pinToggle(!t.pinOn) } }
                    QRow("pin_set", a) {
                        Btn(if (t.pinHas) "CHANGE PIN" else "SET PIN", a) { t.pinMode = 1 }
                        if (t.pinHas) Btn("REMOVE PIN", a) { t.pinMode = 3 }
                    }
                    QRow("pin_len", a) { Btn("NEW PIN LENGTH: " + t.pinNewLen, a) { t.pinNewLen = if (t.pinNewLen >= 8) 4 else t.pinNewLen + 2; t.save() } }
                    QRow("pin_resume", a) { Btn(if (t.pinResume) "LOCK ON RETURN: ON" else "LOCK ON RETURN: OFF", a) { t.pinResume = !t.pinResume; t.save() } }
                }
            }
        }
        }
    }
}

var ANIM = 1f
var PFILL by mutableStateOf(0f)
// animation helpers: every animation duration follows the "animation speed" setting (0 = off)
fun <T> tw(ms: Int, easing: Easing = FastOutSlowInEasing): TweenSpec<T> =
    androidx.compose.animation.core.tween(if (ANIM <= 0f) 0 else (ms / ANIM).toInt(), easing = easing)
fun <T> inf(ms: Int, easing: Easing = FastOutSlowInEasing): TweenSpec<T> =
    androidx.compose.animation.core.tween(if (ANIM <= 0f) 3_600_000 else (ms / ANIM).toInt().coerceAtLeast(50), easing = easing)

@Composable fun SliderRow(label: String, v: Float, range: ClosedFloatingPointRange<Float>, a: Color, onChange: (Float) -> Unit, onDone: () -> Unit = {}, help: String? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (help != null) HelpQ(help, a)
            Label(label, a, 9); Spacer(Modifier.weight(1f)); Label("%.2f".format(v), a, 9) }
        Slider(value = v, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = a, activeTrackColor = a, inactiveTrackColor = a.copy(alpha = .2f)),
            modifier = Modifier.height(24.dp))
    }
}

val RED = Color(0xFFFF2B2B)
/** intro settings (set from Term.syncIntro): second color and glitch strength */
var BIRED by mutableStateOf(Color(0xFFFF2B2B))
var BIGL = 1f
val YEL = Color(0xFFFFD400)
private val SETUP_BOOT = listOf("NEXTERM // SYSTEM BOOT", "MEMORY CHECK ............. OK", "STORAGE ................... OK",
    "CRYPTO MODULE (EC P-256) .. OK", "ADMIN BRIDGE (UAC) ....... STANDBY", "LOCAL NETWORK ............ STANDBY",
    "FIRST BOOT DETECTED.", "NO OPERATOR REGISTERED.", ">> INITIALIZING OPERATOR REGISTRATION")

/** A key code point as text. cp.toChar() cut emoji and other characters above U+FFFF in half. */
fun cpStr(cp: Int): String = String(Character.toChars(cp))

@Composable fun SText(s: String, c: Color, size: Int, bold: Boolean = false, center: Boolean = true) =
    Text(s, color = c, fontFamily = FontFamily.Monospace, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else TextAlign.Start)
@Composable fun SBtn(label: String, onClick: () -> Unit) {
    Box(Modifier.border(2.dp, RED).clickable { Sfx.play("enter"); onClick() }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { SText(label, RED, 12, true) }
}
@Composable fun Hazard() {
    Canvas(Modifier.fillMaxWidth().height(16.dp).clipToBounds()) {
        var x = -size.height
        while (x < size.width) { drawLine(YEL, Offset(x + size.height, 0f), Offset(x, size.height), 10f); x += 30f }
    }
}

/** First-boot flow: beta warning -> boot sequence -> operator name -> optional password -> Renilla intro. Also the password / PIN login. */
@Composable fun Setup(t: Term) {
    val stage = t.setupStage
    var text by remember(stage) { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var tries by remember { mutableStateOf(0) }
    var lockUntil by remember { mutableStateOf(0L) }
    val shown = remember { mutableStateListOf<String>() }
    var jx by remember { mutableStateOf(0f) }
    var flash by remember { mutableStateOf(0f) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        while (true) { delay(80); jx = if (Math.random() < 0.07) ((Math.random() - 0.5) * 16).toFloat() else 0f; flash = if (Math.random() < 0.04) 0.6f else 0f }
    }
    LaunchedEffect(stage) {
        // take the hardware keyboard focus back on every stage (it is lost when the stage content changes)
        if (stage != 21) runCatching { fr.requestFocus() }
        if (stage == 1) {
            var tr = 0; while (!Sfx.isReady("boot") && tr++ < 15) delay(100)
            Sfx.play("boot")
            for (l in SETUP_BOOT) { shown.add(l); Sfx.play("line", 1f, 0.6f); delay((40..140).random().toLong()) }
            delay(600); t.setupStage = 2
        }
        if (stage == 6) { Sfx.play("logo"); delay(2200); t.setupStage = 7 }
    }
    // NOTE: these read t.setupStage live. They are also handed to the on-screen keyboard, so they must never rely on a stale captured stage.
    fun submit() {
        when (t.setupStage) {
            2 -> if (Regex("^[a-z0-9_]{3,16}$").matches(text)) { name = text; t.setupStage = 3 } else msg = "3-16 CHARACTERS: A-Z 0-9 _"
            4 -> if (text.isEmpty()) { t.createIdentity(name, ""); t.setupStage = 6 }
                 else if (text.length < 4) msg = "MINIMUM 4 CHARACTERS (OR LEAVE EMPTY)"
                 else { pass = text; t.setupStage = 5 }
            5 -> if (text == pass) { t.createIdentity(name, pass); t.setupStage = 6 } else { msg = "PASSWORDS DO NOT MATCH"; t.setupStage = 4 }
            20 -> if (System.currentTimeMillis() < lockUntil) msg = "LOCKED - WAIT"
                  else if (Identity.check(text)) { Sfx.play("ok"); t.afterPassword() }
                  else { tries++; Sfx.play("err"); text = ""; msg = "ACCESS DENIED (" + tries + "/5)"
                         if (tries >= 5) { lockUntil = System.currentTimeMillis() + 30000; tries = 0; msg = "TOO MANY ATTEMPTS - LOCKED 30s" } }
        }
    }
    fun onKey(k: String) {
        val st = t.setupStage
        if (st != 2 && st != 4 && st != 5 && st != 20) return
        when (k) {
            "ENTER" -> submit()
            "BS" -> text = text.dropLast(1)
            "UP", "TAB", "BTAB" -> {}
            else -> {
                msg = ""
                val ch = if (st == 2) k.lowercase() else k
                val okc = st != 2 || (ch.length == 1 && (ch[0] in 'a'..'z' || ch[0] in '0'..'9' || ch[0] == '_'))
                if (text.length < 32 && okc) text += ch
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(8.dp)
        .focusRequester(fr).onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) false
            else when (e.key) {
                Key.Enter -> { Sfx.play("enter"); onKey("ENTER"); true }
                Key.Backspace -> { onKey("BS"); true }
                Key.Tab -> true
                else -> { val cp = e.utf16CodePoint; if (cp >= 32) { Sfx.play("key"); onKey(cpStr(cp)); true } else false }
            }
        }.focusable()) {
        Column(Modifier.fillMaxSize()) {
            Hazard()
            Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationX = if (stage == 7 || stage == 21) 0f else jx }, contentAlignment = Alignment.Center) {
                when (stage) {
                    0 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SText("!! BETA SOFTWARE !!", YEL, 28, true)
                        SText("NEXTERM " + APP_VERSION + " IS IN ACTIVE DEVELOPMENT", RED, 12, true)
                        SText("- FEATURES MAY BREAK OR CHANGE\n- SAVED DATA MAY BE RESET BETWEEN BUILDS\n- CHAT IS EXPERIMENTAL (LOCAL NETWORK ONLY)\n- ADMIN MODE RUNS EVERY COMMAND WITH ELEVATED ACCESS", Color.White, 11)
                        SBtn("I UNDERSTAND - CONTINUE") { t.setupStage = 1 }
                    }
                    1 -> Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                        shown.forEach { SText(it, if (it.startsWith(">>")) YEL else RED, 11, false, false) }
                    }
                    2, 4, 5, 20 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SText("NEXTERM", RED, 30, true)
                        SText(when (stage) { 2 -> "ENTER OPERATOR NAME"; 4 -> "SET A PASSWORD (OPTIONAL)"; 5 -> "RE-ENTER PASSWORD"; else -> "AUTHENTICATION REQUIRED // " + Identity.name.uppercase() }, Color.White, 13, true)
                        SText(when (stage) { 2 -> "3-16 CHARACTERS: A-Z 0-9 _   PERMANENT"; 4 -> "LEAVE EMPTY AND PRESS ENTER TO SKIP"; 5 -> "TYPE IT AGAIN"; else -> "" }, YEL, 10)
                        SText("> " + (if (stage == 2) text else "*".repeat(text.length)) + "_", RED, 18, true)
                        if (msg.isNotEmpty()) SText(msg, YEL, 11, true)
                    }
                    3 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SText("OPERATOR NAME", RED, 12, true)
                        SText(name.uppercase(), Color.White, 28, true)
                        SText("THIS NAME IS PERMANENT.\nIT CANNOT BE CHANGED OR REUSED.", YEL, 12)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { SBtn("CONFIRM") { t.setupStage = 4 }; SBtn("BACK") { t.setupStage = 2 } }
                    }
                    6 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SText("OPERATOR REGISTERED", YEL, 22, true)
                        SText("ID  " + Identity.id, Color.White, 16, true)
                        SText("WELCOME, " + Identity.name.uppercase(), RED, 14, true)
                    }
                    7 -> RenillaIntro(t, RED, YEL) { t.renillaDone() }
                    21 -> PinPad(RED, "PIN REQUIRED // " + Identity.name.uppercase(), "ENTER YOUR " + Pin.len + "-DIGIT PIN", Pin.len, msg, { e ->
                        if (System.currentTimeMillis() < lockUntil) msg = "LOCKED - WAIT"
                        else if (Pin.check(e)) { Sfx.play("ok"); msg = ""; t.afterPin() }
                        else { tries++; Sfx.play("err"); msg = "ACCESS DENIED (" + tries + "/5)"
                               if (tries >= 5) { lockUntil = System.currentTimeMillis() + 30000; tries = 0; msg = "TOO MANY ATTEMPTS - LOCKED 30s" } }
                    })
                    else -> {}
                }
            }
            if (stage == 2 || stage == 4 || stage == 5 || stage == 20) Keyboard(RED) { onKey(it) }
            Hazard()
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash }.background(Color(0x33FF2B2B)))
    }
}

@Composable fun FriendsOverlay(t: Term, a: Color) {
    val ctx = LocalContext.current
    BackHandler(enabled = t.friendsOpen) { t.friendsOpen = false }
    AnimatedVisibility(visible = t.friendsOpen,
        enter = fadeIn(tw(200)) + slideInHorizontally(tw(300)) { it / 2 },
        exit = fadeOut(tw(150)) + slideOutHorizontally(tw(200)) { it / 2 }) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { t.friendsOpen = false }
            .safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.CenterEnd) {
            Panel("FRIENDS / OPERATOR ID", a, Modifier.width(330.dp).fillMaxHeight().background(BG)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Section("YOUR ID", a)
                    Label(if (Identity.ready) Identity.id else "not set", a, 12, true)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Btn("COPY ID", a) { copyText(ctx, Identity.id); Sfx.play("ok") }
                        Btn(if (t.chatOn) "CHAT: ON" else "CHAT: OFF", a) { if (t.chatOn) t.chatStop(t.lines) else t.chatStart(t.lines) }
                    }
                    Label("online = visible on your Wi-Fi or hotspot. no server involved.", a, 8)
                    Section("ADD A FRIEND", a)
                    Btn("ADD ID FROM CLIPBOARD", a) { t.addFriend(pasteText(ctx), t.lines) }
                    Section("FRIENDS", a)
                    if (t.friendIds.isEmpty()) Label("none yet - copy their ID, then tap ADD", a, 9)
                    t.friendIds.toList().forEach { id ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Label((if (t.onlineSet.contains(id)) "[on] " else "[off] ") + id, a, 10)
                            Spacer(Modifier.weight(1f))
                            Btn("CHAT", a) { t.friendsOpen = false; t.connectTo(id, t.lines) }
                            Btn("X", a) { t.friendIds.remove(id); t.save() }
                        }
                    }
                    if (t.pendingReq.isNotEmpty()) {
                        Section("REQUESTS", a)
                        t.pendingReq.toList().forEach { id ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Label(id, a, 10); Spacer(Modifier.weight(1f))
                                Btn("ACCEPT", a) { t.friendsOpen = false; t.run("accept " + id) }
                                Btn("NO", a) { t.run("decline " + id) }
                            }
                        }
                    }
                    Btn("CLOSE", a) { t.friendsOpen = false }
                }
            }
        }
    }
}

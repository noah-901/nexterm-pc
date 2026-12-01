package com.nexterm
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.*
import java.io.File

val THEMES = mapOf("mono" to 0xFFD8DCE0, "tron" to 0xFF00E5FF, "matrix" to 0xFF00FF41, "blade" to 0xFFFF3B3B, "amber" to 0xFFFFB000,
    "synth" to 0xFFFF2CF0, "ghost" to 0xFFE0E0E0, "nord" to 0xFF88C0D0, "dracula" to 0xFFBD93F9,
    "gruvbox" to 0xFFFABD2F, "mint" to 0xFF3EF0B0, "lava" to 0xFFFF6A00, "ice" to 0xFF9AE6FF, "sakura" to 0xFFFFA6C9)
private const val SEP = "\u0001"

class Term {
    /** replaces the Android ViewModel scope: coroutines run on the UI thread unless they switch */
    val viewModelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var fullscreen by mutableStateOf(false)
    var isAdmin by mutableStateOf(false)               // true when NexTerm itself runs as Administrator
    var shellKind by mutableStateOf("ps")              // ps | pwsh | cmd | wsl
    var noAutoElevate = false
    val tabs = List(5) { mutableStateListOf<String>() }
    val cwds = mutableStateListOf("", "", "", "", "")
    var tab by mutableStateOf(0)
    val lines: MutableList<String> get() = tabs[tab]
    var accent by mutableStateOf(Color(THEMES["mono"]!!))
    var fontSize by mutableStateOf(12)
    var scanlines by mutableStateOf(true)
    var showGlobe by mutableStateOf(true)
    var isAdmin by mutableStateOf(false)
    var prompt by mutableStateOf("nex")
    var booted by mutableStateOf(false)
    val macros = mutableMapOf<String, String>()
    val customThemes = mutableMapOf<String, Int>()
    val customArt = mutableMapOf<String, String>()
    val notes = mutableListOf<String>()
    var pendingPack: String? = null
    var onPickUpdate: (() -> Unit)? = null
    var menuOpen by mutableStateOf(false)
    var sfxOn by mutableStateOf(true)
    var sfxVol by mutableStateOf(0.5f)
    var bgmOn by mutableStateOf(false)
    var bgmVol by mutableStateOf(0.5f)
    var bgmName by mutableStateOf("none")
    var bgmUri: String? = null
    var bgm: AudioPlayer? = null
    var onPickMusic: (() -> Unit)? = null
    var scanAlpha by mutableStateOf(0.125f)
    var showLeft by mutableStateOf(true)
    var showRight by mutableStateOf(true)
    var showStatus by mutableStateOf(true)
    var kbShown by mutableStateOf(true)
    var introOn by mutableStateOf(true)
    var legacyBoot by mutableStateOf(false)      // old text-only boot (log, then NEXTERM wordmark)
    var introGlitch by mutableStateOf(1f)         // 0 = no glitch, 1 = normal, 2 = extreme
    var introMain by mutableStateOf(0)            // intro main color (ARGB), 0 = follow the accent
    var introSec by mutableStateOf(0xFFFF2B2B.toInt())   // intro second color: hazard stripes, RGB ghosts, tears
    var callsign by mutableStateOf("operator")
    var cursorCh by mutableStateOf("█")
    var fontName by mutableStateOf("mono")
    var sfxKeys by mutableStateOf(true)
    var sfxProfile by mutableStateOf("edex")
    var shAuto by mutableStateOf(false)
    var uiScale by mutableStateOf(1f)
    var animScale by mutableStateOf(1f)
    var bgImage by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var bgImageAlpha by mutableStateOf(0.35f)
    var logoImage by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var onPickFont: (() -> Unit)? = null
    var onPickBgImage: (() -> Unit)? = null
    var onPickLogo: (() -> Unit)? = null
    val customThemeBg = mutableMapOf<String, Int>()
    var setupStage by mutableStateOf(99)
    var rawMode by mutableStateOf(false)
    var debugFps by mutableStateOf(false)
    var chatOn by mutableStateOf(false)
    var chatPeer by mutableStateOf<String?>(null)
    var chatTab = 0
    var friendsOpen by mutableStateOf(false)
    // Renilla + login PIN
    var renillaSeen = false
    var renReplay = false
    var changelogOpen by mutableStateOf(false)
    var changelogJump by mutableStateOf("")
    var renHubOpen by mutableStateOf(false)
    var renAff by mutableStateOf(0)
    var renVisits by mutableStateOf(0)
    fun openChangelog(j: String) {
        val k = j.trim().lowercase().let { if (it == "text") "all" else it }
        val extra = if (notes.isNotEmpty() && (k.isEmpty() || k == "all")) "\n\n-- from update packs --\n" + notes.joinToString("\n") else ""
        lines.addAll((Cmds.changelog(k) + extra).split("\n"))
        Sfx.play("ok")
    }
    var renillaVoice by mutableStateOf(true)
    var pinOn by mutableStateOf(false)
    var pinHas by mutableStateOf(false)
    var pinResume by mutableStateOf(true)
    var pinNewLen by mutableStateOf(4)
    var pinMode by mutableStateOf(0)          // 0 closed, 1 set/change, 2 verify->off, 3 verify->remove
    var pinLockOverlay by mutableStateOf(false)
    var pausedAt = 0L
    var pickerBusy = false
    var onlineSet by mutableStateOf<Set<String>>(emptySet())
    val friendIds = mutableStateListOf<String>()
    val friendIps = mutableMapOf<String, String>()
    val pendingReq = mutableStateListOf<String>()
    var net: ChatNet? = null
    val promptText: String get() = chatPeer?.substringBefore('#') ?: (if (rawMode) "shell" else prompt)
    val files = mutableStateListOf<String>()
    val aliases = mutableMapOf<String, String>()
    val history = mutableListOf<String>()
    var player: AudioPlayer? = null
    var ctx: Context? = null
    private var prefs: SharedPreferences? = null

    fun init(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val p = ctx!!.getSharedPreferences("nex", 0); prefs = p
        accent = Color(p.getInt("accent", accent.toArgb()))
        fontSize = p.getInt("fs", 12); scanlines = p.getBoolean("scan", true); showGlobe = p.getBoolean("globe", true)
        prompt = p.getString("prompt", "nex") ?: "nex"
        (p.getString("alias", "") ?: "").split(SEP).filter { "=" in it }.forEach { aliases[it.substringBefore("=")] = it.substringAfter("=") }
        history.addAll((p.getString("hist", "") ?: "").split(SEP).filter { it.isNotEmpty() })
        fun kv(k: String) = (p.getString(k, "") ?: "").split(SEP).filter { "=" in it }
        kv("macros").forEach { macros[it.substringBefore("=")] = it.substringAfter("=") }
        kv("themes").forEach { it.substringAfter("=").toIntOrNull()?.let { v -> customThemes[it.substringBefore("=")] = v } }
        kv("arts").forEach { customArt[it.substringBefore("=")] = it.substringAfter("=") }
        notes.addAll((p.getString("notes", "") ?: "").split(SEP).filter { it.isNotEmpty() })
        for (i in 0..4) {
            val s = p.getString("tab$i", "") ?: ""
            if (s.isNotEmpty()) tabs[i].addAll(s.split(SEP))
            val d = p.getString("cwd$i", "") ?: ""
            cwds[i] = if (d.isNotEmpty() && File(d).isDirectory) d else Sys.home
        }
        tab = p.getInt("tab", 0)
        sfxOn = p.getBoolean("sfxOn", true); sfxVol = p.getFloat("sfxVol", 0.5f); bgmVol = p.getFloat("bgmVol", 0.5f)
        bgmUri = p.getString("bgmUri", null); bgmName = p.getString("bgmName", "none") ?: "none"
        scanAlpha = p.getFloat("scanA", 0.125f); showLeft = p.getBoolean("shL", true); showRight = p.getBoolean("shR", true)
        showStatus = p.getBoolean("shS", true); kbShown = p.getBoolean("kbShown", true); introOn = p.getBoolean("intro", true)
        legacyBoot = p.getBoolean("legacyBoot", false); introGlitch = p.getFloat("introGl", 1f).coerceIn(0f, 2f)
        introMain = p.getInt("introMain", 0); introSec = p.getInt("introSec", 0xFFFF2B2B.toInt()); syncIntro()
        callsign = p.getString("callsign", "operator") ?: "operator"; cursorCh = p.getString("cursor", "█") ?: "█"
        fontName = p.getString("font", "mono") ?: "mono"; sfxKeys = p.getBoolean("sfxKeys", true)
        sfxProfile = p.getString("sfxProfile", "edex") ?: "edex"; shAuto = p.getBoolean("shAuto", false); shellKind = (p.getString("shellKind", "ps") ?: "ps").takeIf { it in Sys.SHELLS } ?: "ps"
        uiScale = p.getFloat("uiScale", 1f); animScale = p.getFloat("animScale", 1f); ANIM = animScale
        bgImageAlpha = p.getFloat("bgImgA", 0.35f); PFILL = p.getFloat("panelFill", 0f)
        kv("themesBg").forEach { it.substringAfter("=").toIntOrNull()?.let { v -> customThemeBg[it.substringBefore("=")] = v } }
        if (p.getInt("ver", 0) < 3) {   // v2.3: monochrome becomes the default look (once)
            accent = Color(0xFFD8DCE0); BG = Color(0xFF080808); scanAlpha = 0.08f; p.edit().putInt("ver", 3).apply()
        } else BG = Color(p.getInt("bg", BG.toArgb()))
        val cf = File(ctx!!.filesDir, "custom_font.ttf")
        if (cf.exists()) customFont = runCatching { FontFamily(androidx.compose.ui.text.platform.Font(cf)) }.getOrNull()
        MONO = fontFor(fontName); booted = !introOn
        loadImages()
        Dbg.log("start v" + APP_VERSION + " build " + APP_BUILD)
        Identity.load(p)
        Pin.load(p)
        pinHas = Pin.isSet; pinOn = p.getBoolean("pinOn", false) && pinHas
        pinResume = p.getBoolean("pinResume", true); pinNewLen = p.getInt("pinNewLen", 4).coerceIn(4, 8)
        renAff = p.getInt("renAff", 0); renVisits = p.getInt("renVisits", 0); renillaSeen = p.getBoolean("renSeen", false); renillaVoice = p.getBoolean("renVoice", true); Sfx.voiceOn = renillaVoice
        setupStage = if (!Identity.ready) 0 else if (Identity.hasPassword) 20 else if (pinOn) 21 else if (!renillaSeen) 7 else 99
        if (setupStage != 99) booted = false
        (p.getString("friends", "") ?: "").split(SEP).filter { it.isNotEmpty() }.forEach { friendIds.add(it) }
        kv("friendIps").forEach { friendIps[it.substringBefore("=")] = it.substringAfter("=") }
        if (p.getInt("lastVer", 0) < APP_BUILD) { tabs[0].add("[new] v" + APP_VERSION + " - see the changelog window (command: changelog)"); if (Identity.ready) tabs[0].addAll(Cmds.changelog("new").split("\n")); p.edit().putInt("lastVer", APP_BUILD).apply() }
        if (Dbg.lastCrash(ctx!!) != null) tabs[0].add("[debug] a crash was recorded last session - type: debug crash")
        Sfx.keys = sfxKeys
        Sfx.init(ctx!!, sfxProfile); Sfx.enabled = sfxOn; Sfx.vol = sfxVol
        viewModelScope.launch(Dispatchers.IO) {
            val e = Sys.detectElevated()
            withContext(Dispatchers.Main) {
                isAdmin = e; Dbg.log("elevated: " + e)
                if (e) tabs[0].add("[admin] running as Administrator")
                else if (shAuto && !noAutoElevate) { tabs[0].add("[admin] auto-elevate: requesting administrator rights..."); adminOn(tabs[0]) }
            }
        }
        if (p.getBoolean("bgmOn", false) && bgmUri != null) startMusic()
        if (tabs[0].isEmpty()) tabs[0].add("NexTerm v" + APP_VERSION + " — type 'help'")
        refreshFiles()
    }

    /** pushes the intro settings into the globals the intro composables read */
    fun syncIntro() { BIGL = introGlitch; BIRED = Color(introSec) }

    fun save() {
        syncIntro()
        val e = prefs?.edit() ?: return
        e.putInt("accent", accent.toArgb()).putInt("fs", fontSize).putBoolean("scan", scanlines)
            .putBoolean("globe", showGlobe).putString("prompt", prompt).putInt("tab", tab)
            .putString("alias", aliases.map { "${it.key}=${it.value}" }.joinToString(SEP))
            .putString("hist", history.takeLast(200).joinToString(SEP))
            .putString("macros", macros.map { "${it.key}=${it.value}" }.joinToString(SEP))
            .putString("themes", customThemes.map { "${it.key}=${it.value}" }.joinToString(SEP))
            .putString("arts", customArt.map { "${it.key}=${it.value}" }.joinToString(SEP))
            .putString("notes", notes.joinToString(SEP))
            .putBoolean("sfxOn", sfxOn).putFloat("sfxVol", sfxVol).putFloat("bgmVol", bgmVol)
            .putString("bgmUri", bgmUri).putString("bgmName", bgmName).putBoolean("bgmOn", bgmOn)
            .putFloat("scanA", scanAlpha).putBoolean("shL", showLeft).putBoolean("shR", showRight).putBoolean("shS", showStatus)
            .putBoolean("kbShown", kbShown).putBoolean("intro", introOn).putBoolean("legacyBoot", legacyBoot).putFloat("introGl", introGlitch).putInt("introMain", introMain).putInt("introSec", introSec).putString("callsign", callsign).putString("cursor", cursorCh)
            .putString("font", fontName).putBoolean("sfxKeys", sfxKeys).putString("sfxProfile", sfxProfile)
            .putBoolean("shAuto", shAuto).putString("shellKind", shellKind).putInt("bg", BG.toArgb())
            .putBoolean("renSeen", renillaSeen).putBoolean("renVoice", renillaVoice).putInt("renAff", renAff).putInt("renVisits", renVisits)
            .putBoolean("pinOn", pinOn).putBoolean("pinResume", pinResume).putInt("pinNewLen", pinNewLen)
            .putFloat("uiScale", uiScale).putFloat("animScale", animScale).putFloat("bgImgA", bgImageAlpha).putFloat("panelFill", PFILL)
            .putString("themesBg", customThemeBg.map { "${it.key}=${it.value}" }.joinToString(SEP))
            .putString("friends", friendIds.joinToString(SEP)).putString("friendIps", friendIps.map { "${it.key}=${it.value}" }.joinToString(SEP))
        for (i in 0..4) { e.putString("tab$i", tabs[i].takeLast(200).joinToString(SEP)); e.putString("cwd$i", cwds[i]) }
        e.apply()
    }

    private fun dirName(d: String) = File(d).name.ifEmpty { d }

    fun refreshFiles() = viewModelScope.launch(Dispatchers.IO) {
        val d = cwds[tab]
        val l: List<String> = try {
            val par = File(d).parentFile
            (if (par != null) listOf("../") else emptyList()) + (File(d).listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                ?.map { if (it.isDirectory) it.name + "/" else it.name } ?: listOf("(no access)"))
        } catch (e: Throwable) { listOf("(no access)") }
        withContext(Dispatchers.Main) { files.clear(); files.addAll(l.take(80)) }
    }

    /** click on a file in the FILES panel: audio plays, anything else is previewed as text */
    fun openFile(name: String) {
        val f = File(cwds[tab], name)
        val ext = f.extension.lowercase()
        if (ext in AUDIO_EXTS) { run("play \"" + f.path + "\""); return }
        viewModelScope.launch(Dispatchers.IO) {
            val txt = runCatching {
                val b = f.inputStream().use { it.readNBytes(3000) }
                if (b.any { it.toInt() == 0 }) null else String(b, Charsets.UTF_8)
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (txt == null) lines.add(name + ": binary or unreadable file") else lines.addAll(txt.trimEnd().split("\n").map { it.trimEnd('\r') })
            }
        }
    }

    fun run(raw: String) {
        val L = lines; val cwd = cwds[tab]
        fun out(s: String) { L.addAll(s.split("\n")) }
        val pp = pendingPack
        if (pp != null) { pendingPack = null; L.add("code: ****"); applyPack(pp, raw.trim(), L); save(); return }
        val cp = chatPeer
        if (cp != null) { chatInput(cp, raw.trim(), L); return }
        L.add(if (rawMode) shellKind + " " + cwd + "> " + raw else "$prompt@${if (isAdmin) "admin" else "user"}:${dirName(cwd)}$ $raw")
        var cmd = raw.trim(); if (cmd.isEmpty()) return
        history.add(cmd)
        aliases[cmd.substringBefore(' ')]?.let { cmd = it + cmd.removePrefix(cmd.substringBefore(' ')) }
        val a = cmd.split(" ").filter { it.isNotEmpty() }; val c = a[0]; val arg = a.drop(1).joinToString(" ")
        if (rawMode && c !in RAW_LOCAL) { runShell(cmd, L, cwd); save(); return }
        Regex("cat(\\d+)").matchEntire(c)?.let { m ->
            val n = m.groupValues[1].toInt()
            if (n in 1..Cats.art.size) { out(Cats.art[n - 1]); save(); return } }
        macros[c]?.let { m -> m.split(";").forEach { run(it.trim()) }; save(); return }
        customArt[c]?.let { out(it.replace("\\n", "\n")); save(); return }
        Cmds.handle(c, arg, ctx!!)?.let { out(it); save(); return }
        when (c) {
            "clear" -> L.clear()
            "theme" -> themeCmd(arg, L)
            "color" -> runCatching { accent = Color(AColor.parseColor(arg)) }.onFailure { out("bad color") }
            "fontsize" -> arg.toIntOrNull()?.let { fontSize = it.coerceIn(8, 24) }
            "scanlines" -> scanlines = !scanlines
            "globe" -> showGlobe = !showGlobe
            "boot" -> booted = false
            "tab" -> arg.toIntOrNull()?.let { if (it in 1..5) { tab = it - 1; refreshFiles() } }
            "prompt" -> if (arg.isNotBlank()) prompt = arg
            "alias" -> arg.split("=", limit = 2).let { if (it.size == 2) aliases[it[0].trim()] = it[1].trim() else out(aliases.toString()) }
            "reset" -> { prefs?.edit()?.clear()?.apply(); out("settings cleared - restart the app") }
            "neofetch" -> out("${Cats.art[0]}\nOS: ${Sys.osName}\nHost: ${Sys.host}\nArch: ${Sys.arch}\nShell: $shellKind${if (isAdmin) " (Administrator)" else ""}")
            "sysmon" -> out(Stats.summary(ctx!!))
            "update" -> if (arg.isBlank()) { onPickUpdate?.invoke() ?: out("file picker unavailable") } else loadPackPath(arg.trim('"'), L)
            "menu" -> { menuOpen = true; Sfx.play("open") }
            "bg" -> runCatching { BG = Color(AColor.parseColor(arg)) }.onFailure { out("usage: bg #RRGGBB   e.g. bg #000000") }
            "font" -> when (arg) {
                "mono", "sans", "serif" -> { fontName = arg; MONO = fontFor(arg) }
                "custom" -> if (customFont != null) { fontName = "custom"; MONO = fontFor("custom") } else out("no custom font yet - run: font pick")
                "pick" -> onPickFont?.invoke() ?: out("picker unavailable")
                else -> out("usage: font mono/sans/serif/custom/pick")
            }
            "scan" -> arg.toIntOrNull()?.let { scanAlpha = (it.coerceIn(0, 100) / 100f) * 0.4f; scanlines = it > 0 } ?: out("usage: scan 0-100")
            "panel" -> {
                val on = arg.endsWith("on")
                when (arg.substringBefore(' ')) {
                    "left" -> showLeft = on
                    "right" -> showRight = on
                    "status" -> showStatus = on
                    else -> out("usage: panel left|right|status on|off")
                }
            }
            "intro" -> {
                val w = arg.trim().split(Regex("\\s+"))
                val v = w.getOrNull(1) ?: ""
                fun hex(x: String) = runCatching { AColor.parseColor(if (x.startsWith("#")) x else "#" + x) }.getOrNull()
                when (w[0].lowercase()) {
                    "glitch" -> v.toFloatOrNull()?.let { introGlitch = it.coerceIn(0f, 2f); syncIntro(); out("intro glitch " + introGlitch + "  (0 = none, 1 = normal, 2 = extreme)") } ?: out("usage: intro glitch 0-2")
                    "legacy" -> { legacyBoot = v != "off"; out("legacy boot " + (if (legacyBoot) "on" else "off")) }
                    "color" -> if (v == "reset") { introMain = 0; out("intro color follows the accent") } else hex(v)?.let { introMain = it or (0xFF shl 24); out("intro color set") } ?: out("usage: intro color #RRGGBB | reset")
                    "color2" -> if (v == "reset") { introSec = 0xFFFF2B2B.toInt(); syncIntro(); out("intro color 2 reset") } else hex(v)?.let { introSec = it or (0xFF shl 24); syncIntro(); out("intro color 2 set") } ?: out("usage: intro color2 #RRGGBB | reset")
                    else -> { introOn = arg != "off"; out("intro " + (if (introOn) "on" else "off") + "   (also: glitch 0-2 | legacy on/off | color | color2)") }
                }
            }
            "callsign" -> if (arg.isNotBlank()) { callsign = arg; out("welcome, " + arg) } else out("usage: callsign <name>")
            "raw" -> rawCmd(arg, L)
            "debug" -> debugCmd(arg, L)
            "chat" -> chatCmd(arg, L)
            "friend" -> friendCmd(arg, L)
            "friends" -> friendsOpen = true
            "connect" -> connectTo(arg, L)
            "accept" -> answerReq(arg, true, L)
            "decline" -> answerReq(arg, false, L)
            "myid" -> out(if (Identity.ready) "ID: " + Identity.id else "no identity")
            "myip" -> out(ChatNet.localIps().joinToString("\n").ifEmpty { "no network" })
            "account" -> accountCmd(arg, L)
            "pin" -> pinCmd(arg, L)
            "renilla" -> when (arg.trim()) {
                "intro" -> { renReplay = true; setupStage = 7 }
                "talk", "hub" -> { renHubOpen = true; Sfx.play("open") }
                "voice" -> { renillaVoice = !renillaVoice; Sfx.voiceOn = renillaVoice; out("renilla voice " + (if (renillaVoice) "ON" else "OFF")) }
                else -> { out("Renilla lives in the settings menu. (renilla voice | renilla intro)"); menuOpen = true; Sfx.play("open") }
            }
            "uiscale" -> arg.toFloatOrNull()?.let { uiScale = it.coerceIn(0.6f, 1.6f); out("ui scale " + uiScale) } ?: out("usage: uiscale 0.6-1.6")
            "anim" -> arg.toFloatOrNull()?.let { animScale = it.coerceIn(0f, 2f); ANIM = animScale; out("animation speed " + animScale + "x  (0 = off)") } ?: out("usage: anim 0-2   (1 = normal, 0 = off)")
            "panelfill" -> arg.toIntOrNull()?.let { PFILL = it.coerceIn(0, 90) / 100f } ?: out("usage: panelfill 0-90")
            "bgimage" -> when (arg.substringBefore(' ')) {
                "pick", "" -> onPickBgImage?.invoke() ?: out("picker unavailable")
                "clear" -> { clearBg(); out("background image removed") }
                "opacity" -> arg.substringAfter(' ', "").toIntOrNull()?.let { bgImageAlpha = it.coerceIn(0, 100) / 100f } ?: out("usage: bgimage opacity 0-100")
                else -> out("usage: bgimage pick/clear/opacity N")
            }
            "logo" -> when (arg) {
                "pick", "" -> onPickLogo?.invoke() ?: out("picker unavailable")
                "clear" -> { clearLogo(); out("intro logo removed") }
                else -> out("usage: logo pick/clear")
            }
            "cursor" -> when (arg) {
                "block" -> cursorCh = "█"
                "line" -> cursorCh = "▁"
                "bar" -> cursorCh = "▏"
                else -> out("usage: cursor block|line|bar")
            }
            "music" -> when (arg.substringBefore(' ')) {
                "", "pick" -> onPickMusic?.invoke() ?: out("picker unavailable")
                "toggle", "pause", "resume" -> toggleMusic()
                "stop" -> stopMusic()
                "vol" -> arg.substringAfter(' ', "").toIntOrNull()?.let { changeBgmVol(it / 100f); out("music volume " + it.coerceIn(0, 100) + "%") } ?: out("usage: music vol 0-100")
                else -> out("usage: music [pick|toggle|stop|vol N]   now: " + bgmName)
            }
            "sfx" -> when (arg.substringBefore(' ')) {
                "on" -> sfxSet(on = true)
                "off" -> sfxSet(on = false)
                "vol" -> arg.substringAfter(' ', "").toIntOrNull()?.let { sfxSet(v = it / 100f); out("sfx volume " + it.coerceIn(0, 100) + "%") } ?: out("usage: sfx vol 0-100")
                "keys" -> { sfxKeys = !sfxKeys; Sfx.keys = sfxKeys; out("typing sounds " + (if (sfxKeys) "ON" else "OFF")); save() }
                "profile" -> {
                    val pr = arg.substringAfter(' ', "")
                    if (pr in Sfx.profiles) { setProfile(pr); out("sound profile: " + pr) } else out("profiles: " + Sfx.profiles.joinToString(" "))
                }
                "test" -> testSound()
                "reset" -> { Sfx.reset(true); out("audio engine restarted") }
                else -> out("sfx " + (if (sfxOn) "ON" else "OFF") + ", profile " + sfxProfile + "\nusage: sfx on/off/vol N/keys/profile <name>/test/reset")
            }
            "changelog" -> openChangelog(arg)
            "macros" -> out(if (macros.isEmpty() && customArt.isEmpty() && customThemes.isEmpty()) "none yet - load a .nex pack with: update" else "macros: ${macros.keys}\nart: ${customArt.keys}\nthemes: ${customThemes.keys}")
            "history" -> out(history.takeLast(30).mapIndexed { i, s -> "${i + 1}  $s" }.joinToString("\n"))
            "matrix" -> viewModelScope.launch {
                for (n in 1..34) { L.add((0 until 34).joinToString("") { if (Math.random() < 0.3) "ｱｲｳｴ01ｶｷﾊ".random().toString() else " " }); delay(55) }
                save() }
            "catwalk" -> viewModelScope.launch {
                val cat = listOf(" /\\_/\\", "( o.o )", " > ^ <"); val i0 = L.size; L.addAll(cat)
                for (s in 0..30) { for (k in 0..2) setLine(L, i0 + k, " ".repeat(s) + cat[k]); delay(70) }
                save() }
            "load" -> viewModelScope.launch {
                val i0 = L.size; L.add("")
                for (p in 0..100 step 4) { setLine(L, i0, "[" + "█".repeat(p / 5) + "░".repeat(20 - p / 5) + "] " + p + "%"); delay(40) }
                save() }
            "timer" -> (arg.toIntOrNull()?.coerceIn(1, 600) ?: 5).let { n -> viewModelScope.launch {
                val i0 = L.size; L.add("")
                for (s in n downTo 1) { setLine(L, i0, "T-minus $s s remaining"); delay(1000) }
                setLine(L, i0, "TIMER COMPLETE"); save() } }
            "hack" -> viewModelScope.launch {
                for (i in 1..18) { L.add("[%02d] bypassing node 0x%04X ... %s".format(i, (0..65535).random(), listOf("OK", "OK", "OK", "RETRY").random())); delay(90) }
                L.add("ACCESS GRANTED"); save() }
            "admin" -> adminCmd(arg, L)
            "shell" -> shellCmd(arg, L)
            "fullscreen" -> { fullscreen = !fullscreen; out("fullscreen " + (if (fullscreen) "on" else "off") + "  (F11)") }
            "play" -> play(arg, L)
            "pause" -> player?.pause()
            "resume" -> player?.play()
            "stop" -> { player?.release(); player = null; out("stopped") }
            "cd" -> {
                val a2 = arg.trim().removePrefix("/d ").removePrefix("/D ").trim().trim('"')
                val t = runCatching {
                    when {
                        a2.isEmpty() || a2 == "~" -> File(Sys.home)
                        a2.startsWith("~/") || a2.startsWith("~\\") -> File(Sys.home, a2.substring(2))
                        File(a2).isAbsolute -> File(a2)
                        else -> File(cwd, a2)
                    }.canonicalFile
                }.getOrNull()
                if (t != null && t.isDirectory) { cwds[tab] = t.path; refreshFiles() } else out("no such dir")
            }
            else -> runShell(cmd, L, cwd)
        }
        save()
    }

    private fun applyPack(text: String, code: String, L: MutableList<String>) {
        val ls = text.trimStart('\uFEFF').lines().map { it.trim() }
        if (ls.firstOrNull()?.startsWith("NEXPACK") != true) { L.add("not a valid .nex pack"); return }
        val sha = ls.firstOrNull { it.startsWith("code-sha256:") }?.substringAfter(":")?.trim() ?: ""
        val h = java.security.MessageDigest.getInstance("SHA-256").digest(code.toByteArray()).joinToString("") { "%02x".format(it) }
        if (!h.equals(sha, true)) { L.add("✗ wrong code - update rejected"); Sfx.play("err"); return }
        ls.firstOrNull { it.startsWith("name:") }?.let { L.add("pack: " + it.substringAfter(":").trim()) }
        var n = 0
        for (l in ls.dropWhile { it != "---" }.drop(1)) {
            val kv = l.substringAfter(" ", "").split("=", limit = 2)
            when {
                l.startsWith("alias ") && kv.size == 2 -> { aliases[kv[0].trim()] = kv[1].trim(); n++ }
                l.startsWith("macro ") && kv.size == 2 -> { macros[kv[0].trim()] = kv[1].trim(); n++ }
                l.startsWith("art ") && kv.size == 2 -> { customArt[kv[0].trim()] = kv[1]; n++ }
                l.startsWith("theme ") -> { val t = l.removePrefix("theme ").trim().split(" ")
                    if (t.size == 2) runCatching { customThemes[t[0]] = AColor.parseColor(t[1]); n++ } }
                l.startsWith("note ") -> { notes.add(l.removePrefix("note ")); n++ }
            }
        }
        L.add("✓ update applied: $n items (see: changelog, macros)")
        Sfx.play("ok")
    }

    fun onFilePicked(c: Context, f: File) {
        val L = lines
        val txt = try { f.readText() } catch (e: Throwable) { null }
        if (txt == null || !txt.trimStart('\uFEFF').trimStart().startsWith("NEXPACK")) L.add("not a .nex update pack: " + f.name)
        else { pendingPack = txt; L.add("pack loaded: " + f.name); L.add("enter update code:") }
        save()
    }

    fun setMusic(c: Context, f: File) {
        bgmUri = f.path; bgmName = f.name; startMusic(); save()
    }
    fun startMusic() {
        val u = bgmUri ?: return
        val f = File(u)
        if (!f.isFile) { lines.add("music file not found: " + u); return }
        bgm?.release()
        bgm = AudioPlayer.file(f).apply { volume = bgmVol; repeat = true; start() }
        bgmOn = true
    }
    fun toggleMusic() {
        val p = bgm
        if (p == null) startMusic() else if (p.isPlaying) { p.pause(); bgmOn = false } else { p.play(); bgmOn = true }
        save()
    }
    fun stopMusic() { bgm?.release(); bgm = null; bgmOn = false; save() }
    fun changeBgmVol(v: Float) { bgmVol = v.coerceIn(0f, 1f); bgm?.volume = bgmVol; save() }
    fun sfxSet(on: Boolean? = null, v: Float? = null) {
        on?.let { sfxOn = it }; v?.let { sfxVol = it.coerceIn(0f, 1f) }
        Sfx.enabled = sfxOn; Sfx.vol = sfxVol; save()
    }

    // ---------- Administrator mode (the Windows counterpart of Shizuku) ----------

    /** asks Windows for administrator rights (UAC) and restarts NexTerm elevated */
    private fun adminOn(L: MutableList<String>) {
        L.add("Requesting administrator rights - accept the UAC prompt. NexTerm restarts.")
        save()
        viewModelScope.launch(Dispatchers.IO) {
            val err = Sys.relaunch(true)
            withContext(Dispatchers.Main) {
                if (err == null) quit() else L.add("admin: " + err)
            }
        }
    }
    private fun adminOff(L: MutableList<String>) {
        L.add("Restarting NexTerm with normal rights...")
        save()
        viewModelScope.launch(Dispatchers.IO) {
            val err = Sys.relaunch(false)
            withContext(Dispatchers.Main) { if (err == null) quit() else L.add("admin: " + err) }
        }
    }

    private fun adminCmd(arg: String, L: MutableList<String>) {
        val sub = arg.trim().substringBefore(' '); val rest = arg.trim().substringAfter(' ', "").trim()
        when (sub) {
            "on" -> if (isAdmin) L.add("already running as Administrator") else adminOn(L)
            "off" -> if (!isAdmin) L.add("already running with normal rights") else adminOff(L)
            "run" -> if (rest.isEmpty()) L.add("usage: admin run <command>   (one UAC prompt, output shown here)") else {
                if (isAdmin) runShell(rest, L, cwds[tab]) else {
                    L.add("Requesting administrator rights for this one command...")
                    val dir = cwds[tab]
                    viewModelScope.launch(Dispatchers.IO) {
                        val o = Sys.runElevatedOnce(rest, dir)
                        withContext(Dispatchers.Main) { L.addAll(o.split("\n").map { it.trimEnd('\r') }) }
                    }
                }
            }
            "test" -> viewModelScope.launch(Dispatchers.IO) {
                try {
                    val p = Sys.start(shellKind, if (shellKind == "cmd") "whoami" else "whoami", cwds[tab])
                    val o = p.inputStream.bufferedReader().readText().trim()
                    val e = Sys.detectElevated()
                    withContext(Dispatchers.Main) { isAdmin = e; L.add("OK: " + o + "   (elevated: " + e + ")") }
                } catch (ex: Throwable) { withContext(Dispatchers.Main) { L.add("FAILED: " + (ex.message ?: ex.javaClass.simpleName)) } }
            }
            "auto" -> { shAuto = !shAuto; L.add("ask for administrator rights at every launch: " + (if (shAuto) "ON (UAC prompt each start)" else "OFF")); save() }
            "status", "" -> {
                L.add("Running as Administrator: " + isAdmin + "   (user " + Sys.user + ")")
                L.add("Shell: " + shellKind + "   raw terminal: " + (if (rawMode) "on" else "off"))
                L.add(if (isAdmin) "Every command runs elevated. admin off = restart with normal rights." else "admin on = restart elevated  |  admin run <cmd> = one elevated command")
            }
            else -> L.add("usage: admin status | on | off | run <cmd> | test | auto")
        }
    }

    private fun shellCmd(arg: String, L: MutableList<String>) {
        val k = arg.trim().lowercase()
        if (k.isEmpty() || k == "status") { L.add("shell: " + shellKind + "   options: " + Sys.SHELLS.joinToString(" ") + "\nps = Windows PowerShell, pwsh = PowerShell 7, cmd = Command Prompt, wsl = Linux (WSL)"); return }
        if (k !in Sys.SHELLS) { L.add("usage: shell ps | pwsh | cmd | wsl"); return }
        shellKind = k; L.add("shell set to " + k); save()
    }

    /** saves and closes the app (used after restarting with different rights) */
    fun quit() { save(); onCleared(); PrefsIO.drain(); kotlin.system.exitProcess(0) }

    fun onBlur() { save(); pausedAt = System.currentTimeMillis() }
    fun onFocus() {
        Sfx.reset()
        val away = System.currentTimeMillis() - pausedAt
        val shouldLock = !pickerBusy && pinOn && pinHas && pinResume && setupStage == 99 && pausedAt > 0L && away > 15_000L
        pickerBusy = false
        if (shouldLock) pinLockOverlay = true
    }

    private fun post(L: MutableList<String>, s: String) { Dbg.log("post: " + s.take(90)); viewModelScope.launch(Dispatchers.Main) { L.add(s) } }

    private fun loadPackPath(path: String, L: MutableList<String>) {
        val txt = runCatching { File(path).readText() }.getOrNull()
        if (txt == null || !txt.trimStart('\uFEFF').trimStart().startsWith("NEXPACK")) L.add("cannot read a .nex pack at: " + path)
        else { pendingPack = txt; L.add("pack loaded: " + path); L.add("enter update code:") }
    }

    fun setProfile(p: String) { sfxProfile = p; Sfx.init(ctx!!, p); save() }
    fun testSound() { viewModelScope.launch { for (s in listOf("key", "tab", "enter", "ok", "err", "open", "letter", "logo")) { Sfx.play(s); delay(380) } } }

    private fun clearImage(name: String) { runCatching { File(ctx!!.filesDir, name).delete() }; save() }
    fun clearBg() { clearImage("ui_bg.img"); bgImage = null }
    fun clearLogo() { clearImage("ui_logo.img"); logoImage = null }
    private fun decodeImage(path: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
        val f = File(path)
        if (!f.exists()) null else org.jetbrains.skia.Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap()
    }.getOrNull()
    fun loadImages() {
        viewModelScope.launch(Dispatchers.IO) {
            val d = ctx!!.filesDir
            val b = decodeImage(File(d, "ui_bg.img").path); val l = decodeImage(File(d, "ui_logo.img").path)
            withContext(Dispatchers.Main) { bgImage = b; logoImage = l }
        }
    }
    private fun copyFile(src: File, name: String): Boolean = runCatching {
        src.inputStream().use { i -> File(ctx!!.filesDir, name).outputStream().use { i.copyTo(it) } }; true }.getOrDefault(false)
    fun setBgImage(c: Context, src: File) {
        if (copyFile(src, "ui_bg.img")) { loadImages(); lines.add("background image set  (bgimage opacity N)") } else lines.add("could not read that image")
    }
    fun setLogo(c: Context, src: File) {
        if (copyFile(src, "ui_logo.img")) { loadImages(); lines.add("intro logo set  (preview: boot)") } else lines.add("could not read that image")
    }
    fun setFont(c: Context, src: File) {
        val f = File(c.filesDir, "custom_font.ttf")
        val ok = runCatching {
            src.inputStream().use { i -> f.outputStream().use { i.copyTo(it) } }
            val b = ByteArray(4); f.inputStream().use { it.read(b) }
            (b[0] == 0.toByte() && b[1] == 1.toByte() && b[2] == 0.toByte() && b[3] == 0.toByte()) || String(b) in listOf("OTTO", "true", "ttcf")
        }.getOrDefault(false)
        if (!ok) { f.delete(); lines.add("not a valid .ttf/.otf font"); return }
        customFont = runCatching { FontFamily(androidx.compose.ui.text.platform.Font(f)) }.getOrNull()
        if (customFont != null) { fontName = "custom"; MONO = fontFor("custom"); save(); lines.add("custom font applied") } else lines.add("font could not be loaded")
    }
    fun applyTheme(n: String) { themeCmd(n, lines); save() }
    private fun themeCmd(arg: String, L: MutableList<String>) {
        val a = arg.trim(); val w = a.substringBefore(' '); val rest = a.substringAfter(' ', "").trim()
        when {
            a.isEmpty() || a == "list" -> L.add("themes: " + (THEMES.keys + customThemes.keys).joinToString(" ") + "\nusage: theme <name> | theme save <name> | theme del <name>")
            w == "save" && rest.isNotEmpty() -> { customThemes[rest] = accent.toArgb(); customThemeBg[rest] = BG.toArgb(); L.add("saved theme '" + rest + "'"); save() }
            w == "del" && rest.isNotEmpty() -> { customThemes.remove(rest); customThemeBg.remove(rest); L.add("deleted '" + rest + "'"); save() }
            customThemes.containsKey(a) -> { accent = Color(customThemes[a]!!); customThemeBg[a]?.let { BG = Color(it) } }
            THEMES.containsKey(a) -> { accent = Color(THEMES[a]!!); if (a == "mono") BG = Color(0xFF080808) }
            else -> L.add("unknown theme: " + a + "  (try: theme list)")
        }
    }

    // ---------- operator / debug / adb / chat ----------
    fun createIdentity(nm: String, pw: String) {
        Identity.create(prefs!!, nm, pw)
        callsign = nm; prompt = nm
        prefs!!.edit().putBoolean("setupDone", true).apply()
        save(); Dbg.log("operator created " + Identity.id)
    }
    fun finishSetup() { setupStage = 99; booted = false }
    /** after the operator password is accepted: PIN (if on) -> Renilla intro (first time) -> boot */
    fun afterPassword() { if (pinOn && pinHas) setupStage = 21 else afterPin() }
    fun afterPin() { if (!renillaSeen) setupStage = 7 else finishSetup() }
    fun renillaDone() {
        renillaSeen = true; save()
        if (renReplay) { renReplay = false; setupStage = 99 } else finishSetup()
    }
    fun pinCreated(pin: String) { Pin.set(prefs!!, pin); pinHas = true; pinOn = true; save(); Dbg.log("pin set") }
    fun pinDisabled() { pinOn = false; save() }
    fun pinRemoved() { Pin.clear(prefs!!); pinHas = false; pinOn = false; save() }
    fun pinToggle(on: Boolean) {
        if (on) { if (!pinHas) pinMode = 1 else { pinOn = true; save() } }
        else if (pinOn) { if (pinHas) pinMode = 2 else { pinOn = false; save() } }
    }
    private fun pinCmd(arg: String, L: MutableList<String>) {
        when (arg.trim()) {
            "set" -> pinMode = 1
            "on" -> pinToggle(true)
            "off" -> pinToggle(false)
            "remove" -> if (pinHas) pinMode = 3 else L.add("no PIN is set")
            else -> L.add("login PIN: " + (if (pinOn) "ON" else "OFF") + (if (pinHas) "  (" + Pin.len + " digits)" else "  (not set)") +
                "\nusage: pin set | pin on | pin off | pin remove\nmore options: MENU > LOGIN PIN")
        }
    }

    private fun rawCmd(arg: String, L: MutableList<String>) {
        val sub = arg.substringBefore(' ').trim(); val rest = arg.substringAfter(' ', "").trim()
        when (sub) {
            "", "status" -> {
                L.add("raw terminal: " + (if (rawMode) "ON" else "OFF") + "   shell: " + shellKind + "   admin: " + (if (isAdmin) "ON" else "OFF"))
                L.add("usage: raw on/off | raw run <cmd>   (raw on = every line goes straight to the shell)")
            }
            "off" -> { rawMode = false; L.add("raw terminal off") }
            "on" -> { rawMode = true; L.add("raw terminal ON - every line now goes straight to " + shellKind + (if (isAdmin) " (Administrator)" else "") + ".\ntype: raw off   to leave") }
            "run" -> runShell(rest, L, cwds[tab])
            else -> runShell((sub + " " + rest).trim(), L, cwds[tab])
        }
    }

    private fun debugCmd(arg: String, L: MutableList<String>) {
        val c = ctx!!
        when (arg.substringBefore(' ')) {
            "log" -> L.add(Dbg.tail(40).ifEmpty { "(log is empty)" })
            "crash" -> L.add(Dbg.lastCrash(c) ?: "no crash recorded")
            "clear" -> { Dbg.clear(c); L.add("debug log and crash record cleared") }
            "fps" -> { debugFps = arg.endsWith("on"); L.add("fps overlay " + (if (debugFps) "ON" else "OFF")) }
            else -> L.add(Dbg.report(c, this))
        }
    }

    private fun accountCmd(arg: String, L: MutableList<String>) {
        when (arg.trim()) {
            "" -> L.add("operator: " + (if (Identity.ready) Identity.id else "none") + "\npassword: " + (if (Identity.hasPassword) "set" else "none") +
                "\nthe name is permanent. account reset confirm  wipes this identity (a new, different ID is created)")
            "reset confirm" -> {
                chatStop(L); Identity.reset(prefs!!); friendIds.clear(); friendIps.clear()
                Pin.clear(prefs!!); pinHas = false; pinOn = false; renillaSeen = false
                prefs!!.edit().putBoolean("setupDone", false).apply(); save(); setupStage = 0; booted = false
            }
            else -> L.add("usage: account | account reset confirm")
        }
    }

    private val idRe = Regex("^[a-z0-9_]{3,16}#[0-9a-f]{8}$")

    private fun chatEvent(kind: String, id: String, text: String) {
        viewModelScope.launch(Dispatchers.Main) {
            val nm = id.substringBefore('#')
            val L = tabs[chatTab.coerceIn(0, 4)]
            when (kind) {
                "tick", "presence" -> onlineSet = net?.onlineIds() ?: emptySet()
                "msg" -> { if (chatPeer == id) L.add(nm + ": " + text) else L.add("[" + nm + "] " + text); Sfx.play("tab") }
                "request" -> { if (!pendingReq.contains(id)) pendingReq.add(id); L.add("[chat] " + id + " wants to connect.  accept " + nm + "  /  decline " + nm); Sfx.play("ok") }
                "connected" -> L.add("[chat] reached " + nm + " - waiting for them to accept")
                "accepted" -> { L.add("[chat] " + nm + " accepted - you are live"); Sfx.play("ok") }
                "declined" -> { L.add("[chat] " + nm + " declined"); if (chatPeer == id) chatPeer = null; Sfx.play("err") }
                "left" -> { L.add("[chat] " + nm + " disconnected"); pendingReq.remove(id); if (chatPeer == id) chatPeer = null }
                "error" -> { L.add("[chat] could not reach " + nm + ": " + text); if (chatPeer == id) chatPeer = null; Sfx.play("err") }
            }
            if (kind != "tick") Dbg.log("chat " + kind + " " + id + " " + text.take(40))
        }
    }

    fun chatStart(L: MutableList<String>) {
        if (!Identity.ready) { L.add("no operator identity yet"); return }
        if (net != null) { L.add("chat is already on"); return }
        val n = ChatNet({ id -> friendIds.contains(id) }, { k, id, tx -> chatEvent(k, id, tx) })
        net = n; chatOn = true; chatTab = tab
        n.start { err -> viewModelScope.launch {
            if (err != null) { net = null; chatOn = false; L.add("chat failed to start: " + err); Dbg.log("chat start failed: " + err) }
            else { L.add("chat ON  id " + Identity.id + "  port " + n.port); L.add("both PCs need the same network (allow NexTerm in the Windows firewall). no server is used.") }
        } }
    }
    fun chatStop(L: MutableList<String>) { net?.stop(); net = null; chatOn = false; chatPeer = null; onlineSet = emptySet(); pendingReq.clear(); L.add("chat OFF") }
    private fun chatCmd(arg: String, L: MutableList<String>) {
        when (arg.trim()) {
            "on" -> chatStart(L)
            "off" -> chatStop(L)
            else -> L.add("chat: " + (if (chatOn) "ON" else "OFF") + "   friends " + friendIds.size + "   online " + onlineSet.size + "\nusage: chat on/off | friend add <id> | friends | connect <name>")
        }
    }
    fun addFriend(id: String, L: MutableList<String>) {
        val x = id.trim().lowercase()
        when {
            !idRe.matches(x) -> L.add("that is not a valid ID (format: name#12ab34cd)")
            x == Identity.id -> L.add("that is your own ID")
            friendIds.contains(x) -> L.add("already friends with " + x)
            else -> { friendIds.add(x); L.add("added friend " + x); save(); Sfx.play("ok") }
        }
    }
    private fun friendCmd(arg: String, L: MutableList<String>) {
        val sub = arg.substringBefore(' ').trim(); val rest = arg.substringAfter(' ', "").trim()
        when (sub) {
            "add" -> addFriend(rest, L)
            "remove", "del" -> if (friendIds.remove(rest)) { friendIps.remove(rest); L.add("removed " + rest); save() } else L.add("not a friend: " + rest)
            "ip" -> { val p = rest.split(" ")
                if (p.size == 2 && idRe.matches(p[0])) { friendIps[p[0]] = p[1]; L.add("address saved for " + p[0]); save() } else L.add("usage: friend ip <id> <address>") }
            "", "list" -> L.add(if (friendIds.isEmpty()) "no friends yet.  friend add <name#id>" else friendIds.joinToString("\n") { (if (onlineSet.contains(it)) "[online]  " else "[offline] ") + it })
            else -> L.add("usage: friend add/remove/ip/list")
        }
    }
    fun connectTo(target: String, L: MutableList<String>) {
        val q = target.trim().lowercase()
        if (q.isEmpty()) { L.add("usage: connect <name>      (see: friends)"); return }
        if (!Identity.ready) { L.add("no operator identity"); return }
        if (net == null) { chatStart(L); L.add("chat started - wait a few seconds for people to appear, then connect again"); return }
        val n = net ?: return
        val m = (friendIds.toList() + n.onlineIds()).distinct().filter { it == q || it.substringBefore('#') == q }
        if (m.isEmpty()) { L.add("no friend or nearby user called '" + q + "'.  add them: friend add <name#id>"); return }
        if (m.size > 1) { L.add("several matches - use the full ID:\n" + m.joinToString("\n")); return }
        val id = m[0]
        val tg = n.target(id) ?: friendIps[id]?.let { it to 47475 }
        if (tg == null) { L.add(id + " is not visible on this network. same Wi-Fi?  or: friend ip " + id + " <address>"); return }
        chatTab = tab; chatPeer = id
        L.add("== connecting to " + id + " ...   (/exit to leave, /help)")
        n.connect(id, tg.first, tg.second)
    }
    private fun answerReq(name: String, yes: Boolean, L: MutableList<String>) {
        val n = net
        if (n == null) { L.add("chat is off"); return }
        val q = name.trim().lowercase()
        val id = pendingReq.firstOrNull { it == q || it.substringBefore('#') == q } ?: (if (q.isEmpty()) pendingReq.firstOrNull() else null)
        if (id == null) { L.add("no pending request" + (if (q.isEmpty()) "" else " from " + q)); return }
        pendingReq.remove(id)
        if (n.acceptPeer(id, yes)) {
            if (yes) { chatTab = tab; chatPeer = id; L.add("== chat with " + id + " ==   (/exit to leave, /help)") } else L.add("declined " + id)
        } else L.add("that request expired")
    }
    private fun chatInput(peer: String, text: String, L: MutableList<String>) {
        if (text.isEmpty()) return
        val n = net
        if (text.startsWith("/")) {
            when (text.substringBefore(' ')) {
                "/exit", "/quit", "/leave" -> { chatPeer = null; L.add("== left chat view (connection stays open) ==") }
                "/disconnect" -> { n?.closePeer(peer); chatPeer = null; L.add("== disconnected ==") }
                "/clear" -> L.clear()
                "/who" -> L.add("you:  " + Identity.id + "\npeer: " + peer + "  " + (if (n?.hasSession(peer) == true) "live" else "not live"))
                "/friend" -> addFriend(peer, L)
                else -> L.add("chat commands: /exit /disconnect /clear /who /friend")
            }
            return
        }
        val err = if (n == null) "chat is off" else n.sendText(peer, text.take(1000))
        if (err == null) { L.add(Identity.name + ": " + text); Sfx.play("key") } else L.add("[chat] " + err)
    }

    private fun setLine(L: MutableList<String>, i: Int, s: String) { if (i in 0 until L.size) L[i] = s }
    fun topCmds(): List<String> = history.map { it.substringBefore(' ') }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.take(4).map { "${it.value}x ${it.key}" }

    private fun play(src: String, L: MutableList<String>) {
        val c = ctx ?: return
        runCatching {
            player?.release()
            val s = src.trim().trim('"')
            player = if (s.startsWith("http://", true) || s.startsWith("https://", true)) AudioPlayer.url(java.net.URL(s)).apply { start() }
                else { val f = File(s).let { if (it.isAbsolute) it else File(cwds[tab], s) }
                    if (!f.isFile) { L.add("play: file not found: " + f.path); return }
                    AudioPlayer.file(f).apply { start() } }
            L.add("▶ playing $s   (wav, mp3, ogg, flac)")
        }.onFailure { L.add("play error: ${it.message}") }
    }

    private fun runShell(cmd: String, L: MutableList<String>, dir: String) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val p = Sys.start(shellKind, cmd, dir)
            val r = p.inputStream.bufferedReader(Charsets.UTF_8)
            while (true) { val l = r.readLine() ?: break; withContext(Dispatchers.Main) { L.add(l) } }
        } catch (e: Throwable) { withContext(Dispatchers.Main) { L.add("error: ${e.cause?.message ?: e.message}"); Dbg.log("shell error: " + (e.cause?.message ?: e.message)) } }
        refreshFiles()
        withContext(Dispatchers.Main) { save() }
    }

    fun onCleared() { player?.release(); bgm?.release(); net?.stop() }
}

var customFont: FontFamily? = null
fun fontFor(n: String): FontFamily = when (n) {
    "custom" -> customFont ?: FontFamily.Monospace
    "sans" -> FontFamily.SansSerif
    "serif" -> FontFamily.Serif
    else -> FontFamily.Monospace
}

val RAW_LOCAL = setOf("raw", "pin", "renilla", "help", "clear", "cd", "menu", "history", "tab", "admin", "shell", "fullscreen", "debug", "friends", "theme", "sfx", "music", "changelog")

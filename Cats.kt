package com.nexterm
object CatsBase {
    val art = listOf(
" /\\_/\\\n( o.o )\n > ^ <",
" /\\_/\\\n( -.- )  zzz\n > ^ <",
" /\\___/\\\n(  o o  )\n(  =^=  )\n (______)",
"  |\\__/,|   (`\\\n  |_ _  |.--.) )\n  ( T   )     /\n (((^_(((/(((_/",
" /\\_/\\\n( ^.^ )\n(\")_(\")",
"    _._     _,-'\"\"`-._\n(,-.`._,'(       |\\`-/|\n    `-.-' \\ )-`( , o o)\n          `-    \\`_`\"'-",
" =^..^=\n  /  \\\n (_/\\_)~",
"  /\\_____/\\\n /  o   o  \\\n( ==  ^  == )\n )         (\n(           )\n( (  )   (  ) )\n(__(__)___(__)__)",
" ,_     _,\n |\\\\_,-~/\n / _  _ |    ,--.\n(  @  @ )   / ,-'\n \\  _T_/-._( (\n /         `. \\\n|         _  \\ |\n \\ \\ ,  /      |\n  || |-_\\__   /\n ((_/`(____,-'",
"      /\\     /\\\n     {  `---'  }\n     {  O   O  }\n     ~~>  V  <~~\n      \\  \\|/  /\n       `-----'____\n       /     \\    \\_\n      {       }\\  )_\\_   _\n      |  \\_/  |/ /  /_/ \\_\\\n       \\__/  /(_/     \\__/\n         (__/")
}

object Cats {
    val art: List<String> = CatsBase.art + listOf(
"""  /\_/\
 ( o.o )
  > ^ <
 /|   |\
(_|   |_)""",
""" /\_/\    ><(((°>
( ^.^ )
 (")(")""",
""" /\_/\
( >.< )
 /   \
(__ __)""",
"""   _____
  /     \
 | ^   ^ |
 |   w   |
 '-------'""",
"""    |\      _,,,---,,_
ZZZzz /,`.-'`'    -.  ;-;;,_
     |,4-  ) )-,_. ,\ (  `'-'
    '---''(_/--'  `-'\_)""",
"""=^.^=   meow~""",
""" /\___/\
(  o_o  )
 \  ~  /
  )   (
 (_/ \_)""",
""" /\_/\
( o.o )  [QWERTY]
 > ^ <   |_||_||_|""",
"""        /\_/\
   ____/ o o \
 /~____  =ø= /
(______)__m_m)""",
"""   /\_/\ /
  ( ^.^ )
  (  >  )
  /|777|\
 (_|___|_)""")
}

class Calc(private val s: String) {
    private var i = 0
    fun parse(): Double { val v = expr(); skip(); if (i < s.length) error("bad"); return v }
    private fun skip() { while (i < s.length && s[i] == ' ') i++ }
    private fun expr(): Double {
        var v = term(); var go = true
        while (go) { skip()
            if (i < s.length && (s[i] == '+' || s[i] == '-')) { val o = s[i++]; val r = term(); v = if (o == '+') v + r else v - r } else go = false }
        return v
    }
    private fun term(): Double {
        var v = factor(); var go = true
        while (go) { skip()
            if (i < s.length && (s[i] == '*' || s[i] == '/' || s[i] == '%')) { val o = s[i++]; val r = factor()
                v = when (o) { '*' -> v * r; '/' -> v / r; else -> v % r } } else go = false }
        return v
    }
    private fun factor(): Double {
        skip()
        if (i < s.length && s[i] == '-') { i++; return -factor() }
        if (i < s.length && s[i] == '(') { i++; val v = expr(); skip(); i++; return v }
        val st = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return s.substring(st, i).toDouble()
    }
}

object Cmds {
    val names = listOf("help", "clear", "history", "theme", "color", "fontsize", "scanlines", "globe", "prompt", "alias",
        "neofetch", "sysmon", "sysinfo", "matrix", "hack", "load", "timer", "catwalk", "catsay", "cowsay", "fortune", "calc",
        "banner", "base64", "unb64", "md5", "sha1", "sha256", "hex", "bin", "rot13", "morse", "leet", "rev", "upper", "lower",
        "uuid", "rand", "dice", "coin", "pass", "lorem", "colors", "now", "epoch", "count", "ascii", "battery", "ram",
        "admin", "shell", "fullscreen", "play", "pause", "resume", "stop", "boot", "reset", "tab", "about", "credits", "sudo", "update", "changelog", "macros", "menu", "music", "sfx", "man", "topics", "bg", "font", "scan", "panel", "intro", "callsign", "cursor", "uiscale", "anim", "panelfill", "bgimage", "logo", "raw", "debug", "chat", "friend", "friends", "connect", "accept", "decline", "myid", "myip", "account", "pin", "renilla")
    fun matches(p: String): List<String> = if (p.isBlank() || ' ' in p) emptyList() else names.filter { it.startsWith(p) }.distinct()
    fun complete(p: String): String? =
        if (p.isBlank() || ' ' in p) null else names.firstOrNull { it.startsWith(p) && it != p }

    private val QUOTES = listOf("Talk is cheap. Show me the code. - Linus Torvalds",
        "Software is eating the world. Terminals are eating software.", "There is no place like 127.0.0.1",
        "It works on my machine.", "sudo make me a sandwich", "Real programmers use cat. Cat programmers use paws.",
        "rm -rf doubt", "The quieter you become, the more you can hear the fans.", "Have you tried turning it off and on again?",
        "Unix is user-friendly. It's just selective about who its friends are.")
    private val MORSE = ".- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --..".split(" ")
    private fun hash(alg: String, s: String) =
        java.security.MessageDigest.getInstance(alg).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun bubble(t: String): String { val b = "-".repeat(t.length + 2); return " $b\n< $t >\n $b" }
    private fun fmt(d: Double) = if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    class Rel(val v: String, val title: String, val items: List<String>)
    val RELS = listOf(
        Rel("2.5-windows", "WINDOWS PORT", listOf("native Windows app (Compose Desktop), installer + portable build", "ADMIN mode replaces Shizuku: admin on / off / run <cmd> (UAC prompt)", "raw terminal replaces adb: raw on / raw off", "shell ps|pwsh|cmd|wsl picks the command interpreter", "F11 / fullscreen toggles full screen, ESC closes panels", "wav / mp3 / ogg / flac music, GIF backgrounds, beat sync", "settings live in %APPDATA%\\NexTerm")),
        Rel("2.4-hotfix5", "UI SYNC + APP ICON", listOf("UI SYNC (MENU > BACKGROUND MUSIC): the whole UI bops to the beat of your music", "SYNC INTENSITY 10-100% and SYNC DELAY for Bluetooth headphones", "beats are mapped once when you choose a music file, no permissions needed", "new NexTerm launcher icon")),
        Rel("2.4-hotfix5", "INTRO SETTINGS", listOf("INTRO GLITCH slider (0-2) for the new boot intro", "LEGACY BOOT toggle: the original text-only boot", "intro main + 2nd colors are recolorable (MENU > INTRO)", "terminal: intro glitch N, intro legacy on|off, intro color / color2 #RRGGBB|reset")),
        Rel("2.4-hotfix4", "GIFS + COLOR PICKER + FIXES", listOf("animated GIF / WebP backgrounds and intro logos (MENU > IMAGES)", "accent color picker: drag the square and hue bar, COPY / PASTE a #RRGGBB code", "hue no longer jumps or sticks when saturation is 0", "clearing a background or logo from the terminal also removes its animation", "rand with a negative number no longer crashes", "emoji typed on a hardware keyboard are no longer cut in half", "Renilla matches whole words only (no more greeting on 'they')", "Renilla trivia: dot count corrected to 686")),
        Rel("2.4-hotfix2", "XORPEN + CHANGELOG WINDOW + RENILLA HUB", listOf("MADE BY XORPEN boot splash with animated logo", "changelog is now an animated window (scroll, jump chips, dividers)", "Renilla: 5 new faces (love, sleepy, dizzy, sad, star) + particle effects", "pet her (drag), poke her (tap combos), she falls asleep when idle", "hold Renilla: ring fills, then opens the Direct Link", "Direct Link: dialogue tree, Q&A, games, jokes, bond levels, ask-anything box", "Renilla reacts to color, music and scanline changes", "changelog text = old terminal view")),
        Rel("2.4-bugfix1", "BUGFIX 1 + RENILLA", listOf("SHIFT+TAB works (TAB now cycles matches)", "first-boot password: numbers and shift symbols fixed", "Renilla: dot-matrix cat assistant with a voice", "pixel ? help buttons in the settings menu", "optional login PIN (menu > LOGIN PIN)")),
        Rel("2.4", "OPERATORS, CHAT AND DEBUG", listOf("beta warning + first-boot setup", "permanent operator ID, optional password", "serverless encrypted chat: connect <user>", "friends page + ID at the bottom of the menu", "adb terminal: adb on / adb off (Shizuku)", "debug: report, log, crash trace, fps", "crash recorder + what's-new after updates", "changelog all / changelog <version>")),
        Rel("2.3", "CUSTOMIZATION", listOf("Shizuku connection fixed (manifest typo)", "monochrome default theme", "theme save / del / list", "UI scale, animation speed", "background image + intro logo image", "custom fonts (.ttf / .otf)", "performance pass (cached scanlines etc)")),
        Rel("2.2.2", "SOUND + UPDATER", listOf("eDEX-style sound engine, 4 profiles", "audio recovers after screen recording", "session installer + silent Shizuku install", "shizuku test / auto, 25+ settings")),
        Rel("2.2.1", "FIXES", listOf("Shizuku shell directory fix", "rewritten help system")),
        Rel("2.2", "AUDIO + MENU", listOf("interface sounds, background music", "settings menu, help topics", "smoother animations")),
        Rel("2.1", "UPDATES", listOf(".nex update packs with codes", "APK install, changelog, macros", "custom themes and art")),
        Rel("2.0", "BIG UPDATE", listOf("new intro, cat1-cat20, 60+ commands", "data stream panel, status bar, TAB complete")),
        Rel("1.2", "UI", listOf("eDEX-style UI, boot, globe, 5 tabs", "keyboard, autosave, landscape, Shizuku")),
        Rel("1.0", "FIRST BUILD", listOf("terminal, cat art, media playback")))
    fun releases(): List<Rel> = RELS
    fun changelog(arg: String): String {
        val a = arg.trim().lowercase().removePrefix("v")
        val sel = when {
            a == "all" -> RELS
            a == "new" -> RELS.take(1)
            a.isEmpty() -> RELS.take(2)
            else -> RELS.filter { it.v == a || it.v.startsWith(a) }
        }
        if (sel.isEmpty()) return "no such version. try: changelog all   (" + RELS.joinToString(" ") { it.v } + ")"
        return "== CHANGELOG ==\n" + sel.joinToString("\n\n") { r -> "v" + r.v + "  " + r.title + "\n" + r.items.joinToString("\n") { x -> "  + " + x } }
    }

    private val TOPICS = mapOf(
        "cats" to "cat1..cat20  ASCII cats\ncatwalk  animated cat\ncatsay <text>  cat says it\ncowsay <text>  cow says it",
        "look" to "theme <name>   colors lists them\ncolor #RRGGBB  custom accent\nfontsize 8-24\nscanlines  globe  prompt <name>\nmenu  settings with theme swatches",
        "sound" to "sfx on|off|vol N\nsfx profile edex|retro|soft|mech\nsfx keys  typing sounds on/off\nsfx test  plays every sound\nsfx reset  restart audio engine\nmusic pick|toggle|stop|vol N\nmenu  same controls with buttons\nNo sound? run: sfx reset",
        "keys" to "TAB  autocomplete (press again to cycle)\nSHIFT+TAB  cycle backwards\nUP  previous command\nSHIFT  symbols and capitals\nFILES panel: folder = cd,\n  audio = play, other = preview\nCTRL+V pastes, F11 full screen, ESC closes panels",
        "admin" to "admin status  shows your rights\nadmin on   restart NexTerm as Administrator (UAC)\nadmin off  restart with normal rights\nadmin run <cmd>  one elevated command\nadmin test  runs whoami\nadmin auto  ask at every launch\nIn admin mode every command runs elevated.\nshell ps|pwsh|cmd|wsl  picks the interpreter",
        "packs" to ".nex files add content, not code:\n  alias, macro, theme, art, note\nFormat:\n NEXPACK v1\n name: My Pack\n code-sha256: <hash of code>\n ---\n alias ll=ls -la\n macro hi=cat3 ; banner hi\n theme blue #3060FF\n art logo=line1\\nline2\n note shown in changelog\nGet a hash: sha256 <code>\nLoad: update (pick file, enter code)",
        "update" to "update  pick a file:\n .nex pack -> asks for its code\nchangelog  macros",
        "util" to "calc uuid rand pass lorem now epoch\nhistory alias",
        "text" to "banner rev upper lower leet rot13\nmorse count",
        "crypto" to "base64 unb64 md5 sha1 sha256\nhex bin ascii",
        "system" to "neofetch sysmon sysinfo battery ram\nadmin status",
        "media" to "play <path or url>  wav mp3 ogg flac\npause  resume  stop\nFILES panel: tap an audio file",
        "custom" to "uiscale 0.6-1.6   scale the whole UI\nanim 0-2   animation speed, 0 = off\nbgimage pick|clear|opacity N   (GIFs animate)\nlogo pick|clear   intro logo image (GIFs animate)\nfont pick|custom|mono|sans|serif\nbg #RRGGBB   panelfill 0-90\nscan 0-100   cursor block|line|bar\npanel left|right|status on|off\ncallsign <name>   intro on|off\nintro glitch 0-2   intro legacy on|off\nintro color|color2 #RRGGBB|reset\nAll of it saves automatically.",
        "chat" to "No server: PCs talk directly over the\nsame network (allow NexTerm in the Windows firewall), end-to-end encrypted.\n1 chat on   (shows your ID and port)\n2 friend add name#12ab34cd\n  (or menu > FRIENDS > ADD FROM CLIPBOARD)\n3 connect <name>\nThey get a request: accept <name> / decline\nIn a chat: /exit /disconnect /clear /who /friend\nNot found? friend ip <id> <address>\nmyip shows your address. Both must be online.",
        "raw" to "raw on    every line goes straight to the shell\nraw off   back to normal\nraw run <cmd>   one command\nUses PowerShell unless you set: shell cmd|pwsh|wsl",
        "debug" to "debug   full report\ndebug log   recent events\ndebug crash   last crash trace\ndebug fps on|off   frame-rate overlay\ndebug clear   wipe log and crash record\nSend the report when reporting a bug.",
        "account" to "account   show your operator ID\nThe name is permanent. The ID ends with a\nkey fingerprint, so it cannot be faked.\naccount reset confirm   wipes identity and\n  friends; you get a new, different ID.",
        "themes" to "theme <name>   mono is the default\ntheme save <name>   keep this look\ntheme del <name>   theme list\nMENU: hue / saturation / brightness\nsliders, background level, presets.",
        "pin" to "Optional login PIN, 4-8 digits.\nMENU > LOGIN PIN: on/off, set/change,\n  remove, new PIN length, lock on return.\npin set | pin on | pin off | pin remove\nTurning it off or removing it asks for\nthe current PIN first. 5 wrong tries = 30s lock.",
        "renilla" to "Renilla is the cat assistant. She lives in the\nsettings menu (MENU) and not on the main screen.\nTap a pixel ? next to any setting and she\nexplains it. Tap her for a surprise.\nrenilla voice  toggles her voice\nrenilla intro  replays the first-boot intro",
        "fun" to "matrix hack load timer fortune dice coin",
        "shell" to "Unknown commands run in PowerShell:\n ls, pwd, cat file, ping host, ipconfig\ncd <dir>  changes folder\ntab <1-5>  switches terminal\nshell cmd|pwsh|wsl  changes interpreter\nadmin on  for Administrator rights")

    private const val TABLE = """help|help [topic|command|all]|show help
topics|topics|list help topics
clear|clear|clear this tab
history|history|show recent commands
theme|theme <name>/save/del/list|switch or save themes
colors|colors|list built-in themes
color|color #RRGGBB|custom accent color
fontsize|fontsize <8-24>|terminal text size
scanlines|scanlines|toggle CRT scanlines
globe|globe|toggle the globe
prompt|prompt <name>|change prompt name
alias|alias a=cmd|create a shortcut
neofetch|neofetch|system summary and a cat
sysmon|sysmon|one-line resource stats
sysinfo|sysinfo|same as sysmon
battery|battery|battery level
ram|ram|memory use
matrix|matrix|falling code animation
hack|hack|fake intrusion sequence
load|load|progress bar animation
timer|timer <sec>|countdown, max 600
catwalk|catwalk|animated walking cat
catsay|catsay <text>|cat speech bubble
cowsay|cowsay <text>|cow speech bubble
fortune|fortune|random quote
calc|calc <expr>|math, e.g. calc (2+3)*4
banner|banner <text>|boxed title
base64|base64 <text>|encode text
unb64|unb64 <text>|decode base64
md5|md5 <text>|MD5 hash
sha1|sha1 <text>|SHA-1 hash
sha256|sha256 <text>|SHA-256 hash
hex|hex <text>|text to hex
bin|bin <n>|number to binary
rot13|rot13 <text>|ROT13 cipher
morse|morse <text>|text to morse
leet|leet <text>|1337 speak
rev|rev <text>|reverse text
upper|upper <text>|uppercase
lower|lower <text>|lowercase
uuid|uuid|random UUID
rand|rand [max]|random number
dice|dice|roll a d6
coin|coin|flip a coin
pass|pass [len]|random password
lorem|lorem|placeholder text
now|now|date and time
epoch|epoch|unix timestamp
count|count <text>|chars and words
ascii|ascii <text>|character codes
admin|admin status/on/off/run/test/auto|Administrator mode (UAC)
shell|shell ps/pwsh/cmd/wsl|choose the command interpreter
fullscreen|fullscreen|toggle full screen
play|play <path or url>|play audio (wav mp3 ogg flac)
pause|pause|pause playback
resume|resume|resume playback
stop|stop|stop playback
music|music pick/toggle/stop/vol N|background music
sfx|sfx on/off/vol N|interface sounds
menu|menu|open the settings panel
boot|boot|replay the intro
reset|reset|clear saved settings
tab|tab <1-5>|switch terminal tab
cd|cd <dir>|change folder
update|update|load a .nex pack
changelog|changelog [all/version]|version history
macros|macros|list pack content
about|about|about NexTerm
credits|credits|credits
raw|raw on/off/run <cmd>|send every line straight to the shell
debug|debug [log/crash/fps/clear]|diagnostics
chat|chat on/off|serverless local chat
friend|friend add/remove/ip/list|manage friends
friends|friends|open the friends page
connect|connect <name>|start a chat
accept|accept <name>|accept a chat request
decline|decline <name>|decline a chat request
myid|myid|show your operator ID
myip|myip|show your network address
account|account|operator account info
uiscale|uiscale <0.6-1.6>|scale the whole UI
anim|anim <0-2>|animation speed, 0 = off
panelfill|panelfill <0-90>|panel background fill
bgimage|bgimage pick/clear/opacity N|UI background image
logo|logo pick/clear|intro logo image
bg|bg #RRGGBB|background color
font|font mono/sans/serif/custom/pick|terminal font
scan|scan <0-100>|scanline strength
panel|panel left/right/status on/off|show or hide panels
cursor|cursor block/line/bar|cursor style
callsign|callsign <name>|intro greeting name
intro|intro on/off | glitch 0-2 | legacy on/off | color #hex | color2 #hex|boot animation settings
pin|pin set/on/off/remove|optional login PIN
renilla|renilla [intro/voice]|open settings and meet Renilla
sudo|sudo|try it"""

    private val USAGE: Map<String, Pair<String, String>> = TABLE.lines().mapNotNull { l -> l.split("|").takeIf { it.size == 3 } }
        .associate { it[0] to (it[1] to it[2]) }

    private val GROUPS = listOf(
        "CATS" to listOf("cat1-cat20", "catwalk", "catsay", "cowsay"),
        "FUN" to listOf("matrix", "hack", "load", "timer", "fortune", "dice", "coin"),
        "TEXT" to listOf("banner", "rev", "upper", "lower", "leet", "rot13", "morse", "count"),
        "CRYPTO" to listOf("base64", "unb64", "md5", "sha1", "sha256", "hex", "bin", "ascii"),
        "UTIL" to listOf("calc", "uuid", "rand", "pass", "lorem", "now", "epoch", "history", "alias"),
        "SYSTEM" to listOf("neofetch", "sysmon", "sysinfo", "battery", "ram", "admin", "shell", "fullscreen"),
        "LOOK" to listOf("theme", "colors", "color", "bg", "font", "fontsize", "uiscale", "anim", "scan", "scanlines", "panelfill", "bgimage", "logo", "globe", "cursor", "panel", "prompt", "callsign", "intro", "boot", "menu"),
        "SOUND" to listOf("sfx", "music"),
        "MEDIA" to listOf("play", "pause", "resume", "stop"),
        "SHELL" to listOf("cd", "tab", "clear", "reset"),
        "CHAT" to listOf("chat", "friend", "friends", "connect", "accept", "decline", "myid", "myip", "account"),
        "DEBUG" to listOf("debug", "raw"),
        "SECURITY" to listOf("pin", "account"),
        "RENILLA" to listOf("renilla"),
        "UPDATE" to listOf("update", "changelog", "macros"),
        "INFO" to listOf("help", "topics", "about", "credits"))

    private fun flow(items: List<String>, w: Int = 44): String {
        val sb = StringBuilder(); var line = "  "
        for (x in items) {
            if (line.length + x.length + 1 > w) { sb.append(line.trimEnd()).append("\n"); line = "  " }
            line += x + " "
        }
        return sb.append(line.trimEnd()).toString()
    }

    private const val INDEX = """NEXTERM v2.5 - HELP
  help all        every command
  help topics     list the topics
  help <topic>    e.g. help admin
  help <command>  e.g. help theme
Type a command and press ENTER.
TAB autocompletes, UP recalls history."""

    private fun help(a: String): String {
        val k = a.trim().lowercase()
        return when {
            k.isEmpty() -> INDEX
            k == "all" -> "== ALL COMMANDS ==\n" + GROUPS.joinToString("\n") { it.first + "\n" + flow(it.second) }
            k == "topics" -> "TOPICS\n" + flow(TOPICS.keys.toList())
            TOPICS.containsKey(k) -> "== " + k.uppercase() + " ==\n" + TOPICS[k]
            Regex("cat\\d+").matches(k) -> "cat1 .. cat20\nprint ASCII cat number N"
            USAGE.containsKey(k) -> USAGE[k]!!.let { k + " - " + it.second + "\nusage: " + it.first }
            else -> "no help for '" + k + "'\ntry: help all   help topics"
        }
    }

    fun handle(c: String, arg: String, ctx: Context): String? = when (c) {
        "help", "man", "topics" -> help(if (c == "topics") "topics" else arg)
        "fortune", "quote" -> QUOTES.random()
        "cowsay" -> bubble(arg.ifBlank { "moo" }) + "\n        \\   ^__^\n         \\  (oo)\\_______\n            (__)\\       )\\/\\\n                ||----w |\n                ||     ||"
        "catsay" -> bubble(arg.ifBlank { "meow" }) + "\n  \\\n   \\ /\\_/\\\n     ( o.o )\n      > ^ <"
        "banner" -> { val s = arg.ifBlank { "nexterm" }.uppercase().toList().joinToString(" "); val b = "═".repeat(s.length + 2); "╔$b╗\n║ $s ║\n╚$b╝" }
        "rev" -> arg.reversed()
        "upper" -> arg.uppercase()
        "lower" -> arg.lowercase()
        "leet" -> arg.map { when (it.lowercaseChar()) { 'a' -> '4'; 'e' -> '3'; 'i' -> '1'; 'o' -> '0'; 's' -> '5'; 't' -> '7'; else -> it } }.joinToString("")
        "rot13" -> arg.map { when (it) { in 'a'..'z' -> 'a' + (it - 'a' + 13) % 26; in 'A'..'Z' -> 'A' + (it - 'A' + 13) % 26; else -> it } }.joinToString("")
        "morse" -> arg.lowercase().map { if (it in 'a'..'z') MORSE[it - 'a'] else if (it == ' ') "/" else "" }.joinToString(" ")
        "count" -> "chars ${arg.length}, words ${arg.split(" ").count { it.isNotBlank() }}"
        "base64" -> java.util.Base64.getEncoder().encodeToString(arg.toByteArray())
        "unb64" -> runCatching { String(java.util.Base64.getMimeDecoder().decode(arg)) }.getOrElse { "invalid base64" }
        "md5" -> hash("MD5", arg)
        "sha1" -> hash("SHA-1", arg)
        "sha256" -> hash("SHA-256", arg)
        "hex" -> arg.toByteArray().joinToString(" ") { "%02x".format(it) }
        "ascii" -> arg.map { it.code }.joinToString(" ")
        "bin" -> arg.toIntOrNull()?.toString(2) ?: "usage: bin <int>"
        "calc" -> runCatching { fmt(Calc(arg).parse()) }.getOrElse { "calc error (try: calc (2+3)*4)" }
        "uuid" -> java.util.UUID.randomUUID().toString()
        "rand" -> (0..(arg.toIntOrNull() ?: 100).coerceAtLeast(0)).random().toString()   // a negative max used to throw on the empty range
        "dice" -> "dice: ${(1..6).random()}"
        "coin" -> if (Math.random() < 0.5) "HEADS" else "TAILS"
        "pass" -> { val cs = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@#%^&*"
            (1..(arg.toIntOrNull()?.coerceIn(4, 64) ?: 16)).map { cs.random() }.joinToString("") }
        "lorem" -> "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua."
        "colors" -> "themes: " + THEMES.keys.joinToString("  ") + "\nuse: theme <name>  or  color #RRGGBB"
        "now" -> java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", java.util.Locale.US).format(java.util.Date())
        "epoch" -> (System.currentTimeMillis() / 1000).toString()
        "battery" -> Stats.battery(ctx).let { if (it < 0) "No battery found (plugged in / desktop PC)" else "Battery: $it%" }
        "ram" -> Stats.ram(ctx).let { "RAM used ${it.first}M / ${it.second}M" }
        "sysinfo" -> Stats.summary(ctx)
        "about" -> "NexTerm v2.4 - an eDEX-UI inspired terminal for Windows.\nAdmin mode, 5 tabs, 20 cats, 60+ commands."
        "credits" -> "Inspired by eDEX-UI. Built with Kotlin + Jetpack Compose."
        "sudo" -> "nex is not in the sudoers file. This incident will be reported."
        else -> null
    }
}

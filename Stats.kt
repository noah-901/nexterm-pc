package com.nexterm
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** Live system numbers for the left panel. Windows: JVM management beans plus a few cached background queries. */
object Stats {
    private val os = runCatching { java.lang.management.ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean }.getOrNull()

    fun ram(c: Context): Pair<Long, Long> {
        val o = os ?: return 0L to 1L
        val total = o.totalMemorySize; val free = o.freeMemorySize
        return (total - free) / 1048576 to (total / 1048576).coerceAtLeast(1)
    }

    // battery: asked from Windows in the background once a minute. -1 = no battery (desktop PC / plugged in only)
    @Volatile private var bat = -1
    private var batStarted = false
    /** 0..100, or -1 when this PC has no battery */
    fun battery(c: Context): Int {
        if (!batStarted) {
            batStarted = true
            if (Sys.windows) Thread {
                while (true) {
                    val s = Sys.powershell("(Get-CimInstance Win32_Battery | Select-Object -First 1).EstimatedChargeRemaining", 20)?.trim()
                    bat = s?.toIntOrNull()?.coerceIn(0, 100) ?: -1
                    Thread.sleep(60_000)
                }
            }.also { it.isDaemon = true; it.start() }
        }
        return bat
    }

    private val root: File by lazy {
        val sd = System.getenv("SystemDrive")?.takeIf { it.isNotBlank() }?.let { File("$it\\") }
        sd?.takeIf { it.exists() } ?: File(Sys.home).toPath().root?.toFile() ?: File(".")
    }
    fun disk(): Pair<Long, Long> {
        val total = root.totalSpace; val free = root.usableSpace
        return (total - free) / 1073741824 to (total / 1073741824).coerceAtLeast(1)
    }

    @Volatile private var bootEpoch = 0L
    private var bootStarted = false
    /** minutes since Windows booted */
    fun uptime(): Long {
        if (!bootStarted) {
            bootStarted = true
            if (Sys.windows) Thread {
                val s = Sys.powershell("([DateTimeOffset](Get-CimInstance Win32_OperatingSystem).LastBootUpTime).ToUnixTimeMilliseconds()", 20)?.trim()
                bootEpoch = s?.toLongOrNull() ?: 0L
            }.also { it.isDaemon = true; it.start() }
        }
        val b = bootEpoch
        return if (b > 0) (System.currentTimeMillis() - b) / 60000 else java.lang.management.ManagementFactory.getRuntimeMXBean().uptime / 60000
    }

    // network totals from "netstat -e" (bytes received / sent, all adapters), refreshed every second in the background
    @Volatile private var rxB = 0L
    @Volatile private var txB = 0L
    private var netStarted = false
    private val NET_LINE = Regex("^\\s*\\S.*?\\s(\\d+)\\s+(\\d+)\\s*$")
    private fun startNet() {
        if (netStarted) return
        netStarted = true
        if (!Sys.windows) return
        Thread {
            while (true) {
                val o = Sys.capture(listOf("netstat.exe", "-e"), 5)
                val m = o?.lines()?.firstNotNullOfOrNull { NET_LINE.matchEntire(it) }
                if (m != null) { rxB = m.groupValues[1].toLongOrNull() ?: rxB; txB = m.groupValues[2].toLongOrNull() ?: txB }
                Thread.sleep(1000)
            }
        }.also { it.isDaemon = true; it.start() }
    }
    fun rx(): Long { startNet(); return rxB }
    fun tx(): Long { startNet(); return txB }

    /** whole-machine CPU load, 0..100 */
    fun cpu(): Float = ((os?.cpuLoad ?: 0.0) * 100.0).toFloat().coerceIn(0f, 100f)

    fun summary(c: Context): String { val r = ram(c); val d = disk(); val b = battery(c)
        return "RAM ${r.first}/${r.second}M | BAT ${if (b < 0) "AC" else "$b%"} | DISK ${d.first}/${d.second}G | UP ${uptime()}m" }
}

/**
 * Interface sounds. The cues are synthesized as PCM (same recipes as the Android version) and played through a small software
 * mixer on one Java Sound line, so many sounds can overlap and the pitch (rate) can change per sound.
 */
object Sfx {
    var enabled = true
    var vol = 0.6f
    var keys = true
    var profile = "edex"
    val profiles = listOf("edex", "retro", "soft", "mech")
    @Volatile private var pcmMap = java.util.concurrent.ConcurrentHashMap<String, ShortArray>()
    private class Voice(val d: ShortArray, val step: Double, val gain: Float) { var pos = 0.0 }
    private val voices = java.util.concurrent.CopyOnWriteArrayList<Voice>()
    private val wake = java.util.concurrent.Semaphore(0)
    @Volatile private var gen = 0
    @Volatile private var line: SourceDataLine? = null
    private var ctx: Context? = null
    private var lastInit = 0L
    private var fails = 0
    private const val SR = 44100
    private val rnd = java.util.Random(7)
    private var H: List<Double> = listOf(1.0, 0.0, 0.11, 0.0, 0.04)   // triangle-like: clean LCARS / console tone
    private var P = 1.0
    private var G = 1.0
    private fun n(ms: Int) = SR * ms / 1000

    private fun voice(f0: Double, f1: Double, ms: Int, amp: Double, atk: Int, decay: Double, harm: List<Double>): DoubleArray {
        val len = n(ms); val o = DoubleArray(len); var ph = 0.0; val atkS = n(atk).coerceAtLeast(1)
        for (i in 0 until len) {
            val t = i.toDouble() / len
            ph += 2 * Math.PI * (f0 + (f1 - f0) * t) / SR
            var s = 0.0
            for (k in harm.indices) s += Math.sin(ph * (k + 1)) * harm[k]
            o[i] = s * amp * Math.exp(-decay * t) * Math.min(1.0, i.toDouble() / atkS)
        }
        return o
    }
    private fun tone(f: Double, ms: Int, amp: Double = 0.4, decay: Double = 5.0, glide: Double = 1.0) =
        voice(f * P, f * P * glide, ms, amp * G, 2, decay, H)
    private fun burst(ms: Int, amp: Double, lp: Double, decay: Double): DoubleArray {
        val len = n(ms); val o = DoubleArray(len); var y = 0.0
        for (i in 0 until len) { y += lp * ((rnd.nextDouble() * 2 - 1) - y); o[i] = y * amp * G * Math.exp(-decay * i.toDouble() / len) }
        return o
    }
    private fun mix(vararg parts: Pair<Int, DoubleArray>): DoubleArray {
        val o = DoubleArray(parts.maxOf { n(it.first) + it.second.size })
        for (p in parts) { val s = n(p.first); for (i in p.second.indices) o[s + i] += p.second[i] }
        return o
    }
    // plate-style reverb: several decaying taps
    private fun verb(d: DoubleArray, m: Double): DoubleArray {
        val taps = listOf(29 to 0.5, 47 to 0.4, 71 to 0.3, 103 to 0.22, 149 to 0.15)
        val o = DoubleArray(d.size + n(149))
        for (i in d.indices) o[i] += d[i]
        for ((ms, g) in taps) { val dl = n(ms); for (i in d.indices) o[i + dl] += d[i] * g * m }
        return o
    }
    private fun pcm(d: DoubleArray, gain: Double = 1.0) = ShortArray(d.size) { (Math.tanh(d[it] * gain) * 30000).toInt().toShort() }
    private val SQ = listOf(1.0, 0.0, 0.33, 0.0, 0.2, 0.0, 0.14)

    // eDEX-style cues: short, clean, high electronic blips with a plate-reverb tail
    private fun defs(): Map<String, () -> ShortArray> = mapOf(
        "key" to { pcm(mix(0 to burst(6, 0.4, 0.45, 10.0), 0 to tone(1400.0, 14, 0.22, 9.0, 0.7))) },
        "key2" to { pcm(mix(0 to burst(6, 0.35, 0.35, 10.0), 0 to tone(1150.0, 14, 0.22, 9.0, 0.7))) },
        "key3" to { pcm(mix(0 to burst(6, 0.4, 0.55, 10.0), 0 to tone(1650.0, 12, 0.2, 9.0, 0.7))) },
        "line" to { pcm(mix(0 to burst(4, 0.3, 0.6, 12.0), 0 to tone(3200.0, 7, 0.1, 9.0))) },
        "letter" to { pcm(verb(tone(1760.0, 70, 0.4, 6.0), 0.8)) },
        "enter" to { pcm(verb(mix(0 to tone(1568.0, 70, 0.4, 5.5), 60 to tone(2093.0, 140, 0.42, 4.5)), 0.9)) },
        "tab" to { pcm(verb(tone(1320.0, 80, 0.38, 6.0, 0.85), 0.7)) },
        "err" to { pcm(verb(mix(0 to voice(200.0 * P, 190.0 * P, 90, 0.5 * G, 2, 3.0, SQ),
            100 to voice(150.0 * P, 140.0 * P, 160, 0.5 * G, 2, 3.0, SQ)), 0.5), 1.2) },
        "ok" to { pcm(verb(mix(0 to tone(1047.0, 60, 0.38, 5.0), 55 to tone(1319.0, 60, 0.38, 5.0), 110 to tone(1568.0, 160, 0.42, 4.0)), 1.0)) },
        "open" to { pcm(verb(mix(0 to burst(220, 0.3, 0.1, 3.0), 0 to tone(500.0, 220, 0.3, 3.0, 4.5)), 0.7)) },
        "close" to { pcm(verb(mix(0 to burst(150, 0.25, 0.1, 4.0), 0 to tone(2200.0, 160, 0.3, 4.0, 0.3)), 0.6)) },
        "boot" to { pcm(verb(mix(0 to voice(70.0 * P, 90.0 * P, 1500, 0.35 * G, 400, 1.0, listOf(1.0, 0.5)),
            0 to voice(200.0 * P, 3200.0 * P, 900, 0.14 * G, 150, 1.6, H),
            *listOf(2400.0, 2800.0, 2400.0, 3200.0, 2600.0).mapIndexed { i, f -> (250 + i * 130) to tone(f, 35, 0.22, 6.0) }.toTypedArray(),
            1250 to tone(1568.0, 70, 0.4, 5.0), 1310 to tone(2093.0, 220, 0.42, 3.5)), 1.0)) },
        "pop" to { pcm(verb(tone(780.0, 70, 0.4, 5.0, 1.9), 0.5)) },
        "charge" to { pcm(verb(tone(620.0, 110, 0.32, 4.0, 1.5), 0.4)) },
        "zap" to { pcm(verb(mix(0 to voice(180.0 * P, 3400.0 * P, 520, 0.28 * G, 5, 1.6, SQ), 380 to tone(2093.0, 160, 0.3, 4.0)), 0.8)) },
        "thud" to { pcm(mix(0 to voice(95.0 * P, 42.0 * P, 300, 0.75 * G, 2, 4.0, listOf(1.0, 0.3)), 0 to burst(45, 0.45, 0.2, 8.0))) },
        "page" to { pcm(mix(0 to burst(5, 0.25, 0.5, 10.0), 0 to tone(2000.0, 8, 0.12, 9.0))) },
        "blip" to { pcm(voice(520.0, 500.0, 48, 0.5, 2, 3.5, listOf(1.0, 0.0, 0.33, 0.0, 0.2))) },
        "logo" to { pcm(verb(mix(0 to voice(110.0 * P, 110.0 * P, 1500, 0.25 * G, 150, 2.0, listOf(1.0, 0.4)),
            0 to tone(1175.0, 400, 0.3, 3.0), 120 to tone(1568.0, 500, 0.3, 3.0), 240 to tone(2349.0, 900, 0.32, 2.2)), 1.4)) })

    var voiceOn = true
    private fun spawn(name: String, rate: Float, g: Float) {
        val d = pcmMap[name] ?: return
        if (line == null) { fails++; if (fails >= 3) { fails = 0; reset(true) }; return }
        fails = 0
        if (voices.size > 24) return
        voices.add(Voice(d, rate.coerceIn(0.5f, 2f).toDouble(), g.coerceIn(0f, 1f)))
        wake.release()
    }
    fun blip(rate: Float, gain: Float = 1f) {
        if (!voiceOn) return
        spawn("blip", rate, vol * gain)
    }

    fun applyProfile(p: String) {
        profile = p
        when (p) {
            "retro" -> { H = SQ; P = 1.0; G = 0.8 }
            "soft" -> { H = listOf(1.0); P = 0.8; G = 0.7 }
            "mech" -> { H = listOf(1.0, 0.0, 0.11, 0.0, 0.04); P = 0.7; G = 1.1 }
            else -> { H = listOf(1.0, 0.0, 0.11, 0.0, 0.04); P = 1.0; G = 1.0; profile = "edex" }
        }
    }

    fun init(c: Context, prof: String = profile) {
        ctx = c
        applyProfile(prof)
        lastInit = System.currentTimeMillis()
        val mine = java.util.concurrent.ConcurrentHashMap<String, ShortArray>()
        pcmMap = mine
        openLine()
        Thread {
            try { for ((name, g) in defs()) mine[name] = g() } catch (e: Throwable) { Dbg.log("sfx synth: " + (e.message ?: e.javaClass.simpleName)) }
        }.also { it.isDaemon = true; it.name = "nex-sfx-synth"; it.start() }
    }

    private fun openLine() {
        val my = ++gen
        runCatching { line?.let { it.stop(); it.flush(); it.close() } }
        line = null
        wake.release()
        try {
            val fmt = AudioFormat(SR.toFloat(), 16, 1, true, false)
            val l = AudioSystem.getSourceDataLine(fmt)
            l.open(fmt, 4096)   // ~46 ms of buffer: low latency for key clicks
            l.start()
            line = l
            Thread({ mixLoop(l, my) }, "nex-sfx").also { it.isDaemon = true; it.start() }
        } catch (e: Throwable) { Dbg.log("audio out: " + (e.message ?: e.javaClass.simpleName)) }
    }

    private fun mixLoop(l: SourceDataLine, my: Int) {
        val frames = 441   // 10 ms per block
        val acc = FloatArray(frames); val out = ByteArray(frames * 2)
        try {
            while (my == gen) {
                if (voices.isEmpty()) { wake.tryAcquire(1, java.util.concurrent.TimeUnit.SECONDS); wake.drainPermits(); if (voices.isEmpty()) continue }
                java.util.Arrays.fill(acc, 0f)
                for (v in voices) {
                    var p = v.pos; val d = v.d; var i = 0
                    while (i < frames) {
                        val ip = p.toInt()
                        if (ip >= d.size - 1) break
                        val fr = (p - ip).toFloat()
                        acc[i] += (d[ip] * (1f - fr) + d[ip + 1] * fr) * v.gain
                        p += v.step; i++
                    }
                    v.pos = p
                    if (p.toInt() >= d.size - 1) voices.remove(v)
                }
                for (i in 0 until frames) {
                    val s = acc[i].coerceIn(-32768f, 32767f).toInt()
                    out[2 * i] = s.toByte(); out[2 * i + 1] = (s shr 8).toByte()
                }
                l.write(out, 0, out.size)
            }
        } catch (e: Throwable) { Dbg.log("sfx mixer: " + (e.message ?: e.javaClass.simpleName)) }
    }

    /** rebuilds the audio output (after a device change, e.g. headphones unplugged). Without force it only acts if the line is dead. */
    fun reset(force: Boolean = false) {
        val c = ctx ?: return
        if (!force) {
            val l = line
            if (l != null && l.isOpen) return
            if (System.currentTimeMillis() - lastInit < 2500) return
        }
        init(c, profile)
    }
    fun readyCount(): Int = pcmMap.size
    fun isReady(n: String): Boolean = pcmMap.containsKey(n)
    fun play(n: String, rate: Float = 1f, gain: Float = 1f) {
        if (!enabled) return
        if (!keys && (n == "key" || n == "line")) return
        val name = if (n == "key") listOf("key", "key2", "key3").random() else n
        spawn(name, rate, vol * gain)
    }
}

const val APP_VERSION = "2.5-windows"
const val APP_BUILD = 12

fun b64(b: ByteArray): String = java.util.Base64.getEncoder().encodeToString(b)
fun unb64(s: String): ByteArray = java.util.Base64.getDecoder().decode(s)
fun sha256hex(b: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

/** Operator identity: permanent name + EC key pair. The ID ends with a fingerprint of the public key, so it can't be faked. */
object Identity {
    var name = ""
    var id = ""
    var pubB64 = ""
    private var privB64 = ""
    private var saltB64 = ""
    private var passHash = ""
    val hasPassword: Boolean get() = passHash.isNotEmpty()
    val ready: Boolean get() = id.isNotEmpty()

    fun load(p: SharedPreferences) {
        name = p.getString("idName", "") ?: ""; id = p.getString("idId", "") ?: ""; pubB64 = p.getString("idPub", "") ?: ""
        privB64 = p.getString("idPriv", "") ?: ""; saltB64 = p.getString("idSalt", "") ?: ""; passHash = p.getString("idPass", "") ?: ""
    }
    private fun kdf(pw: String, salt: ByteArray): String =
        javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(javax.crypto.spec.PBEKeySpec(pw.toCharArray(), salt, 30000, 256)).encoded.joinToString("") { "%02x".format(it) }
    fun create(p: SharedPreferences, nm: String, pw: String) {
        val kg = java.security.KeyPairGenerator.getInstance("EC"); kg.initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        val kp = kg.generateKeyPair(); val pub = kp.public.encoded
        name = nm; pubB64 = b64(pub); privB64 = b64(kp.private.encoded); id = nm + "#" + sha256hex(pub).take(8)
        if (pw.isNotEmpty()) {
            val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            saltB64 = b64(salt); passHash = kdf(pw, salt)
        } else { saltB64 = ""; passHash = "" }
        p.edit().putString("idName", name).putString("idId", id).putString("idPub", pubB64).putString("idPriv", privB64)
            .putString("idSalt", saltB64).putString("idPass", passHash).apply()
    }
    fun check(pw: String): Boolean =
        passHash.isEmpty() || java.security.MessageDigest.isEqual(kdf(pw, unb64(saltB64)).toByteArray(), passHash.toByteArray())
    fun reset(p: SharedPreferences) {
        name = ""; id = ""; pubB64 = ""; privB64 = ""; saltB64 = ""; passHash = ""
        p.edit().remove("idName").remove("idId").remove("idPub").remove("idPriv").remove("idSalt").remove("idPass").apply()
    }
    fun agree(peerPub: ByteArray): ByteArray {
        val kf = java.security.KeyFactory.getInstance("EC")
        val priv = kf.generatePrivate(java.security.spec.PKCS8EncodedKeySpec(unb64(privB64)))
        val pub = kf.generatePublic(java.security.spec.X509EncodedKeySpec(peerPub))
        val ka = javax.crypto.KeyAgreement.getInstance("ECDH"); ka.init(priv); ka.doPhase(pub, true)
        return ka.generateSecret()
    }
}

/** Optional login PIN (4-8 digits), salted and hashed. Separate from the operator password. */
object Pin {
    var len = 4
    private var salt = ""
    private var hash = ""
    val isSet: Boolean get() = hash.isNotEmpty()
    fun load(p: SharedPreferences) {
        salt = p.getString("pinSalt", "") ?: ""; hash = p.getString("pinHash", "") ?: ""; len = p.getInt("pinLen", 4).coerceIn(4, 8)
    }
    private fun kdf(pin: String, s: ByteArray): String =
        javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(javax.crypto.spec.PBEKeySpec(pin.toCharArray(), s, 20000, 256)).encoded.joinToString("") { "%02x".format(it) }
    fun set(p: SharedPreferences, pin: String) {
        val s = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        salt = b64(s); hash = kdf(pin, s); len = pin.length
        p.edit().putString("pinSalt", salt).putString("pinHash", hash).putInt("pinLen", len).apply()
    }
    fun check(pin: String): Boolean =
        isSet && java.security.MessageDigest.isEqual(kdf(pin, unb64(salt)).toByteArray(), hash.toByteArray())
    fun clear(p: SharedPreferences) {
        salt = ""; hash = ""
        p.edit().remove("pinSalt").remove("pinHash").remove("pinLen").putBoolean("pinOn", false).apply()
    }
}

/** Debug log ring buffer + crash recorder. */
object Dbg {
    private val buf = ArrayDeque<String>()
    fun log(s: String) {
        synchronized(buf) {
            if (buf.size >= 300) buf.removeFirst()
            buf.addLast(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + " " + s)
        }
    }
    fun tail(n: Int): String = synchronized(buf) { buf.takeLast(n).joinToString("\n") }
    fun count(): Int = synchronized(buf) { buf.size }
    fun install(c: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, ex ->
            runCatching {
                java.io.File(c.filesDir, "crash.log").writeText("time: " + java.util.Date() + "\nthread: " + th.name +
                    "\nversion: " + APP_VERSION + " build " + APP_BUILD + "\nsystem: " + Sys.osName + " " + Sys.arch +
                    "\n\n" + java.io.StringWriter().also { ex.printStackTrace(java.io.PrintWriter(it)) } + "\n\nrecent log:\n" + tail(30))
            }
            prev?.uncaughtException(th, ex)
        }
    }
    fun lastCrash(c: Context): String? = runCatching { java.io.File(c.filesDir, "crash.log").takeIf { it.exists() }?.readText() }.getOrNull()
    fun clear(c: Context) { synchronized(buf) { buf.clear() }; runCatching { java.io.File(c.filesDir, "crash.log").delete() } }

    fun report(c: Context, t: Term): String {
        val sb = StringBuilder("== DEBUG ==\n")
        fun ln(s: String) { sb.append(s).append('\n') }
        val r = Stats.ram(c); val d = Stats.disk(); val rt = Runtime.getRuntime()
        ln("app      NexTerm v" + APP_VERSION + " (build " + APP_BUILD + ")")
        ln("system   " + Sys.osName + " " + Sys.arch + "  host " + Sys.host)
        ln("java     " + System.getProperty("java.version") + "  cores " + rt.availableProcessors())
        val scr = runCatching { java.awt.Toolkit.getDefaultToolkit().screenSize }.getOrNull()
        ln("screen   " + (if (scr != null) scr.width.toString() + "x" + scr.height else "?"))
        ln("ui       scale " + t.uiScale + "  anim " + t.animScale + "x  font " + t.fontName)
        ln("ram      " + r.first + "/" + r.second + " MB   heap " + ((rt.totalMemory() - rt.freeMemory()) / 1048576) + "/" + (rt.maxMemory() / 1048576) + " MB")
        ln("disk     " + d.first + "/" + d.second + " GB")
        ln("admin    " + (if (t.isAdmin) "ELEVATED (Administrator)" else "normal user") + "  user " + Sys.user)
        ln("shell    " + t.shellKind + "   raw terminal " + (if (t.rawMode) "on" else "off"))
        ln("audio    profile " + Sfx.profile + "  sfx " + Sfx.enabled + "  vol " + (Sfx.vol * 100).toInt() + "%  loaded " + Sfx.readyCount())
        ln("music    " + t.bgmName + "  " + (if (t.bgmOn) "playing" else "idle"))
        ln("chat     " + (if (t.chatOn) "ON" else "off") + "  friends " + t.friendIds.size + "  online " + t.onlineSet.size)
        ln("operator " + (if (Identity.ready) Identity.id else "none") + "  password " + (if (Identity.hasPassword) "yes" else "no"))
        ln("log      " + count() + " events   crash record: " + (lastCrash(c) != null))
        return sb.toString().trimEnd()
    }
}

/** Serverless chat: UDP broadcast presence + direct TCP sessions, end-to-end encrypted (ECDH P-256 + AES-GCM). */
class ChatNet(private val friend: (String) -> Boolean, private val ev: (String, String, String) -> Unit) {
    class Seen(val ip: String, val port: Int, val at: Long)
    val seen = java.util.concurrent.ConcurrentHashMap<String, Seen>()
    val sessions = java.util.concurrent.ConcurrentHashMap<String, Session>()
    @Volatile private var running = false
    private var server: java.net.ServerSocket? = null
    private var udp: java.net.DatagramSocket? = null
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val rnd = java.security.SecureRandom()
    var port = 0
    private val idRe = Regex("^[a-z0-9_]{3,16}#[0-9a-f]{8}$")

    inner class Session(val sock: java.net.Socket, val peerId: String, val key: javax.crypto.spec.SecretKeySpec) {
        @Volatile var ready = false
        @Volatile var accepted = false
        @Synchronized fun send(type: String, text: String) {
            val iv = ByteArray(12).also { rnd.nextBytes(it) }
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            val ct = c.doFinal((type + "|" + text).toByteArray())
            val o = sock.getOutputStream(); o.write(("M|" + b64(iv + ct) + "\n").toByteArray()); o.flush()
        }
        fun open(line: String): String? = try {
            val raw = unb64(line); val iv = raw.copyOfRange(0, 12)
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            String(c.doFinal(raw, 12, raw.size - 12))
        } catch (e: Throwable) { null }
        fun close() { runCatching { sock.close() } }
    }

    private fun th(r: () -> Unit) {
        val t = Thread { try { r() } catch (e: Throwable) { Dbg.log("chat thread: " + (e.message ?: e.javaClass.simpleName)) } }
        t.isDaemon = true; t.start()
    }
    private fun verifyId(id: String, pub: ByteArray) = idRe.matches(id) && id.substringAfter('#') == sha256hex(pub).take(8)
    private fun derive(peerPub: ByteArray, n1: ByteArray, n2: ByteArray): javax.crypto.spec.SecretKeySpec {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        md.update(Identity.agree(peerPub)); md.update(n1); md.update(n2)
        return javax.crypto.spec.SecretKeySpec(md.digest(), "AES")
    }

    fun start(done: (String?) -> Unit) {
        th {
            var err: String? = null
            try {
                running = true
                val ss = java.net.ServerSocket(); ss.reuseAddress = true
                var p = 47475; var bound = false
                while (!bound && p < 47495) { try { ss.bind(java.net.InetSocketAddress(p)); bound = true } catch (e: Exception) { p++ } }
                if (!bound) throw java.io.IOException("no free port")
                server = ss; port = p
                val u = java.net.DatagramSocket(null); u.reuseAddress = true; u.broadcast = true; u.bind(java.net.InetSocketAddress(47474)); udp = u
            } catch (e: Throwable) { err = e.message ?: e.javaClass.simpleName; running = false; stop() }
            done(err)
            if (err == null) { th { acceptLoop() }; th { listenLoop() }; th { beaconLoop() } }
        }
    }

    private fun acceptLoop() {
        val ss = server ?: return
        while (running) {
            val s = try { ss.accept() } catch (e: Exception) { break }
            th { incoming(s) }
        }
    }

    private fun incoming(s: java.net.Socket) {
        try {
            s.soTimeout = 6000
            val rd = s.getInputStream().bufferedReader()
            val hello = rd.readLine() ?: run { s.close(); return }
            val p = hello.split("|")
            if (p.size != 4 || p[0] != "H") { s.close(); return }
            val pub = unb64(p[2])
            if (!verifyId(p[1], pub)) { Dbg.log("chat: rejected bad id " + p[1]); s.close(); return }
            val nonceS = ByteArray(16).also { rnd.nextBytes(it) }
            val o = s.getOutputStream()
            o.write(("H|" + Identity.id + "|" + Identity.pubB64 + "|" + b64(nonceS) + "\n").toByteArray()); o.flush()
            val key = derive(pub, unb64(p[3]), nonceS)
            s.soTimeout = 0
            val se = Session(s, p[1], key)
            sessions.put(p[1], se)?.close()
            if (friend(p[1])) { se.accepted = true; se.ready = true; io.execute { try { se.send("C", "ok") } catch (e: Exception) { } } }
            else ev("request", p[1], "")
            readLoop(se, rd)
        } catch (e: Throwable) { Dbg.log("chat incoming failed: " + (e.message ?: e.javaClass.simpleName)); runCatching { s.close() } }
    }

    fun connect(peerId: String, ip: String, port: Int) {
        th {
            try {
                val s = java.net.Socket(); s.connect(java.net.InetSocketAddress(ip, port), 4000); s.soTimeout = 6000
                val nonceC = ByteArray(16).also { rnd.nextBytes(it) }
                val o = s.getOutputStream()
                o.write(("H|" + Identity.id + "|" + Identity.pubB64 + "|" + b64(nonceC) + "\n").toByteArray()); o.flush()
                val rd = s.getInputStream().bufferedReader()
                val reply = rd.readLine() ?: throw java.io.IOException("peer closed the connection")
                val p = reply.split("|")
                if (p.size != 4 || p[0] != "H") throw java.io.IOException("bad handshake")
                val pub = unb64(p[2])
                if (p[1] != peerId || !verifyId(p[1], pub)) throw java.io.IOException("identity mismatch - that is not " + peerId)
                val key = derive(pub, nonceC, unb64(p[3]))
                s.soTimeout = 0
                val se = Session(s, peerId, key)
                sessions.put(peerId, se)?.close()
                ev("connected", peerId, "")
                readLoop(se, rd)
            } catch (e: Throwable) { ev("error", peerId, e.message ?: e.javaClass.simpleName) }
        }
    }

    private fun readLoop(se: Session, rd: java.io.BufferedReader) {
        try {
            while (running) {
                val line = rd.readLine() ?: break
                if (line.length > 8192 || !line.startsWith("M|")) continue
                val m = se.open(line.substring(2)) ?: continue
                val type = m.substringBefore('|'); val body = m.substringAfter('|', "")
                when (type) {
                    "C" -> if (body == "ok") { se.ready = true; ev("accepted", se.peerId, "") } else if (body == "no") { ev("declined", se.peerId, ""); break }
                    "T" -> if (se.accepted || se.ready) ev("msg", se.peerId, body.take(1000))
                }
            }
        } catch (e: Exception) { }
        sessions.remove(se.peerId, se); se.close(); ev("left", se.peerId, "")
    }

    private fun beaconLoop() {
        while (running) {
            runCatching {
                val msg = ("NEXPRES|" + Identity.id + "|" + port).toByteArray()
                val s = udp
                if (s != null) for (ni in (java.net.NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList())) {
                    if (!ni.isUp || ni.isLoopback) continue
                    for (ia in ni.interfaceAddresses) { val b = ia.broadcast ?: continue; s.send(java.net.DatagramPacket(msg, msg.size, b, 47474)) }
                }
            }
            ev("tick", "", "")
            Thread.sleep(4000)
        }
    }

    private fun listenLoop() {
        val u = udp ?: return
        val buf = ByteArray(512)
        while (running) {
            try {
                val pk = java.net.DatagramPacket(buf, buf.size); u.receive(pk)
                val p = String(pk.data, 0, pk.length).split("|")
                if (p.size == 3 && p[0] == "NEXPRES" && p[1] != Identity.id && idRe.matches(p[1])) {
                    val pt = p[2].toIntOrNull() ?: continue
                    val known = seen.containsKey(p[1])
                    seen[p[1]] = Seen(pk.address.hostAddress ?: "", pt, System.currentTimeMillis())
                    if (!known) ev("presence", p[1], "")
                }
            } catch (e: java.net.SocketException) { break } catch (e: Exception) { }
        }
    }

    fun sendText(peerId: String, text: String): String? {
        val se = sessions[peerId] ?: return "not connected"
        if (!se.ready) return "waiting for them to accept"
        io.execute { try { se.send("T", text) } catch (e: Exception) { se.close(); ev("error", peerId, "send failed") } }
        return null
    }
    fun acceptPeer(peerId: String, yes: Boolean): Boolean {
        val se = sessions[peerId] ?: return false
        if (yes) { se.accepted = true; se.ready = true }
        io.execute { try { se.send("C", if (yes) "ok" else "no"); if (!yes) se.close() } catch (e: Exception) { } }
        return true
    }
    fun closePeer(peerId: String) { val se = sessions[peerId]; if (se != null) io.execute { se.close() } }
    fun hasSession(peerId: String) = sessions[peerId]?.ready == true
    fun target(peerId: String): Pair<String, Int>? = seen[peerId]?.let { it.ip to it.port }
    fun onlineIds(): Set<String> = seen.filter { System.currentTimeMillis() - it.value.at < 15000 }.keys.toSet()
    fun stop() {
        running = false
        runCatching { server?.close() }; runCatching { udp?.close() }
        for (s in sessions.values) s.close()
        sessions.clear(); seen.clear()
    }
    companion object {
        fun localIps(): List<String> = runCatching {
            (java.net.NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()).filter { it.isUp && !it.isLoopback }
                .flatMap { ni -> ni.interfaceAddresses.mapNotNull { ia -> ia.address?.takeIf { it is java.net.Inet4Address }?.hostAddress?.let { ni.name + "  " + it } } }
        }.getOrDefault(emptyList())
    }
}

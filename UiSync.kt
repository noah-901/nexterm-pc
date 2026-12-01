package com.nexterm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * UI SYNC: the whole interface bops to the beat of the background music.
 *
 * How it works (no permissions needed):
 *  1. when a music file is picked it is decoded once in the background and a beat map is built
 *     (kick-drum energy plus a lighter high-band onset check, adaptive threshold, 280 ms minimum gap);
 *  2. every frame the player position is looked up in that map and turned into a short, sharp pulse;
 *  3. App() scales the whole UI by that pulse (see UiSync.scale).
 * The beat map of the last picked track is kept in filesDir/beatmap.bin, so it survives a restart.
 */
class BeatMap(val t: FloatArray, val s: FloatArray)

object UiSync {
    var on by mutableStateOf(false)
    var level by mutableStateOf(4)        // 1..10
    var lag by mutableStateOf(50)         // ms: audio output latency compensation, raise it for Bluetooth headphones
    var status by mutableStateOf("choose a music file to map its beats")
    var pulse by mutableStateOf(0f)

    @Volatile private var map: BeatMap? = null
    @Volatile private var gen = 0
    private var ready = false

    private const val AMP = 0.0065f       // scale gain per intensity level: level 4 = about 2.6%, level 10 = 6.5% on a full beat
    private const val DECAY_MS = 120f

    /** Scale factor for the whole UI. Always >= 1 so the screen edges never show a gap. */
    val scale: Float get() = 1f + pulse * AMP * level

    fun init(c: Context) {
        if (ready) return
        ready = true
        val p = c.getSharedPreferences("nexsync", Context.MODE_PRIVATE)
        on = p.getBoolean("on", false); level = p.getInt("level", 4).coerceIn(1, 10); lag = p.getInt("delay", 50).coerceIn(0, 400)
        val m = runCatching { load(c) }.getOrNull()
        if (m != null) { map = m; status = describe(m) }
    }

    private fun savePrefs(c: Context) {
        c.getSharedPreferences("nexsync", Context.MODE_PRIVATE).edit().putBoolean("on", on).putInt("level", level).putInt("delay", lag).apply()
    }
    fun toggle(c: Context) { init(c); on = !on; if (!on) pulse = 0f; savePrefs(c) }
    fun setLevel(c: Context, v: Int) { init(c); level = v.coerceIn(1, 10); savePrefs(c) }
    fun setLag(c: Context, v: Int) { init(c); lag = v.coerceIn(0, 400); savePrefs(c) }

    private fun describe(m: BeatMap) = if (m.t.isEmpty()) "no clear beats found in this track" else "${m.t.size} beats mapped"

    /** Call when a new music file was picked. Runs in the background; safe to call even while UI SYNC is off. */
    fun analyze(c: Context, src: File) {
        init(c)
        val my = ++gen
        map = null; pulse = 0f; status = "analyzing beats..."
        val app = c.applicationContext
        Thread {
            val r = runCatching { decode(src) }.getOrNull()
            if (my == gen) {
                map = r
                if (r != null) runCatching { save(app, r) }
                if (my == gen) status = if (r == null) "could not read beats from this file" else describe(r)
            }
        }.start()
    }

    // ---------- playback side ----------

    /** Player position in ms, or -1. */
    fun position(p: AudioPlayer?): Long = p?.getCurrentPosition() ?: -1L

    /** 0..1: strength of the most recent beat, decaying fast. */
    fun pulseAt(posMs: Long): Float {
        val m = map ?: return 0f
        val n = m.t.size
        if (n == 0 || posMs < 0) return 0f
        var lo = 0; var hi = n - 1; var idx = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (m.t[mid] <= posMs) { idx = mid; lo = mid + 1 } else hi = mid - 1 }
        if (idx < 0) return 0f
        val dt = posMs - m.t[idx]
        return m.s[idx] * exp(-dt / DECAY_MS)
    }

    // ---------- beat map file ----------

    private fun save(c: Context, m: BeatMap) {
        DataOutputStream(File(c.filesDir, "beatmap.bin").outputStream().buffered()).use { o ->
            o.writeInt(m.t.size)
            for (i in m.t.indices) { o.writeFloat(m.t[i]); o.writeFloat(m.s[i]) }
        }
    }
    private fun load(c: Context): BeatMap? {
        val f = File(c.filesDir, "beatmap.bin")
        if (!f.exists()) return null
        DataInputStream(f.inputStream().buffered()).use { i ->
            val n = i.readInt()
            if (n < 0 || n > 2_000_000) return null
            val t = FloatArray(n); val s = FloatArray(n)
            for (k in 0 until n) { t[k] = i.readFloat(); s[k] = i.readFloat() }
            return BeatMap(t, s)
        }
    }

    // ---------- analysis ----------

    private fun decode(f: File): BeatMap? {
        var dec: AudioInputStream? = null
        try {
            dec = openPcm { AudioSystem.getAudioInputStream(f) }
            val fmt = dec.format
            val sr = fmt.sampleRate.toInt().coerceAtLeast(8000)
            val ch = fmt.channels.coerceAtLeast(1)
            val hop = (sr / 100).coerceAtLeast(1)                        // 10 ms per step
            val aLp = 1f - exp(-2f * PI.toFloat() * 150f / sr)            // one-pole low-pass at 150 Hz = kick / bass
            var lp = 0f
            var sLo = 0.0; var sHi = 0.0; var cnt = 0
            val low = ArrayList<Float>(); val high = ArrayList<Float>()
            val maxHops = 40 * 60 * 100                                  // analyse at most the first 40 minutes

            fun feed(m: Float) {
                lp += aLp * (m - lp)
                val h = m - lp
                sLo += (lp * lp).toDouble(); sHi += (h * h).toDouble(); cnt++
                if (cnt >= hop) { low.add(sqrt(sLo / cnt).toFloat()); high.add(sqrt(sHi / cnt).toFloat()); sLo = 0.0; sHi = 0.0; cnt = 0 }
            }

            val frameBytes = ch * 2
            val buf = ByteArray(frameBytes * 4096)
            var carry = 0
            while (low.size < maxHops) {
                val n = dec.read(buf, carry, buf.size - carry)
                if (n < 0) break
                val total = carry + n
                val frames = total / frameBytes
                var p = 0
                for (fr in 0 until frames) {
                    var m = 0f
                    for (k in 0 until ch) { m += ((buf[p + 1].toInt() shl 8) or (buf[p].toInt() and 0xFF)).toShort().toFloat(); p += 2 }
                    feed(m / (ch * 32768f))
                }
                carry = total - frames * frameBytes
                if (carry > 0) System.arraycopy(buf, p, buf, 0, carry)
            }
            return onsets(low, high, hop * 1000f / sr)
        } finally { runCatching { dec?.close() } }
    }

    /** Envelope -> beat times (ms) and strengths (0.45..1). */
    private fun onsets(low: List<Float>, high: List<Float>, hopMs: Float): BeatMap {
        val n = low.size
        if (n < 200) return BeatMap(FloatArray(0), FloatArray(0))
        var mLo = 0.0; var mHi = 0.0
        for (i in 0 until n) { mLo += low[i]; mHi += high[i] }
        val kLo = (mLo / n).toFloat() + 1e-6f; val kHi = (mHi / n).toFloat() + 1e-6f
        // spectral flux: only increases of energy count as onsets
        val fl = FloatArray(n)
        for (i in 1 until n) fl[i] = max(0f, low[i] - low[i - 1]) / kLo + 0.5f * max(0f, high[i] - high[i - 1]) / kHi
        val sm = FloatArray(n)
        for (i in 1 until n - 1) sm[i] = (fl[i - 1] + 2f * fl[i] + fl[i + 1]) / 4f
        val pre = DoubleArray(n + 1)
        for (i in 0 until n) pre[i + 1] = pre[i] + sm[i]
        val gm = (pre[n] / n).toFloat()
        val w = 50          // +-0.5 s window for the adaptive threshold
        val minGap = 28     // 280 ms between beats
        val pk = ArrayList<Int>()
        var last = -10_000
        for (i in 3 until n - 3) {
            val a = (i - w).coerceAtLeast(0); val b = (i + w).coerceAtMost(n)
            val thr = (pre[b] - pre[a]).toFloat() / (b - a) * 1.4f + gm * 0.5f
            val v = sm[i]
            if (v < thr) continue
            if (v < sm[i - 1] || v < sm[i + 1] || v < sm[i - 2] || v < sm[i + 2]) continue
            if (i - last < minGap) {
                if (pk.isNotEmpty() && v > sm[pk[pk.size - 1]]) { pk[pk.size - 1] = i; last = i }   // keep the stronger of two close peaks
                continue
            }
            pk.add(i); last = i
        }
        if (pk.isEmpty()) return BeatMap(FloatArray(0), FloatArray(0))
        val vals = pk.map { sm[it] }.sorted()
        val p90 = vals[((vals.size - 1) * 0.9f).toInt()].coerceAtLeast(1e-6f)
        return BeatMap(FloatArray(pk.size) { pk[it] * hopMs }, FloatArray(pk.size) { (sm[pk[it]] / p90).coerceIn(0.45f, 1f) })
    }
}

/** Put once in App(). Feeds UiSync.pulse every frame while UI SYNC is on and the music is playing. */
@Composable fun UiSyncDriver(t: Term) {
    val run = UiSync.on && t.bgmOn
    LaunchedEffect(run) {
        if (!run) { UiSync.pulse = 0f; return@LaunchedEffect }
        var last = -1L; var changed = 0L
        try {
            while (true) {
                withFrameNanos { ns ->
                    val p = UiSync.position(t.bgm)
                    if (p != last) { last = p; changed = ns }
                    // a position that stops moving means paused: do not freeze mid-bop
                    UiSync.pulse = if (p < 0 || ns - changed > 200_000_000L) 0f else UiSync.pulseAt(p - UiSync.lag)
                }
            }
        } finally { UiSync.pulse = 0f }
    }
}

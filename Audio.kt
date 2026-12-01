package com.nexterm

import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** Opens any file Java Sound can decode (wav, aiff, au natively; mp3 / ogg / flac through the bundled decoders) as 16-bit PCM. */
fun openPcm(open: () -> AudioInputStream): AudioInputStream {
    val raw = open()
    val f = raw.format
    if (f.encoding == AudioFormat.Encoding.PCM_SIGNED && f.sampleSizeInBits == 16 && !f.isBigEndian) return raw
    val t = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.sampleRate, 16, f.channels, f.channels * 2, f.sampleRate, false)
    return AudioSystem.getAudioInputStream(t, raw)
}

/**
 * Background-music / media player (replaces ExoPlayer). One streaming thread writes decoded PCM to a SourceDataLine.
 * Only audio: video files (mp4, mkv, webm) and AAC / m4a are not decodable here.
 */
class AudioPlayer(private val source: () -> AudioInputStream) {
    @Volatile var volume = 1f
    @Volatile var repeat = false
    @Volatile var error: String? = null
    @Volatile private var paused = false
    @Volatile private var alive = true
    @Volatile private var ended = false
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var base = 0L
    private var th: Thread? = null

    val isPlaying: Boolean get() = alive && !paused && !ended && line != null

    fun start() {
        paused = false
        line?.start()
        if (th == null) th = Thread({ runLoop() }, "nex-music").also { it.isDaemon = true; it.start() }
    }
    fun play() = start()
    fun pause() { paused = true; line?.stop() }
    fun release() {
        alive = false; paused = false
        runCatching { line?.stop(); line?.flush(); line?.close() }
        line = null
    }

    /** playback position in ms (resets on every loop), or -1 when unknown */
    fun getCurrentPosition(): Long {
        val l = line ?: return -1L
        val ms = ((l.longFramePosition - base) * 1000.0 / l.format.frameRate).toLong()
        return if (ms < 0) -1L else ms
    }

    private fun runLoop() {
        var written = 0L
        try {
            while (alive) {
                val dec = openPcm(source)
                val fmt = dec.format
                if (line == null) {
                    val l = AudioSystem.getSourceDataLine(fmt)
                    l.open(fmt, (fmt.frameRate * fmt.frameSize / 5).toInt().let { it - it % fmt.frameSize }.coerceAtLeast(fmt.frameSize * 1024))
                    line = l
                    if (!paused) l.start()
                }
                val l = line ?: break
                val buf = ByteArray(8192 - 8192 % fmt.frameSize)
                try {
                    while (alive) {
                        while (paused && alive) Thread.sleep(25)
                        val n = dec.read(buf, 0, buf.size)
                        if (n < 0) break
                        val m = n - n % fmt.frameSize
                        if (m <= 0) continue
                        gain(buf, m)
                        var off = 0
                        while (off < m && alive) off += l.write(buf, off, m - off)
                        written += m / fmt.frameSize
                    }
                } finally { runCatching { dec.close() } }
                if (!repeat) break
                base = written
            }
            val l = line
            if (alive && l != null) { l.drain() }
        } catch (e: Throwable) {
            if (alive) { error = e.message ?: e.javaClass.simpleName; Dbg.log("audio player: " + error) }
        } finally {
            ended = true
            if (!repeat) runCatching { line?.close() }
        }
    }

    private fun gain(b: ByteArray, len: Int) {
        val v = volume
        if (v >= 0.999f) return
        var i = 0
        while (i + 1 < len) {
            val s = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xFF)).toShort().toInt()
            val o = (s * v).toInt()
            b[i] = o.toByte(); b[i + 1] = (o shr 8).toByte()
            i += 2
        }
    }

    companion object {
        fun file(f: File) = AudioPlayer { AudioSystem.getAudioInputStream(f) }
        fun url(u: java.net.URL) = AudioPlayer { AudioSystem.getAudioInputStream(u) }
    }
}

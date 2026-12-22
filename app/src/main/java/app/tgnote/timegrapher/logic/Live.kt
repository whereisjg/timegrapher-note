package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.engine.Tg
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A running recording. [feed] is called by the microphone thread with each chunk; it stores the sound, follows the
 * watch's beat (one [onBeat] per tick: for the balance wheel and the ripples) and decides from which sample on the
 * measurement counts: once six ticks in a row were on the beat, or after [WAIT] seconds of trying for a faint watch.
 */
class Live(val sr: Int, private val bph: Int?, val seconds: Int, private val onBeat: (behindMs: Double, periodMs: Double) -> Unit = { _, _ -> }) {
    private val buf = ShortArray(sr * (seconds + WAIT) + 8192)
    @Volatile var len = 0; private set
    /** first sample that counts, −1 while the watch has not been heard */
    @Volatile var start = -1; private set
    /** started without hearing a steady beat */
    @Volatile var late = false; private set

    /** seconds measured so far */
    val sec: Double get() = if (start < 0) 0.0 else (len - start).toDouble() / sr
    val full: Boolean get() = start >= 0 && len - start >= seconds * sr
    /** the part that counts, for the engine */
    fun sound(): FloatArray { val a = max(0, start); return FloatArray(len - a) { buf[a + it] / 32768f } }
    /** the same as recorded, for a WAV file */
    fun pcm(): ShortArray = buf.copyOfRange(max(0, start), len)

    fun feed(pcm: ShortArray, n: Int) {
        val from = len; val m = min(n, buf.size - from)
        System.arraycopy(pcm, 0, buf, from, m)
        len = from + m
        follow(from, len)
        if (start < 0 && len >= WAIT * sr) { late = true; start = max(0, len - 3 * sr) }
    }

    // ---- the beat ----
    private val blk = (sr / 500.0).roundToInt()          // 2 ms
    private val hp = exp(-2 * PI * 500 / sr)             // one-pole high-pass at 500 Hz: drops hum, keeps dull ticks
    private val hv = FloatArray(KEEP); private var hn = 0; private var h0 = 0   // loudest sample of each of the last blocks; h0 = position of hv[0]
    private var pos = 0; private var noise = 0.0; private var peak = 0.0
    private var x1 = 0.0; private var y1 = 0.0
    private var per = 0.0; private var perAt = 0
    private var next = -1.0; private var miss = 0; private var hits = 0

    private class Hit(val m: Float, val at: Double)
    private fun loudest(s: Double, e: Double): Hit {
        var b = -1; var bm = 0f
        for (i in max(0, floor((s - h0) / blk).toInt()) until min(hn, ceil((e - h0) / blk).toInt())) if (hv[i] > bm) { bm = hv[i]; b = i }
        return Hit(bm, h0 + b.toDouble() * blk)
    }

    // Locked to the watch's beat: once the period is known (watch bph, or guessed from the sound) only the loudest click
    // near each expected beat counts, so noise between the ticks is ignored and the rhythm stays the watch's own.
    private fun follow(from: Int, to: Int) {
        val v = ArrayList<Float>()
        while (pos + blk <= to) {
            var m = 0.0
            for (i in pos until pos + blk) { val x = buf[i] / 32768.0; y1 = hp * (y1 + x - x1); x1 = x; if (abs(y1) > m) m = abs(y1) }
            v += m.toFloat()
            if (hn == KEEP) { System.arraycopy(hv, DROP, hv, 0, KEEP - DROP); hn -= DROP; h0 += DROP * blk }
            hv[hn++] = m.toFloat(); pos += blk
        }
        if (v.isEmpty()) return
        // noise floor = median block of each chunk (ticks fill only a few blocks); silent start-up chunks are skipped
        val med = v.sorted()[v.size / 2]
        if (med > 0) noise = if (noise > 0) noise * 0.8 + med * 0.2 else med.toDouble()
        if (noise <= 0) return
        peak = max(v.max().toDouble(), peak * 0.9)
        if (bph != null) per = sr * 3600.0 / bph
        else if (hn >= 750 && pos - perAt > sr) { perAt = pos; per = guess() }
        if (per <= 0) return
        val win = 0.2 * per; val th = max(2.5 * noise, 0.3 * peak); val end = pos.toDouble()
        if (next < 0) { val r = loudest(end - per, end); if (r.m <= th) return; next = r.at + per; miss = 0 }
        while (next + win <= end) {
            val r = loudest(next - win, next + win)
            val at: Double
            if (r.m > th) { at = r.at; miss = 0; hits++ }
            else if (++miss <= 2) { at = next; hits = 0 }     // a missed tick or two: keep the beat going
            else { next = -1.0; hits = 0; break }
            if (start < 0 && hits >= 6) start = max(0, (at - 5 * per).roundToInt())
            onBeat((to - at) / sr * 1000, per / sr * 1000)
            next = at + per
        }
    }

    // Beat period from the sound: which standard rate makes the clicks line up one beat apart (the fastest that fits
    // well, so a 36,000 watch is not taken for 18,000).
    private fun guess(): Double {
        val x = DoubleArray(hn) { max(0.0, hv[it] - 2 * noise) }
        val sc = RATES.map { b ->
            val l = (sr * 3600.0 / b / blk).roundToInt(); var s = 0.0
            for (i in 0 until hn - l - 1) if (x[i] > 0) s += x[i] * max(x[i + l - 1], max(x[i + l], x[i + l + 1]))
            s
        }
        val best = sc.max(); if (best <= 0) return 0.0
        val i = sc.indexOfFirst { it >= 0.85 * best }
        // a slow rate also fits a watch twice as fast whose tick and tock sound different: then there are clicks half-way too
        val twice = RATES.indexOf(2 * RATES[i])
        return sr * 3600.0 / RATES[if (twice >= 0 && sc[twice] > 0.3 * sc[i]) twice else i]
    }

    companion object {
        const val WAIT = 10
        private const val KEEP = 1500; private const val DROP = 250   // the last 2.5–3 s, in blocks
        private val RATES = listOf(36000, 28800, 25200, 21600, 19800, 18000, 14400)
        /** Seconds until the first result: the engine needs four segments of 2–4 s (24 beats); an unknown beat rate assumes the longest. */
        fun needs(bph: Int?): Double = max(12.0, 4 * (if (bph == null) 4.0 else (24 * 3600.0 / bph).coerceIn(2.0, 4.0))) + 0.5
    }
}

package app.tgnote.timegrapher.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Timegrapher engine: turns a mono recording into rate, amplitude and beat error. Pure calculation, no Android.
 * Moved 1:1 from the JavaScript engine of the app before version 2.0, same order of operations and the same numbers.
 * After a change compare the engine before and after with tools/bench (how: top of lib.js).
 */
object Tg {
    class Point(val t: Double, val odd: Int, val y: Double)

    /** averaged tick picture: [start] = unlock, [drop] = the loud last sound (sample index, -1 = not found) */
    class Shape(val sm: DoubleArray, val base: Double, var start: Int, var drop: Int, val sr: Double, val pre: Int) {
        fun copy(start: Int, drop: Int) = Shape(sm, base, start, drop, sr, pre)
    }

    class Result(
        val mode: String, val bph: Int, val bphAuto: Int, val T: Double, var rate: Double, val beatErr: Double?,
        val amp: Double?, val liftMs: Double?, val la: Double, val used: Int, val detected: Int, val segments: Int,
        val dur: Double, val sdMs: Double, val snr: Double, var rateErr: Double, val trace: List<Point>, val shape: Shape?,
    ) {
        /** seconds of loud noise left out of the calculation */
        var cutSec = 0.0
        /** rate of the second half minus the first half (s/day), null when too short to tell */
        var shift: Double? = null
        /** the watch changed position (or got knocked) halfway */
        val moved get() = shift.let { it != null && abs(it) > MOVE_SD }
    }

    enum class Fail { SHORT, NO_TICKS, WEAK }
    class Failure(val why: Fail) : Exception(why.name)

    const val MOVE_SD = 2.0

    /** rounds halves up, as JavaScript does */
    private fun rnd(v: Double): Int = Math.round(v).toInt()
    private fun mod(i: Int, n: Int): Int = ((i % n) + n) % n
    private fun mod(v: Double, n: Int): Double = ((v % n) + n) % n
    private fun sorted(a: DoubleArray): DoubleArray = a.copyOf().also { it.sort() }
    private fun median(a: DoubleArray): Double = if (a.isEmpty()) Double.NaN else sorted(a)[a.size shr 1]

    private fun highpass(x: FloatArray, sr: Double, fc: Double, y: FloatArray): FloatArray {   // y may be x itself
        val w0 = 2 * PI * fc / sr; val cs = cos(w0); val al = sin(w0) / (2 * 0.7071)
        val a0 = 1 + al
        val b0 = (1 + cs) / 2 / a0; val b1 = -(1 + cs) / a0; val b2 = (1 + cs) / 2 / a0
        val a1 = -2 * cs / a0; val a2 = (1 - al) / a0
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) {
            val xi = x[i].toDouble()
            val yi = b0 * xi + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = xi; y2 = y1; y1 = yi; y[i] = yi.toFloat()
        }
        return y
    }

    // ---- average tick shape -> lift time -> amplitude ----
    private class Amp(val amp: Double?, val liftMs: Double?)

    private class ShapeAmp(val shape: Shape, val cands: List<Int>, val T: Double, val la: Double) {
        var amp: Double? = null
        var liftMs: Double? = null
        private val drop0 = shape.drop
        /** amplitude (and lift time) if the unlock were the bump at sample j */
        fun ampAt(j: Int): Amp {
            if (!(j >= 0 && drop0 > j)) return Amp(null, null)
            val lm = (drop0 - j) / shape.sr * 1000; val a = la / (2 * sin(PI * (lm / 1000) / (2 * T)))
            return Amp(if (a > 130 && a < 370) a else null, lm)
        }
        fun take(j: Int) { val r = ampAt(j); shape.start = j; amp = r.amp; liftMs = r.liftMs }
        fun height(j: Int) = shape.sm[j] - shape.base
        /** noise before the tick, as an absolute level */
        fun noise(): Double {
            val n = rnd(0.004 * shape.sr); var v = 0.0
            for (j in 0 until n) { val d = shape.sm[j] - shape.base; v += d * d }
            return sqrt(v / n)
        }
    }

    private fun shapeAmp(avg: DoubleArray, cnt: Int, sr: Double, T: Double, la: Double, pre: Int, centred: Boolean): ShapeAmp {
        val L = avg.size
        val w = max(1, rnd(0.00015 * sr))
        val sm = DoubleArray(L)
        var acc = 0.0
        for (j in 0 until L) {
            acc += avg[j] / cnt
            if (j >= w) acc -= avg[j - w] / cnt
            sm[j] = acc / min(j + 1, w)
        }
        var base = 0.0
        val bN = rnd(0.004 * sr)
        for (j in 0 until bN) base += sm[j]
        base /= bN
        var top = 0.0
        for (j in 0 until L) top = max(top, sm[j])
        val span = top - base
        // unlock = earliest clear peak within 15 ms before the loudest sound (drop/lock);
        // its half-height rise marks the start of the lift
        var nv = 0.0
        for (j in 0 until bN) nv += (sm[j] - base) * (sm[j] - base)
        val nstd = sqrt(nv / bN)
        val pw = max(1, rnd(0.0003 * sr))
        fun isPk(j: Int): Boolean {
            if (j < pw || j >= L - pw) return false
            for (k in 1..pw) if (sm[j - k] > sm[j] || sm[j + k] > sm[j]) return false
            return true
        }
        var main = bN
        for (j in bN until L) if (sm[j] > sm[main]) main = j
        // the window is centred on the drop (pre); a louder impulse elsewhere in it must not be taken for the drop
        // (only analyzeTpl centres its window on the drop; analyzeFold puts the drop ~3 ms after pre)
        if (centred && pre > bN && pre < L) {
            val wd = rnd(0.0006 * sr); var m2 = pre
            for (j in max(bN, pre - wd)..min(L - 1, pre + wd)) if (sm[j] > sm[m2]) m2 = j
            main = m2
        }
        // the lift time (unlock -> drop) follows from the amplitude, so only look where an amplitude of 180-400 degrees
        // can put it: this skips the impulse sound (too close) and stray bumps (too far) that were once taken for the unlock
        val k2 = 2 * T / PI
        val liftMax = k2 * asin(min(1.0, la / (2 * 180))); val liftMin = k2 * asin(min(1.0, la / (2 * 400)))
        val minH = max(0.06 * span, 5 * nstd)
        // the unlock is the earliest bump in that window that is at least 70 % as tall as the tallest one there
        // (a much fainter earlier bump is noise or an echo)
        val cand = ArrayList<Int>(); var tall = 0.0
        for (j in max(bN, main - rnd(liftMax * sr))..(main - rnd(liftMin * sr))) {
            if (sm[j] - base > minH && isPk(j)) { cand.add(j); tall = max(tall, sm[j] - base) }
        }
        val unlock = cand.firstOrNull { sm[it] - base >= 0.7 * tall } ?: -1
        // lift time = unlock peak -> loudest peak (drop), the same landmarks a timegrapher uses
        val out = ShapeAmp(Shape(sm, base, unlock, main, sr, pre), cand, T, la)
        val first = out.ampAt(unlock)
        out.amp = first.amp; out.liftMs = first.liftMs
        // the chosen bump gives an impossible amplitude: on some watches the impulse sound is louder than the unlock
        // and sits at the near end of the window (2026-12-02 Khaki: impulse -7.17 ms -> 385 deg, unlock -10.1 ms faint).
        // Fall back to the tallest bump that gives a possible amplitude; results that were already in range are untouched.
        if (unlock >= 0 && first.amp == null) {
            var alt = -1
            for (j in cand) if (out.ampAt(j).amp != null && (alt < 0 || sm[j] > sm[alt])) alt = j
            if (alt >= 0) out.take(alt)
        }
        return out
    }

    // ---- epoch folding: ticks too faint to pick out one by one still add up at the beat period ----
    private class Sums(val s: DoubleArray, val c: DoubleArray)

    private fun foldSums(e: DoubleArray, i0: Int, i1: Int, fs: Double, P2: Double, N: Int): Sums {
        val s = DoubleArray(N); val c = DoubleArray(N)
        val step = N / (P2 * fs)                  // bins per sample
        var ph = ((i0 / fs) % P2) / P2 * N        // fractional bin
        for (i in i0 until i1) {
            val b = ph.toInt(); val q = if (b < N) b else N - 1
            s[q] += e[i]; c[q] += 1.0
            ph += step; if (ph >= N) ph -= N
        }
        return Sums(s, c)
    }

    private fun foldProfile(e: DoubleArray, i0: Int, i1: Int, fs: Double, P2: Double, N: Int): DoubleArray {
        val f = foldSums(e, i0, i1, fs, P2, N); val s = f.s; val c = f.c
        for (b in 0 until N) s[b] = if (c[b] != 0.0) s[b] / c[b] else 0.0
        return s
    }

    private fun centered(p: DoubleArray): DoubleArray {
        var m = 0.0; for (v in p) m += v; m /= p.size
        var s = 0.0; val q = DoubleArray(p.size)
        for (i in p.indices) { q[i] = p[i] - m; s += q[i] * q[i] }
        s = sqrt(s); if (s == 0.0) s = 1.0
        for (i in q.indices) q[i] /= s
        return q
    }

    private class Lag(val lag: Double, val corr: Double)

    /** circular lag of b relative to a (b delayed by +lag), sub-bin, searched within +-maxLag */
    private fun xlag(a: DoubleArray, b: DoubleArray, maxLag: Int): Lag {
        val N = a.size
        fun cor(l: Int): Double { var s = 0.0; var i = (l + N) % N; for (k in 0 until N) { s += a[k] * b[i]; if (++i == N) i = 0 }; return s }
        var best = Double.NEGATIVE_INFINITY; var bl = 0
        val cs = DoubleArray(2 * maxLag + 1)
        for (l in -maxLag..maxLag) { val c = cor(l); cs[l + maxLag] = c; if (c > best) { best = c; bl = l } }
        val c0 = if (bl - 1 >= -maxLag) cs[bl - 1 + maxLag] else cor(bl - 1)
        val c2 = if (bl + 1 <= maxLag) cs[bl + 1 + maxLag] else cor(bl + 1)
        val den = c0 - 2 * best + c2
        val frac = if (den < 0) 0.5 * (c0 - c2) / den else 0.0
        return Lag(bl + max(-0.5, min(0.5, frac)), best)
    }

    private fun snrOf(p: DoubleArray): Double {
        val s = sorted(p); val med = s[s.size shr 1]
        val d = DoubleArray(s.size) { abs(s[it] - med) }; d.sort()
        var mad = d[d.size shr 1] * 1.4826; if (mad == 0.0) mad = 1e-12
        return (s[s.size - 1] - med) / mad
    }

    private class Seg(val t: Double, val shift: Double, val corr: Double)

    private fun analyzeFold(x: FloatArray, sr: Double, bphSet: Int?, la: Double, y: FloatArray): Result {
        val dur = x.size / sr
        if (dur < 12) throw Failure(Fail.SHORT)
        // energy envelope, downsampled to ~4 kHz, outliers clipped
        val blk = max(1, rnd(sr / 4000)); val fs = sr / blk
        val n = y.size / blk
        val e = DoubleArray(n)
        for (i in 0 until n) { var s = 0.0; for (k in 0 until blk) { val v = y[i * blk + k].toDouble(); s += v * v }; e[i] = sqrt(s / blk) }
        val srt = DoubleArray((n + 6) / 7) { e[it * 7] }; srt.sort()
        val cap = srt[floor(srt.size * 0.5).toInt()] * 25
        for (i in 0 until n) if (e[i] > cap) e[i] = cap

        // beat rate
        val bph = bphSet ?: autoBph(e, n, fs)
        val T0 = 3600.0 / bph

        // segments
        val segS = max(2.0, min(4.0, 24 * T0))
        val segN = rnd(segS * fs)
        val nSeg = n / segN
        if (nSeg < 4) throw Failure(Fail.SHORT)

        // pass 0: coarse search over rate (+-400 s/d) for the sharpest folded profile
        val iEnd = nSeg * segN
        var P = T0; var bestS = -1.0
        val stepRate = max(2.0, 400 / (iEnd / fs))   // smear stays under ~5 ms
        var rr = -400.0
        while (rr <= 400) {
            val pc = T0 / (1 + rr / 86400); val p2c = 2 * pc
            val s = snrOf(foldProfile(e, 0, iEnd, fs, p2c, rnd(p2c * fs)))
            if (s > bestS) { bestS = s; P = pc }
            rr += stepRate
        }
        var segs: List<Seg> = emptyList(); var b0 = 0.0; var m = 0.0; var sd = 0.0; var seM = 0.0
        for (pass in 1 until 4) {
            val P2 = 2 * P; val N = rnd(P2 * fs)
            val gs = DoubleArray(N); val gc = DoubleArray(N)
            val fold = List(nSeg) { s ->
                foldSums(e, s * segN, (s + 1) * segN, fs, P2, N).also { f -> for (b in 0 until N) { gs[b] += f.s[b]; gc[b] += f.c[b] } }
            }
            val maxLag = ceil((if (pass == 1) 0.012 else 0.006) * fs).toInt()
            // compare each segment with the template built from all the OTHER segments; drop poorly correlated ones
            segs = fold.mapIndexed { s, f ->
                val loo = DoubleArray(N); val pr = DoubleArray(N)
                for (b in 0 until N) {
                    val cc = gc[b] - f.c[b]
                    loo[b] = if (cc != 0.0) (gs[b] - f.s[b]) / cc else 0.0
                    pr[b] = if (f.c[b] != 0.0) f.s[b] / f.c[b] else 0.0
                }
                val r = xlag(centered(loo), centered(pr), maxLag)
                Seg((s + 0.5) * segN / fs, r.lag / fs, r.corr)
            }.filter { it.corr > 0.05 }
            if (segs.size < 4) throw Failure(Fail.NO_TICKS)
            var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
            for (q in segs) { sx += q.t; sy += q.shift; sxx += q.t * q.t; sxy += q.t * q.shift }
            val k = segs.size
            m = (k * sxy - sx * sy) / (k * sxx - sx * sx); b0 = (sy - m * sx) / k
            val res = DoubleArray(k) { segs[it].shift - (b0 + m * segs[it].t) }
            var ss = 0.0; for (v in res) ss += v * v
            sd = sqrt(ss / max(1, k - 2))
            P /= (1 - m)
            seM = slopeError(segs, res, sd, sx, sxx)
        }
        val rate = (T0 / P - 1) * 86400
        val rateErr = seM * 86400 * T0 / P

        // global profile at the final period -> beat error
        val P2 = 2 * P; val N = rnd(P2 * fs)
        val G = foldProfile(e, 0, nSeg * segN, fs, P2, N)
        val snr = snrOf(G)
        fun peakAt(from: Int, to: Int): Double {
            var bi = from
            for (i in from..to) if (G[(i + N) % N] > G[(bi + N) % N]) bi = i
            val a = G[(bi - 1 + N) % N]; val c = G[(bi + 1) % N]; val v = G[(bi + N) % N]; val den = a - 2 * v + c
            return bi + (if (den < 0) 0.5 * (a - c) / den else 0.0)
        }
        val i1 = peakAt(0, N - 1)
        val half = rnd(N / 2.0); val win = rnd(N / 4.0)
        val i2 = peakAt(rnd(i1) + half - win, rnd(i1) + half + win)
        val beatErr = abs(mod(i2 - i1, N) / fs - P) * 1000

        // amplitude: fold |y| at full rate around the loudest beat
        val pre = rnd(0.012 * sr); val post = rnd(min(0.03, 0.4 * T0) * sr); val L = pre + post
        val avg = DoubleArray(L)
        var cnt = 0
        var t = i1 / fs - 0.003                      // phase of the loudest sound within 2P
        while (t + 0.04 < dur) {
            val idx = rnd(t * sr) - pre
            if (idx >= 0 && idx + L < y.size) { for (j in 0 until L) avg[j] += abs(y[idx + j].toDouble()); cnt++ }
            t += P2
        }
        val sa = if (cnt > 0) shapeAmp(avg, cnt, sr, T0, la, pre, false) else null
        val trace = segs.map { Point(it.t, 0, -((P - T0) / P * it.t + (it.shift - (b0 + m * it.t))) * 1000) }
        return Result("fold", bph, bph, T0, rate, beatErr, sa?.amp, sa?.liftMs, la, segs.size, nSeg, nSeg, dur, sd * 1000, snr, rateErr, trace, sa?.shape)
    }

    private fun autoBph(e: DoubleArray, n: Int, fs: Double): Int {
        val i1 = min(n, rnd(15 * fs))
        var bph = 0; var bs = -1.0
        for (c in intArrayOf(18000, 19800, 21600, 25200, 28800, 36000)) {
            val P2 = 7200.0 / c
            val s = snrOf(foldProfile(e, 0, i1, fs, P2, rnd(P2 * fs)))
            if (s > bs * 1.15) { bs = s; bph = c }
        }
        // Folding a watch over HALF its true period lays tic on toc: just as sharp and with twice the folds, so 36,000 won
        // over 18,000 and 28,800 over 14,400. Fold over the slower watch's period and look a quarter period away from the
        // loudest point: the faster watch ticks there too (its other beat, 36 % at the faintest seen), the slower one is silent.
        val slow = when (bph) { 36000 -> 18000; 28800 -> 14400; else -> return bph }
        val P2 = 7200.0 / slow; val N = rnd(P2 * fs); val p = foldProfile(e, 0, i1, fs, P2, N)
        val med = median(p)
        var m = 0; for (b in 1 until N) if (p[b] > p[m]) m = b
        fun near(off: Int): Double {
            val w = rnd(0.02 * fs); var v = Double.NEGATIVE_INFINITY
            for (k in -w..w) v = max(v, p[(m + off + k + N) % N])
            return v - med
        }
        val half = near(rnd(N / 2.0)); val qtr = max(near(rnd(N / 4.0)), near(rnd(3 * N / 4.0)))
        return if (half > 0 && qtr < (if (slow == 18000) 0.3 else 0.2) * half) slow else bph
    }

    /**
     * Standard error of the slope -> uncertainty of the rate (shown as +- on screen).
     * The watch's own slow wobble moves neighbouring segments together, which a plain line fit mistakes for precision.
     * Fit 12 s blocks (4 segments) separately: how much their slopes differ, beyond what each block's own scatter
     * explains, is that wobble; its share in the full-length rate is added to the plain error.
     */
    private fun slopeError(segs: List<Seg>, res: DoubleArray, sd: Double, sx: Double, sxx: Double): Double {
        val k = segs.size
        val se0 = sd / sqrt(max(1e-12, sxx - sx * sx / k))
        val bm = ArrayList<Double>(); val bn = ArrayList<Double>()
        var j = 0
        while (j + 4 <= k) {
            var ax = 0.0; var ay = 0.0; var axx = 0.0; var axy = 0.0
            for (i in j until j + 4) { val q = segs[i]; ax += q.t; ay += q.shift; axx += q.t * q.t; axy += q.t * q.shift }
            val s2 = axx - ax * ax / 4; val mj = (axy - ax * ay / 4) / s2; val cj = (ay - mj * ax) / 4
            var vj = 0.0; for (i in j until j + 4) { val d = segs[i].shift - cj - mj * segs[i].t; vj += d * d }
            bm.add(mj); bn.add(vj / 2 / s2)
            j += 4
        }
        var seW = 0.0
        if (bm.size >= 3) {
            var mm = 0.0; for (b in bm) mm += b; mm /= bm.size
            var vm = 0.0; for (b in bm) vm += (b - mm) * (b - mm); vm /= (bm.size - 1)
            var vn = 0.0; for (b in bn) vn += b; vn /= bn.size
            seW = sqrt(max(0.0, vm - vn) / bm.size)
        }
        var r1 = 0.0; var r0 = 0.0   // residuals that drift together also make the plain error too small: AR(1) widening
        for (i in 0 until k) { r0 += res[i] * res[i]; if (i > 0) r1 += res[i] * res[i - 1] }
        val rho = min(0.9, max(0.0, if (r0 != 0.0) r1 / r0 else 0.0))
        return hypot(se0 * sqrt((1 + rho) / (1 - rho)), seW)
    }

    // ---- template mode ----
    // Rate comes from folding (robust at any signal level). Beat error and amplitude come from the folded tick shapes:
    // each beat's own unlock and drop are located in its averaged waveform, so tic and toc are always timed by the same
    // sound even when their loudness pattern differs.
    private fun foldFull(y: FloatArray, sr: Double, i0: Int, i1: Int, P2: Double, N: Int): DoubleArray {
        val s = DoubleArray(N); val c = DoubleArray(N)
        val step = N / (P2 * sr)
        var ph = ((i0 / sr) % P2) / P2 * N
        for (i in i0 until i1) {
            val b = ph.toInt(); val bb = if (b < N) b else N - 1
            s[bb] += abs(y[i].toDouble()); c[bb] += 1.0
            ph += step; if (ph >= N) ph -= N
        }
        for (b in 0 until N) s[b] = if (c[b] != 0.0) s[b] / c[b] else 0.0
        return s
    }

    private fun circWin(p: DoubleArray, center: Int, pre: Int, post: Int): DoubleArray = DoubleArray(pre + post) { p[mod(center - pre + it, p.size)] }

    private fun smoothArr(a: DoubleArray, w: Int): DoubleArray {
        val o = DoubleArray(a.size); var acc = 0.0
        for (j in a.indices) { acc += a[j]; if (j >= w) acc -= a[j - w]; o[j] = acc / min(j + 1, w) }
        return o
    }

    private fun argmaxCirc(p: DoubleArray, from: Int, to: Int): Int {
        val N = p.size; var bi = from
        for (i in from..to) if (p[mod(i, N)] > p[mod(bi, N)]) bi = i
        return mod(bi, N)
    }

    /** sub-sample lag of b against a (b delayed = positive), searched within +-maxLag */
    private fun lagOf(a: DoubleArray, b: DoubleArray, maxLag: Int): Double {
        val n = a.size; var best = Double.NEGATIVE_INFINITY; var bl = 0; val cs = DoubleArray(2 * maxLag + 1)
        for (l in -maxLag..maxLag) {
            var s = 0.0
            for (k in max(0, -l) until min(n, n - l)) s += a[k] * b[k + l]
            cs[l + maxLag] = s; if (s > best) { best = s; bl = l }
        }
        if (bl == -maxLag || bl == maxLag) return bl.toDouble()
        val c0 = cs[bl - 1 + maxLag]; val c2 = cs[bl + 1 + maxLag]
        val den = c0 - 2 * best + c2
        return bl + (if (den < 0) max(-0.5, min(0.5, 0.5 * (c0 - c2) / den)) else 0.0)
    }

    /**
     * Time (fractional sample, circular) where the leading edge of the loud sound at c first reaches [frac] of its
     * height above the quiet level just before it; NaN when the edge is not clean.
     */
    private fun riseAt(G: DoubleArray, c: Int, sr: Double, frac: Double): Double {
        val N = G.size
        fun g(i: Int) = G[mod(i, N)]
        val nb = max(2, rnd(0.0006 * sr)); val off = rnd(0.0012 * sr); val back = rnd(0.002 * sr)
        var base = 0.0; for (k in 0 until nb) base += g(c - off - k); base /= nb
        val peak = g(c); if (!(peak > base)) return Double.NaN
        val th = base + frac * (peak - base)
        var j = 0; while (j < back) { if (g(c - j) < th) break; j++ }
        if (j >= back || j == 0) return Double.NaN
        val i1 = c - j; val v1 = g(i1); val v0 = g(i1 + 1)
        return i1 + (th - v1) / (if (v0 - v1 != 0.0) v0 - v1 else 1.0)
    }

    // ---- fine rate: time every single tick ----
    private class Pt(val t: Double, val lag: Double, val odd: Int, val edge: Boolean) { var r = 0.0 }
    private class Pass(val pts: List<Pt>, val wt: DoubleArray, val sc: Double, val tc: Double) { val good = wt.count { it > 0 }; val frac = good.toDouble() / pts.size }
    private class Fine(val P: Double, val err: Double)

    /** distance of every point from the median of its 8 neighbours on each side */
    private fun localDev(pts: List<Pt>, res: DoubleArray): DoubleArray = DoubleArray(pts.size) { i ->
        if (pts[i].edge) Double.NaN else {
            val v = DoubleArray(17); var n = 0
            for (j in max(0, i - 8)..min(pts.size - 1, i + 8)) if (!pts[j].edge) v[n++] = res[j]
            res[i] - median(v.copyOf(n))
        }
    }

    /**
     * The fold gives the beat period to a few tenths of a second a day; here each tick is matched against the averaged
     * tick of its own side (tic or toc) and a robust line is drawn through all the times.
     * Too faint to match one by one: g neighbouring ticks of the same side are averaged first (g = 1, 2, 4 ... 16).
     */
    private fun refineRate(y: FloatArray, sr: Double, P: Double): Fine? {
        val dec = max(1, rnd(sr / 12000)); val fs = sr / dec; val n = y.size / dec
        val e = DoubleArray(n)
        for (i in 0 until n) {
            var s = 0.0; for (k in i * dec until i * dec + dec) s += if (y[k] < 0) -y[k].toDouble() else y[k].toDouble()
            e[i] = (s / dec).toFloat().toDouble()   // single precision, as the reference engine stores it
        }
        val pre = rnd(0.010 * fs); val post = rnd(0.006 * fs); val W = pre + post
        var out: Fine? = null; var bestSe = Double.POSITIVE_INFINITY
        var g = 1
        while (g <= 16) {
            var pg = P; var ok: Pass? = null
            for (it in 0 until 4) {
                val P2 = 2 * pg; val N = rnd(P2 * fs); val G = foldProfile(e, 0, n, fs, P2, N)
                val dA = argmaxCirc(G, 0, N - 1); val h = rnd(N / 2.0); val q = rnd(N / 4.0); val dB = argmaxCirc(G, dA + h - q, dA + h + q)
                val M = rnd((if (it > 0) 0.002 else 0.003) * fs)
                val raw = ArrayList<Pt>()
                tickTimes(raw, e, n, fs, G, dA, 0, P2, N, pre, post, M, g)
                tickTimes(raw, e, n, fs, G, dB, 1, P2, N, pre, post, M, g)
                if (raw.size < 12) break
                val pts = raw.sortedBy { p -> p.t }
                // lag = a + m t + c odd, outliers dropped
                val lags = DoubleArray(pts.size) { i -> pts[i].lag }
                var tc = 0.0; for (p in pts) tc += p.t; tc /= pts.size
                val ml = median(lags)
                var sc = max(3e-5, 1.4826 * median(DoubleArray(pts.size) { i -> abs(lags[i] - ml) }))
                var wt = DoubleArray(pts.size) { i -> if (!pts[i].edge && abs(lags[i] - ml) < 6 * sc) 1.0 else 0.0 }
                var m = 0.0
                for (r in 0 until 4) {
                    val f = lineFit(pts, wt, tc) ?: return out
                    m = f[1]
                    val res = DoubleArray(pts.size) { i -> pts[i].lag - f[0] - f[1] * (pts[i].t - tc) - f[2] * pts[i].odd }
                    // a stray sound is a tick far from its neighbours, not far from the line: the watch's own slow wobble is kept
                    val dev = localDev(pts, res)
                    sc = max(5e-6, 1.4826 * median(dev.filter { v -> !v.isNaN() }.map { v -> abs(v) }.toDoubleArray()))
                    val lim = 5 * sc
                    wt = DoubleArray(pts.size) { i -> if (abs(dev[i]) < lim) 1.0 else 0.0 }
                    for (i in pts.indices) pts[i].r = res[i]
                }
                pg *= (1 + m)
                ok = Pass(pts, wt, sc, tc)
                if (abs(m) * 86400 < 0.003 && it > 0) break
            }
            if (ok == null || ok.pts.size < 12) return out
            // tick scatter carried into the rate; larger groups are tried only while single ticks are too faint to match
            // cleanly, and kept only when they really scatter less
            val se = ok.sc / sqrt(ok.good.toDouble()) / (ok.frac * ok.frac)
            if (ok.frac >= 0.75 && ok.sc < 0.0004 && se < 0.9 * bestSe) {
                bestSe = se
                out = Fine(pg, fineError(ok))
                if (ok.sc < 0.00012 && ok.frac > 0.9) return out
            } else if (out != null) return out
            g *= 2
        }
        return out
    }

    /** one time per tick (or per g ticks) of one side: where its shape fits the averaged tick best */
    private fun tickTimes(pts: ArrayList<Pt>, e: DoubleArray, n: Int, fs: Double, G: DoubleArray, d: Int, odd: Int, P2: Double, N: Int, pre: Int, post: Int, M: Int, g: Int) {
        val W = pre + post
        val w = circWin(G, d, pre, post); var mean = 0.0; for (v in w) mean += v; mean /= W
        var en = 0.0; for (j in 0 until W) { w[j] -= mean; en += w[j] * w[j] }; en = sqrt(en); if (en == 0.0) en = 1.0
        for (j in 0 until W) w[j] = w[j] / en
        val t0 = d.toDouble() / N * P2; val K = floor((n / fs - t0) / P2).toInt() + 1; val L = W + 2 * M
        val buf = DoubleArray(L); val cs = DoubleArray(2 * M + 1)
        var k = 0
        while (k + g <= K) {
            buf.fill(0.0); var c = 0; var tm = 0.0
            for (u in k until k + g) {
                val t = t0 + u * P2; val i0 = rnd(t * fs) - pre - M; if (i0 < 0 || i0 + L > n) continue
                var z = 0; var j = 0; while (j < L) { if (e[i0 + j] == 0.0) z++; j += 8 }
                if (z > L / 32.0) continue                       // silenced by despike
                for (q in 0 until L) buf[q] += e[i0 + q]
                c++; tm += t; if (g == 1) tm += (i0 + pre + M) / fs - t
            }
            val k0 = k; k += g
            if (c < g / 2.0 || c == 0) continue
            var best = Double.NEGATIVE_INFINITY; var bl = 0
            for (l in 0..2 * M) { var s = 0.0; for (j in 0 until W) s += w[j] * buf[j + l]; cs[l] = s; if (s > best) { best = s; bl = l } }
            if (bl == 0 || bl == 2 * M) { pts.add(Pt(tm / c, (bl - M) / fs, odd, true)); continue }
            val den = cs[bl - 1] - 2 * best + cs[bl + 1]; val f = if (den < 0) 0.5 * (cs[bl - 1] - cs[bl + 1]) / den else 0.0
            // where the window really sat against the ideal beat position (rounding to a sample) goes back into the lag
            pts.add(Pt(tm / c, (bl + f - M) / fs + (if (g == 1) tm - (t0 + k0 * P2) else 0.0), odd, false))
        }
    }

    /** weighted least squares lag = a + m (t - tc) + c odd; null when it cannot be solved */
    private fun lineFit(pts: List<Pt>, wt: DoubleArray, tc: Double): DoubleArray? {
        val s = DoubleArray(6); val r = DoubleArray(3)
        for (i in pts.indices) {
            val p = pts[i]; val w = wt[i]; val x = p.t - tc
            s[0] += w; s[1] += w * x; s[2] += w * p.odd; s[3] += w * x * x; s[4] += w * x * p.odd; s[5] += w * p.odd
            r[0] += w * p.lag; r[1] += w * x * p.lag; r[2] += w * p.odd * p.lag
        }
        val a = arrayOf(doubleArrayOf(s[0], s[1], s[2], r[0]), doubleArrayOf(s[1], s[3], s[4], r[1]), doubleArrayOf(s[2], s[4], s[5], r[2]))
        for (i in 0 until 3) {
            val v = a[i][i]; if (abs(v) < 1e-9) return null
            for (k in 0 until 3) if (k != i) { val f = a[k][i] / v; for (j in i until 4) a[k][j] -= f * a[i][j] }
        }
        return doubleArrayOf(a[0][3] / a[0][0], a[1][3] / a[1][1], a[2][3] / a[2][2])
    }

    /**
     * Standard error of the slope with neighbouring errors moving together (escape-wheel rhythm, slow wobble):
     * Newey-West over 0.5 s bins, window a quarter of the recording; or the disagreement between 12 s pieces if larger.
     */
    private fun fineError(ok: Pass): Double {
        val pts = ok.pts; val wt = ok.wt; val bw = 0.5
        val bins = DoubleArray(pts.maxOf { floor(it.t / bw).toInt() } + 1); var sxx = 0.0
        for (i in pts.indices) { val p = pts[i]; val x = p.t - ok.tc; sxx += wt[i] * x * x; bins[floor(p.t / bw).toInt()] += wt[i] * x * p.r }
        val H = max(2, rnd(bins.size / 4.0)); var v = 0.0
        for (h in 0..H) { var s = 0.0; for (i in h until bins.size) s += bins[i] * bins[i - h]; v += (if (h > 0) 2 * (1 - h.toDouble() / (H + 1)) else 1.0) * s }
        var v0 = 0.0; for (b in bins) v0 += b * b
        // slow wobble of the watch itself: how much the slopes of 12 s pieces (thirds of a short recording) disagree
        // beyond their own tick scatter
        val span = pts.last().t - pts[0].t; val nb = max(3, floor(span / 12).toInt()); val bl = span / nb
        val sl = ArrayList<Double>(); val sn = ArrayList<Double>()
        for (b in 0 until nb) {
            var k = 0; var sX = 0.0; var sY = 0.0; var xx = 0.0; var xy = 0.0; val from = pts[0].t + b * bl; val to = from + bl
            for (i in pts.indices) { val p = pts[i]; if (wt[i] == 0.0 || p.t < from || p.t > to) continue; k++; sX += p.t; sY += p.r; xx += p.t * p.t; xy += p.t * p.r }
            val d2 = xx - sX * sX / k; if (k < 6 || !(d2 > 0)) continue
            sl.add((xy - sX * sY / k) / d2); sn.add(ok.sc * ok.sc / d2)
        }
        var vw = 0.0
        if (sl.size >= 3) {
            val q = sl.size; var mm = 0.0; for (a in sl) mm += a; mm /= q
            var va = 0.0; for (a in sl) va += (a - mm) * (a - mm)
            var sa = 0.0; for (a in sn) sa += a
            vw = max(0.0, va / (q - 1) - sa / q) / q * (q + 1) / (q - 1)   // (q + 1) / (q - 1): few pieces, wider +-
        }
        return sqrt(max(max(v, v0) / sxx / sxx, vw)) * 86400
    }

    /**
     * Which sound of beat A goes with which sound of beat B? On some watches one side's impulse is as loud as its drop
     * (2026-12-18 Stowa, dial up: tic impulse 100, drop 91), and timing one side by the impulse and the other by the drop
     * reads as a 5 ms beat error. Slide the whole tick shapes over each other (square root, so the faint sounds count too),
     * then take the sound that is loudest in BOTH shapes together as the reference of each beat.
     */
    private fun pairBeats(G: DoubleArray, dA: Int, dB: Int, sr: Double): Pair<Int, Int> {
        val N = G.size
        fun at(i: Int) = G[mod(i, N)]
        val med = median(G); val mad = median(DoubleArray(N) { abs(G[it] - med) }) * 1.4826
        val pre = rnd(0.014 * sr); val post = rnd(0.006 * sr); val S = rnd(0.008 * sr); val st = max(1, rnd(0.0001 * sr))
        fun shape(d: Int, ext: Int): DoubleArray {   // blurred over ~0.3 ms: tic and toc never match to the sample
            val n = (pre + post + 2 * ext) / st; val top = max(1e-12, at(d) - med)
            val v = DoubleArray(n) { i -> var m = 0.0; for (k in 0 until st) m = max(m, at(d - pre - ext + i * st + k)); sqrt(max(0.0, m - med - 4 * mad) / top) }
            return DoubleArray(n) { i -> ((if (i > 0) v[i - 1] else 0.0) + 2 * v[i] + (if (i + 1 < n) v[i + 1] else 0.0)) / 4 }
        }
        // A's window may itself start on the wrong sound, so both windows are wide and the overlap is compared
        val e = S / st; val a = shape(dA, S); val b = shape(dB, S); val n = a.size
        var bo = 0; var bs = -1.0; var s0 = -1.0
        for (o in -e..e) {
            var ab = 0.0; var aa = 0.0; var bb = 0.0
            for (i in 0 until n) { val j = i + o; val u = a[i]; val w = if (j in 0 until n) b[j] else 0.0; ab += u * w; aa += u * u; bb += w * w }
            val s = ab / sqrt(if (aa * bb != 0.0) aa * bb else 1.0); if (o == 0) s0 = s; if (s > bs) { bs = s; bo = o }
        }
        if (bs < s0 + 0.03) bo = 0   // no clear gain: keep the two loudest sounds
        if (abs(bo) * st < 0.001 * sr) return Pair(dA, dB)
        var c = 0; var cs = -1.0
        var i = max(0, -bo); while (i < n && i + bo < n) { val s = a[i] * a[i] + b[i + bo] * b[i + bo]; if (s > cs) { cs = s; c = i }; i++ }
        fun near(d: Int): Int { val w = rnd(0.0006 * sr); var m = d; for (q in d - w..d + w) if (at(q) > at(m)) m = q; return mod(m, N) }
        return Pair(near(dA - pre - S + c * st), near(dB - pre - S + (c + bo) * st))
    }

    // ---- Omega Co-Axial (lift angle 40 deg or less) ----
    private class Coax(val uA: Double, val dA: Double, val uB: Double, val amps: List<Double>, val lifts: List<Double>)

    /**
     * Each beat is three sounds: the unlock U (faint, out of silence), the impulse I (loud) and the lock D (loud). One beat
     * gets its impulse straight from the escape wheel, the other through the lever, so I and D fall at different balance
     * angles in tic and toc, and the loudest sound can be I in one beat and D in the other. Only the unlock (the roller pin
     * meeting the fork) is the same event in both beats: beat error = U to U, amplitude = U to D. When U and D are not
     * clear in both beats this returns null and both values stay blank.
     */
    private fun coaxBeats(G: DoubleArray, dA: Int, dB: Int, sr: Double, T: Double, la: Double): Coax? {
        val N = G.size
        fun ms(v: Double) = rnd(v * sr / 1000)
        val S = smoothArr(G, ms(0.2))
        fun at(i: Int) = S[mod(i, N)]
        fun lift(deg: Int) = 2 * T * sr / PI * asin(la / 2 / deg)      // unlock to lock, in samples, at that amplitude
        val a = ms(0.6); val b = ms(0.8)
        // step filter: mean of the next 0.6 ms minus mean of the 0.8 ms before
        fun steps(from: Int, len: Int): DoubleArray {
            val cs = DoubleArray(len + 1); val st = DoubleArray(len) { Double.NEGATIVE_INFINITY }
            for (j in 0 until len) cs[j + 1] = cs[j] + at(from + j)
            var j = b; while (j + a <= len) { st[j] = (cs[j + a] - cs[j]) / a - (cs[j] - cs[j - b]) / b; j++ }
            return st
        }
        // background level and step noise from the silence between the beats
        val gap = rnd((T - 0.055) * sr); val lv = ArrayList<Double>(); val sn = ArrayList<Double>()
        for (d in intArrayOf(dA, dB)) { val from = d + ms(35.0); val st = steps(from, gap); var j = b; while (j + a <= gap) { lv.add(at(from + j)); sn.add(abs(st[j])); j += 4 } }
        val base = median(lv.toDoubleArray()); val noise = 1.4826 * median(sn.toDoubleArray())
        fun beat(c: Int): Pair<Double, Double>? {
            val from = c - ms(16.0); val len = ms(30.0); val st = steps(from, len)
            val s = DoubleArray(len) { at(from + it) - base }; var H = 0.0; for (v in s) if (v > H) H = v
            // onset of the sound at j: a quarter of the way from the level before it to the top within 0.7 ms
            fun onset(j: Int): Double {
                var m = j; var lo = 0.0; for (k in j..min(len - 1, j + ms(0.7))) if (s[k] > s[m]) m = k
                for (k in j - b until j) lo += s[k] / b
                val th = lo + 0.25 * (s[m] - lo); var k = m; while (k > 0 && s[k] >= th) k--
                return from + k + (th - s[k]) / max(1e-12, s[k + 1] - s[k])
            }
            fun peaks(lo: Int, hi: Double, need: Double): List<Int> {
                val p = ArrayList<Int>(); val end = min(hi, (len - a - 1).toDouble()); var j = max(b + 1, lo)
                while (j < end) { if (st[j] >= need && st[j] > st[j - 1] && st[j] >= st[j + 1]) p.add(j); j++ }
                return p
            }
            var i = 0; while (i < len && s[i] < 0.45 * H) i++                    // the first loud sound = the impulse
            // the impulse comes 48-73 % of the way from U to D (24 real beats); amplitudes of 160-350 deg set the window
            val us = peaks(i - rnd(0.75 * lift(160)), (i - rnd(0.45 * lift(350))).toDouble(), max(0.025 * H, 5 * noise))
            val top = us.maxOfOrNull { st[it] } ?: return null
            val u = us.firstOrNull { st[it] >= 0.5 * top } ?: return null
            var d = -1; for (j in peaks(i + ms(1.0), u + lift(130), 0.06 * H)) if (d < 0 || st[j] > st[d]) d = j
            return if (d < 0) null else Pair(onset(u), onset(d))
        }
        val qa = beat(dA) ?: return null; val qb = beat(dB) ?: return null
        val lifts = listOf(qa, qb).map { (it.second - it.first) / sr }
        val amps = lifts.map { la / (2 * sin(PI * it / (2 * T))) }
        // tic and toc lift times differ by 1-14 % by design; more than that means a wrong sound was taken
        return if (amps.all { it > 130 && it < 370 } && lifts.max() <= 1.25 * lifts.min()) Coax(qa.first, qa.second, qb.first, amps, lifts.map { it * 1000 }) else null
    }

    /** picks the unlock of both beats, centred on cA and cB (the drop of each beat) */
    private fun pickPair(G: DoubleArray, cA: Int, cB: Int, pre: Int, post: Int, sr: Double, T0: Double, la: Double): Pair<ShapeAmp, ShapeAmp> {
        val sA = shapeAmp(circWin(G, cA, pre, post), 1, sr, T0, la, pre, true); val sB = shapeAmp(circWin(G, cB, pre, post), 1, sr, T0, la, pre, true)
        // unlock found on neither beat (weak or unusual tick): keep the fold result so the rate is still shown
        // Tic and toc lift the pallet the same way, so their unlock-to-drop times should agree. When they differ by more
        // than 10 % one of them took a stray bump (a broad hump, an echo): look for the pair of bumps that agrees best.
        if (sA.shape.start < 0 || sB.shape.start < 0) return Pair(sA, sB)
        fun dif(a: Int, b: Int) = abs(a - b) / ((a + b) / 2.0)
        fun lA(j: Int) = sA.shape.drop - j
        fun lB(j: Int) = sB.shape.drop - j
        // The real unlock shows up on both beats at the same lift time; the stray bumps once taken for it were on one
        // beat only. So take the EARLIEST bump that both beats share (at least 10 % of the tallest; minH already drops the
        // noise), not the tallest: on some watches the impulse sound is louder than the unlock (2026-12-02 Khaki, 9 o'clock
        // down: impulse -7.9 ms gave 341 deg, unlock -10.8 ms gives 256 deg).
        val tA = sA.cands.maxOf { sA.height(it) }; val tB = sB.cands.maxOf { sB.height(it) }
        // The other beat may show the same unlock only as a low, flat hump (no peak), so it is not among its candidates
        // (2026-12-02 Khaki, 12 o'clock down: toc unlock -12.1 ms clear, tic only a 5 % plateau 50x above the noise).
        // A candidate on one beat therefore also counts when the other beat is clearly above its noise at the same lift
        // time (+-10 %); the stray bumps once taken for the unlock had silence there on the other beat.
        // 30x the noise, not 10x: a 2026-12-21 Tudor has a stray toc bump at -9.2 ms and a tic residue there 11x above the
        // noise (60 s; averaging lowers the noise, so ~20x in 3 min), which gave 220 deg instead of 328. The Khaki had 50x.
        fun support(sy: ShapeAmp, lift: Int): Int {
            val sh = sy.shape; val w = rnd(0.1 * lift); var best = -1
            for (j in sh.drop - lift - w..sh.drop - lift + w) if (j >= 0 && (best < 0 || sh.sm[j] > sh.sm[best])) best = j
            return if (best >= 0 && sy.height(best) >= max(30 * sy.noise(), 0.03 * sy.height(sh.drop)) && sy.ampAt(best).amp != null) best else -1
        }
        var early: Pair<Int, Int>? = null; var earlyL = 0
        fun take(ja: Int, jb: Int) { val l = lA(ja) + lB(jb); if (early == null || l > earlyL) { early = Pair(ja, jb); earlyL = l } }
        val okA = sA.cands.filter { sA.height(it) >= 0.1 * tA && sA.ampAt(it).amp != null }
        val okB = sB.cands.filter { sB.height(it) >= 0.1 * tB && sB.ampAt(it).amp != null }
        for (ja in okA) for (jb in okB) if (!(dif(lA(ja), lB(jb)) > 0.10)) take(ja, jb)
        for (ja in okA) { val jb = support(sB, lA(ja)); if (jb >= 0) take(ja, jb) }
        for (jb in okB) { val ja = support(sA, lB(jb)); if (ja >= 0) take(ja, jb) }
        early?.let { sA.take(it.first); sB.take(it.second) }
        if (early == null && dif(lA(sA.shape.start), lB(sB.shape.start)) > 0.10) {
            var best: Pair<Int, Int>? = null; var bd = 0.0
            for (ja in sA.cands) for (jb in sB.cands) {
                if (sA.ampAt(ja).amp == null || sB.ampAt(jb).amp == null) continue   // e.g. the two impulse sounds agree too
                val d = dif(lA(ja), lB(jb)); if (d <= 0.10 && (best == null || d < bd)) { best = Pair(ja, jb); bd = d }
            }
            best?.let { sA.take(it.first); sB.take(it.second) }
        }
        return Pair(sA, sB)
    }

    private fun analyzeTpl(x: FloatArray, sr: Double, bphSet: Int?, la: Double, own: Boolean): Result {
        val y = highpass(x, sr, 2000.0, if (own) x else FloatArray(x.size)); highpass(y, sr, 2000.0, y); val base = analyzeFold(x, sr, bphSet, la, y); val T0 = base.T
        // under 6 the fold itself is unreliable and is reported so
        val fine = if (base.snr < 6) null else refineRate(y, sr, T0 / (1 + base.rate / 86400))
        if (fine != null) { base.rate = (T0 / fine.P - 1) * 86400; base.rateErr = if (base.snr < 15) max(fine.err, base.rateErr) else fine.err }
        val P = T0 / (1 + base.rate / 86400); val P2 = 2 * P
        val N = rnd(P2 * sr)
        val segN = rnd(max(2.0, min(4.0, 24 * T0)) * sr)
        val nSeg = max(1, y.size / segN)
        val sw = max(1, rnd(0.00015 * sr))
        val G = smoothArr(foldFull(y, sr, 0, nSeg * segN, P2, N), sw)

        // the two beats: loudest sound, and the loudest one half a period away
        var dA = argmaxCirc(G, 0, N - 1)
        val half = rnd(N / 2.0); val q = rnd(N / 4.0)
        var dB = argmaxCirc(G, dA + half - q, dA + half + q)
        // 18,000 bph and slower: a low amplitude puts the unlock ~17 ms before the drop, inside the 4 ms baseline at the
        // start of a 20 ms window, so look 26 ms back there (faster beats keep the 20 ms window)
        val pre = rnd(min(if (T0 >= 0.199) 0.026 else 0.020, 0.45 * T0) * sr); val post = rnd(min(0.012, 0.25 * T0) * sr)
        val coax = la <= 40
        if (!coax) { val pr = pairBeats(G, dA, dB, sr); dA = pr.first; dB = pr.second }
        val wA = circWin(G, dA, pre, post); val wB = circWin(G, dB, pre, post)
        val (sA, sB) = pickPair(G, dA, dB, pre, post, sr, T0, la)
        val cx = if (coax) coaxBeats(G, dA, dB, sr, T0, la) else null
        val okA = sA.shape.start >= 0; val okB = sB.shape.start >= 0

        // beat error: time from beat A's unlock to beat B's unlock, against one beat period
        // Measured on the leading edge (25 % height) of the loud drop sound: it is the clearest event of every tick, so
        // it repeats within 0.02 ms between recordings; the faint unlock bump used before was picked wrongly now and then
        // (real recordings, 2026-11-24). The unlock landmark stays as the fallback.
        val rA = riseAt(G, dA, sr, 0.25); val rB = riseAt(G, dB, sr, 0.25); val edge = rA.isFinite() && rB.isFinite()
        if (!coax && !edge && !(okA && okB)) return base
        val uA = cx?.uA ?: if (edge) rA else (dA - pre + sA.shape.start).toDouble()
        val uB = cx?.uB ?: if (edge) rB else (dB - pre + sB.shape.start).toDouble()
        val sep = mod(uB - uA, N) / sr
        val blank = coax && cx == null
        val c = if (blank) 0.0 else sep - P     // signed: + = toc late
        fun mean(v: List<Double>) = if (v.isEmpty()) null else v.sum() / v.size
        var amp = mean(if (coax) cx?.amps.orEmpty() else listOfNotNull(sA.amp, sB.amp))
        var liftMs = mean(if (coax) cx?.lifts.orEmpty() else listOfNotNull(sA.liftMs, sB.liftMs))
        // Noise hides the faint unlock first; the impulse is then taken for it and the amplitude comes out 90-100 deg too high
        // (noise mixed into real recordings: 260 -> 363, 258 -> 352, 263 -> 368). A very high amplitude therefore needs
        // a quiet background (noise under 0.4 % of the drop); otherwise it stays blank.
        if (!coax && amp != null && amp > 335 && listOf(sA, sB).maxOf { it.noise() / it.height(it.shape.drop) } > 0.004) { amp = null; liftMs = null }

        // trace: per segment, where each beat lands against the overall template
        val maxLag = rnd(0.003 * sr)
        val trace = ArrayList<Point>(2 * nSeg)
        for (s in 0 until nSeg) {
            val seg = smoothArr(foldFull(y, sr, s * segN, (s + 1) * segN, P2, N), sw)
            val t = (s + 0.5) * segN / sr
            val drift = (P - T0) / P * t        // seconds behind the nominal grid
            val la1 = lagOf(wA, circWin(seg, dA, pre, post), maxLag) / sr
            val lb1 = lagOf(wB, circWin(seg, dB, pre, post), maxLag) / sr
            trace.add(Point(t, 0, -(drift + la1) * 1000))
            trace.add(Point(t, 1, -(drift + lb1 + c) * 1000))
        }

        // tick picture: beat A with its two marks
        fun mark(v: Double) = rnd(mod(v - dA + pre, N))
        val shape = if (coax) sA.shape.copy(if (cx != null) mark(cx.uA) else -1, if (cx != null) mark(cx.dA) else -1) else if (okA) sA.shape else sB.shape
        return Result(
            if (base.snr < 25) "fold" else "tick", base.bph, base.bphAuto, T0, base.rate, if (blank) null else abs(c) * 1000, amp, liftMs, la,
            rnd(nSeg * segN / sr / T0), base.detected, nSeg, base.dur, base.sdMs, base.snr, base.rateErr, trace, shape,
        )
    }

    /**
     * Did the watch change position (or get knocked) halfway? Rate of the first half vs the second half of the trace
     * (Theil-Sen slopes, so a single bump does not count). Steady real recordings differ by < 1 s/d (Tudor 0.07, Hamilton
     * with keyboard noise 0.95); a position change moves the slope by the difference of the two positions.
     */
    private fun halfShift(trace: List<Point>): Double? {
        if (trace.size < 16) return null
        val by = trace.groupBy { it.t }.toSortedMap()
        val ts = by.keys.toDoubleArray(); val ys = by.values.map { v -> var s = 0.0; for (p in v) s += p.y; s / v.size }
        if (ts.size < 8) return null
        fun slope(a: Int, c: Int): Double {
            val m = ArrayList<Double>()
            for (i in a until c) for (j in i + 1 until c) m.add((ys[j] - ys[i]) / (ts[j] - ts[i]))
            m.sort(); return m[m.size shr 1] * 86.4   // ms/s -> s/day
        }
        val h = ts.size shr 1
        return slope(h, ts.size) - slope(0, h)
    }

    /**
     * Keyboard clicks, knocks and voices are many times louder than a watch tick and wreck the beat error and rate.
     * Every 0.25 s window holds a tick, so the median window peak is the watch's own tick level whatever the watch
     * (a quiet one just gets a lower reference); windows peaking above 3x that are silenced. Quiet watches are safe:
     * nothing is judged against an absolute loudness. Clean recordings lose nothing.
     */
    private fun despike(x: FloatArray, sr: Double, own: Boolean): Pair<FloatArray, Double> {
        val w = rnd(0.25 * sr); val n = x.size / w
        if (n < 8) return Pair(x, 0.0)
        val pk = FloatArray(n) { k -> var m = 0f; for (i in k * w until k * w + w) { val a = abs(x[i]); if (a > m) m = a }; m }
        val ref = pk.copyOf().also { it.sort() }[n shr 1].toDouble()
        if (!(ref > 0)) return Pair(x, 0.0)
        val bad = (0 until n).filter { pk[it].toDouble() > 3 * ref }
        if (bad.isEmpty() || bad.size > n * 0.6) return Pair(x, 0.0)   // mostly noisy: the reference itself is unreliable
        val y = if (own) x else x.copyOf(); val hit = BooleanArray(n)
        for (k in bad) for (j in max(0, k - 1)..min(n - 1, k + 1)) hit[j] = true   // ring-down around the click
        var cut = 0; for (k in 0 until n) if (hit[k]) { y.fill(0f, k * w, (k + 1) * w); cut++ }
        return Pair(y, cut * w / sr)
    }

    /**
     * x: mono samples, sr: sample rate, bph: null = find it, la: lift angle in degrees.
     * clearOnly: accept only clear signals (the free tier); weaker ones throw [Fail.WEAK].
     * own: x may be overwritten (three minutes are 35 MB, and a phone app gets little more than 200 MB).
     */
    fun measure(x: FloatArray, sr: Int, bph: Int?, la: Double, clearOnly: Boolean = false, own: Boolean = false): Result {
        val rate = sr.toDouble(); val (y, cut) = despike(x, rate, own)
        val r = analyzeTpl(y, rate, bph, if (la > 0) la else 52.0, own || y !== x)
        r.cutSec = cut
        r.shift = halfShift(r.trace)
        if (clearOnly && r.snr < 25) throw Failure(Fail.WEAK)
        return r
    }

    /**
     * Knocking: with too much amplitude the impulse pin hits the outside of the lever fork. That gives a second loud sound
     * about halfway between two ticks and a beat some % too fast and uneven, far outside the +-400 s/day searched above, so
     * [measure] fails. Asked after such a failure. Seen in one real watch (Hamilton, 2026-12-23): 3.5 % fast, likeness at
     * half a beat 0.45; every other recording was at most 0.3 % off its beat rate.
     * own: x may be overwritten; what [measure] left of it will do.
     */
    fun knocks(x: FloatArray, sr: Int, bph: Int?, own: Boolean = false): Boolean {
        val y = highpass(x, sr.toDouble(), 4000.0, if (own) x else FloatArray(x.size)); highpass(y, sr.toDouble(), 4000.0, y)
        val k = sr / 1000; val n = y.size / k; val win = 4000; val far = 540     // steps of 1 ms, pieces of 4 s
        if (k < 1 || n < 3 * win + far) return false
        val lev = DoubleArray(n) { i -> var s = 0.0; for (j in i * k until i * k + k) s += y[j].toDouble() * y[j]; sqrt(s / k) }
        val top = sorted(lev)[(n * 0.99).toInt()]; for (i in 0 until n) lev[i] = min(lev[i], top)     // a bump must not outweigh the ticks
        val e = DoubleArray(n) { i -> if (i < 2 || i > n - 3) lev[i] else (lev[i - 2] + 2 * lev[i - 1] + 3 * lev[i] + 2 * lev[i + 1] + lev[i + 2]) / 9 }
        // likeness of each piece with itself, so many ms later
        val like = (0..n - win - far step win).mapNotNull { at ->
            fun mean(o: Int): Double { var s = 0.0; for (i in o until o + win) s += e[i]; return s / win }
            val m0 = mean(at); val a = DoubleArray(far) { l -> val ml = mean(at + l); var s = 0.0; for (i in at until at + win) s += (e[i] - m0) * (e[i + l] - ml); s }
            if (a[0] > 0) DoubleArray(far) { a[it] / a[0] } else null
        }
        if (like.size < 3) return false
        val all = DoubleArray(far) { l -> like.sumOf { it[l] } / like.size }
        fun best(a: DoubleArray, from: Int, to: Int): Int { var m = from; for (l in from..to) if (a[l] > a[m]) m = l; return m }
        val beat: Double; val lo: Int; val hi: Int
        if (bph != null) { beat = 3.6e6 / bph; lo = (0.92 * beat).toInt(); hi = min(far / 2 - 1, ceil(1.02 * beat).toInt()) }
        else {   // two beats of a fast watch look like one of a slow watch: take it as the fast one
            var p = best(all, 95, 262).toDouble(); if (p > 190) p /= 2
            beat = listOf(21600, 25200, 28800, 36000, 19800).map { 3.6e6 / it }.minBy { abs(it / p - 1) }; lo = (0.92 * beat).toInt(); hi = ceil(1.02 * beat).toInt()
        }
        val p = best(all, lo, hi); val half = best(all, (0.42 * p).toInt(), (0.58 * p).toInt())
        // timed over two beats: with a large beat error the ticks are not one period apart, but every second one is two
        val two = best(all, 2 * lo, 2 * hi); val quiet = median(all.copyOfRange((0.2 * p).toInt(), (0.35 * p).toInt()))
        return 2 * beat / two in 1.008..1.08 && two > 2 * lo && all[p] > 0.35 && all[half] - max(0.0, quiet) > 0.25 && like.count { abs(best(it, lo, hi) / p.toDouble() - 1) < 0.03 } >= 0.7 * like.size
    }
}

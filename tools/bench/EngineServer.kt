import app.tgnote.timegrapher.engine.Tg
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** For the JavaScript benchmarks (lib.js): reads [n sr bph la clearOnly] as five little-endian doubles, then n float32; answers one line per recording. */
fun main() {
    val inp = DataInputStream(System.`in`.buffered(1 shl 20)); val head = ByteArray(40)
    while (true) {
        try { inp.readFully(head) } catch (e: java.io.EOFException) { return }
        val h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN); val n = h.double.toInt(); val sr = h.double.toInt(); val bph = h.double.toInt(); val la = h.double; val clear = h.double != 0.0
        val b = ByteArray(n * 4); inp.readFully(b); val x = FloatArray(n); ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(x)
        val s = try {
            val r = Tg.measure(x, sr, if (bph == 0) null else bph, la, clear, own = true); val p = r.shape
            listOf(r.bph, r.rate, r.rateErr, r.amp, r.liftMs, r.beatErr, r.snr, r.sdMs, r.cutSec, r.shift, r.moved, r.used, r.segments, r.mode, r.trace.size, r.trace.sumOf { it.y }, p?.start, p?.drop, p?.pre, p?.sm?.sum()).joinToString(" ")
        } catch (e: Tg.Failure) { "ERR " + e.why }
        println(s); System.out.flush()
    }
}

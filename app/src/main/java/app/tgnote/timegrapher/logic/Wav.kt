package app.tgnote.timegrapher.logic

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

class Sound(val x: FloatArray, val sr: Int)

object Wav {
    /** 16-bit mono */
    fun write(out: OutputStream, x: ShortArray, sr: Int) {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + x.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(x.size * 2)
        out.write(h.array())
        val b = ByteBuffer.allocate(1 shl 16).order(ByteOrder.LITTLE_ENDIAN)
        for (v in x) { if (!b.hasRemaining()) { out.write(b.array()); b.clear() }; b.putShort(v) }
        out.write(b.array(), 0, b.position())
    }

    /** Reads PCM 16/24/32 bit or 32-bit float, any number of channels (mixed to one), at most [maxSec] seconds; null when it is something else. */
    fun read(file: ByteArray, maxSec: Int): Sound? {
        if (file.size < 44 || String(file, 0, 4) != "RIFF" || String(file, 8, 4) != "WAVE") return null
        val b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        var o = 12; var fmt = 0; var ch = 0; var sr = 0; var bits = 0
        while (o + 8 <= file.size) {
            val id = String(file, o, 4); val n = b.getInt(o + 4).let { if (it < 0) file.size else it }
            if (id == "fmt " && o + 24 <= file.size) {
                fmt = b.getShort(o + 8).toInt() and 0xffff; ch = b.getShort(o + 10).toInt(); sr = b.getInt(o + 12); bits = b.getShort(o + 22).toInt()
                if (fmt == 0xfffe && n >= 40 && o + 34 <= file.size) fmt = b.getShort(o + 32).toInt() and 0xffff   // "extensible": the real format follows
            } else if (id == "data") {
                val bytes = bits / 8
                if (ch !in 1..8 || sr !in 8000..200_000 || !(fmt == 1 && bits in listOf(16, 24, 32) || fmt == 3 && bits == 32)) return null
                val at = o + 8; val len = min(min(n, file.size - at) / (bytes * ch), maxSec * sr)
                return Sound(FloatArray(len) { i ->
                    var s = 0f
                    for (c in 0 until ch) { val p = at + (i * ch + c) * bytes
                        s += when { fmt == 3 -> b.getFloat(p); bits == 16 -> b.getShort(p) / 32768f; bits == 24 -> ((file[p + 2].toInt() shl 16) or (b.getShort(p).toInt() and 0xffff)) / 8388608f; else -> b.getInt(p) / 2147483648f } }
                    s / ch
                }, sr)
            }
            o += 8 + n + (n and 1); if (o < 0) return null
        }
        return null
    }
}

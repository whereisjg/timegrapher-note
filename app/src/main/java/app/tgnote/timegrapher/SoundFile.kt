package app.tgnote.timegrapher

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.tgnote.timegrapher.logic.Sound
import app.tgnote.timegrapher.logic.Wav
import java.nio.ByteOrder
import kotlin.math.min

/** Reads a recording of any kind the phone can play (wav, m4a, mp3, ogg, the sound of a video) as plain samples, mixed to one channel. */
object SoundFile {
    private const val MAX = 180   // seconds, as long as the longest measurement

    fun read(c: Context, uri: Uri): Sound? {
        val head = c.contentResolver.openInputStream(uri)?.use { it.readAtMost(12) } ?: return null
        if (head.size == 12 && String(head, 0, 4) == "RIFF") c.contentResolver.openInputStream(uri)?.use { Wav.read(it.readAtMost(48 shl 20), MAX) }?.let { return it }
        return decode(c, uri)
    }

    private fun decode(c: Context, uri: Uri): Sound? {
        val ex = MediaExtractor(); var codec: MediaCodec? = null
        try {
            ex.setDataSource(c, uri, null)
            val i = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val f = ex.getTrackFormat(i); ex.selectTrack(i)
            val d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); codec = d; d.configure(f, null, null, 0); d.start()
            var sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var float = false
            var x = FloatArray(sr * 60); var n = 0; val info = MediaCodec.BufferInfo(); var fed = false; var idle = 0
            while (idle < 1000) {   // ten seconds without anything: give up
                if (!fed) { val k = d.dequeueInputBuffer(0); if (k >= 0) {
                    val s = ex.readSampleData(d.getInputBuffer(k)!!, 0)
                    if (s < 0) { d.queueInputBuffer(k, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { d.queueInputBuffer(k, 0, s, ex.sampleTime, 0); ex.advance() }
                } }
                val k = d.dequeueOutputBuffer(info, 10_000)
                if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {   // the decoder knows better than the file's header (HE-AAC doubles the rate)
                    val o = d.outputFormat; sr = o.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = o.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = o.containsKey(MediaFormat.KEY_PCM_ENCODING) && o.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (k >= 0) {
                    idle = 0; val b = d.getOutputBuffer(k)!!.order(ByteOrder.nativeOrder()); b.position(info.offset); b.limit(info.offset + info.size)
                    val m = min(info.size / (if (float) 4 else 2) / ch, MAX * sr - n)
                    if (n + m > x.size) x = x.copyOf(min(MAX * sr, maxOf(x.size * 2, n + m)))
                    for (j in 0 until m) { var s = 0f; for (q in 0 until ch) s += if (float) b.getFloat() else b.getShort() / 32768f; x[n + j] = s / ch }
                    n += m; d.releaseOutputBuffer(k, false)
                    if (n >= MAX * sr || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return if (n == 0) null else Sound(x.copyOf(n), sr)
                } else idle++
            }
            return null
        } finally { try { codec?.stop() } catch (e: Exception) { /* already gone */ }; codec?.release(); ex.release() }
    }
}

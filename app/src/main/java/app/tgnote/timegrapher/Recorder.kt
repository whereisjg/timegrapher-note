package app.tgnote.timegrapher

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import kotlin.math.max

/** The phone's own microphone as raw samples, 48 kHz mono, in pieces of 100 ms. */
class Recorder(private val app: Context) {
    private var rec: AudioRecord? = null; private var thread: Thread? = null
    @Volatile private var running = false
    val on: Boolean get() = rec != null

    /** the sample rate, 0 = no microphone; [pcm] is called by the recording thread */
    @SuppressLint("MissingPermission")   // Phone.askMic comes first; without the permission no source opens
    fun start(pcm: (ShortArray, Int) -> Unit): Int {
        stop()
        val size = max(AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4, SR)   // at least half a second in reserve
        for (src in intArrayOf(9 /* UNPROCESSED */, 6 /* VOICE_RECOGNITION */, 1 /* MIC */)) {
            val r = try { AudioRecord(src, SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size) } catch (e: Exception) { continue }
            try { if (r.state == AudioRecord.STATE_INITIALIZED) { ownMic(r); r.startRecording(); if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) { rec = r; break } } } catch (e: Exception) { /* the next source may do */ }
            r.release()
        }
        val r = rec ?: return 0
        running = true
        thread = Thread({
            val buf = ShortArray(SR / 10)
            while (running) { val n = r.read(buf, 0, buf.size); if (n < 0) break; if (n > 0 && running) pcm(buf, n) }   // < 0: a call took the microphone; the measurement notices the silence
        }, "microphone").apply { priority = Thread.MAX_PRIORITY; start() }
        return SR
    }

    fun stop() {
        running = false
        thread?.let { try { it.join(500) } catch (e: InterruptedException) { /* go on */ } }; thread = null
        rec?.let { try { it.stop() } catch (e: Exception) { /* was not running */ }; it.release() }; rec = null
    }

    /**
     * Bluetooth earbuds or a headset would otherwise take over the input; the watch lies at the phone's own microphone.
     * Only steps in when such an input is connected, so the system's usual (bottom) one stays the default, and then
     * prefers the one reported as "bottom" on phones that list several.
     */
    private fun ownMic(r: AudioRecord) {
        try {
            val all = (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_INPUTS)
            val own = all.filter { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            val other = all.any { it.type !in setOf(AudioDeviceInfo.TYPE_BUILTIN_MIC, AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_FM_TUNER, AudioDeviceInfo.TYPE_TV_TUNER, 25 /* REMOTE_SUBMIX */, 28 /* ECHO_REFERENCE */) }
            if (other && own.isNotEmpty()) r.preferredDevice = own.firstOrNull { android.os.Build.VERSION.SDK_INT >= 28 && "bottom" in it.address.lowercase() } ?: own.first()
        } catch (e: Exception) { /* keep the system's choice */ }
    }

    companion object { const val SR = 48_000 }
}

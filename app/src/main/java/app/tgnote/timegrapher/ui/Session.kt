package app.tgnote.timegrapher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.LA_USUAL
import app.tgnote.timegrapher.data.NO_WATCH
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.engine.Tg
import app.tgnote.timegrapher.logic.Live
import app.tgnote.timegrapher.logic.SNR_MIN
import app.tgnote.timegrapher.logic.Sound
import app.tgnote.timegrapher.logic.Wav
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun rateSentence(rate: Double): String = abs(rate).let { a -> if (a < 0.05) tx("하루 오차가 거의 없습니다.") else if (rate > 0) tx("하루 약 {0}초 빠르게 갑니다.", fix(a, 1)) else tx("하루 약 {0}초 느리게 갑니다.", fix(a, 1)) }

/** A result as it is shown: [cal] is the phone's own clock error, added to every rate. */
class Reading(val r: Tg.Result, cal: Double) {
    val rate = r.rate + cal
    /** too noisy to trust: neither shown as a value nor saved */
    val usable = r.snr >= 6 && r.sdMs <= 2 && listOfNotNull(rate, r.rateErr, r.amp, r.beatErr).all { it.isFinite() }
    /** still wide open: shown faintly, without the COSC / METAS comparison */
    val rough = r.rateErr > 1.5

    /** what the numbers do not say, most important first */
    fun notes(): List<Pair<Tone, String>> = buildList {
        if (r.moved) add(Tone.WARN to tx("측정 도중 시계의 자세가 바뀌었거나 움직인 것 같습니다(앞·뒤 절반의 오차가 하루 {0}초 다름). 한 자세로 고정하고 다시 재 주세요. 이 측정은 통계에 반영되지 않습니다.", fix(abs(r.shift ?: 0.0), 1)))
        if (rough) add(Tone.WARN to tx("틱이 고르지 않아 아직 예비값입니다. 측정 시간을 늘리거나 더 조용한 곳에서 다시 재 보세요."))
        if (r.cutSec >= 0.5) add(Tone.NOTE to tx("키보드·부딪힘 같은 큰 잡음 {0}초는 계산에서 뺐습니다.", fix(r.cutSec, 1)))
        if (r.bph != r.bphAuto) add(Tone.WARN to tx("소리로 추정한 진동수는 {0} bph입니다. 시계에 저장한 진동수({1})를 확인해 주세요.", intText(r.bphAuto), intText(r.bph)))
        if (r.beatErr == null) add(Tone.NOTE to if (r.la <= 40) tx("코액시얼은 틱과 톡의 첫소리가 양쪽에서 또렷해야 진폭과 비트 에러를 계산할 수 있습니다. 시계 옆면을 마이크에 바로 대고 다시 재 보세요.") else tx("진폭과 비트 에러를 계산할 만큼 소리가 또렷하지 않았습니다."))
        else if (r.amp == null) add(Tone.NOTE to tx("틱의 첫소리(언락)가 잡히지 않아 진폭은 계산하지 않았습니다."))
        if ((r.beatErr ?: 0.0) > 1) add(Tone.WARN to tx("비트 에러가 1 ms를 넘습니다. 여러 번 재도 같으면 점검 때 이야기해 보세요."))
        if (r.snr < SNR_MIN && !r.moved) add(Tone.NOTE to tx("소리가 약한 편이라 평소 값과의 비교와 익명 통계에는 넣지 않습니다."))
    }
}

/**
 * One measurement, from pressing the button until its screen is closed. The watch and its settings are taken at the start,
 * so nothing chosen later changes what a result belongs to; only the position can be corrected, on purpose.
 */
class Session(private val m: AppModel, val watch: Watch?, pos: Pos) {
    enum class Phase { LISTEN, RUN, WORK, DONE, FAILED }
    var phase by mutableStateOf(Phase.LISTEN); private set
    var pos by mutableStateOf(pos); private set
    /** seconds measured so far */
    var sec by mutableFloatStateOf(0f); private set
    var reading by mutableStateOf<Reading?>(null); private set
    /** why it failed, or why it ended early */
    var message by mutableStateOf(""); private set
    /** it failed because of a regular second sound between the ticks: a quieter place would not help */
    var knocking by mutableStateOf(false); private set
    /** time stamp of the saved record */
    var saved by mutableStateOf<Long?>(null); private set
    val beats = Beats()

    private val set = m.store.settings
    val seconds = set.seconds
    private val bph = watch?.bph
    private val la = watch?.la ?: LA_USUAL
    private val clear = !m.pro || set.clearOnly      // faint watches belong to pro
    /** first result after so many seconds */
    val first = ceil(Live.needs(bph)).toInt()
    var live: Live? = null; private set
    private var job: Job? = null; private var calc: Job? = null
    private var ts = 0L

    // ---- from the microphone ----
    fun listen() {
        val l = Live(RATE, bph, seconds) { behind, per -> beats.heard(behind, per) }; live = l
        if (m.host.startMic(l::feed) != RATE) { fail(tx("마이크를 열지 못했습니다. 통화나 녹음 중인 다른 앱이 있는지 확인해 주세요.")); return }
        job = m.scope.launch {
            var seen = -1; var still = System.nanoTime(); var next = 0L
            while (isActive) {
                delay(100)
                if (phase == Phase.LISTEN && l.start >= 0) phase = Phase.RUN
                sec = l.sec.toFloat(); val now = System.nanoTime()
                if (l.full) { finish(); return@launch }
                if (l.len != seen) { seen = l.len; still = now }
                else if (now - still > 3_000_000_000L) {   // no sound for 3 s: a call or another app took the microphone
                    if (l.sec >= Live.needs(bph)) { message = tx("마이크 입력이 끊겨 여기서 마쳤습니다."); finish() } else fail(tx("마이크 입력이 끊겼습니다. 통화 중이거나 다른 앱이 마이크를 쓰고 있는지 확인한 뒤 다시 시작해 주세요."))
                    return@launch
                }
                if (l.sec >= Live.needs(bph) && now >= next && calc?.isActive != true) calc = m.scope.launch {
                    val t = System.nanoTime()
                    try { val r = measure { l.sound() to l.sr }; if (phase == Phase.RUN) reading = Reading(r, set.cal) }
                    catch (e: CancellationException) { throw e } catch (e: Exception) { /* the next one may do */ } catch (e: OutOfMemoryError) { /* this one too */ }
                    val end = System.nanoTime(); next = end + 3 * (end - t)      // a quarter of the time at most, so slow phones stay cool
                }
            }
        }
    }
    private suspend fun measure(sound: () -> Pair<FloatArray, Int>): Tg.Result = withContext(Dispatchers.Default) { val (x, sr) = sound(); Tg.measure(x, sr, bph, la, clear, own = true) }

    /** ends the recording and works out the result from everything recorded */
    private suspend fun finish() {
        val l = live ?: return
        m.host.stopMic(); phase = Phase.WORK; ts = m.clock(); calc?.join()
        settle { l.sound() to l.sr }
    }
    private suspend fun settle(sound: () -> Pair<FloatArray, Int>) {
        // a second sound between the ticks explains a failure, and also a doubtful value
        suspend fun knocks() = try { withContext(Dispatchers.Default) { val (x, sr) = sound(); Tg.knocks(x, sr, bph, own = true) }.also { knocking = it } }
            catch (e: CancellationException) { throw e } catch (e: Throwable) { false }   // also short of memory: the result itself stands
        try { val r = Reading(measure(sound), set.cal); if ((!r.usable || r.r.snr < SNR_MIN) && knocks()) fail(KNOCKS()) else if (r.usable) { reading = r; phase = Phase.DONE } else fail(QUIET()) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { fail(if ((e as? Tg.Failure)?.why == Tg.Fail.SHORT) tx("녹음이 짧습니다. 최소 12~16초, 권장 60초 이상 재 주세요.") else if (knocks()) KNOCKS() else QUIET()) }   // whatever went wrong, the advice is the same
        catch (e: OutOfMemoryError) { fail(tx("메모리가 부족해 계산하지 못했습니다. 측정 시간을 줄여 다시 재 주세요.")) }
    }
    private fun fail(why: String) { m.host.stopMic(); job?.cancel(); message = why; reading = null; phase = Phase.FAILED }

    /** the stop button: with enough seconds the result is worked out, before that there is nothing to keep */
    fun stop() { if (phase != Phase.RUN && phase != Phase.LISTEN) return; job?.cancel(); if (sec >= Live.needs(bph)) job = m.scope.launch { finish() } else fail(tx("녹음이 짧아 아직 계산할 수 없습니다. 조금 더 재 주세요.")) }
    /** the app left the screen while recording */
    fun interrupt() { if (phase == Phase.LISTEN || phase == Phase.RUN) { if (sec >= Live.needs(bph)) { message = tx("화면을 벗어나 여기서 마쳤습니다."); stop() } else fail(tx("화면을 벗어나 측정을 멈췄습니다.")) } }

    // ---- from a file ----
    var fromFile = false; private set
    fun file(read: () -> Sound?) {
        fromFile = true; ts = m.clock(); phase = Phase.WORK
        job = m.scope.launch {
            val s = withContext(Dispatchers.IO) { try { read() } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } }
            if (s == null) { fail(tx("이 파일을 읽지 못했습니다. m4a, mp3, wav 녹음 파일로 다시 시도해 주세요.")); return@launch }
            sec = s.x.size.toFloat() / s.sr; settle { s.x to s.sr }
        }
    }

    // ---- afterwards ----
    fun correct(p: Pos) { pos = p; saved?.let { t -> m.store.update(t) { it.copy(pos = p.key) } } }
    /** the result as a record, saved or not */
    fun record(): Rec? = reading?.takeIf { it.usable }?.let { r -> Rec(ts, watch?.id, watch?.name ?: NO_WATCH, pos.key, r.rate, r.r.rateErr, r.r.amp, r.r.beatErr, r.r.bph, r.r.snr.roundToInt(), r.r.moved, la = la, dur = r.r.dur.roundToInt()) }
    fun save() { if (phase != Phase.DONE || saved != null) return; m.store.add(record() ?: return); saved = ts }
    /** Closing the screen: only now does a saved record go to the shared statistics, so a corrected position is the one that is sent. */
    fun close() {
        if (phase == Phase.LISTEN || phase == Phase.RUN) { m.host.stopMic(); phase = Phase.FAILED }
        job?.cancel(); val t = saved ?: return
        m.store.log.find { it.ts == t }?.let(m.share::offer)
    }
    /** there is something recorded that may be worth keeping, also after a failure */
    val heard: Boolean get() = !fromFile && (live?.len ?: 0) > 5 * RATE
    /** the recording as a WAV file */
    fun writeWav(out: java.io.OutputStream) { val l = live ?: return; Wav.write(out, l.pcm(), l.sr) }
    val again: () -> Unit = { m.measure(watch, this.pos) }
    fun leave() = m.leaveSession()

    companion object { const val RATE = 48_000; private fun QUIET() = tx("소음이 적은 곳에서 다시 시도해 주세요.")
        private fun KNOCKS() = tx("틱 사이에 규칙적인 소리가 한 번 더 들려 오차를 계산하지 못했습니다. 태엽을 끝까지 감은 직후라면 몇 시간 뒤에 다시 재 보고, 그래도 같으면 점검을 권합니다.") }
}

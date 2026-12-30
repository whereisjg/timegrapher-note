package app.tgnote.timegrapher.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.core.objects
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Backup
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Settings
import app.tgnote.timegrapher.data.Store
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.Worn
import app.tgnote.timegrapher.logic.Alerts
import app.tgnote.timegrapher.logic.Share
import app.tgnote.timegrapher.logic.Sound
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import org.json.JSONArray
import org.json.JSONObject

/** What only Android can do. The desktop preview of the screens has a stand-in. A cancelled choice does not call back; null / false = it failed. */
interface Host {
    val version: String
    fun askMic(done: (Boolean) -> Unit)
    /** starts recording and returns the sample rate, 0 when the microphone cannot be opened; [pcm] comes from the recording thread */
    fun startMic(pcm: (ShortArray, Int) -> Unit): Int
    fun stopMic()
    fun askNotifications(done: (Boolean) -> Unit)
    val notifications: Boolean
    fun testNotification(title: String, text: String)
    fun setReminders(json: String)
    fun setWearPlan(json: String)
    /** wear days noted by the buttons of the lunchtime question since the last call: [{d, wid}] */
    fun takeWear(): String
    fun pickPhoto(camera: Boolean, done: (ImageBitmap?) -> Unit)
    /** a recording was chosen: [picked] gets what reads it, to be called in the background */
    fun pickSound(picked: (read: () -> Sound?) -> Unit)
    fun pickText(done: (String?) -> Unit)
    fun save(name: String, mime: String, write: (OutputStream) -> Unit, done: (Boolean) -> Unit)
    fun sharePng(name: String, img: ImageBitmap)
    fun encode(img: ImageBitmap, png: Boolean): ByteArray
    fun open(url: String)
    /** a text file of the app itself */
    fun text(asset: String): String
    /** this app's page in the phone's settings, or the one for its notifications */
    fun openSettings(notifications: Boolean = false)
    fun buy(plan: String)
    fun manage()
    /** everything in the browser storage of the app's first (HTML) version, null = could not be read */
    fun readOld(done: (JSONObject?) -> Unit)
}

/** The subscription as Google Play reports it; prices are Play's own texts for this country. [save] = percent the year costs less than twelve months. */
class Shop(val pro: Boolean = false, val subscribed: Boolean = false, val monthly: String = "", val yearly: String = "", val perMonth: String = "", val save: Int = 0, val trial: Int = 0)

enum class Tab { MEASURE, LIBRARY, WEAR, LOG, MORE }

/** Screens that open over the tabs. */
sealed interface Page {
    data object Measuring : Page
    data class OfWatch(val id: String) : Page
    /** null = a new watch */
    data class Form(val id: String?) : Page
    data object Pro : Page
    data object Stats : Page
    data object Month : Page
    data object Help : Page
    data object About : Page
}

class Snack(val text: String, val action: String? = null, val run: () -> Unit = {})

/** The state of the app outside the screens. It lives as long as the process, so turning the phone does not lose a measurement. */
class AppModel(val store: Store, val scope: CoroutineScope, val host: Host, val clock: () -> Long = System::currentTimeMillis, net: (String, String) -> String = Share.Companion::http) {
    val share = Share(store, scope, net)
    var shop by mutableStateOf(Shop()); private set
    /** Google Play reported the subscription or the prices; with pro switched on or off other watches are reminded of */
    fun play(s: Shop) { val was = pro; shop = s; if (started && s.pro != was) syncAlarms() }
    val pro: Boolean get() = shop.pro
    var today by mutableStateOf(Day.of(clock())); private set

    // ---- what is shown: free = the first two watches with all their records, everything else stays stored ----
    val watches: List<Watch> by derivedStateOf { if (pro) store.watches else store.watches.take(FREE_WATCHES) }
    val hidden: Int get() = store.watches.size - watches.size
    /** newest first */
    val log: List<Rec> by derivedStateOf {
        if (pro) store.log.asReversed() else { val off = store.watches.drop(FREE_WATCHES).map { it.id }.toSet(); store.log.filter { it.wid !in off }.asReversed() }
    }
    val lockedRecords: Int get() = store.log.size - log.size
    fun recs(w: Watch): List<Rec> = store.recs(w)
    /** wear days of the watches on the list */
    val wear: List<Worn> by derivedStateOf { val ids = watches.map { it.id }.toSet(); store.wear.filter { it.wid in ids } }

    val watch: Watch? get() = watches.find { it.id == store.settings.watch } ?: watches.firstOrNull()
    val pos: Pos get() = Pos.of(store.settings.pos) ?: Pos.UP
    fun choose(w: Watch) { if (store.settings.watch != w.id) store.set { it.copy(watch = w.id) } }
    fun choose(p: Pos) = store.set { it.copy(pos = p.key) }

    // ---- where we are ----
    var tab by mutableStateOf(Tab.MEASURE)
    val pages = mutableStateListOf<Page>()
    fun open(p: Page) { if (pages.lastOrNull() != p) pages += p }
    /** the form asks before it throws changes away: true = it has taken over */
    var guard: (() -> Boolean)? = null
    fun back(): Boolean {
        if (pages.lastOrNull() is Page.Form && guard?.invoke() == true) return true
        if (pages.isNotEmpty()) { if (pages.last() == Page.Measuring) leaveSession() else pages.removeAt(pages.lastIndex); return true }
        if (tab != Tab.MEASURE) { tab = Tab.MEASURE; return true }
        return false
    }
    var logOf by mutableStateOf<String?>(null)       // the records of one watch only
    fun showLog(w: Watch?) { logOf = w?.id; pages.clear(); tab = Tab.LOG }
    var snack by mutableStateOf<Snack?>(null)
    fun say(text: String, action: String? = null, run: () -> Unit = {}) { snack = Snack(text, action, run) }

    /** the first watches are free, the next ones belong to pro */
    val full: Boolean get() = !pro && store.watches.size >= FREE_WATCHES
    fun addWatch() = open(if (full) Page.Pro else Page.Form(null))

    // ---- measuring ----
    var session by mutableStateOf<Session?>(null); private set
    fun measure(w: Watch? = watch, p: Pos = pos) {
        host.askMic { ok ->
            if (!ok) { say(tx("측정하려면 마이크 권한이 필요합니다."), tx("설정 열기")) { host.openSettings() }; return@askMic }
            session?.close(); choose(p); w?.let(::choose)
            session = Session(this, w, p).also { it.listen() }; open(Page.Measuring)
        }
    }
    fun measureFile() = host.pickSound { read ->
        session?.close(); session = Session(this, watch, pos).also { it.file(read) }; open(Page.Measuring)
    }
    fun leaveSession() {
        val s = session; pages.remove(Page.Measuring); session = null
        if (s != null) { s.close(); if (s.saved == null && s.reading?.usable == true && s.phase == Session.Phase.DONE) say(tx("저장하지 않고 닫았습니다."), tx("저장")) { s.save(); s.close(); say(tx("기록에 저장했습니다.")) } }
        tick()
    }

    fun saveWav(s: Session) = host.save("watchnote_${stamp()}${s.watch?.let { "_" + it.name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "-") } ?: ""}.wav", "audio/wav", s::writeWav) { ok -> say(tx(if (ok) "녹음 파일을 저장했습니다." else "녹음 파일을 저장하지 못했습니다.")) }
    private fun stamp(t: Long = clock()) = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date(t))
    fun saveImage(img: ImageBitmap, ts: Long) = host.save("watchnote_report_${stamp(ts)}.png", "image/png", { it.write(host.encode(img, true)) }) { ok -> say(tx(if (ok) "결과 이미지를 저장했습니다." else "이미지를 저장하지 못했습니다.")) }
    fun shareImage(img: ImageBitmap, ts: Long) = host.sharePng("watchnote_report_${stamp(ts)}.png", img)

    // ---- wear, records, watches ----
    fun toggleWear(d: Day, w: Watch) { store.toggleWear(d, w.id); syncWear() }
    /** the record was measured with another watch than chosen */
    fun reassign(r: Rec, w: Watch) {
        fun put(n: Rec) { store.update(r.ts) { n.copy(pos = it.pos, shared = it.shared) }; store.log.find { it.ts == r.ts }?.let(share::again) }
        put(r.of(w, store.watch(r.wid)?.la)); say(tx("기록의 시계를 바꿨습니다."), tx("되돌리기")) { put(r) }
    }
    fun delete(r: Rec) { store.delete(setOf(r.ts)); say(tx("기록 1개를 지웠습니다."), tx("되돌리기")) { store.add(r); share.offer(r) } }
    fun save(w: Watch) { val new = store.watch(w.id) == null; store.put(w); if (new) choose(w); syncAlarms() }
    fun remove(w: Watch) {
        val at = store.watches.indexOfFirst { it.id == w.id }; store.remove(w.id); pages.removeAll { it == Page.OfWatch(w.id) || it == Page.Form(w.id) }; if (logOf == w.id) logOf = null; syncAlarms()
        say(tx("'{0}'을(를) 지웠습니다. 측정 기록은 남아 있습니다.", w.name), tx("되돌리기")) { store.restore(w, at); syncAlarms() }
    }
    fun set(f: (Settings) -> Settings) = store.set(f)
    fun language(code: String) { Lang.code = code.ifEmpty { Lang.ofPhone() }; store.set { it.copy(lang = code) }; syncAlarms() }
    fun load(b: Backup) { store.replace(b); logOf = null; syncAlarms(); share.flush() }

    fun saveBackup() { store.flush(); host.save("watchnote_backup_${stamp().take(8)}.json", "application/json", { it.write(Backup.write(store, clock()).toByteArray()) }) { ok -> say(tx(if (ok) "백업 파일을 저장했습니다." else "백업 파일을 저장하지 못했습니다.")) } }

    // ---- alarms ----
    /** turns an alarm on only when the phone lets this app notify */
    private fun allowed(then: () -> Unit) = host.askNotifications { ok -> if (ok) then() else say(tx("알림이 꺼져 있습니다."), tx("설정 열기")) { host.openSettings(true) } }
    fun remind(on: Boolean) { if (on) allowed { store.set { it.copy(remind = true) }; syncAlarms() } else { store.set { it.copy(remind = false) }; syncAlarms() } }
    fun wearNote(on: Boolean) { if (on) allowed { store.set { it.copy(wearNote = true) }; syncWear() } else { store.set { it.copy(wearNote = false) }; syncWear() } }
    fun measureNote(weeks: Int) { if (weeks > 0) allowed { store.set { it.copy(measureWeeks = weeks, measureSince = Day.of(clock())) }; syncAlarms() } else { store.set { it.copy(measureWeeks = 0) }; syncAlarms() } }
    fun testAlarm() = allowed { host.testNotification(tx("워치노트"), tx("이렇게 알림이 옵니다. 알림이 잘 오는지 확인하는 시험 알림입니다.")) }
    fun syncAlarms() {
        val s = store.settings; val now = clock(); val l = JSONArray()
        for (a in listOf(if (s.remind) Alerts.overhaul(watches, now) else "[]", Alerts.measure(watches, store.log, s.measureWeeks, s.measureSince, now))) JSONArray(a).objects().forEach(l::put)
        host.setReminders(l.toString()); syncWear()
    }
    private fun syncWear() { host.setWearPlan(Alerts.wear(watches, store.wear, store.settings.wearNote, today)); look() }
    /** an alarm is on, but the phone holds back this app's notifications */
    var muted by mutableStateOf(false); private set
    private fun look() { muted = (store.settings.remind || store.settings.wearNote || store.settings.measureWeeks > 0) && !host.notifications }

    /** the app came to the front: another day perhaps, and watches picked from the notification */
    fun tick() {
        val d = Day.of(clock()); val new = d != today; today = d; look()
        if (moving != null) return      // the watches the notes belong to are not here yet
        val picked = try { JSONArray(host.takeWear()).objects().mapNotNull(Worn::of) } catch (e: Exception) { emptyList() }
        if (picked.isNotEmpty()) store.addWear(picked)
        if (new || picked.isNotEmpty()) syncWear()
        share.flush()
    }
    /** the app is left: what was measured, moved or deleted meanwhile changes when to measure again */
    fun hide() { session?.interrupt(); store.flush(); if (store.settings.measureWeeks > 0 && moving == null) syncAlarms() }

    // ---- the data of the first app version ----
    /** null = nothing to do; LATER = it failed and the user goes on without it for now */
    var moving by mutableStateOf<Moving?>(null)
    enum class Moving { RUNS, FAILED, LATER }

    private var started = false
    /** once, when the app starts; [old] = this phone had the first version */
    fun start(old: Boolean) { if (started) return; started = true; if (old && !store.settings.moved) move() else syncAlarms() }
    fun move() {
        moving = Moving.RUNS
        host.readOld { keys ->
            if (keys == null || !store.takeOld(keys)) { moving = Moving.FAILED; return@readOld }
            Lang.code = store.settings.lang.ifEmpty { Lang.ofPhone() }; moving = null
            syncAlarms(); if (store.settings.share) share.switch(true); tick()
        }
    }

    companion object { const val FREE_WATCHES = 2 }
}

val LocalApp = compositionLocalOf<AppModel> { error("no app") }

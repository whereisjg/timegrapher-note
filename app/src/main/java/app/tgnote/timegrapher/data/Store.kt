package app.tgnote.timegrapher.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.core.objects
import app.tgnote.timegrapher.core.str
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject

/**
 * Watches, measurements, wear days and settings of this phone. Everything is held in memory (Compose reads it directly);
 * every change goes to one JSON file each in [dir], written in the background through a temporary file, so a crash or a
 * full disk never leaves a half-written file behind.
 */
class Store(private val dir: File) {
    var watches by mutableStateOf<List<Watch>>(emptyList()); private set
    /** in time order */
    var log by mutableStateOf<List<Rec>>(emptyList()); private set
    /** in day order */
    var wear by mutableStateOf<List<Worn>>(emptyList()); private set
    var settings by mutableStateOf(Settings()); private set
    /** something could not be written (storage full); it is tried again with the next change and when the app is left */
    var failed by mutableStateOf(false); private set

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "store") }
    private inner class Slot(val name: String) { val next = AtomicReference<(() -> String)?>(null); var lost: (() -> String)? = null; val file get() = File(dir, name) }
    private val fWatches = Slot("watches.json"); private val fLog = Slot("log.json"); private val fWear = Slot("wear.json"); private val fSet = Slot("settings.json")
    private val slots = listOf(fWatches, fLog, fWear, fSet)

    init {
        dir.mkdirs()
        watches = read(fWatches) { JSONArray(it).objects().mapNotNull(Watch::of).distinctBy { w -> w.id } } ?: emptyList()
        log = read(fLog) { JSONArray(it).objects().mapNotNull(Rec::of).distinctBy { r -> r.ts }.sortedBy { r -> r.ts } } ?: emptyList()
        wear = read(fWear) { JSONArray(it).objects().mapNotNull(Worn::of).distinct().sortedBy { w -> w.day } } ?: emptyList()
        settings = read(fSet) { Settings.of(JSONObject(it)) } ?: Settings()
    }

    private fun <T> read(s: Slot, parse: (String) -> T): T? {
        if (!s.file.exists()) return null
        return try { parse(s.file.readText()) } catch (e: Exception) {
            s.file.renameTo(File(dir, s.name + ".bad"))   // never overwrite a file that could not be read
            null
        }
    }

    private fun write(s: Slot, text: () -> String) {
        if (s.next.getAndSet(text) != null) return   // a write is already waiting and will take this newer state
        io.execute { retry(s); s.next.getAndSet(null)?.let { put(s, it) } }
    }
    private fun put(s: Slot, text: () -> String) {
        val ok = try {
            val tmp = File(dir, s.name + ".tmp")
            FileOutputStream(tmp).use { o -> o.write(text().toByteArray()); o.fd.sync() }
            tmp.renameTo(s.file)
        } catch (e: Exception) { false }
        s.lost = if (ok) null else text; failed = slots.any { it.lost != null }
    }
    private fun retry(but: Slot?) { for (s in slots) if (s != but) s.lost?.let { if (s.next.get() == null) put(s, it) } }

    /** waits until everything is on disk (app going to the background); true = all of it is */
    fun flush(): Boolean { try { io.submit { retry(null) }.get(3, TimeUnit.SECONDS) } catch (e: Exception) { return false /* still writing: the thread goes on */ }; return !failed }

    private fun saveWatches() { val l = watches; write(fWatches) { JSONArray(l.map { it.json() }).toString() } }
    private fun saveLog() { val l = log; write(fLog) { JSONArray(l.map { it.json() }).toString() } }
    private fun saveWear() { val l = wear; write(fWear) { JSONArray(l.map { it.json() }).toString() } }
    fun set(f: (Settings) -> Settings) { settings = f(settings); val s = settings; write(fSet) { s.json().toString() } }

    // ---- watches ----
    fun watch(id: String?): Watch? = if (id == null) null else watches.find { it.id == id }

    /** adds or replaces; the records of a renamed watch follow */
    fun put(w: Watch) {
        val old = watch(w.id)
        watches = if (old == null) watches + w else watches.map { if (it.id == w.id) w else it }
        saveWatches()
        if (old != null && old.name != w.name && log.any { it.wid == w.id }) { log = log.map { if (it.wid == w.id) it.copy(watch = w.name) else it }; saveLog() }
    }
    /** removes the watch only: its records stay (under the name they were saved with), so do its wear days in the file */
    fun remove(id: String) { watches = watches.filter { it.id != id }; saveWatches() }
    /** back to where it was (undo) */
    fun restore(w: Watch, at: Int) { if (watch(w.id) == null) { watches = watches.toMutableList().apply { add(at.coerceIn(0, size), w) }; saveWatches() } }

    // ---- records ----
    fun recs(w: Watch): List<Rec> = log.filter { it.wid == w.id }
    /** the time stamp is the name of a record: adding one twice keeps one */
    fun add(r: Rec) { log = (log.filter { it.ts != r.ts } + r).sortedBy { it.ts }; saveLog() }
    fun update(ts: Long, f: (Rec) -> Rec) { log = log.map { if (it.ts == ts) f(it) else it }; saveLog() }
    fun updateAll(f: (Rec) -> Rec) { log = log.map(f); saveLog() }
    fun delete(ts: Set<Long>) { log = log.filter { it.ts !in ts }; saveLog(); set { s -> s.copy(queue = s.queue.filter { it.ts !in ts }) } }   // a deleted record is not sent later either
    fun clearLog() = delete(log.map { it.ts }.toSet())

    // ---- wear ----
    fun isWorn(d: Day, wid: String) = wear.any { it.day == d && it.wid == wid }
    fun toggleWear(d: Day, wid: String) { val e = Worn(d, wid); wear = if (e in wear) wear - e else (wear + e).sortedBy { it.day }; saveWear() }
    /** wear days noted by the notification buttons */
    fun addWear(l: List<Worn>) { val n = l.filter { e -> e !in wear && watch(e.wid) != null }.distinct(); if (n.isNotEmpty()) { wear = (wear + n).sortedBy { it.day }; saveWear() } }

    // ---- everything at once ----
    /** loads a backup in place of what is here; settings of this phone stay, except the clock correction */
    fun replace(b: Backup) {
        watches = b.watches; log = link(b.log, b.watches); b.wear?.let { wear = it }
        saveWatches(); saveLog(); saveWear()
        set { it.copy(cal = b.cal ?: it.cal, queue = emptyList()) }
    }
    /** adds what is missing here */
    private fun merge(b: Backup) {
        val ids = watches.map { it.id }.toSet(); watches = watches + b.watches.filter { it.id !in ids }
        val ts = log.map { it.ts }.toSet(); log = link((log + b.log.filter { it.ts !in ts }).sortedBy { it.ts }, watches)
        wear = (wear + (b.wear ?: emptyList())).distinct().sortedBy { it.day }
        saveWatches(); saveLog(); saveWear()
    }
    /**
     * Takes over the data of the first version of the app, an HTML page: [keys] = everything in its browser storage.
     * True once it is all on disk; only then is it not asked for again.
     */
    fun takeOld(keys: JSONObject): Boolean {
        fun list(k: String) = try { JSONArray(keys.str(k)) } catch (e: Exception) { null }
        val fresh = watches.isEmpty() && log.isEmpty()
        merge(Backup.of(list("tg-watches-v1"), list("tg-log-v1"), list("tg-wear-v1"), null, null))
        if (fresh) set { s -> s.copy(
            lang = keys.str("tg-lang").takeIf { c -> Lang.all.any { it.first == c } } ?: s.lang,
            seconds = keys.str("tg-dur").toIntOrNull()?.takeIf { it in Settings.LENGTHS } ?: s.seconds,
            cal = keys.str("tg-cal").toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(-60.0, 60.0) ?: s.cal,
            watch = keys.str("tg-cur-watch"), remind = keys.str("tg-remind") == "1", wearNote = keys.str("tg-wearnote") == "1",
            wearDays = keys.str("tg-wsper").toIntOrNull()?.takeIf { it in Settings.PERIODS } ?: s.wearDays,
            share = keys.str("tg-share") == "1") }
        set { s -> s.copy(device = s.device.ifEmpty { keys.str("tg-device") }) }   // what this phone sent stays its own and can be deleted
        if (!flush()) return false
        set { it.copy(moved = true) }
        return true
    }
    // the oldest records only carry the watch's name
    private fun link(l: List<Rec>, ws: List<Watch>) = l.map { r -> if (r.wid != null) r else ws.find { it.name == r.watch }?.let { r.copy(wid = it.id) } ?: r }
}

/** The backup file: {app: "watchnote", v: 1, at, watches, log, cal, wear}. */
class Backup(val at: Long?, val watches: List<Watch>, val log: List<Rec>, val wear: List<Worn>?, val cal: Double?) {
    companion object {
        fun write(s: Store, now: Long): String = JSONObject().put("app", "watchnote").put("v", 1).put("at", iso().format(java.util.Date(now)))
            .put("watches", JSONArray(s.watches.map { it.json() })).put("log", JSONArray(s.log.map { it.json() }))
            .put("cal", s.settings.cal.toString()).put("wear", JSONArray(s.wear.map { it.json() })).toString()

        /** null when the text is not a backup of this app; entries that are not usable are left out */
        fun read(text: String): Backup? {
            val o = try { JSONObject(text) } catch (e: Exception) { return null }
            if (o.str("app") != "watchnote" || o.opt("watches") !is JSONArray || o.opt("log") !is JSONArray) return null
            return of(o.optJSONArray("watches"), o.optJSONArray("log"), o.optJSONArray("wear"), o.opt("cal")?.toString()?.toDoubleOrNull(),
                try { iso().parse(o.str("at"))?.time } catch (e: Exception) { null })
        }
        fun of(watches: JSONArray?, log: JSONArray?, wear: JSONArray?, cal: Double?, at: Long?) = Backup(at,
            watches.objects().mapNotNull(Watch::of).distinctBy { it.id }, log.objects().mapNotNull(Rec::of).distinctBy { it.ts }.sortedBy { it.ts },
            wear?.objects()?.mapNotNull(Worn::of)?.distinct()?.sortedBy { it.day }, cal?.takeIf { it.isFinite() }?.coerceIn(-60.0, 60.0))

        private fun iso() = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    }
}

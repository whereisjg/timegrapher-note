package app.tgnote.timegrapher.logic

import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.num
import app.tgnote.timegrapher.core.objects
import app.tgnote.timegrapher.core.str
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Catalog
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Queued
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Store
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.modelName
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Beat rates the statistics are kept for (submit_reading in docs/supabase/schema.sql). */
private val BPH = listOf(14400, 18000, 19800, 21600, 25200, 28800, 36000)

/** Where a watch stands among others. [top…]: best x %; null without a value of this phone. */
class Rank(val label: String, val kind: Char, val flat: Boolean, val n: Int, val ready: Boolean, val topAmp: Int?, val topBe: Int?, val amp: Double?, val be: Double?) {
    val mine get() = topAmp != null || topBe != null
}
class BoardRow(val label: String, val flat: Boolean, val n: Int, val amp: Double?, val be: Double?)

/**
 * Anonymous movement statistics (Supabase). Off by default, and while it is off the app never talks to the server.
 * Sent: watch model (list id, or a typed name and its key), movement key, bph, lying or standing, rate, amplitude, beat
 * error and a random id of this phone. The table is closed; only the functions in docs/supabase/schema.sql can be called.
 */
class Share(private val store: Store, private val scope: CoroutineScope, private val post: (fn: String, body: String) -> String = ::http) {
    val on: Boolean get() = store.settings.share
    /** something of this phone may be on the server */
    val known: Boolean get() = store.settings.device.isNotEmpty()

    private fun device(): String = store.settings.device.ifEmpty { UUID.randomUUID().toString().also { d -> store.set { it.copy(device = d) } } }

    // ---- sending ----
    private fun reading(r: Rec): String? {
        if (r.moved || (r.snr ?: 0) < SNR_MIN) return null    // only clear measurements: noise can fake a good amplitude or beat error
        val w = store.watch(r.wid) ?: return null
        val bph = r.bph?.takeIf { it in BPH } ?: return null
        if (w.mov.split('|').getOrNull(1)?.toIntOrNull()?.let { it != bph } == true) return null   // not a reading of this movement
        val pos = Pos.of(r.pos) ?: return null
        // a value outside the server's ranges is left out rather than sinking the whole reading
        val amp = r.amp?.takeIf { it in 130.0..370.0 }?.roundToInt(); val be = r.be?.takeIf { it <= 10 }?.let(::r2); val rate = r.rate.takeIf { abs(it) <= 300 }?.let(::r2)
        if (rate == null && amp == null && be == null) return null
        val o = JSONObject().put("p_device", device()).put("p_movement", movKey(w).ifEmpty { "bph$bph" }).put("p_bph", bph).put("p_cls", cls(pos))
            .put("p_rate", rate ?: JSONObject.NULL).put("p_amp", amp ?: JSONObject.NULL).put("p_be", be ?: JSONObject.NULL)
        if (sharedModel(w)) { o.put("p_model", w.model); if (w.model.startsWith("u-")) o.put("p_label", w.label) }
        return o.toString()
    }
    private fun r2(v: Double) = Math.round(v * 100) / 100.0

    /** a record was saved: send it when sharing is on */
    fun offer(r: Rec) { if (on && enqueue(r)) flush() }
    /** a record was given another watch: what is still waiting is sent for that one */
    fun again(r: Rec) { store.set { s -> s.copy(queue = s.queue.filter { it.ts != r.ts }) }; offer(r) }
    private fun enqueue(r: Rec): Boolean {
        if (r.shared || store.settings.queue.any { it.ts == r.ts }) return false
        val b = reading(r) ?: return false
        store.set { it.copy(queue = (it.queue + Queued(r.ts, b)).takeLast(60)) }
        return true
    }

    private var job: Job? = null
    /** sends what is waiting; what the server did not take is tried again on a later start */
    fun flush() { if (on && job?.isActive != true) job = scope.launch { send() } }
    private suspend fun send() {
        while (on) {
            val q = store.settings.queue.firstOrNull() ?: return
            val ok = try { call("submit_reading", q.body).trim() == "true" } catch (e: Exception) { return }   // offline
            // Refused although the values passed the checks above: most likely the daily limit. Give up after five times.
            val done = ok || q.tries >= 4
            store.set { s -> s.copy(queue = if (done) s.queue.filter { it.ts != q.ts } else s.queue.map { if (it.ts == q.ts) it.copy(tries = it.tries + 1) else it }) }
            if (!done) return
            store.update(q.ts) { it.copy(shared = true) }; ranks.clear()
        }
    }

    /** turning it on sends the latest saved records once (the server accepts 30 a day per phone); returns how many */
    fun switch(to: Boolean): Int {
        store.set { it.copy(share = to, queue = if (to) it.queue else emptyList()) }
        if (!to) return 0
        val n = store.log.filter { !it.shared && reading(it) != null }.takeLast(25).count(::enqueue)
        flush()
        return n
    }

    /** deletes everything this phone sent; returns the number of readings, null when offline */
    suspend fun forget(): Int? = try {
        store.set { it.copy(queue = emptyList()) }
        val n = call("forget_device", JSONObject().put("p_device", device()).toString()).trim().toIntOrNull() ?: 0
        store.updateAll { if (it.shared) it.copy(shared = false) else it }; ranks.clear()
        n
    } catch (e: Exception) { null }

    // ---- reading ----
    private val ranks = HashMap<String, Pair<Long, JSONObject>>()   // answers of the last ten minutes
    private suspend fun group(model: Boolean, key: String, cls: String): JSONObject {
        val k = "$model $key $cls"; val now = System.currentTimeMillis()
        ranks[k]?.let { (t, o) -> if (now - t < 600_000) return o }
        val body = JSONObject().put(if (model) "p_model" else "p_movement", key).put("p_cls", cls).put("p_device", device())
        return JSONObject(call(if (model) "model_rank" else "movement_rank", body.toString())).also { ranks[k] = now to it }
    }

    /** model → movement → beat rate: the most specific group that already has five phones, else the most specific one. Throws when offline. */
    suspend fun rank(w: Watch, last: Rec): Rank? {
        val pos = Pos.of(last.pos) ?: return null
        val groups = buildList {
            if (sharedModel(w)) add(Triple('m', w.model, w.label))
            val mk = movKey(w)
            // readings are filed under the movement when there is one, so the beat-rate group holds this watch only without it
            if (mk.isNotEmpty()) add(Triple('v', mk, movLabel(mk))) else last.bph?.takeIf { it in BPH }?.let { add(Triple('b', "bph$it", movLabel("bph$it"))) }
        }
        var hit: Pair<Triple<Char, String, String>, JSONObject>? = null
        for (g in groups) { val o = group(g.first == 'm', g.second, cls(pos)); if (hit == null) hit = g to o; if (o.optBoolean("ready")) { hit = g to o; break } }
        val (g, o) = hit ?: return null
        val ready = o.optBoolean("ready")
        fun top(k: String) = o.num(k)?.let { max(1, 100 - it.roundToInt()) }
        // under five phones the server sends this phone's own values and order only
        return Rank(g.third, g.first, pos.flat, o.num("n")?.roundToInt() ?: 0, ready, top("better_amp"), top("better_be"), o.num(if (ready) "amp_p50" else "my_amp"), o.num(if (ready) "be_p50" else "my_be"))
    }

    /** groups with five phones or more. Throws when offline. */
    suspend fun board(): List<BoardRow> = JSONArray(call("movement_board", "{}")).objects().map { r ->
        val g = r.str("grp")
        BoardRow(if (r.str("kind") == "model") (if (g.startsWith("u-")) r.str("label") else Catalog.model(g)?.full ?: "").ifEmpty { g } else movLabel(g),
            r.str("cls") == "flat", r.num("n")?.roundToInt() ?: 0, r.num("amp_p50"), r.num("be_p50"))
    }

    private suspend fun call(fn: String, body: String): String = withContext(Dispatchers.IO) { post(fn, body) }

    companion object {
        private const val URL_ = "https://ujywgchxgcdzntxtrpkb.supabase.co/rest/v1/rpc/"
        private const val KEY = "sb_publishable_oDmHCyptwE7YuZEE_xCsvQ_HoW6Y9Ig"   // public by design: it opens the RPC functions only

        fun http(fn: String, body: String): String {
            val c = URL(URL_ + fn).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"; c.connectTimeout = 12_000; c.readTimeout = 12_000; c.doOutput = true
                c.setRequestProperty("apikey", KEY); c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
                if (c.responseCode !in 200..299) throw java.io.IOException("http ${c.responseCode}")
                return c.inputStream.use { it.readBytes().decodeToString() }
            } finally { c.disconnect() }
        }

        private fun cls(p: Pos) = if (p.flat) "flat" else "vert"
        private val Watch.label get() = modelName.trim().replace(Regex("\\s+"), " ")
        fun movKey(w: Watch): String = w.mov.split('|').takeIf { it.size == 3 && Regex("[a-z0-9]{2,24}").matches(it[0]) }?.get(0) ?: ""
        /** a list id as it is, a typed name only when it passes the checks the server makes */
        fun sharedModel(w: Watch) = if (w.model.startsWith("u-")) Catalog.labelOk(w.label) else Catalog.model(w.model) != null
        fun movLabel(key: String): String = if (key.startsWith("bph")) tx("{0} bph 전체(무브먼트 미선택)", key.drop(3).toIntOrNull()?.let(::intText) ?: key) else Catalog.movements.find { it.key == key }?.name ?: key
    }
}

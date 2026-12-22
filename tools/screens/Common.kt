package app.tgnote.timegrapher.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import app.tgnote.timegrapher.MainActivity
import app.tgnote.timegrapher.WatchNote
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.logic.Wav
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.Page
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAudioRecord

/** The app as it opens on a phone, with four made-up watches measured and worn over the last three months. */
abstract class OnPhone {
    @get:Rule val rule: ComposeTestRule = createEmptyComposeRule()
    val app get() = RuntimeEnvironment.getApplication() as WatchNote
    lateinit var act: MainActivity

    fun open(lang: String = Lang.ofPhone(), run: (ActivityScenario<MainActivity>, AppModel) -> Unit) {
        val dir = File(app.filesDir, "store"); seed(dir, lang == "ko"); File(dir, "settings.json").writeText("{\"lang\":\"$lang\"}")
        ActivityScenario.launch(MainActivity::class.java).use { s -> rule.waitForIdle(); s.onActivity { act = it }; settle(); run(s, app.model) }
    }
    fun ui(f: () -> Unit) { rule.runOnUiThread(f); settle() }
    fun settle() = repeat(3) { rule.mainClock.advanceTimeBy(600); rule.waitForIdle(); Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }
    fun until(what: String, sec: Int = 90, ok: () -> Boolean) {
        val end = System.nanoTime() + sec * 1_000_000_000L
        while (!ok()) { check(System.nanoTime() < end) { "waited in vain: $what" }; shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        settle()
    }
    fun show(m: AppModel, p: Page) { ui { m.pages.clear() }; ui { m.open(p) } }

    /** everything on the screen, sheets and dialogs too */
    fun shot(name: String) = rule.runOnUiThread {
        val v = act.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val g = Class.forName("android.view.WindowManagerGlobal"); @Suppress("UNCHECKED_CAST") val views = g.getDeclaredField("mViews").apply { isAccessible = true }.get(g.getMethod("getInstance").invoke(null)) as List<View>
        for (w in views) if (w.isShown) { val at = IntArray(2); w.getLocationOnScreen(at); c.save(); c.translate(at[0].toFloat(), at[1].toFloat()); w.draw(c); c.restore() }
        File(System.getProperty("screens.out")!!).apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** what the microphone hears, in pieces of 100 ms, each after [nap] milliseconds */
    @Volatile var nap = 100L
    fun hear(x: ShortArray) { var p = 0; ShadowAudioRecord.setSourceProvider { object : ShadowAudioRecord.AudioRecordSource { override fun readInShortArray(d: ShortArray, off: Int, n: Int, block: Boolean): Int { Thread.sleep(nap); for (i in 0 until n) d[off + i] = x[p++ % x.size]; return n } } } }
}

/** a watch at 28,800 bph, [rate] s/d fast, amplitude 300° at a lift angle of 52°, beat error 0; or the recording in the variable WAV */
fun watch(sec: Int, rate: Double = 4.0): ShortArray {
    System.getenv("WAV")?.let { f -> return Wav.read(File(f).readBytes(), sec)!!.x.let { x -> ShortArray(x.size) { (x[it] * 32768).toInt().coerceIn(-32768, 32767).toShort() } } }
    val sr = 48000; val x = DoubleArray(sec * sr); val rnd = Random(1); val beat = 0.125 / (1 + rate / 86400); val lift = 2 * 0.125 / PI * kotlin.math.asin(52.0 / 600)
    var t = 0.1; while (t < sec - 0.1) { for ((at, a) in listOf(-lift to 0.1, -lift * 0.42 to 0.16, 0.0 to 0.5)) { val s = (t + at) * sr; for (i in 0 until 400) { val k = s.toInt() + 1 + i; val u = (k - s) / sr; if (k < x.size) x[k] += a * exp(-u * 2500) * sin(2 * PI * 6200 * u) } }; t += beat }
    return ShortArray(x.size) { ((x[it] + (rnd.nextDouble() - 0.5) * 0.002) * 32767).toInt().coerceIn(-32768, 32767).toShort() }
}

fun seed(dir: File, ko: Boolean) {
    val now = System.currentTimeMillis(); val today = Day.of(now); val r = Random(7); val day = 86_400_000L; fun two(v: Double, d: Int) = "%.${d}f".format(java.util.Locale.US, v).toDouble()
    class W(val id: String, val ko: String, val en: String, val dial: String, val bph: Int, val la: Int, val mov: String, val brand: String, val model: String, val rate: Double, val amp: Double, val be: Double, val bought: Int)
    val ws = listOf(W("t", "튜더 블랙베이 58", "Tudor Black Bay 58", "black", 28800, 52, "mt54|28800|", "Tudor", "tudor-black-bay-58", 2.4, 316.0, 0.19, 660), W("o", "오메가 씨마스터 300M", "Omega Seamaster 300M", "blue", 25200, 38, "coax|25200|38", "Omega", "omega-seamaster-300m", 1.6, 298.0, 0.06, 925),
        W("h", "해밀턴 카키필드 36mm", "Hamilton Khaki Field 36 mm", "ivory", 21600, 50, "eta2801|21600|50", "Hamilton", "", 5.1, 284.0, 0.3, 764), W("g", "시티즌 프로마스터", "Citizen Promaster", "green", 21600, 52, "miyota8|21600|", "Citizen", "", 14.8, 254.0, 0.22, 1900))
    fun name(w: W) = if (ko) w.ko else w.en
    val watches = JSONArray(ws.map { w -> val d = today.plus(-w.bought).iso; JSONObject().put("id", w.id).put("name", name(w)).put("dial", w.dial).put("bph", "${w.bph}").put("la", w.la).put("mov", w.mov).put("brand", w.brand).put("model", w.model).put("bought", d).put("stamp", d).put("svcYears", 5) })
    val log = ws.flatMap { w -> (1..14).map { i -> val p = Pos.entries[if (i % 3 != 0) 0 else r.nextInt(Pos.entries.size)]; val up = p.ordinal < 2
        JSONObject().put("ts", now - day * (14 - i) * 6 - r.nextLong(day / 2) - 3_600_000).put("wid", w.id).put("watch", name(w)).put("pos", p.key).put("rate", two(w.rate + r.nextDouble(-0.9, 0.9) - (if (up) 0 else 3), 3)).put("rateErr", two(r.nextDouble(0.05, 0.2), 3))
            .put("amp", two(w.amp + r.nextDouble(-6.0, 6.0) - (if (up) 0 else 32), 1)).put("be", two(w.be + r.nextDouble(-0.03, 0.03), 3)).put("bph", w.bph).put("snr", r.nextInt(120, 300)) } }.sortedBy { it.getLong("ts") }
    val wear = (1..88).filter { it % 9 != 4 }.map { i -> JSONObject().put("d", today.plus(-i).iso).put("wid", ws[if (i > 40) r.nextInt(4) else listOf(0, 0, 0, 1, 1, 2)[r.nextInt(6)]].id) }.reversed()
    dir.mkdirs(); File(dir, "watches.json").writeText("$watches"); File(dir, "log.json").writeText("${JSONArray(log)}"); File(dir, "wear.json").writeText("${JSONArray(wear)}")
}

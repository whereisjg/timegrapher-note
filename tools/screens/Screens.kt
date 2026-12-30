package app.tgnote.timegrapher.screens

import android.Manifest
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.Page
import app.tgnote.timegrapher.ui.Session
import app.tgnote.timegrapher.ui.Shop
import app.tgnote.timegrapher.ui.Tab
import app.tgnote.timegrapher.core.rateText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tgnote.timegrapher.data.Pos
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** every screen as a picture: folded and unfolded, on its side, dark, with large letters */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screens : OnPhone() {
    private fun all(tag: String) = open { _, m ->
        for (t in Tab.entries) { ui { m.tab = t }; shot("${tag}_${t.ordinal + 1}_${t.name.lowercase()}") }
        for ((n, p) in listOf("watch" to Page.OfWatch(m.watches[1].id), "form" to Page.Form(m.watches[2].id), "new" to Page.Form(null), "help" to Page.Help, "stats" to Page.Stats, "month" to Page.Month, "pro" to Page.Pro, "about" to Page.About)) { show(m, p); shot("${tag}_6_$n") }
    }
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w360dp-h800dp-xhdpi") fun folded() = all("folded")
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w720dp-h830dp-xhdpi") fun unfolded() = all("unfolded")
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w872dp-h658dp-land-xhdpi") fun wide() = all("wide")
    /** a measured result on the unfolded phone, and its picture to share */
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w872dp-h658dp-land-xhdpi") fun result() = open { _, m ->
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO); hear(watch(64)); nap = 10; ui { m.measure() }; until("a result") { m.session!!.phase == Session.Phase.DONE }; shot("result_1")
        rule.onNodeWithText("결과 이미지").performClick(); settle(); shot("result_2_picture")
    }
    /** choosing the model and the movement of a new watch */
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w360dp-h800dp-xhdpi") fun lists() = open { _, m ->
        fun type(s: String) { rule.onAllNodes(hasSetTextAction()).onLast().performTextInput(s); settle() }
        show(m, Page.Form(null)); rule.onNodeWithText("모름").performScrollTo().performClick(); settle(); shot("lists_1_movements"); type("파텍"); shot("lists_2_found"); rule.onNodeWithText("파텍 필립 240").performClick(); settle(); shot("lists_3_form")
        rule.onNodeWithText("브랜드나 모델로 찾기").performScrollTo().performClick(); settle(); shot("lists_4_models"); type("로얄오크"); shot("lists_5_found"); rule.onNodeWithText("Royal Oak Jumbo (16202)").performClick(); settle(); shot("lists_6_form")
        // to a model with several movements: the old beat rate goes, the Co-Axial lift angle comes, also when none is chosen
        rule.onAllNodesWithText("Audemars Piguet Royal Oak Jumbo (16202)").onFirst().performScrollTo().performClick(); settle(); type("씨마스터"); rule.onNodeWithText("Seamaster Diver 300M").performScrollTo().performClick(); settle(); shot("lists_7_several")
        rule.onAllNodesWithText("저장").onFirst().performClick(); settle(); m.watches.last().let { assertEquals("omega-seamaster-300m", it.model); assertEquals(listOf("", null, 38.0), listOf(it.mov, it.bph, it.la)) }
    }
    /** a watch whose pin knocks on the fork: 3.5 % fast and uneven, a second sound between the ticks */
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w360dp-h800dp-xhdpi") fun knocking() = open { _, m ->
        val r = java.util.Random(3); val x = ShortArray(64 * 48000) { (r.nextGaussian() * 30).toInt().toShort() }; var t = 0.1; val p = 3600.0 / m.watches[0].bph!! / 1.035
        fun put(at: Double, a: Double) { val i = (at * 48000).toInt(); for (k in 0 until 400) x[i + k] = (x[i + k] + a * kotlin.math.exp(-k / 60.0) * kotlin.math.sin(k * 0.8)).toInt().toShort() }
        while (t < 63) { put(t, 9000.0); put(t + 0.48 * p, 4000.0 + 5000 * r.nextDouble()); t += p * (0.98 + 0.04 * r.nextDouble()) }
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO); hear(x); nap = 10; ui { m.measure() }; until("an end") { m.session!!.phase in setOf(Session.Phase.DONE, Session.Phase.FAILED) }; shot("knocking"); assertEquals(true, m.session!!.knocking)
    }
    /** a saved record given to another watch */
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w360dp-h800dp-xhdpi") fun record() = open { _, m ->
        val r = m.log.first { it.wid != null }; val w = m.watches.first { it.id != r.wid }
        ui { m.tab = Tab.LOG }; rule.onAllNodes(hasText(rateText(r.rate), substring = true)).onFirst().performClick(); settle(); shot("record_1"); rule.onNodeWithText("시계 바꾸기").performClick(); settle(); shot("record_2_watches")
        rule.onAllNodes(hasText(w.name, substring = true) and hasClickAction()).onLast().performClick(); settle(); shot("record_3_done"); assertEquals(w.id, m.store.log.first { it.ts == r.ts }.wid)
        val p = Pos.entries.first { it.key != r.pos }; ui { m.store.update(r.ts) { it.copy(pos = p.key) } }   // corrected in between: undo leaves it
        rule.onNodeWithText("되돌리기").performClick(); settle(); assertEquals(r.copy(pos = p.key), m.store.log.first { it.ts == r.ts })
    }
    /** without pro: two watches with all their records, the others are kept; the way into the monthly report leads to pro. And how often to be reminded */
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w360dp-h800dp-xhdpi") fun free() = open { _, m ->
        ui { m.measureNote(2) }; ui { m.tab = Tab.MORE }; rule.onNodeWithText("측정 시기에 알림 받기").performScrollTo().performClick(); settle(); shot("free_0_weeks"); rule.onAllNodesWithText("꺼짐").onLast().performClick(); settle(); assertEquals(0, m.store.settings.measureWeeks)
        ui { m.play(Shop()) }; assertEquals(m.store.log.count { r -> m.store.watches.drop(2).none { it.id == r.wid } }, m.log.size); assertEquals(m.store.log.size - m.log.size, m.lockedRecords)
        ui { m.tab = Tab.LIBRARY }; shot("free_1_library"); assertEquals(2, m.watches.size); assertEquals(m.store.watches.size - 2, m.hidden); ui { m.addWatch() }; assertEquals(Page.Pro, m.pages.last()); ui { m.back() }
        ui { m.tab = Tab.LOG }; shot("free_1_log"); rule.onNodeWithText("월간 리포트").performClick(); settle(); shot("free_2_pro"); assertEquals(Page.Pro, m.pages.last())
        ui { m.pages.clear(); m.store.watches.drop(1).forEach { m.store.remove(it.id) }; m.tab = Tab.LIBRARY }; shot("free_3_one"); ui { m.addWatch() }; assertEquals(Page.Form(null), m.pages.last())   // the second one is free
    }
    @Test @Config(sdk = [35], qualifiers = "en-rUS-w800dp-h360dp-land-xhdpi") fun side() = all("side_en")
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h740dp-night-xhdpi") fun dark() = all("dark_de")
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w412dp-h915dp-xhdpi", fontScale = 2f) fun large() = all("large")
}

/** the app opens, with all its screens, on every Android it is offered to */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Versions : OnPhone() {
    private fun go() = open { _, m -> for (t in Tab.entries) ui { m.tab = t }; for (p in listOf(Page.OfWatch(m.watches[1].id), Page.Form(null), Page.Help, Page.Stats, Page.Month, Page.Pro, Page.About)) show(m, p) }
    @Test @Config(sdk = [24, 26, 28, 29, 30, 31, 33, 34, 35, 36], qualifiers = "w360dp-h640dp-xhdpi") fun opens() = go()
}

/** LANGS=ko,en,…: the six pictures for Google Play (1080 × 2160) */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w432dp-h864dp-400dpi")
class Store(private val lang: String) : OnPhone() {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun langs() = (System.getenv("LANGS") ?: "ko").split(",").map { arrayOf(it) } }

    @Test fun pictures() = open(lang) { _, m ->
        fun pic(n: String) = shot("store_${lang}_$n")
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO); ui { m.toggleWear(m.today, m.watches[0]) }; pic("1_measure_start")
        hear(watch(64)); nap = 15; rule.mainClock.autoAdvance = false; ui { m.measure() }; val s = m.session!!
        until("40 s") { s.sec > 40 }; pic("2_measuring"); until("a result") { s.phase == Session.Phase.DONE }; pic("3_result"); ui { s.save(); m.leaveSession() }; rule.mainClock.autoAdvance = true
        ui { m.snack = null; m.tab = Tab.LIBRARY }; pic("4_library"); show(m, Page.OfWatch(m.watches[0].id)); pic("5_watch"); ui { m.pages.clear(); m.tab = Tab.WEAR }; pic("6_wear")
    }
}

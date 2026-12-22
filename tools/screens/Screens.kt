package app.tgnote.timegrapher.screens

import android.Manifest
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.Page
import app.tgnote.timegrapher.ui.Session
import app.tgnote.timegrapher.ui.Tab
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
        for ((n, p) in listOf("watch" to Page.OfWatch(m.watches[1].id), "form" to Page.Form(m.watches[2].id), "new" to Page.Form(null), "help" to Page.Help, "stats" to Page.Stats, "pro" to Page.Pro, "about" to Page.About)) { show(m, p); shot("${tag}_6_$n") }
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
    }
    @Test @Config(sdk = [35], qualifiers = "en-rUS-w800dp-h360dp-land-xhdpi") fun side() = all("side_en")
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h740dp-night-xhdpi") fun dark() = all("dark_de")
    @Test @Config(sdk = [35], qualifiers = "ko-rKR-w412dp-h915dp-xhdpi", fontScale = 2f) fun large() = all("large")
}

/** the app opens, with all its screens, on every Android it is offered to */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Versions : OnPhone() {
    private fun go() = open { _, m -> for (t in Tab.entries) ui { m.tab = t }; for (p in listOf(Page.OfWatch(m.watches[1].id), Page.Form(null), Page.Help, Page.Stats, Page.Pro, Page.About)) show(m, p) }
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

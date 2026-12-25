package app.tgnote.timegrapher.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import app.tgnote.timegrapher.BootReceiver
import app.tgnote.timegrapher.ReminderReceiver
import app.tgnote.timegrapher.WearReceiver
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.Page
import app.tgnote.timegrapher.ui.Session
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager

/** what the app asks of Android: permissions, the microphone, alarms, notifications, files, sharing */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-rKR-w412dp-h915dp-xhdpi")
class Flow : OnPhone() {
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notes get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
    private fun time(a: ShadowAlarmManager.ScheduledAlarm) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(a.triggerAtMs))
    private fun times(end: String) = alarms.map(::time).filter { it.endsWith(end) }.sorted()
    private fun sent(end: String) = shadowOf(alarms.first { time(it).endsWith(end) }.operation).savedIntent
    private fun AppModel.said() = snack?.text ?: ""
    private fun pause() = Thread.sleep(1050)   // longer than a double tap

    /** the windows the app opened since the last look (Robolectric notes some in two lists); permission questions are not one */
    private fun opened(): List<Intent> { fun List<Intent>.real() = filter { it.action?.endsWith("REQUEST_PERMISSIONS") != true }
        val a = generateSequence { shadowOf(act).nextStartedActivityForResult?.intent }.toList(); val b = generateSequence { shadowOf(app).nextStartedActivity }.toList(); return a.real().ifEmpty { b.real() } }
    private fun reply(i: Intent, u: String?) { rule.runOnUiThread { shadowOf(act).receiveResult(i, if (u == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, u?.let { Intent().setData(Uri.parse(it)) }); app.phone.resumed() }; settle() }
    private fun file(u: String) = ByteArrayOutputStream().also { shadowOf(app.contentResolver).registerOutputStream(Uri.parse(u), it) }
    private fun answer(p: String, ok: Boolean) {
        val r = shadowOf(act).lastRequestedPermission!!; assertEquals(p, r.requestedPermissions[0]); if (ok) shadowOf(app).grantPermissions(p)
        Activity::class.java.getDeclaredField("mHasCurrentPermissionsRequest").apply { isAccessible = true }.setBoolean(act, false)
        rule.runOnUiThread { act.onRequestPermissionsResult(r.requestCode, arrayOf(p), intArrayOf(if (ok) 0 else -1)); app.phone.resumed() }; settle()
    }
    private val awake get() = act.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    @Test fun microphoneRefused() = open { _, m ->
        ui { m.measure() }; answer(Manifest.permission.RECORD_AUDIO, false); assertTrue(m.pages.isEmpty())
        ui { m.snack!!.run() }; assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened().single().action)
    }

    @Test fun measure() = open { _, m ->
        hear(watch(64)); rule.mainClock.autoAdvance = false; ui { m.measure(); m.measure() }; answer(Manifest.permission.RECORD_AUDIO, true)
        val s = m.session!!; assertEquals(Page.Measuring, m.pages.last()); assertTrue(awake); nap = 5
        until("a result") { s.phase == Session.Phase.DONE || s.phase == Session.Phase.FAILED }; val r = s.reading!!; println("${r.rate} ± ${r.r.rateErr} s/d, ${r.r.amp}°, ${r.r.beatErr} ms, SNR ${r.r.snr}"); assertFalse(awake)
        if (System.getenv("WAV") == null) { assertEquals(4.0, r.rate, 0.1); assertEquals(300.0, r.r.amp!!, 5.0); assertEquals(0.0, r.r.beatErr!!, 0.1) }
        opened(); ui { m.saveWav(s) }; val o = file("content://t/a.wav"); reply(opened().single(), "content://t/a.wav"); until("the recording") { m.snack != null }; assertTrue(o.size() > 48000 * 2 * 55)
        val n = m.store.log.size; ui { s.save(); m.leaveSession() }; assertEquals(n + 1, m.store.log.size); assertTrue(m.pages.isEmpty())
    }

    @Test fun leaveWhileMeasuring() = open { sc, m ->
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO); hear(ShortArray(48000) { ((it * 7919) % 41 - 20).toShort() }); rule.mainClock.autoAdvance = false; ui { m.measure() }; val s = m.session!!; until("a second") { s.live!!.len > 48000 }
        sc.moveToState(Lifecycle.State.CREATED); settle(); assertEquals(Session.Phase.FAILED, s.phase); assertFalse(awake); sc.moveToState(Lifecycle.State.RESUMED); settle(); rule.onNodeWithText(s.message, substring = true).assertExists()
    }

    @Test fun remindersAndLunch() = open { _, m ->
        ui { m.remind(true) }; answer(Manifest.permission.POST_NOTIFICATIONS, false); assertFalse(m.store.settings.remind); assertTrue(m.said().isNotEmpty())
        pause(); ui { m.remind(true); m.remind(true) }; answer(Manifest.permission.POST_NOTIFICATIONS, true); assertTrue(times("10:00").isNotEmpty()); ui { m.wearNote(true) }; assertEquals(1, times("12:30").size)
        val before = times(""); alarms.toList().forEach { a -> app.getSystemService(AlarmManager::class.java).cancel(a.operation!!) }; assertEquals(0, alarms.size); BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)); assertEquals(before, times(""))
        ReminderReceiver().onReceive(app, sent("10:00")); println(notes.last().extras.getCharSequence("android.text")); assertEquals(1, notes.size)
        WearReceiver().onReceive(app, sent("12:30")); val q = notes.last { it.channelId == "wear" }; println("${q.extras.getCharSequence("android.title")}: ${q.actions.map { it.title }}")
        val pick = shadowOf(q.actions[1].actionIntent).savedIntent; WearReceiver().onReceive(app, pick); ui { m.tick() }; assertTrue(m.store.wear.any { it.day == m.today && it.wid == pick.getStringExtra("wid") })
        ui { m.wearNote(false); m.remind(false) }; assertEquals(0, alarms.size)
        ui { m.measureNote(1) }; assertTrue(times("10:00").size in 1..4); ReminderReceiver().onReceive(app, sent("10:00")); notes.single { it.channelId == "measure" }.let { println(it.extras.getCharSequence("android.text")) }
        ui { m.store.clearLog(); m.hide() }; assertEquals("nothing measured, nothing to remind of", 0, alarms.size); ui { m.measureNote(0) }; assertEquals(0, alarms.size)
    }

    @Test fun backup() = open { _, m ->
        ui { m.saveBackup(); m.saveBackup() }; val o = file("content://t/b.json"); reply(opened().single(), "content://t/b.json"); until("the backup") { m.snack != null }
        JSONObject(o.toString("UTF-8")).let { assertEquals(m.watches.size, it.getJSONArray("watches").length()); assertEquals(m.store.log.size, it.getJSONArray("log").length()) }
        m.snack = null; pause(); ui { m.saveBackup() }; reply(opened().single(), null); assertNull("a cancelled save says nothing", m.snack)
        pause(); ui { m.saveBackup() }; shadowOf(app.contentResolver).registerOutputStream(Uri.parse("content://t/c.json"), object : OutputStream() { override fun write(b: Int) = throw IOException("full") }); reply(opened().single(), "content://t/c.json"); until("a word on the full disk") { m.snack != null }; println(m.said())
    }

    @Test fun shareAndTurn() = open { sc, m ->
        ui { m.shareImage(ImageBitmap(40, 50), System.currentTimeMillis()) }; var i: Intent? = null; until("the share window") { i = i ?: opened().firstOrNull(); i != null }; @Suppress("DEPRECATION") val send = i!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!; assertEquals("image/png", send.type)
        ui { m.open(Page.Form(m.watches[0].id)) }; sc.recreate(); settle(); sc.onActivity { act = it }; rule.onNodeWithText("시계 편집").assertExists()
    }
}

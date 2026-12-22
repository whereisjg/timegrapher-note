package app.tgnote.timegrapher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import app.tgnote.timegrapher.core.num
import app.tgnote.timegrapher.core.str
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.logic.Sound
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.Host
import app.tgnote.timegrapher.ui.Shop
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.floor
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The phone as the app uses it. One for the whole process; [act] is the window that is open and starts everything that shows one. */
class Phone(private val app: Application, private val scope: CoroutineScope) : Host {
    private var act: MainActivity? = null
    private var model: AppModel? = null
    private var billing: Billing? = null
    private val recorder = Recorder(app)
    private val main = Handler(Looper.getMainLooper())

    fun attach(a: MainActivity, m: AppModel) {
        act = a; model = m; if (recorder.on) stayOn(true)
        if (billing == null) billing = Billing(app) { note, code -> main.post { m.play(shop()); if (note != null) m.say(tx(note, code)) } }
        m.play(shop())
    }
    fun detach(a: MainActivity) { if (act === a) act = null }
    fun resumed() { opened = 0; billing?.refresh() }

    override val version: String get() = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    override fun text(asset: String): String = app.assets.open(asset).use { it.readBytes().decodeToString() }
    private fun has(p: String) = app.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private var opened = 0L
    /** the second of two quick taps, which would open the same window once more */
    private fun twice(): Boolean { val t = System.nanoTime(); return (t - opened < 1_000_000_000L).also { if (!it) opened = t } }
    private fun show(i: Intent): Boolean { val a = act ?: return false; if (twice()) return true; return try { a.startActivity(i); true } catch (e: Exception) { opened = 0; false } }
    override fun open(url: String) { show(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    override fun openSettings(notifications: Boolean) {
        if (notifications && Build.VERSION.SDK_INT >= 26 && show(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName))) return
        show(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))
    }

    // ---- permissions ----
    private var answer: ((Boolean) -> Unit)? = null
    private fun ask(p: String, done: (Boolean) -> Unit) { if (has(p)) done(true) else act?.let { if (!twice()) { answer = done; it.permission.launch(p) } } }
    fun answered(ok: Boolean) { val f = answer; answer = null; f?.invoke(ok) }

    // ---- microphone ----
    override fun askMic(done: (Boolean) -> Unit) = ask(Manifest.permission.RECORD_AUDIO, done)
    override fun startMic(pcm: (ShortArray, Int) -> Unit): Int = recorder.start(pcm).also { if (it > 0) stayOn(true) }
    override fun stopMic() { recorder.stop(); stayOn(false) }
    private fun stayOn(on: Boolean) { val w = act?.window ?: return; if (on) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    // ---- notifications ----
    override val notifications: Boolean get() = (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)) && app.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false
    override fun askNotifications(done: (Boolean) -> Unit) = if (notifications || Build.VERSION.SDK_INT < 33) done(notifications) else ask(Manifest.permission.POST_NOTIFICATIONS) { done(notifications) }
    override fun testNotification(title: String, text: String) = app.sendBroadcast(Intent(app, ReminderReceiver::class.java).putExtra("id", 1).putExtra("title", title).putExtra("body", text))
    override fun setReminders(json: String) = Reminders.save(app, json)
    override fun setWearPlan(json: String) = WearNote.save(app, json)
    override fun takeWear(): String = WearNote.take(app)

    // ---- choosing and saving files ----
    private var came: ((Uri) -> Unit)? = null
    private fun choose(i: Intent, then: (Uri) -> Unit) { val a = act ?: return; if (twice()) return; came = then; try { a.chosen.launch(i) } catch (e: Exception) { came = null } }
    fun chosen(ok: Boolean, uri: Uri?) { val f = came; came = null; if (ok && uri != null) f?.invoke(uri) }
    private fun files(mime: String) = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
    private fun <T> work(run: () -> T?, done: (T?) -> Unit) { scope.launch { done(withContext(Dispatchers.IO) { try { run() } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } }) } }

    override fun pickSound(picked: (read: () -> Sound?) -> Unit) {
        choose(Intent.createChooser(files("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*")), app.getString(R.string.pick_audio))) { u -> picked { SoundFile.read(app, u) } }
    }
    // every file is offered: phones label .json files differently
    override fun pickText(done: (String?) -> Unit) { choose(files("*/*")) { u -> work({ app.contentResolver.openInputStream(u)?.use { it.readAtMost(64 shl 20).decodeToString() } }, done) } }

    private var write: ((OutputStream) -> Unit)? = null; private var written: (Boolean) -> Unit = {}
    override fun save(name: String, mime: String, write: (OutputStream) -> Unit, done: (Boolean) -> Unit) {
        val a = act ?: return; if (twice()) return; this.write = write; written = done
        try { a.document.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name)) } catch (e: Exception) { this.write = null; done(false) }
    }
    fun placed(uri: Uri?) {
        val w = write; val done = written; write = null; if (uri == null) return
        if (w == null) {   // the app was restarted while the choice was open: nothing to write any more, so remove the empty file
            work({ DocumentsContract.deleteDocument(app.contentResolver, uri) }) { model?.say(tx("저장하지 못했습니다. 다시 시도해 주세요.")) }; return
        }
        // "wt": saving over an existing file must cut it first, or the old tail stays behind and breaks a backup
        work({ app.contentResolver.openOutputStream(uri, "wt")!!.use { o -> o.buffered().also(w).flush() }; true }) { done(it == true) }
    }

    override fun sharePng(name: String, img: ImageBitmap) = work({
        val dir = File(app.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
        FileProvider.getUriForFile(app, app.packageName + ".files", File(dir, name).apply { writeBytes(encode(img, true)) })
    }) { u ->
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { if (u != null) clipData = android.content.ClipData.newRawUri(null, u) }
        if (u == null || !show(Intent.createChooser(i, null))) model?.say(tx("공유하지 못했습니다. '저장'으로 이미지를 저장한 뒤 보내 주세요."))
    }

    // ---- photos ----
    override fun pickPhoto(camera: Boolean, done: (ImageBitmap?) -> Unit) { if (!twice() && (!camera || !shoot(done))) gallery(done) }
    private var photo: ((ImageBitmap?) -> Unit)? = null
    private fun gallery(done: (ImageBitmap?) -> Unit) { val a = act ?: return; photo = done; try { a.pickPhoto() } catch (e: Exception) { photo = null; done(null) } }
    fun photo(uri: Uri?) { val f = photo; photo = null; if (f != null && uri != null) work({ picture(uri) }, f) }

    /** opens the camera; the photo stays in the gallery (Pictures/WatchNote), on Android 9 and older only in the app. False = no camera app */
    private fun shoot(done: (ImageBitmap?) -> Unit): Boolean {
        val a = act ?: return true; val r = app.contentResolver; val keep = Build.VERSION.SDK_INT >= 29
        val uri = try {
            if (keep) r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "watchnote_${System.currentTimeMillis()}.jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/WatchNote") })
            else FileProvider.getUriForFile(app, app.packageName + ".files", File(File(app.cacheDir, "shared").apply { mkdirs() }, "camera.jpg").apply { delete() })
        } catch (e: Exception) { null } ?: return false
        fun drop() { if (keep) try { r.delete(uri, null, null) } catch (e: Exception) { /* an empty entry is all that stays */ } }
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        shot = { ok -> if (ok) work({ picture(uri) }, done) else drop() }
        return try { a.camera.launch(i); true } catch (e: Exception) { shot = null; drop(); false }
    }
    private var shot: ((Boolean) -> Unit)? = null
    fun shot(result: Int) { val f = shot; shot = null; f?.invoke(result == Activity.RESULT_OK) }

    /** the picture upright, its longer side at most [side] pixels */
    private fun picture(uri: Uri, side: Int = 2400): ImageBitmap? {
        val r = app.contentResolver
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(r, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = side.toFloat() / max(info.size.width, info.size.height)
            if (k < 1) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
        }.asImageBitmap()
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val b = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 1; while (max(o.outWidth, o.outHeight) / inSampleSize > side) inSampleSize *= 2 }) } ?: return null
        val turn = try { r.openInputStream(uri)?.use { when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f } } ?: 0f } catch (e: Exception) { 0f }
        return (if (turn == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn) }, true)).asImageBitmap()
    }
    override fun encode(img: ImageBitmap, png: Boolean): ByteArray = ByteArrayOutputStream().also { img.asAndroidBitmap().compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()

    // ---- subscription ----
    override fun buy(plan: String) { val a = act ?: return; if (!twice()) billing?.buyPlan(a, plan) }
    override fun manage() = open("https://play.google.com/store/account/subscriptions?sku=${Billing.PRODUCT_ID}&package=${app.packageName}")
    private fun shop(): Shop {
        val b = billing ?: return Shop(); val o = try { JSONObject(b.prices()) } catch (e: Exception) { JSONObject() }
        val m = o.num("monthlyMicros") ?: 0.0; val y = o.num("yearlyMicros") ?: 0.0
        val per = if (y > 0) try { val c = Currency.getInstance(o.str("currency")); NumberFormat.getCurrencyInstance().run { currency = c; minimumFractionDigits = c.defaultFractionDigits; maximumFractionDigits = c.defaultFractionDigits; format(y / 12e6) } } catch (e: Exception) { "" } else ""
        return Shop(b.isPro, b.subscribed(), o.str("monthly"), o.str("yearly"), per, if (m > 0 && y > 0) floor((1 - y / (12 * m)) * 100).toInt().coerceAtLeast(0) else 0, o.num("trial")?.toInt() ?: 0)
    }

    // ---- the first version of the app ----
    /** Its data is in the browser storage of a page at this address; a page of our own at the same address may read it. */
    @SuppressLint("SetJavaScriptEnabled")
    override fun readOld(done: (JSONObject?) -> Unit) {
        var web: WebView? = null; var over = false
        fun end(o: JSONObject?) { if (over) return; over = true; main.post { web?.destroy() }; done(o) }
        try {
            web = WebView(app).apply {
                settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = WebResourceResponse("text/html", "utf-8", OLD_READER.byteInputStream())
                    @RequiresApi(26) override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { end(null); return true }   // the phone ran short of memory; unanswered, it would take the app down too
                }
                addJavascriptInterface(object { @JavascriptInterface fun put(s: String) { val o = try { JSONObject(s) } catch (e: Exception) { null }; main.post { end(o) } } }, "OLD")
                loadUrl("https://appassets.androidplatform.net/index.html")
            }
            fun count(sec: Int) { if (sec == 0) end(null) else if (!over) main.postDelayed({ count(sec - 1) }, 1000) }
            count(12)   // second by second: while a slow phone is still busy starting the browser component, none of them passes
        } catch (e: Exception) { end(null) }   // no usable browser component just now (it may be updating)
    }

    companion object {
        private const val OLD_READER = "<!doctype html><script>var o={},i,k;try{for(i=0;i<localStorage.length;i++){k=localStorage.key(i);if(k.indexOf('tg-')===0)o[k]=localStorage.getItem(k)}k=JSON.stringify(o)}catch(e){k=''}OLD.put(k)</script>"
        fun hasOld(app: Application): Boolean = listOf("app_webview/Default/Local Storage", "app_webview/Local Storage").any { File(app.dataDir, it).exists() }
    }
}

fun java.io.InputStream.readAtMost(n: Int): ByteArray {
    val o = ByteArrayOutputStream(); val b = ByteArray(1 shl 16)
    while (o.size() < n) { val k = read(b, 0, minOf(b.size, n - o.size())); if (k < 0) break; o.write(b, 0, k) }
    return o.toByteArray()
}

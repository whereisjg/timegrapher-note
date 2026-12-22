package app.tgnote.timegrapher

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.ui.App
import app.tgnote.timegrapher.ui.AppTheme

/** The window. Everything that must survive it lives in [WatchNote]. */
class MainActivity : ComponentActivity() {
    private val app get() = application as WatchNote
    val permission = registerForActivityResult(RequestPermission()) { app.phone.answered(it) }
    val chosen = registerForActivityResult(StartActivityForResult()) { app.phone.chosen(it.resultCode == RESULT_OK, it.data?.data) }
    val document = registerForActivityResult(StartActivityForResult()) { app.phone.placed(if (it.resultCode == RESULT_OK) it.data?.data else null) }
    val camera = registerForActivityResult(StartActivityForResult()) { app.phone.shot(it.resultCode) }
    private val photo = registerForActivityResult(PickVisualMedia()) { app.phone.photo(it) }
    fun pickPhoto() = photo.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); bars()
        val m = app.model; app.phone.attach(this, m); m.start(Phone.hasOld(app))
        val serif = FontFamily(Font(R.font.noto_serif_kr_medium, FontWeight.Medium), Font(R.font.noto_serif_kr_semibold, FontWeight.SemiBold))
        val breaks = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)
        setContent { AppTheme(serif, breaks, isSystemInDarkTheme()) { App(m) { on, back -> BackHandler(on, back) } } }
    }

    /** the app draws behind the system bars; their icons follow dark mode */
    private fun bars() {
        val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= 26) enableEdgeToEdge(clear, clear) else enableEdgeToEdge(clear)   // Android 7 cannot draw dark navigation buttons
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    }
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); bars(); if (app.model.store.settings.lang.isEmpty()) Lang.code = Lang.ofPhone() }

    override fun onResume() { super.onResume(); app.phone.resumed(); app.model.tick() }
    /** back from the notification shade, where a watch may have been picked */
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) app.model.tick() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) app.model.hide() }
    override fun onDestroy() { app.phone.detach(this); super.onDestroy() }
}

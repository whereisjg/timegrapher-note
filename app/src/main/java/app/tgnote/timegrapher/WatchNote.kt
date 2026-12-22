package app.tgnote.timegrapher

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.data.Catalog
import app.tgnote.timegrapher.data.Store
import app.tgnote.timegrapher.ui.AppModel
import app.tgnote.timegrapher.ui.decodeImage
import app.tgnote.timegrapher.ui.words
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The app as a process. The model is made when the first window opens (an alarm alone does not need it) and outlives turning and folding the phone. */
class WatchNote : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val phone by lazy { Phone(this, scope) }
    val model by lazy {
        Lang.load(phone.text("i18n.json")); Catalog.load(phone.text("catalog.json"))
        decodeImage = { b -> BitmapFactory.decodeByteArray(b, 0, b.size).asImageBitmap() }
        // Android breaks Korean lines between any two syllables; an invisible joiner keeps words whole
        words = { s -> if (Lang.code == "ko") s.replace(SYLLABLES, "\uFEFF") else s }
        val store = Store(File(filesDir, "store")); Lang.code = store.settings.lang.ifEmpty { Lang.ofPhone() }
        AppModel(store, scope, phone)
    }

    private companion object { val SYLLABLES = Regex("(?<=[가-힣A-Za-z0-9.,°)(%'+\\-−/])(?=[가-힣])|(?<=[가-힣])(?=[.,)(%'·])") }
}

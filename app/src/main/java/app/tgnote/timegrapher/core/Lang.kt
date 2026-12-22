package app.tgnote.timegrapher.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import org.json.JSONObject

/** The app's language. Korean is the source text; assets/i18n.json maps it to [English, Japanese, German, Simplified Chinese]. */
object Lang {
    val all = listOf("ko" to "한국어", "en" to "English", "ja" to "日本語", "de" to "Deutsch", "zh" to "简体中文")
    var code by mutableStateOf("ko")
    private var table: Map<String, List<String>> = emptyMap()

    val locale: Locale get() = when (code) { "ko" -> Locale.KOREA; "ja" -> Locale.JAPAN; "de" -> Locale.GERMANY; "zh" -> Locale.SIMPLIFIED_CHINESE; else -> Locale.US }

    fun load(json: String) {
        val o = JSONObject(json)
        table = o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
    }

    /** the phone's language when the app has it, else English */
    fun ofPhone(l: Locale = Locale.getDefault()): String = l.language.takeIf { c -> all.any { it.first == c } } ?: "en"

    fun text(ko: String): String {
        val i = when (code) { "en" -> 0; "ja" -> 1; "de" -> 2; "zh" -> 3; else -> return ko }
        return table[ko]?.getOrNull(i) ?: ko
    }
}

/** Text in the app's language; {0}, {1} … stand for the values. tools/i18n_check.py checks every tx("…") for translations. */
fun tx(ko: String, vararg v: Any?): String {
    val s = Lang.text(ko)
    if (v.isEmpty()) return s
    val out = StringBuilder(s.length + 16)
    var i = 0
    while (i < s.length) {
        if (s[i] == '{' && i + 2 < s.length && s[i + 2] == '}' && s[i + 1].isDigit()) { out.append(v.getOrNull(s[i + 1] - '0') ?: ""); i += 3 }
        else out.append(s[i++])
    }
    return out.toString()
}

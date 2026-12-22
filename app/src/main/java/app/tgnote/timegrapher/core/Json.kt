package app.tgnote.timegrapher.core

import org.json.JSONArray
import org.json.JSONObject

// Reading values that may be missing or of another type (backup files come from anywhere).
fun JSONObject.str(k: String): String = opt(k) as? String ?: ""
fun JSONObject.num(k: String): Double? = (opt(k) as? Number)?.toDouble()?.takeIf { it.isFinite() }
fun JSONObject.flag(k: String): Boolean = when (val v = opt(k)) { is Boolean -> v; is Number -> v.toInt() != 0; else -> false }
fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it) as? JSONObject }
fun JSONObject.list(k: String): List<JSONObject> = (opt(k) as? JSONArray).objects()

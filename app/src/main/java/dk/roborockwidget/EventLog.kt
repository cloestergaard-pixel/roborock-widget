package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Log over rengøring og hændelser. Kan slås til og fra ("log_on"). */
object EventLog {
    private const val MAX = 400
    private val lock = Any()

    fun on(p: SharedPreferences) = p.getBoolean("log_on", true)

    fun add(p: SharedPreferences, icon: String, text: String, robot: String? = null) {
        if (!on(p)) return
        synchronized(lock) {
            try {
                val old = JSONArray(p.getString("evlog", "[]") ?: "[]")
                val n = JSONArray()
                val start = maxOf(0, old.length() - (MAX - 1))
                for (i in start until old.length()) n.put(old.get(i))
                n.put(JSONObject().put("t", System.currentTimeMillis()).put("i", icon).put("x", text).put("r", robot ?: ""))
                p.edit().putString("evlog", n.toString()).apply()
            } catch (_: Exception) {}
        }
    }

    class Entry(val t: Long, val icon: String, val text: String, val robot: String)

    /** Nyeste først. */
    fun all(p: SharedPreferences): List<Entry> = try {
        val a = JSONArray(p.getString("evlog", "[]") ?: "[]")
        (0 until a.length()).map { val o = a.getJSONObject(it); Entry(o.optLong("t"), o.optString("i"), o.optString("x"), o.optString("r")) }.reversed()
    } catch (_: Exception) { emptyList() }

    fun clear(p: SharedPreferences) { p.edit().remove("evlog").apply() }

    fun segNames(p: SharedPreferences, duid: String, ids: List<Int>): String {
        val o = try { JSONObject(p.getString("seg_$duid", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        return ids.joinToString(", ") { o.optString(it.toString(), "").ifEmpty { "rum $it" } }
    }
}

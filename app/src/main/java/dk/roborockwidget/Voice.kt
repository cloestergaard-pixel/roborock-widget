package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Talekommandoer: hvad du siger -> hvad der skal ske. */
object Voice {
    class Cmd(val say: String, val label: String, val kind: String, val value: String, val duid: String)

    fun load(p: SharedPreferences): MutableList<Cmd> {
        val out = ArrayList<Cmd>()
        try {
            val a = JSONArray(p.getString("voice", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Cmd(o.getString("say"), o.getString("l"), o.getString("k"), o.getString("v"), o.getString("d")))
            }
        } catch (_: Exception) {}
        return out
    }

    fun save(p: SharedPreferences, list: List<Cmd>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("say", it.say).put("l", it.label).put("k", it.kind).put("v", it.value).put("d", it.duid))
        }
        p.edit().putString("voice", a.toString()).apply()
    }

    private fun norm(s: String): String =
        s.lowercase(Locale("da")).replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()

    private fun same(a: String, b: String): Boolean =
        a == b || (minOf(a.length, b.length) >= 4 && (a.startsWith(b) || b.startsWith(a)))

    private fun score(heard: String, phrase: String): Int {
        val h = norm(heard)
        val s = norm(phrase)
        if (h.isEmpty() || s.isEmpty()) return 0
        if (h == s) return 100
        val ht = h.split(" ")
        val st = s.split(" ")
        var m = 0
        for (t in st) if (ht.any { same(it, t) }) m++
        val base = 100 * m / st.size
        val penalty = minOf(30, 5 * maxOf(0, ht.size - st.size))
        return base - penalty
    }

    /** Finder den talekommando, der passer bedst til det, der blev sagt. */
    fun find(p: SharedPreferences, heard: List<String>): Cmd? {
        var best: Cmd? = null
        var bestScore = 0
        var bestLen = 0
        for (c in load(p)) {
            for (h in heard) {
                val sc = score(h, c.say)
                val len = norm(c.say).split(" ").size
                if (sc > bestScore || (sc == bestScore && sc > 0 && len > bestLen)) {
                    best = c; bestScore = sc; bestLen = len
                }
            }
        }
        return if (bestScore >= 66) best else null
    }
}

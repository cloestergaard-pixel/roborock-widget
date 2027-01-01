package dk.roborockwidget

import org.json.JSONArray
import org.json.JSONObject

/** Opsætning af en rumknap: hvilke rum, hvor mange gange, støvsug/mop, sugestyrke og vandmængde. */
object RoomSpec {
    class S(
        val ids: List<Int>, val names: List<String>, val times: Int,
        val mode: String,       // vac, mop, both (samtidig), seq (efter hinanden)
        val ask: Boolean,       // spørg hver gang
        val fan: Int,           // 0 = behold støvsugerens indstilling
        val water: Int,         // 0 = behold; ellers 201..203
        val askTimes: Boolean = false   // spørg 1 eller 2 gange hver gang
    )

    fun modeWord(mode: String) = when (mode) {
        "vac" -> "støvsug"
        "mop" -> "mop"
        "both" -> "støvsug+mop"
        "seq" -> "støvsug, så mop"
        else -> ""
    }

    fun encode(s: S): String = JSONObject()
        .put("ids", JSONArray(s.ids)).put("names", JSONArray(s.names)).put("times", s.times)
        .put("mode", s.mode).put("ask", s.ask).put("fan", s.fan).put("water", s.water).put("at", s.askTimes).toString()

    fun parse(v: String): S? = try {
        val o = JSONObject(v)
        val ids = ArrayList<Int>()
        val ia = o.getJSONArray("ids")
        for (i in 0 until ia.length()) ids.add(ia.getInt(i))
        val names = ArrayList<String>()
        val na = o.optJSONArray("names") ?: JSONArray()
        for (i in 0 until na.length()) names.add(na.getString(i))
        S(ids, names, o.optInt("times", 1), o.optString("mode", "vac"), o.optBoolean("ask", false), o.optInt("fan", 0), o.optInt("water", 0), o.optBoolean("at", false))
    } catch (e: Exception) { null }

    fun withTimes(s: S, t: Int) = S(s.ids, s.names, t, s.mode, s.ask, s.fan, s.water, false)

    fun label(s: S): String =
        s.names.joinToString("\n") + "\n×" + (if (s.askTimes) "?" else s.times.toString()) + " " + Lang.tr(if (s.ask) "spørg" else modeWord(s.mode))
}

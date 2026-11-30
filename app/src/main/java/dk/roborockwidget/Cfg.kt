package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Cfg {
    class Slot(val label: String, val kind: String, val value: String, val color: Int = 0)

    val COLOR_NAMES = listOf("Gul", "Cyan", "Grøn", "Orange", "Hvid", "Lyserød", "Lilla")
    val COLOR_VALUES = intArrayOf(
        0xFFFFD600.toInt(), 0xFF00E5FF.toInt(), 0xFF00E676.toInt(), 0xFFFF9100.toInt(),
        0xFFFFFFFF.toInt(), 0xFFFF80AB.toInt(), 0xFFE040FB.toInt()
    )
    class W(val duid: String, val slots: List<Slot>)

    fun defaults(): List<Slot> = listOf(
        Slot("START", "cmd", "app_start"), Slot("PAUSE", "cmd", "app_pause"),
        Slot("HJEM", "cmd", "app_charge"), Slot("FIND", "cmd", "find_me"),
        Slot("START", "cmd", "app_start"), Slot("PAUSE", "cmd", "app_pause")
    )

    fun load(p: SharedPreferences, id: Int): W? {
        val t = p.getString("w_$id", null) ?: return null
        return try {
            val o = JSONObject(t)
            val a = o.getJSONArray("slots")
            val list = ArrayList<Slot>()
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                list.add(Slot(x.getString("l"), x.getString("k"), x.getString("v"), x.optInt("c", 0).coerceIn(0, COLOR_NAMES.size - 1)))
            }
            W(o.getString("duid"), list)
        } catch (e: Exception) { null }
    }

    fun save(p: SharedPreferences, id: Int, w: W) {
        val a = JSONArray()
        w.slots.forEach { a.put(JSONObject().put("l", it.label).put("k", it.kind).put("v", it.value).put("c", it.color)) }
        p.edit().putString("w_$id", JSONObject().put("duid", w.duid).put("slots", a).toString()).apply()
    }

    fun remove(p: SharedPreferences, id: Int) { p.edit().remove("w_$id").apply() }
}

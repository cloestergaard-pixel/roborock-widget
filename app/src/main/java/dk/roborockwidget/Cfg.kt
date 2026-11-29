package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Cfg {
    class Slot(val label: String, val kind: String, val value: String)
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
                list.add(Slot(x.getString("l"), x.getString("k"), x.getString("v")))
            }
            W(o.getString("duid"), list)
        } catch (e: Exception) { null }
    }

    fun save(p: SharedPreferences, id: Int, w: W) {
        val a = JSONArray()
        w.slots.forEach { a.put(JSONObject().put("l", it.label).put("k", it.kind).put("v", it.value)) }
        p.edit().putString("w_$id", JSONObject().put("duid", w.duid).put("slots", a).toString()).apply()
    }

    fun remove(p: SharedPreferences, id: Int) { p.edit().remove("w_$id").apply() }
}

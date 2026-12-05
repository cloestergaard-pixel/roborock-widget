package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Cfg {
    class Slot(val label: String, val kind: String, val value: String, val color: Int = 0, val size: Int = 0)

    val COLOR_NAMES = listOf("Gul", "Cyan", "Grøn", "Orange", "Hvid", "Lyserød", "Lilla", "Rød", "Blå", "Lime")
    val COLOR_VALUES = intArrayOf(
        0xFFFFD600.toInt(), 0xFF00E5FF.toInt(), 0xFF00E676.toInt(), 0xFFFF9100.toInt(),
        0xFFFFFFFF.toInt(), 0xFFFF80AB.toInt(), 0xFFE040FB.toInt(),
        0xFFFF3D3D.toInt(), 0xFF448AFF.toInt(), 0xFFC6FF00.toInt()
    )
    class W(val duid: String, val slots: List<Slot>, val cols: Int = 2, val magnify: Boolean = false, val title: String = "", val showTitle: Boolean = false, val textSize: Int = 0)

    val SIZE_NAMES = listOf("Meget lille (14)", "Lille (18)", "Mellem (24)", "Stor (32)", "Større (40)", "Meget stor (52)", "Enorm (64)")
    val SIZE_VALUES = intArrayOf(14, 18, 24, 32, 40, 52, 64)
    fun sizeName(v: Int): String = SIZE_VALUES.indexOf(v).let { if (it >= 0) SIZE_NAMES[it] else "$v" }

    const val BASIC_COUNT = 6
    const val ROWS = 12
    fun maxButtons(cols: Int) = ROWS * cols.coerceIn(1, 4)

    /** Valgmuligheder til knapperne: (navn i listen, tekst på knap, kommando). */
    val ACTIONS = listOf(
        Triple("Start rengøring", "START", "app_start"),
        Triple("Pause", "PAUSE", "app_pause"),
        Triple("Stop", "STOP", "app_stop"),
        Triple("Hjem til ladestation", "HJEM", "app_charge"),
        Triple("Find støvsuger (bip)", "FIND", "find_me"),
        Triple("Vis status og batteri", "STATUS", "get_status"),
        Triple("Tøm støvbeholder (kræver tømmestation)", "TØM", "app_start_collect_dust"),
        Triple("Vask mop (kræver vaskestation)", "VASK MOP", "app_start_wash"),
        Triple("Stop mopvask", "STOP VASK", "app_stop_wash"),
        Triple("Sugekraft: Stille", "STILLE", "set_custom_mode|[101]"),
        Triple("Sugekraft: Balanceret", "BALANCE", "set_custom_mode|[102]"),
        Triple("Sugekraft: Turbo", "TURBO", "set_custom_mode|[103]"),
        Triple("Sugekraft: Max", "MAX SUG", "set_custom_mode|[104]"),
        Triple("Vandmængde: Fra", "VAND FRA", "set_water_box_custom_mode|[200]"),
        Triple("Vandmængde: Lav", "VAND LAV", "set_water_box_custom_mode|[201]"),
        Triple("Vandmængde: Mellem", "VAND MELLEM", "set_water_box_custom_mode|[202]"),
        Triple("Vandmængde: Høj", "VAND HØJ", "set_water_box_custom_mode|[203]"),
        Triple("Skift sugestyrke ét trin (Stille, Balanceret, Turbo, Max)", "SUGESTYRKE", "cycle_fan"),
        Triple("Skift vandmængde ét trin (Fra, Lav, Mellem, Høj)", "VANDMÆNGDE", "cycle_water")
    )

    fun defaults(): List<Slot> = listOf(
        Slot("START", "cmd", "app_start"), Slot("PAUSE", "cmd", "app_pause"),
        Slot("HJEM", "cmd", "app_charge"), Slot("FIND", "cmd", "find_me"),
        Slot("STATUS", "cmd", "get_status"), Slot("STOP", "cmd", "app_stop"),
        Slot("STILLE", "cmd", "set_custom_mode|[101]"), Slot("TURBO", "cmd", "set_custom_mode|[103]"),
        Slot("VAND LAV", "cmd", "set_water_box_custom_mode|[201]"), Slot("VAND HØJ", "cmd", "set_water_box_custom_mode|[203]")
    )

    /** Kommando til at rengøre ét eller flere rum (1 gang: simpel liste, flere gange: med repeat). */
    fun roomSpec(ids: List<Int>, times: Int): String {
        val list = ids.joinToString(",", "[", "]")
        return if (times <= 1) "app_segment_clean|$list"
        else "app_segment_clean|[{\"segments\":$list,\"repeat\":$times}]"
    }

    fun load(p: SharedPreferences, id: Int): W? {
        val t = p.getString("w_$id", null) ?: return null
        return try {
            val o = JSONObject(t)
            val a = o.getJSONArray("slots")
            val list = ArrayList<Slot>()
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                list.add(Slot(x.getString("l"), x.getString("k"), x.getString("v"), x.optInt("c", 0).coerceIn(0, COLOR_NAMES.size - 1), x.optInt("z", 0)))
            }
            W(o.getString("duid"), list, o.optInt("cols", 2).coerceIn(1, 4), o.optBoolean("mag", false), o.optString("title", ""), o.optBoolean("showTitle", false), o.optInt("tsz", 0))
        } catch (e: Exception) { null }
    }

    fun save(p: SharedPreferences, id: Int, w: W) {
        val a = JSONArray()
        w.slots.forEach { a.put(JSONObject().put("l", it.label).put("k", it.kind).put("v", it.value).put("c", it.color).put("z", it.size)) }
        p.edit().putString("w_$id", JSONObject().put("duid", w.duid).put("slots", a).put("cols", w.cols).put("mag", w.magnify).put("title", w.title).put("showTitle", w.showTitle).put("tsz", w.textSize).toString()).apply()
    }

    fun remove(p: SharedPreferences, id: Int) { p.edit().remove("w_$id").apply() }
}

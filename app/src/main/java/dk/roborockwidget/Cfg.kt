package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Cfg {
    class Slot(val label: String, val kind: String, val value: String, val color: Int = 0, val size: Int = 0, val say: String = "") {
        fun copyOf(label: String = this.label, kind: String = this.kind, value: String = this.value,
                   color: Int = this.color, size: Int = this.size, say: String = this.say) =
            Slot(label, kind, value, color, size, say)
    }

    /** En gruppe knapper med egen overskrift og egne farver. */
    class G(
        val title: String = "", val showTitle: Boolean = false, val titleColor: Int = 6, val titleSize: Int = 0,
        val bg: Int = 0, val frame: Int = 6, val cols: Int = 2, val slots: List<Slot> = emptyList()
    )

    val COLOR_NAMES = listOf("Gul", "Cyan", "Grøn", "Orange", "Hvid", "Lyserød", "Lilla", "Rød", "Blå", "Lime")
    val COLOR_VALUES = intArrayOf(
        0xFFFFD600.toInt(), 0xFF00E5FF.toInt(), 0xFF00E676.toInt(), 0xFFFF9100.toInt(),
        0xFFFFFFFF.toInt(), 0xFFFF80AB.toInt(), 0xFFE040FB.toInt(),
        0xFFFF3D3D.toInt(), 0xFF448AFF.toInt(), 0xFFC6FF00.toInt()
    )
    class W(
        val duid: String, val groups: List<G>, val magnify: Boolean = false,
        val title: String = "", val showTitle: Boolean = false, val titleColor: Int = 6, val titleSize: Int = 0,
        val bg: Int = 0, val frame: Int = 6, val textSize: Int = 0
    )

    /** Farver til overskrift, baggrund og ramme (mørke først, så de klare farver). */
    val PANEL_NAMES = listOf("Sort", "Mørkegrå", "Mørkeblå", "Mørkegrøn", "Mørkerød", "Hvid") + COLOR_NAMES
    val PANEL_VALUES = intArrayOf(
        0xFF000000.toInt(), 0xFF222222.toInt(), 0xFF0A1F44.toInt(), 0xFF062A1A.toInt(), 0xFF3A0A0A.toInt(), 0xFFFFFFFF.toInt()
    ) + COLOR_VALUES

    val TITLE_SIZE_NAMES = listOf("Lille (16)", "Mellem (20)", "Stor (26)", "Større (32)", "Meget stor (40)")
    val TITLE_SIZE_VALUES = intArrayOf(16, 20, 26, 32, 40)
    fun titleSizeName(v: Int): String = TITLE_SIZE_VALUES.indexOf(v).let { if (it >= 0) TITLE_SIZE_NAMES[it] else "$v" }
    const val MAX_GROUPS = 8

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

    val PRESET_NAMES = listOf(
        "Basis: START, PAUSE, HJEM og FIND",
        "Basis med STOP og STATUS (6 knapper)",
        "Kun START og HJEM (meget store knapper)",
        "START, PAUSE og HJEM under hinanden"
    )

    /** Færdige forslag til knapperne, som bruges, når man laver en ny widget. */
    fun presetGroup(i: Int): G {
        fun s(label: String, v: String) = Slot(Lang.tr(label), "cmd", v)
        return when (i) {
            1 -> G(cols = 2, slots = listOf(s("START", "app_start"), s("PAUSE", "app_pause"), s("STOP", "app_stop"),
                s("HJEM", "app_charge"), s("FIND", "find_me"), s("STATUS", "get_status")))
            2 -> G(cols = 1, slots = listOf(s("START", "app_start"), s("HJEM", "app_charge")))
            3 -> G(cols = 1, slots = listOf(s("START", "app_start"), s("PAUSE", "app_pause"), s("HJEM", "app_charge")))
            else -> G(cols = 2, slots = listOf(s("START", "app_start"), s("PAUSE", "app_pause"), s("HJEM", "app_charge"), s("FIND", "find_me")))
        }
    }

    private fun parseSlots(a: JSONArray): List<Slot> {
        val list = ArrayList<Slot>()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            list.add(Slot(
                x.getString("l"), x.getString("k"), x.getString("v"),
                x.optInt("c", 0).coerceIn(0, COLOR_NAMES.size - 1), x.optInt("z", 0), x.optString("say", "")
            ))
        }
        return list
    }

    private fun slotsJson(slots: List<Slot>): JSONArray {
        val a = JSONArray()
        slots.forEach {
            a.put(JSONObject().put("l", it.label).put("k", it.kind).put("v", it.value)
                .put("c", it.color).put("z", it.size).put("say", it.say))
        }
        return a
    }

    private fun pc(v: Int) = v.coerceIn(0, PANEL_NAMES.size - 1)

    fun load(p: SharedPreferences, id: Int): W? {
        val t = p.getString("w_$id", null) ?: return null
        return try {
            val o = JSONObject(t)
            val groups = ArrayList<G>()
            val ga = o.optJSONArray("groups")
            if (ga != null) {
                for (i in 0 until ga.length()) {
                    val g = ga.getJSONObject(i)
                    groups.add(G(
                        g.optString("t", ""), g.optBoolean("st", false), pc(g.optInt("tc", 6)), g.optInt("ts", 0),
                        pc(g.optInt("bg", 0)), pc(g.optInt("fr", 6)), g.optInt("cols", 2).coerceIn(1, 4),
                        parseSlots(g.getJSONArray("slots"))
                    ))
                }
            } else {
                groups.add(G(cols = o.optInt("cols", 2).coerceIn(1, 4), slots = parseSlots(o.getJSONArray("slots"))))
            }
            if (groups.isEmpty()) groups.add(G(slots = defaults().take(4)))
            W(
                o.optString("duid", ""), groups, o.optBoolean("mag", false),
                o.optString("title", ""), o.optBoolean("showTitle", false), pc(o.optInt("tc", 6)), o.optInt("ts", 0),
                pc(o.optInt("bg", 0)), pc(o.optInt("fr", 6)), o.optInt("tsz", 0)
            )
        } catch (e: Exception) { null }
    }

    fun save(p: SharedPreferences, id: Int, w: W) {
        val ga = JSONArray()
        w.groups.forEach { g ->
            ga.put(JSONObject().put("t", g.title).put("st", g.showTitle).put("tc", g.titleColor).put("ts", g.titleSize)
                .put("bg", g.bg).put("fr", g.frame).put("cols", g.cols).put("slots", slotsJson(g.slots)))
        }
        p.edit().putString("w_$id", JSONObject().put("duid", w.duid).put("groups", ga).put("mag", w.magnify)
            .put("title", w.title).put("showTitle", w.showTitle).put("tc", w.titleColor).put("ts", w.titleSize)
            .put("bg", w.bg).put("fr", w.frame).put("tsz", w.textSize).toString()).apply()
    }

    fun remove(p: SharedPreferences, id: Int) { p.edit().remove("w_$id").apply() }
}

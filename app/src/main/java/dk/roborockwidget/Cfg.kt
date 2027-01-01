package dk.roborockwidget

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Cfg {
    class Slot(
        val label: String, val kind: String, val value: String, val color: Int = -1, val size: Int = 0,
        val say: String = "", val color2: Int = -1
    ) {
        /** Knappens farve: den valgte, ellers standardfarven efter funktion. */
        val col: Int get() = if (color >= 0) color.coerceAtMost(COLOR_NAMES.size - 1) else defaultColor(kind, value)

        fun copyOf(label: String = this.label, kind: String = this.kind, value: String = this.value,
                   color: Int = this.color, size: Int = this.size, say: String = this.say, color2: Int = this.color2) =
            Slot(label, kind, value, color, size, say, color2)
    }

    /** En gruppe knapper med egen overskrift og egne farver. */
    class G(
        val title: String = "", val showTitle: Boolean = false, val titleColor: Int = 6, val titleSize: Int = 0,
        val bg: Int = 0, val frame: Int = 6, val cols: Int = 2, val slots: List<Slot> = emptyList(),
        val say: String = ""
    )

    val COLOR_NAMES = listOf("Gul", "Cyan", "Grøn", "Orange", "Hvid", "Lyserød", "Lilla", "Rød", "Blå", "Lime")
    val COLOR_VALUES = intArrayOf(
        0xFFFFD600.toInt(), 0xFF00E5FF.toInt(), 0xFF00E676.toInt(), 0xFFFF9100.toInt(),
        0xFFFFFFFF.toInt(), 0xFFFF80AB.toInt(), 0xFFE040FB.toInt(),
        0xFFFF3D3D.toInt(), 0xFF448AFF.toInt(), 0xFFC6FF00.toInt()
    )
    /** En robot med sit eget sæt knapper og rum. */
    class R(val duid: String, val groups: List<G>)

    class W(
        val robots: List<R>, val magnify: Boolean = false,
        val title: String = "", val showTitle: Boolean = false, val titleColor: Int = 6, val titleSize: Int = 0,
        val bg: Int = 0, val frame: Int = 6, val textSize: Int = 0,
        val pages: Boolean = false, val switchBtn: Boolean = false, val gradient: Boolean = false,
        val navSize: Int = 3, val speakNav: Boolean = false, val iconMode: Int = 0
    ) {
        fun robot(duid: String?): R = robots.firstOrNull { it.duid == duid } ?: robots[0]
    }

    /** Standard-farve nummer 2 til toning (indeks i COLOR_NAMES). */
    val PAIR = intArrayOf(3, 8, 9, 7, 1, 6, 8, 3, 1, 2)

    /** Den robot, widgetten styrer lige nu. */
    fun active(p: SharedPreferences, id: Int, w: W): R = w.robot(p.getString("act_$id", null))

    /** Farver til overskrift, baggrund og ramme (mørke først, så de klare farver). */
    val PANEL_NAMES = listOf("Sort", "Mørkegrå", "Mørkeblå", "Mørkegrøn", "Mørkerød", "Hvid") + COLOR_NAMES
    val PANEL_VALUES = intArrayOf(
        0xFF000000.toInt(), 0xFF222222.toInt(), 0xFF0A1F44.toInt(), 0xFF062A1A.toInt(), 0xFF3A0A0A.toInt(), 0xFFFFFFFF.toInt()
    ) + COLOR_VALUES

    val TITLE_SIZE_NAMES = listOf("Lille (16)", "Mellem (20)", "Stor (26)", "Større (32)", "Meget stor (40)", "Enorm (48)", "Kæmpe (56)")
    val TITLE_SIZE_VALUES = intArrayOf(16, 20, 26, 32, 40, 48, 56)
    val NAV_NAMES = listOf("Lille", "Mellem", "Stor", "Større", "Størst")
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
        Triple("Skift vandmængde ét trin (Fra, Lav, Mellem, Høj)", "VANDMÆNGDE", "cycle_water"),
        Triple("Tidsplan: skift alle til/fra", "TIDSPLAN", "timers_toggle"),
        Triple("Tidsplan: slå alle til", "TIDSPLAN TIL", "timers_on"),
        Triple("Tidsplan: slå alle fra", "TIDSPLAN FRA", "timers_off"),
        Triple("Vis tidsplaner", "VIS TIDSPLAN", "timers_list")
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

    /**
     * Standardfarver efter funktion (indeks i COLOR_NAMES):
     * start = grøn, pause = orange, stop = rød, hjem = blå, find = lyserød, status = hvid,
     * rum = lilla, kort = cyan, tale = hvid, rutiner = lime, vand og tømning = cyan, sugekraft = gul.
     */
    fun defaultColor(kind: String, value: String): Int = when (kind) {
        "room", "pickrooms" -> 6
        "map" -> 1
        "voice" -> 4
        "scene" -> 9
        else -> when {
            value == "app_start" -> 2
            value == "app_pause" -> 3
            value == "app_stop" || value == "app_stop_wash" -> 7
            value == "app_charge" -> 8
            value == "find_me" -> 5
            value == "get_status" -> 4
            value.startsWith("set_water") || value == "app_start_wash" || value == "app_start_collect_dust" -> 1
            else -> 0
        }
    }

    val ICON_MODES = listOf("Som skrevet", "Ikon og tekst", "Kun ikon", "Kun tekst")

    /** Ikon til en knap efter funktion. */
    fun iconFor(s: Slot): String = when (s.kind) {
        "room", "pickrooms" -> "🧹"
        "map" -> "🗺"
        "voice" -> "🎤"
        "scene" -> "✨"
        else -> when {
            s.value == "app_start" -> "▶"
            s.value == "app_pause" -> "⏸"
            s.value == "app_stop" -> "⏹"
            s.value == "app_charge" -> "🏠"
            s.value == "find_me" -> "🔔"
            s.value == "get_status" -> "🔋"
            s.value == "app_start_collect_dust" -> "🗑"
            s.value == "app_start_wash" -> "🧼"
            s.value == "app_stop_wash" -> "⛔"
            s.value.startsWith("set_water") -> "💧"
            s.value.startsWith("set_custom_mode") -> "🌀"
            else -> "●"
        }
    }

    private val LEAD = Regex("^[^\\p{L}\\p{N}]+")

    /** Teksten uden ikon foran (fx "🏠 HJEM" bliver til "HJEM"). */
    fun plainText(label: String): String = label.replace(LEAD, "").trim()

    /** Det, knappen skal vise, efter widgettens valg af ikon og tekst. */
    fun shown(s: Slot, mode: Int): String {
        if (mode == 0) return s.label
        val txt = plainText(s.label)
        val icon = iconFor(s)
        return when (mode) {
            1 -> if (txt.isEmpty()) icon else icon + "\n" + txt
            2 -> if (s.kind == "room" && txt.isNotEmpty()) icon + "\n" + txt else icon
            else -> if (txt.isEmpty()) s.label else txt
        }
    }

    /** Færdige forslag til knapperne, som bruges, når man laver en ny widget. */
    fun presetGroup(i: Int): G {
        fun s(label: String, v: String) = Slot(Lang.tr(label), "cmd", v, defaultColor("cmd", v))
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
                x.optInt("c", -1).let { c -> if (c == 0 && !x.optBoolean("ce", false)) -1 else c.coerceIn(-1, COLOR_NAMES.size - 1) }, x.optInt("z", 0), x.optString("say", ""),
                x.optInt("c2", -1).let { if (it >= COLOR_NAMES.size) -1 else it }
            ))
        }
        return list
    }

    private fun slotsJson(slots: List<Slot>): JSONArray {
        val a = JSONArray()
        slots.forEach {
            a.put(JSONObject().put("l", it.label).put("k", it.kind).put("v", it.value)
                .put("c", if (it.kind == "pickrooms") -1 else it.color).put("ce", it.kind != "pickrooms" && it.color == 0)
                .put("z", it.size).put("say", it.say).put("c2", if (it.kind == "pickrooms") -1 else it.color2))
        }
        return a
    }

    private fun pc(v: Int) = v.coerceIn(0, PANEL_NAMES.size - 1)

    private fun parseGroups(ga: JSONArray): List<G> {
        val groups = ArrayList<G>()
        for (i in 0 until ga.length()) {
            val g = ga.getJSONObject(i)
            groups.add(G(
                g.optString("t", ""), g.optBoolean("st", false), pc(g.optInt("tc", 6)), g.optInt("ts", 0),
                pc(g.optInt("bg", 0)), pc(g.optInt("fr", 6)), g.optInt("cols", 2).coerceIn(1, 4),
                parseSlots(g.getJSONArray("slots")), g.optString("say", "")
            ))
        }
        return groups
    }

    private fun groupsJson(groups: List<G>): JSONArray {
        val ga = JSONArray()
        groups.forEach { g ->
            ga.put(JSONObject().put("t", g.title).put("st", g.showTitle).put("tc", g.titleColor).put("ts", g.titleSize)
                .put("bg", g.bg).put("fr", g.frame).put("cols", g.cols).put("say", g.say).put("slots", slotsJson(g.slots)))
        }
        return ga
    }

    /** Den første rumknap på en robot: "Vælg flere rum" følger dens indstillinger og farver. */
    fun firstRoom(r: R): Slot? = r.groups.asSequence().flatMap { it.slots.asSequence() }.firstOrNull { it.kind == "room" }

    private fun followFirstRoom(r: R): R {
        val t = firstRoom(r) ?: return r
        return R(r.duid, r.groups.map { g ->
            if (g.slots.none { it.kind == "pickrooms" }) g
            else G(g.title, g.showTitle, g.titleColor, g.titleSize, g.bg, g.frame, g.cols,
                g.slots.map { s -> if (s.kind == "pickrooms") s.copyOf(color = t.color, color2 = t.color2) else s }, g.say)
        })
    }

    fun load(p: SharedPreferences, id: Int): W? {
        val t = p.getString("w_$id", null) ?: return null
        return try {
            val o = JSONObject(t)
            val robots = ArrayList<R>()
            val ra = o.optJSONArray("robots")
            if (ra != null) {
                for (i in 0 until ra.length()) {
                    val r = ra.getJSONObject(i)
                    robots.add(R(r.optString("duid", ""), parseGroups(r.getJSONArray("groups"))))
                }
            } else {
                val ga = o.optJSONArray("groups")
                val groups = if (ga != null) parseGroups(ga)
                else listOf(G(cols = o.optInt("cols", 2).coerceIn(1, 4), slots = parseSlots(o.getJSONArray("slots"))))
                robots.add(R(o.optString("duid", ""), groups))
            }
            if (robots.isEmpty()) robots.add(R("", listOf(G(slots = defaults().take(4)))))
            val followed = robots.map { followFirstRoom(it) }
            robots.clear(); robots.addAll(followed)
            W(
                robots, o.optBoolean("mag", false),
                o.optString("title", ""), o.optBoolean("showTitle", false), pc(o.optInt("tc", 6)), o.optInt("ts", 0),
                pc(o.optInt("bg", 0)), pc(o.optInt("fr", 6)), o.optInt("tsz", 0),
                o.optBoolean("pages", false), o.optBoolean("sw", false), o.optBoolean("grad", false),
                o.optInt("nav", 3).coerceIn(1, 5), o.optBoolean("spn", false), o.optInt("im", 0).coerceIn(0, 3)
            )
        } catch (e: Exception) { null }
    }

    fun save(p: SharedPreferences, id: Int, w: W) {
        val ra = JSONArray()
        w.robots.forEach { r -> ra.put(JSONObject().put("duid", r.duid).put("groups", groupsJson(r.groups))) }
        p.edit().putString("w_$id", JSONObject().put("robots", ra).put("mag", w.magnify)
            .put("title", w.title).put("showTitle", w.showTitle).put("tc", w.titleColor).put("ts", w.titleSize)
            .put("bg", w.bg).put("fr", w.frame).put("tsz", w.textSize)
            .put("pages", w.pages).put("sw", w.switchBtn).put("grad", w.gradient)
            .put("nav", w.navSize).put("spn", w.speakNav).put("im", w.iconMode).toString()).apply()
    }

    fun remove(p: SharedPreferences, id: Int) {
        p.edit().remove("w_$id").remove("act_$id").remove("pg_$id").apply()
    }
}

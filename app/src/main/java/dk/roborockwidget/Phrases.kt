package dk.roborockwidget

/** Tekster, appen siger, når du trykker på en knap. */
object Phrases {
    private val MAP = mapOf(
        "app_start" to "Starter støvsugning",
        "app_pause" to "Sætter støvsugeren på pause",
        "app_stop" to "Stopper støvsugeren",
        "app_charge" to "Sender støvsugeren hjem",
        "find_me" to "Finder støvsugeren",
        "get_status" to "Henter status",
        "app_start_collect_dust" to "Tømmer støvbeholderen",
        "app_start_wash" to "Vasker moppen",
        "app_stop_wash" to "Stopper mopvask",
        "set_custom_mode|[101]" to "Sugekraft stille",
        "set_custom_mode|[102]" to "Sugekraft balanceret",
        "set_custom_mode|[103]" to "Sugekraft turbo",
        "set_custom_mode|[104]" to "Sugekraft max",
        "set_water_box_custom_mode|[200]" to "Vandmængde fra",
        "set_water_box_custom_mode|[201]" to "Vandmængde lav",
        "set_water_box_custom_mode|[202]" to "Vandmængde mellem",
        "set_water_box_custom_mode|[203]" to "Vandmængde høj",
        "cycle_fan" to "Skifter sugestyrke",
        "cycle_water" to "Skifter vandmængde"
    )

    private fun clean(s: String) = s.replace("×", " gange ").replace(Regex("\\s+"), " ").trim()

    fun spoken(slot: Cfg.Slot): String {
        if (slot.kind == "voice") return "Jeg lytter"
        if (slot.kind == "room") {
            val sp = RoomSpec.parse(slot.value)
            if (sp != null) {
                val what = if (sp.ask) "" else ", " + RoomSpec.modeWord(sp.mode).replace("+", " og ")
                return "Rengør " + sp.names.joinToString(" og ") + ", " + sp.times + (if (sp.times == 1) " gang" else " gange") + what
            }
        }
        if (slot.kind == "scene") return "Starter rutinen " + clean(slot.label)
        MAP[slot.value]?.let { return it }
        if (slot.value.startsWith("app_segment_clean")) {
            val m = Regex("^(.*?)\\s*×(\\d)\\s*$", RegexOption.DOT_MATCHES_ALL).find(slot.label)
            if (m != null) {
                val n = m.groupValues[2].toInt()
                val names = m.groupValues[1].replace("\n", " og ").replace(" + ", " og ").trim()
                return "Rengør " + names + ", " + n + (if (n == 1) " gang" else " gange")
            }
            return "Rengør " + clean(slot.label)
        }
        return "Udfører " + clean(slot.label)
    }

    /** Teksten, når knappen er forstørret og venter på endnu et tryk. */
    fun confirm(slot: Cfg.Slot): String = clean(slot.label) + ". Tryk igen for at aktivere, eller tryk på luk."
}

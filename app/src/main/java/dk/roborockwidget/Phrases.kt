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
        "cycle_water" to "Skifter vandmængde",
        "timers_toggle" to "Skifter tidsplan",
        "timers_on" to "Slår tidsplan til",
        "timers_off" to "Slår tidsplan fra",
        "timers_list" to "Henter tidsplaner"
    )

    private fun clean(s: String) = s.replace("×", " gange ").replace(Regex("\\s+"), " ").trim()

    /** "Stue", "Stue og Køkken", "Stue, Køkken og Soveværelse" (på det valgte sprog). */
    fun joinNames(names: List<String>): String {
        val and = when (Lang.code) { "en" -> " and "; "de" -> " und "; else -> " og " }
        return if (names.size <= 2) names.joinToString(and) else names.dropLast(1).joinToString(", ") + and + names.last()
    }

    /** Sætning om rengøring af rum på det valgte sprog. */
    fun roomPhrase(names: List<String>, times: Int, mode: String?): String {
        val and = when (Lang.code) { "en" -> " and "; "de" -> " und "; else -> " og " }
        val n = joinNames(names)
        val t = when (Lang.code) {
            "en" -> if (times == 1) "once" else "$times times"
            "de" -> if (times == 1) "1 Mal" else "$times Mal"
            else -> if (times == 1) "1 gang" else "$times gange"
        }
        val m = when (mode) {
            "vac" -> when (Lang.code) { "en" -> "vacuum"; "de" -> "saugen"; else -> "støvsug" }
            "mop" -> when (Lang.code) { "en" -> "mop"; "de" -> "wischen"; else -> "mop" }
            "both" -> when (Lang.code) { "en" -> "vacuum and mop"; "de" -> "saugen und wischen"; else -> "støvsug og mop" }
            "seq" -> when (Lang.code) { "en" -> "vacuum, then mop"; "de" -> "erst saugen, dann wischen"; else -> "støvsug, så mop" }
            else -> ""
        }
        val head = when (Lang.code) { "en" -> "Cleaning "; "de" -> "Reinige "; else -> "Rengør " }
        return head + n + ", " + t + (if (m.isNotEmpty()) ", $m" else "")
    }

    fun spoken(slot: Cfg.Slot): String = Lang.tr(spokenDa(slot))

    private fun spokenDa(slot: Cfg.Slot): String {
        if (slot.kind == "room") {
            val sp = RoomSpec.parse(slot.value)
            if (sp != null) return roomPhrase(sp.names, sp.times, if (sp.ask) null else sp.mode)
        }
        if (slot.kind == "voice") return "Jeg lytter"
        if (slot.kind == "pickrooms") return "Vælg rum"
        if (slot.kind == "map") return "Åbner kortet"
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
    fun confirm(slot: Cfg.Slot): String = clean(slot.say.ifBlank { slot.label }) + Lang.tr(". Tryk igen for at aktivere, eller tryk på luk.")
}

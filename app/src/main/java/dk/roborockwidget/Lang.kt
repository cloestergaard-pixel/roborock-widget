package dk.roborockwidget

import android.content.Context
import java.util.Locale

/** Sprog: dansk (standard), engelsk og tysk. Teksterne er skrevet på dansk og oversættes via ordbogen. */
object Lang {
    @Volatile var code = "da"
    val codes = listOf("da", "en", "de")
    val names = listOf("Dansk", "English", "Deutsch")

    fun init(ctx: Context) {
        code = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).getString("lang", "da") ?: "da"
    }

    fun set(ctx: Context, c: String) {
        code = c
        ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putString("lang", c).apply()
    }

    val locale: Locale get() = when (code) { "en" -> Locale.US; "de" -> Locale.GERMANY; else -> Locale("da", "DK") }
    val tag: String get() = when (code) { "en" -> "en-US"; "de" -> "de-DE"; else -> "da-DK" }
    fun name(): String = names[codes.indexOf(code).coerceAtLeast(0)]

    private class Rule(val re: Regex, val en: String, val de: String)
    private val RULES = listOf(
        Rule(Regex("^SIDE (\\d+)(.*)$"), "PAGE $1$2", "SEITE $1$2"),
        Rule(Regex("^Batteriet er lavt: (\\d+)%$"), "The battery is low: $1%", "Akku schwach: $1%"),
        Rule(Regex("^Batteriet er på (\\d+)%$"), "The battery is at $1%", "Akku bei $1%"),
        Rule(Regex("^(\\d+) planer?$"), "$1 schedules", "$1 Zeitpläne"),
        Rule(Regex("^Fejlkode (\\d+)$"), "Error code $1", "Fehlercode $1"),
        Rule(Regex("^Trin (\\d+) af (\\d+)$"), "Step $1 of $2", "Schritt $1 von $2"),
        Rule(Regex("^Knap (\\d+)$"), "Button $1", "Taste $1"),
        Rule(Regex("^G(\\d+) Knap (\\d+)$"), "G$1 Button $2", "G$1 Taste $2"),
        Rule(Regex("^GRUPPE (\\d+)(.*)$"), "GROUP $1$2", "GRUPPE $1$2"),
        Rule(Regex("^Gruppe (\\d+)$"), "Group $1", "Gruppe $1"),
        Rule(Regex("^SLET GRUPPE (\\d+)$"), "DELETE GROUP $1", "GRUPPE $1 LÖSCHEN"),
        Rule(Regex("^Slet gruppe (\\d+)\\?$"), "Delete group $1?", "Gruppe $1 löschen?"),
        Rule(Regex("^Widget (\\d+)$"), "Widget $1", "Widget $1"),
        Rule(Regex("^Rum (\\d+)$"), "Room $1", "Raum $1"),
        Rule(Regex("^Antal knapper: (\\d+)$"), "Number of buttons: $1", "Anzahl der Tasten: $1"),
        Rule(Regex("^Kolonner: (\\d+)$"), "Columns: $1", "Spalten: $1"),
        Rule(Regex("^Farve til knap (\\d+)$"), "Color for button $1", "Farbe für Taste $1"),
        Rule(Regex("^Tekst på knap (\\d+)$"), "Text on button $1", "Text auf Taste $1"),
        Rule(Regex("^Tekststørrelse på knap (\\d+)$"), "Text size on button $1", "Textgröße auf Taste $1"),
        Rule(Regex("^Tale ved tryk på knap (\\d+)$"), "Speech when pressing button $1", "Sprache beim Drücken von Taste $1"),
        Rule(Regex("^Vælg rum på (.*) \\((\\d+) rum, (\\d+) med navn\\)$"), "Choose rooms on $1 ($2 rooms, $3 named)", "Räume wählen auf $1 ($2 Räume, $3 mit Namen)"),
        Rule(Regex("^(\\d+) rutiner fundet$"), "$1 routines found", "$1 Routinen gefunden"),
        Rule(Regex("^batteri (\\d+)%$"), "battery $1%", "Akku $1%"),
        Rule(Regex("^fejlkode (\\d+)$"), "error code $1", "Fehlercode $1"),
        Rule(Regex("^(.*) \\((\\d+) af (\\d+)\\)$"), "$1 ($2 of $3)", "$1 ($2 von $3)"),
        Rule(Regex("^(.*) \\((\\d+) knapper\\)$"), "$1 ($2 buttons)", "$1 ($2 Tasten)")
    )

    private val sorted: List<Map.Entry<String, Pair<String, String>>> by lazy {
        Dict.D.entries.filter { it.key.length >= 6 }.sortedByDescending { it.key.length }
    }

    private fun pick(p: Pair<String, String>): String = if (code == "en") p.first else p.second

    fun tr(s: String): String {
        if (code == "da" || s.isEmpty()) return s
        Dict.D[s]?.let { return pick(it) }
        for (r in RULES) {
            if (r.re.matches(s)) return s.replace(r.re, if (code == "en") r.en else r.de)
        }
        if (s.contains("\n")) {
            return s.split("\n").joinToString("\n") { tr(it) }
        }
        val c = s.indexOf(": ")
        if (c > 0) {
            val l = s.substring(0, c)
            val r = s.substring(c + 2)
            val tl = tr(l)
            val trr = tr(r)
            if (tl != l || trr != r) return "$tl: $trr"
        }
        val k = s.indexOf(", ")
        if (k > 0) {
            val l = s.substring(0, k)
            val r = s.substring(k + 2)
            val tl = tr(l)
            val trr = tr(r)
            if (tl != l || trr != r) return "$tl, $trr"
        }
        var out = s
        for (e in sorted) {
            if (out.contains(e.key)) out = out.replace(e.key, pick(e.value))
        }
        return out
    }
}

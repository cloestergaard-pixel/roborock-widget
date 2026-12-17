package dk.roborockwidget

/** Fejlkoder fra støvsugeren (dansk grundtekst, oversættes via ordbogen). */
object ErrorCodes {
    private val MAP = mapOf(
        1 to "Laserafstandssensor fejl", 2 to "Kollisionssensor fejl", 3 to "Hjul svæver (løftet op)",
        4 to "Afgrundssensor fejl", 5 to "Hovedbørsten sidder fast", 6 to "Sidebørsten sidder fast",
        7 to "Hjulene sidder fast", 8 to "Støvsugeren sidder fast", 9 to "Støvbeholderen mangler",
        10 to "Filteret er tilstoppet", 11 to "Magnetfelt registreret", 12 to "Batteriet er næsten fladt",
        13 to "Opladningsproblem", 14 to "Batterifejl", 15 to "Væg-sensor er snavset",
        16 to "Støvsugeren hælder", 17 to "Sidebørste fejl", 18 to "Blæser fejl",
        19 to "Ladestationen har ikke strøm", 20 to "Optisk sensor er snavset", 21 to "Forreste kofanger er trykket ind",
        22 to "Ladestationens markør fejl", 23 to "Kunne ikke finde hjem til ladestationen", 24 to "Forbudt zone registreret"
    )

    /** Koder, hvor støvsugeren typisk sidder fast. */
    val STUCK = setOf(3, 5, 6, 7, 8, 16, 21)

    fun text(code: Int): String = MAP[code]?.let { Lang.tr(it) } ?: (Lang.tr("Fejlkode") + " $code")
}

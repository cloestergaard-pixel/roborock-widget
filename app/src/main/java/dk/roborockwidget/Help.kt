package dk.roborockwidget

/** Hjælpetekster på de tre sprog. */
object Help {
    fun sections(): List<Pair<String, String>> = when (Lang.code) {
        "en" -> listOf(
            "What can the app do?" to "Roborock widgets with big, clear buttons on your home screen. Start, pause, send home, find, clean chosen rooms and more.",
            "Get started" to "Press SETUP GUIDE on the main page. It takes you through language, colors, login, vacuum and buttons, one step at a time.",
            "Add a widget" to "Press and hold on the home screen, choose Widgets, then Roborock, and drag it out. Choose the buttons and press SAVE. Each widget has its own settings, so you can have several.",
            "The buttons" to "Press a button to run it. The app says what it does. With the magnifier on, the button grows first and only the next press starts it. Press CLOSE to cancel.",
            "Advanced" to "Switch on ADVANCED FEATURES to get groups, headings, colors, columns, text size, rooms, mop and more. Switch it off again to keep things simple.",
            "If something goes wrong" to "Press UPDATE VACUUMS AND ROOMS, or log in again with LOG IN / CHANGE ACCOUNT. Check that the vacuum is online in the Roborock app."
        )
        "de" -> listOf(
            "Was kann die App?" to "Roborock-Widgets mit großen, klaren Tasten auf dem Startbildschirm. Starten, pausieren, zur Ladestation schicken, finden, bestimmte Räume reinigen und mehr.",
            "Los geht's" to "Tippen Sie auf der Startseite auf EINRICHTUNGSASSISTENT. Er führt Sie Schritt für Schritt durch Sprache, Farben, Anmeldung, Staubsauger und Tasten.",
            "Widget hinzufügen" to "Halten Sie den Startbildschirm gedrückt, wählen Sie Widgets und dann Roborock, und ziehen Sie es heraus. Wählen Sie die Tasten und tippen Sie auf SPEICHERN. Jedes Widget hat eigene Einstellungen, Sie können also mehrere haben.",
            "Die Tasten" to "Tippen Sie auf eine Taste, um sie auszuführen. Die App sagt, was sie tut. Mit eingeschalteter Lupe wird die Taste zuerst groß, und erst der nächste Tipp startet sie. Mit SCHLIESSEN brechen Sie ab.",
            "Erweitert" to "Schalten Sie ERWEITERTE FUNKTIONEN ein für Gruppen, Überschriften, Farben, Spalten, Textgröße, Räume, Wischen und mehr. Schalten Sie sie wieder aus, um es einfach zu halten.",
            "Wenn etwas schiefgeht" to "Tippen Sie auf STAUBSAUGER UND RÄUME AKTUALISIEREN oder melden Sie sich mit ANMELDEN / KONTO WECHSELN neu an. Prüfen Sie in der Roborock-App, ob der Staubsauger online ist."
        )
        else -> listOf(
            "Hvad kan appen?" to "Roborock-widgets med store, tydelige knapper på hjemmeskærmen. Start, pause, send hjem, find, rengør bestemte rum og meget mere.",
            "Kom i gang" to "Tryk på OPSÆTNINGSGUIDE på forsiden. Den fører dig gennem sprog, farver, login, støvsuger og knapper, ét trin ad gangen.",
            "Tilføj en widget" to "Hold fingeren på hjemmeskærmen, vælg Widgets og derefter Roborock, og træk den ud. Vælg knapperne, og tryk GEM. Hver widget har sine egne indstillinger, så du kan have flere.",
            "Knapperne" to "Tryk på en knap for at køre den. Appen siger, hvad den gør. Med lup slået til bliver knappen først stor, og først næste tryk starter den. Tryk LUK for at fortryde.",
            "Avanceret" to "Slå AVANCEREDE FUNKTIONER til for grupper, overskrifter, farver, kolonner, tekststørrelse, rum, mop og mere. Slå det fra igen for at holde det enkelt.",
            "Hvis noget går galt" to "Tryk OPDATÉR STØVSUGERE OG RUM, eller log ind igen med LOG IND / SKIFT KONTO. Tjek i Roborock-appen, at støvsugeren er online."
        )
    }
}

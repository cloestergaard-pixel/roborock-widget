package dk.roborockwidget

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 80, 40, 40)
        }
        fun readyText(): String {
            val d = Rr.devices(p)
            return if (d.isEmpty()) "Ikke logget ind endnu."
            else "Klar. Støvsugere: " + d.joinToString(", ") { it.name } +
                "\n\nTilføj widget: hold fingeren på hjemmeskærmen, vælg Widgets og derefter Roborock. " +
                "Hver widget får sine egne indstillinger."
        }
        val status = Ui.body(this, readyText()).apply { textSize = 26f }
        fun say(t: String) = runOnUiThread { status.text = Lang.tr(t) }

        val email = Ui.input(this, "Din Roborock e-mail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        email.setText(p.getString("email", ""))
        val code = Ui.input(this, "Kode fra e-mail", InputType.TYPE_CLASS_NUMBER)
        val send = Ui.button(this, "1. SEND KODE")
        val login = Ui.button(this, "2. LOG IND")
        val test = Ui.button(this, "TEST VIBRATION")
        val fb = Ui.button(this, "")
        fun fbUpdate() {
            val on = p.getBoolean("fb", true)
            fb.text = Lang.tr(if (on) "LYD OG VIBRATION: TIL" else "LYD OG VIBRATION: FRA")
            fb.setBackgroundColor(if (on) Ui.GREEN else Ui.RED)
        }
        fbUpdate()
        fb.setOnClickListener {
            p.edit().putBoolean("fb", !p.getBoolean("fb", true)).apply()
            fbUpdate()
            Fb.tap(this)
        }
        test.setOnClickListener { say(Fb.test(this)) }
        val speak = Ui.button(this, "")
        fun speakUpdate() {
            val on = p.getBoolean("speak", true)
            speak.text = Lang.tr(if (on) "TALE TILBAGEMELDING: TIL" else "TALE TILBAGEMELDING: FRA")
            speak.setBackgroundColor(if (on) Ui.GREEN else Ui.RED)
        }
        speakUpdate()
        speak.setOnClickListener {
            p.edit().putBoolean("speak", !p.getBoolean("speak", true)).apply()
            speakUpdate()
            Fb.tap(this)
        }

        send.setOnClickListener {
            Fb.tap(this)
            val e = email.text.toString().trim()
            if (e.isEmpty()) { say("Skriv din e-mail først."); return@setOnClickListener }
            say("Sender kode...")
            Thread {
                try {
                    Rr.sendCode(p, e)
                    say("Kode sendt til $e. Skriv koden fra den NYESTE e-mail ovenfor, og tryk 2. LOG IND. Tryk ikke SEND KODE igen, medmindre mailen ikke kommer.")
                } catch (ex: Exception) { say("Fejl: " + (ex.message ?: "ukendt")) }
            }.start()
        }
        login.setOnClickListener {
            Fb.tap(this)
            val c = code.text.toString().trim()
            if (c.isEmpty()) { say("Skriv koden fra e-mailen først."); return@setOnClickListener }
            say("Logger ind... (kan tage et par sekunder)")
            Thread {
                try { Rr.login(p, c); say(readyText()) }
                catch (ex: Exception) { say("Fejl: " + (ex.message ?: "ukendt")) }
            }.start()
        }

        val refresh = Ui.button(this, "OPDATÉR STØVSUGERE OG RUM")
        refresh.setOnClickListener {
            Fb.tap(this)
            say("Henter...")
            Thread {
                try { val t = Rr.refreshHome(p); say("Opdateret: $t") }
                catch (ex: Exception) { say("Fejl: " + (ex.message ?: "ukendt")) }
            }.start()
        }
        val langBtn = Ui.button(this, "SPROG / LANGUAGE: " + Lang.name(), Color.WHITE)
        langBtn.setOnClickListener {
            Fb.tap(this)
            Ui.pick(this, "Sprog / Language", Lang.names) { i -> Lang.set(this, Lang.codes[i]); recreate() }
        }
        val voice = Ui.button(this, "🎤 TALESTYRING")
        voice.setOnClickListener { Fb.tap(this); startActivity(android.content.Intent(this, VoiceSettingsActivity::class.java)) }
        root.addView(Ui.title(this, "Roborock"))
        root.addView(voice)
        root.addView(Ui.label(this, "E-mail")); root.addView(email)
        root.addView(send)
        root.addView(Ui.label(this, "Kode")); root.addView(code)
        root.addView(login)
        root.addView(refresh)
        root.addView(test)
        root.addView(speak)
        root.addView(langBtn)
        root.addView(fb)
        root.addView(status)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })
    }
}

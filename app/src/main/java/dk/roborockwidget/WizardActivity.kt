package dk.roborockwidget

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

/** Opsætningsguide: små trin, ét valg ad gangen. */
class WizardActivity : Activity() {
    private lateinit var p: SharedPreferences
    private lateinit var root: LinearLayout
    private var step = 0
    private val last = 6
    private var relogin = false
    private var msg = ""
    private var email = ""
    private var code = ""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        step = intent.getIntExtra("step", 0).coerceIn(0, last)
        relogin = intent.getBooleanExtra("relogin", false)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            Theme.applyBg(this)
            setPadding(36, 70, 36, 50)
        }
        setContentView(ScrollView(this).apply { Theme.applyBg(this); isFillViewport = true; addView(root) })
        show()
    }

    private fun btn(t: String, bg: Int = Ui.YELLOW, h: Int = 170, click: () -> Unit) = Ui.button(this, t, bg, h).apply {
        setOnClickListener { Fb.tap(this@WizardActivity); click() }
    }

    private fun choiceButton(t: String, selected: Boolean, click: () -> Unit) =
        btn(if (selected) "✔ $t" else t, if (selected) Ui.GREEN else Theme.neutral, 200, click)

    private fun onOff(label: String, key: String, def: Boolean) =
        btn("$label: " + if (p.getBoolean(key, def)) "TIL" else "FRA", if (p.getBoolean(key, def)) Ui.GREEN else Ui.RED, 170) {
            p.edit().putBoolean(key, !p.getBoolean(key, def)).apply(); show()
        }

    private fun progress() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 14, 0, 6) }
        for (i in 0..last) {
            row.addView(android.view.View(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = 12f
                    setColor(if (i <= step) Theme.accent else Theme.panel)
                }
                layoutParams = LinearLayout.LayoutParams(0, 18, 1f).apply { setMargins(4, 0, 4, 0) }
            })
        }
        root.addView(row)
    }

    private fun show() {
        root.removeAllViews()
        Theme.applyBg(root)
        root.addView(Ui.sub(this, "Trin ${step + 1} af ${last + 1}"))
        progress()
        when (step) {
            0 -> stepWelcome()
            1 -> stepLogin()
            2 -> stepVacuum()
            3 -> stepButtons()
            4 -> stepLupSpeech()
            5 -> stepMode()
            else -> stepWidget()
        }
        if (msg.isNotEmpty()) {
            val c = Ui.card(this)
            c.addView(Ui.body(this, msg).apply { setPadding(0, 22, 0, 0) })
            root.addView(c)
        }
        // spacer + navigation
        root.addView(android.view.View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 30, 0, 0) }
        fun navBtn(t: String, bg: Int, click: () -> Unit) = Ui.button(this, t, bg, 190).apply {
            layoutParams = LinearLayout.LayoutParams(0, 190, 1f).apply { setMargins(6, 0, 6, 0) }
            setOnClickListener { Fb.tap(this@WizardActivity); click() }
        }
        if (step > 0) nav.addView(navBtn("← TILBAGE", Theme.neutral) { step--; msg = ""; show() })
        else nav.addView(navBtn("LUK", Theme.neutral) { finish() })
        if (step < last) nav.addView(navBtn("NÆSTE →", Ui.YELLOW) { next() })
        else nav.addView(navBtn("✔ FÆRDIG", Ui.GREEN) {
            p.edit().putBoolean("wizard_done", true).apply(); finish()
        })
        root.addView(nav)
    }

    private fun next() {
        if (step == 1 && Rr.devices(p).isEmpty()) {
            msg = Lang.tr("Log ind først, så kan du gå videre.")
            show(); return
        }
        msg = ""; step++; show()
    }

    // ---------- trin ----------
    private fun stepWelcome() {
        root.addView(Ui.title(this, "Velkommen"))
        root.addView(Ui.body(this, "Vi sætter appen op i få trin. Du kan altid ændre det bagefter."))
        val c = Ui.card(this)
        c.addView(Ui.label(this, "Sprog").apply { setPadding(0, 22, 0, 4) })
        c.addView(btn("SPROG / LANGUAGE: " + Lang.name(), Ui.YELLOW) {
            Ui.pick(this, "Sprog / Language", Lang.names) { i ->
                Lang.set(this, Lang.codes[i]); intent.putExtra("step", step); recreate()
            }
        })
        c.addView(Ui.label(this, "Skin").apply { setPadding(0, 22, 0, 4) })
        c.addView(Ui.sub(this, Lang.tr("Valgt skin") + ": " + Lang.tr(Theme.cur.name)))
        for (g in listOf(0, 1)) {
            c.addView(btn(if (g == 0) "ALMINDELIGE SKINS (FARVERIGE)" else "HØJ KONTRAST (ÆLDRE OG SVAGTSYNEDE)", if (g == 0) Ui.YELLOW else Theme.neutral) {
                val ix = Theme.indices(g)
                Ui.pick(this, "Skin", ix.map { Theme.ALL[it].name }, ix.map { Theme.ALL[it].bg }.toIntArray()) { i ->
                    Theme.set(this, ix[i]); intent.putExtra("step", step); recreate()
                }
            })
        }
        root.addView(c)
    }

    private fun stepLogin() {
        root.addView(Ui.title(this, "Log ind på din Roborock-konto"))
        val devs = Rr.devices(p)
        if (devs.isNotEmpty() && !relogin) {
            val c = Ui.card(this)
            c.addView(Ui.label(this, "✔ Du er logget ind").apply { setPadding(0, 22, 0, 4) })
            c.addView(Ui.body(this, "Støvsugere: " + devs.joinToString(", ") { it.name }).apply { setPadding(0, 0, 0, 0) })
            c.addView(btn("LOG IND PÅ EN ANDEN KONTO", Theme.neutral) { relogin = true; show() })
            root.addView(c)
            return
        }
        root.addView(Ui.body(this, "Du får en kode på e-mail. Den bruges kun én gang."))
        val c = Ui.card(this)
        val emailIn = Ui.input(this, "Din Roborock e-mail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        emailIn.setText(if (email.isNotEmpty()) email else (p.getString("email", "") ?: ""))
        val codeIn = Ui.input(this, "Kode fra e-mail", InputType.TYPE_CLASS_NUMBER)
        codeIn.setText(code)
        c.addView(Ui.label(this, "E-mail").apply { setPadding(0, 22, 0, 8) })
        c.addView(emailIn)
        c.addView(btn("1. SEND KODE") {
            val e = emailIn.text.toString().trim()
            email = e
            if (e.isEmpty()) { msg = Lang.tr("Skriv din e-mail først."); show(); return@btn }
            msg = Lang.tr("Sender kode...")
            show()
            Thread {
                val m = try {
                    Rr.sendCode(p, e)
                    Lang.tr("Kode sendt til ") + e + ". " + Lang.tr("Skriv koden fra den NYESTE e-mail ovenfor, og tryk 2. LOG IND. Tryk ikke SEND KODE igen, medmindre mailen ikke kommer.")
                } catch (ex: Exception) { Lang.tr("Fejl") + ": " + Lang.tr(ex.message ?: "ukendt") }
                runOnUiThread { msg = m; show() }
            }.start()
        })
        c.addView(Ui.label(this, "Kode").apply { setPadding(0, 22, 0, 8) })
        c.addView(codeIn)
        c.addView(btn("2. LOG IND", Ui.GREEN) {
            val k = codeIn.text.toString().trim()
            code = k
            if (k.isEmpty()) { msg = Lang.tr("Skriv koden fra e-mailen først."); show(); return@btn }
            msg = Lang.tr("Logger ind... (kan tage et par sekunder)")
            show()
            Thread {
                val m = try { Rr.login(p, k); relogin = false; code = ""; "" }
                catch (ex: Exception) { Lang.tr("Fejl") + ": " + Lang.tr(ex.message ?: "ukendt") }
                runOnUiThread { msg = m; show() }
            }.start()
        })
        root.addView(c)
    }

    private fun stepVacuum() {
        root.addView(Ui.title(this, "Vælg støvsuger"))
        val devs = Rr.devices(p)
        if (devs.isEmpty()) { root.addView(Ui.body(this, "Log ind først, så kan du gå videre.")); return }
        root.addView(Ui.body(this, if (devs.size > 1) "Hvilken støvsuger skal nye widgets bruge som standard?" else "Din støvsuger:"))
        val cur = p.getString("defdev", null)?.takeIf { d -> devs.any { it.duid == d } } ?: devs[0].duid
        val c = Ui.card(this)
        for (dv in devs) {
            c.addView(choiceButton(dv.name, dv.duid == cur) { p.edit().putString("defdev", dv.duid).apply(); show() })
        }
        root.addView(c)
    }

    private fun stepButtons() {
        root.addView(Ui.title(this, "Hvilke knapper vil du starte med?"))
        root.addView(Ui.body(this, "Det er bare et forslag. Du kan ændre alt, når du laver widgetten."))
        val cur = p.getInt("preset", 0)
        val c = Ui.card(this)
        Cfg.PRESET_NAMES.forEachIndexed { i, n -> c.addView(choiceButton(n, i == cur) { p.edit().putInt("preset", i).apply(); show() }) }
        root.addView(c)
    }

    private fun stepLupSpeech() {
        root.addView(Ui.title(this, "Lup og tale"))
        val c = Ui.card(this)
        c.addView(Ui.sub(this, "Lup: Når du trykker på en knap, bliver den enorm, og først næste tryk starter noget. Godt, hvis man let rammer forkert.").apply { setPadding(0, 22, 0, 6) })
        c.addView(onOff("LUP", "defmag", false))
        c.addView(Ui.sub(this, "Tale: Appen siger højt, hvad den gør, fx \"Starter støvsugning\".").apply { setPadding(0, 22, 0, 6) })
        c.addView(onOff("TALE TILBAGEMELDING", "speak", true))
        c.addView(Ui.sub(this, "Lyd og vibration: et kort stød og et bip, når du trykker.").apply { setPadding(0, 22, 0, 6) })
        c.addView(onOff("LYD OG VIBRATION", "fb", true))
        root.addView(c)
    }

    private fun stepMode() {
        root.addView(Ui.title(this, "Enkel eller avanceret?"))
        val adv = p.getBoolean("adv", false)
        val c = Ui.card(this)
        c.addView(choiceButton("ENKEL (anbefales)", !adv) { p.edit().putBoolean("adv", false).apply(); show() })
        c.addView(Ui.sub(this, "Få valg: støvsuger, antal knapper og hvad hver knap gør."))
        c.addView(choiceButton("AVANCERET", adv) { p.edit().putBoolean("adv", true).apply(); show() })
        c.addView(Ui.sub(this, "Grupper, farver, overskrifter, tekststørrelse, rum, mop og meget mere. Du kan skifte når som helst."))
        root.addView(c)
    }

    private fun stepWidget() {
        root.addView(Ui.title(this, "Tilføj widget på hjemmeskærmen"))
        val c = Ui.card(this)
        listOf(
            "1. Hold fingeren på en tom plads på hjemmeskærmen.",
            "2. Tryk på Widgets, og find Roborock.",
            "3. Træk widgetten ud på skærmen. Den får de valg, du lige har lavet.",
            "4. Tryk GEM i indstillingerne."
        ).forEach { c.addView(Ui.body(this, it).apply { setPadding(0, 18, 0, 0) }) }
        root.addView(c)
        root.addView(Ui.body(this, "Tryk FÆRDIG, når du er klar."))
    }
}

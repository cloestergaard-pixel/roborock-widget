package dk.roborockwidget

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var p: SharedPreferences
    private var note = ""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            Theme.applyBg(this)
            setPadding(36, 80, 36, 60)
        }
        setContentView(ScrollView(this).apply { Theme.applyBg(this); addView(root) })
        build()
        Monitor.schedule(this)
        if (!p.getBoolean("wizard_done", false) && Rr.devices(p).isEmpty() && b == null) {
            startActivity(Intent(this, WizardActivity::class.java))
        }
    }

    override fun onResume() { super.onResume(); if (::root.isInitialized) build() }

    private fun btn(t: String, bg: Int = Ui.YELLOW, click: () -> Unit) = Ui.button(this, t, bg, 170).apply {
        setOnClickListener { Fb.tap(this@MainActivity); click() }
    }

    private fun pickSkin(group: Int) {
        val ix = Theme.indices(group)
        Ui.pick(this, "Skin", ix.map { Theme.ALL[it].name }, ix.map { Theme.ALL[it].bg }.toIntArray()) { i ->
            Theme.set(this, ix[i]); recreate()
        }
    }

    private fun onOff(label: String, key: String, def: Boolean) =
        btn("$label: " + if (p.getBoolean(key, def)) "TIL" else "FRA", if (p.getBoolean(key, def)) Ui.GREEN else Ui.RED) {
            val nv = !p.getBoolean(key, def)
            p.edit().putBoolean(key, nv).apply()
            if (key == "show_status") StatusLine.refreshWidgets(this)
            if (key == "alerts") {
                if (nv && android.os.Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 3)
                }
                Monitor.schedule(this)
            }
            build()
        }

    private fun build() {
        root.removeAllViews()
        Theme.applyBg(root)
        root.addView(Ui.title(this, "Roborock"))
        root.addView(Ui.sub(this, "Styr din støvsuger med store, tydelige knapper"))

        val crash = CrashLog.last(this)
        if (crash.isNotBlank()) {
            val cc = Ui.card(this)
            cc.addView(Ui.label(this, "⚠ Sidste fejl (send til udvikler)").apply { setPadding(0, 22, 0, 4) })
            cc.addView(android.widget.TextView(this).apply { text = crash; textSize = 12f; setTextIsSelectable(true); setTextColor(android.graphics.Color.BLACK) })
            cc.addView(btn("RYD FEJL", Theme.neutral) { CrashLog.clear(this); build() })
            root.addView(cc)
        }

        val devs = Rr.devices(p)
        val status = Ui.card(this)
        if (devs.isEmpty()) {
            status.addView(Ui.body(this, "Du er ikke logget ind endnu.").apply { setPadding(0, 22, 0, 0) })
            status.addView(btn("▶ OPSÆTNINGSGUIDE (TRIN FOR TRIN)", Ui.GREEN) { startActivity(Intent(this, WizardActivity::class.java)) })
        } else {
            status.addView(Ui.label(this, "✔ Klar").apply { setPadding(0, 22, 0, 4) })
            status.addView(Ui.body(this, "Støvsugere: " + devs.joinToString(", ") { it.name }).apply { setPadding(0, 0, 0, 0) })
            status.addView(btn("🗺 KORT OVER HJEMMET", Ui.GREEN) { startActivity(Intent(this, MapActivity::class.java).putExtra("duid", devs.first().duid)) })
            status.addView(btn("OPSÆTNINGSGUIDE (TRIN FOR TRIN)", Theme.neutral) { startActivity(Intent(this, WizardActivity::class.java)) })
        }
        root.addView(status)

        val how = Ui.card(this)
        how.addView(Ui.label(this, "Tilføj widget").apply { setPadding(0, 22, 0, 4) })
        how.addView(Ui.body(this, "Hold fingeren på hjemmeskærmen, vælg Widgets og derefter Roborock. Hver widget får sine egne indstillinger.").apply { setPadding(0, 0, 0, 0) })
        root.addView(how)

        if (note.isNotEmpty()) {
            val n = Ui.card(this)
            n.addView(Ui.body(this, note).apply { setPadding(0, 22, 0, 0) })
            root.addView(n)
        }

        root.addView(Ui.section(this, "Konto"))
        val acc = Ui.card(this)
        acc.addView(btn("LOG IND / SKIFT KONTO") { startActivity(Intent(this, WizardActivity::class.java).putExtra("step", 1).putExtra("relogin", true)) })
        acc.addView(btn("OPDATÉR STØVSUGERE OG RUM", Theme.neutral) {
            note = Lang.tr("Henter..."); build()
            Thread {
                val m = try { Lang.tr("Opdateret") + ": " + Rr.refreshHome(p) } catch (ex: Exception) { Lang.tr("Fejl") + ": " + Lang.tr(ex.message ?: "ukendt") }
                runOnUiThread { note = m; build() }
            }.start()
        })
        root.addView(acc)

        root.addView(Ui.section(this, "Udseende og sprog"))
        val look = Ui.card(this)
        look.addView(Ui.sub(this, Lang.tr("Valgt skin") + ": " + Lang.tr(Theme.cur.name)))
        look.addView(btn("ALMINDELIGE SKINS (FARVERIGE)") { pickSkin(0) })
        look.addView(btn("HØJ KONTRAST (ÆLDRE OG SVAGTSYNEDE)", Theme.neutral) { pickSkin(1) })
        look.addView(btn("SPROG / LANGUAGE: " + Lang.name(), Theme.neutral) {
            Ui.pick(this, "Sprog / Language", Lang.names) { i -> Lang.set(this, Lang.codes[i]); recreate() }
        })
        root.addView(look)

        root.addView(Ui.section(this, "Lyd og tale"))
        val snd = Ui.card(this)
        snd.addView(onOff("TALE TILBAGEMELDING", "speak", true))
        snd.addView(onOff("LYD OG VIBRATION", "fb", true))
        snd.addView(btn("TEST VIBRATION", Theme.neutral) { note = Fb.test(this); build() })
        root.addView(snd)

        root.addView(Ui.section(this, "Notifikationer"))
        val al = Ui.card(this)
        al.addView(onOff("NOTIFIKATIONER", "alerts", true))
        al.addView(onOff("Når rengøringen er færdig", "al_done", true))
        al.addView(onOff("Når den sidder fast eller har en fejl", "al_err", true))
        al.addView(onOff("Når batteriet er lavt", "al_batt", true))
        al.addView(onOff("Når støvsugeren ikke svarer", "al_off", true))
        al.addView(onOff("TALE VED NOTIFIKATIONER", "al_speak", false))
        al.addView(onOff("STATUS PÅ WIDGET", "show_status", true))
        al.addView(btn("SEND TEST-NOTIFIKATION", Theme.neutral) {
            Alerts.notify(this, 9001, "🔔", "Test af notifikation", "Sådan ser en notifikation ud.")
        })
        al.addView(Ui.sub(this, "Tjekker hvert 15. minut, mens telefonen har internet. Stor tekst bruges med høj kontrast-skins."))
        root.addView(al)

        root.addView(Ui.section(this, "Avanceret"))
        val adv = Ui.card(this)
        adv.addView(onOff("AVANCEREDE FUNKTIONER", "adv", false))
        adv.addView(Ui.sub(this, "Giver grupper, farver, overskrifter, flere funktioner og meget mere, når du indstiller en widget."))
        adv.addView(btn("🎤 TALESTYRING", Theme.neutral) { startActivity(Intent(this, VoiceSettingsActivity::class.java)) })
        root.addView(adv)

        root.addView(btn("❓ HJÆLP", Theme.neutral) { startActivity(Intent(this, HelpActivity::class.java)) })
    }
}

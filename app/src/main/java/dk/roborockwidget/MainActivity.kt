package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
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
        // Sikker tilstand: lukkede appen to gange i træk under opstart, nulstilles udseende og skærmretning
        val tries = p.getInt("boot_try", 0)
        if (tries >= 2) {
            p.edit().putInt("theme", 0).putInt("orient", 0).putBoolean("theme_v2", true).apply()
            try { Theme.idx = 0 } catch (_: Throwable) {}
        }
        p.edit().putInt("boot_try", tries + 1).apply()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            Theme.applyBg(this)
            setPadding(36, 80, 36, 60)
        }
        setContentView(ScrollView(this).apply { Theme.applyBg(this); addView(root) })
        build()
        p.edit().putInt("boot_try", 0).apply()
        try { Monitor.schedule(this) } catch (t: Throwable) { CrashLog.save(this, t) }
        if (Backup.presetPending(this, p)) {
            android.app.AlertDialog.Builder(this, Theme.dialog)
                .setTitle(Lang.tr("Færdig opsætning fundet"))
                .setMessage(Lang.tr("Denne installationsfil indeholder en færdig opsætning. Skal den erstatte den opsætning, der er på telefonen nu? Dit nuværende login beholdes, hvis filen ikke har et."))
                .setPositiveButton(Lang.tr("JA, ERSTAT")) { _, _ -> Backup.applyPreset(this, true); recreate() }
                .setNegativeButton(Lang.tr("NEJ, BEHOLD MIN")) { _, _ -> Backup.declinePreset(this) }
                .setCancelable(false).show()
        }
        if (!p.getBoolean("wizard_done", false) && Rr.devices(p).isEmpty() && b == null) {
            startActivity(Intent(this, WizardActivity::class.java))
        }
    }

    override fun onResume() { super.onResume(); if (::root.isInitialized) build() }

    private fun btn(t: String, bg: Int = Ui.YELLOW, click: () -> Unit) = Ui.button(this, t, bg, 170).apply {
        setOnClickListener { Fb.tap(this@MainActivity); click() }
    }

    /** To knapper ved siden af hinanden (manual-udseendet). */
    private fun pairRow(a: Button, b: Button) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        listOf(a, b).forEach { x -> addView(x, LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 6; rightMargin = 6; topMargin = 0 }) }
        layoutParams = LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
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

    /** Opbygger hovedskærmen. Går noget galt, vises fejlen her i stedet for, at appen lukker. */
    private fun build() {
        try {
            buildInner()
        } catch (t: Throwable) {
            CrashLog.save(this, t)
            try {
                root.removeAllViews()
                root.addView(android.widget.TextView(this).apply {
                    text = "Der skete en fejl i appen. Tryk DEL FEJL og send teksten.\n\n" + android.util.Log.getStackTraceString(t).take(1500)
                    textSize = 14f; setTextColor(android.graphics.Color.WHITE); setTextIsSelectable(true)
                })
                root.addView(Ui.button(this, "DEL FEJL", Ui.BLUE).apply {
                    setOnClickListener {
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, CrashLog.all(this@MainActivity))
                        }, "Del fejl"))
                    }
                })
                root.addView(Ui.button(this, "PRØV IGEN", Theme.neutral).apply { setOnClickListener { build() } })
            } catch (_: Throwable) {}
        }
    }

    private fun buildInner() {
        root.removeAllViews()
        Theme.applyBg(root)
        root.addView(Ui.title(this, "Roborock"))
        root.addView(Ui.sub(this, "Styr din støvsuger med store, tydelige knapper"))

        if (Backup.locked(p)) { buildLocked(); return }

        val devs = Rr.devices(p)
        addGettingStarted(devs.isNotEmpty())
        val status = Ui.card(this)
        if (devs.isEmpty()) {
            status.addView(Ui.body(this, "Du er ikke logget ind endnu.").apply { setPadding(0, 22, 0, 0) })
            status.addView(btn("▶ OPSÆTNINGSGUIDE (TRIN FOR TRIN)", Ui.GREEN) { startActivity(Intent(this, WizardActivity::class.java)) })
        } else {
            status.addView(Ui.label(this, "✔ Klar").apply { setPadding(0, 22, 0, 4) })
            status.addView(Ui.body(this, "Støvsugere: " + devs.joinToString(", ") { it.name }).apply { setPadding(0, 0, 0, 0) })
            status.addView(btn("🔄 OPDATÉR LISTEN OVER STØVSUGERE", Theme.neutral) { refreshDevices() })
            val sline = StatusLine.text(p, devs.first().duid)
            if (sline != null) status.addView(Ui.body(this, "📋 $sline").apply { setPadding(0, 16, 0, 0) })
            StatusLine.warnings(p, devs.first().duid).forEach { status.addView(Ui.body(this, it).apply { setPadding(0, 6, 0, 0); setTextColor(0xFFFF5252.toInt()) }) }
            if (p.getBoolean("tank_" + devs.first().duid, false)) {
                status.addView(btn("✔ JEG HAR TØMT TANKEN", Ui.GREEN) {
                    p.edit().putBoolean("tank_" + devs.first().duid, false).apply(); StatusLine.refreshWidgets(this); build()
                })
            }
            status.addView(btn("↻ HENT STATUS NU", Theme.neutral) {
                note = Lang.tr("Henter..."); build()
                Thread {
                    try {
                        val dv = devs.first().duid
                        Rr.statusInfo(p, dv)?.let { st -> StatusLine.save(p, dv, st.state, st.battery); StatusLine.saveExtra(p, dv, st) }
                        Rr.refreshPlanSummary(p, dv)
                    } catch (_: Exception) {}
                    StatusLine.refreshWidgets(this)
                    runOnUiThread { note = ""; build() }
                }.start()
            })
            val schedGo = { startActivity(Intent(this, ScheduleActivity::class.java).putExtra("duid", devs.first().duid)) }
            val mapGo = { startActivity(Intent(this, MapActivity::class.java).putExtra("duid", devs.first().duid)) }
            if (Theme.isManual) {
                status.addView(pairRow(btn("📅 TIDSPLAN", Theme.neutral) { schedGo() }, btn("🗺 KORT", Ui.BLUE) { mapGo() }).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 14 })
            } else {
                status.addView(btn("📅 TIDSPLAN (SE OG ÆNDRE)", Ui.YELLOW) { schedGo() })
            }
            status.addView(btn("STØRRELSE PÅ STATUSLINJE: " + Lang.tr(StatusLine.SIZE_NAMES[p.getInt("statsz", 1).coerceIn(0, 4)]).uppercase(), Theme.neutral) {
                Ui.pick(this, "Størrelse på statuslinjen", StatusLine.SIZE_NAMES) { w -> p.edit().putInt("statsz", w).apply(); StatusLine.refreshWidgets(this); build() }
            })
            if (!Theme.isManual) status.addView(btn("🗺 KORT OVER HJEMMET", Ui.GREEN) { mapGo() })
            status.addView(btn("OPSÆTNINGSGUIDE (TRIN FOR TRIN)", Theme.neutral) { startActivity(Intent(this, WizardActivity::class.java)) })
        }
        root.addView(status)
        addShortcuts()

        val how = Ui.card(this)
        how.addView(Ui.label(this, "Tilføj widget").apply { setPadding(0, 22, 0, 4) })
        how.addView(Ui.body(this, "Hold fingeren på hjemmeskærmen, vælg Widgets og derefter Roborock. Hver widget får sine egne indstillinger.").apply { setPadding(0, 0, 0, 0) })
        how.addView(btn("➕ LÆG EN WIDGET PÅ HJEMMESKÆRMEN", Ui.GREEN) { pinWidget() })
        root.addView(how)

        if (note.isNotEmpty()) {
            val n = Ui.card(this)
            n.addView(Ui.body(this, note).apply { setPadding(0, 22, 0, 0) })
            root.addView(n)
        }

        root.addView(Ui.section(this, "Konto"))
        val acc = Ui.card(this)
        acc.addView(btn("LOG IND / SKIFT KONTO") { startActivity(Intent(this, WizardActivity::class.java).putExtra("step", 1).putExtra("relogin", true)) })
        acc.addView(btn("OPDATÉR STØVSUGERE OG RUM", Theme.neutral) { refreshDevices() })
        root.addView(acc)

        root.addView(Ui.section(this, "Udseende og sprog"))
        val look = Ui.card(this)
        look.addView(Ui.sub(this, Lang.tr("Valgt skin") + ": " + Lang.tr(Theme.cur.name)))
        look.addView(btn("ALMINDELIGE SKINS (FARVERIGE)") { pickSkin(0) })
        look.addView(btn("HØJ KONTRAST (ÆLDRE OG SVAGTSYNEDE)", Theme.neutral) { pickSkin(1) })
        look.addView(btn("SPROG / LANGUAGE: " + Lang.name(), Theme.neutral) {
            Ui.pick(this, "Sprog / Language", Lang.names) { i -> Lang.set(this, Lang.codes[i]); recreate() }
        })
        look.addView(btn("SKÆRMRETNING: " + Lang.tr(Orient.NAMES[Orient.mode(this)]).uppercase(), Theme.neutral) {
            Ui.pick(this, "Skærmretning", Orient.NAMES) { i -> p.edit().putInt("orient", i).apply(); Orient.apply(this); build() }
        })
        look.addView(Ui.sub(this, "Låser appens skærme. Hjemmeskærmen med widgetten styres af telefonen."))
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
        al.addView(onOff("VAND OG VANDTANK", "al_water", true))
        al.addView(btn("SEND TEST-NOTIFIKATION", Theme.neutral) {
            Alerts.notify(this, 9001, "🔔", "Test af notifikation", "Sådan ser en notifikation ud.")
        })
        al.addView(Ui.sub(this, "Tjekker hvert 15. minut, mens telefonen har internet. Stor tekst bruges med høj kontrast-skins."))
        root.addView(al)

        root.addView(Ui.section(this, "Log"))
        val lg = Ui.card(this)
        lg.addView(onOff("LOG OVER RENGØRING OG HÆNDELSER", "log_on", true))
        lg.addView(btn("📋 SE LOGGEN OVER RENGØRING", Ui.YELLOW) { startActivity(Intent(this, LogActivity::class.java)) })
        root.addView(lg)

        root.addView(Ui.section(this, "Flere rum"))
        val fr = Ui.card(this)
        fr.addView(Ui.sub(this, "Som udgangspunkt kan alle rum med navn vælges. Her kan du vælge færre eller flere."))
        fr.addView(btn("🧹 HVILKE RUM KAN VÆLGES", Theme.neutral) { multiRoomsDialog() })
        root.addView(fr)

        root.addView(Ui.section(this, "Kortet"))
        val mc = Ui.card(this)
        mc.addView(Ui.sub(this, "Her ændrer du kortsiden. Selve kortsiden har ingen indstillinger, så man ikke ændrer noget ved en fejl."))
        mc.addView(onOff("LUP PÅ KORTETS KNAPPER", "maplup", false))
        mc.addView(onOff("SPØRG 1 ELLER 2 GANGE, NÅR RUM VÆLGES PÅ KORTET", "maptimes", true))
        mc.addView(btn("⚙ KORTINDSTILLINGER (RUM, LAG, KNAPPER)", Ui.PURPLE.takeIf { Theme.isManual } ?: Theme.neutral) {
            startActivity(Intent(this, MapActivity::class.java).putExtra("duid", Rr.devices(p).firstOrNull()?.duid ?: "").putExtra("settings", true))
        })
        root.addView(mc)

        root.addView(Ui.section(this, "Avanceret"))
        val adv = Ui.card(this)
        adv.addView(onOff("AVANCEREDE FUNKTIONER", "adv", false))
        adv.addView(Ui.sub(this, "Giver grupper, farver, overskrifter, flere funktioner og meget mere, når du indstiller en widget."))
        adv.addView(btn("🎤 TALESTYRING", if (Theme.isManual) Ui.PURPLE else Theme.neutral) { startActivity(Intent(this, VoiceSettingsActivity::class.java)) })
        root.addView(adv)

        root.addView(Ui.section(this, "Lås opsætningen"))
        val lk = Ui.card(this)
        lk.addView(Ui.sub(this, "Når opsætningen er låst, kan indstillinger og widgets ikke ændres ved en fejl. Kort, tidsplan og knapperne virker som normalt. Du kan låse op igen med en knap."))
        lk.addView(btn("🔒 LÅS OPSÆTNINGEN", Ui.RED) { lockDialog() })
        root.addView(lk)

        root.addView(Ui.section(this, "Overfør opsætning til en anden telefon"))
        val tr = Ui.card(this)
        tr.addView(Ui.sub(this, "Lav opsætningen på denne telefon, gem den som en fil, og hent den på en anden telefon. Filen kan også låse den anden telefon, så opsætningen ikke kan ændres ved en fejl."))
        tr.addView(btn("📦 LAV FÆRDIG INSTALLATIONSFIL (APK)", Ui.GREEN) { exportFlow(true) })
        tr.addView(btn("📤 EKSPORTÉR OPSÆTNING (LILLE FIL)", Theme.neutral) { exportFlow(false) })
        tr.addView(btn("📥 IMPORTÉR OPSÆTNING", Theme.neutral) { pickImport() })
        root.addView(tr)

        root.addView(btn("❓ HJÆLP", Theme.neutral) { startActivity(Intent(this, HelpActivity::class.java)) })

        root.addView(Ui.section(this, "Fejllog (app-fejl)"))
        val el = Ui.card(this)
        el.addView(Ui.sub(this, "Til fejlfinding, hvis appen lukker eller opfører sig forkert. Det er ikke loggen over rengøring."))
        val nErr = CrashLog.count(this)
        el.addView(btn("🐞 SE FEJLLOGGEN" + (if (nErr > 0) " ($nErr)" else ""), if (nErr > 0) Ui.ORANGE else Theme.neutral) {
            startActivity(Intent(this, ErrorLogActivity::class.java))
        })
        root.addView(el)
        root.addView(btn("📜 NYHEDER (VERSIONSHISTORIK)", Theme.neutral) { startActivity(Intent(this, ChangelogActivity::class.java)) })
        root.addView(Ui.sub(this, Lang.tr("Version") + " " + Version.name(this)))
    }

    /** Låst telefon: kun det nødvendige, store knapper og ingen indstillinger. */
    private fun buildLocked() {
        val devs = Rr.devices(p)
        val c = Ui.card(this)
        if (devs.isEmpty()) {
            c.addView(Ui.body(this, "Du skal logge ind med Roborock-kontoen, før det virker.").apply { setPadding(0, 22, 0, 0) })
            c.addView(btn("LOG IND", Ui.GREEN) { startActivity(Intent(this, WizardActivity::class.java).putExtra("step", 1).putExtra("relogin", true)) })
        } else {
            c.addView(Ui.label(this, "✔ Klar").apply { setPadding(0, 22, 0, 4) })
            c.addView(Ui.body(this, "Tilføj en widget: hold fingeren på hjemmeskærmen, vælg Widgets og derefter Roborock.").apply { setPadding(0, 0, 0, 0) })
            c.addView(btn("🗺 KORT OVER HJEMMET", Ui.GREEN) { startActivity(Intent(this, MapActivity::class.java).putExtra("duid", devs.first().duid)) })
            c.addView(btn("📅 TIDSPLAN", if (Theme.isManual) Theme.neutral else Ui.YELLOW) { startActivity(Intent(this, ScheduleActivity::class.java).putExtra("duid", devs.first().duid)) })
        }
        root.addView(c)
        root.addView(btn("➕ LÆG EN WIDGET PÅ HJEMMESKÆRMEN", Ui.GREEN) { pinWidget() })
        root.addView(btn("🔓 LÅS OP OPSÆTNING", Theme.neutral) {
            android.app.AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Vil du låse opsætningen op?"))
                .setPositiveButton(Lang.tr("JA, LÅS OP")) { _, _ -> p.edit().putBoolean("locked", false).apply(); build() }
                .setNegativeButton(Lang.tr("ANNULLER"), null).show()
        })
    }

    private fun multiRoomsDialog() {
        val devs = Rr.devices(p)
        if (devs.isEmpty()) { note = Lang.tr("Log ind først"); build(); return }
        fun go(duid: String) {
            Toast.makeText(this, Lang.tr("Henter rum..."), Toast.LENGTH_SHORT).show()
            Thread {
                var rooms: List<Pair<Int, String>> = try {
                    val a = org.json.JSONArray(p.getString("roomlist_$duid", "[]"))
                    (0 until a.length()).map { val o = a.getJSONArray(it); Pair(o.getInt(0), o.getString(1)) }
                } catch (_: Throwable) { emptyList() }
                try {
                    val fresh = Rr.rooms(p, duid)
                    if (fresh.isNotEmpty()) {
                        rooms = fresh
                        val arr = org.json.JSONArray(); fresh.forEach { arr.put(org.json.JSONArray().put(it.first).put(it.second)) }
                        p.edit().putString("roomlist_$duid", arr.toString()).apply()
                    }
                } catch (_: Throwable) {}
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (rooms.isEmpty()) { note = Lang.tr("Kunne ikke hente rum. Støvsugeren skal være online og have et gemt kort."); build(); return@runOnUiThread }
                    val sorted = rooms.sortedBy { if (MultiRooms.isNamed(it.second)) 0 else 1 }
                    val items = sorted.map { if (MultiRooms.isNamed(it.second)) it.second else it.second + " (" + Lang.tr("uden navn") + ")" }.toTypedArray()
                    val checked = BooleanArray(sorted.size) { MultiRooms.allowed(p, duid, sorted[it].first, sorted[it].second) }
                    AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Sæt hak ved de rum, der kan vælges under Flere rum"))
                        .setMultiChoiceItems(items, checked) { _, i, c -> checked[i] = c }
                        .setPositiveButton("OK") { _, _ -> MultiRooms.save(p, duid, sorted, checked.toList()); note = Lang.tr("Gemt"); build() }
                        .setNegativeButton(Lang.tr("ANNULLER"), null).show()
                }
            }.start()
        }
        if (devs.size == 1) go(devs[0].duid) else Ui.pick(this, "Vælg støvsuger", devs.map { it.name }) { go(devs[it].duid) }
    }

    private fun refreshDevices() {
        note = Lang.tr("Henter..."); build()
        Thread {
            val m = try { Rr.refreshDevicesReport(p) } catch (ex: Exception) { Lang.tr("Fejl") + ": " + Lang.tr(ex.message ?: "ukendt") }
            runOnUiThread { note = m; build() }
        }.start()
    }

    private fun lockDialog() {
        android.app.AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Vil du låse opsætningen?"))
            .setPositiveButton(Lang.tr("JA, LÅS")) { _, _ ->
                p.edit().putBoolean("locked", true).apply()
                Toast.makeText(this, Lang.tr("Opsætningen er låst"), Toast.LENGTH_LONG).show(); build()
            }.setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }

    private fun addShortcuts() {
        val c = Ui.card(this)
        c.addView(Ui.label(this, "Genveje").apply { setPadding(0, 22, 0, 4) })
        val log = btn("📋 RENGØRINGSLOG", Ui.YELLOW) { startActivity(Intent(this, LogActivity::class.java)) }
        val lock = btn("🔒 LÅS", Ui.RED) { lockDialog() }
        c.addView(pairRow(log, lock).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 14 })
        root.addView(c)
    }

    private fun addGettingStarted(loggedIn: Boolean) {
        val widgets = try {
            android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetIds(android.content.ComponentName(this, RoborockWidget::class.java)).size
        } catch (_: Throwable) { 1 }
        val notifOk = try {
            (getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).areNotificationsEnabled()
        } catch (_: Throwable) { true }
        if (loggedIn && widgets > 0 && notifOk) return
        val c = Ui.card(this)
        c.addView(Ui.label(this, "Kom i gang").apply { setPadding(0, 22, 0, 4) })
        fun row(done: Boolean, text: String) = c.addView(Ui.body(this, (if (done) "✔ " else "☐ ") + Lang.tr(text)).apply { setPadding(0, 6, 0, 0) })
        row(loggedIn, "1. Log ind")
        row(widgets > 0, "2. Læg en widget på hjemmeskærmen")
        row(notifOk, "3. Slå notifikationer til")
        if (!loggedIn) c.addView(btn("▶ OPSÆTNINGSGUIDE (TRIN FOR TRIN)", Ui.GREEN) { startActivity(Intent(this, WizardActivity::class.java)) })
        else if (widgets == 0) c.addView(btn("➕ LÆG EN WIDGET PÅ HJEMMESKÆRMEN", Ui.GREEN) { pinWidget() })
        else if (!notifOk) c.addView(btn("🔔 SLÅ NOTIFIKATIONER TIL", Ui.GREEN) {
            startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
        })
        root.addView(c)
    }

    private fun pinWidget() {
        try {
            val m = android.appwidget.AppWidgetManager.getInstance(this)
            if (m.isRequestPinAppWidgetSupported) {
                m.requestPinAppWidget(android.content.ComponentName(this, RoborockWidget::class.java), null, null)
            } else { note = Lang.tr("Din telefon kan ikke gøre det automatisk. Hold fingeren på hjemmeskærmen og vælg Widgets."); build() }
        } catch (e: Exception) { note = Lang.tr("Fejl") + ": " + (e.message ?: ""); build() }
    }

    private fun exportFlow(apk: Boolean) {
        Ui.pick(this, "Skal dit login med i filen?", listOf(
            "JA – den anden telefon er klar med det samme (filen skal holdes privat)",
            "NEJ – man skal selv logge ind på den anden telefon"
        )) { w ->
            val withLogin = (w == 0)
            Ui.pick(this, "Skal opsætningen låses på den anden telefon?", listOf(
                "NEJ – den kan ændres frit",
                "JA – den kan ikke ændres ved en fejl"
            )) { l ->
                val lock = if (l == 0) null else "1"
                if (apk) doApk(withLogin, lock) else doExport(withLogin, lock)
            }
        }
    }

    private fun doApk(withLogin: Boolean, pin: String?) {
        note = Lang.tr("Laver installationsfilen... Det kan tage et halvt minut."); build()
        Thread {
            try {
                val json = Backup.export(this, p, withLogin, pin)
                val out = java.io.File(cacheDir, "ferdig.apk")
                ApkMaker.build(this, json, out)
                val name = "Roborock-faerdig-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date()) + ".apk"
                val cv = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                    put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw Exception("Kunne ikke gemme filen")
                contentResolver.openOutputStream(uri)!!.use { o -> out.inputStream().use { it.copyTo(o) } }
                out.delete()
                runOnUiThread {
                    note = Lang.tr("Filen er gemt i Overførsler (Downloads): ") + name
                    build()
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.android.package-archive"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, Lang.tr("Send installationsfilen til den anden telefon")))
                }
            } catch (t: Throwable) {
                CrashLog.save(this, t)
                runOnUiThread { note = Lang.tr("Kunne ikke lave filen") + ": " + (t.message ?: t.javaClass.simpleName).take(120); build() }
            }
        }.start()
    }

    private fun doExport(withLogin: Boolean, pin: String?) {
        try {
            val text = Backup.export(this, p, withLogin, pin)
            val name = "Roborock-opsaetning-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date()) + ".json"
            val cv = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/json")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw Exception("Kunne ikke gemme filen")
            contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            note = Lang.tr("Filen er gemt i Overførsler (Downloads): ") + name
            build()
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, Lang.tr("Send opsætningen til den anden telefon")))
        } catch (e: Throwable) {
            note = Lang.tr("Fejl") + ": " + (e.message ?: "")
            build()
        }
    }

    private fun pickImport() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
        try { startActivityForResult(i, 77) } catch (e: Exception) { note = Lang.tr("Kunne ikke åbne filvælgeren"); build() }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != 77 || res != RESULT_OK) return
        val uri = data?.data ?: return
        val text = try { contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } } catch (e: Exception) { note = Lang.tr("Kunne ikke læse filen"); build(); return }
        android.app.AlertDialog.Builder(this, Theme.dialog)
            .setTitle(Lang.tr("Hent opsætningen?"))
            .setMessage(Lang.tr("Den erstatter opsætningen på denne telefon."))
            .setPositiveButton(Lang.tr("JA, HENT")) { _, _ ->
                note = Lang.tr(Backup.import(this, p, text))
                recreate()
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }
}

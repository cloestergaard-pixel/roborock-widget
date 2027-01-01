package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import android.graphics.Color
import android.widget.*

class WidgetConfigActivity : Activity() {
    private class GS(
        var title: String = "", var showTitle: Boolean = false, var titleColor: Int = 6, var titleSize: Int = 0,
        var bg: Int = 0, var frame: Int = 6, var cols: Int = 2, var count: Int = 4,
        var slots: MutableList<Cfg.Slot> = Cfg.defaults().toMutableList(), var say: String = ""
    )

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var p: SharedPreferences
    private var devs: List<Rr.Dev> = emptyList()
    private var devIdx = 0
    private val layouts = LinkedHashMap<String, ArrayList<GS>>()
    private val include = LinkedHashSet<String>()
    private val groups: ArrayList<GS> get() = layouts.getOrPut(devs[devIdx].duid) { newLayout() }
    private var magnify = false
    private var title = ""
    private var showTitle = false
    private var titleColor = 6
    private var titleSize = 0
    private var bg = 0
    private var frame = 6
    private var textSize = 0
    private var pages = false
    private var switchBtn = false
    private var gradient = false
    private var navSize = 3
    private var speakNav = false
    private var iconMode = 0
    private var scenes: List<Pair<Long, String>> = emptyList()
    private var sceneStatus = ""
    private lateinit var root: LinearLayout
    private lateinit var cur: LinearLayout
    private val open = HashSet<String>()

    private val adv: Boolean get() = p.getBoolean("adv", false)

    private fun newLayout(): ArrayList<GS> {
        val pg = Cfg.presetGroup(p.getInt("preset", 0))
        return arrayListOf(GS(pg.title, pg.showTitle, pg.titleColor, pg.titleSize, pg.bg, pg.frame, pg.cols, pg.slots.size, pg.slots.toMutableList(), pg.say))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        devs = Rr.devices(p)
        run {
            val tpls = Backup.templates(p)
            val existing = Cfg.load(p, widgetId)
            val locked = Backup.locked(p)
            if (locked && (existing != null || tpls.isNotEmpty())) {
                if (existing != null) {
                    // låst: kan ikke ændres. Widgetten bliver bare stående
                    Toast.makeText(this, Lang.tr("Opsætningen er låst. Lås op i appen for at ændre."), Toast.LENGTH_LONG).show()
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)); finish(); return
                }
            }
            if (existing == null && tpls.isNotEmpty() && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val names = tpls.mapIndexed { i, t -> Backup.templateName(t, i) }.toMutableList()
                if (!locked) names.add(Lang.tr("Lav selv en ny"))
                val done = { idx: Int ->
                    p.edit().putString("w_$widgetId", tpls[idx]).apply()
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    RoborockWidget.refresh(this, AppWidgetManager.getInstance(this), widgetId)
                    finish()
                }
                if (names.size == 1 && locked) { done(0); return }
                setContentView(android.widget.FrameLayout(this).also { Theme.applyBg(it) })
                AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Vælg en færdig widget"))
                    .setItems(names.map { Lang.tr(it) }.toTypedArray()) { _, w ->
                        if (w < tpls.size) done(w) else startManual()
                    }
                    .setOnCancelListener { finish() }.show()
                return
            }
        }
        startManual()
    }

    private fun startManual() {
        val old = Cfg.load(p, widgetId)
        if (old != null) applyConfig(old) else {
            val t = Theme.cur
            bg = t.wBg; frame = t.wFrame; gradient = t.wGrad
            magnify = p.getBoolean("defmag", false)
            val dd = p.getString("defdev", null)
            devIdx = devs.indexOfFirst { it.duid == dd }.coerceAtLeast(0)
            if (devs.isNotEmpty()) include.add(devs[devIdx].duid)
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            Theme.applyBg(this)
            setPadding(36, 80, 36, 40)
        }
        setContentView(ScrollView(this).apply { Theme.applyBg(this); addView(root) })
        build()
        if (devs.isNotEmpty()) loadScenes()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) {
            val fresh = Rr.devices(p)
            if (fresh.map { it.duid } != devs.map { it.duid }) { devs = fresh; devIdx = devIdx.coerceIn(0, (devs.size - 1).coerceAtLeast(0)) }
            build()
        }
    }

    private fun pad(g: GS) {
        val d = Cfg.defaults()
        while (g.slots.size < g.count) g.slots.add(d[g.slots.size % d.size])
    }

    private fun applyConfig(w: Cfg.W) {
        magnify = w.magnify; title = w.title; showTitle = w.showTitle
        titleColor = w.titleColor; titleSize = w.titleSize; bg = w.bg; frame = w.frame; textSize = w.textSize
        pages = w.pages; switchBtn = w.switchBtn; gradient = w.gradient
        navSize = w.navSize; speakNav = w.speakNav; iconMode = w.iconMode
        layouts.clear(); include.clear()
        for (r in w.robots) {
            val lst = ArrayList<GS>()
            for (g in r.groups) {
                val gs = GS(g.title, g.showTitle, g.titleColor, g.titleSize, g.bg, g.frame, g.cols,
                    g.slots.size.coerceIn(1, Cfg.maxButtons(g.cols)), g.slots.toMutableList(), g.say)
                pad(gs)
                lst.add(gs)
            }
            if (lst.isNotEmpty()) { layouts[r.duid] = lst; include.add(r.duid) }
        }
        val act = Cfg.active(p, widgetId, w)
        devIdx = devs.indexOfFirst { it.duid == act.duid }.coerceAtLeast(0)
        if (devs.isNotEmpty()) include.add(devs[devIdx].duid)
    }

    private fun loadScenes() {
        if (devs.isEmpty()) return
        sceneStatus = "Henter rutiner..."
        build()
        val duid = devs[devIdx].duid
        Thread {
            try {
                val r = Rr.scenes(p, duid)
                runOnUiThread {
                    if (devs.isNotEmpty() && devs[devIdx].duid == duid) {
                        scenes = r
                        sceneStatus = if (r.isEmpty()) "Ingen rutiner for denne støvsuger (ikke alle modeller har dem). Brug i stedet Rengør rum." else "${r.size} rutiner fundet"
                        build()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { scenes = emptyList(); sceneStatus = "Rutiner: " + (e.message ?: "fejl"); build() }
            }
        }.start()
    }

    private fun choice(t: String, bg: Int = Ui.YELLOW, onClick: () -> Unit) = Ui.button(this, t, bg, 180).apply {
        setOnClickListener { Fb.tap(this@WidgetConfigActivity); onClick() }
    }

    /** Samme farver som knappen får på widgetten, inklusive toning. */
    private fun Button.likeWidget(s: Cfg.Slot) = apply {
        val c1 = Cfg.COLOR_VALUES[s.col.coerceIn(0, 9)]
        val c2i = if (s.color2 >= 0) s.color2 else if (gradient) Cfg.PAIR[s.col.coerceIn(0, 9)] else -1
        if (c2i >= 0) {
            val c2 = Cfg.COLOR_VALUES[c2i.coerceIn(0, 9)]
            background = Ui.toned(c1, c2)
            val m = Color.rgb((Color.red(c1) + Color.red(c2)) / 2, (Color.green(c1) + Color.green(c2)) / 2, (Color.blue(c1) + Color.blue(c2)) / 2)
            setTextColor(Ui.contrast(m))
        } else setBackgroundColor(c1)
    }

    private fun onOff(label: String, on: Boolean, toggle: () -> Unit) =
        choice("$label: " + if (on) "TIL" else "FRA", if (on) Ui.GREEN else Ui.RED) { toggle(); build() }

    private fun colorChoice(label: String, idx: Int, onPick: (Int) -> Unit): Button {
        val c = Cfg.PANEL_VALUES[idx]
        return choice("$label: " + Cfg.PANEL_NAMES[idx], c) {
            Ui.pick(this, label, Cfg.PANEL_NAMES, Cfg.PANEL_VALUES) { i -> onPick(i); build() }
        }.apply { setTextColor(Ui.contrast(c)) }
    }

    private fun sizeChoice(label: String, cur: Int, onPick: (Int) -> Unit) =
        choice("$label: " + if (cur > 0) Cfg.titleSizeName(cur) else "Automatisk", Theme.neutral) {
            Ui.pick(this, label, listOf("Automatisk") + Cfg.TITLE_SIZE_NAMES) { z ->
                onPick(if (z == 0) 0 else Cfg.TITLE_SIZE_VALUES[z - 1]); build()
            }
        }

    private fun refreshDevices() {
        Toast.makeText(this, Lang.tr("Henter..."), Toast.LENGTH_SHORT).show()
        Thread {
            val m = try { Rr.refreshDevicesReport(p) } catch (ex: Exception) { Lang.tr("Fejl") + ": " + Lang.tr(ex.message ?: "ukendt") }
            runOnUiThread {
                val fresh = Rr.devices(p)
                Toast.makeText(this, m, Toast.LENGTH_LONG).show()
                if (fresh.isEmpty()) { finish(); return@runOnUiThread }
                devs = fresh
                devIdx = devIdx.coerceIn(0, devs.size - 1)
                build()
            }
        }.start()
    }

    private fun openApp() = choice("ÅBN APPEN (LOG IND / OPDATÉR RUM)", Theme.neutral) {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    private fun add(v: android.view.View) { cur.addView(v) }

    private fun card(content: () -> Unit) {
        val c = Ui.card(this)
        val prev = cur
        cur = c
        content()
        cur = prev
        prev.addView(c)
    }

    private fun toggleMore(key: String, label: String) =
        choice(if (key in open) "⚙ FÆRRE VALG" else label, Theme.neutral) {
            if (key in open) open.remove(key) else open.add(key)
            build()
        }

    private fun countButton(g: GS, advanced: Boolean) {
        val maxCount = if (advanced) Cfg.maxButtons(g.cols) else 6
        add(choice("Antal knapper: ${g.count}", Theme.neutral) {
            Ui.pick(this, "Antal knapper", (1..maxCount).map { it.toString() }) { i ->
                g.count = i + 1
                pad(g)
                build()
            }
        })
    }

    private fun build() {
        val advanced = adv
        root.removeAllViews()
        Theme.applyBg(root)
        cur = root
        add(Ui.title(this, "Indstil widget"))
        if (devs.isEmpty()) {
            card {
                add(Ui.body(this, "Ingen støvsugere. Åbn appen Roborock, og log ind først."))
                add(openApp())
                add(choice("LUK") { finish() })
            }
            return
        }
        include.add(devs[devIdx].duid)

        card {
            add(onOff("AVANCEREDE FUNKTIONER", advanced) { p.edit().putBoolean("adv", !advanced).apply() })
            add(Ui.sub(this,
                if (advanced) "Avanceret: grupper, overskrifter, farver, kolonner, lup, tale og flere funktioner."
                else "Enkel opsætning: vælg støvsuger, antal knapper og hvad hver knap skal gøre."
            ))
            add(choice("KOPIÉR FRA EN ANDEN WIDGET", Theme.neutral) { copyFrom() })
        }

        card {
            add(Ui.label(this, if (devs.size > 1) "Støvsuger du indstiller nu" else "Støvsuger"))
            add(choice(devs[devIdx].name) {
                Ui.pick(this, "Vælg støvsuger", devs.map { it.name }) { i ->
                    if (i != devIdx) {
                        devIdx = i
                        if (!adv) { include.clear() }
                        include.add(devs[i].duid)
                        scenes = emptyList()
                        loadScenes()
                    }
                }
            })
            add(choice("🔄 OPDATÉR LISTEN OVER STØVSUGERE", Theme.neutral) { refreshDevices() })
            if (devs.size > 1) add(Ui.sub(this, "Knapper og rum gemmes for hver støvsuger for sig."))
        }

        if (advanced && devs.size > 1) {
            card {
                add(Ui.label(this, "Støvsugere i widgetten"))
                devs.forEach { dv ->
                    val on = dv.duid in include
                    add(choice((if (on) "✔ " else "") + dv.name, if (on) Ui.GREEN else Theme.neutral) {
                        if (on && dv.duid != devs[devIdx].duid) include.remove(dv.duid) else include.add(dv.duid)
                        build()
                    })
                }
                add(onOff("SKIFTKNAP TIL ROBOT", switchBtn) { switchBtn = !switchBtn })
                add(Ui.sub(this, "Skiftknappen (🔄) øverst i widgetten skifter mellem støvsugerne. Knapper og rum følger den valgte støvsuger."))
            }
        }

        card {
            add(Ui.label(this, "Knapper og status"))
            add(choice("Knapper viser: " + Lang.tr(Cfg.ICON_MODES[iconMode]), Theme.neutral) {
                Ui.pick(this, "Hvad skal knapperne vise?", Cfg.ICON_MODES) { z -> iconMode = z; build() }
            })
            add(Ui.sub(this, "Ikon og tekst, kun ikon eller kun tekst. Ikonerne vælges efter knappens funktion (▶ start, ⏸ pause, 🏠 hjem ...)."))
            add(choice("Størrelse på statuslinje: " + Lang.tr(StatusLine.SIZE_NAMES[p.getInt("statsz", 1).coerceIn(0, 4)]), Theme.neutral) {
                Ui.pick(this, "Størrelse på statuslinjen", StatusLine.SIZE_NAMES) { z ->
                    p.edit().putInt("statsz", z).apply(); StatusLine.refreshWidgets(this); build()
                }
            })
        }

        if (advanced) {
            card {
                add(Ui.label(this, "Hele widgetten"))
                add(onOff("SIDER (BLAD MED PILE)", pages) { pages = !pages })
                add(Ui.sub(this, "Hver gruppe bliver en side med egen overskrift. Brug pilene ◀ ▶ øverst til at bladre."))
                add(choice("Pilestørrelse: " + Lang.tr(Cfg.NAV_NAMES[navSize - 1]), Theme.neutral) {
                    Ui.pick(this, "Pilestørrelse", Cfg.NAV_NAMES) { i -> navSize = i + 1; build() }
                })
                add(onOff("TALE VED SIDESKIFT", speakNav) { speakNav = !speakNav })
                add(Ui.sub(this, "Siger overskriften (eller din egen tekst), når du bladrer eller skifter støvsuger."))
                add(onOff("TONEDE KNAPPER", gradient) { gradient = !gradient })
                add(onOff("OVERSKRIFT", showTitle) { showTitle = !showTitle })
                if (showTitle) {
                    add(choice("Tekst: " + title.ifBlank { devs[devIdx].name }, Theme.neutral) {
                        Ui.askText(this, "Overskrift", "fx Robot støvsuger", title) { t -> title = t; build() }
                    })
                    add(sizeChoice("Overskriftens størrelse", titleSize) { titleSize = it })
                    add(colorChoice("Overskriftens farve", titleColor) { titleColor = it })
                }
                add(colorChoice("Baggrund", bg) { bg = it })
                add(colorChoice("Ramme", frame) { frame = it })
                add(choice("Tekststørrelse på knapper: " + if (textSize > 0) Cfg.sizeName(textSize) else "Automatisk", Theme.neutral) {
                    Ui.pick(this, "Tekststørrelse (alle knapper)", listOf("Automatisk") + Cfg.SIZE_NAMES) { z ->
                        textSize = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1]
                        build()
                    }
                })
                add(onOff("LUP", magnify) { magnify = !magnify })
                add(onOff("TALE TILBAGEMELDING", p.getBoolean("speak", true)) {
                    p.edit().putBoolean("speak", !p.getBoolean("speak", true)).apply()
                })
            }
        }

        for (gi in groups.indices) buildGroup(gi, groups[gi], advanced)

        add(choice("🎨 STANDARDFARVER PÅ KNAPPERNE", Theme.neutral) {
            groups.forEach { g -> g.slots.indices.forEach { k -> val s = g.slots[k]; g.slots[k] = s.copyOf(color = -1, color2 = -1) } }
            build()
        })

        if (advanced && groups.size < Cfg.MAX_GROUPS) {
            add(choice(if (pages) "+ TILFØJ SIDE" else "+ TILFØJ GRUPPE", Ui.GREEN) {
                val g = GS("Gruppe ${groups.size + 1}", true, 6, 0, 0, 6, 2, 2, Cfg.defaults().take(2).toMutableList())
                groups.add(g)
                build()
            })
        }

        if (sceneStatus.isNotEmpty()) add(Ui.sub(this, sceneStatus))
        add(openApp())
        add(choice("GEM", Ui.GREEN) { save() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 40
        })
    }

    private fun buildGroup(gi: Int, g: GS, advanced: Boolean) {
        val multi = groups.size > 1
        card {
            if (multi || advanced) {
                add(Ui.label(this, (if (pages) "SIDE " else "GRUPPE ") + "${gi + 1}" + if (g.title.isNotBlank()) " – " + g.title else "").apply { textSize = 26f })
            }
            if (advanced) {
                add(toggleMore("g$gi", "⚙ GRUPPENS UDSEENDE"))
                if (("g$gi") in open) {
                    add(onOff("Gruppens overskrift", g.showTitle) { g.showTitle = !g.showTitle })
                    if (g.showTitle) {
                        add(choice("Tekst: " + g.title.ifBlank { "(tom)" }, Theme.neutral) {
                            Ui.askText(this, "Gruppens overskrift", "fx Styring", g.title) { t -> g.title = t; build() }
                        })
                        add(sizeChoice("Størrelse", g.titleSize) { g.titleSize = it })
                        add(colorChoice("Overskriftens farve", g.titleColor) { g.titleColor = it })
                    }
                    add(choice("Tale ved sideskift: " + g.say.ifBlank { "automatisk" }, Theme.neutral) { editGroupSay(g) })
                    add(colorChoice("Gruppens baggrund", g.bg) { g.bg = it })
                    add(colorChoice("Gruppens ramme", g.frame) { g.frame = it })
                    add(choice("Kolonner: ${g.cols}", Theme.neutral) {
                        Ui.pick(this, "Antal kolonner", listOf("1 kolonne", "2 kolonner", "3 kolonner", "4 kolonner")) { i ->
                            g.cols = i + 1
                            g.count = g.count.coerceAtMost(Cfg.maxButtons(g.cols))
                            build()
                        }
                    })
                }
            }
            countButton(g, advanced)
            if (advanced && groups.size > 1) {
                add(choice("SLET GRUPPE ${gi + 1}", Ui.RED) {
                    Ui.pick(this, "Slet gruppe ${gi + 1}?", listOf("SLET", "BEHOLD")) { w ->
                        if (w == 0) { groups.removeAt(gi); build() }
                    }
                })
            }
        }
        for (i in 0 until g.count) {
            card {
                val prefix = if (multi) "G${gi + 1} " else ""
                add(Ui.label(this, prefix + "Knap ${i + 1}"))
                add(choice(g.slots[i].label) { pickAction(gi, i) }.likeWidget(g.slots[i]))
                if (advanced) {
                    val key = "${devs[devIdx].duid}:$gi:$i"
                    add(choice("Tale: " + g.slots[i].say.ifBlank { "automatisk" }, Theme.neutral) { editSay(gi, i) })
                    add(toggleMore(key, "⚙ MERE VALG"))
                    if (key in open) {
                        add(choice("Tekst: " + g.slots[i].label, Theme.neutral) { editLabel(gi, i) })
                        add(choice("Farve: " + Cfg.COLOR_NAMES[g.slots[i].col] + (if (g.slots[i].color < 0) " (standard)" else "")) {
                            Ui.pick(this, "Farve til knap ${i + 1}", Cfg.COLOR_NAMES, Cfg.COLOR_VALUES) { c ->
                                g.slots[i] = g.slots[i].copyOf(color = c)
                                build()
                            }
                        }.likeWidget(g.slots[i]))
                        val c2 = g.slots[i].color2
                        add(choice("Tone til: " + if (c2 >= 0) Cfg.COLOR_NAMES[c2] else "ingen (ensfarvet)", if (c2 >= 0) Cfg.COLOR_VALUES[c2] else Theme.neutral) {
                            Ui.pick(this, "Tone til (farve 2)", listOf("Ingen (ensfarvet)") + Cfg.COLOR_NAMES, intArrayOf(Theme.neutral) + Cfg.COLOR_VALUES) { z ->
                                g.slots[i] = g.slots[i].copyOf(color2 = z - 1)
                                build()
                            }
                        })
                        add(choice("Tekststørrelse: " + if (g.slots[i].size > 0) Cfg.sizeName(g.slots[i].size) else "følger widgetten", Theme.neutral) {
                            Ui.pick(this, "Tekststørrelse på knap ${i + 1}", listOf("Følger widgetten") + Cfg.SIZE_NAMES) { z ->
                                g.slots[i] = g.slots[i].copyOf(size = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1])
                                build()
                            }
                        })
                    }
                }
            }
        }
    }

    private fun copyFrom() {
        val items = ArrayList<Pair<Int, Cfg.W>>()
        for (k in p.all.keys) {
            if (!k.startsWith("w_") || k == "w_$widgetId") continue
            val id = k.removePrefix("w_").toIntOrNull() ?: continue
            val w = Cfg.load(p, id) ?: continue
            items.add(Pair(id, w))
        }
        if (items.isEmpty()) { sceneStatus = "Der er ingen andre widgets at kopiere fra."; build(); return }
        val names = items.map { (id, w) ->
            (if (w.showTitle && w.title.isNotBlank()) w.title else "Widget $id") + " (" + w.robots.sumOf { r -> r.groups.sumOf { it.slots.size } } + " knapper)"
        }
        Ui.pick(this, "Kopiér opsætning fra", names) { i ->
            applyConfig(items[i].second)
            build()
        }
    }

    private fun setSlot(gi: Int, i: Int, s: Cfg.Slot) {
        val old = groups[gi].slots[i]
        groups[gi].slots[i] = s.copyOf(color = old.color, size = old.size, say = "", color2 = old.color2)
        build()
    }

    private fun pickAction(gi: Int, i: Int) {
        val names = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        fun add(n: String, a: () -> Unit) { names.add(n); acts.add(a) }
        val upTo = if (adv) Cfg.ACTIONS.size else Cfg.BASIC_COUNT
        for (j in 0 until upTo) {
            val a = Cfg.ACTIONS[j]
            add(a.first) { setSlot(gi, i, Cfg.Slot(Lang.tr(a.second), "cmd", a.third)) }
        }
        add("Rengør rum (vælg ét eller flere rum og antal gange)") {
            RoomSetup.run(this, p, devs[devIdx]) { slot -> setSlot(gi, i, slot) }
        }
        add("🧹 Vælg flere rum (du vælger rum, når du trykker)") {
            Ui.pick(this, "Skal appen spørge, om det skal køre 1 eller 2 gange, hver gang du trykker?", listOf("Ja, spørg mig hver gang (1 eller 2 gange)", "Nej, kør altid 1 gang", "Nej, kør altid 2 gange")) { q ->
                setSlot(gi, i, Cfg.Slot("🧹\nVælg flere rum", "pickrooms", if (q == 0) "ask" else q.toString()))
            }
        }
        add("🗺 Kort (se støvsugeren og vælg rum)") { setSlot(gi, i, Cfg.Slot("🗺\nKort", "map", "")) }
        if (adv) {
            add("🎤 Mikrofon: talestyring (sig en kommando)") { setSlot(gi, i, Cfg.Slot("🎤", "voice", "")) }
        }
        scenes.forEach { sc -> add("Rutine: " + sc.second) { setSlot(gi, i, Cfg.Slot(sc.second, "scene", sc.first.toString())) } }
        Ui.pick(this, "Knap ${i + 1}", names) { w -> acts[w]() }
    }

    private fun multiInput(hint: String, text: String): Pair<LinearLayout, EditText> {
        val input = Ui.input(this, hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        input.setSingleLine(false)
        input.minLines = 2
        input.maxLines = 5
        input.setText(text)
        input.setSelection(input.text.length)
        val box = LinearLayout(this).apply { Theme.applyBg(this); setPadding(30, 30, 30, 10); addView(input) }
        return Pair(box, input)
    }

    private fun editLabel(gi: Int, i: Int) {
        val (box, input) = multiInput("Tekst på knappen (Enter = ny linje)", groups[gi].slots[i].label)
        AlertDialog.Builder(this, Theme.dialog)
            .setTitle(Lang.tr("Tekst på knap ${i + 1}"))
            .setView(box)
            .setPositiveButton(Lang.tr("GEM")) { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) { groups[gi].slots[i] = groups[gi].slots[i].copyOf(label = t); build() }
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null)
            .show()
    }

    private fun editSay(gi: Int, i: Int) {
        val (box, input) = multiInput("Hvad skal der siges? (tom = automatisk)", groups[gi].slots[i].say)
        AlertDialog.Builder(this, Theme.dialog)
            .setTitle(Lang.tr("Tale ved tryk på knap ${i + 1}"))
            .setView(box)
            .setPositiveButton(Lang.tr("GEM")) { _, _ ->
                groups[gi].slots[i] = groups[gi].slots[i].copyOf(say = input.text.toString().trim()); build()
            }
            .setNeutralButton(Lang.tr("AUTOMATISK")) { _, _ ->
                groups[gi].slots[i] = groups[gi].slots[i].copyOf(say = ""); build()
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null)
            .show()
    }

    private fun editGroupSay(g: GS) {
        val (box, input) = multiInput("Hvad skal siges ved sideskift? (tom = overskriften)", g.say)
        AlertDialog.Builder(this, Theme.dialog)
            .setTitle(Lang.tr("Tale ved sideskift"))
            .setView(box)
            .setPositiveButton(Lang.tr("GEM")) { _, _ -> g.say = input.text.toString().trim(); build() }
            .setNeutralButton(Lang.tr("AUTOMATISK")) { _, _ -> g.say = ""; build() }
            .setNegativeButton(Lang.tr("ANNULLER"), null)
            .show()
    }

    private fun save() {
        include.add(devs[devIdx].duid)
        val robots = devs.filter { it.duid in include }.map { dv ->
            val lst = layouts.getOrPut(dv.duid) { newLayout() }
            Cfg.R(dv.duid, lst.map { g ->
                pad(g)
                Cfg.G(g.title, g.showTitle, g.titleColor, g.titleSize, g.bg, g.frame, g.cols, g.slots.take(g.count), g.say)
            })
        }
        Cfg.save(p, widgetId, Cfg.W(robots, magnify, title, showTitle, titleColor, titleSize, bg, frame, textSize, pages, switchBtn, gradient, navSize, speakNav, iconMode))
        p.edit().putString("act_$widgetId", devs[devIdx].duid).putInt("pg_$widgetId", 0).apply()
        RoborockWidget.refresh(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.*

class WidgetConfigActivity : Activity() {
    private class GS(
        var title: String = "", var showTitle: Boolean = false, var titleColor: Int = 6, var titleSize: Int = 0,
        var bg: Int = 0, var frame: Int = 6, var cols: Int = 2, var count: Int = 4,
        var slots: MutableList<Cfg.Slot> = Cfg.defaults().toMutableList()
    )

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var p: SharedPreferences
    private var devs: List<Rr.Dev> = emptyList()
    private var devIdx = 0
    private val groups = ArrayList<GS>()
    private var magnify = false
    private var title = ""
    private var showTitle = false
    private var titleColor = 6
    private var titleSize = 0
    private var bg = 0
    private var frame = 6
    private var textSize = 0
    private var scenes: List<Pair<Long, String>> = emptyList()
    private var sceneStatus = ""
    private lateinit var root: LinearLayout

    private val adv: Boolean get() = p.getBoolean("adv", false)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        devs = Rr.devices(p)
        val old = Cfg.load(p, widgetId)
        if (old != null) applyConfig(old) else { groups.clear(); groups.add(GS()) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.bg)
            setPadding(40, 80, 40, 40)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Theme.bg); addView(root) })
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
        devIdx = devs.indexOfFirst { it.duid == w.duid }.coerceAtLeast(0)
        magnify = w.magnify; title = w.title; showTitle = w.showTitle
        titleColor = w.titleColor; titleSize = w.titleSize; bg = w.bg; frame = w.frame; textSize = w.textSize
        groups.clear()
        for (g in w.groups) {
            val gs = GS(g.title, g.showTitle, g.titleColor, g.titleSize, g.bg, g.frame, g.cols,
                g.slots.size.coerceIn(1, Cfg.maxButtons(g.cols)), g.slots.toMutableList())
            pad(gs)
            groups.add(gs)
        }
        if (groups.isEmpty()) groups.add(GS())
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

    private fun openApp() = choice("ÅBN APPEN (LOG IND / OPDATÉR RUM)", Theme.neutral) {
        startActivity(Intent(this, MainActivity::class.java))
    }

    private fun build() {
        val advanced = adv
        root.removeAllViews()
        root.addView(Ui.title(this, "Indstil widget"))
        if (devs.isEmpty()) {
            root.addView(Ui.body(this, "Ingen støvsugere. Åbn appen Roborock, og log ind først."))
            root.addView(openApp())
            root.addView(choice("LUK") { finish() })
            return
        }

        root.addView(onOff("AVANCEREDE FUNKTIONER", advanced) { p.edit().putBoolean("adv", !advanced).apply() })
        root.addView(Ui.body(this,
            if (advanced) "Avanceret: grupper, overskrifter, farver, kolonner, lup, tale og flere funktioner."
            else "Enkel opsætning: vælg støvsuger, antal knapper og hvad hver knap skal gøre."
        ).apply { textSize = 20f; setPadding(0, 16, 0, 0) })
        root.addView(choice("KOPIÉR FRA EN ANDEN WIDGET", Theme.neutral) { copyFrom() })

        root.addView(Ui.label(this, "Støvsuger"))
        root.addView(choice(devs[devIdx].name) {
            Ui.pick(this, "Vælg støvsuger", devs.map { it.name }) { i ->
                if (i != devIdx) { devIdx = i; scenes = emptyList(); loadScenes() }
            }
        })

        if (advanced) {
            root.addView(Ui.label(this, "Hele widgetten"))
            root.addView(onOff("OVERSKRIFT", showTitle) { showTitle = !showTitle })
            if (showTitle) {
                root.addView(choice("Tekst: " + title.ifBlank { devs[devIdx].name }, Theme.neutral) {
                    Ui.askText(this, "Overskrift", "fx Robot støvsuger", title) { t -> title = t; build() }
                })
                root.addView(sizeChoice("Overskriftens størrelse", titleSize) { titleSize = it })
                root.addView(colorChoice("Overskriftens farve", titleColor) { titleColor = it })
            }
            root.addView(colorChoice("Baggrund", bg) { bg = it })
            root.addView(colorChoice("Ramme", frame) { frame = it })
            root.addView(choice("Tekststørrelse på knapper: " + if (textSize > 0) Cfg.sizeName(textSize) else "Automatisk", Theme.neutral) {
                Ui.pick(this, "Tekststørrelse (alle knapper)", listOf("Automatisk") + Cfg.SIZE_NAMES) { z ->
                    textSize = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1]
                    build()
                }
            })
            root.addView(onOff("LUP", magnify) { magnify = !magnify })
            root.addView(onOff("TALE TILBAGEMELDING", p.getBoolean("speak", true)) {
                p.edit().putBoolean("speak", !p.getBoolean("speak", true)).apply()
            })
        }

        for (gi in groups.indices) buildGroup(gi, groups[gi], advanced)

        if (advanced && groups.size < Cfg.MAX_GROUPS) {
            root.addView(choice("+ TILFØJ GRUPPE", Ui.GREEN) {
                val g = GS("Gruppe ${groups.size + 1}", true, 6, 0, 0, 6, 2, 2, Cfg.defaults().take(2).toMutableList())
                groups.add(g)
                build()
            })
        }

        root.addView(Ui.body(this, sceneStatus).apply { textSize = 20f; setPadding(0, 30, 0, 0) })
        root.addView(openApp())
        root.addView(choice("GEM", Ui.GREEN) { save() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 50
        })
    }

    private fun buildGroup(gi: Int, g: GS, advanced: Boolean) {
        val multi = groups.size > 1
        if (multi || advanced) {
            root.addView(Ui.label(this, "GRUPPE ${gi + 1}" + if (g.title.isNotBlank()) " – " + g.title else "").apply { textSize = 28f })
        }
        if (advanced) {
            root.addView(onOff("Gruppens overskrift", g.showTitle) { g.showTitle = !g.showTitle })
            if (g.showTitle) {
                root.addView(choice("Tekst: " + g.title.ifBlank { "(tom)" }, Theme.neutral) {
                    Ui.askText(this, "Gruppens overskrift", "fx Styring", g.title) { t -> g.title = t; build() }
                })
                root.addView(sizeChoice("Størrelse", g.titleSize) { g.titleSize = it })
                root.addView(colorChoice("Overskriftens farve", g.titleColor) { g.titleColor = it })
            }
            root.addView(colorChoice("Gruppens baggrund", g.bg) { g.bg = it })
            root.addView(colorChoice("Gruppens ramme", g.frame) { g.frame = it })
            root.addView(choice("Kolonner: ${g.cols}", Theme.neutral) {
                Ui.pick(this, "Antal kolonner", listOf("1 kolonne", "2 kolonner", "3 kolonner", "4 kolonner")) { i ->
                    g.cols = i + 1
                    g.count = g.count.coerceAtMost(Cfg.maxButtons(g.cols))
                    build()
                }
            })
        }
        val maxCount = if (advanced) Cfg.maxButtons(g.cols) else 6
        root.addView(choice("Antal knapper: ${g.count}", Theme.neutral) {
            Ui.pick(this, "Antal knapper", (1..maxCount).map { it.toString() }) { i ->
                g.count = i + 1
                pad(g)
                build()
            }
        })
        for (i in 0 until g.count) {
            val prefix = if (multi) "G${gi + 1} " else ""
            root.addView(Ui.label(this, prefix + "Knap ${i + 1}"))
            root.addView(choice(g.slots[i].label) { pickAction(gi, i) })
            if (advanced) {
                root.addView(choice("Tekst: " + g.slots[i].label, Theme.neutral) { editLabel(gi, i) })
                root.addView(choice("Farve: " + Cfg.COLOR_NAMES[g.slots[i].color]) {
                    Ui.pick(this, "Farve til knap ${i + 1}", Cfg.COLOR_NAMES, Cfg.COLOR_VALUES) { c ->
                        g.slots[i] = g.slots[i].copyOf(color = c)
                        build()
                    }
                }.apply { setBackgroundColor(Cfg.COLOR_VALUES[g.slots[i].color]) })
                root.addView(choice("Tekststørrelse: " + if (g.slots[i].size > 0) Cfg.sizeName(g.slots[i].size) else "følger widgetten", Theme.neutral) {
                    Ui.pick(this, "Tekststørrelse på knap ${i + 1}", listOf("Følger widgetten") + Cfg.SIZE_NAMES) { z ->
                        g.slots[i] = g.slots[i].copyOf(size = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1])
                        build()
                    }
                })
                root.addView(choice("Tale: " + g.slots[i].say.ifBlank { "automatisk" }, Theme.neutral) { editSay(gi, i) })
            }
        }
        if (advanced && groups.size > 1) {
            root.addView(choice("SLET GRUPPE ${gi + 1}", Ui.RED) {
                Ui.pick(this, "Slet gruppe ${gi + 1}?", listOf("SLET", "BEHOLD")) { w ->
                    if (w == 0) { groups.removeAt(gi); build() }
                }
            })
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
            (if (w.showTitle && w.title.isNotBlank()) w.title else "Widget $id") + " (" + w.groups.sumOf { it.slots.size } + " knapper)"
        }
        Ui.pick(this, "Kopiér opsætning fra", names) { i ->
            applyConfig(items[i].second)
            build()
        }
    }

    private fun setSlot(gi: Int, i: Int, s: Cfg.Slot) {
        val old = groups[gi].slots[i]
        groups[gi].slots[i] = s.copyOf(color = old.color, size = old.size, say = "")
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
        val box = LinearLayout(this).apply { setBackgroundColor(Theme.bg); setPadding(30, 30, 30, 10); addView(input) }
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

    private fun save() {
        val gl = groups.map { g ->
            pad(g)
            Cfg.G(g.title, g.showTitle, g.titleColor, g.titleSize, g.bg, g.frame, g.cols, g.slots.take(g.count))
        }
        Cfg.save(p, widgetId, Cfg.W(devs[devIdx].duid, gl, magnify, title, showTitle, titleColor, titleSize, bg, frame, textSize))
        RoborockWidget.refresh(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

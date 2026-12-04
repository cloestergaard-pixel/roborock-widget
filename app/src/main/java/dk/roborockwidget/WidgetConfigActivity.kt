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
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var p: SharedPreferences
    private var devs: List<Rr.Dev> = emptyList()
    private var devIdx = 0
    private var count = 4
    private var cols = 2
    private var magnify = false
    private var title = ""
    private var showTitle = false
    private var textSize = 0
    private var slots: MutableList<Cfg.Slot> = Cfg.defaults().toMutableList()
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
        if (old != null) applyConfig(old)
        padSlots()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 80, 40, 40)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })
        build()
        if (devs.isNotEmpty()) loadScenes()
    }

    override fun onResume() {
        super.onResume()
        // Kommer man tilbage fra appen efter ny login, hentes listen over støvsugere igen
        if (::root.isInitialized) {
            val fresh = Rr.devices(p)
            if (fresh.map { it.duid } != devs.map { it.duid }) { devs = fresh; devIdx = devIdx.coerceIn(0, (devs.size - 1).coerceAtLeast(0)) }
            build()
        }
    }

    private fun applyConfig(w: Cfg.W) {
        devIdx = devs.indexOfFirst { it.duid == w.duid }.coerceAtLeast(0)
        cols = w.cols
        magnify = w.magnify
        title = w.title
        showTitle = w.showTitle
        textSize = w.textSize
        count = w.slots.size.coerceIn(1, Cfg.maxButtons(cols))
        slots = w.slots.toMutableList()
        padSlots()
    }

    private fun padSlots() {
        val d = Cfg.defaults()
        while (slots.size < count) slots.add(d[slots.size % d.size])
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

    private fun openApp() = choice("ÅBN APPEN (LOG IND / OPDATÉR RUM)", Color.WHITE) {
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
            if (advanced) "Avanceret: du kan også vælge overskrift, kolonner, lup, farver, egen tekst, tale og flere funktioner."
            else "Enkel opsætning: vælg støvsuger, antal knapper og hvad hver knap skal gøre."
        ).apply { textSize = 20f; setPadding(0, 16, 0, 0) })
        root.addView(choice("KOPIÉR FRA EN ANDEN WIDGET", Color.WHITE) { copyFrom() })

        root.addView(Ui.label(this, "Støvsuger"))
        root.addView(choice(devs[devIdx].name) {
            Ui.pick(this, "Vælg støvsuger", devs.map { it.name }) { i ->
                if (i != devIdx) { devIdx = i; scenes = emptyList(); loadScenes() }
            }
        })

        if (advanced) {
            root.addView(Ui.label(this, "Overskrift"))
            root.addView(onOff("OVERSKRIFT", showTitle) { showTitle = !showTitle })
            if (showTitle) {
                root.addView(choice("Tekst: " + title.ifBlank { devs[devIdx].name }, Color.WHITE) {
                    Ui.askText(this, "Overskrift", "fx Robot støvsuger", title) { t -> title = t; build() }
                })
            }
            root.addView(Ui.label(this, "Tekststørrelse"))
            root.addView(choice(if (textSize > 0) Cfg.sizeName(textSize) else "Automatisk") {
                Ui.pick(this, "Tekststørrelse (alle knapper)", listOf("Automatisk") + Cfg.SIZE_NAMES) { z ->
                    textSize = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1]
                    build()
                }
            })
            root.addView(Ui.label(this, "Kolonner"))
            root.addView(choice("$cols") {
                Ui.pick(this, "Antal kolonner", listOf("1 kolonne", "2 kolonner", "3 kolonner", "4 kolonner")) { i ->
                    cols = i + 1
                    count = count.coerceAtMost(Cfg.maxButtons(cols))
                    build()
                }
            })
            root.addView(Ui.label(this, "Lup"))
            root.addView(onOff("LUP", magnify) { magnify = !magnify })
            root.addView(Ui.label(this, "Tale"))
            root.addView(onOff("TALE TILBAGEMELDING", p.getBoolean("speak", true)) {
                p.edit().putBoolean("speak", !p.getBoolean("speak", true)).apply()
            })
        }

        val maxCount = if (advanced) Cfg.maxButtons(cols) else 6
        root.addView(Ui.label(this, "Antal knapper"))
        root.addView(choice("$count") {
            Ui.pick(this, "Antal knapper", (1..maxCount).map { it.toString() }) { i ->
                count = i + 1
                padSlots()
                build()
            }
        })

        for (i in 0 until count) {
            root.addView(Ui.label(this, "Knap ${i + 1}"))
            root.addView(choice(slots[i].label) { pickAction(i) })
            if (advanced) {
                root.addView(choice("Tekst: " + slots[i].label, Color.WHITE) { editLabel(i) })
                root.addView(choice("Farve: " + Cfg.COLOR_NAMES[slots[i].color]) {
                    Ui.pick(this, "Farve til knap ${i + 1}", Cfg.COLOR_NAMES, Cfg.COLOR_VALUES) { c ->
                        slots[i] = Cfg.Slot(slots[i].label, slots[i].kind, slots[i].value, c, slots[i].size)
                        build()
                    }
                }.apply { setBackgroundColor(Cfg.COLOR_VALUES[slots[i].color]) })
                root.addView(choice("Tekststørrelse: " + if (slots[i].size > 0) Cfg.sizeName(slots[i].size) else "følger widgetten", Color.WHITE) {
                    Ui.pick(this, "Tekststørrelse på knap ${i + 1}", listOf("Følger widgetten") + Cfg.SIZE_NAMES) { z ->
                        val v = if (z == 0) 0 else Cfg.SIZE_VALUES[z - 1]
                        slots[i] = Cfg.Slot(slots[i].label, slots[i].kind, slots[i].value, slots[i].color, v)
                        build()
                    }
                })
            }
        }
        root.addView(Ui.body(this, sceneStatus).apply { textSize = 20f; setPadding(0, 30, 0, 0) })
        root.addView(openApp())
        root.addView(choice("GEM", Ui.GREEN) { save() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 50
        })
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
            (if (w.showTitle && w.title.isNotBlank()) w.title else "Widget $id") + " (" + w.slots.size + " knapper)"
        }
        Ui.pick(this, "Kopiér opsætning fra", names) { i ->
            applyConfig(items[i].second)
            build()
        }
    }

    private fun setSlot(i: Int, s: Cfg.Slot) {
        slots[i] = Cfg.Slot(s.label, s.kind, s.value, slots[i].color, slots[i].size)
        build()
    }

    private fun pickAction(i: Int) {
        val names = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        fun add(n: String, a: () -> Unit) { names.add(n); acts.add(a) }
        val upTo = if (adv) Cfg.ACTIONS.size else Cfg.BASIC_COUNT
        for (j in 0 until upTo) {
            val a = Cfg.ACTIONS[j]
            add(a.first) { setSlot(i, Cfg.Slot(a.second, "cmd", a.third)) }
        }
        add("Rengør rum (vælg ét eller flere rum og antal gange)") { pickRoom(i) }
        if (adv) {
            add("🎤 Mikrofon: talestyring (sig en kommando)") { setSlot(i, Cfg.Slot("🎤", "voice", "")) }
        }
        scenes.forEach { sc -> add("Rutine: " + sc.second) { setSlot(i, Cfg.Slot(sc.second, "scene", sc.first.toString())) } }
        Ui.pick(this, "Knap ${i + 1}", names) { w -> acts[w]() }
    }

    private fun editLabel(i: Int) {
        val input = Ui.input(this, "Tekst på knappen (Enter = ny linje)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        input.setSingleLine(false)
        input.minLines = 2
        input.maxLines = 5
        input.setText(slots[i].label)
        input.setSelection(input.text.length)
        val box = LinearLayout(this).apply { setBackgroundColor(Color.BLACK); setPadding(30, 30, 30, 10); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Tekst på knap ${i + 1}")
            .setView(box)
            .setPositiveButton("GEM") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) {
                    slots[i] = Cfg.Slot(t, slots[i].kind, slots[i].value, slots[i].color, slots[i].size)
                    build()
                }
            }
            .setNegativeButton("ANNULLER", null)
            .show()
    }

    private fun pickRoom(i: Int) {
        val dev = devs[devIdx]
        sceneStatus = "Henter rum fra " + dev.name + " (kan tage lidt tid)..."
        build()
        Thread {
            try {
                val rooms = Rr.rooms(p, dev.duid)
                runOnUiThread {
                    val named = rooms.count { !it.second.startsWith("Rum ") }
                    sceneStatus = "Fandt ${rooms.size} rum på " + dev.name + ", $named med navn." +
                        if (named < rooms.size) " Mangler navne? Tryk ÅBN APPEN og derefter OPDATÉR STØVSUGERE OG RUM." else ""
                    build()
                    if (rooms.isEmpty()) {
                        sceneStatus = "Ingen rum fundet på " + dev.name + ". Støvsugeren skal have et gemt kort med rum og være online."
                        build()
                    } else {
                        Ui.pickMulti(this, "Vælg rum på " + dev.name, rooms.map { it.second }) { sel ->
                            Ui.pick(this, "Antal gange", listOf("1 gang", "2 gange", "3 gange")) { t ->
                                val times = t + 1
                                val names = sel.joinToString("\n") { rooms[it].second }
                                setSlot(i, Cfg.Slot("$names\n×$times", "cmd", Cfg.roomSpec(sel.map { rooms[it].first }, times)))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { sceneStatus = "Rum: " + (e.message ?: "fejl"); build() }
            }
        }.start()
    }

    private fun save() {
        padSlots()
        Cfg.save(p, widgetId, Cfg.W(devs[devIdx].duid, slots.take(count), cols, magnify, title, showTitle, textSize))
        RoborockWidget.refresh(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.*

class WidgetConfigActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var p: SharedPreferences
    private var devs: List<Rr.Dev> = emptyList()
    private var devIdx = 0
    private var count = 4
    private var slots: MutableList<Cfg.Slot> = Cfg.defaults().toMutableList()
    private var scenes: List<Pair<Long, String>> = emptyList()
    private var sceneStatus = ""
    private lateinit var root: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        devs = Rr.devices(p)
        val old = Cfg.load(p, widgetId)
        if (old != null) {
            devIdx = devs.indexOfFirst { it.duid == old.duid }.coerceAtLeast(0)
            count = old.slots.size.coerceIn(1, 10)
            val l = Cfg.defaults().toMutableList()
            old.slots.forEachIndexed { i, s -> if (i < 10) l[i] = s }
            slots = l
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 80, 40, 40)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })
        build()
        if (devs.isNotEmpty()) loadScenes()
    }

    private fun loadScenes() {
        sceneStatus = "Henter rutiner..."
        build()
        val duid = devs[devIdx].duid
        Thread {
            try {
                val r = Rr.scenes(p, duid)
                runOnUiThread {
                    if (devs[devIdx].duid == duid) {
                        scenes = r
                        sceneStatus = if (r.isEmpty()) "Ingen rutiner fundet for denne støvsuger" else "${r.size} rutiner fundet"
                        build()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { scenes = emptyList(); sceneStatus = "Rutiner: " + (e.message ?: "fejl"); build() }
            }
        }.start()
    }

    private fun pick(title: String, items: List<String>, colors: IntArray? = null, onPick: (Int) -> Unit) {
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            override fun getView(pos: Int, cv: View?, parent: ViewGroup): View {
                val v = super.getView(pos, cv, parent) as TextView
                v.textSize = 26f
                v.setPadding(30, 30, 30, 30)
                if (colors != null) { v.setBackgroundColor(colors[pos]); v.setTextColor(Color.BLACK) }
                return v
            }
        }
        AlertDialog.Builder(this).setTitle(title).setAdapter(adapter) { _, w -> onPick(w) }.show()
    }

    private fun label(t: String) = TextView(this).apply {
        text = t; textSize = 24f; setTextColor(Color.YELLOW); setPadding(0, 36, 0, 8)
    }

    private fun choice(t: String, bg: Int = Ui.YELLOW, onClick: () -> Unit) = Ui.button(this, t, bg, 180).apply {
        setOnClickListener { Fb.tap(this@WidgetConfigActivity); onClick() }
    }

    private fun build() {
        root.removeAllViews()
        root.addView(TextView(this).apply { text = "Indstil widget"; textSize = 32f; setTextColor(Color.YELLOW) })
        if (devs.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "Ingen støvsugere. Åbn appen Roborock, og log ind først."
                textSize = 26f; setTextColor(Color.WHITE); setPadding(0, 40, 0, 40)
            })
            root.addView(choice("LUK") { finish() })
            return
        }
        root.addView(label("Støvsuger"))
        root.addView(choice(devs[devIdx].name) {
            pick("Vælg støvsuger", devs.map { it.name }) { i ->
                if (i != devIdx) { devIdx = i; scenes = emptyList(); loadScenes() }
            }
        })
        root.addView(label("Antal knapper"))
        root.addView(choice("$count") {
            pick("Antal knapper", (1..10).map { it.toString() }) { i -> count = i + 1; build() }
        })
        for (i in 0 until count) {
            root.addView(label("Knap ${i + 1}"))
            root.addView(choice(slots[i].label) {
                val names = Cfg.ACTIONS.map { it.first }.toMutableList()
                names.add("Rengør bestemt rum (1, 2 eller 3 gange)")
                names.add("🎤 Mikrofon: talestyring (sig en kommando)")
                scenes.forEach { names.add("Rutine: " + it.second) }
                pick("Knap ${i + 1}", names) { w ->
                    val keep = slots[i].color
                    val n = Cfg.ACTIONS.size
                    if (w == n) { pickRoom(i); return@pick }
                    if (w == n + 1) { slots[i] = Cfg.Slot("🎤", "voice", "", keep); build(); return@pick }
                    val picked = if (w < n) Cfg.ACTIONS[w].let { Cfg.Slot(it.second, "cmd", it.third) }
                        else scenes[w - n - 2].let { Cfg.Slot(it.second, "scene", it.first.toString()) }
                    slots[i] = Cfg.Slot(picked.label, picked.kind, picked.value, keep)
                    build()
                }
            })
            root.addView(choice("Tekst: " + slots[i].label, Color.WHITE) { editLabel(i) })
            root.addView(choice("Farve: " + Cfg.COLOR_NAMES[slots[i].color]) {
                pick("Farve til knap ${i + 1}", Cfg.COLOR_NAMES, Cfg.COLOR_VALUES) { c ->
                    slots[i] = Cfg.Slot(slots[i].label, slots[i].kind, slots[i].value, c)
                    build()
                }
            }.apply { setBackgroundColor(Cfg.COLOR_VALUES[slots[i].color]) })
        }
        root.addView(TextView(this).apply {
            text = sceneStatus; textSize = 22f; setTextColor(Color.WHITE); setPadding(0, 30, 0, 0)
        })
        root.addView(choice("GEM") { save() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 50
        })
    }

    private fun editLabel(i: Int) {
        val input = Ui.input(this, "Tekst på knappen", InputType.TYPE_CLASS_TEXT)
        input.setText(slots[i].label)
        input.setSelection(input.text.length)
        val box = LinearLayout(this).apply { setBackgroundColor(Color.BLACK); setPadding(30, 30, 30, 10); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Tekst på knap ${i + 1}")
            .setView(box)
            .setPositiveButton("GEM") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) {
                    slots[i] = Cfg.Slot(t, slots[i].kind, slots[i].value, slots[i].color)
                    build()
                }
            }
            .setNegativeButton("ANNULLER", null)
            .show()
    }

    private fun pickRoom(i: Int) {
        val duid = devs[devIdx].duid
        sceneStatus = "Henter rum fra støvsugeren (kan tage lidt tid)..."
        build()
        Thread {
            try {
                val rooms = Rr.rooms(p, duid)
                runOnUiThread {
                    sceneStatus = ""
                    build()
                    if (rooms.isEmpty()) {
                        sceneStatus = "Ingen rum fundet. Støvsugeren skal have et gemt kort med rum."
                        build()
                    } else {
                        pick("Vælg rum", rooms.map { it.second }) { r ->
                            pick("Antal gange", listOf("1 gang", "2 gange", "3 gange")) { t ->
                                val times = t + 1
                                val room = rooms[r]
                                val spec = "app_segment_clean|[{\"segments\":[${room.first}],\"repeat\":$times}]"
                                slots[i] = Cfg.Slot(room.second + " ×" + times, "cmd", spec, slots[i].color)
                                build()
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
        Cfg.save(p, widgetId, Cfg.W(devs[devIdx].duid, slots.take(count)))
        RoborockWidget.refresh(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

package dk.roborockwidget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.json.JSONArray

/**
 * "Flere rum": alle rum som store knapper med et tydeligt flueben, og en stor START-knap nederst.
 * Indstillinger (støvsug/mop, antal gange, spørg osv.) og farve følger den første rumknap på widgetten.
 */
class RoomPickActivity : Activity() {
    private lateinit var p: android.content.SharedPreferences
    private lateinit var duid: String
    private var tmpl: RoomSpec.S? = null
    private var color = 0
    private var rooms: List<Pair<Int, String>> = emptyList()
    private val chosen = LinkedHashSet<Int>()
    private lateinit var summary: TextView
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var footer: LinearLayout
    private var loaded = false
    private var colMap: Map<Int, Int> = emptyMap()   // rum-id -> farve på rummets egen knap

    private fun say(t: String) { if (p.getBoolean("speak", true)) Alerts.speakQuick(this, t) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        try { create() } catch (t: Throwable) {
            CrashLog.save(this, t)
            Toast.makeText(this, Lang.tr("Kunne ikke åbne rumlisten. Se fejlloggen."), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun create() {
        p = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        duid = intent.getStringExtra("duid")?.takeIf { it.isNotEmpty() } ?: Rr.devices(p).firstOrNull()?.duid ?: run { finish(); return }
        tmpl = intent.getStringExtra("spec")?.takeIf { it.isNotEmpty() }?.let { RoomSpec.parse(it) }
        color = Cfg.COLOR_VALUES[intent.getIntExtra("col", 6).coerceIn(0, Cfg.COLOR_VALUES.size - 1)]

        colMap = (intent.getStringExtra("cols") ?: "").split(",").mapNotNull {
            val a = it.split(":"); if (a.size == 2) (a[0].toIntOrNull() ?: return@mapNotNull null) to (a[1].toIntOrNull() ?: return@mapNotNull null) else null
        }.toMap()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 40, 24, 24) }
        Theme.applyBg(root)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply {
            text = Lang.tr("Vælg rum"); textSize = 34f; setTextColor(Theme.titleColor); typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(Ui.button(this, "✖ LUK", Theme.neutral, 110, 22).apply {
            setOnClickListener { Fb.tap(this@RoomPickActivity); finish() }
        }, LinearLayout.LayoutParams(300, -2))
        root.addView(head)
        summary = TextView(this).apply { textSize = 24f; setTextColor(Theme.text); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 14, 0, 14) }
        root.addView(summary)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply { addView(list) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        footer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(footer)
        setContentView(root)

        // Vis de sidst kendte rum med det samme, og hent dem friske bagefter
        val cached = readCache()
        if (cached.isNotEmpty()) { rooms = MultiRooms.filter(p, duid, cached); loaded = true }
        render()
        if (loaded) say(openText())
        Thread {
            try {
                val fresh = Rr.rooms(p, duid)
                if (fresh.isNotEmpty()) writeCache(fresh)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    val first = !loaded
                    rooms = MultiRooms.filter(p, duid, fresh); loaded = true
                    chosen.retainAll(rooms.map { it.first }.toSet())
                    render()
                    if (first) say(openText())
                }
            } catch (t: Throwable) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!loaded) {
                        summary.text = Lang.tr("Kunne ikke hente rum. Støvsugeren skal være online og have et gemt kort.")
                        say(summary.text.toString())
                    }
                }
            }
        }.start()
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun m(x: Int, y: Int) = (x + (y - x) * t).toInt()
        return android.graphics.Color.rgb(m(android.graphics.Color.red(a), android.graphics.Color.red(b)),
            m(android.graphics.Color.green(a), android.graphics.Color.green(b)), m(android.graphics.Color.blue(a), android.graphics.Color.blue(b)))
    }

    private fun openText() = Lang.tr("Vælg rum. Tryk på de rum, der skal rengøres, og tryk så på start.")

    private fun readCache(): List<Pair<Int, String>> = try {
        val a = JSONArray(p.getString("roomlist_$duid", "[]"))
        (0 until a.length()).map { val o = a.getJSONArray(it); Pair(o.getInt(0), o.getString(1)) }
    } catch (_: Throwable) { emptyList() }

    private fun writeCache(r: List<Pair<Int, String>>) {
        val a = JSONArray()
        r.forEach { a.put(JSONArray().put(it.first).put(it.second)) }
        p.edit().putString("roomlist_$duid", a.toString()).apply()
    }

    private fun chosenNames() = rooms.filter { it.first in chosen }.map { it.second }

    private fun render() {
        val names = chosenNames()
        summary.text = if (!loaded) Lang.tr("Henter rum...")
        else if (names.isEmpty()) Lang.tr("Ingen rum valgt")
        else Lang.tr("Valgt") + ": " + Phrases.joinNames(names)
        list.removeAllViews()
        val dm = resources.displayMetrics
        val n = rooms.size.coerceAtLeast(1)
        // Så store knapper som muligt: skærmen minus overskrift og start-knap deles mellem rummene
        val avail = dm.heightPixels - 620
        val h = (avail / n - 16).coerceIn(150, 400)
        for ((id, name) in rooms) {
            val on = id in chosen
            val own = colMap[id]?.let { Cfg.COLOR_VALUES[it.coerceIn(0, Cfg.COLOR_VALUES.size - 1)] } ?: color
            val dim = blend(own, 0xFF202020.toInt(), 0.62f)
            list.addView(Ui.button(this, (if (on) "✔  " else "☐  ") + name, if (on) own else dim, h, 44).apply {
                contentDescription = name + (if (on) ", valgt" else ", ikke valgt")
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    Fb.tap(this@RoomPickActivity)
                    if (on) chosen.remove(id) else chosen.add(id)
                    val nm = chosenNames()
                    val sel = if (nm.isEmpty()) Lang.tr("Intet rum er valgt") else Lang.tr("Valgt er") + " " + Phrases.joinNames(nm)
                    say((if (on) "$name " + Lang.tr("fjernet") else "$name " + Lang.tr("valgt")) + ". " + sel)
                    render()
                }
            })
        }
        footer.removeAllViews()
        val k = chosen.size
        val label = if (k == 0) "▶ START (vælg rum først)" else if (k == 1) "▶ START" else "▶ START ($k rum)"
        footer.addView(Ui.button(this, label, if (k == 0) Theme.neutral else color, 240, 48).apply {
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener {
                Fb.tap(this@RoomPickActivity)
                if (chosen.isEmpty()) { say(Lang.tr("Vælg mindst ét rum først")); return@setOnClickListener }
                start()
            }
        })
    }

    private fun start() {
        val sel = rooms.filter { it.first in chosen }
        val t = tmpl
        val spec = if (t != null) RoomSpec.S(sel.map { it.first }, sel.map { it.second }, t.times, t.mode, t.ask, t.fan, t.water, t.askTimes)
        else RoomSpec.S(sel.map { it.first }, sel.map { it.second }, 1, "keep", false, 0, 0)
        startActivity(Intent(this, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("kind", "room").putExtra("label", RoomSpec.label(spec)).putExtra("value", RoomSpec.encode(spec)).putExtra("duid", duid))
        finish()
    }
}

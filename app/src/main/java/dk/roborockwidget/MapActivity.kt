package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject

/** Kortskærm til svagsynede: se hvor støvsugeren er, hvad den har nået, og vælg rum. */
class MapActivity : Activity() {
    private lateinit var p: android.content.SharedPreferences
    private lateinit var duid: String
    private lateinit var mv: MapView
    private lateinit var status: TextView
    private lateinit var info: TextView
    private val h = Handler(Looper.getMainLooper())
    private var alive = false
    private var busy = false
    private var names: Map<Int, String> = emptyMap()
    private var lastMap: RrMap? = null

    private val ACTIVE = setOf(5, 11, 16, 17, 18, 22, 23, 26)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        duid = intent.getStringExtra("duid") ?: Rr.devices(p).firstOrNull()?.duid ?: run { finish(); return }
        names = loadNames()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14, 14, 14, 14) }
        Theme.applyBg(root)
        status = TextView(this).apply { textSize = 22f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD; text = Lang.tr("Henter kort...") }
        root.addView(status)
        mv = MapView(this)
        mv.onSelect = { updateInfo() }
        root.addView(mv, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 10; bottomMargin = 8 })
        info = TextView(this).apply { textSize = 20f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD }
        root.addView(info)

        fun row(vararg v: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            v.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 6; rightMargin = 6 }) }
        }
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 120, 24).apply { setOnClickListener { Fb.tap(this@MapActivity); f() } }

        root.addView(row(
            btn("＋", Theme.neutral) { mv.zoomBy(1.6f) },
            btn("－", Theme.neutral) { mv.zoomBy(1f / 1.6f) },
            btn("↻ OPDATER", Theme.neutral) { load() }
        ))
        root.addView(row(
            btn("▶ RENGØR VALGTE RUM", Ui.GREEN) { cleanSelected() }
        ))
        root.addView(row(
            btn("⏸ PAUSE", Ui.ORANGE) { quick("app_pause", "Pause") },
            btn("🏠 HJEM", Ui.YELLOW) { quick("app_charge", "Sender hjem") }
        ))
        root.addView(row(
            btn("NAVNGIV RUM", Theme.neutral) { nameDialog() },
            btn("SKJUL RUM", Theme.neutral) { hideDialog() }
        ))
        root.addView(row(
            btn("✖ LUK", Ui.RED) { finish() }
        ))
        setContentView(root)
    }

    override fun onResume() { super.onResume(); alive = true; load() }
    override fun onPause() { super.onPause(); alive = false; h.removeCallbacksAndMessages(null) }

    private fun loadNames(): Map<Int, String> = try {
        val o = JSONObject(p.getString("seg_$duid", "{}") ?: "{}")
        o.keys().asSequence().associate { it.toInt() to o.optString(it) } + Rr.customNames(p, duid)
    } catch (_: Exception) { Rr.customNames(p, duid) }

    private fun idSet(key: String): MutableSet<Int> =
        (p.getString(key + duid, "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()

    private fun hiddenSet(m: RrMap?): Set<Int> {
        if (m == null) return emptySet()
        val hide = idSet("maphide_"); val show = idSet("mapshow_")
        return m.rooms.values.filter { r -> r.id in hide || (r.id !in show && autoFake(r, m)) }.map { it.id }.toSet()
    }

    /** "Falske" rum: meget små, eller uden navn i Roborock-appen (fx set ud gennem en glasdør). */
    private fun autoFake(r: RrMap.Room, m: RrMap): Boolean {
        if (r.m2 < 1.0f) return true
        if (names.isNotEmpty() && names[r.id] == null) return true
        return false
    }

    private fun load() {
        if (busy) return
        busy = true
        status.text = Lang.tr("Henter kort...")
        Thread {
            var st: Rr.St? = null
            var map: RrMap? = null
            var err: String? = null
            try { st = Rr.statusInfo(p, duid) } catch (e: Exception) { err = e.message }
            try { map = Rr.fetchMap(p, duid) } catch (e: Exception) { err = e.message }
            if (map != null && (names.isEmpty() || map.rooms.keys.any { names[it] == null })) {
                try { Rr.rooms(p, duid); names = loadNames() } catch (_: Exception) {}
            }
            runOnUiThread {
                busy = false
                if (!alive) return@runOnUiThread
                if (map != null) lastMap = map
                val m = lastMap
                val stuck = st != null && (st.error in ErrorCodes.STUCK)
                mv.stuck = stuck
                mv.setData(m, names, hiddenSet(m))
                showStatus(st, m, map == null, err)
                updateInfo()
                if (st != null && st.state in ACTIVE) h.postDelayed({ if (alive) load() }, 15000)
            }
        }.start()
    }

    private fun showStatus(st: Rr.St?, m: RrMap?, mapFailed: Boolean, err: String?) {
        val sb = StringBuilder()
        if (st != null) {
            sb.append(Lang.tr(StatusLine.name(st.state)))
            if (st.battery >= 0) sb.append(" · ${st.battery}%")
            if (st.cleanSec > 0) sb.append(" · ${st.cleanSec / 60} min")
            if (st.cleanM2 > 0) sb.append(" · ${st.cleanM2} m²")
            if (st.error != 0) {
                var where = ""
                val rb = m?.robot
                if (rb != null) {
                    val id = m.roomAt(rb[0], rb[1])
                    if (id != null) where = " " + Lang.tr("i") + " " + (names[id] ?: Lang.tr("Rum") + " $id")
                }
                sb.append("\n⚠ ").append(if (st.error in ErrorCodes.STUCK) Lang.tr("Sidder fast") + where + ": " else "").append(ErrorCodes.text(st.error))
            }
            StatusLine.save(p, duid, st.state, st.battery)
        } else sb.append(Lang.tr("Ingen forbindelse til støvsugeren"))
        if (mapFailed) sb.append("\n").append(Lang.tr("Kortet kunne ikke hentes. Tryk OPDATER."))
        status.text = sb.toString()
        status.setTextColor(if (st != null && st.error != 0) 0xFFFF5252.toInt() else Theme.text)
        if (mapFailed && err != null && lastMap == null) status.append("\n" + err.take(80))
    }

    private fun updateInfo() {
        val sel = mv.selected.sorted().map { names[it] ?: (Lang.tr("Rum") + " $it") }
        info.text = if (sel.isEmpty()) Lang.tr("Tryk på et rum for at vælge det") else Lang.tr("Valgt") + ": " + sel.joinToString(", ")
    }

    private fun say(t: String) {
        if (p.getBoolean("speak", true)) Alerts.speakQuick(this, Lang.tr(t))
    }

    private fun quick(cmd: String, label: String) {
        say(label)
        Thread {
            val r = try { Rr.command(p, duid, cmd) } catch (e: Exception) { e.message ?: "Fejl" }
            runOnUiThread { Toast.makeText(this, Lang.tr(label) + ": " + Lang.tr(r), Toast.LENGTH_LONG).show(); h.postDelayed({ if (alive) load() }, 3000) }
        }.start()
    }

    private fun cleanSelected() {
        val ids = mv.selected.sorted()
        if (ids.isEmpty()) { say("Vælg først et rum"); Toast.makeText(this, Lang.tr("Vælg først et rum"), Toast.LENGTH_LONG).show(); return }
        val nm = ids.joinToString(" og ") { names[it] ?: (Lang.tr("Rum") + " $it") }
        say("Støvsug $nm?")
        AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Støvsug") + " " + nm + "?")
            .setPositiveButton(Lang.tr("JA, START")) { _, _ ->
                say("Starter")
                Thread {
                    val r = try { Rr.cleanRooms(p, duid, ids, 1, 0, 0) } catch (e: Exception) { e.message ?: "Fejl" }
                    Monitor.boost(this)
                    runOnUiThread { Toast.makeText(this, Lang.tr(r), Toast.LENGTH_LONG).show(); h.postDelayed({ if (alive) load() }, 4000) }
                }.start()
            }
            .setNegativeButton(Lang.tr("NEJ"), null).show()
    }

    private fun nameDialog() {
        val m = lastMap ?: run { Toast.makeText(this, Lang.tr("Intet kort endnu"), Toast.LENGTH_SHORT).show(); return }
        val ids = m.rooms.keys.filter { it in mv.visibleRooms() }.sorted()
        if (ids.isEmpty()) return
        // Er der valgt ét rum, navngives det direkte
        val only = mv.selected.toList()
        fun ask(id: Int) {
            val input = Ui.input(this, "Navn på rummet", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            input.setText(names[id] ?: "")
            input.setSelection(input.text.length)
            val box = LinearLayout(this).apply { setBackgroundColor(Theme.bg); setPadding(30, 30, 30, 10); addView(input) }
            AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Navn på rummet"))
                .setView(box)
                .setPositiveButton("OK") { _, _ ->
                    Rr.setCustomName(p, duid, id, input.text.toString())
                    names = loadNames(); mv.setData(lastMap, names, hiddenSet(lastMap)); updateInfo()
                }
                .setNeutralButton(Lang.tr("NULSTIL")) { _, _ ->
                    Rr.setCustomName(p, duid, id, null)
                    names = loadNames(); mv.setData(lastMap, names, hiddenSet(lastMap)); updateInfo()
                }
                .setNegativeButton(Lang.tr("ANNULLER"), null).show()
        }
        if (only.size == 1) { ask(only[0]); return }
        Ui.pick(this, "Hvilket rum vil du navngive?", ids.map { names[it] ?: (Lang.tr("Rum") + " $it") }) { w -> ask(ids[w]) }
    }

    private fun hideDialog() {
        val m = lastMap ?: run { Toast.makeText(this, Lang.tr("Intet kort endnu"), Toast.LENGTH_SHORT).show(); return }
        val rooms = m.rooms.values.sortedBy { it.id }
        val hid = hiddenSet(m)
        val items = rooms.map { (names[it.id] ?: (Lang.tr("Rum") + " ${it.id}")) + String.format(" (%.1f m²)", it.m2) }
        val lv = ListView(this)
        lv.choiceMode = ListView.CHOICE_MODE_MULTIPLE
        lv.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_multiple_choice, items) {
            override fun getView(pos: Int, cv: View?, parent: android.view.ViewGroup): View {
                val v = super.getView(pos, cv, parent) as CheckedTextView
                v.textSize = 24f; v.setPadding(24, 24, 24, 24); return v
            }
        }
        rooms.forEachIndexed { i, r -> lv.setItemChecked(i, r.id in hid) }
        AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Sæt hak ved rum, der skal skjules (falske rum)")).setView(lv)
            .setPositiveButton("OK") { _, _ ->
                val hide = idSet("maphide_"); val show = idSet("mapshow_")
                rooms.forEachIndexed { i, r ->
                    if (lv.isItemChecked(i)) { hide.add(r.id); show.remove(r.id) } else { show.add(r.id); hide.remove(r.id) }
                }
                p.edit().putString("maphide_$duid", hide.joinToString(",")).putString("mapshow_$duid", show.joinToString(",")).apply()
                mv.setData(m, names, hiddenSet(m)); updateInfo()
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }
}

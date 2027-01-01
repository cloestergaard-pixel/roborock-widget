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
    private lateinit var spotBtn: Button
    private val SPOT_SIZES = listOf("Lille (0,5 m)", "Mellem (1 m)", "Stor (1,5 m)", "Meget stor (2 m)")
    private val SPOT_M = floatArrayOf(0.5f, 1f, 1.5f, 2f)
    private val LAYERS = listOf(
        "names" to "Rumnavne", "path" to "Hvad den har nået (blå streg)", "nogo" to "Forbudte zoner (no-go)",
        "walls" to "Virtuelle vægge", "nomop" to "Zoner uden moppe", "charger" to "Laderen", "robot" to "Støvsugeren",
        "obst" to "Forhindringer (små prikker)"
    )

    private val ACTIVE = setOf(5, 11, 16, 17, 18, 22, 23, 26)

    private var settingsMode = false

    /** Kør på skærmtråden, men kun hvis skærmen stadig findes, og fang fejl, så appen aldrig lukker. */
    private fun ui(f: () -> Unit) = runOnUiThread {
        if (isFinishing || isDestroyed) return@runOnUiThread
        try { f() } catch (t: Throwable) { CrashLog.save(this, t) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        try { create() } catch (t: Throwable) {
            CrashLog.save(this, t)
            Toast.makeText(this, Lang.tr("Kortet kunne ikke åbnes. Se fejlloggen."), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun create() {
        p = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        settingsMode = intent.getBooleanExtra("settings", false)
        if (settingsMode && Backup.locked(p)) { finish(); return }
        duid = intent.getStringExtra("duid") ?: Rr.devices(p).firstOrNull()?.duid ?: run { finish(); return }
        names = loadNames()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14, 14, 14, 14) }
        Theme.applyBg(root)
        status = TextView(this).apply { textSize = 22f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD; text = Lang.tr("Henter kort...") }
        root.addView(status)
        mv = MapView(this)
        mv.onSelect = { updateInfo() }
        mv.onSpot = { confirmSpot() }
        mv.spotSideM = SPOT_M[p.getInt("spotsz", 1).coerceIn(0, 3)]
        mv.layers = (p.getString("maplayers", null)?.split(",")?.filter { it.isNotBlank() }?.toSet())
            ?: setOf("names", "path", "nogo", "walls", "nomop", "charger", "robot")
        root.addView(mv, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 10; bottomMargin = 8 })
        info = TextView(this).apply { textSize = 20f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD }
        root.addView(info)

        fun row(vararg v: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            v.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 6; rightMargin = 6 }) }
        }
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 120, 24).apply { setOnClickListener { Fb.tap(this@MapActivity); f() } }
        /** Knap med lup: hvis lup er slået til for kortet, forstørres knappen først. */
        fun lbtn(t: String, c: Int, f: () -> Unit) = btn(t, c) { lup(t, c, f) }

        val off = offButtons()
        fun rowIf(vararg e: Pair<String, View>) {
            val v = e.filter { it.first == "" || it.first !in off }.map { it.second }
            if (v.isNotEmpty()) root.addView(row(*v.toTypedArray()))
        }
        spotBtn = lbtn("📍 PUNKT", Ui.YELLOW) { toggleSpot() }
        if (settingsMode) {
            status.text = Lang.tr("Kortindstillinger")
            root.addView(row(btn("⚙ VALG", Ui.GREEN) { moreMenu() }, btn("✖ LUK", Ui.RED) { finish() }))
        } else {
            rowIf("zoom" to btn("＋", Theme.neutral) { mv.zoomBy(1.6f) }, "zoom" to btn("－", Theme.neutral) { mv.zoomBy(1f / 1.6f) },
                "refresh" to lbtn("↻ OPDATER", Theme.neutral) { load() })
            rowIf("clean" to lbtn("▶ RENGØR VALGTE RUM", Ui.GREEN) { cleanSelected() })
            rowIf("pause" to lbtn("⏸ PAUSE", Ui.ORANGE) { quick("app_pause", "Pause") },
                "home" to lbtn("🏠 HJEM", Ui.YELLOW) { quick("app_charge", "Sender hjem") })
            rowIf("spot" to spotBtn, "" to btn("✖ LUK", Ui.RED) { finish() })
        }
        setContentView(root)
    }

    override fun onResume() { super.onResume(); alive = true; try { load() } catch (t: Throwable) { CrashLog.save(this, t) } }
    override fun onDestroy() { alive = false; h.removeCallbacksAndMessages(null); super.onDestroy() }

    /** Lup til kortets knapper (eget valg i indstillinger): forstør knappen, og tryk igen for at aktivere. */
    private fun lup(label: String, color: Int, act: () -> Unit) {
        if (!p.getBoolean("maplup", false) || isFinishing) { act(); return }
        val dlg = android.app.Dialog(this, Theme.dialog)
        val hh = (resources.displayMetrics.heightPixels * 0.38).toInt()
        val shownAt = System.currentTimeMillis()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(30, 40, 30, 30); setBackgroundColor(Theme.bg)
            addView(TextView(this@MapActivity).apply {
                text = Lang.tr("Tryk igen for at aktivere, eller tryk på luk")
                textSize = 26f; setTextColor(Ui.YELLOW); typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, 0, 0, 24)
            })
            addView(Ui.button(this@MapActivity, label, color, hh, 120).apply {
                setOnClickListener {
                    if (System.currentTimeMillis() - shownAt < 700) return@setOnClickListener
                    Fb.tap(this@MapActivity, 300, true)
                    dlg.dismiss()
                    try { act() } catch (t: Throwable) { CrashLog.save(this@MapActivity, t) }
                }
            })
            addView(Ui.button(this@MapActivity, "✖ LUK UDEN AT AKTIVERE", Theme.neutral, 200).apply {
                setOnClickListener { Fb.tap(this@MapActivity); dlg.dismiss() }
            })
        }
        dlg.setContentView(ScrollView(this).apply { addView(box) })
        dlg.show()
        say(label + ". " + Lang.tr("Tryk igen for at aktivere, eller tryk på luk"))
    }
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
        if (lastMap == null) {
            try {
                val f = java.io.File(filesDir, "mapcache_$duid.bin")
                if (f.exists()) {
                    val cm = RrMap.parse(f.readBytes())
                    if (cm != null) {
                        lastMap = cm
                        mv.setData(cm, names, hiddenSet(cm))
                        status.text = Lang.tr("Viser sidste kort - henter nyt...")
                    }
                }
            } catch (_: Throwable) {}
        }
        Thread {
          try {
            var st: Rr.St? = null
            var map: RrMap? = null
            var err: String? = null
            try { st = Rr.statusInfo(p, duid) } catch (e: Exception) { err = e.message }
            try { map = Rr.fetchMap(p, duid) } catch (e: Exception) { err = e.message }
            if (map != null && (names.isEmpty() || map.rooms.keys.any { names[it] == null })) {
                try { Rr.rooms(p, duid); names = loadNames() } catch (_: Exception) {}
            }
            try {
                val raw = Rr.lastRaw
                if (map != null && raw != null) java.io.File(filesDir, "mapcache_$duid.bin").writeBytes(raw)
            } catch (_: Throwable) {}
            ui {
                busy = false
                h.removeCallbacksAndMessages(null)
                if (!alive) return@ui
                if (map != null) lastMap = map
                val m = lastMap
                val stuck = st != null && (st.error in ErrorCodes.STUCK)
                mv.stuck = stuck
                mv.setData(m, names, hiddenSet(m))
                showStatus(st, m, map == null, err)
                updateInfo()
                if (st != null && st.state in ACTIVE) h.postDelayed({ if (alive) load() }, 15000)
            }
          } catch (t: Throwable) { CrashLog.save(this, t); busy = false }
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
        if (mv.spotMode) { info.text = Lang.tr("Tryk på det sted, der skal rengøres"); return }
        info.text = if (sel.isEmpty()) Lang.tr("Tryk på et rum for at vælge det") else Lang.tr("Valgt") + ": " + sel.joinToString(", ")
    }

    private fun say(t: String) {
        if (p.getBoolean("speak", true)) Alerts.speakQuick(this, Lang.tr(t))
    }

    private fun quick(cmd: String, label: String) {
        say(label)
        Thread {
            val r = try { Rr.command(p, duid, cmd) } catch (e: Throwable) { e.message ?: "Fejl" }
            ui { Toast.makeText(this, Lang.tr(label) + ": " + Lang.tr(r), Toast.LENGTH_LONG).show(); h.postDelayed({ if (alive) load() }, 3000) }
        }.start()
    }

    private fun cleanSelected() {
        val ids = mv.selected.sorted()
        if (ids.isEmpty()) { say("Vælg først et rum"); Toast.makeText(this, Lang.tr("Vælg først et rum"), Toast.LENGTH_LONG).show(); return }
        val nm = ids.joinToString(" og ") { names[it] ?: (Lang.tr("Rum") + " $it") }
        fun start(times: Int) {
            say("Starter")
            Thread {
                try {
                    val r = try { Rr.cleanRooms(p, duid, ids, times, 0, 0) } catch (e: Exception) { e.message ?: "Fejl" }
                    Monitor.boost(this)
                    ui { Toast.makeText(this, Lang.tr(r), Toast.LENGTH_LONG).show(); h.postDelayed({ if (alive) load() }, 4000) }
                } catch (t: Throwable) { CrashLog.save(this, t) }
            }.start()
        }
        if (p.getBoolean("maptimes", true)) {
            say("Hvor mange gange skal den køre i $nm?")
            AlertDialog.Builder(this, Theme.dialog).setTitle(nm + ": " + Lang.tr("Hvor mange gange?"))
                .setItems(arrayOf(Lang.tr("1 GANG"), Lang.tr("2 GANGE"), Lang.tr("ANNULLER"))) { _, w -> if (w == 0) start(1) else if (w == 1) start(2) }
                .show()
        } else {
            say("Støvsug $nm?")
            AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Støvsug") + " " + nm + "?")
                .setPositiveButton(Lang.tr("JA, START")) { _, _ -> start(1) }
                .setNegativeButton(Lang.tr("NEJ"), null).show()
        }
    }

    private fun toggleSpot() {
        mv.spotMode = !mv.spotMode
        if (!mv.spotMode) mv.spot = null
        spotBtn.text = if (mv.spotMode) Lang.tr("📍 PUNKT: TIL") else Lang.tr("📍 PUNKT")
        if (mv.spotMode) { mv.selected.clear(); say("Tryk på det sted, der skal rengøres"); Toast.makeText(this, Lang.tr("Tryk på det sted, der skal rengøres"), Toast.LENGTH_LONG).show() }
        mv.setData(lastMap, names, hiddenSet(lastMap)); updateInfo()
    }

    private fun confirmSpot() {
        val m = lastMap ?: return
        val sp = mv.spot ?: return
        val side = mv.spotSideM
        val half = side * 20f / 2f
        say("Rengør her?")
        AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Rengør her?") + String.format(" (%.1f m)", side).replace('.', ','))
            .setPositiveButton(Lang.tr("JA, START")) { _, _ ->
                say("Starter")
                val x1 = m.toMapX(sp[0] - half); val x2 = m.toMapX(sp[0] + half)
                val y1 = m.toMapY(sp[1] + half); val y2 = m.toMapY(sp[1] - half)
                Thread {
                    val ok = try { Rr.spotClean(p, duid, x1, y1, x2, y2) } catch (e: Exception) { false }
                    Monitor.boost(this)
                    ui {
                        Toast.makeText(this, Lang.tr(if (ok) "Punktrengøring startet" else "Støvsugeren svarede ikke. Prøv igen."), Toast.LENGTH_LONG).show()
                        mv.spot = null; mv.spotMode = false; spotBtn.text = Lang.tr("📍 PUNKT"); mv.invalidate()
                        h.postDelayed({ if (alive) load() }, 4000)
                    }
                }.start()
            }
            .setNegativeButton(Lang.tr("NEJ")) { _, _ -> mv.spot = null; mv.invalidate() }.show()
    }

    private val BTNS = listOf(
        "zoom" to "Zoom ( ＋ og － )", "refresh" to "↻ OPDATER", "clean" to "▶ RENGØR VALGTE RUM",
        "pause" to "⏸ PAUSE", "home" to "🏠 HJEM", "spot" to "📍 PUNKT"
    )

    private fun offButtons(): Set<String> = (p.getString("mapbtn_off", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet()

    private fun buttonsDialog() {
        val off = offButtons()
        val checked = BooleanArray(BTNS.size) { BTNS[it].first !in off }
        AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Vælg hvilke knapper der vises"))
            .setMultiChoiceItems(BTNS.map { Lang.tr(it.second) }.toTypedArray(), checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("OK") { _, _ ->
                val hide = BTNS.indices.filter { !checked[it] }.map { BTNS[it].first }
                p.edit().putString("mapbtn_off", hide.joinToString(",")).apply()
                recreate()
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }

    private fun moreMenu() {
        val items = listOf("NAVNGIV RUM", "SKJUL RUM", "VIS PÅ KORTET", "STØRRELSE PÅ PUNKT", "KNAPPER PÅ KORTET")
        Ui.pick(this, "Kortindstillinger", items) { w ->
            when (w) {
                0 -> nameDialog()
                1 -> hideDialog()
                2 -> layersDialog()
                3 -> Ui.pick(this, "Størrelse på punkt", SPOT_SIZES) { s -> p.edit().putInt("spotsz", s).apply(); mv.spotSideM = SPOT_M[s]; mv.invalidate() }
                4 -> buttonsDialog()
            }
        }
    }

    private fun layersDialog() {
        val checked = BooleanArray(LAYERS.size) { LAYERS[it].first in mv.layers }
        AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Vælg hvad der vises på kortet"))
            .setMultiChoiceItems(LAYERS.map { Lang.tr(it.second) }.toTypedArray(), checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("OK") { _, _ ->
                val sel = LAYERS.indices.filter { checked[it] }.map { LAYERS[it].first }.toSet()
                p.edit().putString("maplayers", sel.joinToString(",")).apply()
                mv.applyLayers(sel)
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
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

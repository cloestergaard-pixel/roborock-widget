package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.*

/** Se og redigér støvsugerens tidsplaner med store knapper. */
class ScheduleActivity : Activity() {
    private lateinit var p: android.content.SharedPreferences
    private lateinit var duid: String
    private lateinit var list: LinearLayout
    private lateinit var info: TextView
    private var plans: List<Rr.Timer> = emptyList()
    private var busy = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        duid = intent.getStringExtra("duid") ?: Rr.devices(p).firstOrNull()?.duid ?: run { finish(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 60, 24, 24) }
        Theme.applyBg(root)
        root.addView(Ui.title(this, "Tidsplan"))
        info = TextView(this).apply { textSize = 20f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 8, 0, 8) }
        root.addView(info)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 120, 24).apply { setOnClickListener { Fb.tap(this@ScheduleActivity); f() } }
        root.addView(btn("➕ NY TIDSPLAN", Ui.GREEN) { edit(null) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("↻ OPDATER", Theme.neutral) { load() }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("✖ LUK", Ui.RED) { finish() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)
        setContentView(root)
    }

    override fun onResume() { super.onResume(); load() }

    private fun load() {
        if (busy) return
        busy = true
        info.text = Lang.tr("Henter tidsplaner...")
        Thread {
            var err: String? = null
            val l = try { Rr.getTimers(p, duid) } catch (e: Exception) { err = e.message; emptyList() }
            if (err == null) p.edit().putString("plan_$duid", "${l.count { it.on }},${l.size}").putString("plancron_$duid", l.filter { it.on }.joinToString("|") { it.cron }).apply()
            runOnUiThread { busy = false; plans = l; show(err) }
        }.start()
    }

    private fun show(err: String?) {
        list.removeAllViews()
        info.text = when {
            err != null -> Lang.tr("Kunne ikke hente tidsplaner") + ": " + Lang.tr(err)
            plans.isEmpty() -> Lang.tr("Ingen tidsplaner endnu")
            plans.any { it.on } -> "⏰ " + Lang.tr("Tidsplan er slået TIL")
            else -> "⏰ " + Lang.tr("Alle tidsplaner er slået FRA")
        }
        StatusLine.refreshWidgets(this)
        for (t in plans) {
            val card = Ui.card(this)
            card.addView(TextView(this).apply {
                text = (if (t.on) "● " else "○ ") + Rr.cronText(t.cron) + "  –  " + Lang.tr(if (t.on) "TIL" else "FRA")
                textSize = 26f; setTextColor(Theme.text); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 16, 0, 8)
            })
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fun b(txt: String, c: Int, f: () -> Unit) = Ui.button(this, txt, c, 110, 20).apply { setOnClickListener { Fb.tap(this@ScheduleActivity); f() } }
            r.addView(b(if (t.on) "SLÅ FRA" else "SLÅ TIL", if (t.on) Ui.ORANGE else Ui.GREEN) { run("Opdaterer...") { Rr.setTimerOn(p, duid, t.id, !t.on) } }, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(b("ÆNDR", Theme.neutral) { edit(t) }, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(b("SLET", Ui.RED) {
                AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Slet tidsplanen?"))
                    .setPositiveButton(Lang.tr("JA, SLET")) { _, _ -> run("Sletter...") { Rr.deleteTimer(p, duid, t.id) } }
                    .setNegativeButton(Lang.tr("NEJ"), null).show()
            }, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(r)
            list.addView(card)
        }
    }

    private fun run(msg: String, f: () -> Boolean) {
        info.text = Lang.tr(msg)
        Thread {
            val ok = try { f() } catch (e: Exception) { false }
            runOnUiThread {
                if (!ok) Toast.makeText(this, Lang.tr("Støvsugeren svarede ikke. Prøv igen."), Toast.LENGTH_LONG).show()
                busy = false; load()
            }
        }.start()
    }

    private val DAYS = listOf("Mandag", "Tirsdag", "Onsdag", "Torsdag", "Fredag", "Lørdag", "Søndag")

    /** Ny eller ændret tidsplan: vælg tid, derefter dage. */
    private fun edit(old: Rr.Timer?) {
        val f = old?.cron?.trim()?.split(Regex("\\s+"))
        var h = f?.getOrNull(1)?.toIntOrNull() ?: 9
        var m = f?.getOrNull(0)?.toIntOrNull() ?: 0
        TimePickerDialog(this, Theme.dialog, { _, hh, mm ->
            h = hh; m = mm
            val checked = BooleanArray(7) { true }
            val dd = f?.getOrNull(4)
            if (old != null && dd != null && dd != "*") {
                val nums = dd.split(",").mapNotNull { it.toIntOrNull() }.map { if (it == 7) 0 else it }
                for (i in 0..6) checked[i] = ((i + 1) % 7) in nums
            }
            AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Hvilke dage?"))
                .setMultiChoiceItems(DAYS.map { Lang.tr(it) }.toTypedArray(), checked) { _, i, c -> checked[i] = c }
                .setPositiveButton("OK") { _, _ ->
                    val sel = (0..6).filter { checked[it] }
                    if (sel.isEmpty()) { Toast.makeText(this, Lang.tr("Vælg mindst én dag"), Toast.LENGTH_LONG).show(); return@setPositiveButton }
                    val days = if (sel.size == 7) "*" else sel.joinToString(",") { ((it + 1) % 7).toString() }
                    val cron = "$m $h * * $days"
                    val action = old?.action ?: plans.firstOrNull()?.action
                    run("Gemmer...") {
                        val ok = Rr.addTimer(p, duid, cron, action, old?.on ?: true)
                        if (ok && old != null) Rr.deleteTimer(p, duid, old.id)
                        ok
                    }
                }
                .setNegativeButton(Lang.tr("ANNULLER"), null).show()
        }, h, m, true).show()
    }
}

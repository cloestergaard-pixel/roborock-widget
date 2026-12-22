package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

/** Log over rengøring og hændelser, med store tydelige linjer. */
class LogActivity : Activity() {
    private lateinit var p: android.content.SharedPreferences
    private lateinit var list: LinearLayout
    private lateinit var info: TextView
    private lateinit var toggle: Button

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 60, 24, 24) }
        Theme.applyBg(root)
        root.addView(Ui.title(this, "Log"))
        info = TextView(this).apply { textSize = 18f; setTextColor(Theme.text); setPadding(0, 4, 0, 8) }
        root.addView(info)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 110, 22).apply { setOnClickListener { Fb.tap(this@LogActivity); f() } }
        toggle = btn("", if (EventLog.on(p)) Ui.GREEN else Ui.RED) {
            p.edit().putBoolean("log_on", !EventLog.on(p)).apply(); recreate()
        }
        root.addView(toggle)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("DEL", Theme.neutral) { share() }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("RYD LOG", Ui.ORANGE) {
            AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Slet hele loggen?"))
                .setPositiveButton(Lang.tr("JA, SLET")) { _, _ -> EventLog.clear(p); refresh() }
                .setNegativeButton(Lang.tr("NEJ"), null).show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("✖ LUK", Ui.RED) { finish() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)
        setContentView(root)
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun fmtDay(t: Long) = SimpleDateFormat("EEEE d. MMMM yyyy", Lang.locale).format(Date(t)).replaceFirstChar { it.uppercase() }
    private fun fmtTime(t: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))

    private fun refresh() {
        val on = EventLog.on(p)
        toggle.text = Lang.tr("LOG") + ": " + Lang.tr(if (on) "TIL" else "FRA")
        info.text = Lang.tr("Tidspunkterne er, hvornår appen opdagede det (op til få minutter efter).")
        list.removeAllViews()
        val all = EventLog.all(p)
        if (all.isEmpty()) {
            list.addView(TextView(this).apply { text = Lang.tr(if (on) "Ingen hændelser endnu" else "Loggen er slået fra"); textSize = 22f; setTextColor(Theme.text); setPadding(0, 30, 0, 0) })
            return
        }
        var lastDay = ""
        for (e in all) {
            val day = fmtDay(e.t)
            if (day != lastDay) {
                lastDay = day
                list.addView(TextView(this).apply { text = day; textSize = 20f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Theme.text); setPadding(0, 28, 0, 6) })
            }
            list.addView(TextView(this).apply {
                text = fmtTime(e.t) + "   " + e.icon + " " + Lang.tr(e.text) + (if (e.robot.isNotEmpty()) " (" + e.robot + ")" else "")
                textSize = 22f; setTextColor(Theme.text); setPadding(0, 8, 0, 8)
            })
        }
    }

    private fun share() {
        val sb = StringBuilder()
        for (e in EventLog.all(p).reversed()) sb.append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(e.t))).append("  ").append(e.icon).append(" ").append(Lang.tr(e.text)).append("\n")
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, sb.toString()) }, Lang.tr("Del loggen")))
    }
}

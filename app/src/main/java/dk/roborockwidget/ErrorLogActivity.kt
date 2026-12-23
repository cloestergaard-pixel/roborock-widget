package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.*

/** Fejllog for appen: viser fejl og nedbrud til fejlfinding. Ikke det samme som loggen over rengøring. */
class ErrorLogActivity : Activity() {
    private lateinit var body: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 60, 24, 24) }
        Theme.applyBg(root)
        root.addView(Ui.title(this, "Fejllog (app-fejl)"))
        root.addView(TextView(this).apply {
            text = Lang.tr("Til fejlfinding. Det er ikke loggen over rengøring og hændelser.")
            textSize = 17f; setTextColor(Theme.text); setPadding(0, 4, 0, 10)
        })
        body = TextView(this).apply { textSize = 12f; typeface = Typeface.MONOSPACE; setTextColor(Theme.text); setTextIsSelectable(true) }
        root.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 110, 22).apply { setOnClickListener { Fb.tap(this@ErrorLogActivity); f() } }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("DEL", Ui.BLUE) { share() }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("KOPIÉR", Theme.neutral) {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Fejllog", CrashLog.all(this)))
            Toast.makeText(this, Lang.tr("Kopieret"), Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(btn("RYD FEJLLOG", Ui.ORANGE) {
            AlertDialog.Builder(this, Theme.dialog).setTitle(Lang.tr("Slet hele fejlloggen?"))
                .setPositiveButton(Lang.tr("JA, SLET")) { _, _ -> CrashLog.clearAll(this); refresh() }
                .setNegativeButton(Lang.tr("NEJ"), null).show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row2.addView(btn("✖ LUK", Ui.RED) { finish() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row2)
        setContentView(root)
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val t = CrashLog.all(this)
        body.text = if (t.isBlank()) Lang.tr("Ingen fejl gemt. Det er godt.") else t
        body.textSize = if (t.isBlank()) 22f else 12f
    }

    private fun share() {
        val t = CrashLog.all(this).ifBlank { Lang.tr("Ingen fejl gemt.") }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Roborock-widget fejllog"); putExtra(Intent.EXTRA_TEXT, t)
        }, Lang.tr("Del fejlloggen")))
    }
}

package dk.roborockwidget

import android.app.Activity
import android.os.Bundle
import android.widget.*

class HelpActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.bg)
            setPadding(36, 80, 36, 60)
        }
        root.addView(Ui.title(this, "❓ HJÆLP"))
        for ((t, body) in Help.sections()) {
            val c = Ui.card(this)
            c.addView(TextView(this).apply {
                text = t; textSize = 26f; setTextColor(Theme.accent); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 22, 0, 6)
            })
            c.addView(TextView(this).apply {
                text = body; textSize = 22f; setTextColor(Theme.text); setLineSpacing(8f, 1f)
            })
            root.addView(c)
        }
        root.addView(Ui.button(this, "LUK", Theme.neutral).apply {
            setOnClickListener { Fb.tap(this@HelpActivity); finish() }
        })
        setContentView(ScrollView(this).apply { setBackgroundColor(Theme.bg); addView(root) })
    }
}

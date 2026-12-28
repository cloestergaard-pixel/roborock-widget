package dk.roborockwidget

import android.app.Activity
import android.os.Bundle
import android.widget.*

/** Viser versionshistorikken fra assets/changelog.txt. Nyeste øverst. */
class ChangelogActivity : Activity() {
    private class Entry(val ver: Int, val date: String, val title: String, val points: MutableList<String> = ArrayList())

    private fun load(): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            assets.open("changelog.txt").bufferedReader().useLines { lines ->
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.startsWith("## ")) {
                        val parts = l.removePrefix("## ").split("|").map { it.trim() }
                        out.add(Entry(parts.getOrNull(0)?.toIntOrNull() ?: 0, parts.getOrNull(1) ?: "", parts.getOrNull(2) ?: ""))
                    } else if (l.startsWith("- ") && out.isNotEmpty()) out.last().points.add(l.removePrefix("- "))
                }
            }
        } catch (t: Throwable) { CrashLog.save(this, t) }
        return out
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val mine = Version.number(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            Theme.applyBg(this)
            setPadding(36, 80, 36, 60)
        }
        root.addView(Ui.title(this, "📜 NYHEDER"))
        root.addView(Ui.sub(this, "Din version: $mine. Listen er på dansk."))
        val list = load()
        if (list.isEmpty()) root.addView(Ui.sub(this, "Versionshistorikken kunne ikke læses."))
        for (e in list) {
            val c = Ui.card(this)
            val here = if (e.ver == mine) "   ◀ DIN VERSION" else ""
            c.addView(TextView(this).apply {
                text = "Version ${e.ver} · ${e.date}$here\n${e.title}"
                textSize = 24f; setTextColor(Theme.labelColor); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 18, 0, 6)
            })
            c.addView(TextView(this).apply {
                text = e.points.joinToString("\n") { "• $it" }
                textSize = 20f; setTextColor(Theme.text); setLineSpacing(8f, 1f)
            })
            root.addView(c)
        }
        root.addView(Ui.button(this, "LUK", Theme.neutral).apply {
            setOnClickListener { Fb.tap(this@ChangelogActivity); finish() }
        })
        setContentView(ScrollView(this).apply { Theme.applyBg(this); addView(root) })
    }
}

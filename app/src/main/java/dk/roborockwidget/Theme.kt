package dk.roborockwidget

import android.app.AlertDialog
import android.content.Context

/** Farvetemaer til appens skærme (ikke widgettens knapper). */
object Theme {
    class T(val name: String, val bg: Int, val text: Int, val accent: Int, val panel: Int, val neutral: Int, val light: Boolean)

    val ALL = listOf(
        T("Sort og gul", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFD600.toInt(), 0xFF161616.toInt(), 0xFFFFFFFF.toInt(), false),
        T("Sort og hvid", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF161616.toInt(), 0xFFFFD600.toInt(), false),
        T("Sort og cyan", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF00E5FF.toInt(), 0xFF111C22.toInt(), 0xFFFFFFFF.toInt(), false),
        T("Mørkeblå og gul", 0xFF0A1F44.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFD600.toInt(), 0xFF12306A.toInt(), 0xFFFFFFFF.toInt(), false),
        T("Mørkegrøn og lime", 0xFF062A1A.toInt(), 0xFFFFFFFF.toInt(), 0xFFC6FF00.toInt(), 0xFF0B3F27.toInt(), 0xFFFFFFFF.toInt(), false),
        T("Lys: hvid og blå", 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF0D47A1.toInt(), 0xFFE6EEFA.toInt(), 0xFF212121.toInt(), true),
        T("Lys: gul og sort", 0xFFFFF59D.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFFFFEB3B.toInt(), 0xFF0D47A1.toInt(), true)
    )

    @Volatile var idx = 0
    val cur: T get() = ALL[idx.coerceIn(0, ALL.size - 1)]
    val bg: Int get() = cur.bg
    val text: Int get() = cur.text
    val accent: Int get() = cur.accent
    val panel: Int get() = cur.panel
    val neutral: Int get() = cur.neutral
    val light: Boolean get() = cur.light
    val dialog: Int get() = if (light) AlertDialog.THEME_DEVICE_DEFAULT_LIGHT else AlertDialog.THEME_DEVICE_DEFAULT_DARK

    fun init(ctx: Context) {
        idx = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).getInt("theme", 0)
    }

    fun set(ctx: Context, i: Int) {
        idx = i
        ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putInt("theme", i).apply()
    }
}

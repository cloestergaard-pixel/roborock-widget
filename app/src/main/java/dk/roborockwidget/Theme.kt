package dk.roborockwidget

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View

/** Skins til appens skærme. Gruppe 0 = almindelige (farverige), gruppe 1 = høj kontrast til ældre og svagtsynede. */
object Theme {
    class T(
        val name: String, val group: Int, val bg: Int, val bg2: Int, val text: Int, val accent: Int, val accent2: Int,
        val panel: Int, val neutral: Int, val light: Boolean, val font: String,
        val wBg: Int, val wFrame: Int, val wGrad: Boolean
    )

    private fun c(x: Long) = x.toInt()
    private const val BLACK = 0xFF000000
    private const val WHITE = 0xFFFFFFFF
    private const val YEL = 0xFFFFD600

    /** Rækkefølgen er fast: de første 7 er høj kontrast (gemte valg fra tidligere versioner). */
    val ALL = listOf(
        T("Sort og gul", 1, c(BLACK), c(BLACK), c(WHITE), c(YEL), c(YEL), c(0xFF161616), c(WHITE), false, "sans-serif", 0, 6, false),
        T("Sort og hvid", 1, c(BLACK), c(BLACK), c(WHITE), c(WHITE), c(WHITE), c(0xFF161616), c(YEL), false, "sans-serif", 0, 10, false),
        T("Sort og cyan", 1, c(BLACK), c(BLACK), c(WHITE), c(0xFF00E5FF), c(0xFF00E5FF), c(0xFF111C22), c(WHITE), false, "sans-serif", 0, 7, false),
        T("Mørkeblå og gul", 1, c(0xFF0A1F44), c(0xFF0A1F44), c(WHITE), c(YEL), c(YEL), c(0xFF12306A), c(WHITE), false, "sans-serif", 2, 6, false),
        T("Mørkegrøn og lime", 1, c(0xFF062A1A), c(0xFF062A1A), c(WHITE), c(0xFFC6FF00), c(0xFFC6FF00), c(0xFF0B3F27), c(WHITE), false, "sans-serif", 3, 15, false),
        T("Lys: hvid og blå", 1, c(WHITE), c(WHITE), c(BLACK), c(0xFF0D47A1), c(0xFF0D47A1), c(0xFFE6EEFA), c(0xFF212121), true, "sans-serif", 5, 14, false),
        T("Lys: gul og sort", 1, c(0xFFFFF59D), c(0xFFFFF59D), c(BLACK), c(BLACK), c(BLACK), c(0xFFFFEB3B), c(0xFF0D47A1), true, "sans-serif", 6, 0, false),
        T("Aurora", 0, c(0xFF0B1030), c(0xFF2A1060), c(WHITE), c(0xFF7C6CFF), c(0xFF00D4FF), c(0xFF1B1F4A), c(0xFFE8EAFF), false, "sans-serif-medium", 2, 12, true),
        T("Solnedgang", 0, c(0xFF2B0A2E), c(0xFF5A1A1A), c(WHITE), c(0xFFFF7A18), c(0xFFFF2D87), c(0xFF3B1240), c(0xFFFFE0EC), false, "sans-serif-medium", 4, 9, true),
        T("Hav", 0, c(0xFF04222E), c(0xFF063D52), c(WHITE), c(0xFF00C2B8), c(0xFF2979FF), c(0xFF0B3447), c(0xFFD8F6F4), false, "sans-serif-medium", 2, 7, true),
        T("Skov", 0, c(0xFF06210F), c(0xFF0F3D1E), c(WHITE), c(0xFF8BC34A), c(0xFF00A86B), c(0xFF133A22), c(0xFFE3F5D8), false, "sans-serif-medium", 3, 15, true),
        T("Grafit", 0, c(0xFF121417), c(0xFF2A2F36), c(WHITE), c(0xFFB0BEC5), c(0xFF4FC3F7), c(0xFF1E2227), c(0xFFECEFF1), false, "sans-serif-medium", 1, 14, true),
        T("Lavendel (lys)", 0, c(0xFFF7F3FF), c(0xFFE6DCFF), c(0xFF1B1030), c(0xFF7E57C2), c(0xFFEC407A), c(WHITE), c(0xFF4A3B78), true, "sans-serif-medium", 5, 12, true),
        T("Mint (lys)", 0, c(0xFFF2FFFB), c(0xFFD5F5EC), c(0xFF0B2A24), c(0xFF00A88F), c(0xFF0984E3), c(WHITE), c(0xFF0B5345), true, "sans-serif-medium", 5, 8, true),
        // Samme udseende som i manualen: mørkeblå skærm, mørke kort og farvede knapper
        T("Manual (mørkeblå)", 0, c(0xFF0F1620), c(0xFF0F1620), c(WHITE), c(0xFF1565C0), c(0xFF1565C0), c(0xFF1E2A38), c(0xFF455A64), false, "sans-serif-medium", 0, 6, false)
    )
    const val MANUAL_IDX = 14

    @Volatile var idx = 0
    val cur: T get() = ALL[idx.coerceIn(0, ALL.size - 1)]
    val bg: Int get() = cur.bg
    val text: Int get() = cur.text
    val accent: Int get() = cur.accent
    val panel: Int get() = cur.panel
    val neutral: Int get() = cur.neutral
    val light: Boolean get() = cur.light
    val isManual: Boolean get() = idx == MANUAL_IDX
    /** Overskrifter: hvide i manual-udseendet, ellers skinnets accentfarve. */
    val titleColor: Int get() = if (isManual) 0xFFFFFFFF.toInt() else cur.accent
    /** Små overskrifter: orange i manual-udseendet. */
    val labelColor: Int get() = if (isManual) 0xFFFFB74D.toInt() else cur.accent
    val dialog: Int get() = if (light) AlertDialog.THEME_DEVICE_DEFAULT_LIGHT else AlertDialog.THEME_DEVICE_DEFAULT_DARK
    /** Høj kontrast-skin (ældre og svagtsynede)? */
    val elder: Boolean get() = cur.group == 1

    fun indices(group: Int): List<Int> = ALL.indices.filter { ALL[it].group == group }
    fun typeface(): Typeface = Typeface.create(cur.font, Typeface.BOLD)

    fun applyBg(v: View) {
        val t = cur
        if (t.bg2 == t.bg) v.setBackgroundColor(t.bg)
        else v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(t.bg, t.bg2))
    }

    fun init(ctx: Context) {
        val sp = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        // Engangs: skift til det nye udseende fra manualen
        if (!sp.getBoolean("theme_v2", false)) sp.edit().putInt("theme", MANUAL_IDX).putBoolean("theme_v2", true).apply()
        idx = sp.getInt("theme", MANUAL_IDX)
    }

    fun set(ctx: Context, i: Int) {
        idx = i
        ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putInt("theme", i).apply()
    }
}

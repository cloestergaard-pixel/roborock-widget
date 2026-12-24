package dk.roborockwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences

/** Gemmer seneste status og viser den som en linje øverst på widgetten. */
object StatusLine {
    fun name(state: Int): String = when (state) {
        1, 2, 3 -> "Gør klar"
        5, 11, 17, 18, 22, 23, 26 -> "Støvsuger"
        6, 15 -> "Kører hjem"
        8, 100 -> "Lader"
        9 -> "Batteriet er tomt"
        10 -> "På pause"
        12 -> "Har brug for hjælp"
        16 -> "Kører til sted"
        else -> "Hviler"
    }

    val SIZES = intArrayOf(14, 18, 24, 32, 40)
    val SIZE_NAMES = listOf("Lille", "Mellem", "Stor", "Meget stor", "Kæmpe")
    fun sizeSp(p: SharedPreferences): Float = SIZES[p.getInt("statsz", 1).coerceIn(0, SIZES.size - 1)].toFloat()

    fun plan(p: SharedPreferences, duid: String): String? {
        val s = p.getString("plan_$duid", null)?.split(",") ?: return null
        val on = s.getOrNull(0)?.toIntOrNull() ?: return null
        val tot = s.getOrNull(1)?.toIntOrNull() ?: 0
        if (tot == 0) return Lang.tr("Ingen tidsplan")
        if (on == 0) return "⏰ " + Lang.tr("Plan: FRA")
        val crons = (p.getString("plancron_$duid", "") ?: "").split("|").filter { it.isNotBlank() }
        val next = Rr.nextRun(crons)
        return "⏰ " + Lang.tr("Plan: TIL") + (if (next != null) " · " + Lang.tr("næste") + " " + Rr.nextRunText(next) else "")
    }

    /** Advarsler: vand, vandtank, fejl. */
    fun warnings(p: SharedPreferences, duid: String): List<String> {
        val w = ArrayList<String>()
        if (p.getInt("ws_$duid", 0) == 1) w.add("💧 " + Lang.tr("Vandtanken er tom – fyld vand i"))
        if (p.getBoolean("tank_$duid", false)) w.add("🪣 " + Lang.tr("Husk at tømme vandtanken"))
        val e = p.getInt("err_$duid", 0)
        if (e != 0) w.add("⚠ " + Lang.tr(ErrorCodes.text(e)))
        return w
    }

    fun saveExtra(p: SharedPreferences, duid: String, st: Rr.St) {
        val e = p.edit().putInt("ws_$duid", st.waterShort).putInt("err_$duid", st.error)
        if (st.waterBox == 0) e.putBoolean("tank_$duid", false)
        e.apply()
    }

    fun save(p: SharedPreferences, duid: String, state: Int, battery: Int) {
        p.edit().putString("st_$duid", "$state,$battery,${System.currentTimeMillis()}").apply()
    }

    fun text(p: SharedPreferences, duid: String): String? {
        val s = p.getString("st_$duid", null)?.split(",") ?: return null
        val state = s.getOrNull(0)?.toIntOrNull() ?: return null
        val bat = s.getOrNull(1)?.toIntOrNull() ?: -1
        val ts = s.getOrNull(2)?.toLongOrNull() ?: 0L
        val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts))
        val b = if (bat >= 0) " · $bat%" else ""
        val pl = plan(p, duid)?.let { " · $it" } ?: ""
        val old = System.currentTimeMillis() - ts > 45 * 60 * 1000L
        return Lang.tr(name(state)) + b + pl + (if (old) "  · " + Lang.tr("sidst set") + " " + hm else "  ($hm)")
    }

    fun refreshWidgets(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, RoborockWidget::class.java))) RoborockWidget.refresh(ctx, mgr, id)
        } catch (_: Throwable) {}
    }
}

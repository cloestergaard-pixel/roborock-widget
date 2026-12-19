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
        return Lang.tr(name(state)) + b + "  (" + hm + ")"
    }

    fun refreshWidgets(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, RoborockWidget::class.java))) RoborockWidget.refresh(ctx, mgr, id)
        } catch (_: Throwable) {}
    }
}

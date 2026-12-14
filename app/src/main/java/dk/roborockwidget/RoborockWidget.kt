package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

class RoborockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { refresh(context, mgr, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val p = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        ids.forEach { Cfg.remove(p, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, mgr, id, newOptions)
        refresh(context, mgr, id)
    }

    companion object {
        const val ACTION = "dk.roborockwidget.CMD"
        private val LINE_LAYOUTS = intArrayOf(
            R.layout.btn1, R.layout.btn2, R.layout.btn3, R.layout.btn4,
            R.layout.btn5, R.layout.btn6, R.layout.btn7, R.layout.btn8
        )
        private val GROUP_LAYOUTS = intArrayOf(
            R.layout.group1, R.layout.group2, R.layout.group3, R.layout.group4,
            R.layout.group5, R.layout.group6, R.layout.group7, R.layout.group8
        )
        private val COLOR_RES = intArrayOf(
            R.drawable.btn, R.drawable.btn_cyan, R.drawable.btn_green, R.drawable.btn_orange,
            R.drawable.btn_white, R.drawable.btn_pink, R.drawable.btn_purple,
            R.drawable.btn_red, R.drawable.btn_blue, R.drawable.btn_lime
        )

        fun defaultConfig(p: android.content.SharedPreferences): Cfg.W =
            Cfg.W(
                p.getString("defdev", null)?.takeIf { dd -> Rr.devices(p).any { it.duid == dd } } ?: (Rr.devices(p).firstOrNull()?.duid ?: ""),
                listOf(Cfg.presetGroup(p.getInt("preset", 0))), p.getBoolean("defmag", false)
            )

        private fun tint(v: RemoteViews, id: Int, color: Int) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(color))
            else v.setInt(id, "setBackgroundColor", color)
        }

        /** Overskriftens størrelse: fast, eller den største der kan stå på én linje. */
        private fun titleSp(text: String, fixed: Int, availPx: Float, sd: Float): Float {
            if (fixed > 0) return fixed.toFloat()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
            for (sp in 28 downTo 10) {
                paint.textSize = sp * sd
                if (paint.measureText(text) <= availPx) return sp.toFloat()
            }
            return 10f
        }

        private fun rowsOf(g: Cfg.G): Int {
            val cols = g.cols.coerceIn(1, 4)
            val n = g.slots.size.coerceIn(1, Cfg.maxButtons(cols))
            return (n + cols - 1) / cols
        }

        fun refresh(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
            val w = Cfg.load(p, id) ?: defaultConfig(p)
            val dm = ctx.resources.displayMetrics
            val d = dm.density
            val sd = dm.scaledDensity
            val opts = mgr.getAppWidgetOptions(id)
            val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            var wdp = if (land) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            var hdp = if (land) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            if (wdp <= 0) wdp = 250
            if (hdp <= 0) hdp = 110
            val protect = Rr.roomNameList(p)

            val v = RemoteViews(ctx.packageName, R.layout.widget)
            tint(v, R.id.frame, Cfg.PANEL_VALUES[w.frame])
            tint(v, R.id.inner, Cfg.PANEL_VALUES[w.bg])

            // widgettens overskrift
            var titleDp = 0f
            if (w.showTitle) {
                val t = w.title.ifBlank { Rr.devices(p).firstOrNull { it.duid == w.duid }?.name ?: "Robot støvsuger" }
                val sp = titleSp(t, w.titleSize, (wdp - 24) * d, sd)
                v.setViewVisibility(R.id.title, View.VISIBLE)
                v.setTextViewText(R.id.title, t)
                v.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, sp)
                v.setTextColor(R.id.title, Cfg.PANEL_VALUES[w.titleColor])
                titleDp = sp * 1.3f + 4f
            } else {
                v.setViewVisibility(R.id.title, View.GONE)
            }

            v.removeAllViews(R.id.grid)
            val innerW = wdp - 16f
            val innerH = hdp - 16f - titleDp
            if (w.groups.size == 1) {
                val g = w.groups[0]
                val rows = rowsOf(g)
                val cols = g.cols.coerceIn(1, 4)
                fillButtons(ctx, v, R.id.grid, w, g, 0, id, (innerW * d) / cols - 16 * d, (innerH * d) / rows - 16 * d, protect, sd)
            } else {
                val sumRows = w.groups.sumOf { rowsOf(it) }.coerceAtLeast(1)
                for ((gi, g) in w.groups.withIndex()) {
                    val rows = rowsOf(g)
                    val cols = g.cols.coerceIn(1, 4)
                    val gv = RemoteViews(ctx.packageName, GROUP_LAYOUTS[rows.coerceIn(1, 8) - 1])
                    tint(gv, R.id.gframe, Cfg.PANEL_VALUES[g.frame])
                    tint(gv, R.id.ginner, Cfg.PANEL_VALUES[g.bg])
                    var gTitleDp = 0f
                    if (g.showTitle && g.title.isNotBlank()) {
                        val sp = titleSp(g.title, g.titleSize, (innerW - 24) * d, sd)
                        gv.setViewVisibility(R.id.gtitle, View.VISIBLE)
                        gv.setTextViewText(R.id.gtitle, g.title)
                        gv.setTextViewTextSize(R.id.gtitle, TypedValue.COMPLEX_UNIT_SP, sp)
                        gv.setTextColor(R.id.gtitle, Cfg.PANEL_VALUES[g.titleColor])
                        gTitleDp = sp * 1.3f + 4f
                    }
                    val groupH = innerH * rows / sumRows
                    val gw = innerW - 16f
                    fillButtons(ctx, gv, R.id.ggrid, w, g, gi, id, (gw * d) / cols - 16 * d, ((groupH - 16f - gTitleDp) * d) / rows - 16 * d, protect, sd)
                    v.addView(R.id.grid, gv)
                }
            }
            mgr.updateAppWidget(id, v)
        }

        private fun fillButtons(
            ctx: Context, parent: RemoteViews, parentId: Int, w: Cfg.W, g: Cfg.G, gi: Int, widgetId: Int,
            cellW: Float, cellH: Float, protect: List<String>, sd: Float
        ) {
            val cols = g.cols.coerceIn(1, 4)
            val n = g.slots.size.coerceIn(1, Cfg.maxButtons(cols))
            var i = 0
            while (i < n) {
                val row = RemoteViews(ctx.packageName, R.layout.row)
                var k = 0
                while (k < cols && i < n) {
                    val s = g.slots[i]
                    val fixed = if (s.size > 0) s.size else w.textSize
                    val fit = TextFit.fit(s.label, cellW * 0.94f, cellH * 0.90f, sd, protect, fixed)
                    // Linjerne er lavet ud fra hele ord. Antal linjer låses i layoutet, så knappen
                    // selv kan skalere teksten, når widgetten gøres større eller mindre, uden at ord deles.
                    val lineCount = fit.text.split("\n").size.coerceIn(1, 8)
                    val b = RemoteViews(ctx.packageName, if (fixed > 0) R.layout.btn_fixed else LINE_LAYOUTS[lineCount - 1])
                    b.setTextViewText(R.id.b, fit.text)
                    if (fixed > 0) b.setTextViewTextSize(R.id.b, TypedValue.COMPLEX_UNIT_SP, fit.sp)
                    b.setInt(R.id.b, "setBackgroundResource", COLOR_RES[s.color.coerceIn(0, COLOR_RES.size - 1)])
                    b.setContentDescription(R.id.b, if (s.kind == "voice") "Talestyring" else s.label.replace("\n", " "))
                    val intent = Intent(ctx, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(Uri.parse("rr://widget/$widgetId/$gi/$i"))
                        .putExtra("id", widgetId).putExtra("g", gi).putExtra("idx", i)
                    b.setOnClickPendingIntent(
                        R.id.b,
                        PendingIntent.getActivity(ctx, widgetId * 10000 + gi * 100 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    )
                    row.addView(R.id.row, b)
                    i++; k++
                }
                parent.addView(parentId, row)
            }
        }
    }
}

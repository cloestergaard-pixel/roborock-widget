package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast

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

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        try { handle(context, intent) } catch (t: Throwable) { CrashLog.save(context, t) }
    }

    private fun handle(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        if (id < 0) return
        val p = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val w = Cfg.load(p, id) ?: return
        val mgr = AppWidgetManager.getInstance(context)
        when (intent.action) {
            ACTION_PAGE -> {
                val n = Cfg.active(p, id, w).groups.size
                if (n > 0) {
                    val cur = p.getInt("pg_$id", 0)
                    val next = ((cur + intent.getIntExtra("delta", 1)) % n + n) % n
                    p.edit().putInt("pg_$id", next).apply()
                    Fb.tap(context, 60)
                    refresh(context, mgr, id)
                    val g = Cfg.active(p, id, w).groups[next]
                    speakNav(context, p, w, g.say.ifBlank { g.title.ifBlank { Lang.tr("Side") + " ${next + 1}" } })
                }
            }
            ACTION_SWITCH -> {
                if (w.robots.size > 1) {
                    val cur = Cfg.active(p, id, w)
                    val next = w.robots[(w.robots.indexOf(cur) + 1) % w.robots.size]
                    p.edit().putString("act_$id", next.duid).putInt("pg_$id", 0).apply()
                    Fb.tap(context, 60)
                    val name = Rr.devices(p).firstOrNull { it.duid == next.duid }?.name ?: ""
                    Toast.makeText(context, Lang.tr("Nu styrer du: ") + name, Toast.LENGTH_SHORT).show()
                    refresh(context, mgr, id)
                    speakNav(context, p, w, Lang.tr("Nu styrer du: ") + name)
                }
            }
        }
    }

    private fun speakNav(ctx: Context, p: android.content.SharedPreferences, w: Cfg.W, text: String) {
        if (!w.speakNav || !p.getBoolean("speak", true)) return
        Alerts.speakQuick(ctx, text)
    }

    companion object {
        const val ACTION = "dk.roborockwidget.CMD"
        const val ACTION_PAGE = "dk.roborockwidget.PAGE"
        const val ACTION_SWITCH = "dk.roborockwidget.SWITCH"

        private val LINE_LAYOUTS = intArrayOf(
            R.layout.btn1, R.layout.btn2, R.layout.btn3, R.layout.btn4,
            R.layout.btn5, R.layout.btn6, R.layout.btn7, R.layout.btn8
        )
        private val HDR_LAYOUTS = intArrayOf(R.layout.hdr1, R.layout.hdr2, R.layout.hdr3, R.layout.hdr4, R.layout.hdr5)
        private val NAV_DP = intArrayOf(56, 72, 88, 104, 120)
        private val G_LAYOUTS = intArrayOf(
            R.layout.gbtn1, R.layout.gbtn2, R.layout.gbtn3, R.layout.gbtn4,
            R.layout.gbtn5, R.layout.gbtn6, R.layout.gbtn7, R.layout.gbtn8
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

        fun defaultConfig(p: android.content.SharedPreferences): Cfg.W {
            val dev = p.getString("defdev", null)?.takeIf { dd -> Rr.devices(p).any { it.duid == dd } }
                ?: (Rr.devices(p).firstOrNull()?.duid ?: "")
            val t = Theme.cur
            return Cfg.W(
                listOf(Cfg.R(dev, listOf(Cfg.presetGroup(p.getInt("preset", 0))))),
                magnify = p.getBoolean("defmag", false), bg = t.wBg, frame = t.wFrame, gradient = t.wGrad
            )
        }

        private fun tint(v: RemoteViews, id: Int, color: Int) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(color))
            else v.setInt(id, "setBackgroundColor", color)
        }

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

        private fun broadcast(ctx: Context, action: String, id: Int, delta: Int): PendingIntent {
            val i = Intent(ctx, RoborockWidget::class.java).setAction(action)
                .setData(Uri.parse("rr://nav/$action/$id/$delta")).putExtra("id", id).putExtra("delta", delta)
            return PendingIntent.getBroadcast(ctx, id * 10 + (if (action == ACTION_SWITCH) 3 else if (delta > 0) 1 else 2), i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Rundet toning mellem to farver som billede. */
        private fun gradientBitmap(c1: Int, c2: Int, wPx: Int, hPx: Int): Bitmap {
            val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, wPx.toFloat(), hPx.toFloat(), c1, c2, Shader.TileMode.CLAMP)
            val r = minOf(wPx, hPx) * 0.28f
            c.drawRoundRect(RectF(0f, 0f, wPx.toFloat(), hPx.toFloat()), r, r, paint)
            return bmp
        }

        private fun mix(a: Int, b: Int) = Color.rgb((Color.red(a) + Color.red(b)) / 2, (Color.green(a) + Color.green(b)) / 2, (Color.blue(a) + Color.blue(b)) / 2)

        fun refresh(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
            val w = Cfg.load(p, id) ?: defaultConfig(p)
            val robot = Cfg.active(p, id, w)
            val groups = robot.groups
            val pagesMode = w.pages && groups.size > 1
            val pg = if (pagesMode) p.getInt("pg_$id", 0).coerceIn(0, groups.size - 1) else 0
            val showSwitch = w.switchBtn && w.robots.size > 1
            val showHdr = pagesMode || showSwitch
            val robotName = Rr.devices(p).firstOrNull { it.duid == robot.duid }?.name ?: ""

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

            var titleDp = 0f
            if (w.showTitle) {
                val t = w.title.ifBlank { robotName.ifBlank { "Robot støvsuger" } }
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
            var hdrDp = 0f
            var hdrNav = 0f
            var hdrTxt = 0f
            if (showHdr) {
                val navIdx = w.navSize.coerceIn(1, 5) - 1
                val h = RemoteViews(ctx.packageName, HDR_LAYOUTS[navIdx])
                if (showSwitch) {
                    h.setViewVisibility(R.id.hsw, View.VISIBLE)
                    h.setOnClickPendingIntent(R.id.hsw, broadcast(ctx, ACTION_SWITCH, id, 0))
                    h.setContentDescription(R.id.hsw, Lang.tr("Skift støvsuger"))
                }
                val parts = ArrayList<String>()
                if (showSwitch && robotName.isNotBlank()) parts.add(robotName)
                if (pagesMode) {
                    h.setViewVisibility(R.id.hprev, View.VISIBLE)
                    h.setViewVisibility(R.id.hnext, View.VISIBLE)
                    h.setOnClickPendingIntent(R.id.hprev, broadcast(ctx, ACTION_PAGE, id, -1))
                    h.setOnClickPendingIntent(R.id.hnext, broadcast(ctx, ACTION_PAGE, id, 1))
                    h.setContentDescription(R.id.hprev, Lang.tr("Forrige side"))
                    h.setContentDescription(R.id.hnext, Lang.tr("Næste side"))
                    val g = groups[pg]
                    val dots = groups.indices.joinToString("") { if (it == pg) "●" else "○" }
                    parts.add((if (g.title.isNotBlank()) g.title else Lang.tr("Side") + " ${pg + 1}") + " " + dots)
                }
                h.setTextViewText(R.id.htitle, parts.joinToString(" · "))
                val pgG = if (pagesMode) groups[pg] else null
                val tsp = if (pgG != null && pgG.titleSize > 0) pgG.titleSize.toFloat() else if (w.titleSize > 0 && !pagesMode) w.titleSize.toFloat() else 20f
                h.setTextViewTextSize(R.id.htitle, TypedValue.COMPLEX_UNIT_SP, tsp)
                h.setTextColor(R.id.htitle, Cfg.PANEL_VALUES[pgG?.titleColor ?: w.titleColor])
                hdrNav = NAV_DP[navIdx] + 10f
                hdrTxt = tsp * 1.4f + 10f
                v.addView(R.id.grid, h)
                hdrDp = maxOf(hdrNav, hdrTxt)
            }

            val shown: List<Pair<Int, Cfg.G>> =
                if (pagesMode) listOf(Pair(pg, groups[pg])) else groups.mapIndexed { i, g -> Pair(i, g) }
            val innerW = wdp - 16f
            val stxt = if (p.getBoolean("show_status", true)) StatusLine.text(p, robot.duid) else null
            val warns = if (stxt != null) StatusLine.warnings(p, robot.duid) else emptyList()
            // Status og advarsler må højst fylde ca. 1/3 af widgetten, så knapper og pile altid er synlige
            var ssp = StatusLine.sizeSp(p)
            fun linesFor(s: String): Int = kotlin.math.ceil(s.length * ssp * 0.58f / (wdp - 20f).coerceAtLeast(60f)).toInt().coerceIn(1, 4)
            fun statH() = if (stxt != null) minOf(3, linesFor(stxt)) * ssp * 1.3f + 6f else 0f
            fun warnH() = if (warns.isNotEmpty()) warns.sumOf { minOf(2, linesFor(it)) } * ssp * 1.3f + 10f else 0f
            while (ssp > 12f && statH() + warnH() > (hdp - titleDp - hdrDp) * 0.34f) ssp -= 2f
            val statDp = statH()
            val warnDp = warnH()
            val innerH = (hdp - 16f - titleDp - hdrDp - statDp - warnDp).coerceAtLeast(30f)
            val cache = HashMap<String, Bitmap>()
            if (shown.size == 1) {
                val (gi, g) = shown[0]
                val rows = rowsOf(g)
                val cols = g.cols.coerceIn(1, 4)
                fillButtons(ctx, v, R.id.grid, w, robot.duid, g, gi, id, (innerW * d) / cols - 16 * d, (innerH * d) / rows - 16 * d, protect, sd, cache)
            } else {
                val sumRows = shown.sumOf { rowsOf(it.second) }.coerceAtLeast(1)
                for ((gi, g) in shown) {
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
                    fillButtons(ctx, gv, R.id.ggrid, w, robot.duid, g, gi, id, (gw * d) / cols - 16 * d, ((groupH - 16f - gTitleDp) * d) / rows - 16 * d, protect, sd, cache)
                    v.addView(R.id.grid, gv)
                }
            }
            if (stxt != null) {
                v.setViewVisibility(R.id.stat, View.VISIBLE)
                v.setTextViewText(R.id.stat, stxt)
                v.setTextViewTextSize(R.id.stat, android.util.TypedValue.COMPLEX_UNIT_SP, ssp)
                val open = PendingIntent.getActivity(ctx, 7000 + id, Intent(ctx, MapActivity::class.java).putExtra("duid", robot.duid)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                v.setOnClickPendingIntent(R.id.stat, open)
                v.setOnClickPendingIntent(R.id.warn, open)
                if (warns.isNotEmpty()) {
                    v.setViewVisibility(R.id.warn, View.VISIBLE)
                    v.setTextViewText(R.id.warn, warns.joinToString("\n"))
                    v.setTextViewTextSize(R.id.warn, android.util.TypedValue.COMPLEX_UNIT_SP, ssp)
                }
                v.setTextColor(R.id.stat, Cfg.PANEL_VALUES[w.titleColor.coerceIn(0, Cfg.PANEL_VALUES.size - 1)])
            }
            try { mgr.updateAppWidget(id, v) } catch (t: Throwable) { CrashLog.save(ctx, t) }
        }

        private fun fillButtons(
            ctx: Context, parent: RemoteViews, parentId: Int, w: Cfg.W, duid: String, g: Cfg.G, gi: Int, widgetId: Int,
            cellW: Float, cellH: Float, protect: List<String>, sd: Float, cache: HashMap<String, Bitmap>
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
                    val fit = TextFit.fit(Cfg.shown(s, w.iconMode), cellW * 0.94f, cellH * 0.90f, sd, protect, fixed)
                    val lineCount = fit.text.split("\n").size.coerceIn(1, 8)
                    val c2idx = if (s.color2 >= 0) s.color2 else if (w.gradient) Cfg.PAIR[s.col.coerceIn(0, 9)] else -1
                    val b: RemoteViews
                    val clickId: Int
                    if (c2idx >= 0) {
                        // toning mellem to farver
                        b = RemoteViews(ctx.packageName, if (fixed > 0) R.layout.gbtn_fixed else G_LAYOUTS[lineCount - 1])
                        val c1 = Cfg.COLOR_VALUES[s.col.coerceIn(0, 9)]
                        val c2 = Cfg.COLOR_VALUES[c2idx.coerceIn(0, 9)]
                        val bw = (cellW / 3f).toInt().coerceIn(80, 240)
                        val bh = (cellH / 3f).toInt().coerceIn(50, 200)
                        val key = "$c1/$c2/$bw/$bh"
                        val bmp = cache.getOrPut(key) { gradientBitmap(c1, c2, bw, bh) }
                        b.setImageViewBitmap(R.id.bg, bmp)
                        b.setTextViewText(R.id.t, fit.text)
                        b.setTextColor(R.id.t, if (Ui.contrast(mix(c1, c2)) == Color.WHITE) Color.WHITE else Color.BLACK)
                        if (fixed > 0) b.setTextViewTextSize(R.id.t, TypedValue.COMPLEX_UNIT_SP, fit.sp)
                        clickId = R.id.b
                    } else {
                        b = RemoteViews(ctx.packageName, if (fixed > 0) R.layout.btn_fixed else LINE_LAYOUTS[lineCount - 1])
                        b.setTextViewText(R.id.b, fit.text)
                        if (fixed > 0) b.setTextViewTextSize(R.id.b, TypedValue.COMPLEX_UNIT_SP, fit.sp)
                        b.setInt(R.id.b, "setBackgroundResource", COLOR_RES[s.col.coerceIn(0, COLOR_RES.size - 1)])
                        clickId = R.id.b
                    }
                    b.setContentDescription(R.id.b, if (s.kind == "voice") "Talestyring" else s.label.replace("\n", " "))
                    val intent = Intent(ctx, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(Uri.parse("rr://widget/$widgetId/$duid/$gi/$i"))
                        .putExtra("id", widgetId).putExtra("g", gi).putExtra("idx", i).putExtra("duid", duid)
                    b.setOnClickPendingIntent(
                        clickId,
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

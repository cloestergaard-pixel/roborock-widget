package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.TypedValue
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION) return
        val id = intent.getIntExtra("id", -1)
        val idx = intent.getIntExtra("idx", -1)
        val p = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val w = Cfg.load(p, id) ?: defaultConfig(p)
        val slot = w.slots.getOrNull(idx) ?: return
        Fb.tap(context, 300, true)
        val pending = goAsync()
        Thread {
            val msg = try {
                if (slot.kind == "scene") Rr.runScene(p, slot.value.toLong())
                else Rr.command(p, w.duid, slot.value)
            } catch (e: Exception) {
                "Fejl: " + (e.message ?: "ingen forbindelse")
            }
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, slot.label + ": " + msg, Toast.LENGTH_LONG).show()
            }
            pending.finish()
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun feedback(ctx: Context) {
        try {
            val vib: Vibrator = if (Build.VERSION.SDK_INT >= 31)
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            vib.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE), attrs)
        } catch (_: Exception) {}
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 500)
        } catch (_: Exception) {}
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
        private val COLOR_RES = intArrayOf(
            R.drawable.btn, R.drawable.btn_cyan, R.drawable.btn_green, R.drawable.btn_orange,
            R.drawable.btn_white, R.drawable.btn_pink, R.drawable.btn_purple,
            R.drawable.btn_red, R.drawable.btn_blue, R.drawable.btn_lime
        )

        fun defaultConfig(p: android.content.SharedPreferences): Cfg.W =
            Cfg.W(Rr.devices(p).firstOrNull()?.duid ?: "", Cfg.defaults().take(4))

        fun refresh(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
            val w = Cfg.load(p, id) ?: defaultConfig(p)
            val cols = w.cols.coerceIn(1, 4)
            val n = w.slots.size.coerceIn(1, Cfg.maxButtons(cols))
            val rows = (n + cols - 1) / cols

            // Estimér størrelsen på hver knap, så teksten kan placeres uden at ord deles
            val dm = ctx.resources.displayMetrics
            val d = dm.density
            val opts = mgr.getAppWidgetOptions(id)
            val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            var wdp = if (land) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            var hdp = if (land) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            if (wdp <= 0) wdp = 250
            if (hdp <= 0) hdp = 110
            val titleDp = if (w.showTitle) 40f else 0f
            val cellW = ((wdp - 12) * d) / cols - 16 * d
            val cellH = ((hdp - 12 - titleDp) * d) / rows - 16 * d

            val protect = Rr.roomNameList(p)
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            if (w.showTitle) {
                val t = w.title.ifBlank { Rr.devices(p).firstOrNull { it.duid == w.duid }?.name ?: "Robot støvsuger" }
                v.setViewVisibility(R.id.title, View.VISIBLE)
                v.setTextViewText(R.id.title, t)
            } else {
                v.setViewVisibility(R.id.title, View.GONE)
            }
            v.removeAllViews(R.id.grid)
            var i = 0
            while (i < n) {
                val row = RemoteViews(ctx.packageName, R.layout.row)
                var k = 0
                while (k < cols && i < n) {
                    val s = w.slots[i]
                    val fixed = if (s.size > 0) s.size else w.textSize
                    val fit = TextFit.fit(s.label, cellW * 0.94f, cellH * 0.90f, dm.scaledDensity, protect, fixed)
                    // Linjerne er lavet ud fra hele ord. Antal linjer låses i layoutet, så knappen
                    // selv kan skalere teksten, når widgetten gøres større eller mindre, uden at ord deles.
                    val lineCount = fit.text.split("\n").size.coerceIn(1, 8)
                    val b = RemoteViews(ctx.packageName, if (fixed > 0) R.layout.btn_fixed else LINE_LAYOUTS[lineCount - 1])
                    b.setTextViewText(R.id.b, fit.text)
                    if (fixed > 0) b.setTextViewTextSize(R.id.b, TypedValue.COMPLEX_UNIT_SP, fit.sp)
                    b.setInt(R.id.b, "setBackgroundResource", COLOR_RES[s.color.coerceIn(0, COLOR_RES.size - 1)])
                    b.setContentDescription(R.id.b, if (s.kind == "voice") "Talestyring" else s.label.replace("\n", " "))
                    val intent = Intent(ctx, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(Uri.parse("rr://widget/$id/$i")).putExtra("id", id).putExtra("idx", i)
                    b.setOnClickPendingIntent(
                        R.id.b,
                        PendingIntent.getActivity(ctx, id * 100 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    )
                    row.addView(R.id.row, b)
                    i++; k++
                }
                v.addView(R.id.grid, row)
            }
            mgr.updateAppWidget(id, v)
        }
    }
}

package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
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

    companion object {
        const val ACTION = "dk.roborockwidget.CMD"
        private val BTN = intArrayOf(R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4, R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9, R.id.btn10, R.id.btn11, R.id.btn12, R.id.btn13, R.id.btn14, R.id.btn15, R.id.btn16, R.id.btn17, R.id.btn18, R.id.btn19, R.id.btn20, R.id.btn21, R.id.btn22, R.id.btn23, R.id.btn24, R.id.btn25, R.id.btn26, R.id.btn27, R.id.btn28, R.id.btn29, R.id.btn30, R.id.btn31, R.id.btn32, R.id.btn33, R.id.btn34, R.id.btn35, R.id.btn36, R.id.btn37, R.id.btn38, R.id.btn39, R.id.btn40, R.id.btn41, R.id.btn42, R.id.btn43, R.id.btn44, R.id.btn45, R.id.btn46, R.id.btn47)
        private val ROW = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6, R.id.row7, R.id.row8, R.id.row9, R.id.row10, R.id.row11)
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
            val rowsUsed = (n + cols - 1) / cols
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            for (r in 0 until 12) v.setViewVisibility(ROW[r], if (r < rowsUsed) View.VISIBLE else View.GONE)
            for (pi in 0 until 48) {
                val r = pi / 4
                val k = pi % 4
                val logical = r * cols + k
                if (k < cols && logical < n) {
                    val s = w.slots[logical]
                    v.setViewVisibility(BTN[pi], View.VISIBLE)
                    v.setTextViewText(BTN[pi], s.label)
                    v.setInt(BTN[pi], "setBackgroundResource", COLOR_RES[s.color.coerceIn(0, COLOR_RES.size - 1)])
                    v.setContentDescription(BTN[pi], if (s.kind == "voice") "Talestyring" else s.label)
                    val intent = Intent(ctx, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(Uri.parse("rr://widget/$id/$logical")).putExtra("id", id).putExtra("idx", logical)
                    val pend = PendingIntent.getActivity(
                        ctx, id * 100 + logical, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    v.setOnClickPendingIntent(BTN[pi], pend)
                } else {
                    v.setViewVisibility(BTN[pi], View.GONE)
                }
            }
            mgr.updateAppWidget(id, v)
        }
    }
}

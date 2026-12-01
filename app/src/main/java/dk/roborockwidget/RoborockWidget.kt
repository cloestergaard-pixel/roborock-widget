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
        private val BTN = intArrayOf(R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4, R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9)
        private val ROW = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4)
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
            val n = w.slots.size.coerceIn(1, 10)
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            for (r in 0..4) v.setViewVisibility(ROW[r], if (n > r * 2) View.VISIBLE else View.GONE)
            for (i in 0..9) {
                if (i < n) {
                    v.setViewVisibility(BTN[i], View.VISIBLE)
                    v.setTextViewText(BTN[i], w.slots[i].label)
                    v.setInt(BTN[i], "setBackgroundResource", COLOR_RES[w.slots[i].color.coerceIn(0, COLOR_RES.size - 1)])
                    v.setContentDescription(BTN[i], if (w.slots[i].kind == "voice") "Talestyring" else w.slots[i].label)
                    val target = if (w.slots[i].kind == "voice") VoiceActivity::class.java else ResultActivity::class.java
                    val intent = Intent(ctx, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(Uri.parse("rr://widget/$id/$i")).putExtra("id", id).putExtra("idx", i)
                    val pi = PendingIntent.getActivity(
                        ctx, id * 10 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    v.setOnClickPendingIntent(BTN[i], pi)
                } else {
                    v.setViewVisibility(BTN[i], View.GONE)
                }
            }
            mgr.updateAppWidget(id, v)
        }
    }
}

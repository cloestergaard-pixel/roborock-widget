package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.RemoteViews
import android.widget.Toast

class RoborockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(context.packageName, R.layout.widget)
        bind(context, v, R.id.btn_start, "app_start")
        bind(context, v, R.id.btn_pause, "app_pause")
        bind(context, v, R.id.btn_home, "app_charge")
        bind(context, v, R.id.btn_find, "find_me")
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    private fun bind(ctx: Context, v: RemoteViews, viewId: Int, method: String) {
        val i = Intent(ctx, RoborockWidget::class.java).setAction(ACTION).putExtra("m", method)
        val pi = PendingIntent.getBroadcast(
            ctx, method.hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        v.setOnClickPendingIntent(viewId, pi)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION) return
        val method = intent.getStringExtra("m") ?: return
        try {
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vib.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
        val pending = goAsync()
        Thread {
            val msg = try {
                Rr.command(context.getSharedPreferences("cfg", Context.MODE_PRIVATE), method)
            } catch (e: Exception) {
                "Fejl: " + (e.message ?: "ingen forbindelse")
            }
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            pending.finish()
        }.start()
    }

    companion object { const val ACTION = "dk.roborockwidget.CMD" }
}

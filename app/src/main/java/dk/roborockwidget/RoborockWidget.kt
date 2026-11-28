package dk.roborockwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL

class RoborockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(context.packageName, R.layout.widget)
        bind(context, v, R.id.btn_start, "start")
        bind(context, v, R.id.btn_pause, "pause")
        bind(context, v, R.id.btn_home, "return_to_base")
        bind(context, v, R.id.btn_find, "locate")
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    private fun bind(ctx: Context, v: RemoteViews, viewId: Int, service: String) {
        val i = Intent(ctx, RoborockWidget::class.java).setAction(ACTION).putExtra("svc", service)
        val pi = PendingIntent.getBroadcast(
            ctx, service.hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        v.setOnClickPendingIntent(viewId, pi)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION) return
        val service = intent.getStringExtra("svc") ?: return
        val pending = goAsync()
        Thread {
            val msg = try {
                val p = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
                val base = (p.getString("url", "") ?: "").trim().trimEnd('/')
                val token = (p.getString("token", "") ?: "").trim()
                val entity = (p.getString("entity", "") ?: "").trim()
                if (base.isEmpty() || token.isEmpty() || entity.isEmpty()) {
                    "Åbn appen og udfyld indstillinger"
                } else {
                    val c = URL("$base/api/services/vacuum/$service").openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    c.setRequestProperty("Authorization", "Bearer $token")
                    c.setRequestProperty("Content-Type", "application/json")
                    c.doOutput = true
                    c.outputStream.use { it.write("{\"entity_id\":\"$entity\"}".toByteArray()) }
                    val code = c.responseCode
                    c.disconnect()
                    if (code in 200..299) "OK" else "Fejl $code"
                }
            } catch (e: Exception) {
                "Ingen forbindelse"
            }
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            pending.finish()
        }.start()
    }

    companion object { const val ACTION = "dk.roborockwidget.CMD" }
}

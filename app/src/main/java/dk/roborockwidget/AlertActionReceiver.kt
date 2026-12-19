package dk.roborockwidget

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Knap i notifikationen: send støvsugeren hjem. */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val duid = intent.getStringExtra("duid") ?: return
        val nid = intent.getIntExtra("nid", 0)
        val pending = goAsync()
        Thread {
            try {
                val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
                Rr.command(p, duid, "app_charge")
                ctx.getSystemService(NotificationManager::class.java).cancel(nid)
                Alerts.speakQuick(ctx, Lang.tr("Sender støvsugeren hjem"))
                Thread.sleep(3000)
            } catch (t: Throwable) { CrashLog.save(ctx, t) } finally { pending.finish() }
        }.start()
    }
}

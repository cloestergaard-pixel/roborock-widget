package dk.roborockwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews

/** Støvsuger først, og moppen bagefter: venter på, at støvsugningen er færdig, og starter så mopningen. */
class SequenceService : Service() {
    @Volatile private var cancelled = false
    private var worker: Thread? = null
    private val channel = "sekvens2"

    override fun onBind(intent: Intent?): IBinder? = null

    private fun note(text: String, ongoing: Boolean = true): Notification {
        val t = Lang.tr(text)
        val title = "🧹 " + Lang.tr("Støvsug og mop")
        val stop = PendingIntent.getService(
            this, 1, Intent(this, SequenceService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rv = RemoteViews(packageName, R.layout.notif_big)
        rv.setTextViewText(R.id.ntitle, title)
        rv.setTextViewText(R.id.ntext, t)
        val b = Notification.Builder(this, channel)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(t)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .setCustomBigContentView(rv)
            .setColor(Theme.accent)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        if (ongoing) {
            b.addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), Lang.tr("Annullér mop-delen"), stop).build())
        }
        return b.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            cancelled = true
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(channel, Lang.tr("Støvsug og mop"), NotificationManager.IMPORTANCE_HIGH))
        val first = note("Starter støvsugning...")
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(1, first)

        val duid = intent?.getStringExtra("duid") ?: ""
        val ids = intent?.getIntArrayExtra("ids")?.toList() ?: emptyList()
        val times = intent?.getIntExtra("times", 1) ?: 1
        val fan = intent?.getIntExtra("fan", 0) ?: 0
        val water = intent?.getIntExtra("water", 202) ?: 202
        val names = intent?.getStringExtra("names") ?: ""
        val p = getSharedPreferences("cfg", MODE_PRIVATE)

        worker = Thread {
            fun upd(t: String) { if (!cancelled) nm.notify(1, note(t)) }
            fun end(t: String) {
                nm.notify(2, note(t, false))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            try {
                upd("Støvsuger: $names")
                val r1 = Rr.cleanRooms(p, duid, ids, times, fan, 200)
                if (r1.startsWith("Fejl")) { end(r1); return@Thread }

                // vent på, at den går i gang
                val active = setOf(5, 11, 16, 17, 18)
                var started = false
                var t0 = System.currentTimeMillis()
                var fails = 0
                while (!cancelled && System.currentTimeMillis() - t0 < 4 * 60_000L) {
                    val st = try { Rr.statusState(p, duid) } catch (e: Exception) { fails++; -1 }
                    if (st in active) { started = true; break }
                    Thread.sleep(15_000)
                }
                if (cancelled) return@Thread
                if (!started) { end("Støvsugeren gik ikke i gang. Mopning er ikke startet."); return@Thread }

                // vent på, at den er færdig og står på ladestationen
                upd("Støvsuger $names. Moppen starter, når den er færdig.")
                val done = setOf(3, 8, 100)
                t0 = System.currentTimeMillis()
                while (!cancelled && System.currentTimeMillis() - t0 < 3 * 3_600_000L) {
                    val st = try { Rr.statusState(p, duid) } catch (e: Exception) { -1 }
                    if (st == 12) { end("Støvsugeren har en fejl. Mopning er ikke startet."); return@Thread }
                    if (st in done) break
                    Thread.sleep(20_000)
                }
                if (cancelled) return@Thread

                upd("Mopper: $names")
                val r2 = Rr.cleanRooms(p, duid, ids, times, 105, water)
                end(if (r2 == "OK") "Støvsugning er færdig, og mopningen er sat i gang." else "Mopning: $r2")
            } catch (e: Exception) {
                end("Fejl: " + (e.message ?: "ukendt"))
            }
        }.also { it.start() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cancelled = true
        super.onDestroy()
    }
}

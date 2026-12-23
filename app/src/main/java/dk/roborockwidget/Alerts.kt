package dk.roborockwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.accessibility.AccessibilityManager
import android.widget.RemoteViews
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Notifikationer om støvsugeren. Høj kontrast-skins får stor tekst, almindelige skins et pænere udseende. */
object Alerts {
    private const val CH = "status"

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, Lang.tr("Støvsugeren"), NotificationManager.IMPORTANCE_HIGH))
    }

    fun notify(ctx: Context, id: Int, icon: String, title: String, text: String, homeDuid: String? = null, withHome: Boolean = true) {
        channel(ctx)
        val t = Lang.tr(title)
        val x = Lang.tr(text)
        val full = "$icon $t"
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(full)
            .setContentText(x)
            .setColor(Theme.accent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(open)
        if (homeDuid != null) {
            val mi = Intent(ctx, MapActivity::class.java).putExtra("duid", homeDuid).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val mpi = PendingIntent.getActivity(ctx, id + 500000, mi, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null, "🗺 " + Lang.tr("SE KORT"), mpi).build())
        }
        if (homeDuid != null && withHome) {
            val i = Intent(ctx, AlertActionReceiver::class.java).setAction("dk.roborockwidget.HOME").putExtra("duid", homeDuid).putExtra("nid", id)
            val pi = PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null, "🏠 " + Lang.tr("SEND HJEM"), pi).build())
        }
        if (Theme.elder) {
            val rv = RemoteViews(ctx.packageName, R.layout.notif_big)
            rv.setTextViewText(R.id.ntitle, full)
            rv.setTextViewText(R.id.ntext, x)
            b.setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(rv).setCustomBigContentView(rv)
        } else {
            b.setStyle(Notification.BigTextStyle().bigText(x))
        }
        ctx.getSystemService(NotificationManager::class.java).notify(id, b.build())
        if (ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("al_speak", false)) speak(ctx, "$t. $x")
    }

    private var quickTts: TextToSpeech? = null
    private var quickReady = false
    private var quickPending: String? = null

    /** Hurtig tale uden at vente: bruger én delt tale-motor og blokerer aldrig. */
    private val NOT_SPOKEN = Regex("[^\\p{L}\\p{N}\\p{P}\\s]")

    /** Fjerner ikoner og symboler, så talen ikke læser dem op (fx "verdenskort"). */
    fun clean(s: String): String = s.replace(NOT_SPOKEN, " ").replace(Regex("\\s+"), " ").trim()

    fun speakQuick(ctx: Context, text0: String) {
        val text = clean(text0)
        if (text.isEmpty()) return
        try {
            val app = ctx.applicationContext
            val am = app.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (am.isTouchExplorationEnabled) return
            val t = quickTts
            if (t != null && quickReady) {
                t.language = Lang.locale
                t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav")
                return
            }
            quickPending = text
            if (t == null) {
                quickTts = TextToSpeech(app) { st ->
                    val e = quickTts
                    if (st == TextToSpeech.SUCCESS && e != null) {
                        quickReady = true
                        e.language = Lang.locale
                        quickPending?.let { e.speak(it, TextToSpeech.QUEUE_FLUSH, null, "nav") }
                        quickPending = null
                    } else { quickTts = null }
                }
            }
        } catch (_: Throwable) { quickTts = null; quickReady = false }
    }

    /** Læser teksten højt (ikke når TalkBack er slået til, for den læser selv notifikationer op). */
    fun speak(ctx: Context, text: String, timeoutSec: Long = 15) {
        try {
            val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (am.isTouchExplorationEnabled) return
            val latch = CountDownLatch(1)
            val holder = arrayOfNulls<TextToSpeech>(1)
            holder[0] = TextToSpeech(ctx) { st ->
                val t = holder[0]
                if (st == TextToSpeech.SUCCESS && t != null) {
                    t.language = Lang.locale
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) { latch.countDown() }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) { latch.countDown() }
                    })
                    t.speak(clean(text), TextToSpeech.QUEUE_FLUSH, null, "alert")
                } else latch.countDown()
            }
            latch.await(timeoutSec, TimeUnit.SECONDS)
            try { holder[0]?.shutdown() } catch (_: Exception) {}
        } catch (_: Exception) {}
    }
}

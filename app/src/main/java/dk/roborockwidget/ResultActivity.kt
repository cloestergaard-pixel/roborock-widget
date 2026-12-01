package dk.roborockwidget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Viser resultatet af et tryk på en widget-knap i et stort felt midt på skærmen. */
class ResultActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var closer: Runnable? = null
    private lateinit var panel: LinearLayout
    private lateinit var title: TextView
    private lateinit var msg: TextView
    private lateinit var frame: GradientDrawable
    private var gen = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply { dimAmount = 0.6f }
        title = TextView(this).apply {
            textSize = 30f; setTextColor(0xFFFFD600.toInt()); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }
        msg = TextView(this).apply {
            textSize = 38f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, 30, 0, 10)
        }
        frame = GradientDrawable().apply { setColor(Color.BLACK); setStroke(10, 0xFFFFD600.toInt()); cornerRadius = 36f }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = frame
            setPadding(50, 60, 50, 60)
            addView(title); addView(msg)
        }
        val root = FrameLayout(this)
        root.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ).apply { setMargins(50, 0, 50, 0) })
        root.setOnClickListener { finish() }
        setContentView(root)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun scheduleClose(ms: Long) {
        val r = Runnable { finish() }
        closer = r
        handler.postDelayed(r, ms)
    }

    private fun handle(intent: Intent) {
        closer?.let { handler.removeCallbacks(it) }
        val my = ++gen
        val text = intent.getStringExtra("text")
        if (text != null) {
            val t = intent.getStringExtra("title") ?: ""
            title.text = t
            msg.text = text
            frame.setStroke(10, 0xFFFF3D3D.toInt())
            panel.announceForAccessibility("$t. $text")
            scheduleClose(8000)
            return
        }
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val direct = intent.getStringExtra("value")
        val slot: Cfg.Slot?
        val duid: String
        if (direct != null) {
            slot = Cfg.Slot(intent.getStringExtra("label") ?: "", intent.getStringExtra("kind") ?: "cmd", direct)
            duid = intent.getStringExtra("duid") ?: ""
        } else {
            val id = intent.getIntExtra("id", -1)
            val idx = intent.getIntExtra("idx", -1)
            val w = Cfg.load(p, id) ?: RoborockWidget.defaultConfig(p)
            slot = w.slots.getOrNull(idx)
            duid = w.duid
        }
        if (slot == null) { finish(); return }
        Fb.tap(this, 300, true)
        frame.setStroke(10, 0xFFFFD600.toInt())
        title.text = slot.label
        msg.text = "Sender..."
        Thread {
            val res = try {
                if (slot.kind == "scene") Rr.runScene(p, slot.value.toLong()) else Rr.command(p, duid, slot.value)
            } catch (e: Exception) { "Fejl: " + (e.message ?: "ingen forbindelse") }
            runOnUiThread {
                if (my != gen) return@runOnUiThread
                val bad = res.startsWith("Fejl") || res.startsWith("Åbn appen") || res.startsWith("Log ind")
                frame.setStroke(10, if (bad) 0xFFFF3D3D.toInt() else 0xFF00E676.toInt())
                msg.text = res
                panel.announceForAccessibility(slot.label + ". " + res)
                scheduleClose(if (bad) 9000 else 6000)
            }
        }.start()
    }
}

package dk.roborockwidget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Viser knappen forstørret (lup), resultatet og siger tilbagemeldinger højt. */
class ResultActivity : Activity() {
    private enum class St { MAG, SENDING, RESULT }

    private val handler = Handler(Looper.getMainLooper())
    private var closer: Runnable? = null
    private lateinit var p: SharedPreferences
    private lateinit var panel: LinearLayout
    private lateinit var title: TextView
    private lateinit var msg: TextView
    private lateinit var buttons: LinearLayout
    private lateinit var frame: GradientDrawable
    private var gen = 0
    private var state = St.RESULT
    private var shownAt = 0L
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val queued = ArrayList<Pair<String, Int>>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply { dimAmount = 0.75f }
        title = TextView(this).apply {
            textSize = 30f; setTextColor(Ui.YELLOW); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }
        msg = TextView(this).apply {
            textSize = 38f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, 30, 0, 10)
        }
        buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        frame = GradientDrawable().apply { setColor(Color.BLACK); setStroke(10, Ui.YELLOW); cornerRadius = 36f }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = frame
            setPadding(50, 60, 50, 50)
            addView(title); addView(msg); addView(buttons)
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(40, 40, 40, 40)
            addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Et tryk uden for feltet lukker uden at starte noget
            setOnClickListener { if (state != St.SENDING) finish() }
        }
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(inner) })
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        closer?.let { handler.removeCallbacks(it) }
        try { tts?.shutdown() } catch (_: Exception) {}
    }

    // ---------- tale ----------
    private fun announce(text: String) { panel.announceForAccessibility(text) }

    private fun say(text: String, flush: Boolean) {
        if (!p.getBoolean("speak", true)) return
        try {
            val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (am.isTouchExplorationEnabled) return
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts == null) {
                queued.add(Pair(text, mode))
                tts = TextToSpeech(this) { st ->
                    if (st == TextToSpeech.SUCCESS) {
                        tts?.language = Locale("da", "DK")
                        ttsReady = true
                        queued.forEach { tts?.speak(it.first, it.second, null, "r") }
                        queued.clear()
                    }
                }
            } else if (ttsReady) tts?.speak(text, mode, null, "r")
            else queued.add(Pair(text, mode))
        } catch (_: Exception) {}
    }

    private fun scheduleClose(ms: Long) {
        val r = Runnable { finish() }
        closer = r
        handler.postDelayed(r, ms)
    }

    // ---------- start ----------
    private fun handle(intent: Intent) {
        closer?.let { handler.removeCallbacks(it) }
        val my = ++gen
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        val text = intent.getStringExtra("text")
        if (text != null) {
            val t = intent.getStringExtra("title") ?: ""
            title.text = t
            msg.text = text
            frame.setStroke(10, Ui.RED)
            state = St.RESULT
            announce("$t. $text")
            say("$t. $text", true)
            scheduleClose(8000)
            return
        }
        val direct = intent.getStringExtra("value")
        val slot: Cfg.Slot?
        val duid: String
        var magnify = false
        if (direct != null) {
            slot = Cfg.Slot(intent.getStringExtra("label") ?: "", intent.getStringExtra("kind") ?: "cmd", direct)
            duid = intent.getStringExtra("duid") ?: ""
        } else {
            val id = intent.getIntExtra("id", -1)
            val idx = intent.getIntExtra("idx", -1)
            val w = Cfg.load(p, id) ?: RoborockWidget.defaultConfig(p)
            slot = w.slots.getOrNull(idx)
            duid = w.duid
            magnify = w.magnify
        }
        if (slot == null) { finish(); return }
        if (magnify) {
            Fb.tap(this, 80)
            showMagnifier(slot, duid)
        } else {
            Fb.tap(this, 300, true)
            execute(slot, duid, my)
        }
    }

    // ---------- lup ----------
    private fun showMagnifier(slot: Cfg.Slot, duid: String) {
        state = St.MAG
        shownAt = System.currentTimeMillis()
        title.text = "Tryk igen for at aktivere, eller tryk på luk"
        msg.visibility = android.view.View.GONE
        frame.setStroke(10, Cfg.COLOR_VALUES[slot.color.coerceIn(0, Cfg.COLOR_VALUES.size - 1)])
        val h = (resources.displayMetrics.heightPixels * 0.40).toInt()
        val colorValue = Cfg.COLOR_VALUES[slot.color.coerceIn(0, Cfg.COLOR_VALUES.size - 1)]
        val big = Ui.button(this, slot.label, colorValue, h, 140).apply {
            val dm = resources.displayMetrics
            val fit = TextFit.fit(slot.label, dm.widthPixels - 180f - 48f, h - 40f, dm.scaledDensity, Rr.roomNameList(p), 0, 12, 120)
            setAutoSizeTextTypeWithDefaults(android.widget.TextView.AUTO_SIZE_TEXT_TYPE_NONE)
            text = fit.text
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fit.sp)
            maxLines = 8
            setOnClickListener {
                // Ignorér et hurtigt dobbelttryk, så man ikke starter ved et uheld
                if (System.currentTimeMillis() - shownAt < 700) return@setOnClickListener
                Fb.tap(this@ResultActivity, 300, true)
                execute(slot, duid, ++gen)
            }
        }
        buttons.addView(big)
        buttons.addView(Ui.button(this, "✖ LUK UDEN AT AKTIVERE", Color.WHITE, 210).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); finish() }
        })
        val t = Phrases.confirm(slot)
        announce(t)
        say(t, true)
    }

    // ---------- udfør ----------
    private fun execute(slot: Cfg.Slot, duid: String, my: Int) {
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        if (slot.kind == "voice") {
            startActivity(Intent(this, VoiceActivity::class.java))
            finish()
            return
        }
        state = St.SENDING
        frame.setStroke(10, Ui.YELLOW)
        title.text = slot.label
        val phrase = Phrases.spoken(slot)
        msg.text = "$phrase..."
        announce(phrase)
        say(phrase, true)
        Thread {
            val res = try {
                if (slot.kind == "scene") Rr.runScene(p, slot.value.toLong()) else Rr.command(p, duid, slot.value)
            } catch (e: Exception) { "Fejl: " + (e.message ?: "ingen forbindelse") }
            runOnUiThread {
                if (my != gen) return@runOnUiThread
                state = St.RESULT
                val bad = res.startsWith("Fejl") || res.startsWith("Åbn appen") || res.startsWith("Log ind")
                frame.setStroke(10, if (bad) Ui.RED else Ui.GREEN)
                msg.text = res
                announce(slot.label + ". " + res)
                if (bad || slot.value == "get_status") say(res, false)
                scheduleClose(if (bad) 9000 else 6000)
            }
        }.start()
    }
}

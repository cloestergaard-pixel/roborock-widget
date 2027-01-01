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
    private enum class St { MAG, SENDING, RESULT, ASK }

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
            textSize = 38f; setTextColor(Theme.text); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, 30, 0, 10)
        }
        buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        frame = GradientDrawable().apply { setColor(Theme.bg); setStroke(10, Ui.YELLOW); cornerRadius = 36f }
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
    private fun announce(text: String) { panel.announceForAccessibility(Lang.tr(text)) }

    private fun say(text0: String, flush: Boolean) {
        val text = Alerts.clean(Lang.tr(text0))
        if (text.isEmpty() || !p.getBoolean("speak", true)) return
        try {
            val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (am.isTouchExplorationEnabled) return
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts == null) {
                queued.add(Pair(text, mode))
                tts = TextToSpeech(this) { st ->
                    if (st == TextToSpeech.SUCCESS) {
                        tts?.language = Lang.locale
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
            title.text = Lang.tr(t)
            msg.text = Lang.tr(text)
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
            val gi = intent.getIntExtra("g", 0)
            val idx = intent.getIntExtra("idx", -1)
            val w = Cfg.load(p, id) ?: RoborockWidget.defaultConfig(p)
            val rb = intent.getStringExtra("duid")?.let { dd -> w.robots.firstOrNull { it.duid == dd } } ?: w.robots[0]
            slot = rb.groups.getOrNull(gi)?.slots?.getOrNull(idx)
            duid = rb.duid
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
        title.text = Lang.tr("Tryk igen for at aktivere, eller tryk på luk")
        msg.visibility = android.view.View.GONE
        frame.setStroke(10, Cfg.COLOR_VALUES[slot.col.coerceIn(0, Cfg.COLOR_VALUES.size - 1)])
        val h = (resources.displayMetrics.heightPixels * 0.40).toInt()
        val colorValue = Cfg.COLOR_VALUES[slot.col.coerceIn(0, Cfg.COLOR_VALUES.size - 1)]
        val big = Ui.button(this, slot.label, colorValue, h, 140).apply {
            val dm = resources.displayMetrics
            val fit = TextFit.fit(slot.label, dm.widthPixels - 180f - 48f, h - 40f, dm.scaledDensity, Rr.roomNameList(p), 0, 12, 120)
            setAutoSizeTextTypeWithDefaults(android.widget.TextView.AUTO_SIZE_TEXT_TYPE_NONE)
            text = fit.text
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fit.sp)
            maxLines = 8
            (layoutParams as? android.widget.LinearLayout.LayoutParams)?.height = h
            // Når knappen er tegnet, tjekkes den rigtige bredde og højde, så ord aldrig deles midt i
            post { shrinkToFit(this) }
            setOnClickListener {
                // Ignorér et hurtigt dobbelttryk, så man ikke starter ved et uheld
                if (System.currentTimeMillis() - shownAt < 700) return@setOnClickListener
                Fb.tap(this@ResultActivity, 300, true)
                execute(slot, duid, ++gen)
            }
        }
        buttons.addView(big)
        buttons.addView(Ui.button(this, "✖ LUK UDEN AT AKTIVERE", Theme.neutral, 210).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); finish() }
        })
        val t = Phrases.confirm(slot)
        announce(t)
        say(t, true)
    }

    /** Gør teksten mindre, indtil hver linje står på én linje, og hele teksten er inden for knappen. */
    private fun shrinkToFit(b: android.widget.Button) {
        try {
            val availW = (b.width - b.paddingLeft - b.paddingRight).toFloat() * 0.96f
            val availH = (b.height - b.paddingTop - b.paddingBottom).toFloat() * 0.96f
            if (availW <= 0f || availH <= 0f) return
            val lines = b.text.toString().split("\n")
            val paint = android.graphics.Paint(b.paint)
            var sz = b.textSize
            fun tooBig(): Boolean {
                paint.textSize = sz
                val fm = paint.fontMetrics
                val lh = fm.descent - fm.ascent + fm.leading
                return lines.any { paint.measureText(it) > availW } || lines.size * lh > availH
            }
            var n = 0
            while (sz > 24f && tooBig() && n++ < 60) sz *= 0.94f
            b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sz)
        } catch (t: Throwable) { CrashLog.save(this, t) }
    }

    // ---------- udfør ----------
    private fun execute(slot: Cfg.Slot, duid: String, my: Int) {
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        if (slot.kind == "map") {
            startActivity(Intent(this, MapActivity::class.java).putExtra("duid", duid))
            finish()
            return
        }
        if (slot.kind == "voice") {
            startActivity(Intent(this, VoiceActivity::class.java))
            finish()
            return
        }
        if (slot.kind == "room") { handleRoom(slot, duid); return }
        if (slot.kind == "pickrooms") { pickRoomsPanel(slot, duid); return }
        state = St.SENDING
        frame.setStroke(10, Ui.YELLOW)
        title.text = Lang.tr(slot.label)
        val phrase = slot.say.ifBlank { Phrases.spoken(slot) }
        msg.text = Lang.tr("$phrase...")
        if (!(slot.value.startsWith("timers_") || slot.value.startsWith("cycle_") || slot.value == "get_status")) {
            announce(phrase)
            say(phrase, true)
        }
        Thread {
            val res = try {
                if (slot.kind == "scene") Rr.runScene(p, slot.value.toLong()) else Rr.command(p, duid, slot.value)
            } catch (e: Exception) { "Fejl: " + (e.message ?: "ingen forbindelse") }
            runOnUiThread {
                if (my != gen) return@runOnUiThread
                state = St.RESULT
                val bad = res.startsWith("Fejl") || res.startsWith("Åbn appen") || res.startsWith("Log ind")
                if (!bad) Monitor.boost(applicationContext)
                if (!bad && slot.value.startsWith("timers_")) StatusLine.refreshWidgets(applicationContext)
                frame.setStroke(10, if (bad) Ui.RED else Ui.GREEN)
                msg.text = Lang.tr(res)
                announce(slot.label + ". " + res)
                if (slot.value == "timers_on" || slot.value == "timers_off" || slot.value == "timers_toggle") say(if (bad) res else res.lines().first(), true)
                else if (bad || slot.value == "get_status" || slot.value.startsWith("timers_")) say(res, true)
                else if (slot.value.startsWith("cycle_")) say(res.replace(Regex("[■□]"), "").replace(": \n", ", ").replace("\n", ", "), true)
                scheduleClose(if (bad) 9000 else 6000)
            }
        }.start()
    }

    // ---------- rumknapper ----------
    private fun handleRoom(slot: Cfg.Slot, duid: String) {
        val sp = RoomSpec.parse(slot.value)
        if (sp == null) { showResult(slot.label, "Fejl: ugyldig rumknap. Vælg rummet igen i widgettens indstillinger.", true); return }
        if (sp.askTimes) timesPanel(sp.names) { t ->
            val s2 = RoomSpec.withTimes(sp, t)
            if (s2.ask) askPanel(slot, s2, duid) else runRoom(slot, s2, s2.mode, duid)
        } else if (sp.ask) askPanel(slot, sp, duid) else runRoom(slot, sp, sp.mode, duid)
    }

    private fun roomTitle(sp: RoomSpec.S) = sp.names.joinToString(", ") + " ×" + sp.times

    /** Store knapper: 1 gang eller 2 gange. */
    private fun timesPanel(names: List<String>, onPick: (Int) -> Unit) {
        state = St.ASK
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        frame.setStroke(10, Ui.YELLOW)
        title.text = names.joinToString(", ")
        msg.text = Lang.tr("Hvor mange gange?")
        val t = Lang.tr("Hvor mange gange skal den køre? Én gang eller to gange.")
        announce(t); say(t, true)
        fun b(text: String, color: Int, click: () -> Unit) = buttons.addView(Ui.button(this, text, color, 200).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); click() }
        })
        b("1 GANG", Ui.GREEN) { onPick(1) }
        b("2 GANGE", 0xFF448AFF.toInt()) { onPick(2) }
        b("✖ ANNULLER", Theme.neutral) { finish() }
    }

    /** VÆLG FLERE RUM: store til/fra-knapper for hvert rum, så 1 eller 2 gange. */
    private fun pickRoomsPanel(slot: Cfg.Slot, duid: String) {
        state = St.SENDING
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        frame.setStroke(10, Ui.YELLOW)
        title.text = Lang.tr("Vælg flere rum")
        msg.text = Lang.tr("Henter rum...")
        val my = ++gen
        Thread {
            val rooms = try { Rr.rooms(p, duid) } catch (_: Throwable) { null }
            runOnUiThread {
                if (my != gen || isFinishing) return@runOnUiThread
                if (rooms == null || rooms.isEmpty()) {
                    showResult("Vælg flere rum", "Fejl: kunne ikke hente rum. Støvsugeren skal være online og have et gemt kort.", true)
                    return@runOnUiThread
                }
                showRoomChoice(slot, duid, rooms, HashSet())
            }
        }.start()
    }

    private fun showRoomChoice(slot: Cfg.Slot, duid: String, rooms: List<Pair<Int, String>>, chosen: MutableSet<Int>) {
        state = St.ASK
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        msg.text = Lang.tr("Tryk på de rum, der skal rengøres")
        title.text = Lang.tr("Vælg flere rum")
        val t = Lang.tr("Tryk på de rum, der skal rengøres. Tryk derefter på gå videre.")
        announce(t); if (chosen.isEmpty()) say(t, true)
        for ((id, name) in rooms) {
            val on = id in chosen
            buttons.addView(Ui.button(this, (if (on) "✔ " else "☐ ") + name, if (on) Ui.GREEN else Theme.neutral, 150).apply {
                contentDescription = name + (if (on) ", valgt" else ", ikke valgt")
                setOnClickListener {
                    Fb.tap(this@ResultActivity)
                    if (id in chosen) chosen.remove(id) else chosen.add(id)
                    showRoomChoice(slot, duid, rooms, chosen)
                }
            })
        }
        val n = chosen.size
        buttons.addView(Ui.button(this, if (n == 0) "GÅ VIDERE (vælg mindst ét rum)" else "GÅ VIDERE ($n valgt)", if (n == 0) Theme.neutral else Ui.YELLOW, 190).apply {
            setOnClickListener {
                Fb.tap(this@ResultActivity)
                if (chosen.isEmpty()) { say("Vælg mindst ét rum", true); return@setOnClickListener }
                val sel = rooms.filter { it.first in chosen }
                val names = sel.map { it.second }
                fun go(times: Int) {
                    val sp = RoomSpec.S(sel.map { it.first }, names, times, "keep", false, 0, 0)
                    runRoom(slot, sp, "keep", duid)
                }
                val fixed = slot.value.toIntOrNull()
                if (fixed != null) go(fixed.coerceIn(1, 3)) else timesPanel(names) { go(it) }
            }
        })
        buttons.addView(Ui.button(this, "✖ ANNULLER", Theme.neutral, 170).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); finish() }
        })
    }

    private fun askPanel(slot: Cfg.Slot, sp: RoomSpec.S, duid: String) {
        state = St.ASK
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        frame.setStroke(10, Ui.YELLOW)
        title.text = Lang.tr(roomTitle(sp))
        msg.text = Lang.tr("Hvad skal den gøre?")
        val t = "Hvad skal støvsugeren gøre i " + sp.names.joinToString(" og ") + "? Støvsug, mop eller begge."
        announce(t); say(t, true)
        fun b(text: String, color: Int, click: () -> Unit) = buttons.addView(Ui.button(this, text, color, 190).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); click() }
        })
        b("STØVSUG", Ui.YELLOW) { runRoom(slot, sp, "vac", duid) }
        b("MOP", 0xFF448AFF.toInt()) { runRoom(slot, sp, "mop", duid) }
        b("BEGGE", Ui.GREEN) { bothPanel(slot, sp, duid) }
        b("✖ ANNULLER", Theme.neutral) { finish() }
    }

    private fun bothPanel(slot: Cfg.Slot, sp: RoomSpec.S, duid: String) {
        buttons.removeAllViews()
        msg.text = Lang.tr("Samtidig eller efter hinanden?")
        val t = "Samtidig, eller efter hinanden?"
        announce(t); say(t, true)
        fun b(text: String, color: Int, click: () -> Unit) = buttons.addView(Ui.button(this, text, color, 190).apply {
            setOnClickListener { Fb.tap(this@ResultActivity); click() }
        })
        b("SAMTIDIG", Ui.GREEN) { runRoom(slot, sp, "both", duid) }
        b("EFTER HINANDEN (støvsug først, så mop)", Ui.ORANGE) { runRoom(slot, sp, "seq", duid) }
        b("← TILBAGE", Theme.neutral) { askPanel(slot, sp, duid) }
    }

    private fun showResult(t: String, text: String, bad: Boolean) {
        buttons.removeAllViews()
        msg.visibility = android.view.View.VISIBLE
        state = St.RESULT
        if (!bad) Monitor.boost(applicationContext)
        title.text = Lang.tr(t)
        msg.text = Lang.tr(text)
        frame.setStroke(10, if (bad) Ui.RED else Ui.GREEN)
        announce("$t. $text")
        if (bad) say(text, false)
        scheduleClose(if (bad) 9000 else 7000)
    }

    private fun runRoom(slot: Cfg.Slot, sp: RoomSpec.S, mode: String, duid: String) {
        buttons.removeAllViews()
        state = St.SENDING
        msg.visibility = android.view.View.VISIBLE
        frame.setStroke(10, Ui.YELLOW)
        title.text = Lang.tr(roomTitle(sp))
        val phrase = slot.say.ifBlank { Phrases.roomPhrase(sp.names, sp.times, mode) }
        msg.text = Lang.tr("$phrase...")
        announce(phrase); say(phrase, true)
        val my = ++gen
        Thread {
            val res = try {
                when (mode) {
                    "keep" -> Rr.cleanRooms(p, duid, sp.ids, sp.times, 0, 0)
                    "vac" -> Rr.cleanRooms(p, duid, sp.ids, sp.times, sp.fan, 200)
                    "mop" -> Rr.cleanRooms(p, duid, sp.ids, sp.times, 105, if (sp.water > 0) sp.water else 202)
                    "both" -> Rr.cleanRooms(p, duid, sp.ids, sp.times, sp.fan, if (sp.water > 0) sp.water else 202)
                    else -> {
                        runOnUiThread { startSequence(sp, duid) }
                        "SEKVENS"
                    }
                }
            } catch (e: Exception) { "Fejl: " + (e.message ?: "ingen forbindelse") }
            runOnUiThread {
                if (my != gen) return@runOnUiThread
                if (res == "SEKVENS") {
                    showResult("Støvsug, så mop", "Støvsuger først. Moppen starter af sig selv bagefter. Følg med i notifikationen.", false)
                } else {
                    showResult(roomTitle(sp), res, res.startsWith("Fejl") || res.startsWith("Åbn appen") || res.startsWith("Log ind"))
                }
            }
        }.start()
    }

    private fun startSequence(sp: RoomSpec.S, duid: String) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9)
            }
            startForegroundService(
                Intent(this, SequenceService::class.java)
                    .putExtra("duid", duid).putExtra("ids", sp.ids.toIntArray()).putExtra("times", sp.times)
                    .putExtra("fan", sp.fan).putExtra("water", if (sp.water > 0) sp.water else 202)
                    .putExtra("names", sp.names.joinToString(", "))
            )
        } catch (e: Exception) {
            showResult("Fejl", "Kunne ikke starte: " + (e.message ?: ""), true)
        }
    }
}

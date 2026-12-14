package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputType
import android.widget.*

class VoiceSettingsActivity : Activity() {
    private lateinit var root: LinearLayout
    private var pendingPhrase: ((String) -> Unit)? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.bg)
            setPadding(40, 80, 40, 60)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Theme.bg); addView(root) })
        build()
    }

    override fun onResume() { super.onResume(); build() }

    private fun build() {
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        root.removeAllViews()
        root.addView(Ui.title(this, "Talestyring"))
        root.addView(Ui.body(this,
            "Her bestemmer du, hvad du skal sige, og hvad der skal ske. Sæt en knap med mikrofonen (🎤 TAL) på din widget. " +
            "Tryk på den, og sig fx \"start støvsugning\". Det virker på dansk."
        ).apply { setPadding(0, 30, 0, 10) })

        val add = Ui.button(this, "TILFØJ TALEKOMMANDO")
        add.setOnClickListener { Fb.tap(this); addFlow() }
        root.addView(add)
        val test = Ui.button(this, "🎤 TEST: SIG EN KOMMANDO", Ui.GREEN)
        test.setOnClickListener { Fb.tap(this); startActivity(Intent(this, VoiceActivity::class.java)) }
        root.addView(test)

        val list = Voice.load(p)
        root.addView(Ui.label(this, if (list.isEmpty()) "Ingen talekommandoer endnu" else "Dine talekommandoer (tryk for at slette)"))
        list.forEachIndexed { i, c ->
            val name = p.let { Rr.devices(it).firstOrNull { d -> d.duid == c.duid }?.name } ?: ""
            val btn = Ui.button(this, "\u201C${c.say}\u201D  →  ${c.label}" + if (Rr.devices(p).size > 1 && name.isNotEmpty()) "  ($name)" else "", Ui.YELLOW, 200)
            btn.setOnClickListener {
                Fb.tap(this)
                Ui.pick(this, "Slet \u201C${c.say}\u201D?", listOf("SLET", "BEHOLD")) { w ->
                    if (w == 0) { list.removeAt(i); Voice.save(p, list); build() }
                }
            }
            root.addView(btn)
        }
        val close = Ui.button(this, "LUK", Theme.neutral)
        close.setOnClickListener { Fb.tap(this); finish() }
        root.addView(close)
    }

    private fun addFlow() {
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val devs = Rr.devices(p)
        if (devs.isEmpty()) {
            AlertDialog.Builder(this, Theme.dialog).setMessage(Lang.tr("Log ind i appen først.")).setPositiveButton(Lang.tr("OK"), null).show()
            return
        }
        if (devs.size == 1) askPhrase("", devs[0].duid)
        else Ui.pick(this, "Hvilken støvsuger?", devs.map { it.name }) { i -> askPhrase("", devs[i].duid) }
    }

    private fun askPhrase(prefill: String, duid: String) {
        val input = Ui.input(this, "fx: start støvsugning", InputType.TYPE_CLASS_TEXT)
        input.setText(prefill)
        input.setSelection(input.text.length)
        val box = LinearLayout(this).apply { setBackgroundColor(Theme.bg); setPadding(30, 30, 30, 10); addView(input) }
        AlertDialog.Builder(this, Theme.dialog)
            .setTitle(Lang.tr("Hvad skal du sige?"))
            .setView(box)
            .setPositiveButton(Lang.tr("NÆSTE")) { _, _ ->
                val say = input.text.toString().trim()
                if (say.isNotEmpty()) chooseAction(say, duid)
            }
            .setNeutralButton(Lang.tr("SIG DET")) { _, _ ->
                pendingPhrase = { heard -> askPhrase(heard, duid) }
                try {
                    startActivityForResult(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Lang.tag)
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Sig sætningen"), 2
                    )
                } catch (e: Exception) { askPhrase(prefill, duid) }
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null)
            .show()
    }

    private fun chooseAction(say: String, duid: String) {
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        ActionPicker.choose(this, p, duid) { slot ->
            val list = Voice.load(p)
            list.add(Voice.Cmd(say, slot.label, slot.kind, slot.value, duid))
            Voice.save(p, list)
            build()
        }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 2) {
            val cb = pendingPhrase
            pendingPhrase = null
            val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (res == RESULT_OK && heard != null) cb?.invoke(heard)
        }
    }
}

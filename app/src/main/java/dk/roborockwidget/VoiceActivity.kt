package dk.roborockwidget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent

/** Lytter efter en dansk talekommando og kører den. */
class VoiceActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Fb.tap(this, 200, true)
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        if (Voice.load(p).isEmpty()) {
            show("Talestyring", "Ingen talekommandoer endnu. Åbn appen Roborock, og tryk TALESTYRING.")
            finish(); return
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Lang.tag)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Lang.tag)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Sig din kommando")
        try {
            startActivityForResult(i, 1)
        } catch (e: Exception) {
            show("Talestyring", "Talegenkendelse mangler. Installér eller opdatér Google-appen.")
            finish()
        }
    }

    private fun show(title: String, text: String) {
        startActivity(Intent(this, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("title", title).putExtra("text", text))
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 1 && res == RESULT_OK) {
            val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: arrayListOf()
            val p = getSharedPreferences("cfg", MODE_PRIVATE)
            val cmd = Voice.find(p, heard)
            if (cmd != null) {
                startActivity(Intent(this, ResultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("label", cmd.label).putExtra("kind", cmd.kind)
                    .putExtra("value", cmd.value).putExtra("duid", cmd.duid))
            } else if (heard.isEmpty()) {
                show("Talestyring", "Jeg hørte ikke noget.")
            } else {
                show("Forstod ikke", "Jeg hørte: " + heard[0])
            }
        }
        finish()
    }
}

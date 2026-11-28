package dk.roborockwidget

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 80, 40, 40)
        }
        fun title(t: String) = TextView(this).apply { text = t; textSize = 32f; setTextColor(Color.YELLOW) }
        fun label(t: String) = TextView(this).apply {
            text = t; textSize = 26f; setTextColor(Color.YELLOW); setPadding(0, 40, 0, 8)
        }
        fun field(hint: String, type: Int) = EditText(this).apply {
            this.hint = hint; textSize = 28f; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            inputType = type; setSingleLine(true)
        }
        fun bigButton(t: String) = Button(this).apply {
            text = t; textSize = 30f; setTextColor(Color.BLACK); setBackgroundColor(Color.YELLOW)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 200).apply { topMargin = 30 }
        }
        val status = TextView(this).apply {
            textSize = 28f; setTextColor(Color.WHITE); setPadding(0, 40, 0, 0)
            val n = p.getString("devname", null)
            text = if (n != null) "Klar: $n\nTilføj widgetten fra hjemmeskærmen." else "Ikke logget ind endnu."
        }
        fun say(t: String) = runOnUiThread { status.text = t }

        val email = field("Din Roborock e-mail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        email.setText(p.getString("email", ""))
        val code = field("Kode fra e-mail", InputType.TYPE_CLASS_NUMBER)
        val send = bigButton("1. SEND KODE")
        val login = bigButton("2. LOG IND")

        send.setOnClickListener {
            val e = email.text.toString().trim()
            if (e.isEmpty()) { say("Skriv din e-mail først."); return@setOnClickListener }
            say("Sender kode...")
            Thread {
                try { Rr.sendCode(p, e); say("Kode sendt. Tjek din e-mail og skriv koden ovenfor.") }
                catch (ex: Exception) { say("Fejl: " + (ex.message ?: "ukendt")) }
            }.start()
        }
        login.setOnClickListener {
            val c = code.text.toString().trim()
            if (c.isEmpty()) { say("Skriv koden fra e-mailen først."); return@setOnClickListener }
            say("Logger ind...")
            Thread {
                try { val n = Rr.login(p, c); say("Klar: $n\nTilføj widgetten fra hjemmeskærmen.") }
                catch (ex: Exception) { say("Fejl: " + (ex.message ?: "ukendt")) }
            }.start()
        }

        root.addView(title("Roborock"))
        root.addView(label("E-mail")); root.addView(email)
        root.addView(send)
        root.addView(label("Kode")); root.addView(code)
        root.addView(login)
        root.addView(status)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })
    }
}

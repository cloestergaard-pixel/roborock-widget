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
        fun label(t: String) = TextView(this).apply {
            text = t; textSize = 20f; setTextColor(Color.YELLOW); setPadding(0, 30, 0, 6)
        }
        fun field(key: String, hint: String) = EditText(this).apply {
            setText(p.getString(key, "")); this.hint = hint
            textSize = 20f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }
        val url = field("url", "http://192.168.1.10:8123")
        val token = field("token", "Long-lived access token")
        val entity = field("entity", "vacuum.roborock")
        root.addView(TextView(this).apply {
            text = "Roborock indstillinger"; textSize = 28f; setTextColor(Color.YELLOW)
        })
        root.addView(label("Home Assistant adresse")); root.addView(url)
        root.addView(label("Token")); root.addView(token)
        root.addView(label("Støvsuger (entity id)")); root.addView(entity)
        root.addView(Button(this).apply {
            text = "GEM"; textSize = 26f; setTextColor(Color.BLACK)
            setBackgroundColor(Color.YELLOW)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 180).apply { topMargin = 60 }
            setOnClickListener {
                p.edit().putString("url", url.text.toString())
                    .putString("token", token.text.toString())
                    .putString("entity", entity.text.toString()).apply()
                Toast.makeText(this@MainActivity, "Gemt", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(TextView(this).apply {
            text = "Tilføj derefter widgetten fra hjemmeskærmen (hold nede på tom plads → Widgets → Roborock)."
            textSize = 18f; setTextColor(Color.WHITE); setPadding(0, 50, 0, 0)
        })
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })
    }
}

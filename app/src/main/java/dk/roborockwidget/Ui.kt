package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Knap med runde hjørner. Skifter man baggrundsfarve, bevares formen og teksten får passende farve. */
class RButton(ctx: Context) : Button(ctx) {
    override fun setBackgroundColor(color: Int) {
        background = Ui.rounded(color)
        setTextColor(Ui.contrast(color))
    }
}

/** Fælles udseende: runde knapper, kort og tydelig tekst. */
object Ui {
    val YELLOW: Int get() = Theme.accent
    val GREEN = 0xFF00E676.toInt()
    val RED = 0xFFFF3D3D.toInt()
    val ORANGE = 0xFFFF9100.toInt()

    /** Sort tekst på lyse farver og hvid tekst på mørke. */
    fun contrast(bg: Int): Int {
        val r = Color.red(bg); val g = Color.green(bg); val b = Color.blue(bg)
        return if ((0.299 * r + 0.587 * g + 0.114 * b) < 140) Color.WHITE else Color.BLACK
    }

    private fun darker(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        hsv[2] = hsv[2] * 0.82f
        return Color.HSVToColor(Color.alpha(c), hsv)
    }

    private fun alpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a shl 24)

    fun rounded(bg: Int, radius: Float = 30f): Drawable {
        val normal = GradientDrawable().apply { setColor(bg); cornerRadius = radius }
        val pressed = GradientDrawable().apply { setColor(darker(bg)); cornerRadius = radius; setStroke(6, Theme.text) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    fun button(ctx: Context, t: String, bg: Int = YELLOW, h: Int = 190, maxSp: Int = 30): Button = RButton(ctx).apply {
        text = Lang.tr(t)
        setBackgroundColor(bg)
        typeface = Typeface.DEFAULT_BOLD
        stateListAnimator = null
        maxLines = if (t.isBlank()) 3 else t.trim().split(Regex("\\s+")).size.coerceIn(1, 3)
        setPadding(28, 12, 28, 12)
        setAutoSizeTextTypeUniformWithConfiguration(16, maxSp, 2, TypedValue.COMPLEX_UNIT_SP)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { topMargin = 22 }
    }

    fun input(ctx: Context, hint: String, type: Int): EditText = EditText(ctx).apply {
        this.hint = Lang.tr(hint)
        textSize = 24f
        setTextColor(Theme.text)
        setHintTextColor(alpha(Theme.text, 150))
        inputType = type
        setSingleLine(true)
        setPadding(30, 30, 30, 30)
        background = GradientDrawable().apply {
            setColor(Theme.panel); setStroke(4, Theme.accent); cornerRadius = 24f
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    fun label(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 22f; setTextColor(Theme.accent); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 34, 0, 8)
    }

    fun title(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 36f; setTextColor(Theme.accent); typeface = Typeface.DEFAULT_BOLD
    }

    fun body(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 22f; setTextColor(Theme.text); setPadding(0, 28, 0, 0)
    }

    /** Dæmpet hjælpetekst. */
    fun sub(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 20f; setTextColor(alpha(Theme.text, 200)); setPadding(0, 6, 0, 6)
    }

    /** Lille sektionsoverskrift. */
    fun section(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t).uppercase(); textSize = 17f; letterSpacing = 0.12f
        setTextColor(alpha(Theme.text, 190)); typeface = Typeface.DEFAULT_BOLD; setPadding(8, 44, 0, 4)
    }

    /** Kort med afrundede hjørner. */
    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Theme.panel); cornerRadius = 34f; setStroke(3, alpha(Theme.accent, 110))
        }
        setPadding(32, 18, 32, 34)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 26 }
    }

    fun pick(act: Activity, title0: String, items0: List<String>, colors: IntArray? = null, onPick: (Int) -> Unit) {
        val title = Lang.tr(title0)
        val items = items0.map { Lang.tr(it) }
        val adapter = object : ArrayAdapter<String>(act, android.R.layout.simple_list_item_1, items) {
            override fun getView(pos: Int, cv: View?, parent: ViewGroup): View {
                val v = super.getView(pos, cv, parent) as TextView
                v.textSize = 26f
                v.setPadding(30, 30, 30, 30)
                if (colors != null) { v.setBackgroundColor(colors[pos]); v.setTextColor(contrast(colors[pos])) }
                return v
            }
        }
        AlertDialog.Builder(act, Theme.dialog).setTitle(title).setAdapter(adapter) { _, w -> onPick(w) }.show()
    }

    fun pickMulti(act: Activity, title0: String, items0: List<String>, onDone: (List<Int>) -> Unit) {
        val title = Lang.tr(title0)
        val items = items0.map { Lang.tr(it) }
        val lv = ListView(act)
        lv.choiceMode = ListView.CHOICE_MODE_MULTIPLE
        lv.adapter = object : ArrayAdapter<String>(act, android.R.layout.simple_list_item_multiple_choice, items) {
            override fun getView(pos: Int, cv: View?, parent: ViewGroup): View {
                val v = super.getView(pos, cv, parent) as CheckedTextView
                v.textSize = 26f
                v.setPadding(30, 30, 30, 30)
                return v
            }
        }
        AlertDialog.Builder(act, Theme.dialog).setTitle(title).setView(lv)
            .setPositiveButton("OK") { _, _ ->
                val sel = items.indices.filter { lv.isItemChecked(it) }
                if (sel.isNotEmpty()) onDone(sel)
            }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }

    fun askText(act: Activity, title0: String, hint: String, prefill: String, onOk: (String) -> Unit) {
        val title = Lang.tr(title0)
        val input = input(act, hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        input.setText(prefill)
        input.setSelection(input.text.length)
        val box = LinearLayout(act).apply { setBackgroundColor(Theme.bg); setPadding(30, 30, 30, 10); addView(input) }
        AlertDialog.Builder(act, Theme.dialog).setTitle(title).setView(box)
            .setPositiveButton("OK") { _, _ -> val t = input.text.toString().trim(); if (t.isNotEmpty()) onOk(t) }
            .setNegativeButton(Lang.tr("ANNULLER"), null).show()
    }
}

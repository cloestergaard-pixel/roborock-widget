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
        setTextColor(Ui.contrast(Ui.effective(color)))
    }
}

/** Fælles udseende: runde knapper, kort og tydelig tekst. */
object Ui {
    val YELLOW: Int get() = Theme.accent
    val GREEN: Int get() = if (Theme.isManual) 0xFF2E7D32.toInt() else 0xFF00E676.toInt()
    val RED: Int get() = if (Theme.isManual) 0xFFB71C1C.toInt() else 0xFFFF3D3D.toInt()
    val ORANGE: Int get() = if (Theme.isManual) 0xFFF9A825.toInt() else 0xFFFF9100.toInt()
    val BLUE = 0xFF1565C0.toInt()
    val PURPLE = 0xFF6A1B9A.toInt()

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

    private fun tonal(bg: Int) = bg == Theme.accent && Theme.cur.accent2 != Theme.cur.accent

    /** Farven, der bruges til at vælge tekstfarve (gennemsnit ved toning). */
    fun effective(bg: Int): Int {
        if (!tonal(bg)) return bg
        val b = Theme.cur.accent2
        return Color.rgb((Color.red(bg) + Color.red(b)) / 2, (Color.green(bg) + Color.green(b)) / 2, (Color.blue(bg) + Color.blue(b)) / 2)
    }

    private fun shape(c1: Int, c2: Int?, radius: Float): GradientDrawable =
        if (c2 != null) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c1, c2)).apply { cornerRadius = radius }
        else GradientDrawable().apply { setColor(c1); cornerRadius = radius }

    fun rounded(bg: Int, radius: Float = if (Theme.isManual) 38f else 30f): Drawable {
        val c2 = if (tonal(bg)) Theme.cur.accent2 else null
        val normal = shape(bg, c2, radius)
        val pressed = shape(darker(bg), c2?.let { darker(it) }, radius).apply { setStroke(6, Theme.text) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    /** Knap med toning mellem to farver (som på widgetten). */
    fun toned(c1: Int, c2: Int, radius: Float = 30f): Drawable {
        val normal = shape(c1, c2, radius)
        val pressed = shape(darker(c1), darker(c2), radius).apply { setStroke(6, Theme.text) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    fun button(ctx: Context, t: String, bg: Int = YELLOW, h0: Int = 190, maxSp0: Int = 30): Button = RButton(ctx).apply {
        val h = if (Theme.isManual) (h0 * 0.72f).toInt() else h0
        val maxSp = if (Theme.isManual) minOf(maxSp0, 24) else maxSp0
        text = Lang.tr(t)
        setBackgroundColor(bg)
        typeface = Theme.typeface()
        stateListAnimator = null
        maxLines = if (t.isBlank()) 3 else t.trim().split(Regex("\\s+")).size.coerceIn(1, 3)
        setPadding(28, 12, 28, 12)
        setAutoSizeTextTypeUniformWithConfiguration(16, maxSp, 2, TypedValue.COMPLEX_UNIT_SP)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { topMargin = if (Theme.isManual) 14 else 22 }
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
        text = Lang.tr(t); textSize = if (Theme.isManual) 19f else 22f; setTextColor(if (Theme.isManual && t.startsWith("✔")) 0xFF66BB6A.toInt() else Theme.labelColor); typeface = Theme.typeface(); setPadding(0, 34, 0, 8)
    }

    fun title(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = if (Theme.isManual) 32f else 36f; setTextColor(Theme.titleColor); typeface = Theme.typeface()
    }

    fun body(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = if (Theme.isManual) 19f else 22f; setTextColor(Theme.text); setPadding(0, if (Theme.isManual) 18 else 28, 0, 0)
    }

    /** Dæmpet hjælpetekst. */
    fun sub(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = if (Theme.isManual) 17f else 20f; setTextColor(alpha(Theme.text, if (Theme.isManual) 170 else 200)); setPadding(0, 6, 0, 6)
    }

    /** Lille sektionsoverskrift. */
    fun section(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t).uppercase(); textSize = if (Theme.isManual) 16f else 17f; letterSpacing = 0.12f
        setTextColor(if (Theme.isManual) 0xFFFFB74D.toInt() else alpha(Theme.text, 190)); typeface = Theme.typeface(); setPadding(8, 44, 0, 4)
    }

    /** Kort med afrundede hjørner. */
    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Theme.panel); cornerRadius = if (Theme.isManual) 40f else 34f; if (!Theme.isManual) setStroke(3, alpha(Theme.accent, 110))
        }
        if (Theme.isManual) setPadding(34, 10, 34, 26) else setPadding(32, 18, 32, 34)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = if (Theme.isManual) 18 else 26 }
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

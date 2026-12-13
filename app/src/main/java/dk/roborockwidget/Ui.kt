package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.view.View
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import android.widget.ListView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Fælles udseende: sort baggrund, store kraftige knapper og høj kontrast. */
object Ui {
    val YELLOW = 0xFFFFD600.toInt()
    val GREEN = 0xFF00E676.toInt()
    val RED = 0xFFFF3D3D.toInt()
    val ORANGE = 0xFFFF9100.toInt()

    /** Sort tekst på lyse farver og hvid tekst på mørke. */
    fun contrast(bg: Int): Int {
        val r = Color.red(bg); val g = Color.green(bg); val b = Color.blue(bg)
        return if ((0.299 * r + 0.587 * g + 0.114 * b) < 140) Color.WHITE else Color.BLACK
    }

    fun button(ctx: Context, t: String, bg: Int = YELLOW, h: Int = 190, maxSp: Int = 30): Button = Button(ctx).apply {
        text = Lang.tr(t)
        setTextColor(Color.BLACK)
        setBackgroundColor(bg)
        typeface = Typeface.DEFAULT_BOLD
        stateListAnimator = null
        maxLines = if (t.isBlank()) 3 else t.trim().split(Regex("\\s+")).size.coerceIn(1, 3)
        setPadding(24, 12, 24, 12)
        setAutoSizeTextTypeUniformWithConfiguration(16, maxSp, 2, TypedValue.COMPLEX_UNIT_SP)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { topMargin = 30 }
    }

    fun input(ctx: Context, hint: String, type: Int): EditText = EditText(ctx).apply {
        this.hint = Lang.tr(hint)
        textSize = 24f
        setTextColor(Color.WHITE)
        setHintTextColor(0xFFCCCCCC.toInt())
        inputType = type
        setSingleLine(true)
        setPadding(28, 28, 28, 28)
        background = GradientDrawable().apply {
            setColor(Color.BLACK); setStroke(4, Color.WHITE); cornerRadius = 14f
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    fun label(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 24f; setTextColor(YELLOW); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 40, 0, 8)
    }

    fun title(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 32f; setTextColor(YELLOW); typeface = Typeface.DEFAULT_BOLD
    }

    fun body(ctx: Context, t: String) = TextView(ctx).apply {
        text = Lang.tr(t); textSize = 24f; setTextColor(Color.WHITE); setPadding(0, 40, 0, 0)
    }

    val TEXT = InputType.TYPE_CLASS_TEXT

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
        AlertDialog.Builder(act).setTitle(title).setAdapter(adapter) { _, w -> onPick(w) }.show()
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
        AlertDialog.Builder(act).setTitle(title).setView(lv)
            .setPositiveButton("OK") { _, _ ->
                val sel = items.indices.filter { lv.isItemChecked(it) }
                if (sel.isNotEmpty()) onDone(sel)
            }
            .setNegativeButton("ANNULLER", null).show()
    }

    fun askText(act: Activity, title0: String, hint: String, prefill: String, onOk: (String) -> Unit) {
        val title = Lang.tr(title0)
        val input = input(act, hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        input.setText(prefill)
        input.setSelection(input.text.length)
        val box = LinearLayout(act).apply { setBackgroundColor(Color.BLACK); setPadding(30, 30, 30, 10); addView(input) }
        AlertDialog.Builder(act).setTitle(title).setView(box)
            .setPositiveButton("OK") { _, _ -> val t = input.text.toString().trim(); if (t.isNotEmpty()) onOk(t) }
            .setNegativeButton("ANNULLER", null).show()
    }
}

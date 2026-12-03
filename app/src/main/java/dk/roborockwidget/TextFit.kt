package dk.roborockwidget

import android.graphics.Paint
import android.graphics.Typeface

/** Finder den største tekststørrelse, hvor hvert ord står helt på én linje (ingen ord deles midt i). */
object TextFit {
    class R(val text: String, val sp: Float)

    fun fit(label: String, wPx: Float, hPx: Float, scaledDensity: Float, minSp: Int = 8, maxSp: Int = 90): R {
        val words = label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || wPx <= 0f || hPx <= 0f) return R(label, 14f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
        for (sp in maxSp downTo minSp) {
            paint.textSize = sp * scaledDensity
            val lines = wrap(words, paint, wPx) ?: continue
            val fm = paint.fontMetrics
            val lh = fm.descent - fm.ascent + fm.leading
            if (lines.size * lh <= hPx) return R(lines.joinToString("\n"), sp.toFloat())
        }
        return R(words.joinToString("\n"), minSp.toFloat())
    }

    private fun wrap(words: List<String>, paint: Paint, w: Float): List<String>? {
        val lines = ArrayList<String>()
        var cur = ""
        for (word in words) {
            if (paint.measureText(word) > w) return null
            val t = if (cur.isEmpty()) word else "$cur $word"
            if (paint.measureText(t) <= w) cur = t else { lines.add(cur); cur = word }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        return lines
    }
}

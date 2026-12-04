package dk.roborockwidget

import android.graphics.Paint
import android.graphics.Typeface
import java.util.Locale

/**
 * Placerer tekst på en knap uden at dele ord.
 * - Et rumnavn (fra støvsugeren) står altid på én linje for sig, uanset længde.
 * - Andre ord deles aldrig midt i, men kan stå sammen på en linje.
 * - Man kan selv lave linjeskift i teksten.
 */
object TextFit {
    class R(val text: String, val sp: Float)
    private class U(val text: String, val block: Boolean)

    private val DA = Locale("da")

    private fun unitsOf(para: String, protect: List<String>): List<U> {
        val p = para.trim()
        if (p.isEmpty()) return emptyList()
        val low = p.lowercase(DA)
        val used = BooleanArray(p.length)
        val blocks = ArrayList<IntRange>()
        for (name in protect.sortedByDescending { it.length }) {
            val n = name.trim().lowercase(DA)
            if (n.length < 2 || low.length != p.length) continue
            var from = 0
            while (true) {
                val i = low.indexOf(n, from)
                if (i < 0) break
                val end = i + n.length
                val okL = i == 0 || !low[i - 1].isLetterOrDigit()
                val okR = end >= low.length || !low[end].isLetterOrDigit()
                val free = (i until end).none { used[it] }
                if (okL && okR && free) {
                    blocks.add(i until end)
                    for (k in i until end) used[k] = true
                }
                from = i + 1
            }
        }
        blocks.sortBy { it.first }
        val out = ArrayList<U>()
        fun addWords(seg: String) {
            seg.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { out.add(U(it, false)) }
        }
        var pos = 0
        for (b in blocks) {
            addWords(p.substring(pos, b.first))
            out.add(U(p.substring(b.first, b.last + 1), true))
            pos = b.last + 1
        }
        addWords(p.substring(pos))
        return out
    }

    private fun layout(paras: List<List<U>>, paint: Paint, w: Float, strict: Boolean): List<String>? {
        val lines = ArrayList<String>()
        for (para in paras) {
            var cur = ""
            for (u in para) {
                if (strict && paint.measureText(u.text) > w) return null
                if (u.block) {
                    if (cur.isNotEmpty()) { lines.add(cur); cur = "" }
                    lines.add(u.text)
                    continue
                }
                val t = if (cur.isEmpty()) u.text else cur + " " + u.text
                if (paint.measureText(t) <= w) cur = t
                else { if (cur.isNotEmpty()) lines.add(cur); cur = u.text }
            }
            if (cur.isNotEmpty()) lines.add(cur)
        }
        return lines
    }

    fun fit(
        label: String, wPx: Float, hPx: Float, scaledDensity: Float,
        protect: List<String> = emptyList(), fixedSp: Int = 0, minSp: Int = 8, maxSp: Int = 90
    ): R {
        val paras = label.split("\n").map { unitsOf(it, protect) }.filter { it.isNotEmpty() }
        if (paras.isEmpty() || wPx <= 0f || hPx <= 0f) return R(label, 14f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
        if (fixedSp > 0) {
            paint.textSize = fixedSp * scaledDensity
            return R(layout(paras, paint, wPx, false)!!.joinToString("\n"), fixedSp.toFloat())
        }
        for (sp in maxSp downTo minSp) {
            paint.textSize = sp * scaledDensity
            val lines = layout(paras, paint, wPx, true) ?: continue
            val fm = paint.fontMetrics
            val lh = fm.descent - fm.ascent + fm.leading
            if (lines.size * lh <= hPx) return R(lines.joinToString("\n"), sp.toFloat())
        }
        paint.textSize = minSp * scaledDensity
        return R(layout(paras, paint, wPx, false)!!.joinToString("\n"), minSp.toFloat())
    }
}

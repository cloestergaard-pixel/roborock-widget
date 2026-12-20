package dk.roborockwidget

import android.content.Context
import android.graphics.*
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/** Simpelt, stort og tydeligt kort: flade farver, sorte vægge, store navne og stor robot. */
class MapView(ctx: Context) : View(ctx) {
    private var map: RrMap? = null
    private var bmp: Bitmap? = null
    private var cropX = 0
    private var cropY = 0
    private var names: Map<Int, String> = emptyMap()
    private var hidden: Set<Int> = emptySet()
    var selected: MutableSet<Int> = HashSet()
    var onSelect: (() -> Unit)? = null
    var stuck = false

    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private val dens = ctx.resources.displayMetrics.density
    private val sdens = ctx.resources.displayMetrics.scaledDensity

    private val PALETTE = intArrayOf(
        0xFFFFB74D.toInt(), 0xFF81D4FA.toInt(), 0xFFA5D6A7.toInt(), 0xFFF48FB1.toInt(),
        0xFFCE93D8.toInt(), 0xFF80CBC4.toInt(), 0xFFEF9A9A.toInt(), 0xFFBCAAA4.toInt()
    )
    private val SEL = 0xFFFFEB3B.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; color = Color.WHITE }
    private val bitmapPaint = Paint().apply { isFilterBitmap = false }

    fun setData(m: RrMap?, nm: Map<Int, String>, hid: Set<Int>) {
        map = m; names = nm; hidden = hid
        selected.retainAll(visibleRooms().toSet())
        rebuild()
        invalidate()
    }

    fun visibleRooms(): List<Int> = map?.rooms?.keys?.filter { it !in hidden }?.sorted() ?: emptyList()

    fun resetView() { zoom = 1f; panX = 0f; panY = 0f; invalidate() }
    fun zoomBy(f: Float) { zoom = (zoom * f).coerceIn(1f, 8f); if (zoom == 1f) { panX = 0f; panY = 0f }; invalidate() }

    private fun colorOf(id: Int): Int = if (id in selected) SEL else PALETTE[id % PALETTE.size]

    private fun rebuild() {
        val m = map ?: run { bmp = null; return }
        val w = m.width; val h = m.height
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val v = m.pix[y * w + x].toInt() and 0xFF
            var c = Color.WHITE
            when {
                v == 0 -> c = Color.WHITE
                v == 1 -> c = Color.BLACK
                v == 0xFF -> c = 0xFFE0E0E0.toInt()
                (v and 7) == 7 -> {
                    val id = v shr 3
                    c = if (id in hidden) Color.WHITE else colorOf(id)
                }
                (v and 7) == 1 -> c = Color.BLACK
                (v and 7) == 0 -> c = 0xFF424242.toInt()
                else -> c = 0xFFE0E0E0.toInt()
            }
            px[y * w + x] = c
            if (c != Color.WHITE) {
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        if (x1 < 0) { bmp = null; return }
        // Vis også robotten og stien
        fun ext(p: FloatArray?) { if (p == null) return
            x0 = minOf(x0, p[0].toInt() - 4); x1 = maxOf(x1, p[0].toInt() + 4)
            y0 = minOf(y0, p[1].toInt() - 4); y1 = maxOf(y1, p[1].toInt() + 4) }
        ext(m.robot); ext(m.charger)
        x0 = maxOf(0, x0 - 3); y0 = maxOf(0, y0 - 3)
        x1 = minOf(w - 1, x1 + 3); y1 = minOf(h - 1, y1 + 3)
        cropX = x0; cropY = y0
        val full = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        bmp = Bitmap.createBitmap(full, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /** Skala og forskydning fra felter til skærm. */
    private fun scale(): Float {
        val b = bmp ?: return 1f
        return minOf(width.toFloat() / b.width, height.toFloat() / b.height) * zoom
    }
    private fun offX(): Float { val b = bmp ?: return 0f; return (width - b.width * scale()) / 2f + panX }
    private fun offY(): Float { val b = bmp ?: return 0f; return (height - b.height * scale()) / 2f + panY }
    private fun sx(x: Float) = offX() + (x - cropX) * scale()
    private fun sy(y: Float) = offY() + (y - cropY) * scale()

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.WHITE)
        val b = bmp
        val m = map
        if (b == null || m == null) {
            text.color = Color.BLACK; text.textSize = 24f * sdens
            c.drawText(Lang.tr("Intet kort endnu"), width / 2f, height / 2f, text)
            return
        }
        val s = scale()
        c.drawBitmap(b, null, RectF(offX(), offY(), offX() + b.width * s, offY() + b.height * s), bitmapPaint)

        // Valgte rum får tyk kant: tegnes som markering på navnet. Sti = det den har nået
        if (m.path.size > 1) {
            paint.style = Paint.Style.STROKE; paint.color = 0xFF0D47A1.toInt()
            paint.strokeWidth = 5f * dens; paint.strokeJoin = Paint.Join.ROUND; paint.strokeCap = Paint.Cap.ROUND
            val pth = Path()
            m.path.forEachIndexed { i, p -> if (i == 0) pth.moveTo(sx(p[0]), sy(p[1])) else pth.lineTo(sx(p[0]), sy(p[1])) }
            c.drawPath(pth, paint)
        }
        // Rumnavne
        for ((id, r) in m.rooms) {
            if (id in hidden) continue
            val nm = names[id] ?: Lang.tr("Rum") + " $id"
            val label = (if (id in selected) "✔ " else "") + nm
            val sz = 20f * sdens
            text.textSize = sz; text.color = Color.BLACK
            halo.textSize = sz; halo.strokeWidth = 5f * dens
            val x = sx(r.cx); val y = sy(r.cy) + sz / 3f
            c.drawText(label, x, y, halo)
            c.drawText(label, x, y, text)
        }
        // Lader
        m.charger?.let {
            val x = sx(it[0]); val y = sy(it[1]); val r = 15f * dens
            paint.style = Paint.Style.FILL; paint.color = 0xFF00A152.toInt()
            c.drawRoundRect(RectF(x - r, y - r, x + r, y + r), 6f * dens, 6f * dens, paint)
            paint.style = Paint.Style.STROKE; paint.color = Color.BLACK; paint.strokeWidth = 3f * dens
            c.drawRoundRect(RectF(x - r, y - r, x + r, y + r), 6f * dens, 6f * dens, paint)
            text.color = Color.WHITE; text.textSize = 18f * sdens
            c.drawText("⚡", x, y + 6f * dens, text)
        }
        // Robot
        m.robot?.let {
            val x = sx(it[0]); val y = sy(it[1]); val r = 20f * dens
            paint.style = Paint.Style.FILL; paint.color = Color.BLACK
            c.drawCircle(x, y, r + 5f * dens, paint)
            paint.color = Color.WHITE
            c.drawCircle(x, y, r + 1f * dens, paint)
            paint.color = if (stuck) 0xFFD50000.toInt() else 0xFFFF6D00.toInt()
            c.drawCircle(x, y, r - 4f * dens, paint)
            text.color = Color.WHITE; text.textSize = 20f * sdens
            c.drawText(if (stuck) "!" else "R", x, y + 7f * sdens, text)
        }
    }

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { zoomBy(d.scaleFactor); return true }
    })
    private val gest = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (zoom > 1f) { panX -= dx; panY -= dy; invalidate() }
            return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val m = map ?: return true
            val s = scale()
            if (s <= 0f) return true
            val mx = (e.x - offX()) / s + cropX
            val my = (e.y - offY()) / s + cropY
            val id = m.roomAt(mx, my) ?: return true
            if (id in hidden) return true
            if (!selected.add(id)) selected.remove(id)
            rebuild(); invalidate(); onSelect?.invoke()
            return true
        }
        override fun onDoubleTap(e: MotionEvent): Boolean { if (zoom > 1f) resetView() else zoomBy(2.5f); return true }
    })

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        if (!scaler.isInProgress) gest.onTouchEvent(e)
        return true
    }
}

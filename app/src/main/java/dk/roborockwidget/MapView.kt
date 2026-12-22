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
    var layers: Set<String> = setOf("names", "path", "nogo", "walls", "nomop", "charger", "robot")
    var spotMode = false
    var spotSideM = 1.0f
    var spot: FloatArray? = null
    var onSpot: (() -> Unit)? = null
    private fun on(k: String) = k in layers
    fun applyLayers(l: Set<String>) { layers = l; prepare(); rebuild(); invalidate() }

    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private val dens = ctx.resources.displayMetrics.density
    private val sdens = ctx.resources.displayMetrics.scaledDensity

    private val PALETTE = intArrayOf(
        0xFFFFB74D.toInt(), 0xFF81D4FA.toInt(), 0xFFF48FB1.toInt(), 0xFFCE93D8.toInt(),
        0xFF9FA8DA.toInt(), 0xFFFFF59D.toInt(), 0xFFB39DDB.toInt(), 0xFFBCAAA4.toInt()
    )
    private val SEL = 0xFF43A047.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; color = Color.WHITE }
    private val bitmapPaint = Paint().apply { isFilterBitmap = false }

    private var base = IntArray(0)          // farve pr. felt (rum markeres med 0)
    private var roomOf = ShortArray(0)       // rumnummer pr. felt, -1 hvis ikke rum
    private var bw = 0
    private var bh = 0

    fun setData(m: RrMap?, nm: Map<Int, String>, hid: Set<Int>) {
        map = m; names = nm; hidden = hid
        selected.retainAll(visibleRooms().toSet())
        prepare()
        rebuild()
        invalidate()
    }

    fun visibleRooms(): List<Int> = map?.rooms?.keys?.filter { it !in hidden }?.sorted() ?: emptyList()

    fun resetView() { zoom = 1f; panX = 0f; panY = 0f; invalidate() }
    fun zoomBy(f: Float) { zoom = (zoom * f).coerceIn(1f, 8f); if (zoom == 1f) { panX = 0f; panY = 0f }; invalidate() }

    private fun colorOf(id: Int): Int = if (id in selected) SEL else PALETTE[id % PALETTE.size]

    private fun dilate(src: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        val tmp = BooleanArray(w * h)
        for (y in 0 until h) {
            var last = -1000
            for (x in 0 until w) { if (src[y * w + x]) last = x; if (x - last <= r) tmp[y * w + x] = true }
            last = 100000
            for (x in w - 1 downTo 0) { if (src[y * w + x]) last = x; if (last - x <= r) tmp[y * w + x] = true }
        }
        val out = BooleanArray(w * h)
        for (x in 0 until w) {
            var last = -1000
            for (y in 0 until h) { if (tmp[y * w + x]) last = y; if (y - last <= r) out[y * w + x] = true }
            last = 100000
            for (y in h - 1 downTo 0) { if (tmp[y * w + x]) last = y; if (last - y <= r) out[y * w + x] = true }
        }
        return out
    }

    /** Rydder op: fjerner småprikker (forhindringer) og skjulte rum. */
    private fun prepare() {
        val m = map ?: run { base = IntArray(0); return }
        val w = m.width; val h = m.height
        bw = w; bh = h
        val n = w * h
        val FLOOR = 0xFFE0E0E0.toInt()
        val WALL = Color.BLACK
        // 0 = udenfor, 1 = væg/forhindring, 2 = gulv uden rum, 3 = rum
        val kind = ByteArray(n)
        val rid = ShortArray(n) { -1 }
        for (i in 0 until n) {
            val v = m.pix[i].toInt() and 0xFF
            when {
                v == 0 -> kind[i] = 0
                v == 0xFF -> kind[i] = 2
                (v and 7) == 7 -> { kind[i] = 3; rid[i] = (v shr 3).toShort() }
                (v and 7) == 1 || v == 1 || (v and 7) == 0 -> kind[i] = 1
                else -> kind[i] = 2
            }
        }
        // Små klatter af væg/forhindring fjernes (prikker inde i rum)
        val seen = BooleanArray(n)
        val stack = IntArray(n)
        for (s0 in 0 until n) {
            if (kind[s0] != 1.toByte() || seen[s0]) continue
            var sp = 0; var cnt = 0
            val comp = ArrayList<Int>()
            stack[sp++] = s0; seen[s0] = true
            var minX = w; var maxX = 0; var minY = h; var maxY = 0
            while (sp > 0) {
                val c = stack[--sp]; cnt++
                if (cnt <= 4000) comp.add(c)
                val cx = c % w; val cy = c / w
                if (cx < minX) minX = cx; if (cx > maxX) maxX = cx; if (cy < minY) minY = cy; if (cy > maxY) maxY = cy
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = cx + dx; val ny = cy + dy
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                    val ni = ny * w + nx
                    if (kind[ni] == 1.toByte() && !seen[ni]) { seen[ni] = true; stack[sp++] = ni }
                }
            }
            val small = !on("obst") && cnt < 120 && (maxX - minX) < 25 && (maxY - minY) < 25
            if (small) {
                for (c in comp) {
                    // tag nærmeste rum/gulv
                    var best = -1
                    loop@ for (r in 1..4) for (dy in -r..r) for (dx in -r..r) {
                        val nx = c % w + dx; val ny = c / w + dy
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                        val ni = ny * w + nx
                        if (kind[ni] == 3.toByte() || kind[ni] == 2.toByte()) { best = ni; break@loop }
                    }
                    if (best >= 0) { kind[c] = kind[best]; rid[c] = rid[best] } else kind[c] = 0
                }
            }
        }
        // Skjulte rum fjernes helt, også deres vægge
        if (hidden.isNotEmpty()) {
            val hm = BooleanArray(n); val vm = BooleanArray(n)
            for (i in 0 until n) {
                if (kind[i] == 3.toByte()) { if (rid[i].toInt() in hidden) hm[i] = true else vm[i] = true }
                else if (kind[i] == 2.toByte()) vm[i] = true
            }
            val nearH = dilate(hm, w, h, 3)
            val nearV = dilate(vm, w, h, 3)
            for (i in 0 until n) {
                if (hm[i]) { kind[i] = 0; rid[i] = -1 }
                else if (kind[i] == 1.toByte() && nearH[i] && !nearV[i]) kind[i] = 0
            }
        }
        base = IntArray(n)
        for (i in 0 until n) base[i] = when (kind[i].toInt()) { 0 -> Color.WHITE; 1 -> WALL; 2 -> FLOOR; else -> 0 }
        roomOf = rid
    }

    private fun rebuild() {
        val m = map ?: run { bmp = null; return }
        if (base.size != bw * bh || base.isEmpty()) { bmp = null; return }
        val w = bw; val h = bh
        val px = IntArray(w * h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val c = if (base[i] == 0) colorOf(roomOf[i].toInt()) else base[i]
            px[i] = c
            if (c != Color.WHITE) {
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        if (x1 < 0) { bmp = null; return }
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
        if (on("path") && m.path.size > 1) {
            paint.style = Paint.Style.STROKE; paint.color = 0xFF0D47A1.toInt()
            paint.strokeWidth = 5f * dens; paint.strokeJoin = Paint.Join.ROUND; paint.strokeCap = Paint.Cap.ROUND
            val pth = Path()
            m.path.forEachIndexed { i, p -> if (i == 0) pth.moveTo(sx(p[0]), sy(p[1])) else pth.lineTo(sx(p[0]), sy(p[1])) }
            c.drawPath(pth, paint)
        }
        // Spærrede områder og virtuelle vægge
        fun drawZone(z: FloatArray, fill: Int, line: Int, label: String) {
            val pth = Path()
            pth.moveTo(sx(z[0]), sy(z[1])); for (k in 1..3) pth.lineTo(sx(z[k * 2]), sy(z[k * 2 + 1])); pth.close()
            paint.style = Paint.Style.FILL; paint.color = fill; c.drawPath(pth, paint)
            paint.style = Paint.Style.STROKE; paint.color = line; paint.strokeWidth = 4f * dens
            paint.pathEffect = DashPathEffect(floatArrayOf(18f * dens, 10f * dens), 0f); c.drawPath(pth, paint); paint.pathEffect = null
            val cx = (z[0] + z[2] + z[4] + z[6]) / 4f; val cy = (z[1] + z[3] + z[5] + z[7]) / 4f
            text.textSize = 14f * sdens; text.color = line
            halo.textSize = 14f * sdens; halo.strokeWidth = 4f * dens
            c.drawText(label, sx(cx), sy(cy) + 5f * dens, halo); c.drawText(label, sx(cx), sy(cy) + 5f * dens, text)
        }
        if (on("nomop")) m.noMop.forEach { drawZone(it, 0x553949AB, 0xFF1A237E.toInt(), Lang.tr("Ingen moppe")) }
        if (on("nogo")) m.noGo.forEach { drawZone(it, 0x55D50000, 0xFFB71C1C.toInt(), Lang.tr("Forbudt zone")) }
        if (on("walls")) {
            paint.style = Paint.Style.STROKE; paint.color = 0xFFD50000.toInt(); paint.strokeWidth = 7f * dens; paint.strokeCap = Paint.Cap.ROUND
            m.walls.forEach { c.drawLine(sx(it[0]), sy(it[1]), sx(it[2]), sy(it[3]), paint) }
        }
        // Punktrengøring: valgt sted
        spot?.let { sp ->
            val half = spotSideM * 20f / 2f   // felter er 5 cm: 20 felter pr. meter
            val l = sx(sp[0] - half); val t = sy(sp[1] - half); val r = sx(sp[0] + half); val bt = sy(sp[1] + half)
            paint.style = Paint.Style.FILL; paint.color = 0x66FFD600
            c.drawRect(l, t, r, bt, paint)
            paint.style = Paint.Style.STROKE; paint.color = Color.BLACK; paint.strokeWidth = 5f * dens
            c.drawRect(l, t, r, bt, paint)
            paint.color = 0xFFFFD600.toInt(); paint.strokeWidth = 2.5f * dens
            c.drawRect(l, t, r, bt, paint)
            text.textSize = 20f * sdens; text.color = Color.BLACK
            c.drawText("📍", sx(sp[0]), sy(sp[1]) + 7f * sdens, text)
        }
        // Rumnavne
        if (on("names")) for ((id, r) in m.rooms) {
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
        if (on("charger")) m.charger?.let {
            val x = sx(it[0]); val y = sy(it[1]); val r = 15f * dens
            paint.style = Paint.Style.FILL; paint.color = 0xFF00A152.toInt()
            c.drawRoundRect(RectF(x - r, y - r, x + r, y + r), 6f * dens, 6f * dens, paint)
            paint.style = Paint.Style.STROKE; paint.color = Color.BLACK; paint.strokeWidth = 3f * dens
            c.drawRoundRect(RectF(x - r, y - r, x + r, y + r), 6f * dens, 6f * dens, paint)
            text.color = Color.WHITE; text.textSize = 18f * sdens
            c.drawText("⚡", x, y + 6f * dens, text)
        }
        // Robot
        if (on("robot")) m.robot?.let {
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
            if (spotMode) {
                val ix = mx.toInt(); val iy = my.toInt()
                if (ix < 0 || iy < 0 || ix >= m.width || iy >= m.height || (m.pix[iy * m.width + ix].toInt() and 0xFF) == 0) return true
                spot = floatArrayOf(mx, my); invalidate(); onSpot?.invoke(); return true
            }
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

package dk.roborockwidget

/** Roborock-kort (v1-format): rum, robot, lader og sti. */
class RrMap(
    val width: Int, val height: Int,
    /** Én byte pr. felt, række 0 øverst: 0 udenfor, 1 væg, 0xFF gulv, ellers rum (nr = værdi >> 3). */
    val pix: ByteArray,
    val robot: FloatArray?,       // x, y i felter (række 0 øverst), vinkel i grader
    val charger: FloatArray?,
    val path: List<FloatArray>,   // x, y i felter
    val rooms: Map<Int, Room>,
    val left: Int = 0, val top: Int = 0,
    val noGo: List<FloatArray> = emptyList(),     // 4 hjørner: x0,y0,..x3,y3 (felter)
    val noMop: List<FloatArray> = emptyList(),
    val walls: List<FloatArray> = emptyList()     // x0,y0,x1,y1 (felter)
) {
    /** Felt (række 0 øverst) til kortets egne enheder (mm), bruges til punktrengøring. */
    fun toMapX(px: Float): Int = ((px + left) * 50f).toInt()
    fun toMapY(py: Float): Int = (((height - 1 - py) + top) * 50f).toInt()

    class Room(val id: Int, var count: Int = 0, var sx: Long = 0, var sy: Long = 0,
               var minX: Int = 1 shl 30, var minY: Int = 1 shl 30, var maxX: Int = -1, var maxY: Int = -1) {
        val cx: Float get() = if (count > 0) sx.toFloat() / count else 0f
        val cy: Float get() = if (count > 0) sy.toFloat() / count else 0f
        /** Cirka kvadratmeter (felter er 5 x 5 cm). */
        val m2: Float get() = count / 400f
    }

    fun roomAt(x: Float, y: Float): Int? {
        val ix = x.toInt(); val iy = y.toInt()
        if (ix < 0 || iy < 0 || ix >= width || iy >= height) return null
        val v = pix[iy * width + ix].toInt() and 0xFF
        return if (v != 0xFF && (v and 7) == 7) v shr 3 else null
    }

    companion object {
        private fun i16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        private fun i32(b: ByteArray, o: Int) = i16(b, o) or (i16(b, o + 2) shl 16)

        fun parse(raw: ByteArray): RrMap? {
            if (raw.size < 20 || raw[0] != 'r'.code.toByte() || raw[1] != 'r'.code.toByte()) return null
            var pos = i16(raw, 2)
            var left = 0; var top = 0; var w = 0; var h = 0
            var img: ByteArray? = null
            var robotRaw: IntArray? = null
            var chargerRaw: IntArray? = null
            val pathRaw = ArrayList<IntArray>()
            val goRaw = ArrayList<IntArray>(); val mopRaw = ArrayList<IntArray>(); val wallRaw = ArrayList<IntArray>()
            while (pos + 8 <= raw.size) {
                val hl = i16(raw, pos + 2)
                val type = i16(raw, pos)
                val dl = i32(raw, pos + 4)
                if (hl < 8 || dl < 0 || pos + hl + dl > raw.size) break
                val ds = pos + hl
                when (type) {
                    1 -> if (dl >= 8) chargerRaw = intArrayOf(i32(raw, ds), i32(raw, ds + 4), 0)
                    8 -> if (dl >= 8) {
                        var a = 0
                        if (dl > 8) { a = i32(raw, ds + 8); if (a > 0xFF) a = (a and 0xFF) - 256 }
                        robotRaw = intArrayOf(i32(raw, ds), i32(raw, ds + 4), a)
                    }
                    2 -> {
                        top = i32(raw, pos + hl - 16); left = i32(raw, pos + hl - 12)
                        h = i32(raw, pos + hl - 8); w = i32(raw, pos + hl - 4)
                        if (w > 0 && h > 0 && dl >= w * h) img = raw.copyOfRange(ds, ds + w * h)
                    }
                    9, 12 -> {
                        val cnt = i16(raw, pos + 8)
                        for (a in 0 until cnt) {
                            val o = ds + a * 16
                            if (o + 16 > raw.size) break
                            val z = IntArray(8) { i16(raw, o + it * 2) }
                            if (type == 9) goRaw.add(z) else mopRaw.add(z)
                        }
                    }
                    10 -> {
                        val cnt = i16(raw, pos + 8)
                        for (a in 0 until cnt) {
                            val o = ds + a * 8
                            if (o + 8 > raw.size) break
                            wallRaw.add(IntArray(4) { i16(raw, o + it * 2) })
                        }
                    }
                    3 -> {
                        val n = i32(raw, pos + 4)
                        var q = pos + 0x14
                        while (q + 4 <= pos + 0x14 + n && q + 4 <= raw.size) {
                            pathRaw.add(intArrayOf(i16(raw, q), i16(raw, q + 2)))
                            q += 4
                        }
                    }
                }
                pos += hl + dl
            }
            val im = img ?: return null
            // Billedet ligger med nederste række først: vend det
            val pix = ByteArray(w * h)
            for (y in 0 until h) System.arraycopy(im, (h - 1 - y) * w, pix, y * w, w)
            fun toPix(x: Int, y: Int) = floatArrayOf(x / 50f - left, h - 1 - (y / 50f - top))
            val rooms = HashMap<Int, Room>()
            for (y in 0 until h) for (x in 0 until w) {
                val v = pix[y * w + x].toInt() and 0xFF
                if (v != 0xFF && (v and 7) == 7) {
                    val id = v shr 3
                    val r = rooms.getOrPut(id) { Room(id) }
                    r.count++; r.sx += x; r.sy += y
                    if (x < r.minX) r.minX = x; if (x > r.maxX) r.maxX = x
                    if (y < r.minY) r.minY = y; if (y > r.maxY) r.maxY = y
                }
            }
            val rb = robotRaw?.let { toPix(it[0], it[1]) + floatArrayOf(it[2].toFloat()) }
            val ch = chargerRaw?.let { toPix(it[0], it[1]) }
            val pa = pathRaw.map { toPix(it[0], it[1]) }
            fun zone(z: IntArray): FloatArray { val o = FloatArray(8); for (k in 0 until 4) { val t = toPix(z[k * 2], z[k * 2 + 1]); o[k * 2] = t[0]; o[k * 2 + 1] = t[1] }; return o }
            fun wall(z: IntArray): FloatArray { val a = toPix(z[0], z[1]); val b = toPix(z[2], z[3]); return floatArrayOf(a[0], a[1], b[0], b[1]) }
            return RrMap(w, h, pix, rb, ch, pa, rooms, left, top, goRaw.map { zone(it) }, mopRaw.map { zone(it) }, wallRaw.map { wall(it) })
        }
    }
}

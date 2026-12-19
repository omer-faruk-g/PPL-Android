package com.photonpulse.core.skin

/**
 * v7.0 skin editörü belgesi: 64x64 ARGB pikseller (0xAARRGGBB), model (klasik / ince) ve geri al / yinele geçmişi.
 * Araçlar yalnız oyunun okuduğu pikselleri değiştirir; iç katman her zaman opaktır (Minecraft iç katmandaki saydamlığı
 * siyah çizer), saydamlık yalnız dış katmanda kullanılır. Saf Kotlin: Android tarafı Bitmap <-> IntArray çevirir.
 */
class SkinDoc(pixels: IntArray = IntArray(SkinLayout.SIZE * SkinLayout.SIZE), slim: Boolean = false) {
    enum class Tool { PENCIL, ERASER, FILL, PICKER, DARKEN, LIGHTEN }

    init { require(pixels.size == SkinLayout.SIZE * SkinLayout.SIZE) { "64x64 bekleniyor" } }

    private var px = pixels.copyOf()
    var slim: Boolean = slim
        private set

    private val undo = ArrayDeque<Snapshot>()
    private val redo = ArrayDeque<Snapshot>()
    private data class Snapshot(val px: IntArray, val slim: Boolean)

    /** Değişiklik sayacı (arayüz yeniden çizimi için). */
    var revision = 0L
        private set

    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()

    fun pixels(): IntArray = px.copyOf()
    operator fun get(x: Int, y: Int): Int = px[y * SkinLayout.SIZE + x]

    /** Bir dokunuş/sürükleme başında çağrılır: tek geri al adımı = tek fırça darbesi. */
    fun beginStroke() {
        undo.addLast(Snapshot(px.copyOf(), slim))
        while (undo.size > MAX_UNDO) undo.removeFirst()
        redo.clear()
    }

    fun undo(): Boolean {
        val s = undo.removeLastOrNull() ?: return false
        redo.addLast(Snapshot(px.copyOf(), slim))
        px = s.px.copyOf(); slim = s.slim; revision++
        return true
    }

    fun redo(): Boolean {
        val s = redo.removeLastOrNull() ?: return false
        undo.addLast(Snapshot(px.copyOf(), slim))
        px = s.px.copyOf(); slim = s.slim; revision++
        return true
    }

    fun setSlim(v: Boolean) {
        if (v == slim) return
        beginStroke()
        slim = v
        revision++
    }

    /** Tüm belgeyi değiştirir (şablon, içe aktarma); geri alınabilir. */
    fun replace(pixels: IntArray, slim: Boolean) {
        require(pixels.size == px.size)
        beginStroke()
        px = pixels.copyOf(); this.slim = slim; revision++
    }

    /**
     * Aracı (x, y) pikseline uygular. [mirror] açıksa ayna pikseline de uygulanır. Dönen değer: PICKER'da alınan renk,
     * diğerlerinde null. Kullanılmayan piksellerde hiçbir şey olmaz. beginStroke() çağıranın işidir.
     */
    fun apply(tool: Tool, x: Int, y: Int, color: Int, mirror: Boolean = false): Int? {
        if (x !in 0 until SkinLayout.SIZE || y !in 0 until SkinLayout.SIZE) return null
        val t = SkinLayout.locate(x, y, slim) ?: return null
        if (tool == Tool.PICKER) return get(x, y)
        val targets = buildList {
            add(x to y)
            if (mirror) SkinLayout.mirror(x, y, slim)?.let { if (it != (x to y)) add(it) }
        }
        for ((tx, ty) in targets) {
            val overlay = SkinLayout.locate(tx, ty, slim)?.box?.overlay ?: t.box.overlay
            when (tool) {
                Tool.PENCIL -> set(tx, ty, color, overlay)
                Tool.ERASER -> if (overlay) set(tx, ty, 0, true)
                Tool.DARKEN -> set(tx, ty, shade(get(tx, ty), -0.12f), overlay, keepAlpha = true)
                Tool.LIGHTEN -> set(tx, ty, shade(get(tx, ty), 0.12f), overlay, keepAlpha = true)
                Tool.FILL -> fill(tx, ty, color, overlay)
                Tool.PICKER -> Unit
            }
        }
        revision++
        return null
    }

    private fun set(x: Int, y: Int, c: Int, overlay: Boolean, keepAlpha: Boolean = false) {
        val i = y * SkinLayout.SIZE + x
        if (keepAlpha && (px[i] ushr 24) == 0) return  // saydam piksel koyulaşmaz
        px[i] = if (overlay) c else (c or OPAQUE)
    }

    /** Taşma doldurma: aynı yüzün içinde, aynı renkteki komşu pikseller. */
    private fun fill(x: Int, y: Int, c: Int, overlay: Boolean) {
        val t = SkinLayout.locate(x, y, slim) ?: return
        val r = t.box.face(t.face)
        val from = get(x, y)
        val to = if (overlay) c else c or OPAQUE
        if (from == to) return
        val stack = ArrayDeque<Int>()
        stack.addLast(y * SkinLayout.SIZE + x)
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            val cx = i % SkinLayout.SIZE
            val cy = i / SkinLayout.SIZE
            if (!r.contains(cx, cy) || px[i] != from) continue
            px[i] = to
            stack.addLast(i - 1); stack.addLast(i + 1); stack.addLast(i - SkinLayout.SIZE); stack.addLast(i + SkinLayout.SIZE)
        }
    }

    /** İç katmanda saydam piksel bırakmaz (oyunda siyah görünürdü); kaydetmeden önce çağrılır. Düzeltilen sayı. */
    fun sealBaseLayer(fallback: Int = 0xFF000000.toInt()): Int {
        var n = 0
        for (b in SkinLayout.of(slim)) if (!b.overlay) for (f in SkinFace.entries) {
            val r = b.face(f)
            for (yy in r.y until r.y + r.h) for (xx in r.x until r.x + r.w) {
                val i = yy * SkinLayout.SIZE + xx
                if ((px[i] ushr 24) != 0xFF) { px[i] = if ((px[i] ushr 24) == 0) fallback else px[i] or OPAQUE; n++ }
            }
        }
        if (n > 0) revision++
        return n
    }

    companion object {
        const val MAX_UNDO = 60
        const val OPAQUE = 0xFF000000.toInt()

        fun shade(c: Int, amount: Float): Int {
            val a = c ushr 24
            fun ch(v: Int) = (if (amount < 0) v * (1 + amount) else v + (255 - v) * amount).toInt().coerceIn(0, 255)
            return (a shl 24) or (ch((c shr 16) and 255) shl 16) or (ch((c shr 8) and 255) shl 8) or ch(c and 255)
        }

        /**
         * Eski 64x32 skin'i 64x64'e çevirir: üst yarı aynen kopyalanır, sol kol ve sol bacak (eski biçimde yoktu) sağ
         * kol/bacağın aynasından üretilir, alt yarının geri kalanı saydam kalır. Minecraft 1.8+ aynısını yapar.
         */
        fun fromLegacy(src: IntArray): IntArray {
            require(src.size == SkinLayout.SIZE * SkinLayout.LEGACY_H) { "64x32 bekleniyor" }
            val out = IntArray(SkinLayout.SIZE * SkinLayout.SIZE)
            src.copyInto(out)
            for (part in listOf(SkinPart.RIGHT_ARM, SkinPart.RIGHT_LEG)) {
                val b = SkinLayout.box(part, false, false)
                for (f in SkinFace.entries) {
                    val r = b.face(f)
                    for (j in 0 until r.h) for (i in 0 until r.w) {
                        val (mx, my) = SkinLayout.mirror(r.x + i, r.y + j, false) ?: continue
                        out[my * SkinLayout.SIZE + mx] = src[(r.y + j) * SkinLayout.SIZE + r.x + i]
                    }
                }
            }
            return out
        }

        /**
         * İnce model tahmini (ZL2 ile aynı kural): kolların 4. sütunu (ince modelde kullanılmayan) tamamen saydamsa ince.
         */
        fun looksSlim(p: IntArray): Boolean {
            fun clear(xs: IntRange, ys: IntRange) = ys.all { y -> xs.all { x -> (p[y * SkinLayout.SIZE + x] ushr 24) == 0 } }
            return clear(50..51, 16..19) && clear(54..55, 20..31) && clear(42..43, 48..51) && clear(46..47, 52..63)
        }
    }
}

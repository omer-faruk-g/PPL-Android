package com.photonpulse.core.skin

/**
 * v7.0 skin editörü: 64x64 Minecraft skin dokusunun yerleşimi. Her vücut parçası bir "kutu"dur (genişlik w, yükseklik h,
 * derinlik d); kutunun 6 yüzü dokuda standart açılımla durur:
 *
 * ```
 *          [üst w×d][alt w×d]
 * [sağ d×h][ön  w×h][sol d×h][arka w×h]
 * ```
 * Sağ/sol oyuncunun kendi sağı/soludur (karşıdan bakınca sağ kol solda görünür). İnce (slim, "Alex") modelde kollar
 * 3 piksel genişliğindedir. Dış katman (şapka, ceket, kollar, pantolon) iç katmanın aynı açılımla başka yerdeki kopyasıdır.
 * Bu dosya yalnız hesap yapar; Android, ağ ya da dosya kullanmaz.
 */
enum class SkinPart(val key: String) {
    HEAD("head"), BODY("body"), RIGHT_ARM("right_arm"), LEFT_ARM("left_arm"), RIGHT_LEG("right_leg"), LEFT_LEG("left_leg");

    /** Ayna eşi (sağ kol <-> sol kol); baş ve gövde kendinin eşidir. */
    val mirror: SkinPart
        get() = when (this) {
            RIGHT_ARM -> LEFT_ARM
            LEFT_ARM -> RIGHT_ARM
            RIGHT_LEG -> LEFT_LEG
            LEFT_LEG -> RIGHT_LEG
            else -> this
        }
}

enum class SkinFace(val key: String) {
    TOP("top"), BOTTOM("bottom"), RIGHT("right"), FRONT("front"), LEFT("left"), BACK("back");

    val mirror: SkinFace get() = when (this) { RIGHT -> LEFT; LEFT -> RIGHT; else -> this }
}

/** Dokuda dikdörtgen: (x, y) sol üst, w×h piksel. */
data class TexRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun contains(px: Int, py: Int) = px >= x && py >= y && px < x + w && py < y + h
}

/** Bir parçanın bir katmandaki kutusu: dokudaki açılım kökü (u, v) ve boyutları. */
data class SkinBox(val part: SkinPart, val overlay: Boolean, val u: Int, val v: Int, val w: Int, val h: Int, val d: Int) {
    fun face(f: SkinFace): TexRect = when (f) {
        SkinFace.TOP -> TexRect(u + d, v, w, d)
        SkinFace.BOTTOM -> TexRect(u + d + w, v, w, d)
        SkinFace.RIGHT -> TexRect(u, v + d, d, h)
        SkinFace.FRONT -> TexRect(u + d, v + d, w, h)
        SkinFace.LEFT -> TexRect(u + d + w, v + d, d, h)
        SkinFace.BACK -> TexRect(u + d + w + d, v + d, w, h)
    }
}

/** Dokudaki bir pikselin kimliği: hangi parça, hangi katman, hangi yüz, yüz içinde (i, j). */
data class TexelRef(val box: SkinBox, val face: SkinFace, val i: Int, val j: Int)

object SkinLayout {
    const val SIZE = 64
    const val LEGACY_H = 32

    /** İç (overlay=false) ve dış katman kutuları; slim yalnız kolların genişliğini değiştirir. */
    fun boxes(slim: Boolean): List<SkinBox> {
        val aw = if (slim) 3 else 4
        return listOf(
            SkinBox(SkinPart.HEAD, false, 0, 0, 8, 8, 8),
            SkinBox(SkinPart.BODY, false, 16, 16, 8, 12, 4),
            SkinBox(SkinPart.RIGHT_ARM, false, 40, 16, aw, 12, 4),
            SkinBox(SkinPart.LEFT_ARM, false, 32, 48, aw, 12, 4),
            SkinBox(SkinPart.RIGHT_LEG, false, 0, 16, 4, 12, 4),
            SkinBox(SkinPart.LEFT_LEG, false, 16, 48, 4, 12, 4),
            SkinBox(SkinPart.HEAD, true, 32, 0, 8, 8, 8),
            SkinBox(SkinPart.BODY, true, 16, 32, 8, 12, 4),
            SkinBox(SkinPart.RIGHT_ARM, true, 40, 32, aw, 12, 4),
            SkinBox(SkinPart.LEFT_ARM, true, 48, 48, aw, 12, 4),
            SkinBox(SkinPart.RIGHT_LEG, true, 0, 32, 4, 12, 4),
            SkinBox(SkinPart.LEFT_LEG, true, 0, 48, 4, 12, 4),
        )
    }

    private val classic = boxes(false)
    private val slimBoxes = boxes(true)
    fun of(slim: Boolean) = if (slim) slimBoxes else classic

    fun box(part: SkinPart, overlay: Boolean, slim: Boolean): SkinBox = of(slim).first { it.part == part && it.overlay == overlay }

    /** Dokudaki (x, y) pikselinin kimliği; açılımın boş köşelerinde null. */
    fun locate(x: Int, y: Int, slim: Boolean): TexelRef? {
        for (b in of(slim)) for (f in SkinFace.entries) {
            val r = b.face(f)
            if (r.contains(x, y)) return TexelRef(b, f, x - r.x, y - r.y)
        }
        return null
    }

    /** Kullanılan (oyunun okuduğu) piksel mi? */
    fun used(x: Int, y: Int, slim: Boolean) = locate(x, y, slim) != null

    fun texel(box: SkinBox, face: SkinFace, i: Int, j: Int): Pair<Int, Int> {
        val r = box.face(face)
        return (r.x + i) to (r.y + j)
    }

    /**
     * Ayna pikseli: sağ kolu boyarken sol kolun aynı yeri, başta/gövdede soldan sağa simetrik yer. Sağ ve sol yüzler
     * yer değiştirir; her yüzde yatay eksen ters çevrilir. Yükseklik aynı kalır.
     */
    fun mirror(x: Int, y: Int, slim: Boolean): Pair<Int, Int>? {
        val t = locate(x, y, slim) ?: return null
        val mb = box(t.box.part.mirror, t.box.overlay, slim)
        val mf = t.face.mirror
        val r = mb.face(mf)
        return (r.x + (r.w - 1 - t.i)) to (r.y + t.j)
    }
}

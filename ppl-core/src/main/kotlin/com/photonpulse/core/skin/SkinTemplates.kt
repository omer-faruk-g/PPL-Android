package com.photonpulse.core.skin

/**
 * Başlangıç şablonları: kodla çizilen özgün PPL karakterleri (Mojang'ın Steve/Alex dokuları kullanılmaz, dosya gerekmez).
 * Her şablon aynı sade karakter kalıbıdır; yalnız renkler değişir. Kullanıcı buradan başlayıp boyar.
 */
object SkinTemplates {
    data class Template(
        val key: String,
        val skin: Int, val hair: Int, val eyes: Int, val shirt: Int, val accent: Int, val pants: Int, val shoes: Int,
    )

    val all = listOf(
        Template("photon", 0xFFD9A47E.toInt(), 0xFF2B2420.toInt(), 0xFF27C7D9.toInt(), 0xFF1E5F74.toInt(), 0xFF27C7D9.toInt(), 0xFF22303C.toInt(), 0xFF151A1F.toInt()),
        Template("zumrut", 0xFFC68B65.toInt(), 0xFF5A3A22.toInt(), 0xFF2E8B57.toInt(), 0xFF2E7D4F.toInt(), 0xFFB8E0C2.toInt(), 0xFF3B3B3B.toInt(), 0xFF262626.toInt()),
        Template("kor", 0xFFE8BE9C.toInt(), 0xFFB5482A.toInt(), 0xFF3B6EA5.toInt(), 0xFFC2502D.toInt(), 0xFFF2C14E.toInt(), 0xFF2F3A4F.toInt(), 0xFF3A2A20.toInt()),
        Template("gece", 0xFF8D5A3B.toInt(), 0xFF141414.toInt(), 0xFF9B7BEA.toInt(), 0xFF2A2340.toInt(), 0xFF9B7BEA.toInt(), 0xFF1C1C24.toInt(), 0xFF0E0E12.toInt()),
        Template("bos", 0xFFD9A47E.toInt(), 0xFFD9A47E.toInt(), 0xFFFFFFFF.toInt(), 0xFFBDBDBD.toInt(), 0xFFBDBDBD.toInt(), 0xFF9E9E9E.toInt(), 0xFF9E9E9E.toInt()),
    )

    fun byKey(key: String) = all.firstOrNull { it.key == key } ?: all.first()

    fun render(t: Template, slim: Boolean = false): IntArray {
        val px = IntArray(SkinLayout.SIZE * SkinLayout.SIZE)
        fun put(x: Int, y: Int, c: Int) { px[y * SkinLayout.SIZE + x] = c }
        fun face(b: SkinBox, f: SkinFace, color: (i: Int, j: Int, r: TexRect) -> Int) {
            val r = b.face(f)
            for (j in 0 until r.h) for (i in 0 until r.w) put(r.x + i, r.y + j, color(i, j, r))
        }
        // Yüzlere hafif ışık: üst açık, yanlar ve arka koyu (düz renk "plastik" görünmesin).
        fun lit(c: Int, f: SkinFace) = when (f) {
            SkinFace.TOP -> SkinDoc.shade(c, 0.08f)
            SkinFace.BOTTOM -> SkinDoc.shade(c, -0.25f)
            SkinFace.RIGHT, SkinFace.LEFT -> SkinDoc.shade(c, -0.08f)
            SkinFace.BACK -> SkinDoc.shade(c, -0.12f)
            SkinFace.FRONT -> c
        }
        for (b in SkinLayout.of(slim)) {
            if (b.overlay) continue
            for (f in SkinFace.entries) when (b.part) {
                SkinPart.HEAD -> face(b, f) { i, j, r ->
                    when {
                        f == SkinFace.TOP -> lit(t.hair, f)
                        f == SkinFace.BACK -> lit(t.hair, f)
                        f == SkinFace.FRONT && j <= 1 -> t.hair
                        f == SkinFace.FRONT && j == 4 && (i == 1 || i == 6) -> 0xFFFFFFFF.toInt()
                        f == SkinFace.FRONT && j == 4 && (i == 2 || i == 5) -> t.eyes
                        f == SkinFace.FRONT && j == 6 && i in 3..4 -> SkinDoc.shade(t.skin, -0.3f)
                        (f == SkinFace.RIGHT || f == SkinFace.LEFT) && j <= 2 -> lit(t.hair, f)
                        (f == SkinFace.RIGHT || f == SkinFace.LEFT) && (if (f == SkinFace.RIGHT) i <= 2 else i >= r.w - 3) -> lit(t.hair, f)
                        else -> lit(t.skin, f)
                    }
                }
                SkinPart.BODY -> face(b, f) { i, j, r ->
                    when {
                        j >= r.h - 2 && f != SkinFace.TOP && f != SkinFace.BOTTOM -> lit(t.pants, f)  // kemer
                        f == SkinFace.FRONT && j == 0 && i in 2..5 -> lit(t.skin, f)                // yaka
                        f == SkinFace.FRONT && (i == 3 || i == 4) && j in 2..7 -> t.accent         // şerit
                        else -> lit(t.shirt, f)
                    }
                }
                SkinPart.RIGHT_ARM, SkinPart.LEFT_ARM -> face(b, f) { _, j, r ->
                    when {
                        f == SkinFace.BOTTOM || (f != SkinFace.TOP && j >= r.h - 4) -> lit(t.skin, f)
                        f != SkinFace.TOP && j == 4 -> lit(t.accent, f)
                        else -> lit(t.shirt, f)
                    }
                }
                SkinPart.RIGHT_LEG, SkinPart.LEFT_LEG -> face(b, f) { _, j, r ->
                    if (f == SkinFace.BOTTOM || (f != SkinFace.TOP && j >= r.h - 2)) lit(t.shoes, f) else lit(t.pants, f)
                }
            }
        }
        return px
    }
}

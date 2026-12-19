package com.photonpulse.core.skin

import kotlin.math.cos
import kotlin.math.sin

/**
 * Skin editörünün 3B önizlemesi: oyuncu modeli piksel piksel dörtgenlere bölünür, döndürülür (yaw/pitch), dik izdüşümle
 * ekrana yansıtılır ve uzaktan yakına sıralanır (ressam algoritması). Arka yüzler atılır. Aynı liste dokunmayla boyamak
 * için de kullanılır: [pick] parmağın altındaki en öndeki pikselin doku koordinatını verir. Birimler piksel; (0, 0)
 * modelin ortası (göbek hizası), ekran y'si aşağı doğru artar. Saf matematik: çizimi arayüz yapar.
 */
object SkinModel3D {
    /** p: 4 köşe (x0,y0,x1,y1,...), saat yönünde; tx/ty: dokudaki piksel. */
    class Quad(val p: FloatArray, val depth: Float, val argb: Int, val tx: Int, val ty: Int, val overlay: Boolean)

    private class Geo(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float)

    private fun geo(part: SkinPart, slim: Boolean): Geo {
        val aw = if (slim) 3f else 4f
        return when (part) {
            SkinPart.HEAD -> Geo(-4f, 24f, -4f, 4f, 32f, 4f)
            SkinPart.BODY -> Geo(-4f, 12f, -2f, 4f, 24f, 2f)
            SkinPart.RIGHT_ARM -> Geo(-4f - aw, 12f, -2f, -4f, 24f, 2f)
            SkinPart.LEFT_ARM -> Geo(4f, 12f, -2f, 4f + aw, 24f, 2f)
            SkinPart.RIGHT_LEG -> Geo(-4f, 0f, -2f, 0f, 12f, 2f)
            SkinPart.LEFT_LEG -> Geo(0f, 0f, -2f, 4f, 12f, 2f)
        }
    }

    /** Yüzün köşe noktası P, i yönü U, j yönü V ve normali (hepsi model uzayında). */
    private fun frame(f: SkinFace, g: Geo): Array<FloatArray> = when (f) {
        SkinFace.FRONT -> arrayOf(floatArrayOf(g.x0, g.y1, g.z1), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, -1f, 0f), floatArrayOf(0f, 0f, 1f))
        SkinFace.BACK -> arrayOf(floatArrayOf(g.x1, g.y1, g.z0), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, -1f, 0f), floatArrayOf(0f, 0f, -1f))
        SkinFace.RIGHT -> arrayOf(floatArrayOf(g.x0, g.y1, g.z0), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, -1f, 0f), floatArrayOf(-1f, 0f, 0f))
        SkinFace.LEFT -> arrayOf(floatArrayOf(g.x1, g.y1, g.z1), floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, -1f, 0f), floatArrayOf(1f, 0f, 0f))
        SkinFace.TOP -> arrayOf(floatArrayOf(g.x0, g.y1, g.z0), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 1f, 0f))
        SkinFace.BOTTOM -> arrayOf(floatArrayOf(g.x0, g.y0, g.z1), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, -1f, 0f))
    }

    /**
     * Görünen dörtgenler, uzaktan yakına. yaw/pitch radyan (yaw 0 = karşıdan bakış). Tamamen saydam pikseller atlanır.
     * [parts] verilirse yalnız o parçalar çizilir (ör. yalnız baş).
     */
    fun build(
        px: IntArray, slim: Boolean, yaw: Float, pitch: Float,
        base: Boolean = true, overlay: Boolean = true, parts: Set<SkinPart> = SkinPart.entries.toSet(),
    ): List<Quad> {
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
        val out = ArrayList<Quad>(2400)
        val pt = FloatArray(3)
        fun rot(x: Float, y: Float, z: Float) {
            val y0 = y - 16f  // göbek hizası merkez
            val x1 = x * cy + z * sy
            val z1 = -x * sy + z * cy
            pt[0] = x1
            pt[1] = y0 * cp - z1 * sp
            pt[2] = y0 * sp + z1 * cp
        }
        for (b in SkinLayout.of(slim)) {
            if (b.part !in parts || (b.overlay && !overlay) || (!b.overlay && !base)) continue
            val g0 = geo(b.part, slim)
            val inf = if (!b.overlay) 0f else if (b.part == SkinPart.HEAD) 0.5f else 0.25f
            val g = Geo(g0.x0 - inf, g0.y0 - inf, g0.z0 - inf, g0.x1 + inf, g0.y1 + inf, g0.z1 + inf)
            for (f in SkinFace.entries) {
                val (p, u, v, n) = frame(f, g)
                // Arka yüz atma: döndürülmüş normalin z'si
                val nz = run { val nx1 = -n[0] * sy + n[2] * cy; n[1] * sp + nx1 * cp }
                if (nz <= 1e-4f) continue
                val r = b.face(f)
                // Şişirilmiş kutuda bir piksel biraz daha büyük
                val su = (if (u[0] != 0f) g.x1 - g.x0 else if (u[1] != 0f) g.y1 - g.y0 else g.z1 - g.z0) / r.w
                val sv = (if (v[0] != 0f) g.x1 - g.x0 else if (v[1] != 0f) g.y1 - g.y0 else g.z1 - g.z0) / r.h
                for (j in 0 until r.h) for (i in 0 until r.w) {
                    val tx = r.x + i; val ty = r.y + j
                    val c = px[ty * SkinLayout.SIZE + tx]
                    if ((c ushr 24) == 0 && b.overlay) continue
                    val q = FloatArray(8)
                    var depth = 0f
                    for (k in 0 until 4) {
                        val di = if (k == 1 || k == 2) i + 1 else i
                        val dj = if (k >= 2) j + 1 else j
                        rot(p[0] + u[0] * di * su + v[0] * dj * sv, p[1] + u[1] * di * su + v[1] * dj * sv, p[2] + u[2] * di * su + v[2] * dj * sv)
                        q[k * 2] = pt[0]; q[k * 2 + 1] = -pt[1]
                        depth += pt[2]
                    }
                    out += Quad(q, depth / 4f, if (b.overlay) c else c or SkinDoc.OPAQUE, tx, ty, b.overlay)
                }
            }
        }
        out.sortBy { it.depth }
        return out
    }

    /** (x, y) noktasının (model birimi) altındaki en öndeki dörtgenin doku pikseli. */
    fun pick(quads: List<Quad>, x: Float, y: Float): Pair<Int, Int>? {
        for (k in quads.indices.reversed()) {
            val q = quads[k]
            if (inside(q.p, x, y)) return q.tx to q.ty
        }
        return null
    }

    private fun inside(p: FloatArray, x: Float, y: Float): Boolean {
        var pos = false; var neg = false
        for (k in 0 until 4) {
            val ax = p[k * 2]; val ay = p[k * 2 + 1]
            val bx = p[((k + 1) % 4) * 2]; val by = p[((k + 1) % 4) * 2 + 1]
            val cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            if (cross > 0) pos = true else if (cross < 0) neg = true
            if (pos && neg) return false
        }
        return true
    }
}

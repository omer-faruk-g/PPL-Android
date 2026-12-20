package com.photonpulse.core.catalog

/** Kind: same = aynı ekran kartında topluluk medyanı, scaled = başka kartlardan oranla tahmin. */
data class FpsEstimate(val kind: String, val avg: Double, val low1: Double, val n: Int)

/**
 * v7.4 "Senin GPU'nda kaç FPS?" (masaüstü launcher/src/catalog.cpp catalog_fps_estimate ve PPL-Catalog
 * scripts/lib/fps.mjs ile aynı kurallar). Telefonda kendi ölçüm yok (F9 ölçümü PC'de): yalnızca topluluk verisi kullanılır.
 */
object CatalogFpsEstimate {
    private val DROP = setOf("nvidia", "amd", "ati", "intel", "mesa", "apple", "qualcomm", "arm", "corporation", "inc", "tm", "r", "gpu")
    private val PAREN = Regex("""\([^()]*\)""")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    /** "Adreno (TM) 830" -> "adreno 830", "NVIDIA GeForce RTX 3060/PCIe/SSE2" -> "geforce rtx 3060". */
    fun gpuKey(name: String): String {
        val s = name.substringBefore('/').replace(PAREN, " ").lowercase(java.util.Locale.ROOT).replace(NON_ALNUM, " ")
        return s.split(' ').filter { it.isNotEmpty() && it !in DROP }.joinToString(" ").take(40).trim()
    }

    fun software(key: String) = listOf("llvmpipe", "softpipe", "swiftshader", "software").any { key.contains(it) }

    private fun median(v: List<Double>): Double {
        val s = v.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2
    }

    fun estimate(idx: CatalogIndex, e: CatalogEntry, myKey: String): FpsEstimate? {
        if (myKey.length < 3 || software(myKey)) return null
        e.fps.firstOrNull { it.key == myKey }?.let { return FpsEstimate("same", it.avg, it.low1, it.n) }
        val avg = ArrayList<Double>()
        val low = ArrayList<Double>()
        for (g in e.fps) {
            if (g.key == myKey || software(g.key)) continue
            for (p in idx.packs) {
                if (p.id == e.id) continue
                val mine = p.fps.firstOrNull { it.key == myKey }?.avg ?: continue
                val other = p.fps.firstOrNull { it.key == g.key }?.avg ?: continue
                if (other <= 0) continue
                val ratio = mine / other
                avg += g.avg * ratio
                low += g.low1 * ratio
            }
        }
        if (avg.isEmpty()) return null
        return FpsEstimate("scaled", median(avg), median(low), avg.size)
    }
}

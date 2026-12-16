package com.photonpulse.core.version

import com.photonpulse.core.engine.Engine

/**
 * 6.6: Mojang listesindeki TÜM Minecraft sürümleri (en eski alfadan en yeniye). HybridEngine yalnız
 * [Engine.SUPPORTED_MC] sürümlerinde çalışır; diğerleri HybridEngine'siz (Fabric varsa Fabric ile, yoksa saf) açılır.
 */
object McVersions {
    /** release | snapshot | old (beta/alfa). Nisan şakası ve bilinmeyen türler snapshot sayılır. */
    enum class Kind(val id: String) { RELEASE("release"), SNAPSHOT("snapshot"), OLD("old") }

    data class Entry(val id: String, val kind: Kind, val releaseTime: String) {
        val engine: Boolean get() = Engine.supportsMc(id)
    }

    fun kindOf(mojangType: String): Kind = when (mojangType.lowercase()) {
        "release" -> Kind.RELEASE
        "old_beta", "old_alpha", "oldbeta", "oldalpha" -> Kind.OLD
        else -> Kind.SNAPSHOT
    }

    /**
     * Seçiciye giden liste: türe ve aramaya göre süzülür, çıkış zamanına göre sıralanır (oldestFirst: en eski üstte).
     * Aynı kimlik bir kez görünür.
     */
    fun filter(all: List<Entry>, kinds: Set<Kind>, query: String = "", oldestFirst: Boolean = false): List<Entry> {
        val q = query.trim().lowercase()
        val seen = HashSet<String>()
        val out = all.filter { it.kind in kinds && (q.isEmpty() || it.id.lowercase().contains(q)) && seen.add(it.id) }
        val sorted = out.sortedBy { it.releaseTime }
        return if (oldestFirst) sorted else sorted.reversed()
    }

    /**
     * Fabric yalnız 1.14 ve sonrasındaki kararlı sürümlerde (ve bazı snapshot'larda) vardır. Bu yalnız bir ön kestirimdir;
     * kesin karar Fabric meta sunucusunun yanıtıdır.
     */
    fun fabricLikely(id: String, kind: Kind): Boolean =
        kind == Kind.SNAPSHOT || (kind == Kind.RELEASE && compare(id, "1.14") >= 0)

    /** "1.21.11" > "1.21.8", "26.4" > "1.21.11"; sayısal olmayan parçalar 0. */
    fun compare(a: String, b: String): Int {
        val x = a.split('.', '-', ' ')
        val y = b.split('.', '-', ' ')
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrNull(i)?.toIntOrNull() ?: 0
            val q = y.getOrNull(i)?.toIntOrNull() ?: 0
            if (p != q) return p.compareTo(q)
        }
        return 0
    }
}

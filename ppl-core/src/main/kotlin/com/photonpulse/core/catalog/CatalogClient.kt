package com.photonpulse.core.catalog

import com.photonpulse.core.Hashes
import java.io.File

/** Ağ soyutlaması: Android'de OkHttp, testlerde sahte. */
interface CatalogNet {
    /** Gövde ya da hata; hiçbir zaman fırlatmaz. */
    fun get(url: String): HttpResult

    /** [url] adresini [dst] dosyasına indirir; hata metni ya da null. */
    fun download(url: String, dst: File, onBytes: (Long) -> Unit = {}): String?
}

data class HttpResult(val status: Int, val body: String = "", val error: String = "") {
    val ok: Boolean get() = status in 200..299 && error.isEmpty()
    fun describe() = error.ifEmpty { "HTTP $status" }
}

/** Filtre: Android'de varsayılan sıralama "Mobil için" paketleri (mobile, lowend) öne alır. */
data class CatalogFilter(
    val query: String = "",
    val tag: String = "",
    val mc: String = "",
    /** 0 mobil önce + en yeni, 1 en yüksek FPS, 2 en az mod, 3 en yeni */
    val sort: Int = 0,
)

class CatalogClient(private val net: CatalogNet, private val cacheFile: File) {
    companion object {
        fun rawUrl(path: String) = "https://raw.githubusercontent.com/${CatalogLimits.REPO}/main/$path"
        fun cdnUrl(path: String) = "https://cdn.jsdelivr.net/gh/${CatalogLimits.REPO}@main/$path"

        fun filter(idx: CatalogIndex, f: CatalogFilter): List<CatalogEntry> {
            val q = f.query.trim().lowercase()
            return idx.packs.filter { e ->
                (f.tag.isEmpty() || e.tag == f.tag) && (f.mc.isEmpty() || e.mc == f.mc) &&
                    (q.isEmpty() || "${e.name} ${e.author}".lowercase().contains(q))
            }.sortedWith(
                compareBy<CatalogEntry> { it.broken }  // bozuklar sonda
                    .thenBy { if (f.sort == 0) !it.mobileFriendly else false }
                    .thenComparator { a, b ->
                        when (f.sort) {
                            1 -> b.bench.avgFps.compareTo(a.bench.avgFps)
                            2 -> a.mods.compareTo(b.mods)
                            else -> b.updated.compareTo(a.updated)
                        }
                    },
            )
        }

        fun mcList(idx: CatalogIndex): List<String> =
            idx.packs.map { it.mc }.distinct().sortedWith { a, b -> if (CatalogRules.mcNewer(a, b)) -1 else if (CatalogRules.mcNewer(b, a)) 1 else 0 }
    }

    data class IndexResult(val index: CatalogIndex, val fromCache: Boolean)

    /** Önce raw.githubusercontent, olmazsa jsDelivr, ikisi de olmazsa önbellek. Başarılı yanıt önbelleğe yazılır. */
    fun fetchIndex(): IndexResult {
        var netErr = ""
        for (url in listOf(rawUrl("catalog-index.json"), cdnUrl("catalog-index.json"))) {
            val r = net.get(url)
            if (!r.ok) {
                netErr = r.describe()
                continue
            }
            val idx = CatalogParser.parseIndex(r.body)  // biçim hatası: yedek de aynı dosyayı verir
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(r.body)
            return IndexResult(idx, false)
        }
        if (cacheFile.isFile) {
            runCatching { CatalogParser.parseIndex(cacheFile.readText()) }.getOrNull()?.let { return IndexResult(it, true) }
        }
        throw CatalogException("katalog alınamadı ($netErr)")
    }

    data class PackResult(val pack: CatalogPack, val raw: String)

    /** Manifest indirilir; boyutu ve SHA-256'sı index kaydıyla tutmazsa sonraki kaynak denenir. */
    fun fetchPack(e: CatalogEntry): PackResult {
        if (e.manifest != "packs/${e.id}.pplpack.json") throw CatalogException("geçersiz manifest yolu")
        var err = "manifest alınamadı"
        for (url in listOf(rawUrl(e.manifest), cdnUrl(e.manifest))) {
            val r = net.get(url)
            if (!r.ok) {
                err = "manifest alınamadı (${r.describe()})"
                continue
            }
            val bytes = r.body.toByteArray(Charsets.UTF_8)
            if (bytes.size > CatalogLimits.MAX_MANIFEST || Hashes.sha256(bytes) != e.sha256) {
                err = "manifestin SHA-256'sı katalog listesiyle uyuşmuyor"
                continue
            }
            val p = CatalogParser.parsePack(r.body)
            if (p.id != e.id) throw CatalogException("manifest kimliği listeyle uyuşmuyor")
            return PackResult(p, r.body)
        }
        throw CatalogException(err)
    }
}

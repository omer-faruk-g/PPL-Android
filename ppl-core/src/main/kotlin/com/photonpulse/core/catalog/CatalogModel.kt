package com.photonpulse.core.catalog

/**
 * PPL Katalog Pazarı veri modeli (masaüstü `launcher/src/catalog.h` ile aynı alanlar, bkz. docs/catalog-format.md).
 * Güven zinciri: catalog-index.json -> manifest (SHA-256) -> jar (boyut + SHA-1 + SHA-512 + SHA-256, yalnız cdn.modrinth.com).
 */
object CatalogLimits {
    const val REPO = "omer-faruk-g/PPL-Catalog"
    const val MAX_MODS = 150
    const val MAX_MANIFEST = 96 * 1024
    const val MAX_INDEX = 512 * 1024
    const val MAX_MOD_BYTES = 256L * 1024 * 1024
    val TAGS = listOf("pvp", "survival", "smp", "lowend", "mobile")

    /** Android'de öne çıkan etiketler (Mobil için rozeti). */
    val MOBILE_TAGS = setOf("mobile", "lowend")
}

data class CatalogBench(val avgFps: Double = 0.0, val low1Fps: Double = 0.0, val gpu: String = "") {
    val any: Boolean get() = avgFps > 0
}

data class CatalogEntry(
    val id: String,
    val name: String,
    val author: String,
    val tag: String,
    val mc: String,
    val loader: String,
    val mods: Int,
    val manifest: String,
    val sha256: String,
    val bytes: Long,
    val updated: String,
    val bench: CatalogBench = CatalogBench(),
    val broken: Boolean = false,
    /** v7.4 topluluk ölçümleri: ekran kartı başına medyan (PPL-Catalog fps/<paket>.json'dan bot üretir). */
    val fps: List<CatalogFps> = emptyList(),
) {
    val mobileFriendly: Boolean get() = tag in CatalogLimits.MOBILE_TAGS
}

/** key: CatalogFpsEstimate.gpuKey(gpu). n: ölçüm sayısı. */
data class CatalogFps(val gpu: String, val key: String, val avg: Double, val low1: Double, val n: Int)

data class CatalogIndex(val updated: String, val packs: List<CatalogEntry>)

data class CatalogMod(
    val name: String,
    val project: String,
    val version: String,
    val file: String,
    val url: String,
    val size: Long,
    val sha1: String,
    val sha512: String,
    val sha256: String,
)

data class QuickCmd(val key: String, val cmd: String)

data class CatalogPack(
    val id: String,
    val name: String,
    val author: String,
    val description: String,
    val tag: String,
    val mc: String,
    val loader: String,
    val loaderVersion: String,
    val xmxMb: Int,
    val hudFps: Boolean,
    val hudCps: Boolean,
    val hudPing: Boolean,
    val hudZoom: Boolean,
    val zoomKey: String,
    val zoomFactor: Double,
    val quick: List<QuickCmd>,
    val mods: List<CatalogMod>,
    val bench: CatalogBench = CatalogBench(),
)

/** Ayrıştırma ve doğrulama hatası: [message] kullanıcıya gösterilebilir (Türkçe, masaüstüyle aynı metinler). */
class CatalogException(message: String) : Exception(message)

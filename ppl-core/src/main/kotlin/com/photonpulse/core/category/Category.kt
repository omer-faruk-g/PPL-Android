package com.photonpulse.core.category

import java.util.Locale

/** PPL kategorisi = izole oyun dizini olan bir Zalith sürümü (`versions/PPL-<id>/`, version isolation açık). */
data class Category(
    val id: String,
    val name: String,
    /** pvp | survival | smp | custom */
    val kind: String,
    /** Bağlı Zalith sürüm klasörü adı; boşsa kategori henüz hazırlanmadı. */
    val versionName: String = "",
    /** HybridEngine bu kategoride açık mı (yeni kategoride varsayılan açık). */
    val engine: Boolean = true,
    /** 7.1: HybridEngine Uzak Ufuk (uzak arazi hafif ağla, gerçek görüş mesafesi 6). Eski kayıtlarda yok = kapalı. */
    val horizon: Boolean = false,
    /** Önceki açılış motor yüzünden çöktüyse true: oyuna ppl.safeMode=true geçer. */
    val safeMode: Boolean = false,
    val catalogId: String = "",
    val catalogSha256: String = "",
    val createdAt: Long = 0,
) {
    val ready: Boolean get() = versionName.isNotEmpty()

    companion object {
        const val MAX = 32
        val KINDS = listOf("pvp", "survival", "smp", "custom")

        /** Ad -> kimlik: küçük harf, Türkçe harfler sadeleşir, [a-z0-9-], 1-24. */
        fun slug(name: String): String {
            val map = mapOf('ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u', 'İ' to 'i')
            val s = name.trim().lowercase(Locale.ROOT).map { map[it] ?: it }
                .map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("")
                .replace(Regex("-+"), "-").trim('-')
            return s.take(24).trim('-').ifEmpty { "kategori" }
        }

        fun validName(n: String) = n.isNotBlank() && n.trim().length <= 32 && n.none { it.code < 0x20 || it.code == 0x7f }

        /** Zalith sürüm klasörü adı. */
        fun versionFolder(id: String) = "PPL-$id"
    }
}

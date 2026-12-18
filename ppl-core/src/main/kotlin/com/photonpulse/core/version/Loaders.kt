package com.photonpulse.core.version

/**
 * 6.9: kategori hazırlanırken seçilebilen mod yükleyicileri. Forge ve NeoForge, Zalith Launcher 2'nin kendi kurucusuyla
 * kurulur (masaüstü PPL ile aynı sınırlar). HybridEngine yalnız Fabric modudur: Forge/NeoForge kategorisinde kapalı kalır.
 */
object Loaders {
    const val FABRIC = "fabric"
    const val FORGE = "forge"
    const val NEOFORGE = "neoforge"

    /** Forge: kararlı 1.12.2 ve sonrası (daha eskisi Android'deki Java/LWJGL ile güvenilmez). */
    fun forgePossible(mc: String): Boolean = isRelease(mc) && McVersions.compare(mc, "1.12.2") >= 0

    /** NeoForge: 1.20.1 (eski "forge" paketli) ve sonrası. */
    fun neoforgePossible(mc: String): Boolean = isRelease(mc) && McVersions.compare(mc, "1.20.1") >= 0

    /** Seçiciye gösterilecek yükleyiciler (Fabric her zaman ilk). */
    fun choices(mc: String): List<String> = buildList {
        add(FABRIC)
        if (forgePossible(mc)) add(FORGE)
        if (neoforgePossible(mc)) add(NEOFORGE)
    }

    /** Sürüm değişince seçili yükleyici geçersizleşirse Fabric'e döner. */
    fun normalize(mc: String, loader: String): String = if (loader in choices(mc)) loader else FABRIC

    private fun isRelease(mc: String) = mc.isNotEmpty() && mc.all { it.isDigit() || it == '.' } && mc.count { it == '.' } in 1..2
}

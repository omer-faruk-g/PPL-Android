package com.photonpulse.core

import com.photonpulse.core.catalog.CatalogFpsEstimate
import com.photonpulse.core.catalog.CatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogFpsTest {
    // PPL-Catalog scripts/test/catalog.test.mjs ve masaüstü catalog_test.cpp ile aynı örnekler.
    @Test fun gpuKeys() {
        val keys = listOf(
            "NVIDIA GeForce RTX 3060/PCIe/SSE2" to "geforce rtx 3060",
            "NVIDIA GeForce RTX 3060" to "geforce rtx 3060",
            "NVIDIA GeForce RTX 3060 Laptop GPU/PCIe/SSE2" to "geforce rtx 3060 laptop",
            "AMD Radeon RX 6600 (radeonsi, navi23, LLVM 15.0.7, DRM 3.49, 6.1.0)" to "radeon rx 6600",
            "Radeon RX 580 Series" to "radeon rx 580 series",
            "Mesa Intel(R) UHD Graphics 620 (KBL GT2)" to "uhd graphics 620",
            "Intel(R) UHD Graphics 620" to "uhd graphics 620",
            "Adreno (TM) 830" to "adreno 830",
            "Mali-G715" to "mali g715",
            "" to "",
        )
        for ((name, key) in keys) assertEquals(name, key, CatalogFpsEstimate.gpuKey(name))
        assertTrue(CatalogFpsEstimate.software(CatalogFpsEstimate.gpuKey("llvmpipe (LLVM 15.0.7, 256 bits)")))
    }

    @Test fun estimate() {
        val sha = "a".repeat(64)
        fun pack(id: String, fps: String) = """{"id":"$id","name":"$id","tag":"mobile","mc":"1.21.8","mods":3,"manifest":"packs/$id.pplpack.json",
            "sha256":"$sha","bytes":900,"fps":[$fps]}"""
        val body = """{"format":"ppl-catalog/1","updated":"x","packs":[
            ${pack("paket-a", """{"gpu":"Adreno (TM) 830","avg":90,"low1":40,"n":5},{"gpu":"Mali-G715","avg":60,"low1":30,"n":2},{"gpu":"","avg":1,"low1":1,"n":1}""")},
            ${pack("paket-b", """{"gpu":"Mali-G715","avg":40,"low1":20,"n":3},{"gpu":"Adreno (TM) 740","avg":50,"low1":25,"n":3}""")}]}"""
        val idx = CatalogParser.parseIndex(body)
        val a = idx.packs[0]
        assertEquals(2, a.fps.size)
        val same = CatalogFpsEstimate.estimate(idx, a, "adreno 830")!!
        assertEquals("same", same.kind)
        assertEquals(90.0, same.avg, 0.01)
        // Adreno 740 B'de 50, Mali B'de 40 -> 740 = 1.25x Mali; Mali A'da 60 -> tahmin 75.
        val scaled = CatalogFpsEstimate.estimate(idx, a, "adreno 740")!!
        assertEquals("scaled", scaled.kind)
        assertEquals(75.0, scaled.avg, 0.01)
        assertNull(CatalogFpsEstimate.estimate(idx, a, "mali g57"))
        assertNull(CatalogFpsEstimate.estimate(idx, a, "llvmpipe"))
    }
}

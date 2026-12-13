package com.photonpulse.core

import com.photonpulse.core.catalog.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CatalogTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun res(name: String) = javaClass.getResource("/catalog/$name")!!.readText()
    private val packRaw get() = res("ppl-test-paketi-omer-faruk-g.pplpack.json")
    private val indexRaw get() = res("catalog-index.json")

    private class FakeNet(val pages: Map<String, HttpResult>, val files: Map<String, ByteArray> = emptyMap()) : CatalogNet {
        val asked = ArrayList<String>()
        override fun get(url: String): HttpResult { asked += url; return pages[url] ?: HttpResult(404) }
        override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? {
            asked += url
            val b = files[url] ?: return "HTTP 404"
            dst.writeBytes(b); onBytes(b.size.toLong()); return null
        }
    }

    @Test fun realCatalogIndexParses() {
        val idx = CatalogParser.parseIndex(indexRaw)
        assertEquals(1, idx.packs.size)
        val e = idx.packs[0]
        assertEquals("ppl-test-paketi-omer-faruk-g", e.id)
        assertTrue("lowend Android'de öne çıkar", e.mobileFriendly)
        assertEquals(e.sha256, Hashes.sha256(packRaw.toByteArray()))
    }

    @Test fun realManifestParses() {
        val p = CatalogParser.parsePack(packRaw)
        assertEquals("1.21.8", p.mc); assertEquals(2048, p.xmxMb); assertEquals(1, p.mods.size)
        assertEquals("sodium-fabric-0.7.3+mc1.21.8.jar", p.mods[0].file)
    }

    @Test fun invalidIndexEntriesAreSkipped() {
        val good = """{"id":"abc","name":"A","author":"x","tag":"pvp","mc":"1.21.8","loader":"fabric","mods":3,"manifest":"packs/abc.pplpack.json","sha256":"${"a".repeat(64)}","bytes":10}"""
        val bad = listOf(
            good.replace("\"abc\"", "\"-abc\"").replace("packs/abc", "packs/-abc"),
            good.replace("\"pvp\"", "\"pc\""),
            good.replace("packs/abc", "packs/zzz"),
            good.replace("a".repeat(64), "a".repeat(63)),
            good.replace("\"mods\":3", "\"mods\":0"),
            good.replace("\"bytes\":10", "\"bytes\":999999"),
            good, // aynı kimlik ikinci kez
        )
        val idx = CatalogParser.parseIndex("""{"format":"ppl-catalog/1","packs":[$good,${bad.joinToString(",")}]}""")
        assertEquals(1, idx.packs.size)
        assertThrows(CatalogException::class.java) { CatalogParser.parseIndex("""{"format":"ppl-catalog/2","packs":[]}""") }
        assertThrows(CatalogException::class.java) { CatalogParser.parseIndex("not json") }
    }

    private fun mutate(from: String, to: String) = packRaw.replace(from, to).also { assertNotEquals(packRaw, it) }

    @Test fun manifestRulesRejectUnsafeContent() {
        val cases = mapOf(
            "http başka alan adı" to mutate("https://cdn.modrinth.com/data/", "https://evil.example/data/"),
            "http" to mutate("https://cdn.modrinth.com", "http://cdn.modrinth.com"),
            "yanlış proje" to mutate("data/AANobbMI/", "data/AANobbMX/"),
            "dosya adı uyuşmazlığı" to mutate("sodium-fabric-0.7.3%2Bmc1.21.8.jar", "sodium-fabric-0.7.4%2Bmc1.21.8.jar"),
            "yol geçişi" to mutate("\"file\": \"sodium-fabric-0.7.3+mc1.21.8.jar\"", "\"file\": \"..sodium.jar\""),
            "kısa sha512" to mutate("2c7fe998cd7d20c6", "2c7fe998cd7d20c"),
            "büyük harf olmayan hex" to mutate("388323a88c22", "388323a88c2g"),
            "boyut 0" to mutate("\"size\": 1621285", "\"size\": 0"),
            "ram sınırı" to mutate("\"xmxMb\": 2048", "\"xmxMb\": 512"),
            "zoom tuşu" to mutate("\"zoomKey\": \"C\"", "\"zoomKey\": \"F13\""),
            "zoom çarpanı" to mutate("\"zoomFactor\": 4.00", "\"zoomFactor\": 99"),
            "etiket" to mutate("\"tag\": \"lowend\"", "\"tag\": \"phone\""),
            "yükleyici" to mutate("\"loader\": \"fabric\"", "\"loader\": \"forge\""),
            "biçim" to mutate("ppl-pack/1", "ppl-pack/9"),
            "hybridengine yasak" to mutate("sodium-fabric-0.7.3+mc1.21.8.jar\", \"url\": \"https://cdn.modrinth.com/data/AANobbMI/versions/7pwil2dy/sodium-fabric-0.7.3%2Bmc1.21.8.jar",
                "hybridengine-6.0.0.jar\", \"url\": \"https://cdn.modrinth.com/data/AANobbMI/versions/7pwil2dy/hybridengine-6.0.0.jar"),
        )
        for ((why, body) in cases) {
            assertThrows(why, CatalogException::class.java) { CatalogParser.parsePack(body) }
        }
    }

    @Test fun rulesMatchDesktop() {
        assertTrue(CatalogRules.validId("abc-def")); assertFalse(CatalogRules.validId("ab")); assertFalse(CatalogRules.validId("Abc"))
        assertTrue(CatalogRules.validZoomKey("F12")); assertFalse(CatalogRules.validZoomKey("F01")); assertTrue(CatalogRules.validZoomKey("MOUSE4"))
        assertTrue(CatalogRules.validQuickCmd("/spawn")); assertFalse(CatalogRules.validQuickCmd("/ x")); assertFalse(CatalogRules.validQuickCmd("spawn"))
        assertTrue(CatalogRules.mcNewer("1.21.11", "1.21.8")); assertTrue(CatalogRules.mcNewer("26.4", "1.21.11")); assertFalse(CatalogRules.mcNewer("1.21.4", "1.21.4"))
        assertEquals("a b", CatalogRules.oneLine("  a\nb  ", 40)); assertEquals("ççç", CatalogRules.oneLine("çççç", 7))
        assertNull(CatalogRules.pctDecode("%zz")); assertEquals("a+b", CatalogRules.pctDecode("a%2Bb"))
    }

    @Test fun filterPutsMobilePacksFirst() {
        fun e(id: String, tag: String, updated: String, broken: Boolean = false) =
            CatalogEntry(id, id, "x", tag, "1.21.8", "fabric", 3, "packs/$id.pplpack.json", "a".repeat(64), 10, updated, broken = broken)
        val idx = CatalogIndex("", listOf(e("pvp-new", "pvp", "2026-12-12"), e("mob-old", "mobile", "2026-01-01"),
            e("low-mid", "lowend", "2026-06-01"), e("broken-mob", "mobile", "2026-12-13", broken = true)))
        assertEquals(listOf("low-mid", "mob-old", "pvp-new", "broken-mob"), CatalogClient.filter(idx, CatalogFilter()).map { it.id })
        assertEquals(listOf("pvp-new", "low-mid", "mob-old", "broken-mob"), CatalogClient.filter(idx, CatalogFilter(sort = 3)).map { it.id })
        assertEquals(listOf("mob-old", "broken-mob"), CatalogClient.filter(idx, CatalogFilter(tag = "mobile")).map { it.id })
        assertEquals(listOf("pvp-new"), CatalogClient.filter(idx, CatalogFilter(query = "PVP")).map { it.id })
    }

    @Test fun indexFallsBackToJsDelivrThenCache() {
        val cache = File(tmp.root, "cache/index.json")
        val raw = CatalogClient.rawUrl("catalog-index.json")
        val cdn = CatalogClient.cdnUrl("catalog-index.json")
        val r1 = CatalogClient(FakeNet(mapOf(raw to HttpResult(503), cdn to HttpResult(200, indexRaw))), cache).fetchIndex()
        assertFalse(r1.fromCache); assertTrue(cache.isFile)
        val r2 = CatalogClient(FakeNet(emptyMap()), cache).fetchIndex()
        assertTrue(r2.fromCache); assertEquals(1, r2.index.packs.size)
        cache.delete()
        assertThrows(CatalogException::class.java) { CatalogClient(FakeNet(emptyMap()), cache).fetchIndex() }
    }

    @Test fun packHashMismatchTriesNextSourceThenFails() {
        val e = CatalogParser.parseIndex(indexRaw).packs[0]
        val raw = CatalogClient.rawUrl(e.manifest)
        val cdn = CatalogClient.cdnUrl(e.manifest)
        val stale = packRaw.replace("Katalog", "Eski")
        val ok = CatalogClient(FakeNet(mapOf(raw to HttpResult(200, stale), cdn to HttpResult(200, packRaw))), File(tmp.root, "c")).fetchPack(e)
        assertEquals(e.id, ok.pack.id)
        val ex = assertThrows(CatalogException::class.java) {
            CatalogClient(FakeNet(mapOf(raw to HttpResult(200, stale), cdn to HttpResult(200, stale))), File(tmp.root, "c")).fetchPack(e)
        }
        assertTrue(ex.message!!.contains("SHA-256"))
    }

    private fun packFor(bytes: ByteArray, file: String = "demo-mod-1.0.jar"): CatalogPack {
        val d = run { val f = tmp.newFile(); f.writeBytes(bytes); Hashes.file(f) }
        val mod = CatalogMod("Demo", "AAAAAAAA", "BBBBBBBB", file, "https://cdn.modrinth.com/data/AAAAAAAA/versions/BBBBBBBB/$file",
            bytes.size.toLong(), d.sha1, d.sha512, d.sha256)
        return CatalogParser.parsePack(packRaw).copy(mods = listOf(mod))
    }

    @Test fun installerVerifiesAllHashesAndReuses() {
        val bytes = ByteArray(5000) { (it * 7).toByte() }
        val pack = packFor(bytes)
        val mods = tmp.newFolder("mods")
        val net = FakeNet(emptyMap(), mapOf(pack.mods[0].url to bytes))
        val r = CatalogInstaller(net).install(pack, mods)
        assertEquals(1, r.downloaded); assertEquals(listOf(pack.mods[0].sha256), r.sha256s)
        assertArrayEquals(bytes, File(mods, pack.mods[0].file).readBytes())
        assertFalse(File(mods, ".ppl_dl").exists())
        val again = CatalogInstaller(net).install(pack, mods)
        assertEquals(0, again.downloaded); assertEquals(1, again.reused)
    }

    @Test fun installerRejectsTamperedJar() {
        val bytes = ByteArray(4096) { 1 }
        val pack = packFor(bytes)
        val evil = bytes.copyOf().also { it[100] = 2 }
        val mods = tmp.newFolder("mods2")
        val ex = assertThrows(CatalogException::class.java) {
            CatalogInstaller(FakeNet(emptyMap(), mapOf(pack.mods[0].url to evil))).install(pack, mods)
        }
        assertTrue(ex.message!!.contains("özet"))
        assertFalse(File(mods, pack.mods[0].file).exists())
        val short = CatalogInstaller(FakeNet(emptyMap(), mapOf(pack.mods[0].url to bytes.copyOf(10))))
        assertTrue(assertThrows(CatalogException::class.java) { short.install(pack, mods) }.message!!.contains("boyut"))
    }

    @Test fun installerRefusesForeignHost() {
        val pack = packFor(ByteArray(10)).let { p -> p.copy(mods = p.mods.map { it.copy(url = "https://evil.example/x.jar") }) }
        assertThrows(CatalogException::class.java) { CatalogInstaller(FakeNet(emptyMap())).install(pack, tmp.newFolder()) }
    }
}

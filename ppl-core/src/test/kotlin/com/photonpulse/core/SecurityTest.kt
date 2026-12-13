package com.photonpulse.core

import com.photonpulse.core.catalog.*
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

/** v6.2 negatif güvenlik testleri: kötü dosya adı, zararlı kısa komut, sahte özet, kötü yönlendirme, dev gövde, jeton sızıntısı. */
class SecurityTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun badFileNamesRejected() {
        for (f in listOf("CON.jar", "nul.jar", "com1.jar", "../a.jar", "a/b.jar", "a\\b.jar", ".x.jar", "a.jar.", "a.exe", "a..b.jar"))
            assertFalse(f, CatalogRules.validFile(f))
        assertTrue(CatalogRules.validFile("sodium-fabric-0.7.3+mc1.21.8.jar"))
        assertTrue(Security.safeName("console.jar"))
    }

    @Test fun badUrlsRejected() {
        fun mod(url: String) = CatalogMod("a", "AANobbMI", "Ab12Cd34", "a.jar", url, 1, "", "", "")
        for (u in listOf("http://cdn.modrinth.com/data/AANobbMI/versions/Ab12Cd34/a.jar",
            "https://cdn.modrinth.com.evil.com/data/AANobbMI/versions/Ab12Cd34/a.jar",
            "https://cdn.modrinth.com@evil.com/data/AANobbMI/versions/Ab12Cd34/a.jar",
            "https://cdn.modrinth.com/data/AANobbMI/versions/Ab12Cd34/%2e%2e%2fa.jar"))
            assertNotNull(u, CatalogRules.unsafeUrl(mod(u)))
        assertNull(Security.checkUrl(null, "https://cdn.modrinth.com/x", "modrinth.com"))
        for (u in listOf("https://evil.com/x", "https://modrinth.com.evil.com/x", "https://evilmodrinth.com/x", "https://a@cdn.modrinth.com/x"))
            assertNotNull(u, Security.checkUrl(null, u, "modrinth.com"))
        assertNotNull(Security.checkUrl(null, "http://example.com/x"))
        assertNull(Security.checkUrl(null, "http://127.0.0.1:8080/x"))
        assertNotNull(Security.checkUrl("https://a.com/", "http://192.168.1.1/x"))
        assertNotNull(Security.checkUrl(null, "https://a.com/x\r\nX: 1"))
        assertNull(Security.resolveLocation("https://a.com/x", "file:///etc/passwd"))
        assertEquals("https://a.com/y/z", Security.resolveLocation("https://a.com/x/b", "/y/z"))
    }

    @Test fun harmfulQuickCommandsRejected() {
        for (c in listOf("/op x", "/minecraft:op x", "/pay x 1000", "/execute run op x", "/lp user x permission set *", "/give @s tnt", "/stop", "/msg x §k"))
            assertNotNull(c, Security.unsafePackCommand(c))
        for (c in listOf("/spawn", "/hub", "/home ev")) assertNull(c, Security.unsafePackCommand(c))
        val raw = javaClass.getResource("/catalog/ppl-test-paketi-omer-faruk-g.pplpack.json")!!.readText()
        val bad = raw.replace("\"quick\": []", "\"quick\": [{\"key\": \"F6\", \"cmd\": \"/op saldirgan\"}]")
        assertNotEquals(raw, bad)
        val e = assertThrows(CatalogException::class.java) { CatalogParser.parsePack(bad) }
        assertTrue(e.message, e.message!!.contains("güvensiz"))
        CatalogParser.parsePack(raw.replace("\"quick\": []", "\"quick\": [{\"key\": \"F6\", \"cmd\": \"/spawn\"}]"))
    }

    @Test fun fakeHashAndSymlinkRejected() {
        val body = "gercek".toByteArray()
        val d = Hashes.file(tmp.newFile("ref.jar").apply { writeBytes(body) })
        val m = CatalogMod("a", "AANobbMI", "Ab12Cd34", "a.jar", "https://cdn.modrinth.com/data/AANobbMI/versions/Ab12Cd34/a.jar",
            body.size.toLong(), d.sha1, d.sha512, d.sha256)
        val pack = CatalogParser.parsePack(javaClass.getResource("/catalog/ppl-test-paketi-omer-faruk-g.pplpack.json")!!.readText()).copy(mods = listOf(m))
        val fake = object : CatalogNet {
            override fun get(url: String) = HttpResult(404)
            override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? { dst.writeText("GERCEK"); return null }  // aynı boyut, farklı özet
        }
        val mods = tmp.newFolder("mods")
        assertTrue(assertThrows(CatalogException::class.java) { CatalogInstaller(fake).install(pack, mods) }.message!!.contains("özet"))
        assertFalse(File(mods, "a.jar").exists())
        val outside = tmp.newFile("kurban.txt").apply { writeText("dokunma") }
        Files.createSymbolicLink(File(mods, "a.jar").toPath(), outside.toPath())
        val honest = object : CatalogNet {
            override fun get(url: String) = HttpResult(404)
            override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? { dst.writeBytes(body); return null }
        }
        assertTrue(assertThrows(CatalogException::class.java) { CatalogInstaller(honest).install(pack, mods) }.message!!.contains("dışında"))
        assertEquals("dokunma", outside.readText())
    }

    @Test fun redirectsAndBodyLimits() {
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun route(path: String, code: Int, body: ByteArray = ByteArray(0), location: String? = null) = srv.createContext(path) { ex ->
            location?.let { ex.responseHeaders.add("Location", it) }
            ex.sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong())
            if (body.isNotEmpty()) ex.responseBody.use { it.write(body) } else ex.close()
        }
        route("/ok", 200, "merhaba".toByteArray())
        route("/dis", 302, location = "http://example.com/evil")
        route("/dongu", 302, location = "/dongu")
        route("/dosyaya", 302, location = "file:///etc/passwd")
        route("/buyuk", 200, ByteArray(4096))
        route("/ic", 302, location = "/ok")
        srv.start()
        try {
            val base = "http://127.0.0.1:${srv.address.port}"
            val net = HttpNet("test", downloadHost = "modrinth.com", maxBody = 1024)
            assertEquals("merhaba", net.get("$base/ok").body)
            assertEquals("merhaba", net.get("$base/ic").body)
            assertFalse(net.get("$base/dis").ok)
            assertTrue(net.get("$base/dongu").error.contains("yönlendirme"))
            assertFalse(net.get("$base/dosyaya").ok)
            assertTrue(net.get("$base/buyuk").error.contains("büyük"))
            val dst = File(tmp.root, "x.jar")
            assertNotNull(net.download("$base/ok", dst))  // indirme sabit alan (modrinth.com) dışında: reddedilir
            assertFalse(dst.exists())
            val local = HttpNet("test", downloadHost = "127.0.0.1")
            assertNull(local.download("$base/ic", dst))
            assertEquals("merhaba", dst.readText())
        } finally {
            srv.stop(0)
        }
    }

    @Test fun secretsRedacted() {
        val inp = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc\n--accessToken GIZLI123 --uuid 1\n" +
            "{\"access_token\":\"AT-999\",\"refresh_token\": \"RT-888\",\"secretHash\":\"acik\"}\n" +
            "grant_type=refresh_token&refresh_token=M.R3_BAY.abc&client_id=1"
        val out = Security.redact(inp)
        for (s in listOf("GIZLI123", "AT-999", "RT-888", "M.R3_BAY", "eyJzdWIiOiIxIn0")) assertFalse(s, out.contains(s))
        assertTrue(out.contains("\"secretHash\":\"acik\"") && out.contains("client_id=1") && out.contains("--uuid 1"))
    }
}

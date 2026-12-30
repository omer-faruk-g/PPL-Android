package com.photonpulse.core

import com.photonpulse.core.handoff.HandoffAuth
import com.photonpulse.core.handoff.HandoffClient
import com.photonpulse.core.handoff.HandoffException
import com.photonpulse.core.handoff.HandoffOffer
import com.photonpulse.core.handoff.HandoffUrl
import com.photonpulse.core.handoff.WorldZip
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** v7.7 Dünya Devri: QR ayrıştırma (masaüstüyle aynı kurallar), zip biçimi, içe aktarma ve PC sunucusu taklidiyle aktarım. */
class HandoffTest {
    private val token = "ABCDEFGHJKLMNPQRSTUVWXYZ23"

    private fun world(saves: File, name: String, marker: String): File {
        val w = File(saves, name)
        File(w, "region").mkdirs()
        File(w, "level.dat").writeText("level-$marker")
        File(w, "region/r.0.0.mca").writeText("x".repeat(50_000) + marker)
        File(w, "session.lock").writeText("kilit")
        return w
    }

    @Test fun qrParsesLikeDesktop() {
        val url = "ppl://devir?m=send&h=192.168.1.5&p=47123&t=$token&s=2&v=1.21.7&n=Benim%20D%C3%BCnyam%20%26%20co"
        val o = HandoffUrl.parse(url)!!
        assertEquals("send", o.mode); assertEquals("192.168.1.5", o.host); assertEquals(47123, o.port)
        assertEquals("Benim Dünyam & co", o.name); assertEquals("1.21.7", o.version)
        assertEquals(o, HandoffUrl.parse(HandoffUrl.build(o)))
        // s yok: eski PC. Kod gönderilmeden, anlaşılır hatayla durulur.
        val old = HandoffUrl.parse("ppl://devir?m=send&h=127.0.0.1&p=47123&t=$token")!!
        assertEquals(1, old.proto)
        try { HandoffClient.info(old); fail() } catch (e: HandoffException) { assertTrue(e.message!!.contains("eski")) }
        assertNull(HandoffUrl.parse("ppl://devir?m=send&h=8.8.8.8&p=47123&t=$token"))  // internet adresi
        assertNull(HandoffUrl.parse("ppl://devir?m=send&h=192.168.1.5&p=80&t=$token"))
        assertNull(HandoffUrl.parse("ppl://devir?m=hack&h=192.168.1.5&p=47123&t=$token"))
        assertNull(HandoffUrl.parse("ppl://devir?m=send&h=192.168.1.5&p=47123&t=kisa"))
        assertNull(HandoffUrl.parse("ppl://devir?m=send&h=192.168.1.5&p=47123&t=${token.dropLast(1)}0"))  // 0 alfabede yok
        assertNull(HandoffUrl.parse("https://evil/?m=send"))
        assertTrue(HandoffUrl.isPrivateIpv4("10.0.0.2") && HandoffUrl.isPrivateIpv4("172.20.1.1") && !HandoffUrl.isPrivateIpv4("172.32.0.1"))
        val m = HandoffUrl.manual("receive", " 192.168.0.10:50000 ", "abcd-efgh-jklm npqr-stuv-wxyz-23")
        assertEquals(HandoffOffer("receive", "192.168.0.10", 50000, token), m)
        assertNull(HandoffUrl.manual("send", "evil.com:50000", token))
    }

    /** Masaüstü handoff_test ile ortak vektörler. */
    @Test fun signaturesMatchDesktop() {
        val n = "0".repeat(31) + "1"
        assertEquals("1c69aac10c9a991fc63a4bf1254709cf30a45d0266a21ff0f50e96ff8a3a10e3",
            HandoffAuth.request(token, "PUT", "/ppl/devir/world.zip", n, "a".repeat(64), 123))
        assertEquals("94833a31708083ea22052b247d96fa21d278854351a4675efedd6be054b40999",
            HandoffAuth.response(token, 200, "/ppl/devir/info", n, "b".repeat(64)))
    }

    @Test fun zipRoundTripAndImportReplacesWithBackup() {
        val root = Files.createTempDirectory("ppl-devir").toFile()
        val phone = File(root, "phone/saves"); val pc = File(root, "pc/saves")
        world(phone, "Survival1", "telefon-yeni")
        world(pc, "Survival1", "pc-eski")
        val z = File(root, "w.zip")
        WorldZip.zip(File(phone, "Survival1"), z)
        java.util.zip.ZipFile(z).use { zf ->
            val names = zf.entries().toList().map { it.name }
            assertTrue(names.contains("Survival1/level.dat") && names.none { it.endsWith("session.lock") })
            assertTrue(zf.entries().toList().all { it.method == ZipEntry.STORED })
        }
        val r = WorldZip.import(z, pc, File(root, "backups"), File(root, "trash"))
        assertEquals("Survival1", r.folder)
        assertEquals("level-telefon-yeni", File(pc, "Survival1/level.dat").readText())
        assertNotNull(r.backup); assertTrue(r.backup!!.isFile)
        assertEquals(1, File(root, "trash").listFiles()!!.size)
        assertFalse(File(pc, "Survival1 (2)").exists())
        // yeni dünya: olduğu gibi eklenir
        world(phone, "Yaratici", "y")
        WorldZip.zip(File(phone, "Yaratici"), z)
        assertEquals(WorldZip.Imported("Yaratici", null), WorldZip.import(z, pc, File(root, "backups"), File(root, "trash")))
        root.deleteRecursively()
    }

    @Test fun zipSlipRejected() {
        val root = Files.createTempDirectory("ppl-devir").toFile()
        for (bad in listOf("w/../../evil.txt", "/abs/level.dat", "w\\..\\x")) {
            val z = File(root, "bad.zip")
            ZipOutputStream(z.outputStream()).use { o ->
                o.putNextEntry(ZipEntry("w/level.dat")); o.write(1); o.closeEntry()
                o.putNextEntry(ZipEntry(bad)); o.write(2); o.closeEntry()
            }
            try { WorldZip.unzip(z, File(root, "saves")); fail("kabul edildi: $bad") } catch (_: HandoffException) {}
        }
        assertFalse(File(root, "evil.txt").exists())
        root.deleteRecursively()
    }

    /** PC sunucusunun davranışını taklit eden küçük sunucu (gerçek C++ sunucusuyla ayrıca elle denendi). */
    @Test fun downloadAndUploadAgainstFakePc() {
        val root = Files.createTempDirectory("ppl-devir").toFile()
        world(root, "W", "pc")
        val zip = File(root, "w.zip"); WorldZip.zip(File(root, "W"), zip)
        val sha = HandoffClient.sha256(zip)
        var uploaded: ByteArray? = null
        var tamper = false          // araya giren: imzayı bozmadan içeriği değiştirir
        var tokenSeen = false       // kod ağa yazılmamalı
        fun shaOf(b: ByteArray) = HandoffClient.sha256(File(root, "tmp.bin").apply { writeBytes(b) })
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        srv.createContext("/ppl/devir/") { ex ->
            val h = ex.requestHeaders
            if (h.values.flatten().any { token in it } || token in ex.requestURI.toString()) tokenSeen = true
            val nonce = h.getFirst("X-PPL-Nonce") ?: ""
            val path = ex.requestURI.path
            val want = HandoffAuth.request(token, ex.requestMethod, path, nonce, h.getFirst("X-PPL-Sha256") ?: "", h.getFirst("Content-Length")?.toLong() ?: 0)
            if (h.getFirst("X-PPL-Auth") != want) { ex.sendResponseHeaders(403, -1); ex.close(); return@createContext }
            fun json(code: Int, text: String) {
                val b = text.toByteArray()
                ex.responseHeaders.add("X-PPL-Auth", HandoffAuth.response(token, code, path, nonce, shaOf(b)))
                val sent = if (tamper) text.replace("\"W\"", "\"X\"").toByteArray() else b
                ex.sendResponseHeaders(code, sent.size.toLong()); ex.responseBody.use { it.write(sent) }
            }
            when (ex.requestURI.path) {
                "/ppl/devir/info" -> {
                    json(200, """{"ok":true,"proto":2,"mode":"send","name":"W","version":"1.21.7","bytes":${zip.length()},"sha256":"$sha"}""")
                }
                "/ppl/devir/world.zip" -> if (ex.requestMethod == "GET") {
                    ex.responseHeaders.add("X-PPL-Sha256", if (tamper) "0".repeat(64) else sha)
                    ex.responseHeaders.add("X-PPL-Auth", HandoffAuth.response(token, 200, path, nonce, sha))
                    ex.sendResponseHeaders(200, zip.length()); ex.responseBody.use { o -> zip.inputStream().use { it.copyTo(o) } }
                } else {
                    uploaded = ex.requestBody.readBytes()
                    if (shaOf(uploaded!!) == h.getFirst("X-PPL-Sha256")) json(200, """{"ok":true,"folder":"W"}""")
                    else json(400, """{"ok":false,"error":"ozet"}""")
                }
                else -> { ex.sendResponseHeaders(404, -1); ex.close() }
            }
        }
        srv.start()
        try {
            val o = HandoffOffer("send", "127.0.0.1", srv.address.port, token)
            val info = HandoffClient.info(o)
            assertEquals("W", info.name); assertEquals(sha, info.sha256)
            val dest = File(root, "in.zip")
            var last = 0L
            HandoffClient.download(o, dest, { d, _ -> last = d })
            assertEquals(sha, HandoffClient.sha256(dest)); assertEquals(zip.length(), last)
            try { HandoffClient.info(o.copy(token = "ZZZZZZZZZZZZZZZZZZZZZZZZZZ")); fail() } catch (e: HandoffException) { assertTrue(e.message!!.contains("kod")) }
            assertEquals("W", HandoffClient.upload(o.copy(mode = "receive"), zip))
            assertEquals(zip.length().toInt(), uploaded!!.size)
            assertFalse("kod aga yazilmamali", tokenSeen)
            tamper = true
            for (f in listOf<() -> Unit>({ HandoffClient.info(o) }, { HandoffClient.download(o, dest) }, { HandoffClient.upload(o, zip) })) {
                try { f(); fail("degistirilmis yanit kabul edildi") } catch (e: HandoffException) { assertTrue(e.message!!.contains("imza")) }
            }
        } finally {
            srv.stop(0)
            root.deleteRecursively()
        }
    }
}

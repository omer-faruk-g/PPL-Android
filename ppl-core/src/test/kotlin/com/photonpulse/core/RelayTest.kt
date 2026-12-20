package com.photonpulse.core

import com.photonpulse.core.relay.RelayCode
import com.photonpulse.core.relay.RelayGuest
import com.photonpulse.core.relay.RelayHost
import com.photonpulse.core.relay.WsFrames
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * v7.8 PPL Röle. Birim testleri her zaman; uçtan uca test yalnızca PPL_RELAY_URL verilince
 * (ör. masaüstü deposunda `cd relay && npx wrangler dev`, sonra PPL_RELAY_URL=http://127.0.0.1:8787).
 */
class RelayTest {
    @Test fun codes() {
        assertEquals("ABCDEFGHJKLMNPQR", RelayCode.parse("PPL-ABCD-EFGH-JKLM-NPQR"))
        assertEquals("ABCDEFGHJKLMNPQR", RelayCode.parse("ppl:abcdefghjklmnpqr"))
        assertEquals("ABCDEFGHJKLMNPQR", RelayCode.parse(" abcd efgh jklm npqr "))
        assertNull(RelayCode.parse("PPL-ABCD-EFGH-JKLM-NPQ0"))
        assertNull(RelayCode.parse("85.100.20.30:25565"))
        assertEquals("PPL-ABCD-EFGH-JKLM-NPQR", RelayCode.format("ABCDEFGHJKLMNPQR"))
        assertEquals("wss://r.example.dev", RelayCode.wsBase("https://r.example.dev/"))
        assertNull(RelayCode.wsBase("http://example.com"))
    }

    @Test fun frames() {
        // RFC 6455 örnekleri: el sıkışma anahtarı ve maskeli "Hello"
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", WsFrames.acceptKey("dGhlIHNhbXBsZSBub25jZQ=="))
        val f = WsFrames.encode(WsFrames.TEXT, "Hello".toByteArray(), mask = byteArrayOf(0x37, 0xfa.toByte(), 0x21, 0x3d))
        assertArrayEquals(byteArrayOf(0x81.toByte(), 0x85.toByte(), 0x37, 0xfa.toByte(), 0x21, 0x3d, 0x7f, 0x9f.toByte(), 0x4d, 0x51, 0x58), f)
        assertEquals(2 + 8 + 4 + 70000, WsFrames.encode(WsFrames.BINARY, ByteArray(70000), mask = ByteArray(4)).size)
        // Sunucu: parçalı text + araya ping + 300 baytlık binary (16 bit uzunluk)
        val big = ByteArray(300) { 'z'.code.toByte() }
        val stream = byteArrayOf(0x01, 0x03) + "Hel".toByteArray() + byteArrayOf(0x89.toByte(), 0x02) + "hi".toByteArray() +
            byteArrayOf(0x80.toByte(), 0x02) + "lo".toByteArray() + byteArrayOf(0x82.toByte(), 0x7e, 0x01, 0x2c) + big
        val inp = ByteArrayInputStream(stream)
        var ping: String? = null
        val m1 = WsFrames.read(inp) { ping = String(it) }!!
        assertEquals(WsFrames.TEXT, m1.op); assertEquals("Hello", String(m1.data)); assertEquals("hi", ping)
        val m2 = WsFrames.read(inp) {}!!
        assertEquals(WsFrames.BINARY, m2.op); assertArrayEquals(big, m2.data)
        assertNull(WsFrames.read(inp) {})
    }

    @Test fun endToEnd() {
        val url = System.getenv("PPL_RELAY_URL")
        assumeTrue("PPL_RELAY_URL yok: uçtan uca test atlandı", !url.isNullOrBlank())
        // Sahte LAN dünyası: her baytı +1 yapıp geri yollar
        val world = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (true) {
                val s = try { world.accept() } catch (_: Exception) { break }
                Thread {
                    s.use { c ->
                        val i = c.getInputStream(); val o = c.getOutputStream(); val b = ByteArray(65536)
                        while (true) { val n = i.read(b); if (n < 0) break; for (k in 0 until n) b[k] = (b[k] + 1).toByte(); o.write(b, 0, n) }
                    }
                }.start()
            }
        }.apply { isDaemon = true; start() }

        val host = RelayHost(url!!, world.localPort)
        val code = host.start()
        assertNotNull(code)
        assertEquals("ppl_relay_no_room", RelayGuest(url, "ABCDEFGHJKLMNPQR").start())
        val guest = RelayGuest(url, code!!)
        assertNull(guest.start())
        Socket("127.0.0.1", guest.port).use { s ->
            val sent = ByteArray(1 shl 20) { (it * 7).toByte() }
            val w = Thread { s.getOutputStream().let { o -> var off = 0; while (off < sent.size) { val n = minOf(1500, sent.size - off); o.write(sent, off, n); off += n } } }
            w.start()
            val back = ByteArray(sent.size); var got = 0
            s.soTimeout = 30_000
            while (got < back.size) { val n = s.getInputStream().read(back, got, back.size - got); if (n < 0) break; got += n }
            w.join()
            assertEquals(sent.size, got)
            for (k in sent.indices) if (back[k] != (sent[k] + 1).toByte()) throw AssertionError("bayt $k farklı")
            // Dünya sahibi durunca konuğun bağlantısı kapanır
            host.close()
            s.soTimeout = 5000
            assertEquals(-1, s.getInputStream().read())
        }
        assertTrue(guest.idleMs() >= 0)
        guest.close()
        world.close()
    }
}

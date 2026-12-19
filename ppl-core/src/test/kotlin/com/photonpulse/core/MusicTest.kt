package com.photonpulse.core

import com.photonpulse.core.music.Music
import com.photonpulse.core.music.MusicLinkProto
import com.photonpulse.core.music.MusicLinkServer
import com.photonpulse.core.music.PropsFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/** 7.2 Android Müzik Merkezi: masaüstü tests/music_test.cpp ile aynı vektörler + gerçek UDP köprüsü. */
class MusicTest {
    @Test fun builtinStationsValid() {
        assertEquals(11, Music.BUILTIN.size)
        assertEquals(Music.BUILTIN.size, Music.BUILTIN.map { it.id }.toSet().size)
        for (s in Music.BUILTIN) {
            assertTrue(s.id, Music.validStationId(s.id))
            assertTrue(s.id, s.url.startsWith("https://") && s.homepage.startsWith("https://"))
            assertTrue(s.id, s.vibe in Music.VIBES)
        }
        for (v in Music.VIBES) assertTrue(v, Music.byVibe(Music.BUILTIN, v).isNotEmpty())
    }

    @Test fun parseAndMergeStations() {
        val json = """{"stations":[
            {"id":"soma-fluid","name":"Fluid 2","vibe":"lofi","url":"https://x.example/a.mp3","homepage":"http://kotu"},
            {"id":"yeni","name":"Yeni","vibe":"focus","url":"https://x.example/b.mp3"},
            {"id":"KOTU ID","name":"x","vibe":"lofi","url":"https://x.example/c.mp3"},
            {"id":"http","name":"x","vibe":"lofi","url":"http://x.example/c.mp3"},
            {"id":"bos","name":"","vibe":"lofi","url":"https://x.example/c.mp3"}, 5]}"""
        val out = Music.parseStations(json)!!
        assertEquals(listOf("soma-fluid", "yeni"), out.map { it.id })
        assertEquals("", out[0].homepage)
        assertNull(Music.parseStations("{bozuk"))
        assertNull(Music.parseStations("""{"stations":[{"id":"a","name":"","url":"https://a"}]}"""))
        val m = Music.mergeStations(Music.BUILTIN, out)
        assertEquals(Music.BUILTIN.size + 1, m.size)
        assertEquals("Fluid 2", m.first { it.id == "soma-fluid" }.name)
        assertEquals("yeni", m.last().id)
    }

    @Test fun icyTitle() {
        assertEquals("Artist - Song", Music.icyTitle("StreamTitle='Artist - Song';StreamUrl='';"))
        assertEquals("Guns N' Roses - Don't Cry", Music.icyTitle("StreamTitle='Guns N' Roses - Don't Cry';"))
        assertEquals("Ab", Music.icyTitle("StreamTitle='Ab';\u0000\u0000\u0000"))
        assertEquals("", Music.icyTitle("StreamUrl='x';"))
        assertEquals("bosluk", Music.icyTitle("StreamTitle='  bosluk  ';"))
        assertEquals("ab", Music.icyTitle("StreamTitle='a\u0001b';"))
        assertEquals("Tycho" to "Awake", Music.splitArtistTitle("Tycho - Awake"))
        assertEquals("" to "Sadece Baslik", Music.splitArtistTitle("Sadece Baslik"))
    }

    @Test fun curvesAndSteps() {
        assertEquals(listOf(1000L, 2000L, 4000L, 8000L, 16000L, 30000L, 30000L), (0..6).map(Music::reconnectDelayMs))
        assertEquals(0.125f, Music.volumeGain(50), 1e-6f)
        assertEquals(0f, Music.volumeGain(-5), 0f)
        assertEquals(1f, Music.volumeGain(150), 0f)
        for (p in 0..100) assertEquals(p, Music.volumePercent(Music.volumeGain(p)))
        assertEquals(0, Music.stepIndex(2, 3, +1))
        assertEquals(2, Music.stepIndex(0, 3, -1))
        assertEquals(-1, Music.stepIndex(0, 0, 1))
        assertTrue(Music.playableName("Şarkı.MP3") && Music.playableName("a.flac") && Music.playableName("b.opus"))
        assertFalse(Music.playableName("kapak.jpg") || Music.playableName("mp3") || Music.playableName(".gizli.mp3"))
        assertTrue(Music.youtubeUrlOk("https://music.youtube.com/watch?v=x"))
        assertFalse(Music.youtubeUrlOk("https://evil.example/youtube.com/") || Music.youtubeUrlOk("http://youtube.com/"))
        assertTrue(Music.allowedMediaUri("content://com.android.externalstorage.documents/tree/x") && Music.allowedMediaUri("https://a/b.mp3"))
        assertFalse(Music.allowedMediaUri("file:///sdcard/a.mp3") || Music.allowedMediaUri("http://a/b.mp3") || Music.allowedMediaUri("https://a b"))
    }

    @Test fun linkProtocolSameAsDesktop() {
        val key = "0123456789abcdef0123456789abcdef"
        assertEquals("HELLO" to "", MusicLinkProto.parse("PPLM1 $key HELLO", key))
        assertEquals("CMD" to "next", MusicLinkProto.parse("PPLM1 $key CMD next\r\n", key))
        assertNull(MusicLinkProto.parse("PPLM1 $key CMD rm -rf", key))
        assertNull(MusicLinkProto.parse("PPLM1 ffffffffffffffffffffffffffffffff CMD next", key))
        assertNull(MusicLinkProto.parse("PPLM1 $key CMD next", ""))
        assertNull(MusicLinkProto.parse("PPLM1 $key CMD " + "x".repeat(600), key))
        assertEquals("PPLM1 NP 7\tplaying\tRadyo\tTycho X\tAwake \t100\tduck",
            MusicLinkProto.np(7, "playing", "Radyo", "Tycho\tX", "Awake\n", 150, "duck"))
        val f = MusicLinkProto.field("ü".repeat(80))  // 160 bayt
        assertEquals(60, f.length)
        assertEquals(120, f.toByteArray(Charsets.UTF_8).size)
        val p = MusicLinkProto.props(4321, key, "toast", "tr", true, "duck")
        assertEquals(listOf("music.port", "music.key", "music.hud", "music.corner", "music.keys", "music.gameMusic"), p.keys.toList())
        assertEquals("0", MusicLinkProto.props(-1, "", "off", "tr", false, "keep")["music.port"])
    }

    @Test fun linkOverRealUdp() {
        MusicLinkServer().use { srv ->
            assertTrue(srv.open())
            assertTrue(srv.port > 0)
            assertEquals(32, srv.key.length)
            assertFalse(srv.peerAlive())
            DatagramSocket(InetSocketAddress(MusicLinkServer.LOOPBACK4, 0)).use { game ->
                game.soTimeout = 2000
                fun send(s: String) { val b = s.toByteArray(); game.send(DatagramPacket(b, b.size, MusicLinkServer.LOOPBACK4, srv.port)) }
                send("PPLM1 ${srv.key} HELLO")
                send("PPLM1 yanlis CMD next")
                send("PPLM1 ${srv.key} CMD voldown")
                val got = ArrayList<String>()
                repeat(10) { if (got.size < 2) got += srv.poll(200) }
                assertEquals(listOf("hello", "voldown"), got)
                assertTrue(srv.peerAlive())
                srv.send(MusicLinkProto.np(1, "playing", "Radyo", "PPL Test", "İlk Şarkı", 60, "duck"))
                val buf = ByteArray(600)
                val pkt = DatagramPacket(buf, buf.size)
                game.receive(pkt)
                assertEquals("PPLM1 NP 1\tplaying\tRadyo\tPPL Test\tİlk Şarkı\t60\tduck", String(buf, 0, pkt.length, Charsets.UTF_8))
            }
            assertTrue(srv.poll(20).isEmpty())
        }
    }

    @Test fun propsMerge() {
        val old = "# HybridEngine\nrender.scale=0.8\nmusic.port=999\r\nhud.fps : true\n"
        val r = PropsFile.merge(old, linkedMapOf("music.port" to "0", "music.key" to "ab"))
        assertEquals("# HybridEngine\nrender.scale=0.8\nmusic.port=0\nhud.fps : true\nmusic.key=ab\n", r)
        assertEquals("a=1\n", PropsFile.merge("", mapOf("a" to "1")))
        val f = kotlin.io.path.createTempDirectory().toFile().resolve("hybridengine/hybridengine.properties")
        PropsFile.mergeFile(f, mapOf("music.hud" to "pinned"))
        PropsFile.mergeFile(f, mapOf("music.hud" to "off", "x" to "y\nz"))
        val p = java.util.Properties().apply { f.reader().use { load(it) } }
        assertEquals("off", p.getProperty("music.hud"))
        assertEquals("y\nz", p.getProperty("x"))
    }
}

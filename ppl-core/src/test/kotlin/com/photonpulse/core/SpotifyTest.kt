package com.photonpulse.core

import com.google.gson.JsonParser
import com.photonpulse.core.music.Spotify
import com.photonpulse.core.music.SpotifyClient
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread

/** 7.3 Spotify Connect: masaüstü tests/spotify_test.cpp ile aynı vektörler + JDK HttpServer'da sahte Spotify ile uçtan uca. */
class SpotifyTest {
    private val client = "0123456789abcdef0123456789abcdef"

    @Test fun pureHelpers() {
        assertTrue(Spotify.clientIdOk(client))
        assertFalse(Spotify.clientIdOk("0123456789abcdef0123456789abcdeg"))
        assertFalse(Spotify.clientIdOk(""))
        assertEquals("http://127.0.0.1:43819/callback", Spotify.redirectUri(43819))
        val u = Spotify.authorizeUrl(client, Spotify.redirectUri(43819), "CH", "ST")
        assertTrue(u.startsWith("https://accounts.spotify.com/authorize?"))
        assertTrue(u.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A43819%2Fcallback"))
        assertTrue(u.contains("code_challenge_method=S256") && u.contains("user-modify-playback-state"))
        assertFalse(u.contains("localhost") || u.contains("client_secret"))
        // Masaüstü testiyle aynı vektör (Python hashlib ile hesaplanmış)
        assertEquals("blcf2bhgHJUmZy0iKw6PT4mpNcx9pzPqHuqfGbs3hI8", Spotify.pkceChallenge("dBjftJeZ4CVP-mJ92K9PJ2KRFGdmP5lk8vkKkx8Z0ZU"))
        assertEquals(64, Spotify.randomToken(48).length)

        assertEquals(Spotify.Callback.Code("AbC-1"), Spotify.parseCallback("GET /callback?code=AbC%2D1&state=S1 HTTP/1.1", "S1"))
        assertEquals("ppl_sp_err_state", (Spotify.parseCallback("GET /callback?code=X&state=S2 HTTP/1.1", "S1") as Spotify.Callback.Err).key)
        assertEquals("ppl_sp_err_state", (Spotify.parseCallback("GET /callback?code=X&state=S1 HTTP/1.1", "") as Spotify.Callback.Err).key)
        assertEquals("ppl_sp_err_denied", (Spotify.parseCallback("GET /callback?error=access_denied&state=S1 HTTP/1.1", "S1") as Spotify.Callback.Err).key)
        assertEquals(Spotify.Callback.NotOurs, Spotify.parseCallback("GET /favicon.ico HTTP/1.1", "S1"))
        assertEquals(Spotify.Callback.NotOurs, Spotify.parseCallback("POST /callback?code=X&state=S1 HTTP/1.1", "S1"))

        val t1 = (Spotify.parseToken("""{"access_token":"A1","refresh_token":"R1","expires_in":3600}""", 1000) as Spotify.TokenResult.Ok).t
        assertEquals(Spotify.Tokens("A1", "R1", 4600), t1)
        val t2 = (Spotify.parseToken("""{"access_token":"A2","expires_in":3600}""", 2000, t1) as Spotify.TokenResult.Ok).t
        assertEquals("R1", t2.refresh)
        val e = Spotify.parseToken("""{"error":"invalid_grant"}""", 0) as Spotify.TokenResult.Err
        assertTrue(e.revoked && e.key == "ppl_sp_err_expired")
        assertEquals("ppl_sp_err_client", (Spotify.parseToken("""{"error":"invalid_client"}""", 0) as Spotify.TokenResult.Err).key)
        assertEquals(client to t2, Spotify.tokensFromJson(Spotify.tokensToJson(client, t2)))
        assertNull(Spotify.tokensFromJson("""{"clientId":"x","refresh":""}"""))

        assertEquals(Spotify.Player(), Spotify.parsePlayer(""))
        val p = Spotify.parsePlayer("""{"device":{"id":"d1","is_active":true,"name":"Telefon","type":"Smartphone","volume_percent":42},
            "shuffle_state":true,"repeat_state":"track","progress_ms":5000,"is_playing":true,"currently_playing_type":"track",
            "item":{"type":"track","name":"Şarkı","uri":"spotify:track:x","duration_ms":3000,"artists":[{"name":"A"},{"name":"B"}],
            "album":{"name":"Albüm"}}}""")!!
        assertTrue(p.has && p.playing && p.shuffle && p.repeat == "track")
        assertEquals(listOf("Şarkı", "A, B", "Albüm"), listOf(p.title, p.artist, p.album))
        assertEquals(3000L, p.progressMs)
        assertEquals(42, p.device.volume)
        val ep = Spotify.parsePlayer("""{"repeat_state":"x","item":{"type":"episode","name":"B","show":{"name":"Podcast"}},
            "device":{"volume_percent":null,"supports_volume":false}}""")!!
        assertEquals("off", ep.repeat); assertEquals("Podcast", ep.artist); assertEquals(-1, ep.device.volume); assertFalse(ep.device.canVolume)
        assertEquals("Reklam", Spotify.parsePlayer("""{"currently_playing_type":"ad","item":null}""")!!.title)
        assertNull(Spotify.parsePlayer("{bozuk"))
        val d = Spotify.parseDevices("""{"devices":[{"id":"a","name":"PC","type":"Computer"},{"id":null,"name":"x"},
            {"id":"b","name":"Hoparlör","type":"Speaker","is_restricted":true}]}""")!!
        assertEquals(listOf("a", "b"), d.map { it.id })
        assertEquals("a", Spotify.pickDevice(d)!!.id)
        assertEquals("t", Spotify.pickDevice(d + Spotify.Device("t", "Tel", "Smartphone"))!!.id)

        assertEquals("ppl_sp_err_premium", Spotify.apiError(403, """{"error":{"status":403,"message":"Premium required","reason":"PREMIUM_REQUIRED"}}""").first)
        assertEquals("ppl_sp_err_no_device", Spotify.apiError(404, """{"error":{"reason":"NO_ACTIVE_DEVICE"}}""").first)
        assertEquals("ppl_sp_err_not_registered", Spotify.apiError(403, """{"error":{"message":"User not registered in the Developer Dashboard"}}""").first)
        assertEquals("ppl_sp_err_network", Spotify.apiError(0, "").first)
        assertEquals("503", Spotify.apiError(503, "").second)

        val cur = Spotify.Player(has = true, playing = true, device = Spotify.Device(volume = 95))
        fun r(c: Spotify.Cmd, p0: Spotify.Player = cur) = Spotify.buildRequest(c, p0)
        assertEquals(Spotify.Req("PUT", "/me/player/play"), r(Spotify.Cmd(Spotify.Kind.TOGGLE), Spotify.Player()))
        assertEquals("/me/player/pause", r(Spotify.Cmd(Spotify.Kind.TOGGLE))!!.path)
        assertEquals(Spotify.Req("POST", "/me/player/next"), r(Spotify.Cmd(Spotify.Kind.NEXT)))
        assertEquals("/me/player/volume?volume_percent=100", r(Spotify.Cmd(Spotify.Kind.VOLUME_STEP, 10))!!.path)
        assertNull(r(Spotify.Cmd(Spotify.Kind.VOLUME_STEP, 10), Spotify.Player()))
        assertEquals("/me/player/shuffle?state=true", r(Spotify.Cmd(Spotify.Kind.SHUFFLE))!!.path)
        assertEquals("/me/player/repeat?state=context", r(Spotify.Cmd(Spotify.Kind.REPEAT))!!.path)
        assertEquals("/me/player/repeat?state=off", r(Spotify.Cmd(Spotify.Kind.REPEAT), cur.copy(repeat = "track"))!!.path)
        assertEquals("""{"device_ids":["abc"],"play":true}""", r(Spotify.Cmd(Spotify.Kind.TRANSFER, s = "abc"))!!.body)
        assertNull(r(Spotify.Cmd(Spotify.Kind.TRANSFER, s = "a\"b")))
        assertNull(r(Spotify.Cmd(Spotify.Kind.REFRESH)))
    }

    /** JDK HttpServer'da sahte Spotify (accounts + Web API): masaüstü tools/spotify_fake_server.py ile aynı davranış. */
    private class Fake {
        val codes = HashMap<String, Pair<String, String>>()
        val access = HashSet<String>()
        val refresh = HashSet<String>()
        var killNext = false
        var refreshCount = 0
        var has = false; var playing = false; var track = 0; var progress = 0L; var shuffle = false; var repeat = "off"
        var device = ""; var volume = 50
        val tracks = listOf(Triple("spotify:track:1", "Ilk Sarki", "PPL"), Triple("spotify:track:2", "Ikinci Sarki", "PPL"))
        val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 8)
        val base get() = "http://127.0.0.1:${server.address.port}"

        private fun HttpExchange.send(code: Int, body: String = "") {
            val b = body.toByteArray()
            sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong())
            if (b.isNotEmpty()) responseBody.use { it.write(b) } else close()
        }
        private fun q(s: String?) = s.orEmpty().split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        private fun authed(x: HttpExchange): Boolean {
            val t = x.requestHeaders.getFirst("Authorization")?.removePrefix("Bearer ").orEmpty()
            if (killNext && t in access) { killNext = false; access.remove(t) }
            if (t !in access) { x.send(401, """{"error":{"status":401,"message":"The access token expired"}}"""); return false }
            return true
        }
        private val noDev = """{"error":{"status":404,"message":"No active device found","reason":"NO_ACTIVE_DEVICE"}}"""

        init {
            server.createContext("/") { x ->
                val path = x.requestURI.path
                val qs = q(x.requestURI.rawQuery)
                val body = x.requestBody.readBytes().toString(Charsets.UTF_8)
                synchronized(this) {
                    when {
                        path == "/authorize" -> {
                            val ok = qs["client_id"] == "0123456789abcdef0123456789abcdef" && qs["code_challenge_method"] == "S256" &&
                                qs["redirect_uri"].orEmpty().let { it.startsWith("http://127.0.0.1:") && it.endsWith("/callback") }
                            if (!ok) x.send(400, "bad") else {
                                val code = "c" + codes.size
                                codes[code] = qs.getValue("code_challenge") to qs.getValue("redirect_uri")
                                x.send(200, qs.getValue("redirect_uri") + "?code=$code&state=" + java.net.URLEncoder.encode(qs.getValue("state"), "UTF-8"))
                            }
                        }
                        path == "/api/token" -> {
                            val f = q(body)
                            var newRefresh: String? = null
                            if (f["grant_type"] == "authorization_code") {
                                val c = codes.remove(f["code"])
                                val ch = Base64.getUrlEncoder().withoutPadding().encodeToString(
                                    MessageDigest.getInstance("SHA-256").digest(f["code_verifier"].orEmpty().toByteArray()))
                                if (c == null || c.first != ch || c.second != f["redirect_uri"]) { x.send(400, """{"error":"invalid_grant"}"""); return@createContext }
                                newRefresh = "r" + refresh.size; refresh += newRefresh
                            } else if (f["refresh_token"] !in refresh) { x.send(400, """{"error":"invalid_grant"}"""); return@createContext }
                            else refreshCount++
                            val a = "a" + (access.size + refreshCount * 100); access += a
                            x.send(200, """{"access_token":"$a","expires_in":3600""" + (newRefresh?.let { ""","refresh_token":"$it"""" } ?: "") + "}")
                        }
                        !authed(x) -> Unit
                        path == "/v1/me/player" && x.requestMethod == "GET" -> if (!has) x.send(204) else {
                            val (uri, name, artist) = tracks[track]
                            val dev = if (device == "pc1") """{"id":"pc1","name":"OYUN-PC","type":"Computer","is_active":true,"volume_percent":$volume}"""
                                else """{"id":"tel1","name":"Telefon","type":"Smartphone","is_active":true,"supports_volume":false,"volume_percent":null}"""
                            x.send(200, """{"is_playing":$playing,"shuffle_state":$shuffle,"repeat_state":"$repeat","progress_ms":$progress,
                                "currently_playing_type":"track","device":$dev,"item":{"type":"track","uri":"$uri","name":"$name",
                                "duration_ms":200000,"artists":[{"name":"$artist"}],"album":{"name":"Album"}}}""")
                        }
                        path == "/v1/me/player/devices" -> x.send(200, """{"devices":[{"id":"pc1","name":"OYUN-PC","type":"Computer"},
                            {"id":"tel1","name":"Telefon","type":"Smartphone","supports_volume":false}]}""")
                        path == "/v1/me/player" && x.requestMethod == "PUT" -> {
                            val id = JsonParser.parseString(body).asJsonObject.getAsJsonArray("device_ids")[0].asString
                            has = true; device = id; playing = true; x.send(204)
                        }
                        !has -> x.send(404, noDev)
                        path == "/v1/me/player/next" || path == "/v1/me/player/previous" -> { track = (track + 1) % 2; progress = 0; x.send(204) }
                        path == "/v1/me/player/play" -> { playing = true; x.send(204) }
                        path == "/v1/me/player/pause" -> { playing = false; x.send(204) }
                        path == "/v1/me/player/volume" -> { volume = qs.getValue("volume_percent").toInt(); x.send(204) }
                        path == "/v1/me/player/shuffle" -> { shuffle = qs["state"] == "true"; x.send(204) }
                        path == "/v1/me/player/repeat" -> { repeat = qs.getValue("state"); x.send(204) }
                        path == "/v1/me/player/seek" -> if (qs["position_ms"] == "66600")
                            x.send(403, """{"error":{"status":403,"message":"Premium required","reason":"PREMIUM_REQUIRED"}}""")
                            else { progress = qs.getValue("position_ms").toLong(); x.send(204) }
                        else -> x.send(404, """{"error":{"status":404,"message":"not found"}}""")
                    }
                }
            }
            server.start()
        }
    }

    private class MemStore : SpotifyClient.Store {
        var text: String? = null
        override fun load() = text
        override fun save(text: String) { this.text = text }
        override fun delete() { text = null }
    }

    @Test fun endToEndAgainstFakeSpotify() {
        val f = Fake()
        try {
            val store = MemStore()
            val net = SpotifyClient.UrlHttp()
            val c = SpotifyClient(store, f.base, f.base + "/v1", net)
            c.configure(client)
            assertFalse(c.linked)
            assertEquals("ppl_sp_err_not_linked", c.poll(false).fail?.key)

            val login = c.beginLogin()!!
            assertTrue(login.url.startsWith(f.base + "/authorize?"))
            var result: SpotifyClient.Fail? = SpotifyClient.Fail("bekleniyor")
            val waiter = thread { result = c.awaitLogin(login, 20_000) }
            // "Tarayıcı": izin sayfası geri dönüş adresini verir; önce favicon gibi alakasız bir istek gelir.
            val cb = net.send("GET", login.url, null, null, emptyMap()).second
            assertTrue(cb, cb.startsWith("http://127.0.0.1:"))
            net.send("GET", cb.substringBefore("/callback") + "/favicon.ico", null, null, emptyMap())
            val page = net.send("GET", cb, null, null, emptyMap())
            assertEquals(200, page.first)
            assertTrue(page.second.contains("Spotify"))
            waiter.join(20_000)
            assertNull(result)
            assertTrue(c.linked)
            assertNotNull(store.text)

            // Etkin cihaz yok: 204 -> has=false; oynat -> 404 -> telefona aktar + çal.
            assertFalse(c.poll(true).player!!.has)
            var snap = c.poll(true)
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.TOGGLE), snap.player!!, snap.devices!!))
            snap = c.poll(true)
            assertTrue(snap.player!!.playing)
            assertEquals("Telefon", snap.player!!.device.name)
            assertEquals(-1, snap.player!!.device.volume)
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.TRANSFER, s = "pc1"), snap.player!!, snap.devices!!))
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.NEXT), snap.player!!, emptyList()))
            snap = c.poll(false)
            assertEquals("Ikinci Sarki", snap.player!!.title)
            assertEquals(50, snap.player!!.device.volume)
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.VOLUME_STEP, 10), snap.player!!, emptyList()))
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.SHUFFLE), snap.player!!, emptyList()))
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.REPEAT), snap.player!!, emptyList()))
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.SEEK, 1500), snap.player!!, emptyList()))
            snap = c.poll(false)
            with(snap.player!!) { assertEquals(60, device.volume); assertTrue(shuffle); assertEquals("context", repeat); assertEquals(1500L, progressMs) }
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.TOGGLE), snap.player!!, emptyList()))
            assertFalse(c.poll(false).player!!.playing)
            assertEquals("ppl_sp_err_premium", c.command(Spotify.Cmd(Spotify.Kind.SEEK, 66600), snap.player!!, emptyList())?.key)
            // Erişim belirteci erken düştü: 401 -> yenile -> yeniden dene.
            synchronized(f) { f.killNext = true }
            assertNull(c.command(Spotify.Cmd(Spotify.Kind.PREV), snap.player!!, emptyList()))
            assertEquals("Ilk Sarki", c.poll(false).player!!.title)
            assertEquals(1, f.refreshCount)

            // Kayıtlı giriş: yeni istemci doğrudan bağlı; başka Client ID eski girişi siler.
            val c2 = SpotifyClient(store, f.base, f.base + "/v1", net)
            c2.configure(client)
            assertTrue(c2.linked)
            assertTrue(c2.poll(false).player!!.has)
            c2.configure("fedcba9876543210fedcba9876543210")
            assertFalse(c2.linked)
            assertNull(store.text)

            // İptal edilen giriş.
            val c3 = SpotifyClient(MemStore(), f.base, f.base + "/v1", net).also { it.configure(client) }
            val l3 = c3.beginLogin()!!
            var r3: SpotifyClient.Fail? = null
            val w3 = thread { r3 = c3.awaitLogin(l3, 20_000) }
            Thread.sleep(300)
            l3.cancel()
            w3.join(5_000)
            assertEquals("ppl_sp_err_cancelled", r3?.key)
        } finally {
            f.server.stop(0)
        }
    }
}

package com.photonpulse.core

import com.photonpulse.core.account.AccMeta
import com.photonpulse.core.account.AccMetaStore
import com.photonpulse.core.account.AccRules
import com.photonpulse.core.account.AccType
import com.photonpulse.core.account.PhotonChatLink
import com.photonpulse.core.catalog.HttpResult
import com.photonpulse.core.update.UpdateNet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** v7.0 Android hesap ekranı: masaüstüyle aynı kurallar, şifre özeti, kalıcı depo ve PhotonChat bağlantı akışı. */
class AccountsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun rulesMatchDesktop() {
        assertTrue(AccRules.validName("Photon_Pulse1"))
        assertFalse(AccRules.validName("ab")); assertFalse(AccRules.validName("isim boşluklu")); assertFalse(AccRules.validName("a".repeat(17)))
        assertTrue(AccRules.validEmail("ali@ornek.com"))
        assertFalse(AccRules.validEmail("ali@ornek")); assertFalse(AccRules.validEmail("@ornek.com")); assertFalse(AccRules.validEmail("a@b@c.com"))
        assertFalse(AccRules.validPassword("12345".toCharArray())); assertTrue(AccRules.validPassword("123456".toCharArray()))
    }

    @Test fun pbkdf2MatchesKnownVectorAndChecks() {
        // Bilinen PBKDF2-HMAC-SHA256 vektörleri ("password", "salt", 32 bayt): masaüstü pbkdf2_sha256 ile aynı tanım.
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", AccRules.hash("password".toCharArray(), "salt", 1))
        assertEquals("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a", AccRules.hash("password".toCharArray(), "salt", 4096))
        val m = AccRules.withPassword(AccMeta(AccType.PASSWORD), "gizli123".toCharArray())
        assertEquals(32, m.salt.length); assertEquals(64, m.hash.length)
        assertTrue(AccRules.check(m, "gizli123".toCharArray()))
        assertFalse(AccRules.check(m, "gizli124".toCharArray()))
        assertFalse(AccRules.check(AccMeta(AccType.PASSWORD), "x".toCharArray()))
    }

    @Test fun storePersistsAndSurvivesCorruption() {
        val f = File(tmp.root, "ppl/accounts-meta.json")
        val s = AccMetaStore(f)
        val (fip, dev) = s.ensureDevice()
        assertTrue(fip.matches(Regex("fip_[0-9a-f]{16}"))); assertTrue(dev.matches(Regex("ppl_[0-9a-f]{16}")))
        s.put("u1", AccMeta(AccType.MAIL, email = "ali@ornek.com", salt = "aa", hash = "b".repeat(64)))
        s.put("u2", AccMeta(AccType.PHOTONCHAT, pcCode = "12345", pcOwnerName = "Ali"))
        val r = AccMetaStore(f)
        assertEquals(fip, r.deviceFip)
        assertEquals("ali@ornek.com", r["u1"]!!.email)
        assertTrue(r["u1"]!!.locked)
        assertEquals("Ali", r["u2"]!!.pcOwnerName)
        r.retain(setOf("u2"))
        assertNull(AccMetaStore(f)["u1"])
        f.writeText("{bozuk")
        val b = AccMetaStore(f)
        assertTrue(b.broken)
        b.put("u3", AccMeta())
        assertEquals("{bozuk", f.readText())  // bozuk dosyanın üzerine yazılmaz
    }

    private class FakeNet(val routes: Map<String, HttpResult>) : UpdateNet {
        val posts = ArrayList<Pair<String, String>>()
        override fun get(url: String, headers: Map<String, String>) = routes["GET $url"] ?: HttpResult(404)
        override fun post(url: String, body: String, headers: Map<String, String>): HttpResult {
            posts += url to body
            return routes["POST $url"] ?: HttpResult(404)
        }
        override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? = "yok"
    }

    @Test fun photonChatLinkFlow() {
        assertEquals("12345" to null, PhotonChatLink.parseAddress(" 12345 "))
        assertEquals("12345" to "https://pc.ornek.net", PhotonChatLink.parseAddress("12345@pc.ornek.net/"))
        assertNull(PhotonChatLink.parseAddress("1234"))
        val br = PhotonChatLink.BRIDGE
        val net = FakeNet(mapOf(
            "GET $br/registry/lookup/12345" to HttpResult(200, """{"serverUrl":"https://pc.ornek.net/"}"""),
            "GET https://pc.ornek.net/lookup/12345" to HttpResult(200, """{"fipId":"fip_sahip","name":"Ali"}"""),
            "POST https://pc.ornek.net/device-link/fip_sahip" to HttpResult(200, "{}"),
            "POST https://pc.ornek.net/device-link/fip_sahip/verify" to HttpResult(200, """{"ok":false,"attempts":2}"""),
        ))
        val pc = PhotonChatLink(net)
        val r = pc.request("12345", "fip_ben") as PhotonChatLink.Res.Ok
        assertEquals(PhotonChatLink.Link("https://pc.ornek.net", "12345", "fip_sahip", "Ali"), r.value)
        assertTrue(net.posts[0].second.contains("\"requesterFipId\":\"fip_ben\""))
        val v = pc.verify(r.value, "fip_ben", "ppl_x", "778899") as PhotonChatLink.Res.Ok
        assertEquals(PhotonChatLink.Verify(false, 2), v.value)
        assertTrue(net.posts[1].second.contains("\"deviceId\":\"ppl_x\""))
        // Hatalar çevrilebilir anahtarlarla döner
        assertEquals("ppl_pc_err_code", (pc.request("12", "f") as PhotonChatLink.Res.Err).key)
        assertEquals("ppl_pc_err_not_registered", (pc.request("54321", "f") as PhotonChatLink.Res.Err).key)
        assertEquals("ppl_pc_err_https", (pc.request("12345@http://pc.ornek.net", "f") as PhotonChatLink.Res.Err).key)
        val blocked = FakeNet(mapOf(
            "GET https://x.net/lookup/11111" to HttpResult(200, """{"fipId":"fip_a"}"""),
            "POST https://x.net/device-link/fip_a" to HttpResult(403),
        ))
        assertEquals("ppl_pc_err_blocked", (PhotonChatLink(blocked).request("11111@x.net", "f") as PhotonChatLink.Res.Err).key)
        assertEquals("ppl_pc_err_expired", (pc.verify(PhotonChatLink.Link("https://y.net", "1", "z", ""), "f", "d", "1") as PhotonChatLink.Res.Err).key)
    }
}

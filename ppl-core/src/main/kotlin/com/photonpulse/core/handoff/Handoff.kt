package com.photonpulse.core.handoff

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.photonpulse.core.Security
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * v7.7 Dünya Devri (masaüstü `launcher/src/handoff.cpp` ile aynı protokol, docs/dunya-devri.md): PC ekranındaki QR'ı
 * okuyan telefon doğrudan PC'deki PPL'e bağlanır. Bulut yok.
 *   send    (PC -> telefon): telefon zip'i indirir, SHA-256'yı doğrular.
 *   receive (telefon -> PC): telefon dünyayı yükler (PUT), PC doğrular ve içe aktarır.
 * Güvenlik (pplhandoff/2): QR'daki kod ağa hiç yazılmaz; istek ve yanıtlar kodla HMAC-SHA256 imzalanır ([HandoffAuth]).
 * İmzasız ya da imzası tutmayan yanıt kabul edilmez, yani araya giren biri dünyayı değiştiremez.
 * Android'in düz HTTP yasağı (cleartext) HttpURLConnection/OkHttp içindir; burada yalnızca yerel ağ adresine çıplak
 * soketle konuşulur (adres QR'da, yalnız özel IPv4 kabul edilir).
 */
data class HandoffOffer(
    val mode: String,       // send | receive
    val host: String,
    val port: Int,
    val token: String,
    val version: String = "",
    val name: String = "",
    /** QR'daki "s". s yoksa 1: PC 7.7-7.8.0 (kodu açık isteyen eski sürüm), bağlanılmaz. Elle girişte bilinmez, 2 varsayılır. */
    val proto: Int = 2,
)

data class HandoffInfo(val mode: String, val name: String, val version: String, val bytes: Long, val sha256: String)

class HandoffException(message: String) : Exception(message)

/** pplhandoff/2 imzaları; masaüstündeki handoff_req_auth / handoff_res_auth ile aynı metin. */
object HandoffAuth {
    private fun hmac(token: String, msg: String): String {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(token.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        return m.doFinal(msg.toByteArray(StandardCharsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun request(token: String, method: String, path: String, nonce: String, bodySha: String = "", len: Long = 0) =
        hmac(token, "ppl2|req|$method|$path|$nonce|$bodySha|$len")

    fun response(token: String, code: Int, path: String, nonce: String, bodySha: String) =
        hmac(token, "ppl2|res|$code|$path|$nonce|$bodySha")

    fun nonce(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))
}

object HandoffUrl {
    const val ALPHA = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val PREFIX = "ppl://devir?"

    /** 10/8, 172.16/12, 192.168/16, 100.64/10 (CGNAT), 127/8, 169.254/16: internete açık adres reddedilir. */
    fun isPrivateIpv4(h: String): Boolean {
        val p = h.split('.')
        if (p.size != 4 || p.any { it.isEmpty() || it.length > 3 || !it.all(Char::isDigit) }) return false
        val b = p.map { it.toInt() }
        if (b.any { it > 255 }) return false
        return b[0] == 10 || (b[0] == 172 && b[1] in 16..31) || (b[0] == 192 && b[1] == 168) || (b[0] == 100 && b[1] in 64..127) ||
            b[0] == 127 || (b[0] == 169 && b[1] == 254)
    }

    private fun decode(s: String): String? = runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8) }.getOrNull()

    fun parse(url: String): HandoffOffer? {
        if (!url.startsWith(PREFIX) || url.length > 2048) return null
        val q = HashMap<String, String>()
        for (kv in url.substring(PREFIX.length).split('&')) {
            val eq = kv.indexOf('=')
            if (eq <= 0) continue
            q[kv.substring(0, eq)] = decode(kv.substring(eq + 1)) ?: return null
        }
        val mode = q["m"] ?: return null
        val host = q["h"] ?: return null
        val port = q["p"]?.takeIf { it.length in 1..5 && it.all(Char::isDigit) }?.toInt() ?: return null
        val token = q["t"] ?: return null
        if (mode != "send" && mode != "receive") return null
        if (!isPrivateIpv4(host) || port !in 1024..65535) return null
        if (token.length != 26 || token.any { it !in ALPHA }) return null
        val name = q["n"] ?: ""
        val version = q["v"] ?: ""
        if (name.length > 128 || version.length > 32) return null
        return HandoffOffer(mode, host, port, token, version, name, if (q["s"] == "2") 2 else 1)
    }

    fun build(o: HandoffOffer): String {
        fun enc(s: String) = URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20")
        var u = "${PREFIX}m=${o.mode}&h=${o.host}&p=${o.port}&t=${o.token}"
        if (o.proto >= 2) u += "&s=${o.proto}"
        if (o.version.isNotEmpty()) u += "&v=" + enc(o.version)
        if (o.name.isNotEmpty()) u += "&n=" + enc(o.name)
        return u
    }

    /** QR okunamazsa: "192.168.1.5:47123" + "ABCD-EFGH-..." (tire, boşluk, küçük harf serbest). */
    fun manual(mode: String, address: String, code: String): HandoffOffer? {
        val a = address.trim()
        val host = a.substringBefore(':')
        val port = a.substringAfter(':', "").takeIf { it.length in 1..5 && it.all(Char::isDigit) }?.toInt() ?: return null
        val token = code.uppercase().filter { it.isLetterOrDigit() }
        if (!isPrivateIpv4(host) || port !in 1024..65535 || token.length != 26 || token.any { it !in ALPHA }) return null
        return HandoffOffer(mode, host, port, token)
    }
}

/** Yanıt: durum kodu, başlıklar (küçük harf), gövde akışı (Content-Length kadar). */
private class Resp(val status: Int, val headers: Map<String, String>, val body: InputStream, val length: Long)

object HandoffClient {
    private const val MAX_BYTES = 3900L * 1024 * 1024
    private const val CONNECT_MS = 5_000
    private const val READ_MS = 30_000

    private fun open(o: HandoffOffer): Socket {
        if (!HandoffUrl.isPrivateIpv4(o.host)) throw HandoffException("yerel ağ adresi değil")
        if (o.proto < 2) throw HandoffException("PC'deki PPL eski sürüm, bilgisayarda güncelleyip yeniden dene")
        val s = Socket()
        s.connect(InetSocketAddress(o.host, o.port), CONNECT_MS)
        s.soTimeout = READ_MS
        return s
    }

    /** İmzalı istek başlığını yazar; yanıt imzası için kullanılan sayıyı (nonce) döndürür. */
    private fun writeHead(out: OutputStream, method: String, path: String, o: HandoffOffer, sha: String = "", len: Long = 0): String {
        val nonce = HandoffAuth.nonce()
        val sb = StringBuilder("$method $path HTTP/1.1\r\nHost: ${o.host}:${o.port}\r\nConnection: close\r\n")
        sb.append("X-PPL-Nonce: $nonce\r\nX-PPL-Auth: ${HandoffAuth.request(o.token, method, path, nonce, sha, len)}\r\n")
        if (len > 0) sb.append("Content-Length: $len\r\nX-PPL-Sha256: $sha\r\nContent-Type: application/zip\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
        return nonce
    }

    private fun signed(o: HandoffOffer, r: Resp, path: String, nonce: String, bodySha: String) =
        HandoffAuth.same(r.headers["x-ppl-auth"]?.lowercase() ?: "", HandoffAuth.response(o.token, r.status, path, nonce, bodySha))

    /** JSON yanıtını okur; 200 değilse ya da imza tutmuyorsa hata verir. */
    private fun readJson(o: HandoffOffer, r: Resp, path: String, nonce: String): JsonObject {
        val body = readBytes(r)
        val ok = signed(o, r, path, nonce, hex(MessageDigest.getInstance("SHA-256").digest(body)))
        val j = if (ok) runCatching { JsonParser.parseString(String(body, StandardCharsets.UTF_8)).asJsonObject }.getOrNull() else null
        if (r.status == 200 && j != null) return j
        throw error(r.status, ok, j?.get("error")?.asString)
    }

    private fun error(status: Int, signed: Boolean, msg: String?) = HandoffException(
        when {
            status == 403 -> "kod yanlış, süresi dolmuş ya da PC'deki PPL eski sürüm"
            !signed -> "yanıt PC'den gelmiyor olabilir (imza tutmadı, durum $status), devir durduruldu"
            else -> "PC yanıtı $status" + (msg?.let { ": $it" } ?: "")
        }
    )

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun readResp(input: InputStream): Resp {
        val head = StringBuilder()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) throw HandoffException("bağlantı kapandı")
            head.append(b.toChar())
            last4 = (last4 shl 8) or b
            if (last4 == 0x0d0a0d0a) break
            if (head.length > 16384) throw HandoffException("yanıt başlığı çok uzun")
        }
        val lines = head.split("\r\n")
        val status = lines.first().split(' ').getOrNull(1)?.toIntOrNull() ?: throw HandoffException("geçersiz yanıt")
        val headers = HashMap<String, String>()
        for (l in lines.drop(1)) {
            val c = l.indexOf(':')
            if (c > 0) headers[l.substring(0, c).trim().lowercase()] = l.substring(c + 1).trim()
        }
        val len = headers["content-length"]?.toLongOrNull() ?: -1
        return Resp(status, headers, input, len)
    }

    private fun readBytes(r: Resp, max: Int = 65536): ByteArray {
        if (r.length > max) throw HandoffException("yanıt çok büyük")
        return if (r.length >= 0) r.body.readNBytes(r.length.toInt()) else r.body.readNBytes(max)
    }

    fun info(o: HandoffOffer): HandoffInfo = open(o).use { s ->
        val path = "/ppl/devir/info"
        val nonce = writeHead(s.getOutputStream(), "GET", path, o)
        val j = readJson(o, readResp(BufferedInputStream(s.getInputStream())), path, nonce)
        HandoffInfo(
            j.get("mode")?.asString ?: "", j.get("name")?.asString ?: "", j.get("version")?.asString ?: "",
            j.get("bytes")?.asLong ?: 0, j.get("sha256")?.asString ?: "",
        )
    }

    /** PC -> telefon: zip'i dest'e indirir, SHA-256'yı doğrular (tutmazsa dosya silinir). */
    fun download(o: HandoffOffer, dest: File, progress: (Long, Long) -> Unit = { _, _ -> }, cancelled: () -> Boolean = { false }) {
        open(o).use { s ->
            val path = "/ppl/devir/world.zip"
            val nonce = writeHead(s.getOutputStream(), "GET", path, o)
            val r = readResp(BufferedInputStream(s.getInputStream(), 1 shl 16))
            if (r.status != 200) readJson(o, r, path, nonce)
            val want = r.headers["x-ppl-sha256"]?.lowercase() ?: throw HandoffException("özet yok")
            if (r.status != 200 || !signed(o, r, path, nonce, want)) throw error(r.status, false, null)
            if (r.length <= 0 || r.length > MAX_BYTES) throw HandoffException("boyut geçersiz")
            val md = MessageDigest.getInstance("SHA-256")
            var got = 0L
            dest.parentFile?.mkdirs()
            dest.outputStream().buffered(1 shl 16).use { out ->
                val buf = ByteArray(1 shl 16)
                while (got < r.length) {
                    if (cancelled()) throw HandoffException("iptal edildi")
                    val n = r.body.read(buf, 0, minOf(buf.size.toLong(), r.length - got).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    md.update(buf, 0, n)
                    got += n
                    progress(got, r.length)
                }
            }
            if (got != r.length || hex(md.digest()) != want) {
                dest.delete()
                throw HandoffException("aktarım eksik ya da bozuk geldi, yeniden dene")
            }
        }
    }

    /** Telefon -> PC: zip'i yükler; PC'nin açtığı klasör adını döndürür. */
    fun upload(o: HandoffOffer, zip: File, progress: (Long, Long) -> Unit = { _, _ -> }, cancelled: () -> Boolean = { false }): String {
        val total = zip.length()
        if (total <= 0 || total > MAX_BYTES) throw HandoffException("dünya 3,9 GB'tan büyük")
        val sha = sha256(zip)
        return open(o).use { s ->
            val out = s.getOutputStream().buffered(1 shl 16)
            val path = "/ppl/devir/world.zip"
            val nonce = writeHead(out, "PUT", path, o, sha, total)
            var sent = 0L
            zip.inputStream().use { inp ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    if (cancelled()) throw HandoffException("iptal edildi")
                    val n = inp.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    sent += n
                    progress(sent, total)
                }
            }
            out.flush()
            s.soTimeout = 10 * 60_000  // PC büyük dünyayı açarken bekler
            readJson(o, readResp(BufferedInputStream(s.getInputStream())), path, nonce).get("folder")?.asString ?: ""
        }
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val b = ByteArray(1 shl 16)
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return hex(md.digest())
    }

    /** Dünya klasör adı güvenli mi (zip kökü, saves altına açılacak). */
    fun safeFolder(n: String) = Security.safeName(n)
}

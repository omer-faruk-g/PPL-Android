package com.photonpulse.core.catalog

import com.photonpulse.core.Security
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * v6.2 katalog HTTP istemcisi (JDK HttpURLConnection; Android'de aynı API). Yönlendirmeler elle izlenir: en çok 5 adım,
 * yalnızca https (http yalnızca localhost/özel ağ), https'ten http'ye düşüş yok, indirmelerde her adım [downloadHost]
 * alanında kalmalı. Gövdeler sınırlı: liste/manifest [maxBody], jar [CatalogLimits.MAX_MOD_BYTES]. TLS doğrulaması
 * platformun varsayılanıdır ve hiçbir yerde gevşetilmez.
 */
open class HttpNet(
    private val userAgent: String,
    private val downloadHost: String = "modrinth.com",
    private val maxBody: Int = CatalogLimits.MAX_INDEX,
    private val maxRedirects: Int = 5,
) : CatalogNet {

    /** Yönlendirmeleri izleyip son bağlantıyı verir (2xx dışı da dönebilir). Hata metni Left. */
    private fun open(url0: String, pin: String?): Pair<HttpURLConnection?, String?> {
        var url = url0
        var from: String? = null
        for (hop in 0..maxRedirects) {
            Security.checkUrl(from, url, pin)?.let { return null to it }
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", userAgent)
            }
            val code = c.responseCode
            if (code !in setOf(301, 302, 303, 307, 308)) return c to null
            val next = c.getHeaderField("Location")?.let { Security.resolveLocation(url, it) }
            c.disconnect()
            if (next == null) return null to "geçersiz yönlendirme"
            from = url
            url = next
        }
        return null to "çok fazla yönlendirme"
    }

    override fun get(url: String): HttpResult = try {
        val (c, err) = open(url, null)
        if (c == null) HttpResult(0, error = err ?: "bağlantı yok") else try {
            val code = c.responseCode
            if (code !in 200..299) HttpResult(code)
            else if (c.contentLengthLong > maxBody) HttpResult(0, error = "yanıt çok büyük")
            else {
                val out = ByteArrayOutputStream()
                c.inputStream.use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > maxBody) return HttpResult(0, error = "yanıt çok büyük")
                    }
                }
                HttpResult(code, out.toString(Charsets.UTF_8.name()))
            }
        } finally {
            c.disconnect()
        }
    } catch (t: Throwable) {
        HttpResult(0, error = t.message ?: t.javaClass.simpleName)
    }

    override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? = try {
        val (c, err) = open(url, downloadHost)
        if (c == null) err ?: "bağlantı yok" else try {
            val code = c.responseCode
            if (code !in 200..299) return "HTTP $code"
            if (c.contentLengthLong > CatalogLimits.MAX_MOD_BYTES) return "dosya çok büyük"
            dst.parentFile?.mkdirs()
            c.inputStream.use { input ->
                dst.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        if (Thread.interrupted()) return "iptal"
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > CatalogLimits.MAX_MOD_BYTES) return "dosya çok büyük"
                        out.write(buf, 0, n)
                        onBytes(total)  // toplam bayt (CatalogInstaller farkı kendisi alır)
                    }
                }
            }
            null
        } finally {
            c.disconnect()
        }
    } catch (t: Throwable) {
        t.message ?: t.javaClass.simpleName
    }
}

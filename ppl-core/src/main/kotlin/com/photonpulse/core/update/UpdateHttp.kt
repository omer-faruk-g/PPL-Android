package com.photonpulse.core.update

import com.photonpulse.core.Security
import com.photonpulse.core.catalog.HttpResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Güncelleyicinin HTTP istemcisi: yalnız https (yerel test için localhost http), yönlendirmeler elle izlenir
 * (https'ten http'ye düşüş yok), başlıklar ana makine değişince düşer, gövdeler sınırlı. Kimlik ya da kişisel bilgi
 * gönderilmez. İndirme adresi köprüden GitHub'ın imzalı depolama adresine yönlenir; doğrulama SHA-256 iledir.
 */
class UpdateHttp(private val userAgent: String, private val maxBody: Int = 1 shl 20) : UpdateNet {

    private fun open(url0: String, method: String, body: String?, headers: Map<String, String>): Pair<HttpURLConnection?, String?> {
        var url = url0
        var from: String? = null
        val firstHost = Security.host(url0)
        for (hop in 0..5) {
            Security.checkUrl(from, url, null)?.let { return null to it }
            val sameHost = Security.host(url) == firstHost
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                requestMethod = if (hop == 0) method else "GET"
                setRequestProperty("User-Agent", userAgent)
                if (sameHost) headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (hop == 0 && body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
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

    private fun request(url: String, method: String, body: String?, headers: Map<String, String>): HttpResult = try {
        val (c, err) = open(url, method, body, headers)
        if (c == null) HttpResult(0, error = err ?: "bağlantı yok") else try {
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val out = ByteArrayOutputStream()
            stream?.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBody) return HttpResult(0, error = "yanıt çok büyük")
                }
            }
            HttpResult(code, out.toString(Charsets.UTF_8.name()))
        } finally {
            c.disconnect()
        }
    } catch (t: Throwable) {
        HttpResult(0, error = t.message ?: t.javaClass.simpleName)
    }

    override fun get(url: String, headers: Map<String, String>) = request(url, "GET", null, headers)
    override fun post(url: String, body: String, headers: Map<String, String>) = request(url, "POST", body, headers)

    override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? = try {
        val (c, err) = open(url, "GET", null, emptyMap())
        if (c == null) err ?: "bağlantı yok" else try {
            val code = c.responseCode
            if (code !in 200..299) return "HTTP $code"
            if (c.contentLengthLong > AppUpdate.MAX_ZIP) return "dosya çok büyük"
            dst.parentFile?.mkdirs()
            c.inputStream.use { input ->
                dst.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var last = 0L
                    while (true) {
                        if (Thread.interrupted()) return "iptal"
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > AppUpdate.MAX_ZIP) return "dosya çok büyük"
                        out.write(buf, 0, n)
                        if (total - last > (1 shl 20)) last = total.also { onBytes(total) }
                    }
                    onBytes(total)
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

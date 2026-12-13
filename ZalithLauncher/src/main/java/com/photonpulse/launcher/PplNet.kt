package com.photonpulse.launcher

import com.photonpulse.core.catalog.CatalogLimits
import com.photonpulse.core.catalog.CatalogNet
import com.photonpulse.core.catalog.HttpResult
import com.photonpulse.core.engine.Engine
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Katalog için küçük HTTP istemcisi. Yalnız https; yönlendirme izlenir (cdn.modrinth.com → depolama).
 * Kimlik ya da kişisel bilgi gönderilmez; User-Agent genel uygulama adıdır.
 */
object PplNet : CatalogNet {
    private const val UA = "PhotonPulseLauncher/${Engine.VERSION} (Android)"

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "yalnız https" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }
    }

    override fun get(url: String): HttpResult = try {
        val c = open(url)
        try {
            val code = c.responseCode
            val body = if (code in 200..299) c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else ""
            HttpResult(code, body)
        } finally {
            c.disconnect()
        }
    } catch (t: Throwable) {
        HttpResult(0, error = t.message ?: t.javaClass.simpleName)
    }

    override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? = try {
        val c = open(url)
        try {
            val code = c.responseCode
            if (code !in 200..299) return "HTTP $code"
            dst.parentFile?.mkdirs()
            c.inputStream.use { input ->
                dst.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        if (Thread.interrupted()) return "iptal"
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        if (total > CatalogLimits.MAX_MOD_BYTES) return "dosya çok büyük"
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

package com.photonpulse.core.music

import com.photonpulse.core.Security
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

/**
 * 7.3 Spotify Connect istemcisi (engelleyen çağrılar; Android tarafı tek bir arka plan iş parçacığından çağırır).
 * Giriş: [beginLogin] 127.0.0.1'de dinler ve izin adresini verir, uygulama adresi tarayıcıda açar, [awaitLogin] Spotify'ın
 * geri dönüşünü bekler ve kodu PKCE doğrulayıcısıyla belirtece çevirir. Belirteçler [Store] ile şifreli saklanır.
 * Masaüstü launcher/src/spotify.cpp Connect ile aynı akış; SpotifyTest yerel sahte Spotify ile uçtan uca dener.
 */
class SpotifyClient(
    private val store: Store,
    private val accounts: String = Spotify.ACCOUNTS,
    private val api: String = Spotify.API,
    private val http: Http = UrlHttp(),
    private val nowSec: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    interface Store {
        fun load(): String?
        fun save(text: String)
        fun delete()
    }

    fun interface Http {
        /** (durum, gövde); bağlantı hatasında durum 0. */
        fun send(method: String, url: String, body: String?, contentType: String?, headers: Map<String, String>): Pair<Int, String>
    }

    /** Sonuç: hata anahtarı (ppl_sp_err_*) ve ayrıntı; başarıda null. */
    data class Fail(val key: String, val detail: String = "")

    @Volatile var clientId: String = ""
        private set
    @Volatile private var tok = Spotify.Tokens()
    val linked get() = tok.refresh.isNotEmpty() && Spotify.clientIdOk(clientId)

    /** Client ID'yi ayarlar ve kayıtlı girişi yükler. Kimlik değiştiyse eski giriş silinir. */
    @Synchronized fun configure(id: String) {
        val saved = runCatching { store.load() }.getOrNull()?.let(Spotify::tokensFromJson)
        tok = when {
            saved == null -> Spotify.Tokens()
            saved.first == id -> saved.second
            else -> { runCatching { store.delete() }; Spotify.Tokens() }
        }
        clientId = id
    }

    @Synchronized fun logout() {
        tok = Spotify.Tokens()
        runCatching { store.delete() }
    }

    class Login internal constructor(val url: String, internal val server: ServerSocket, internal val verifier: String,
                                     internal val state: String, internal val redirect: String) {
        @Volatile internal var closed = false
        fun cancel() { closed = true; runCatching { server.close() } }
    }

    /** Yerel dinleyiciyi açar (önce 43819, doluysa boş port). Client ID yoksa null. */
    fun beginLogin(): Login? {
        if (!Spotify.clientIdOk(clientId)) return null
        val lo = InetAddress.getByName("127.0.0.1")
        val server = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(lo, Spotify.REDIRECT_PORT), 4) } }
            .recoverCatching { ServerSocket(0, 4, lo) }.getOrNull() ?: return null
        val redirect = Spotify.redirectUri(server.localPort)
        val verifier = Spotify.randomToken(48)
        val state = Spotify.randomToken(16)
        return Login(Spotify.authorizeUrl(clientId, redirect, Spotify.pkceChallenge(verifier), state, accounts), server, verifier, state, redirect)
    }

    /** Spotify'ın geri dönüşünü bekler (en çok [timeoutMs]); kodu belirtece çevirir. Başarıda null. */
    fun awaitLogin(l: Login, timeoutMs: Long = 5 * 60_000L): Fail? {
        val until = System.currentTimeMillis() + timeoutMs
        var code: String? = null
        try {
            l.server.soTimeout = 500
            while (code == null) {
                if (l.closed) return Fail("ppl_sp_err_cancelled")
                if (System.currentTimeMillis() > until) return Fail("ppl_sp_err_timeout")
                val s = try { l.server.accept() } catch (_: SocketTimeoutException) { continue }
                s.use { sock ->
                    sock.soTimeout = 3000
                    val line = runCatching { sock.getInputStream().bufferedReader(Charsets.ISO_8859_1).readLine().orEmpty() }.getOrDefault("")
                    when (val r = Spotify.parseCallback(line, l.state)) {
                        is Spotify.Callback.NotOurs -> Unit  // favicon vb.
                        is Spotify.Callback.Code -> { reply(sock, true); code = r.code }
                        is Spotify.Callback.Err -> {
                            reply(sock, false)
                            if (r.key != "ppl_sp_err_state") return Fail(r.key, r.detail)  // eski sekme: beklemeye devam
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            return if (l.closed) Fail("ppl_sp_err_cancelled") else Fail("ppl_sp_err_listen", t.message.orEmpty())
        } finally {
            runCatching { l.server.close() }
        }
        val (st, body) = http.send("POST", "$accounts/api/token",
            "grant_type=authorization_code&code=${enc(code!!)}&redirect_uri=${enc(l.redirect)}&client_id=${enc(clientId)}&code_verifier=${enc(l.verifier)}",
            "application/x-www-form-urlencoded", emptyMap())
        if (st == 0) return Fail("ppl_sp_err_network")
        return when (val r = Spotify.parseToken(body, nowSec())) {
            is Spotify.TokenResult.Err -> Fail(r.key, r.detail)
            is Spotify.TokenResult.Ok -> if (r.t.refresh.isEmpty()) Fail("ppl_sp_err_read") else { setTokens(r.t); null }
        }
    }

    private fun reply(sock: java.net.Socket, ok: Boolean) = runCatching {
        val msg = if (ok) "Spotify bağlandı. Bu sekmeyi kapatıp PPL'e dönebilirsin.<br>Spotify connected. You can close this tab and return to PPL."
        else "Spotify bağlanamadı / Spotify connection failed."
        val body = ("<!doctype html><meta charset=utf-8><meta name=viewport content=\"width=device-width\"><title>PPL</title>" +
            "<body style=\"font-family:sans-serif;background:#181A20;color:#F4F1EA;text-align:center;padding-top:30vh\">" +
            "<h2>Photon Pulse Launcher &middot; Spotify</h2><p>$msg</p></body>").toByteArray()
        sock.getOutputStream().apply {
            write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\n" +
                "Content-Length: ${body.size}\r\n\r\n").toByteArray())
            write(body); flush()
        }
    }

    @Synchronized private fun setTokens(t: Spotify.Tokens) {
        tok = t
        runCatching { store.save(Spotify.tokensToJson(clientId, t)) }
    }

    /** Erişim belirteci (gerekirse yenilenmiş). */
    private fun access(force: Boolean): Pair<String?, Fail?> {
        val t = tok
        if (t.refresh.isEmpty()) return null to Fail("ppl_sp_err_not_linked")
        if (!force && t.access.isNotEmpty() && t.expiresAt - nowSec() > 60) return t.access to null
        val (st, body) = http.send("POST", "$accounts/api/token",
            "grant_type=refresh_token&refresh_token=${enc(t.refresh)}&client_id=${enc(clientId)}", "application/x-www-form-urlencoded", emptyMap())
        if (st == 0) return null to Fail("ppl_sp_err_network")
        return when (val r = Spotify.parseToken(body, nowSec(), t)) {
            is Spotify.TokenResult.Ok -> { setTokens(r.t); r.t.access to null }
            is Spotify.TokenResult.Err -> {
                if (r.revoked || st == 400 || st == 401) logout()
                null to Fail(r.key, r.detail)
            }
        }
    }

    /** Web API çağrısı; 401'de bir kez yenileyip yeniden dener. Dönüş (durum, gövde) ya da hata. */
    fun call(method: String, path: String, body: String = ""): Pair<Pair<Int, String>?, Fail?> {
        for (attempt in 0..1) {
            val (a, f) = access(attempt == 1)
            if (a == null) return null to f
            val r = http.send(method, api + path, if (method == "GET") null else body, if (method == "GET") null else "application/json",
                mapOf("Authorization" to "Bearer $a"))
            if (r.first == 401 && attempt == 0) continue
            return r to null
        }
        return null to Fail("ppl_sp_err_expired")
    }

    data class Snapshot(val player: Spotify.Player? = null, val devices: List<Spotify.Device>? = null, val fail: Fail? = null)

    fun poll(withDevices: Boolean): Snapshot {
        val (r, f) = call("GET", "/me/player?additional_types=episode")
        if (r == null) return Snapshot(fail = f)
        if (r.first != 200 && r.first != 204) return Snapshot(fail = Spotify.apiError(r.first, r.second).let { Fail(it.first, it.second) })
        val p = Spotify.parsePlayer(if (r.first == 204) "" else r.second) ?: return Snapshot(fail = Fail("ppl_sp_err_read"))
        if (!withDevices) return Snapshot(p)
        val (d, _) = call("GET", "/me/player/devices")
        return Snapshot(p, d?.takeIf { it.first == 200 }?.let { Spotify.parseDevices(it.second) })
    }

    fun devices(): List<Spotify.Device>? = call("GET", "/me/player/devices").first?.takeIf { it.first == 200 }?.let { Spotify.parseDevices(it.second) }

    /** Komutu uygular. Etkin cihaz yokken oynat: bu telefona (ya da ilk cihaza) aktarıp çalar. Başarıda null. */
    fun command(c: Spotify.Cmd, cur: Spotify.Player, known: List<Spotify.Device>): Fail? {
        val req = Spotify.buildRequest(c, cur) ?: return null
        val (r, f) = call(req.method, req.path, req.body)
        if (r == null) return f
        var st = r.first
        var body = r.second
        if (st == 404 && c.kind == Spotify.Kind.TOGGLE) {
            val pick = Spotify.pickDevice(known.ifEmpty { devices().orEmpty() })
            if (pick != null) {
                val t = Spotify.buildRequest(Spotify.Cmd(Spotify.Kind.TRANSFER, s = pick.id), cur)!!
                val (r2, f2) = call(t.method, t.path, t.body)
                if (r2 == null) return f2
                st = r2.first; body = r2.second
            }
        }
        return if (st in 200..299) null else Spotify.apiError(st, body).let { Fail(it.first, it.second) }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** JDK HttpURLConnection (Android'de aynı API). Yalnız https; http yalnız 127.0.0.1 (testteki sahte Spotify). */
    class UrlHttp(private val userAgent: String = "PhotonPulseLauncher (Android)") : Http {
        override fun send(method: String, url: String, body: String?, contentType: String?, headers: Map<String, String>): Pair<Int, String> = try {
            if (Security.checkUrl(null, url, null) != null) 0 to "" else {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 15_000; readTimeout = 20_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", userAgent)
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                    if (body != null) {
                        doOutput = true
                        contentType?.let { setRequestProperty("Content-Type", it) }
                        val b = body.toByteArray()
                        setFixedLengthStreamingMode(b.size)  // boş gövde: Content-Length: 0 (PUT/POST için gerekli)
                        outputStream.use { it.write(b) }
                    }
                }
                try {
                    val code = c.responseCode
                    val stream = if (code in 200..299) c.inputStream else c.errorStream
                    val out = ByteArrayOutputStream()
                    stream?.use { input ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > 1 shl 20) break  // Spotify yanıtları küçük
                        }
                    }
                    code to out.toString(Charsets.UTF_8.name())
                } finally {
                    c.disconnect()
                }
            }
        } catch (_: Throwable) {
            0 to ""
        }
    }
}

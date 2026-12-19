package com.photonpulse.core.music

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * 7.3 Spotify Connect (Android; masaüstü launcher/src/spotify.* ile aynı kurallar). Spotify'ı (telefondaki, bilgisayardaki
 * ya da hoparlördeki Spotify) Spotify Web API ile yönetir; ses PPL'den geçmez.
 *
 * Kendi Client ID: Şubat 2026'dan beri Spotify'ın kişisel (Personal) uygulamaları yalnız Premium hesaplarla ve uygulama
 * başına en çok 5 kullanıcıyla çalışır; ortak bir PPL kimliği 5 kişide dolardı. Gizli anahtar yok: giriş PKCE (RFC 7636).
 * Geri dönüş http://127.0.0.1:43819/callback (masaüstüyle aynı adres: kullanıcı Spotify panelinde tek adres kaydeder;
 * 'localhost' Spotify'da yasak, PKCE'de loopback portu yok sayılır, yol aynı olmalı).
 *
 * Bu dosya saf Kotlin'dir (Android'e bağlı değil): ayrıştırıcılar ve istek kurucu SpotifyTest'te birim testli.
 * Hata metinleri ppl_sp_err_* dize anahtarlarıdır; arayüz çevirir.
 */
object Spotify {
    const val REDIRECT_PORT = 43819
    const val REDIRECT_PATH = "/callback"
    const val SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing"
    const val DASHBOARD = "https://developer.spotify.com/dashboard"
    const val ACCOUNTS = "https://accounts.spotify.com"
    const val API = "https://api.spotify.com/v1"

    fun redirectUri(port: Int) = "http://127.0.0.1:$port$REDIRECT_PATH"
    private val HEX32 = Regex("[0-9a-fA-F]{32}")
    fun clientIdOk(id: String) = HEX32.matches(id)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun authorizeUrl(clientId: String, redirect: String, challenge: String, state: String, accounts: String = ACCOUNTS) =
        "$accounts/authorize?client_id=${enc(clientId)}&response_type=code&redirect_uri=${enc(redirect)}&scope=${enc(SCOPES)}" +
            "&code_challenge_method=S256&code_challenge=${enc(challenge)}&state=${enc(state)}"

    private val rng = SecureRandom()
    private fun b64url(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    fun randomToken(bytes: Int): String = ByteArray(bytes).also(rng::nextBytes).let(::b64url)
    fun pkceChallenge(verifier: String): String = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    sealed class Callback {
        data class Code(val code: String) : Callback()
        /** key: ppl_sp_err_* anahtarı; detail: Spotify'ın hata kodu (çevrilmez). */
        data class Err(val key: String, val detail: String = "") : Callback()
        object NotOurs : Callback()
    }

    /** Tarayıcının yerel sunucuya getirdiği istek satırı: "GET /callback?code=..&state=.. HTTP/1.1". */
    fun parseCallback(line: String, state: String): Callback {
        val want = "GET $REDIRECT_PATH?"
        if (!line.startsWith(want)) return Callback.NotOurs
        val end = line.indexOf(' ', want.length).takeIf { it > 0 } ?: return Callback.Err("ppl_sp_err_no_code")
        val kv = HashMap<String, String>()
        for (part in line.substring(want.length, end).split('&')) {
            val eq = part.indexOf('=')
            if (eq > 0) kv[part.substring(0, eq)] = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault("")
        }
        kv["error"]?.let { return if (it == "access_denied") Callback.Err("ppl_sp_err_denied") else Callback.Err("ppl_sp_err_spotify", it) }
        if (state.isEmpty() || kv["state"] != state) return Callback.Err("ppl_sp_err_state")
        val code = kv["code"].orEmpty()
        if (code.isEmpty() || code.length > 4096) return Callback.Err("ppl_sp_err_no_code")
        return Callback.Code(code)
    }

    data class Tokens(val access: String = "", val refresh: String = "", val expiresAt: Long = 0)

    sealed class TokenResult {
        data class Ok(val t: Tokens) : TokenResult()
        data class Err(val key: String, val detail: String = "", val revoked: Boolean = false) : TokenResult()
    }

    /** /api/token yanıtı. Yanıtta refresh_token yoksa [old] korunur (Spotify yenilemede her zaman yenisini vermez). */
    fun parseToken(body: String, nowSec: Long, old: Tokens = Tokens()): TokenResult {
        val o = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return TokenResult.Err("ppl_sp_err_read")
        val err = o.str("error")
        if (err.isNotEmpty()) return when (err) {
            "invalid_grant" -> TokenResult.Err("ppl_sp_err_expired", revoked = true)
            "invalid_client" -> TokenResult.Err("ppl_sp_err_client")
            else -> TokenResult.Err("ppl_sp_err_spotify", o.str("error_description").ifEmpty { err })
        }
        val access = o.str("access_token")
        if (access.isEmpty() || access.length > 4096) return TokenResult.Err("ppl_sp_err_read")
        val exp = (o.get("expires_in")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong ?: 3600L).coerceIn(60, 86400)
        return TokenResult.Ok(Tokens(access, o.str("refresh_token").ifEmpty { old.refresh }, nowSec + exp))
    }

    fun tokensToJson(clientId: String, t: Tokens): String = JsonObject().apply {
        addProperty("clientId", clientId); addProperty("refresh", t.refresh); addProperty("access", t.access); addProperty("expiresAt", t.expiresAt)
    }.toString()

    /** (clientId, tokens) ya da bozuk/boşsa null. */
    fun tokensFromJson(text: String): Pair<String, Tokens>? = runCatching {
        val o = JsonParser.parseString(text).asJsonObject
        val t = Tokens(o.str("access"), o.str("refresh"), o.get("expiresAt")?.asLong ?: 0)
        if (t.refresh.isEmpty()) null else o.str("clientId") to t
    }.getOrNull()

    data class Device(
        val id: String = "", val name: String = "", val type: String = "",
        val active: Boolean = false, val restricted: Boolean = false, val canVolume: Boolean = true, val volume: Int = -1,
    )

    data class Player(
        val has: Boolean = false, val playing: Boolean = false, val shuffle: Boolean = false,
        /** off | context | track */
        val repeat: String = "off",
        val itemType: String = "",
        val title: String = "", val artist: String = "", val album: String = "", val uri: String = "",
        val progressMs: Long = 0, val durationMs: Long = 0,
        val device: Device = Device(),
    )

    private fun JsonObject.str(k: String): String = get(k)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    private fun JsonObject.bool(k: String): Boolean = get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false
    private fun JsonObject.num(k: String): Long? = get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong
    private fun JsonElement?.obj(): JsonObject? = this?.takeIf { it.isJsonObject }?.asJsonObject

    private fun device(o: JsonObject) = Device(
        id = o.str("id"), name = o.str("name"), type = o.str("type"), active = o.bool("is_active"), restricted = o.bool("is_restricted"),
        canVolume = !(o.get("supports_volume")?.let { it.isJsonPrimitive && !it.asBoolean } ?: false),
        volume = o.num("volume_percent")?.toInt() ?: -1,
    )

    /** /me/player gövdesi; boş gövde (204) = etkin oynatma yok. Bozuksa null. */
    fun parsePlayer(body: String): Player? {
        if (body.isBlank()) return Player()
        val o = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val it0 = o.get("item").obj()
        val type = o.str("currently_playing_type").ifEmpty { "unknown" }
        var title = it0?.str("name").orEmpty()
        var artist = ""
        var album = ""
        if (it0 != null) {
            if (it0.str("type") == "episode") {
                artist = it0.get("show").obj()?.str("name").orEmpty(); album = artist
            } else {
                artist = it0.get("artists")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.mapNotNull { a -> a.obj()?.str("name")?.takeIf { n -> n.isNotEmpty() } }?.joinToString(", ").orEmpty()
                album = it0.get("album").obj()?.str("name").orEmpty()
            }
        } else if (type == "ad") title = "Reklam"
        val dur = (it0?.num("duration_ms") ?: 0).coerceAtLeast(0)
        val prog = (o.num("progress_ms") ?: 0).coerceAtLeast(0).let { if (dur > 0) it.coerceAtMost(dur) else it }
        val rep = o.str("repeat_state").takeIf { it in setOf("off", "context", "track") } ?: "off"
        return Player(true, o.bool("is_playing"), o.bool("shuffle_state"), rep, type, title, artist, album, it0?.str("uri").orEmpty(),
            prog, dur, o.get("device").obj()?.let(::device) ?: Device())
    }

    fun parseDevices(body: String): List<Device>? = runCatching {
        JsonParser.parseString(body).asJsonObject.getAsJsonArray("devices")
            .mapNotNull { it.obj()?.let(::device) }.filter { it.id.isNotEmpty() && it.name.isNotEmpty() }.take(32)
    }.getOrNull()

    /** API hatası -> ppl_sp_err_* anahtarı (detay ayrı). */
    fun apiError(status: Int, body: String): Pair<String, String> {
        val o = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
        val e = o?.get("error").obj()
        val msg = e?.str("message").orEmpty()
        val reason = e?.str("reason").orEmpty()
        val low = msg.lowercase()
        return when {
            status == 0 -> "ppl_sp_err_network" to ""
            reason == "PREMIUM_REQUIRED" || "premium" in low -> "ppl_sp_err_premium" to ""
            reason == "NO_ACTIVE_DEVICE" || status == 404 -> "ppl_sp_err_no_device" to ""
            status == 403 && ("not registered" in low || "user may not" in low || "developer" in low) -> "ppl_sp_err_not_registered" to ""
            status == 403 -> "ppl_sp_err_rejected" to ""
            status == 401 -> "ppl_sp_err_expired" to ""
            status == 429 -> "ppl_sp_err_rate" to ""
            else -> "ppl_sp_err_http" to (status.toString() + if (msg.isNotEmpty()) ": $msg" else "")
        }
    }

    enum class Kind { TOGGLE, NEXT, PREV, VOLUME, VOLUME_STEP, SEEK, SHUFFLE, REPEAT, TRANSFER, REFRESH }
    data class Cmd(val kind: Kind, val n: Int = 0, val s: String = "")
    data class Req(val method: String, val path: String, val body: String = "")

    /** Komut -> Web API isteği (saf). [cur]: son bilinen durum. Kurulamıyorsa null. */
    fun buildRequest(c: Cmd, cur: Player): Req? = when (c.kind) {
        Kind.TOGGLE -> Req("PUT", if (cur.has && cur.playing) "/me/player/pause" else "/me/player/play")
        Kind.NEXT -> Req("POST", "/me/player/next")
        Kind.PREV -> Req("POST", "/me/player/previous")
        Kind.VOLUME -> Req("PUT", "/me/player/volume?volume_percent=${c.n.coerceIn(0, 100)}")
        Kind.VOLUME_STEP -> if (cur.device.volume < 0) null else Req("PUT", "/me/player/volume?volume_percent=${(cur.device.volume + c.n).coerceIn(0, 100)}")
        Kind.SEEK -> Req("PUT", "/me/player/seek?position_ms=${c.n.coerceAtLeast(0)}")
        Kind.SHUFFLE -> Req("PUT", "/me/player/shuffle?state=${!cur.shuffle}")
        Kind.REPEAT -> Req("PUT", "/me/player/repeat?state=" + when (cur.repeat) { "off" -> "context"; "context" -> "track"; else -> "off" })
        Kind.TRANSFER -> if (c.s.isEmpty() || c.s.length > 128 || '"' in c.s || '\\' in c.s) null
            else Req("PUT", "/me/player", """{"device_ids":["${c.s}"],"play":true}""")
        Kind.REFRESH -> null
    }

    /** Aynı şarkı için değişmeyen kimlik (oyun içi kutu yalnız şarkı değişince açılsın). */
    fun trackSerial(p: Player): Int = (p.uri.ifEmpty { p.artist + "\t" + p.title }).hashCode()

    /** Etkin cihaz yokken oynat: önce bu telefon ("Smartphone"), yoksa ilk kısıtsız cihaz. */
    fun pickDevice(devices: List<Device>, preferType: String = "Smartphone"): Device? =
        devices.filterNot { it.restricted }.let { d -> d.firstOrNull { it.type == preferType } ?: d.firstOrNull() }
}

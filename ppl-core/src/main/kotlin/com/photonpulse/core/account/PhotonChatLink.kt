package com.photonpulse.core.account

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.photonpulse.core.update.UpdateNet

/**
 * PhotonChat cihaz bağlantısı (masaüstü accounts.cpp pc_request / pc_verify ile aynı akış ve uç noktalar):
 *  1. "12345" ya da "12345@https://sunucu": kod 5 hanedir; sunucu yazılmadıysa köprüden bulunur
 *     (GET {köprü}/registry/lookup/{kod} -> serverUrl).
 *  2. GET {sunucu}/lookup/{kod} -> fipId + name (uygulama açık olmalı).
 *  3. POST {sunucu}/device-link/{fipId}: bağlantı isteği; kullanıcı PhotonChat uygulamasında onaylar.
 *  4. POST {sunucu}/device-link/{fipId}/verify: uygulamanın gösterdiği kod; 3 yanlışta sunucu cihazı engeller.
 * Hata metinleri ppl_pc_err_* anahtarlarıdır (arayüz çevirir). Ağ yalnız kullanıcı bir işlem başlatınca kullanılır.
 */
class PhotonChatLink(private val net: UpdateNet, private val bridge: String = BRIDGE) {
    data class Link(val server: String, val code: String, val ownerFip: String, val ownerName: String)

    sealed interface Res<out T> {
        data class Ok<T>(val value: T) : Res<T>
        /** key: ppl_pc_err_*; detail: HTTP kodu ya da ağ hatası (gösterim için). */
        data class Err(val key: String, val detail: String = "") : Res<Nothing>
    }

    data class Verify(val ok: Boolean, val attempts: Int)

    companion object {
        const val BRIDGE = "https://photon-chat.onrender.com"
        const val LAUNCHER_NAME = "Photon Pulse Launcher (PPL) Android"
        private val CODE = Regex("^[0-9]{5}$")

        fun parseAddress(address: String): Pair<String, String?>? {
            val a = address.trim()
            val at = a.indexOf('@')
            val code = (if (at >= 0) a.substring(0, at) else a).trim()
            if (!CODE.matches(code)) return null
            if (at < 0) return code to null
            var server = a.substring(at + 1).trim().trimEnd('/')
            if (server.isEmpty()) return null
            if (!server.startsWith("https://") && !server.startsWith("http://")) server = "https://$server"
            return code to server
        }

        private fun clip(s: String, n: Int) = if (s.length > n) s.substring(0, n) else s
        private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }

    private val json = mapOf("Content-Type" to "application/json", "Accept" to "application/json")

    private fun obj(body: String): JsonObject? = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
    private fun JsonObject.str(k: String) = get(k)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    fun request(address: String, deviceFip: String): Res<Link> {
        val (code, given) = parseAddress(address) ?: return Res.Err("ppl_pc_err_code")
        val server = given ?: run {
            val r = net.get("$bridge/registry/lookup/$code", json)
            if (r.status == 404) return Res.Err("ppl_pc_err_not_registered")
            val o = obj(r.body)
            if (!r.ok || o == null) return Res.Err("ppl_pc_err_bridge", r.describe())
            o.str("serverUrl").trimEnd('/').ifEmpty { return Res.Err("ppl_pc_err_bridge", "serverUrl") }
        }
        if (!server.startsWith("https://") && !server.startsWith("http://127.0.0.1") && !server.startsWith("http://localhost"))
            return Res.Err("ppl_pc_err_https")
        val r = net.get("$server/lookup/$code", json)
        if (r.status == 404) return Res.Err("ppl_pc_err_offline")
        val u = obj(r.body)
        if (!r.ok || u == null) return Res.Err("ppl_pc_err_server", r.describe())
        val fip = clip(u.str("fipId"), 128)
        if (fip.isEmpty()) return Res.Err("ppl_pc_err_server", "fipId")
        val body = JsonObject().apply {
            addProperty("requesterFipId", deviceFip); addProperty("requesterName", LAUNCHER_NAME)
            addProperty("requesterServerUrl", ""); addProperty("actor", deviceFip)
        }.toString()
        val p = net.post("$server/device-link/${enc(fip)}", body, json)
        return when {
            p.status == 403 -> Res.Err("ppl_pc_err_blocked")
            p.status == 429 -> Res.Err("ppl_pc_err_busy")
            !p.ok -> Res.Err("ppl_pc_err_server", p.describe())
            else -> Res.Ok(Link(server, code, fip, clip(u.str("name"), 100)))
        }
    }

    fun verify(l: Link, deviceFip: String, deviceId: String, code: String): Res<Verify> {
        val c = code.trim()
        if (c.isEmpty() || c.length > 32) return Res.Err("ppl_pc_err_verify_code")
        val body = JsonObject().apply {
            addProperty("requesterFipId", deviceFip); addProperty("code", c)
            addProperty("actor", deviceFip); addProperty("deviceId", deviceId)
        }.toString()
        val r = net.post("${l.server}/device-link/${enc(l.ownerFip)}/verify", body, json)
        if (r.status == 404) return Res.Err("ppl_pc_err_expired")
        val o = obj(r.body)
        if (!r.ok || o == null) return Res.Err("ppl_pc_err_server", r.describe())
        val ok = o.get("ok")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false
        val attempts = o.get("attempts")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt ?: 0
        return Res.Ok(Verify(ok, attempts))
    }
}

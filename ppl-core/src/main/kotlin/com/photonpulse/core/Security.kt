package com.photonpulse.core

import java.net.URI
import java.util.Locale

/**
 * v6.2 güvenlik duvarları (masaüstü `launcher/src/secure.cpp` ile aynı kurallar): dosya adı, adres ve yönlendirme
 * politikası, katalog kısa komut süzgeci ve günlük maskesi. Şüpheli girdi düzeltilmez, reddedilir.
 */
object Security {
    private fun lower(s: String) = s.lowercase(Locale.ROOT)

    private val DEVICES = setOf("con", "prn", "aux", "nul", "conin$", "conout$", "clock$")

    /** Tek yol parçası: boş değil, ≤255, kontrol ve / \ : * ? " < > | yok, "."/".." değil, nokta/boşlukla bitmez, aygıt adı değil. */
    fun safeName(n: String): Boolean {
        if (n.isEmpty() || n.length > 255 || n == "." || n == "..") return false
        if (n.any { it.code < 0x20 || it.code == 0x7f || it in "/\\:*?\"<>|" }) return false
        if (n.endsWith('.') || n.endsWith(' ') || n.startsWith(' ')) return false
        val base = lower(n.substringBefore('.'))
        if (base in DEVICES) return false
        return !(base.length == 4 && (base.startsWith("com") || base.startsWith("lpt")) && base[3].isDigit())
    }

    /** Adresin ana makinesi (küçük harf); kullanıcı bilgisi (@), boşluk/kontrol karakteri ya da https/http dışı şema: null. */
    fun host(url: String): String? {
        if (url.length > 8192 || url.any { it.code <= 0x20 || it.code == 0x7f || it in "\\\"<>`" }) return null
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        val auth = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        if (auth.isEmpty() || '@' in auth) return null
        val h = if (auth.startsWith("[")) auth.substringBefore(']') + "]" else auth.substringBefore(':')
        val port = if (auth.startsWith("[")) auth.substringAfter("]", "").removePrefix(":") else auth.substringAfter(':', "")
        if (port.isNotEmpty() && (port.length > 5 || !port.all { it.isDigit() })) return null
        return h.takeIf { it.isNotEmpty() && it != "]" }?.let(::lower)
    }

    fun hostMatches(host: String?, suffix: String): Boolean {
        if (host.isNullOrEmpty()) return false
        val s = lower(suffix)
        return host == s || host.endsWith(".$s")
    }

    private fun localHost(h: String): Boolean {
        if (h == "localhost") return true
        val p = h.split('.')
        if (p.size != 4 || p.any { it.isEmpty() || it.length > 3 || !it.all(Char::isDigit) || it.toInt() > 255 }) return false
        val a = p[0].toInt(); val b = p[1].toInt()
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    /**
     * İstek/yönlendirme hedefi: yalnızca https (http yalnızca localhost/özel IPv4), https'ten http'ye düşüş yok,
     * [pinHost] verilmişse hedef o alan ya da alt alanı olmalı. Hata metni ya da null.
     */
    fun checkUrl(from: String?, url: String, pinHost: String? = null): String? {
        val h = host(url) ?: return "güvensiz adres reddedildi"
        if (!url.startsWith("https://") && !localHost(h)) return "yalnız https"
        if (from != null && from.startsWith("https://") && !url.startsWith("https://")) return "https'ten http'ye yönlendirme reddedildi"
        if (pinHost != null && !hostMatches(h, pinHost)) return "izin verilmeyen sunucu: $h"
        return null
    }

    /** Location başlığını mutlak adrese çevirir (file:, data: gibi şemalar: null). */
    fun resolveLocation(base: String, location: String): String? {
        if (location.isEmpty() || location.length > 8192) return null
        if (location.startsWith("https://") || location.startsWith("http://")) return location
        val colon = location.indexOf(':')
        if (colon >= 0 && location.indexOfAny(charArrayOf('/', '?', '#')).let { it < 0 || colon < it } && !location.startsWith("//")) return null
        return runCatching { URI(base).resolve(location).toString() }.getOrNull()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    private val BANNED_CMDS = setOf(
        "op", "deop", "ban", "ban-ip", "banip", "pardon", "pardon-ip", "kick", "stop", "restart", "reload", "rl", "plugman",
        "whitelist", "save-off", "save-all", "difficulty", "gamerule", "execute", "function", "datapack", "data", "fill",
        "clone", "setblock", "summon", "kill", "clear", "give", "item", "enchant", "effect", "attribute", "scoreboard",
        "tag", "team", "trigger", "tellraw", "title", "worldborder", "forceload", "setworldspawn", "spreadplayers",
        "pay", "eco", "economy", "money", "balance-set", "sudo", "lp", "luckperms", "perm", "perms", "pex", "permissions",
        "manuadd", "deluser", "password", "changepassword", "changepass", "unregister", "delhome", "delwarp", "remove",
        "trust", "untrust", "abandonclaim", "abandonallclaims", "transferclaim", "trade", "sell", "sellall", "ah", "auction",
        "transfer", "ignore", "mail", "msg", "tell", "w", "r", "reply", "me", "say", "broadcast", "bc", "pv", "vault",
        "console", "rcon", "sk", "skript", "script", "js", "eval",
    )

    /** Katalog paketinden gelen kısa komut: yönetici/ekonomi/yıkıcı komutlar ve § reddedilir. Reddetme nedeni ya da null. */
    fun unsafePackCommand(cmd: String): String? {
        if (cmd.length < 2 || cmd[0] != '/') return "komut / ile başlamalı"
        if ('§' in cmd) return "§ biçim kodu"
        var verb = lower(cmd.substring(1).substringBefore(' '))
        verb = verb.substringAfter(':')
        if (!verb.all { it.isLetterOrDigit() && it.code < 0x80 || it == '_' || it == '-' }) return "komut adı yalnızca harf/rakam olmalı"
        return if (verb in BANNED_CMDS) "pakette izin verilmeyen komut: /$verb" else null
    }

    private val SECRET_KEYS = listOf("access_token", "refresh_token", "id_token", "accessToken", "refreshToken", "clientToken",
        "mcToken", "msRefresh", "mineskinKey", "apiKey", "api_key", "secret", "password", "device_code", "client_secret")
    private val BEARER = Regex("(?i)(bearer\\s+)[A-Za-z0-9\\-._~+/=]+")
    private val ACCESS_ARG = Regex("(--accessToken[\\s=]+)[^\\s\"'&,;}\\]]+")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]*\\.[A-Za-z0-9_-]*\\.[A-Za-z0-9_.-]*")
    private val KEYED = Regex("(?i)(?<![A-Za-z0-9_])(" + SECRET_KEYS.joinToString("|") { Regex.escape(it) } +
        ")([\"']?\\s*[:=]\\s*)(\"(?:[^\"\\\\]|\\\\.)*\"|'[^']*'|[^\\s&,;}\\]\"']+)")

    /** Günlük maskesi: Bearer jetonları, --accessToken değeri, JWT'ler ve bilinen gizli alanlar "***" olur. */
    fun redact(text: String): String {
        var s = BEARER.replace(text) { it.groupValues[1] + "***" }
        s = ACCESS_ARG.replace(s) { it.groupValues[1] + "***" }
        s = KEYED.replace(s) { m ->
            val v = m.groupValues[3]
            val masked = when { v.startsWith("\"") -> "\"***\""; v.startsWith("'") -> "'***'"; else -> "***" }
            m.groupValues[1] + m.groupValues[2] + masked
        }
        return JWT.replace(s) { if (it.value.length >= 20) "eyJ***" else it.value }
    }
}

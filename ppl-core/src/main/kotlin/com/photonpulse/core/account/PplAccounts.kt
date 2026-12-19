package com.photonpulse.core.account

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * v7.0 Android hesap ekranı: masaüstü PPL'deki (launcher/src/accounts.h) 5 hesap türünün aynısı.
 *   Şifresiz   : yalnız oyuncu adı (çevrimdışı oturum)
 *   Şifreli    : ad + yerel şifre (PBKDF2-HMAC-SHA256, 100 000 tur; şifre hiçbir yere gönderilmez)
 *   Mail       : e-posta + ad + yerel şifre (e-posta yalnız tanıma etiketi, gönderilmez)
 *   Microsoft  : Zalith'in Microsoft girişi (masaüstüyle aynı PPL Azure kimliği)
 *   PhotonChat : PhotonChat hesabına cihaz bağlantısı (KOD@sunucu, uygulamada onay + doğrulama kodu)
 * Oyun hesabının kendisi Zalith'in hesap veritabanındadır (Microsoft dışındakiler yerel hesap); buradaki dosya yalnız
 * PPL'in ek bilgisini (tür, e-posta, şifre özeti, PhotonChat bağlantısı) Zalith hesap kimliğine (uniqueUUID) bağlar.
 */
enum class AccType(val key: String) {
    OFFLINE("offline"), PASSWORD("password"), MAIL("mail"), MICROSOFT("microsoft"), PHOTONCHAT("photonchat");

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.key == key } ?: OFFLINE
    }
}

data class AccMeta(
    val type: AccType = AccType.OFFLINE,
    val email: String = "",
    val salt: String = "",
    val hash: String = "",
    val pcOwner: String = "",
    val pcOwnerName: String = "",
    val pcServer: String = "",
    val pcCode: String = "",
) {
    val locked get() = type == AccType.PASSWORD || type == AccType.MAIL
}

object AccRules {
    const val PBKDF_ITER = 100_000  // masaüstü kPbkdfIter ve oyun içi hesap ekranı ile aynı
    private val NAME = Regex("^[A-Za-z0-9_]{3,16}$")
    private val rnd = SecureRandom()

    fun validName(n: String) = NAME.matches(n)

    /** Masaüstü valid_email ile aynı kural. */
    fun validEmail(e: String): Boolean {
        val at = e.indexOf('@')
        if (at <= 0 || e.indexOf('@', at + 1) >= 0 || e.length > 254) return false
        val dot = e.indexOf('.', at + 2)
        if (dot < 0 || dot + 1 >= e.length) return false
        return e.none { it == ' ' || it.code < 0x21 }
    }

    fun validPassword(p: CharArray) = p.size in 6..64

    fun randomHex(bytes: Int): String = ByteArray(bytes).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    /** Masaüstü pbkdf2_sha256(pass, salt=hex metni ASCII bayt olarak, 100 000, 32 bayt). */
    fun hash(pass: CharArray, salt: String, iterations: Int = PBKDF_ITER): String {
        val spec = PBEKeySpec(pass, salt.toByteArray(Charsets.US_ASCII), iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
        } finally {
            spec.clearPassword()
        }
    }

    fun withPassword(m: AccMeta, pass: CharArray): AccMeta {
        val salt = randomHex(16)
        return m.copy(salt = salt, hash = hash(pass, salt))
    }

    /** Sabit süreli karşılaştırma. */
    fun check(m: AccMeta, pass: CharArray): Boolean {
        if (m.salt.isEmpty() || m.hash.length != 64) return false
        return MessageDigest.isEqual(hash(pass, m.salt).toByteArray(), m.hash.toByteArray())
    }
}

/**
 * <dosya>: {"v":1,"deviceFip":"fip_…","deviceId":"ppl_…","accounts":{"<zalith uniqueUUID>":{…}}}. Uygulamanın özel
 * klasöründe durur (başka uygulamalar okuyamaz). Bozuk dosya boş depo gibi açılır ve üzerine yazılmaz.
 */
class AccMetaStore(private val file: File) {
    private val gson = GsonBuilder().disableHtmlEscaping().create()
    var deviceFip = ""
        private set
    var deviceId = ""
        private set
    private val map = LinkedHashMap<String, AccMeta>()
    var broken = false
        private set

    init { load() }

    private fun load() {
        if (!file.isFile) return
        runCatching {
            val o = JsonParser.parseString(file.readText()).asJsonObject
            deviceFip = o.get("deviceFip")?.asString.orEmpty()
            deviceId = o.get("deviceId")?.asString.orEmpty()
            o.getAsJsonObject("accounts")?.entrySet()?.forEach { (k, v) ->
                val e = v.asJsonObject
                fun s(n: String) = e.get(n)?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                map[k] = AccMeta(AccType.from(s("type")), s("email"), s("salt"), s("hash"), s("pcOwner"), s("pcOwnerName"), s("pcServer"), s("pcCode"))
            }
        }.onFailure { broken = true; map.clear() }
    }

    /** PhotonChat cihaz kimliği (masaüstüyle aynı biçim): launcher başına bir kez üretilir. */
    fun ensureDevice(): Pair<String, String> {
        if (deviceFip.isEmpty()) {
            deviceFip = "fip_" + AccRules.randomHex(8)
            deviceId = "ppl_" + AccRules.randomHex(8)
            save()
        }
        return deviceFip to deviceId
    }

    operator fun get(id: String): AccMeta? = map[id]

    fun put(id: String, m: AccMeta) { map[id] = m; save() }

    fun remove(id: String) { if (map.remove(id) != null) save() }

    /** Zalith'te artık olmayan hesapların kayıtlarını siler. */
    fun retain(ids: Set<String>) { if (map.keys.retainAll(ids)) save() }

    fun save() {
        if (broken) return
        val o = linkedMapOf<String, Any>("v" to 1, "deviceFip" to deviceFip, "deviceId" to deviceId, "accounts" to map.mapValues { (_, m) ->
            linkedMapOf("type" to m.type.key, "email" to m.email, "salt" to m.salt, "hash" to m.hash,
                "pcOwner" to m.pcOwner, "pcOwnerName" to m.pcOwnerName, "pcServer" to m.pcServer, "pcCode" to m.pcCode)
        })
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(gson.toJson(o))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
}

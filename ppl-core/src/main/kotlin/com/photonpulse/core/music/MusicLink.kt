package com.photonpulse.core.music

import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.SecureRandom

/**
 * 7.2 launcher <-> oyun (HybridEngine modu) müzik köprüsü: masaüstü launcher/src/music_link.* ile birebir aynı biçim,
 * böylece moddaki "Şu an çalıyor" kutusu, oyun müziğini kısma ve kısayollar telefonda da çalışır.
 *
 * Yalnızca 127.0.0.1 üzerinde UDP. Köprü müzik servisinde (`:music` süreci) rastgele bir portta dinler; port ve 32 hex
 * anahtar OYNA'da oyun klasöründeki hybridengine/hybridengine.properties'e (music.port, music.key) yazılır. Mod
 * "PPLM1 <anahtar> HELLO" ve "PPLM1 <anahtar> CMD <komut>" gönderir; köprü son HELLO adresine NP satırı yollar.
 */
object MusicLinkProto {
    val COMMANDS = setOf("toggle", "next", "prev", "volup", "voldown")

    /** Alan: sekme/satır sonu/kontrol karakteri boşluğa, en çok 120 bayt (UTF-8 karakteri bölünmez). */
    fun field(s: String): String {
        val clipped = Music.clipBytes(s, 120)
        return buildString(clipped.length) { for (ch in clipped) append(if (ch < ' ' || ch == '\u007f') ' ' else ch) }
    }

    /** "PPLM1 NP <seri>\t<durum>\t<kaynak>\t<sanatçı>\t<şarkı>\t<ses 0-100>\t<oyun müziği>" */
    fun np(serial: Int, state: String, source: String, artist: String, title: String, volume: Int, gameMusic: String): String =
        "PPLM1 NP $serial\t${field(state)}\t${field(source)}\t${field(artist)}\t${field(title)}\t${volume.coerceIn(0, 100)}\t${field(gameMusic)}"

    /** Geçerli paket: (fiil, argüman). HELLO ya da izinli CMD dışında null. */
    fun parse(pkt: String, key: String): Pair<String, String>? {
        if (key.isEmpty() || pkt.toByteArray(Charsets.UTF_8).size > 512) return null
        val head = "PPLM1 $key "
        if (!pkt.startsWith(head)) return null
        val rest = pkt.substring(head.length)
        val sp = rest.indexOf(' ')
        val verb = if (sp < 0) rest else rest.substring(0, sp)
        val arg = if (sp < 0) "" else rest.substring(sp + 1).trimEnd('\n', '\r')
        return when {
            verb == "HELLO" -> verb to arg
            verb == "CMD" && arg in COMMANDS -> verb to arg
            else -> null
        }
    }

    /** Oyun klasörüne yazılan anahtarlar. port 0 = köprü kapalı (mod hiçbir şey kaydetmez). */
    fun props(port: Int, key: String, hud: String, corner: String, keys: Boolean, gameMusic: String): Map<String, String> = linkedMapOf(
        "music.port" to port.coerceAtLeast(0).toString(),
        "music.key" to key,
        "music.hud" to hud,
        "music.corner" to corner,
        "music.keys" to keys.toString(),
        "music.gameMusic" to gameMusic,
    )
}

/** Tek iş parçacığından kullanılan köprü soketi (servisin köprü thread'i). */
class MusicLinkServer(private val random: SecureRandom = SecureRandom()) : AutoCloseable {
    companion object { val LOOPBACK4: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)) }
    private var sock: DatagramSocket? = null
    var port = 0; private set
    var key = ""; private set
    private var peer: InetSocketAddress? = null
    @Volatile private var lastHelloMs = 0L

    val isOpen get() = sock != null

    fun open(): Boolean {
        if (sock != null) return true
        return runCatching {
            // Android'de getLoopbackAddress() ::1 döner; mod 127.0.0.1'e (IPv4) gönderir.
            val s = DatagramSocket(InetSocketAddress(LOOPBACK4, 0))
            val rnd = ByteArray(16).also(random::nextBytes)
            key = rnd.joinToString("") { "%02x".format(it.toInt() and 0xff) }
            port = s.localPort
            sock = s
            true
        }.getOrDefault(false)
    }

    /**
     * En çok [waitMs] bekler, gelen geçerli paketleri okur; komutları ("toggle", "next"..., HELLO için "hello") döndürür.
     * Yalnızca geri döngü adresinden gelen paketler kabul edilir.
     */
    fun poll(waitMs: Int): List<String> {
        val s = sock ?: return emptyList()
        val out = ArrayList<String>()
        val buf = ByteArray(600)
        var wait = waitMs.coerceAtLeast(1)
        repeat(64) {
            val p = DatagramPacket(buf, buf.size)
            try {
                s.soTimeout = wait
                s.receive(p)
            } catch (_: SocketTimeoutException) {
                return out
            } catch (_: Exception) {
                return out
            }
            wait = 1
            if (!p.address.isLoopbackAddress) return@repeat
            val r = MusicLinkProto.parse(String(p.data, 0, p.length, Charsets.UTF_8), key) ?: return@repeat
            peer = InetSocketAddress(p.address, p.port)
            lastHelloMs = System.currentTimeMillis()
            out += if (r.first == "CMD") r.second else "hello"
        }
        return out
    }

    fun peerAlive(nowMs: Long = System.currentTimeMillis()) = peer != null && nowMs - lastHelloMs < 10_000

    fun send(line: String) {
        val s = sock ?: return
        val to = peer ?: return
        if (!peerAlive()) return
        val b = line.toByteArray(Charsets.UTF_8)
        runCatching { s.send(DatagramPacket(b, b.size, to)) }
    }

    override fun close() {
        runCatching { sock?.close() }
        sock = null; port = 0; peer = null
    }
}

/**
 * Basit .properties birleştirici: verilen anahtarların satırları değiştirilir, olmayanlar sona eklenir; diğer satırlar
 * (yorumlar dahil) olduğu gibi kalır. HybridEngine'in kendi ayarlarına dokunmadan music.* yazmak için.
 */
object PropsFile {
    fun merge(text: String, values: Map<String, String>): String {
        val left = LinkedHashMap(values)
        val lines = if (text.isEmpty()) emptyList() else text.split('\n').let { if (it.last().isEmpty()) it.dropLast(1) else it }
        val out = StringBuilder()
        for (raw in lines) {
            val line = raw.trimEnd('\r')
            val t = line.trimStart()
            val k = if (t.startsWith("#") || t.startsWith("!")) null else t.split('=', ':', limit = 2)[0].trim().takeIf { it.isNotEmpty() }
            if (k != null && k in left) {
                out.append(k).append('=').append(escape(left.remove(k)!!)).append('\n')
            } else out.append(line).append('\n')
        }
        for ((k, v) in left) out.append(k).append('=').append(escape(v)).append('\n')
        return out.toString()
    }

    fun mergeFile(f: File, values: Map<String, String>) {
        f.parentFile?.mkdirs()
        val old = if (f.isFile) f.readText() else ""
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(merge(old, values))
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    private fun escape(v: String) = buildString { for (ch in v) when (ch) {
        '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); else -> append(ch)
    } }
}

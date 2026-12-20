package com.photonpulse.core.relay

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * v7.8 PPL Röle istemcisi (pplrelay/1, masaüstü docs/ppl-relay.md ile aynı protokol). Telefondaki oyun, masaüstünde
 * "İnternette Paylaş" ile açılan bir dünyaya davet koduyla katılır: [RelayGuest] 127.0.0.1'de bir port dinler, oyun
 * oraya bağlanır, her TCP bağlantısı röle (Cloudflare) üzerinden dünya sahibine taşınır. Yalnızca JDK API'leri
 * (Socket, SSLSocket, HttpURLConnection): Android'de ve masaüstü JVM testlerinde aynı kod çalışır.
 */
object RelayCode {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LEN = 16
    const val DEFAULT_URL = "https://ppl-relay.ppl-build-bridge.workers.dev"

    /** "PPL-ABCD-EFGH-JKLM-NPQR", "ppl:abcd...", boşluklu yazım kabul edilir. Geçersizse null. */
    fun parse(input: String): String? {
        var s = input.filter { it != '-' && !it.isWhitespace() }.uppercase()
        if (s.startsWith("PPL:")) s = s.substring(4)
        else if (s.length == LEN + 3 && s.startsWith("PPL")) s = s.substring(3)
        if (s.length != LEN || s.any { it !in ALPHABET }) return null
        return s
    }

    fun format(code: String) = "PPL-" + code.chunked(4).joinToString("-")
    fun address(code: String) = "ppl:$code"

    /** https://x -> wss://x (sondaki / atılır). http yalnızca 127.0.0.1 (testler). Geçersizse null. */
    fun wsBase(url: String): String? {
        val u = url.trimEnd('/')
        return when {
            u.startsWith("https://") -> "wss://" + u.substring(8)
            u.startsWith("http://127.0.0.1:") || u.startsWith("http://localhost:") -> "ws://" + u.substring(7)
            else -> null
        }
    }

    /** 1 = oda açık, 0 = yok, -1 = röleye ulaşılamadı. */
    fun roomExists(url: String, code: String): Int = try {
        val c = URI(url.trimEnd('/') + "/v1/room/" + code).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", "PPL-Android")
        val r = c.responseCode
        c.disconnect()
        when (r) { 200 -> 1; 404, 400 -> 0; else -> -1 }
    } catch (_: Exception) { -1 }
}

/** RFC 6455 çerçeveleme (yalnızca istemci). Masaüstü wsclient.cpp ile aynı kurallar. */
object WsFrames {
    const val TEXT = 1; const val BINARY = 2; const val CLOSE = 8; const val PING = 9; const val PONG = 10
    const val MAX_MESSAGE = 4 shl 20

    fun encode(op: Int, data: ByteArray, off: Int = 0, len: Int = data.size, mask: ByteArray): ByteArray {
        val hdr = when { len < 126 -> 2; len <= 0xFFFF -> 4; else -> 10 }
        val f = ByteArray(hdr + 4 + len)
        f[0] = (0x80 or op).toByte()
        when (hdr) {
            2 -> f[1] = (0x80 or len).toByte()
            4 -> { f[1] = (0x80 or 126).toByte(); f[2] = (len shr 8).toByte(); f[3] = len.toByte() }
            else -> { f[1] = (0x80 or 127).toByte(); for (i in 0 until 8) f[2 + i] = (len.toLong() shr ((7 - i) * 8)).toByte() }
        }
        System.arraycopy(mask, 0, f, hdr, 4)
        for (i in 0 until len) f[hdr + 4 + i] = (data[off + i].toInt() xor mask[i and 3].toInt()).toByte()
        return f
    }

    fun acceptKey(key: String): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))

    class Message(val op: Int, val data: ByteArray)

    /** Bir sonraki iletiyi okur (parçaları birleştirir, ping'e cevap için [onPing]). Akış biterse null. */
    fun read(input: InputStream, onPing: (ByteArray) -> Unit): Message? {
        var fragOp = -1
        var acc = java.io.ByteArrayOutputStream()
        while (true) {
            val b0 = input.read(); val b1 = input.read()
            if (b0 < 0 || b1 < 0) return null
            if (b0 and 0x70 != 0 || b1 and 0x80 != 0) throw java.io.IOException("ws: geçersiz sunucu çerçevesi")
            val fin = b0 and 0x80 != 0
            val op = b0 and 0x0F
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) { val b = readN(input, 2); len = (((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)).toLong() }
            else if (len == 127L) { val b = readN(input, 8); len = 0; for (x in b) len = (len shl 8) or (x.toLong() and 0xFF) }
            if (len > MAX_MESSAGE || acc.size() + len > MAX_MESSAGE) throw java.io.IOException("ws: ileti çok büyük")
            val data = readN(input, len.toInt())
            when {
                op >= CLOSE -> {
                    if (op == PING) onPing(data)
                    if (op == CLOSE) return Message(CLOSE, data)
                    continue
                }
                op == 0 -> { if (fragOp < 0) throw java.io.IOException("ws: beklenmeyen devam"); acc.write(data) }
                else -> { fragOp = op; acc = java.io.ByteArrayOutputStream(); acc.write(data) }
            }
            if (fin) return Message(fragOp, acc.toByteArray())
        }
    }

    private fun readN(input: InputStream, n: Int): ByteArray {
        val b = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(b, off, n - off)
            if (r < 0) throw java.io.EOFException()
            off += r
        }
        return b
    }
}

/** Tek WebSocket bağlantısı. Bir okuyucu iş parçacığı [receive] çağırır; [sendBinary]/[close] her yerden çağrılabilir. */
class WsClient private constructor(private val sock: Socket) : Closeable {
    private val input = sock.getInputStream().buffered(65536)
    private val output: OutputStream = sock.getOutputStream()
    private val rnd = SecureRandom()
    private val closed = AtomicBoolean(false)

    class Refused(val status: Int, msg: String) : java.io.IOException(msg)

    companion object {
        /** url: wss://... ya da ws://127.0.0.1... Yükseltme reddedilirse [Refused] (HTTP kodu ile). */
        fun connect(url: String, timeoutMs: Int = 15_000): WsClient {
            val u = URI(url)
            val secure = u.scheme == "wss"
            require(secure || u.host == "127.0.0.1" || u.host == "localhost") { "şifresiz ws yalnızca yerel" }
            val port = if (u.port > 0) u.port else if (secure) 443 else 80
            val raw = Socket()
            raw.connect(InetSocketAddress(u.host, port), timeoutMs)
            raw.tcpNoDelay = true
            val s: Socket = if (secure) {
                ((SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, u.host, port, true) as SSLSocket).apply {
                    sslParameters = sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }  // ana makine adı doğrulaması
                    startHandshake()
                }
            } else raw
            s.soTimeout = timeoutMs
            val key = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })
            val path = (u.rawPath ?: "/").ifEmpty { "/" } + (u.rawQuery?.let { "?$it" } ?: "")
            val host = u.host + if ((secure && port == 443) || (!secure && port == 80)) "" else ":$port"
            s.getOutputStream().write(("GET $path HTTP/1.1\r\nHost: $host\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\nUser-Agent: PPL-Android\r\n\r\n").toByteArray())
            val inp = s.getInputStream()
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val c = inp.read()
                if (c < 0) { s.close(); throw java.io.IOException("röle bağlantıyı kapattı") }
                head.append(c.toChar())
                if (head.length > 16384) { s.close(); throw java.io.IOException("röle yanıtı çok uzun") }
            }
            val status = head.substring(9).takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            if (status != 101) { s.close(); throw Refused(status, "röle isteği reddetti (HTTP $status)") }
            val accept = head.lineSequence().firstOrNull { it.lowercase().startsWith("sec-websocket-accept:") }
                ?.substringAfter(':')?.trim()
            if (accept != WsFrames.acceptKey(key)) { s.close(); throw java.io.IOException("geçersiz el sıkışma") }
            s.soTimeout = 0  // uzun oturum
            return WsClient(s)
        }
    }

    private fun mask() = ByteArray(4).also { rnd.nextBytes(it) }

    @Synchronized
    private fun write(op: Int, b: ByteArray, off: Int, len: Int): Boolean = try {
        if (closed.get()) false else { output.write(WsFrames.encode(op, b, off, len, mask())); output.flush(); true }
    } catch (_: Exception) { false }

    fun sendBinary(b: ByteArray, off: Int = 0, len: Int = b.size) = write(WsFrames.BINARY, b, off, len)
    fun sendText(s: String) = s.toByteArray().let { write(WsFrames.TEXT, it, 0, it.size) }

    /** Bloklar. null = bağlantı bitti. */
    fun receive(): WsFrames.Message? = try {
        val m = WsFrames.read(input) { write(WsFrames.PONG, it, 0, it.size) }
        if (m == null || m.op == WsFrames.CLOSE) { close(); null } else m
    } catch (_: Exception) { close(); null }

    override fun close() {
        if (closed.get()) return
        write(WsFrames.CLOSE, byteArrayOf(0x03, 0xE8.toByte()), 0, 2)
        closed.set(true)
        try { sock.close() } catch (_: Exception) {}
    }
}

/** TCP <-> WebSocket borusu. TCP okumaları masaüstüyle aynı biçimde birleştirilir (2 ms adım, en çok 10 ms / 48 KB). */
internal class RelayPipe(val tcp: Socket, val ws: WsClient) : Closeable {
    private val closed = AtomicBoolean(false)
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try { tcp.close() } catch (_: Exception) {}
        ws.close()
    }

    fun run() {
        val down = Thread({
            try {
                val out = tcp.getOutputStream()
                while (true) {
                    val m = ws.receive() ?: break
                    if (m.op == WsFrames.BINARY) { out.write(m.data); out.flush() }
                }
            } catch (_: Exception) {}
            close()
        }, "ppl-relay-down")
        down.isDaemon = true
        down.start()
        try {
            val inp = tcp.getInputStream()
            val buf = ByteArray(COALESCE_BYTES + 65536)
            while (true) {
                tcp.soTimeout = 0
                var n = inp.read(buf, 0, 65536)
                if (n < 0) break
                var waited = 0
                tcp.soTimeout = STEP_MS
                while (n < COALESCE_BYTES && waited < MAX_MS) {
                    val m = try { inp.read(buf, n, 65536) } catch (_: SocketTimeoutException) { break }
                    if (m < 0) break
                    n += m
                    waited += STEP_MS
                }
                if (!ws.sendBinary(buf, 0, n)) break
            }
        } catch (_: Exception) {}
        close()
        down.join(2000)
    }

    companion object {
        const val STEP_MS = 2
        const val MAX_MS = 10
        const val COALESCE_BYTES = 48 * 1024
    }
}

/**
 * Konuk: [start] kodu doğrular ve 127.0.0.1'de bir port açar; oyun `127.0.0.1:port` adresine bağlanır.
 * [onIdle]: hiç bağlantı yokken [idleMs] geçince çağrılır (oyun kapandı say, servisi durdur).
 */
class RelayGuest(private val relayUrl: String, val code: String) : Closeable {
    private val pipes = CopyOnWriteArrayList<RelayPipe>()
    private val stop = AtomicBoolean(false)
    private val open = AtomicInteger(0)
    @Volatile var lastError: String? = null; private set
    @Volatile private var lastActive = System.currentTimeMillis()
    private var server: ServerSocket? = null
    val port: Int get() = server?.localPort ?: 0
    val connections: Int get() = open.get()

    /** null = hazır; aksi hâlde hata anahtarı: "ppl_relay_no_room" | "ppl_relay_unreachable" | "ppl_relay_bad_url" */
    fun start(): String? {
        val base = RelayCode.wsBase(relayUrl) ?: return "ppl_relay_bad_url"
        when (RelayCode.roomExists(relayUrl, code)) { 0 -> return "ppl_relay_no_room"; -1 -> return "ppl_relay_unreachable" }
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))  // yalnızca bu cihaz
        server = ss
        Thread({
            while (!stop.get()) {
                val s = try { ss.accept() } catch (_: Exception) { break }
                s.tcpNoDelay = true
                lastActive = System.currentTimeMillis()
                Thread({ serve(base, s) }, "ppl-relay-guest").apply { isDaemon = true; start() }
            }
        }, "ppl-relay-accept").apply { isDaemon = true; start() }
        return null
    }

    private fun serve(base: String, s: Socket) {
        open.incrementAndGet()
        try {
            val ws = try { WsClient.connect("$base/v1/join/$code") } catch (e: WsClient.Refused) {
                lastError = when (e.status) { 404 -> "ppl_relay_no_room"; 429 -> "ppl_relay_full"; else -> "ppl_relay_unreachable" }
                s.close(); return
            }
            // Dünya sahibinin launcher'ı veri bağlantısını açınca röle "ready" der.
            val watchdog = Thread({ try { Thread.sleep(15_000); ws.close() } catch (_: InterruptedException) {} }).apply { isDaemon = true; start() }
            val first = ws.receive()
            watchdog.interrupt()
            if (first == null || first.op != WsFrames.TEXT || !String(first.data).contains("\"ready\"")) {
                lastError = "ppl_relay_host_silent"; ws.close(); s.close(); return
            }
            val p = RelayPipe(s, ws)
            pipes += p
            p.run()
            pipes -= p
        } catch (_: Exception) {
            try { s.close() } catch (_: Exception) {}
        } finally {
            open.decrementAndGet()
            lastActive = System.currentTimeMillis()
        }
    }

    /** Hiç açık bağlantı yokken geçen süre (ms). */
    fun idleMs(): Long = if (open.get() > 0) 0 else System.currentTimeMillis() - lastActive

    override fun close() {
        stop.set(true)
        try { server?.close() } catch (_: Exception) {}
        pipes.forEach { it.close() }
    }
}

/** Dünya sahibi (testler ve ileride telefondan paylaşım için): LAN dünyasını röle üzerinden açar. */
class RelayHost(private val relayUrl: String, private val lanPort: Int) : Closeable {
    private val stop = AtomicBoolean(false)
    private var ctl: WsClient? = null
    private val pipes = CopyOnWriteArrayList<RelayPipe>()
    @Volatile var code: String? = null; private set

    /** Bağlanır ve davet kodunu döndürür; başarısızsa null. Bağlantı ayrı iş parçacığında sürer. */
    fun start(): String? {
        val base = RelayCode.wsBase(relayUrl) ?: return null
        val c = try { WsClient.connect("$base/v1/host") } catch (_: Exception) { return null }
        ctl = c
        val hello = c.receive() ?: return null
        val txt = String(hello.data)
        val code = Regex("\"code\":\"([A-Z0-9]+)\"").find(txt)?.groupValues?.get(1) ?: return null
        val key = Regex("\"key\":\"([0-9a-f]+)\"").find(txt)?.groupValues?.get(1) ?: return null
        this.code = code
        Thread({
            while (!stop.get()) {
                val m = c.receive() ?: break
                val id = Regex("\"t\":\"open\",\"id\":(\\d+)").find(String(m.data))?.groupValues?.get(1) ?: continue
                Thread({
                    try {
                        val tcp = Socket("127.0.0.1", lanPort).apply { tcpNoDelay = true }
                        val ws = WsClient.connect("$base/v1/accept/$code/$id?k=$key")
                        val p = RelayPipe(tcp, ws)
                        pipes += p
                        p.run()
                        pipes -= p
                    } catch (_: Exception) {}
                }, "ppl-relay-host").apply { isDaemon = true; start() }
            }
        }, "ppl-relay-ctl").apply { isDaemon = true; start() }
        Thread({
            while (!stop.get()) { try { Thread.sleep(25_000) } catch (_: InterruptedException) { break }; if (!c.sendText("ping")) break }
        }, "ppl-relay-ping").apply { isDaemon = true; start() }
        return code
    }

    override fun close() {
        stop.set(true)
        ctl?.close()
        pipes.forEach { it.close() }
    }
}

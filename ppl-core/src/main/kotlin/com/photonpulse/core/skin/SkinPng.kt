package com.photonpulse.core.skin

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Skin PNG'leri için küçük, bağımlılıksız PNG kodlayıcı/çözücü (Android'de de, masaüstü önizlemede de aynı sonuç).
 * Yazma: 8 bit RGBA, süzgeç 0. Okuma: 8 bit gri/RGB/RGBA/palet (tRNS dahil), aralıksız (interlace yok), 5 süzgecin hepsi.
 * Boyut sınırı 64x64 / 64x32: skin olmayan büyük dosyalar belleğe açılmadan reddedilir.
 */
object SkinPng {
    private val SIG = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    const val MAX_BYTES = 256 * 1024

    class Image(val w: Int, val h: Int, val argb: IntArray)

    fun encode(w: Int, h: Int, argb: IntArray): ByteArray {
        require(argb.size == w * h)
        val raw = ByteArray(h * (1 + w * 4))
        var o = 0
        for (y in 0 until h) {
            raw[o++] = 0
            for (x in 0 until w) {
                val c = argb[y * w + x]
                raw[o++] = (c shr 16).toByte(); raw[o++] = (c shr 8).toByte(); raw[o++] = c.toByte(); raw[o++] = (c ushr 24).toByte()
            }
        }
        val def = Deflater(9)
        def.setInput(raw); def.finish()
        val z = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!def.finished()) z.write(buf, 0, def.deflate(buf))
        def.end()
        val out = ByteArrayOutputStream()
        out.write(SIG)
        val ihdr = ByteArrayOutputStream().apply { int(w); int(h); write(8); write(6); write(0); write(0); write(0) }.toByteArray()
        chunk(out, "IHDR", ihdr)
        chunk(out, "IDAT", z.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.int(v: Int) { write(v ushr 24); write(v ushr 16); write(v ushr 8); write(v) }

    private fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val t = type.toByteArray(Charsets.US_ASCII)
        out.int(data.size); out.write(t); out.write(data)
        val crc = CRC32().apply { update(t); update(data) }
        out.int(crc.value.toInt())
    }

    /** PNG'yi çözer; hata metni ya da görüntü. */
    fun decode(bytes: ByteArray): Result<Image> = runCatching {
        require(bytes.size in 33..MAX_BYTES) { "PNG boyutu uygun değil" }
        require(bytes.copyOfRange(0, 8).contentEquals(SIG)) { "PNG değil" }
        val inp = DataInputStream(bytes.inputStream(8, bytes.size - 8))
        var w = 0; var h = 0; var depth = 0; var ctype = -1
        var palette = IntArray(0)
        var trns: ByteArray? = null
        val idat = ByteArrayOutputStream()
        while (true) {
            val len = inp.readInt()
            require(len in 0..MAX_BYTES) { "bozuk PNG" }
            val type = ByteArray(4).also { inp.readFully(it) }.toString(Charsets.US_ASCII)
            val data = ByteArray(len).also { inp.readFully(it) }
            inp.readInt()  // CRC (Android/BitmapFactory de denetlemez)
            when (type) {
                "IHDR" -> {
                    val d = DataInputStream(data.inputStream())
                    w = d.readInt(); h = d.readInt(); depth = d.readUnsignedByte(); ctype = d.readUnsignedByte()
                    d.readUnsignedByte(); d.readUnsignedByte()
                    require(d.readUnsignedByte() == 0) { "aralıklı (interlaced) PNG desteklenmiyor" }
                    require(w == 64 && (h == 64 || h == 32)) { "skin 64x64 ya da 64x32 olmalı (${w}x$h)" }
                    require(depth == 8) { "yalnız 8 bit PNG" }
                    require(ctype in setOf(0, 2, 3, 4, 6)) { "renk türü desteklenmiyor" }
                }
                "PLTE" -> palette = IntArray(len / 3) { i ->
                    (0xFF shl 24) or ((data[i * 3].toInt() and 255) shl 16) or ((data[i * 3 + 1].toInt() and 255) shl 8) or (data[i * 3 + 2].toInt() and 255)
                }
                "tRNS" -> trns = data
                "IDAT" -> idat.write(data)
                "IEND" -> break
            }
        }
        require(w > 0) { "IHDR yok" }
        val ch = when (ctype) { 0 -> 1; 2 -> 3; 3 -> 1; 4 -> 2; else -> 4 }
        val stride = w * ch
        val raw = ByteArray(h * (stride + 1))
        val inf = Inflater()
        inf.setInput(idat.toByteArray())
        var n = 0
        while (n < raw.size && !inf.finished()) {
            val k = inf.inflate(raw, n, raw.size - n)
            if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break
            n += k
        }
        inf.end()
        require(n == raw.size) { "eksik görüntü verisi" }
        val cur = ByteArray(stride)
        val prev = ByteArray(stride)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val f = raw[y * (stride + 1)].toInt()
            for (i in 0 until stride) {
                val x = raw[y * (stride + 1) + 1 + i].toInt() and 255
                val a = if (i >= ch) cur[i - ch].toInt() and 255 else 0
                val b = prev[i].toInt() and 255
                val c = if (i >= ch) prev[i - ch].toInt() and 255 else 0
                val v = when (f) {
                    0 -> x
                    1 -> x + a
                    2 -> x + b
                    3 -> x + (a + b) / 2
                    4 -> x + paeth(a, b, c)
                    else -> throw IllegalArgumentException("bozuk süzgeç")
                }
                cur[i] = v.toByte()
            }
            for (x in 0 until w) {
                fun u(k: Int) = cur[x * ch + k].toInt() and 255
                out[y * w + x] = when (ctype) {
                    0 -> { val g = u(0); val al = trns?.let { t -> if (t.size >= 2 && ((t[0].toInt() and 255 shl 8) or (t[1].toInt() and 255)) == g) 0 else 255 } ?: 255; argb(al, g, g, g) }
                    2 -> argb(255, u(0), u(1), u(2))
                    3 -> { val idx = u(0); val base = palette.getOrElse(idx) { 0 }; val al = trns?.getOrNull(idx)?.toInt()?.and(255) ?: 255; (base and 0xFFFFFF) or (al shl 24) }
                    4 -> argb(u(1), u(0), u(0), u(0))
                    else -> argb(u(3), u(0), u(1), u(2))
                }
            }
            cur.copyInto(prev)
        }
        Image(w, h, out)
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun paeth(a: Int, b: Int, c: Int): Int {
        val p = a + b - c
        val pa = kotlin.math.abs(p - a); val pb = kotlin.math.abs(p - b); val pc = kotlin.math.abs(p - c)
        return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
    }

    /** Skin olarak aç: 64x32 ise 64x64'e çevrilir; ince model tahmini de döner. */
    fun loadSkin(bytes: ByteArray): Result<Pair<IntArray, Boolean>> = decode(bytes).map { img ->
        val px = if (img.h == 32) SkinDoc.fromLegacy(img.argb) else img.argb
        px to (img.h == 64 && SkinDoc.looksSlim(px))
    }
}

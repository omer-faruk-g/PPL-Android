package com.photonpulse.core.catalog

import java.util.Locale

/** Biçim kuralları: masaüstü catalog.cpp ve katalog botu (scripts/lib/manifest.mjs) ile birebir aynı. */
object CatalogRules {
    private fun String.only(extra: String) = all { (it in 'a'..'z') || (it in 'A'..'Z') || (it in '0'..'9') || it in extra }
    private fun String.lower() = lowercase(Locale.ROOT)
    private fun utf8Size(s: String) = s.toByteArray(Charsets.UTF_8).size

    fun validTag(tag: String) = tag in CatalogLimits.TAGS

    /** `[a-z0-9-]`, 3-64, baş/son `-` yok. */
    fun validId(id: String) = id.length in 3..64 && !id.startsWith('-') && !id.endsWith('-') && id.only("-") && id.lower() == id

    /** `[A-Za-z0-9._+-]`, 1-128, `.jar` ile biter, `.` ile başlamaz, `..` içermez, Windows aygıt adı değil (v6.2). */
    fun validFile(f: String) = f.isNotEmpty() && f.length <= 128 && f.only("._+-") && !f.contains("..") &&
        !f.startsWith('.') && f.length > 4 && f.lower().endsWith(".jar") && com.photonpulse.core.Security.safeName(f)  // CON.jar vb.

    fun validMc(mc: String) = mc.isNotEmpty() && mc.length <= 32 && mc.only(".-") && mc.lower() == mc

    fun validName(n: String) = n.isNotEmpty() && utf8Size(n) <= 40 && n.none { it.code < 0x20 || it.code == 0x7f } &&
        !n.startsWith(' ') && !n.endsWith(' ')

    fun validHex(s: String, len: Int) = s.length == len && s.all { it in '0'..'9' || it in 'a'..'f' }

    fun validZoomKey(k: String): Boolean {
        if (k.length == 1) return k[0] in 'A'..'Z' || k[0] in '0'..'9'
        if (k.length in 2..3 && k[0] == 'F') {
            val n = k.substring(1).toIntOrNull() ?: return false
            return n in 1..12 && n.toString() == k.substring(1)
        }
        return k in setOf("LEFT_ALT", "RIGHT_ALT", "LEFT_CONTROL", "RIGHT_CONTROL", "LEFT_SHIFT", "RIGHT_SHIFT",
            "TAB", "CAPS_LOCK", "GRAVE_ACCENT", "MOUSE3", "MOUSE4", "MOUSE5")
    }

    fun validQuickCmd(c: String) = utf8Size(c) in 2..101 && c[0] == '/' && c[1] != ' ' && c.none { it.code < 0x20 || it.code == 0x7f }

    private fun modrinthId(s: String) = s.length == 8 && s.only("")

    /** Yüzde kodunu çözer; bozuk kodda null. */
    fun pctDecode(s: String): String? {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '%') {
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
                continue
            }
            if (i + 2 >= s.length) return null
            val v = s.substring(i + 1, i + 3).toIntOrNull(16) ?: return null
            out.write(v)
            i += 3
        }
        return out.toString(Charsets.UTF_8)
    }

    /** Yalnızca `https://cdn.modrinth.com/data/<proje 8>/versions/<sürüm 8>/<dosya>`; hata metni ya da null. */
    fun unsafeUrl(m: CatalogMod): String? {
        val base = "https://cdn.modrinth.com/data/"
        if (!m.url.startsWith(base)) return "yalnızca https://cdn.modrinth.com kabul edilir: ${m.file}"
        val rest = m.url.substring(base.length)
        val want = "${m.project}/versions/${m.version}/"
        if (!modrinthId(m.project) || !modrinthId(m.version) || !rest.startsWith(want))
            return "adres proje/sürüm kimliğiyle uyuşmuyor: ${m.file}"
        val seg = rest.substring(want.length)
        if (seg.isEmpty() || !seg.only("._+-%") || pctDecode(seg) != m.file || !validFile(m.file))
            return "adresteki dosya adı geçersiz: ${m.file}"
        return null
    }

    /** Tek satır: kontrol karakterleri boşluk, baş/son boşluk atılır, en çok [max] bayt (UTF-8 ortasından kesilmez). */
    fun oneLine(s: String, max: Int): String {
        var o = s.map { if (it.code < 0x20 || it.code == 0x7f) ' ' else it }.joinToString("").trim()
        while (utf8Size(o) > max) o = o.dropLast(1)
        if (o.isNotEmpty() && Character.isHighSurrogate(o.last())) o = o.dropLast(1)
        return o
    }

    /** "1.21.11" > "1.21.8", "26.4" > "1.21.11". */
    fun mcNewer(a: String, b: String): Boolean {
        val pa = a.split('.')
        val pb = b.split('.')
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { "" }
            val y = pb.getOrElse(i) { "" }
            val nx = x.toLongOrNull()
            val ny = y.toLongOrNull()
            if (nx != null && ny != null) {
                if (nx != ny) return nx > ny
            } else if (x != y) return x > y
        }
        return false
    }
}

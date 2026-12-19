package com.photonpulse.core.music

import com.google.gson.JsonParser
import kotlin.math.cbrt
import kotlin.math.min

/**
 * 7.2 Müzik Merkezi (Android): masaüstü launcher/src/music_core.* ile aynı kurallar. İstasyon listesi, ICY başlığı,
 * ses eğrisi, sonraki/önceki ve çalınabilir dosya kuralları saf Kotlin'dedir ve birim testlidir (MusicTest).
 * Sesi Android'de ExoPlayer çalar (PplMusicService, ayrı `:music` süreci); bu dosya Android'e bağlı değildir.
 */
data class Station(
    val id: String,        // kalıcı kimlik [a-z0-9-]
    val name: String,
    val vibe: String,      // lofi | synthwave | gaming | focus
    val url: String,       // her zaman https://
    val homepage: String,  // kaynağa kredi bağlantısı
)

object Music {
    val VIBES = listOf("lofi", "synthwave", "gaming", "focus")

    /** Masaüstüyle aynı hazır liste (reklamsız, dinleyici destekli yayınlar). */
    val BUILTIN: List<Station> = listOf(
        Station("soma-fluid", "SomaFM Fluid", "lofi", "https://ice1.somafm.com/fluid-128-mp3", "https://somafm.com/fluid/"),
        Station("soma-groovesalad", "SomaFM Groove Salad", "lofi", "https://ice1.somafm.com/groovesalad-128-mp3", "https://somafm.com/groovesalad/"),
        Station("ilove-chillhop", "I Love Chillhop", "lofi", "https://streams.ilovemusic.de/iloveradio17.mp3", "https://www.iloveradio.de/"),
        Station("nightride", "Nightride FM", "synthwave", "https://stream.nightride.fm/nightride.mp3", "https://nightride.fm/"),
        Station("nightride-chillsynth", "Nightride Chillsynth", "synthwave", "https://stream.nightride.fm/chillsynth.mp3", "https://nightride.fm/"),
        Station("soma-vaporwaves", "SomaFM Vaporwaves", "synthwave", "https://ice1.somafm.com/vaporwaves-128-mp3", "https://somafm.com/vaporwaves/"),
        Station("nightride-darksynth", "Nightride Darksynth", "gaming", "https://stream.nightride.fm/darksynth.mp3", "https://nightride.fm/"),
        Station("soma-defcon", "SomaFM DEF CON Radio", "gaming", "https://ice1.somafm.com/defcon-128-mp3", "https://somafm.com/defcon/"),
        Station("soma-beatblender", "SomaFM Beat Blender", "gaming", "https://ice1.somafm.com/beatblender-128-mp3", "https://somafm.com/beatblender/"),
        Station("soma-spacestation", "SomaFM Space Station", "focus", "https://ice1.somafm.com/spacestation-128-mp3", "https://somafm.com/spacestation/"),
        Station("soma-dronezone", "SomaFM Drone Zone", "focus", "https://ice1.somafm.com/dronezone-128-mp3", "https://somafm.com/dronezone/"),
    )

    private val ID = Regex("[a-z0-9-]{1,48}")
    fun validStationId(id: String) = ID.matches(id)

    /**
     * {"stations":[{id,name,vibe,url,homepage}...]} (masaüstündeki music-stations.json ile aynı biçim). Geçersiz kayıtlar
     * atlanır (https olmayan adres, boş/uzun ad, kötü kimlik); hiç geçerli kayıt yoksa ya da JSON bozuksa null.
     */
    fun parseStations(json: String): List<Station>? = runCatching {
        val arr = JsonParser.parseString(json).asJsonObject.getAsJsonArray("stations") ?: return null
        val out = ArrayList<Station>()
        for (e in arr) {
            if (!e.isJsonObject) continue
            val o = e.asJsonObject
            fun str(k: String) = o.get(k)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val s = Station(str("id"), str("name"), str("vibe"), str("url"), str("homepage"))
            if (!validStationId(s.id) || s.name.isEmpty() || s.name.length > 64) continue
            if (!s.url.startsWith("https://") || s.url.length > 512) continue
            out += if (s.homepage.isNotEmpty() && !s.homepage.startsWith("https://")) s.copy(homepage = "") else s
        }
        out.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** extra'daki istasyonlar base'e eklenir; aynı kimlikte extra kazanır. Sıra: base sırası, sonra yeniler. */
    fun mergeStations(base: List<Station>, extra: List<Station>): List<Station> {
        val byId = extra.associateBy { it.id }
        val known = base.map { it.id }.toHashSet()
        return base.map { byId[it.id] ?: it } + extra.filter { it.id !in known }.distinctBy { it.id }
    }

    fun byVibe(list: List<Station>, vibe: String) = list.filter { it.vibe == vibe }

    /**
     * "StreamTitle='Sanatçı - Şarkı';StreamUrl='';" -> "Sanatçı - Şarkı" (başlık yoksa ""). Başlıkta tek tırnak olabilir:
     * değer sonraki "';" dizisine kadar okunur. Kontrol karakterleri atılır, en çok 200 karakter.
     */
    fun icyTitle(meta: String): String {
        val key = "StreamTitle='"
        val a = meta.indexOf(key)
        if (a < 0) return ""
        val b = a + key.length
        var e = meta.indexOf("';", b)
        if (e < 0) e = meta.lastIndexOf('\'')
        if (e < b) e = meta.length
        val sb = StringBuilder()
        for (i in b until e) {
            if (sb.length >= 200) break
            val ch = meta[i]
            if (ch == '\u0000') break
            if (ch >= ' ' && ch != '\u007f') sb.append(ch)
        }
        return sb.toString().trim(' ')
    }

    /** "Sanatçı - Şarkı" -> (sanatçı, şarkı); ayraç yoksa sanatçı boş. */
    fun splitArtistTitle(t: String): Pair<String, String> {
        val d = t.indexOf(" - ")
        return if (d < 0) "" to t else t.substring(0, d) to t.substring(d + 3)
    }

    /** Kopan akış için bekleme: 1, 2, 4, 8, 16, 30, 30 ... sn (attempt 0'dan). */
    fun reconnectDelayMs(attempt: Int): Long = if (attempt >= 5) 30_000L else 1000L shl attempt.coerceAtLeast(0)

    /** Kaydırıcı (0-100) -> kazanç: algıya yakın küp eğrisi (50 -> 0.125). */
    fun volumeGain(percent: Int): Float {
        val p = percent.coerceIn(0, 100) / 100f
        return p * p * p
    }

    /** volumeGain'in tersi (oyundan gelen ses +/- komutu için). */
    fun volumePercent(gain: Float): Int = Math.round(cbrt(gain.coerceIn(0f, 1f).toDouble()) * 100).toInt()

    /** Telefonda çalınabilen uzantılar (ExoPlayer: MP3, FLAC, WAV, OGG/Opus, M4A/AAC). */
    private val EXT = setOf("mp3", "flac", "wav", "ogg", "oga", "opus", "m4a", "aac")
    fun playableName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in EXT && !name.startsWith(".")

    /** Döngüsel sonraki/önceki indeks (n öğe). n == 0 ise -1. */
    fun stepIndex(cur: Int, n: Int, dir: Int): Int = if (n <= 0) -1 else (((cur + dir) % n) + n) % n

    /** Yerel klasör taramasının sınırları (masaüstüyle aynı). */
    const val MAX_FILES = 2000
    const val MAX_DEPTH = 2

    /** Yalnızca YouTube / YouTube Music adresleri açılır. */
    fun youtubeUrlOk(url: String): Boolean =
        listOf("https://www.youtube.com/", "https://youtube.com/", "https://m.youtube.com/", "https://music.youtube.com/", "https://youtu.be/")
            .any { url.startsWith(it) } && url.length <= 512 && url.none { it.isWhitespace() }

    /** Medya kaynağı adresi: radyo https, yerel dosya content:// (SAF). Başka şema kabul edilmez (servis girişi). */
    fun allowedMediaUri(uri: String): Boolean =
        (uri.startsWith("https://") || uri.startsWith("content://")) && uri.length <= 2048 && uri.none { it.isWhitespace() }

    internal fun clipBytes(s: String, max: Int): String {
        val b = s.toByteArray(Charsets.UTF_8)
        if (b.size <= max) return s
        var k = min(max, b.size)
        while (k > 0 && (b[k].toInt() and 0xC0) == 0x80) k--
        return String(b, 0, k, Charsets.UTF_8)
    }
}

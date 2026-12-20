package com.photonpulse.core.catalog

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale

/** catalog-index.json ve ppl-pack/1 manifest ayrıştırıcısı (masaüstü catalog_parse_index / catalog_parse_pack). */
object CatalogParser {
    private fun JsonObject?.obj(k: String): JsonObject? = this?.get(k)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonObject?.arr(k: String): JsonArray = this?.get(k)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()
    private fun JsonObject?.str(k: String, def: String = ""): String {
        val e = this?.get(k) ?: return def
        return if (e.isJsonPrimitive && e.asJsonPrimitive.isString) e.asString else def
    }
    private fun JsonObject?.num(k: String, def: Double): Double {
        val e = this?.get(k) ?: return def
        return if (e.isJsonPrimitive && e.asJsonPrimitive.isNumber) e.asDouble else def
    }
    private fun JsonObject?.flag(k: String, def: Boolean): Boolean {
        val e = this?.get(k) ?: return def
        return if (e.isJsonPrimitive && e.asJsonPrimitive.isBoolean) e.asBoolean else def
    }
    private fun String.lower() = lowercase(Locale.ROOT)

    private fun parseRoot(body: String, what: String): JsonObject {
        val e: JsonElement = try {
            JsonParser.parseString(body)
        } catch (t: Exception) {
            throw CatalogException("$what okunamadı: ${t.message ?: "JSON hatası"}")
        }
        if (!e.isJsonObject) throw CatalogException("$what okunamadı: nesne değil")
        return e.asJsonObject
    }

    // v7.4: en çok 40 satır; anahtarı uygulama kendisi yeniden üretir (masaüstü catalog.cpp ile aynı süzgeç).
    private fun fps(a: JsonArray): List<CatalogFps> = a.asSequence().filter { it.isJsonObject }.map { it.asJsonObject }.map { f ->
        val gpu = CatalogRules.oneLine(f.str("gpu"), 48)
        CatalogFps(gpu, CatalogFpsEstimate.gpuKey(gpu), f.num("avg", 0.0), f.num("low1", 0.0), f.num("n", 0.0).toInt())
    }.filter { it.key.length >= 3 && it.avg > 0 && it.avg <= 5000 && it.low1 >= 0 && it.n > 0 }.take(40).toList()

    private fun bench(o: JsonObject?) = CatalogBench(o.num("avgFps", 0.0), o.num("low1Fps", 0.0), CatalogRules.oneLine(o.str("gpu"), 48))

    fun parseIndex(body: String): CatalogIndex {
        if (body.toByteArray(Charsets.UTF_8).size > CatalogLimits.MAX_INDEX) throw CatalogException("katalog listesi çok büyük")
        val j = parseRoot(body, "katalog listesi")
        if (j.str("format") != "ppl-catalog/1") throw CatalogException("bilinmeyen katalog biçimi (launcher'ı güncelle)")
        val ids = HashSet<String>()
        val packs = ArrayList<CatalogEntry>()
        for (el in j.arr("packs")) {
            if (!el.isJsonObject) continue
            val e = el.asJsonObject
            val c = CatalogEntry(
                id = e.str("id"),
                name = CatalogRules.oneLine(e.str("name"), 40),
                author = CatalogRules.oneLine(e.str("author"), 39),
                tag = e.str("tag"),
                mc = e.str("mc"),
                loader = e.str("loader", "fabric"),
                mods = e.num("mods", 0.0).toInt(),
                manifest = e.str("manifest"),
                sha256 = e.str("sha256").lower(),
                bytes = e.num("bytes", 0.0).toLong(),
                updated = CatalogRules.oneLine(e.str("updated"), 32),
                bench = bench(e.obj("bench")),
                broken = e.str("status", "ok") != "ok",
                fps = fps(e.arr("fps")),
            )
            // Bozuk ya da tanımsız kayıt atlanır, liste yine gösterilir.
            val ok = CatalogRules.validId(c.id) && CatalogRules.validName(c.name) && CatalogRules.validTag(c.tag) &&
                CatalogRules.validMc(c.mc) && c.manifest == "packs/${c.id}.pplpack.json" && CatalogRules.validHex(c.sha256, 64) &&
                c.bytes > 0 && c.bytes <= CatalogLimits.MAX_MANIFEST && c.mods in 1..CatalogLimits.MAX_MODS && ids.add(c.id)
            if (ok) packs += c
        }
        return CatalogIndex(CatalogRules.oneLine(j.str("updated"), 32), packs)
    }

    fun parsePack(body: String): CatalogPack {
        fun fail(m: String): Nothing = throw CatalogException(m)
        if (body.toByteArray(Charsets.UTF_8).size > CatalogLimits.MAX_MANIFEST) fail("manifest 96 KB sınırını aşıyor")
        val j = parseRoot(body, "manifest")
        if (j.str("format") != "ppl-pack/1") fail("bilinmeyen manifest biçimi")
        val id = j.str("id")
        val name = j.str("name")
        val author = j.str("author")
        val tag = j.str("tag")
        val mc = j.str("mc")
        val loader = j.str("loader", "fabric")
        val loaderVersion = j.str("loaderVersion")
        if (!CatalogRules.validId(id)) fail("geçersiz paket kimliği")
        if (!CatalogRules.validName(name)) fail("geçersiz paket adı")
        if (author.isNotEmpty() && (author.length > 39 || !author.all { it.isLetterOrDigit() && it.code < 128 || it == '-' }))
            fail("geçersiz yapımcı adı")
        if (!CatalogRules.validTag(tag)) fail("bilinmeyen etiket: $tag")
        if (!CatalogRules.validMc(mc)) fail("geçersiz Minecraft sürümü")
        if (loader != "fabric" && loader != "quilt") fail("desteklenmeyen yükleyici: $loader")
        if (loaderVersion.isNotEmpty() && !CatalogRules.validMc(loaderVersion)) fail("geçersiz yükleyici sürümü")
        val s = j.obj("settings")
        val xmx = s.num("xmxMb", 4096.0).toInt()
        if (xmx !in 1024..16384) fail("RAM 1024-16384 MB olmalı")
        val h = s.obj("hud")
        val zoomKey = h.str("zoomKey", "C")
        val zoomFactor = h.num("zoomFactor", 4.0)
        if (!CatalogRules.validZoomKey(zoomKey)) fail("geçersiz zoom tuşu")
        if (!(zoomFactor >= 1.5 && zoomFactor <= 50.0)) fail("zoom 1.5-50 olmalı")
        val quickArr = s.arr("quick")
        if (quickArr.size() > 9) fail("en çok 9 kısa komut")
        val quick = quickArr.map { el ->
            val o = el.takeIf { it.isJsonObject }?.asJsonObject
            val c = QuickCmd(o.str("key"), o.str("cmd"))
            if (!CatalogRules.validQuickCmd(c.cmd) || (c.key.isNotEmpty() && !CatalogRules.validZoomKey(c.key))) fail("geçersiz kısa komut")
            com.photonpulse.core.Security.unsafePackCommand(c.cmd)?.let { fail("güvensiz kısa komut: $it") }  // v6.2
            c
        }
        val modsArr = j.arr("mods")
        if (modsArr.size() < 1 || modsArr.size() > CatalogLimits.MAX_MODS) fail("mod sayısı 1-150 olmalı")
        val files = HashSet<String>()
        val hashes = HashSet<String>()
        val mods = modsArr.map { el ->
            val m = el.takeIf { it.isJsonObject }?.asJsonObject
            val c = CatalogMod(
                name = CatalogRules.oneLine(m.str("name"), 64), project = m.str("project"), version = m.str("version"),
                file = m.str("file"), url = m.str("url"), size = m.num("size", 0.0).toLong(),
                sha1 = m.str("sha1").lower(), sha512 = m.str("sha512").lower(), sha256 = m.str("sha256").lower(),
            )
            CatalogRules.unsafeUrl(c)?.let { fail(it) }
            if (c.size <= 0 || c.size > CatalogLimits.MAX_MOD_BYTES) fail("geçersiz dosya boyutu: ${c.file}")
            if (!CatalogRules.validHex(c.sha1, 40) || !CatalogRules.validHex(c.sha512, 128) || !CatalogRules.validHex(c.sha256, 64))
                fail("eksik ya da geçersiz özet: ${c.file}")
            if (!files.add(c.file.lower()) || !hashes.add(c.sha512)) fail("aynı mod iki kez: ${c.file}")
            if (c.file.lower().startsWith("hybridengine")) fail("HybridEngine jar'ı manifeste konmaz")
            c
        }
        return CatalogPack(
            id, name, author, CatalogRules.oneLine(j.str("description"), 300), tag, mc, loader, loaderVersion, xmx,
            h.flag("fps", true), h.flag("cps", false), h.flag("ping", false), h.flag("zoom", false), zoomKey, zoomFactor,
            quick, mods, bench(j.obj("bench")),
        )
    }
}

package com.photonpulse.core.bench

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/**
 * Telefonda tek dokunuşla FPS testi: PPL Bench modunun (ana depo bench/) yazdığı pplbench/1 sonucunu okur, cihazdaki
 * geçmişe ekler ve bir önceki SÜRÜMÜN (uygulama ya da motor sürümü farklı) kaydıyla karşılaştırır. Kural masaüstündeki
 * FPS kapısıyla aynı: ortalama FPS %3'ten fazla düşerse DROP; eşit ya da yüksekse kazanç sayıyla gösterilir.
 */
object BenchHistory {
    const val JAR = "pplbench.jar"
    const val PROP_AUTO = "pplbench.auto"
    const val PROP_LABEL = "pplbench.label"
    const val TOLERANCE_PCT = 3.0
    const val MAX_RECORDS = 50

    /** PPL Bench yalnızca 1.21.7-1.21.8 Fabric için derlenir. */
    fun supportsMc(mc: String) = mc == "1.21.7" || mc == "1.21.8"

    data class Record(
        val time: Long,
        val app: String,
        val engine: String,
        val engineOn: Boolean,
        val mc: String,
        val gl: String,
        val avgFps: Double,
        val low1Fps: Double,
        val p99Ms: Double,
        val segments: Map<String, Double>,
    ) {
        /** Karşılaştırmada "sürüm": uygulama + motor. */
        val build get() = "$app / $engine" + if (engineOn) "" else " (motor kapalı)"
    }

    enum class Status { FIRST, GAIN, WITHIN, DROP }

    data class Verdict(val status: Status, val current: Record, val previous: Record?, val deltaPct: Double)

    /** pplbench/1 JSON'u; hata içeren, karesiz ya da başka şemalı sonuç null. */
    fun parse(json: String, time: Long, app: String, engine: String, engineOn: Boolean): Record? = runCatching {
        val o = JsonParser.parseString(json).asJsonObject
        if (o.str("schema") != "pplbench/1" || o.has("error")) return null
        val total = o.getAsJsonObject("total")
        if (total.get("frames").asInt <= 0) return null
        val segs = LinkedHashMap<String, Double>()
        o.getAsJsonArray("segments")?.forEach { s -> s.asJsonObject.let { segs[it.str("name")] = it.get("avgFps").asDouble } }
        Record(time, app, engine, engineOn, o.str("mc"), o.str("glRenderer"), total.get("avgFps").asDouble,
            total.get("low1Fps").asDouble, total.get("p99Ms").asDouble, segs)
    }.getOrNull()

    private fun JsonObject.str(k: String) = get(k)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    /** Kıyas: aynı oyun sürümünde, farklı (uygulama, motor) yapısının en son kaydı; yoksa aynı yapının önceki kaydı. */
    fun verdict(current: Record, history: List<Record>): Verdict {
        val sameMc = history.filter { it.mc == current.mc && it.time < current.time }
        val prev = sameMc.lastOrNull { it.build != current.build } ?: sameMc.lastOrNull()
            ?: return Verdict(Status.FIRST, current, null, 0.0)
        val d = if (prev.avgFps > 0) 100.0 * (current.avgFps - prev.avgFps) / prev.avgFps else 0.0
        val st = when {
            d >= 0 -> Status.GAIN
            d >= -TOLERANCE_PCT -> Status.WITHIN
            else -> Status.DROP
        }
        return Verdict(st, current, prev, d)
    }

    fun load(file: File): List<Record> = runCatching {
        JsonParser.parseString(file.readText()).asJsonArray.mapNotNull { e ->
            runCatching {
                val o = e.asJsonObject
                Record(o.get("time").asLong, o.str("app"), o.str("engine"), o.get("engineOn")?.asBoolean ?: true, o.str("mc"),
                    o.str("gl"), o.get("avgFps").asDouble, o.get("low1Fps").asDouble, o.get("p99Ms").asDouble,
                    o.getAsJsonObject("segments")?.entrySet()?.associate { it.key to it.value.asDouble } ?: emptyMap())
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun save(file: File, records: List<Record>) {
        val arr = com.google.gson.JsonArray()
        records.takeLast(MAX_RECORDS).forEach { r ->
            arr.add(JsonObject().apply {
                addProperty("time", r.time); addProperty("app", r.app); addProperty("engine", r.engine)
                addProperty("engineOn", r.engineOn); addProperty("mc", r.mc); addProperty("gl", r.gl)
                addProperty("avgFps", r.avgFps); addProperty("low1Fps", r.low1Fps); addProperty("p99Ms", r.p99Ms)
                add("segments", JsonObject().apply { r.segments.forEach { (k, v) -> addProperty(k, v) } })
            })
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** Sonucu geçmişe ekler ve kıyası döner. */
    fun add(file: File, record: Record): Verdict {
        val h = load(file)
        val v = verdict(record, h)
        save(file, h + record)
        return v
    }
}

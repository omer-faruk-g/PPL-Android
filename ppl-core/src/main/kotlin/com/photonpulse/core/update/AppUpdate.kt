package com.photonpulse.core.update

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.photonpulse.core.Security
import com.photonpulse.core.catalog.HttpResult
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/**
 * v6.5 otomatik güncelleme (masaüstü `launcher/src/updater.cpp` ile aynı yol). Proje kuralı: APK GitHub'a ya da
 * Releases'a konmaz. Tek ikili kaynağı, sitedeki canlı derleme: PPL-Android `on-demand-build.yml` (1 günlük artifact)
 * ve onu başlatan Cloudflare köprüsü.
 *  1. raw.githubusercontent.com: main dalındaki `ZalithLauncher/gradle.properties` -> launcher_version_code.
 *     Kurulu sürümden yeni değilse biter (tek küçük istek).
 *  2. Köprü `/latest?platform=android`: son başarılı derleme. Yoksa ya da eskiyse `POST /build` (köprü aynı commit'in
 *     23 saat içindeki derlemesini yeniden kullanır) ve `/build/<id>` ile beklenir.
 *  3. Doğrulama köprüden bağımsız, doğrudan api.github.com: run bu deponun on-demand-build.yml'i mi, main mi,
 *     başarılı mı; Package işinin SHA256 notundan APK parmak izi; run'ın commit'indeki gradle.properties'ten sürüm.
 *  4. Zip köprüden indirilir, APK parmak iziyle karşılaştırılır. Kurulum Android'in kendi onay ekranıyla yapılır
 *     (uygulama tarafı: imza anahtarı kurulu uygulamayla aynı değilse kurulum önerilmez).
 */
data class UpdateEndpoints(
    val bridge: String = "https://ppl-build.ppl-build-bridge.workers.dev",
    val api: String = "https://api.github.com",
    val raw: String = "https://raw.githubusercontent.com",
    val repo: String = "omer-faruk-g/PPL-Android",
    val origin: String = "https://omer-faruk-g.github.io",
)

interface UpdateNet {
    fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResult
    fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): HttpResult
    /** [url] -> [dst]; hata metni ya da null. */
    fun download(url: String, dst: File, onBytes: (Long) -> Unit): String?
}

data class AppVersion(val code: Int, val name: String)

enum class UpdateState { LATEST, AVAILABLE, BUILDING, DOWNLOADING, READY, FAILED }

/**
 * [reason]: uygulamanın çevirdiği kısa kod (FAILED için: network, busy, build_failed, build_timeout, verify,
 * download, not_newer, cancelled). [detail]: günlük için ayrıntı.
 */
data class UpdateStatus(
    val state: UpdateState,
    val version: AppVersion? = null,
    val percent: Int = -1,
    val apk: File? = null,
    val sizeBytes: Long = -1,
    val reason: String = "",
    val detail: String = "",
)

object AppUpdate {
    const val PLATFORM = "android"
    const val WORKFLOW = ".github/workflows/on-demand-build.yml"
    const val MAX_ZIP = 600L shl 20
    private val GH = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
    private val HEX64 = Regex("^[0-9a-f]{64}$")
    private val SHA40 = Regex("^[0-9a-f]{40}$")

    fun parseVersion(props: String): AppVersion? {
        var code: Int? = null
        var name: String? = null
        for (line in props.lineSequence()) {
            val l = line.trim()
            if (l.startsWith("launcher_version_code=")) code = l.substringAfter('=').trim().toIntOrNull()
            if (l.startsWith("launcher_version_name=")) name = l.substringAfter('=').trim()
        }
        val n = name?.takeIf { it.isNotEmpty() && it.length <= 24 && it.all { c -> c.isDigit() || c == '.' } } ?: return null
        return code?.takeIf { it > 0 }?.let { AppVersion(it, n) }
    }

    /** Run güncelleme için uygun değilse hata metni. */
    fun checkRun(run: JsonObject, repo: String, platform: String = PLATFORM): String? {
        fun s(k: String) = run.get(k)?.takeIf { it.isJsonPrimitive }?.asString ?: ""
        val path = s("path")
        if (path != WORKFLOW && !path.startsWith("$WORKFLOW@")) return "derleme iş akışı değil"
        val full = run.getAsJsonObject("repository")?.get("full_name")?.asString ?: ""
        if (full.lowercase(Locale.ROOT) != repo.lowercase(Locale.ROOT)) return "başka depo"
        if (s("head_branch") != "main") return "main dalı değil"
        if (s("event") != "workflow_dispatch") return "beklenmeyen tetikleyici"
        if (s("status") != "completed" || s("conclusion") != "success") return "derleme başarılı değil"
        if (s("display_title") != "PPL $platform build") return "başka platformun derlemesi"
        if (!SHA40.matches(s("head_sha"))) return "commit geçersiz"
        return null
    }

    fun parseSums(annotations: String): Map<String, String> {
        val arr = runCatching { JsonParser.parseString(annotations) as? JsonArray }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (e in arr) {
            val o = e as? JsonObject ?: continue
            if (o.get("title")?.asString != "SHA256") continue
            val parts = (o.get("message")?.asString ?: "").trim().split(Regex("\\s+"))
            if (parts.size != 2) continue
            val (file, sha) = parts
            if (Security.safeName(file) && !file.startsWith(".") && HEX64.matches(sha)) out[file] = sha
        }
        return out
    }

    /** Parmak izlerinde tam olarak bir APK olmalı. */
    fun apkOf(sums: Map<String, String>): Pair<String, String>? =
        sums.filterKeys { it.endsWith(".apk") }.entries.singleOrNull()?.let { it.key to it.value }

    /** Zip'ten [name] dosyasını [out]'a çıkarır ve SHA-256'sını doğrular; hata metni ya da null. */
    fun extractVerified(zip: File, name: String, sha256: String, out: File): String? = try {
        ZipFile(zip).use { z ->
            val e = z.getEntry(name) ?: return "zip içinde yok: $name"
            if (e.isDirectory || e.name != name) return "zip girdisi geçersiz"
            val md = MessageDigest.getInstance("SHA-256")
            out.parentFile?.mkdirs()
            var total = 0L
            z.getInputStream(e).use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ZIP) return "dosya çok büyük"
                        md.update(buf, 0, n)
                        o.write(buf, 0, n)
                    }
                }
            }
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got != sha256) {
                out.delete()
                "SHA-256 uyuşmuyor ($got)"
            } else null
        }
    } catch (t: Throwable) {
        out.delete()
        t.message ?: t.javaClass.simpleName
    }

    /** Önceden indirilmiş, parmak izi tutan ve [current]'tan yeni APK (en yenisi). */
    fun readyApk(dir: File, current: Int): Pair<AppVersion, File>? {
        val re = Regex("^PPL-(\\d{1,9})\\.apk$")
        return dir.listFiles().orEmpty().mapNotNull { f ->
            val code = re.find(f.name)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            val meta = File(dir, "PPL-$code.sha256").takeIf { it.isFile }?.readLines() ?: return@mapNotNull null
            val name = meta.getOrNull(1)?.trim().orEmpty()
            if (code <= current || name.isEmpty() || meta[0].trim() != com.photonpulse.core.Hashes.file(f).sha256) null
            else AppVersion(code, name) to f
        }.maxByOrNull { it.first.code }
    }

    private class Found(val runId: String, val sha: String, val version: AppVersion, val apk: String, val apkSha: String)

    private fun versionAt(net: UpdateNet, ep: UpdateEndpoints, ref: String): AppVersion? {
        val r = net.get("${ep.raw}/${ep.repo}/$ref/ZalithLauncher/gradle.properties")
        return if (r.ok) parseVersion(r.body) else null
    }

    private fun obj(text: String): JsonObject? = runCatching { JsonParser.parseString(text) as? JsonObject }.getOrNull()

    private fun verifyRun(net: UpdateNet, ep: UpdateEndpoints, id: String): Pair<Found?, String> {
        if (id.isEmpty() || !id.all(Char::isDigit)) return null to "run kimliği geçersiz"
        val base = "${ep.api}/repos/${ep.repo}/actions/runs/$id"
        var r = net.get(base, GH)
        if (!r.ok) return null to "GitHub run: ${r.describe()}"
        val run = obj(r.body) ?: return null to "GitHub run okunamadı"
        checkRun(run, ep.repo)?.let { return null to it }
        val sha = run.get("head_sha").asString
        r = net.get("$base/jobs?per_page=50", GH)
        if (!r.ok) return null to "GitHub işleri: ${r.describe()}"
        val jobs = obj(r.body)?.getAsJsonArray("jobs") ?: return null to "GitHub işleri okunamadı"
        val pack = jobs.mapNotNull { it as? JsonObject }
            .firstOrNull { it.get("name")?.asString == "Package" && it.get("conclusion")?.asString == "success" }
            ?.get("id")?.asLong ?: return null to "Package işi yok"
        r = net.get("${ep.api}/repos/${ep.repo}/check-runs/$pack/annotations?per_page=50", GH)
        if (!r.ok) return null to "parmak izleri: ${r.describe()}"
        val (apk, apkSha) = apkOf(parseSums(r.body)) ?: return null to "APK parmak izi yok"
        val v = versionAt(net, ep, sha) ?: return null to "sürüm okunamadı"
        return Found(id, sha, v, apk, apkSha) to ""
    }

    private fun sleep(seconds: Int, cancelled: () -> Boolean): Boolean {
        repeat(seconds * 4) {
            if (cancelled()) return false
            Thread.sleep(250)
        }
        return !cancelled()
    }

    /**
     * Bir denetim. [allowDownload] (indirme boyutu, bilinmiyorsa -1) false dönerse AVAILABLE ile durur (ör. mobil
     * veri: kullanıcı "İndir"e basınca yeniden çağrılır). Bloklar; arka plan iş parçacığında çağrılmalı.
     */
    fun runOnce(
        net: UpdateNet,
        ep: UpdateEndpoints,
        current: Int,
        dir: File,
        report: (UpdateStatus) -> Unit = {},
        allowDownload: (Long) -> Boolean = { true },
        cancelled: () -> Boolean = { false },
        pollSeconds: Int = 30,
        buildTimeoutMin: Int = 120,
    ): UpdateStatus {
        fun fail(reason: String, detail: String = "", v: AppVersion? = null) =
            UpdateStatus(UpdateState.FAILED, v, reason = reason, detail = detail).also(report)
        val main = versionAt(net, ep, "main") ?: return fail("network", "sürüm denetlenemedi")
        if (main.code <= current) return UpdateStatus(UpdateState.LATEST, main).also(report)
        // 6.7.1: yeni sürüm main'de görünür görünmez kullanıcıya söylenir (derleme/indirme sonra gelir).
        report(UpdateStatus(UpdateState.AVAILABLE, main))

        // Zaten indirilmiş ve doğrulanmış mı?
        readyApk(dir, current)?.let { (v, apk) ->
            if (v.code >= main.code) return UpdateStatus(UpdateState.READY, v, apk = apk, sizeBytes = apk.length()).also(report)
        }

        val q = "?platform=$PLATFORM"
        var found: Found? = null
        var size = -1L
        net.get("${ep.bridge}/latest$q").takeIf { it.ok }?.let { obj(it.body) }?.get("id")?.takeIf { it.isJsonPrimitive }?.let { idEl ->
            val (f, _) = verifyRun(net, ep, idEl.asLong.toString())
            if (f != null && f.version.code > current) found = f
        }
        if (found == null) {
            if (!allowDownload(-1)) return UpdateStatus(UpdateState.AVAILABLE, main).also(report)
            report(UpdateStatus(UpdateState.BUILDING, main, percent = 0))
            val r = net.post("${ep.bridge}/build", """{"platform":"$PLATFORM"}""", mapOf("Origin" to ep.origin, "Content-Type" to "application/json"))
            if (r.status == 429) return fail("busy", r.body, main)
            if (!r.ok) return fail("network", "derleme başlatılamadı: ${r.describe()}", main)
            val id = obj(r.body)?.get("id")?.asLong?.toString() ?: return fail("network", "run kimliği yok", main)
            val deadline = System.currentTimeMillis() + buildTimeoutMin * 60_000L
            while (true) {
                val b = net.get("${ep.bridge}/build/$id$q").takeIf { it.ok }?.let { obj(it.body) }
                if (b != null && b.get("status")?.asString == "completed") {
                    if (b.get("conclusion")?.asString != "success") return fail("build_failed", v = main)
                    size = b.get("size")?.asLong ?: -1
                    break
                }
                b?.get("percent")?.asInt?.let { report(UpdateStatus(UpdateState.BUILDING, main, percent = it)) }
                if (System.currentTimeMillis() > deadline) return fail("build_timeout", v = main)
                if (!sleep(pollSeconds, cancelled)) return fail("cancelled", v = main)
            }
            val (f, err) = verifyRun(net, ep, id)
            found = f ?: return fail("verify", err, main)
            if (f.version.code <= current) return fail("not_newer", f.version.name, main)
        }
        val f = found!!
        if (!allowDownload(size)) return UpdateStatus(UpdateState.AVAILABLE, f.version, sizeBytes = size).also(report)

        report(UpdateStatus(UpdateState.DOWNLOADING, f.version, percent = 0, sizeBytes = size))
        dir.mkdirs()
        dir.listFiles()?.forEach { if (it.name.startsWith("PPL-")) it.delete() }
        val zip = File(dir, "download.zip")
        val err = net.download("${ep.bridge}/download/${f.runId}$q", zip) { got ->
            if (size > 0) report(UpdateStatus(UpdateState.DOWNLOADING, f.version, percent = (got * 100 / size).toInt().coerceIn(0, 99), sizeBytes = size))
        }
        if (err != null) {
            zip.delete()
            return fail("download", err, f.version)
        }
        val apk = File(dir, "PPL-${f.version.code}.apk")
        val bad = extractVerified(zip, f.apk, f.apkSha, apk)
        zip.delete()
        if (bad != null) return fail("verify", bad, f.version)
        File(dir, "PPL-${f.version.code}.sha256").writeText("${f.apkSha}\n${f.version.name}\n")
        return UpdateStatus(UpdateState.READY, f.version, apk = apk, sizeBytes = apk.length()).also(report)
    }
}

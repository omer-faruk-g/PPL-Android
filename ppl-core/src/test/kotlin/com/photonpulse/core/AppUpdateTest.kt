package com.photonpulse.core

import com.google.gson.JsonParser
import com.google.gson.JsonObject
import com.photonpulse.core.catalog.HttpResult
import com.photonpulse.core.update.*
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** v6.5 otomatik güncelleme: sürüm, run doğrulama, parmak izi, sahte ağla akış, köprünün değiştirdiği APK'nın reddi. */
class AppUpdateTest {
    @get:Rule val tmp = TemporaryFolder()

    private val repo = "omer-faruk-g/PPL-Android"
    private val sha40 = "0123456789abcdef0123456789abcdef01234567"
    private val ep = UpdateEndpoints()
    private val apkBytes = "yeni apk".toByteArray()
    private val apkName = "PhotonPulseLauncher-6.5.0-arm64.apk"

    private fun runJson(branch: String = "main", title: String = "PPL android build") =
        """{"path":".github/workflows/on-demand-build.yml","repository":{"full_name":"omer-faruk-g/PPL-Android"},"head_branch":"$branch",
           "event":"workflow_dispatch","status":"completed","conclusion":"success","display_title":"$title","head_sha":"$sha40"}"""

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val bo = java.io.ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> files.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return bo.toByteArray()
    }

    private inner class Fake(var zipBytes: ByteArray) : UpdateNet {
        val get = HashMap<String, HttpResult>()
        val posts = ArrayList<String>()
        var postReply = HttpResult(200, """{"id":777}""")
        var polls = 1
        var downloads = 0
        override fun get(url: String, headers: Map<String, String>): HttpResult {
            if (url == "${ep.bridge}/build/777?platform=android")
                return if (polls-- > 0) HttpResult(200, """{"status":"in_progress","percent":40}""")
                else HttpResult(200, """{"status":"completed","conclusion":"success","size":${zipBytes.size}}""")
            return get[url] ?: HttpResult(404)
        }
        override fun post(url: String, body: String, headers: Map<String, String>): HttpResult {
            posts += "$url $body ${headers["Origin"]}"
            return postReply
        }
        override fun download(url: String, dst: File, onBytes: (Long) -> Unit): String? {
            downloads++
            if (!url.startsWith("${ep.bridge}/download/777")) return "adres"
            dst.writeBytes(zipBytes); onBytes(zipBytes.size.toLong()); return null
        }
        fun github(mainCode: Int = 60500) {
            get["${ep.raw}/$repo/main/ZalithLauncher/gradle.properties"] = HttpResult(200, "launcher_version_code=$mainCode\nlauncher_version_name=6.5.0\n")
            get["${ep.raw}/$repo/$sha40/ZalithLauncher/gradle.properties"] = HttpResult(200, "launcher_version_code=60500\nlauncher_version_name=6.5.0\n")
            get["${ep.api}/repos/$repo/actions/runs/777"] = HttpResult(200, runJson())
            get["${ep.api}/repos/$repo/actions/runs/777/jobs?per_page=50"] = HttpResult(200, """{"jobs":[{"id":4242,"name":"Package","conclusion":"success"}]}""")
            get["${ep.api}/repos/$repo/check-runs/4242/annotations?per_page=50"] =
                HttpResult(200, """[{"title":"SHA256","message":"$apkName ${Hashes.sha256(apkBytes)}"},{"title":"x","message":"y"}]""")
        }
    }

    @Test fun versionAndRunChecks() {
        assertEquals(AppVersion(60500, "6.5.0"), AppUpdate.parseVersion("# x\nlauncher_version_code=60500\nlauncher_version_name=6.5.0\n"))
        assertNull(AppUpdate.parseVersion("launcher_version_code=abc\nlauncher_version_name=6.5.0"))
        assertNull(AppUpdate.parseVersion("launcher_version_code=1\nlauncher_version_name=6.5;rm"))
        fun o(s: String) = JsonParser.parseString(s) as JsonObject
        assertNull(AppUpdate.checkRun(o(runJson()), repo))
        assertNull(AppUpdate.checkRun(o(runJson()), "omer-faruk-g/ppl-android"))
        assertNotNull(AppUpdate.checkRun(o(runJson(branch = "claude/x")), repo))
        assertNotNull(AppUpdate.checkRun(o(runJson(title = "PPL windows build")), repo))
        assertNotNull(AppUpdate.checkRun(o(runJson()), "baska/depo"))
        val sums = AppUpdate.parseSums("""[{"title":"SHA256","message":"../a.apk ${"a".repeat(64)}"},{"title":"SHA256","message":"b.apk ${"b".repeat(64)}"}]""")
        assertEquals(setOf("b.apk"), sums.keys)
        assertNull(AppUpdate.apkOf(sums + ("c.apk" to "c".repeat(64))))
    }

    @Test fun latestBuildDownloadsVerifiesAndCaches() {
        val f = Fake(zip(apkName to apkBytes, "BUILD-INFO.txt" to "x".toByteArray()))
        f.github()
        f.get["${ep.bridge}/latest?platform=android"] = HttpResult(200, """{"id":777}""")
        val dir = tmp.newFolder("u")
        val r = AppUpdate.runOnce(f, ep, 60300, dir, pollSeconds = 0)
        assertEquals(r.detail, UpdateState.READY, r.state)
        assertEquals("6.5.0", r.version?.name)
        assertArrayEquals(apkBytes, r.apk!!.readBytes())
        assertTrue(f.posts.isEmpty())
        // ikinci denetim: indirme yok
        val again = AppUpdate.runOnce(f, ep, 60300, dir, pollSeconds = 0)
        assertEquals(UpdateState.READY, again.state)
        assertEquals(1, f.downloads)
        // güncel
        assertEquals(UpdateState.LATEST, AppUpdate.runOnce(f, ep, 60500, dir).state)
    }

    @Test fun buildsOnServerWhenNoFreshBuild() {
        val f = Fake(zip(apkName to apkBytes))
        f.github()
        val seen = ArrayList<UpdateState>()
        val r = AppUpdate.runOnce(f, ep, 60300, tmp.newFolder("u"), report = { seen += it.state }, pollSeconds = 0)
        assertEquals(UpdateState.READY, r.state)
        assertEquals(listOf("${ep.bridge}/build {\"platform\":\"android\"} https://omer-faruk-g.github.io"), f.posts)
        assertTrue(UpdateState.BUILDING in seen && UpdateState.DOWNLOADING in seen)
        assertEquals(UpdateState.AVAILABLE, seen.first())  // 6.7.1: önce "güncelleme var" söylenir
    }

    @Test fun meteredNetworkStopsAtAvailable() {
        val f = Fake(zip(apkName to apkBytes))
        f.github()
        f.get["${ep.bridge}/latest?platform=android"] = HttpResult(200, """{"id":777}""")
        val r = AppUpdate.runOnce(f, ep, 60300, tmp.newFolder("u"), allowDownload = { false })
        assertEquals(UpdateState.AVAILABLE, r.state)
        assertEquals(0, f.downloads)
        assertTrue(f.posts.isEmpty())
    }

    @Test fun swappedApkFromBridgeIsRejected() {
        val f = Fake(zip(apkName to "zararli".toByteArray()))
        f.github()
        f.get["${ep.bridge}/latest?platform=android"] = HttpResult(200, """{"id":777}""")
        val dir = tmp.newFolder("u")
        val r = AppUpdate.runOnce(f, ep, 60300, dir, pollSeconds = 0)
        assertEquals(UpdateState.FAILED, r.state)
        assertEquals("verify", r.reason)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".apk") })
    }

    @Test fun rateLimitIsReported() {
        val f = Fake(ByteArray(0))
        f.github()
        f.postReply = HttpResult(429, """{"error":"limit"}""")
        assertEquals("busy", AppUpdate.runOnce(f, ep, 60300, tmp.newFolder("u")).reason)
    }

    @Test fun httpClientFollowsRedirectAndPosts() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var origin: String? = null
        var auth: String? = null
        server.createContext("/build") { ex ->
            origin = ex.requestHeaders.getFirst("Origin")
            val b = """{"id":5,"got":"${ex.requestBody.readBytes().toString(Charsets.UTF_8).length}"}""".toByteArray()
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/download") { ex ->
            ex.responseHeaders.add("Location", "http://localhost:${server.address.port}/blob")
            ex.sendResponseHeaders(302, -1); ex.close()
        }
        server.createContext("/blob") { ex ->
            auth = ex.requestHeaders.getFirst("Origin")
            val b = "zipverisi".toByteArray()
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val net = UpdateHttp("PPL-test")
            val r = net.post("$base/build", """{"platform":"android"}""", mapOf("Origin" to "https://omer-faruk-g.github.io"))
            assertTrue(r.ok)
            assertEquals("https://omer-faruk-g.github.io", origin)
            val dst = File(tmp.root, "d.zip")
            assertNull(net.download("$base/download/5", dst) {})
            assertEquals("zipverisi", dst.readText())
            assertNull(auth)  // başlıklar başka ana makineye taşınmaz
        } finally {
            server.stop(0)
        }
    }
}

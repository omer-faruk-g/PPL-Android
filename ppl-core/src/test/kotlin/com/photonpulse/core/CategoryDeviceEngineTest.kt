package com.photonpulse.core

import com.photonpulse.core.category.Category
import com.photonpulse.core.category.CategoryStore
import com.photonpulse.core.device.*
import com.photonpulse.core.engine.Engine
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CategoryDeviceEngineTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun firstRunHasThreeEmptyCategories() {
        val s = CategoryStore(File(tmp.root, "ppl/categories.json")) { 1L }.load()
        assertEquals(listOf("pvp", "survival", "smp"), s.categories.map { it.id })
        assertTrue(s.categories.none { it.ready }); assertTrue(s.categories.all { it.engine })
        assertEquals("pvp", s.selected)
    }

    @Test fun addSaveLoadRoundTrip() {
        val f = File(tmp.root, "ppl/categories.json")
        val st = CategoryStore(f) { 7L }
        var s = st.load()
        val (s2, c) = st.add(s, "Gece Şöleni", "custom")!!
        assertEquals("gece-soleni", c.id); assertEquals("gece-soleni", s2.selected)
        val (s3, c2) = st.add(s2, "Gece Şöleni", "custom")!!
        assertEquals("gece-soleni-2", c2.id)
        s = st.update(s3, c.copy(versionName = Category.versionFolder(c.id), catalogId = "abc"))
        st.save(s)
        val back = st.load()
        assertEquals(s, back)
        assertEquals("PPL-gece-soleni", back.categories.first { it.id == "gece-soleni" }.versionName)
        assertNull(st.add(back, "", "custom")); assertNull(st.add(back, "x", "nope"))
        val removed = st.remove(back, "gece-soleni-2")
        assertEquals(4, removed.categories.size); assertEquals("pvp", st.remove(CategoryStore.State("pvp", listOf(back.categories[0])), "pvp").selected)
    }

    @Test fun corruptFileIsBackedUp() {
        val f = File(tmp.root, "categories.json").apply { writeText("{bozuk") }
        val s = CategoryStore(f).load()
        assertEquals(3, s.categories.size); assertTrue(File(tmp.root, "categories.json.bozuk").isFile)
        f.writeText("""{"format":"ppl-categories/1","selected":"zz","categories":[{"id":"Bad Id","name":"x","kind":"pvp"},{"id":"ok","name":"Tamam","kind":"smp"}]}""")
        val s2 = CategoryStore(f).load()
        assertEquals(listOf("ok"), s2.categories.map { it.id }); assertEquals("ok", s2.selected)
        assertEquals("", s2.categories[0].versionName)
    }

    private fun scan(r: String, v: String = "Qualcomm", vk: String = "1.3.128", ram: Long = 8000, abi: String = "arm64-v8a") =
        DeviceProfiler.profile(DeviceScan(r, v, vk, "kalama", ram, abi))

    @Test fun deviceProfiles() {
        val a = scan("Adreno (TM) 740")
        assertEquals(GpuVendor.ADRENO, a.vendor); assertEquals(RendererChoice.MOBILEGLUES, a.recommended); assertEquals(740, DeviceProfiler.adrenoModel("Adreno (TM) 740"))
        val m = scan("Mali-G78 MP14", "ARM")
        assertEquals(GpuVendor.MALI, m.vendor); assertEquals(RendererChoice.MOBILEGLUES, m.recommended)
        val weak = scan("Mali-G52", "ARM", vk = "", ram = 3000)
        assertEquals(RendererChoice.MOBILEGLUES, weak.recommended)
        assertTrue(weak.notes.containsAll(listOf("ppl_note_no_vulkan", "ppl_note_low_ram")))
        assertEquals(GpuVendor.POWERVR, scan("PowerVR Rogue GE8320", "Imagination Technologies").vendor)
        assertEquals(RendererChoice.NG_GL4ES, scan("PowerVR Rogue GE8320", "Imagination Technologies").recommended)
        assertEquals(GpuVendor.XCLIPSE, scan("Samsung Xclipse 940", "Samsung").vendor)
        assertFalse(scan("Adreno 610", abi = "armeabi-v7a").supported)
        assertEquals(2048, scan("Adreno 740", ram = 8000).recommendedXmxMb)
        assertEquals(1024, scan("Adreno 740", ram = 2000).recommendedXmxMb)
        assertEquals(4096, scan("Adreno 740", ram = 24000).recommendedXmxMb)
    }

    @Test fun engineInstallAndRetire() {
        val jar = tmp.newFile("engine.jar").apply { writeBytes(ByteArray(300) { 3 }) }
        val sha = Hashes.file(jar).sha256
        val game = tmp.newFolder("game")
        File(game, "mods").mkdirs(); File(game, "mods/hybridengine-5.1.0.jar").writeText("eski")
        assertEquals(Engine.InstallResult.Installed, Engine.install(jar, sha, game, "1.21.8", "fabric"))
        assertTrue(File(game, "mods/${Engine.JAR}").isFile); assertTrue(File(game, "mods/.ppl_old/hybridengine-5.1.0.jar").isFile)
        assertEquals(Engine.InstallResult.AlreadyCurrent, Engine.install(jar, sha, game, "1.21.8", "fabric"))
        assertEquals(Engine.InstallResult.Skipped("ppl_engine_mc_unsupported"), Engine.install(jar, sha, game, "1.12.2", "fabric"))
        assertEquals(Engine.InstallResult.Skipped("ppl_engine_needs_fabric"), Engine.install(jar, sha, game, "1.21.8", "vanilla"))
        assertEquals(Engine.InstallResult.Skipped("ppl_engine_corrupt"), Engine.install(jar, "0".repeat(64), game, "26.4", "fabric"))
        assertTrue(Engine.disable(game)); assertFalse(File(game, "mods/${Engine.JAR}").exists())
    }

    @Test fun engineLiteVersions() {
        assertTrue(Engine.fullMc("1.21.8") && Engine.fullMc("26.4") && !Engine.fullMc("1.21.5"))
        assertTrue(Engine.liteMc("1.21.5") && Engine.liteMc("1.16.5") && Engine.liteMc("1.14") && Engine.liteMc("26.1") && Engine.liteMc("1.20.1-rc1"))
        assertFalse(Engine.liteMc("1.21.8") || Engine.liteMc("1.12.2") || Engine.liteMc("1.8.9") || Engine.liteMc("25w14a") || Engine.liteMc("b1.7.3") || Engine.liteMc(""))
        assertTrue(Engine.supportsMc("1.18.2") && !Engine.supportsMc("1.13.2"))
        assertEquals(21, Engine.minJava(8)); assertEquals(21, Engine.minJava(17)); assertEquals(25, Engine.minJava(25))
    }

    @Test fun launchPropsAndCrashScan() {
        val p = Engine.launchProperties("opengles3_desktopgl_zink_kopper", false, GpuVendor.MALI, false)
        assertEquals("zink", p["ppl.renderer"]); assertEquals("mali", p["ppl.gpu"]); assertEquals("true", p["ppl.android"])
        assertEquals("vulkan", Engine.launchProperties("opengles3", true, GpuVendor.ADRENO, true)["ppl.renderer"])
        assertEquals("unknown", Engine.launchProperties("plugin-x", false, GpuVendor.OTHER, false)["ppl.renderer"])
        // 7.1.1: gerçek ekran Hz'i motora geçer; geçersiz/bilinmeyen değer hiç yazılmaz (motor GLFW'nin 60'ını kullanır)
        assertEquals("120", Engine.launchProperties("opengles3", false, GpuVendor.ADRENO, false, 120)[Engine.DISPLAY_HZ])
        assertFalse(Engine.DISPLAY_HZ in p)
        assertFalse(Engine.DISPLAY_HZ in Engine.launchProperties("opengles3", false, GpuVendor.ADRENO, false, 0))
        assertFalse(Engine.DISPLAY_HZ in Engine.launchProperties("opengles3", false, GpuVendor.ADRENO, false, 5000))
        val engineCrash = "[main/INFO]: ok\njava.lang.IllegalStateException: boom\n\tat com.hybridengine.core.Features.tick(Features.java:10)\n\tat net.minecraft.X.y(X.java:1)"
        val otherCrash = "java.lang.NullPointerException\n\tat net.fabricmc.Foo.bar(Foo.java:3)\n\tat com.hybridengine.core.Features.tick(Features.java:10)"
        val soFail = "java.lang.UnsatisfiedLinkError: dlopen failed: libengine.so not found"
        assertTrue(Engine.crashedByEngine(engineCrash)); assertFalse(Engine.crashedByEngine(otherCrash))
        assertTrue(Engine.crashedByEngine(soFail)); assertFalse(Engine.crashedByEngine("[main/INFO]: Stopping!"))
        // 6.3: çizici/bağlam çöküşü ve genel çöküş ayrımı
        val windowFail = "[Render thread/ERROR]: GLFW error 65543: EGL: Failed to create context\n---- Minecraft Crash Report ----\nDescription: Initializing game\njava.lang.IllegalStateException: Failed to create window"
        assertTrue(Engine.crashedByRenderer(windowFail)); assertTrue(Engine.crashed(windowFail)); assertFalse(Engine.crashedByEngine(windowFail))
        assertFalse(Engine.crashedByRenderer(engineCrash)); assertFalse(Engine.crashed("[main/INFO]: Stopping!"))
        assertTrue(Engine.crashed("#@!@# Game crashed! Crash report saved to: x"))
    }
}

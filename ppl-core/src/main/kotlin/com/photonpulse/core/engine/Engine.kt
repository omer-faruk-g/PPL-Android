package com.photonpulse.core.engine

import com.photonpulse.core.Hashes
import com.photonpulse.core.device.GpuVendor
import com.photonpulse.core.device.RendererChoice
import java.io.File

/** HybridEngine'in APK içine gömülü evrensel jar'ı ile ilgili kurallar (ağ yok, saf dosya işi). */
object Engine {
    const val VERSION = "7.7.0"
    const val JAR = "hybridengine-$VERSION.jar"

    /** Evrensel jar'ın tam adaptörleri (v4.0): 1.21.4, 1.21.7-1.21.8, 1.21.11, 26.4 (hızlı seçimler de bunlar). */
    val SUPPORTED_MC = setOf("1.21.4", "1.21.7", "1.21.8", "1.21.11", "26.4")

    fun supports(mc: String, loader: String) = loader == "fabric" && supportsMc(mc)

    /**
     * 6.8 (motor 7.2): Sürüm HybridEngine'i taşıyabilir mi (Fabric gerekir). Tam adaptörlü sürümlere ek olarak her
     * Fabric sürümü (1.14+) HybridEngine Lite ile çalışır. Android'de Legacy Fabric yok: 1.14 öncesi motorsuz.
     */
    fun supportsMc(mc: String) = fullMc(mc) || liteMc(mc)

    /** Çizim özellikleri (render ölçeği, kare üretimi, Hi-Z, oyuncu LOD) olan tam adaptör. */
    fun fullMc(mc: String) = mc in SUPPORTED_MC

    /** HybridEngine Lite: 1.14+ sayısal sürüm (ön sürüm eki "-rc1" yok sayılır; "25w14a" gibi snapshot'lar hayır). */
    fun liteMc(mc: String): Boolean {
        val base = mc.substringBefore('-').substringBefore('+')
        if (base.isEmpty() || base.any { !it.isDigit() && it != '.' } || fullMc(base)) return false
        val p = base.split('.').map { it.toIntOrNull() ?: 0 }
        val major = p.getOrElse(0) { 0 }
        return major >= 26 || (major == 1 && p.getOrElse(1) { 0 } >= 14)
    }

    /** HybridEngine'li profil en az Java 21 ister (mod Java 21 ile derlenir; Mojang 1.20.4 ve öncesine 8/16/17 verir). */
    fun minJava(mojangMajor: Int) = maxOf(mojangMajor, 21)

    sealed interface InstallResult {
        data object Installed : InstallResult
        data object AlreadyCurrent : InstallResult
        data class Skipped(val reasonKey: String) : InstallResult
    }

    /**
     * Gömülü jar'ı `<gameDir>/mods/` içine koyar, eski `hybridengine*.jar` dosyalarını `.ppl_old/` altına taşır.
     * Desteklenmeyen sürüm ya da yükleyicide hiçbir şeye dokunmaz.
     */
    fun install(jar: File, expectedSha256: String, gameDir: File, mc: String, loader: String): InstallResult {
        if (!supports(mc, loader)) return InstallResult.Skipped(if (loader != "fabric") "ppl_engine_needs_fabric" else "ppl_engine_mc_unsupported")
        if (!jar.isFile) return InstallResult.Skipped("ppl_engine_missing")
        if (expectedSha256.isNotEmpty() && Hashes.file(jar).sha256 != expectedSha256) return InstallResult.Skipped("ppl_engine_corrupt")
        val mods = File(gameDir, "mods").apply { mkdirs() }
        val dst = File(mods, JAR)
        if (dst.isFile && dst.length() == jar.length() && Hashes.file(dst).sha256 == Hashes.file(jar).sha256) {
            retireOld(mods)
            return InstallResult.AlreadyCurrent
        }
        retireOld(mods)
        jar.copyTo(dst, overwrite = true)
        return InstallResult.Installed
    }

    /** Kategoride motor kapatılınca jar `.ppl_old/` altına çekilir (silinmez). */
    fun disable(gameDir: File): Boolean = retireOld(File(gameDir, "mods"), keepCurrent = false) > 0

    private fun retireOld(mods: File, keepCurrent: Boolean = true): Int {
        val old = mods.listFiles { f -> f.isFile && f.name.lowercase().startsWith("hybridengine") && f.name.endsWith(".jar") }
            ?.filter { !keepCurrent || it.name != JAR } ?: return 0
        if (old.isEmpty()) return 0
        val dir = File(mods, ".ppl_old").apply { mkdirs() }
        old.forEach { f -> if (!f.renameTo(File(dir, f.name))) f.delete() }
        return old.size
    }

    /**
     * Oyun JVM'ine geçen sistem özellikleri (mod tarafında com.hybridengine.core.MobileGate okur).
     * Bilinmeyen renderer "unknown" olarak geçer: mod o durumda render ölçeği gibi riskli özellikleri kapatır.
     */
    fun launchProperties(
        rendererZlId: String?, vulkanBackend: Boolean, vendor: GpuVendor, safeMode: Boolean, displayHz: Int = 0,
    ): Map<String, String> {
        val renderer = if (vulkanBackend) "vulkan" else RendererChoice.fromZlId(rendererZlId)?.pplName ?: "unknown"
        return linkedMapOf(
            "ppl.android" to "true",
            "ppl.renderer" to renderer,
            "ppl.gpu" to vendor.id,
            "ppl.safeMode" to safeMode.toString(),
            "ppl.client" to "Photon Pulse Launcher $VERSION",
        ).apply {
            // 7.1.1: glfwstub her zaman 60 Hz der; motorun sunum sınırı gerçek ekran hızını buradan alır (120/144 Hz).
            if (displayHz in 30..1000) put(DISPLAY_HZ, displayHz.toString())
        }
    }

    /**
     * 7.1 Uzak Ufuk (HybridEngine HorizonConfig): kategori anahtarı. Açıkken telefonda ufuk 20 chunk, gerçek görüş
     * mesafesi bu oturumda en çok 6 chunk (motorun Android varsayılanları).
     */
    fun horizonProperties(on: Boolean): Map<String, String> = mapOf(HORIZON to on.toString())

    const val HORIZON = "hybridengine.horizon"

    /** Motorun okuduğu ekran tazeleme hızı özelliği (com.hybridengine.core.DisplayHz). */
    const val DISPLAY_HZ = "hybridengine.displayHz"

    /**
     * Oyun günlüğünden motorun çöküşe yol açıp açmadığını kestirir: HybridEngine yığın izi, motor .so'sunun
     * yüklenememesi ya da HybridEngine mixin hatası. Başka modların çöküşü motoru güvenli moda almaz.
     */
    /**
     * 6.3: Çizici (renderer) ya da GL bağlamı kaynaklı açılış çöküşü: pencere/bağlam oluşturulamadı, GLFW hatası,
     * çizici kütüphanesi yüklenemedi, sürücü/Zink hatası. Bu durumda launcher varsayılan çiziciye (MobileGlues) döner.
     */
    fun crashedByRenderer(log: String): Boolean {
        val l = log.lowercase()
        return RENDERER_SIGNS.any { l.contains(it) }
    }

    private val RENDERER_SIGNS = listOf(
        "failed to create window", "glfw error", "couldn't set pixel format", "pixel format not accelerated",
        "unable to initialize opengl", "no opengl context", "egl_bad", "eglcreatecontext", "eglmakecurrent failed",
        "zink: could not", "zink_create_screen", "failed to load driver", "libosmesa", "vkcreateinstance failed",
        "vk_error_initialization_failed", "vk_error_incompatible_driver", "gl_out_of_memory", "renderer library",
        "lwjgl.opengl.libname", "glgetstring returned null", "opengl 3.2 is not supported", "opengl 3.3",
    )

    /** Oyun gerçekten çöktü mü (Minecraft çökme raporu, ölümcül hata ya da yakalanmayan istisna). */
    fun crashed(log: String): Boolean =
        log.contains("---- Minecraft Crash Report ----") || log.contains("#@!@# Game crashed") ||
            log.contains("A fatal error has been detected by the Java Runtime") || log.contains("Exception in thread \"main\"") ||
            log.contains("Exception in thread \"Render thread\"")

    fun crashedByEngine(log: String): Boolean {
        val lines = log.lineSequence().toList()
        val crash = lines.indexOfFirst { l ->
            l.contains("Exception") || l.contains("Error:") || l.contains("#@!@# Game crashed") || l.contains("---- Minecraft Crash Report ----")
        }
        if (crash < 0) return false
        val tail = lines.drop(crash).take(80)
        val firstFrame = tail.firstOrNull { it.trimStart().startsWith("at ") }?.trim() ?: ""
        return firstFrame.startsWith("at com.hybridengine.") ||
            tail.any { it.contains("UnsatisfiedLinkError") && it.contains("libengine") } ||
            tail.any { it.contains("Mixin") && it.contains("hybridengine") && (it.contains("failed") || it.contains("Critical")) }
    }
}

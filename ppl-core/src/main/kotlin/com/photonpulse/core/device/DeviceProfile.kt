package com.photonpulse.core.device

import java.util.Locale

enum class GpuVendor(val id: String, val label: String) {
    ADRENO("adreno", "Adreno"),
    MALI("mali", "Mali"),
    POWERVR("powervr", "PowerVR"),
    XCLIPSE("xclipse", "Xclipse"),
    OTHER("other", "GPU"),
}

/** İlk açılış donanım taraması sonucu (Android tarafı doldurur: GLES/EGL sorgusu, Vulkan özelliği, RAM). */
data class DeviceScan(
    val glRenderer: String,
    val glVendor: String,
    /** Vulkan API sürümü, ör. "1.3.128"; Vulkan yoksa boş. */
    val vulkanVersion: String,
    val socPlatform: String,
    val totalRamMb: Long,
    val abi: String,
)

/** Önerilen renderer: ZL2 renderer kimlikleriyle eşleşir (RendererInterface.getRendererId). */
enum class RendererChoice(val zlId: String, val pplName: String) {
    NG_GL4ES("opengles3", "nggl4es"),
    MOBILEGLUES("opengles3_mobileglues", "mobileglues"),
    ZINK("opengles3_desktopgl_zink_kopper", "zink"),
    FREEDRENO("gallium_freedreno", "freedreno"),
    PANFROST("gallium_panfrost", "panfrost"),
    GL4ES("opengles2", "gl4es"),
    VIRGL("gallium_virgl", "virgl");

    companion object {
        fun fromZlId(id: String?): RendererChoice? = entries.firstOrNull { it.zlId == id }
    }
}

data class DeviceProfile(
    val vendor: GpuVendor,
    val gpuName: String,
    val vulkan: Boolean,
    val vulkan11: Boolean,
    val vulkanVersion: String,
    val ramMb: Long,
    val arm64: Boolean,
    val recommended: RendererChoice,
    /** Önerilen bellek (MB): RAM'in yaklaşık dörtte biri, 1024-4096. */
    val recommendedXmxMb: Int,
    /** Bu cihazda oyunu çalıştırmak mümkün mü (64 bit ARM şart). */
    val supported: Boolean,
    /** Kullanıcıya gösterilecek kısa uyarılar (anahtarlar, metin değil). */
    val notes: List<String>,
)

object DeviceProfiler {
    fun vendorOf(renderer: String, vendor: String, platform: String): GpuVendor {
        val r = "$renderer $vendor".lowercase(Locale.ROOT)
        return when {
            "adreno" in r || ("qualcomm" in r && "adreno" !in r && platform.startsWith("msm", true)) -> GpuVendor.ADRENO
            "qualcomm" in r -> GpuVendor.ADRENO
            "mali" in r || "immortalis" in r -> GpuVendor.MALI
            "powervr" in r || "imagination" in r -> GpuVendor.POWERVR
            "xclipse" in r || "samsung" in r && "amd" in r -> GpuVendor.XCLIPSE
            else -> GpuVendor.OTHER
        }
    }

    private fun parseVersion(v: String): Pair<Int, Int>? {
        val p = v.trim().split('.')
        val major = p.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = p.getOrNull(1)?.toIntOrNull() ?: 0
        return major to minor
    }

    /** Adreno model numarası (ör. "Adreno (TM) 730" -> 730); bulunamazsa 0. */
    fun adrenoModel(renderer: String): Int = Regex("""(?i)adreno[^0-9]*([0-9]{3})""").find(renderer)?.groupValues?.get(1)?.toInt() ?: 0

    fun profile(s: DeviceScan): DeviceProfile {
        val vendor = vendorOf(s.glRenderer, s.glVendor, s.socPlatform)
        val vk = parseVersion(s.vulkanVersion)
        val vulkan = vk != null && vk.first >= 1
        val vulkan11 = vk != null && (vk.first > 1 || vk.second >= 1)
        val arm64 = s.abi == "arm64-v8a"
        val notes = ArrayList<String>()
        val adreno = adrenoModel(s.glRenderer)
        // Seçim sırası: Adreno 6xx-7xx Turnip (Freedreno) sürücüsüyle Zink'te en kararlı; Vulkan 1.1+ olan diğer GPU'larda
        // Zink; Vulkan yoksa ya da zayıfsa MobileGlues (GLES 3.2 üstünde) ve en sonda NG-GL4ES.
        val rec = when {
            vendor == GpuVendor.ADRENO && adreno in 610..799 && vulkan11 -> RendererChoice.ZINK
            vulkan11 && vendor != GpuVendor.POWERVR && s.totalRamMb >= 4096 -> RendererChoice.ZINK
            s.glRenderer.isNotEmpty() && vendor != GpuVendor.POWERVR -> RendererChoice.MOBILEGLUES
            else -> RendererChoice.NG_GL4ES
        }
        if (!vulkan) notes += "ppl_note_no_vulkan"
        if (vendor == GpuVendor.POWERVR) notes += "ppl_note_powervr"
        if (s.totalRamMb in 1..3999) notes += "ppl_note_low_ram"
        if (!arm64) notes += "ppl_note_not_arm64"
        val xmx = ((s.totalRamMb / 4 + 128) / 256 * 256).coerceIn(1024, 4096).toInt()  // en yakın 256 MB
        return DeviceProfile(
            vendor, s.glRenderer.ifBlank { vendor.label }, vulkan, vulkan11, s.vulkanVersion, s.totalRamMb, arm64, rec,
            xmx, supported = arm64, notes = notes,
        )
    }
}

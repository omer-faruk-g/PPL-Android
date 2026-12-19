package com.photonpulse.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import com.movtery.zalithlauncher.setting.RendererSettings
import com.photonpulse.core.device.DeviceProfile
import com.photonpulse.core.device.DeviceProfiler
import com.photonpulse.core.device.DeviceScan
import com.photonpulse.core.device.GpuVendor
import java.util.Locale

/**
 * İlk açılış donanım taraması: GLES dizeleri geçici bir EGL bağlamından (yüzeysiz), Vulkan sürümü PackageManager
 * özelliğinden, RAM ActivityManager'dan. Hiçbir adım fırlatmaz; okunamayan alan boş kalır.
 */
object PplDevice {
    fun scan(context: Context): DeviceScan {
        val (renderer, vendor) = runCatching { glStrings() }.getOrDefault("" to "")
        val mem = ActivityManager.MemoryInfo()
        runCatching { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem) }
        val platform = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
        return DeviceScan(
            glRenderer = renderer, glVendor = vendor, vulkanVersion = vulkanVersion(context.packageManager),
            socPlatform = platform.orEmpty().lowercase(Locale.ROOT), totalRamMb = mem.totalMem / (1024 * 1024),
            abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
        )
    }

    fun profile(context: Context): DeviceProfile = DeviceProfiler.profile(scan(context))

    /**
     * 7.1.1: oyun penceresinin çalışacağı tazeleme hızı (Hz, yuvarlanmış; okunamazsa 0). "En yüksek tazeleme hızını
     * iste" açıkken (varsayılan) VMActivity aynı çözünürlükteki en yüksek modu seçer; burada da aynı mod okunur.
     * Motorun sunum sınırı bunu kullanır: glfwstub her zaman 60 Hz dediği için 120 Hz ekrana yalnızca 60 kare gidiyordu.
     */
    fun displayHz(context: Context): Int = runCatching {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return 0
        val current = display.mode
        val rate = if (RendererSettings.requestMaxRefreshRate.getValue()) {
            display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxOfOrNull { it.refreshRate } ?: current.refreshRate
        } else current.refreshRate
        Math.round(rate)
    }.getOrDefault(0)

    /** FEATURE_VULKAN_HARDWARE_VERSION: (major << 22) | (minor << 12) | patch. */
    private fun vulkanVersion(pm: PackageManager): String {
        val f = pm.systemAvailableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION } ?: return ""
        val v = f.version
        if (v <= 0) return ""
        return "${v ushr 22}.${(v ushr 12) and 0x3ff}.${v and 0xfff}"
    }

    private fun glStrings(): Pair<String, String> {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(display, null, 0, null, 0)) return "" to ""
        try {
            val configs = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            val attrs = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE)
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) || n[0] == 0) return "" to ""
            val ctx = EGL14.eglCreateContext(display, configs[0]!!, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            if (ctx == EGL14.EGL_NO_CONTEXT) return "" to ""
            try {
                if (!EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, ctx)) return "" to ""
                return GLES20.glGetString(GLES20.GL_RENDERER).orEmpty() to GLES20.glGetString(GLES20.GL_VENDOR).orEmpty()
            } finally {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroyContext(display, ctx)
            }
        } finally {
            EGL14.eglTerminate(display)
        }
    }
}

/** Küçük PPL tercihleri (SharedPreferences "ppl"). */
class PplPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("ppl", Context.MODE_PRIVATE)
    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = p.edit().putBoolean("onboarded", v).apply()
    var gpuVendor: GpuVendor
        get() = GpuVendor.entries.firstOrNull { it.id == p.getString("gpuVendor", "") } ?: GpuVendor.OTHER
        set(v) = p.edit().putString("gpuVendor", v.id).apply()
    var deviceLine: String
        get() = p.getString("deviceLine", "").orEmpty()
        set(v) = p.edit().putString("deviceLine", v).apply()
    /** 6.3: çizici seçim politikası sürümü (2 = Zink artık otomatik seçilmez). */
    var rendererPolicy: Int
        get() = p.getInt("rendererPolicy", 0)
        set(v) = p.edit().putInt("rendererPolicy", v).apply()
    /** 7.1: oyun öne geçince launcher süreci tamamen kapanır (PplGameSleep); oyun bitince launcher yeniden açılır. */
    var launcherSleep: Boolean
        get() = p.getBoolean("launcherSleep", true)
        set(v) = p.edit().putBoolean("launcherSleep", v).apply()
}

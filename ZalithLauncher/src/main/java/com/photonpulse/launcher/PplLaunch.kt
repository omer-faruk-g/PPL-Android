package com.photonpulse.launcher

import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.version.installed.Version
import com.photonpulse.core.engine.Engine

/** GameLauncher.putJavaArgs buradan PPL sistem özelliklerini alır (HybridEngine MobileGate bunları okur). */
object PplLaunch {
    fun javaProperties(version: Version, rendererId: String?): Map<String, String> = runCatching {
        val ctx = GlobalContext
        val cat = PplHomeController.get(ctx).state.value.store.categories.firstOrNull { it.versionName == version.getVersionName() }
        // Vulkan arka ucunu mod kendisi algılar (GraphicsBackendDetector); burada yalnız renderer ve cihaz bilgisi geçer.
        Engine.launchProperties(rendererId, false, PplPrefs(ctx).gpuVendor, cat?.safeMode == true, PplDevice.displayHz(ctx)) +
            Engine.horizonProperties(cat?.horizon == true) +  // 7.1 Uzak Ufuk (kategori anahtarı dosyayı ezer)
            PplBench.launchProperties(version)  // tek dokunuşla FPS testi bekliyorsa
    }.getOrDefault(emptyMap())
}

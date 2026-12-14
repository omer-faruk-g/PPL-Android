package com.photonpulse.launcher

import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.device.RendererChoice

/**
 * 6.3: PPL'nin çizici (renderer) kararları. Varsayılan MobileGlues; Zink yalnız kullanıcı elle seçerse.
 * Telefonda "JVM -1 kodu ile kapandı" çöküşlerinin en sık nedeni, 6.0-6.2'nin çoğu cihaza otomatik seçtiği Kopper Zink'ti.
 */
object PplRenderer {
    const val POLICY = 2

    private fun idOf(choice: RendererChoice): String? =
        Renderers.getRenderers().firstOrNull { it.getRendererId() == choice.zlId }?.getUniqueIdentifier()

    /** 6.0-6.2'den yükseltmede bir kez: PPL'nin otomatik koyduğu Zink, MobileGlues ile değiştirilir. */
    fun migrate(prefs: PplPrefs) {
        if (prefs.rendererPolicy >= POLICY) return
        runCatching {
            val zink = idOf(RendererChoice.ZINK)
            val mg = idOf(RendererChoice.MOBILEGLUES)
            if (prefs.onboarded && zink != null && mg != null && RendererSettings.renderer.getValue() == zink) {
                RendererSettings.renderer.save(mg)
                Logger.info(PplAndroid.TAG, "Cizici politikasi 2: Kopper Zink -> MobileGlues")
            }
        }
        prefs.rendererPolicy = POLICY
    }

    /**
     * Çizici kaynaklı çöküşten sonra genel çiziciyi MobileGlues'a alır. Sürüme özel (elle seçilmiş) çizici varsa
     * ya da zaten MobileGlues ise dokunmaz; değiştirdiyse true.
     */
    fun fallBack(version: Version?): Boolean = runCatching {
        val mg = idOf(RendererChoice.MOBILEGLUES) ?: return false
        if (version != null && version.getVersionConfig().renderer.isNotEmpty()) return false
        if (RendererSettings.renderer.getValue() == mg) return false
        RendererSettings.renderer.save(mg)
        Logger.warning(PplAndroid.TAG, "Cizici kaynakli cokme: genel cizici MobileGlues yapildi")
        true
    }.getOrDefault(false)
}

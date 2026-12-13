package com.photonpulse.launcher

import android.content.Context
import com.movtery.zalithlauncher.BuildConfig
import com.photonpulse.core.Hashes
import com.photonpulse.core.engine.Engine
import java.io.File

/**
 * APK'ya derleme sırasında gömülen `assets/ppl/hybridengine-<sürüm>.jar` (git'te yok; CI ana PPL deposundan derler).
 * Jar ilk kullanımda uygulama klasörüne çıkarılır ve BuildConfig.PPL_ENGINE_SHA256 ile doğrulanır.
 */
object PplEngineAssets {
    private const val ASSET = "ppl/${Engine.JAR}"

    val expectedSha256: String get() = BuildConfig.PPL_ENGINE_SHA256

    /** Çıkarılmış jar ya da null (bu derlemede gömülü değil / bozuk). */
    fun jar(context: Context): File? {
        val dst = File(context.filesDir, "ppl/engine/${Engine.JAR}")
        if (dst.isFile && (expectedSha256.isEmpty() || Hashes.file(dst).sha256 == expectedSha256)) return dst
        return runCatching {
            dst.parentFile?.mkdirs()
            context.assets.open(ASSET).use { input -> dst.outputStream().use { input.copyTo(it) } }
            dst.takeIf { expectedSha256.isEmpty() || Hashes.file(it).sha256 == expectedSha256 }
        }.getOrNull()
    }
}

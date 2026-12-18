package com.photonpulse.launcher

import android.content.Context
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.Hashes
import com.photonpulse.core.bench.BenchHistory
import com.photonpulse.core.category.Category
import com.photonpulse.core.engine.Engine
import com.photonpulse.ui.common.PplStrings
import java.io.File
import java.util.Locale

/**
 * Tek dokunuşla FPS testi. PPL Bench modu (APK'ya gömülü, ana deponun bench/ klasöründen derlenir) yalnızca bu açılış
 * için kategorinin mods klasörüne konur ve oyun -Dpplbench.auto=true ile açılır: sabit seed dünyası, sabit kamera yolu,
 * 60 s ölçüm, sonuç <oyun klasörü>/pplbench/latest.json, oyun kendini kapatır. Uygulamaya dönülünce sonuç cihazdaki
 * geçmişe (ppl/bench-history.json) eklenir, önceki sürümün kaydıyla karşılaştırılır ve mod klasörden kaldırılır.
 */
object PplBench {
    private const val ASSET = "ppl/${BenchHistory.JAR}"

    private fun pendingFile() = File(getGameHome(), "ppl/bench-pending.txt")
    private fun historyFile() = File(getGameHome(), "ppl/bench-history.json")

    private fun jar(context: Context): File? {
        val sha = BuildConfig.PPL_BENCH_SHA256
        val dst = File(context.filesDir, "ppl/bench/${BenchHistory.JAR}")
        if (dst.isFile && (sha.isEmpty() || Hashes.file(dst).sha256 == sha)) return dst
        return runCatching {
            dst.parentFile?.mkdirs()
            context.assets.open(ASSET).use { input -> dst.outputStream().use { input.copyTo(it) } }
            dst.takeIf { sha.isEmpty() || Hashes.file(it).sha256 == sha }
        }.getOrNull()
    }

    /** Ana ekranda "FPS testi" düğmesi: hazır, Fabric'li 1.21.7-1.21.8 kategorisi. */
    fun benchable(v: Version?): Boolean {
        val info = v?.getVersionInfo() ?: return false
        return BenchHistory.supportsMc(info.minecraftVersion) && info.loaderInfos.any { it.loader == ModLoader.FABRIC }
    }

    /** Testi hazırlar; null = hazır (oyun açılabilir), değilse kullanıcıya gösterilecek metin anahtarı. */
    fun prepare(context: Context, c: Category, v: Version): String? {
        if (!benchable(v)) return "ppl_bench_unsupported"
        val src = jar(context) ?: return "ppl_bench_missing"
        return runCatching {
            val mods = File(v.getGameDir(), "mods").apply { mkdirs() }
            src.copyTo(File(mods, BenchHistory.JAR), overwrite = true)
            File(v.getGameDir(), "pplbench/latest.json").delete()
            pendingFile().parentFile?.mkdirs()
            pendingFile().writeText("${c.id}\n${v.getVersionName()}\n${System.currentTimeMillis()}\n${c.engine}\n")
            null
        }.getOrElse { Logger.error(PplAndroid.TAG, "FPS testi hazirlanamadi", it); "ppl_bench_missing" }
    }

    /** Normal "Oyna": yarım kalmış bir test sonraki açılışı ölçüme çevirmesin. */
    fun cancel(v: Version) {
        runCatching {
            pendingFile().delete()
            File(v.getGameDir(), "mods/${BenchHistory.JAR}").delete()
        }
    }

    /** PplLaunch: bu sürüm için bekleyen test varsa ölçer modunu kendiliğinden başlatan özellikler. */
    fun launchProperties(version: Version): Map<String, String> {
        val lines = runCatching { pendingFile().readLines() }.getOrNull() ?: return emptyMap()
        if (lines.getOrNull(1) != version.getVersionName()) return emptyMap()
        return mapOf(BenchHistory.PROP_AUTO to "true", BenchHistory.PROP_LABEL to "android")
    }

    /**
     * Uygulamaya dönüldüğünde: bekleyen testin sonucu varsa geçmişe ekler ve banner metnini döner; oyun sonuç yazmadan
     * kapandıysa (çöküş, geri tuşu) "tamamlanmadı" döner. Oyun hâlâ açılmadıysa null (bekler).
     */
    fun collect(strings: PplStrings, versionOf: (String) -> Version?): String? {
        val pending = pendingFile()
        val lines = runCatching { pending.readLines() }.getOrNull() ?: return null
        val v = versionOf(lines.getOrNull(1).orEmpty())
        val started = lines.getOrNull(2)?.toLongOrNull() ?: 0L
        val engineOn = lines.getOrNull(3) != "false"
        if (v == null) { pending.delete(); return null }
        val result = File(v.getGameDir(), "pplbench/latest.json")
        val log = v.getLatestLog()
        val finished = result.isFile && result.lastModified() >= started
        if (!finished && (!log.isFile || log.lastModified() < started)) return null  // oyun daha açılmadı
        pending.delete()
        File(v.getGameDir(), "mods/${BenchHistory.JAR}").delete()
        if (!finished) return strings["ppl_bench_failed"]
        val rec = BenchHistory.parse(runCatching { result.readText() }.getOrDefault(""), System.currentTimeMillis(),
            BuildConfig.VERSION_NAME, Engine.VERSION, engineOn) ?: return strings["ppl_bench_failed"]
        val verdict = BenchHistory.add(historyFile(), rec)
        Logger.info(PplAndroid.TAG, "FPS testi: ${rec.avgFps} FPS (${verdict.status}, ${verdict.deltaPct} %)")
        return message(strings, verdict)
    }

    private fun f0(d: Double) = String.format(Locale.getDefault(), "%.0f", d)

    fun message(strings: PplStrings, v: BenchHistory.Verdict): String {
        val avg = f0(v.current.avgFps)
        val low = f0(v.current.low1Fps)
        val p = v.previous ?: return strings.fmt("ppl_bench_result_first", avg, low)
        val delta = String.format(Locale.getDefault(), "%+.1f%%", v.deltaPct)
        val key = if (v.status == BenchHistory.Status.DROP) "ppl_bench_result_drop" else "ppl_bench_result_gain"
        return strings.fmt(key, avg, low, delta, p.build, f0(p.avgFps))
    }
}

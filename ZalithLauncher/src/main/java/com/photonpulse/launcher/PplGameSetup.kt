package com.photonpulse.launcher

import android.content.Context
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.addons.modloader.fabriclike.fabric.FabricAPIVersions
import com.movtery.zalithlauncher.game.addons.modloader.fabriclike.fabric.FabricVersions
import com.movtery.zalithlauncher.game.download.game.GameDownloadInfo
import com.movtery.zalithlauncher.game.download.game.GameInstaller
import com.movtery.zalithlauncher.game.path.getVersionsHome
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.category.Category
import com.photonpulse.core.engine.Engine
import com.photonpulse.ui.common.PplStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Bir PPL kategorisini oyuna hazırlar: ZL2'nin kendi kurucusuyla Minecraft + Fabric + Fabric API'yi `versions/PPL-<id>/`
 * içine izole kurar (createIsolation varsayılan açık), sonra HybridEngine'i ekler. 6.6: her Minecraft sürümü kurulabilir;
 * HybridEngine'siz sürümlerde Fabric isteğe bağlıdır.
 */
class PplGameSetup(private val context: Context, private val scope: CoroutineScope) {
    class SetupException(message: String) : Exception(message)

    /** İlerleme: (etiket, 0..1 ya da null). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    suspend fun install(
        strings: PplStrings,
        category: Category,
        mc: String,
        loaderVersion: String = "",
        progress: (String, Float?) -> Unit,
    ): String {
        val name = Category.versionFolder(category.id)
        if (VersionsManager.isVersionExists(name, checkJson = true)) {
            Logger.info(PplAndroid.TAG, "$name zaten kurulu, kategoriye bağlanıyor")
            return name
        }
        progress(strings["ppl_install_step_game"], null)
        // 6.6: HybridEngine'li sürümler ve katalog paketleri Fabric ister. Diğer sürümlerde Fabric varsa kurulur (mod
        // eklenebilsin), yoksa (1.14 öncesi, alfa/beta, Fabric'siz snapshot) saf Minecraft kurulur.
        val needFabric = loaderVersion.isNotEmpty() || Engine.supportsMc(mc)
        val fabric = withContext(Dispatchers.IO) {
            val list = runCatching { FabricVersions.fetchFabricLoaderList(mc) }
                .onFailure { if (needFabric) throw it else Logger.warning(PplAndroid.TAG, "Fabric listesi alinamadi: $mc", it) }
                .getOrNull() ?: emptyList()
            list.firstOrNull { loaderVersion.isNotEmpty() && it.version == loaderVersion } ?: list.firstOrNull { it.stable } ?: list.firstOrNull()
        }
        if (fabric == null && needFabric) throw SetupException(strings.fmt("ppl_err_no_fabric", mc))
        val api = if (fabric == null) null else withContext(Dispatchers.IO) {
            runCatching { FabricAPIVersions.fetchVersionList(mc)?.firstOrNull() }.getOrNull()
        }
        if (fabric != null && api == null && needFabric) throw SetupException(strings.fmt("ppl_err_no_fabric_api", mc))
        Logger.info(PplAndroid.TAG, "$name: Minecraft $mc, " + if (fabric != null) "Fabric ${fabric.version}" else "saf (Fabric yok)")
        val installer = GameInstaller(context, GameDownloadInfo(gameVersion = mc, customVersionName = name, fabric = fabric, fabricAPI = api), scope)
        val watcher = scope.launch {
            installer.tasksFlow.flatMapLatest { tasks ->
                val running = tasks.lastOrNull() ?: return@flatMapLatest flowOf(null)
                running.task.progress.combine(flowOf(PplAndroid.text(context, running.title))) { p, t -> t to p }
            }.collectLatest { v -> if (v != null) progress(v.first, v.second.takeIf { it in 0f..1f }) }
        }
        try {
            suspendCancellableCoroutine { cont ->
                installer.installGame(
                    isRunning = { cont.resumeWithException(SetupException(strings.fmt("ppl_err_install", "busy"))) },
                    onInstalled = { cont.resume(Unit) },
                    onError = { t -> cont.resumeWithException(t) },
                    onGameAlreadyInstalled = { cont.resumeWithException(SetupException(strings["ppl_err_exists"])) },
                )
                cont.invokeOnCancellation { installer.cancelInstall() }
            }
        } finally {
            watcher.cancel()
        }
        VersionsManager.refresh("PPL", trySetVersion = name)
        VersionsManager.waitForRefresh()
        return name
    }

    /** Kurulu ya da kurulmakta olan sürümün oyun klasörü (izolasyon açık: versions/<ad>/). */
    fun gameDirOf(versionName: String, version: Version?): File = version?.getGameDir() ?: File(getVersionsHome(), versionName)

    /** Kategorinin motor tercihini oyun klasörüne uygular; sonuç metin anahtarı. */
    fun syncEngine(category: Category, version: Version?): String {
        if (!category.ready) return "ppl_engine_active"
        val dir = gameDirOf(category.versionName, version)
        if (!category.engine) {
            Engine.disable(dir)
            return "ppl_engine_off"
        }
        val info = version?.getVersionInfo()
        val mc = info?.minecraftVersion.orEmpty()
        val loader = if (info?.loaderInfos?.any { it.loader == ModLoader.FABRIC } == true) "fabric" else "vanilla"
        val jar = PplEngineAssets.jar(context) ?: return "ppl_engine_missing"
        return when (val r = Engine.install(jar, PplEngineAssets.expectedSha256, dir, mc, loader)) {
            is Engine.InstallResult.Skipped -> r.reasonKey
            else -> if (category.safeMode) "ppl_engine_safe" else "ppl_engine_active"
        }
    }
}

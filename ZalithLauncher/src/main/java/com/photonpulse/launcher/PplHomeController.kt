package com.photonpulse.launcher

import android.content.Context
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.category.Category
import com.photonpulse.core.category.CategoryStore
import com.photonpulse.core.engine.Engine
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.home.BusyUi
import com.photonpulse.ui.home.CategoryUi
import com.photonpulse.ui.home.McListUi
import com.movtery.zalithlauncher.game.versioninfo.MinecraftVersions
import com.photonpulse.core.version.McVersions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Ana ekran durumu: PPL kategorileri (ppl/categories.json) + ZL2 sürümleri. Uygulama ömrü boyunca tek örnek
 * (kurulum ekran değişse de sürer). Oyun başlatma ZL2'nin olay akışına bırakılır.
 */
class PplHomeController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplHomeController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplHomeController(context.applicationContext).also { instance = it }
        }
    }

    data class State(
        val store: CategoryStore.State,
        val engineStatus: Map<String, String> = emptyMap(),
        val busy: BusyUi? = null,
        val busyCategory: String? = null,
        val banner: String? = null,
    )

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = PplPrefs(app)
    private val setup = PplGameSetup(app, scope)
    private fun storeFile() = File(getGameHome(), "ppl/categories.json")
    private fun markerFile() = File(getGameHome(), "ppl/last-launch.txt")
    private fun store() = CategoryStore(storeFile())

    private val _state = MutableStateFlow(State(runCatching { store().load() }.getOrElse { CategoryStore.State("pvp", CategoryStore.defaults(0)) }))
    val state = _state.asStateFlow()

    private val _mcList = MutableStateFlow(McListUi())
    /** 6.6: Mojang listesindeki tüm sürümler ("Tüm sürümler" penceresi). */
    val mcList = _mcList.asStateFlow()

    fun loadMcVersions() {
        val cur = _mcList.value
        if (cur.loading || cur.entries != null) return
        _mcList.value = McListUi(loading = true)
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { MinecraftVersions.getVersionManifest() } }
            _mcList.value = r.fold(
                { m -> McListUi(m.versions.map { McVersions.Entry(it.id, McVersions.kindOf(it.type), it.releaseTime) }) },
                { t -> Logger.warning(PplAndroid.TAG, "Surum listesi alinamadi", t); McListUi(error = t.message ?: t.javaClass.simpleName) },
            )
        }
    }

    fun versionOf(c: Category?): Version? =
        c?.takeIf { it.ready }?.let { cat -> VersionsManager.versions.value.firstOrNull { it.getVersionName() == cat.versionName } }

    private fun save(s: CategoryStore.State) {
        _state.update { it.copy(store = s) }
        scope.launch(Dispatchers.IO) { runCatching { store().save(s) }.onFailure { Logger.error(PplAndroid.TAG, "categories.json", it) } }
    }

    fun reload() {
        val s = runCatching { store().load() }.getOrNull() ?: return
        _state.update { it.copy(store = s) }
        refreshEngineStatus()
    }

    fun select(id: String) {
        val s = _state.value.store
        save(s.copy(selected = id))
        versionOf(s.categories.firstOrNull { it.id == id })?.let { VersionsManager.saveCurrentVersion(it.getVersionName()) }
    }

    fun add(strings: PplStrings, name: String, kind: String) {
        val r = store().add(_state.value.store, name, kind)
        if (r == null) {
            _state.update { it.copy(banner = strings["ppl_err_full"]) }
            return
        }
        save(r.first)
    }

    /** Katalog paketi için yeni kategori; tam ise null. */
    fun addFromCatalog(name: String, kind: String, catalogId: String, sha256: String): Category? {
        val r = store().add(_state.value.store, name, kind) ?: return null
        val c = r.second.copy(catalogId = catalogId, catalogSha256 = sha256)
        save(store().update(r.first, c).copy(selected = c.id))
        return c
    }

    fun progress(label: String, fraction: Float?) = _state.update { it.copy(busy = BusyUi(label, fraction)) }

    fun delete(id: String) = save(store().remove(_state.value.store, id))

    fun update(c: Category) {
        save(store().update(_state.value.store, c))
        refreshEngineStatus()
    }

    fun banner(msg: String?) = _state.update { it.copy(banner = msg) }

    /**
     * Hazırla: Minecraft + (varsa) Fabric + Fabric API izole kurulur, sonra sürüm destekliyorsa HybridEngine eklenir.
     * 6.6: HybridEngine'siz sürümlerde Fabric yoksa saf Minecraft kurulur.
     */
    fun prepare(
        strings: PplStrings, id: String, mc: String, loaderVersion: String = "",
        after: suspend (Category) -> Unit = {}, onDone: (error: String?) -> Unit = {}, loader: String = "fabric",
    ) {
        val cat = _state.value.store.categories.firstOrNull { it.id == id } ?: return onDone(strings.fmt("ppl_err_install", id))
        if (_state.value.busy != null) return onDone(strings["ppl_err_busy"])
        _state.update { it.copy(busy = BusyUi(strings.fmt("ppl_home_preparing", cat.name), null), busyCategory = id, banner = null) }
        scope.launch {
            var error: String? = null
            try {
                val name = setup.install(strings, cat, mc, loaderVersion, loader) { label, f ->
                    _state.update { it.copy(busy = BusyUi(label, f)) }
                }
                val ready = cat.copy(versionName = name)
                update(ready)
                after(ready)
                _state.update { it.copy(busy = BusyUi(strings["ppl_install_step_engine"], null)) }
                withContext(Dispatchers.IO) { setup.syncEngine(ready, versionOf(ready)) }
                VersionsManager.saveCurrentVersion(name)
                _state.update { it.copy(banner = strings.fmt("ppl_banner_prepared", cat.name)) }
            } catch (t: Throwable) {
                Logger.error(PplAndroid.TAG, "Kategori hazirlanamadi: ${cat.id}", t)
                error = strings.fmt("ppl_err_install", t.message ?: t.javaClass.simpleName)
                _state.update { it.copy(banner = error) }
            } finally {
                _state.update { it.copy(busy = null, busyCategory = null) }
                refreshEngineStatus()
                onDone(error)
            }
        }
    }

    fun refreshEngineStatus() {
        val cats = _state.value.store.categories
        scope.launch {
            val map = withContext(Dispatchers.IO) { cats.associate { it.id to runCatching { setup.syncEngine(it, versionOf(it)) }.getOrDefault("ppl_engine_missing") } }
            _state.update { it.copy(engineStatus = map) }
        }
    }

    /** Oyna'dan hemen önce: motor tercihini uygula, çökme tespiti için işaret bırak. */
    fun beforeLaunch(c: Category, v: Version) {
        runCatching { setup.syncEngine(c, v) }
        // 7.2 Müzik Merkezi: oyun içi "Şu an çalıyor" kutusu ve oyun müziğini kısma (HybridEngine köprüsü)
        if (c.engine) runCatching { PplMusicController.get(app).writeGameProps(setup.gameDirOf(c.versionName, v)) }
        runCatching {
            markerFile().parentFile?.mkdirs()
            markerFile().writeText("${c.id}\n${System.currentTimeMillis()}\n${c.engine}\n")
        }
    }

    /**
     * Uygulamaya dönüldüğünde: son PPL açılışının günlüğünde HybridEngine kaynaklı çöküş varsa o kategori güvenli moda alınır.
     * Yalnız işaretten sonra yazılmış günlüğe bakılır; başka modların çöküşü motoru güvenli moda almaz.
     */
    fun checkLastLaunch(strings: PplStrings) {
        val marker = markerFile()
        if (!marker.isFile) return
        scope.launch {
            val hit = withContext(Dispatchers.IO) {
                val lines = runCatching { marker.readLines() }.getOrDefault(emptyList())
                val id = lines.getOrNull(0) ?: return@withContext null
                val t = lines.getOrNull(1)?.toLongOrNull() ?: 0L
                val engineOn = lines.getOrNull(2) == "true"
                val cat = _state.value.store.categories.firstOrNull { it.id == id } ?: return@withContext null
                val log = versionOf(cat)?.getLatestLog() ?: return@withContext null
                if (!log.isFile || log.lastModified() < t) return@withContext null  // oyun hâlâ açılmadı ya da yazmadı
                marker.delete()
                val text = runCatching { log.readText().takeLast(256 * 1024) }.getOrDefault("")
                when {
                    engineOn && !cat.safeMode && Engine.crashedByEngine(text) -> cat to "engine"
                    // 6.3: pencere/GL bağlamı kurulamadı -> varsayılan çiziciye (MobileGlues) dön
                    Engine.crashedByRenderer(text) && PplRenderer.fallBack(versionOf(cat)) -> cat to "renderer"
                    // 6.3: nedeni bilinmeyen çöküş: motor açıksa önlem olarak güvenli mod (geri alınabilir)
                    engineOn && !cat.safeMode && Engine.crashed(text) -> cat to "crash"
                    else -> null
                }
            } ?: return@launch
            val (cat, why) = hit
            when (why) {
                "renderer" -> _state.update { it.copy(banner = strings.fmt("ppl_banner_renderer_fallback", cat.name)) }
                "crash" -> {
                    update(cat.copy(safeMode = true))
                    _state.update { it.copy(banner = strings.fmt("ppl_banner_crash_safe", cat.name)) }
                }
                else -> {
                    update(cat.copy(safeMode = true))
                    _state.update { it.copy(banner = strings.fmt("ppl_banner_safe_mode", cat.name)) }
                }
            }
        }
    }

    fun ui(s: State, strings: PplStrings): List<CategoryUi> = s.store.categories.map { c ->
        val v = versionOf(c)
        val info = v?.getVersionInfo()
        val loader = info?.primaryLoader?.let { "${it.loader.displayName} ${it.version}" }.orEmpty()
        val renderer = v?.let { ver -> Renderers.getRenderers().firstOrNull { it.getUniqueIdentifier() == ver.getRenderer() }?.getRendererName() }.orEmpty()
        val mods = v?.let { File(it.getGameDir(), "mods").listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.size } ?: 0
        CategoryUi(
            id = c.id, name = c.name, kind = c.kind, ready = c.ready && v != null,
            mcVersion = info?.minecraftVersion.orEmpty(), loader = loader, modCount = mods, engineOn = c.engine,
            engineStatusKey = s.engineStatus[c.id] ?: if (c.engine) "ppl_engine_active" else "ppl_engine_off",
            rendererLabel = renderer, ramMb = runCatching { v?.getRamAllocation(app) ?: 0 }.getOrDefault(0),
            safeMode = c.safeMode, catalogName = if (c.catalogId.isNotEmpty()) c.name else "",
            benchable = PplBench.benchable(v),
            horizonOn = c.horizon,
        )
    }

    fun deviceLine() = prefs.deviceLine

    /** Uygulamaya dönüşte bekleyen FPS testinin sonucunu toplar ve banner'da gösterir. */
    fun collectBench(strings: PplStrings) {
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching { PplBench.collect(strings) { name -> VersionsManager.versions.value.firstOrNull { it.getVersionName() == name } } }
                    .onFailure { Logger.error(PplAndroid.TAG, "FPS testi sonucu okunamadi", it) }.getOrNull()
            } ?: return@launch
            _state.update { it.copy(banner = msg) }
        }
    }
}

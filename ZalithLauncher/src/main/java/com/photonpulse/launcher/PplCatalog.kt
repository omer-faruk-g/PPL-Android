package com.photonpulse.launcher

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.catalog.CatalogClient
import com.photonpulse.core.catalog.CatalogEntry
import com.photonpulse.core.catalog.CatalogFpsEstimate
import com.photonpulse.core.catalog.FpsEstimate
import com.photonpulse.core.catalog.CatalogFilter
import com.photonpulse.core.catalog.CatalogIndex
import com.photonpulse.core.catalog.CatalogInstaller
import com.photonpulse.core.catalog.CatalogPack
import com.photonpulse.ui.catalog.CatalogActions
import com.photonpulse.ui.catalog.CatalogItemUi
import com.photonpulse.ui.catalog.CatalogUi
import com.photonpulse.ui.catalog.InstallUi
import com.photonpulse.ui.catalog.PplCatalogScreen
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.home.BusyUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Katalog sekmesi: PPL-Catalog listesini çeker (raw → jsDelivr → önbellek), "Mobil için" paketleri öne alır.
 * Kur: manifest SHA-256'sı listeyle doğrulanır → yeni kategori → Minecraft + Fabric → modlar (boyut + SHA-1/512/256) → HybridEngine.
 */
class PplCatalogController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplCatalogController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplCatalogController(context.applicationContext).also { instance = it }
        }

        fun kindOf(tag: String) = if (tag in listOf("pvp", "survival", "smp")) tag else "custom"
    }

    private val home = PplHomeController.get(app)
    private val client = CatalogClient(PplNet, File(app.cacheDir, "ppl/catalog-index.json"))
    private var index: CatalogIndex? = null
    private var pending: Pair<CatalogEntry, CatalogPack>? = null
    private var job: Job? = null

    private val _ui = MutableStateFlow(CatalogUi(loading = true, error = null, fromCache = false, tag = "", query = "", items = emptyList()))
    val ui = _ui.asStateFlow()

    fun load(strings: PplStrings, force: Boolean = false) {
        if (!force && index != null) return rebuild()
        _ui.update { it.copy(loading = true, error = null) }
        home.scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { client.fetchIndex() }
                index = r.index
                _ui.update { it.copy(loading = false, fromCache = r.fromCache) }
                rebuild()
            } catch (t: Throwable) {
                Logger.warning(PplAndroid.TAG, "Katalog alinamadi", t)
                _ui.update { it.copy(loading = false, error = strings.fmt("ppl_catalog_error", t.message ?: "")) }
            }
        }
    }

    fun setTag(tag: String) { _ui.update { it.copy(tag = tag) }; rebuild() }
    fun setQuery(q: String) { _ui.update { it.copy(query = q.take(64)) }; rebuild() }

    private fun rebuild() {
        val idx = index ?: return
        val u = _ui.value
        val tags = if (u.tag.contains('+')) u.tag.split('+').toSet() else null
        val list = CatalogClient.filter(idx, CatalogFilter(query = u.query, tag = if (tags == null) u.tag else "", sort = 0))
            .filter { tags == null || it.tag in tags }
        val installed = home.state.value.store.categories.filter { it.catalogId.isNotEmpty() }.associate { it.catalogId to it.name }
        // v7.4 "Senin GPU'nda kaç FPS?": cihaz satırının ilk parçası GPU adıdır ("Adreno (TM) 830 · Vulkan 1.3 · 8 GB").
        val myKey = CatalogFpsEstimate.gpuKey(PplPrefs(app).deviceLine.substringBefore(" · "))
        _ui.update { it.copy(items = list.map { e -> e.toUi(installed[e.id].orEmpty(), CatalogFpsEstimate.estimate(idx, e, myKey)) }) }
    }

    private fun CatalogEntry.toUi(installedAs: String, est: FpsEstimate? = null) = CatalogItemUi(
        id = id, name = name, author = author, tag = tag, mc = mc, mods = mods, updated = updated,
        avgFps = bench.avgFps, mobileFriendly = mobileFriendly, broken = broken, installedAs = installedAs,
        myFps = est?.avg?.toInt() ?: 0, myFpsEstimated = est?.kind == "scaled",
    )

    /** Kur'a basıldı: manifest indirilip doğrulanır, sonra onay penceresi açılır. */
    fun requestInstall(strings: PplStrings, id: String) {
        val e = index?.packs?.firstOrNull { it.id == id } ?: return
        if (_ui.value.preparing != null || home.state.value.busy != null) return
        _ui.update { it.copy(preparing = id) }
        home.scope.launch {
            try {
                val p = withContext(Dispatchers.IO) { client.fetchPack(e) }.pack
                pending = e to p
                val mb = String.format(Locale.getDefault(), "%.1f", p.mods.sumOf { it.size } / 1048576.0)
                _ui.update { it.copy(install = InstallUi.Confirm(e.toUi(""), p.mods.size, mb, p.description)) }
            } catch (t: Throwable) {
                _ui.update { it.copy(install = InstallUi.Failed(t.message ?: t.javaClass.simpleName)) }
            } finally {
                _ui.update { it.copy(preparing = null) }
            }
        }
    }

    fun cancel() {
        pending = null
        job?.cancel()
        _ui.update { it.copy(install = null) }
    }

    fun confirm(strings: PplStrings) {
        val (e, p) = pending ?: return
        pending = null
        val name = p.name.trim().take(32)
        val cat = home.addFromCatalog(name, kindOf(p.tag), p.id, e.sha256)
        if (cat == null) {
            _ui.update { it.copy(install = InstallUi.Failed(strings["ppl_err_full"])) }
            return
        }
        val item = e.toUi("")
        fun running(label: String, f: Float?) = _ui.update { it.copy(install = InstallUi.Running(item, BusyUi(label, f))) }
        running(strings["ppl_install_step_game"], null)
        // Hazırlık ana ekran denetleyicisinde sürer; ilerleme iki yere yansır.
        val watcher = home.scope.launch {
            home.state.collect { st -> st.busy?.let { b -> if (_ui.value.install is InstallUi.Running) running(b.label, b.fraction) } }
        }
        home.prepare(strings, cat.id, p.mc, p.loaderVersion, after = { ready ->
            val v = home.versionOf(ready)
            val mods = File(PplGameSetup(app, home.scope).gameDirOf(ready.versionName, v), "mods")
            val label = strings["ppl_install_step_mods"]
            home.progress(label, 0f)
            withContext(Dispatchers.IO) {
                CatalogInstaller(PplNet).install(p, mods) { pr ->
                    home.progress(label, if (pr.totalBytes > 0) pr.doneBytes.toFloat() / pr.totalBytes else null)
                }
            }
        }, onDone = { error ->
            watcher.cancel()
            _ui.update { it.copy(install = if (error == null) InstallUi.Done(cat.name) else InstallUi.Failed(error)) }
            rebuild()
        })
    }

    fun dismiss() = _ui.update { it.copy(install = null) }
}

@Composable
fun PplCatalogRoute(dark: Boolean, openHome: () -> Unit) {
    val context = LocalContext.current
    val ctl = remember { PplCatalogController.get(context) }
    PplRoot(dark) {
        val strings = LocalPplStrings.current
        LaunchedEffect(Unit) { ctl.load(strings) }
        val ui by ctl.ui.collectAsStateWithLifecycle()
        PplBackdrop {
            PplCatalogScreen(ui, object : CatalogActions {
                override fun setTag(tag: String) = ctl.setTag(tag)
                override fun setQuery(q: String) = ctl.setQuery(q)
                override fun refresh() = ctl.load(strings, force = true)
                override fun requestInstall(id: String) = ctl.requestInstall(strings, id)
                override fun confirmInstall() = ctl.confirm(strings)
                override fun cancelInstall() = ctl.cancel()
                override fun dismissInstall() = ctl.dismiss()
                override fun openHome() { ctl.dismiss(); openHome() }
            })
        }
    }
}

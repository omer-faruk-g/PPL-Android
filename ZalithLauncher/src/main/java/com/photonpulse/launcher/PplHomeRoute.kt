package com.photonpulse.launcher

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.DarkMode
import com.photonpulse.core.device.DeviceProfile
import com.photonpulse.ui.accounts.PplUnlockDialog
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.home.HomeActions
import com.photonpulse.ui.home.HomeUi
import com.photonpulse.ui.home.PplHomeScreen
import com.photonpulse.ui.welcome.DeviceUi
import com.photonpulse.ui.welcome.PplWelcomeScreen
import com.photonpulse.ui.welcome.WelcomeActions
import com.photonpulse.ui.welcome.WelcomeUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** ZL2 LauncherScreen'in yerine geçen PPL ana ekranı (ilk açılışta 3 adımlı karşılama). */
@Composable
fun PplHomeRoute(
    dark: Boolean,
    onLaunchGame: (Version) -> Unit,
    openAccounts: () -> Unit,
    openVersionSettings: (Version) -> Unit,
    openCatalog: () -> Unit,
    openModSearch: () -> Unit = {},
    openSkinEditor: () -> Unit = {},
    openMusic: () -> Unit = {},
    openHandoff: () -> Unit = {},
    /** v7.8 PPL Röle: sürümü belirli bir adrese doğrudan bağlanarak başlatır (quickPlay). */
    onPlayServer: (Version, String) -> Unit = { v, _ -> onLaunchGame(v) },
) {
    val context = LocalContext.current
    val ctl = remember { PplHomeController.get(context) }
    val prefs = remember { PplPrefs(context) }
    var onboarded by remember { mutableStateOf(prefs.onboarded) }

    PplRoot(dark) {
        val strings = LocalPplStrings.current
        LaunchedEffect(Unit) { PplRenderer.migrate(prefs) }  // 6.3: eski otomatik Zink -> MobileGlues
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            ctl.reload()
            ctl.checkLastLaunch(strings)
            ctl.collectBench(strings)  // tek dokunuşla FPS testi
            PplUpdater.maybeCheck(context)  // v6.5: en çok 6 saatte bir
        }
        PplBackdrop {
            if (!onboarded) {
                Welcome(context, ctl, prefs, dark) { onboarded = true }
            } else {
                Home(ctl, strings, onLaunchGame, openAccounts, openVersionSettings, openCatalog, openModSearch, openSkinEditor, openMusic, openHandoff, onPlayServer)
            }
        }
    }
}

@Composable
private fun Home(
    ctl: PplHomeController,
    strings: com.photonpulse.ui.common.PplStrings,
    onLaunchGame: (Version) -> Unit,
    toAccounts: () -> Unit,
    toVersionSettings: (Version) -> Unit,
    toCatalog: () -> Unit,
    toModSearch: () -> Unit,
    toSkinEditor: () -> Unit,
    toMusic: () -> Unit,
    toHandoff: () -> Unit,
    onPlayServer: (Version, String) -> Unit,
) {
    val st by ctl.state.collectAsStateWithLifecycle()
    val accCtx = LocalContext.current
    val accCtl = remember { PplAccountsController.get(accCtx) }
    val scope = rememberCoroutineScope()
    /** v7.0: Şifreli/Mail hesabın şifresi girilince sürecek işlem (Oyna ya da FPS testi). */
    var unlockThen by remember { mutableStateOf<(() -> Unit)?>(null) }
    var unlockWrong by remember { mutableStateOf(false) }
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val update by PplUpdater.ui.collectAsStateWithLifecycle()
    val mcList by ctl.mcList.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val music = remember { PplMusicController.get(context) }
    val musicUi by music.state.collectAsStateWithLifecycle()
    val cats = remember(st, versions) { ctl.ui(st, strings) }
    val relay by PplRelay.ui.collectAsStateWithLifecycle()
    val ui = HomeUi(cats, st.store.selected, account?.username, ctl.deviceLine(), st.busy, st.banner, update, mcList, musicUi.now,
        relayCode = relay.code, relayBusy = relay.busy)
    val sel = st.store.categories.firstOrNull { it.id == ui.selected?.id }

    PplHomeScreen(ui, object : HomeActions {
        override fun select(id: String) = ctl.select(id)
        override fun addCategory(name: String, kind: String) = ctl.add(strings, name, kind)
        override fun prepare(mcVersion: String, loader: String) { sel?.let { ctl.prepare(strings, it.id, mcVersion, loader = loader) } }
        override fun setEngine(on: Boolean) { sel?.let { ctl.update(it.copy(engine = on)) } }
        override fun setHorizon(on: Boolean) { sel?.let { ctl.update(it.copy(horizon = on)) } }
        override fun clearSafeMode() { sel?.let { ctl.update(it.copy(safeMode = false)) } }
        override fun deleteCategory(id: String) = ctl.delete(id)
        override fun openAccounts() = toAccounts()
        override fun openSkinEditor() = toSkinEditor()
        override fun openMusic() = toMusic()
        override fun openHandoff() {  // 7.4: Dünya Devri seçili kategorinin dünyalarıyla açılır
            sel?.let { ctl.select(it.id) }
            toHandoff()
        }
        override fun musicToggle() = music.toggle()
        override fun musicNext() { music.next() }
        override fun openVersionSettings() { ctl.versionOf(sel)?.let(toVersionSettings) }
        override fun openCatalog() = toCatalog()
        override fun openModSearch() {  // 6.9: önce seçili kategoriyi ZL2'nin geçerli sürümü yap (mod oraya kurulur)
            sel?.let { c -> ctl.versionOf(c)?.let { VersionsManager.saveCurrentVersion(it.getVersionName()) } }
            toModSearch()
        }
        override fun dismissBanner() = ctl.banner(null)
        override fun stopRelay() = PplRelay.stop()
        override fun joinFriend(code: String) {
            if (accCtl.needsUnlock(account)) { unlockWrong = false; unlockThen = { joinFriend(code) }; return }
            val c = sel ?: return
            val v = ctl.versionOf(c)
            when {
                v == null -> ctl.banner(strings["ppl_home_not_ready"])
                account == null -> { ctl.banner(strings["ppl_home_need_account"]); toAccounts() }
                else -> {
                    ctl.banner(strings["ppl_join_checking"])
                    PplRelay.join(code, onReady = { port ->
                        ctl.banner(null)
                        PplBench.cancel(v)
                        VersionsManager.saveCurrentVersion(v.getVersionName())
                        ctl.beforeLaunch(c, v)
                        onPlayServer(v, "127.0.0.1:$port")
                    }, onError = { key -> ctl.banner(strings[key]) })
                }
            }
        }
        override fun updateAction() = PplUpdater.action(context)
        override fun dismissUpdate() = PplUpdater.dismiss()
        override fun loadMcVersions() = ctl.loadMcVersions()
        override fun fpsTest() {
            if (accCtl.needsUnlock(account)) { unlockWrong = false; unlockThen = { fpsTest() }; return }
            val c = sel ?: return
            val v = ctl.versionOf(c)
            when {
                v == null -> ctl.banner(strings["ppl_home_not_ready"])
                account == null -> { ctl.banner(strings["ppl_home_need_account"]); toAccounts() }
                else -> {
                    val err = PplBench.prepare(context, c, v)
                    if (err != null) { ctl.banner(strings[err]); return }
                    ctl.banner(strings["ppl_bench_starting"])
                    VersionsManager.saveCurrentVersion(v.getVersionName())
                    ctl.beforeLaunch(c, v)
                    onLaunchGame(v)
                }
            }
        }
        override fun play() {
            if (accCtl.needsUnlock(account)) { unlockWrong = false; unlockThen = { play() }; return }
            val c = sel ?: return
            val v = ctl.versionOf(c)
            when {
                v == null -> ctl.banner(strings["ppl_home_not_ready"])
                account == null -> { ctl.banner(strings["ppl_home_need_account"]); toAccounts() }
                else -> {
                    PplBench.cancel(v)
                    VersionsManager.saveCurrentVersion(v.getVersionName())
                    ctl.beforeLaunch(c, v)
                    onLaunchGame(v)
                }
            }
        }
    })
    val then = unlockThen
    val acc = account
    if (then != null && acc != null) {
        PplUnlockDialog(acc.username, unlockWrong, onUnlock = { pass ->
            scope.launch {
                if (accCtl.unlock(acc, pass)) { unlockThen = null; then() } else unlockWrong = true
            }
        }, onDismiss = { unlockThen = null })
    }
}

@Composable
private fun Welcome(context: Context, ctl: PplHomeController, prefs: PplPrefs, dark: Boolean, done: () -> Unit) {
    val strings = LocalPplStrings.current
    var ui by remember { mutableStateOf(WelcomeUi(step = 0, dark = dark, device = null)) }
    val st by ctl.state.collectAsStateWithLifecycle()
    val mcList by ctl.mcList.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        val p = withContext(Dispatchers.Default) { runCatching { PplDevice.profile(context) }.getOrNull() } ?: return@LaunchedEffect
        applyProfile(p, prefs)
        ui = ui.copy(device = deviceUi(p))
    }
    fun finishOnboarding() {
        prefs.onboarded = true
        done()
    }
    PplWelcomeScreen(ui.copy(busy = st.busy, mcList = mcList), object : WelcomeActions {
        override fun setDark(dark: Boolean) {
            LauncherSettings.launcherDarkMode.save(if (dark) DarkMode.Enable else DarkMode.Disable)
            ui = ui.copy(dark = dark)
        }
        override fun next() { ui = ui.copy(step = (ui.step + 1).coerceAtMost(2)) }
        override fun back() { ui = ui.copy(step = (ui.step - 1).coerceAtLeast(0)) }
        override fun setKind(kind: String) { ui = ui.copy(kind = kind) }
        override fun setMc(mc: String) { ui = ui.copy(mc = mc) }
        override fun loadMcVersions() = ctl.loadMcVersions()
        override fun skip() = finishOnboarding()
        override fun finish() {
            // Varsayılan kategorilerden seçilen tür (pvp/survival/smp) hazırlanır; arka planda sürer, ana ekran ilerlemeyi gösterir.
            val cat = ctl.state.value.store.categories.firstOrNull { it.kind == ui.kind } ?: ctl.state.value.store.categories.firstOrNull()
            if (cat != null) {
                ctl.select(cat.id)
                if (!cat.ready) ctl.prepare(strings, cat.id, ui.mc)
            }
            finishOnboarding()
        }
    })
}

/** Önerilen renderer yalnız kullanıcı daha önce seçmediyse yazılır; cihaz satırı ve GPU üreticisi saklanır. */
private fun applyProfile(p: DeviceProfile, prefs: PplPrefs) {
    prefs.gpuVendor = p.vendor
    prefs.deviceLine = buildString {
        append(p.gpuName.ifBlank { p.vendor.label })
        if (p.vulkan) append(" · Vulkan ").append(p.vulkanVersion)
        append(" · ").append(String.format(Locale.ROOT, "%.1f GB", p.ramMb / 1024.0))
    }
    if (RendererSettings.renderer.getValue().isEmpty()) {
        Renderers.getRenderers().firstOrNull { it.getRendererId() == p.recommended.zlId }
            ?.let { RendererSettings.renderer.save(it.getUniqueIdentifier()) }
    }
}

private fun deviceUi(p: DeviceProfile) = DeviceUi(
    gpu = p.gpuName.ifBlank { p.vendor.label },
    vulkan = p.vulkanVersion,
    ramGb = String.format(Locale.getDefault(), "%.1f GB", p.ramMb / 1024.0),
    renderer = Renderers.getRenderers().firstOrNull { it.getRendererId() == p.recommended.zlId }?.getRendererName() ?: p.recommended.pplName,
    xmxMb = p.recommendedXmxMb,
    notes = p.notes,
    supported = p.supported,
)

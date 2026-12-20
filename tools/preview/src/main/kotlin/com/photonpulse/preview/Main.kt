package com.photonpulse.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.photonpulse.core.i18n.StringsXml
import com.photonpulse.ui.about.PplAboutCard
import com.photonpulse.ui.about.PplUnofficialLine
import com.photonpulse.ui.catalog.*
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.core.version.McVersions
import com.photonpulse.ui.home.*
import com.photonpulse.ui.theme.PplTheme
import com.photonpulse.ui.welcome.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Önizleme sahneleri: örnek veriyle, gerçek ppl-ui kodu ve gerçek ppl_strings.xml metinleriyle. */
private val root = File(System.getProperty("ppl.repoRoot") ?: "../..")
private val res = File(root, "ZalithLauncher/src/main/res")
private val en = StringsXml.parse(File(res, "values/ppl_strings.xml"))
private val tr = StringsXml.parse(File(res, "values-tr/ppl_strings.xml"))

private object NoHome : HomeActions {
    override fun select(id: String) {}
    override fun addCategory(name: String, kind: String) {}
    override fun play() {}
    override fun prepare(mcVersion: String, loader: String) {}
    override fun setEngine(on: Boolean) {}
    override fun clearSafeMode() {}
    override fun deleteCategory(id: String) {}
    override fun openAccounts() {}
    override fun openVersionSettings() {}
    override fun openCatalog() {}
    override fun dismissBanner() {}
}

private object NoWelcome : WelcomeActions {
    override fun setDark(dark: Boolean) {}
    override fun next() {}
    override fun back() {}
    override fun setKind(kind: String) {}
    override fun setMc(mc: String) {}
    override fun finish() {}
    override fun skip() {}
}

private object NoCatalog : CatalogActions {
    override fun setTag(tag: String) {}
    override fun setQuery(q: String) {}
    override fun refresh() {}
    override fun requestInstall(id: String) {}
    override fun confirmInstall() {}
    override fun cancelInstall() {}
    override fun dismissInstall() {}
    override fun openHome() {}
}

private val cats = listOf(
    CategoryUi("pvp", "PvP", "pvp", true, "1.21.8", "Fabric 0.17.2", 14, true, "ppl_engine_active", "Kopper Zink", 2048),
    CategoryUi("survival", "Survival", "survival", false),
    CategoryUi("smp", "SMP", "smp", true, "26.4", "Fabric 0.20.1", 6, true, "ppl_engine_active", "Vulkan", 3072),
    CategoryUi("gece", "Gece Turu", "custom", true, "1.21.11", "Fabric 0.18.1", 22, true, "ppl_engine_safe", "MobileGlues", 2048,
        safeMode = true, catalogName = "Hafif Survival"),
)

private val catalogItems = listOf(
    CatalogItemUi("mobil-hafif-gamer42", "Mobil Hafif", "gamer42", "mobile", "1.21.8", 9, "2026-12-12", 96.0, true, false, myFps = 88),
    CatalogItemUi("ppl-test-paketi-omer-faruk-g", "PPL Test Paketi", "omer-faruk-g", "lowend", "1.21.8", 1, "2026-12-12", 0.0, true, false,
        installedAs = "PPL Test Paketi"),
    CatalogItemUi("pvp-boost-gamer42", "PvP Boost", "gamer42", "pvp", "1.21.8", 14, "2026-12-11", 412.0, false, false, myFps = 131, myFpsEstimated = true),
    CatalogItemUi("smp-klasik-deniz", "SMP Klasik", "deniz", "smp", "1.21.11", 31, "2026-12-01", 0.0, false, true),
)

private val device = DeviceUi("Adreno (TM) 740", "1.3.128", "7,6 GB", "Kopper Zink", 2048, emptyList(), true)
private val weakDevice = DeviceUi("Mali-G52 MC2", "", "3,7 GB", "MobileGlues", 1024, listOf("ppl_note_no_vulkan", "ppl_note_low_ram"), true)

private fun shot(out: File, name: String, dark: Boolean, lang: Map<String, String>, w: Int = 915, h: Int = 372, content: @Composable () -> Unit) {
    ImageComposeScene(w * 2, h * 2, Density(2f)) {
        PplTheme(dark) {
            CompositionLocalProvider(LocalPplStrings provides PplStrings(lang, en)) {
                PplBackdrop { content() }
            }
        }
    }.use { scene ->
        scene.render(0)
        scene.render(200_000_000)  // geçiş animasyonları bitsin
        val img = scene.render(1_000_000_000)
        val data = img.encodeToData(EncodedImageFormat.PNG) ?: error("png")
        File(out, "$name.png").writeBytes(data.bytes)
        println("yazildi: $name.png")
    }
}

fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "build/shots").apply { mkdirs() }
    val home = HomeUi(cats, "pvp", "PhotonPulse", "Adreno 740 · Vulkan 1.3 · 7,6 GB")
    shot(out, "01-ana-ekran-gun-isigi", false, tr) { PplHomeScreen(home, NoHome) }
    shot(out, "02-ana-ekran-sakin-gece", true, tr) { PplHomeScreen(home, NoHome) }
    shot(out, "03-hazirla-survival", false, tr) {
        PplHomeScreen(home.copy(selectedId = "survival", busy = BusyUi(tr.getValue("ppl_install_step_game"), 0.42f)), NoHome)
    }
    shot(out, "04-guvenli-mod", true, tr) {
        PplHomeScreen(home.copy(selectedId = "gece", banner = String.format(tr.getValue("ppl_banner_safe_mode"), "Gece Turu")), NoHome)
    }
    shot(out, "05-karsilama-1-tema", false, tr) { PplWelcomeScreen(WelcomeUi(0, false, null), NoWelcome) }
    shot(out, "06-karsilama-2-donanim", true, tr) { PplWelcomeScreen(WelcomeUi(1, true, device), NoWelcome) }
    shot(out, "07-karsilama-2-zayif-cihaz", false, tr) { PplWelcomeScreen(WelcomeUi(1, false, weakDevice), NoWelcome) }
    shot(out, "08-karsilama-3-kategori", false, tr) { PplWelcomeScreen(WelcomeUi(2, false, device, "pvp", "1.21.8"), NoWelcome) }
    val cat = CatalogUi(false, null, false, "", "", catalogItems)
    shot(out, "09-katalog-pazari", false, tr) { PplCatalogScreen(cat, NoCatalog) }
    shot(out, "10-katalog-kur-onayi", true, tr) {
        PplCatalogScreen(cat.copy(install = InstallUi.Confirm(catalogItems[2], 14, "38.2", "Hafif PvP paketi, Sodium + Lithium + HUD.")), NoCatalog)
    }
    shot(out, "11-katalog-kuruluyor", false, tr) {
        PplCatalogScreen(cat.copy(install = InstallUi.Running(catalogItems[0], BusyUi(String.format(tr.getValue("ppl_install_step_mods"), 6, 9), 0.66f))), NoCatalog)
    }
    shot(out, "12-hakkinda", false, tr, h = 520) {
        Column(Modifier.padding(24.dp).width(520.dp)) {
            PplAboutCard("6.2.0", "ppl a1b2c3d", "a82ffd63b77cac3803132b953c574f49bc32d793", {})
            PplUnofficialLine()
        }
    }
    shot(out, "13-home-english", true, en) { PplHomeScreen(home, NoHome) }
    // 6.6: tüm Minecraft sürümleri
    shot(out, "14-hazirla-hybridengine-siz-surum", false, tr) {
        PplHomeScreen(home.copy(selectedId = "survival"), NoHome, initialMc = "1.8.9")
    }
    // 6.9: Forge / NeoForge seçimi ve Katalog + Mod ara düğmeleri
    shot(out, "17-hazirla-neoforge", false, tr) {
        PplHomeScreen(home.copy(selectedId = "survival"), NoHome, initialMc = "1.21.8", initialLoader = "neoforge")
    }
    shot(out, "18-home-forge-english", true, en) {
        PplHomeScreen(home.copy(selectedId = "survival"), NoHome, initialMc = "1.20.1", initialLoader = "forge")
    }
    // 7.0.1: gerçek telefon boyutu (2340x1080, ~2.75 yoğunluk) ve uzun cihaz satırı: Oyna görünür kalmalı
    shot(out, "26-ana-ekran-telefon", true, tr, w = 851, h = 343) {
        PplHomeScreen(home.copy(accountName = "yeteramk", deviceLine = "Adreno (TM) 830 · Vulkan 1.3.0 · 10.9 GB",
            busy = BusyUi(tr.getValue("ppl_install_step_game"), 0.4f)), NoHome)
    }
    shots70(out, tr, en) { o, n, d, l, c -> shot(o, n, d, l, content = c) }
    shots72(out, tr, en, home.copy(accountName = "yeteramk", deviceLine = "Adreno (TM) 830 · Vulkan 1.3.0 · 10.9 GB"), NoHome) { o, n, d, l, w, h, c ->
        shot(o, n, d, l, w, h, c)
    }
    shots74(out, tr, en) { o, n, d, l, w, h, c -> shot(o, n, d, l, w, h, c) }
    val mcList = McListUi(sampleVersions)
    shot(out, "15-tum-surumler", true, tr, w = 560, h = 560) {
        Column(Modifier.padding(24.dp)) { GlassCard(Modifier.fillMaxWidth()) { McAllVersionsBody("1.21.8", mcList, {}, {}) } }
    }
    shot(out, "16-tum-surumler-eski", false, tr, w = 560, h = 560) {
        Column(Modifier.padding(24.dp)) {
            GlassCard(Modifier.fillMaxWidth()) {
                McAllVersionsBody("1.8.9", mcList, {}, {}, initialKinds = setOf(McVersions.Kind.RELEASE, McVersions.Kind.OLD))
            }
        }
    }
}

private val sampleVersions = listOf(
    "26.4" to "2026-12-01", "26.3" to "2026-10-01", "1.21.11" to "2025-12-09", "1.21.10" to "2025-10-07", "1.21.8" to "2025-07-17",
    "1.21.7" to "2025-06-30", "1.21.4" to "2024-12-03", "1.21.1" to "2024-08-08", "1.20.1" to "2023-06-12", "1.16.5" to "2021-01-15",
    "1.12.2" to "2017-09-18", "1.8.9" to "2015-12-09", "1.7.10" to "2014-06-26", "1.0" to "2011-11-18",
).map { McVersions.Entry(it.first, McVersions.Kind.RELEASE, it.second) } + listOf(
    McVersions.Entry("b1.7.3", McVersions.Kind.OLD, "2011-07-08"), McVersions.Entry("a1.2.6", McVersions.Kind.OLD, "2010-12-03"),
    McVersions.Entry("rd-132211", McVersions.Kind.OLD, "2009-05-13"),
)

package com.photonpulse.ui.home

/** Ana ekranda bir kategori kartının gösterdiği her şey (Android tarafı ZL2 sürüm bilgisinden doldurur). */
data class CategoryUi(
    val id: String,
    val name: String,
    /** pvp | survival | smp | custom */
    val kind: String,
    val ready: Boolean,
    val mcVersion: String = "",
    val loader: String = "",
    val modCount: Int = 0,
    val engineOn: Boolean = true,
    /** ppl_engine_* metin anahtarı: active | off | mc_unsupported | needs_fabric | missing | safe */
    val engineStatusKey: String = "ppl_engine_active",
    val rendererLabel: String = "",
    val ramMb: Int = 0,
    val safeMode: Boolean = false,
    val catalogName: String = "",
    /** Tek dokunuşla FPS testi yapılabilir (Fabric'li 1.21.7-1.21.8). */
    val benchable: Boolean = false,
    /** 7.1: Uzak Ufuk açık (yalnız benchable + motor açıkken gösterilir). */
    val horizonOn: Boolean = false,
)

/**
 * v6.5 güncelleme şeridi. state: available | building | downloading | ready | permission | key | failed.
 * percent: -1 bilinmiyor. sizeMb: -1 bilinmiyor.
 */
data class UpdateUi(val state: String, val version: String, val percent: Int = -1, val sizeMb: Int = -1)

data class BusyUi(val label: String, val fraction: Float?)

data class HomeUi(
    val categories: List<CategoryUi>,
    val selectedId: String,
    val accountName: String?,
    val deviceLine: String,
    val busy: BusyUi? = null,
    /** Kısa bilgi/hata şeridi (çevrilmiş metin). */
    val banner: String? = null,
    /** v6.5 otomatik güncelleme şeridi (yoksa gösterilmez). */
    val update: UpdateUi? = null,
    /** 6.6: "Tüm sürümler" penceresinin listesi (Mojang sürüm listesi). */
    val mcList: McListUi = McListUi(),
    /** 7.2 Müzik Merkezi mini çalar (hesap kartının altında). */
    val music: com.photonpulse.ui.music.MusicNowUi = com.photonpulse.ui.music.MusicNowUi(),
    /** v7.8 PPL Röle: açık konuk bağlantısının kodu (PPL-XXXX-...), yoksa null. */
    val relayCode: String? = null,
    /** v7.8: davet kodu denetlenirken true. */
    val relayBusy: Boolean = false,
) {
    val selected: CategoryUi? get() = categories.firstOrNull { it.id == selectedId } ?: categories.firstOrNull()
}

interface HomeActions {
    fun select(id: String)
    fun addCategory(name: String, kind: String)
    fun play()
    /** loader: fabric | forge | neoforge (6.9). */
    fun prepare(mcVersion: String, loader: String)
    fun setEngine(on: Boolean)
    /** 7.1: Uzak Ufuk anahtarı. */
    fun setHorizon(on: Boolean) {}
    fun clearSafeMode()
    fun deleteCategory(id: String)
    fun openAccounts()
    /** v7.0: skin editörü. */
    fun openSkinEditor() {}
    fun openVersionSettings()
    fun openCatalog()
    /** 6.9: ZL2'nin Modrinth / CurseForge mod arama ekranı (seçili kategoriye kurar). */
    fun openModSearch() {}
    fun dismissBanner()
    /** v6.5: şeritteki düğme (İndir / Kur). */
    fun updateAction() {}
    fun dismissUpdate() {}
    /** 6.6: Mojang sürüm listesini (yeniden) yükler. */
    fun loadMcVersions() {}
    /** Sabit sahnede 60 s FPS ölçümü; sonuç önceki sürümün kaydıyla karşılaştırılır. */
    fun fpsTest() {}
    /** 7.2 Müzik Merkezi: ekranı aç, mini çalardan duraklat / sonraki. */
    fun openMusic() {}
    /** 7.4 Dünya Devri: PC <-> telefon (seçili kategorinin dünyaları). */
    fun openHandoff() {}
    fun musicToggle() {}
    fun musicNext() {}
    /** v7.8 PPL Röle: masaüstünde "İnternette Paylaş" ile açılan dünyaya davet koduyla katıl. */
    fun joinFriend(code: String) {}
    fun stopRelay() {}
}

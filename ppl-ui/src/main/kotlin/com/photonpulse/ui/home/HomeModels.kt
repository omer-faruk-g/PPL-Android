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
)

data class BusyUi(val label: String, val fraction: Float?)

data class HomeUi(
    val categories: List<CategoryUi>,
    val selectedId: String,
    val accountName: String?,
    val deviceLine: String,
    val busy: BusyUi? = null,
    /** Kısa bilgi/hata şeridi (çevrilmiş metin). */
    val banner: String? = null,
) {
    val selected: CategoryUi? get() = categories.firstOrNull { it.id == selectedId } ?: categories.firstOrNull()
}

interface HomeActions {
    fun select(id: String)
    fun addCategory(name: String, kind: String)
    fun play()
    fun prepare(mcVersion: String)
    fun setEngine(on: Boolean)
    fun clearSafeMode()
    fun deleteCategory(id: String)
    fun openAccounts()
    fun openVersionSettings()
    fun openCatalog()
    fun dismissBanner()
}

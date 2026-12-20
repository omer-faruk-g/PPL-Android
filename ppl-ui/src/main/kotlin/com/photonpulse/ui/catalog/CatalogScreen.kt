package com.photonpulse.ui.catalog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.BusyBlock
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.IconTextRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.common.Tag
import com.photonpulse.ui.home.BusyUi
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

data class CatalogItemUi(
    val id: String,
    val name: String,
    val author: String,
    val tag: String,
    val mc: String,
    val mods: Int,
    val updated: String,
    val avgFps: Double,
    val mobileFriendly: Boolean,
    val broken: Boolean,
    /** Bu paketin kurulu olduğu kategori adı (varsa). */
    val installedAs: String = "",
    /** v7.4 "Senin GPU'nda": 0 = veri yok. myFpsEstimated: aynı kart ölçülmedi, başka kartlardan oranla tahmin. */
    val myFps: Int = 0,
    val myFpsEstimated: Boolean = false,
)

sealed interface InstallUi {
    data class Confirm(val item: CatalogItemUi, val modCount: Int, val sizeMb: String, val description: String) : InstallUi
    data class Running(val item: CatalogItemUi, val busy: BusyUi) : InstallUi
    data class Done(val categoryName: String) : InstallUi
    data class Failed(val message: String) : InstallUi
}

data class CatalogUi(
    val loading: Boolean,
    val error: String?,
    val fromCache: Boolean,
    val tag: String,
    val query: String,
    val items: List<CatalogItemUi>,
    val install: InstallUi? = null,
    /** Manifest indiriliyor (Kur'a basıldı, onay penceresi henüz yok). */
    val preparing: String? = null,
)

interface CatalogActions {
    fun setTag(tag: String)
    fun setQuery(q: String)
    fun refresh()
    fun requestInstall(id: String)
    fun confirmInstall()
    fun cancelInstall()
    fun dismissInstall()
    fun openHome()
}

/** Filtre çipleri: boş = tümü, "mobile+lowend" = Mobil için. */
val CatalogTagFilters = listOf("", "mobile+lowend", "pvp", "survival", "smp")

@Composable
fun PplCatalogScreen(ui: CatalogUi, actions: CatalogActions, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s["ppl_catalog_title"], color = c.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text(if (ui.fromCache) s["ppl_catalog_offline"] else s["ppl_catalog_subtitle"], color = c.textMuted, fontSize = 13.sp)
            }
            OutlinedTextField(
                value = ui.query, onValueChange = { actions.setQuery(it) }, singleLine = true,
                placeholder = { Text(s["ppl_catalog_search"]) },
                leadingIcon = { Icon(PplIcons.Search, null, Modifier.size(18.dp)) },
                shape = PplShapeTokens.Button, modifier = Modifier.width(260.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogTagFilters.forEach { t ->
                PplChip(s[if (t.isEmpty()) "ppl_catalog_all" else "ppl_tag_" + t.substringBefore('+')], ui.tag == t, { actions.setTag(t) },
                    icon = if (t == "mobile+lowend") PplIcons.Chip else if (t.isEmpty()) PplIcons.Catalog else PplIcons.forKind(t))
            }
            PplChip(s["ppl_catalog_refresh"], false, { actions.refresh() }, icon = PplIcons.Download)
        }
        Spacer(Modifier.height(12.dp))
        when {
            ui.loading -> BusyBlock(BusyUi(s["ppl_catalog_loading"], null), Modifier.padding(top = 24.dp))
            ui.error != null -> GlassCard(Modifier.fillMaxWidth()) {
                IconTextRow(PplIcons.Warning, ui.error, tint = c.terracottaInk)
                Spacer(Modifier.height(12.dp))
                PplButton(s["ppl_retry"], { actions.refresh() }, style = PplButtonStyle.Ghost, height = 44.dp)
            }
            ui.items.isEmpty() -> Text(s["ppl_catalog_empty"], color = c.textMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(300.dp), contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(ui.items, key = { it.id }) { item -> PackCard(item, ui.preparing == item.id, ui.preparing == null && ui.install == null, actions) }
            }
        }
    }
    ui.install?.let { InstallDialog(it, actions) }
}

@Composable
private fun PackCard(item: CatalogItemUi, preparing: Boolean, enabled: Boolean, actions: CatalogActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(PplIcons.forKind(item.tag), null, tint = c.sageInk, modifier = Modifier.size(24.dp))
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(item.name, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.fmt("ppl_catalog_by", item.author), color = c.textMuted, fontSize = 12.sp, maxLines = 1)
            }
            if (item.mobileFriendly) Tag(s["ppl_catalog_mobile_badge"])
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!item.mobileFriendly || item.tag != "mobile") Tag(s["ppl_tag_${item.tag}"])
            Tag("MC ${item.mc}")
            Tag(s.fmt("ppl_catalog_mods", item.mods))
            if (item.avgFps > 0) Tag(s.fmt("ppl_catalog_fps", item.avgFps.toInt()))
        }
        if (item.myFps > 0) {
            Spacer(Modifier.height(8.dp))
            IconTextRow(PplIcons.Chip, s.fmt(if (item.myFpsEstimated) "ppl_catalog_my_fps_est" else "ppl_catalog_my_fps", item.myFps), tint = c.sageInk)
        }
        Spacer(Modifier.height(10.dp))
        when {
            item.broken -> IconTextRow(PplIcons.Warning, s["ppl_catalog_broken"], tint = c.danger)
            !item.mobileFriendly -> IconTextRow(PplIcons.Info, s["ppl_catalog_untested"], tint = c.terracottaInk)
            else -> IconTextRow(PplIcons.Shield, s["ppl_catalog_verified"], tint = c.sageInk)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.updated, Modifier.weight(1f), color = c.textMuted, fontSize = 12.sp)
            if (item.installedAs.isNotEmpty()) Tag(s.fmt("ppl_catalog_installed", item.installedAs))
            Spacer(Modifier.width(8.dp))
            PplButton(if (preparing) s["ppl_catalog_checking"] else s["ppl_catalog_install"], { actions.requestInstall(item.id) },
                icon = PplIcons.Download, enabled = enabled && !item.broken, height = 40.dp)
        }
    }
}

@Composable
private fun InstallDialog(st: InstallUi, actions: CatalogActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    AlertDialog(
        onDismissRequest = { if (st !is InstallUi.Running) actions.dismissInstall() },
        shape = PplShapeTokens.Card,
        containerColor = c.dialog,
        title = {
            Text(when (st) {
                is InstallUi.Confirm -> s.fmt("ppl_install_title", st.item.name)
                is InstallUi.Running -> s.fmt("ppl_install_running", st.item.name)
                is InstallUi.Done -> s["ppl_install_done_title"]
                is InstallUi.Failed -> s["ppl_install_failed_title"]
            }, color = c.text)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (st) {
                    is InstallUi.Confirm -> {
                        if (st.description.isNotEmpty()) Text(st.description, color = c.textMuted, fontSize = 14.sp)
                        IconTextRow(PplIcons.Catalog, s.fmt("ppl_install_summary", st.modCount, st.sizeMb, st.item.mc))
                        IconTextRow(PplIcons.Shield, s["ppl_install_hash_note"], tint = c.sageInk)
                        IconTextRow(PplIcons.Engine, s["ppl_welcome_engine_note"])
                        if (!st.item.mobileFriendly) IconTextRow(PplIcons.Info, s["ppl_catalog_untested"], tint = c.terracottaInk)
                    }
                    is InstallUi.Running -> BusyBlock(st.busy)
                    is InstallUi.Done -> Text(s.fmt("ppl_install_done", st.categoryName), color = c.textMuted, fontSize = 14.sp)
                    is InstallUi.Failed -> IconTextRow(PplIcons.Warning, st.message, tint = c.danger)
                }
            }
        },
        confirmButton = {
            when (st) {
                is InstallUi.Confirm -> PplButton(s["ppl_catalog_install"], { actions.confirmInstall() }, icon = PplIcons.Download, height = 44.dp)
                is InstallUi.Running -> PplButton(s["ppl_cancel"], { actions.cancelInstall() }, style = PplButtonStyle.Ghost, height = 44.dp)
                is InstallUi.Done -> PplButton(s["ppl_install_go_home"], { actions.dismissInstall(); actions.openHome() }, icon = PplIcons.Home, height = 44.dp)
                is InstallUi.Failed -> PplButton(s["ppl_close"], { actions.dismissInstall() }, style = PplButtonStyle.Ghost, height = 44.dp)
            }
        },
        dismissButton = {
            if (st is InstallUi.Confirm) PplButton(s["ppl_cancel"], { actions.dismissInstall() }, style = PplButtonStyle.Ghost, height = 44.dp)
            else Box {}
        },
    )
}

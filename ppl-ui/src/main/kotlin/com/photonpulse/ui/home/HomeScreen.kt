package com.photonpulse.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.core.version.Loaders
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.IconTextRow
import com.photonpulse.ui.common.InfoRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.common.PplProgress
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.common.Tag
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.music.PplMusicMini
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/**
 * Hızlı seçimler: HybridEngine'in çalıştığı sürümler (Engine.SUPPORTED_MC). 6.6'dan beri bunlar yalnız kısayoldur;
 * "Tüm sürümler" penceresi Mojang listesindeki her sürümü (alfa/beta dahil) açar, diğerleri HybridEngine'siz oynanır.
 */
val PplMcChoices = listOf("1.21.8", "1.21.11", "26.4", "1.21.4")

/**
 * PPL ana ekranı (yatay telefon düzeni): üstte kategori çubuğu, solda seçili kategorinin cam kartı, sağda hesap +
 * cihaz kartı ve büyük Oyna düğmesi. Hazırlanmamış kategoride Oyna yerine "Hazırla" (Fabric + HybridEngine tek dokunuş).
 */
@Composable
fun PplHomeScreen(
    ui: HomeUi, actions: HomeActions, modifier: Modifier = Modifier, initialMc: String = PplMcChoices.first(),
    initialLoader: String = Loaders.FABRIC,
) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var adding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<CategoryUi?>(null) }
    var joining by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryBar(ui, actions, onAdd = { adding = true }, modifier = Modifier.weight(1f))
            // 7.4 Dünya Devri (PC <-> telefon): üst satırda kısa düğme, kategori kartına yer açmak için
            HandoffChip { actions.openHandoff() }
            // 7.2 Müzik Merkezi mini çalar: üst satırda, her zaman görünür
            PplMusicMini(ui.music, open = { actions.openMusic() }, toggle = { actions.musicToggle() }, next = { actions.musicNext() })
        }
        Spacer(Modifier.height(16.dp))
        ui.banner?.let { msg ->
            Row(
                Modifier.fillMaxWidth().clip(PplShapeTokens.Chip).clickable { actions.dismissBanner() }
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { IconTextRow(PplIcons.Info, msg, tint = c.terracottaInk) }
        }
        ui.update?.let { UpdateStrip(it, actions) }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val sel = ui.selected
            var mc by remember(sel?.id) { mutableStateOf(initialMc) }
            var loader by remember(sel?.id) { mutableStateOf(Loaders.normalize(initialMc, initialLoader)) }
            AnimatedContent(sel, Modifier.weight(1.45f).fillMaxHeight(), transitionSpec = {
                fadeIn(tween(150)) togetherWith fadeOut(tween(150))
            }, label = "category") { cat ->
                if (cat != null) CategoryCard(cat, ui.busy != null, mc, { mc = it; loader = Loaders.normalize(it, loader) }, loader, { loader = it },
                    ui.mcList, actions, onDelete = { confirmDelete = cat })
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 7.0.1: üst kısım küçük ekranda kayar, Oyna düğmesi her zaman görünür kalır.
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AccountCard(ui.accountName, ui.deviceLine, actions)
                // 6.9: Katalog ve Modrinth/CurseForge arama yan yana (mod arama seçili kategoriye kurar).
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PplButton(s["ppl_home_catalog"], { actions.openCatalog() }, Modifier.weight(1f), PplIcons.Catalog,
                        PplButtonStyle.Ghost, enabled = ui.busy == null, height = 44.dp)
                    PplButton(s["ppl_home_mod_search"], { actions.openModSearch() }, Modifier.weight(1f), PplIcons.Search,
                        PplButtonStyle.Ghost, enabled = ui.busy == null && sel?.ready == true, height = 44.dp)
                }
                // v7.8 PPL Röle: bilgisayardaki arkadaşın dünyasına davet koduyla katıl
                PplButton(s["ppl_join_button"], { joining = true }, Modifier.fillMaxWidth(), PplIcons.Globe,
                    PplButtonStyle.Ghost, enabled = ui.busy == null && sel?.ready == true && !ui.relayBusy, height = 44.dp)
                ui.relayCode?.let { code ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(PplIcons.Globe, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
                        Text(s.fmt("ppl_relay_active", code), color = c.textMuted, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(s["ppl_relay_stop"], color = c.terracottaInk, fontSize = 13.sp,
                            modifier = Modifier.clip(PplShapeTokens.Chip).clickable { actions.stopRelay() }.padding(6.dp))
                    }
                }
                }
                ui.busy?.let { b ->
                    Text(b.label, color = c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PplProgress(b.fraction)
                }
                val ready = sel?.ready == true
                PplButton(
                    text = if (ready) s["ppl_home_play"] else s["ppl_home_prepare"],
                    onClick = { if (ready) actions.play() else actions.prepare(mc, Loaders.normalize(mc, loader)) },
                    icon = if (ready) PplIcons.Play else PplIcons.Download,
                    style = if (ready) PplButtonStyle.Primary else PplButtonStyle.Warm,
                    enabled = sel != null && ui.busy == null,
                    modifier = Modifier.fillMaxWidth(),
                    height = 56.dp,
                )
            }
        }
    }
    if (joining) JoinFriendDialog(onDismiss = { joining = false }, onJoin = { joining = false; actions.joinFriend(it) })
    if (adding) AddCategoryDialog(onDismiss = { adding = false }, onCreate = { n, k -> adding = false; actions.addCategory(n, k) })
    confirmDelete?.let { cat ->
        ConfirmDialog(
            title = s.fmt("ppl_delete_title", cat.name), body = s["ppl_delete_body"], confirm = s["ppl_delete_confirm"],
            onDismiss = { confirmDelete = null }, onConfirm = { confirmDelete = null; actions.deleteCategory(cat.id) },
        )
    }
}

@Composable
private fun HandoffChip(open: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(
        Modifier.height(40.dp).clip(PplShapeTokens.Chip).background(c.glass).border(1.dp, c.line, PplShapeTokens.Chip)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = open).padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(PplIcons.Globe, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
        Text(s["ppl_nav_handoff"], color = c.textMuted, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun CategoryBar(ui: HomeUi, actions: HomeActions, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ui.categories.forEach { cat ->
            PplChip(
                text = cat.name, selected = cat.id == ui.selected?.id, onClick = { actions.select(cat.id) },
                icon = PplIcons.forKind(cat.kind), badge = if (cat.ready) null else s["ppl_tag_new"],
            )
        }
        PplChip(s["ppl_home_add"], false, onAdd, icon = PplIcons.Plus)
    }
}

@Composable
private fun CategoryCard(
    cat: CategoryUi, busy: Boolean, mc: String, onMc: (String) -> Unit, loader: String, onLoader: (String) -> Unit,
    mcList: McListUi, actions: HomeActions, onDelete: () -> Unit,
) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(Modifier.fillMaxSize(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(PplIcons.forKind(cat.kind), null, tint = c.sageInk, modifier = Modifier.size(26.dp))
            Row(Modifier.padding(start = 10.dp).weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(cat.name, Modifier.weight(1f, fill = false), color = c.text, fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val kindName = s["ppl_kind_" + cat.kind]
                if (!kindName.equals(cat.name, ignoreCase = true)) {
                    Spacer(Modifier.width(8.dp))
                    Tag(kindName)
                }
                if (cat.safeMode) {
                    Spacer(Modifier.width(6.dp))
                    Tag(s["ppl_tag_safe"], warm = true)
                }
            }
            Icon(PplIcons.Trash, s["ppl_delete_confirm"], tint = c.textMuted,
                modifier = Modifier.size(34.dp).clip(PplShapeTokens.Chip).clickable(enabled = !busy, onClick = onDelete).padding(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (!cat.ready) {
                Text(s["ppl_home_not_ready"], color = c.textMuted, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                SectionLabel(s["ppl_home_pick_version"])
                Spacer(Modifier.height(8.dp))
                McVersionPicker(mc, onMc, mcList, onLoad = { actions.loadMcVersions() }, loader = loader, onLoader = onLoader)
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(PplIcons.Engine, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text("HybridEngine", color = c.textMuted, fontSize = 14.sp)
                        Text(s[cat.engineStatusKey], fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = if (cat.engineOn && cat.engineStatusKey == "ppl_engine_active") c.sageInk else c.terracottaInk)
                    }
                    Switch(
                        checked = cat.engineOn, onCheckedChange = { actions.setEngine(it) }, enabled = !busy,
                        colors = SwitchDefaults.colors(checkedTrackColor = c.sage, checkedThumbColor = c.onSage),
                    )
                }
                if (cat.benchable && cat.engineOn) {  // 7.1 Uzak Ufuk (Fabric 1.21.7-1.21.8)
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(PplIcons.Star, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(s["ppl_home_horizon"], color = c.textMuted, fontSize = 14.sp)
                            Text(s["ppl_home_horizon_hint"], fontSize = 12.sp, color = c.textMuted, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = cat.horizonOn, onCheckedChange = { actions.setHorizon(it) }, enabled = !busy,
                            colors = SwitchDefaults.colors(checkedTrackColor = c.sage, checkedThumbColor = c.onSage),
                        )
                    }
                }
                InfoRow(PplIcons.Star, s["ppl_home_version"], listOf(cat.mcVersion, cat.loader).filter { it.isNotEmpty() }.joinToString(" · "))
                InfoRow(PplIcons.Catalog, s["ppl_home_mods"], cat.modCount.toString())
                if (cat.rendererLabel.isNotEmpty()) InfoRow(PplIcons.Chip, s["ppl_home_renderer"], cat.rendererLabel)
                if (cat.ramMb > 0) InfoRow(PplIcons.Settings, s["ppl_home_ram"], "${cat.ramMb} MB")
                if (cat.catalogName.isNotEmpty()) InfoRow(PplIcons.Download, s["ppl_home_from_catalog"], cat.catalogName)
            }
        }
        if (cat.ready) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PplButton(s["ppl_home_version_settings"], { actions.openVersionSettings() }, Modifier.weight(1f), PplIcons.Settings,
                    PplButtonStyle.Ghost, enabled = !busy, height = 40.dp)
                if (cat.safeMode) PplButton(s["ppl_home_clear_safe"], { actions.clearSafeMode() }, Modifier.weight(1f), null,
                    PplButtonStyle.Ghost, enabled = !busy, height = 40.dp)
                else if (cat.benchable) PplButton(s["ppl_home_fps_test"], { actions.fpsTest() }, Modifier.weight(1f), PplIcons.Chip,
                    PplButtonStyle.Ghost, enabled = !busy, height = 40.dp)
            }
        }
    }
}

@Composable
private fun AccountCard(account: String?, deviceLine: String, actions: HomeActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(Modifier.fillMaxWidth().clip(PplShapeTokens.Card).clickable { actions.openAccounts() }, padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(PplIcons.User, null, tint = c.sageInk, modifier = Modifier.size(28.dp))
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(account ?: s["ppl_home_no_account"], color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(if (account == null) s["ppl_home_add_account"] else s["ppl_home_switch_account"], color = c.textMuted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // v7.0: skin editörü kısayolu
            Row(
                Modifier.clip(PplShapeTokens.Chip).border(1.dp, c.line, PplShapeTokens.Chip)
                    .clickable { actions.openSkinEditor() }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(PplIcons.Brush, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
                Text(s["ppl_home_skin"], color = c.text, fontSize = 13.sp, maxLines = 1)
            }
            Icon(PplIcons.ChevronRight, null, tint = c.textMuted, modifier = Modifier.padding(start = 4.dp).size(18.dp))
        }
        if (deviceLine.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(PplIcons.Chip, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
                Text(deviceLine, color = c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** v6.5: yeni sürüm şeridi. Kurulum her zaman Android'in kendi onay ekranıyla yapılır. */
@Composable
private fun UpdateStrip(u: UpdateUi, actions: HomeActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    val text = when (u.state) {
        "available" -> s.fmt("ppl_update_available", u.version)
        "building" -> s.fmt("ppl_update_building", u.version)
        "downloading" -> s.fmt("ppl_update_downloading", u.version)
        "ready" -> s.fmt("ppl_update_ready", u.version)
        "permission" -> s["ppl_update_permission"]
        "key" -> s.fmt("ppl_update_key", u.version)
        else -> s["ppl_update_failed"]
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTextRow(PplIcons.Download, text, Modifier.weight(1f), tint = c.sageInk)
            val button = when (u.state) {
                "available" -> if (u.sizeMb > 0) s.fmt("ppl_update_download_mb", u.sizeMb) else s["ppl_update_download"]
                "ready", "permission" -> s["ppl_update_install"]
                else -> null
            }
            if (button != null) {
                Spacer(Modifier.width(12.dp))
                PplButton(button, onClick = { actions.updateAction() }, icon = PplIcons.Download, height = 40.dp)
            }
            if (u.state != "building" && u.state != "downloading") {
                Spacer(Modifier.width(8.dp))
                PplButton(s["ppl_update_later"], onClick = { actions.dismissUpdate() }, style = PplButtonStyle.Ghost, height = 40.dp)
            }
        }
        if (u.state == "building" || u.state == "downloading") {
            Spacer(Modifier.height(6.dp))
            PplProgress(if (u.percent >= 0) u.percent / 100f else null)
        }
    }
}

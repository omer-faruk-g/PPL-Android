package com.photonpulse.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.core.engine.Engine
import com.photonpulse.core.version.Loaders
import com.photonpulse.core.version.McVersions
import com.photonpulse.core.version.McVersions.Kind
import com.photonpulse.ui.common.IconTextRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.common.Tag
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/**
 * 6.6: Mojang listesindeki tüm sürümler. entries null: henüz yüklenmedi (ya da yükleniyor), error: son deneme hatası.
 */
data class McListUi(val entries: List<McVersions.Entry>? = null, val error: String? = null, val loading: Boolean = false)

/**
 * Sürüm seçimi: HybridEngine'li hızlı seçimler + listeden seçilen sürüm + "Tüm sürümler" penceresi (en eski alfadan
 * en yeniye). Altında seçilen sürümde HybridEngine olup olmadığı açıkça yazar.
 */
@Composable
fun McVersionPicker(
    mc: String, onMc: (String) -> Unit, list: McListUi, onLoad: () -> Unit, engineNoteKey: String = "ppl_home_engine_default",
    loader: String = Loaders.FABRIC, onLoader: ((String) -> Unit)? = null,
) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var open by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // "Tüm sürümler" önde: dar ekranda kaydırmadan görünsün.
        PplChip(s["ppl_mc_all"], false, { open = true; onLoad() }, icon = PplIcons.Search)
        if (mc !in PplMcChoices) PplChip(mc, true, {})
        PplMcChoices.forEach { v -> PplChip(v, v == mc, { onMc(v) }) }
    }
    // 6.9: Forge / NeoForge (ZL2'nin kurucusu). Yalnız uygun sürümde ve seçici verildiyse görünür.
    val choices = Loaders.choices(mc)
    if (onLoader != null && choices.size > 1) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { l -> PplChip(s["ppl_loader_$l"], l == loader, { onLoader(l) }) }
        }
    }
    Spacer(Modifier.height(12.dp))
    if (onLoader != null && loader != Loaders.FABRIC) {
        IconTextRow(PplIcons.Info, s.fmt("ppl_loader_forge_note", s["ppl_loader_$loader"]), tint = c.terracottaInk)
    } else if (Engine.fullMc(mc)) {
        IconTextRow(PplIcons.Engine, s[engineNoteKey], tint = c.sageInk)
    } else if (Engine.liteMc(mc)) {
        IconTextRow(PplIcons.Engine, s.fmt("ppl_mc_engine_lite", mc), tint = c.sageInk)
    } else {
        IconTextRow(PplIcons.Info, s.fmt("ppl_mc_no_engine", mc), tint = c.terracottaInk)
    }
    if (open) McAllVersionsDialog(mc, list, onRetry = onLoad, onDismiss = { open = false }, onPick = { onMc(it); open = false })
}

@Composable
fun McAllVersionsDialog(current: String, list: McListUi, onRetry: () -> Unit, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    LaunchedEffect(Unit) { if (list.entries == null && !list.loading) onRetry() }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PplShapeTokens.Card,
        containerColor = c.dialog,
        title = { Text(s["ppl_mc_all_title"], color = c.text) },
        text = { McAllVersionsBody(current, list, onRetry, onPick) },
        confirmButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

/** Pencerenin içi: arama, tür süzgeci (sürüm / snapshot / beta-alfa), sıralama ve liste. */
@Composable
fun McAllVersionsBody(current: String, list: McListUi, onRetry: () -> Unit, onPick: (String) -> Unit, initialKinds: Set<Kind> = setOf(Kind.RELEASE)) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var query by remember { mutableStateOf("") }
    var kinds by remember { mutableStateOf(initialKinds) }
    var oldestFirst by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { if (it.length <= 32) query = it }, singleLine = true,
            label = { Text(s["ppl_mc_search"]) }, shape = PplShapeTokens.Button, modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(PplIcons.Search, null, tint = c.textMuted, modifier = Modifier.size(18.dp)) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk, focusedLabelColor = c.sageInk),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in Kind.values()) {
                PplChip(s["ppl_mc_kind_" + k.id], k in kinds, {
                    val next = if (k in kinds) kinds - k else kinds + k
                    if (next.isNotEmpty()) kinds = next
                })
            }
            PplChip(s[if (oldestFirst) "ppl_mc_oldest_first" else "ppl_mc_newest_first"], false, { oldestFirst = !oldestFirst })
        }
        val entries = list.entries
        when {
            entries != null -> {
                val shown = McVersions.filter(entries, kinds, query, oldestFirst)
                Text(s.fmt("ppl_mc_count", shown.size), color = c.textMuted, fontSize = 12.sp)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    items(shown, key = { it.id }) { e -> McRow(e, e.id == current) { onPick(e.id) } }
                }
            }
            list.error != null && !list.loading -> {
                Text(s.fmt("ppl_mc_error", list.error), color = c.terracottaInk, fontSize = 13.sp)
                PplButton(s["ppl_mc_retry"], onRetry, style = PplButtonStyle.Ghost, height = 40.dp)
            }
            else -> Text(s["ppl_mc_loading"], color = c.textMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun McRow(e: McVersions.Entry, selected: Boolean, onClick: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(
        Modifier.fillMaxWidth().clip(PplShapeTokens.Chip).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(e.id, Modifier.weight(1f), color = if (selected) c.sageInk else c.text, fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        if (e.kind != Kind.RELEASE) {
            Tag(s["ppl_mc_kind_" + e.kind.id], warm = true)
            Spacer(Modifier.width(6.dp))
        }
        if (e.engine) Tag("HybridEngine") else Text(s["ppl_mc_vanilla_tag"], color = c.textMuted, fontSize = 11.sp)
    }
}

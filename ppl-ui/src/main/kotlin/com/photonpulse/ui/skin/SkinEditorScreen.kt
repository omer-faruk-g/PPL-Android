package com.photonpulse.ui.skin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.core.skin.SkinDoc
import com.photonpulse.core.skin.SkinPart
import com.photonpulse.core.skin.SkinTemplates
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.IconTextRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/** Skin editörünün platform işleri (dosya seçici, hesaba uygulama); arayüz yalnız istekte bulunur. */
interface SkinEditorActions {
    fun back()
    /** Telefonun dosya seçicisinden PNG; sonuç [SkinEditorState.load] ile gelir. */
    fun importPng()
    /** PNG'yi telefona kaydet (Android "belge oluştur" penceresi). */
    fun exportPng(png: ByteArray)
    /** Etkin hesaba uygula: yerel hesapta dosya, Microsoft hesabında Mojang'a yükleme. */
    fun apply(png: ByteArray, slim: Boolean)
    fun dismissBanner() {}
}

/** account: etkin hesabın adı; kind: local | microsoft | null (hesap yok ya da desteklenmeyen tür). */
data class SkinEditorUi(val account: String? = null, val kind: String? = null, val busy: String? = null, val banner: String? = null)

@Composable
fun PplSkinEditorScreen(state: SkinEditorState, ui: SkinEditorUi, actions: SkinEditorActions, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var templates by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBar(state, ui, actions, onTemplates = { templates = true })
        ui.banner?.let { msg ->
            Row(Modifier.fillMaxWidth().clip(PplShapeTokens.Chip).clickable { actions.dismissBanner() }) {
                IconTextRow(PplIcons.Info, msg, tint = c.terracottaInk)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 3B önizleme
            GlassCard(Modifier.weight(0.9f).fillMaxHeight(), padding = PaddingValues(10.dp)) {
                SkinModelCanvas(state, Modifier.fillMaxWidth().weight(1f))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniToggle(PplIcons.Rotate, s["ppl_skin_rotate"], !state.paint3d) { state.paint3d = false }
                    MiniToggle(PplIcons.Brush, s["ppl_skin_paint3d"], state.paint3d) { state.paint3d = true }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniToggle(PplIcons.Layers, s["ppl_skin_show_overlay"], state.showOverlay) { state.showOverlay = !state.showOverlay }
                    MiniToggle(PplIcons.User, s["ppl_skin_show_base"], state.showBase) { state.showBase = !state.showBase }
                }
            }
            // 2B doku
            GlassCard(Modifier.weight(1.35f).fillMaxHeight(), padding = PaddingValues(10.dp)) {
                PartBar(state)
                SkinTextureCanvas(state, Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp))
            }
            // Araçlar ve renkler
            GlassCard(Modifier.width(200.dp).fillMaxHeight(), padding = PaddingValues(10.dp)) {
                Tools(state)
            }
        }
        val note = ui.busy ?: when (ui.kind) {
            "microsoft" -> s["ppl_skin_note_ms"]
            "local" -> s["ppl_skin_note_local"]
            else -> s["ppl_skin_note_none"]
        }
        Text(note, color = c.textMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    if (templates) TemplateDialog(state, onDismiss = { templates = false })
}

@Composable
private fun TopBar(state: SkinEditorState, ui: SkinEditorUi, actions: SkinEditorActions, onTemplates: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoundIcon(PplIcons.ChevronLeft, s["ppl_back"]) { actions.back() }
        Column(Modifier.weight(1f)) {
            Text(s["ppl_skin_title"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 1)
            val sub = when (ui.kind) {
                "microsoft" -> s.fmt("ppl_skin_target_ms", ui.account ?: "")
                "local" -> s.fmt("ppl_skin_target_local", ui.account ?: "")
                else -> s["ppl_skin_target_none"]
            }
            Text(sub, color = c.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PplChip(s["ppl_skin_classic"], !state.slim, { state.setSlim(false) })
        PplChip(s["ppl_skin_slim"], state.slim, { state.setSlim(true) })
        RoundIcon(PplIcons.Undo, s["ppl_skin_undo"], enabled = state.rev >= 0 && state.doc.canUndo) { state.undo() }
        RoundIcon(PplIcons.Redo, s["ppl_skin_redo"], enabled = state.rev >= 0 && state.doc.canRedo) { state.redo() }
        RoundIcon(PplIcons.Star, s["ppl_skin_templates"], onClick = onTemplates)
        RoundIcon(PplIcons.Folder, s["ppl_skin_import"]) { actions.importPng() }
        RoundIcon(PplIcons.Save, s["ppl_skin_export"]) { actions.exportPng(state.png()) }
        PplButton(
            if (ui.kind == "microsoft") s["ppl_skin_upload"] else s["ppl_skin_apply"],
            { actions.apply(state.png(), state.slim) },
            icon = if (ui.kind == "microsoft") PplIcons.Upload else PplIcons.Check,
            enabled = ui.kind != null && ui.busy == null, height = 40.dp,
        )
    }
}

@Composable
private fun PartBar(state: SkinEditorState) {
    val s = LocalPplStrings.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        SmallChip(s["ppl_skin_layer_base"], !state.overlayLayer) { state.overlayLayer = false }
        SmallChip(s["ppl_skin_layer_overlay"], state.overlayLayer) { state.overlayLayer = true }
        Box(Modifier.size(1.dp, 22.dp).background(LocalPplColors.current.line))
        SmallChip(s["ppl_skin_part_all"], state.focus == null) { state.focus = null }
        SkinPart.entries.forEach { p -> SmallChip(s["ppl_skin_part_${p.key}"], state.focus == p) { state.focus = p } }
    }
}

@Composable
private fun ColumnScope.Tools(state: SkinEditorState) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    val tools = listOf(
        SkinDoc.Tool.PENCIL to PplIcons.Pencil, SkinDoc.Tool.ERASER to PplIcons.Eraser, SkinDoc.Tool.FILL to PplIcons.Bucket,
        SkinDoc.Tool.PICKER to PplIcons.Picker, SkinDoc.Tool.DARKEN to PplIcons.Moon, SkinDoc.Tool.LIGHTEN to PplIcons.Sun,
    )
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s["ppl_skin_tool_${state.tool.name.lowercase()}"], color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        tools.take(4).let { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { (t, icon) -> ToolButton(icon, s["ppl_skin_tool_${t.name.lowercase()}"], state.tool == t) { state.tool = t } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            tools.drop(4).forEach { (t, icon) -> ToolButton(icon, s["ppl_skin_tool_${t.name.lowercase()}"], state.tool == t) { state.tool = t } }
            ToolButton(PplIcons.Mirror, s["ppl_skin_mirror"], state.mirror) { state.mirror = !state.mirror }
        }
        if (state.mirror) Text(s["ppl_skin_mirror"], color = c.sageInk, fontSize = 11.sp)
        if (state.tool == SkinDoc.Tool.ERASER && !state.overlayLayer && state.focus != null)
            Text(s["ppl_skin_eraser_hint"], color = c.terracottaInk, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(30.dp).clip(PplShapeTokens.Chip).background(Color(state.color)).border(1.dp, c.line, PplShapeTokens.Chip))
            var hex by remember(state.color) { mutableStateOf(SkinEditorState.hex(state.color)) }
            OutlinedTextField(
                value = hex, singleLine = true, modifier = Modifier.weight(1f),
                onValueChange = { v -> hex = v.take(7); SkinEditorState.parseHex(hex)?.let { state.pickColor(it) } },
                prefix = { Text("#", color = c.textMuted) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = c.text),
                shape = PplShapeTokens.Button,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk),
            )
        }
        Swatches(SkinEditorState.PALETTE, state)
        if (state.recent.isNotEmpty()) {
            Text(s["ppl_skin_recent"], color = c.textMuted, fontSize = 11.sp)
            Swatches(state.recent.toList(), state)
        }
    }
}

@Composable
private fun Swatches(colors: List<Int>, state: SkinEditorState) {
    val c = LocalPplColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        colors.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { col ->
                    val sel = col == state.color
                    Box(
                        Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color(col))
                            .border(if (sel) 2.dp else 1.dp, if (sel) c.sageInk else c.line, RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) { state.pickColor(col); if (state.tool == SkinDoc.Tool.PICKER) state.tool = SkinDoc.Tool.PENCIL }
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateDialog(state: SkinEditorState, onDismiss: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var confirm by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, shape = PplShapeTokens.Card, containerColor = c.dialog,
        title = { Text(s["ppl_skin_templates"], color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s["ppl_skin_templates_hint"], color = c.textMuted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkinTemplates.all.forEach { t ->
                        val px = remember(t.key, state.slim) { SkinTemplates.render(t, state.slim) }
                        val sel = confirm == t.key
                        Column(
                            Modifier.width(92.dp).clip(PplShapeTokens.Chip)
                                .border(if (sel) 2.dp else 1.dp, if (sel) c.sage else c.line, PplShapeTokens.Chip)
                                .clickable { confirm = t.key }.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SkinThumb(px, state.slim, Modifier.size(70.dp, 110.dp))
                            Text(s["ppl_skin_tpl_${t.key}"], color = c.text, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            PplButton(s["ppl_skin_use_template"], { confirm?.let { state.template(it) }; onDismiss() }, enabled = confirm != null,
                icon = PplIcons.Check, height = 44.dp)
        },
        dismissButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalPplColors.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(c.glass).border(1.dp, c.line, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) c.text else c.textMuted.copy(alpha = 0.4f), modifier = Modifier.size(20.dp)) }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalPplColors.current
    Box(
        Modifier.size(40.dp).clip(PplShapeTokens.Chip)
            .background(if (selected) c.sage.copy(alpha = if (c.dark) 0.3f else 0.26f) else Color.Transparent)
            .border(1.dp, if (selected) c.sage else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (selected) c.sageInk else c.text, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun SmallChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalPplColors.current
    Box(
        Modifier.height(32.dp).clip(PplShapeTokens.Chip)
            .background(if (selected) c.sage.copy(alpha = if (c.dark) 0.28f else 0.24f) else c.glass)
            .border(1.dp, if (selected) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) c.text else c.textMuted, fontSize = 13.sp, maxLines = 1) }
}

@Composable
private fun MiniToggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalPplColors.current
    Row(
        Modifier.height(32.dp).clip(PplShapeTokens.Chip)
            .background(if (on) c.sage.copy(alpha = if (c.dark) 0.28f else 0.24f) else Color.Transparent)
            .border(1.dp, if (on) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.Switch, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = if (on) c.sageInk else c.textMuted, modifier = Modifier.size(16.dp))
        Text(label, color = if (on) c.text else c.textMuted, fontSize = 12.sp, maxLines = 1)
    }
}

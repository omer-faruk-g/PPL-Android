package com.photonpulse.ui.handoff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.common.Tag
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/** Bu kategorideki bir dünya (telefon). */
data class HandoffWorldUi(val folder: String, val sizeText: String, val lastPlayedText: String)

/**
 * 7.4 (Android) Dünya Devri durumu. phase: idle | connecting | transferring | done | error.
 * direction: receive (PC'den telefona) | send (telefondan PC'ye).
 */
data class HandoffUi(
    val category: String = "",
    val version: String = "",
    val worlds: List<HandoffWorldUi> = emptyList(),
    val phase: String = "idle",
    val direction: String = "",
    val worldName: String = "",
    val done: Long = 0,
    val total: Long = 0,
    val message: String? = null,
    /** Kamera izni ya da QR okuyucu yoksa elle giriş açık başlar. */
    val manualOpen: Boolean = false,
) {
    val busy get() = phase == "connecting" || phase == "transferring"
}

interface HandoffActions {
    fun back()
    /** PC'den telefona: QR okuyucuyu aç. */
    fun scanReceive()
    /** Telefondan PC'ye: bu dünya için QR okuyucuyu aç. */
    fun scanSend(folder: String)
    /** QR okunamazsa: adres ve kod elle. folder boşsa PC'den al. */
    fun manual(folder: String, address: String, code: String)
    fun cancel()
    fun setManualOpen(open: Boolean) {}
}

@Composable
fun PplHandoffScreen(ui: HandoffUi, actions: HandoffActions, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var manualFolder by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.glass).border(1.dp, c.line, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = s["ppl_back"]) { actions.back() },
                contentAlignment = Alignment.Center,
            ) { Icon(PplIcons.ChevronLeft, s["ppl_back"], tint = c.text, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(s["ppl_handoff_title"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1)
                Text(s.fmt("ppl_handoff_category", ui.category, ui.version), color = c.textMuted, fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Sol: PC'den al + bu kategorinin dünyaları (Bilgisayara gönder)
            GlassCard(Modifier.weight(1.3f).fillMaxHeight(), padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(s["ppl_handoff_from_pc"])
                    Text(s["ppl_handoff_from_pc_hint"], color = c.textMuted, fontSize = 13.sp, lineHeight = 18.sp)
                    PplButton(s["ppl_handoff_scan_receive"], { actions.scanReceive() }, Modifier.fillMaxWidth(), PplIcons.Download,
                        enabled = !ui.busy, height = 44.dp)
                    SectionLabel(s["ppl_handoff_to_pc"], Modifier.padding(top = 6.dp))
                    if (ui.worlds.isEmpty()) Text(s["ppl_handoff_no_worlds"], color = c.textMuted, fontSize = 13.sp)
                    for (w in ui.worlds) {
                        Row(
                            Modifier.fillMaxWidth().clip(PplShapeTokens.Chip).background(c.glass).border(1.dp, c.line, PplShapeTokens.Chip)
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(w.folder, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(w.lastPlayedText + "  ·  " + w.sizeText, color = c.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PplButton(s["ppl_handoff_send"], { actions.scanSend(w.folder) }, icon = PplIcons.Upload,
                                style = PplButtonStyle.Ghost, enabled = !ui.busy, height = 38.dp)
                        }
                    }
                }
            }
            // Sağ: durum + elle giriş
            GlassCard(Modifier.weight(1f).fillMaxHeight(), padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBlock(ui, actions)
                    if (!ui.busy) ManualBlock(ui, actions, manualFolder) { manualFolder = it }
                }
            }
        }
    }
}

@Composable
private fun StatusBlock(ui: HandoffUi, actions: HandoffActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    when (ui.phase) {
        "connecting", "transferring" -> {
            SectionLabel(if (ui.direction == "send") s["ppl_handoff_sending"] else s["ppl_handoff_receiving"])
            if (ui.worldName.isNotEmpty()) Text(ui.worldName, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            // Kendi çubuğumuz: material3 sürümleri arasında LinearProgressIndicator imzası değişti (önizleme 1.1, uygulama 1.3+).
            val frac = if (ui.total > 0) (ui.done.toFloat() / ui.total).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.line)) {
                Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(CircleShape).background(c.sage))
            }
            if (ui.total > 0) Text("%.1f / %.1f MB".format(ui.done / 1048576.0, ui.total / 1048576.0), color = c.textMuted, fontSize = 12.sp)
            PplButton(s["ppl_handoff_cancel"], { actions.cancel() }, style = PplButtonStyle.Ghost, height = 40.dp)
        }
        "done" -> {
            Tag(s["ppl_handoff_done_tag"])
            Text(ui.message ?: "", color = c.text, fontSize = 14.sp, lineHeight = 19.sp)
        }
        "error" -> {
            Tag(s["ppl_handoff_error_tag"], warm = true)
            Text(ui.message ?: "", color = c.text, fontSize = 14.sp, lineHeight = 19.sp)
        }
        else -> {
            SectionLabel(s["ppl_handoff_how"])
            Text(s["ppl_handoff_how_text"], color = c.textMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ManualBlock(ui: HandoffUi, actions: HandoffActions, folder: String, setFolder: (String) -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    Text(
        s["ppl_handoff_manual"], Modifier.clip(PplShapeTokens.Small).clickable { actions.setManualOpen(!ui.manualOpen) }.padding(vertical = 4.dp),
        color = c.sageInk, fontSize = 13.sp, fontWeight = FontWeight.Medium,
    )
    if (!ui.manualOpen) return
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk, focusedLabelColor = c.sageInk)
    OutlinedTextField(address, { address = it.take(21) }, singleLine = true, label = { Text(s["ppl_handoff_address"]) },
        modifier = Modifier.fillMaxWidth(), shape = PplShapeTokens.Button, colors = fieldColors,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    OutlinedTextField(code, { code = it.take(40) }, singleLine = true, label = { Text(s["ppl_handoff_code"]) },
        modifier = Modifier.fillMaxWidth(), shape = PplShapeTokens.Button, colors = fieldColors)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PplButton(s["ppl_handoff_manual_receive"], { actions.manual("", address, code) }, height = 40.dp)
        if (ui.worlds.isNotEmpty()) {
            val target = folder.ifEmpty { ui.worlds.first().folder }
            PplButton(s.fmt("ppl_handoff_manual_send", target), { actions.manual(target, address, code) }, style = PplButtonStyle.Ghost,
                height = 40.dp)
        }
    }
    if (ui.worlds.size > 1) {
        Text(s["ppl_handoff_manual_pick"], color = c.textMuted, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (w in ui.worlds.take(4)) {
                val on = (folder.ifEmpty { ui.worlds.first().folder }) == w.folder
                Text(w.folder, Modifier.clip(PplShapeTokens.Chip).background(if (on) c.sage.copy(alpha = 0.25f) else c.glass)
                    .clickable { setFolder(w.folder) }.padding(horizontal = 10.dp, vertical = 5.dp),
                    color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

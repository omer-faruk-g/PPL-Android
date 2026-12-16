package com.photonpulse.ui.welcome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.BusyBlock
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.IconTextRow
import com.photonpulse.ui.common.InfoRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.home.BusyUi
import com.photonpulse.ui.home.PplMcChoices
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplPalette
import com.photonpulse.ui.theme.PplShapeTokens

data class DeviceUi(
    val gpu: String,
    val vulkan: String,
    val ramGb: String,
    val renderer: String,
    val xmxMb: Int,
    /** ppl_note_* anahtarları */
    val notes: List<String>,
    val supported: Boolean,
)

data class WelcomeUi(
    val step: Int,
    val dark: Boolean,
    val device: DeviceUi?,
    val kind: String = "pvp",
    val mc: String = PplMcChoices.first(),
    val busy: BusyUi? = null,
    /** 6.6: tüm sürümler listesi. */
    val mcList: com.photonpulse.ui.home.McListUi = com.photonpulse.ui.home.McListUi(),
)

interface WelcomeActions {
    fun setDark(dark: Boolean)
    fun next()
    fun back()
    fun setKind(kind: String)
    fun setMc(mc: String)
    /** 6.6: Mojang sürüm listesini yükler. */
    fun loadMcVersions() {}
    /** Son adım: seçili kategoriyi hazırlar (Fabric + HybridEngine) ve ana ekrana geçer. */
    fun finish()
    fun skip()
}

/** 3 adımlı sıcak karşılama: 1) tema, 2) donanım taraması, 3) ilk kategori ve tek dokunuşla hazırlık. */
@Composable
fun PplWelcomeScreen(ui: WelcomeUi, actions: WelcomeActions, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(0.8f).fillMaxHeight()) {
            Text("Photon Pulse Launcher", color = c.sageInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(s["ppl_welcome_title_${ui.step}"], color = c.text, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp)
            Spacer(Modifier.height(10.dp))
            Text(s["ppl_welcome_body_${ui.step}"], color = c.textMuted, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.weight(1f))
            StepDots(ui.step)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ui.step > 0) PplButton(s["ppl_back"], { actions.back() }, style = PplButtonStyle.Ghost, icon = PplIcons.ChevronLeft,
                    enabled = ui.busy == null)
                if (ui.step < 2) PplButton(s["ppl_next"], { actions.next() }, icon = PplIcons.ChevronRight)
                else PplButton(s["ppl_welcome_finish"], { actions.finish() }, style = PplButtonStyle.Warm, icon = PplIcons.Play,
                    enabled = ui.busy == null && ui.device?.supported != false)
            }
            if (ui.step < 2) Text(s["ppl_welcome_skip"], Modifier.padding(top = 12.dp).clip(PplShapeTokens.Small).clickable { actions.skip() }
                .padding(4.dp), color = c.textMuted, fontSize = 13.sp)
        }
        AnimatedContent(ui.step, Modifier.weight(1.2f).fillMaxHeight(), transitionSpec = {
            fadeIn(tween(150)) togetherWith fadeOut(tween(150))
        }, label = "welcome") { step ->
            when (step) {
                0 -> ThemeStep(ui.dark, actions)
                1 -> DeviceStep(ui.device)
                else -> CategoryStep(ui, actions)
            }
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    val c = LocalPplColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            Box(Modifier.height(6.dp).width(if (i == step) 28.dp else 12.dp).clip(PplShapeTokens.Small)
                .background(if (i <= step) c.sage else c.line))
        }
    }
}

@Composable
private fun ThemeStep(dark: Boolean, actions: WelcomeActions) {
    val s = LocalPplStrings.current
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        ThemeCard(s["ppl_theme_daylight"], PplIcons.Sun, false, !dark, Modifier.weight(1f)) { actions.setDark(false) }
        ThemeCard(s["ppl_theme_night"], PplIcons.Moon, true, dark, Modifier.weight(1f)) { actions.setDark(true) }
    }
}

@Composable
private fun ThemeCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, dark: Boolean, selected: Boolean,
                      modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPplColors.current
    val p = if (dark) PplPalette.Night else PplPalette.Daylight
    Column(
        modifier.clip(PplShapeTokens.Card).background(p.background)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.sage else c.line, PplShapeTokens.Card)
            .clickable(onClick = onClick).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = p.sageInk, modifier = Modifier.size(22.dp))
            Text(title, Modifier.padding(start = 10.dp).weight(1f), color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (selected) Icon(PplIcons.Check, null, tint = p.sageInk, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(14.dp))
        // Küçük önizleme: cam kart + iki vurgu
        Column(Modifier.fillMaxWidth().clip(PplShapeTokens.Chip).background(p.glassStrong).border(1.dp, p.line, PplShapeTokens.Chip).padding(12.dp)) {
            Box(Modifier.height(8.dp).fillMaxWidth(0.6f).clip(PplShapeTokens.Small).background(p.text.copy(alpha = 0.7f)))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.height(6.dp).fillMaxWidth(0.85f).clip(PplShapeTokens.Small).background(p.textMuted.copy(alpha = 0.5f)))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.height(22.dp).width(64.dp).clip(PplShapeTokens.Small).background(p.sage))
                Box(Modifier.height(22.dp).width(40.dp).clip(PplShapeTokens.Small).background(p.terracotta))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(if (dark) "#181A20" else "#FAF8F5", color = p.textMuted, fontSize = 12.sp)
    }
}

@Composable
private fun DeviceStep(d: DeviceUi?) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(Modifier.fillMaxSize()) {
        if (d == null) {
            BusyBlock(BusyUi(s["ppl_welcome_scanning"], null))
            return@GlassCard
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            InfoRow(PplIcons.Chip, s["ppl_device_gpu"], d.gpu)
            InfoRow(PplIcons.Engine, "Vulkan", d.vulkan.ifEmpty { s["ppl_device_none"] })
            InfoRow(PplIcons.Settings, s["ppl_device_ram"], d.ramGb)
            InfoRow(PplIcons.Star, s["ppl_device_renderer"], d.renderer, valueColor = c.sageInk)
            InfoRow(PplIcons.Download, s["ppl_device_memory"], "${d.xmxMb} MB")
            Spacer(Modifier.height(12.dp))
            if (d.notes.isEmpty()) IconTextRow(PplIcons.Check, s["ppl_device_all_good"], tint = c.sageInk)
            d.notes.forEach { n ->
                IconTextRow(PplIcons.Warning, s[n], Modifier.padding(vertical = 3.dp), tint = if (n == "ppl_note_not_arm64") c.danger else c.terracottaInk)
            }
        }
    }
}

@Composable
private fun CategoryStep(ui: WelcomeUi, actions: WelcomeActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(Modifier.fillMaxSize()) {
        Text(s["ppl_welcome_pick_kind"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("pvp", "survival", "smp").forEach { k -> PplChip(s["ppl_kind_$k"], ui.kind == k, { actions.setKind(k) }, icon = PplIcons.forKind(k)) }
        }
        Spacer(Modifier.height(16.dp))
        Text(s["ppl_home_pick_version"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        com.photonpulse.ui.home.McVersionPicker(ui.mc, { actions.setMc(it) }, ui.mcList, onLoad = { actions.loadMcVersions() },
            engineNoteKey = "ppl_welcome_engine_note")
        Spacer(Modifier.weight(1f))
        ui.busy?.let { BusyBlock(it) }
    }
}


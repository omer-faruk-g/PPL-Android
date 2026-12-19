package com.photonpulse.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

data class SpotifyDeviceUi(val id: String, val name: String, val type: String, val active: Boolean, val restricted: Boolean)

/** 7.3 Spotify Connect durumu (PplSpotify doldurur). state: noclient | loggedout | login | ready */
data class SpotifyUi(
    val state: String = "noclient",
    val clientId: String = "",
    val redirectUri: String = "http://127.0.0.1:43819/callback",
    val has: Boolean = false,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    /** off | context | track */
    val repeat: String = "off",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val deviceName: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** -1: cihaz ses ayarına izin vermiyor */
    val volume: Int = -1,
    val devices: List<SpotifyDeviceUi> = emptyList(),
    /** ppl_sp_err_* anahtarı */
    val errorKey: String? = null,
    val errorDetail: String = "",
)

/** Spotify Connect eylemleri: cmd = toggle | next | prev | shuffle | repeat | volume(n) | seek(n ms) | transfer(id) | refresh */
interface SpotifyActions {
    fun spSaveClientId(id: String) {}
    fun spLogin() {}
    fun spCancelLogin() {}
    fun spLogout() {}
    fun spOpenDashboard() {}
    fun spCopy(text: String) {}
    fun spCmd(cmd: String, n: Int = 0, id: String = "") {}
}

@Composable
private fun SmallRound(icon: ImageVector, label: String, on: Boolean = false, big: Boolean = false, onClick: () -> Unit) {
    val c = LocalPplColors.current
    val size = if (big) 50.dp else 40.dp
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (big) c.sage else if (on) c.sage.copy(alpha = if (c.dark) 0.26f else 0.2f) else c.glass)
            .then(if (big) Modifier else Modifier.border(1.dp, if (on) c.sage.copy(alpha = 0.7f) else c.line, CircleShape))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (big) c.onSage else if (on) c.sageInk else c.text, modifier = Modifier.size(if (big) 24.dp else 18.dp)) }
}

private fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}

/** "YouTube ve Spotify" sekmesinin altındaki Spotify Connect bölümü (masaüstü page_music.cpp spotify_card ile aynı adımlar). */
@Composable
fun SpotifyPanel(sp: SpotifyUi, actions: SpotifyActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(s["ppl_sp_title"], Modifier.weight(1f))
        Text(s["ppl_sp_premium"], color = c.textMuted, fontSize = 11.sp)
    }
    val hint: @Composable (String) -> Unit = { Text(it, color = c.textMuted, fontSize = 12.sp, lineHeight = 17.sp) }
    when (sp.state) {
        "noclient" -> {
            hint(s["ppl_sp_intro"])
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1", color = c.sageInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                PplButton(s["ppl_sp_dashboard"], { actions.spOpenDashboard() }, icon = PplIcons.Globe, style = PplButtonStyle.Ghost, height = 40.dp)
            }
            hint(s["ppl_sp_step1"])
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2", color = c.sageInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                Text(sp.redirectUri, Modifier.weight(1f), color = c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                PplButton(s["ppl_sp_copy"], { actions.spCopy(sp.redirectUri) }, style = PplButtonStyle.Ghost, height = 38.dp)
            }
            hint(s["ppl_sp_step2"])
            var id by remember { mutableStateOf(sp.clientId) }
            val ok = id.trim().matches(Regex("[0-9a-fA-F]{32}"))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3", color = c.sageInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                OutlinedTextField(
                    value = id, onValueChange = { v -> id = v.filter { it.isLetterOrDigit() }.take(32) }, singleLine = true,
                    placeholder = { Text(s["ppl_sp_client_hint"], fontSize = 13.sp) }, shape = PplShapeTokens.Button,
                    modifier = Modifier.weight(1f), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = c.text),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk),
                )
                PplButton(s["ppl_sp_save_connect"], { actions.spSaveClientId(id.trim()) }, enabled = ok, height = 44.dp)
            }
            hint(s["ppl_sp_step3"])
        }
        "loggedout" -> {
            hint(s["ppl_sp_loggedout"])
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PplButton(s["ppl_sp_connect"], { actions.spLogin() }, icon = PplIcons.Globe, height = 42.dp)
                PplButton(s["ppl_sp_change_id"], { actions.spSaveClientId("") }, style = PplButtonStyle.Ghost, height = 42.dp)
            }
        }
        "login" -> {
            hint(s["ppl_sp_login_wait"])
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PplButton(s["ppl_sp_cancel"], { actions.spCancelLogin() }, icon = PplIcons.Close, style = PplButtonStyle.Ghost, height = 40.dp)
            }
        }
        else -> {
            Text(if (sp.has) sp.title.ifEmpty { "Spotify" } else s["ppl_sp_nothing"], color = c.text, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = if (sp.has) listOf(sp.artist, sp.album.takeIf { it != sp.artist }.orEmpty(), sp.deviceName).filter { it.isNotEmpty() }
                .joinToString("  ·  ") else s["ppl_sp_nothing_hint"]
            Text(sub, color = c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sp.has && sp.durationMs > 0) {
                var drag by remember { mutableStateOf<Float?>(null) }
                val frac = drag ?: (sp.positionMs.toFloat() / sp.durationMs).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock((frac * sp.durationMs).toLong()), color = c.textMuted, fontSize = 12.sp)
                    Slider(frac, { drag = it }, Modifier.weight(1f).padding(horizontal = 8.dp),
                        onValueChangeFinished = { drag?.let { actions.spCmd("seek", (it * sp.durationMs).toInt()) }; drag = null },
                        colors = SliderDefaults.colors(thumbColor = c.sage, activeTrackColor = c.sage, inactiveTrackColor = c.line))
                    Text(clock(sp.durationMs), color = c.textMuted, fontSize = 12.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallRound(PplIcons.Shuffle, s["ppl_sp_shuffle"], on = sp.shuffle) { actions.spCmd("shuffle") }
                SmallRound(PplIcons.SkipPrev, s["ppl_music_prev"]) { actions.spCmd("prev") }
                SmallRound(if (sp.playing) PplIcons.Pause else PplIcons.Play, s["ppl_music_toggle"], big = true) { actions.spCmd("toggle") }
                SmallRound(PplIcons.SkipNext, s["ppl_music_next"]) { actions.spCmd("next") }
                SmallRound(PplIcons.Repeat, s[if (sp.repeat == "track") "ppl_sp_repeat_track" else "ppl_sp_repeat"], on = sp.repeat != "off") {
                    actions.spCmd("repeat")
                }
                if (sp.repeat == "track") Text("1", color = c.sageInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (sp.has && sp.volume >= 0) {
                var vol by remember { mutableStateOf<Float?>(null) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PplIcons.Volume, s["ppl_music_volume"], tint = c.textMuted, modifier = Modifier.size(18.dp))
                    Slider(vol ?: (sp.volume / 100f), { vol = it }, Modifier.padding(start = 8.dp).weight(1f),
                        onValueChangeFinished = { vol?.let { actions.spCmd("volume", (it * 100).toInt()) }; vol = null },
                        colors = SliderDefaults.colors(thumbColor = c.sage, activeTrackColor = c.sage, inactiveTrackColor = c.line))
                    Text("${((vol ?: (sp.volume / 100f)) * 100).toInt()}", Modifier.width(30.dp).padding(start = 6.dp), color = c.textMuted, fontSize = 12.sp)
                }
            }
            SectionLabel(s["ppl_sp_devices"])
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in sp.devices) PplChip(d.name, d.active, { if (!d.active && !d.restricted) actions.spCmd("transfer", id = d.id) })
                PplChip(s["ppl_sp_refresh"], false, { actions.spCmd("refresh") })
            }
            if (sp.devices.isEmpty()) hint(s["ppl_sp_no_devices"])
            PplButton(s["ppl_sp_disconnect"], { actions.spLogout() }, icon = PplIcons.Close, style = PplButtonStyle.Ghost, height = 38.dp)
        }
    }
    sp.errorKey?.let { k ->
        Text(s[k] + if (sp.errorDetail.isNotEmpty()) " (${sp.errorDetail})" else "", color = c.terracottaInk, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

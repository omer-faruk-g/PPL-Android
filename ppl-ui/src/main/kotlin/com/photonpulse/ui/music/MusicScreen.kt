package com.photonpulse.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.common.Tag
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/** Şu an çalan (ana ekran mini çalar ve Müzik ekranı). state: idle | loading | playing | paused | error. */
data class MusicNowUi(
    val state: String = "idle",
    /** radio | local | "" */
    val source: String = "",
    /** İstasyon adı ya da dosya adı. */
    val sourceName: String = "",
    val artist: String = "",
    val title: String = "",
    /** ms; radyoda duration 0 = CANLI. */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
) {
    val active get() = state != "idle"
    val playing get() = state == "playing"
}

data class MusicStationUi(val id: String, val name: String, val vibe: String)

data class MusicUi(
    val now: MusicNowUi = MusicNowUi(),
    /** 0 radyo, 1 yerel, 2 YouTube ve Spotify, 3 oyun içi */
    val tab: Int = 0,
    val vibe: String = "lofi",
    val stations: List<MusicStationUi> = emptyList(),
    val currentStation: String = "",
    val volume: Int = 70,
    val folderName: String = "",
    val files: List<String> = emptyList(),
    val currentFile: Int = -1,
    val scanning: Boolean = false,
    val shuffle: Boolean = false,
    /** Oyun içi "Şu an çalıyor" kutusu: toast | pinned | off */
    val hud: String = "toast",
    /** tr | tl | br | bl */
    val corner: String = "tr",
    /** duck | mute | keep */
    val gameMusic: String = "duck",
    /** 7.3 Spotify Connect (YouTube ve Spotify sekmesi) */
    val spotify: SpotifyUi = SpotifyUi(),
)

interface MusicActions : SpotifyActions {
    fun back()
    fun setTab(tab: Int)
    fun setVibe(vibe: String)
    fun playStation(id: String)
    fun toggle()
    fun next()
    fun prev()
    fun stop()
    fun setVolume(percent: Int)
    fun pickFolder()
    fun playFile(index: Int)
    fun setShuffle(on: Boolean)
    fun setHud(v: String) {}
    fun setCorner(v: String) {}
    fun setGameMusic(v: String) {}
    /** spotify | ytmusic | youtube | sources */
    fun openApp(which: String) {}
    /** Çalan başka uygulamaya medya tuşu: toggle | next | prev */
    fun mediaKey(key: String) {}
}

private val VIBE_KEYS = listOf("lofi", "synthwave", "gaming", "focus")

/**
 * 7.2 Müzik ekranı (yatay telefon): üstte kaynak sekmeleri, solda kaynağın içeriği, sağda şu an çalan kartı ve ses.
 * Masaüstü page_music.cpp ile aynı bölümler: Radyo / Vibe, Yerel Müzik, YouTube ve Spotify, Oyunun içinde.
 */
@Composable
fun PplMusicScreen(ui: MusicUi, actions: MusicActions, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Telefonda yer dar: başlık ve kaynak sekmeleri tek satırda
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.glass).border(1.dp, c.line, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = s["ppl_back"]) { actions.back() },
                contentAlignment = Alignment.Center,
            ) { Icon(PplIcons.ChevronLeft, s["ppl_back"], tint = c.text, modifier = Modifier.size(20.dp)) }
            Text(s["ppl_music_title"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(
                    Triple("ppl_music_tab_radio", PplIcons.Radio, 0), Triple("ppl_music_tab_local", PplIcons.Folder, 1),
                    Triple("ppl_music_tab_media", PplIcons.Globe, 2), Triple("ppl_music_tab_game", PplIcons.Gamepad, 3),
                )
                for ((k, ic, i) in tabs) PplChip(s[k], ui.tab == i, { actions.setTab(i) }, icon = ic)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassCard(Modifier.weight(1.35f).fillMaxHeight(), padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (ui.tab) {
                        0 -> RadioTab(ui, actions)
                        1 -> LocalTab(ui, actions)
                        2 -> MediaTab(ui, actions)
                        else -> GameTab(ui, actions)
                    }
                    // 7.3 sorumluluk notu (masaüstü page_music ile aynı): kayıt/yayındaki müziğin telifi kullanıcıya aittir.
                    Spacer(Modifier.height(4.dp))
                    Hint(s["ppl_music_copyright_note"])
                }
            }
            NowCard(ui, actions, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Hint(text: String) {
    val c = LocalPplColors.current
    Text(text, color = c.textMuted, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun RadioTab(ui: MusicUi, actions: MusicActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (v in VIBE_KEYS) PplChip(s["ppl_music_vibe_$v"], ui.vibe == v, { actions.setVibe(v) })
    }
    for (st in ui.stations.filter { it.vibe == ui.vibe }) {
        val cur = st.id == ui.currentStation && ui.now.source == "radio" && ui.now.active
        Row(
            Modifier.fillMaxWidth().clip(PplShapeTokens.Chip)
                .background(if (cur) c.sage.copy(alpha = if (c.dark) 0.22f else 0.18f) else c.glass)
                .border(1.dp, if (cur) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Chip)
                .clickable(role = Role.Button) { if (cur) actions.toggle() else actions.playStation(st.id) }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(if (cur && ui.now.playing) PplIcons.Pause else PplIcons.Play, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
            Text(st.name, Modifier.weight(1f), color = c.text, fontSize = 14.sp, fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (cur) Tag(s["ppl_music_live"])
        }
    }
    Hint(s["ppl_music_radio_note"])
    Text(s["ppl_music_sources"], Modifier.clip(PplShapeTokens.Small).clickable { actions.openApp("sources") }.padding(vertical = 4.dp),
        color = c.sageInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun LocalTab(ui: MusicUi, actions: MusicActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            SectionLabel(s["ppl_music_folder"])
            Text(ui.folderName.ifEmpty { s["ppl_music_no_folder"] }, color = if (ui.folderName.isEmpty()) c.textMuted else c.text,
                fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PplButton(if (ui.folderName.isEmpty()) s["ppl_music_pick_folder"] else s["ppl_music_change_folder"], { actions.pickFolder() },
            icon = PplIcons.Folder, style = PplButtonStyle.Ghost, height = 40.dp, enabled = !ui.scanning)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(PplIcons.Shuffle, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
        Text(s["ppl_music_shuffle"], Modifier.padding(start = 10.dp).weight(1f), color = c.textMuted, fontSize = 14.sp)
        Switch(ui.shuffle, { actions.setShuffle(it) }, colors = SwitchDefaults.colors(checkedTrackColor = c.sage, checkedThumbColor = c.onSage))
    }
    when {
        ui.scanning -> Hint(s["ppl_music_scanning"])
        ui.folderName.isNotEmpty() && ui.files.isEmpty() -> Hint(s["ppl_music_no_files"])
        ui.files.isNotEmpty() -> Hint(s.fmt("ppl_music_found", ui.files.size))
        else -> Hint(s["ppl_music_local_note"])
    }
    ui.files.forEachIndexed { i, name ->
        val cur = i == ui.currentFile && ui.now.source == "local"
        Row(
            Modifier.fillMaxWidth().clip(PplShapeTokens.Small)
                .background(if (cur) c.sage.copy(alpha = if (c.dark) 0.22f else 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                .clickable(role = Role.Button) { if (cur) actions.toggle() else actions.playFile(i) }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(if (cur && ui.now.playing) PplIcons.Pause else PplIcons.Music, null, tint = if (cur) c.sageInk else c.textMuted,
                modifier = Modifier.size(16.dp))
            Text(name, color = c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MediaTab(ui: MusicUi, actions: MusicActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Hint(s["ppl_music_media_intro"])
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Dar ekranda sığsın diye simgesiz kısa adlar
        PplButton("Spotify", { actions.openApp("spotify") }, Modifier.weight(1f), null, PplButtonStyle.Ghost, height = 42.dp)
        PplButton("YT Music", { actions.openApp("ytmusic") }, Modifier.weight(1f), null, PplButtonStyle.Ghost, height = 42.dp)
        PplButton("YouTube", { actions.openApp("youtube") }, Modifier.weight(1f), null, PplButtonStyle.Ghost, height = 42.dp)
    }
    SectionLabel(s["ppl_music_media_control"])
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(PplIcons.SkipPrev, s["ppl_music_prev"]) { actions.mediaKey("prev") }
        RoundButton(PplIcons.Play, s["ppl_music_toggle"], big = true) { actions.mediaKey("toggle") }
        RoundButton(PplIcons.SkipNext, s["ppl_music_next"]) { actions.mediaKey("next") }
        Text(s["ppl_music_media_keys_hint"], color = c.textMuted, fontSize = 12.sp, lineHeight = 16.sp)
    }
    Hint(s["ppl_music_media_why"])
    SpotifyPanel(ui.spotify, actions)
}

@Composable
private fun ChoiceRow(label: String, options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    SectionLabel(label)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((k, text) in options) PplChip(text, value == k, { onPick(k) })
    }
}

@Composable
private fun GameTab(ui: MusicUi, actions: MusicActions) {
    val s = LocalPplStrings.current
    Hint(s["ppl_music_game_intro"])
    ChoiceRow(s["ppl_music_hud"], listOf("toast" to s["ppl_music_hud_toast"], "pinned" to s["ppl_music_hud_pinned"], "off" to s["ppl_music_hud_off"]),
        ui.hud, actions::setHud)
    ChoiceRow(s["ppl_music_corner"], listOf("tr" to s["ppl_music_corner_tr"], "tl" to s["ppl_music_corner_tl"], "br" to s["ppl_music_corner_br"],
        "bl" to s["ppl_music_corner_bl"]), ui.corner, actions::setCorner)
    ChoiceRow(s["ppl_music_game_music"], listOf("duck" to s["ppl_music_gm_duck"], "mute" to s["ppl_music_gm_mute"], "keep" to s["ppl_music_gm_keep"]),
        ui.gameMusic, actions::setGameMusic)
    Hint(s["ppl_music_game_note"])
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, big: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalPplColors.current
    val size = if (big) 52.dp else 42.dp
    Box(
        Modifier.size(size).clip(CircleShape).background(if (big) c.sage else c.glass)
            .then(if (big) Modifier else Modifier.border(1.dp, c.line, CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (big) c.onSage else c.text, modifier = Modifier.size(if (big) 24.dp else 20.dp)) }
}

private fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}

/** "Durum" metni (Çalıyor, Bağlanıyor...). */
@Composable
fun musicStateText(now: MusicNowUi): String {
    val s = LocalPplStrings.current
    return when (now.state) {
        "playing" -> s["ppl_music_state_playing"]
        "loading" -> s["ppl_music_state_loading"]
        "paused" -> s["ppl_music_state_paused"]
        "error" -> s["ppl_music_state_error"]
        else -> s["ppl_music_state_idle"]
    }
}

@Composable
private fun NowCard(ui: MusicUi, actions: MusicActions, modifier: Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    // 7.3: PPL'in kendi müziği kapalıyken Spotify Connect çalıyorsa kart Spotify'ı gösterir ve yönetir.
    val sp = ui.spotify
    val spNow = !ui.now.active && sp.state == "ready" && sp.has
    val n = if (spNow) MusicNowUi(if (sp.playing) "playing" else "paused", "spotify", sp.deviceName, sp.artist, sp.title, sp.positionMs, sp.durationMs)
        else ui.now
    GlassCard(modifier, strong = true, padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(s["ppl_music_now"], Modifier.weight(1f))
            if (spNow) Tag("Spotify")
            else if (n.active) Tag(if (n.source == "local") s["ppl_music_src_local"] else s["ppl_music_src_radio"])
            if (n.active && n.source == "radio") Tag(s["ppl_music_live"], warm = true)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(PplShapeTokens.Chip).background(c.sage.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(if (n.source == "radio") PplIcons.Radio else PplIcons.Music, null, tint = c.sageInk, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(if (n.active) n.title.ifEmpty { n.sourceName } else s["ppl_music_off"], color = c.text, fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                Text(
                    when {
                        !n.active -> s["ppl_music_off_hint"]
                        n.error != null -> n.error
                        spNow -> listOf(n.artist, n.sourceName).filter { it.isNotEmpty() }.joinToString(" · ")
                        n.artist.isNotEmpty() && !n.playing -> n.artist + " · " + musicStateText(n)
                        n.artist.isNotEmpty() -> n.artist
                        n.title.isNotEmpty() && n.title != n.sourceName && !n.playing -> n.sourceName + " · " + musicStateText(n)
                        n.title.isNotEmpty() && n.title != n.sourceName -> n.sourceName
                        else -> musicStateText(n)
                    },
                    color = if (n.error != null) c.terracottaInk else c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (n.active && n.durationMs > 0) Text(clock(n.positionMs) + " / " + clock(n.durationMs), Modifier.padding(top = 6.dp),
            color = c.textMuted, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            if (!spNow) RoundButton(PplIcons.Stop, s["ppl_music_stop"], enabled = n.active) { actions.stop() }
            RoundButton(PplIcons.SkipPrev, s["ppl_music_prev"], enabled = n.active) { if (spNow) actions.spCmd("prev") else actions.prev() }
            RoundButton(if (n.playing || n.state == "loading") PplIcons.Pause else PplIcons.Play, s["ppl_music_toggle"], big = true) {
                if (spNow) actions.spCmd("toggle") else actions.toggle()
            }
            RoundButton(PplIcons.SkipNext, s["ppl_music_next"], enabled = n.active) { if (spNow) actions.spCmd("next") else actions.next() }
        }
        val vol = if (spNow) sp.volume else ui.volume
        if (vol >= 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(PplIcons.Volume, s["ppl_music_volume"], tint = c.textMuted, modifier = Modifier.size(18.dp))
            var drag by remember { mutableStateOf<Float?>(null) }
            Slider(
                value = drag ?: (vol / 100f),
                onValueChange = { if (spNow) drag = it else actions.setVolume((it * 100).toInt()) },
                onValueChangeFinished = { drag?.let { actions.spCmd("volume", (it * 100).toInt()) }; drag = null },
                modifier = Modifier.padding(start = 8.dp).weight(1f),
                colors = SliderDefaults.colors(thumbColor = c.sage, activeTrackColor = c.sage, inactiveTrackColor = c.line),
            )
            Text("${((drag ?: (vol / 100f)) * 100).toInt()}", Modifier.width(30.dp).padding(start = 6.dp), color = c.textMuted, fontSize = 12.sp)
        }
    }
}

/**
 * Ana ekranın üst satırındaki mini çalar (kategori çubuğunun sağında, her zaman görünür): çalan şarkı + duraklat/sonraki;
 * dokununca Müzik ekranı açılır. Müzik kapalıyken tek "Müzik" düğmesi.
 */
@Composable
fun PplMusicMini(now: MusicNowUi, open: () -> Unit, toggle: () -> Unit, next: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(
        modifier.height(40.dp).clip(PplShapeTokens.Chip)
            .background(if (now.active) c.sage.copy(alpha = if (c.dark) 0.22f else 0.18f) else c.glass)
            .border(1.dp, if (now.active) c.sage.copy(alpha = 0.6f) else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.Button, onClick = open).padding(start = 12.dp, end = if (now.active) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(PplIcons.Music, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
        if (!now.active) {
            Text(s["ppl_music_title"], color = c.textMuted, fontSize = 14.sp, maxLines = 1)
            return@Row
        }
        Text(now.title.ifEmpty { now.sourceName }, Modifier.widthIn(max = 150.dp), color = c.text, fontSize = 13.sp,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = s["ppl_music_toggle"], onClick = toggle),
            contentAlignment = Alignment.Center) {
            Icon(if (now.playing || now.state == "loading") PplIcons.Pause else PplIcons.Play, s["ppl_music_toggle"], tint = c.text,
                modifier = Modifier.size(18.dp))
        }
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = s["ppl_music_next"], onClick = next),
            contentAlignment = Alignment.Center) {
            Icon(PplIcons.SkipNext, s["ppl_music_next"], tint = c.text, modifier = Modifier.size(18.dp))
        }
    }
}

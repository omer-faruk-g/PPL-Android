package com.photonpulse.preview

import com.photonpulse.core.music.Music
import com.photonpulse.ui.home.HomeActions
import com.photonpulse.ui.home.HomeUi
import com.photonpulse.ui.home.PplHomeScreen
import com.photonpulse.ui.music.MusicActions
import com.photonpulse.ui.music.MusicNowUi
import com.photonpulse.ui.music.MusicStationUi
import com.photonpulse.ui.music.MusicUi
import com.photonpulse.ui.music.PplMusicScreen
import com.photonpulse.ui.music.SpotifyDeviceUi
import com.photonpulse.ui.music.SpotifyUi
import java.io.File

/** 7.2 Müzik Merkezi önizlemeleri (gerçek telefon boyutu 851x343 dp dahil). */
private object NoMusic : MusicActions {
    override fun back() {}
    override fun setTab(tab: Int) {}
    override fun setVibe(vibe: String) {}
    override fun playStation(id: String) {}
    override fun toggle() {}
    override fun next() {}
    override fun prev() {}
    override fun stop() {}
    override fun setVolume(percent: Int) {}
    override fun pickFolder() {}
    override fun playFile(index: Int) {}
    override fun setShuffle(on: Boolean) {}
}

fun shots72(
    out: File, tr: Map<String, String>, en: Map<String, String>, home: HomeUi, noHome: HomeActions,
    shot: (File, String, Boolean, Map<String, String>, Int, Int, @androidx.compose.runtime.Composable () -> Unit) -> Unit,
) {
    val stations = Music.BUILTIN.map { MusicStationUi(it.id, it.name, it.vibe) }
    val radio = MusicUi(
        now = MusicNowUi("playing", "radio", "Nightride FM", "Gunship", "Tech Noir"),
        vibe = "synthwave", stations = stations, currentStation = "nightride", volume = 65,
    )
    shot(out, "27-muzik-radyo", true, tr, 915, 372) { PplMusicScreen(radio, NoMusic) }
    shot(out, "28-muzik-radyo-telefon", false, tr, 851, 343) { PplMusicScreen(radio, NoMusic) }
    val files = listOf("01 - Sabah Yolu.mp3", "02 - Kuzey Rüzgarı.flac", "03 - Gece Madeni.ogg", "04 - Son Blok.m4a", "05 - Eve Dönüş.mp3")
    val local = MusicUi(
        now = MusicNowUi("playing", "local", "02 - Kuzey Rüzgarı", "", "02 - Kuzey Rüzgarı", 83_000, 214_000),
        tab = 1, stations = stations, folderName = "Music", files = files, currentFile = 1, shuffle = true, volume = 80,
    )
    shot(out, "29-muzik-yerel", true, tr, 851, 343) { PplMusicScreen(local, NoMusic) }
    shot(out, "30-muzik-youtube-spotify", false, tr, 851, 343) { PplMusicScreen(MusicUi(tab = 2, stations = stations), NoMusic) }
    shot(out, "31-muzik-oyun-ici", true, tr, 851, 343) { PplMusicScreen(MusicUi(tab = 3, stations = stations, hud = "pinned"), NoMusic) }
    shot(out, "32-music-english", true, en, 851, 343) { PplMusicScreen(radio.copy(tab = 0), NoMusic) }
    shot(out, "33-ana-ekran-mini-calar", true, tr, 851, 343) { PplHomeScreen(home.copy(music = radio.now), noHome) }
    shot(out, "34-ana-ekran-muzik-kapali", false, tr, 851, 343) { PplHomeScreen(home, noHome) }
    // 7.3 Spotify Connect (YouTube ve Spotify sekmesinin altı; uzun pencere: kaydırmadan bütün bölüm görünsün)
    shot(out, "35-spotify-kurulum", true, tr, 851, 820) { PplMusicScreen(MusicUi(tab = 2, stations = stations), NoMusic) }
    val sp = SpotifyUi(
        state = "ready", clientId = "0123456789abcdef0123456789abcdef", has = true, playing = true, shuffle = true, repeat = "context",
        title = "Midnight City", artist = "M83", album = "Hurry Up, We're Dreaming", deviceName = "OYUN-PC",
        positionMs = 83_000, durationMs = 243_000, volume = 64,
        devices = listOf(SpotifyDeviceUi("pc", "OYUN-PC", "Computer", true, false), SpotifyDeviceUi("tel", "Telefon", "Smartphone", false, false),
            SpotifyDeviceUi("hop", "Salon Hoparlörü", "Speaker", false, false)),
    )
    shot(out, "36-spotify-bagli", false, tr, 851, 820) { PplMusicScreen(MusicUi(tab = 2, stations = stations, spotify = sp), NoMusic) }
    shot(out, "37-spotify-english", true, en, 851, 820) {
        PplMusicScreen(MusicUi(tab = 2, stations = stations, spotify = sp.copy(errorKey = "ppl_sp_err_premium")), NoMusic)
    }
}

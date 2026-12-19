package com.photonpulse.launcher

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.photonpulse.core.music.Music
import com.photonpulse.core.music.MusicLinkProto
import com.photonpulse.core.music.PropsFile
import com.photonpulse.core.music.Station
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.music.MusicActions
import com.photonpulse.ui.music.MusicNowUi
import com.photonpulse.ui.music.MusicStationUi
import com.photonpulse.ui.music.MusicUi
import com.photonpulse.ui.music.PplMusicScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties

/**
 * 7.2 Müzik Merkezi, launcher tarafı: [PplMusicService]'e (ayrı `:music` süreci) MediaController ile bağlanır, ekran
 * durumunu ([MusicUi]) tutar, yerel klasörü tarar (Storage Access Framework: yalnız kullanıcının seçtiği klasör) ve
 * OYNA'da oyun içi kutu için köprü bilgisini oyun klasörüne yazar. Servis yalnız müzik kullanılınca başlar.
 */
class PplMusicController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplMusicController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplMusicController(context.applicationContext).also { instance = it }
        }
    }

    private val scope = PplHomeController.get(app).scope
    private val prefs = app.getSharedPreferences("muzik", Context.MODE_PRIVATE)  // 7.2 Müzik Merkezi ayarları
    private val stations: List<Station> = loadStations()
    private var files: List<Pair<String, Uri>> = emptyList()
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: ((MediaController) -> Unit)? = null

    private val _state = MutableStateFlow(
        MusicUi(
            stations = stations.map { MusicStationUi(it.id, it.name, it.vibe) },
            vibe = prefs.getString("vibe", "lofi").takeIf { it in Music.VIBES } ?: "lofi",
            volume = prefs.getInt("volume", 70),
            shuffle = prefs.getBoolean("shuffle", false),
            hud = prefs.getString("hud", "toast") ?: "toast",
            corner = prefs.getString("corner", "tr") ?: "tr",
            gameMusic = prefs.getString("gameMusic", "duck") ?: "duck",
        ),
    )
    val state: StateFlow<MusicUi> = _state

    init {
        folderUri()?.let { rescan(it) }
        // Servis zaten çalıyorsa (oyundan dönüldü, launcher yeniden doğdu) hemen bağlan: mini çalar doğru görünsün.
        if (PplMusicService.linkFile(app).isFile) connect()
    }

    /** Hazır liste + isteğe bağlı filesDir/ppl/music-stations.json (masaüstündeki biçim). */
    private fun loadStations(): List<Station> {
        val f = File(app.filesDir, "ppl/music-stations.json")
        val extra = if (f.isFile) runCatching { Music.parseStations(f.readText()) }.getOrNull().orEmpty() else emptyList()
        return Music.mergeStations(Music.BUILTIN, extra)
    }

    // ---- Servis bağlantısı ----

    private fun connect(then: ((MediaController) -> Unit)? = null) {
        controller?.let { c -> if (c.isConnected) { then?.invoke(c); return } }
        if (then != null) pending = then
        if (future != null) return
        controller?.release()  // servis kapanmış: yeniden bağlan (servis yeniden başlar)
        controller = null
        val token = SessionToken(app, ComponentName(app, PplMusicService::class.java))
        val f = MediaController.Builder(app, token).setListener(object : MediaController.Listener {
            override fun onDisconnected(controller: MediaController) {
                if (this@PplMusicController.controller === controller) this@PplMusicController.controller = null
                _state.update { it.copy(now = MusicNowUi()) }
            }
        }).buildAsync()
        future = f
        f.addListener({
            future = null
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh()
            })
            if (c.mediaItemCount == 0) c.volume = Music.volumeGain(_state.value.volume)
            else _state.update { it.copy(volume = Music.volumePercent(c.volume)) }
            pending?.invoke(c)
            pending = null
            refresh()
        }, ContextCompat.getMainExecutor(app))
    }

    private fun withController(block: (MediaController) -> Unit) = connect(block)

    /** Ekran durumu (dinleyici olaylarında ve Müzik ekranında saniyede bir). */
    fun refresh() {
        val c = controller ?: return
        val s = PplAndroid.strings(app)
        val item = c.currentMediaItem
        val id = item?.mediaId.orEmpty()
        val radio = id.startsWith("radio:")
        val name = item?.mediaMetadata?.title?.toString().orEmpty()
        val live = c.mediaMetadata.title?.toString().orEmpty().takeIf { it != name }.orEmpty()
        val (artist, title) = when {
            item == null -> "" to ""
            radio && live.isNotEmpty() -> Music.splitArtistTitle(live).let { (a, t) -> (if (a.isEmpty()) name else a) to t }
            radio -> "" to ""
            else -> item.mediaMetadata.artist?.toString().orEmpty() to name
        }
        val err = c.playerError
        val st = when {
            item == null -> "idle"
            err != null -> "error"
            c.isPlaying -> "playing"
            c.playWhenReady && c.playbackState == Player.STATE_BUFFERING -> "loading"
            else -> "paused"
        }
        val dur = if (!radio && c.duration != C.TIME_UNSET) c.duration else 0L
        val now = MusicNowUi(
            state = st, source = if (item == null) "" else if (radio) "radio" else "local", sourceName = name, artist = artist, title = title,
            positionMs = if (dur > 0) c.currentPosition else 0L, durationMs = dur,
            error = if (err == null) null else s[if (radio) "ppl_music_err_stream" else "ppl_music_err_file"],
        )
        _state.update {
            it.copy(
                now = now,
                currentStation = if (radio) id.removePrefix("radio:") else it.currentStation,
                currentFile = if (id.startsWith("local:")) c.currentMediaItemIndex else -1,
            )
        }
    }

    // ---- Eylemler ----

    fun setTab(tab: Int) = _state.update { it.copy(tab = tab) }

    fun setVibe(v: String) {
        prefs.edit().putString("vibe", v).apply()
        _state.update { it.copy(vibe = v) }
    }

    fun playStation(id: String) {
        val st = stations.firstOrNull { it.id == id } ?: return
        val list = Music.byVibe(stations, st.vibe)
        val items = list.map { radioItem(it) }
        prefs.edit().putString("station", id).apply()
        withController { c ->
            c.shuffleModeEnabled = false
            c.setMediaItems(items, list.indexOf(st).coerceAtLeast(0), 0L)
            c.prepare()
            c.play()
        }
    }

    private fun radioItem(st: Station) = MediaItem.Builder()
        .setMediaId("radio:" + st.id)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(st.url)).build())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(st.name).setStation(st.name).setIsPlayable(true).build())
        .build()

    fun playFile(index: Int) {
        if (index !in files.indices) return
        val items = files.mapIndexed { i, (name, uri) ->
            MediaItem.Builder()
                .setMediaId("local:$i")
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(name.substringBeforeLast('.')).setIsPlayable(true).build())
                .build()
        }
        withController { c ->
            c.setMediaItems(items, index, 0L)
            c.shuffleModeEnabled = _state.value.shuffle
            c.prepare()
            c.play()
        }
    }

    fun toggle() = withController { c ->
        when {
            c.mediaItemCount == 0 -> {
                if (_state.value.tab == 1 && files.isNotEmpty()) playFile(0)
                else {
                    val last = prefs.getString("station", null)?.let { id -> stations.firstOrNull { it.id == id } }
                    playStation((last ?: Music.byVibe(stations, _state.value.vibe).firstOrNull() ?: stations.first()).id)
                }
            }
            c.playWhenReady -> c.pause()
            else -> {
                if (c.currentMediaItem?.mediaId?.startsWith("radio:") == true) c.seekToDefaultPosition()  // canlı noktadan
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
        }
    }

    fun next() = controller?.let { it.seekToNextMediaItem(); it.play() }
    fun prev() = controller?.let { it.seekToPreviousMediaItem(); it.play() }

    /** Durdur: liste temizlenir ve bağlantı bırakılır; çalan bir şey kalmadığı için `:music` süreci de kapanır. */
    fun stop() {
        controller?.let { it.stop(); it.clearMediaItems(); it.release() }
        controller = null
        _state.update { it.copy(now = MusicNowUi(), currentFile = -1) }
    }

    fun setVolume(p: Int) {
        val v = p.coerceIn(0, 100)
        prefs.edit().putInt("volume", v).apply()
        _state.update { it.copy(volume = v) }
        controller?.volume = Music.volumeGain(v)
    }

    fun setShuffle(on: Boolean) {
        prefs.edit().putBoolean("shuffle", on).apply()
        _state.update { it.copy(shuffle = on) }
        controller?.let { c -> if (c.currentMediaItem?.mediaId?.startsWith("local:") == true) c.shuffleModeEnabled = on }
    }

    fun setGame(hud: String? = null, corner: String? = null, gameMusic: String? = null) {
        val e = prefs.edit()
        hud?.let { e.putString("hud", it) }
        corner?.let { e.putString("corner", it) }
        gameMusic?.let { e.putString("gameMusic", it) }
        e.apply()
        _state.update { it.copy(hud = hud ?: it.hud, corner = corner ?: it.corner, gameMusic = gameMusic ?: it.gameMusic) }
        val st = _state.value
        runCatching { PropsFile.mergeFile(PplMusicService.settingsFile(app), mapOf("music.gameMusic" to st.gameMusic)) }
    }

    // ---- Yerel klasör (SAF) ----

    private fun folderUri(): Uri? = prefs.getString("folder", null)?.let(Uri::parse)

    fun folderPicked(uri: Uri) {
        runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        // Eski klasörün izni bırakılır (izin sayısı sınırlı)
        folderUri()?.takeIf { it != uri }?.let { old ->
            runCatching { app.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        prefs.edit().putString("folder", uri.toString()).apply()
        rescan(uri)
    }

    private fun rescan(tree: Uri) {
        _state.update { it.copy(scanning = true) }
        scope.launch {
            val (name, list) = withContext(Dispatchers.IO) {
                runCatching { folderName(tree) to scan(tree) }.getOrDefault("" to emptyList())
            }
            files = list
            _state.update { it.copy(scanning = false, folderName = name, files = list.map { f -> f.first }) }
        }
    }

    private fun folderName(tree: Uri): String {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return app.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    }

    /** Seçilen klasör ve 2 düzey alt klasördeki çalınabilir dosyalar (en çok 2000), ada göre sıralı. */
    private fun scan(tree: Uri): List<Pair<String, Uri>> {
        val cr = app.contentResolver
        val out = ArrayList<Pair<String, Uri>>()
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        fun walk(docId: String, depth: Int) {
            if (out.size >= Music.MAX_FILES) return
            val dirs = ArrayList<String>()
            cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId), cols, null, null, null)?.use { cur ->
                while (cur.moveToNext() && out.size < Music.MAX_FILES) {
                    val id = cur.getString(0) ?: continue
                    val name = cur.getString(1) ?: continue
                    if (cur.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < Music.MAX_DEPTH) dirs += id
                    } else if (Music.playableName(name)) out += name to DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
            dirs.forEach { walk(it, depth + 1) }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return out.sortedBy { it.first.lowercase() }
    }

    // ---- YouTube / Spotify ----

    fun openApp(which: String) {
        val (pkg, web) = when (which) {
            "spotify" -> "com.spotify.music" to "https://open.spotify.com/"
            "ytmusic" -> "com.google.android.apps.youtube.music" to "https://music.youtube.com/"
            "youtube" -> "com.google.android.youtube" to "https://www.youtube.com/"
            else -> null to "https://somafm.com/"
        }
        val launch = pkg?.let { app.packageManager.getLaunchIntentForPackage(it) }
        val intent = (launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(web))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(app, PplAndroid.strings(app)["ppl_music_no_app"], Toast.LENGTH_SHORT).show()
        }
    }

    /** Kulaklık tuşu gibi: en son çalan medya oturumuna gider (izin gerekmez). Önce PPL'in kendi müziği duraklatılır. */
    fun mediaKey(key: String) {
        controller?.takeIf { it.playWhenReady }?.pause()
        val code = when (key) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val am = app.getSystemService(AudioManager::class.java) ?: return
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    // ---- Oyun içi kutu ----

    /**
     * OYNA'dan hemen önce (launcher süreci): müzik servisi çalışıyorsa köprü portu ve anahtarı, değilse music.port=0
     * oyun klasöründeki hybridengine/hybridengine.properties'e yazılır (diğer ayarlara dokunulmaz).
     */
    fun writeGameProps(gameDir: File) {
        val props = File(gameDir, "hybridengine/hybridengine.properties")
        val link = readLink()
        if (link == null && !props.isFile) return  // köprü yok, dosya da yok: klasör açmaya gerek yok
        val st = _state.value
        val values = MusicLinkProto.props(link?.first ?: 0, link?.second.orEmpty(), st.hud, st.corner, true, st.gameMusic)
        runCatching { PropsFile.mergeFile(props, values) }
        runCatching { PropsFile.mergeFile(PplMusicService.settingsFile(app), mapOf("music.gameMusic" to st.gameMusic)) }
    }

    /** (port, anahtar): dosya var ve yazan `:music` süreci hâlâ yaşıyorsa. */
    private fun readLink(): Pair<Int, String>? {
        val f = PplMusicService.linkFile(app)
        if (!f.isFile) return null
        val p = Properties()
        runCatching { f.reader().use(p::load) }.getOrElse { return null }
        val port = p.getProperty("port")?.toIntOrNull() ?: return null
        val key = p.getProperty("key").orEmpty()
        val pid = p.getProperty("pid")?.toIntOrNull() ?: return null
        val am = app.getSystemService(ActivityManager::class.java) ?: return null
        val alive = am.runningAppProcesses.orEmpty().any { it.pid == pid && it.processName == app.packageName + ":music" }
        return if (alive && port in 1..65535 && key.length == 32) port to key else null
    }
}

/** Müzik ekranı (NormalNavKey.PplMusic). */
@Composable
fun PplMusicRoute(dark: Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val ctl = remember { PplMusicController.get(context) }
    val ui by ctl.state.collectAsStateWithLifecycle()
    // 7.3 Spotify Connect: yalnız Müzik ekranı açıkken yoklar
    val sp = remember { PplSpotify.get(context) }
    val spUi by sp.ui.collectAsStateWithLifecycle()
    DisposableEffect(sp) {
        sp.start()
        onDispose { sp.stop() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(ctl::folderPicked) }
    // Yerel dosyada konum sayacı
    LaunchedEffect(ui.now.playing, ui.now.durationMs) {
        while (ui.now.playing && ui.now.durationMs > 0) {
            ctl.refresh()
            delay(1000)
        }
    }
    PplRoot(dark) {
        PplBackdrop {
            PplMusicScreen(ui.copy(spotify = spUi), object : MusicActions {
                override fun back() = back()
                override fun setTab(tab: Int) = ctl.setTab(tab)
                override fun setVibe(vibe: String) = ctl.setVibe(vibe)
                override fun playStation(id: String) = ctl.playStation(id)
                override fun toggle() = ctl.toggle()
                override fun next() { ctl.next() }
                override fun prev() { ctl.prev() }
                override fun stop() = ctl.stop()
                override fun setVolume(percent: Int) = ctl.setVolume(percent)
                override fun pickFolder() = picker.launch(null)
                override fun playFile(index: Int) = ctl.playFile(index)
                override fun setShuffle(on: Boolean) = ctl.setShuffle(on)
                override fun setHud(v: String) = ctl.setGame(hud = v)
                override fun setCorner(v: String) = ctl.setGame(corner = v)
                override fun setGameMusic(v: String) = ctl.setGame(gameMusic = v)
                override fun openApp(which: String) = ctl.openApp(which)
                override fun mediaKey(key: String) = ctl.mediaKey(key)
                override fun spSaveClientId(id: String) { sp.saveClientId(id) }
                override fun spLogin() { sp.login() }
                override fun spCancelLogin() = sp.cancelLogin()
                override fun spLogout() { sp.logout() }
                override fun spOpenDashboard() = sp.openDashboard()
                override fun spCopy(text: String) = sp.copy(text)
                override fun spCmd(cmd: String, n: Int, id: String) { sp.command(cmd, n, id) }
            })
        }
    }
}

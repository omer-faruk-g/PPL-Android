package com.photonpulse.launcher

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.photonpulse.core.music.Music
import com.photonpulse.core.music.MusicLinkProto
import com.photonpulse.core.music.MusicLinkServer
import java.io.File
import java.util.Properties

/**
 * 7.2 Müzik Merkezi (masaüstü 7.3 Müzik Merkezi'nin Android karşılığı): radyo ve yerel müzik ExoPlayer ile, kendi
 * `:music` sürecinde çalar.
 *
 * Neden ayrı süreç: oyun öne geçince launcher süreci kendini kapatır (PplGameSleep) ve oyun bitince yeniden doğar; müzik
 * bundan etkilenmez, oyunun belleğine de yük binmez (ExoPlayer + birkaç MB). Kontroller: launcher'daki Müzik ekranı
 * (MediaController, süreçler arası), sistem medya bildirimi / kilit ekranı / kulaklık tuşları (MediaSession) ve
 * HybridEngine'in oyun içi kutusu (masaüstüyle aynı UDP köprüsü, [MusicLinkServer]).
 *
 * Güvenlik: oynatma listesini yalnızca bu uygulama değiştirebilir; adresler https:// (radyo) ya da content:// (kullanıcının
 * seçtiği klasör) olmalı. Köprü yalnızca 127.0.0.1'de, rastgele anahtarla dinler.
 */
@OptIn(UnstableApi::class)
class PplMusicService : MediaSessionService() {
    companion object {
        private const val TAG = "PPL/Muzik"
        /** Köprü bilgisi (port, anahtar, pid): launcher süreci OYNA'da okur ve oyun klasörüne yazar. */
        fun linkFile(ctx: Context) = File(ctx.filesDir, "ppl/music-link.properties")
        /** Oyun içi ayarlar (launcher yazar, servis köprüye HELLO gelince okur). */
        fun settingsFile(ctx: Context) = File(ctx.filesDir, "ppl/music-settings.properties")
    }

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val main = Handler(Looper.getMainLooper())

    // Radyo yeniden bağlanma
    private var retry = 0
    // Art arda okunamayan yerel dosya sayısı: hepsi bozuksa (ya da klasör izni kalktıysa) sonsuz hata döngüsü olmasın.
    private var localFails = 0
    private val retryRun = Runnable { if (::player.isInitialized && player.mediaItemCount > 0) { player.prepare(); player.play() } }

    // Oyun köprüsü (kendi thread'i; soket yalnız orada kullanılır)
    @Volatile private var linkRunning = false
    @Volatile private var npLine = ""
    @Volatile private var gameMusic = "duck"
    private var icyTitle = ""
    private var serial = 0

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ true)  // arama gelince durur
            .setHandleAudioBecomingNoisy(true)  // kulaklık çıkınca durur
            .setWakeMode(C.WAKE_MODE_NETWORK)  // ekran kapalıyken radyo kopmasın
            .build()
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.addListener(listener)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        session = MediaSession.Builder(this, player).setCallback(callback).apply { open?.let(::setSessionActivity) }.build()
        startLink()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Uygulama son kullanılanlardan kaydırılırsa: çalmıyorsa servis de kapanır, çalıyorsa müzik sürer (bildirimden durdurulur).
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        linkRunning = false
        main.removeCallbacksAndMessages(null)
        session?.run { player.release(); release() }
        session = null
        runCatching { linkFile(this).delete() }
        super.onDestroy()
    }

    private val callback = object : MediaSession.Callback {
        /**
         * Süreçler arası gelen öğelerin adresi requestMetadata.mediaUri'dedir (localConfiguration taşınmaz). Yalnızca bu
         * uygulamanın denetleyicisi liste kurabilir; adres https:// ya da content:// olmalı.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            if (controller.packageName != packageName) return Futures.immediateFuture(mutableListOf())
            val out = mediaItems.mapNotNull { m ->
                val uri = m.requestMetadata.mediaUri?.toString() ?: return@mapNotNull null
                if (!Music.allowedMediaUri(uri)) null else m.buildUpon().setUri(uri).build()
            }.toMutableList()
            return Futures.immediateFuture(out)
        }
    }

    private val listener = object : Player.Listener {
        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val e = metadata.get(i)
                if (e is IcyInfo) {
                    val t = e.title?.let { Music.icyTitle("StreamTitle='$it';") }?.takeIf { it.isNotEmpty() }
                        ?: Music.icyTitle(String(e.rawMetadata, Charsets.UTF_8))
                    if (t.isNotEmpty() && t != icyTitle) { icyTitle = t; serial++ }
                }
            }
            updateNp()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            icyTitle = ""
            serial++
            retry = 0
            updateNp()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) { retry = 0; localFails = 0 }
            if (playbackState == Player.STATE_IDLE && player.mediaItemCount == 0 && !player.playWhenReady) stopSelfSoon()
            updateNp()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) = updateNp()

        override fun onPlayerError(error: PlaybackException) {
            val uri = player.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
            Log.w(TAG, "çalma hatası: ${error.errorCodeName}")
            if (uri.startsWith("https://")) {
                // Radyo: 1, 2, 4, 8, 16, 30 sn aralıklarla yeniden bağlan (masaüstüyle aynı)
                main.removeCallbacks(retryRun)
                main.postDelayed(retryRun, Music.reconnectDelayMs(retry++))
            } else if (player.mediaItemCount > 1 && ++localFails < player.mediaItemCount) {
                // Okunamayan yerel dosya: sonrakine geç (liste tümüyle okunamıyorsa durur, kullanıcı yeniden seçer)
                player.seekToNextMediaItem(); player.prepare(); player.play()
            }
        }
    }

    private fun stopSelfSoon() = main.postDelayed({ if (player.mediaItemCount == 0 && !player.playWhenReady) stopSelf() }, 1500)

    // ---- Oyun köprüsü ----

    private fun isRadio() = player.currentMediaItem?.localConfiguration?.uri?.scheme == "https"

    /** Ana thread: köprüye gidecek NP satırını hazırlar (thread onu 2 sn'de bir ya da değişince yollar). */
    private fun updateNp() {
        val item = player.currentMediaItem
        val s = PplAndroid.strings(this)
        val state = when {
            item == null -> "idle"
            player.isPlaying -> "playing"
            player.playWhenReady && player.playbackState == Player.STATE_BUFFERING -> "loading"
            else -> "paused"
        }
        val name = item?.mediaMetadata?.title?.toString().orEmpty()
        val (artist, title) = when {
            item == null -> "" to ""
            isRadio() && icyTitle.isNotEmpty() -> Music.splitArtistTitle(icyTitle).let { (a, t) -> (if (a.isEmpty()) name else a) to t }
            isRadio() -> "" to name
            else -> item.mediaMetadata.artist?.toString().orEmpty() to name
        }
        val source = if (item == null) s["ppl_music_src_radio"] else if (isRadio()) s["ppl_music_src_radio"] else s["ppl_music_src_local"]
        npLine = MusicLinkProto.np(serial, state, source, artist, title, Music.volumePercent(player.volume), gameMusic)
    }

    private fun readSettings() {
        val f = settingsFile(this)
        if (!f.isFile) return
        val p = Properties()
        runCatching { f.reader().use(p::load) }
        gameMusic = p.getProperty("music.gameMusic", "duck").takeIf { it in setOf("duck", "mute", "keep") } ?: "duck"
    }

    private fun startLink() {
        readSettings()
        updateNp()
        linkRunning = true
        Thread({
            val srv = MusicLinkServer()
            try {
                if (!srv.open()) { Log.w(TAG, "müzik köprüsü açılamadı"); return@Thread }
                writeLinkFile(srv)
                var last = ""
                var lastSend = 0L
                while (linkRunning) {
                    for (c in srv.poll(500)) {
                        if (c == "hello") { readSettings(); main.post { updateNp() }; last = "" }
                        else main.post { command(c) }
                    }
                    if (!srv.peerAlive()) continue
                    val line = npLine
                    val now = System.currentTimeMillis()
                    if (line != last || now - lastSend > 2000) {
                        srv.send(line)
                        last = line; lastSend = now
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "müzik köprüsü", t)
            } finally {
                srv.close()
            }
        }, "ppl-muzik-kopru").apply { isDaemon = true }.start()
    }

    private fun writeLinkFile(srv: MusicLinkServer) {
        val f = linkFile(this)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText("port=${srv.port}\nkey=${srv.key}\npid=${Process.myPid()}\n")
        tmp.renameTo(f)
    }

    /** Oyundan gelen kısayollar (Ctrl + oklar / boşluk). */
    private fun command(c: String) {
        if (player.mediaItemCount == 0) return
        when (c) {
            "toggle" -> if (player.playWhenReady) player.pause() else {
                if (isRadio()) player.seekToDefaultPosition()  // radyo: en canlı noktadan devam
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            "next" -> { player.seekToNextMediaItem(); player.play() }
            "prev" -> { player.seekToPreviousMediaItem(); player.play() }
            "volup", "voldown" -> {
                val p = (Music.volumePercent(player.volume) + if (c == "volup") 5 else -5).coerceIn(0, 100)
                player.volume = Music.volumeGain(p)
            }
        }
        updateNp()
    }
}

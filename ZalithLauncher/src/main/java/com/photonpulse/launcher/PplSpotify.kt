package com.photonpulse.launcher

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.widget.Toast
import com.photonpulse.core.engine.Engine
import com.photonpulse.core.music.Spotify
import com.photonpulse.core.music.SpotifyClient
import com.photonpulse.ui.music.SpotifyDeviceUi
import com.photonpulse.ui.music.SpotifyUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 7.3 Spotify Connect, launcher tarafı (UI süreci). İş ppl-core [SpotifyClient]'ta; bu sınıf tek bir arka plan
 * iş parçacığında yoklar (Müzik ekranı açıkken 2 sn'de bir), komutları sıraya koyar ve [SpotifyUi] durumunu yayınlar.
 * Giriş: tarayıcı açılır, Spotify http://127.0.0.1:43819/callback'e döner (bu uygulamanın yerel dinleyicisi).
 * Belirteçler Android Keystore'daki AES-GCM anahtarıyla şifreli: filesDir/ppl/spotify.bin. Client ID: SharedPreferences.
 */
class PplSpotify private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplSpotify? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplSpotify(context.applicationContext).also { instance = it }
        }
    }

    private val prefs = app.getSharedPreferences("spotify.ppl", Context.MODE_PRIVATE)
    private val client = SpotifyClient(KeystoreStore(File(app.filesDir, "ppl/spotify.bin")),
        http = SpotifyClient.UrlHttp("PhotonPulseLauncher/${Engine.VERSION} (Android)"))
    private val exec = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ppl-spotify").apply { isDaemon = true } }
    private val _ui = MutableStateFlow(SpotifyUi())
    val ui: StateFlow<SpotifyUi> = _ui

    @Volatile private var player = Spotify.Player()
    @Volatile private var devices: List<Spotify.Device> = emptyList()
    @Volatile private var login: SpotifyClient.Login? = null
    private var ticker: ScheduledFuture<*>? = null
    private var lastDevices = 0L
    private var errAt = 0L

    init {
        exec.execute {
            client.configure(prefs.getString("clientId", "").orEmpty())
            publish()
        }
    }

    private fun stateName() = when {
        login != null -> "login"
        !Spotify.clientIdOk(client.clientId) -> "noclient"
        !client.linked -> "loggedout"
        else -> "ready"
    }

    private fun publish(fail: SpotifyClient.Fail? = null, clearErr: Boolean = false) {
        val now = System.currentTimeMillis()
        if (fail != null) errAt = now
        _ui.update { u ->
            val p = player
            u.copy(
                state = stateName(), clientId = client.clientId, has = p.has, playing = p.playing, shuffle = p.shuffle, repeat = p.repeat,
                title = p.title, artist = p.artist, album = p.album, deviceName = p.device.name, positionMs = p.progressMs,
                durationMs = p.durationMs, volume = if (p.device.canVolume) p.device.volume else -1,
                devices = devices.map { SpotifyDeviceUi(it.id, it.name, it.type, it.active, it.restricted) },
                errorKey = fail?.key ?: if (clearErr && now - errAt > 8000) null else u.errorKey,
                errorDetail = fail?.detail ?: if (clearErr && now - errAt > 8000) "" else u.errorDetail,
            )
        }
    }

    /** Müzik ekranı görünürken çağrılır; [stop] ile durur (ekran kapalıyken ağ kullanılmaz). */
    @Synchronized fun start() {
        if (ticker != null) return
        ticker = exec.scheduleWithFixedDelay({ tick() }, 0, 2, TimeUnit.SECONDS)
    }

    @Synchronized fun stop() {
        ticker?.cancel(false)
        ticker = null
    }

    private fun tick() {
        if (login != null || !client.linked) return
        val now = System.currentTimeMillis()
        val withDevices = now - lastDevices > 20_000
        val snap = client.poll(withDevices)
        snap.player?.let { player = it }
        snap.devices?.let { devices = it; lastDevices = now }
        publish(snap.fail, clearErr = snap.fail == null)
    }

    fun saveClientId(id: String) = exec.execute {
        prefs.edit().putString("clientId", id).apply()
        client.configure(id)
        player = Spotify.Player(); devices = emptyList()
        publish()
        if (Spotify.clientIdOk(id) && !client.linked) startLogin()
    }

    fun login() = exec.execute { startLogin() }

    /** Arka plan iş parçacığında: dinleyiciyi aç, tarayıcıyı aç, geri dönüşü bekle. */
    private fun startLogin() {
        val l = client.beginLogin() ?: return publish(SpotifyClient.Fail("ppl_sp_err_listen"))
        login = l
        publish()
        open(l.url)
        val fail = client.awaitLogin(l)
        login = null
        lastDevices = 0
        publish(fail)
        if (fail == null) tick()
    }

    fun cancelLogin() { login?.cancel() }

    fun logout() = exec.execute {
        client.logout()
        player = Spotify.Player(); devices = emptyList()
        publish()
    }

    fun command(cmd: String, n: Int = 0, id: String = "") = exec.execute {
        val kind = when (cmd) {
            "toggle" -> Spotify.Kind.TOGGLE
            "next" -> Spotify.Kind.NEXT
            "prev" -> Spotify.Kind.PREV
            "shuffle" -> Spotify.Kind.SHUFFLE
            "repeat" -> Spotify.Kind.REPEAT
            "volume" -> Spotify.Kind.VOLUME
            "seek" -> Spotify.Kind.SEEK
            "transfer" -> Spotify.Kind.TRANSFER
            else -> Spotify.Kind.REFRESH
        }
        if (kind == Spotify.Kind.REFRESH) { lastDevices = 0; return@execute tick() }
        if (!client.linked) return@execute publish(SpotifyClient.Fail("ppl_sp_err_not_linked"))
        val fail = client.command(Spotify.Cmd(kind, n, id), player, devices)
        if (fail != null) publish(fail)
        if (kind == Spotify.Kind.TRANSFER) lastDevices = 0
        Thread.sleep(350)  // Spotify durumu otursun
        tick()
    }

    fun openDashboard() = open(Spotify.DASHBOARD)

    fun copy(text: String) {
        app.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Redirect URI", text))
        Toast.makeText(app, PplAndroid.strings(app)["ppl_sp_copied"], Toast.LENGTH_SHORT).show()
    }

    private fun open(url: String) {
        try {
            app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(app, PplAndroid.strings(app)["ppl_music_no_app"], Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Android Keystore AES-256-GCM (anahtar cihazdan çıkmaz). Dosya: 12 bayt IV + şifreli metin. */
    private class KeystoreStore(private val file: File) : SpotifyClient.Store {
        private val alias = "ppl_spotify_tokens"

        private fun key(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(alias, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
        }

        override fun load(): String? {
            if (!file.isFile) return null
            val b = file.readBytes()
            if (b.size < 13) return null
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
            return String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
        }

        override fun save(text: String) {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val out = c.iv + c.doFinal(text.toByteArray(Charsets.UTF_8))
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(out)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }

        override fun delete() { file.delete() }
    }
}

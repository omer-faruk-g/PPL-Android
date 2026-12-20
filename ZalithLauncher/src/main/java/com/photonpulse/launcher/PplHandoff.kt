package com.photonpulse.launcher

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.handoff.HandoffClient
import com.photonpulse.core.handoff.HandoffOffer
import com.photonpulse.core.handoff.HandoffUrl
import com.photonpulse.core.handoff.WorldZip
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.handoff.HandoffActions
import com.photonpulse.ui.handoff.HandoffUi
import com.photonpulse.ui.handoff.HandoffWorldUi
import com.photonpulse.ui.handoff.PplHandoffScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v7.4 (Android) Dünya Devri: PC'deki PPL'in gösterdiği QR'ı okur ve tek oyunculu dünyayı Wi-Fi üzerinden alır ya da
 * gönderir (protokol ppl-core handoff, masaüstü launcher/src/handoff.cpp). Seçili kategorinin saves klasörü kullanılır.
 * Gelen dünya aynı adla zaten varsa eski kopyası önce ppl/backups altına zip'lenir ve ppl/trash'e taşınır.
 */
class PplHandoffController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplHandoffController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplHandoffController(context.applicationContext).also { instance = it }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(HandoffUi())
    val ui = _ui.asStateFlow()
    private var job: Job? = null
    @Volatile private var cancelled = false
    private var saves: File? = null
    /** Okut düğmesine basıldığında seçilen yön: "" = PC'den al, aksi hâlde gönderilecek dünya klasörü. */
    var pendingSend: String = ""

    private fun home() = File(getGameHome(), "ppl")

    /** Oyun kendi ":game" sürecinde: açıkken dünya dosyaları kilitli/yarım yazılmış olabilir. */
    private fun gameRunning(): Boolean {
        val am = app.getSystemService(android.app.ActivityManager::class.java) ?: return false
        return am.runningAppProcesses.orEmpty().any { it.processName == app.packageName + ":game" }
    }

    /** Seçili kategori: ad, Minecraft sürümü ve saves klasörü (kategori hazır değilse null). */
    fun bind(strings: PplStrings) {
        val ctl = PplHomeController.get(app)
        val st = ctl.state.value
        val cat = st.store.categories.firstOrNull { it.id == st.store.selected }
        val v = ctl.versionOf(cat)
        saves = v?.let { File(it.getGameDir(), "saves") }
        val mc = v?.let { runCatching { it.getVersionInfo()?.minecraftVersion }.getOrNull() } ?: ""
        _ui.update { it.copy(category = cat?.name ?: "-", version = mc.ifEmpty { "?" }) }
        if (!_ui.value.busy && _ui.value.phase != "done" && _ui.value.phase != "error") _ui.update { it.copy(phase = "idle") }
        refreshWorlds()
        if (saves == null) _ui.update { it.copy(phase = "error", message = strings["ppl_home_not_ready"]) }
    }

    private fun refreshWorlds() {
        val dir = saves ?: return _ui.update { it.copy(worlds = emptyList()) }
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                dir.listFiles().orEmpty().filter { it.isDirectory && File(it, "level.dat").isFile }
                    .sortedByDescending { File(it, "level.dat").lastModified() }
                    .map { w ->
                        val size = w.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                        HandoffWorldUi(w.name, Formatter.formatShortFileSize(app, size),
                            DateUtils.getRelativeTimeSpanString(File(w, "level.dat").lastModified()).toString())
                    }
            }
            _ui.update { it.copy(worlds = list) }
        }
    }

    fun setManualOpen(open: Boolean) = _ui.update { it.copy(manualOpen = open) }

    fun cancel() {
        cancelled = true
        job?.cancel()
        _ui.update { it.copy(phase = "idle", done = 0, total = 0) }
    }

    private fun fail(s: PplStrings, msg: String) = _ui.update { it.copy(phase = "error", message = s.fmt("ppl_handoff_failed", msg)) }

    /** QR okundu ya da elle girildi. sendFolder boşsa PC'den al. */
    fun start(s: PplStrings, offer: HandoffOffer?, sendFolder: String, manual: Boolean = false) {
        if (offer == null) return _ui.update { it.copy(phase = "error", message = s[if (manual) "ppl_handoff_bad_manual" else "ppl_handoff_bad_qr"]) }
        val dir = saves ?: return
        // QR'daki mod PC'nin ne beklediğini söyler; elle girişte kullanıcının seçtiği yön geçerlidir.
        if (!manual && sendFolder.isEmpty() && offer.mode == "receive")
            return _ui.update { it.copy(phase = "error", message = s["ppl_handoff_want_send"]) }
        if (!manual && sendFolder.isNotEmpty() && offer.mode == "send")
            return _ui.update { it.copy(phase = "error", message = s["ppl_handoff_want_receive"]) }
        if (gameRunning()) return _ui.update { it.copy(phase = "error", message = s["ppl_handoff_game_running"]) }
        cancelled = false
        val progress: (Long, Long) -> Unit = { d, t -> _ui.update { it.copy(phase = "transferring", done = d, total = t) } }
        job = scope.launch {
            try {
                if (sendFolder.isEmpty()) {
                    _ui.update { it.copy(phase = "connecting", direction = "receive", worldName = offer.name, done = 0, total = 0, message = null) }
                    val info = withContext(Dispatchers.IO) { HandoffClient.info(offer) }
                    if (info.mode != "send") return@launch _ui.update { it.copy(phase = "error", message = s["ppl_handoff_want_send"]) }
                    _ui.update { it.copy(worldName = info.name) }
                    val tmp = File(app.cacheDir, "devir/in.zip")
                    val r = withContext(Dispatchers.IO) {
                        HandoffClient.download(offer, tmp, progress) { cancelled }
                        try {
                            WorldZip.import(tmp, dir, File(home(), "backups"), File(home(), "trash"))
                        } finally {
                            tmp.delete()
                        }
                    }
                    var msg = s.fmt(if (r.backup != null) "ppl_handoff_received_replaced" else "ppl_handoff_received", r.folder)
                    val mine = _ui.value.version
                    if (info.version.isNotEmpty() && mine != "?" && info.version != mine) msg += "\n" + s.fmt("ppl_handoff_version_warn", info.version, mine)
                    _ui.update { it.copy(phase = "done", message = msg) }
                } else {
                    val world = File(dir, sendFolder)
                    if (!HandoffClient.safeFolder(sendFolder) || !File(world, "level.dat").isFile) return@launch fail(s, sendFolder)
                    _ui.update { it.copy(phase = "connecting", direction = "send", worldName = sendFolder, done = 0, total = 0, message = null) }
                    val info = withContext(Dispatchers.IO) { HandoffClient.info(offer) }
                    if (info.mode != "receive") return@launch _ui.update { it.copy(phase = "error", message = s["ppl_handoff_want_receive"]) }
                    val tmp = File(app.cacheDir, "devir/out.zip")
                    val folder = withContext(Dispatchers.IO) {
                        try {
                            WorldZip.zip(world, tmp)
                            HandoffClient.upload(offer, tmp, progress) { cancelled }
                        } finally {
                            tmp.delete()
                        }
                    }
                    var msg = s.fmt("ppl_handoff_sent", folder.ifEmpty { sendFolder })
                    val mine = _ui.value.version
                    if (info.version.isNotEmpty() && mine != "?" && info.version != mine) msg += "\n" + s.fmt("ppl_handoff_version_warn", mine, info.version)
                    _ui.update { it.copy(phase = "done", message = msg) }
                }
            } catch (t: Throwable) {
                if (cancelled) return@launch
                Logger.error(PplAndroid.TAG, "Dunya Devri", t)
                fail(s, t.message ?: t.javaClass.simpleName)
            } finally {
                refreshWorlds()
            }
        }
    }
}

/** Dünya Devri ekranı (NormalNavKey.PplHandoff). */
@Composable
fun PplHandoffRoute(dark: Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val ctl = remember { PplHandoffController.get(context) }
    val ui by ctl.ui.collectAsStateWithLifecycle()
    PplRoot(dark) {
        val s = LocalPplStrings.current
        LaunchedEffect(Unit) { ctl.bind(s) }
        // QR okuyucu (zxing-android-embedded, Apache-2.0): kamera izni kütüphanenin kendi ekranında istenir.
        val scanner = androidx.activity.compose.rememberLauncherForActivityResult(ScanContract()) { r ->
            val text = r?.contents
            if (text == null) ctl.setManualOpen(true)  // vazgeçildi ya da kamera yok: elle giriş açılsın
            else ctl.start(s, HandoffUrl.parse(text.trim()), ctl.pendingSend)
        }
        fun scan(folder: String) {
            ctl.pendingSend = folder
            scanner.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(s["ppl_handoff_scan_prompt"])
                    .setBeepEnabled(false)
            )
        }
        val goBack = back
        PplBackdrop {
            PplHandoffScreen(ui, object : HandoffActions {
                override fun back() = goBack()
                override fun scanReceive() = scan("")
                override fun scanSend(folder: String) = scan(folder)
                override fun manual(folder: String, address: String, code: String) =
                    ctl.start(s, HandoffUrl.manual(if (folder.isEmpty()) "send" else "receive", address, code), folder, manual = true)
                override fun cancel() = ctl.cancel()
                override fun setManualOpen(open: Boolean) = ctl.setManualOpen(open)
            })
        }
    }
}

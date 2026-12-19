package com.photonpulse.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.photonpulse.core.Hashes
import com.photonpulse.core.update.AppUpdate
import com.photonpulse.core.update.UpdateEndpoints
import com.photonpulse.core.update.UpdateHttp
import com.photonpulse.core.update.UpdateState
import com.photonpulse.core.update.UpdateStatus
import com.photonpulse.ui.home.UpdateUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.concurrent.thread

/**
 * v6.5 otomatik güncelleme (mantık: ppl-core AppUpdate). Ana ekran açıldıkça en çok 15 dakikada bir denetler
 * (6.7.1: önce 6 saatti; denetim ilk adımda tek küçük dosya okur, yeni sürüm yoksa orada biter). Başarısız arka plan
 * denetimi bekleme süresini başlatmaz. Hakkında ekranındaki "Güncellemeleri denetle" aralığı yok sayar.
 * Wi-Fi gibi ölçülmeyen ağda yeni sürümü kendiliğinden hazırlar ve indirir; mobil veride indirme için dokunuş bekler.
 * Kurulum Android'in onay ekranıyla yapılır (sessiz kurulum Android'de yok). İndirilen APK'nın paket adı ve imza
 * anahtarı kurulu uygulamayla aynı değilse kurulum önerilmez: farklı anahtarla imzalı derleme üzerine kurulamaz.
 */
object PplUpdater {
    private const val TAG = "PplUpdater"
    private const val INTERVAL_MS = 15 * 60 * 1000L
    private val _ui = MutableStateFlow<UpdateUi?>(null)
    val ui: StateFlow<UpdateUi?> = _ui.asStateFlow()
    private val _note = MutableStateFlow("")
    /** 6.7.1 Hakkında ekranı: "" | "checking" | "latest:<sürüm>" | "available:<sürüm>" | "failed". */
    val note: StateFlow<String> = _note.asStateFlow()
    @Volatile private var running = false
    /** 7.1 launcher uykusu: denetim/indirme sürerken launcher süreci kapanmaz. */
    val busy: Boolean get() = running
    @Volatile private var apk: File? = null
    @Volatile private var dismissedVersion: String? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ppl-update", Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.cacheDir, "ppl-update")
    private fun current(c: Context): Int =
        PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName, 0)).toInt()

    private fun unmetered(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }

    /** Ana ekran her açıldığında çağrılır. [userAsked]: şeritteki "İndir" (mobil veride de indirir, aralığı yok sayar). */
    fun maybeCheck(context: Context, userAsked: Boolean = false) {
        val app = context.applicationContext
        if (running) return
        val p = prefs(app)
        if (!userAsked && System.currentTimeMillis() - p.getLong("lastCheck", 0) < INTERVAL_MS && _ui.value?.state != "ready") {
            // aralık dolmadı: önceden indirilmiş APK varsa şeridi yine göster
            AppUpdate.readyApk(dir(app), current(app))?.let { (v, f) -> ready(app, v.name, f) }
            return
        }
        running = true
        if (userAsked) _note.value = "checking"
        thread(name = "ppl-update", isDaemon = true) {
            try {
                p.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
                val ua = "PhotonPulseLauncher/${current(app)} (Android)"
                val r = AppUpdate.runOnce(
                    UpdateHttp(ua), UpdateEndpoints(), current(app), dir(app),
                    report = { show(it) },
                    allowDownload = { userAsked || unmetered(app) },
                )
                Log.i(TAG, "${r.state} ${r.version?.name} ${r.reason} ${r.detail}")
                _note.value = when (r.state) {
                    UpdateState.LATEST -> "latest:${r.version?.name.orEmpty()}"
                    UpdateState.FAILED -> "failed"
                    else -> "available:${r.version?.name.orEmpty()}"
                }
                // başarısız arka plan denetimi bekleme süresini başlatmasın: bir sonraki açılışta yeniden denenir
                if (r.state == UpdateState.FAILED) p.edit().remove("lastCheck").apply()
                if (r.state == UpdateState.READY && r.apk != null) ready(app, r.version!!.name, r.apk!!)
                else if (r.state == UpdateState.FAILED && !userAsked) _ui.value = null  // arka plan hatası sessiz; sonra yeniden
            } catch (t: Throwable) {
                Log.w(TAG, "update check", t)
                _note.value = "failed"
                p.edit().remove("lastCheck").apply()
            } finally {
                running = false
            }
        }
    }

    private fun show(s: UpdateStatus) {
        val v = s.version?.name ?: return
        if (v == dismissedVersion && s.state != UpdateState.DOWNLOADING) return
        _ui.value = when (s.state) {
            UpdateState.AVAILABLE -> UpdateUi("available", v, sizeMb = if (s.sizeBytes > 0) ((s.sizeBytes + (1 shl 20) - 1) shr 20).toInt() else -1)
            UpdateState.BUILDING -> UpdateUi("building", v, s.percent)
            UpdateState.DOWNLOADING -> UpdateUi("downloading", v, s.percent)
            UpdateState.FAILED -> UpdateUi("failed", v)
            else -> _ui.value
        }
    }

    private fun ready(c: Context, version: String, f: File) {
        apk = f
        if (version == dismissedVersion) return
        _ui.value = UpdateUi(if (sameSigner(c, f)) "ready" else "key", version)
    }

    fun dismiss() {
        dismissedVersion = _ui.value?.version
        _ui.value = null
    }

    /** Şeritteki düğme. */
    fun action(context: Context) {
        val u = _ui.value ?: return
        when (u.state) {
            "available", "failed" -> maybeCheck(context, userAsked = true)
            "ready", "permission" -> install(context)
        }
    }

    private fun install(c: Context) {
        val f = apk ?: return
        val pm = c.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pm.canRequestPackageInstalls()) {
            _ui.value = _ui.value?.copy(state = "permission")
            c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        // Kurulumdan hemen önce parmak izi yeniden denetlenir (önbellek klasörü başka uygulamaya açık değil, yine de).
        val meta = File(f.parentFile, f.name.removeSuffix(".apk") + ".sha256").takeIf { it.isFile }?.readLines()?.firstOrNull()?.trim()
        if (meta == null || Hashes.file(f).sha256 != meta) {
            _ui.value = _ui.value?.copy(state = "failed")
            f.delete()
            return
        }
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.provider", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** İndirilen APK aynı paket ve aynı imza anahtarıyla mı? Belirlenemezse true (Android kurulumda yine denetler). */
    private fun sameSigner(c: Context, f: File): Boolean = try {
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(f.path, flags)
        if (archive == null) true
        else if (archive.packageName != c.packageName) false
        else {
            val a = signers(archive)
            val b = signers(pm.getPackageInfo(c.packageName, flags))
            a.isEmpty() || b.isEmpty() || a == b
        }
    } catch (t: Throwable) {
        Log.w(TAG, "signature check", t)
        true
    }

    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) p.signingInfo?.apkContentsSigners else p.signatures
        return sigs.orEmpty().map { Hashes.sha256(it.toByteArray()) }.toSet()
    }
}

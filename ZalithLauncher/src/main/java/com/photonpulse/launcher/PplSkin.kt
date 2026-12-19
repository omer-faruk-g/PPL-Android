package com.photonpulse.launcher

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.coroutine.Task
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.microsoft.MINECRAFT_SERVICES_URL
import com.movtery.zalithlauncher.game.account.refreshMicrosoft
import com.movtery.zalithlauncher.game.account.wardrobe.SkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.isValid
import com.movtery.zalithlauncher.game.account.wardrobe.validateSkinFile
import com.movtery.zalithlauncher.game.account.yggdrasil.executeWithAuthorization
import com.movtery.zalithlauncher.game.account.yggdrasil.uploadSkin
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.Security
import com.photonpulse.core.skin.SkinPng
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.skin.PplSkinEditorScreen
import com.photonpulse.ui.skin.SkinEditorActions
import com.photonpulse.ui.skin.SkinEditorState
import com.photonpulse.ui.skin.SkinEditorUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v7.0 skin editörü (Android): belge uygulama açık kaldıkça bellekte, çıkarken taslak olarak dosyada durur. Uygula:
 *  - yerel hesap (Şifresiz/Şifreli/Mail/PhotonChat): PNG Zalith'in hesap skin dosyasına yazılır; oyunda Zalith'in yerel
 *    kimlik sunucusu (authlib-injector) bu dosyayı verir. Masaüstü PPL'deki gibi: başka oyuncular sunucuda bu skin'i
 *    görmez (çevrimdışı hesap), sunucuda SkinsRestorer varsa /skin ile paylaşılabilir.
 *  - Microsoft hesabı: Mojang'a resmi yükleme (api.minecraftservices.com/minecraft/profile/skins); herkes görür.
 */
class PplSkinController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplSkinController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplSkinController(context.applicationContext).also { instance = it }
        }
    }

    private val scope = PplHomeController.get(app).scope
    private val dir = File(app.filesDir, "ppl/skins")
    private val draft = File(dir, "taslak.png")
    private val draftSlim = File(dir, "taslak.slim")
    var state: SkinEditorState? = null
        private set
    var busy by mutableStateOf<String?>(null)
    var banner by mutableStateOf<String?>(null)

    /** İlk açılış: taslak varsa o, yoksa etkin hesabın skin'i, o da yoksa şablon. */
    fun open(account: Account?): SkinEditorState {
        state?.let { return it }
        val st = SkinEditorState()
        state = st
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        draft.isFile -> SkinPng.loadSkin(draft.readBytes()).getOrNull()?.let { it.first to draftSlim.isFile }
                        account?.getSkinFile()?.isFile == true -> SkinPng.loadSkin(account.getSkinFile().readBytes()).getOrNull()
                            ?.let { (px, slim) -> px to (slim || account.skinModelType == SkinModelType.ALEX) }
                        else -> null
                    }
                }.getOrNull()
            }
            loaded?.let { (px, slim) -> st.load(px, slim, markDirty = false) }
        }
        return st
    }

    fun saveDraft() {
        val st = state ?: return
        if (!st.dirty) return
        val png = st.png()
        val slim = st.slim
        st.dirty = false
        scope.launch(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                draft.writeBytes(png)
                if (slim) draftSlim.writeText("1") else draftSlim.delete()
            }.onFailure { Logger.warning(PplAndroid.TAG, "Skin taslagi yazilamadi", it) }
        }
    }

    fun import(s: PplStrings, uri: Uri) {
        val st = state ?: return
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = app.contentResolver.openInputStream(uri)!!.use { inp ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            require(out.size() <= SkinPng.MAX_BYTES) { "dosya çok büyük" }
                        }
                        out.toByteArray()
                    }
                    SkinPng.loadSkin(bytes).getOrThrow()
                }
            }
            r.onSuccess { (px, slim) -> st.load(px, slim); banner = s["ppl_skin_imported"] }
                .onFailure { banner = s.fmt("ppl_skin_import_failed", it.message ?: "") }
        }
    }

    fun export(s: PplStrings, uri: Uri, png: ByteArray) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { app.contentResolver.openOutputStream(uri)!!.use { it.write(png) } }.isSuccess }
            banner = if (ok) s["ppl_skin_exported"] else s["ppl_skin_export_failed"]
        }
    }

    fun apply(s: PplStrings, account: Account?, png: ByteArray, slim: Boolean) {
        val a = account ?: run { banner = s["ppl_skin_target_none"]; return }
        val model = if (slim) SkinModelType.ALEX else SkinModelType.STEVE
        val tmp = File(app.cacheDir, "ppl-skin-${a.uniqueUUID}.png")
        when {
            a.isLocalAccount() -> scope.launch {
                busy = s["ppl_skin_applying"]
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        tmp.writeBytes(png)
                        require(validateSkinFile(tmp).isValid()) { "geçersiz skin" }
                        a.getSkinFile().parentFile?.mkdirs()
                        tmp.copyTo(a.getSkinFile(), overwrite = true)
                        a.skinModelType = model
                        AccountsManager.suspendSaveAccount(a)
                        AccountsManager.refreshWardrobe()
                    }.also { tmp.delete() }
                }
                busy = null
                banner = if (ok.isSuccess) s.fmt("ppl_skin_applied_local", a.username) else s.fmt("ppl_skin_apply_failed", ok.exceptionOrNull()?.message ?: "")
            }
            a.isMicrosoftAccount() -> {
                busy = s["ppl_skin_uploading"]
                TaskSystem.submitTask(Task.runTask(dispatcher = Dispatchers.IO, task = { task ->
                    tmp.writeBytes(png)
                    try {
                        executeWithAuthorization(block = {
                            uploadSkin(MINECRAFT_SERVICES_URL, a.accessToken, tmp, model)
                        }, onRefreshRequest = {
                            a.refreshMicrosoft(task)
                            AccountsManager.suspendSaveAccount(a)
                        })
                    } finally {
                        tmp.delete()
                    }
                    runCatching { a.downloadYggdrasil() }  // yerel kopya (hesap kartı) yenilensin
                    AccountsManager.refreshWardrobe()
                    withContext(Dispatchers.Main) { busy = null; banner = s.fmt("ppl_skin_uploaded", a.username) }
                }, onError = { t ->
                    Logger.warning(PplAndroid.TAG, "Skin yuklenemedi", t)
                    withContext(Dispatchers.Main) { busy = null; banner = s.fmt("ppl_skin_upload_failed", Security.redact(t.message ?: t.javaClass.simpleName)) }
                }))
            }
            else -> banner = s["ppl_skin_target_none"]
        }
    }
}

@Composable
fun PplSkinEditorRoute(dark: Boolean, back: () -> Unit) {
    val goBack = back
    val context = LocalContext.current
    val ctl = remember { PplSkinController.get(context) }
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val state = remember { ctl.open(account) }
    DisposableEffect(Unit) { onDispose { ctl.saveDraft() } }
    PplRoot(dark) {
        val s = LocalPplStrings.current
        var pendingExport by remember { mutableStateOf<ByteArray?>(null) }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { ctl.import(s, it) } }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            val png = pendingExport
            pendingExport = null
            if (uri != null && png != null) ctl.export(s, uri, png)
        }
        val a = account
        val kind = when {
            a == null -> null
            a.isMicrosoftAccount() -> "microsoft"
            a.isLocalAccount() -> "local"
            else -> null
        }
        PplBackdrop {
            PplSkinEditorScreen(state, SkinEditorUi(a?.username, kind, ctl.busy, ctl.banner), object : SkinEditorActions {
                override fun back() { ctl.saveDraft(); goBack() }
                override fun importPng() = importer.launch("image/png")
                override fun exportPng(png: ByteArray) {
                    pendingExport = png
                    exporter.launch("${a?.username ?: "ppl"}-skin.png")
                }
                override fun apply(png: ByteArray, slim: Boolean) { ctl.saveDraft(); ctl.apply(s, a, png, slim) }
                override fun dismissBanner() { ctl.banner = null }
            })
        }
    }
}

package com.photonpulse.launcher

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountType
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.utils.logging.Logger
import com.photonpulse.core.account.AccMeta
import com.photonpulse.core.account.AccMetaStore
import com.photonpulse.core.account.AccRules
import com.photonpulse.core.account.AccType
import com.photonpulse.core.account.PhotonChatLink
import com.photonpulse.core.engine.Engine
import com.photonpulse.core.update.UpdateHttp
import com.photonpulse.ui.accounts.AccountRowUi
import com.photonpulse.ui.accounts.AccountsActions
import com.photonpulse.ui.accounts.AccountsUi
import com.photonpulse.ui.accounts.PcUi
import com.photonpulse.ui.accounts.PplAccountsScreen
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplBackdrop
import com.photonpulse.ui.common.PplStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Arrays

/**
 * v7.0 hesap ekranı (masaüstü PPL Hesaplar sayfasının aynısı): Şifresiz, Şifreli, Mail, Microsoft, PhotonChat.
 * Oyun hesabı Zalith'in veritabanındadır (Microsoft dışındakiler yerel hesap); PPL'in ek bilgisi AccMetaStore'da.
 * Şifreli/Mail hesaplarında şifre OYNA'da uygulama açık kaldıkça bir kez sorulur ([needsUnlock], [unlock]).
 */
class PplAccountsController private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: PplAccountsController? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: PplAccountsController(context.applicationContext).also { instance = it }
        }
    }

    private val scope = PplHomeController.get(app).scope
    val meta = AccMetaStore(File(app.filesDir, "ppl/accounts-meta.json"))
    private val pc = PhotonChatLink(UpdateHttp("PhotonPulseLauncher/${Engine.VERSION} (Android)", maxBody = 64 * 1024))
    private var link: PhotonChatLink.Link? = null
    /** Bu uygulama oturumunda şifresi girilmiş hesaplar (Zalith uniqueUUID). */
    private val unlocked = HashSet<String>()

    private val _ui = MutableStateFlow(AccountsUi(msReady = PplMicrosoft.ready()))
    val ui = _ui.asStateFlow()

    fun typeOf(a: Account): AccType = meta[a.uniqueUUID]?.type ?: if (a.isMicrosoftAccount()) AccType.MICROSOFT else AccType.OFFLINE

    fun rows(list: List<Account>, current: Account?, s: PplStrings): List<AccountRowUi> = list.map { a ->
        val m = meta[a.uniqueUUID]
        val t = typeOf(a)
        val detail = when {
            !a.isLocalAccount() && !a.isMicrosoftAccount() -> s["ppl_acc_detail_other"]
            t == AccType.MICROSOFT -> if (a.accessToken.length > 1) s["ppl_acc_detail_ms_ok"] else s["ppl_acc_detail_ms_relogin"]
            t == AccType.MAIL -> m?.email.orEmpty()
            t == AccType.PASSWORD -> s["ppl_acc_detail_password"]
            t == AccType.PHOTONCHAT -> s.fmt("ppl_acc_detail_pc", m?.pcOwnerName?.ifEmpty { m.pcCode } ?: "")
            else -> s["ppl_acc_detail_offline"]
        }
        AccountRowUi(a.uniqueUUID, a.username, t, detail, a.uniqueUUID == current?.uniqueUUID)
    }

    fun clear() = _ui.update { it.copy(error = null, info = null) }

    private fun busy(msg: String?) = _ui.update { it.copy(busy = msg) }
    private fun fail(msg: String) = _ui.update { it.copy(busy = null, error = msg, info = null) }

    /** Yeni yerel hesap (Zalith) + PPL bilgisi. PBKDF2 (100 000 tur) arka planda hesaplanır. */
    private fun create(s: PplStrings, name: String, m: AccMeta, pass: CharArray?) {
        busy(s["ppl_acc_busy_create"])
        scope.launch {
            try {
                val full = withContext(Dispatchers.Default) { if (pass != null) AccRules.withPassword(m, pass) else m }
                val acc = Account(username = name, accountType = AccountType.LOCAL.tag)
                withContext(Dispatchers.IO) {
                    meta.put(acc.uniqueUUID, full)
                    AccountsManager.suspendSaveAccount(acc)  // kaydeder ve etkin hesap yapar
                }
                if (full.locked) unlocked += acc.uniqueUUID  // şifreyi az önce girdi
                _ui.update { it.copy(busy = null, error = null, info = s.fmt("ppl_acc_added", name), pc = PcUi()) }
            } catch (t: Throwable) {
                Logger.warning(PplAndroid.TAG, "Hesap eklenemedi", t)
                fail(s.fmt("ppl_acc_add_failed", t.message ?: t.javaClass.simpleName))
            } finally {
                pass?.let { Arrays.fill(it, '\u0000') }
            }
        }
    }

    fun addLocal(s: PplStrings, type: AccType, name: String, email: String, password: CharArray) {
        val locked = type == AccType.PASSWORD || type == AccType.MAIL
        when {
            !AccRules.validName(name) -> return fail(s["ppl_acc_name_rule"]).also { Arrays.fill(password, '\u0000') }
            type == AccType.MAIL && !AccRules.validEmail(email) -> return fail(s["ppl_acc_email_rule"]).also { Arrays.fill(password, '\u0000') }
            locked && !AccRules.validPassword(password) -> return fail(s["ppl_acc_password_rule"]).also { Arrays.fill(password, '\u0000') }
        }
        if (!locked) Arrays.fill(password, '\u0000')
        create(s, name, AccMeta(type, email = email), if (locked) password else null)
    }

    fun select(id: String) {
        AccountsManager.accountsFlow.value.firstOrNull { it.uniqueUUID == id }?.let { AccountsManager.setCurrentAccount(it) }
    }

    fun delete(s: PplStrings, id: String) {
        val a = AccountsManager.accountsFlow.value.firstOrNull { it.uniqueUUID == id } ?: return
        AccountsManager.deleteAccount(a)
        meta.remove(id)
        unlocked -= id
        _ui.update { it.copy(info = s.fmt("ppl_acc_deleted", a.username), error = null) }
    }

    // ---- PhotonChat ----
    private fun err(s: PplStrings, e: PhotonChatLink.Res.Err) = fail(if (e.detail.isEmpty()) s[e.key] else s[e.key] + " (" + e.detail + ")")

    fun pcRequest(s: PplStrings, address: String) {
        busy(s["ppl_acc_busy_pc"])
        scope.launch {
            val (fip, _) = withContext(Dispatchers.IO) { meta.ensureDevice() }
            when (val r = withContext(Dispatchers.IO) { pc.request(address, fip) }) {
                is PhotonChatLink.Res.Ok -> {
                    link = r.value
                    _ui.update { it.copy(busy = null, error = null, pc = PcUi(1, r.value.ownerName.ifEmpty { r.value.code })) }
                }
                is PhotonChatLink.Res.Err -> err(s, r)
            }
        }
    }

    fun pcVerify(s: PplStrings, code: String) {
        val l = link ?: return pcCancel()
        busy(s["ppl_acc_busy_pc"])
        scope.launch {
            val (fip, dev) = withContext(Dispatchers.IO) { meta.ensureDevice() }
            when (val r = withContext(Dispatchers.IO) { pc.verify(l, fip, dev, code) }) {
                is PhotonChatLink.Res.Ok -> when {
                    r.value.ok -> _ui.update { it.copy(busy = null, error = null, pc = it.pc.copy(step = 2)) }
                    r.value.attempts >= 3 -> { link = null; _ui.update { it.copy(busy = null, error = s["ppl_acc_pc_blocked_now"], pc = PcUi()) } }
                    else -> fail(s.fmt("ppl_acc_pc_wrong", r.value.attempts))
                }
                is PhotonChatLink.Res.Err -> {
                    err(s, r)
                    if (r.key == "ppl_pc_err_expired") { link = null; _ui.update { it.copy(pc = PcUi()) } }
                }
            }
        }
    }

    fun pcCreate(s: PplStrings, name: String) {
        val l = link ?: return pcCancel()
        if (!AccRules.validName(name)) return fail(s["ppl_acc_name_rule"])
        link = null
        create(s, name, AccMeta(AccType.PHOTONCHAT, pcOwner = l.ownerFip, pcOwnerName = l.ownerName, pcServer = l.server, pcCode = l.code), null)
    }

    fun pcCancel() { link = null; _ui.update { it.copy(pc = PcUi(), error = null, busy = null) } }

    // ---- OYNA'da şifre ----
    fun needsUnlock(a: Account?): Boolean = a != null && meta[a.uniqueUUID]?.locked == true && a.uniqueUUID !in unlocked

    /** Şifre doğruysa hesabı bu oturum için açar. Şifre dizisi sıfırlanır. */
    suspend fun unlock(a: Account, pass: CharArray): Boolean = try {
        val m = meta[a.uniqueUUID] ?: return true
        val ok = withContext(Dispatchers.Default) { AccRules.check(m, pass) }
        if (ok) unlocked += a.uniqueUUID
        ok
    } finally {
        Arrays.fill(pass, '\u0000')
    }

    /** Zalith'te silinmiş hesapların PPL kayıtlarını temizler. */
    fun prune(list: List<Account>) {
        if (list.isNotEmpty()) scope.launch(Dispatchers.IO) { meta.retain(list.map { it.uniqueUUID }.toSet()) }
    }
}

/** Microsoft girişi Zalith'in akışıyla yapılır; PPL Azure kimliği derlemeye gömülüyse (6.9) hazırdır. */
object PplMicrosoft {
    fun ready(): Boolean = runCatching { com.movtery.zalithlauncher.BuildKeys.OAUTH_CLIENT_ID.isNotBlank() }.getOrDefault(true)
}

@Composable
fun PplAccountsRoute(dark: Boolean, back: () -> Unit, openMicrosoft: () -> Unit, openAdvanced: () -> Unit, openSkinEditor: () -> Unit) {
    val goBack = back
    val toMicrosoft = openMicrosoft
    val toAdvanced = openAdvanced
    val toSkin = openSkinEditor
    val context = LocalContext.current
    val ctl = remember { PplAccountsController.get(context) }
    PplRoot(dark) {
        val s = LocalPplStrings.current
        val ui by ctl.ui.collectAsStateWithLifecycle()
        val list by AccountsManager.accountsFlow.collectAsStateWithLifecycle()
        val current by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
        LaunchedEffect(list) { ctl.prune(list) }
        PplBackdrop {
            PplAccountsScreen(ui.copy(accounts = ctl.rows(list, current, s)), object : AccountsActions {
                override fun back() { ctl.clear(); goBack() }
                override fun select(id: String) = ctl.select(id)
                override fun delete(id: String) = ctl.delete(s, id)
                override fun addLocal(type: AccType, name: String, email: String, password: CharArray) = ctl.addLocal(s, type, name, email, password)
                override fun microsoft() { ctl.clear(); toMicrosoft() }
                override fun pcRequest(address: String) = ctl.pcRequest(s, address)
                override fun pcVerify(code: String) = ctl.pcVerify(s, code)
                override fun pcCreate(name: String) = ctl.pcCreate(s, name)
                override fun pcCancel() = ctl.pcCancel()
                override fun clearMessages() = ctl.clear()
                override fun openSkinEditor() = toSkin()
                override fun advanced() = toAdvanced()
            })
        }
    }
}

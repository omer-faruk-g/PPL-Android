package com.photonpulse.preview

import com.photonpulse.core.account.AccType
import com.photonpulse.core.skin.SkinDoc
import com.photonpulse.core.skin.SkinPart
import com.photonpulse.core.skin.SkinTemplates
import com.photonpulse.ui.accounts.AccountRowUi
import com.photonpulse.ui.accounts.AccountsActions
import com.photonpulse.ui.accounts.AccountsUi
import com.photonpulse.ui.accounts.PcUi
import com.photonpulse.ui.accounts.PplAccountsScreen
import com.photonpulse.ui.skin.PplSkinEditorScreen
import com.photonpulse.ui.skin.SkinEditorActions
import com.photonpulse.ui.skin.SkinEditorState
import com.photonpulse.ui.skin.SkinEditorUi
import java.io.File

/** v7.0 önizlemeleri: skin editörü ve hesap ekranı. */
private object NoSkin : SkinEditorActions {
    override fun back() {}
    override fun importPng() {}
    override fun exportPng(png: ByteArray) {}
    override fun apply(png: ByteArray, slim: Boolean) {}
}

private object NoAccounts : AccountsActions {
    override fun back() {}
    override fun select(id: String) {}
    override fun delete(id: String) {}
    override fun addLocal(type: AccType, name: String, email: String, password: CharArray) {}
    override fun microsoft() {}
    override fun pcRequest(address: String) {}
    override fun pcVerify(code: String) {}
    override fun pcCreate(name: String) {}
    override fun pcCancel() {}
}

private fun painted(): SkinEditorState {
    val st = SkinEditorState(SkinTemplates.render(SkinTemplates.byKey("photon")))
    // Biraz boya: şapkaya bant, gövdeye yıldız, ayna açıkken kollara şerit
    st.color = 0xFFF2C14E.toInt()
    st.beginStroke()
    for (x in 40..47) st.applyAt(x, 13)
    st.tool = SkinDoc.Tool.PENCIL; st.mirror = true
    for (y in 20..31) st.applyAt(44, y)
    st.mirror = false
    st.color = 0xFFE07A5F.toInt()
    listOf(23 to 23, 24 to 23, 22 to 24, 25 to 24, 23 to 25, 24 to 25).forEach { (x, y) -> st.applyAt(x, y) }
    st.color = 0xFF27C7D9.toInt()
    return st
}

fun shots70(out: File, tr: Map<String, String>, en: Map<String, String>, shot: (File, String, Boolean, Map<String, String>, @androidx.compose.runtime.Composable () -> Unit) -> Unit) {
    val st1 = painted()
    shot(out, "19-skin-editoru-bas", false, tr) {
        PplSkinEditorScreen(st1, SkinEditorUi("PhotonPulse", "local"), NoSkin)
    }
    val st2 = painted().apply { focus = SkinPart.RIGHT_ARM; overlayLayer = false; mirror = true; yaw = -0.7f; paint3d = true; tool = SkinDoc.Tool.FILL }
    shot(out, "20-skin-editoru-kol-gece", true, tr) {
        PplSkinEditorScreen(st2, SkinEditorUi("Ali_MS", "microsoft", banner = String.format(tr.getValue("ppl_skin_uploaded"), "Ali_MS")), NoSkin)
    }
    val st3 = SkinEditorState(SkinTemplates.render(SkinTemplates.byKey("kor"), slim = true), slim = true).apply { focus = null; yaw = 2.6f; pitch = 0.3f }
    shot(out, "21-skin-editor-english-slim", false, en) {
        PplSkinEditorScreen(st3, SkinEditorUi(null, null), NoSkin)
    }
    val rows = listOf(
        AccountRowUi("1", "PhotonPulse", AccType.MAIL, "photon@ornek.com", true),
        AccountRowUi("2", "Ali_MS", AccType.MICROSOFT, tr.getValue("ppl_acc_detail_ms_ok"), false),
        AccountRowUi("3", "GeceKusu", AccType.PHOTONCHAT, String.format(tr.getValue("ppl_acc_detail_pc"), "Ayşe"), false),
        AccountRowUi("4", "Misafir", AccType.OFFLINE, tr.getValue("ppl_acc_detail_offline"), false),
    )
    shot(out, "22-hesaplar-mail", false, tr) { PplAccountsScreen(AccountsUi(rows), NoAccounts, initialType = AccType.MAIL) }
    shot(out, "23-hesaplar-photonchat-dogrulama", true, tr) {
        PplAccountsScreen(AccountsUi(rows, pc = PcUi(1, "Ayşe"), error = String.format(tr.getValue("ppl_acc_pc_wrong"), 1)), NoAccounts, initialType = AccType.PHOTONCHAT)
    }
    shot(out, "24-hesaplar-microsoft", false, tr) { PplAccountsScreen(AccountsUi(rows), NoAccounts, initialType = AccType.MICROSOFT) }
    shot(out, "25-accounts-english", true, en) { PplAccountsScreen(AccountsUi(rows.map { it.copy(detail = it.detail.replace("Çevrimdışı", "Offline").replace("Microsoft oturumu", "Microsoft session").replace("Bağlı", "Linked")) }), NoAccounts) }
}

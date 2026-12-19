package com.photonpulse.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.core.account.AccRules
import com.photonpulse.core.account.AccType
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

/** Hesap listesindeki bir satır. detail: çevrilmiş açıklama (e-posta, "Microsoft oturumu", "Bağlı: Ali"...). */
data class AccountRowUi(val id: String, val name: String, val type: AccType, val detail: String, val active: Boolean)

/** PhotonChat adımı: 0 adres, 1 doğrulama kodu, 2 hesap oluştur. */
data class PcUi(val step: Int = 0, val owner: String = "")

data class AccountsUi(
    val accounts: List<AccountRowUi> = emptyList(),
    val busy: String? = null,
    /** Çevrilmiş hata metni (formun altında). */
    val error: String? = null,
    val info: String? = null,
    val pc: PcUi = PcUi(),
    /** Microsoft girişi bu derlemede açık mı (PPL Azure kimliği gömülü). */
    val msReady: Boolean = true,
)

interface AccountsActions {
    fun back()
    fun select(id: String)
    fun delete(id: String)
    /** Şifresiz / Şifreli / Mail; şifre dizisi kullanıldıktan sonra sıfırlanır. */
    fun addLocal(type: AccType, name: String, email: String, password: CharArray)
    fun microsoft()
    fun pcRequest(address: String)
    fun pcVerify(code: String)
    fun pcCreate(name: String)
    fun pcCancel()
    fun clearMessages() {}
    fun openSkinEditor() {}
    /** Zalith'in gelişmiş hesap ekranı (başka kimlik sunucuları, Microsoft oturumunu yenileme, pelerin). */
    fun advanced() {}
}

private val ORDER = listOf(AccType.OFFLINE, AccType.PASSWORD, AccType.MAIL, AccType.MICROSOFT, AccType.PHOTONCHAT)

fun accTypeIcon(t: AccType) = when (t) {
    AccType.OFFLINE -> PplIcons.User
    AccType.PASSWORD -> PplIcons.Lock
    AccType.MAIL -> PplIcons.Mail
    AccType.MICROSOFT -> PplIcons.Windows
    AccType.PHOTONCHAT -> PplIcons.Chat
}

@Composable
fun PplAccountsScreen(ui: AccountsUi, actions: AccountsActions, modifier: Modifier = Modifier, initialType: AccType = AccType.OFFLINE) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var type by remember { mutableStateOf(initialType) }
    var confirmDelete by remember { mutableStateOf<AccountRowUi?>(null) }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.glass).border(1.dp, c.line, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = s["ppl_back"]) { actions.back() },
                contentAlignment = Alignment.Center,
            ) { Icon(PplIcons.ChevronLeft, s["ppl_back"], tint = c.text, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(s["ppl_acc_title"], color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                Text(s["ppl_acc_subtitle"], color = c.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PplButton(s["ppl_acc_skin_editor"], { actions.openSkinEditor() }, icon = PplIcons.Brush, style = PplButtonStyle.Ghost, height = 40.dp)
            PplButton(s["ppl_acc_advanced"], { actions.advanced() }, icon = PplIcons.Settings, style = PplButtonStyle.Ghost, height = 40.dp)
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassCard(Modifier.weight(0.95f).fillMaxHeight()) {
                SectionLabel(s["ppl_acc_list"])
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ui.accounts.isEmpty()) Text(s["ppl_acc_empty"], color = c.textMuted, fontSize = 14.sp)
                    ui.accounts.forEach { a -> AccountRow(a, ui.busy == null && ui.accounts.size > 1, actions, onDelete = { confirmDelete = a }) }
                }
                ui.info?.let { Text(it, color = c.sageInk, fontSize = 13.sp) }
            }
            GlassCard(Modifier.weight(1.4f).fillMaxHeight()) {
                SectionLabel(s["ppl_acc_add"])
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ORDER.forEach { t ->
                        TypeChip(s["ppl_acc_type_${t.key}"], type == t, Modifier.weight(1f)) { if (type != t) { type = t; actions.clearMessages() } }
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (type) {
                        AccType.MICROSOFT -> MicrosoftForm(ui, actions)
                        AccType.PHOTONCHAT -> PhotonChatForm(ui, actions)
                        else -> LocalForm(type, ui, actions)
                    }
                    ui.error?.let { Text(it, color = c.danger, fontSize = 13.sp) }
                    ui.busy?.let { Text(it, color = c.textMuted, fontSize = 13.sp) }
                }
            }
        }
    }
    confirmDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null }, shape = PplShapeTokens.Card, containerColor = c.dialog,
            title = { Text(s.fmt("ppl_acc_delete_title", a.name), color = c.text) },
            text = { Text(s["ppl_acc_delete_body"], color = c.textMuted) },
            confirmButton = { PplButton(s["ppl_delete_confirm"], { confirmDelete = null; actions.delete(a.id) }, style = PplButtonStyle.Warm, height = 44.dp) },
            dismissButton = { PplButton(s["ppl_cancel"], { confirmDelete = null }, style = PplButtonStyle.Ghost, height = 44.dp) },
        )
    }
}

@Composable
private fun AccountRow(a: AccountRowUi, canDelete: Boolean, actions: AccountsActions, onDelete: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Row(
        Modifier.fillMaxWidth().clip(PplShapeTokens.Button)
            .background(if (a.active) c.sage.copy(alpha = if (c.dark) 0.22f else 0.18f) else c.glass)
            .border(1.dp, if (a.active) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Button)
            .clickable(enabled = !a.active, role = Role.RadioButton) { actions.select(a.id) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(accTypeIcon(a.type), null, tint = if (a.active) c.sageInk else c.textMuted, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(a.name, color = c.text, fontWeight = if (a.active) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp, maxLines = 1)
            Text(a.detail.ifEmpty { s["ppl_acc_type_${a.type.key}"] }, color = c.textMuted, fontSize = 12.sp, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis)
        }
        if (a.active) Icon(PplIcons.Check, s["ppl_acc_active"], tint = c.sageInk, modifier = Modifier.size(20.dp))
        Box(
            Modifier.size(34.dp).clip(CircleShape).clickable(enabled = canDelete, role = Role.Button, onClickLabel = s["ppl_acc_delete"], onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) { Icon(PplIcons.Trash, s["ppl_acc_delete"], tint = if (canDelete) c.textMuted else c.textMuted.copy(alpha = 0.3f), modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text,
                  error: String? = null) {
    val c = LocalPplColors.current
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        shape = PplShapeTokens.Button, isError = error != null, supportingText = error?.let { { Text(it) } },
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk, focusedLabelColor = c.sageInk),
    )
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    val s = LocalPplStrings.current
    Field(name, { v -> onChange(v.filter { !it.isWhitespace() }.take(16)) }, s["ppl_acc_name"],
        error = if (name.isNotEmpty() && !AccRules.validName(name)) s["ppl_acc_name_rule"] else null)
}

@Composable
private fun LocalForm(type: AccType, ui: AccountsUi, actions: AccountsActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var name by remember(type) { mutableStateOf("") }
    var email by remember(type) { mutableStateOf("") }
    var pass by remember(type) { mutableStateOf("") }
    var pass2 by remember(type) { mutableStateOf("") }
    val needPass = type != AccType.OFFLINE
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (type == AccType.MAIL) Box(Modifier.weight(1f)) {
            Field(email, { email = it.trim().take(254) }, s["ppl_acc_email"], keyboard = KeyboardType.Email,
                error = if (email.isNotEmpty() && !AccRules.validEmail(email)) s["ppl_acc_email_rule"] else null)
        }
        Box(Modifier.weight(1f)) { NameField(name) { name = it } }
    }
    if (needPass) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) {
            Field(pass, { pass = it.take(64) }, s["ppl_acc_password"], password = true,
                error = if (pass.isNotEmpty() && pass.length < 6) s["ppl_acc_password_rule"] else null)
        }
        Box(Modifier.weight(1f)) {
            Field(pass2, { pass2 = it.take(64) }, s["ppl_acc_password2"], password = true,
                error = if (pass2.isNotEmpty() && pass2 != pass) s["ppl_acc_password_mismatch"] else null)
        }
    }
    Text(s["ppl_acc_hint_${type.key}"], color = c.textMuted, fontSize = 12.sp)
    val ok = AccRules.validName(name) && (type != AccType.MAIL || AccRules.validEmail(email)) &&
        (!needPass || (pass.length >= 6 && pass == pass2))
    PplButton(s["ppl_acc_add_button"], {
        actions.addLocal(type, name, if (type == AccType.MAIL) email else "", pass.toCharArray())
        name = ""; email = ""; pass = ""; pass2 = ""
    }, icon = PplIcons.Plus, enabled = ok && ui.busy == null, height = 46.dp)
}

@Composable
private fun MicrosoftForm(ui: AccountsUi, actions: AccountsActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Text(if (ui.msReady) s["ppl_acc_ms_body"] else s["ppl_acc_ms_no_id"], color = c.textMuted, fontSize = 13.sp)
    PplButton(s["ppl_acc_ms_button"], { actions.microsoft() }, icon = PplIcons.Windows, enabled = ui.busy == null, height = 46.dp)
}

@Composable
private fun PhotonChatForm(ui: AccountsUi, actions: AccountsActions) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    when (ui.pc.step) {
        0 -> {
            var addr by remember { mutableStateOf("") }
            Text(s["ppl_acc_pc_body"], color = c.textMuted, fontSize = 13.sp)
            Field(addr, { addr = it.trim().take(256) }, s["ppl_acc_pc_address"], keyboard = KeyboardType.Uri)
            PplButton(s["ppl_acc_pc_request"], { actions.pcRequest(addr) }, icon = PplIcons.Chat, enabled = addr.isNotEmpty() && ui.busy == null, height = 46.dp)
        }
        1 -> {
            var code by remember { mutableStateOf("") }
            Text(s.fmt("ppl_acc_pc_sent", ui.pc.owner), color = c.text, fontSize = 14.sp)
            Text(s["ppl_acc_pc_verify_body"], color = c.textMuted, fontSize = 13.sp)
            Field(code, { code = it.trim().take(32) }, s["ppl_acc_pc_code"], keyboard = KeyboardType.Number)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PplButton(s["ppl_acc_pc_verify"], { actions.pcVerify(code) }, icon = PplIcons.Check, enabled = code.isNotEmpty() && ui.busy == null, height = 46.dp)
                PplButton(s["ppl_cancel"], { actions.pcCancel() }, style = PplButtonStyle.Ghost, height = 46.dp)
            }
        }
        else -> {
            var name by remember { mutableStateOf("") }
            Text(s.fmt("ppl_acc_pc_linked", ui.pc.owner), color = c.sageInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(s["ppl_acc_pc_create_body"], color = c.textMuted, fontSize = 13.sp)
            NameField(name) { name = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PplButton(s["ppl_acc_pc_create"], { actions.pcCreate(name) }, icon = PplIcons.Plus, enabled = AccRules.validName(name) && ui.busy == null, height = 46.dp)
                PplButton(s["ppl_cancel"], { actions.pcCancel() }, style = PplButtonStyle.Ghost, height = 46.dp)
            }
        }
    }
}

@Composable
private fun TypeChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPplColors.current
    Box(
        modifier.height(38.dp).clip(PplShapeTokens.Chip)
            .background(if (selected) c.sage.copy(alpha = if (c.dark) 0.28f else 0.24f) else c.glass)
            .border(1.dp, if (selected) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) c.text else c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** OYNA'da şifreli / Mail hesabın şifresi (uygulama açık kaldıkça bir kez sorulur). */
@Composable
fun PplUnlockDialog(name: String, wrong: Boolean, onUnlock: (CharArray) -> Unit, onDismiss: () -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, shape = PplShapeTokens.Card, containerColor = c.dialog,
        title = { Text(s.fmt("ppl_acc_unlock_title", name), color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s["ppl_acc_unlock_body"], color = c.textMuted, fontSize = 13.sp)
                Field(pass, { pass = it.take(64) }, s["ppl_acc_password"], password = true, error = if (wrong) s["ppl_acc_unlock_wrong"] else null)
            }
        },
        confirmButton = { PplButton(s["ppl_acc_unlock_play"], { onUnlock(pass.toCharArray()); pass = "" }, icon = PplIcons.Play, enabled = pass.isNotEmpty(), height = 44.dp) },
        dismissButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

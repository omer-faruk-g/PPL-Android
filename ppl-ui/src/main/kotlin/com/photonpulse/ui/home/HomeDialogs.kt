package com.photonpulse.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplButton
import com.photonpulse.ui.common.PplButtonStyle
import com.photonpulse.ui.common.PplChip
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens

@Composable
fun AddCategoryDialog(onDismiss: () -> Unit, onCreate: (name: String, kind: String) -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("custom") }
    val valid = name.isNotBlank() && name.trim().length <= 32
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PplShapeTokens.Card,
        containerColor = c.dialog,
        title = { Text(s["ppl_add_title"], color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { if (it.length <= 32) name = it }, singleLine = true,
                    label = { Text(s["ppl_add_name"]) }, shape = PplShapeTokens.Button, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk, focusedLabelColor = c.sageInk),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("pvp", "survival", "smp", "custom").forEach { k ->
                        PplChip(s["ppl_kind_$k"], kind == k, { kind = k }, icon = PplIcons.forKind(k))
                    }
                }
                Text(s["ppl_add_hint"], color = c.textMuted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            PplButton(s["ppl_add_create"], { onCreate(name.trim(), kind) }, enabled = valid, icon = PplIcons.Check, height = 44.dp)
        },
        dismissButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

/** v7.8 PPL Röle: davet kodu girişi. Kod biçimi denetlenir, oda varlığı launcher tarafında. */
@Composable
fun JoinFriendDialog(onDismiss: () -> Unit, onJoin: (code: String) -> Unit) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    var text by remember { mutableStateOf("") }
    val code = com.photonpulse.core.relay.RelayCode.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PplShapeTokens.Card,
        containerColor = c.dialog,
        title = { Text(s["ppl_join_title"], color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s["ppl_join_body"], color = c.textMuted, fontSize = 13.sp)
                OutlinedTextField(
                    value = text, onValueChange = { if (it.length <= 40) text = it }, singleLine = true,
                    label = { Text(s["ppl_join_code"]) }, shape = PplShapeTokens.Button, modifier = Modifier.fillMaxWidth(),
                    isError = text.isNotBlank() && code == null,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.sage, cursorColor = c.sageInk, focusedLabelColor = c.sageInk),
                )
                if (text.isNotBlank() && code == null) Text(s["ppl_join_bad_code"], color = c.terracottaInk, fontSize = 12.sp)
                Text(s["ppl_join_same_version"], color = c.textMuted, fontSize = 12.sp)
            }
        },
        confirmButton = { PplButton(s["ppl_join_go"], { code?.let(onJoin) }, enabled = code != null, icon = PplIcons.Play, height = 44.dp) },
        dismissButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit, warm: Boolean = true) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PplShapeTokens.Card,
        containerColor = c.dialog,
        title = { Text(title, color = c.text) },
        text = { Text(body, color = c.textMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) },
        confirmButton = { PplButton(confirm, onConfirm, style = if (warm) PplButtonStyle.Warm else PplButtonStyle.Primary, height = 44.dp) },
        dismissButton = { PplButton(s["ppl_cancel"], onDismiss, style = PplButtonStyle.Ghost, height = 44.dp) },
    )
}

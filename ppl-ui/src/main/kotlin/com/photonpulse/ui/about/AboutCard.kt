package com.photonpulse.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.common.GlassCard
import com.photonpulse.ui.common.LinkRow
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.SectionLabel
import com.photonpulse.ui.icons.PplIcons
import com.photonpulse.ui.theme.LocalPplColors

object PplAboutLinks {
    const val SOURCE = "https://github.com/omer-faruk-g/PPL-Android"
    const val DESKTOP = "https://github.com/omer-faruk-g/Photon-Pulse-Launcher"
    const val ZALITH = "https://github.com/ZalithLauncher/ZalithLauncher2"
    const val POJAV = "https://github.com/PojavLauncherTeam/PojavLauncher"
    const val GPL = "https://www.gnu.org/licenses/gpl-3.0.html"
}

/**
 * Ayarlar > Hakkında: PPL kimliği + GPL-3.0 madde 7 gereği korunan çekirdek altyapı atfı.
 * ZL2'nin kendi telif bildirimleri ve açık kaynak kütüphane listesi bu kartın altında aynen kalır.
 */
@Composable
fun PplAboutCard(
    version: String, commit: String, upstreamCommit: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier,
    updateNote: String = "", onCheckUpdates: (() -> Unit)? = null,
) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    GlassCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(PplIcons.Engine, null, tint = c.sageInk, modifier = Modifier.size(34.dp))
            Column(Modifier.padding(start = 12.dp)) {
                Text("Photon Pulse Launcher", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(listOf(version, commit).filter { it.isNotEmpty() }.joinToString(" · "), color = c.textMuted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        SectionLabel(s["ppl_about_core"])
        Spacer(Modifier.height(6.dp))
        Text(s.fmt("ppl_about_core_body", upstreamCommit.take(7)), color = c.text, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(6.dp))
        Text(s["ppl_unofficial"], color = c.textMuted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        LinkRow(s["ppl_about_source"], { onOpen(PplAboutLinks.SOURCE) })
        LinkRow("Zalith Launcher 2 (GPL-3.0)", { onOpen(PplAboutLinks.ZALITH) })
        LinkRow("PojavLauncher", { onOpen(PplAboutLinks.POJAV) })
        LinkRow(s["ppl_about_license"], { onOpen(PplAboutLinks.GPL) })
        LinkRow(s["ppl_about_desktop"], { onOpen(PplAboutLinks.DESKTOP) })
        if (onCheckUpdates != null) {
            // 6.7.1: elle güncelleme denetimi (aralığı yok sayar) ve son sonucu
            LinkRow(s["ppl_update_check"], onCheckUpdates)
            val note = when {
                updateNote == "checking" -> s["ppl_update_checking"]
                updateNote.startsWith("latest:") -> s.fmt("ppl_update_latest", updateNote.substringAfter(':'))
                updateNote.startsWith("available:") -> s.fmt("ppl_update_available", updateNote.substringAfter(':'))
                updateNote == "failed" -> s["ppl_update_failed"]
                else -> ""
            }
            if (note.isNotEmpty()) Text(note, color = c.textMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** Açılış ekranının altındaki zorunlu ibare (ZL2 ek şartı, GPLv3 7c). */
@Composable
fun PplUnofficialLine(modifier: Modifier = Modifier) {
    val s = LocalPplStrings.current
    val c = LocalPplColors.current
    Text(s["ppl_unofficial"], modifier.fillMaxWidth().padding(8.dp), color = c.textMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
}

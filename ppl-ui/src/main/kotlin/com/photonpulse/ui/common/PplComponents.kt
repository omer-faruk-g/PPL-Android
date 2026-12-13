package com.photonpulse.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplShapeTokens
import com.photonpulse.ui.theme.pplGlass

/** Sıcak arka plan: düz zemin + iki yumuşak renk lekesi (adaçayı sol üstte, terakota sağ altta). */
@Composable
fun PplBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = LocalPplColors.current
    Box(modifier.fillMaxSize().background(c.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.maxDimension * 0.55f
            drawCircle(Brush.radialGradient(listOf(c.blobA, Color.Transparent), Offset(size.width * 0.12f, size.height * 0.1f), r), r,
                Offset(size.width * 0.12f, size.height * 0.1f))
            drawCircle(Brush.radialGradient(listOf(c.blobB, Color.Transparent), Offset(size.width * 0.92f, size.height * 0.95f), r), r,
                Offset(size.width * 0.92f, size.height * 0.95f))
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    padding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalPplColors.current
    Column(modifier.clip(PplShapeTokens.Card).pplGlass(c, strong = strong).padding(padding), content = content)
}

enum class PplButtonStyle { Primary, Warm, Ghost }

@Composable
fun PplButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: PplButtonStyle = PplButtonStyle.Primary,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    val c = LocalPplColors.current
    val bg = when (style) {
        PplButtonStyle.Primary -> c.sage
        PplButtonStyle.Warm -> c.terracotta
        PplButtonStyle.Ghost -> Color.Transparent
    }
    val fg = when (style) {
        PplButtonStyle.Primary -> c.onSage
        PplButtonStyle.Warm -> Color(0xFF2B0E05)
        PplButtonStyle.Ghost -> c.text
    }
    Row(
        modifier
            .heightIn(min = height)
            .clip(PplShapeTokens.Button)
            .background(bg)
            .then(if (style == PplButtonStyle.Ghost) Modifier.border(1.dp, c.line, PplShapeTokens.Button) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PplChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: String? = null,
) {
    val c = LocalPplColors.current
    val bg by animateColorAsState(if (selected) c.sage.copy(alpha = if (c.dark) 0.28f else 0.24f) else c.glass, tween(150))
    Row(
        modifier
            .height(40.dp)
            .clip(PplShapeTokens.Chip)
            .background(bg)
            .border(1.dp, if (selected) c.sage.copy(alpha = 0.7f) else c.line, PplShapeTokens.Chip)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (selected) c.sageInk else c.textMuted, modifier = Modifier.size(18.dp))
        Text(text, color = if (selected) c.text else c.textMuted, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp, maxLines = 1)
        if (badge != null) Tag(badge, warm = true)
    }
}

/** Küçük etiket (Mobil için, Hazır, Güvenli mod...). */
@Composable
fun Tag(text: String, warm: Boolean = false, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    val tint = if (warm) c.terracotta else c.sage
    Text(
        text,
        modifier.clip(PplShapeTokens.Small).background(tint.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 2.dp),
        color = if (warm) c.terracottaInk else c.sageInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    Text(text.uppercase(), modifier, color = c.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
}

@Composable
fun InfoRow(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier, valueColor: Color? = null) {
    val c = LocalPplColors.current
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 10.dp).weight(1f), color = c.textMuted, fontSize = 14.sp, maxLines = 1)
        Text(value, color = valueColor ?: c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PplProgress(fraction: Float?, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    Box(modifier.fillMaxWidth().height(6.dp).clip(PplShapeTokens.Small).background(c.line)) {
        val f = (fraction ?: 0.3f).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth(f).height(6.dp).clip(PplShapeTokens.Small).background(c.sage))
    }
}

@Composable
fun IconTextRow(icon: ImageVector, text: String, modifier: Modifier = Modifier, tint: Color? = null, content: @Composable RowScope.() -> Unit = {}) {
    val c = LocalPplColors.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = tint ?: c.textMuted, modifier = Modifier.size(18.dp))
        Text(text, color = tint ?: c.textMuted, fontSize = 13.sp)
        content()
    }
}

/** Basit tıklanabilir satır (Ayarlar > Hakkında bağlantıları). */
@Composable
fun LinkRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    Row(modifier.fillMaxWidth().clip(PplShapeTokens.Small).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = c.sageInk, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Icon(com.photonpulse.ui.icons.PplIcons.ChevronRight, null, tint = c.sageInk, modifier = Modifier.size(18.dp))
    }
}

/** Metin + ilerleme çubuğu. */
@Composable
fun BusyBlock(b: com.photonpulse.ui.home.BusyUi, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(b.label, color = c.textMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        PplProgress(b.fraction)
    }
}

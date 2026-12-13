package com.photonpulse.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * PPL v5.1 tasarım dili (masaüstü ui_palette.cpp ile aynı belirteçler): Sıcak Gün Işığı #FAF8F5 ve Sakin Gece #181A20,
 * adaçayı yeşili #8BA888 + yumuşak terakota #E07A5F. Açık temada vurgu renkleri metinde kontrast için koyu tonlarıyla
 * (ink) kullanılır; adaçayı ve terakota krem üstünde WCAG AA metin kontrastını tutmaz.
 */
@Immutable
data class PplColors(
    val dark: Boolean,
    val background: Color,
    val glass: Color,
    val glassStrong: Color,
    /** Açılır pencereler: opak (cam altından metin görünmesin). */
    val dialog: Color,
    val line: Color,
    val text: Color,
    val textMuted: Color,
    val sage: Color,
    val sageInk: Color,
    val onSage: Color,
    val terracotta: Color,
    val terracottaInk: Color,
    val danger: Color,
    val blobA: Color,
    val blobB: Color,
)

object PplPalette {
    val Sage = Color(0xFF8BA888)
    val Terracotta = Color(0xFFE07A5F)
    val Daylight = PplColors(
        dark = false,
        background = Color(0xFFFAF8F5),
        glass = Color(0xB8FFFFFF),
        glassStrong = Color(0xE6FFFFFF),
        dialog = Color(0xFFFFFDFB),
        line = Color(0x141F1B16),
        text = Color(0xFF1F2420),
        textMuted = Color(0xFF5E6660),
        sage = Sage,
        sageInk = Color(0xFF4F6B4C),
        onSage = Color(0xFF16201A),
        terracotta = Terracotta,
        terracottaInk = Color(0xFFA9472F),
        danger = Color(0xFFB3261E),
        blobA = Color(0x338BA888),
        blobB = Color(0x29E07A5F),
    )
    val Night = PplColors(
        dark = true,
        background = Color(0xFF181A20),
        glass = Color(0xB323262E),
        glassStrong = Color(0xE623262E),
        dialog = Color(0xFF23262E),
        line = Color(0x14FFFFFF),
        text = Color(0xFFECEAE6),
        textMuted = Color(0xFFA3A8A2),
        sage = Sage,
        sageInk = Color(0xFFA9C4A6),
        onSage = Color(0xFF101510),
        terracotta = Terracotta,
        terracottaInk = Color(0xFFF0A08A),
        danger = Color(0xFFF2B8B5),
        blobA = Color(0x268BA888),
        blobB = Color(0x1FE07A5F),
    )
}

/** Köşe yarıçapları: kart 24 dp, düğme 16 dp, çip 12 dp. */
object PplShapeTokens {
    val Card = RoundedCornerShape(24.dp)
    val Button = RoundedCornerShape(16.dp)
    val Chip = RoundedCornerShape(12.dp)
    val Small = RoundedCornerShape(8.dp)
}

val PplShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Material 3 renk şeması: ZL2'nin kalan ekranları da (ayarlar, sürüm yönetimi, kontrol düzenleyici) PPL renklerini alır.
 * surfaceContainer* tonları [PplContainerTones] ile Android tarafında eklenir (eski Compose sürümlerinde bu alanlar yok).
 */
fun pplColorScheme(dark: Boolean): ColorScheme {
    val c = if (dark) PplPalette.Night else PplPalette.Daylight
    return if (dark) {
        darkColorScheme(
            primary = c.sage, onPrimary = c.onSage, primaryContainer = Color(0xFF34453A), onPrimaryContainer = Color(0xFFD5E5D2),
            secondary = c.terracotta, onSecondary = Color(0xFF2B0E05), secondaryContainer = Color(0xFF5A2E22), onSecondaryContainer = Color(0xFFFFDBD0),
            tertiary = Color(0xFFC9B79C), onTertiary = Color(0xFF2E2615),
            background = c.background, onBackground = c.text, surface = c.background, onSurface = c.text,
            surfaceVariant = Color(0xFF2A2E36), onSurfaceVariant = c.textMuted, outline = Color(0xFF5A6058), outlineVariant = Color(0xFF353A41),
            error = c.danger, onError = Color(0xFF601410), inverseSurface = Color(0xFFECEAE6), inverseOnSurface = Color(0xFF2A2C30),
            inversePrimary = c.sageInk,
        )
    } else {
        lightColorScheme(
            primary = c.sageInk, onPrimary = Color.White, primaryContainer = Color(0xFFDCE8D9), onPrimaryContainer = Color(0xFF1C2B1B),
            secondary = c.terracottaInk, onSecondary = Color.White, secondaryContainer = Color(0xFFFFDBD0), onSecondaryContainer = Color(0xFF3A0B00),
            tertiary = Color(0xFF6B5D45), onTertiary = Color.White,
            background = c.background, onBackground = c.text, surface = c.background, onSurface = c.text,
            surfaceVariant = Color(0xFFEDE8E1), onSurfaceVariant = c.textMuted, outline = Color(0xFF8A8F88), outlineVariant = Color(0xFFD8D3CB),
            error = c.danger, onError = Color.White, inverseSurface = Color(0xFF2E312D), inverseOnSurface = Color(0xFFF2EFEA),
            inversePrimary = c.sage,
        )
    }
}

/** surfaceContainerLowest, Low, (normal), High, Highest. */
object PplContainerTones {
    val Night = listOf(Color(0xFF14161B), Color(0xFF1D2026), Color(0xFF22252C), Color(0xFF282C33), Color(0xFF30343B))
    val Daylight = listOf(Color.White, Color(0xFFF6F3EE), Color(0xFFF1EDE7), Color(0xFFEBE7E0), Color(0xFFE5E0D9))
}

val LocalPplColors = staticCompositionLocalOf { PplPalette.Daylight }

/** PPL ekranlarının kökü: Material şeması + PPL belirteçleri. */
@Composable
fun PplTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPplColors provides if (dark) PplPalette.Night else PplPalette.Daylight) {
        MaterialTheme(colorScheme = pplColorScheme(dark), shapes = PplShapes, content = content)
    }
}

/** Buzlu cam kart: yarı saydam yüzey + 1 dp ince çizgi. Gerçek bulanıklık Android 12+'da arka plan katmanında yapılır. */
fun Modifier.pplGlass(colors: PplColors, shape: Shape = PplShapeTokens.Card, strong: Boolean = false): Modifier =
    this.background(if (strong) colors.glassStrong else colors.glass, shape).border(1.dp, colors.line, shape)

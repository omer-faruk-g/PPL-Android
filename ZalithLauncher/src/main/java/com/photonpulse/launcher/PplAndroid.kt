package com.photonpulse.launcher

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.photonpulse.ui.common.LocalPplStrings
import com.photonpulse.ui.common.PplStrings
import com.photonpulse.ui.theme.LocalPplColors
import com.photonpulse.ui.theme.PplContainerTones
import com.photonpulse.ui.theme.PplPalette
import com.photonpulse.ui.theme.pplColorScheme

/** PPL ↔ Android köprüsü: kaynaklardan metin, tam renk şeması, kök sarmalayıcı. */
object PplAndroid {
    const val TAG = "PPL"

    /** ZL2 teması da bunu kullanır (ui/theme/Theme.kt): tüm ekranlar PPL renkleri. */
    fun colorScheme(dark: Boolean): ColorScheme {
        val t = if (dark) PplContainerTones.Night else PplContainerTones.Daylight
        return pplColorScheme(dark).copy(
            surfaceContainerLowest = t[0], surfaceContainerLow = t[1], surfaceContainer = t[2],
            surfaceContainerHigh = t[3], surfaceContainerHighest = t[4],
        )
    }

    /**
     * `ppl_*` metinleri ada göre çözer (cihaz diline göre values/ ya da values-tr/). getIdentifier kullanıldığı için
     * res/raw/ppl_keep.xml bu kaynakları küçültmeden (shrinkResources) korur.
     */
    @SuppressLint("DiscouragedApi")
    fun strings(context: Context): PplStrings {
        val res = context.resources
        val pkg = context.packageName
        return PplStrings { key ->
            val id = res.getIdentifier(key, "string", pkg)
            if (id == 0) null else res.getString(id)
        }
    }

    fun text(context: Context, t: AndroidStringText): String = when (t) {
        is AndroidStringText.Text -> t.value
        is AndroidStringText.Annotated -> t.value.text
        is AndroidStringText.StringRes -> t.args?.let { context.getString(t.key, *it) } ?: context.getString(t.key)
        is AndroidStringText.Appended -> t.texts.joinToString("") { text(context, it) }
        else -> ""
    }
}

/** PPL ekranlarının kökü: ZL2 teması zaten PPL şemasını verir; burada PPL belirteçleri ve metinler eklenir. */
@Composable
fun PplRoot(dark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val strings = remember(context, locale) { PplAndroid.strings(context) }
    CompositionLocalProvider(
        LocalPplColors provides if (dark) PplPalette.Night else PplPalette.Daylight,
        LocalPplStrings provides strings,
    ) {
        content()
    }
}

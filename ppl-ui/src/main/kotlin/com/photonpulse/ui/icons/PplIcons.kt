package com.photonpulse.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * PPL çizgi ikon seti (emoji yok): 24x24 görünüm, 1.75 çizgi, yuvarlak uçlar. Masaüstü ui_icons.cpp ile aynı biçimler.
 * Renk Icon(tint) ile verilir.
 */
object PplIcons {
    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, false, true, cx + r, cy)
        arcTo(r, r, 0f, false, true, cx - r, cy)
        close()
    }

    val Home = icon("home") {
        moveTo(4f, 11f); lineTo(12f, 4.5f); lineTo(20f, 11f)
        moveTo(6.5f, 9.5f); verticalLineTo(19.5f); horizontalLineTo(17.5f); verticalLineTo(9.5f)
        moveTo(10f, 19.5f); verticalLineTo(14.5f); horizontalLineTo(14f); verticalLineTo(19.5f)
    }
    val Catalog = icon("catalog") {
        moveTo(4.5f, 7.5f); lineTo(12f, 4f); lineTo(19.5f, 7.5f); lineTo(12f, 11f); close()
        moveTo(4.5f, 12f); lineTo(12f, 15.5f); lineTo(19.5f, 12f)
        moveTo(4.5f, 16.5f); lineTo(12f, 20f); lineTo(19.5f, 16.5f)
    }
    val Settings = icon("settings") {
        circle(12f, 12f, 3f)
        moveTo(12f, 3.5f); verticalLineTo(6f); moveTo(12f, 18f); verticalLineTo(20.5f)
        moveTo(3.5f, 12f); horizontalLineTo(6f); moveTo(18f, 12f); horizontalLineTo(20.5f)
        moveTo(6f, 6f); lineTo(7.8f, 7.8f); moveTo(16.2f, 16.2f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(16.2f, 7.8f); moveTo(7.8f, 16.2f); lineTo(6f, 18f)
    }
    val Play = icon("play") { moveTo(8f, 5.5f); lineTo(18.5f, 12f); lineTo(8f, 18.5f); close() }
    val Plus = icon("plus") { moveTo(12f, 5f); verticalLineTo(19f); moveTo(5f, 12f); horizontalLineTo(19f) }
    val Check = icon("check") { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
    val Close = icon("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val ChevronRight = icon("chevron") { moveTo(9.5f, 6f); lineTo(15.5f, 12f); lineTo(9.5f, 18f) }
    val ChevronLeft = icon("chevronLeft") { moveTo(14.5f, 6f); lineTo(8.5f, 12f); lineTo(14.5f, 18f) }

    /** PvP: çapraz iki kılıç. */
    val Sword = icon("pvp") {
        moveTo(5f, 5f); lineTo(14.5f, 14.5f); moveTo(12.5f, 16.5f); lineTo(16.5f, 12.5f); moveTo(15.5f, 15.5f); lineTo(19f, 19f)
        moveTo(19f, 5f); lineTo(9.5f, 14.5f); moveTo(11.5f, 16.5f); lineTo(7.5f, 12.5f); moveTo(8.5f, 15.5f); lineTo(5f, 19f)
    }
    /** Survival: yaprak. */
    val Leaf = icon("survival") {
        moveTo(5f, 19f); curveTo(5f, 10f, 10f, 5f, 19f, 5f); curveTo(19f, 14f, 14f, 19f, 5f, 19f); close()
        moveTo(5f, 19f); lineTo(13f, 11f)
    }
    /** SMP: iki kişi. */
    val Users = icon("smp") {
        circle(9f, 9f, 3f); moveTo(3.5f, 19f); curveTo(3.5f, 15.5f, 6f, 14f, 9f, 14f); curveTo(12f, 14f, 14.5f, 15.5f, 14.5f, 19f)
        moveTo(15.5f, 6.2f); curveTo(17.3f, 6.6f, 18.3f, 8f, 18f, 9.7f); curveTo(17.8f, 11f, 16.9f, 11.8f, 15.8f, 12f)
        moveTo(17f, 14.3f); curveTo(19f, 14.8f, 20.5f, 16.4f, 20.5f, 19f)
    }
    /** Özel kategori: yıldız. */
    val Star = icon("custom") {
        moveTo(12f, 4f); lineTo(14.3f, 9f); lineTo(19.6f, 9.4f); lineTo(15.5f, 12.8f); lineTo(16.8f, 18f)
        lineTo(12f, 15.2f); lineTo(7.2f, 18f); lineTo(8.5f, 12.8f); lineTo(4.4f, 9.4f); lineTo(9.7f, 9f); close()
    }
    /** GPU / donanım: yonga. */
    val Chip = icon("chip") {
        moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(17f); horizontalLineTo(7f); close()
        moveTo(10f, 10f); horizontalLineTo(14f); verticalLineTo(14f); horizontalLineTo(10f); close()
        moveTo(10f, 4f); verticalLineTo(7f); moveTo(14f, 4f); verticalLineTo(7f); moveTo(10f, 17f); verticalLineTo(20f); moveTo(14f, 17f); verticalLineTo(20f)
        moveTo(4f, 10f); horizontalLineTo(7f); moveTo(4f, 14f); horizontalLineTo(7f); moveTo(17f, 10f); horizontalLineTo(20f); moveTo(17f, 14f); horizontalLineTo(20f)
    }
    /** HybridEngine: foton halkası ve şimşek. */
    val Engine = icon("engine") {
        circle(12f, 12f, 8f)
        moveTo(13f, 6.5f); lineTo(9.5f, 12.5f); horizontalLineTo(13f); lineTo(11f, 17.5f)
    }
    val Download = icon("download") {
        moveTo(12f, 4.5f); verticalLineTo(15f); moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
        moveTo(5f, 19.5f); horizontalLineTo(19f)
    }
    val Shield = icon("shield") {
        moveTo(12f, 3.5f); lineTo(19f, 6.5f); verticalLineTo(11.5f); curveTo(19f, 16f, 16f, 19f, 12f, 20.5f)
        curveTo(8f, 19f, 5f, 16f, 5f, 11.5f); verticalLineTo(6.5f); close()
        moveTo(9f, 12f); lineTo(11.2f, 14.2f); lineTo(15.2f, 10f)
    }
    val Info = icon("info") { circle(12f, 12f, 8.5f); moveTo(12f, 11f); verticalLineTo(16.5f); moveTo(12f, 7.6f); lineTo(12f, 7.7f) }
    val Warning = icon("warning") {
        moveTo(12f, 4f); lineTo(20.5f, 19f); horizontalLineTo(3.5f); close()
        moveTo(12f, 10f); verticalLineTo(14f); moveTo(12f, 16.6f); lineTo(12f, 16.7f)
    }
    val Search = icon("search") { circle(10.5f, 10.5f, 5.5f); moveTo(14.6f, 14.6f); lineTo(19.5f, 19.5f) }
    val Sun = icon("sun") {
        circle(12f, 12f, 3.8f)
        moveTo(12f, 3f); verticalLineTo(5f); moveTo(12f, 19f); verticalLineTo(21f); moveTo(3f, 12f); horizontalLineTo(5f); moveTo(19f, 12f); horizontalLineTo(21f)
        moveTo(5.6f, 5.6f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(18.4f, 18.4f); moveTo(18.4f, 5.6f); lineTo(17f, 7f); moveTo(7f, 17f); lineTo(5.6f, 18.4f)
    }
    val Moon = icon("moon") {
        moveTo(19f, 14.5f); curveTo(17.9f, 15f, 16.7f, 15.2f, 15.5f, 15.2f); curveTo(11.4f, 15.2f, 8.8f, 12.5f, 8.8f, 8.5f)
        curveTo(8.8f, 7.2f, 9.1f, 6f, 9.6f, 5f); curveTo(6.3f, 6.1f, 4f, 9.2f, 4f, 12.8f); curveTo(4f, 17.3f, 7.7f, 20.5f, 12f, 20.5f)
        curveTo(15.3f, 20.5f, 18f, 18.4f, 19f, 14.5f); close()
    }
    val User = icon("user") { circle(12f, 8.5f, 3.5f); moveTo(5f, 20f); curveTo(5f, 15.8f, 8f, 13.8f, 12f, 13.8f); curveTo(16f, 13.8f, 19f, 15.8f, 19f, 20f) }
    val Trash = icon("trash") {
        moveTo(5f, 7f); horizontalLineTo(19f); moveTo(9.5f, 7f); verticalLineTo(4.5f); horizontalLineTo(14.5f); verticalLineTo(7f)
        moveTo(7f, 7f); lineTo(8f, 19.5f); horizontalLineTo(16f); lineTo(17f, 7f)
    }
    val Folder = icon("folder") {
        moveTo(4f, 7f); verticalLineTo(18.5f); horizontalLineTo(20f); verticalLineTo(8.5f); horizontalLineTo(12f); lineTo(10.2f, 6f); horizontalLineTo(4f); close()
    }

    fun forKind(kind: String): ImageVector = when (kind) {
        "pvp" -> Sword
        "survival" -> Leaf
        "smp" -> Users
        else -> Star
    }
}

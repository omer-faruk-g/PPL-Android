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

    // v7.0 skin editörü ve hesaplar
    val Pencil = icon("pencil") { moveTo(5f, 19f); lineTo(6f, 15f); lineTo(15.5f, 5.5f); lineTo(18.5f, 8.5f); lineTo(9f, 18f); close(); moveTo(13.5f, 7.5f); lineTo(16.5f, 10.5f) }
    val Eraser = icon("eraser") { moveTo(4.5f, 15f); lineTo(13f, 6.5f); lineTo(19f, 12.5f); lineTo(12.5f, 19f); horizontalLineTo(8.5f); close(); moveTo(8.5f, 11f); lineTo(14.5f, 17f); moveTo(12.5f, 19f); horizontalLineTo(20f) }
    val Bucket = icon("bucket") { moveTo(6f, 10f); lineTo(12f, 4f); lineTo(18.5f, 10.5f); lineTo(12.5f, 16.5f); close(); moveTo(6f, 10f); horizontalLineTo(18.5f); moveTo(19.5f, 14f); curveTo(18.5f, 15.6f, 18f, 16.5f, 18f, 17.2f); curveTo(18f, 18f, 18.7f, 18.7f, 19.5f, 18.7f); curveTo(20.3f, 18.7f, 21f, 18f, 21f, 17.2f); curveTo(21f, 16.5f, 20.5f, 15.6f, 19.5f, 14f) }
    val Picker = icon("picker") { moveTo(4.5f, 19.5f); lineTo(5.5f, 16f); lineTo(13f, 8.5f); lineTo(15.5f, 11f); lineTo(8f, 18.5f); close(); moveTo(12f, 7.5f); lineTo(16.5f, 12f); moveTo(14.5f, 6f); lineTo(16.5f, 4f); curveTo(17.3f, 3.2f, 18.7f, 3.2f, 19.5f, 4f); curveTo(20.3f, 4.8f, 20.3f, 6.2f, 19.5f, 7f); lineTo(17.5f, 9f) }
    val Undo = icon("undo") { moveTo(9f, 6f); lineTo(4.5f, 10.5f); lineTo(9f, 15f); moveTo(4.5f, 10.5f); horizontalLineTo(14f); curveTo(17f, 10.5f, 19.5f, 13f, 19.5f, 16f); verticalLineTo(18.5f) }
    val Redo = icon("redo") { moveTo(15f, 6f); lineTo(19.5f, 10.5f); lineTo(15f, 15f); moveTo(19.5f, 10.5f); horizontalLineTo(10f); curveTo(7f, 10.5f, 4.5f, 13f, 4.5f, 16f); verticalLineTo(18.5f) }
    val Mirror = icon("mirror") { moveTo(12f, 3.5f); verticalLineTo(20.5f); moveTo(9f, 7f); lineTo(4f, 17f); horizontalLineTo(9f); close(); moveTo(15f, 7f); lineTo(20f, 17f); horizontalLineTo(15f); close() }
    val Rotate = icon("rotate") { moveTo(19f, 12f); curveTo(19f, 15.9f, 15.9f, 19f, 12f, 19f); curveTo(8.1f, 19f, 5f, 15.9f, 5f, 12f); curveTo(5f, 8.1f, 8.1f, 5f, 12f, 5f); curveTo(14.2f, 5f, 16.1f, 6f, 17.4f, 7.5f); moveTo(17.5f, 3.5f); verticalLineTo(7.5f); horizontalLineTo(13.5f) }
    val Layers = icon("layers") { moveTo(12f, 4f); lineTo(20f, 8.5f); lineTo(12f, 13f); lineTo(4f, 8.5f); close(); moveTo(4f, 12.5f); lineTo(12f, 17f); lineTo(20f, 12.5f) }
    val Upload = icon("upload") { moveTo(12f, 16f); verticalLineTo(4.5f); moveTo(7.5f, 9f); lineTo(12f, 4.5f); lineTo(16.5f, 9f); moveTo(5f, 15.5f); verticalLineTo(19.5f); horizontalLineTo(19f); verticalLineTo(15.5f) }
    val Save = icon("save") { moveTo(5f, 4.5f); horizontalLineTo(16f); lineTo(19.5f, 8f); verticalLineTo(19.5f); horizontalLineTo(5f); close(); moveTo(8f, 4.5f); verticalLineTo(9f); horizontalLineTo(15f); verticalLineTo(4.5f); moveTo(8f, 19.5f); verticalLineTo(14f); horizontalLineTo(16f); verticalLineTo(19.5f) }
    val Brush = icon("brush") { moveTo(14f, 4.5f); lineTo(19.5f, 10f); lineTo(12f, 15f); lineTo(9f, 12f); close(); moveTo(9f, 12f); curveTo(6.5f, 12f, 5f, 14f, 5f, 16f); curveTo(5f, 18f, 4.5f, 19f, 3.5f, 19.5f); curveTo(7f, 20f, 12f, 19f, 12f, 15f) }
    val Mail = icon("mail") { moveTo(4f, 6.5f); horizontalLineTo(20f); verticalLineTo(17.5f); horizontalLineTo(4f); close(); moveTo(4.5f, 7f); lineTo(12f, 13f); lineTo(19.5f, 7f) }
    val Lock = icon("lock") { moveTo(6f, 11f); horizontalLineTo(18f); verticalLineTo(19.5f); horizontalLineTo(6f); close(); moveTo(8.5f, 11f); verticalLineTo(8f); curveTo(8.5f, 6f, 10f, 4.5f, 12f, 4.5f); curveTo(14f, 4.5f, 15.5f, 6f, 15.5f, 8f); verticalLineTo(11f); moveTo(12f, 14.5f); verticalLineTo(16f) }
    val Chat = icon("chat") { moveTo(4.5f, 6f); horizontalLineTo(19.5f); verticalLineTo(16f); horizontalLineTo(10f); lineTo(6f, 19.5f); verticalLineTo(16f); horizontalLineTo(4.5f); close(); moveTo(8.5f, 11f); lineTo(8.5f, 11.1f); moveTo(12f, 11f); lineTo(12f, 11.1f); moveTo(15.5f, 11f); lineTo(15.5f, 11.1f) }
    val Windows = icon("ms") { moveTo(4.5f, 4.5f); horizontalLineTo(11f); verticalLineTo(11f); horizontalLineTo(4.5f); close(); moveTo(13f, 4.5f); horizontalLineTo(19.5f); verticalLineTo(11f); horizontalLineTo(13f); close(); moveTo(4.5f, 13f); horizontalLineTo(11f); verticalLineTo(19.5f); horizontalLineTo(4.5f); close(); moveTo(13f, 13f); horizontalLineTo(19.5f); verticalLineTo(19.5f); horizontalLineTo(13f); close() }

    // 7.2 Müzik Merkezi (masaüstü Icon::Music ve oynatıcı düğmeleriyle aynı biçimler)
    val Music = icon("music") { moveTo(9f, 17.5f); verticalLineTo(6f); lineTo(19f, 4f); verticalLineTo(15.5f); circle(6.8f, 17.5f, 2.2f); circle(16.8f, 15.5f, 2.2f); moveTo(9f, 9.5f); lineTo(19f, 7.5f) }
    val Pause = icon("pause") { moveTo(9f, 6f); verticalLineTo(18f); moveTo(15f, 6f); verticalLineTo(18f) }
    val SkipNext = icon("next") { moveTo(6.5f, 6.5f); lineTo(14.5f, 12f); lineTo(6.5f, 17.5f); close(); moveTo(17.5f, 6f); verticalLineTo(18f) }
    val SkipPrev = icon("prev") { moveTo(17.5f, 6.5f); lineTo(9.5f, 12f); lineTo(17.5f, 17.5f); close(); moveTo(6.5f, 6f); verticalLineTo(18f) }
    val Stop = icon("stop") { moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(17f); horizontalLineTo(7f); close() }
    val Volume = icon("volume") { moveTo(4.5f, 9.5f); horizontalLineTo(8f); lineTo(12.5f, 5.5f); verticalLineTo(18.5f); lineTo(8f, 14.5f); horizontalLineTo(4.5f); close(); moveTo(15.5f, 9f); curveTo(16.5f, 10f, 16.5f, 14f, 15.5f, 15f); moveTo(18f, 6.5f); curveTo(20.5f, 9f, 20.5f, 15f, 18f, 17.5f) }
    val Radio = icon("radio") { moveTo(4.5f, 9f); horizontalLineTo(19.5f); verticalLineTo(19f); horizontalLineTo(4.5f); close(); moveTo(7f, 9f); lineTo(16f, 4.5f); circle(15.5f, 14f, 2.5f); moveTo(7.5f, 12.5f); horizontalLineTo(10.5f); moveTo(7.5f, 15.5f); horizontalLineTo(10.5f) }
    val Shuffle = icon("shuffle") { moveTo(4.5f, 7.5f); horizontalLineTo(8f); curveTo(12f, 7.5f, 12f, 16.5f, 16f, 16.5f); horizontalLineTo(19.5f); moveTo(4.5f, 16.5f); horizontalLineTo(8f); curveTo(9.5f, 16.5f, 10.5f, 15.2f, 11.2f, 13.6f); moveTo(12.8f, 10.4f); curveTo(13.5f, 8.8f, 14.5f, 7.5f, 16f, 7.5f); horizontalLineTo(19.5f); moveTo(17f, 5f); lineTo(19.5f, 7.5f); lineTo(17f, 10f); moveTo(17f, 14f); lineTo(19.5f, 16.5f); lineTo(17f, 19f) }
    val Repeat = icon("repeat") { moveTo(4.5f, 12.5f); verticalLineTo(9.5f); curveTo(4.5f, 8.4f, 5.4f, 7.5f, 6.5f, 7.5f); horizontalLineTo(19f); moveTo(16.5f, 5f); lineTo(19f, 7.5f); lineTo(16.5f, 10f); moveTo(19.5f, 11.5f); verticalLineTo(14.5f); curveTo(19.5f, 15.6f, 18.6f, 16.5f, 17.5f, 16.5f); horizontalLineTo(5f); moveTo(7.5f, 14f); lineTo(5f, 16.5f); lineTo(7.5f, 19f) }
    val Globe = icon("globe") { circle(12f, 12f, 8f); moveTo(4f, 12f); horizontalLineTo(20f); moveTo(12f, 4f); curveTo(9.5f, 6.5f, 9.5f, 17.5f, 12f, 20f); moveTo(12f, 4f); curveTo(14.5f, 6.5f, 14.5f, 17.5f, 12f, 20f) }
    val Gamepad = icon("gamepad") { moveTo(7f, 8f); horizontalLineTo(17f); curveTo(19.5f, 8f, 21f, 11f, 21f, 14.5f); curveTo(21f, 17f, 19f, 17.5f, 17.5f, 16f); lineTo(16f, 14.5f); horizontalLineTo(8f); lineTo(6.5f, 16f); curveTo(5f, 17.5f, 3f, 17f, 3f, 14.5f); curveTo(3f, 11f, 4.5f, 8f, 7f, 8f); close(); moveTo(7.5f, 10f); verticalLineTo(13f); moveTo(6f, 11.5f); horizontalLineTo(9f); moveTo(15.5f, 11f); lineTo(15.5f, 11.1f); moveTo(17.5f, 12.5f); lineTo(17.5f, 12.6f) }

    fun forKind(kind: String): ImageVector = when (kind) {
        "pvp" -> Sword
        "survival" -> Leaf
        "smp" -> Users
        else -> Star
    }
}

package com.photonpulse.ui.skin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.photonpulse.core.skin.SkinFace
import com.photonpulse.core.skin.SkinLayout
import com.photonpulse.core.skin.SkinModel3D
import com.photonpulse.core.skin.SkinPart
import com.photonpulse.ui.theme.LocalPplColors
import kotlin.math.floor
import kotlin.math.min

/** Saydamlık için iki tonlu dama zemini rengi. */
private fun checker(x: Int, y: Int, dark: Boolean): Color =
    if ((x + y) % 2 == 0) (if (dark) Color(0xFF2C2F36) else Color(0xFFE9E6E1)) else (if (dark) Color(0xFF353841) else Color(0xFFF6F4F0))

/**
 * 2B doku tuvali: seçili bölgenin (tüm doku ya da bir parçanın açılımı) pikselleri büyük karelerle. Dokun/sürükle:
 * araç uygulanır (her dokunuş tek geri al adımı). Oyunun okumadığı pikseller soluk taranır, yüz sınırları çizilir.
 */
@Composable
fun SkinTextureCanvas(state: SkinEditorState, modifier: Modifier = Modifier) {
    val c = LocalPplColors.current
    val rev = state.rev
    val region = state.region()
    Canvas(
        modifier.pointerInput(region, state.tool, state.mirror) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun cell(o: Offset): Pair<Int, Int>? {
                    val s = min(size.width / region.w.toFloat(), size.height / region.h.toFloat())
                    val ox = (size.width - s * region.w) / 2f
                    val oy = (size.height - s * region.h) / 2f
                    val x = floor((o.x - ox) / s).toInt(); val y = floor((o.y - oy) / s).toInt()
                    return if (x in 0 until region.w && y in 0 until region.h) (region.x + x) to (region.y + y) else null
                }
                state.beginStroke()
                var last: Pair<Int, Int>? = null
                cell(down.position)?.let { state.applyAt(it.first, it.second); last = it }
                down.consume()
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull() ?: break
                    if (!ch.pressed) break
                    val p = cell(ch.position)
                    if (p != null && p != last) { state.applyAt(p.first, p.second); last = p }
                    if (ch.positionChange() != Offset.Zero) ch.consume()
                }
            }
        }
    ) {
        @Suppress("UNUSED_VARIABLE") val r0 = rev  // durum değişince yeniden çiz
        val s = min(size.width / region.w, size.height / region.h)
        val ox = (size.width - s * region.w) / 2f
        val oy = (size.height - s * region.h) / 2f
        val slim = state.slim
        for (j in 0 until region.h) for (i in 0 until region.w) {
            val tx = region.x + i; val ty = region.y + j
            val tl = Offset(ox + i * s, oy + j * s)
            val used = SkinLayout.used(tx, ty, slim)
            if (!used) {
                drawRect(c.line.copy(alpha = 0.05f), tl, Size(s, s))
                continue
            }
            val px = state.doc[tx, ty]
            val a = px ushr 24
            if (a < 255) drawRect(checker(tx, ty, c.dark), tl, Size(s, s))
            if (a > 0) drawRect(Color(px), tl, Size(s + 0.5f, s + 0.5f))
        }
        if (s >= 7f) {
            val grid = c.text.copy(alpha = 0.08f)
            for (i in 0..region.w) drawLine(grid, Offset(ox + i * s, oy), Offset(ox + i * s, oy + region.h * s), 1f)
            for (j in 0..region.h) drawLine(grid, Offset(ox, oy + j * s), Offset(ox + region.w * s, oy + j * s), 1f)
        }
        // Yüz sınırları (yalnız gösterilen bölgedeki kutular)
        val edge = c.sage.copy(alpha = 0.8f)
        for (b in SkinLayout.of(slim)) for (f in SkinFace.entries) {
            val r = b.face(f)
            if (r.x < region.x || r.y < region.y || r.x + r.w > region.x + region.w || r.y + r.h > region.y + region.h) continue
            drawRect(edge, Offset(ox + (r.x - region.x) * s, oy + (r.y - region.y) * s), Size(r.w * s, r.h * s), style = Stroke(1.5f))
        }
    }
}

/** 3B önizleme: sürükleyince döner; [SkinEditorState.paint3d] açıkken sürükleme doğrudan modelin üstüne boyar. */
@Composable
fun SkinModelCanvas(state: SkinEditorState, modifier: Modifier = Modifier, parts: Set<SkinPart> = SkinPart.entries.toSet()) {
    val c = LocalPplColors.current
    val rev = state.rev
    val quads = remember(rev, state.yaw, state.pitch, state.showBase, state.showOverlay, state.slim, parts) {
        SkinModel3D.build(state.doc.pixels(), state.slim, state.yaw, state.pitch, state.showBase, state.showOverlay, parts)
    }
    Canvas(
        modifier.pointerInput(state.paint3d, state.tool, state.mirror) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val sc = scale(Size(size.width.toFloat(), size.height.toFloat()))
                fun model(o: Offset) = Offset((o.x - size.width / 2f) / sc, (o.y - size.height / 2f) / sc)
                var last: Pair<Int, Int>? = null
                fun paintAt(o: Offset) {
                    val m = model(o)
                    val q = SkinModel3D.build(state.doc.pixels(), state.slim, state.yaw, state.pitch, state.showBase, state.showOverlay, parts)
                    val t = SkinModel3D.pick(q, m.x, m.y) ?: return
                    if (t != last) { state.applyAt(t.first, t.second); last = t }
                }
                if (state.paint3d) { state.beginStroke(); paintAt(down.position) }
                down.consume()
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull() ?: break
                    if (!ch.pressed) break
                    val d = ch.positionChange()
                    if (state.paint3d) paintAt(ch.position)
                    else if (d != Offset.Zero) {
                        state.yaw += d.x * 0.012f
                        state.pitch = (state.pitch + d.y * 0.012f).coerceIn(-1.2f, 1.2f)
                    }
                    if (d != Offset.Zero) ch.consume()
                }
            }
        }
    ) { drawModel(quads, c.line) }
}

private fun scale(sz: Size) = min(sz.width / 22f, sz.height / 38f)

private fun DrawScope.drawModel(quads: List<SkinModel3D.Quad>, outline: Color) {
    val sc = scale(size)
    val cx = size.width / 2f; val cy = size.height / 2f
    val path = Path()
    for (q in quads) {
        path.reset()
        path.moveTo(cx + q.p[0] * sc, cy + q.p[1] * sc)
        for (k in 1 until 4) path.lineTo(cx + q.p[k * 2] * sc, cy + q.p[k * 2 + 1] * sc)
        path.close()
        val col = Color(q.argb)
        drawPath(path, col)
        // Komşu dörtgenler arasındaki ince boşluğu (kenar yumuşatma) kapatmak için aynı renkte ince çizgi
        if (!q.overlay || (q.argb ushr 24) == 255) drawPath(path, col, style = Stroke(0.6f))
    }
    if (quads.isEmpty()) drawCircle(outline, 4f, Offset(cx, cy))
}

/** Küçük salt-okunur önizleme (şablon listesi, hesap kartı). */
@Composable
fun SkinThumb(pixels: IntArray, slim: Boolean, modifier: Modifier = Modifier, yaw: Float = 0.5f) {
    val c = LocalPplColors.current
    val quads = remember(pixels, slim, yaw) { SkinModel3D.build(pixels, slim, yaw, 0.15f) }
    Canvas(modifier) { drawModel(quads, c.line) }
}

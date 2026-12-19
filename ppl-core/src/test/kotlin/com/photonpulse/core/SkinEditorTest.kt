package com.photonpulse.core

import com.photonpulse.core.skin.SkinDoc
import com.photonpulse.core.skin.SkinFace
import com.photonpulse.core.skin.SkinLayout
import com.photonpulse.core.skin.SkinModel3D
import com.photonpulse.core.skin.SkinPart
import com.photonpulse.core.skin.SkinPng
import com.photonpulse.core.skin.SkinTemplates
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.PI

/** v7.0 skin editörü: doku yerleşimi, araçlar, geri al, PNG, eski biçim, 3B izdüşüm ve dokunarak boyama. */
class SkinEditorTest {
    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test fun layoutCoversExactlyTheUsedPixels() {
        // Klasik modelde kullanılan piksel sayısı: iç + dış katman, 6 parça (Minecraft wiki ile aynı toplam).
        var used = 0
        for (y in 0 until 64) for (x in 0 until 64) if (SkinLayout.used(x, y, false)) used++
        val expected = 2 * (2 * (8 * 8) + 4 * (8 * 8) + 2 * (8 * 4) + 2 * (8 * 12) + 2 * (4 * 12) + 4 * (2 * (4 * 4) + 4 * (4 * 12)))
        assertEquals(expected, used)
        // Bilinen yerler: yüz önü (8..15, 8..15), şapka önü (40..47, 8..15), boş köşe (0, 0).
        assertEquals(SkinFace.FRONT, SkinLayout.locate(8, 8, false)!!.face)
        assertTrue(SkinLayout.locate(40, 8, false)!!.box.overlay)
        assertNull(SkinLayout.locate(0, 0, false))
        // İnce modelde sağ kolun 4. sütunu kullanılmaz.
        assertNotNull(SkinLayout.locate(47, 20, false))
        assertNull(SkinLayout.locate(54, 20, true))
    }

    @Test fun mirrorMapsArmsAndIsAnInvolution() {
        for (slim in listOf(false, true)) for (y in 0 until 64) for (x in 0 until 64) {
            val m = SkinLayout.mirror(x, y, slim) ?: continue
            assertEquals("ayna iki kez: $x,$y", x to y, SkinLayout.mirror(m.first, m.second, slim))
        }
        // Sağ kol önünün sol üst pikseli (44,20) -> sol kol önünün sağ üst pikseli (39,52)
        assertEquals(39 to 52, SkinLayout.mirror(44, 20, false))
        val t = SkinLayout.locate(39, 52, false)!!
        assertEquals(SkinPart.LEFT_ARM, t.box.part)
    }

    @Test fun toolsUndoRedoAndBaseLayerStaysOpaque() {
        val d = SkinDoc(SkinTemplates.render(SkinTemplates.byKey("photon")))
        val before = d.pixels()
        d.beginStroke()
        d.apply(SkinDoc.Tool.PENCIL, 9, 9, red and 0x00FFFFFF)  // iç katmana saydam renk: opak yazılır
        assertEquals(red, d[9, 9])
        d.beginStroke()
        d.apply(SkinDoc.Tool.ERASER, 9, 9, 0)  // iç katman silinmez
        assertEquals(red, d[9, 9])
        d.apply(SkinDoc.Tool.PENCIL, 41, 9, blue)  // şapka
        d.apply(SkinDoc.Tool.ERASER, 41, 9, 0)
        assertEquals(0, d[41, 9])
        assertEquals(red, d.apply(SkinDoc.Tool.PICKER, 9, 9, 0))
        d.apply(SkinDoc.Tool.PENCIL, 0, 0, blue)  // kullanılmayan köşe değişmez
        assertEquals(0, d[0, 0])
        assertTrue(d.undo()); assertTrue(d.undo())
        assertArrayEquals(before, d.pixels())
        assertTrue(d.redo())
        assertEquals(red, d[9, 9])
        assertFalse(SkinDoc().canUndo)
    }

    @Test fun fillStaysInsideOneFaceAndMirrorPaintsBothArms() {
        val d = SkinDoc(SkinTemplates.render(SkinTemplates.byKey("bos")))
        d.beginStroke()
        d.apply(SkinDoc.Tool.FILL, 20, 20, red)  // gövde önü (20..27, 20..31)
        for (y in 0 until 64) for (x in 0 until 64) {
            val inFront = x in 20..27 && y in 20..31
            if (d[x, y] == red) assertTrue("dolgu yüz dışına taştı: $x,$y", inFront)
        }
        d.beginStroke()
        d.apply(SkinDoc.Tool.PENCIL, 44, 20, blue, mirror = true)
        assertEquals(blue, d[44, 20]); assertEquals(blue, d[39, 52])
        val dark = SkinDoc.shade(0xFF808080.toInt(), -0.5f)
        assertEquals(0xFF404040.toInt(), dark)
    }

    @Test fun pngRoundTripAndImageIoAgree() {
        val px = SkinTemplates.render(SkinTemplates.byKey("kor"))
        px[40 + 8 * 64] = 0x80112233.toInt()  // yarı saydam şapka pikseli
        val png = SkinPng.encode(64, 64, px)
        val back = SkinPng.decode(png).getOrThrow()
        assertArrayEquals(px, back.argb)
        // JDK'nın kendi çözücüsü de aynı pikselleri okur (dosya gerçek bir PNG).
        val img = ImageIO.read(png.inputStream())
        assertEquals(px[9 * 64 + 9], img.getRGB(9, 9))
        // ImageIO'nun yazdığı (süzgeçli) PNG'yi de okuyabiliyoruz.
        val bi = BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 32) for (x in 0 until 64) bi.setRGB(x, y, px[y * 64 + x])
        val bo = ByteArrayOutputStream().also { ImageIO.write(bi, "png", it) }.toByteArray()
        val (legacy, slim) = SkinPng.loadSkin(bo).getOrThrow()
        assertFalse(slim)
        assertEquals(64 * 64, legacy.size)
        // Eski biçimde sol kol, sağ kolun aynasıdır.
        assertEquals(px[20 * 64 + 44], legacy[52 * 64 + 39])
        assertTrue(SkinPng.decode(ByteArray(10)).isFailure)
        assertTrue(SkinPng.decode(SkinPng.encode(32, 32, IntArray(32 * 32))).isFailure)
    }

    @Test fun slimDetection() {
        val classic = SkinTemplates.render(SkinTemplates.byKey("photon"), slim = false)
        val slim = SkinTemplates.render(SkinTemplates.byKey("photon"), slim = true)
        assertFalse(SkinDoc.looksSlim(classic))
        assertTrue(SkinDoc.looksSlim(slim))
    }

    @Test fun modelProjectsFrontAndPicksTheFacePixel() {
        val px = SkinTemplates.render(SkinTemplates.byKey("photon"))
        val front = SkinModel3D.build(px, false, 0f, 0f, overlay = false)
        // Karşıdan bakışta yalnız ön yüzler görünür: 8x8 baş + 8x12 gövde + 4 uzuv x 4x12
        assertEquals(64 + 96 + 4 * 48, front.size)
        // Yüzün ortası (model: x 0.5, y = 16 - 28.5 = -12.5) baş ön yüzüne düşer: doku (12, 11)... (8+4, 8+3)
        assertEquals(12 to 11, SkinModel3D.pick(front, 0.5f, -12.5f))
        // Görüntünün solundaki kol oyuncunun SAĞ kolu
        val (tx, ty) = SkinModel3D.pick(front, -6f, 0f)!!
        assertEquals(SkinPart.RIGHT_ARM, SkinLayout.locate(tx, ty, false)!!.box.part)
        // Arkadan bakınca arka yüz
        val back = SkinModel3D.build(px, false, PI.toFloat(), 0f, overlay = false)
        val (bx, by) = SkinModel3D.pick(back, 0f, -12.5f)!!
        assertEquals(SkinFace.BACK, SkinLayout.locate(bx, by, false)!!.face)
        // Yukarıdan bakınca başın üstü görünür ve en önde çizilir
        val top = SkinModel3D.build(px, false, 0.6f, 0.5f)
        assertTrue(top.zipWithNext().all { (a, b) -> a.depth <= b.depth })
        assertTrue(top.any { SkinLayout.locate(it.tx, it.ty, false)?.face == SkinFace.TOP })
    }
}

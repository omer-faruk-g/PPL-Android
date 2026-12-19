package com.photonpulse.ui.skin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.photonpulse.core.skin.SkinDoc
import com.photonpulse.core.skin.SkinLayout
import com.photonpulse.core.skin.SkinPart
import com.photonpulse.core.skin.SkinPng
import com.photonpulse.core.skin.SkinTemplates
import com.photonpulse.core.skin.TexRect

/**
 * Skin editörünün arayüz durumu (Compose gözlenebilir). Belgenin kendisi ppl-core SkinDoc; her değişiklikte [rev]
 * artar ve tuvaller yeniden çizilir. Android'e bağımlı değildir: masaüstü önizleme aynı sınıfı kullanır.
 */
class SkinEditorState(pixels: IntArray? = null, slim: Boolean = false) {
    val doc = SkinDoc(pixels ?: SkinTemplates.render(SkinTemplates.all.first()), slim)

    var rev by mutableLongStateOf(0L)
        private set
    var tool by mutableStateOf(SkinDoc.Tool.PENCIL)
    var color by mutableIntStateOf(0xFF27C7D9.toInt())
    var mirror by mutableStateOf(false)
    /** null: tüm doku; değilse yalnız o parçanın açılımı (büyük pikseller, telefonda rahat boyama). */
    var focus by mutableStateOf<SkinPart?>(SkinPart.HEAD)
    var overlayLayer by mutableStateOf(false)
    var showBase by mutableStateOf(true)
    var showOverlay by mutableStateOf(true)
    /** 3B görünümde sürükleme: true boyar, false döndürür. */
    var paint3d by mutableStateOf(false)
    var yaw by mutableFloatStateOf(0.55f)
    var pitch by mutableFloatStateOf(0.18f)
    val recent = mutableStateListOf<Int>()
    /** Kaydedilmemiş değişiklik var mı (çıkarken taslak yazılır). */
    var dirty by mutableStateOf(false)

    val slim get() = doc.slim

    private fun touched() { rev++; dirty = true }

    fun beginStroke() = doc.beginStroke()

    /** Araç uygular; damlalık rengi alır ve kaleme döner. */
    fun applyAt(x: Int, y: Int) {
        val picked = doc.apply(tool, x, y, color, mirror)
        if (tool == SkinDoc.Tool.PICKER) {
            if (picked != null && (picked ushr 24) != 0) { pickColor(picked); tool = SkinDoc.Tool.PENCIL }
            return
        }
        if (tool == SkinDoc.Tool.PENCIL || tool == SkinDoc.Tool.FILL) addRecent(color)
        touched()
    }

    fun pickColor(c: Int) { color = c; addRecent(c) }

    private fun addRecent(c: Int) {
        if (recent.firstOrNull() == c) return
        recent.remove(c); recent.add(0, c)
        while (recent.size > 8) recent.removeAt(recent.lastIndex)
    }

    fun undo() { if (doc.undo()) touched() }
    fun redo() { if (doc.redo()) touched() }
    fun setSlim(v: Boolean) { doc.setSlim(v); touched() }

    fun load(pixels: IntArray, slim: Boolean, markDirty: Boolean = true) {
        doc.replace(pixels, slim); rev++; dirty = markDirty
    }

    fun template(key: String) = load(SkinTemplates.render(SkinTemplates.byKey(key), doc.slim), doc.slim)

    /** Kaydetmeye hazır PNG (iç katmandaki saydam pikseller siyaha kapatılır: oyun da öyle çizer). */
    fun png(): ByteArray {
        if (doc.sealBaseLayer() > 0) rev++
        return SkinPng.encode(SkinLayout.SIZE, SkinLayout.SIZE, doc.pixels())
    }

    /** 2B tuvalde gösterilen doku bölgesi. */
    fun region(): TexRect {
        val p = focus ?: return TexRect(0, 0, SkinLayout.SIZE, SkinLayout.SIZE)
        val b = SkinLayout.box(p, overlayLayer, doc.slim)
        return TexRect(b.u, b.v, 2 * b.d + 2 * b.w, b.d + b.h)
    }

    companion object {
        /** Hazır renkler: ten tonları, saç, kumaş ve PPL vurgu renkleri. */
        val PALETTE = listOf(
            0xFFF3D2B3, 0xFFE0AC85, 0xFFC68B65, 0xFF8D5A3B, 0xFF5C3A24, 0xFF2B2420,
            0xFFFFFFFF, 0xFFBDBDBD, 0xFF7A7A7A, 0xFF3B3B3B, 0xFF151515, 0xFFB5482A,
            0xFFE07A5F, 0xFFF2C14E, 0xFF8BA888, 0xFF2E7D4F, 0xFF27C7D9, 0xFF1E5F74,
            0xFF3B6EA5, 0xFF22303C, 0xFF9B7BEA, 0xFF5B3FA0, 0xFFD64B8A, 0xFF8C1C13,
        ).map { it.toInt() }

        fun hex(c: Int): String = "%06X".format(c and 0xFFFFFF)

        /** "27C7D9" ya da "#27C7D9" -> opak renk; geçersizse null. */
        fun parseHex(s: String): Int? {
            val t = s.trim().removePrefix("#")
            if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
            return (0xFF shl 24) or t.toInt(16)
        }
    }
}

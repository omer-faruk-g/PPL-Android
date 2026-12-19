package com.photonpulse.core

import com.photonpulse.core.i18n.StringsXml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** TR + EN: PPL metinlerinin iki dilde de tam ve aynı biçim belirteçleriyle var olduğunu, kodun yalnız var olan anahtarları kullandığını denetler. */
class I18nTest {
    private val root = File(System.getProperty("ppl.repoRoot") ?: "..")
    private val res = File(root, "ZalithLauncher/src/main/res")
    private val en by lazy { StringsXml.parse(File(res, "values/ppl_strings.xml")) }
    private val tr by lazy { StringsXml.parse(File(res, "values-tr/ppl_strings.xml")) }

    @Test fun sameKeysAndPlaceholders() {
        assertEquals("EN ve TR anahtarları aynı olmalı", en.keys, tr.keys)
        for ((k, v) in en) {
            assertEquals("biçim belirteçleri: $k", StringsXml.placeholders(v), StringsXml.placeholders(tr.getValue(k)))
            assertTrue("boş metin: $k", v.isNotBlank() && tr.getValue(k).isNotBlank())
            assertTrue("emoji yok: $k", (v + tr.getValue(k)).codePoints().noneMatch { it >= 0x1F000 })
        }
    }

    private fun sources(): List<File> = listOf(File(root, "ppl-ui/src/main/kotlin"), File(root, "ZalithLauncher/src/main/java/com/photonpulse"))
        .flatMap { d -> d.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }

    @Test fun everyUsedKeyExists() {
        val files = sources()
        assertTrue("PPL kaynakları bulunamadı", files.size >= 8)
        val used = HashSet<String>()
        val direct = Regex("""(?:s|strings)(?:\.fmt)?[\[(]"(ppl_[a-z0-9_]+)"""")
        val rString = Regex("""R\.string\.(ppl_[a-z0-9_]+)""")
        val keyLiteral = Regex(""""(ppl_(?:engine|note|err|banner|install_step)_[a-z0-9_]+)"""")
        for (f in files) {
            val t = f.readText()
            direct.findAll(t).forEach { used += it.groupValues[1] }
            rString.findAll(t).forEach { used += it.groupValues[1] }
            keyLiteral.findAll(t).forEach { used += it.groupValues[1] }
        }
        // Dinamik aileler
        listOf("pvp", "survival", "smp", "custom").forEach { used += "ppl_kind_$it" }
        listOf("pvp", "survival", "smp", "lowend", "mobile").forEach { used += "ppl_tag_$it" }
        (0..2).forEach { used += "ppl_welcome_title_$it"; used += "ppl_welcome_body_$it" }
        // v7.0 skin editörü ve hesaplar
        listOf("head", "body", "right_arm", "left_arm", "right_leg", "left_leg").forEach { used += "ppl_skin_part_$it" }
        listOf("pencil", "eraser", "fill", "picker", "darken", "lighten").forEach { used += "ppl_skin_tool_$it" }
        com.photonpulse.core.skin.SkinTemplates.all.forEach { used += "ppl_skin_tpl_${it.key}" }
        com.photonpulse.core.account.AccType.entries.forEach { used += "ppl_acc_type_${it.key}" }
        listOf("offline", "password", "mail").forEach { used += "ppl_acc_hint_$it" }
        listOf("code", "not_registered", "bridge", "https", "offline", "server", "blocked", "busy", "verify_code", "expired")
            .forEach { used += "ppl_pc_err_$it" }
        com.photonpulse.core.music.Music.VIBES.forEach { used += "ppl_music_vibe_$it" }  // 7.2 Müzik Merkezi
        // 7.3 Spotify Connect: ppl-core hata anahtarları (arayüz s[anahtar] ile çevirir)
        File(root, "ppl-core/src/main/kotlin/com/photonpulse/core/music").listFiles().orEmpty().filter { it.name.startsWith("Spotify") }
            .forEach { f -> Regex(""""(ppl_sp_err_[a-z_]+)"""").findAll(f.readText()).forEach { used += it.groupValues[1] } }
        used.removeAll { it.endsWith("_") }  // "ppl_kind_" + tür gibi önekler: aileler yukarıda tek tek eklendi
        val missing = used.filterNot { it in en }.sorted()
        assertTrue("eksik anahtarlar: $missing", missing.isEmpty())
        assertTrue("kullanılan anahtar sayısı makul", used.size > 60)
    }

    @Test fun pplSourcesStayUnder800Lines() {
        val big = (sources() + File(root, "ppl-core/src").walkTopDown().filter { it.isFile && it.extension == "kt" })
            .filter { it.readLines().size >= 800 }.map { it.name }
        assertTrue("800 satır kuralı: $big", big.isEmpty())
    }
}

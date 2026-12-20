package com.photonpulse.core.handoff

import com.photonpulse.core.Security
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * v7.7 Dünya Devri zip biçimi (masaüstü worlds.cpp world_backup/world_restore ile aynı): tek kök klasör + level.dat,
 * sıkıştırmasız (STORED; bölge dosyaları zaten sıkışık), session.lock yok. Açarken yol dışına çıkan girdi reddedilir.
 */
object WorldZip {
    const val MAX_BYTES = 3800L * 1024 * 1024

    data class Imported(val folder: String, val backup: File?)

    private fun stamp() = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())

    fun zip(world: File, out: File) {
        require(world.isDirectory && File(world, "level.dat").isFile) { "level.dat yok" }
        val files = world.walkTopDown().filter { it.isFile && it.name != "session.lock" }.toList()
        if (files.sumOf { it.length() } > MAX_BYTES) throw HandoffException("dünya 3,8 GB'tan büyük")
        out.parentFile?.mkdirs()
        ZipOutputStream(out.outputStream().buffered(1 shl 16)).use { z ->
            z.setMethod(ZipOutputStream.STORED)
            val buf = ByteArray(1 shl 16)
            for (f in files) {
                val rel = f.relativeTo(world).invariantSeparatorsPath
                val crc = CRC32()
                f.inputStream().use { i -> while (true) { val n = i.read(buf); if (n < 0) break; crc.update(buf, 0, n) } }
                val e = ZipEntry(world.name + "/" + rel)
                e.method = ZipEntry.STORED
                e.size = f.length()
                e.compressedSize = f.length()
                e.crc = crc.value
                e.time = f.lastModified()
                z.putNextEntry(e)
                f.inputStream().use { it.copyTo(z, buf.size) }
                z.closeEntry()
            }
        }
    }

    private fun safeEntry(n: String): Boolean =
        n.isNotEmpty() && !n.startsWith("/") && !n.contains('\\') && n.length < 1024 &&
            n.split('/').let { parts -> parts.all { it.isEmpty() || (it != ".." && it != "." && Security.safeName(it)) } } && ':' !in n

    private fun freeName(saves: File, base: String): String {
        if (!File(saves, base).exists()) return base
        for (i in 2..999) if (!File(saves, "$base ($i)").exists()) return "$base ($i)"
        throw HandoffException("uygun klasör adı bulunamadı")
    }

    /** Zip'i saves altına yeni (çakışmayan) bir klasöre açar; klasör adını döndürür. */
    fun unzip(zip: File, saves: File): String {
        ZipFile(zip).use { z ->
            val entries = z.entries().toList().filter { !it.isDirectory }
            var root: String? = null
            for (e in entries) {
                if (!safeEntry(e.name) || !e.name.contains('/')) throw HandoffException("zip'te güvensiz yol: ${e.name}")
                val r = e.name.substringBefore('/')
                if (root != null && r != root) throw HandoffException("zip tek bir dünya klasörü içermeli")
                root = r
            }
            val rootName = root ?: throw HandoffException("zip boş")
            if (z.getEntry("$rootName/level.dat") == null) throw HandoffException("zip'te level.dat yok")
            if (entries.sumOf { it.size.coerceAtLeast(0) } > MAX_BYTES) throw HandoffException("dünya çok büyük")
            saves.mkdirs()
            val folder = freeName(saves, rootName)
            val dst = File(saves, folder)
            val dstPath = dst.canonicalFile.toPath()
            for (e in entries) {
                val f = File(dst, e.name.substring(rootName.length + 1))
                if (!f.canonicalFile.toPath().startsWith(dstPath)) throw HandoffException("güvensiz yol: ${e.name}")
                f.parentFile?.mkdirs()
                z.getInputStream(e).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
            return folder
        }
    }

    /**
     * Gelen dünyayı saves altına açar. Aynı adlı dünya varsa eski hâli önce backupDir'e zip'lenir, trashDir'e taşınır,
     * yenisi onun klasör adıyla yerine konur ("kaldığın yerden devam"; eski hâl kaybolmaz).
     */
    fun import(zip: File, saves: File, backupDir: File, trashDir: File): Imported {
        val got = unzip(zip, saves)
        val base = Regex("""^(.*) \(\d+\)$""").find(got)?.groupValues?.get(1) ?: got
        val old = File(saves, base)
        if (base == got || !old.isDirectory) return Imported(got, null)
        val backup = File(backupDir, "devir-oncesi-$base-${stamp()}.zip")
        zip(old, backup)
        trashDir.mkdirs()
        val trashed = File(trashDir, "$base-${stamp()}")
        if (!old.renameTo(trashed)) throw HandoffException("eski kopya taşınamadı (oyun açık mı?)")
        if (!File(saves, got).renameTo(old)) throw HandoffException("yeni dünya yerine konamadı")
        return Imported(base, backup)
    }
}

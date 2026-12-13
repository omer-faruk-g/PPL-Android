package com.photonpulse.core.catalog

import com.photonpulse.core.Hashes
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicLong

/**
 * Manifestteki jar'ları indirir (masaüstü catalog_download_mods ile aynı): `<modsDir>/.ppl_dl/` altına iner, boyut +
 * SHA-1 + SHA-512 + SHA-256 tutarsa `<modsDir>/` içine taşınır. Aynı özetli dosya zaten varsa yeniden indirilmez.
 * Bir dosya bile tutmazsa kurulum durur, yarım dosya silinir ve [CatalogException] fırlatılır.
 */
class CatalogInstaller(private val net: CatalogNet, private val parallel: Int = 4) {
    data class Progress(val doneBytes: Long, val totalBytes: Long, val doneFiles: Int, val totalFiles: Int)
    data class Result(val downloaded: Int, val reused: Int, val sha256s: List<String>)

    fun install(pack: CatalogPack, modsDir: File, onProgress: (Progress) -> Unit = {}): Result {
        pack.mods.forEach { m -> CatalogRules.unsafeUrl(m)?.let { throw CatalogException(it) } }  // manifest dışarıdan gelmiş olabilir
        val tmp = File(modsDir, ".ppl_dl").apply { mkdirs() }
        val total = pack.mods.sumOf { it.size }
        val bytes = AtomicLong()
        var files = 0
        var reused = 0
        val pool = Executors.newFixedThreadPool(parallel.coerceIn(1, 4))
        try {
            val jobs = ArrayList<Pair<CatalogMod, Future<String?>>>()
            val root = modsDir.canonicalFile
            for (m in pack.mods) {
                if (!CatalogRules.validFile(m.file)) throw CatalogException("geçersiz dosya adı: ${m.file}")
                val dst = File(modsDir, m.file)
                // v6.2: hedef mod klasörünün içinde kalmalı (sembolik bağla dışarı yazılmaz)
                if (dst.canonicalFile.parentFile != root) throw CatalogException("hedef mod klasörünün dışında: ${m.file}")
                if (dst.isFile && matches(dst, m)) {
                    reused++
                    bytes.addAndGet(m.size)
                    continue
                }
                jobs += m to pool.submit<String?> {
                    val part = File(tmp, m.file + ".part")
                    part.delete()
                    var last = 0L
                    val err = net.download(m.url, part) { n ->
                        bytes.addAndGet(n - last)
                        last = n
                    }
                    when {
                        err != null -> err
                        !part.isFile || part.length() != m.size -> "boyut tutmuyor: ${m.file}"
                        !matches(part, m) -> "özet tutmuyor (SHA-512/SHA-256): ${m.file}"
                        else -> {
                            dst.delete()
                            if (!part.renameTo(dst)) "taşınamadı: ${m.file}" else null
                        }
                    }.also { if (it != null) part.delete() }
                }
            }
            for ((m, f) in jobs) {
                val err = f.get()
                if (err != null) {
                    jobs.forEach { it.second.cancel(true) }
                    throw CatalogException(err.ifBlank { "indirilemedi: ${m.file}" })
                }
                files++
                onProgress(Progress(bytes.get(), total, files + reused, pack.mods.size))
            }
            onProgress(Progress(total, total, pack.mods.size, pack.mods.size))
            return Result(jobs.size, reused, pack.mods.map { it.sha256 })
        } finally {
            pool.shutdownNow()
            tmp.listFiles()?.forEach { it.delete() }
            tmp.delete()
        }
    }

    private fun matches(f: File, m: CatalogMod): Boolean {
        if (f.length() != m.size) return false
        val d = Hashes.file(f)
        return d.sha1 == m.sha1 && d.sha512 == m.sha512 && d.sha256 == m.sha256
    }
}

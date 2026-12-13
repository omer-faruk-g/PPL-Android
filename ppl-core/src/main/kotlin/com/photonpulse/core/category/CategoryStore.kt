package com.photonpulse.core.category

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File

/**
 * `<oyun>/ppl/categories.json` deposu. İlk açılışta PvP, Survival ve SMP boş (hazırlanmamış) gelir.
 * Yazma atomiktir (geçici dosya + yeniden adlandırma); bozuk dosya yedeklenip varsayılanlara dönülür.
 */
class CategoryStore(private val file: File, private val clock: () -> Long = System::currentTimeMillis) {
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    data class State(val selected: String, val categories: List<Category>)

    private data class Disk(val format: String = FORMAT, val selected: String = "", val categories: List<Category> = emptyList())

    companion object {
        const val FORMAT = "ppl-categories/1"
        fun defaults(now: Long) = listOf(
            Category("pvp", "PvP", "pvp", createdAt = now),
            Category("survival", "Survival", "survival", createdAt = now),
            Category("smp", "SMP", "smp", createdAt = now),
        )
    }

    fun load(): State {
        if (!file.isFile) return State("pvp", defaults(clock()))
        val parsed = runCatching {
            val root = JsonParser.parseString(file.readText()).asJsonObject
            require(root.get("format")?.asString == FORMAT)
            gson.fromJson(root, Disk::class.java)
        }.getOrNull()
        if (parsed == null) {
            file.copyTo(File(file.parentFile, file.name + ".bozuk"), overwrite = true)
            return State("pvp", defaults(clock()))
        }
        val seen = HashSet<String>()
        val cats = parsed.categories.filter { c ->
            // Gson eksik alanları null bırakabilir: doğrulanmayan kayıt atlanır
            @Suppress("SENSELESS_COMPARISON")
            (c.id != null && c.name != null && c.kind != null) && c.id == Category.slug(c.id) &&
                Category.validName(c.name) && c.kind in Category.KINDS && seen.add(c.id)
        }.map { it.copy(versionName = it.versionName ?: "", catalogId = it.catalogId ?: "", catalogSha256 = it.catalogSha256 ?: "") }
            .take(Category.MAX)
        val list = cats.ifEmpty { defaults(clock()) }
        val sel = parsed.selected.takeIf { s -> list.any { it.id == s } } ?: list.first().id
        return State(sel, list)
    }

    fun save(state: State) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(gson.toJson(Disk(FORMAT, state.selected, state.categories)) + "\n")
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "categories.json yazılamadı" }
        }
    }

    /** Benzersiz kimlikle yeni kategori; sınır dolduysa null. */
    fun add(state: State, name: String, kind: String): Pair<State, Category>? {
        if (state.categories.size >= Category.MAX || !Category.validName(name) || kind !in Category.KINDS) return null
        val base = Category.slug(name)
        var id = base
        var n = 2
        while (state.categories.any { it.id == id }) id = "${base.take(21)}-${n++}"
        val c = Category(id, name.trim(), kind, createdAt = clock())
        return State(id, state.categories + c) to c
    }

    fun update(state: State, c: Category) = state.copy(categories = state.categories.map { if (it.id == c.id) c else it })

    fun remove(state: State, id: String): State {
        val rest = state.categories.filterNot { it.id == id }.ifEmpty { defaults(clock()) }
        return State(if (state.selected == id) rest.first().id else state.selected, rest)
    }
}

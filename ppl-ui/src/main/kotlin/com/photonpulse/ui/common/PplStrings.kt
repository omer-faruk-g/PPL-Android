package com.photonpulse.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * PPL ekran metinleri. Kaynak: Android `res/values/ppl_strings.xml` (EN) ve `res/values-tr/ppl_strings.xml` (TR).
 * Android'de kaynaklardan (cihaz diline göre), masaüstü önizlemede aynı XML'den okunur. Eksik anahtar anahtarın kendisini döndürür.
 */
class PplStrings(private val lookup: (String) -> String?) {
    constructor(values: Map<String, String>, fallback: Map<String, String> = emptyMap()) : this({ k -> values[k] ?: fallback[k] })

    private val cache = HashMap<String, String>()

    operator fun get(key: String): String = cache.getOrPut(key) { lookup(key) ?: key }

    /** `%1$s`, `%2$d` gibi Android biçim belirteçleriyle. */
    fun fmt(key: String, vararg args: Any): String = runCatching { String.format(get(key), *args) }.getOrDefault(get(key))

    fun has(key: String) = lookup(key) != null
}

val LocalPplStrings = staticCompositionLocalOf { PplStrings(emptyMap()) }

package com.photonpulse.core.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Android `strings.xml` okuyucu (yalnız `<string>`): masaüstü önizleme ve i18n testleri için. */
object StringsXml {
    fun parse(file: File): LinkedHashMap<String, String> {
        val f = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val doc = f.newDocumentBuilder().parse(file)
        val out = LinkedHashMap<String, String>()
        val nodes = doc.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            val name = n.attributes.getNamedItem("name")?.nodeValue ?: continue
            out[name] = unescape(n.textContent)
        }
        return out
    }

    /** Android kaynak kaçışları: \' \" \\ \n \t. */
    fun unescape(s: String): String {
        val b = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> b.append('\n')
                    't' -> b.append('\t')
                    else -> b.append(n)
                }
                i += 2
            } else {
                b.append(c)
                i++
            }
        }
        return b.toString()
    }

    private val placeholder = Regex("""%(\d+)\$[sd]""")

    /** Biçim belirteçleri ("%1$s", "%2$d"); EN ve TR aynı kümeyi taşımalı. */
    fun placeholders(s: String): Set<String> = placeholder.findAll(s).map { it.value }.toSet()
}

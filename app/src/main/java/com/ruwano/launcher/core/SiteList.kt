package com.ruwano.launcher.core

/** Site-name helpers shared by the filter's own lists. Pure, so it is unit-tested. */
object SiteList {
    fun normalize(name: String): String = name.trim().trim('.').lowercase()

    /** "a.b.example.com" gives a.b.example.com, b.example.com, example.com. */
    fun suffixes(host: String): List<String> {
        val parts = host.split('.')
        if (parts.size < 2) return listOf(host)
        return (0..parts.size - 2).map { parts.drop(it).joinToString(".") }
    }
}

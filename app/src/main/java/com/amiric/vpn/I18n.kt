package com.amiric.vpn

import java.util.Locale

/** The four languages of the app. "auto" follows the phone (English when it is none of these). */
val LANGS = listOf("fa" to "فارسی", "en" to "English", "ru" to "Русский", "zh" to "中文")

fun lang(): String {
    val s = Repo.settings.language
    if (s != "auto") return s
    val d = Locale.getDefault().language
    return if (d == "fa" || d == "ru" || d == "zh") d else "en"
}

fun L(fa: String, en: String, ru: String = en, zh: String = en): String = when (lang()) {
    "fa" -> fa
    "ru" -> ru
    "zh" -> zh
    else -> en
}

/** One text in the four languages, for tables that are built once and read in whatever language is set. */
class Tx(private val fa: String, private val en: String, private val ru: String, private val zh: String) {
    override fun toString(): String = L(fa, en, ru, zh)
}

package com.fling.app

data class Selection(val names: List<String>) {
    val title: String
        get() = when (names.size) {
            0 -> ""
            1 -> names.first()
            else -> "${names.size} files"
        }
}

fun displayName(raw: String?): String =
    raw?.replace(Regex("[\\p{Cc}\\p{Cf}]"), "")?.trim()?.takeIf { it.isNotEmpty() } ?: "Unnamed file"

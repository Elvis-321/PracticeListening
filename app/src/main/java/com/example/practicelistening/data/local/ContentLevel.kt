package com.example.practicelistening.data.local

enum class ContentLevel(
    val label: String
) {
    EASY("Fácil"),
    INTERMEDIATE("Intermedio"),
    HARD("Difícil")
}

fun contentLevelFromValue(value: String): ContentLevel {
    return ContentLevel.entries.firstOrNull { it.name == value }
        ?: ContentLevel.EASY
}

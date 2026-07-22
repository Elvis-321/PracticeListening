package com.example.practicelistening.domain.model

enum class ContentLevel(
    val label: String
) {
    EASY("Fácil"),
    INTERMEDIATE("Intermedio"),
    HARD("Difícil")
}

fun contentLevelFromValue(value: String?): ContentLevel? {
    if (value.isNullOrBlank()) return null
    return ContentLevel.entries.firstOrNull { it.name == value }
}

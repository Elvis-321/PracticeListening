package com.example.practicelistening.domain.model

enum class ThemeMode(
    val label: String
) {
    System("Sistema"),
    Light("Claro"),
    Dark("Oscuro")
}

enum class ThemePalette(
    val label: String
) {
    Green("Verde clásico"),
    Blue("Azul océano"),
    Plum("Ciruela")
}

data class ThemePreference(
    val mode: ThemeMode = ThemeMode.System,
    val palette: ThemePalette = ThemePalette.Green
)

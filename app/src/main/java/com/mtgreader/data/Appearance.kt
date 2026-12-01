package com.mtgreader.data

/** Colour theme. DEFAULT uses wallpaper colours on Android 12+; the rest follow a mana colour. */
enum class AppTheme(val label: String) {
    DEFAULT("Default"),
    WHITE("White"),
    BLUE("Blue"),
    BLACK("Black"),
    RED("Red"),
    GREEN("Green"),
}

enum class DarkMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class DeckSort(val label: String) { RECENT("Recent"), NAME("Name"), VALUE("Value"), SIZE("Size") }

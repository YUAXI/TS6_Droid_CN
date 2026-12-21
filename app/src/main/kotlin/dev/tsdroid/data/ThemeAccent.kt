package dev.tsdroid.data

import androidx.annotation.StringRes
import dev.tsdroid.han.R

/** IDs are stored in DataStore and must survive reordering the picker. */
enum class ThemeAccent(val id: Int, @StringRes val label: Int, val light: Long, val dark: Long) {
    BLUE(0, R.string.theme_blue, 0xFF1765DE, 0xFF87BCFF),
    PURPLE(1, R.string.theme_violet, 0xFF7845BD, 0xFFD3ACFF),
    GREEN(2, R.string.theme_teal, 0xFF087A43, 0xFF7FE5AD),
    RED(3, R.string.theme_red, 0xFFC42B32, 0xFFFFA5A6),
    ORANGE(4, R.string.theme_orange, 0xFFBA5000, 0xFFFFB677),
    BLACK(5, R.string.theme_black, 0xFF111111, 0xFFE2E2E2),
    PINK(6, R.string.theme_pink, 0xFFC82477, 0xFFFFA8D2);

    companion object {
        fun fromSetting(id: Int?) = entries.firstOrNull { it.id == id } ?: BLUE
    }
}

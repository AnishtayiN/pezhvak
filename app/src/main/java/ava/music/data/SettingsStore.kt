package ava.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val labelFa: String) {
    DARK("تیره"),
    LIGHT("روشن"),
    SYSTEM("هماهنگ با سیستم"),
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ava_settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: ThemeMode.DARK.name) }
            .getOrDefault(ThemeMode.DARK)
    )
    val theme: StateFlow<ThemeMode> = _theme

    private val _sort = MutableStateFlow(
        runCatching { SortOrder.valueOf(prefs.getString(KEY_SORT, null) ?: SortOrder.DATE_ADDED.name) }
            .getOrDefault(SortOrder.DATE_ADDED)
    )
    val sort: StateFlow<SortOrder> = _sort

    private val _rotateCover = MutableStateFlow(prefs.getBoolean(KEY_ROTATE, false))
    val rotateCover: StateFlow<Boolean> = _rotateCover

    /** Whether the first-launch "make default music player" prompt was already answered. */
    private val _defaultPromptShown = MutableStateFlow(prefs.getBoolean(KEY_DEFAULT_PROMPT, false))
    val defaultPromptShown: StateFlow<Boolean> = _defaultPromptShown

    fun setDefaultPromptShown() {
        _defaultPromptShown.value = true
        prefs.edit().putBoolean(KEY_DEFAULT_PROMPT, true).apply()
    }

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun setSort(order: SortOrder) {
        _sort.value = order
        prefs.edit().putString(KEY_SORT, order.name).apply()
    }

    fun setRotateCover(enabled: Boolean) {
        _rotateCover.value = enabled
        prefs.edit().putBoolean(KEY_ROTATE, enabled).apply()
    }

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_SORT = "sort"
        private const val KEY_ROTATE = "rotate_cover"
        private const val KEY_DEFAULT_PROMPT = "default_prompt_shown"
    }
}
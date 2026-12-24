package ava.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val labelFa: String) {
    DARK("تیره"),
    LIGHT("روشن"),
    SYSTEM("هماهنگ با سیستم"),
}

/** Keys for the v6 generic settings map (values stored as strings). */
object Prefs {
    const val CROSSFADE = "crossfade_sec"      // 0..12
    const val SMART_SHUFFLE = "smart_shuffle"  // "1"/"0"
    const val SPEED = "speed"                  // 0.5..2
    const val PITCH = "pitch"                  // 0.5..2
    const val EQ_ENABLED = "eq_enabled"
    const val EQ_PRESET = "eq_preset"          // pop/rock/classical/bass/vocal/manual
    const val EQ_BANDS = "eq_bands"            // comma-separated millibel levels
    const val BASS_BOOST = "bass_boost"        // 0..1000
    const val VIRTUALIZER = "virtualizer"      // 0..1000
    const val LOUDNESS = "loudness"            // 0..3000 millibel
    const val VIS_STYLE = "vis_style"          // 0 bars / 1 wave / 2 circle
    const val SHAKE = "shake_shuffle"
    const val BT_AUTO = "bt_auto_start"
    // ---- v6.1 ----
    const val UPDATE_CHECK = "update_check"        // auto update check, default on
    const val UPDATE_LAST = "update_last_check"    // epoch ms of last successful check
    const val UPDATE_SKIP = "update_skip_version"  // "don't show this version"
    const val THEME_ID = "theme_id"                // preset id or custom theme id
    const val VOCAL_CUT = "vocal_cut"              // real-time center-cut karaoke
    const val VOCAL_STRENGTH = "vocal_strength"    // 0..100
    const val LYRICS_ONLINE = "lyrics_online"      // auto LRCLIB fetch, default on
    const val LYRIC_NOTIF = "lyric_notif"          // current line in notification, default on
    const val LOCK_LYRICS_VIEW = "lock_lyrics_view"// full lock-screen lyrics view, default off
    const val WAVEFORM_SEEK = "waveform_seek"      // SoundCloud-style seek, default on
    const val SLOW_PRESET = "slow_preset"          // normal / slow_reverb / heavy / custom
    // ---- v6.2 ----
    const val LYRICS_POS = "lyrics_pos"            // artwork / section / off (Now Playing lyrics)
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

    /** Generic v6 settings (crossfade, EQ, gestures, …) — one persisted map. */
    private val _extras = MutableStateFlow(decodeExtras(prefs.getString(KEY_EXTRAS, null)))
    val extras: StateFlow<Map<String, String>> = _extras

    fun extra(key: String, def: String): String = _extras.value[key] ?: def
    fun extraInt(key: String, def: Int): Int = extra(key, def.toString()).toIntOrNull() ?: def
    fun extraFloat(key: String, def: Float): Float = extra(key, def.toString()).toFloatOrNull() ?: def
    fun extraBool(key: String, def: Boolean): Boolean = extra(key, if (def) "1" else "0") == "1"

    fun setExtra(key: String, value: String) {
        _extras.value = _extras.value + (key to value)
        prefs.edit().putString(KEY_EXTRAS, encodeExtras(_extras.value)).apply()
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

    fun setDefaultPromptShown() {
        _defaultPromptShown.value = true
        prefs.edit().putBoolean(KEY_DEFAULT_PROMPT, true).apply()
    }

    /** Backup: all settings as plain "key=value" lines. */
    fun exportLines(): List<String> = buildList {
        add("$KEY_THEME=${_theme.value.name}")
        add("$KEY_SORT=${_sort.value.name}")
        add("$KEY_ROTATE=${if (_rotateCover.value) 1 else 0}")
        add("$KEY_DEFAULT_PROMPT=${if (_defaultPromptShown.value) 1 else 0}")
        _extras.value.forEach { (k, v) -> add("$k=$v") }
    }

    fun importLines(lines: List<String>) {
        val editor = prefs.edit()
        val newExtras = _extras.value.toMutableMap()
        lines.forEach { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@forEach
            val k = line.substring(0, eq); val v = line.substring(eq + 1)
            when (k) {
                KEY_THEME -> runCatching { setTheme(ThemeMode.valueOf(v)) }
                KEY_SORT -> runCatching { setSort(SortOrder.valueOf(v)) }
                KEY_ROTATE -> setRotateCover(v == "1")
                KEY_DEFAULT_PROMPT -> if (v == "1") setDefaultPromptShown()
                else -> { newExtras[k] = v; editor.putString(KEY_EXTRAS, encodeExtras(newExtras)) }
            }
        }
        _extras.value = newExtras
        editor.putString(KEY_EXTRAS, encodeExtras(newExtras)).apply()
    }

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_SORT = "sort"
        private const val KEY_ROTATE = "rotate_cover"
        private const val KEY_DEFAULT_PROMPT = "default_prompt_shown"
        private const val KEY_EXTRAS = "extras_v6"

        fun encodeExtras(m: Map<String, String>): String =
            m.entries.joinToString("\n") { "${it.key}=${PlaylistCodec.sanitizeName(it.value)}" }

        fun decodeExtras(raw: String?): Map<String, String> =
            raw?.lineSequence()?.mapNotNull { line ->
                val eq = line.indexOf('=')
                if (eq > 0) line.substring(0, eq) to line.substring(eq + 1) else null
            }?.toMap() ?: emptyMap()
    }
}
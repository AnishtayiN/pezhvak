package ava.music.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * A complete app theme. Colors are ARGB longs so the whole spec is
 * plain data — persisted, backed up, exported and unit-testable without Android.
 */
data class ThemeSpec(
    val id: String,
    val name: String,
    val primary: Long,
    val accent: Long,
    val accent2: Long,
    val bg: Long,
    val bg2: Long,
    val surface: Long,
    val text: Long,
    val textDim: Long,
    val dark: Boolean,
    val glass: Float = 0.5f,      // 0..1 glass transparency
    val corner: Int = 24,         // base corner radius dp (8..32)
    val glow: Float = 0.7f,       // 0..1 glow strength
    val fontScale: Float = 1f,    // 0.85..1.3
    val bgStyle: Int = 0,         // 0 aurora / 1 solid / 2 blurred cover / 3 photo
    val bgBlur: Float = 0.6f,     // 0..1
    val bgDarken: Float = 0.55f,  // 0..1
    val visStyle: Int = 0,        // 0 bars / 1 wave / 2 circle
    val visCover: Boolean = true, // visualizer follows cover colors
    val coverBlend: Boolean = true, // dynamic cover colors app-wide
    val miniStyle: Int = 0,       // 0 glass / 1 gradient
    val navStyle: Int = 0,        // 0 glass / 1 solid
    val photo: String = "",       // theme background photo file name
) {
    companion object {
        val PEZHVAK = ThemeSpec(
            id = "pezhvak", name = "پژواک",
            primary = 0xFF8B5CF6, accent = 0xFFEC4899, accent2 = 0xFF38BDF8,
            bg = 0xFF07080F, bg2 = 0xFF0D0F1A, surface = 0xFF171A29,
            text = 0xFFF6F4FC, textDim = 0xFFABA6C4, dark = true,
        )
        val CINEMATIC = ThemeSpec(
            id = "cinematic", name = "سینمایی",
            primary = 0xFFB7A4FF, accent = 0xFFFF7AA2, accent2 = 0xFF65E6D5,
            bg = 0xFF080914, bg2 = 0xFF111326, surface = 0xFF20213A,
            text = 0xFFF8F7FF, textDim = 0xFFB9B7D0, dark = true,
            glass = 0.62f, glow = 0.92f, corner = 26,
        )
        val MIDNIGHT = ThemeSpec(
            id = "midnight", name = "نیمه‌شب طلایی",
            primary = 0xFFE8B84B, accent = 0xFFB8860B, accent2 = 0xFFF5D78E,
            bg = 0xFF050505, bg2 = 0xFF0E0C07, surface = 0xFF1C1810,
            text = 0xFFFAF3E0, textDim = 0xFFB5A888, dark = true,
            glass = 0.45f, glow = 0.8f,
        )
        val OCEAN = ThemeSpec(
            id = "ocean", name = "اقیانوس",
            primary = 0xFF2DD4BF, accent = 0xFF0EA5E9, accent2 = 0xFF6366F1,
            bg = 0xFF03121E, bg2 = 0xFF06202F, surface = 0xFF0B3142,
            text = 0xFFE8F6FB, textDim = 0xFF8FB8C9, dark = true,
            glass = 0.55f,
        )
        val SUNSET = ThemeSpec(
            id = "sunset", name = "غروب",
            primary = 0xFFFB923C, accent = 0xFFEC4899, accent2 = 0xFFF43F5E,
            bg = 0xFF170A10, bg2 = 0xFF241019, surface = 0xFF371A25,
            text = 0xFFFDF1E7, textDim = 0xFFC9A3A0, dark = true,
            glow = 0.85f,
        )
        val LIGHT = ThemeSpec(
            id = "light", name = "مینیمال روشن",
            primary = 0xFF6D28D9, accent = 0xFFDB2777, accent2 = 0xFF2563EB,
            bg = 0xFFF7F5FC, bg2 = 0xFFFFFFFF, surface = 0xFFECE8F6,
            text = 0xFF17131F, textDim = 0xFF676180, dark = false,
            glass = 0.75f, glow = 0.35f, bgStyle = 1,
        )
        val NEON = ThemeSpec(
            id = "neon", name = "نئون سایبری",
            primary = 0xFF22FF88, accent = 0xFF00E5FF, accent2 = 0xFFB026FF,
            bg = 0xFF040A08, bg2 = 0xFF081410, surface = 0xFF0D211A,
            text = 0xFFEAFBF2, textDim = 0xFF7FC9A8, dark = true,
            glass = 0.35f, glow = 1f, corner = 14,
        )

        val PRESETS = listOf(PEZHVAK, CINEMATIC, MIDNIGHT, OCEAN, SUNSET, LIGHT, NEON)

        fun preset(id: String): ThemeSpec? = PRESETS.find { it.id == id }
    }
}

/** Relative luminance (sRGB) of an ARGB long. Pure. */
fun luminance(argb: Long): Double {
    fun ch(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = ((argb shr 16) and 0xFF).toInt()
    val g = ((argb shr 8) and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()
    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
}

/** WCAG contrast ratio between two opaque colors. Pure & testable. */
fun contrastRatio(a: Long, b: Long): Double {
    val la = luminance(a); val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/**
 * Auto contrast guard: if [text] on [bg] is below 4.5:1, pick the
 * black/white variant with the best ratio (keeping readable text everywhere).
 */
fun ensureContrast(text: Long, bg: Long): Long {
    if (contrastRatio(text, bg) >= 4.5) return text
    val white = 0xFFFFFFFFL
    val black = 0xFF000000L
    return if (contrastRatio(white, bg) >= contrastRatio(black, bg)) white else black
}

/**
 * Line-based theme codec: one theme per line, "key=value" pairs joined by '|'.
 * Values never contain '|' or newlines (names sanitized). Pure & testable.
 */
object ThemeCodec {
    const val EXPORT_MAGIC = "PEZHVAK_THEME_V1"

    fun encode(t: ThemeSpec): String = buildString {
        fun p(k: String, v: Any) { if (isNotEmpty()) append('|'); append("$k=$v") }
        p("id", t.id); p("name", PlaylistCodec.sanitizeName(t.name).replace('|', ' '))
        p("p", t.primary); p("a", t.accent); p("a2", t.accent2)
        p("bg", t.bg); p("bg2", t.bg2); p("sf", t.surface)
        p("tx", t.text); p("td", t.textDim)
        p("dk", if (t.dark) 1 else 0)
        p("gl", t.glass); p("co", t.corner); p("gw", t.glow); p("fs", t.fontScale)
        p("bs", t.bgStyle); p("bb", t.bgBlur); p("bd", t.bgDarken)
        p("vs", t.visStyle); p("vc", if (t.visCover) 1 else 0); p("cb", if (t.coverBlend) 1 else 0)
        p("ms", t.miniStyle); p("ns", t.navStyle)
        p("ph", t.photo.replace('|', '_'))
    }

    fun decode(line: String): ThemeSpec? = runCatching {
        val m = line.split('|').mapNotNull {
            val eq = it.indexOf('=')
            if (eq > 0) it.substring(0, eq) to it.substring(eq + 1) else null
        }.toMap()
        val base = ThemeSpec.PEZHVAK
        val id = m["id"] ?: return null
        if (id.isBlank() || ThemeSpec.preset(id) != null) return null // custom ids only
        ThemeSpec(
            id = id,
            name = m["name"] ?: "تم دلخواه",
            primary = m["p"]?.toLongOrNull() ?: base.primary,
            accent = m["a"]?.toLongOrNull() ?: base.accent,
            accent2 = m["a2"]?.toLongOrNull() ?: base.accent2,
            bg = m["bg"]?.toLongOrNull() ?: base.bg,
            bg2 = m["bg2"]?.toLongOrNull() ?: base.bg2,
            surface = m["sf"]?.toLongOrNull() ?: base.surface,
            text = m["tx"]?.toLongOrNull() ?: base.text,
            textDim = m["td"]?.toLongOrNull() ?: base.textDim,
            dark = m["dk"] == "1",
            glass = (m["gl"]?.toFloatOrNull() ?: base.glass).coerceIn(0f, 1f),
            corner = (m["co"]?.toIntOrNull() ?: base.corner).coerceIn(8, 32),
            glow = (m["gw"]?.toFloatOrNull() ?: base.glow).coerceIn(0f, 1f),
            fontScale = (m["fs"]?.toFloatOrNull() ?: base.fontScale).coerceIn(0.85f, 1.3f),
            bgStyle = (m["bs"]?.toIntOrNull() ?: 0).coerceIn(0, 3),
            bgBlur = (m["bb"]?.toFloatOrNull() ?: base.bgBlur).coerceIn(0f, 1f),
            bgDarken = (m["bd"]?.toFloatOrNull() ?: base.bgDarken).coerceIn(0f, 1f),
            visStyle = (m["vs"]?.toIntOrNull() ?: 0).coerceIn(0, 2),
            visCover = m["vc"] != "0",
            coverBlend = m["cb"] != "0",
            miniStyle = (m["ms"]?.toIntOrNull() ?: 0).coerceIn(0, 1),
            navStyle = (m["ns"]?.toIntOrNull() ?: 0).coerceIn(0, 1),
            photo = m["ph"] ?: "",
        )
    }.getOrNull()

    fun encodeAll(themes: List<ThemeSpec>): String = themes.joinToString("\n") { encode(it) }

    fun decodeAll(raw: String?): List<ThemeSpec> =
        raw?.lineSequence()?.mapNotNull { decode(it) }?.toList() ?: emptyList()
}

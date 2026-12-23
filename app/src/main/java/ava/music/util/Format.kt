package ava.music.util

import java.util.Locale
import kotlin.math.max

object Format {
    private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

    fun persianDigits(input: String): String =
        input.map { c -> if (c in '0'..'9') FA_DIGITS[c - '0'] else c }.joinToString("")

    /** m:ss (or h:mm:ss) with Persian digits. Negative values clamp to zero. */
    fun duration(ms: Long): String {
        val totalSec = max(0L, ms) / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val raw = if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
        return persianDigits(raw)
    }

    fun count(n: Int): String = persianDigits(n.toString())

    fun minutesSeconds(seconds: Long): String {
        val s = max(0L, seconds)
        return persianDigits(String.format(Locale.US, "%d:%02d", s / 60, s % 60))
    }
}
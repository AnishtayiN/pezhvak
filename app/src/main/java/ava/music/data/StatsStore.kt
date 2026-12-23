package ava.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * On-device listening statistics: play counts, total listening time and
 * per-day listening seconds (last 60 days). No network, no accounts.
 */
class StatsStore(context: Context) {
    private val prefs = context.getSharedPreferences("pezhvak_stats", Context.MODE_PRIVATE)

    private val _plays = MutableStateFlow(decodeCounts(prefs.getString(KEY_PLAYS, null)))
    val plays: StateFlow<Map<Long, Int>> = _plays

    private val _totalSec = MutableStateFlow(prefs.getLong(KEY_TOTAL, 0L))
    val totalSec: StateFlow<Long> = _totalSec

    private val _daily = MutableStateFlow(decodeDaily(prefs.getString(KEY_DAILY, null)))
    val daily: StateFlow<Map<Long, Long>> = _daily // epochDay -> seconds

    fun recordPlay(songId: Long) {
        _plays.value = _plays.value + (songId to ((_plays.value[songId] ?: 0) + 1))
        prefs.edit().putString(KEY_PLAYS, encodeCounts(_plays.value)).apply()
    }

    /** Called with small increments while actually playing. */
    fun addListenSeconds(sec: Long) {
        if (sec <= 0) return
        _totalSec.value += sec
        val today = System.currentTimeMillis() / 86_400_000L
        val d = _daily.value.toMutableMap()
        d[today] = (d[today] ?: 0L) + sec
        val cutoff = today - 60
        val trimmed = d.filterKeys { it >= cutoff }
        _daily.value = trimmed
        prefs.edit()
            .putLong(KEY_TOTAL, _totalSec.value)
            .putString(KEY_DAILY, encodeDaily(trimmed))
            .apply()
    }

    fun topSongs(limit: Int): List<Pair<Long, Int>> =
        _plays.value.entries.sortedByDescending { it.value }.take(limit).map { it.key to it.value }

    fun exportText(): String = buildString {
        appendLine("STATS\t${_totalSec.value}")
        appendLine("PLAYS\t${encodeCounts(_plays.value)}")
        appendLine("DAILY\t${encodeDaily(_daily.value)}")
    }

    fun importText(raw: String) {
        raw.lineSequence().forEach { line ->
            val parts = line.split('\t')
            if (parts.size < 2) return@forEach
            runCatching {
                when (parts[0]) {
                    "STATS" -> { _totalSec.value = parts[1].toLong() }
                    "PLAYS" -> { _plays.value = decodeCounts(parts[1]) }
                    "DAILY" -> { _daily.value = decodeDaily(parts[1]) }
                }
            }
        }
        prefs.edit()
            .putLong(KEY_TOTAL, _totalSec.value)
            .putString(KEY_PLAYS, encodeCounts(_plays.value))
            .putString(KEY_DAILY, encodeDaily(_daily.value))
            .apply()
    }

    companion object {
        private const val KEY_PLAYS = "plays"
        private const val KEY_TOTAL = "total_sec"
        private const val KEY_DAILY = "daily"

        fun encodeCounts(m: Map<Long, Int>): String = m.entries.joinToString(",") { "${it.key}:${it.value}" }
        fun decodeCounts(raw: String?): Map<Long, Int> =
            raw?.split(',')?.mapNotNull {
                val p = it.split(':'); if (p.size == 2) {
                    val k = p[0].toLongOrNull(); val v = p[1].toIntOrNull()
                    if (k != null && v != null) k to v else null
                } else null
            }?.toMap() ?: emptyMap()

        fun encodeDaily(m: Map<Long, Long>): String = m.entries.joinToString(",") { "${it.key}:${it.value}" }
        fun decodeDaily(raw: String?): Map<Long, Long> =
            raw?.split(',')?.mapNotNull {
                val p = it.split(':'); if (p.size == 2) {
                    val k = p[0].toLongOrNull(); val v = p[1].toLongOrNull()
                    if (k != null && v != null) k to v else null
                } else null
            }?.toMap() ?: emptyMap()
    }
}
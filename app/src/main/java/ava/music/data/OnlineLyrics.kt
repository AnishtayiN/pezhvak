package ava.music.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * Free online lyrics from LRCLIB (no key, no account). Synced LRC preferred,
 * plain text as fallback. Results are cached on device; manual/user lyrics
 * always win. Only artist+title+duration are sent — nothing else, ever.
 */
object OnlineLyrics {

    /** Cleans a title/artist for searching: brackets, "feat.", quality tags… Pure. */
    fun cleanQuery(raw: String): String {
        var s = raw
        // drop bracketed chunks: (Official Video), [Remastered], …
        s = s.replace(Regex("\\([^)]*\\)"), " ")
        s = s.replace(Regex("\\[[^]]*]"), " ")
        // common noise words
        s = s.replace(
            Regex(
                "(?i)\\b(official|video|audio|lyrics?|lyric video|music video|hd|hq|4k|remastered|remaster|explicit|version|visualizer|official music)\\b",
            ),
            " ",
        )
        // feat / ft / featuring and everything after
        s = s.replace(Regex("(?i)\\s(feat\\.?|ft\\.?|featuring)\\s.*$"), " ")
        // separators often used as "artist - title (extra)"
        s = s.replace(Regex("[|•ـ_]+"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        return s
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** Blocking network fetch — call on Dispatchers.IO. Null when not found/offline. */
    fun fetch(title: String, artist: String, durationMs: Long): Lyrics? = runCatching {
        val t = cleanQuery(title)
        val a = cleanQuery(artist).takeIf { it.isNotBlank() && it != "خواننده ناشناس" }
        if (t.isBlank()) return null
        // 1) exact /get with duration
        if (a != null && durationMs > 0) {
            val url = "https://lrclib.net/api/get?track_name=${enc(t)}&artist_name=${enc(a)}&duration=${durationMs / 1000}"
            parseSong(httpGetJson(url))?.let { return it }
        }
        // 2) search fallback
        val q = if (a != null) "$t $a" else t
        val arr = httpGetJsonArray("https://lrclib.net/api/search?q=${enc(q)}") ?: return null
        // prefer a synced result with a close duration
        var best: Lyrics? = null
        for (i in 0 until minOf(arr.length(), 6)) {
            val obj = arr.optJSONObject(i) ?: continue
            val l = parseSong(obj) ?: continue
            val d = obj.optDouble("duration", 0.0) * 1000
            if (l.synced && (durationMs <= 0 || kotlin.math.abs(d - durationMs) < 8000)) return l
            if (best == null) best = l
        }
        best
    }.getOrNull()

    private fun parseSong(obj: JSONObject?): Lyrics? {
        if (obj == null) return null
        val synced = obj.optString("syncedLyrics", "")
        if (synced.isNotBlank() && synced != "null") {
            val l = LrcParser.parse(synced)
            if (l.synced) return l.copy(online = true)
        }
        val plain = obj.optString("plainLyrics", "")
        if (plain.isNotBlank() && plain != "null") {
            val l = LrcParser.parse(plain)
            if (l.lines.isNotEmpty()) return l.copy(online = true)
        }
        return null
    }

    private fun connection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 8000
            setRequestProperty("User-Agent", "Pezhvak/6.1.0 (https://github.com/AnishtayiN/pezhvak)")
        }

    private fun httpGetJson(url: String): JSONObject? = runCatching {
        val c = connection(url)
        try {
            if (c.responseCode != 200) null else JSONObject(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }.getOrNull()

    private fun httpGetJsonArray(url: String): JSONArray? = runCatching {
        val c = connection(url)
        try {
            if (c.responseCode != 200) null else JSONArray(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }.getOrNull()
}

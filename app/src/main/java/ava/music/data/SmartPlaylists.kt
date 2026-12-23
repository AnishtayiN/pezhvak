package ava.music.data

/**
 * Smart shuffle: random order that avoids the same artist back-to-back and
 * pushes recently played songs toward the end. Pure & JVM-testable.
 */
object SmartShuffle {
    fun order(songs: List<Song>, recentIds: List<Long>, seed: Long? = null): List<Song> {
        if (songs.size <= 2) return songs.shuffled()
        val rnd = if (seed != null) java.util.Random(seed) else java.util.Random()
        val recent = recentIds.toHashSet()
        val pool = songs.shuffled(rnd).toMutableList()
        // Recently played go later: stable partition with a little randomness.
        val (fresh, heard) = pool.partition { it.id !in recent }
        val candidates = (fresh + heard).toMutableList()
        val result = ArrayList<Song>(songs.size)
        var lastArtist: String? = null
        while (candidates.isNotEmpty()) {
            // If one artist dominates the remainder, spread it out by picking it;
            // otherwise prefer a different artist than the previous track.
            val counts = candidates.groupingBy { it.artist.lowercase() }.eachCount()
            val dominant = counts.maxByOrNull { it.value }
            val mustPickDominant = dominant != null && dominant.value > (candidates.size + 1) / 2
            var pickIdx = -1
            val window = minOf(candidates.size, 8)
            for (i in 0 until window) {
                val artist = candidates[i].artist.lowercase()
                val ok = if (mustPickDominant) artist == dominant!!.key
                else !artist.equals(lastArtist?.lowercase(), false)
                if (ok) { pickIdx = i; break }
            }
            if (pickIdx < 0) pickIdx = 0
            val picked = candidates.removeAt(pickIdx)
            result.add(picked)
            lastArtist = picked.artist
        }
        return result
    }
}

/** Computed smart playlists + duplicate grouping. Pure & JVM-testable. */
object SmartPlaylists {
    const val MOST_PLAYED = "most"
    const val NEWEST = "new"
    const val FORGOTTEN = "lost"
    const val SHORT = "short"
    const val LONG = "long"

    fun labelFa(key: String): String = when (key) {
        MOST_PLAYED -> "پرتکرارترین‌ها"
        NEWEST -> "تازه‌ها"
        FORGOTTEN -> "گمشده‌ها"
        SHORT -> "کوتاه‌ها"
        LONG -> "بلندها"
        else -> "فهرست هوشمند"
    }

    fun compute(key: String, songs: List<Song>, plays: Map<Long, Int>): List<Song> = when (key) {
        MOST_PLAYED -> songs.filter { (plays[it.id] ?: 0) > 0 }.sortedByDescending { plays[it.id] ?: 0 }.take(100)
        NEWEST -> songs.sortedByDescending { it.dateAdded }.take(50)
        FORGOTTEN -> songs.sortedWith(compareBy<Song> { plays[it.id] ?: 0 }.thenBy { it.dateAdded }).take(50)
        SHORT -> songs.filter { it.durationMs in 1..120_000 }.sortedBy { it.durationMs }
        LONG -> songs.filter { it.durationMs > 360_000 }.sortedByDescending { it.durationMs }
        else -> emptyList()
    }

    /**
     * Groups of probable duplicates: same normalized title+artist and duration
     * within 3 seconds. Never deletes anything — review only.
     */
    fun duplicates(songs: List<Song>): List<List<Song>> {
        fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")
        val byKey = songs.groupBy { norm(it.title) + "|" + norm(it.artist) }
        val groups = mutableListOf<List<Song>>()
        for ((_, group) in byKey) {
            if (group.size < 2) continue
            val used = BooleanArray(group.size)
            for (i in group.indices) {
                if (used[i]) continue
                val cluster = mutableListOf(group[i])
                used[i] = true
                for (j in i + 1 until group.size) {
                    if (!used[j] && kotlin.math.abs(group[i].durationMs - group[j].durationMs) <= 3000) {
                        cluster.add(group[j]); used[j] = true
                    }
                }
                if (cluster.size >= 2) groups.add(cluster)
            }
        }
        return groups.sortedByDescending { it.size }
    }
}
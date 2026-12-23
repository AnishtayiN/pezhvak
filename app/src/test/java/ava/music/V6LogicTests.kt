package ava.music

import ava.music.data.BackupCodec
import ava.music.data.LrcParser
import ava.music.data.Playlist
import ava.music.data.SettingsStore
import ava.music.data.SmartPlaylists
import ava.music.data.SmartShuffle
import ava.music.data.Song
import ava.music.data.StatsStore
import ava.music.data.TagStore
import ava.music.util.CropMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesSyncedLines() {
        val l = LrcParser.parse("[00:12.00]Line one\n[00:17.20]Line two\n[00:21.5]Line three")
        assertEquals(3, l.lines.size)
        assertTrue(l.synced)
        assertEquals(12000, l.lines[0].timeMs)
        assertEquals(17200, l.lines[1].timeMs)
        assertEquals(21500, l.lines[2].timeMs)
    }

    @Test
    fun multipleTimestampsAndOffset() {
        val l = LrcParser.parse("[offset:+500]\n[00:10.00][00:30.00]Chorus")
        assertEquals(2, l.lines.size)
        assertEquals(10500, l.lines[0].timeMs)
        assertEquals(30500, l.lines[1].timeMs)
    }

    @Test
    fun skipsMetadataAndSorts() {
        val l = LrcParser.parse("[ar:Artist]\n[ti:Title]\n[00:20.00]B\n[00:05.00]A")
        assertEquals(2, l.lines.size)
        assertEquals("A", l.lines[0].text)
    }

    @Test
    fun plainTextUnsynced() {
        val l = LrcParser.parse("just a line\nanother line")
        assertFalse(l.synced)
        assertEquals(2, l.lines.size)
        assertEquals(-1, LrcParser.activeIndex(l, 5000))
    }

    @Test
    fun activeIndexWalks() {
        val l = LrcParser.parse("[00:01.00]A\n[00:05.00]B\n[00:09.00]C")
        assertEquals(-1, LrcParser.activeIndex(l, 500))
        assertEquals(0, LrcParser.activeIndex(l, 1000))
        assertEquals(1, LrcParser.activeIndex(l, 6000))
        assertEquals(2, LrcParser.activeIndex(l, 60000))
    }

    @Test
    fun serializeRoundTrip() {
        val raw = "[00:12.34]Hello\n[01:02.03]World"
        val l = LrcParser.parse(raw)
        val again = LrcParser.parse(LrcParser.serialize(l))
        assertEquals(l.lines.map { it.timeMs }, again.lines.map { it.timeMs })
        assertEquals(l.lines.map { it.text }, again.lines.map { it.text })
    }

    @Test
    fun emptyAndNull() {
        assertTrue(LrcParser.parse(null).lines.isEmpty())
        assertTrue(LrcParser.parse("").lines.isEmpty())
    }
}

class SmartShuffleTest {
    private fun song(id: Long, artist: String) = Song(id, "t$id", artist, "a", 1, 1000, id)

    @Test
    fun avoidsSameArtistBackToBackWhenPossible() {
        val songs = listOf(
            song(1, "A"), song(2, "A"), song(3, "A"),
            song(4, "B"), song(5, "B"), song(6, "C"),
        )
        repeat(20) { seed ->
            val order = SmartShuffle.order(songs, emptyList(), seed = seed.toLong())
            assertEquals(songs.size, order.size)
            var violations = 0
            for (i in 1 until order.size) {
                if (order[i].artist == order[i - 1].artist) violations++
            }
            // 3xA vs 2xB + 1xC: at least one A-A adjacency is unavoidable, but never more.
            assertTrue("too many adjacencies: $violations", violations <= 1)
        }
    }

    @Test
    fun recentlyPlayedPushedLater() {
        val songs = (1L..10L).map { song(it, "Artist$it") }
        val recent = listOf(1L, 2L, 3L)
        val order = SmartShuffle.order(songs, recent, seed = 42)
        val firstHalf = order.take(5).map { it.id }
        assertTrue(firstHalf.none { it in recent })
    }

    @Test
    fun keepsAllSongs() {
        val songs = (1L..50L).map { song(it, "X${it % 7}") }
        val order = SmartShuffle.order(songs, listOf(5L, 9L))
        assertEquals(songs.map { it.id }.toSet(), order.map { it.id }.toSet())
    }
}

class SmartPlaylistsTest {
    private fun song(id: Long, dur: Long, date: Long) = Song(id, "t$id", "artist", "a", 1, dur, date)

    @Test
    fun shortAndLong() {
        val songs = listOf(song(1, 60_000, 1), song(2, 200_000, 2), song(3, 400_000, 3))
        assertEquals(listOf(1L), SmartPlaylists.compute(SmartPlaylists.SHORT, songs, emptyMap()).map { it.id })
        assertEquals(listOf(3L), SmartPlaylists.compute(SmartPlaylists.LONG, songs, emptyMap()).map { it.id })
    }

    @Test
    fun mostPlayedAndForgotten() {
        val songs = listOf(song(1, 1000, 1), song(2, 1000, 2), song(3, 1000, 3))
        val plays = mapOf(1L to 9, 2L to 2)
        assertEquals(listOf(1L, 2L), SmartPlaylists.compute(SmartPlaylists.MOST_PLAYED, songs, plays).map { it.id })
        assertEquals(3L, SmartPlaylists.compute(SmartPlaylists.FORGOTTEN, songs, plays).first().id)
    }

    @Test
    fun newest() {
        val songs = listOf(song(1, 1000, 100), song(2, 1000, 300), song(3, 1000, 200))
        assertEquals(listOf(2L, 3L, 1L), SmartPlaylists.compute(SmartPlaylists.NEWEST, songs, emptyMap()).map { it.id })
    }

    @Test
    fun duplicatesGroupedByTitleArtistDuration() {
        val a = Song(1, "Baraye", "Shervin", "x", 1, 200_000, 1)
        val b = Song(2, "baraye ", "shervin", "y", 2, 201_500, 2)
        val c = Song(3, "Baraye", "Shervin", "z", 3, 260_000, 3) // different duration
        val d = Song(4, "Other", "Someone", "w", 4, 200_000, 4)
        val groups = SmartPlaylists.duplicates(listOf(a, b, c, d))
        assertEquals(1, groups.size)
        assertEquals(setOf(1L, 2L), groups[0].map { it.id }.toSet())
    }

    @Test
    fun noDuplicatesWhenDistinct() {
        val songs = listOf(Song(1, "A", "X", "a", 1, 1000, 1), Song(2, "B", "Y", "b", 2, 1000, 2))
        assertTrue(SmartPlaylists.duplicates(songs).isEmpty())
    }
}

class CropMathTest {
    @Test
    fun centeredNoZoomCropsCenterSquare() {
        // 1000x500 image in 200px viewport: base scale covers height; crop = middle 500x500
        val (x, y, size) = CropMath.sourceRect(1000, 500, 200, 1f, 0f, 0f)
        assertEquals(250, x)
        assertEquals(0, y)
        assertEquals(500, size)
    }

    @Test
    fun zoomShrinksSourceSquare() {
        val (x, y, size) = CropMath.sourceRect(1000, 1000, 200, 2f, 0f, 0f)
        assertEquals(500, size)
        assertEquals(250, x)
        assertEquals(250, y)
    }

    @Test
    fun panMovesCrop() {
        val (x, _, _) = CropMath.sourceRect(1000, 500, 200, 1f, -40f, 0f)
        assertEquals(350, x) // dragged left → crop moves right in source
    }

    @Test
    fun clampKeepsCover() {
        val (ox, oy) = CropMath.clampOffset(1000, 500, 200, 1f, 9999f, 9999f)
        assertEquals(100f, ox, 0.01f) // (1000*0.4 - 200)/2
        assertEquals(0f, oy, 0.01f)
    }
}

class BackupCodecTest {
    @Test
    fun roundTrip() {
        val p = BackupCodec.Payload(
            playlists = listOf(Playlist(7, "ورزش", listOf(1, 2), 999)),
            favorites = setOf(3L, 4L),
            recentPlayed = listOf(4L, 3L),
            recentSearches = listOf("سلام", "test"),
            settingsLines = listOf("theme=DARK", "crossfade_sec=4"),
            statsText = "STATS\t123\nPLAYS\t1:5",
            tagsText = "TAG\t1\tعنوان\tخواننده\tآلبوم",
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(p))
        assertNotNull(decoded)
        assertEquals(p.playlists, decoded!!.playlists)
        assertEquals(p.favorites, decoded.favorites)
        assertEquals(p.recentPlayed, decoded.recentPlayed)
        assertEquals(p.recentSearches, decoded.recentSearches)
        assertEquals(p.settingsLines, decoded.settingsLines)
        assertTrue(decoded.statsText.contains("PLAYS\t1:5"))
        assertTrue(decoded.tagsText.contains("TAG\t1"))
    }

    @Test
    fun rejectsForeignFiles() {
        assertNull(BackupCodec.decode("not a backup"))
        assertNull(BackupCodec.decode(""))
    }
}

class V6StoreCodecTest {
    @Test
    fun statsCountsRoundTrip() {
        val m = mapOf(1L to 3, 99L to 12)
        assertEquals(m, StatsStore.decodeCounts(StatsStore.encodeCounts(m)))
        assertTrue(StatsStore.decodeCounts(null).isEmpty())
        assertTrue(StatsStore.decodeCounts("garbage").isEmpty())
    }

    @Test
    fun dailyRoundTrip() {
        val m = mapOf(19000L to 60L, 19001L to 120L)
        assertEquals(m, StatsStore.decodeDaily(StatsStore.encodeDaily(m)))
    }

    @Test
    fun tagsRoundTrip() {
        val m = mapOf(5L to TagStore.Tags("عنوان", "خواننده", "آلبوم"))
        assertEquals(m, TagStore.decode(TagStore.encode(m)))
        assertTrue(TagStore.decode(null).isEmpty())
    }

    @Test
    fun extrasRoundTrip() {
        val m = mapOf("crossfade_sec" to "4", "eq_preset" to "rock")
        assertEquals(m, SettingsStore.decodeExtras(SettingsStore.encodeExtras(m)))
    }
}
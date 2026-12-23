package ava.music

import ava.music.data.ExternalPlayback
import ava.music.data.Playlist
import ava.music.data.PlaylistCodec
import ava.music.data.RecentList
import ava.music.data.Song
import ava.music.data.SongSort
import ava.music.data.SortOrder
import ava.music.util.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    @Test
    fun persianDigits() {
        assertEquals("۱۲۳۴۵", Format.persianDigits("12345"))
        assertEquals("سلام ۲۰۲۶", Format.persianDigits("سلام 2026"))
    }

    @Test
    fun duration() {
        assertEquals("۰:۰۰", Format.duration(0))
        assertEquals("۰:۰۵", Format.duration(5_400))
        assertEquals("۳:۰۷", Format.duration(187_000))
        assertEquals("۱:۰۱:۰۱", Format.duration(3_661_000))
        assertEquals("۰:۰۰", Format.duration(-50))
    }

    @Test
    fun minutesSeconds() {
        assertEquals("۱۵:۰۰", Format.minutesSeconds(900))
        assertEquals("۰:۰۹", Format.minutesSeconds(9))
    }
}

class PlaylistCodecTest {
    @Test
    fun roundTrip() {
        val playlists = listOf(
            Playlist(1, "ورزش", listOf(10, 20, 30), 1000),
            Playlist(2, "آرامش", emptyList(), 2000),
        )
        assertEquals(playlists, PlaylistCodec.decode(PlaylistCodec.encode(playlists)))
    }

    @Test
    fun sanitizesSeparators() {
        assertEquals("نام خوب", PlaylistCodec.sanitizeName("نام\tخوب\n"))
        val p = Playlist(1, "a\tb\nc", listOf(5), 0)
        val decoded = PlaylistCodec.decode(PlaylistCodec.encode(listOf(p)))
        assertEquals(1, decoded.size)
        assertEquals("a b c", decoded[0].name)
    }

    @Test
    fun ignoresCorruptLines() {
        val raw = "garbage\n1\tname\t100\t1,2\n\nbroken\tline"
        val decoded = PlaylistCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals(listOf(1L, 2L), decoded[0].songIds)
    }

    @Test
    fun emptyAndNull() {
        assertTrue(PlaylistCodec.decode(null).isEmpty())
        assertTrue(PlaylistCodec.decode("").isEmpty())
        assertTrue(PlaylistCodec.decodeIds(null).isEmpty())
        assertTrue(PlaylistCodec.decodeIdList(null).isEmpty())
        assertTrue(PlaylistCodec.decodeStrings(null).isEmpty())
    }

    @Test
    fun idsRoundTrip() {
        val ids = setOf(1L, 99L, 123456L)
        assertEquals(ids, PlaylistCodec.decodeIds(PlaylistCodec.encodeIds(ids)))
        assertFalse(PlaylistCodec.decodeIds("x,3,y").contains(0))
        assertEquals(setOf(3L), PlaylistCodec.decodeIds("x,3,y"))
    }

    @Test
    fun idListKeepsOrder() {
        val ids = listOf(5L, 1L, 9L, 1L)
        assertEquals(ids, PlaylistCodec.decodeIdList(PlaylistCodec.encodeIdList(ids)))
    }

    @Test
    fun stringsRoundTrip() {
        val items = listOf("شادمهر", "محسن یگانه", "hello world")
        assertEquals(items, PlaylistCodec.decodeStrings(PlaylistCodec.encodeStrings(items)))
    }
}

class RecentListTest {
    @Test
    fun touchMovesToFrontAndDedupes() {
        assertEquals(listOf(3L, 1L, 2L), RecentList.touch(listOf(1, 2, 3), 3))
        assertEquals(listOf(9L, 1L, 2L), RecentList.touch(listOf(1, 2), 9))
    }

    @Test
    fun touchCaps() {
        val long = (1L..20L).toList()
        assertEquals(12, RecentList.touch(long, 99).size)
        assertEquals(99L, RecentList.touch(long, 99).first())
    }

    @Test
    fun touchStringCaseInsensitiveDedupe() {
        assertEquals(listOf("Ali", "sara"), RecentList.touchString(listOf("ali", "sara"), "Ali"))
        assertEquals(listOf("x"), RecentList.touchString(emptyList(), " x "))
        assertEquals(emptyList<String>(), RecentList.touchString(emptyList(), "  "))
    }
}

class SongSortTest {
    private fun song(id: Long, title: String, artist: String, date: Long) =
        Song(id, title, artist, "album", 1, 1000, date)

    private val songs = listOf(
        song(1, "b", "Zed", 300),
        song(2, "A", "alice", 100),
        song(3, "c", "Alice", 200),
    )

    @Test
    fun byTitleCaseInsensitive() {
        assertEquals(listOf(2L, 1L, 3L), SongSort.sort(songs, SortOrder.TITLE).map { it.id })
    }

    @Test
    fun byArtistThenTitle() {
        assertEquals(listOf(2L, 3L, 1L), SongSort.sort(songs, SortOrder.ARTIST).map { it.id })
    }

    @Test
    fun byDateDescending() {
        assertEquals(listOf(1L, 3L, 2L), SongSort.sort(songs, SortOrder.DATE_ADDED).map { it.id })
    }
}

class ExternalPlaybackTest {
    @Test
    fun titleStripsFoldersAndExtension() {
        assertEquals("Baraye", ExternalPlayback.titleFromFileName("/storage/music/Baraye.mp3"))
        assertEquals("Sogand", ExternalPlayback.titleFromFileName("content://x/y/Sogand.FLAC"))
        assertEquals("track one", ExternalPlayback.titleFromFileName("track_one.m4a"))
        assertEquals("song", ExternalPlayback.titleFromFileName("C:\\Windows\\song.wav"))
    }

    @Test
    fun titleFallbacks() {
        assertEquals("آهنگ", ExternalPlayback.titleFromFileName(null))
        assertEquals("آهنگ", ExternalPlayback.titleFromFileName(""))
        assertEquals("آهنگ", ExternalPlayback.titleFromFileName(".mp3"))
        assertEquals("noext", ExternalPlayback.titleFromFileName("noext"))
    }

    private val songs = listOf(
        Song(1, "Baraye", "Shervin", "album", 1, 1000, 1),
        Song(2, "Salam", "Mohsen", "Best", 1, 1000, 2),
    )

    @Test
    fun matchByTitleArtistAlbum() {
        assertEquals(listOf(1L), ExternalPlayback.matchSongs(songs, "baraye").map { it.id })
        assertEquals(listOf(2L), ExternalPlayback.matchSongs(songs, "mohsen").map { it.id })
        assertEquals(listOf(2L), ExternalPlayback.matchSongs(songs, "best").map { it.id })
        assertTrue(ExternalPlayback.matchSongs(songs, "nothing").isEmpty())
    }

    @Test
    fun blankQueryReturnsWholeLibrary() {
        assertEquals(songs, ExternalPlayback.matchSongs(songs, "  "))
    }
}
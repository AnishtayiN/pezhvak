package ava.music

import ava.music.data.BackupCodec
import ava.music.data.LrcParser
import ava.music.data.Lyrics
import ava.music.data.LyricsOverlayLogic
import ava.music.data.LyricsPosition
import ava.music.data.Playlist
import ava.music.data.Prefs
import ava.music.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPositionTest {
    @Test
    fun keysParseExactly() {
        assertEquals(LyricsPosition.ARTWORK, LyricsPosition.fromKey("artwork"))
        assertEquals(LyricsPosition.SECTION, LyricsPosition.fromKey("section"))
        assertEquals(LyricsPosition.OFF, LyricsPosition.fromKey("off"))
    }

    @Test
    fun unknownAndLegacyValuesFallBackToSection() {
        assertEquals(LyricsPosition.SECTION, LyricsPosition.fromKey(null))
        assertEquals(LyricsPosition.SECTION, LyricsPosition.fromKey(""))
        assertEquals(LyricsPosition.SECTION, LyricsPosition.fromKey("garbage"))
        assertEquals(LyricsPosition.SECTION, LyricsPosition.fromKey("ARTWORK"))
        assertEquals(LyricsPosition.SECTION, LyricsPosition.DEFAULT)
    }

    @Test
    fun keysAreUniqueAndLabelsExist() {
        val keys = LyricsPosition.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(LyricsPosition.entries.all { it.labelFa.isNotBlank() && it.hintFa.isNotBlank() })
        assertEquals("روی کاور", LyricsPosition.ARTWORK.labelFa)
        assertEquals("بخش جدا", LyricsPosition.SECTION.labelFa)
        assertEquals("خاموش", LyricsPosition.OFF.labelFa)
    }

    @Test
    fun settingSurvivesExtrasEncodeDecode() {
        // The extras map is what persists across restarts and feeds backup lines.
        val map = mapOf(Prefs.LYRICS_POS to "artwork", Prefs.SPEED to "0.85")
        val decoded = SettingsStore.decodeExtras(SettingsStore.encodeExtras(map))
        assertEquals("artwork", decoded[Prefs.LYRICS_POS])
        assertEquals(LyricsPosition.ARTWORK, LyricsPosition.fromKey(decoded[Prefs.LYRICS_POS]))
    }

    @Test
    fun settingTravelsInBackupAndRestore() {
        val p = BackupCodec.Payload(
            playlists = listOf(Playlist(1, "فهرست", listOf(2), 3)),
            favorites = emptySet(), recentPlayed = emptyList(), recentSearches = emptyList(),
            settingsLines = listOf("${Prefs.LYRICS_POS}=off", "theme=DARK"),
            statsText = "", tagsText = "", themesText = "",
        )
        val d = BackupCodec.decode(BackupCodec.encode(p))!!
        assertTrue(d.settingsLines.contains("${Prefs.LYRICS_POS}=off"))
        assertEquals(
            LyricsPosition.OFF,
            LyricsPosition.fromKey(
                d.settingsLines.first { it.startsWith("${Prefs.LYRICS_POS}=") }.substringAfter('='),
            ),
        )
    }
}

class LyricsOverlayLogicTest {
    @Test
    fun overlayOnlyInArtworkModeWithVisibleSong() {
        assertTrue(LyricsOverlayLogic.shouldShowOverlay(LyricsPosition.ARTWORK, songVisible = true, hiddenByUser = false))
        assertFalse(LyricsOverlayLogic.shouldShowOverlay(LyricsPosition.ARTWORK, songVisible = true, hiddenByUser = true))
        // private + locked song → song is null upstream → never shown
        assertFalse(LyricsOverlayLogic.shouldShowOverlay(LyricsPosition.ARTWORK, songVisible = false, hiddenByUser = false))
        assertFalse(LyricsOverlayLogic.shouldShowOverlay(LyricsPosition.SECTION, songVisible = true, hiddenByUser = false))
        assertFalse(LyricsOverlayLogic.shouldShowOverlay(LyricsPosition.OFF, songVisible = true, hiddenByUser = false))
    }

    @Test
    fun perLineDirection() {
        assertTrue(LyricsOverlayLogic.isRtlLine("در این لحظه"))
        assertTrue(LyricsOverlayLogic.isRtlLine("مرحبا بالعالم"))
        assertTrue(LyricsOverlayLogic.isRtlLine("שלום עולם"))
        assertFalse(LyricsOverlayLogic.isRtlLine("Hello world"))
        assertFalse(LyricsOverlayLogic.isRtlLine("123 … Hello"))
        assertTrue(LyricsOverlayLogic.isRtlLine("۱۲۳ … سلام"))
        assertTrue(LyricsOverlayLogic.isRtlLine("")) // empty follows app default (RTL)
        assertTrue(LyricsOverlayLogic.isRtlLine("♪"))
    }

    @Test
    fun centerIndexShowsFirstLineBeforeStart() {
        val l = LrcParser.parse("[00:05.00]line one\n[00:10.00]line two\n[00:20.00]line three")
        assertEquals(0, LyricsOverlayLogic.centerIndex(l, 0))
        assertEquals(0, LyricsOverlayLogic.centerIndex(l, 4999))
        assertEquals(1, LyricsOverlayLogic.centerIndex(l, 10_000))
        assertEquals(2, LyricsOverlayLogic.centerIndex(l, 25_000))
    }

    @Test
    fun noAutoScrollForPlainOrEmptyLyrics() {
        val plain = Lyrics(listOf(ava.music.data.LyricLine(-1, "just text"), ava.music.data.LyricLine(-1, "more")))
        assertEquals(-1, LyricsOverlayLogic.centerIndex(plain, 50_000))
        assertEquals(-1, LyricsOverlayLogic.centerIndex(Lyrics.EMPTY, 0))
    }
}

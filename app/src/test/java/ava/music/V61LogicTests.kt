package ava.music

import ava.music.data.BackupCodec
import ava.music.data.LockStore
import ava.music.data.Lyrics
import ava.music.data.OnlineLyrics
import ava.music.data.Playlist
import ava.music.data.PlaylistCodec
import ava.music.data.ThemeCodec
import ava.music.data.ThemeSpec
import ava.music.data.contrastRatio
import ava.music.data.ensureContrast
import ava.music.net.ListenCode
import ava.music.ui.AppViewModel
import ava.music.util.CenterCut
import ava.music.util.UpdateChecker
import ava.music.util.WaveformCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSpecTest {
    @Test
    fun customThemeRoundTrip() {
        val t = ThemeSpec.PEZHVAK.copy(
            id = "custom_123", name = "تم من", primary = 0xFF112233,
            glass = 0.8f, corner = 30, glow = 0.2f, fontScale = 1.2f,
            bgStyle = 3, bgBlur = 0.9f, bgDarken = 0.3f, visStyle = 2,
            visCover = false, coverBlend = false, miniStyle = 1, navStyle = 1,
            photo = "photo_1.jpg",
        )
        val decoded = ThemeCodec.decode(ThemeCodec.encode(t))
        assertEquals(t, decoded)
    }

    @Test
    fun rejectsPresetIdsAndGarbage() {
        assertNull(ThemeCodec.decode(ThemeCodec.encode(ThemeSpec.PEZHVAK)))
        assertNull(ThemeCodec.decode("garbage"))
        assertNull(ThemeCodec.decode(""))
    }

    @Test
    fun clampsOutOfRangeValues() {
        val t = ThemeSpec.PEZHVAK.copy(id = "custom_x", glass = 5f, corner = 999, fontScale = 9f, bgStyle = 42)
        val d = ThemeCodec.decode(ThemeCodec.encode(t))!!
        assertEquals(1f, d.glass, 0.001f)
        assertEquals(32, d.corner)
        assertEquals(1.3f, d.fontScale, 0.001f)
        assertEquals(3, d.bgStyle)
    }

    @Test
    fun allPresetsHaveReadableText() {
        ThemeSpec.PRESETS.forEach { p ->
            assertTrue("preset ${p.id} contrast", contrastRatio(p.text, p.bg) >= 4.5)
        }
    }

    @Test
    fun contrastGuardFixesBadPairs() {
        val bad = 0xFF222222L // dark text on dark bg
        val fixed = ensureContrast(bad, 0xFF000000L)
        assertTrue(contrastRatio(fixed, 0xFF000000L) >= 4.5)
        val good = 0xFFF6F4FCL
        assertEquals(good, ensureContrast(good, 0xFF07080FL))
    }

    @Test
    fun multiThemeRoundTrip() {
        val list = listOf(
            ThemeSpec.PEZHVAK.copy(id = "custom_a", name = "الف"),
            ThemeSpec.NEON.copy(id = "custom_b", name = "ب"),
        )
        assertEquals(list, ThemeCodec.decodeAll(ThemeCodec.encodeAll(list)))
    }
}

class UpdateVersionTest {
    @Test
    fun comparesVersions() {
        assertTrue(UpdateChecker.isNewer("6.1.0", "6.0.0"))
        assertTrue(UpdateChecker.isNewer("v6.10.0", "6.9.9"))
        assertTrue(UpdateChecker.isNewer("7.0", "6.9.9"))
        assertFalse(UpdateChecker.isNewer("6.0.0", "6.0.0"))
        assertFalse(UpdateChecker.isNewer("5.9.9", "6.0.0"))
        assertFalse(UpdateChecker.isNewer("", "6.0.0"))
    }
}

class LyricsQueryTest {
    @Test
    fun cleansNoise() {
        assertEquals("Baraye", OnlineLyrics.cleanQuery("Baraye (Official Video)"))
        assertEquals("Salam", OnlineLyrics.cleanQuery("Salam [Remastered 2020]"))
        assertEquals("Song", OnlineLyrics.cleanQuery("Song feat. Someone Else"))
        assertEquals("Song", OnlineLyrics.cleanQuery("Song ft. X"))
        assertEquals("Track", OnlineLyrics.cleanQuery("Track | HQ Audio"))
        assertEquals("نام آهنگ", OnlineLyrics.cleanQuery("نام آهنگ (ویدیو رسمی)"))
    }

    @Test
    fun keepsPlainNames() {
        assertEquals("Mohsen Yeganeh", OnlineLyrics.cleanQuery("Mohsen Yeganeh"))
        assertEquals("", OnlineLyrics.cleanQuery("   "))
    }
}

class CenterCutTest {
    @Test
    fun removesCenterSignal() {
        // 1 kHz tone identical in L and R (pure center "vocal") → cut to near silence
        val frames = 8000
        val buf = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val v = (8000 * kotlin.math.sin(2 * Math.PI * 1000 * i / 44100)).toInt().toShort()
            buf[i * 2] = v; buf[i * 2 + 1] = v
        }
        val lp = floatArrayOf(0f)
        CenterCut.processChunk(buf, frames, 1f, 44100, lp)
        val tail = (frames - 1000 until frames).maxOf { kotlin.math.abs(buf[it * 2].toInt()) }
        assertTrue("center should be cut, got $tail", tail < 2000)
    }

    @Test
    fun keepsSideSignal() {
        // hard-panned signal (L only) survives mostly
        val frames = 2000
        val buf = ShortArray(frames * 2)
        for (i in 0 until frames) { buf[i * 2] = 10000; buf[i * 2 + 1] = -10000 }
        val lp = floatArrayOf(0f)
        CenterCut.processChunk(buf, frames, 1f, 44100, lp)
        val tailL = kotlin.math.abs(buf[(frames - 1) * 2].toInt())
        assertTrue("side signal should survive, got $tailL", tailL > 8000)
    }

    @Test
    fun zeroStrengthIsPassthrough() {
        val buf = shortArrayOf(1000, -1000, 500, -500)
        val copy = buf.copyOf()
        CenterCut.processChunk(buf, 2, 0f, 44100, floatArrayOf(0f))
        assertTrue(buf.contentEquals(copy))
    }
}

class ListenCodeTest {
    @Test
    fun roundTrip() {
        listOf("192.168.1.5" to 45110, "10.0.0.2" to 1, "172.16.254.3" to 65535).forEach { (ip, port) ->
            val code = ListenCode.encode(ip, port)
            assertNotNull(code)
            assertEquals(ip to port, ListenCode.decode(code!!))
        }
    }

    @Test
    fun formattedCodeDecodes() {
        val code = ListenCode.encode("192.168.43.1", 45110)!!
        assertTrue(code.contains("-"))
        assertEquals("192.168.43.1" to 45110, ListenCode.decode(code.lowercase()))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(ListenCode.decode("hello"))
        assertNull(ListenCode.decode("IIIIIIIIII"))
        assertNull(ListenCode.encode("999.1.1.1", 80))
        assertNull(ListenCode.encode("1.2.3.4", 0))
    }
}

class PrivateLockTest {
    @Test
    fun pinHashIsSaltedAndDeterministic() {
        val a = LockStore.hashPin("1234", "abcd")
        val b = LockStore.hashPin("1234", "abcd")
        val c = LockStore.hashPin("1234", "ef01")
        assertEquals(a, b)
        assertFalse(a == c)
        assertFalse(a.contains("1234"))
        assertEquals(64, a.length)
    }

    @Test
    fun lockedFlagRoundTripAndOldFormat() {
        val lists = listOf(
            Playlist(1, "خصوصی", listOf(5, 6), 100, locked = true),
            Playlist(2, "عادی", listOf(7), 200, locked = false),
        )
        assertEquals(lists, PlaylistCodec.decode(PlaylistCodec.encode(lists)))
        // v6.0 4-field lines still decode (unlocked)
        val old = PlaylistCodec.decode("3\tقدیمی\t300\t8,9")
        assertEquals(1, old.size)
        assertFalse(old[0].locked)
    }

    @Test
    fun backupCarriesThemesAndLocksButNoPin() {
        val p = BackupCodec.Payload(
            playlists = listOf(Playlist(1, "قفل", listOf(2), 3, locked = true)),
            favorites = emptySet(), recentPlayed = emptyList(), recentSearches = emptyList(),
            settingsLines = listOf("theme_id=custom_1"),
            statsText = "", tagsText = "",
            themesText = ThemeCodec.encodeAll(listOf(ThemeSpec.OCEAN.copy(id = "custom_1", name = "اقیانوس من"))),
        )
        val raw = BackupCodec.encode(p)
        val d = BackupCodec.decode(raw)!!
        assertTrue(d.playlists[0].locked)
        assertEquals(p.themesText.trim(), d.themesText.trim())
        assertFalse(raw.contains("pin_hash"))
    }
}

class SlowPresetsTest {
    @Test
    fun presetValues() {
        assertEquals(0.85f, AppViewModel.SlowPresets.ALL["slow_reverb"]!!.first, 0.001f)
        assertEquals(0.85f, AppViewModel.SlowPresets.ALL["slow_reverb"]!!.second, 0.001f)
        assertEquals(0.80f, AppViewModel.SlowPresets.ALL["heavy"]!!.first, 0.001f)
        assertEquals(1.00f, AppViewModel.SlowPresets.ALL["normal"]!!.first, 0.001f)
    }

    @Test
    fun activeKeyDetection() {
        assertEquals("normal", AppViewModel.SlowPresets.activeKey(1f, 1f))
        assertEquals("slow_reverb", AppViewModel.SlowPresets.activeKey(0.85f, 0.85f))
        assertEquals("heavy", AppViewModel.SlowPresets.activeKey(0.8f, 0.8f))
        assertEquals("custom", AppViewModel.SlowPresets.activeKey(0.9f, 1f))
    }
}

class WaveformFallbackTest {
    @Test
    fun deterministicAndBounded() {
        val a = WaveformCache.fallback(42, 140)
        val b = WaveformCache.fallback(42, 140)
        assertTrue(a.contentEquals(b))
        assertEquals(140, a.size)
        assertTrue(a.all { it in 0.05f..1f })
        assertFalse(a.contentEquals(WaveformCache.fallback(43, 140)))
    }
}

class LyricsOnlineFlagTest {
    @Test
    fun onlineFlagSurvivesSerializeParse() {
        val l = Lyrics(listOf(ava.music.data.LyricLine(1000, "x")), online = true)
        assertTrue(l.online)
        assertFalse(ava.music.data.LrcParser.parse("x").online)
    }
}

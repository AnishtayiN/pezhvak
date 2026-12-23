package ava.music.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import ava.music.data.Prefs
import ava.music.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Process-wide audio effects bound to the player's audio session.
 * Everything is created lazily (only when actually enabled) and every call is
 * crash-proof: unsupported devices simply report unavailable.
 */
object AudioEffects {

    data class EqInfo(
        val bandCount: Int,
        val freqsHz: List<Int>,
        val minMb: Int,
        val maxMb: Int,
    )

    private var sessionId: Int = -1
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null
    private var lastSettings: SettingsStore? = null

    private val _info = MutableStateFlow<EqInfo?>(null)
    val info: StateFlow<EqInfo?> = _info

    private val _levels = MutableStateFlow<List<Int>>(emptyList())
    val levels: StateFlow<List<Int>> = _levels

    private val _available = MutableStateFlow(true)
    val available: StateFlow<Boolean> = _available

    /** Persian preset key -> gain curve in dB across 5 reference bands. */
    val PRESETS_DB: Map<String, List<Int>> = mapOf(
        "pop" to listOf(-1, 2, 4, 3, -1),
        "rock" to listOf(4, 2, -1, 2, 4),
        "classical" to listOf(3, 2, 0, 2, 3),
        "bass" to listOf(7, 5, 1, 0, 0),
        "vocal" to listOf(-2, 0, 3, 4, 2),
    )

    fun presetLabelFa(key: String): String = when (key) {
        "pop" -> "پاپ"
        "rock" -> "راک"
        "classical" -> "کلاسیک"
        "bass" -> "بیس قوی"
        "vocal" -> "آواز"
        else -> "دستی"
    }

    /** Called by PlaybackService with the ExoPlayer audio session id. */
    fun attach(id: Int) {
        sessionId = id
        lastSettings?.let { apply(it) }
    }

    fun apply(settings: SettingsStore) {
        lastSettings = settings
        if (sessionId < 0) return
        val eqOn = settings.extraBool(Prefs.EQ_ENABLED, false)
        val bassStrength = settings.extraInt(Prefs.BASS_BOOST, 0)
        val virtStrength = settings.extraInt(Prefs.VIRTUALIZER, 0)
        val loudGain = settings.extraInt(Prefs.LOUDNESS, 0)

        runCatching {
            if (eqOn) {
                val e = eq ?: Equalizer(0, sessionId).also { eq = it }
                e.enabled = true
                publishInfo(e)
                val bands = e.numberOfBands.toInt()
                val preset = settings.extra(Prefs.EQ_PRESET, "manual")
                val gains = PRESETS_DB[preset]
                val range = e.bandLevelRange
                for (b in 0 until bands) {
                    val mb = if (gains != null) {
                        val ref = b * (gains.size - 1) / maxOf(1, bands - 1)
                        gains[ref] * 100
                    } else {
                        settings.extra(Prefs.EQ_BANDS, "").split(',').getOrNull(b)?.toIntOrNull() ?: 0
                    }
                    e.setBandLevel(b.toShort(), mb.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
                _levels.value = (0 until bands).map { e.getBandLevel(it.toShort()).toInt() }
            } else {
                eq?.enabled = false
            }
        }.onFailure { _available.value = false }

        runCatching {
            if (bassStrength > 0) {
                val b = bass ?: BassBoost(0, sessionId).also { bass = it }
                b.enabled = true
                if (b.strengthSupported) b.setStrength(bassStrength.toShort())
            } else bass?.enabled = false
        }
        runCatching {
            if (virtStrength > 0) {
                val v = virt ?: Virtualizer(0, sessionId).also { virt = it }
                v.enabled = true
                if (v.strengthSupported) v.setStrength(virtStrength.toShort())
            } else virt?.enabled = false
        }
        runCatching {
            if (loudGain > 0) {
                val l = loud ?: LoudnessEnhancer(sessionId).also { loud = it }
                l.enabled = true
                l.setTargetGain(loudGain)
            } else loud?.enabled = false
        }
    }

    /** Live manual band change from the EQ screen. */
    fun setBand(band: Int, millibel: Int, settings: SettingsStore) {
        runCatching {
            val e = eq ?: return
            val range = e.bandLevelRange
            e.setBandLevel(band.toShort(), millibel.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            val bands = e.numberOfBands.toInt()
            val levels = (0 until bands).map { e.getBandLevel(it.toShort()).toInt() }
            _levels.value = levels
            settings.setExtra(Prefs.EQ_BANDS, levels.joinToString(","))
            settings.setExtra(Prefs.EQ_PRESET, "manual")
        }
    }

    private fun publishInfo(e: Equalizer) {
        if (_info.value != null) return
        runCatching {
            val bands = e.numberOfBands.toInt()
            _info.value = EqInfo(
                bandCount = bands,
                freqsHz = (0 until bands).map { e.getCenterFreq(it.toShort()) / 1000 },
                minMb = e.bandLevelRange[0].toInt(),
                maxMb = e.bandLevelRange[1].toInt(),
            )
        }
    }

    fun release() {
        runCatching { eq?.release() }; eq = null
        runCatching { bass?.release() }; bass = null
        runCatching { virt?.release() }; virt = null
        runCatching { loud?.release() }; loud = null
        _info.value = null
        _levels.value = emptyList()
        sessionId = -1
    }
}
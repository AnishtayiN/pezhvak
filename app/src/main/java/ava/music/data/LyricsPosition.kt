package ava.music.data

/**
 * Where lyrics appear on the Now Playing screen (v6.2).
 * Pure data + helpers — JVM-testable, persisted in the settings extras map
 * (so it survives restarts and travels in backup/restore automatically).
 */
enum class LyricsPosition(val key: String, val labelFa: String, val hintFa: String) {
    /** Synced lyrics overlaid on the album artwork. */
    ARTWORK("artwork", "روی کاور", "متن هم‌زمان روی کاور آهنگ؛ ضربه روی هر خط = رفتن به همان لحظه"),

    /** The existing separate lyrics sheet with full-screen mode (unchanged). */
    SECTION("section", "بخش جدا", "بخش جداگانه متن با نمای تمام‌صفحه، هایلایت و ضربه برای جابه‌جایی"),

    /** No lyrics on Now Playing. */
    OFF("off", "خاموش", "متن آهنگ در صفحه پخش نشان داده نمی‌شود");

    companion object {
        /** Default keeps the v6.1 behavior: the separate lyrics section. */
        val DEFAULT = SECTION

        /** Unknown/legacy values always fall back to the default. */
        fun fromKey(key: String?): LyricsPosition =
            entries.find { it.key == key } ?: DEFAULT
    }
}

/** Pure helpers for the on-artwork lyrics overlay. */
object LyricsOverlayLogic {

    /**
     * The overlay is drawn only when the mode is ARTWORK, the song is visible
     * (private + locked songs are null upstream) and the user hasn't hidden it
     * with the quick toggle.
     */
    fun shouldShowOverlay(position: LyricsPosition, songVisible: Boolean, hiddenByUser: Boolean): Boolean =
        position == LyricsPosition.ARTWORK && songVisible && !hiddenByUser

    /**
     * Per-line direction: Persian/Arabic/Hebrew lines are RTL, Latin lines LTR.
     * Uses the first strongly-directional character; neutral digits/symbols
     * are skipped. Empty lines follow the app default (RTL).
     */
    fun isRtlLine(text: String): Boolean {
        for (c in text) {
            when (Character.getDirectionality(c)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                -> return true
                Character.DIRECTIONALITY_LEFT_TO_RIGHT,
                -> return false
                else -> {}
            }
        }
        return true
    }

    /**
     * Index of the line the overlay should keep centered. Before the first
     * synced line starts, show the first line (index 0) so the area is never
     * blank; unsynced lyrics have no active line (-1 → no auto-scroll).
     */
    fun centerIndex(lyrics: Lyrics, positionMs: Long): Int {
        if (!lyrics.synced || lyrics.lines.isEmpty()) return -1
        return LrcParser.activeIndex(lyrics, positionMs).coerceAtLeast(0)
    }
}

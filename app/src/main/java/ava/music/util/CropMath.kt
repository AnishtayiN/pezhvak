package ava.music.util

import kotlin.math.min
import kotlin.math.roundToInt

/** Pure crop geometry for the square cover cropper — JVM-testable. */
object CropMath {

    /**
     * Source-square in bitmap pixels for a square viewport of [viewPx],
     * user zoom [scale] (≥1) and pan [offsetX]/[offsetY] in viewport pixels.
     * Returns [x, y, size].
     */
    fun sourceRect(bmpW: Int, bmpH: Int, viewPx: Int, scale: Float, offsetX: Float, offsetY: Float): IntArray {
        val base = viewPx / min(bmpW, bmpH).toFloat()
        val s = base * scale.coerceAtLeast(1f)
        val dispW = bmpW * s
        val dispH = bmpH * s
        val left = (viewPx - dispW) / 2f + offsetX
        val top = (viewPx - dispH) / 2f + offsetY
        val size = (viewPx / s).coerceAtMost(min(bmpW, bmpH).toFloat())
        val x = (-left / s).coerceIn(0f, bmpW - size)
        val y = (-top / s).coerceIn(0f, bmpH - size)
        return intArrayOf(x.roundToInt(), y.roundToInt(), size.roundToInt())
    }

    /** Clamp pan so the image always covers the square viewport. */
    fun clampOffset(bmpW: Int, bmpH: Int, viewPx: Int, scale: Float, offsetX: Float, offsetY: Float): Pair<Float, Float> {
        val base = viewPx / min(bmpW, bmpH).toFloat()
        val s = base * scale.coerceAtLeast(1f)
        val maxX = ((bmpW * s - viewPx) / 2f).coerceAtLeast(0f)
        val maxY = ((bmpH * s - viewPx) / 2f).coerceAtLeast(0f)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }
}
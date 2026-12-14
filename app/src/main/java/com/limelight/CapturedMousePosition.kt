package com.limelight

import kotlin.math.roundToInt

/** Normalized coordinates survive changes to the stream view and retain subpixel motion. */
internal class CapturedMousePosition {
    private var x = 0.5f
    private var y = 0.5f

    fun move(dx: Float, dy: Float, width: Int, height: Int) {
        if (width > 1) x = (x + dx / (width - 1)).coerceIn(0f, 1f)
        if (height > 1) y = (y + dy / (height - 1)).coerceIn(0f, 1f)
    }

    fun pixelX(width: Int) = (x * (width - 1)).roundToInt()
    fun pixelY(height: Int) = (y * (height - 1)).roundToInt()
}

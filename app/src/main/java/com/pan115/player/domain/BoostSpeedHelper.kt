package com.pan115.player.domain

/**
 * Pure helper for long-press speed boost calculation and horizontal slide step adjustment.
 */
object BoostSpeedHelper {

    val AVAILABLE_BOOST_SPEEDS = listOf(1.5f, 2.0f, 3.0f, 4.0f)

    fun resolveBoostSpeed(
        baseBoostSpeed: Float,
        horizontalDragPx: Float,
        stepThresholdPx: Float = 180f
    ): Float {
        val baseIndex = AVAILABLE_BOOST_SPEEDS.indexOfFirst { it == baseBoostSpeed }
            .takeIf { it >= 0 } ?: 1 // default 2.0f
        if (stepThresholdPx <= 0f) return AVAILABLE_BOOST_SPEEDS[baseIndex]
        val stepDelta = (horizontalDragPx / stepThresholdPx).toInt()
        val nextIndex = (baseIndex + stepDelta).coerceIn(0, AVAILABLE_BOOST_SPEEDS.lastIndex)
        return AVAILABLE_BOOST_SPEEDS[nextIndex]
    }

    fun formatSpeed(speed: Float): String =
        if (speed == speed.toLong().toFloat()) "${speed.toInt()}.0x" else "${speed}x"
}

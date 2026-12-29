package com.hot20s.launcher.data

/**
 * Turns the Aim Shake and Touch Response sliders (0..10 each) into one balanced
 * Free Fire MAX sensitivity set. The launcher cannot write these values into the
 * game itself, so the guide shows them for the user to enter in Free Fire MAX.
 */
data class FreeFireTune(
    val general: Int,
    val redDot: Int,
    val scope2x: Int,
    val scope4x: Int,
    val awm: Int,
    val freeLook: Int,
    val aimPrecision: String
) {
    fun sensitivityText(): String =
        "General $general, Red Dot $redDot, 2x Scope $scope2x, 4x Scope $scope4x, AWM Scope $awm, Free Look $freeLook"

    companion object {
        const val DEFAULT_AIM_SHAKE = 5
        const val DEFAULT_TOUCH_RESPONSE = 5

        private const val MIN_VALUE = 0
        private const val MAX_VALUE = 200

        fun of(aimShake: Int, touchResponse: Int): FreeFireTune {
            val shake = aimShake.coerceIn(0, 10)
            val touch = touchResponse.coerceIn(0, 10)
            // Touch Response moves every sensitivity slider together.
            val touchDelta = (touch - 5) * 5
            // Aim Shake trims the scoped sliders only (2x, 4x, AWM, Free Look).
            val shakeDelta = (shake - 5) * 4
            fun clamp(value: Int) = value.coerceIn(MIN_VALUE, MAX_VALUE)
            return FreeFireTune(
                general = clamp(185 + touchDelta),
                redDot = clamp(175 + touchDelta),
                scope2x = clamp(165 + touchDelta + shakeDelta),
                scope4x = clamp(155 + touchDelta + shakeDelta),
                awm = clamp(100 + touchDelta + shakeDelta),
                freeLook = clamp(140 + touchDelta + shakeDelta),
                aimPrecision = if (shake <= 4) "Precise on Scope" else "Full Control"
            )
        }
    }
}

package com.stepplayer.turbo

import kotlin.math.roundToInt

/** معادلات أداة HTML كما هي. */
object SensitivityCalculator {
    fun compute(base: Int, factor: Double, min: Int, max: Int): Int =
        (base * factor).roundToInt().coerceIn(min, max)

    fun snapHz(fps: Float): Int = when {
        fps >= 132 -> 144
        fps >= 105 -> 120
        fps >= 76 -> 90
        else -> 60
    }
}

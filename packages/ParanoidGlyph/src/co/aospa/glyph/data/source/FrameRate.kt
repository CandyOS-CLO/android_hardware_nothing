/*
 * SPDX-FileCopyrightText: Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.glyph.data.source

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The rate the csv animations are drawn at, to match the sound they go with. */
private const val ANIMATION_RATE = 60

/**
 * Repeats frames so that an animation lasts as long as its sound when each is shown for [period].
 *
 * The lights only keep time in whole milliseconds, which a 60th of a second is not.
 */
internal fun <T> List<T>.pacedTo(period: Duration): List<T> {
    val step = period / 1.seconds * ANIMATION_RATE
    return List((size / step).roundToInt()) { this[(it * step).roundToInt().coerceAtMost(lastIndex)] }
}

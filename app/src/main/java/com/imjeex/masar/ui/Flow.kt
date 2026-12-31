package com.imjeex.masar.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * How one page gives way to another: as a sheet of paper is laid down, quick at first and slower and slower until it rests. The curves and the two patterns are those of
 * Material 3: "shared axis" for a step deeper or back, "fade through" for another part of the app. Kept short, for he turns pages all day.
 */
object Flow {
    /** What comes in slows down until it rests; what goes out leaves without being looked after. */
    val rest = CubicBezierEasing(.05f, .7f, .1f, 1f); val leave = CubicBezierEasing(.3f, 0f, .8f, .15f)
    private const val IN = 420; private const val OUT = 140
    /** A step deeper comes from the left, as the next page of an Arabic book does; a step back from the right. */
    fun along(deeper: Boolean): ContentTransform { val by = if (deeper) -1 else 1
        return (fadeIn(tween(IN - OUT, OUT / 2, rest)) + slideInHorizontally(tween(IN, 0, rest)) { it / 10 * by }) togetherWith (fadeOut(tween(OUT, 0, leave)) + slideOutHorizontally(tween(IN, 0, rest)) { -it / 10 * by }) }
    fun across(): ContentTransform = (fadeIn(tween(IN - OUT, OUT, rest)) + scaleIn(tween(IN - OUT, OUT, rest), .97f)) togetherWith fadeOut(tween(OUT, 0, leave))
}

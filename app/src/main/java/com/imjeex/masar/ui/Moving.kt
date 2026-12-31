package com.imjeex.masar.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex

/** An order that his finger is changing: it is seen at once, and written when he lets go. */
@Stable
class Moving(start: List<Long>, private val tick: (HapticFeedbackType) -> Unit) {
    var ids by mutableStateOf(start); private set
    private var was = start; internal var done: (List<Long>) -> Unit = {}
    fun move(from: Any?, to: Any?) { val a = ids.indexOf(from); val b = ids.indexOf(to); if (a >= 0 && b >= 0 && a != b) { ids = ids.toMutableList().apply { add(b, removeAt(a)) }; tick(HapticFeedbackType.SegmentFrequentTick) } }
    fun taken() { was = ids; tick(HapticFeedbackType.GestureThresholdActivate) }
    fun let() { tick(HapticFeedbackType.GestureEnd); if (ids != was) { was = ids; done(ids) } }
    /** One place earlier or later, for one who cannot drag. */
    fun step(id: Long, by: Int): Boolean { val a = ids.indexOf(id); val b = a + by; if (a < 0 || b !in ids.indices) return false; was = ids; move(id, ids[b]); let(); return true }
}

/** [now]: the order as it is kept. */
@Composable
fun rememberMoving(now: List<Long>, onOrder: (List<Long>) -> Unit): Moving { val feel = LocalHapticFeedback.current; val m = remember(now) { Moving(now) { feel.performHapticFeedback(it) } }; val f by rememberUpdatedState(onOrder); m.done = { f(it) }; return m }

/** Held by the finger it is lifted a little off the others, as a piece of paper is. */
@Composable
fun Modifier.held(on: Boolean): Modifier { val s by animateFloatAsState(if (on) 1f else 0f, tween(220, 0, Flow.rest), label = "held"); return zIndex(if (on) 1f else 0f).graphicsLayer { scaleX = 1f + .04f * s; scaleY = scaleX; rotationZ = -1.2f * s } }

/** The same for a screen that is listened to. */
fun Modifier.steps(m: Moving, id: Long): Modifier = semantics { customActions = listOfNotNull(if (m.ids.firstOrNull() != id) CustomAccessibilityAction("قدّمه") { m.step(id, -1) } else null, if (m.ids.lastOrNull() != id) CustomAccessibilityAction("أخّره") { m.step(id, 1) } else null) }

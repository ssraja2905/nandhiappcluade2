package com.example.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Unobtrusive horizontal swipe detector that observes unconsumed pointer events in [PointerEventPass.Final]
 * so nested horizontal carousels, chip strips, and maps continue to scroll/pan normally while
 * full-screen left/right swipes switch tabs cleanly.
 */
fun Modifier.swipeToSwitchTab(
  enabled: Boolean = true,
  onSwipeLeftToNext: () -> Unit,
  onSwipeRightToPrevious: () -> Unit
): Modifier = if (!enabled) {
  this
} else {
  this.pointerInput(onSwipeLeftToNext, onSwipeRightToPrevious) {
    val minSwipePx = 72.dp.toPx()
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      var totalDx = 0f
      var totalDy = 0f
      var lastX = down.position.x
      var lastY = down.position.y
      var blockedByChild = false
      var pointerCountExceeded = false

      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        if (event.changes.size > 1) {
          pointerCountExceeded = true
          break
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
        if (!change.pressed) {
          break
        }
        if (change.isConsumed) {
          blockedByChild = true
        }
        totalDx += change.position.x - lastX
        totalDy += change.position.y - lastY
        lastX = change.position.x
        lastY = change.position.y
      }

      if (!blockedByChild && !pointerCountExceeded &&
        abs(totalDx) >= minSwipePx &&
        abs(totalDx) > abs(totalDy) * 1.4f
      ) {
        if (totalDx < 0f) {
          onSwipeLeftToNext()
        } else {
          onSwipeRightToPrevious()
        }
      }
    }
  }
}

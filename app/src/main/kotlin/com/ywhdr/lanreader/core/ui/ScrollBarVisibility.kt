package com.ywhdr.lanreader.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure threshold-based scroll direction tracker for hide-on-scroll navigation chrome.
 *
 * Follows Material 3 Navigation Bar guidelines:
 * - Hides after a deliberate downward scroll ([hideThresholdPx]) on scrollable content.
 * - Reappears promptly after an upward scroll ([showThresholdPx]) or when back at the top.
 * - Never hides on non-scrollable short lists.
 */
class ScrollDirectionTracker(
  private val hideThresholdPx: Float,
  private val showThresholdPx: Float,
  initialVisible: Boolean = true,
) {
  var isVisible: Boolean = initialVisible
    private set

  private var accumulatedDeltaPx: Float = 0f

  fun reset(visible: Boolean = true) {
    isVisible = visible
    accumulatedDeltaPx = 0f
  }

  fun syncVisibility(visible: Boolean) {
    if (isVisible != visible) {
      isVisible = visible
      accumulatedDeltaPx = 0f
    }
  }

  /**
   * Processes a vertical user scroll delta (`deltaY < 0` means scrolling down through content,
   * `deltaY > 0` means scrolling back up toward the top).
   *
   * @return The new visibility state if it changed, or `null` if unchanged.
   */
  fun onVerticalDelta(
    deltaY: Float,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
  ): Boolean? {
    if (!canScrollBackward && !canScrollForward) {
      accumulatedDeltaPx = 0f
      if (!isVisible) {
        isVisible = true
        return true
      }
      return null
    }

    if (!canScrollBackward && deltaY >= 0f) {
      accumulatedDeltaPx = 0f
      if (!isVisible) {
        isVisible = true
        return true
      }
      return null
    }

    if (deltaY < 0f) {
      // Scrolling down through list content
      if (accumulatedDeltaPx > 0f) accumulatedDeltaPx = 0f
      accumulatedDeltaPx += deltaY
      if (isVisible && accumulatedDeltaPx <= -hideThresholdPx && canScrollForward) {
        isVisible = false
        accumulatedDeltaPx = 0f
        return false
      }
    } else if (deltaY > 0f) {
      // Scrolling back up toward the top
      if (accumulatedDeltaPx < 0f) accumulatedDeltaPx = 0f
      accumulatedDeltaPx += deltaY
      if (!isVisible && accumulatedDeltaPx >= showThresholdPx) {
        isVisible = true
        accumulatedDeltaPx = 0f
        return true
      }
    }
    return null
  }
}

@Composable
fun rememberScrollBarNestedScrollConnection(
  enabled: Boolean,
  isVisible: Boolean,
  canScrollBackward: () -> Boolean,
  canScrollForward: () -> Boolean,
  onVisibilityChange: (visible: Boolean) -> Unit,
  hideThreshold: Dp = 36.dp,
  showThreshold: Dp = 20.dp,
): NestedScrollConnection {
  val density = LocalDensity.current
  val hideThresholdPx = with(density) { hideThreshold.toPx() }
  val showThresholdPx = with(density) { showThreshold.toPx() }

  val tracker = remember(hideThresholdPx, showThresholdPx) {
    ScrollDirectionTracker(
      hideThresholdPx = hideThresholdPx,
      showThresholdPx = showThresholdPx,
      initialVisible = isVisible,
    )
  }

  val enabledState = rememberUpdatedState(enabled)
  val canScrollBackwardState = rememberUpdatedState(canScrollBackward)
  val canScrollForwardState = rememberUpdatedState(canScrollForward)
  val onVisibilityChangeState = rememberUpdatedState(onVisibilityChange)

  LaunchedEffect(isVisible) {
    tracker.syncVisibility(isVisible)
  }

  LaunchedEffect(enabled) {
    if (!enabled) {
      tracker.reset(visible = true)
      onVisibilityChangeState.value(true)
    }
  }

  return remember(tracker) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!enabledState.value || source != NestedScrollSource.UserInput) {
          return Offset.Zero
        }
        val deltaY = available.y
        if (deltaY == 0f) return Offset.Zero

        val newVisibility = tracker.onVerticalDelta(
          deltaY = deltaY,
          canScrollBackward = canScrollBackwardState.value(),
          canScrollForward = canScrollForwardState.value(),
        )
        if (newVisibility != null) {
          onVisibilityChangeState.value(newVisibility)
        }
        return Offset.Zero
      }
    }
  }
}

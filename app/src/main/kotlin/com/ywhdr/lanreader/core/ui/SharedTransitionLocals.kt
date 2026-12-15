package com.ywhdr.lanreader.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private val CoverShapeDefault = RoundedCornerShape(14.dp)

/**
 * Applies a Material 3 shared-element container transition to a manga cover so opening a detail
 * screen expands smoothly from the tapped card and pressing Back returns cleanly to its origin.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCoverElement(
  transitionKey: String?,
  clipShape: Shape = CoverShapeDefault,
): Modifier {
  if (transitionKey.isNullOrBlank()) return this
  val sharedScope = LocalSharedTransitionScope.current ?: return this
  val animatedScope = LocalAnimatedVisibilityScope.current ?: return this
  return with(sharedScope) {
    this@sharedCoverElement.sharedElement(
      sharedContentState = rememberSharedContentState(key = "cover_$transitionKey"),
      animatedVisibilityScope = animatedScope,
      boundsTransform = { _, _ ->
        spring(
          dampingRatio = 0.88f,
          stiffness = Spring.StiffnessMediumLow,
        )
      },
      clipInOverlayDuringTransition = OverlayClip(clipShape),
    )
  }
}

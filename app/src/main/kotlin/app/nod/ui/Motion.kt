package app.nod.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

val Settle = CubicBezierEasing(.2f, 0f, 0f, 1f)

// Going back mirrors the push, so the direction shows where you came from.
fun push(forward: Boolean, distance: Int): ContentTransform =
    slideInHorizontally(tween(360, easing = Settle)) { if (forward) distance else -distance } +
        fadeIn(tween(360, easing = Settle)) togetherWith fadeOut(snap())

// Screen sections rise into place one after another; index is the section's position from the top.
@Composable
fun Modifier.rise(index: Int): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, tween(420, index * 40, Settle)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 6.dp.toPx()
        // The default strategy clips to the section's bounds, which would cut off card shadows mid-fade.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

// Confirmations grow slightly into place.
@Composable
fun Modifier.pop(): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, tween(380, easing = Settle)) }
    return graphicsLayer {
        alpha = shown.value
        scaleX = .94f + .06f * shown.value
        scaleY = scaleX
    }
}

@Composable
fun Modifier.shrinkOnPress(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, tween(120, easing = EaseOut))
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

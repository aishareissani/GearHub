package org.umn.gearhub.ui.animation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Exposes a nav destination's animation scope to shared elements inside it. */
@Composable
fun ProvideNavAnimatedScope(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedScope provides scope, content = content)
}

/**
 * Morphs a gear's main photo between screens that tag the same [gearId].
 * Does nothing outside a SharedTransitionLayout, so previews and tests still render.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedGearImage(gearId: Int): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalNavAnimatedScope.current ?: return this
    return with(sharedScope) {
        this@sharedGearImage.sharedElement(
            sharedContentState = rememberSharedContentState(key = "gear-image-$gearId"),
            animatedVisibilityScope = animatedScope
        )
    }
}

private const val GEAR_PHOTO_PX = 720

/**
 * Card and detail share one request size, so the detail photo is a memory-cache hit
 * on its first frame and the shared element has pixels to morph.
 */
@Composable
fun rememberGearPhotoRequest(model: Any?): ImageRequest {
    val context = LocalContext.current
    return remember(model) {
        ImageRequest.Builder(context)
            .data(model)
            .size(GEAR_PHOTO_PX)
            .build()
    }
}

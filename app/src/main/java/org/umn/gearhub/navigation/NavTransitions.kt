package org.umn.gearhub.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

private const val TAB_FADE_MS = 180
private const val PUSH_MS = 320
private const val PUSH_OFFSET_FRACTION = 4

/** Routes that draw the bottom nav bar; switching between them fades so the bar stays put. */
private val TAB_ROUTES = setOf(Routes.HOME, Routes.SEARCH_PATTERN, Routes.ACTIVITY, Routes.PROFILE)

private typealias NavScope = AnimatedContentTransitionScope<NavBackStackEntry>

private fun NavScope.isTabSwitch(): Boolean =
    initialState.destination.route in TAB_ROUTES && targetState.destination.route in TAB_ROUTES

private fun <T> pushSpec() = tween<T>(PUSH_MS, easing = FastOutSlowInEasing)

val gearHubEnter: NavScope.() -> EnterTransition = {
    if (isTabSwitch()) {
        fadeIn(tween(TAB_FADE_MS))
    } else {
        slideInHorizontally(pushSpec()) { it / PUSH_OFFSET_FRACTION } + fadeIn(pushSpec())
    }
}

val gearHubExit: NavScope.() -> ExitTransition = {
    if (isTabSwitch()) {
        fadeOut(tween(TAB_FADE_MS))
    } else {
        slideOutHorizontally(pushSpec()) { -it / PUSH_OFFSET_FRACTION } + fadeOut(pushSpec())
    }
}

val gearHubPopEnter: NavScope.() -> EnterTransition = {
    if (isTabSwitch()) {
        fadeIn(tween(TAB_FADE_MS))
    } else {
        slideInHorizontally(pushSpec()) { -it / PUSH_OFFSET_FRACTION } + fadeIn(pushSpec())
    }
}

val gearHubPopExit: NavScope.() -> ExitTransition = {
    if (isTabSwitch()) {
        fadeOut(tween(TAB_FADE_MS))
    } else {
        slideOutHorizontally(pushSpec()) { it / PUSH_OFFSET_FRACTION } + fadeOut(pushSpec())
    }
}

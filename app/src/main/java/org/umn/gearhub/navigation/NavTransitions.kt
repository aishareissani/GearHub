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

private fun NavScope.isSameDestination(): Boolean =
    initialState.destination.route != null &&
        initialState.destination.route == targetState.destination.route

private fun NavScope.isTabSwitch(): Boolean =
    initialState.destination.route in TAB_ROUTES && targetState.destination.route in TAB_ROUTES

internal fun bottomNavRouteFor(route: String?): String? = when (route) {
    Routes.HOME -> Routes.HOME
    Routes.SEARCH_PATTERN, Routes.SEARCH -> Routes.SEARCH
    Routes.ACTIVITY -> Routes.ACTIVITY
    Routes.PROFILE -> Routes.PROFILE
    else -> null
}

internal fun isSameBottomNavDestination(currentRoute: String?, targetRoute: String): Boolean =
    when (targetRoute) {
        Routes.SEARCH -> currentRoute == Routes.SEARCH_PATTERN || currentRoute == Routes.SEARCH
        else -> currentRoute == targetRoute
    }

private fun <T> pushSpec() = tween<T>(PUSH_MS, easing = FastOutSlowInEasing)

val gearHubEnter: NavScope.() -> EnterTransition = {
    when {
        isSameDestination() -> EnterTransition.None
        isTabSwitch() -> fadeIn(tween(TAB_FADE_MS))
        else -> slideInHorizontally(pushSpec()) { it / PUSH_OFFSET_FRACTION } + fadeIn(pushSpec())
    }
}

val gearHubExit: NavScope.() -> ExitTransition = {
    when {
        isSameDestination() -> ExitTransition.None
        isTabSwitch() -> fadeOut(tween(TAB_FADE_MS))
        else -> slideOutHorizontally(pushSpec()) { -it / PUSH_OFFSET_FRACTION } + fadeOut(pushSpec())
    }
}

val gearHubPopEnter: NavScope.() -> EnterTransition = {
    when {
        isSameDestination() -> EnterTransition.None
        isTabSwitch() -> fadeIn(tween(TAB_FADE_MS))
        else -> slideInHorizontally(pushSpec()) { -it / PUSH_OFFSET_FRACTION } + fadeIn(pushSpec())
    }
}

val gearHubPopExit: NavScope.() -> ExitTransition = {
    when {
        isSameDestination() -> ExitTransition.None
        isTabSwitch() -> fadeOut(tween(TAB_FADE_MS))
        else -> slideOutHorizontally(pushSpec()) { it / PUSH_OFFSET_FRACTION } + fadeOut(pushSpec())
    }
}

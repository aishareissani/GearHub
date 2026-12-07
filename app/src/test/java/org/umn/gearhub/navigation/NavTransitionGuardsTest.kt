package org.umn.gearhub.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.ui.animation.sharedGearImageKey

class NavTransitionGuardsTest {

    @Test
    fun `bottomNavRouteFor maps tab routes and hides bar on non-tab routes`() {
        assertEquals(Routes.HOME, bottomNavRouteFor(Routes.HOME))
        assertEquals(Routes.SEARCH, bottomNavRouteFor(Routes.SEARCH_PATTERN))
        assertEquals(Routes.SEARCH, bottomNavRouteFor(Routes.SEARCH))
        assertEquals(Routes.ACTIVITY, bottomNavRouteFor(Routes.ACTIVITY))
        assertEquals(Routes.PROFILE, bottomNavRouteFor(Routes.PROFILE))

        assertNull(bottomNavRouteFor(Routes.DETAIL))
        assertNull(bottomNavRouteFor(Routes.RENT))
        assertNull(bottomNavRouteFor(Routes.LOGIN))
        assertNull(bottomNavRouteFor(Routes.ADD_GEAR))
        assertNull(bottomNavRouteFor(null))
    }

    @Test
    fun `sharedGearImageKey isolates sibling tabs for the same gear`() {
        val homeKey = sharedGearImageKey(gearId = 7, origin = Routes.HOME)
        val searchKey = sharedGearImageKey(gearId = 7, origin = Routes.SEARCH)
        val myGearsKey = sharedGearImageKey(gearId = 7, origin = Routes.MY_GEARS)

        assertNotEquals(homeKey, searchKey)
        assertNotEquals(homeKey, myGearsKey)
        assertNotEquals(searchKey, myGearsKey)
    }

    @Test
    fun `sharedGearImageKey matches when origin and gearId match`() {
        assertEquals(
            sharedGearImageKey(gearId = 42, origin = Routes.HOME),
            sharedGearImageKey(gearId = 42, origin = Routes.HOME)
        )
    }

    @Test
    fun `isSameBottomNavDestination catches re-tapping active tab`() {
        assertTrue(isSameBottomNavDestination(Routes.HOME, Routes.HOME))
        assertTrue(isSameBottomNavDestination(Routes.SEARCH_PATTERN, Routes.SEARCH))
        assertTrue(isSameBottomNavDestination(Routes.SEARCH, Routes.SEARCH))
        assertTrue(isSameBottomNavDestination(Routes.ACTIVITY, Routes.ACTIVITY))
        assertTrue(isSameBottomNavDestination(Routes.PROFILE, Routes.PROFILE))
    }

    @Test
    fun `isSameBottomNavDestination allows switching to another tab`() {
        assertFalse(isSameBottomNavDestination(Routes.HOME, Routes.SEARCH))
        assertFalse(isSameBottomNavDestination(Routes.SEARCH_PATTERN, Routes.HOME))
        assertFalse(isSameBottomNavDestination(Routes.ACTIVITY, Routes.PROFILE))
        assertFalse(isSameBottomNavDestination(null, Routes.HOME))
    }
}

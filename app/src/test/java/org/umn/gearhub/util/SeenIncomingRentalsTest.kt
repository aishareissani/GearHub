package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SeenIncomingRentalsTest {

    @Test
    fun onlyRentalsNotYetViewedCountAsNew() {
        assertEquals(2, countUnseenIncoming(listOf("a", "b", "c"), seen = setOf("b")))
    }

    @Test
    fun nothingIsNewOnceAllAreViewed() {
        assertEquals(0, countUnseenIncoming(listOf("a", "b"), seen = setOf("a", "b", "old")))
    }
}

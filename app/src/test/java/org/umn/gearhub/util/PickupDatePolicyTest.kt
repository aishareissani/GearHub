package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PickupDatePolicyTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val booked = LocalDate.of(2026, 12, 26)

    @Test
    fun earlyPickupMovesToTodayWhenGapIsFree() {
        assertEquals(today, PickupDatePolicy.effectivePickupDate(today, booked, emptyList()))
    }

    @Test
    fun earlyPickupKeepsBookedDateWhenAnotherBookingOccupiesTheGap() {
        val other = LocalDate.of(2026, 12, 18)..LocalDate.of(2026, 12, 19)
        assertEquals(booked, PickupDatePolicy.effectivePickupDate(today, booked, listOf(other)))
    }

    @Test
    fun ownBookingStartingOnBookedDateDoesNotBlock() {
        val own = booked..LocalDate.of(2026, 12, 27)
        assertEquals(today, PickupDatePolicy.effectivePickupDate(today, booked, listOf(own)))
    }

    @Test
    fun pastBookedDateIsKept() {
        val past = LocalDate.of(2026, 12, 15)
        assertEquals(past, PickupDatePolicy.effectivePickupDate(today, past, emptyList()))
    }
}

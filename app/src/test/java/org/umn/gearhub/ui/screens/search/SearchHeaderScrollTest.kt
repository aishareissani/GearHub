package org.umn.gearhub.ui.screens.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchHeaderScrollTest {

    @Test
    fun `scrolling down collapses header proportionally pixel by pixel`() {
        val step1 = consumeSearchHeaderScroll(
            currentOffsetPx = 0f,
            maxHeightPx = 600f,
            deltaY = -45f,
            canCollapse = true
        )
        assertEquals(-45f, step1.offsetPx, 0.001f)
        assertEquals(-45f, step1.consumedY, 0.001f)

        val step2 = consumeSearchHeaderScroll(
            currentOffsetPx = step1.offsetPx,
            maxHeightPx = 600f,
            deltaY = -120f,
            canCollapse = true
        )
        assertEquals(-165f, step2.offsetPx, 0.001f)
        assertEquals(-120f, step2.consumedY, 0.001f)
    }

    @Test
    fun `scrolling down past full height clamps and only consumes remaining collapse distance`() {
        val step = consumeSearchHeaderScroll(
            currentOffsetPx = -540f,
            maxHeightPx = 600f,
            deltaY = -150f,
            canCollapse = true
        )
        assertEquals(-600f, step.offsetPx, 0.001f)
        assertEquals(-60f, step.consumedY, 0.001f)
    }

    @Test
    fun `scrolling down does not collapse when list cannot scroll`() {
        val step = consumeSearchHeaderScroll(
            currentOffsetPx = 0f,
            maxHeightPx = 600f,
            deltaY = -80f,
            canCollapse = false
        )
        assertEquals(0f, step.offsetPx, 0.001f)
        assertEquals(0f, step.consumedY, 0.001f)
    }

    @Test
    fun `scrolling up expands header smoothly and leaves excess delta for list or refresh`() {
        val step1 = consumeSearchHeaderScroll(
            currentOffsetPx = -600f,
            maxHeightPx = 600f,
            deltaY = 180f,
            canCollapse = true
        )
        assertEquals(-420f, step1.offsetPx, 0.001f)
        assertEquals(180f, step1.consumedY, 0.001f)

        val step2 = consumeSearchHeaderScroll(
            currentOffsetPx = -50f,
            maxHeightPx = 600f,
            deltaY = 120f,
            canCollapse = false
        )
        assertEquals(0f, step2.offsetPx, 0.001f)
        assertEquals(50f, step2.consumedY, 0.001f)
    }

    @Test
    fun `clamps offset when header height shrinks dynamically`() {
        val step = consumeSearchHeaderScroll(
            currentOffsetPx = -700f,
            maxHeightPx = 500f,
            deltaY = 20f,
            canCollapse = true
        )
        assertEquals(-480f, step.offsetPx, 0.001f)
        assertEquals(20f, step.consumedY, 0.001f)
    }

    @Test
    fun `does not force snap when resting at top of list`() {
        assertNull(
            settleSearchHeaderTarget(
                currentOffsetPx = -200f,
                maxHeightPx = 600f,
                isAtTopOfList = true
            )
        )
    }

    @Test
    fun `mid list snaps open when enough of header is revealed and closed otherwise`() {
        assertEquals(
            0f,
            settleSearchHeaderTarget(
                currentOffsetPx = -360f,
                maxHeightPx = 600f,
                isAtTopOfList = false
            )!!,
            0.001f
        )
        assertEquals(
            -600f,
            settleSearchHeaderTarget(
                currentOffsetPx = -450f,
                maxHeightPx = 600f,
                isAtTopOfList = false
            )!!,
            0.001f
        )
    }

    @Test
    fun `returns null when header is already fully expanded or fully collapsed`() {
        assertNull(settleSearchHeaderTarget(0f, 600f, isAtTopOfList = false))
        assertNull(settleSearchHeaderTarget(-600f, 600f, isAtTopOfList = false))
        assertNull(settleSearchHeaderTarget(-100f, 0f, isAtTopOfList = false))
    }
}

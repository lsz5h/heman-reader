package com.shizq.bika.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderScrollDirectionTest {
    @Test
    fun scrollingUpInsideTheSamePageIsBackward() {
        assertEquals(-1, readerScrollDirection(3, 800, 3, 300))
    }

    @Test
    fun movingToAPreviousItemIsBackwardEvenWhenTheOffsetResets() {
        assertEquals(-1, readerScrollDirection(4, 10, 3, 900))
    }

    @Test
    fun scrollingDownInsideTheSamePageIsForward() {
        assertEquals(1, readerScrollDirection(3, 300, 3, 800))
    }

    @Test
    fun movingToTheNextItemIsForwardEvenWhenTheOffsetResets() {
        assertEquals(1, readerScrollDirection(3, 900, 4, 10))
    }

    @Test
    fun unchangedSampleHasNoDirection() {
        assertEquals(0, readerScrollDirection(3, 300, 3, 300))
    }
}

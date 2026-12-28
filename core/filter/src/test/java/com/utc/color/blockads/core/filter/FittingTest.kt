package com.utc.color.blockads.core.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class FittingTest {
    private fun fit(limit: Long, vararg sizes: Long) = fitting(sizes.toList(), limit) { it }

    @Test
    fun keepsEverythingUpToTheLimit() {
        assertEquals(listOf(5L, 17L, 10L), fit(32, 5, 17, 10))
        assertEquals(emptyList<Long>(), fit(32))
    }

    @Test
    fun leavesOutOnlyTheLargestAndKeepsTheOrder() {
        assertEquals(listOf(5L, 7L, 2L), fit(32, 5, 7, 19, 2))
        assertEquals(listOf(3L), fit(32, 3, 40, 33))
    }

    @Test
    fun equalSizesAreCountedOneByOne() {
        assertEquals(listOf(12L, 12L), fit(32, 12, 12, 12))
    }
}

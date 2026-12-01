package com.example.randomgen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomCycleGeneratorTest {
    @Test fun parsesAndNormalizesExceptionLists() {
        assertEquals(emptyList<Int>(), parseExceptions("  "))
        assertEquals(listOf(5, 8, 12, Int.MAX_VALUE), parseExceptions(" 12, 5 ,8, 005, 2147483647"))
        for (invalid in listOf("-5", "0", "3.5", "hello", "1,,2", "2,", "1 2", "2147483648")) {
            assertNull(invalid, parseExceptions(invalid))
        }
    }

    @Test fun repeatsOnlyEligibleNumbers() {
        val generator = RandomCycleGenerator(9, true, listOf(1, 3, 4, 6, 8, 9, 12))
        assertEquals(3, generator.eligibleCount)
        repeat(100) { assertTrue(generator.nextValue().value in setOf(2, 5, 7)) }
    }

    @Test fun eachCycleUsesOnlyTheEligibleNumbersExactlyOnce() {
        val generator = RandomCycleGenerator(9, false, listOf(1, 3, 4, 6, 8, 9, 12))
        repeat(3) { cycle ->
            val draws = List(3) { generator.nextValue() }
            assertEquals(setOf(2, 5, 7), draws.map { it.value }.toSet())
            assertTrue(draws.last().status.startsWith("Cycle ${cycle + 1} complete"))
        }
    }

    @Test fun changingMaximumRepeatOrExceptionsStartsANewCycle() {
        val part = GeneratorPart()
        part.configure("2", false, listOf(3))
        val first = checkNotNull(part.draw())
        assertFalse(part.configure("2", false, listOf(3)))
        val second = checkNotNull(part.draw())
        assertEquals(setOf(1, 2), setOf(first.value, second.value))
        assertTrue(second.status.startsWith("Cycle 1 complete"))
        assertTrue(part.configure("3", false, listOf(3)))
        assertTrue(part.draw()!!.status.contains("1 number(s) remaining"))
        assertTrue(part.configure("3", true, listOf(3)))
        assertTrue(part.draw()!!.status.startsWith("Repeat enabled"))
        assertTrue(part.configure("3", false, listOf(1, 2)))
        val afterExceptions = part.draw()!!
        assertEquals(3, afterExceptions.value)
        assertTrue(afterExceptions.status.startsWith("Cycle 1 complete"))
    }

    @Test fun combinedDrawDoesNotConsumeEitherCycleUntilBothPartsAreValid() {
        val a = GeneratorPart().apply { configure("2", false, emptyList()) }
        val b = GeneratorPart().apply { configure("2", false, listOf(1, 2, 3)) }
        assertEquals(DrawError.NO_ELIGIBLE_NUMBERS, b.error)
        assertNull(b.draw())
        assertNull(a.drawTogether(b))
        b.configure("", false, emptyList())
        assertEquals(DrawError.INVALID_MAXIMUM, b.error)
        assertNull(a.drawTogether(b))
        b.configure("1", false, emptyList())
        val first = a.drawTogether(b)!!
        assertTrue(first.first.status.contains("1 number(s) remaining"))
        assertTrue(first.second.status.startsWith("Cycle 1 complete"))
        val second = a.drawTogether(b)!!
        assertEquals(setOf(1, 2), setOf(first.first.value, second.first.value))
        assertTrue(second.first.status.startsWith("Cycle 1 complete"))
        assertTrue(second.second.status.startsWith("Cycle 2 complete"))
    }

    @Test fun supportsIntMaximumWithoutBuildingTheRange() {
        val excluded = listOf(1, 75, Int.MAX_VALUE - 1, Int.MAX_VALUE)
        for (repeat in listOf(false, true)) {
            val generator = RandomCycleGenerator(Int.MAX_VALUE, repeat, excluded)
            val draws = List(1_000) { generator.nextValue().value }
            assertTrue(draws.all { it in 1..Int.MAX_VALUE && it !in excluded })
            if (!repeat) assertEquals(draws.size, draws.toSet().size)
        }
    }
}

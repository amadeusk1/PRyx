package com.amadeusk.liftlog.util

import com.amadeusk.liftlog.util.InputRules.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class InputRulesTest {

    @Test
    fun `comma and dot decimals both work`() {
        assertEquals(82.5, InputRules.parseDecimal("82,5")!!, 0.0)
        assertEquals(82.5, InputRules.parseDecimal(" 82.5 ")!!, 0.0)
        assertEquals(100.0, InputRules.parseDecimal("100")!!, 0.0)
        assertEquals("82.5", InputRules.normalizeDecimal(" 82,5 "))
    }

    @Test
    fun `junk numbers are rejected`() {
        listOf("", " ", "abc", "1,000.5", "1.2.3", "Infinity", "NaN", "1e999", "-5", "5kg")
            .forEach { assertNull("'$it' should be rejected", InputRules.parseDecimal(it)) }
    }

    @Test
    fun `lift weight limits respect units`() {
        assertNull(InputRules.checkLiftWeight("142,5", useKg = true))
        assertEquals(Problem.TOO_LOW, InputRules.checkLiftWeight("0", useKg = true))
        assertEquals(Problem.TOO_HIGH, InputRules.checkLiftWeight("99999", useKg = true))
        assertNull(InputRules.checkLiftWeight("1000", useKg = false))  // 1000 lb = 454 kg
        assertEquals(Problem.TOO_HIGH, InputRules.checkLiftWeight("2300", useKg = false)) // 1043 kg
    }

    @Test
    fun `bodyweight must be human`() {
        assertNull(InputRules.checkBodyWeight("81,2", useKg = true))
        assertEquals(Problem.TOO_LOW, InputRules.checkBodyWeight("8", useKg = true))
        assertEquals(Problem.TOO_HIGH, InputRules.checkBodyWeight("99999", useKg = true))
        assertNull(InputRules.checkBodyWeight("180", useKg = false))
    }

    @Test
    fun `edit fields get a plain number that passes validation`() {
        assertEquals("82.5", InputRules.editableWeight(82.5, useKg = true))
        assertEquals("142.88", InputRules.editableWeight(142.88, useKg = true))
        assertEquals("100", InputRules.editableWeight(100.0, useKg = true))
        assertEquals("315", InputRules.editableWeight(315.0 / 2.20462, useKg = false))
        listOf(82.5, 142.88, 0.5, 300.0).forEach { kg ->
            assertNull(InputRules.checkLiftWeight(InputRules.editableWeight(kg, true), useKg = true))
            assertNull(InputRules.checkLiftWeight(InputRules.editableWeight(kg, false), useKg = false))
        }
    }

    @Test
    fun `reps between 1 and 100`() {
        assertNull(InputRules.checkReps("5"))
        assertEquals(Problem.TOO_LOW, InputRules.checkReps("0"))
        assertEquals(Problem.TOO_HIGH, InputRules.checkReps("101"))
        assertEquals(Problem.NOT_A_NUMBER, InputRules.checkReps("5.5"))
        assertEquals(Problem.NOT_A_NUMBER, InputRules.checkReps("https://example.com"))
    }

    @Test
    fun `dates must be valid and not in the future`() {
        val today = LocalDate.of(2026, 12, 19)
        assertNull(InputRules.checkDate("2026-12-19", today))
        assertNull(InputRules.checkDate("2020-02-29", today))
        assertEquals(Problem.FUTURE_DATE, InputRules.checkDate("2030-01-01", today))
        assertEquals(Problem.BAD_DATE, InputRules.checkDate("2026-02-30", today))
        assertEquals(Problem.BAD_DATE, InputRules.checkDate("19.12.2026", today))
    }
}

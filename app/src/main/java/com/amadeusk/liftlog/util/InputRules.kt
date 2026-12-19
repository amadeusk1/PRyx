package com.amadeusk.liftlog.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * One place for what counts as valid user input, shared by the dialogs and the code that
 * saves their values. Pure functions, covered by JVM unit tests.
 */
object InputRules {
    private const val LB_PER_KG = 2.2046226 // same as KG_TO_LB in UiUtils.kt

    /** Heaviest lift accepted. High enough for leg press / sled entries, low enough to catch typos. */
    const val MAX_LIFT_KG = 1000.0
    const val MIN_BODYWEIGHT_KG = 20.0
    const val MAX_BODYWEIGHT_KG = 400.0
    const val MAX_REPS = 100

    /**
     * Parses a decimal typed by the user. Accepts "82.5" and "82,5" (comma-decimal
     * locales) and surrounding spaces. Returns null for anything else, including
     * "1,000.5", "Infinity" and "NaN".
     */
    fun parseDecimal(text: String): Double? {
        val t = text.trim()
        if (t.isEmpty() || t.count { it == ',' || it == '.' } > 1) return null
        if (!t.all { it.isDigit() || it == ',' || it == '.' }) return null
        return t.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** Same text in the canonical "82.5" form, for code that parses with toDouble(). */
    fun normalizeDecimal(text: String): String = text.trim().replace(',', '.')

    fun parseReps(text: String): Int? =
        text.trim().takeIf { t -> t.isNotEmpty() && t.all { it.isDigit() } }?.toIntOrNull()

    fun toKg(value: Double, useKg: Boolean): Double = if (useKg) value else value / LB_PER_KG

    /**
     * A stored weight as text for an edit field: plain number in the user's unit, no unit
     * suffix, always "." as decimal separator, at most 2 decimals ("142.88", "315", "82.5").
     */
    fun editableWeight(weightKg: Double, useKg: Boolean): String {
        val value = if (useKg) weightKg else weightKg * LB_PER_KG
        return java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()
    }

    // ---- Validation (null = valid, otherwise which rule failed) ----

    enum class Problem { NOT_A_NUMBER, TOO_LOW, TOO_HIGH, FUTURE_DATE, BAD_DATE }

    fun checkLiftWeight(text: String, useKg: Boolean): Problem? {
        val v = parseDecimal(text) ?: return Problem.NOT_A_NUMBER
        if (v <= 0.0) return Problem.TOO_LOW
        if (toKg(v, useKg) > MAX_LIFT_KG) return Problem.TOO_HIGH
        return null
    }

    fun checkBodyWeight(text: String, useKg: Boolean): Problem? {
        val v = parseDecimal(text) ?: return Problem.NOT_A_NUMBER
        val kg = toKg(v, useKg)
        if (kg < MIN_BODYWEIGHT_KG) return Problem.TOO_LOW
        if (kg > MAX_BODYWEIGHT_KG) return Problem.TOO_HIGH
        return null
    }

    fun checkReps(text: String): Problem? {
        val r = parseReps(text) ?: return Problem.NOT_A_NUMBER
        if (r < 1) return Problem.TOO_LOW
        if (r > MAX_REPS) return Problem.TOO_HIGH
        return null
    }

    /** Dates are YYYY-MM-DD and can't be in the future. */
    fun checkDate(text: String, today: LocalDate = LocalDate.now()): Problem? {
        val d = runCatching { LocalDate.parse(text.trim(), DateTimeFormatter.ISO_LOCAL_DATE) }
            .getOrNull() ?: return Problem.BAD_DATE
        return if (d.isAfter(today)) Problem.FUTURE_DATE else null
    }

    /** Max values in the user's unit, rounded down, for error messages like "Max 2204 lb". */
    fun maxLiftDisplay(useKg: Boolean): Int = if (useKg) MAX_LIFT_KG.toInt() else (MAX_LIFT_KG * LB_PER_KG).toInt()
    fun minBodyWeightDisplay(useKg: Boolean): Int = if (useKg) MIN_BODYWEIGHT_KG.toInt() else (MIN_BODYWEIGHT_KG * LB_PER_KG).toInt()
    fun maxBodyWeightDisplay(useKg: Boolean): Int = if (useKg) MAX_BODYWEIGHT_KG.toInt() else (MAX_BODYWEIGHT_KG * LB_PER_KG).toInt()
}

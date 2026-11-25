package com.bahikhata.app.core.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact money representation in integer minor units (paise for INR).
 * Never use Float/Double for financial arithmetic.
 */
@JvmInline
value class Money(val paise: Long) {

    operator fun plus(other: Money): Money =
        Money(Math.addExact(paise, other.paise))

    operator fun minus(other: Money): Money =
        Money(Math.subtractExact(paise, other.paise))

    operator fun unaryMinus(): Money = Money(Math.negateExact(paise))

    fun isZero(): Boolean = paise == 0L

    fun isPositive(): Boolean = paise > 0L

    fun isNegative(): Boolean = paise < 0L

    fun abs(): Money = Money(Math.abs(paise))

    companion object {
        val ZERO = Money(0)

        fun ofRupees(rupees: BigDecimal): Money {
            val paise = rupees
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_EVEN)
                .longValueExact()
            return Money(paise)
        }

        /** Parses user-typed decimal input (e.g. "1,250.50") into paise. */
        fun parseInput(input: String): Money? {
            val normalized = input.trim().replace(",", "")
            if (normalized.isEmpty()) return null
            return try {
                val rupees = BigDecimal(normalized)
                if (rupees <= BigDecimal.ZERO) return null
                ofRupees(rupees)
            } catch (e: NumberFormatException) {
                null
            } catch (e: ArithmeticException) {
                null
            }
        }
    }
}

/** Converts paise back to a display-safe BigDecimal of rupees. */
fun Money.toRupees(): BigDecimal =
    BigDecimal(paise).movePointLeft(2)

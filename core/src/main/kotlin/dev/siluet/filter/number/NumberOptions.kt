package dev.siluet.filter.number

import java.math.RoundingMode
import java.text.NumberFormat

internal object NumberOptions {
    const val MAX_FRACTION_DIGITS = 20

    fun apply(format: NumberFormat, min: Int?, max: Int?, roundingMode: RoundingMode) {
        min?.let {
            require(it in 0..MAX_FRACTION_DIGITS) {
                "minFractionDigits must be between 0 and $MAX_FRACTION_DIGITS, got '$it'"
            }
        }
        max?.let {
            require(it in 0..MAX_FRACTION_DIGITS) {
                "maxFractionDigits must be between 0 and $MAX_FRACTION_DIGITS, got '$it'"
            }
        }

        if (min != null && max != null && min > max) {
            throw IllegalArgumentException("minFractionDigits ($min) must not be greater than maxFractionDigits ($max)")
        }

        format.roundingMode = roundingMode
        max?.let { format.maximumFractionDigits = it }
        min?.let { format.minimumFractionDigits = it }
    }
}
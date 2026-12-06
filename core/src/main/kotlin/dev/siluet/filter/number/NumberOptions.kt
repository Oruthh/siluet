package dev.siluet.filter.number

import java.math.RoundingMode
import java.text.NumberFormat

internal object NumberOptions {
    fun apply(format: NumberFormat, min: Int?, max: Int?, roundingMode: RoundingMode) {
        min?.let { require(it >= 0) { "minFractionDigits must not be negative, got '$it'" } }
        max?.let { require(it >= 0) { "maxFractionDigits must not be negative, got '$it'" } }
        if (min != null && max != null && min > max) {
            throw IllegalArgumentException("minFractionDigits ($min) must not be greater than maxFractionDigits ($max)")
        }

        format.roundingMode = roundingMode
        max?.let { format.maximumFractionDigits = it }
        min?.let { format.minimumFractionDigits = it }
    }
}
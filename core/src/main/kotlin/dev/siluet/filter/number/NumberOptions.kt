package dev.siluet.filter.number

import java.math.RoundingMode
import java.text.NumberFormat

internal object NumberOptions {
    private val roundingModes = linkedMapOf(
        "halfUp" to RoundingMode.HALF_UP,
        "halfEven" to RoundingMode.HALF_EVEN,
        "halfDown" to RoundingMode.HALF_DOWN,
        "up" to RoundingMode.UP,
        "down" to RoundingMode.DOWN,
        "ceiling" to RoundingMode.CEILING,
        "floor" to RoundingMode.FLOOR,
    )

    fun apply(format: NumberFormat, namedArgs: Map<String, Any?>) {
        val min = fractionDigits(namedArgs, "minFractionDigits")
        val max = fractionDigits(namedArgs, "maxFractionDigits")
        if(min != null && max != null && min > max) {
            throw IllegalArgumentException("minFractionDigits ($min) must not be greater than maxFractionDigits ($max)")
        }

        format.roundingMode = roundingMode(namedArgs)
        max?.let {
            format.maximumFractionDigits = it
        }
        min?.let {
            format.minimumFractionDigits = it
        }
    }

    private fun fractionDigits(namedArgs: Map<String, Any?>, name: String): Int? {
        if (name !in namedArgs) {
            return null
        }
        val value = namedArgs[name]
        if ((value is Int || value is Long) && (value as Number).toLong() >= 0) {
            return value.toInt()
        }
        throw IllegalArgumentException("$name must be a non-negative whole number, but was ${describe(value)}")
    }

    private fun roundingMode(namedArgs: Map<String, Any?>): RoundingMode {
        val value = namedArgs["roundingMode"] ?: return RoundingMode.HALF_UP
        return roundingModes[value] ?: throw IllegalArgumentException(
            "roundingMode must be one of ${roundingModes.keys.joinToString { "\"$it\"" }}, but was ${describe(value)}"
        )
    }

    fun describe(value: Any?): String = if (value is String) "\"$value\"" else value.toString()
}
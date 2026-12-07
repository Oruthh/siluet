package dev.siluet.declaration

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.reflect.KClass

/**
 * Converts [raw] to the numeric type [target] when no information is lost, or returns `null`; used for values piped
 * into filters.
 */
internal fun widenNumber(raw: Any, target: KClass<*>): Any? {
    return when (target) {
        Int::class -> when (raw) {
            is Byte -> raw.toInt()
            is Short -> raw.toInt()
            else -> null
        }

        Long::class -> when (raw) {
            is Byte -> raw.toLong()
            is Short -> raw.toLong()
            is Int -> raw.toLong()
            else -> null
        }

        Double::class -> when (raw) {
            is Byte -> raw.toDouble()
            is Short -> raw.toDouble()
            is Int -> raw.toDouble()
            is Float -> raw.toDouble()
            else -> null
        }

        BigDecimal::class -> when (raw) {
            is BigInteger -> BigDecimal(raw)
            is Byte, is Short, is Int, is Long -> BigDecimal.valueOf((raw as Number).toLong())
            is Float -> BigDecimal(raw.toString())   // 1.5f → 1.5, not 1.5000000xxx
            is Double -> BigDecimal.valueOf(raw)      // 0.1 → 0.1
            else -> null
        }

        else -> null
    }
}

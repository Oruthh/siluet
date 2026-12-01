package dev.siluet.locale.plural

import java.math.BigDecimal
import java.math.BigInteger

internal class PluralOperands(number: BigDecimal) {
    val n: BigDecimal = number.abs()
    val i: BigInteger = n.toBigInteger()
    val v: Int
    val w: Int
    val f: BigInteger
    val t: BigInteger

    init {
        val fraction = if(n.scale() > 0) {
            n.toPlainString().substringAfter(".")
        } else {
            ""
        }
        val trimmed = fraction.trimEnd('0')

        v = fraction.length
        w = trimmed.length
        f = if(fraction.isEmpty()) {
            BigInteger.ZERO
        } else {
            BigInteger(fraction)
        }
        t = if (trimmed.isEmpty()) {
            BigInteger.ZERO
        } else {
            BigInteger(trimmed)
        }
    }

    fun get(operand: Char): BigDecimal {
        return when(operand) {
            'n' -> n
            'i' -> BigDecimal(i)
            'v' -> BigDecimal(v)
            'w' -> BigDecimal(w)
            'f' -> BigDecimal(f)
            't' -> BigDecimal(t)
            'c', 'e' -> BigDecimal.ZERO
            else -> throw IllegalArgumentException("Unknown plural operand '$operand'")
        }
    }
}
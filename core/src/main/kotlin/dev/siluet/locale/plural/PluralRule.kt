package dev.siluet.locale.plural

import java.math.BigDecimal

internal class PluralRule(
    private val alternatives: List<List<Relation>>
) {
    fun matches(operands: PluralOperands): Boolean {
        return alternatives.isEmpty() || alternatives.any{ relations ->
            relations.all { it.matches(operands)}
        }
    }

    class Relation(
        private val operand: Char,
        private val modulus: BigDecimal?,
        private val negated: Boolean,
        private val ranges: List<ClosedRange<BigDecimal>>
    ) {
        fun matches(operands: PluralOperands): Boolean {
            val value = operands.get(operand).let {
                if(modulus != null) {
                    it.remainder(modulus)
                } else {
                    it
                }
            }
            val found = ranges.any { range -> value.isIn(range) }
            return found != negated
        }

        private fun BigDecimal.isIn(range: ClosedRange<BigDecimal>): Boolean {
            if(range.start.compareTo(range.endInclusive) == 0){
                return compareTo(range.start) == 0
            }
            val isInteger = signum() == 0 || stripTrailingZeros().scale() <= 0
            return isInteger && this >= range.start && this <= range.endInclusive
        }
    }
}
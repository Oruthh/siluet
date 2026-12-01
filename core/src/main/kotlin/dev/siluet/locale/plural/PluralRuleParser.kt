package dev.siluet.locale.plural

import java.math.BigDecimal

internal object PluralRuleParser {
    private const val OPERANDS = "nivwftce"

    fun parse(rule: String): PluralRule {
        val condition = rule.substringBefore('@').trim()
        if(condition.isEmpty()) {
            return PluralRule(emptyList())
        }
        val tokens = Tokens(tokenize(condition), rule)
        val alternatives = mutableListOf<List<PluralRule.Relation>>()

        do {
            val relations = mutableListOf<PluralRule.Relation>()
            do {
                relations += parseRelation(tokens)
            } while (tokens.take("and"))
            alternatives += relations
        } while (tokens.take("or"))

        tokens.expectEnd()
        return PluralRule(alternatives)
    }

    private fun parseRelation(tokens: Tokens): PluralRule.Relation {
        val operand = tokens.next()
        if(operand.length != 1 || operand[0] !in OPERANDS) {
            tokens.fail("expected an operand, but was '$operand'")
        }

        val modulus = if (tokens.take("%")){
            tokens.number()
        } else {
            null
        }

        val negated = when(val operator = tokens.next()) {
            "=" -> false
            "!=" -> true
            else -> tokens.fail("expected '=' or '!=', but was '$operator'")
        }

        val ranges = mutableListOf<ClosedRange<BigDecimal>>()
        do{
            val start = tokens.number()
            val end = if (tokens.take("..")){
                tokens.number()
            } else {
                start
            }
            ranges += start..end
        } while (tokens.take(","))

        return PluralRule.Relation(operand[0], modulus, negated, ranges)
    }

    private fun tokenize(text: String): List<String> {
        val tokens = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() -> {
                    val start = i
                    while (i < text.length && text[i].isDigit()) i++
                    tokens += text.substring(start, i)
                }
                c.isLetter() -> {
                    val start = i
                    while (i < text.length && text[i].isLetter()) i++
                    tokens += text.substring(start, i)
                }
                text.startsWith("..", i) || text.startsWith("!=", i) -> {
                    tokens += text.substring(i, i + 2)
                    i += 2
                }
                c in "=%," -> {
                    tokens += c.toString()
                    i++
                }
                else -> throw IllegalArgumentException("Invalid plural rule '$text': unexpected '$c'")
            }
        }

        return tokens
    }

    private class Tokens(
        private val tokens: List<String>,
        private val rule: String
    ) {
        private var position = 0

        fun next(): String {
            return tokens.getOrNull(position++) ?: fail("unexpected end")
        }

        fun take(token: String): Boolean {
            if(tokens.getOrNull(position) == token) {
                position++
                return true
            }
            return false
        }

        fun number(): BigDecimal {
            val token = next()
            return token.toBigDecimalOrNull() ?: fail("expected a number, but was '$token'")
        }

        fun expectEnd() {
            if (position < tokens.size) fail("unexpected '${tokens[position]}'")
        }

        fun fail(reason: String): Nothing {
            throw IllegalArgumentException("Invalid plural rule '$rule': $reason")
        }
    }
}
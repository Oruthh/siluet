package dev.siluet.locale.plural

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal object PluralRules {
    private const val RESOURCE = "/dev/siluet/locale/plural/plurals.json"
    private const val RULE_PREFIX = "pluralRule-count-"
    private const val DEFAULT_KEY = "und"

    private val source: Map<String, Map<String, String>> by lazy { load() }
    private val parsed = ConcurrentHashMap<String, List<Pair<PluralCategory, PluralRule>>>()

    fun category(locale: Locale, number: BigDecimal): PluralCategory{
        val operands = PluralOperands(number)
        return rules(locale).firstOrNull { (_, rule) ->
            rule.matches(operands)
        }?.first ?: PluralCategory.OTHER
    }

    fun categories(locale: Locale): Set<PluralCategory> {
        return rules(locale).mapTo(mutableSetOf()) {
            it.first
        } + PluralCategory.OTHER
    }

    private fun rules(locale: Locale): List<Pair<PluralCategory, PluralRule>> {
        val key = keyOf(locale)
        return parsed.computeIfAbsent(key) {
            source.getValue(key)
                .mapNotNull { (categoryKey, rule) ->
                    val category = PluralCategory.fromKey(categoryKey)
                        ?: throw IllegalStateException("Unknown plural category '$categoryKey' for '$key' in $RESOURCE")
                    if(category == PluralCategory.OTHER) {
                        null
                    } else {
                        category to PluralRuleParser.parse(rule)
                    }
                }
        }
    }

    private fun keyOf(locale: Locale): String {
        val tag = locale.toLanguageTag()
        return when {
            tag in source -> tag
            locale.language in source -> locale.language
            else -> DEFAULT_KEY
        }
    }

    private fun load(): Map<String, Map<String, String>> {
        val text = PluralRules::class.java.getResourceAsStream(RESOURCE)
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IllegalStateException("Missing $RESOURCE in the Siluet JAR")

        val cardinal = Json.parseToJsonElement(text)
            .jsonObject.getValue("supplemental")
            .jsonObject.getValue("plurals-type-cardinal")
            .jsonObject

        return cardinal.mapValues { (_, rules) ->
            (rules as JsonObject).entries.associate { (name, rule) ->
                name.removePrefix(RULE_PREFIX) to rule.jsonPrimitive.content
            }
        }
    }
}
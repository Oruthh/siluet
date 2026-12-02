package dev.siluet.locale

import dev.siluet.exception.SiluetLocaleException
import dev.siluet.exception.internal.TranslationMessageSyntaxException
import dev.siluet.json.describe
import dev.siluet.locale.plural.PluralCategory
import dev.siluet.locale.plural.PluralRules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigInteger
import java.util.Locale

internal object LocaleParser {
    private const val ESCAPABLE = "{}\\"
    private const val PLURAL = $$"$plural"
    private const val SELECT = $$"$select"

    fun parse(content: String, sourceName: String, locale: Locale, json: Json = Json): Map<String, TranslationMessage>  {
        val root = json.parseToJsonElement(content)
        if (root !is JsonObject) {
            throw SiluetLocaleException(
                "Locale file must contain a JSON object, but was ${root.describe()}",
                sourceName = sourceName,
                key = null,
            )
        }

        val messages = mutableMapOf<String, TranslationMessage>()
        collectMessages(root, "", messages, sourceName, locale)
        return messages
    }

    private fun collectMessages(
        group: JsonObject,
        prefix: String,
        target: MutableMap<String, TranslationMessage>,
        sourceName: String,
        locale: Locale,
    ) {
        for(( name, value ) in group) {
            val key = if (prefix.isEmpty()) {
                name
            } else {
                "$prefix.$name"
            }

            if (TranslationKeys.hasReservedSegment(name)) {
                throw SiluetLocaleException(TranslationKeys.reservedSegmentMessage(key), sourceName = sourceName, key = key)
            }

            when {
                value is JsonObject && !isMessage(value) -> collectMessages(value, key, target, sourceName, locale)
                value is JsonArray || value is JsonNull -> throw SiluetLocaleException(
                    "Translation '$key' must be text or a nested object, but was ${value.describe()}",
                    sourceName = sourceName,
                    key = key,
                )
                else -> {
                    if(key in target) {
                        throw SiluetLocaleException("Duplicate translation key '$key'", sourceName = sourceName, key = key)
                    }
                    target[key] = try {
                        parseMessage(value, key, locale)
                    } catch (e: TranslationMessageSyntaxException) {
                        throw SiluetLocaleException(e.message!!, sourceName = sourceName, key = key)
                    }
                }
            }
        }
    }

    private fun isMessage(value: JsonObject): Boolean {
        return PLURAL in value || SELECT in value
    }

    private fun parseMessage(value: JsonElement, path: String, locale: Locale): TranslationMessage {
        return when {
            value is JsonObject && PLURAL in value && SELECT in value -> throw TranslationMessageSyntaxException(
                "Translation '$path' cannot have both '\$plural' and '\$select'"
            )
            value is JsonObject && PLURAL in value -> parsePlural(value, path, locale)
            value is JsonObject && SELECT in value -> parseSelect(value, path, locale)
            value is JsonObject -> throw TranslationMessageSyntaxException(
                "Translation '$path' must be text, a \$plural or a \$select object, but was an object without '\$plural' or '\$select'"
            )
            value is JsonPrimitive && value !is JsonNull -> parsePattern(value.content, path)
            else -> throw TranslationMessageSyntaxException(
                "Translation '$path' must be text, a \$plural or a \$select object, but was ${value.describe()}"
            )
        }
    }

    private fun parsePattern(text: String, path: String): TranslationMessage {
        fun syntaxError(reason: String): Nothing =
            throw TranslationMessageSyntaxException("Translation '$path' has invalid syntax: $reason")

        val parts = mutableListOf<TranslationMessagePart>()
        val buffer = StringBuilder()
        var i = 0

        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length && text[i + 1] in ESCAPABLE -> {
                    buffer.append(text[i + 1])
                    i += 2
                }
                c == '}' -> syntaxError("unexpected '}' at position ${i + 1}")
                c == '{' -> {
                    val end = text.indexOf('}', i + 1)
                    if (end == -1) syntaxError("unclosed '{' at position ${i + 1}")

                    val name = text.substring(i + 1, end).trim()
                    when {
                        name.isEmpty() -> syntaxError("empty parameter at position ${i + 1}")
                        !isParameterName(name) -> syntaxError("invalid parameter name '$name' at position ${i + 1}")
                    }

                    if (buffer.isNotEmpty()) {
                        parts += TranslationMessagePart.Text(buffer.toString())
                        buffer.clear()
                    }
                    parts += TranslationMessagePart.Placeholder(name)
                    i = end + 1
                }
                else -> {
                    buffer.append(c)
                    i++
                }
            }
        }
        if(buffer.isNotEmpty()) {
            parts += TranslationMessagePart.Text(buffer.toString())
        }
        return TranslationMessage.Pattern(parts)
    }

    private fun parsePlural(value: JsonObject, path: String, locale: Locale): TranslationMessage {
        fun error(reason: String): Nothing = throw TranslationMessageSyntaxException("Plural translation '$path' $reason")

        val parameter = value.getValue(PLURAL).let { name ->
            val text = (name as? JsonPrimitive)?.takeIf {
                it.isString
            }?.content
            if (text == null || !isParameterName(text)) {
                error("must name its parameter in '\$plural', but was ${if (text != null) "'$text'" else name.describe()}")
            }
            text
        }

        val allowed = PluralRules.categories(locale)
        val exact = mutableMapOf<BigInteger, TranslationMessage>()
        val categories = mutableMapOf<PluralCategory, TranslationMessage>()

        for((key, branch) in value) {
            if(key == PLURAL) {
                continue
            }
            if(!key.startsWith("$")){
                error("can only contain '\$plural' and branches starting with '\$', but also has '$key'")
            }

            val name = key.substring(1)
            val category = PluralCategory.fromKey(name)
            val message = {
                parseMessage(branch, "$path.$key", locale)
            }

            when {
                category == null && name.isNotEmpty() && name.all { it in '0'..'9' } -> {
                    exact[BigInteger(name)] = message()
                }
                category == null -> error("has unknown branch '$key'")
                category !in allowed -> error(
                    "has branch '$key', which is not a plural category of '${locale.toLanguageTag()}' " +
                            "(use ${describe(allowed)} or an exact number such as '\$0')"
                )
                else -> categories[category] = message()
            }
        }

        val other = categories.remove(PluralCategory.OTHER)
            ?: error("must have an '\$other' branch")
        return TranslationMessage.Plural(parameter, exact, categories, other)
    }

    private fun parseSelect(value: JsonObject, path: String, locale: Locale): TranslationMessage {
        fun error(reason: String): Nothing = throw TranslationMessageSyntaxException("Select translation '$path' $reason")

        val parameter = value.getValue(SELECT).let { name ->
            val text = (name as? JsonPrimitive)?.takeIf {
                it.isString
            }?.content
            if (text == null || !isParameterName(text)) {
                error("must name its parameter in '\$select', but was ${if (text != null) "'$text'" else name.describe()}")
            }
            text
        }

        val branches = mutableMapOf<String, TranslationMessage>()
        for((key, branch) in value) {
            if(key == SELECT) {
                continue
            }

            if(!key.startsWith("$")){
                error("can only contain '\$select' and branches starting with '\$', but also has '$key'")
            }

            val name = key.substring(1)
            if(!isSelectBranchName(name)) {
                error("has invalid branch '$key'")
            }

            branches[name] = parseMessage(branch, "$path.$key", locale)
        }

        val other = branches.remove("other")
            ?: error("must have an '\$other' branch")

        return TranslationMessage.Select(parameter, branches, other)
    }

    private fun isParameterName(name: String): Boolean {
        return name.isNotEmpty() && name.first().isLetter() && name.all { it.isLetterOrDigit() || it == '_' }
    }

    private fun isSelectBranchName(name: String): Boolean {
        return name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    private fun describe(categories: Set<PluralCategory>): String {
        return PluralCategory.entries.filter { it in categories }.joinToString(", ") { "'\$${it.key}'" }
    }
}
package dev.siluet.declaration

import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.KTypeProjection
import kotlin.reflect.typeOf

internal val KType.kclass: KClass<*>? get() = classifier as? KClass<*>

internal fun KType.isStarProjected(): Boolean = arguments.all {
    it == KTypeProjection.STAR
}

internal fun KType.starred(): String =
    kclass!!.simpleName + arguments.joinToString(", ", "<", ">") { "*" }

internal fun enumConstants(type: KType): List<Enum<*>>? =
    type.kclass?.java?.enumConstants?.map { it as Enum<*> }

internal fun enumTemplateValue(constantName: String): String {
    val parts = constantName.lowercase().split('_').filter { it.isNotEmpty() }
    return parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
}

internal fun withArticle(text: String): String =
    (if (text.first().lowercaseChar() in "aeiou") "an " else "a ") + text

internal fun orList(items: List<String>): String =
    if (items.size == 1) items[0] else items.dropLast(1).joinToString(", ") + " or " + items.last()

/**
 * Short form of this type for messages and docs: `Money`, `List<*>`, `String?`. [KType.toString] uses fully
 * qualified names instead.
 */
fun KType.shortName(): String {
    val base = kclass?.simpleName ?: classifier.toString()
    val args = if (arguments.isEmpty()) "" else arguments.joinToString(", ", "<", ">") { it.type?.shortName() ?: "*" }
    return base + args + if (isMarkedNullable) "?" else ""
}

/**
 * [KType] of [T], for the accepted value types of a filter declared as a class:
 * `SiluetFilter<Money>(type<Money>())`. A thin wrapper of [typeOf]; no `kotlin-reflect` is needed.
 */
inline fun <reified T> type(): KType = typeOf<T>()
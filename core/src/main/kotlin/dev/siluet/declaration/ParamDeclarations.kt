package dev.siluet.declaration

import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Declares the parameters of a filter or directive: the base of [dev.siluet.filter.SiluetFilter],
 * [dev.siluet.filter.FilterBuilder], [dev.siluet.directive.SiluetDirective] and
 * [dev.siluet.directive.DirectiveBuilder].
 *
 * Each call declares one parameter and returns its typed key, in declaration order. A parameter is either
 * positional (`truncate(80)`) or named (`money(display = "code")`), never both; it is required, or optional with a
 * default. Required positional parameters come before optional ones. The type comes from the type argument or the
 * default, and decides how template arguments are converted:
 *
 * | Parameter | Accepts |
 * | :--- | :--- |
 * | `Int` | `Byte`, `Short`, `Int` |
 * | `Long` | `Byte`, `Short`, `Int`, `Long` |
 * | `Double` | `Float`, `Double`, `Byte`, `Short`, `Int` |
 * | `BigDecimal` | any integer type, `Float`, `Double` |
 * | `Number` | any number, unchanged |
 * | `Boolean` | `true` or `false` |
 * | an enum | its constant, or the template value of a constant: `HALF_EVEN` as `"halfEven"` (case-sensitive) |
 * | anything else | an instance of that class |
 *
 * Integer literals in templates are `Int` (`Long` when they don't fit) and decimal literals are `Double`, so declare
 * a parameter meant for any whole number as `Long` or `Number`. [namedRest] takes the named arguments that are not
 * declared. `null` is accepted only by a nullable type, e.g.
 * `named<Currency?>("fallback", default = null)`; an explicit `null` does not fall back to the default.
 */
abstract class ParamDeclarations internal constructor() {
    internal class Declared(
        val param: Param<*>,
        val positional: Boolean,
        val type: KType,
        val required: Boolean,
        val default: Any?,
        val description: String?
    ) {
        fun toSignature(): ParamSignature {
            return ParamSignature(
                name = param.name,
                type = type,
                required = required,
                default = default,
                defaultText = if(required) null else defaultText(default),
                description = description,
                allowedValues = enumConstants(type)?.map { enumTemplateValue(it.name) }
            )
        }

        private fun defaultText(value: Any?): String? {
            return when(value) {
                null -> "null"
                is String -> "\"$value\""
                is Boolean, is Number -> value.toString()
                is Enum<*> -> "\"${enumTemplateValue(value.name)}\""
                else -> null
            }
        }
    }

    internal val declared = mutableListOf<Declared>()
    internal var rest: Declared? = null
    internal var restDeclaredTwice = false
    internal var frozen = false

    @PublishedApi
    internal fun <T> declare(
        name: String,
        positional: Boolean,
        type: KType,
        required: Boolean,
        default: T?,
        description: String?,
    ): Param<T> {
        check(!frozen) {
            DECLARED_AFTER_REGISTRATION
        }
        val param = Param<T>(name)
        declared += Declared(param, positional, type, required, default, description)
        return param
    }

    @PublishedApi
    internal fun <T> declareRest(
        name: String,
        type: KType,
        description: String?,
    ): Param<Map<String, T>> {
        check(!frozen) {
            DECLARED_AFTER_REGISTRATION
        }
        if(rest != null) {
            restDeclaredTwice = true
        }
        val param = Param<Map<String, T>>(name)
        rest = Declared(param, positional = false, type = type, required = false, default = emptyMap<String, T>(), description = description)
        return param
    }

    /**
     * Declares a required positional parameter of type [T]: `positional<Int>("length")`.
     *
     * @param name Name used in error messages and in the signature.
     * @param options Optional details, e.g. `{ description = "..." }`.
     * @return The key to read the argument with: `args[length]`.
     */
    inline fun <reified T> positional(
        name: String,
        options: ParamOptions.() -> Unit = {}
    ): Param<T> {
        return declare(
            name = name,
            positional = true,
            type = typeOf<T>(),
            required = true,
            default = null,
            description = ParamOptions().apply(options).description
        )
    }

    /**
     * Declares an optional positional parameter; its type comes from [default]: `positional("suffix", default = "…")`.
     *
     * @param name Name used in error messages and in the signature.
     * @param default Value used when the call doesn't give the argument.
     * @param options Optional details, e.g. `{ description = "..." }`.
     * @return The key to read the argument with: `args[suffix]`.
     */
    inline fun <reified T> positional(
        name: String,
        default: T,
        options: ParamOptions.() -> Unit = {}
    ): Param<T> {
        return declare(
            name = name,
            positional = true,
            type = typeOf<T>(),
            required = false,
            default = default,
            description = ParamOptions().apply(options).description
        )
    }

    /**
     * Declares a required named parameter of type [T]: `named<Currency>("currency")`, called as
     * `money(currency = order.currency)`.
     *
     * @param name Name used in templates.
     * @param options Optional details, e.g. `{ description = "..." }`.
     * @return The key to read the argument with: `args[currency]`.
     */
    inline fun <reified T> named(
        name: String,
        options: ParamOptions.() -> Unit = {}
    ): Param<T> {
        return declare(
            name = name,
            positional = false,
            type = typeOf<T>(),
            required = true,
            default = null,
            description = ParamOptions().apply(options).description
        )
    }

    /**
     * Declares an optional named parameter; its type comes from [default]: `named("display", MoneyDisplay.SYMBOL)`.
     *
     * @param name Name used in templates.
     * @param default Value used when the call doesn't give the argument.
     * @param options Optional details, e.g. `{ description = "..." }`.
     * @return The key to read the argument with: `args[display]`.
     */
    inline fun <reified T> named(
        name: String,
        default: T,
        options: ParamOptions.() -> Unit = {}
    ): Param<T> {
        return declare(
            name = name,
            positional = false,
            type = typeOf<T>(),
            required = false,
            default = default,
            description = ParamOptions().apply(options).description
        )
    }

    /**
     * Declares that the filter or directive takes named arguments it doesn't declare, each converted to [T] like a parameter:
     * `namedRest<Any?>("params")` for the placeholders of a translation, `namedRest<String>("values")` for
     * replacements by name.
     *
     * Without it, a named argument that is not declared fails when the view is loaded. At most one rest can be
     * declared; declared named parameters never go into it. Use `Any?` to take every value as it is, `null` included.
     *
     * @param name Name used in the signature and in docs; templates never write it.
     * @param options Optional details, e.g. `{ description = "..." }`.
     * @return The key to read the arguments with: a map in template order, empty when the call gives none.
     */
    inline fun <reified T> namedRest(
        name: String,
        options: ParamOptions.() -> Unit = {}
    ): Param<Map<String, T>> {
        return declareRest(
            name = name,
            type = typeOf<T>(),
            description = ParamOptions().apply(options).description
        )
    }

    private companion object {
        const val DECLARED_AFTER_REGISTRATION = "Parameters must be declared before registration"
    }
}

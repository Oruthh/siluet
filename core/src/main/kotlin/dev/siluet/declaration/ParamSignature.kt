package dev.siluet.declaration

import kotlin.reflect.KType

/**
 * Read-only description of a declared parameter of a filter or directive, for docs generation and editor tooling.
 */
class ParamSignature internal constructor(
    /** Name of the parameter; for a named parameter, the name used in templates (`display = "code"`). */
    val name: String,

    /** Declared type; [KType.isMarkedNullable] tells whether the argument may be `null`. */
    val type: KType,

    /** `true` when the parameter has no default and must be given in every call. */
    val required: Boolean,

    /** Default value, `null` for a required parameter (and for an optional one whose default is `null`). */
    val default: Any?,

    /**
     * Default written like a template literal (`"symbol"`, `false`, `80`, `null`), or `null` for a required
     * parameter and for a default that has no template literal, such as a `Currency`.
     */
    val defaultText: String?,

    /** Optional description for docs and tooling. */
    val description: String?,

    /** Template values of an enum parameter in declaration order (`"symbol"`, `"code"`), `null` for other types. */
    val allowedValues: List<String>?,
) {
    override fun equals(other: Any?): Boolean =
        other is ParamSignature &&
                name == other.name &&
                type == other.type &&
                required == other.required &&
                default == other.default &&
                defaultText == other.defaultText &&
                description == other.description &&
                allowedValues == other.allowedValues

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = "ParamSignature($name: ${type.shortName()})"
}
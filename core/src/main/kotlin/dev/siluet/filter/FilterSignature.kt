package dev.siluet.filter

import dev.siluet.declaration.ParamSignature
import dev.siluet.declaration.Signature
import kotlin.reflect.KType

/**
 * Read-only signature of a registered filter, for docs generation and editor tooling; see
 * [dev.siluet.Siluet.filters].
 */
class FilterSignature internal constructor(
    override val name: String,
    override val description: String?,
    /** Accepted value types in declaration order; a nullable type means the filter receives `null`. */
    val accepts: List<KType>,
    override val positional: List<ParamSignature>,
    override val named: List<ParamSignature>,
    override val namedRest: ParamSignature?,
    /**
     * Simple name of the plugin class that registered the filter, `"Siluet"` for built-in filters, or `null` for
     * the application.
     */
    override val owner: String?,
) : Signature {
    override fun equals(other: Any?): Boolean =
        other is FilterSignature && name == other.name && description == other.description &&
                accepts == other.accepts && positional == other.positional && named == other.named && owner == other.owner && namedRest == other.namedRest

    override fun hashCode(): Int = name.hashCode()
}

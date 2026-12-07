package dev.siluet.directive

import dev.siluet.declaration.ParamSignature
import dev.siluet.declaration.Signature

/**
 * Read-only signature of a registered custom directive, for docs generation and editor tooling; see
 * [dev.siluet.Siluet.directives].
 */
class DirectiveSignature internal constructor(
    override val name: String,
    override val description: String?,
    override val positional: List<ParamSignature>,
    override val named: List<ParamSignature>,
    override val namedRest: ParamSignature?,
    /** Simple name of the plugin class that registered the directive, or `null` for the application. */
    override val owner: String?,
    /** Whether the directive takes a block. */
    val body: DirectiveBodyUsage
) : Signature {
    override fun equals(other: Any?): Boolean =
        other is DirectiveSignature && name == other.name && description == other.description &&
                positional == other.positional && named == other.named && namedRest == other.namedRest &&
                body == other.body && owner == other.owner

    override fun hashCode(): Int = name.hashCode()
}

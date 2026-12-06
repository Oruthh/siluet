package dev.siluet.declaration

/**
 * Read-only signature shared by filters and directives: the name, an optional description and the declared
 * parameters, for docs generation and editor tooling.
 *
 * @see dev.siluet.filter.FilterSignature
 */
interface Signature {
    /** Name used in templates, e.g. `money` in `{{ price | money }}`. */
    val name: String

    /** Optional description for docs and tooling; `null` when none is declared. */
    val description: String?

    /** Positional parameters in declaration order. */
    val positional: List<ParamSignature>

    /** Named parameters in declaration order. */
    val named: List<ParamSignature>
}
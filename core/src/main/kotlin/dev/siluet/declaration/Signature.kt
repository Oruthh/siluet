package dev.siluet.declaration

/**
 * Read-only signature shared by filters and directives: the name, an optional description and the declared
 * parameters, for docs generation and editor tooling.
 *
 * @see dev.siluet.filter.FilterSignature
 * @see dev.siluet.directive.DirectiveSignature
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

    /**
     * Named arguments that are not declared, collected by [ParamDeclarations.namedRest]; its [ParamSignature.type] is
     * the type of each value. `null` when an undeclared name is an error.
     */
    val namedRest: ParamSignature?

    /**
     * Who registered it: the simple name of the plugin class, `"Siluet"` for built-in filters, or `null` for the
     * application.
     */
    val owner: String?
}

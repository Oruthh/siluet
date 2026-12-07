package dev.siluet.directive

/**
 * Whether a custom directive takes a block: `@alert("warning") { ... }`.
 *
 * Declared with [DirectiveBuilder.body] or the constructor of [SiluetDirective], and checked when a view is loaded:
 * a call that doesn't match fails with `Directive '<name>': requires a block` or `Directive '<name>': takes no block`.
 */
enum class DirectiveBodyUsage {
    /** The block may be given or left out; without one the directive receives `null`. */
    OPTIONAL,

    /** The block must be given. */
    REQUIRED,

    /** The block must not be given; the directive always receives `null`. */
    NONE
}

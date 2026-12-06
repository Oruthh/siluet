package dev.siluet.declaration

/**
 * Typed key of a declared parameter, returned by [ParamDeclarations.positional] and [ParamDeclarations.named].
 *
 * Read the argument of a call with it: `args[length]` is an `Int` for a `Param<Int>`. Keys are compared by
 * instance, so two filters with a parameter of the same name never read each other's arguments.
 */
class Param<T> internal constructor(
    /** Name of the parameter, as used in templates for a named parameter and in error messages. */
    val name: String,
)

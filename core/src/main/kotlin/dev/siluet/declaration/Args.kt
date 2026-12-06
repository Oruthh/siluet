package dev.siluet.declaration

/**
 * Arguments of one call of a filter or directive, already validated and converted to the declared parameter types.
 *
 * Read a value with the key returned by [ParamDeclarations.named] or [ParamDeclarations.positional]:
 * `args[display]`. A parameter that was not given in the template has its default value.
 */
class Args internal constructor(
    private val values: Map<Param<*>, Any?>,
) {
    /**
     * Value of [param]: the argument given in the template, converted to the parameter type, or its default.
     *
     * @throws IllegalArgumentException if [param] was not declared by the filter or directive being called.
     */
    @Suppress("UNCHECKED_CAST")
    operator fun <T> get(param: Param<T>): T {
        require(values.containsKey(param)) { "Parameter '${param.name}' is not declared by this filter" }
        return values[param] as T
    }
}
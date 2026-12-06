package dev.siluet.filter

import dev.siluet.declaration.Args
import dev.siluet.declaration.ParamDeclarations
import dev.siluet.render.RenderContext
import kotlin.reflect.KType

/**
 * Declaration of a filter in the short form, the receiver of the block of [dev.siluet.SiluetConfig.filter]:
 *
 * ```kotlin
 * filter<String>("excerpt") {
 *     description = "Shortens a text to a number of characters."
 *     val length = positional<Int>("length")
 *     val suffix = named("suffix", default = "…")
 *     apply { value, _ -> if (value.length <= args[length]) value else value.take(args[length]) + args[suffix] }
 * }
 * ```
 *
 * Declares the same as a [SiluetFilter] class with one accepted type, the type argument of `filter<T>`.
 */
class FilterBuilder<T> @PublishedApi internal constructor (
    @PublishedApi internal val type: KType
) : ParamDeclarations() {

    /** Optional description for docs and editor tooling, readable as [FilterSignature.description]. */
    var description: String? = null

    private var body: (FilterScope.(T, RenderContext) -> Any?)? = null

    /**
     * Sets what the filter does; required, the last call wins.
     *
     * The block receives the value, already matched or adapted to [T], and the render context, and reads the
     * arguments of the call through [FilterScope.args]. See [SiluetFilter.apply].
     */
    fun apply(body: FilterScope.(T, RenderContext) -> Any?){
        this.body = body
    }

    @PublishedApi
    internal fun build(name: String): SiluetFilter<T> {
        val body = body ?: throw IllegalArgumentException("Filter '$name' has no apply block")
        val description = description

        val filter = object : SiluetFilter<T>(type) {
            override val description: String? = description

            override fun apply(value: T, args: Args, renderContext: RenderContext): Any? {
                return FilterScope(args).body(value, renderContext)
            }
        }

        filter.declared += declared
        filter.rest = rest
        filter.restDeclaredTwice = restDeclaredTwice
        return filter
    }
}
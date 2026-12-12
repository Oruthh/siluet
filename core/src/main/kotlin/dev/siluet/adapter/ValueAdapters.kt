package dev.siluet.adapter

import kotlin.reflect.KClass

/**
 * Read-only view of the value adapters registered on the engine, available to filters and directives as
 * [dev.siluet.render.RenderContext.adapters].
 *
 * A filter adapts its value without calling this class: it declares the types it accepts (see
 * [dev.siluet.filter.SiluetFilter]) and the engine asks the adapters for them. A directive, or a filter that needs
 * another type than its value (e.g. for an element of a list), asks for the type it understands and gets the value
 * converted by a registered [ValueAdapter], or `null` when no adapter handles it:
 * ```kotlin
 * filter<List<*>>("total") {
 *     apply { value, ctx ->
 *         val prices = value.map { ctx.adapters.adapt<Money>(it) ?: throw IllegalArgumentException("expected a list of prices") }
 *         format(sum(prices), ctx.locale)
 *     }
 * }
 * ```
 *
 * The same instance is shared by every theme and render of the engine and never changes, so it can be used from
 * concurrent renders.
 */
class ValueAdapters internal constructor(
    adapters: Map<AdapterKey, ValueAdapter<Any, Any>>
){
    private class Candidate(
        val source: KClass<*>,
        val adapter: ValueAdapter<Any, Any>
    )

    private val candidatesByTarget: Map<KClass<*>, List<Candidate>> =
        adapters.entries.groupBy(
            keySelector = { it.key.target },
            valueTransform = { Candidate(it.key.source, it.value) }
        )

    /**
     * Converts [value] into a [T] with the registered adapters, or returns `null` when no adapter handles it.
     *
     * See the overload with a [KClass] target for the lookup rules.
     */
    inline fun <reified T : Any> adapt(value: Any?): T? = adapt(value, T::class)

    /**
     * Converts [value] into an instance of [target] with the registered adapters.
     *
     * - `null` returns `null`.
     * - A value that already is a [target] is returned unchanged; no adapter runs.
     * - Otherwise the adapters registered for [target] whose source type the value is an instance of
     *   (subclasses and implementations included) are tried in registration order; the first non-`null` result wins.
     * - When no adapter matches, or all of them return `null`, the result is `null`.
     *
     * Adapters are not chained: adapters from `A` to `B` and from `B` to `C` do not convert an `A` into a `C`.
     * Types are matched by class only, because generic type arguments are erased at runtime: an adapter registered
     * for `List<Foo>` also receives a `List<Bar>`.
     *
     * Useful from Java and when the target type is only known at runtime.
     *
     * @param value The value to convert.
     * @param target The type the caller understands.
     * @return The converted value, or `null` when no adapter handles [value].
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> adapt(value: Any?, target: KClass<T>): T? {
        if (value == null) {
            return null
        }
        if(target.isInstance(value)) {
            return value as T
        }
        val candidates = candidatesByTarget[target] ?: return null
        for(candidate in candidates) {
            if(!candidate.source.isInstance(value)) {
                continue
            }
            val adapted = candidate.adapter.adapt(value) ?: continue
            return adapted as T
        }
        return null
    }

    /**
     * Checks whether [value] already is a [T] or an adapter registered for [T] accepts its type, without running any
     * adapter.
     *
     * `true` does not guarantee that [adapt] returns a value: an adapter may still return `null` for a particular
     * value. `null` gives `false`.
     */
    inline fun <reified T : Any> canAdapt(value: Any?): Boolean = canAdapt(value, T::class)

    /**
     * Checks whether [value] already is an instance of [target] or an adapter registered for [target] accepts its type,
     * without running any adapter. Uses the same lookup rules as [adapt].
     *
     * `true` does not guarantee that [adapt] returns a value: an adapter may still return `null` for a particular
     * value. `null` gives `false`.
     *
     * @param value The value to check.
     * @param target The type the caller understands.
     */
    fun canAdapt(value: Any?, target: KClass<*>): Boolean {
        if(value == null) {
            return false
        }
        if(target.isInstance(value)) {
            return true
        }
        return candidatesByTarget[target]?.any { it.source.isInstance(value) } == true
    }

    internal companion object {
        val EMPTY = ValueAdapters(emptyMap())
    }
}

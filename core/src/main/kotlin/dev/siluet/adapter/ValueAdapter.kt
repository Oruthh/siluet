package dev.siluet.adapter

/**
 * Converts a value of an application type [S] into a type [T] that filters and directives understand, e.g. a
 * `kotlinx.datetime.Instant` into a `java.time.Instant`, or an application's `Price` into a plugin's money type.
 *
 * Register adapters on the engine with [dev.siluet.SiluetConfig.adapter]; filters and directives use them through
 * [dev.siluet.render.RenderContext.adapters]. An adapter runs only when a filter or directive asks for a [T] and the
 * value is an instance of [S] (subclasses and implementations included); printing, property access, truthiness,
 * comparisons and loops always see the original value.
 *
 * ### Example:
 * ```kotlin
 * val siluet = Siluet {
 *     adapter<kotlinx.datetime.Instant, java.time.Instant> { it.toJavaInstant() }
 * }
 * ```
 *
 * Adapters are shared by all renders and themes of the engine, so they must be thread-safe; a stateless lambda is.
 *
 * @param S The application type this adapter reads.
 * @param T The type this adapter produces.
 */
fun interface ValueAdapter<S : Any, T : Any> {
    /**
     * Converts [value] into a [T].
     *
     * Return `null` when this adapter does not handle this particular value; the next adapter registered for the
     * same target is tried then. An exception fails the render and is reported as an error of the filter or
     * directive that asked for the value, e.g. `Filter 'money' failed: <message>`.
     *
     * @param value The value to convert, never `null`.
     * @return The converted value, or `null` to let the next adapter try.
     */
    fun adapt(value: S): T?
}

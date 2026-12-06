package dev.siluet.filter

import dev.siluet.render.RenderContext
import dev.siluet.declaration.Args
import dev.siluet.declaration.ParamDeclarations
import dev.siluet.exception.internal.FilterValueRejectedException
import kotlin.reflect.KType

/**
 * A filter declared as a class: the types of value it accepts, its parameters and what it does.
 *
 * Use this form for larger filters and in plugins; [dev.siluet.SiluetConfig.filter] with a block declares the same
 * in a few lines. Pass the accepted types to the constructor with [dev.siluet.declaration.type] and declare the
 * parameters as properties with [positional] and [named]:
 *
 * ```kotlin
 * class ExcerptFilter : SiluetFilter<String>(type<String>()) {
 *     override val description = "Shortens a text to a number of characters."
 *
 *     private val length = positional<Int>("length")
 *     private val suffix = named("suffix", default = "…")
 *
 *     override fun apply(value: String, args: Args, renderContext: RenderContext): Any? =
 *         if (value.length <= args[length]) value else value.take(args[length]) + args[suffix]
 * }
 *
 * val siluet = Siluet {
 *     filter("excerpt", ExcerptFilter())
 * }
 * ```
 *
 * Before [apply] is called, the engine:
 * - converts the arguments to the declared parameter types and fills in the defaults; unknown, missing and surplus
 *   arguments already fail when the view is loaded;
 * - skips `null` (prints nothing) unless an accepted type is nullable, in which case [apply] receives `null`;
 * - passes a value that is an instance of an accepted type as it is, widens a number without loss like an argument
 *   (an `Int` for a `Long` or `Double`), and otherwise asks the [value adapters][dev.siluet.SiluetConfig.adapter] for
 *   the accepted types in declaration order;
 * - fails the render with `expected a <Type> value, got <Type>` when nothing matches.
 *
 * A filter that accepts a type but can't read a particular value calls [rejectValue] to get one more try with an
 * adapted value.
 *
 * With several accepted types, [T] is their common supertype (e.g. `Any`) and [apply] tells them apart with `when`.
 * Types are matched by class: only star projections are allowed as type arguments (`List<*>`, `Map<*, *>`), so a
 * filter that needs a list of strings declares `List<*>` and checks the elements itself.
 *
 * A filter instance is shared by all renders of the engine, so it must be thread-safe; keep per-call state in
 * local variables. Parameters must be declared before the filter is registered.
 *
 * @param T Type of the value [apply] receives.
 * @param accepts Accepted value types, in the order the engine tries them; at least one.
 */
abstract class SiluetFilter<T>(
    vararg accepts: KType,
) : ParamDeclarations() {
    internal val accepts: List<KType> = accepts.toList()

    /** Optional description for docs and editor tooling, readable as [FilterSignature.description]. */
    open val description: String? = null

    /**
     * Transforms the piped [value].
     *
     * @param value The value on the left of `|`, already matched or adapted to one of the accepted types.
     * @param args The arguments of this call, converted to the declared parameter types; read them with the keys
     * returned by [positional] and [named].
     * @param renderContext The render context: locale, time zone, render attributes and value adapters.
     * @return The result, printed (and escaped unless it is [dev.siluet.html.SafeHTML]) or passed to the next
     * filter. An exception fails the render as `Filter '<name>' failed: <message>`.
     */
    abstract fun apply(value: T, args: Args, renderContext: RenderContext): Any?

    /**
     * Rejects the value this call received: the filter accepts its type but can't read this particular value, e.g. a
     * string that is not a date.
     *
     * The engine then asks the value adapters for the accepted types the value is not an instance of, in declaration
     * order, and calls [apply] once more with the first adapted value. When no adapter gives a value, or the filter
     * rejects the adapted value too, the render fails with `Filter '<name>' failed: <message>`. Throw an ordinary
     * exception instead for errors that adapters can't fix, such as an invalid argument.
     *
     * @param message The reason, written without the filter name, e.g. `cannot read '10/11/2026' as a date`.
     */
    protected fun rejectValue(message: String): Nothing {
        throw FilterValueRejectedException(message)
    }
}
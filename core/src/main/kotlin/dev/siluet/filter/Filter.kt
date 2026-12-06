package dev.siluet.filter

import dev.siluet.render.RenderContext

/**
 * Raw filter contract used inside the engine: the piped value and the evaluated arguments as they come from the
 * template.
 *
 * Custom filters are declared with [SiluetFilter] or [dev.siluet.SiluetConfig.filter] and run through
 * [DeclaredFilter], which implements this interface. Built-in filters still implement it directly until they declare
 * their signatures.
 */
internal fun interface Filter {
    /**
     * Applies the transformation logic to the piped [value].
     *
     * @param value The value passed from the left side of the pipe (`|`) operator. Can be `null`.
     * @param args Positional arguments passed to the filter within parentheses (e.g., `filterName(arg1, arg2)`).
     * @param namedArgs Named arguments passed to the filter (e.g., `filterName(currency = "EUR")`), in the order
     *        they appear in the template. Empty, never `null`, when the filter is called without named arguments.
     * @param renderContext The active rendering context providing access to environment settings, locale, and scope.
     * @return The transformed output, which will either be printed to the template output stream or passed
     *         to the next filter in the pipeline.
     */
    fun apply(value: Any?, args: List<Any?>, namedArgs: Map<String, Any?>, renderContext: RenderContext): Any?
}
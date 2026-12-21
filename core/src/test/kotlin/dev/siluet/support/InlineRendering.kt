package dev.siluet.support

import dev.siluet.blueprint.Template
import dev.siluet.filter.SiluetFilter
import dev.siluet.lexer.SiluetLexer
import dev.siluet.parser.SiluetParser
import dev.siluet.directive.SiluetDirective
import dev.siluet.render.SiluetRenderer
import dev.siluet.security.ModelSecurityPolicy
import kotlin.time.TimeSource

/**
 * Runs a template string through lexer → parser → renderer without a theme.
 * Built-in filters are not registered; pass the ones a test needs, e.g. `mapOf("uppercase" to UpperCaseFilter())`.
 */
internal fun renderInline(
    template: String,
    model: Any? = Unit,
    filters: Map<String, SiluetFilter<*>> = emptyMap(),
    directives: Map<String, SiluetDirective> = emptyMap(),
    strictMode: Boolean = false,
): String {
    val tokens = SiluetLexer(template, "views/inline.html").tokenize()
    val ast = SiluetParser(tokens).parseAsNodeList()
    val renderer = SiluetRenderer(
        maxLoopIterations = 100,
        maxRenderDepth = 32,
        maxOutputSize = 10_000_000,
        maxRenderedNodes = 1_000_000,
        renderTimeout = null,
        strictMode = strictMode,
        filters = filters.declared(),
        directives = directives.declared(),
        timeSource = TimeSource.Monotonic,
        securityPolicy = ModelSecurityPolicy()
    )

    val theme = testTheme(renderer, filters = filters.declared(), directives = directives.declared())

    return renderer.render(ast, model, Template(layout = "", sections = emptyList(), sourceName = ""), theme)
}

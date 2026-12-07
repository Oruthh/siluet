package dev.siluet.support

import dev.siluet.declaration.Args
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.directive.DeclaredDirective
import dev.siluet.directive.DirectiveBuilder
import dev.siluet.directive.SiluetDirective
import dev.siluet.render.RenderContext

private object NoDirectiveArgument

/**
 * Declared directive that receives up to four positional arguments, any named arguments and the body as they come
 * from the template, for tests of the parser and the renderer that need to see what a call passes.
 */
internal fun rawDirective(
    body: DirectiveBodyUsage = DirectiveBodyUsage.OPTIONAL,
    execute: (args: List<Any?>, namedArgs: Map<String, Any?>, body: (() -> String)?, renderContext: RenderContext, out: Appendable) -> Unit,
): SiluetDirective = object : SiluetDirective(body) {
    private val positional = (0 until 4).map { positional<Any?>("arg$it", default = NoDirectiveArgument) }
    private val named = namedRest<Any?>("named")

    override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) =
        execute(positional.map { args[it] }.filter { it !== NoDirectiveArgument }, args[named], body, renderContext, out)
}

/** Builds a directive in the short form outside the `Siluet { }` engine, e.g. for [renderInline]. */
internal fun directive(name: String = "test", block: DirectiveBuilder.() -> Unit): SiluetDirective =
    DirectiveBuilder().apply(block).build(name)

/** Wraps directives for a renderer or a test theme built without the `Siluet { }` engine. */
@JvmName("declaredDirectives")
internal fun Map<String, SiluetDirective>.declared(): Map<String, DeclaredDirective> =
    mapValues { DeclaredDirective(it.key, it.value, null) }

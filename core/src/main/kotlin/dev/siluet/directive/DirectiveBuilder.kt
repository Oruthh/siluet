package dev.siluet.directive

import dev.siluet.declaration.Args
import dev.siluet.declaration.ParamDeclarations
import dev.siluet.render.RenderContext

/**
 * Declaration of a directive in the short form, the receiver of the block of [dev.siluet.SiluetConfig.directive]:
 *
 * ```kotlin
 * directive("alert") {
 *     description = "A highlighted message box."
 *     body = DirectiveBodyUsage.REQUIRED
 *     val type = named("type", default = "info")
 *     apply { body, _, out ->
 *         out.append("""<div class="alert alert-${HTMLEscape.escape(args[type])}">""").append(body!!()).append("</div>")
 *     }
 * }
 * ```
 *
 * Declares the same as a [SiluetDirective] class.
 */
class DirectiveBuilder internal constructor() : ParamDeclarations() {
    /** Optional description for docs and editor tooling, readable as [DirectiveSignature.description]. */
    var description: String? = null

    /** Whether the directive takes a block; [DirectiveBodyUsage.OPTIONAL] by default. */
    var body: DirectiveBodyUsage = DirectiveBodyUsage.OPTIONAL

    private var block: (DirectiveScope.((() -> String)?, RenderContext, Appendable) -> Unit)? = null

    /**
     * Sets what the directive does; required, the last call wins.
     *
     * The block receives the rendered block of the call (`null` without one), the render context and the output, and
     * reads the arguments of the call through [DirectiveScope.args]. See [SiluetDirective.apply].
     */
    fun apply(block: DirectiveScope.(body: (() -> String)?, renderContext: RenderContext, out: Appendable) -> Unit) {
        this.block = block
    }

    internal fun build(name: String): SiluetDirective {
        val block = block ?: throw IllegalArgumentException("Directive '$name' has no apply block")
        val description = description

        val directive = object : SiluetDirective(body) {
            override val description: String? = description

            override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) {
                DirectiveScope(args).block(body, renderContext, out)
            }
        }

        directive.declared += declared
        directive.rest = rest
        directive.restDeclaredTwice = restDeclaredTwice
        return directive
    }
}

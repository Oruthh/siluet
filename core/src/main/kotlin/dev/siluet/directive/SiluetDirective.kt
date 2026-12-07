package dev.siluet.directive

import dev.siluet.declaration.Args
import dev.siluet.declaration.ParamDeclarations
import dev.siluet.render.RenderContext

/**
 * A custom directive declared as a class: its parameters, whether it takes a block and what it writes.
 *
 * Use this form for larger directives and in plugins; [dev.siluet.SiluetConfig.directive] with a block declares the
 * same in a few lines. Pass the block usage to the constructor and declare the parameters as properties with
 * [positional], [named] and [namedRest]:
 *
 * ```kotlin
 * class AlertDirective : SiluetDirective(body = DirectiveBodyUsage.REQUIRED) {
 *     override val description = "A highlighted message box."
 *
 *     private val type = positional("type", default = AlertType.INFO)
 *     private val title = named<String?>("title", default = null)
 *
 *     override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) {
 *         out.append("""<div class="alert alert-${args[type].name.lowercase()}">""")
 *         args[title]?.let { out.append("<strong>${HTMLEscape.escape(it)}</strong>") }
 *         out.append(body!!())
 *         out.append("</div>")
 *     }
 * }
 *
 * val siluet = Siluet {
 *     directive("alert", AlertDirective())
 * }
 * ```
 *
 * Unknown, missing and surplus arguments and a block that doesn't match [body] fail when the view is loaded, in every
 * branch. Before [apply] is called, the engine converts the arguments to the declared parameter types and fills in
 * the defaults; a wrong argument fails the render as `Directive '<name>' failed: <reason>`.
 *
 * A directive instance is shared by all renders of the engine, so it must be thread-safe; keep per-call state in
 * local variables. Parameters must be declared before the directive is registered.
 *
 * @param body Whether the directive takes a block; [DirectiveBodyUsage.OPTIONAL] by default.
 */
abstract class SiluetDirective(
    internal val body: DirectiveBodyUsage = DirectiveBodyUsage.OPTIONAL,
) : ParamDeclarations() {
    /** Optional description for docs and editor tooling, readable as [DirectiveSignature.description]. */
    open val description: String? = null

    /**
     * Writes the output of one call to [out].
     *
     * @param args The arguments of this call, converted to the declared parameter types; read them with the keys
     * returned by [positional], [named] and [namedRest].
     * @param body Renders the block and returns its HTML, with the block's own expressions already escaped; `null`
     * when the call has no block. Call it once, several times or not at all.
     * @param renderContext The render context: locale, time zone, render attributes and value adapters.
     * @param out Receives the output, written to the page as it is: escape values from arguments or from the model
     * with [dev.siluet.html.HTMLEscape.escape]. An exception fails the render as `Directive '<name>' failed: <message>`.
     */
    abstract fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable)
}

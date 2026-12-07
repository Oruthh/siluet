package dev.siluet.directive

import dev.siluet.declaration.DeclaredParams
import dev.siluet.render.RenderContext

internal class DeclaredDirective(
    val name: String,
    private val directive: SiluetDirective,
    private val owner: String?
) {
    private val params = DeclaredParams("Directive", name, directive)

    val signature: DirectiveSignature = DirectiveSignature(
        name = name,
        description = directive.description,
        positional = params.positionalSignatures,
        named = params.namedSignatures,
        namedRest = params.restSignature,
        owner = owner,
        body = directive.body
    )

    fun validateCall(positionalCount: Int, namedNames: Set<String>, hasBody: Boolean): String?{
        return params.validateCall(positionalCount, namedNames) ?: bodyError(hasBody)
    }


    fun execute(
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        body: (() -> String)?,
        renderContext: RenderContext,
        out: Appendable
    ) {
        bodyError(body != null)?.let {
            throw IllegalArgumentException(it.substringAfter(": "))
        }
        val arguments = params.bind(args, namedArgs)
        directive.apply(arguments, body, renderContext, out)
    }

    private fun bodyError(hasBody: Boolean): String? = when {
        directive.body == DirectiveBodyUsage.REQUIRED && !hasBody -> "Directive '$name': requires a block"
        directive.body == DirectiveBodyUsage.NONE && hasBody -> "Directive '$name': takes no block"
        else -> null
    }
}

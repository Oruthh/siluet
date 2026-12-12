package dev.siluet.filter

import dev.siluet.adapter.ValueAdapters
import dev.siluet.declaration.DeclaredParams
import dev.siluet.declaration.isStarProjected
import dev.siluet.declaration.kclass
import dev.siluet.declaration.orList
import dev.siluet.declaration.starred
import dev.siluet.declaration.widenNumber
import dev.siluet.declaration.withArticle
import dev.siluet.exception.internal.FilterValueRejectedException
import dev.siluet.render.RenderContext

internal class DeclaredFilter(
    val name: String,
    private val filter: SiluetFilter<*>,
    owner: String?
) {
    private val params = DeclaredParams("Filter", name, filter)

    val signature: FilterSignature

    init {
        filter.frozen = true

        require(filter.accepts.isNotEmpty()) {
            "Filter '$name' must accept at least one type"
        }

        filter.accepts.forEach { type ->
            require(type.kclass != null) {
                "Filter '$name': type parameters are not supported, declare a concrete type"
            }
            require(type.isStarProjected()) {
                "Filter '$name': type arguments are not supported yet, declare ${type.starred()} and check the elements in the filter"
            }
        }

        signature = FilterSignature(
            name = name,
            description = filter.description,
            accepts = filter.accepts,
            positional = params.positionalSignatures,
            named = params.namedSignatures,
            namedRest = params.restSignature,
            owner = owner,
        )
    }

    fun validateCall(positionalCount: Int, namedNames: Collection<String>) =
        params.validateCall(positionalCount, namedNames)

    fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any? {
        val arguments = params.bind(args, namedArgs)

        val acceptedValue: Any? = if (value == null){
            if(filter.accepts.none { it.isMarkedNullable }){
                return null
            }
            null
        } else {
            accept(value, renderContext)
        }

        @Suppress("UNCHECKED_CAST")
        val typed = filter as SiluetFilter<Any?>

        return try {
            typed.apply(acceptedValue, arguments, renderContext)
        } catch (rejected: FilterValueRejectedException) {
            val retry = retryValue(value, renderContext)
                ?: throw IllegalArgumentException(rejected.message)

            try {
                typed.apply(retry, arguments, renderContext)
            } catch (again: FilterValueRejectedException) {
                throw IllegalArgumentException(again.message)
            }
        }
    }

    fun accepts(value: Any, adapters: ValueAdapters): Boolean {
        return filter.accepts
            .map { it.kclass!! }
            .filter { it != Any::class }
            .any { it.javaObjectType.isInstance(value) || adapters.canAdapt(value, it) }
    }

    private fun accept(value: Any, renderContext: RenderContext): Any {
        return filter.accepts.firstOrNull { it.kclass!!.javaObjectType.isInstance(value) }?.let { value }
            ?: filter.accepts.firstNotNullOfOrNull { widenNumber(value, it.kclass!!) }
            ?: filter.accepts.firstNotNullOfOrNull { renderContext.adapters.adapt(value, it.kclass!!) }
            ?: throw IllegalArgumentException(
                "expected ${withArticle(orList(filter.accepts.map { it.kclass!!.simpleName!! }))} value, got ${value::class.simpleName}"
            )
    }

    private fun retryValue(original: Any?, renderContext: RenderContext): Any? {
        if (original == null) {
            return null
        }
        return filter.accepts
            .map { it.kclass!! }
            .filter { !it.javaObjectType.isInstance(original) }
            .firstNotNullOfOrNull { renderContext.adapters.adapt(original, it) }
    }
}

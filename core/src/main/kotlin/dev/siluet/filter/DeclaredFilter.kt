package dev.siluet.filter

import dev.siluet.declaration.Args
import dev.siluet.declaration.Param
import dev.siluet.declaration.ParamDeclarations
import dev.siluet.declaration.enumConstants
import dev.siluet.declaration.enumTemplateValue
import dev.siluet.declaration.isStarProjected
import dev.siluet.declaration.kclass
import dev.siluet.declaration.orList
import dev.siluet.declaration.shortName
import dev.siluet.declaration.starred
import dev.siluet.declaration.withArticle
import dev.siluet.render.RenderContext
import java.math.BigDecimal
import java.math.BigInteger

internal class DeclaredFilter(
    val name: String,
    private val filter: SiluetFilter<*>,
    owner: String?
) : Filter {
    private val positional = filter.declared.filter {
        it.positional
    }
    private val named = filter.declared.filter {
        !it.positional
    }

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

        val names = mutableSetOf<String>()
        filter.declared.forEach { p ->
            require(names.add(p.param.name)) {
                "Filter '$name': parameter '${p.param.name}' is declared twice"
            }
            require(p.type.kclass != null) {
                "Filter '$name': type parameters are not supported, declare a concrete type"
            }
            require(p.type.isStarProjected()) {
                "Filter '$name': type arguments are not supported yet, declare parameter '${p.param.name}' as ${p.type.starred()} and check the elements in the filter"
            }
        }

        positional.zipWithNext().forEach { (previous, next) ->
            require(previous.required || !next.required) {
                "Filter '$name': required positional parameter '${next.param.name}' follows an optional one"
            }
        }

        signature = FilterSignature(
            name = name,
            description = filter.description,
            accepts = filter.accepts,
            positional = positional.map { it.toSignature() },
            named = named.map { it.toSignature() },
            owner = owner,
        )
    }

    fun validateCall(positionalCount: Int, namedNames: Collection<String>): String? {
        val declaredNames = named.map {
            it.param.name
        }

        namedNames.firstOrNull { it !in declaredNames }?.let { unknown ->
            val hint = declaredNames
                .map { it to levenshtein(it, unknown) }
                .filter { it.second <= 2 }
                .minByOrNull { it.second }
                ?.first

            return "Filter '$name': unknown argument '$unknown'" + (hint?.let { ", did you mean '$it'?" } ?: "")
        }

        if(positionalCount > positional.size) {
            return "Filter '$name': too many arguments: expected at most ${positional.size}, got $positionalCount"
        }

        positional.drop(positionalCount).firstOrNull { it.required }?.let {
            return "Filter '$name': missing argument '${it.param.name}'"
        }

        named.firstOrNull { it.required && it.param.name !in namedNames }?.let {
            return "Filter '$name': missing argument '${it.param.name}'"
        }

        return null
    }

    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any? {
        val values = HashMap<Param<*>, Any?>()
        positional.forEachIndexed { index, p ->
            values[p.param] = if (index < args.size) {
                convert(p, args[index])
            } else {
                p.default
            }
        }
        named.forEach { p ->
            values[p.param] = if(namedArgs.containsKey(p.param.name)) {
                convert(p, namedArgs[p.param.name])
            } else {
                p.default
            }
        }
        val arguments = Args(values)

        val acceptedValue: Any? = if (value == null){
            if(filter.accepts.none { it.isMarkedNullable }){
                return null
            }
            null
        } else {
            accept(value, renderContext)
        }

        @Suppress("UNCHECKED_CAST")
        return (filter as SiluetFilter<Any?>).apply(acceptedValue, arguments, renderContext)
    }

    private fun levenshtein(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for(i in 0..a.length) {
            d[i][0] = i
        }
        for(j in 0..b.length) {
            d[0][j] = j
        }
        for(i in 1..a.length) {
            for(j in 1..b.length) {
                val cost = if(a[i - 1] == b[j - 1]) {
                    0
                } else {
                    1
                }
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            }
        }
        return d[a.length][b.length]
    }

    private fun accept(value: Any, renderContext: RenderContext): Any {
        return filter.accepts.firstOrNull { it.kclass!!.javaObjectType.isInstance(value) }?.let { value }
            ?: filter.accepts.firstNotNullOfOrNull { renderContext.adapters.adapt(value, it.kclass!!) }
            ?: throw IllegalArgumentException(
                "expected ${withArticle(orList(filter.accepts.map { it.kclass!!.simpleName!! }))} value, got ${value::class.simpleName}"
            )
    }

    private fun convert(p: ParamDeclarations.Declared, raw: Any?): Any? {
        val name = p.param.name
        val type = p.type
        val kclass = type.kclass!!

        fun quoted(v: Any?) = if (v == null) "null" else "'$v'"
        fun mismatch(): Nothing {
            val typeName = type.shortName().removeSuffix("?")
            throw IllegalArgumentException("$name must be ${withArticle(typeName)}, got ${raw?.let { it::class.simpleName } ?: "null"}")
        }
        fun notWhole(): Nothing = throw IllegalArgumentException("$name must be a whole number, got ${quoted(raw)}")

        if(raw == null){
            if(type.isMarkedNullable) {
                return null
            }
            if(kclass == Boolean::class) {
                throw IllegalArgumentException("$name must be true or false, got null")
            }
            mismatch()
        }

        enumConstants(type)?.let { constants ->
            if(kclass.javaObjectType.isInstance(raw)){
                return raw
            }
            return constants.firstOrNull { raw is String && enumTemplateValue(it.name) == raw }
                ?: throw IllegalArgumentException(
                    "$name must be ${orList(constants.map { "\"${enumTemplateValue(it.name)}\"" })}, got ${quoted(raw)}"
                )
        }

        return when(kclass) {
            Boolean::class -> raw as? Boolean
                ?: throw IllegalArgumentException("$name must be true or false, got ${quoted(raw)}")
            Int::class -> when (raw) {
                is Byte -> raw.toInt()
                is Short -> raw.toInt()
                is Int -> raw
                is Float, is Double, is BigDecimal -> notWhole()
                else -> mismatch()
            }
            Long::class -> when (raw) {
                is Byte -> raw.toLong()
                is Short -> raw.toLong()
                is Int -> raw.toLong()
                is Long -> raw
                is Float, is Double, is BigDecimal -> notWhole()
                else -> mismatch()
            }
            Double::class -> when (raw) {
                is Byte -> raw.toDouble()
                is Short -> raw.toDouble()
                is Int -> raw.toDouble()
                is Float -> raw.toDouble()
                is Double -> raw
                else -> mismatch()
            }
            BigDecimal::class -> when (raw) {
                is BigDecimal -> raw
                is BigInteger -> BigDecimal(raw)
                is Byte, is Short, is Int, is Long -> BigDecimal.valueOf((raw as Number).toLong())
                is Float -> BigDecimal(raw.toString())
                is Double -> BigDecimal.valueOf(raw)
                else -> mismatch()
            }
            else -> if (kclass.javaObjectType.isInstance(raw)) raw else mismatch()
        }
    }
}
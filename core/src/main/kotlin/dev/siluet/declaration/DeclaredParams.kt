package dev.siluet.declaration

import java.math.BigDecimal
import java.math.BigInteger

/**
 * Parameters declared by a filter or a directive: validates the declaration, checks calls and converts their
 * arguments. [kind] (`Filter` or `Directive`) and [name] start every message.
 */
internal class DeclaredParams(
    private val kind: String,
    private val name: String,
    private val declarations: ParamDeclarations
) {
    private val positional = declarations.declared.filter { it.positional }
    private val named = declarations.declared.filter { !it.positional }
    private val rest = declarations.rest

    val positionalSignatures: List<ParamSignature>
    val namedSignatures: List<ParamSignature>
    val restSignature: ParamSignature?

    init {
        declarations.frozen = true

        val names = mutableSetOf<String>()
        declarations.declared.forEach { p ->
            require(names.add(p.param.name)) {
                "$kind '$name': parameter '${p.param.name}' is declared twice"
            }
            require(p.type.kclass != null) {
                "$kind '$name': type parameters are not supported, declare a concrete type"
            }
            require(p.type.isStarProjected()) {
                "$kind '$name': type arguments are not supported yet, declare parameter '${p.param.name}' as ${p.type.starred()} and check the elements in the ${kind.lowercase()}"
            }
        }

        positional.zipWithNext().forEach { (previous, next) ->
            require(previous.required || !next.required) {
                "$kind '$name': required positional parameter '${next.param.name}' follows an optional one"
            }
        }

        require(!declarations.restDeclaredTwice) { "$kind '$name': namedRest is declared twice" }
        declarations.rest?.let { rest ->
            require(rest.type.kclass != null) { "$kind '$name': type parameters are not supported, declare a concrete type" }
            require(rest.type.isStarProjected()) {
                "$kind '$name': type arguments are not supported yet, declare namedRest '${rest.param.name}' as ${rest.type.starred()} and check the elements in the ${kind.lowercase()}"
            }
        }

        positionalSignatures = positional.map { it.toSignature() }
        namedSignatures = named.map { it.toSignature() }
        restSignature = rest?.toSignature()
    }

    fun validateCall(positionalCount: Int, namedNames: Collection<String>): String? {
        val declaredNames = named.map {
            it.param.name
        }

        namedNames.firstOrNull { declarations.rest == null && it !in declaredNames }?.let { unknown ->
            val hint = declaredNames
                .map { it to levenshtein(it, unknown) }
                .filter { it.second <= 2 }
                .minByOrNull { it.second }
                ?.first

            return "$kind '$name': unknown argument '$unknown'" + (hint?.let { ", did you mean '$it'?" } ?: "")
        }

        if(positionalCount > positional.size) {
            return "$kind '$name': too many arguments: expected at most ${positional.size}, got $positionalCount"
        }

        positional.drop(positionalCount).firstOrNull { it.required }?.let {
            return "$kind '$name': missing argument '${it.param.name}'"
        }

        named.firstOrNull { it.required && it.param.name !in namedNames }?.let {
            return "$kind '$name': missing argument '${it.param.name}'"
        }

        return null
    }

    fun bind(args:List<Any?>, namedArgs: Map<String, Any?>): Args {
        validateCall(args.size, namedArgs.keys)?.let { throw IllegalArgumentException(it.substringAfter(": ")) }
        val values = HashMap<Param<*>, Any?>()
        positional.forEachIndexed { index, p ->
            values[p.param] = if (index < args.size) convert(p, args[index]) else p.default
        }
        named.forEach { p ->
            values[p.param] = if (namedArgs.containsKey(p.param.name)) convert(p, namedArgs[p.param.name]) else p.default
        }
        rest?.let { rest ->
            val declaredNames = named.map { it.param.name }.toSet()
            values[rest.param] = namedArgs.filterKeys { it !in declaredNames }
                .mapValues { (argName, raw) -> convert(rest, raw, argName) }
        }
        return Args(values)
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

    private fun convert(p: ParamDeclarations.Declared, raw: Any?, name: String = p.param.name): Any? {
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

package dev.siluet.render

import dev.siluet.blueprint.Template
import dev.siluet.blueprint.property.ArrayPropertyValue
import dev.siluet.blueprint.property.ObjectPropertyValue
import dev.siluet.blueprint.property.PropertyValue
import dev.siluet.directive.DeclaredDirective
import dev.siluet.filter.DeclaredFilter
import dev.siluet.global.GlobalObjects
import dev.siluet.reflect.PropertyAccessor
import dev.siluet.reflect.PropertyLookup

internal class EvaluationContext(
    val root: Any?,
    val globals: GlobalObjects,
    private val accessor: PropertyAccessor,
    val filters: Map<String, DeclaredFilter> = emptyMap(),
    val directives: Map<String, DeclaredDirective> = emptyMap(),
    val template: Template,
) {
    private val scopeStack = ArrayDeque<MutableMap<String, Any?>>()

    fun pushScope() {
        scopeStack.addLast(mutableMapOf())
    }

    fun popScope() {
        scopeStack.removeLastOrNull()
    }

    fun setLocal(name: String, value: Any?) {
        val currentScope = scopeStack.lastOrNull()
            ?: throw IllegalStateException("No active local scope available.")
        currentScope[name] = value
    }

    fun resolveGlobalVariable(name: String): PropertyLookup {
        return globals.resolve(name)
    }

    fun resolveVariable(name: String): PropertyLookup {
        for(index in scopeStack.lastIndex downTo 0) {
            val scope = scopeStack[index]

            val value = scope[name]
            if(value != null || scope.containsKey(name)) {
                return PropertyLookup.Found(value)
            }
        }

        val rootObject = root ?: return PropertyLookup.Missing
        return resolveProperty(rootObject, name)
    }

    fun resolveProperty(target: Any, propertyName: String): PropertyLookup {
        val lookup = accessor.getProperty(target, propertyName)
        if(lookup !is PropertyLookup.Found){
            return lookup
        }

        val value = lookup.value
        return if(value is PropertyValue<*>){
            PropertyLookup.Found(resolvePropertyValue(value))
        } else {
            lookup
        }
    }

    fun variableOrNull(name: String): Any? {
        return when(val lookup = resolveVariable(name)){
            is PropertyLookup.Found -> lookup.value
            PropertyLookup.Missing -> null
        }

    }

    private fun resolvePropertyValue(value: PropertyValue<*>): Any? {
        return when(value) {
            is ArrayPropertyValue -> value.value.map {
                resolvePropertyValue(it)
            }
            is ObjectPropertyValue -> value.value.mapValues { (_, field) ->
                resolvePropertyValue(field)
            }
            else -> value.value
        }
    }
}

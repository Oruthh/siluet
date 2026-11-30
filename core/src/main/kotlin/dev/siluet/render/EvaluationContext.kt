package dev.siluet.render

import dev.siluet.blueprint.Template
import dev.siluet.blueprint.property.ArrayPropertyValue
import dev.siluet.blueprint.property.ObjectPropertyValue
import dev.siluet.blueprint.property.PropertyValue
import dev.siluet.blueprint.property.TranslationPropertyValue
import dev.siluet.directive.Directive
import dev.siluet.exception.internal.MissingTranslationException
import dev.siluet.filter.Filter
import dev.siluet.global.GlobalObjects
import dev.siluet.locale.LocaleRegistry
import dev.siluet.reflect.PropertyAccessor
import dev.siluet.reflect.PropertyLookup
import java.util.Locale

internal class EvaluationContext(
    val root: Any?,
    val globals: GlobalObjects,
    private val accessor: PropertyAccessor,
    val filters: Map<String, Filter> = emptyMap(),
    val directives: Map<String, Directive> = emptyMap(),
    val template: Template,
    val localeRegistry: LocaleRegistry, //TODO: I'm not sure if I should leave this here, but I don't have any other ideas right now.
    val locale: Locale //TODO: I'm not sure if I should leave this here, but I don't have any other ideas right now.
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
        return resolveProperty(globals, name)
    }

    fun resolveVariable(name: String): PropertyLookup {
        for(scope in scopeStack.reversed()) {
            if(scope.containsKey(name)){
                return PropertyLookup.Found(scope[name])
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
            is TranslationPropertyValue -> translate(value)
            else -> value.value
        }
    }

    private fun translate(value: TranslationPropertyValue): String {
        return try {
            localeRegistry.getTranslation(locale, value.value)
        } catch (e: MissingTranslationException) {
            throw MissingTranslationException(
                key = e.key,
                locale = e.locale,
                searched = e.searched,
                origin = "in property '${value.propertyPath}' of ${value.sourceName}"
            )
        }
    }
}
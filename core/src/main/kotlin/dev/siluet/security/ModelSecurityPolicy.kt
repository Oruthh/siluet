package dev.siluet.security

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.html.SafeHTML
import dev.siluet.security.annotation.SiluetModel
import java.lang.reflect.Modifier
import java.util.Currency
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/**
 * The security policy of every engine: templates may read only getters declared by types the application marked as
 * template models.
 *
 * A getter is readable when a class or interface in the hierarchy of the object declares it and that type is:
 * - annotated with [SiluetModel],
 * - one of [allowedTypes] (registered with `Siluet { security { allow(...) } }`), or
 * - always readable: [String], [CharSequence], numbers of `java.lang` and `java.math`, [Boolean], [Char], `java.time`
 *   and `kotlin.time` values, [Locale], [UUID], [Currency], [SafeHTML], [Unit], `key` / `value` of any
 *   [Map.Entry], and `name` / `ordinal` of any enum.
 *
 * Access is decided by the types that declare the getter, not by the runtime class of the object: a subclass or a
 * proxy keeps the readable getters it inherits or overrides, while the getters it adds stay forbidden. An object
 * with no readable type in its hierarchy is forbidden altogether, even for a property it does not have.
 *
 * A denied read throws [SiluetSecurityException] with a message that names the class and tells how to allow it.
 *
 * Each engine creates one instance, which caches the readable types of every class it checks. It is safe to use
 * from several threads.
 *
 * @param allowedTypes Types readable without [SiluetModel], together with their subclasses.
 */
internal class ModelSecurityPolicy(
    allowedTypes: Set<KClass<*>> = emptySet(),
): SecurityPolicy {
    private val readableTypesCache = ConcurrentHashMap<Class<*>, Set<Class<*>>>()
    private val allowedTypes = allowedTypes.map{ it.java }.toSet()
    private val declaredGettersCache = ConcurrentHashMap<Class<*>, Set<String>>()
    private val decisionsCache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Boolean>>()

    override fun checkAccess(access: MemberAccess) {
        val targetClass = access.targetClass
        val readableTypes = readableTypesCache[targetClass] ?: readableTypesCache.computeIfAbsent(targetClass, ::readableTypesOf)
        val getter = access.getter

        if(readableTypes.isEmpty()) {
            if(getter == null && targetClass.isContainer()) {
                return
            }
            throw SiluetSecurityException(
                "Class '${targetClass.name}' is not readable in templates. " +
                        "Annotate it with @SiluetModel or register it with allow(...)."
            )
        }

        if(getter == null) {
            return
        }

        val decisions = decisionsCache[targetClass] ?: decisionsCache.computeIfAbsent(targetClass) { ConcurrentHashMap() }
        val allowed = decisions[getter.name] ?: decisions.computeIfAbsent(getter.name) { name ->
            readableTypes.any { it.declaresGetter(name) }
        }

        if(allowed) {
            return
        }

        throw SiluetSecurityException(
            "Property '${access.propertyName}' of class '${targetClass.name}' is not readable in templates: " +
                "it is not declared by a class annotated with @SiluetModel or registered with allow(...)."
        )
    }

    override fun isReadableModel(type: KClass<*>): Boolean {
        return readableTypesCache.computeIfAbsent(type.java, ::readableTypesOf).isNotEmpty()
    }

    private fun readableTypesOf(clazz: Class<*>): Set<Class<*>> {
        return hierarchyOf(clazz).filter {
            it.isReadable()
        }.toSet()
    }

    private fun hierarchyOf(clazz: Class<*>): Set<Class<*>> {
        val result = LinkedHashSet<Class<*>>()
        val queue = ArrayDeque<Class<*>>()
        queue += clazz
        while (queue.isNotEmpty()) {
            val type = queue.removeFirst()
            if(!result.add(type)) {
                continue
            }
            type.superclass?.let {
                queue += it
            }
            queue += type.interfaces
        }
        return result
    }

    private fun Class<*>.isReadable(): Boolean {
        return isAnnotationPresent(SiluetModel::class.java) || this in allowedTypes || isAlwaysAllowed()
    }

    private fun Class<*>.declaresGetter(methodName: String): Boolean {
        if(this == java.lang.Enum::class.java) {
            return methodName in ENUM_GETTERS
        }
        return methodName in declaredGettersCache.computeIfAbsent(this, ::declaredGetterNames)
    }

    private fun declaredGetterNames(type: Class<*>): Set<String> {
        return type.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) && it.parameterCount == 0 }
            .map { it.name }
            .toSet()
    }

    private fun Class<*>.isAlwaysAllowed(): Boolean {
        return this in ALWAYS_ALLOWED ||
                this == Enum::class.java ||
                (Number::class.java.isAssignableFrom(this) && packageName in NUMBER_PACKAGES) ||
                packageName == "java.time" || packageName.startsWith("java.time.") ||
                packageName == "kotlin.time"
    }

    private fun Class<*>.isContainer(): Boolean {
        return Collection::class.java.isAssignableFrom(this) || isArray || CharSequence::class.java.isAssignableFrom(this)
    }

    private companion object {
        val ALWAYS_ALLOWED = setOf(
            String::class.java,
            CharSequence::class.java,
            Boolean::class.java,
            Char::class.java,
            Locale::class.java,
            UUID::class.java,
            Currency::class.java,
            SafeHTML::class.java,
            Unit::class.java,
            java.lang.Boolean::class.java,
            java.lang.Character::class.java,
            java.util.Map.Entry::class.java
        )

        val NUMBER_PACKAGES = setOf(
            "java.lang",
            "java.math"
        )

        val ENUM_GETTERS = setOf(
            "name",
            "ordinal"
        )
    }
}
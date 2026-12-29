package dev.siluet.security

import kotlin.reflect.KClass

/**
 * Security settings of an engine, configured with `Siluet { security { } }`.
 *
 * Templates read only classes annotated with [dev.siluet.security.annotation.SiluetModel], the types allowed here
 * and a set of always-readable value types: [String], numbers, [Boolean], `java.time` and `kotlin.time` values,
 * [java.util.Locale], [java.util.UUID], [java.util.Currency], `key` / `value` of map entries, `name` / `ordinal` of
 * enums and Siluet's own template objects. Every call of `security { }` adds to the same settings, so the application and
 * installed plugins can each allow their own types.
 *
 * ### Example:
 * ```kotlin
 * val siluet = Siluet {
 *     security {
 *         allow(LibraryPrice::class)
 *     }
 * }
 * ```
 *
 * @see dev.siluet.security.annotation.SiluetModel
 * @see dev.siluet.security.annotation.SiluetIgnore
 */
class SecurityConfig internal constructor() {
    private val allowedTypes = linkedSetOf<KClass<*>>()

    /**
     * Lets templates read the getters declared by [types] and inherited by their subclasses, for types that cannot
     * be annotated with [dev.siluet.security.annotation.SiluetModel], such as classes of other libraries or
     * generated code. Every public getter of an allowed type becomes readable, so allow only types whose getters are
     * all safe to show. Allowing a type more than once is fine.
     *
     * @param types The types to allow.
     */
    fun allow(vararg types: KClass<*>) {
        allowedTypes += types
    }

    internal fun build(): SecurityPolicy {
        return ModelSecurityPolicy(allowedTypes.toSet())
    }
}

package dev.siluet.security

import kotlin.reflect.KClass

/**
 * Decides whether a template may read a property of an object.
 *
 * The property accessor asks the policy before every property read on an object, after resolving the getter and
 * before invoking it. Keys of a [Map] are read without asking the policy, and `size` / `empty` of collections,
 * arrays and texts are computed by the accessor itself. A denied read throws
 * [dev.siluet.exception.SiluetSecurityException]; the engine adds the location of the expression in the view.
 *
 * The only implementation is [ModelSecurityPolicy].
 */
internal interface SecurityPolicy {
    /**
     * Checks one property read; returns normally to allow it.
     *
     * Properties hidden with [dev.siluet.security.annotation.SiluetIgnore] reach the policy with a `null`
     * [MemberAccess.getter], like properties that do not exist, and are reported as missing when allowed.
     *
     * @throws dev.siluet.exception.SiluetSecurityException If the template may not read the property.
     */
    fun checkAccess(access: MemberAccess)

    /**
     * Tells whether templates can read anything of an object of [type], e.g. because it or one of its supertypes is
     * annotated with [dev.siluet.security.annotation.SiluetModel] or allowed with [SecurityConfig.allow].
     *
     * Checked once for the model class of every registered page when the engine is built, so a page whose model the
     * templates could not read fails at startup instead of at its first render. [checkAccess] still decides every read.
     */
    fun isReadableModel(type: KClass<*>): Boolean
}

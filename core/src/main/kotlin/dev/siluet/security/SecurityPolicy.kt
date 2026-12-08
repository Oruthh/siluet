package dev.siluet.security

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
internal fun interface SecurityPolicy {
    /**
     * Checks one property read; returns normally to allow it.
     *
     * Properties hidden with [dev.siluet.security.annotation.SiluetIgnore] reach the policy with a `null`
     * [MemberAccess.getter], like properties that do not exist, and are reported as missing when allowed.
     *
     * @throws dev.siluet.exception.SiluetSecurityException If the template may not read the property.
     */
    fun checkAccess(access: MemberAccess)
}

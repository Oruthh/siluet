package dev.siluet.security

import java.lang.reflect.Method

/**
 * A property read that a [SecurityPolicy] decides on.
 *
 * @property targetClass The runtime class of the object the template reads from. For a subclass or a proxy this
 * is the subclass or the proxy class, not the class that declares the getter.
 * @property propertyName The property name used in the template, e.g. `finalPrice` in `product.finalPrice`.
 * @property getter The getter that will be invoked when the read is allowed, or `null` when the object has no such
 * property (or it is hidden with [dev.siluet.security.annotation.SiluetIgnore]).
 */
internal class MemberAccess(
    val targetClass: Class<*>,
    val propertyName: String,
    val getter: Method?,
)

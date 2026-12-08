package dev.siluet.security.annotation

/**
 * Hides one property from templates: the property behaves as if it did not exist, so it prints nothing and is
 * undefined in strict mode.
 *
 * It works on any class, independently of which classes templates may read: the engine leaves the property out
 * before checking the class, so it stays hidden on a class annotated with [SiluetModel] and on a type allowed with
 * `Siluet { security { allow(...) } }`.
 *
 * Put it on a constructor or body property (`@SiluetIgnore val token: String`), on the getter of a computed property
 * (`@get:SiluetIgnore val total get() = ...`), on a Java getter or on a Java record component. A property hidden in a
 * class or interface stays hidden in every subclass and implementation that overrides it.
 *
 * On a field, the annotation hides the getters named after the field (`token`, `getToken`, `isToken`, in any case,
 * so `xApiKey` also hides `getXApiKey` and a Java field `url` also hides `getURL`). A getter renamed with
 * `@JvmName` has no such link to its field: annotate the getter itself with `@get:SiluetIgnore`.
 *
 * ### Example:
 * ```kotlin
 * @SiluetModel
 * class AccountView(val login: String, @SiluetIgnore val passwordHash: String) {
 *     @get:SiluetIgnore
 *     val internalScore: Int get() = 42
 * }
 * ```
 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class SiluetIgnore

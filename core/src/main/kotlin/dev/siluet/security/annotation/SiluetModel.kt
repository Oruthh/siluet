package dev.siluet.security.annotation

/**
 * Marks a class or interface as a template model: templates may read the public getters it declares.
 *
 * Mark the view models, DTOs and their nested types that you pass to templates. Getters inherited from a model
 * stay readable in subclasses and proxies, but getters added by an unannotated subclass do not, so annotate each
 * class whose own getters templates need. Hide single properties with [SiluetIgnore].
 *
 * For types you cannot annotate, use `Siluet { security { allow(...) } }`.
 *
 * ### Example:
 * ```kotlin
 * @SiluetModel
 * data class CustomerView(
 *     val name: String,
 *     @SiluetIgnore val email: String,
 * )
 * ```
 *
 * @see dev.siluet.security.SecurityConfig
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class SiluetModel

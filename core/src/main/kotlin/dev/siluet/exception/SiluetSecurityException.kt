package dev.siluet.exception

import dev.siluet.SourceLocation

/**
 * Exception thrown when a template reads a property that the active security policy does not allow.
 *
 * Templates may read only classes annotated with [dev.siluet.security.annotation.SiluetModel], types allowed with
 * [dev.siluet.security.SecurityConfig.allow] and always-readable value types. The message names the class or the
 * property and tells how to allow it; [sourceLocation] points at the expression in the view.
 *
 * @param message Message explaining which class or property is not readable and how to allow it.
 * @property sourceLocation Location of the expression in the view, or `null` when thrown outside a render.
 * @see dev.siluet.security.SecurityConfig
 */
class SiluetSecurityException(
    message: String,
    val sourceLocation: SourceLocation? = null,
) : SiluetException(if(sourceLocation != null) "$message at $sourceLocation" else message) {

    /** The message without the location suffix, used when the engine rethrows it with a location. */
    internal val rawMessage: String = message
}
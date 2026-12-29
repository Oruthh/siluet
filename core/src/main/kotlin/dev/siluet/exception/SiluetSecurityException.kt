package dev.siluet.exception

import dev.siluet.SourceLocation

/**
 * Exception thrown when a template reads a property that the active security policy does not allow, or prints a
 * value that is not meant to be printed.
 *
 * Templates may read only classes annotated with [dev.siluet.security.annotation.SiluetModel], types allowed with
 * [dev.siluet.security.SecurityConfig.allow] and always-readable value types. They print only text, numbers,
 * booleans, characters, enums, `java.time` and `kotlin.time` values, [java.util.Locale], [java.util.UUID],
 * [java.util.Currency] and [dev.siluet.render.SiluetPrintable], never other objects. The message names the class or
 * the property and tells what to do instead, including the filters that accept a value that cannot be printed;
 * [sourceLocation] points at the expression in the view.
 *
 * Also thrown when a map printed inside a tag holds an attribute that must be written in the view, such as `onclick` or
 * `href`, and by [dev.siluet.loader.FileSystemSiluetAssetLoader] for a file outside the theme directory.
 *
 * @param message Message explaining which class or property is not readable or printable and what to do instead.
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

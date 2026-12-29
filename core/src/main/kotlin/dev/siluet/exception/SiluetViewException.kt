package dev.siluet.exception

import dev.siluet.SourceLocation

/**
 * Thrown when rendering fails at a known position in an HTML view (layout, section or component).
 *
 * Covers syntax errors, values printed in a place where they can't be encoded safely, failing filters, directives and
 * expressions, missing component or section views, unknown section groups in `@sections("...")`, undefined data in
 * strict mode, and exceeded render limits, reported as [SiluetLimitExceededException].
 *
 * The message ends with the location, e.g.
 * `Filter 'uppercase' failed: expected a String value, got Int at /theme/sections/hero.html:3:22`.
 *
 * @param message Diagnostic message explaining the failure, without the location.
 * @property sourceLocation Source name, line and column of the error. The source name is the
 *   [dev.siluet.loader.SiluetAsset.sourceName] reported by the asset loader.
 * @param cause The underlying exception, if any.
 */
open class SiluetViewException(
    message: String,
    val sourceLocation: SourceLocation,
    cause: Throwable? = null
): SiluetException("$message at $sourceLocation", cause)

package dev.siluet.filter

import dev.siluet.declaration.Args
import dev.siluet.exception.internal.FilterValueRejectedException

/**
 * Receiver of the `apply` block of a filter declared with [dev.siluet.SiluetConfig.filter]; gives the block the
 * arguments of the call.
 */
class FilterScope internal constructor(
    /** Arguments of this call, read with the keys declared in the filter: `args[length]`. */
    val args: Args,
) {
    /** Rejects the value this call received; see [SiluetFilter.rejectValue]. */
    fun rejectValue(message: String): Nothing = throw FilterValueRejectedException(message)
}

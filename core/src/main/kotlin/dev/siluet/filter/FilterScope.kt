package dev.siluet.filter

import dev.siluet.declaration.Args

/**
 * Receiver of the `apply` block of a filter declared with [dev.siluet.SiluetConfig.filter]; gives the block the
 * arguments of the call.
 */
class FilterScope internal constructor(
    /** Arguments of this call, read with the keys declared in the filter: `args[length]`. */
    val args: Args,
)

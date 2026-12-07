package dev.siluet.directive

import dev.siluet.declaration.Args

/**
 * Receiver of the `apply` block of a directive declared with [dev.siluet.SiluetConfig.directive]; gives the block the
 * arguments of the call.
 */
class DirectiveScope internal constructor(
    /** Arguments of this call, converted to the declared types; read them with the declared keys: `args[type]`. */
    val args: Args,
)

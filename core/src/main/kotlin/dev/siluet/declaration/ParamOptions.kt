package dev.siluet.declaration

/**
 * Optional details of a declared parameter, for docs and editor tooling, set in the last block of
 * [ParamDeclarations.positional] or [ParamDeclarations.named]:
 *
 * ```kotlin
 * val length = positional<Int>("length") { description = "Maximum number of characters." }
 * ```
 */
class ParamOptions @PublishedApi internal constructor() {
    /** Description of the parameter, readable as [ParamSignature.description]. */
    var description: String? = null
}

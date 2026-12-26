package dev.siluet.exception.internal

import dev.siluet.SourceLocation
import dev.siluet.exception.SiluetLimitExceededException

internal class RenderCancelledException(
    override val message: String,
    private val limitType: SiluetLimitExceededException.LimitType? = null,
) : RuntimeException(message) {
    fun at(location: SourceLocation): RenderException {
        return if(limitType == null) {
            RenderException(message, location)
        } else {
            LimitExceededException(message, limitType, location)
        }
    }
}
package dev.siluet.exception.internal

import dev.siluet.SourceLocation
import dev.siluet.exception.SiluetLimitExceededException

internal open class LimitExceededException(
    msg: String,
    val limitType: SiluetLimitExceededException.LimitType,
    sourceLocation: SourceLocation
): RenderException(msg, sourceLocation)

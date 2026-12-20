package dev.siluet.exception.internal

import dev.siluet.SourceLocation
import dev.siluet.exception.SiluetLimitExceededException

internal class LoopLimitExceededException(
    val limit: Int,
    sourceLocation: SourceLocation,
): LimitExceededException("Loop iteration limit of $limit exceeded.", SiluetLimitExceededException.LimitType.MAX_LOOP_ITERATIONS, sourceLocation)

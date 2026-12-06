package dev.siluet.exception.internal

import dev.siluet.SourceLocation

internal class ViewValidationException(
    msg: String,
    sourceLocation: SourceLocation,
) : RenderException(msg, sourceLocation)
package dev.siluet.exception.internal

internal class RenderBufferOverflowException(
    val capacity: Int,
    val length: Int,
    val appended: Int,
) : RuntimeException("Render buffer overflow: appending $appended characters to $length would exceed the capacity of $capacity.")

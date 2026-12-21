package dev.siluet.exception.internal

internal class GlobalObjectAlreadyRegisteredException(
    val name: String,
    val owner: String?,
) : RuntimeException()
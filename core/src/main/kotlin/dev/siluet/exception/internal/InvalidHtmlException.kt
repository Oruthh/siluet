package dev.siluet.exception.internal

internal class InvalidHtmlException(message: String, val index: Int) : RuntimeException(message)

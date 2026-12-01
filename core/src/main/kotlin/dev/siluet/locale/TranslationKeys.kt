package dev.siluet.locale

internal object TranslationKeys {
    fun hasReservedSegment(key: String): Boolean =
        key.split('.').any { it.startsWith("$") }

    fun reservedSegmentMessage(key: String): String =
        "Translation key '$key' is invalid: segments starting with '\$' are reserved"
}
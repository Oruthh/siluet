package dev.siluet.html

internal class EncodedUrl(private val value: String) : CharSequence by value {
    override fun toString(): String {
        return value
    }
}

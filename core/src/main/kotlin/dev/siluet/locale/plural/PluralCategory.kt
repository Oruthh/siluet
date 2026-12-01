package dev.siluet.locale.plural

internal enum class PluralCategory(val key: String) {
    ZERO("zero"),
    ONE("one"),
    TWO("two"),
    FEW("few"),
    MANY("many"),
    OTHER("other");

    companion object {
        private val byKey = entries.associateBy { it.key }

        fun fromKey(key: String): PluralCategory? = byKey[key]
    }
}
package dev.siluet.money.filter

internal enum class MoneyDisplay(val argument: String) {
    SYMBOL("symbol"),
    CODE("code");

    companion object {
        fun fromArgument(value: Any?): MoneyDisplay =
            entries.firstOrNull { it.argument == value }
                ?: throw IllegalArgumentException(
                    "display must be ${entries.joinToString(" or ") { "\"${it.argument}\"" }}, got '$value'"
                )
    }
}

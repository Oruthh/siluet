package dev.siluet.loader

internal object AssetNames {
    private val NAME = Regex("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*")

    fun isValid(name: String): Boolean {
        return NAME.matches(name)
    }

    fun invalidMessage(type: String, name: String): String {
        return "Invalid $type name '$name': use letters, digits, '_' and '-', with '/' between folders."
    }
}

package dev.siluet.global

internal enum class BuiltInGlobalObject(val globalName: String) {
    LOCALIZATION("localization");

    companion object {
        val names: Set<String> = entries.map { it.globalName }.toSet()
    }
}
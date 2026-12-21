package dev.siluet.global

import dev.siluet.exception.internal.GlobalObjectAlreadyRegisteredException

internal class GlobalObjectsRegistry {
    private class Entry(
        val value: GlobalValue,
        val owner: String?
    )

    private val entries = linkedMapOf<String, Entry>()

    val values: Map<String, GlobalValue>
        get() = entries.mapValues { it.value.value }

    fun register(name: String, value: GlobalValue, owner: String? = null) {
        if(!isValidName(name)) {
            throw IllegalArgumentException("Invalid global object name '$name': use a letter followed by letters, digits or '_'.")
        }

        if(name in BuiltInGlobalObject.names){
            throw IllegalArgumentException("Global object '$name' is built in and cannot be replaced.")
        }

        entries[name]?.let {
            throw GlobalObjectAlreadyRegisteredException(name, it.owner)
        }
        entries[name] = Entry(value, owner)
    }

    private fun isValidName(name: String): Boolean {
        return name.isNotEmpty()
                && name.first().isLetter()
                && name.all { it.isLetterOrDigit() || it == '_' }
    }
}
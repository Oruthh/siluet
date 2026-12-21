package dev.siluet.global

import dev.siluet.render.SiluetPrintable
import dev.siluet.security.SecurityPolicy

internal object GlobalObjectsReadability {
    fun checkReadable(values: Map<String, GlobalValue>, policy: SecurityPolicy) {
        values.forEach { (name, globalValue) ->
            if (globalValue !is GlobalValue.Eager) {
                return@forEach
            }

            val value = globalValue.value ?: return@forEach

            if (!isReadable(value, policy)) {
                throw IllegalArgumentException(
                    "Global object '$name' of type ${value.javaClass.name} is not readable in templates. " +
                            "Annotate it with @SiluetModel or register it with allow(...)."
                )
            }
        }
    }

    private fun isReadable(value: Any, policy: SecurityPolicy): Boolean {
        return value is Map<*, *>
                || value is Iterable<*>
                || value.javaClass.isArray
                || value is SiluetPrintable
                || policy.isReadableModel(value::class)
    }
}
